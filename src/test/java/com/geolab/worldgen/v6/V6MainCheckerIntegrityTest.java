package com.geolab.worldgen.v6;

import com.geolab.worldgen.geology.ScientificDepositType;
import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.mainbatch.FrozenSituationDomain;
import com.geolab.worldgen.v6.mainbatch.V6MainChecker;
import com.geolab.worldgen.v6.mainbatch.V6MainGenerator;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import com.geolab.worldgen.v6.spi.BoundaryPortContract;
import com.geolab.worldgen.v6.spi.CheckerRuleRegistry;
import com.geolab.worldgen.v6.spi.LithologyProvenanceVector;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import com.geolab.worldgen.v6.spi.MacroLandformModule;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.util.List;

/** Mutates actual production candidates to prove the MainChecker does not trust self-reported witnesses. */
public final class V6MainCheckerIntegrityTest {
    private static int checks;

    private V6MainCheckerIntegrityTest() {}

    public static void main(String[] args) {
        GlaciatedAlpineModule module = new GlaciatedAlpineModule();
        V6ModuleRegistry registry = new V6ModuleRegistry().register(module);
        V6WorldIdentity revised = V6ClimateDraftSpec.DEFAULT.resolveIdentity(20261213L, registry);
        verifyProductionCandidate(revised, registry, module);
        verifyProductionCandidate(originalIdentity(revised), registry, module);
        verifyProvedConnectionVetoes(revised, registry, module);
        System.out.println("V6_MAIN_CHECKER_INTEGRITY_OK checks=" + checks);
    }

    private static void verifyProductionCandidate(
            V6WorldIdentity identity, V6ModuleRegistry registry, GlaciatedAlpineModule module) {
        V6PipelineEngine engine = new V6PipelineEngine(identity, registry);
        FrozenSituationDomain source = engine.situationDomainAt(0, 0);
        DomainFixture fixture = new DomainFixture(source);
        check(V6MainChecker.auditDomain(fixture.domain(fixture.columns, fixture.ports), source.acceptedAttempt()).passed(),
                "Unmodified production domain must pass, format=" + identity.formatVersion());
        FrozenSituationDomain retry = V6MainGenerator.generateDomainCandidate(
                identity, registry, engine.preBatchTileForBlock(256, 256), 0, 0, 1);
        check(V6MainChecker.auditDomain(retry, 1).passed(),
                "Retry candidate and its ports must use the same attempt, format=" + identity.formatVersion());

        V6ColumnProfile column = fixture.columns[0];
        BoundaryPortContract.PortState port = fixture.ports[0];
        MacroLandformModule.DomainSynthesizer legacySynthesizer = new MacroLandformModule.DomainSynthesizer() {
            @Override
            public V6ColumnProfile synthesizeColumn(FoundationFieldBus bus, int x, int z, int attempt) {
                return column;
            }

            @Override
            public BoundaryPortContract.PortState emittedOutletPort(FoundationFieldBus bus, int x, int z) {
                return port;
            }
        };
        check(legacySynthesizer.emittedOutletPort(source.fieldBus(), column.worldX(), column.worldZ(), 1).equals(port),
                "Existing custom synthesizers must remain compatible with the attempt-aware port contract");
        ScientificRockType absentRock = null;
        for (ScientificRockType rock : ScientificRockType.values()) {
            if (port.cargo().provenance().fraction(rock) <= 1e-6) {
                absentRock = rock;
                break;
            }
        }
        check(absentRock != null, "Production catchment must provide a foreign-rock negative control");

        double[] forgedWeights = new double[ScientificRockType.values().length];
        for (ScientificRockType rock : ScientificRockType.values()) {
            forgedWeights[rock.ordinal()] = port.cargo().provenance().fraction(rock) * 0.99;
        }
        forgedWeights[absentRock.ordinal()] = 0.01;
        V6ColumnProfile forgedClast = replaceMetadata(column, column.moduleId(),
                LithologyProvenanceVector.fromRawWeights(forgedWeights), absentRock, 1,
                column.localSlopeTan(), column.geothermalFluxMwM2());
        rejectDomain(fixture.withColumn(0, forgedClast), "MC-04-FOREIGN-ERRATIC-CLAST",
                "A clast cannot authorize itself by adding 1% foreign rock to its own provenance");
        LithologyProvenanceVector whollyForged = LithologyProvenanceVector.single(absentRock);
        V6ColumnProfile[] forgedColumns = fixture.columns.clone();
        forgedColumns[0] = replaceMetadata(column, column.moduleId(), whollyForged,
                column.erraticClastRock(), column.erraticClastBlocks(), column.localSlopeTan(), column.geothermalFluxMwM2());
        BoundaryPortContract.PortState[] forgedPorts = fixture.ports.clone();
        forgedPorts[0] = new BoundaryPortContract.PortState(port.emitterId(), port.grade(), port.phase(),
                new BoundaryPortContract.SedimentCargoPort(port.cargo().grainMask(), whollyForged), port.baseLevel());
        rejectDomain(fixture.domain(forgedColumns, forgedPorts), "MC-04-FOREIGN-LITHOLOGY-PROVENANCE",
                "A forged column and forged emitted cargo must still be checked against independent field evidence");

        BoundaryPortContract.PortState shiftedPort = new BoundaryPortContract.PortState(
                port.emitterId(), new BoundaryPortContract.ElevationGradePort(port.grade().elevationM() + 5.0,
                        port.grade().longitudinalSlope(), port.grade().crossFloorWidthM()),
                port.phase(), port.cargo(), port.baseLevel());
        rejectDomain(fixture.withPort(0, shiftedPort), "MC-01-PORT-ELEVATION-MISMATCH",
                "Port elevation must agree with the independently realized column");

        BoundaryPortContract.PortState nanPort = new BoundaryPortContract.PortState(
                port.emitterId(), new BoundaryPortContract.ElevationGradePort(port.grade().elevationM(),
                        Double.NaN, port.grade().crossFloorWidthM()), port.phase(), port.cargo(), port.baseLevel());
        rejectDomain(fixture.withPort(0, nanPort), "MC-01-INVALID-PORT-STATE", "NaN cannot bypass grade inequalities");

        V6ColumnProfile nanSlope = replaceMetadata(column, column.moduleId(), column.provenance(),
                column.erraticClastRock(), column.erraticClastBlocks(), Double.NaN, column.geothermalFluxMwM2());
        rejectDomain(fixture.withColumn(0, nanSlope), "MC-03-INVALID-COLUMN-PHYSICS",
                "Non-finite column slope must be rejected in the production domain path");

        V6ColumnProfile fakeHeat = replaceMetadata(column, column.moduleId(), column.provenance(),
                column.erraticClastRock(), column.erraticClastBlocks(), column.localSlopeTan(), 0.0);
        rejectDomain(fixture.withColumn(0, fakeHeat), "MC-03-FOUNDATION-GEOTHERMAL-MISMATCH",
                "Column cannot replace frozen geothermal forcing with a convenient value");

        V6ColumnProfile wrongModule = replaceMetadata(column, "geolab:foreign_module", column.provenance(),
                column.erraticClastRock(), column.erraticClastBlocks(), column.localSlopeTan(), column.geothermalFluxMwM2());
        rejectDomain(fixture.withColumn(0, wrongModule), "MC-01-COLUMN-MODULE-MISMATCH",
                "A registered situation cannot conceal the wrong module identity");

        V6ColumnProfile nanProvenance = replaceMetadata(column, column.moduleId(),
                malformedProvenance(), column.erraticClastRock(),
                column.erraticClastBlocks(), column.localSlopeTan(), column.geothermalFluxMwM2());
        rejectDomain(fixture.withColumn(0, nanProvenance), "MC-04-INVALID-PROVENANCE",
                "NaN provenance fractions must never pass comparison-based conservation checks");

        V6ColumnProfile[] chunk = engine.projectChunkColumns(0, 0);
        V6MainChecker.requireValidChunkColumns(chunk, module);
        check(true, "Unmodified production chunk must pass");
        V6ColumnProfile[] steppedWater = chunk.clone();
        int level = Math.max(chunk[0].solidOrIceTopY(), chunk[1].solidOrIceTopY()) + 4;
        steppedWater[0] = withWater(chunk[0], level);
        steppedWater[1] = withWater(chunk[1], level + 1);
        rejects(() -> V6MainChecker.requireValidChunkColumns(steppedWater, module),
                "MC-02", "A connected standing-water surface must be exactly level, including 1m steps");

        V6ColumnProfile[] swapped = chunk.clone();
        swapped[0] = chunk[1];
        swapped[1] = chunk[0];
        rejects(() -> V6MainChecker.requireValidChunkColumns(swapped, module),
                "MC-05", "Chunk publication must reject a misplaced coordinate witness");

        V6ColumnProfile[] forgedChunk = chunk.clone();
        V6ColumnProfile first = chunk[0];
        LithologyProvenanceVector firstUpstream = source.synthesizer().expectedUpstreamProvenance(
                source.fieldBus(), first.worldX(), first.worldZ());
        check(firstUpstream != null, "Production Alpine synthesizer must expose independent catchment evidence");
        ScientificRockType foreign = null;
        for (ScientificRockType rock : ScientificRockType.values()) {
            if (firstUpstream.fraction(rock) <= 1e-6) {
                foreign = rock;
                break;
            }
        }
        check(foreign != null, "Chunk source evidence must provide a foreign-rock negative control");
        forgedChunk[0] = replaceMetadata(first, first.moduleId(),
                LithologyProvenanceVector.single(foreign), foreign, 1,
                first.localSlopeTan(), first.geothermalFluxMwM2());
        rejects(() -> V6MainChecker.requireValidChunkColumns(forgedChunk, module,
                (x, z) -> source.synthesizer().expectedUpstreamProvenance(source.fieldBus(), x, z)),
                "MC-04", "One-metre chunk validation must query upstream evidence independently of its column");

        V6ColumnProfile overflowing = new V6ColumnProfile(column.worldX(), column.worldZ(), column.moduleId(),
                column.subsystemId(), column.situationId(), 1000, column.basalBedrock(), column.surfaceBedrock(),
                ScientificDepositType.GLACIAL_TILL, Integer.MAX_VALUE, column.provenance().dominantRock(),
                Integer.MAX_VALUE, V6ColumnProfile.IcePhase.TEMPERATE_PACKED_ICE, 2, 0,
                V6ColumnProfile.NO_WATER, 0, 0, column.provenance(), 0.2, column.geothermalFluxMwM2());
        CheckerRuleRegistry.AuditReport overflowReport = V6MainChecker.auditSingleColumn(
                overflowing, column.provenance(), module);
        check(hasCode(overflowReport, "MC-05-NATURAL-ENVELOPE-BOUNDS"),
                "Layer count addition must use a non-overflowing height before natural-envelope checks");
    }

    private static void verifyProvedConnectionVetoes(
            V6WorldIdentity identity, V6ModuleRegistry registry, GlaciatedAlpineModule module) {
        V6PipelineEngine engine = new V6PipelineEngine(identity, registry);
        FrozenSituationDomain original = engine.situationDomainAt(0, 0);
        DomainFixture fixture = new DomainFixture(original);
        V6ColumnProfile base = fixture.columns[0];
        LithologyProvenanceVector granite = LithologyProvenanceVector.single(ScientificRockType.GRANITE);
        V6ColumnProfile source = flowingColumn(base, 1, 1, 1500, granite, original.fieldBus());
        V6ColumnProfile target = flowingColumn(base, 9, 1, 1492, granite, original.fieldBus());
        BoundaryPortContract.PortState emitted = new BoundaryPortContract.PortState(source.situationId(),
                new BoundaryPortContract.ElevationGradePort(V6WorldIdentity.toTrueElevationMetres(source.waterSurfaceY()), 1.0, 3.0),
                new BoundaryPortContract.HydroCryoPhasePort(
                        BoundaryPortContract.maskOf(BoundaryPortContract.HydroCryoPhase.COLD_CHANNEL_RUNOFF), 1.0),
                new BoundaryPortContract.SedimentCargoPort(
                        BoundaryPortContract.maskOf(BoundaryPortContract.GrainClass.COARSE_BRAIDED_GRAVEL), granite),
                BoundaryPortContract.BaseLevelRegime.GLACIAL_VALLEY_FLOOR);
        MacroLandformModule.BoundaryConnection valid = new MacroLandformModule.BoundaryConnection(
                "test:proved_channel", 1, 1, 9, 1, 1500, 1492, emitted, module.systemEntryAcceptance(),
                granite, granite, false);
        check(V6MainChecker.auditDomain(fixture.withConnection(valid, source, target), 0).passed(),
                "A directed connection with independently matching endpoint witnesses must pass");

        MacroLandformModule.BoundaryConnection wrongFloor = new MacroLandformModule.BoundaryConnection(
                valid.connectionId(), valid.sourceX(), valid.sourceZ(), valid.targetX(), valid.targetZ(),
                1499, valid.targetFloorY(), emitted, valid.receiver(), granite, granite, false);
        rejectDomain(fixture.withConnection(wrongFloor, source, target), "MC-02-CONNECTION-WITNESS-MISMATCH",
                "A claimed drainage edge must match actual one-metre endpoint geometry");

        BoundaryPortContract.PortState reverseEmitted = new BoundaryPortContract.PortState(target.situationId(),
                new BoundaryPortContract.ElevationGradePort(V6WorldIdentity.toTrueElevationMetres(target.waterSurfaceY()), 1.0, 3.0),
                emitted.phase(), emitted.cargo(), emitted.baseLevel());
        MacroLandformModule.BoundaryConnection reverse = new MacroLandformModule.BoundaryConnection(
                valid.connectionId(), 9, 1, 1, 1, 1492, 1500, reverseEmitted, valid.receiver(), granite, granite, false);
        rejectDomain(fixture.withConnection(reverse, source, target), "MC-01-CONNECTION-REVERSE-POTENTIAL",
                "A reversed proved edge cannot authorize uphill surface flow");

        LithologyProvenanceVector basalt = LithologyProvenanceVector.single(ScientificRockType.BASALT);
        BoundaryPortContract.PortState foreignCargo = new BoundaryPortContract.PortState(emitted.emitterId(), emitted.grade(),
                emitted.phase(), new BoundaryPortContract.SedimentCargoPort(emitted.cargo().grainMask(), basalt), emitted.baseLevel());
        MacroLandformModule.BoundaryConnection falseCargo = new MacroLandformModule.BoundaryConnection(
                valid.connectionId(), 1, 1, 9, 1, 1500, 1492, foreignCargo, valid.receiver(), granite, granite, false);
        rejectDomain(fixture.withConnection(falseCargo, source, target), "MC-04-CONNECTION-CARGO-MISMATCH",
                "A hydraulically valid port still must preserve its proved source cargo");
    }

    private static V6ColumnProfile flowingColumn(V6ColumnProfile base, int x, int z, int floor,
            LithologyProvenanceVector provenance, FoundationFieldBus bus) {
        return new V6ColumnProfile(x, z, base.moduleId(), base.subsystemId(), base.situationId(), floor,
                ScientificRockType.GRANITE, ScientificRockType.GRANITE, null, 0, null, 0,
                V6ColumnProfile.IcePhase.NONE, 0, 0, floor + 1, 0, 0, provenance, 1.0,
                bus.geothermalAt(x, z).heatFluxMwM2(), V6ColumnProfile.SurfaceWaterKind.FLOWING);
    }

    private static V6ColumnProfile replaceMetadata(V6ColumnProfile c, String moduleId,
            LithologyProvenanceVector provenance, ScientificRockType clast, int clastBlocks, double slope, double heat) {
        return new V6ColumnProfile(c.worldX(), c.worldZ(), moduleId, c.subsystemId(), c.situationId(),
                c.bedrockTopY(), c.basalBedrock(), c.surfaceBedrock(), c.depositType(), c.depositThicknessBlocks(),
                clast, clastBlocks, c.icePhase(), c.iceThicknessBlocks(), c.subglacialCavityBlocks(),
                c.waterSurfaceY(), c.snowBlocks(), c.snowLayers(), provenance, slope, heat, c.surfaceWaterKind());
    }

    private static V6ColumnProfile withWater(V6ColumnProfile c, int waterY) {
        return new V6ColumnProfile(c.worldX(), c.worldZ(), c.moduleId(), c.subsystemId(), c.situationId(),
                c.bedrockTopY(), c.basalBedrock(), c.surfaceBedrock(), c.depositType(), c.depositThicknessBlocks(),
                c.erraticClastRock(), c.erraticClastBlocks(), c.icePhase(), c.iceThicknessBlocks(), c.subglacialCavityBlocks(),
                waterY, 0, 0, c.provenance(), c.localSlopeTan(), c.geothermalFluxMwM2());
    }

    private static V6WorldIdentity originalIdentity(V6WorldIdentity c) {
        return new V6WorldIdentity(V6WorldIdentity.ORIGINAL_FORMAT_VERSION, c.architectureMajor(), c.scopeMode(),
                c.designatedSystemId(), c.worldSeed(), c.minY(), c.height(), c.seaLevelY(), c.poleDistanceMetres(),
                c.spawnLatitudeDeg(), c.equatorZ(), c.planetWaveSeed(), c.climateThermalCode(), c.moistureClass(),
                c.seasonCode(), c.mountainSkeleton(), c.regionalMinY(), c.regionalMaxY(), c.moduleManifestHash());
    }

    private static LithologyProvenanceVector malformedProvenance() {
        try {
            var constructor = LithologyProvenanceVector.class.getDeclaredConstructor(double[].class);
            constructor.setAccessible(true);
            double[] invalidWeights = new double[ScientificRockType.values().length];
            invalidWeights[0] = Double.NaN;
            return constructor.newInstance((Object) invalidWeights);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("Could not inject malformed provenance for checker isolation", exception);
        }
    }

    private static void rejectDomain(FrozenSituationDomain domain, String code, String message) {
        check(hasCode(V6MainChecker.auditDomain(domain, domain.acceptedAttempt()), code), message);
    }

    private static boolean hasCode(CheckerRuleRegistry.AuditReport report, String code) {
        return !report.passed() && report.violations().stream().anyMatch(v -> v.ruleCode().equals(code));
    }

    private static void rejects(Runnable action, String expectedCode, String message) {
        try {
            action.run();
        } catch (IllegalStateException expected) {
            check(expected.getMessage().contains(expectedCode), message + ", received " + expected.getMessage());
            return;
        }
        throw new AssertionError(message);
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    private static final class DomainFixture {
        private final FrozenSituationDomain source;
        private final String[] situations = new String[FrozenSituationDomain.TOTAL_NODES];
        private final V6ColumnProfile[] columns = new V6ColumnProfile[FrozenSituationDomain.TOTAL_NODES];
        private final BoundaryPortContract.PortState[] ports = new BoundaryPortContract.PortState[FrozenSituationDomain.TOTAL_NODES];

        private DomainFixture(FrozenSituationDomain source) {
            this.source = source;
            for (int i = 0; i < FrozenSituationDomain.TOTAL_NODES; i++) {
                situations[i] = source.situationAtNode(i);
                columns[i] = source.witnessColumnAtNode(i);
                ports[i] = source.portAtNode(i);
            }
        }

        private FrozenSituationDomain withColumn(int index, V6ColumnProfile column) {
            V6ColumnProfile[] changed = columns.clone();
            changed[index] = column;
            return domain(changed, ports);
        }

        private FrozenSituationDomain withPort(int index, BoundaryPortContract.PortState port) {
            BoundaryPortContract.PortState[] changed = ports.clone();
            changed[index] = port;
            return domain(columns, changed);
        }

        private FrozenSituationDomain withConnection(MacroLandformModule.BoundaryConnection connection,
                V6ColumnProfile first, V6ColumnProfile second) {
            MacroLandformModule.DomainSynthesizer wrapped = new MacroLandformModule.DomainSynthesizer() {
                @Override
                public V6ColumnProfile synthesizeColumn(FoundationFieldBus bus, int x, int z, int attempt) {
                    if (x == first.worldX() && z == first.worldZ()) return first;
                    if (x == second.worldX() && z == second.worldZ()) return second;
                    return source.synthesizer().synthesizeColumn(bus, x, z, attempt);
                }

                @Override
                public BoundaryPortContract.PortState emittedOutletPort(FoundationFieldBus bus, int x, int z) {
                    return source.synthesizer().emittedOutletPort(bus, x, z);
                }

                @Override
                public LithologyProvenanceVector expectedUpstreamProvenance(FoundationFieldBus bus, int x, int z) {
                    return source.synthesizer().expectedUpstreamProvenance(bus, x, z);
                }

                @Override
                public List<MacroLandformModule.BoundaryConnection> auditConnections(FoundationFieldBus bus,
                        int minX, int minZ, int maxX, int maxZ, int attempt) {
                    return List.of(connection);
                }
            };
            return new FrozenSituationDomain(source.domainX(), source.domainZ(), source.acceptedAttempt(),
                    source.fieldBus(), source.module(), wrapped, situations.clone(), ports.clone(), columns.clone(),
                    CheckerRuleRegistry.AuditReport.pass("PENDING_MC", source.acceptedAttempt()));
        }

        private FrozenSituationDomain domain(V6ColumnProfile[] witnesses, BoundaryPortContract.PortState[] emitted) {
            return new FrozenSituationDomain(source.domainX(), source.domainZ(), source.acceptedAttempt(),
                    source.fieldBus(), source.module(), source.synthesizer(), situations.clone(), emitted.clone(),
                    witnesses.clone(), CheckerRuleRegistry.AuditReport.pass("PENDING_MC", source.acceptedAttempt()));
        }
    }
}
