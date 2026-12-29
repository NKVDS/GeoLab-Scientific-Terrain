package com.geolab.worldgen.v6;

import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import com.geolab.worldgen.v6.spi.BoundaryPortContract;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.BaseLevelRegime;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.ElevationGradePort;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.GrainClass;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.HydroCryoPhase;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.HydroCryoPhasePort;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.PortAcceptanceSpec;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.PortState;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.SedimentCargoPort;
import com.geolab.worldgen.v6.spi.CausalDomainEnvelope;
import com.geolab.worldgen.v6.spi.CompiledJudgmentTree;
import com.geolab.worldgen.v6.spi.CompiledJudgmentTree.GuardedRule;
import com.geolab.worldgen.v6.spi.ContactTransitionOperators;
import com.geolab.worldgen.v6.spi.FieldKey;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import com.geolab.worldgen.v6.spi.LithologyProvenanceVector;
import com.geolab.worldgen.v6.spi.MacroLandformModule;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.util.List;

/**
 * M0 Verification Suite: Lossless O(1) Modular SPI, FoundationFieldBus derived channels,
 * CompiledJudgmentTree priority & C2 soft thresholds, BoundaryPortContract anti-collage physical grammar,
 * and Mode-A module registration bitwise isolation.
 */
public final class V6ModularSpiAndJudgmentTreeTest {
    private static int checks;

    public static void main(String[] args) {
        verifyFoundationFieldBusDerivedChannels();
        verifyCompiledJudgmentTreePriorityAndSoftBlending();
        verifyBoundaryPortAntiCollagePhysicalGrammar();
        verifyContactTransitionOperators();
        verifyLosslessO1ModuleMountBitwiseIsolation();
        System.out.println("V6_M0_SPI_OK checks=" + checks);
    }

    private static void verifyFoundationFieldBusDerivedChannels() {
        V6ModuleRegistry reg = new V6ModuleRegistry().register(new GlaciatedAlpineModule());
        V6WorldIdentity id = V6ClimateDraftSpec.DEFAULT.resolveIdentity(20260601L, reg);
        V6PipelineEngine engine = new V6PipelineEngine(id, reg);
        FoundationFieldBus bus = engine.fieldBusForBlock(256, -512);

        var crustDirect = bus.crustAt(256, -512);
        var crustViaKey = bus.query2D(FoundationFieldBus.CRUST, 256, -512);
        check(crustDirect.equals(crustViaKey), "Primary CRUST FieldKey must match direct crustAt query");

        // Pure-function derived channel added by a hypothetical karst/periglacial module with zero edits to core storage
        FieldKey<Double> frostShatterPotential = FieldKey.derived(
                "geolab:test_frost_shatter_index",
                Double.class,
                q -> {
                    var climate = q.bus().climateAt(q.worldX(), q.worldZ());
                    var litho = q.bus().lithologyAt(q.worldX(), q.elevationM(), q.worldZ());
                    double localTemp = climate.meanSeaLevelTempC() - climate.lapseRateCPerM() * q.elevationM();
                    double freezeThawWindow = Math.max(0.0, 1.0 - Math.abs(localTemp + 2.0) / 8.0);
                    return freezeThawWindow * (220.0 / Math.max(40.0, litho.ucsMpa()));
                }
        );
        double val1 = bus.query3D(frostShatterPotential, 256, 2800, -512);
        double val2 = bus.query3D(frostShatterPotential, 256, 2800, -512);
        check(Double.isFinite(val1) && val1 >= 0.0 && Double.compare(val1, val2) == 0,
                "Derived pure-function FieldKey must evaluate deterministically without mutating FoundationFieldBus");
    }

    private static void verifyCompiledJudgmentTreePriorityAndSoftBlending() {
        record SampleCtx(double margin, boolean rareHydrothermalEdge, boolean caprockEdge) {}

        var leafRare = CompiledJudgmentTree.<SampleCtx, String>leaf("RARE_HYDROTHERMAL", "geothermal_collapse");
        var leafCap = CompiledJudgmentTree.<SampleCtx, String>leaf("RARE_CAPROCK", "broad_cap");
        var leafHigh = CompiledJudgmentTree.<SampleCtx, String>leaf("GENERAL_HIGH", "active_glacier");
        var leafLow = CompiledJudgmentTree.<SampleCtx, String>leaf("GENERAL_LOW", "u_trough");

        var softBranch = CompiledJudgmentTree.softThresholdBranch(
                "ELA_SPLIT",
                SampleCtx::margin,
                20.0,
                leafHigh,
                leafLow
        );

        var root = CompiledJudgmentTree.priorityGroup(
                "ROOT_PRIORITY",
                List.of(
                        new GuardedRule<>("GUARD_CAP", 50, SampleCtx::caprockEdge, leafCap),
                        new GuardedRule<>("GUARD_HYDRO", 100, SampleCtx::rareHydrothermalEdge, leafRare)
                ),
                softBranch
        );

        CompiledJudgmentTree<SampleCtx, String> tree = new CompiledJudgmentTree<>("test:tree", root);
        check(tree.leafRuleIds().size() == 4, "Judgment tree must index all 4 leaf rule IDs");

        // Higher specificityPriority (100 > 50) must win regardless of list insertion order
        check("geothermal_collapse".equals(tree.evaluatePayload(new SampleCtx(100.0, true, true))),
                "Higher specificityPriority guard must override lower priority guard");
        check("broad_cap".equals(tree.evaluatePayload(new SampleCtx(100.0, false, true))),
                "Lower priority guard must trigger when higher guard is false");

        // Soft threshold C2 transition check
        var exactZero = tree.evaluate(new SampleCtx(0.0, false, false));
        check(exactZero.isBlended() && Math.abs(exactZero.blendToSecondary() - 0.5) < 1e-9,
                "Soft threshold at margin=0 must yield 0.5 C2 blend weight");

        var insideBand = tree.evaluate(new SampleCtx(10.0, false, false));
        check(insideBand.isBlended() && insideBand.blendToSecondary() > 0.05 && insideBand.blendToSecondary() < 0.45,
                "Soft threshold inside halfBand must yield smooth intermediate blend weight");

        var outsideBand = tree.evaluate(new SampleCtx(25.0, false, false));
        check(!outsideBand.isBlended() && outsideBand.blendToSecondary() == 0.0,
                "Soft threshold outside halfBand must yield crisp 0.0 blend weight");
    }

    private static void verifyBoundaryPortAntiCollagePhysicalGrammar() {
        LithologyProvenanceVector graniteProv = LithologyProvenanceVector.single(ScientificRockType.GRANITE);
        LithologyProvenanceVector basaltProv = LithologyProvenanceVector.single(ScientificRockType.BASALT);

        // Active glacial trough / glacier port state
        PortState glacialTroughOut = new PortState(
                "geolab:alpine/active_valley_glacier_trunk",
                new ElevationGradePort(2450.0, 0.085, 220.0),
                new HydroCryoPhasePort(BoundaryPortContract.maskOf(HydroCryoPhase.SOLID_ACTIVE_ICE), 1.8),
                new SedimentCargoPort(BoundaryPortContract.maskOf(GrainClass.DIAMICTON_TILL), graniteProv),
                BaseLevelRegime.GLACIAL_VALLEY_FLOOR
        );

        // Hypothetical river delta receiver specification (zero hardcoded alpine class names!)
        PortAcceptanceSpec riverDeltaSpec = new PortAcceptanceSpec(
                "geolab:delta/estuarine_distributary_plain",
                0.00005,
                0.004,
                15.0,
                BoundaryPortContract.maskOf(HydroCryoPhase.LOWLAND_ALLUVIAL_RIVER),
                BoundaryPortContract.maskOf(GrainClass.FINE_SUSPENDED_SILT_CLAY, GrainClass.MEDIUM_ALLUVIAL_SAND),
                BoundaryPortContract.maskOf(BaseLevelRegime.LOW_GRADIENT_ALLUVIAL_PLAIN, BaseLevelRegime.MARINE_OR_DELTAIC_BASE_LEVEL)
        );

        var collageRes = BoundaryPortContract.verifyTransition(glacialTroughOut, riverDeltaSpec, 5.0, graniteProv);
        check(!collageRes.compatible(), "BoundaryPortContract MUST physically veto river delta adjacent to glacial trough");

        // Compatible proglacial moraine -> outwash transition
        PortState moraineOut = new PortState(
                "geolab:alpine/terminal_and_recessional_moraine_loops",
                new ElevationGradePort(1920.0, 0.035, 260.0),
                new HydroCryoPhasePort(BoundaryPortContract.maskOf(HydroCryoPhase.COLD_CHANNEL_RUNOFF), 1.2),
                new SedimentCargoPort(BoundaryPortContract.maskOf(GrainClass.COARSE_BRAIDED_GRAVEL), graniteProv),
                BaseLevelRegime.PIEDMONT_TRANSITION_BREAK
        );
        PortAcceptanceSpec outwashSpec = new PortAcceptanceSpec(
                "geolab:alpine/proglacial_braided_outwash_head",
                0.008,
                0.15,
                120.0,
                BoundaryPortContract.maskOf(HydroCryoPhase.COLD_CHANNEL_RUNOFF),
                BoundaryPortContract.maskOf(GrainClass.COARSE_BRAIDED_GRAVEL, GrainClass.DIAMICTON_TILL),
                BoundaryPortContract.maskOf(BaseLevelRegime.GLACIAL_VALLEY_FLOOR, BaseLevelRegime.PIEDMONT_TRANSITION_BREAK)
        );

        var validRes = BoundaryPortContract.verifyTransition(moraineOut, outwashSpec, 1895.0, graniteProv);
        check(validRes.compatible(), "Compatible moraine -> proglacial outwash transition must pass");

        // Uphill reverse-flow rejection
        var reverseRes = BoundaryPortContract.verifyTransition(moraineOut, outwashSpec, 1940.0, graniteProv);
        check(!reverseRes.compatible() && "MC-01-REVERSE-POTENTIAL".equals(reverseRes.rejectionCode()),
                "Uphill transition must be vetoed with MC-01-REVERSE-POTENTIAL");

        // Foreign provenance clast rejection
        var foreignRes = BoundaryPortContract.verifyTransition(moraineOut, outwashSpec, 1895.0, basaltProv);
        check(!foreignRes.compatible() && "MC-04-FOREIGN-LITHOLOGY-PROVENANCE".equals(foreignRes.rejectionCode()),
                "Foreign basalt downstream of pure granite catchment must be vetoed with MC-04");
    }

    private static void verifyContactTransitionOperators() {
        double talusAtWall = ContactTransitionOperators.talusReposeElevationM(2000.0, 2120.0, 0.0, 34.0);
        double talusMid = ContactTransitionOperators.talusReposeElevationM(2000.0, 2120.0, 60.0, 34.0);
        double talusFar = ContactTransitionOperators.talusReposeElevationM(2000.0, 2120.0, 400.0, 34.0);
        check(Math.abs(talusAtWall - 2120.0) < 1e-6 && talusMid > 2000.0 && talusMid < 2120.0 && Math.abs(talusFar - 2000.0) < 1e-6,
                "Talus angle-of-repose wedge must descend monotonically and flare smoothly onto valley floor");

        double snout0 = ContactTransitionOperators.ablationSnoutIceThicknessM(80.0, 0.0);
        double snoutMid = ContactTransitionOperators.ablationSnoutIceThicknessM(80.0, 0.5);
        double snoutEnd = ContactTransitionOperators.ablationSnoutIceThicknessM(80.0, 1.0);
        check(Math.abs(snout0 - 80.0) < 1e-6 && snoutMid > 10.0 && snoutMid < 70.0 && snoutEnd == 0.0,
                "Sneddon/Nye snout ablation operator must taper smoothly to 0m at terminus");
    }

    private static void verifyLosslessO1ModuleMountBitwiseIsolation() {
        V6ModuleRegistry singleReg = new V6ModuleRegistry().register(new GlaciatedAlpineModule());
        V6WorldIdentity idBefore = V6ClimateDraftSpec.DEFAULT.resolveIdentity(8848L, singleReg);
        V6PipelineEngine engineBefore = new V6PipelineEngine(idBefore, singleReg);
        V6ColumnProfile colA = engineBefore.projectColumn(120, -340);
        V6ColumnProfile colB = engineBefore.projectColumn(-640, 890);

        // Dynamically mount a 2nd independent landform module with ZERO edits to GlaciatedAlpineModule
        MacroLandformModule dummyDeltaModule = new MacroLandformModule() {
            @Override public String moduleId() { return "geolab:alluvial_river_delta"; }
            @Override public String displayNameZh() { return "冲积河口三角洲测试模块"; }
            @Override public String displayNameEn() { return "Alluvial River Delta Test Module"; }
            @Override public CausalDomainEnvelope designatedEnvelopeFor(String t, String m, String s) {
                return new CausalDomainEnvelope(moduleId(), t, 28.0, 35.0, -20.0, 80.0, -15.0, 120.0, 4500.0, false);
            }
            @Override public double macroSuitabilityScore(FoundationFieldBus bus, int wx, int wz) {
                return bus.crustAt(wx, wz).isostaticBaseElevationM() < 120.0 ? 0.95 : 0.0;
            }
            @Override public PortAcceptanceSpec systemEntryAcceptance() {
                return new PortAcceptanceSpec(moduleId(), 0.0, 0.005, 15.0,
                        BoundaryPortContract.maskOf(HydroCryoPhase.LOWLAND_ALLUVIAL_RIVER),
                        BoundaryPortContract.maskOf(GrainClass.FINE_SUSPENDED_SILT_CLAY),
                        BoundaryPortContract.maskOf(BaseLevelRegime.LOW_GRADIENT_ALLUVIAL_PLAIN));
            }
            @Override public List<String> declaredSituationIds() {
                return List.of("geolab:delta/distributary_channel");
            }
            @Override public DomainSynthesizer createSynthesizer(V6WorldIdentity worldId) {
                throw new UnsupportedOperationException("Never invoked in Mode-A alpine world");
            }
        };

        V6ModuleRegistry dualReg = new V6ModuleRegistry()
                .register(new GlaciatedAlpineModule())
                .register(dummyDeltaModule);
        V6WorldIdentity idAfter = V6ClimateDraftSpec.DEFAULT.resolveIdentity(8848L, dualReg);
        check(idBefore.equals(idAfter) && idBefore.moduleManifestHash().equals(idAfter.moduleManifestHash()),
                "Mode-A manifest hash and V6WorldIdentity must stay bitwise identical when mounting a 2nd module");

        V6PipelineEngine engineAfter = new V6PipelineEngine(idAfter, dualReg);
        check(colA.equals(engineAfter.projectColumn(120, -340)),
                "Mode-A synthesized column (120,-340) must remain bitwise identical after mounting 2nd module");
        check(colB.equals(engineAfter.projectColumn(-640, 890)),
                "Mode-A synthesized column (-640,890) must remain bitwise identical after mounting 2nd module");
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
