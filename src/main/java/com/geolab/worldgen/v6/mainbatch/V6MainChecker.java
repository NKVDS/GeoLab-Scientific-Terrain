package com.geolab.worldgen.v6.mainbatch;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.prebatch.FrozenPreBatchTile;
import com.geolab.worldgen.v6.spi.BoundaryPortContract;
import com.geolab.worldgen.v6.spi.CheckerRuleRegistry;
import com.geolab.worldgen.v6.spi.CheckerRuleRegistry.AdjustmentDirective;
import com.geolab.worldgen.v6.spi.CheckerRuleRegistry.Violation;
import com.geolab.worldgen.v6.spi.LithologyProvenanceVector;
import com.geolab.worldgen.v6.spi.MacroLandformModule;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.util.ArrayList;
import java.util.List;

/**
 * Role 4 — MainChecker (MC): Independent scientific veto gate auditing both {@code 512m}
 * {@link FrozenSituationDomain} mesoscale networks and {@code 16x16} {@code 1m} chunk columns.
 *
 * <ul>
 *   <li>{@code MC-01}: Anti-collage boundary port compatibility (e.g. strictly vetoes river delta / tidal flat
 *       adjacent to a glacial trough or active glacier via {@link BoundaryPortContract#verifyTransition})</li>
 *   <li>{@code MC-02}: Seam &amp; hydrological surface continuity (zero artificial lake ring walls, bounded gradients)</li>
 *   <li>{@code MC-03}: Deep geothermal &amp; atmospheric forcing vs. surface ice phase consistency</li>
 *   <li>{@code MC-04}: Upstream-to-downstream rock provenance conservation &amp; gravity-deposit solid support</li>
 *   <li>{@code MC-05}: {@code 8192} tall-world carrier bounds ({@code Y = -1500..4000} natural envelope)</li>
 * </ul>
 */
public final class V6MainChecker {
    @FunctionalInterface
    public interface UpstreamProvenanceQuery {
        LithologyProvenanceVector at(int worldX, int worldZ);
    }

    public static final int MAX_MAIN_ATTEMPTS = 2;
    private static final ScientificRockType[] ROCK_TYPES = ScientificRockType.values();
    private static final int KNOWN_PHASE_MASK = (1 << BoundaryPortContract.HydroCryoPhase.values().length) - 1;
    private static final int KNOWN_GRAIN_MASK = (1 << BoundaryPortContract.GrainClass.values().length) - 1;
    private static final int KNOWN_BASE_LEVEL_MASK = (1 << BoundaryPortContract.BaseLevelRegime.values().length) - 1;

    private V6MainChecker() {}

    public static FrozenSituationDomain generateAndVerifyDomain(
            V6WorldIdentity identity,
            V6ModuleRegistry registry,
            FrozenPreBatchTile preTile,
            int domainX,
            int domainZ
    ) {
        CheckerRuleRegistry.AuditReport lastReport = null;
        for (int attempt = 0; attempt < MAX_MAIN_ATTEMPTS; attempt++) {
            FrozenSituationDomain cand = V6MainGenerator.generateDomainCandidate(
                    identity, registry, preTile, domainX, domainZ, attempt);
            CheckerRuleRegistry.AuditReport report = auditDomain(cand, attempt);
            if (report.passed()) {
                return cand.withPassedAudit(report);
            }
            lastReport = report;
        }
        throw new IllegalStateException("V6 MainChecker vetoed Main-Batch domain (" + domainX + "," + domainZ
                + ") after " + MAX_MAIN_ATTEMPTS + " attempts: " + (lastReport != null ? lastReport.violations() : "unknown"));
    }

    /**
     * Audits a mesoscale {@link FrozenSituationDomain} across MC-01..MC-05 plus orthogonal module rules.
     */
    public static CheckerRuleRegistry.AuditReport auditDomain(FrozenSituationDomain domain, int attempt) {
        List<CheckerRuleRegistry.MainCheckRule<FrozenSituationDomain>> rules = new ArrayList<>();
        rules.add(V6MainChecker::checkMc01DomainPortTransitions);
        rules.add(V6MainChecker::checkMc02And05DomainContinuityAndBounds);
        rules.add(V6MainChecker::checkMc03And04DomainColumnsAndModuleRules);
        rules.add(V6MainChecker::checkMc01And02ProvedConnections);
        rules.add(V6FluvialGate::domain);
        return CheckerRuleRegistry.runMainChecks(attempt, domain, rules);
    }

    /**
     * Audits an individual column against universal MC-03..MC-05 + module-specific check rules.
     */
    public static CheckerRuleRegistry.AuditReport auditSingleColumn(
            V6ColumnProfile col,
            LithologyProvenanceVector expectedUpstreamProvenance,
            MacroLandformModule module
    ) {
        List<Violation> violations = new ArrayList<>();
        auditColumnInvariants(col, expectedUpstreamProvenance, module, violations);
        return violations.isEmpty()
                ? CheckerRuleRegistry.AuditReport.pass("MAIN_CHECKER_COLUMN", 0)
                : CheckerRuleRegistry.AuditReport.fail("MAIN_CHECKER_COLUMN", 0, violations);
    }

    /**
     * Fast 256-column gate executed before publishing a 16x16 chunk into Minecraft sections.
     */
    public static void requireValidChunkColumns(V6ColumnProfile[] columns256, MacroLandformModule module) {
        requireValidChunkColumns(columns256, module, null);
    }

    public static void requireValidChunkColumns(V6ColumnProfile[] columns256, MacroLandformModule module,
            UpstreamProvenanceQuery upstreamProvenance) {
        if (columns256 == null || columns256.length != 256) {
            throw new IllegalArgumentException("Expected 256 V6ColumnProfiles for 16x16 chunk");
        }
        List<Violation> violations = new ArrayList<>(0);
        if (columns256[0] == null) {
            throw new IllegalStateException("MC-05 veto: null chunk column at index 0");
        }
        int originX = columns256[0].worldX();
        int originZ = columns256[0].worldZ();
        for (int i = 0; i < 256; i++) {
            V6ColumnProfile col = columns256[i];
            if (col == null || col.worldX() != originX + i % 16 || col.worldZ() != originZ + i / 16) {
                throw new IllegalStateException("MC-05 veto: missing or misplaced chunk column at index " + i);
            }
            LithologyProvenanceVector expected = upstreamProvenance == null ? null
                    : upstreamProvenance.at(col.worldX(), col.worldZ());
            auditColumnInvariants(col, expected, module, violations);
            if (!violations.isEmpty()) {
                throw new IllegalStateException("V6 MainChecker vetoed chunk column at ("
                        + col.worldX() + "," + col.worldZ() + "): " + violations.getFirst());
            }
        }
        // MC-02: Verify standing water bodies inside the chunk have no artificial raised rim above waterSurfaceY
        // where natural neighbors share the same tarn basin, and adjacent water cells share level elevation.
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                V6ColumnProfile c = columns256[z * 16 + x];
                if (!c.hasStandingWater()) continue;
                if (x + 1 < 16) {
                    V6ColumnProfile east = columns256[z * 16 + (x + 1)];
                    if (connectedStandingWater(c, east) && c.waterSurfaceY() != east.waterSurfaceY()) {
                        throw new IllegalStateException("MC-02 veto: non-level standing water step between ("
                                + c.worldX() + "," + c.worldZ() + ") and east neighbor");
                    }
                }
                if (z + 1 < 16) {
                    V6ColumnProfile south = columns256[(z + 1) * 16 + x];
                    if (connectedStandingWater(c, south) && c.waterSurfaceY() != south.waterSurfaceY()) {
                        throw new IllegalStateException("MC-02 veto: non-level standing water step between ("
                                + c.worldX() + "," + c.worldZ() + ") and south neighbor");
                    }
                }
            }
        }
    }

    /**
     * Explicit MC-01 inter-situation / inter-module port transition check.
     */
    public static BoundaryPortContract.CompatibilityResult verifyPortAdjacency(
            BoundaryPortContract.PortState upstreamEmitted,
            BoundaryPortContract.PortAcceptanceSpec downstreamReceiver,
            double downstreamEntryElevationM,
            LithologyProvenanceVector downstreamObservedProvenance
    ) {
        if (!validPortState(upstreamEmitted) || !validAcceptance(downstreamReceiver)
                || !Double.isFinite(downstreamEntryElevationM)
                || (downstreamObservedProvenance != null && !validProvenance(downstreamObservedProvenance))) {
            return BoundaryPortContract.CompatibilityResult.veto(
                    "MC-01-INVALID-PORT-STATE", "Boundary transition contains invalid physical quantities or masks");
        }
        return BoundaryPortContract.verifyTransition(
                upstreamEmitted, downstreamReceiver, downstreamEntryElevationM, downstreamObservedProvenance);
    }

    private static void checkMc01DomainPortTransitions(FrozenSituationDomain domain, List<Violation> sink) {
        BoundaryPortContract.PortAcceptanceSpec systemAcceptance = domain.module().systemEntryAcceptance();
        for (int i = 0; i < FrozenSituationDomain.TOTAL_NODES; i++) {
            BoundaryPortContract.PortState emitted = domain.portAtNode(i);
            V6ColumnProfile col = domain.witnessColumnAtNode(i);
            int expectedX = domain.windowMinX() + (i % FrozenSituationDomain.GRID_DIM)
                    * FrozenSituationDomain.NODE_STEP_M + FrozenSituationDomain.NODE_STEP_M / 2;
            int expectedZ = domain.windowMinZ() + (i / FrozenSituationDomain.GRID_DIM)
                    * FrozenSituationDomain.NODE_STEP_M + FrozenSituationDomain.NODE_STEP_M / 2;
            if (col == null || emitted == null || domain.situationAtNode(i) == null) {
                sink.add(new Violation("MC-01-MISSING-NODE-WITNESS", domain.module().moduleId(), expectedX, expectedZ,
                        "Situation lattice must contain a column, situation identity and emitted port at every node",
                        AdjustmentDirective.FATAL_UNRECOVERABLE));
                return;
            }
            if (col.worldX() != expectedX || col.worldZ() != expectedZ
                    || !domain.situationAtNode(i).equals(col.situationId())
                    || !emitted.emitterId().equals(col.situationId())) {
                sink.add(new Violation("MC-01-NODE-IDENTITY-MISMATCH", col.situationId(), col.worldX(), col.worldZ(),
                        "Situation witness and emitted port do not identify the same lattice node",
                        AdjustmentDirective.FATAL_UNRECOVERABLE));
                return;
            }
            double observedElevationM = V6WorldIdentity.toTrueElevationMetres(
                    col.hasFlowingWater() ? col.waterSurfaceY() : col.solidOrIceTopY());
            var res = verifyPortAdjacency(emitted, systemAcceptance, observedElevationM, col.provenance());
            if (!res.compatible()) {
                sink.add(new Violation(res.rejectionCode(), col.situationId(), col.worldX(), col.worldZ(),
                        res.detail(), AdjustmentDirective.REPLACE_WITH_COMPATIBLE_TRANSITION));
                return;
            }
            if (Math.abs(emitted.grade().elevationM() - observedElevationM) > 1e-6) {
                sink.add(new Violation("MC-01-PORT-ELEVATION-MISMATCH", col.situationId(), col.worldX(), col.worldZ(),
                        "Emitted elevation " + emitted.grade().elevationM() + "m differs from realized column "
                                + observedElevationM + "m", AdjustmentDirective.FATAL_UNRECOVERABLE));
                return;
            }
        }
    }

    private static void checkMc02And05DomainContinuityAndBounds(FrozenSituationDomain domain, List<Violation> sink) {
        int dim = FrozenSituationDomain.GRID_DIM;
        for (int gz = 0; gz < dim; gz++) {
            for (int gx = 0; gx < dim; gx++) {
                V6ColumnProfile c = domain.witnessColumnAtNode(gz * dim + gx);
                if (c == null) return;
                if (gx + 1 < dim) {
                    V6ColumnProfile east = domain.witnessColumnAtNode(gz * dim + (gx + 1));
                    if (east == null) return;
                    // Over 32m node spacing, > 260m vertical jump (> 83 deg regional cliff wall across 32m) indicates tear
                    if (Math.abs(c.bedrockTopY() - east.bedrockTopY()) > 260) {
                        sink.add(new Violation("MC-02-SEAM-DISCONTINUITY", c.situationId(), c.worldX(), c.worldZ(),
                                "Excessive 32m east bedrock tear: " + Math.abs(c.bedrockTopY() - east.bedrockTopY()) + "m",
                                AdjustmentDirective.RELAX_RELIEF_AMPLITUDE));
                        return;
                    }
                }
                if (gz + 1 < dim) {
                    V6ColumnProfile south = domain.witnessColumnAtNode((gz + 1) * dim + gx);
                    if (south == null) return;
                    if (Math.abs(c.bedrockTopY() - south.bedrockTopY()) > 260) {
                        sink.add(new Violation("MC-02-SEAM-DISCONTINUITY", c.situationId(), c.worldX(), c.worldZ(),
                                "Excessive 32m south bedrock tear: " + Math.abs(c.bedrockTopY() - south.bedrockTopY()) + "m",
                                AdjustmentDirective.RELAX_RELIEF_AMPLITUDE));
                        return;
                    }
                }
            }
        }
    }

    private static void checkMc03And04DomainColumnsAndModuleRules(FrozenSituationDomain domain, List<Violation> sink) {
        MacroLandformModule mod = domain.module();
        for (int i = 0; i < FrozenSituationDomain.TOTAL_NODES; i++) {
            V6ColumnProfile col = domain.witnessColumnAtNode(i);
            BoundaryPortContract.PortState port = domain.portAtNode(i);
            if (col == null || port == null) return;
            LithologyProvenanceVector independentlyExpected = domain.synthesizer().expectedUpstreamProvenance(
                    domain.fieldBus(), col.worldX(), col.worldZ());
            LithologyProvenanceVector allowed = independentlyExpected == null
                    ? port.cargo().provenance() : independentlyExpected;
            if (independentlyExpected != null && (!validProvenance(independentlyExpected)
                    || !validProvenance(port.cargo().provenance())
                    || port.cargo().provenance().hasUnexplainedForeignLithology(independentlyExpected, 0.03))) {
                sink.add(new Violation("MC-04-FOREIGN-LITHOLOGY-PROVENANCE", col.situationId(), col.worldX(), col.worldZ(),
                        "Emitted cargo contains rock species absent from the independent upstream field evidence",
                        AdjustmentDirective.FATAL_UNRECOVERABLE));
                return;
            }
            auditColumnInvariants(col, allowed, mod, sink);
            if (!sink.isEmpty()) return;
            double expectedHeatFlux = domain.fieldBus().geothermalAt(col.worldX(), col.worldZ()).heatFluxMwM2();
            if (!Double.isFinite(expectedHeatFlux) || Math.abs(col.geothermalFluxMwM2() - expectedHeatFlux) > 1e-6) {
                sink.add(new Violation("MC-03-FOUNDATION-GEOTHERMAL-MISMATCH", col.situationId(), col.worldX(), col.worldZ(),
                        "Column geothermal forcing differs from frozen foundation field",
                        AdjustmentDirective.FATAL_UNRECOVERABLE));
                return;
            }
        }
    }

    private static void checkMc01And02ProvedConnections(FrozenSituationDomain domain, List<Violation> sink) {
        int maxX = domain.windowMinX() + FrozenSituationDomain.GRID_DIM * FrozenSituationDomain.NODE_STEP_M;
        int maxZ = domain.windowMinZ() + FrozenSituationDomain.GRID_DIM * FrozenSituationDomain.NODE_STEP_M;
        List<MacroLandformModule.BoundaryConnection> connections = domain.synthesizer().auditConnections(
                domain.fieldBus(), domain.windowMinX(), domain.windowMinZ(), maxX, maxZ, domain.acceptedAttempt());
        for (MacroLandformModule.BoundaryConnection connection : connections) {
            V6ColumnProfile source = domain.synthesizeColumnAt(connection.sourceX(), connection.sourceZ());
            V6ColumnProfile target = domain.synthesizeColumnAt(connection.targetX(), connection.targetZ());
            if (connection.sourceX() < domain.windowMinX() || connection.sourceX() >= maxX
                    || connection.sourceZ() < domain.windowMinZ() || connection.sourceZ() >= maxZ
                    || source.worldX() != connection.sourceX() || source.worldZ() != connection.sourceZ()
                    || target.worldX() != connection.targetX() || target.worldZ() != connection.targetZ()) {
                sink.add(connectionViolation(connection, "MC-01-CONNECTION-IDENTITY-MISMATCH",
                        "Proved connection endpoints do not identify the requested synthesis window"));
                return;
            }
            auditColumnInvariants(source, connection.expectedSourceProvenance(), domain.module(), sink);
            if (!sink.isEmpty()) return;
            auditColumnInvariants(target, connection.expectedTargetProvenance(), domain.module(), sink);
            if (!sink.isEmpty()) return;
            if (!source.hasFlowingWater() || !target.hasFlowingWater()
                    || source.bedrockTopY() != connection.sourceFloorY()
                    || target.bedrockTopY() != connection.targetFloorY()
                    || source.solidOrIceTopY() != connection.sourceFloorY()
                    || target.solidOrIceTopY() != connection.targetFloorY()
                    || (long) source.waterSurfaceY() != (long) connection.sourceFloorY() + 1
                    || (long) target.waterSurfaceY() != (long) connection.targetFloorY() + 1) {
                sink.add(connectionViolation(connection, "MC-02-CONNECTION-WITNESS-MISMATCH",
                        "Actual flowing channel endpoints differ from their proved floor and water surfaces"));
                return;
            }
            double length = Math.hypot((double) connection.targetX() - connection.sourceX(),
                    (double) connection.targetZ() - connection.sourceZ());
            double drop = (double) source.waterSurfaceY() - target.waterSurfaceY();
            double actualGrade = drop / length;
            BoundaryPortContract.PortState emitted = connection.emitted();
            if (!(length > 0.0) || !(drop > 0.0) || !validPortState(emitted)
                    || Math.abs(emitted.grade().elevationM()
                            - V6WorldIdentity.toTrueElevationMetres(source.waterSurfaceY())) > 1e-6
                    || Math.abs(emitted.grade().longitudinalSlope() - actualGrade) > 1e-9) {
                sink.add(connectionViolation(connection, "MC-01-CONNECTION-REVERSE-POTENTIAL",
                        "Directed connection must descend and its port must match the actual hydraulic grade"));
                return;
            }
            if (!sameProvenance(source.provenance(), connection.expectedSourceProvenance())
                    || !sameProvenance(emitted.cargo().provenance(), connection.expectedSourceProvenance())
                    || (!connection.boundaryOutlet()
                            && !sameProvenance(target.provenance(), connection.expectedTargetProvenance()))) {
                sink.add(connectionViolation(connection, "MC-04-CONNECTION-CARGO-MISMATCH",
                        "Actual endpoint material and emitted cargo differ from the proved local source ledger"));
                return;
            }
            // The target proof includes its own local contributions. External incoming cargo remains unknown.
            var transition = verifyPortAdjacency(emitted, connection.receiver(),
                    V6WorldIdentity.toTrueElevationMetres(target.waterSurfaceY()), null);
            if (!transition.compatible()) {
                sink.add(connectionViolation(connection, transition.rejectionCode(), transition.detail()));
                return;
            }
        }
    }

    private static Violation connectionViolation(MacroLandformModule.BoundaryConnection connection,
            String code, String detail) {
        return new Violation(code, connection.connectionId(), connection.sourceX(), connection.sourceZ(), detail,
                AdjustmentDirective.FATAL_UNRECOVERABLE);
    }

    private static void auditColumnInvariants(
            V6ColumnProfile col,
            LithologyProvenanceVector allowedUpstreamProvenance,
            MacroLandformModule module,
            List<Violation> sink
    ) {
        if (module != null && (!module.moduleId().equals(col.moduleId())
                || !module.declaredSituationIds().contains(col.situationId()))) {
            sink.add(new Violation("MC-01-COLUMN-MODULE-MISMATCH", col.situationId(), col.worldX(), col.worldZ(),
                    "Column module or situation was not declared by the selected landform module",
                    AdjustmentDirective.FATAL_UNRECOVERABLE));
            return;
        }
        if (!Double.isFinite(col.localSlopeTan()) || col.localSlopeTan() < 0.0
                || !Double.isFinite(col.geothermalFluxMwM2()) || col.geothermalFluxMwM2() < 0.0
                || ((col.icePhase() == V6ColumnProfile.IcePhase.NONE) != (col.iceThicknessBlocks() == 0))) {
            sink.add(new Violation("MC-03-INVALID-COLUMN-PHYSICS", col.situationId(), col.worldX(), col.worldZ(),
                    "Column has non-finite or negative physical fields, or inconsistent ice phase/thickness",
                    AdjustmentDirective.FATAL_UNRECOVERABLE));
            return;
        }
        if (!validProvenance(col.provenance())
                || (allowedUpstreamProvenance != null && !validProvenance(allowedUpstreamProvenance))) {
            sink.add(new Violation("MC-04-INVALID-PROVENANCE", col.situationId(), col.worldX(), col.worldZ(),
                    "Provenance must contain finite normalized non-negative rock fractions",
                    AdjustmentDirective.FATAL_UNRECOVERABLE));
            return;
        }
        long solidTop = (long) col.bedrockTopY() + col.depositThicknessBlocks() + col.erraticClastBlocks()
                + (col.icePhase() == V6ColumnProfile.IcePhase.NONE ? 0 : col.iceThicknessBlocks());
        long actualTop = col.waterSurfaceY() != V6ColumnProfile.NO_WATER && col.waterSurfaceY() > solidTop
                ? col.waterSurfaceY() : solidTop + col.snowBlocks() + (col.snowLayers() > 0 ? 1 : 0)
                + (col.plant()==V6ColumnProfile.Plant.NONE ? 0 : 1);
        // MC-05: 8192 Tall-world carrier & [-1500, 4000] natural envelope hard guard
        if (col.bedrockTopY() < TallWorldSpec.NATURAL_MIN_Y
                || solidTop < col.bedrockTopY()
                || actualTop > TallWorldSpec.NATURAL_MAX_Y) {
            sink.add(new Violation(
                    "MC-05-NATURAL-ENVELOPE-BOUNDS",
                    col.situationId(),
                    col.worldX(),
                    col.worldZ(),
                    "Column [bedrock=" + col.bedrockTopY() + ", top=" + col.topY()
                            + "] violates V6 natural envelope [-1500, 4000]",
                    AdjustmentDirective.FATAL_UNRECOVERABLE
            ));
            return;
        }

        if (allowedUpstreamProvenance != null
                && col.provenance().hasUnexplainedForeignLithology(allowedUpstreamProvenance, 0.03)) {
            sink.add(new Violation("MC-04-FOREIGN-LITHOLOGY-PROVENANCE", col.situationId(), col.worldX(), col.worldZ(),
                    "Column provenance contains rock species absent from the independently emitted upstream cargo",
                    AdjustmentDirective.FATAL_UNRECOVERABLE));
            return;
        }

        // MC-04a: Clast provenance conservation — erratic/moraine boulder rock MUST exist in upstream provenance
        if (col.erraticClastBlocks() > 0 && col.erraticClastRock() != null && allowedUpstreamProvenance != null) {
            if (allowedUpstreamProvenance.fraction(col.erraticClastRock()) <= 1e-6) {
                sink.add(new Violation(
                        "MC-04-FOREIGN-ERRATIC-CLAST",
                        col.situationId(),
                        col.worldX(),
                        col.worldZ(),
                        "Foreign clast " + col.erraticClastRock().blockId()
                                + " has 0% upstream catchment provenance (" + allowedUpstreamProvenance.summaryTop3() + ")",
                        AdjustmentDirective.FATAL_UNRECOVERABLE
                ));
                return;
            }
        }

        // MC-04b: Gravity-falling deposit stability (TALUS_BRECCIA / ALLUVIAL_GRAVEL must sit on solid bedrock, never cavity)
        if (col.depositThicknessBlocks() > 0 && col.depositType() != null && col.depositType().gravityFalling()) {
            if (col.subglacialCavityBlocks() > 0 || col.icePhase() == V6ColumnProfile.IcePhase.DEBRIS_MANTLED_ICE_CORE) {
                sink.add(new Violation(
                        "MC-04-UNSUPPORTED-FALLING-DEPOSIT",
                        col.situationId(),
                        col.worldX(),
                        col.worldZ(),
                        "Gravity-falling deposit " + col.depositType().blockId() + " placed over ice or cavity",
                        AdjustmentDirective.FATAL_UNRECOVERABLE
                ));
                return;
            }
        }

        // Module-contributed orthogonal rules (e.g. MC-03 alpine geothermal vs cold ice check)
        if (module != null) {
            for (var rule : module.moduleColumnCheckRules()) {
                rule.audit(col, sink);
                if (!sink.isEmpty()) return;
            }
        }
    }

    private static boolean validPortState(BoundaryPortContract.PortState state) {
        return state != null && !state.emitterId().isBlank()
                && Double.isFinite(state.grade().elevationM())
                && Double.isFinite(state.grade().longitudinalSlope()) && state.grade().longitudinalSlope() >= 0.0
                && Double.isFinite(state.grade().crossFloorWidthM()) && state.grade().crossFloorWidthM() > 0.0
                && Double.isFinite(state.phase().specificDischargeM2S()) && state.phase().specificDischargeM2S() >= 0.0
                && (state.phase().supplyGrade()==-1 || state.phase().supplyGrade()>=0
                && state.phase().supplyGrade()<=4 && state.phase().specificDischargeM2S()==0)
                && validMask(state.phase().phaseMask(), KNOWN_PHASE_MASK)
                && validMask(state.cargo().grainMask(), KNOWN_GRAIN_MASK)
                && validProvenance(state.cargo().provenance());
    }

    private static boolean connectedStandingWater(V6ColumnProfile a, V6ColumnProfile b) {
        return b.hasStandingWater()
                && Math.max((long) a.solidOrIceTopY() + 1, (long) b.solidOrIceTopY() + 1)
                <= Math.min(a.waterSurfaceY(), b.waterSurfaceY());
    }

    private static boolean validAcceptance(BoundaryPortContract.PortAcceptanceSpec spec) {
        return spec != null && !spec.receiverId().isBlank()
                && Double.isFinite(spec.minIncomingSlope()) && spec.minIncomingSlope() >= 0.0
                && Double.isFinite(spec.maxIncomingSlope()) && spec.maxIncomingSlope() >= spec.minIncomingSlope()
                && Double.isFinite(spec.maxAllowedElevationDropM()) && spec.maxAllowedElevationDropM() >= 0.0
                && validMask(spec.acceptedPhaseMask(), KNOWN_PHASE_MASK)
                && validMask(spec.acceptedGrainMask(), KNOWN_GRAIN_MASK)
                && validMask(spec.acceptedUpstreamBaseLevelMask(), KNOWN_BASE_LEVEL_MASK);
    }

    private static boolean validMask(int mask, int knownMask) {
        return mask != 0 && (mask & ~knownMask) == 0;
    }

    private static boolean validProvenance(LithologyProvenanceVector provenance) {
        double sum = 0.0;
        for (ScientificRockType rock : ROCK_TYPES) {
            double fraction = provenance.fraction(rock);
            if (!Double.isFinite(fraction) || fraction < 0.0 || fraction > 1.0) return false;
            sum += fraction;
        }
        return Math.abs(sum - 1.0) <= 1e-9;
    }

    private static boolean sameProvenance(LithologyProvenanceVector a, LithologyProvenanceVector b) {
        if (b == null || !validProvenance(a) || !validProvenance(b)) return false;
        for (ScientificRockType rock : ROCK_TYPES) {
            if (Math.abs(a.fraction(rock) - b.fraction(rock)) > 1e-9) return false;
        }
        return true;
    }
}
