package com.geolab.worldgen.v6;

import com.geolab.worldgen.geology.ScientificDepositType;
import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.mainbatch.FrozenSituationDomain;
import com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor;
import com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor.SkeletonSample;
import com.geolab.worldgen.v6.mainbatch.V6MainChecker;
import com.geolab.worldgen.v6.modules.alpine.AlpineSituation;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule.AlpinePointContext;
import com.geolab.worldgen.v6.spi.BoundaryPortContract;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.BaseLevelRegime;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.GrainClass;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.HydroCryoPhase;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.PortAcceptanceSpec;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.PortState;
import com.geolab.worldgen.v6.spi.CheckerRuleRegistry;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import com.geolab.worldgen.v6.spi.LithologyProvenanceVector;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.spi.V6ColumnProfile.IcePhase;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * M2 Verification Suite: Phase-1 Glaciated Alpine System ({@code geolab:glaciated_alpine}) 24 situations
 * across 6 subsystems, single-pass 3D continuous parametric synthesis, kilometre-scale unflattened relief,
 * wall-free tarn hydrology, upstream clast provenance conservation, MainChecker (MC-01..MC-05) negative
 * vetoes, and multi-threaded cross-seam bitwise determinism.
 */
public final class V6AlpineMainBatchVerificationTest {
    private static int checks;

    public static void main(String[] args) throws Exception {
        GlaciatedAlpineModule alpine = new GlaciatedAlpineModule();
        V6ModuleRegistry reg = new V6ModuleRegistry().register(alpine);

        verifyAll24JudgmentTreeLeavesReachable(alpine);
        verifyLiveMultiClimateSubsystemsReliefProvenanceAndTarns(alpine, reg);
        verifyMainCheckerNegativeVetoes(alpine, reg);
        verifyMultiThreadedCrossSeamBitwiseDeterminism(reg);
        System.out.println("V6_M2_MAINBATCH_OK checks=" + checks);
    }

    private static void verifyAll24JudgmentTreeLeavesReachable(GlaciatedAlpineModule alpine) {
        check(AlpineSituation.ROOT_COUNT == 24, "Expected 24 original AlpineSituation roots");
        check(alpine.declaredSituationIds().size() == AlpineSituation.values().length,
                "The module must declare every root and every regional refinement");
        var tree = GlaciatedAlpineModule.situationTree();
        check(tree.leafRuleIds().size() == 24,
                "Alpine Situation Judgment Tree must contain 24 distinct leaf rule IDs, got=" + tree.leafRuleIds().size());

        EnumSet<AlpineSituation> hit = EnumSet.noneOf(AlpineSituation.class);
        // Probe canonical physical contexts covering all 24 leaves in the compiled judgment tree
        hit.add(tree.evaluatePayload(ctx(20.0, 0.2, 0.1, 0.1, 0.1, 0.05, 0.0, 2, 12.0, 190.0, 45.0, 0.3, 0.3, 65.0, 10.0, ScientificRockType.QUARTZITE, 3600, 3500)));
        hit.add(tree.evaluatePayload(ctx(20.0, 0.2, 0.1, 0.1, 0.1, 0.05, 0.0, 4, 35.0, 225.0, 75.0, 0.3, 0.7, 65.0, 10.0, ScientificRockType.GRANITE, 3800, 3400)));
        hit.add(tree.evaluatePayload(ctx(20.0, 0.2, 0.1, 0.1, 0.1, 0.05, 0.0, 4, 35.0, 160.0, 50.0, 0.75, 0.7, 65.0, 10.0, ScientificRockType.GNEISS, 3800, 3400)));
        hit.add(tree.evaluatePayload(ctx(20.0, 0.2, 0.1, 0.1, 0.1, 0.05, 0.0, 4, 35.0, 90.0, 50.0, 0.3, 0.7, 65.0, 10.0, ScientificRockType.SLATE, 3700, 3400)));
        hit.add(tree.evaluatePayload(ctx(20.0, 0.2, 0.1, 0.1, 0.1, 0.05, 0.0, 4, 35.0, 160.0, 50.0, 0.3, 0.7, 65.0, 10.0, ScientificRockType.GNEISS, 3800, 3400)));

        hit.add(tree.evaluatePayload(ctx(90.0, 0.75, 0.65, 0.1, 0.1, 0.05, 0.0, 4, 35.0, 160.0, 50.0, 0.3, 0.6, 65.0, 10.0, ScientificRockType.GNEISS, 3550, 3400)));
        hit.add(tree.evaluatePayload(ctx(90.0, 0.75, 0.20, 0.1, 0.1, 0.05, 0.0, 4, 35.0, 160.0, 50.0, 0.30, 0.6, 65.0, 10.0, ScientificRockType.GNEISS, 3600, 3400)));
        hit.add(tree.evaluatePayload(ctx(90.0, 0.75, 0.20, 0.1, 0.1, 0.05, 0.0, 4, 35.0, 160.0, 50.0, 0.75, 0.6, 65.0, 10.0, ScientificRockType.GNEISS, 3600, 3400)));

        hit.add(tree.evaluatePayload(ctx(110.0, 0.2, 0.1, 0.75, 0.2, 0.10, 0.60, 4, 35.0, 160.0, 50.0, 0.3, 0.6, 65.0, 10.0, ScientificRockType.GNEISS, 3550, 3400)));
        hit.add(tree.evaluatePayload(ctx(150.0, 0.2, 0.1, 0.75, 0.2, 0.10, 0.10, 4, 35.0, 160.0, 50.0, 0.3, 0.6, 65.0, 10.0, ScientificRockType.GNEISS, 3550, 3400)));
        hit.add(tree.evaluatePayload(ctx(150.0, 0.2, 0.1, 0.75, 0.2, 0.10, 0.10, 4, 35.0, 110.0, 50.0, 0.3, 0.5, 65.0, 10.0, ScientificRockType.LIMESTONE, 3200, 3400)));
        hit.add(tree.evaluatePayload(ctx(150.0, 0.2, 0.1, 0.75, 0.2, 0.10, 0.10, 4, 35.0, 170.0, 50.0, 0.3, 0.5, 65.0, 10.0, ScientificRockType.GRANITE, 3200, 3400)));

        hit.add(tree.evaluatePayload(ctx(180.0, 0.1, 0.0, 0.1, 0.2, 0.45, 0.1, 4, 35.0, 160.0, 50.0, 0.3, 0.5, 130.0, 10.0, ScientificRockType.GNEISS, 3200, 3400)));
        hit.add(tree.evaluatePayload(ctx(180.0, 0.1, 0.0, 0.1, 0.2, 0.45, 0.1, 4, 35.0, 160.0, 50.0, 0.3, 0.4, 65.0, -40.0, ScientificRockType.GNEISS, 3300, 3400)));
        hit.add(tree.evaluatePayload(ctx(180.0, 0.1, 0.0, 0.1, 0.2, 0.35, 0.1, 4, 35.0, 170.0, 50.0, 0.3, 0.5, 65.0, 10.0, ScientificRockType.GRANITE, 3250, 3400)));
        hit.add(tree.evaluatePayload(ctx(180.0, 0.1, 0.0, 0.1, 0.2, 0.64, 0.1, 4, 35.0, 130.0, 50.0, 0.3, 0.5, 65.0, 10.0, ScientificRockType.SLATE, 3050, 3400)));
        hit.add(tree.evaluatePayload(ctx(180.0, 0.1, 0.0, 0.1, 0.2, 0.54, 0.1, 4, 35.0, 180.0, 50.0, 0.3, 0.5, 65.0, 10.0, ScientificRockType.GRANITE, 3100, 3400)));

        hit.add(tree.evaluatePayload(ctx(200.0, 0.1, 0.0, 0.1, 0.2, 0.55, 0.55, 4, 35.0, 160.0, 50.0, 0.3, 0.15, 65.0, 10.0, ScientificRockType.GNEISS, 2600, 3400)));
        hit.add(tree.evaluatePayload(ctx(220.0, 0.1, 0.0, 0.1, 0.2, 0.76, 0.1, 4, 35.0, 160.0, 50.0, 0.3, 0.4, 65.0, 10.0, ScientificRockType.GNEISS, 2500, 3400)));
        hit.add(tree.evaluatePayload(ctx(200.0, 0.1, 0.0, 0.1, 0.2, 0.55, 0.1, 4, 35.0, 220.0, 50.0, 0.3, 0.15, 65.0, 10.0, ScientificRockType.QUARTZITE, 2600, 3400)));
        hit.add(tree.evaluatePayload(ctx(200.0, 0.1, 0.0, 0.1, 0.2, 0.55, 0.1, 4, 35.0, 150.0, 50.0, 0.3, 0.15, 65.0, 10.0, ScientificRockType.GNEISS, 2600, 3400)));

        hit.add(tree.evaluatePayload(ctx(180.0, 0.1, 0.0, 0.1, 1.05, 0.50, 0.1, 4, 35.0, 160.0, 50.0, 0.3, 0.4, 65.0, 10.0, ScientificRockType.GNEISS, 2700, 3400)));

        hit.add(tree.evaluatePayload(ctx(260.0, 0.1, 0.0, 0.1, 0.2, 0.90, 0.0, 4, 35.0, 230.0, 50.0, 0.3, 0.4, 65.0, 10.0, ScientificRockType.QUARTZITE, 2200, 3400)));
        hit.add(tree.evaluatePayload(ctx(260.0, 0.1, 0.0, 0.1, 0.2, 0.90, 0.0, 4, 35.0, 120.0, 50.0, 0.1, 0.4, 65.0, 10.0, ScientificRockType.SANDSTONE, 2200, 3400)));

        check(hit.size() == 24, "All 24 AlpineSituations must be reachable in the compiled judgment tree; missing="
                + EnumSet.complementOf(hit));
    }

    private static void verifyLiveMultiClimateSubsystemsReliefProvenanceAndTarns(
            GlaciatedAlpineModule alpine,
            V6ModuleRegistry reg
    ) {
        List<V6ClimateDraftSpec> drafts = List.of(
                new V6ClimateDraftSpec("DESIGNATED_SYSTEM", GlaciatedAlpineModule.ID, "Dc", 43.0, "Im-C", "w", "DEEPLY_INCISED_RANGE"),
                new V6ClimateDraftSpec("DESIGNATED_SYSTEM", GlaciatedAlpineModule.ID, "Do", 46.5, "Im-A", "f", "ELEVATED_ALPINE_PLATEAU"),
                new V6ClimateDraftSpec("DESIGNATED_SYSTEM", GlaciatedAlpineModule.ID, "B", 29.0, "Im-D_E", "w", "FAULT_BLOCK_ESCARPMENT"),
                new V6ClimateDraftSpec("DESIGNATED_SYSTEM", GlaciatedAlpineModule.ID, "F", 71.0, "Im-C", "f", "DEEPLY_INCISED_RANGE")
        );

        Set<String> observedSubsystems = new HashSet<>();
        Set<String> observedSituations = new HashSet<>();
        EnumSet<ScientificRockType> observedRocks = EnumSet.noneOf(ScientificRockType.class);
        int provenancedErraticColumns = 0;
        int tarnWaterColumns = 0;
        int dryCirqueColumns = 0;
        int semiAblatedColumns = 0;
        int broadCapColumns = 0;
        int hornColumns = 0;
        int maxObservedRelief = 0;
        V6PipelineEngine tarnEngine = null;
        int tarnSampleX = 0, tarnSampleZ = 0;

        for (int idx = 0; idx < drafts.size(); idx++) {
            V6WorldIdentity id = drafts.get(idx).resolveIdentity(50_001L + idx * 1337L, reg);
            V6PipelineEngine engine = new V6PipelineEngine(id, reg);
            int worldMinY = Integer.MAX_VALUE;
            int worldMaxY = Integer.MIN_VALUE;

            for (int dz = -2; dz <= 1; dz++) {
                for (int dx = -2; dx <= 1; dx++) {
                    FrozenSituationDomain dom = engine.situationDomainAt(dx, dz);
                    check(dom.auditReport().passed(), "Live 512m FrozenSituationDomain must pass MC-01..MC-05");
                    for (int n = 0; n < FrozenSituationDomain.TOTAL_NODES; n++) {
                        V6ColumnProfile col = dom.witnessColumnAtNode(n);
                        check(col.bedrockTopY() >= TallWorldSpec.NATURAL_MIN_Y && col.topY() <= TallWorldSpec.NATURAL_MAX_Y,
                                "Live column outside [-1500, 4000] natural envelope");
                        worldMinY = Math.min(worldMinY, col.bedrockTopY());
                        worldMaxY = Math.max(worldMaxY, col.topY());
                        observedSubsystems.add(col.subsystemId());
                        observedSituations.add(col.situationId());
                        observedRocks.add(col.surfaceBedrock());

                        if (col.erraticClastBlocks() > 0) {
                            provenancedErraticColumns++;
                            check(col.provenance().fraction(col.erraticClastRock()) > 1e-6,
                                    "Erratic clast must conserve upstream provenance");
                        }
                        if (col.situationId().endsWith("_horn")) hornColumns++;
                        if (col.situationId().endsWith("low_glaciation_broad_summit_cap")) broadCapColumns++;
                        if (col.situationId().endsWith("clean_retreating_ablation_tongue")
                                || col.situationId().endsWith("debris_mantled_semi_ablated_glacier")
                                || col.situationId().endsWith("geothermal_enhanced_collapsing_glacier")) {
                            semiAblatedColumns++;
                        }
                        if (col.situationId().endsWith("breached_or_permeable_dry_cirque")) {
                            check(!col.hasStandingWater(), "Dry permeable/arid cirque must not retain standing tarn water");
                            dryCirqueColumns++;
                        }
                        if (col.situationId().endsWith("overdeepened_tarn_cirque") && col.hasStandingWater()) {
                            tarnWaterColumns++;
                            if (tarnEngine == null) {
                                tarnEngine = engine;
                                tarnSampleX = col.worldX();
                                tarnSampleZ = col.worldZ();
                            }
                        }
                    }
                }
            }
            maxObservedRelief = Math.max(maxObservedRelief, worldMaxY - worldMinY);
        }

        System.out.printf(Locale.ROOT,
                "[V6-M2] Live multi-climate audit: subsystems=%d/7, distinctSituations=%d, rocks=%d, maxRelief=%dm, horns=%d, broadCaps=%d, semiAblated=%d, tarns=%d, dryCirques=%d, provenancedClasts=%d%n",
                observedSubsystems.size(), observedSituations.size(), observedRocks.size(), maxObservedRelief,
                hornColumns, broadCapColumns, semiAblatedColumns, tarnWaterColumns, dryCirqueColumns, provenancedErraticColumns);

        check(observedSubsystems.size() == 7 && observedSubsystems.contains("MOUNTAIN_VALLEY"),
                "Missing alpine subsystem in live world generation; got=" + observedSubsystems);
        check(observedSituations.size() >= 16,
                "Expected broad natural situation diversity (>= 16 distinct situations across 4 worlds), got=" + observedSituations.size());
        check(observedRocks.size() >= 6,
                "Expected multi-province 3D bedrock diversity (>= 6 proprietary rock types), got=" + observedRocks.size());
        check(maxObservedRelief >= 1200,
                "Glaciated alpine terrain must exhibit kilometre-scale vertical relief (>= 1200m) without tanh flattening; got=" + maxObservedRelief);
        check(hornColumns > 0 && broadCapColumns > 0,
                "Both glacial horns and low-glaciation broad beveled caprock summits must occur naturally");
        check(semiAblatedColumns > 0, "Semi-ablated glacier variants must occur naturally");
        check(dryCirqueColumns > 0, "Permeable/arid dry cirques must occur naturally");
        check(provenancedErraticColumns > 0, "Provenance-conserved moraine/supraglacial clasts must occur naturally");

        if (tarnEngine != null) {
            // Project full 16x16 chunk at tarn location and verify MC-02 wall-free level water surface
            V6ColumnProfile[] tarnChunk = tarnEngine.projectChunkColumns(tarnSampleX >> 4, tarnSampleZ >> 4);
            int waterCount = 0;
            int sharedLevel = Integer.MIN_VALUE;
            for (V6ColumnProfile c : tarnChunk) {
                if (c.hasStandingWater()) {
                    waterCount++;
                    if (sharedLevel == Integer.MIN_VALUE) sharedLevel = c.waterSurfaceY();
                    check(Math.abs(c.waterSurfaceY() - sharedLevel) <= 1,
                            "Wall-free tarn chunk must maintain level spill-sill water surface");
                }
            }
            check(waterCount > 0, "Projected tarn chunk must contain standing water columns");
        }
    }

    private static void verifyMainCheckerNegativeVetoes(GlaciatedAlpineModule alpine, V6ModuleRegistry reg) {
        V6WorldIdentity id = V6ClimateDraftSpec.DEFAULT.resolveIdentity(202612L, reg);
        V6PipelineEngine engine = new V6PipelineEngine(id, reg);
        FrozenSituationDomain validDomain = engine.situationDomainAt(0, 0);
        V6ColumnProfile baseCol = engine.projectColumn(64, 64);

        // 1. MC-01: Veto river delta / tidal flat directly adjacent to alpine glacier/trough port
        PortState alpineEmitted = validDomain.emittedPortAt(64, 64);
        PortAcceptanceSpec riverDeltaReceiver = new PortAcceptanceSpec(
                "geolab:delta/tidal_mudflat",
                0.0, 0.002, 5.0,
                BoundaryPortContract.maskOf(HydroCryoPhase.LOWLAND_ALLUVIAL_RIVER),
                BoundaryPortContract.maskOf(GrainClass.FINE_SUSPENDED_SILT_CLAY),
                BoundaryPortContract.maskOf(BaseLevelRegime.MARINE_OR_DELTAIC_BASE_LEVEL)
        );
        var deltaCheck = V6MainChecker.verifyPortAdjacency(
                alpineEmitted, riverDeltaReceiver, 2.0, baseCol.provenance());
        check(!deltaCheck.compatible(),
                "MC-01 must strictly veto lowland river delta / tidal flat adjacent to alpine glacial domain");

        // 2. MC-02: Veto non-level standing water step inside a 16x16 chunk
        V6ColumnProfile[] chunkCols = engine.projectChunkColumns(0, 0);
        chunkCols[0] = withWater(chunkCols[0], chunkCols[0].solidOrIceTopY() + 6);
        chunkCols[1] = withWater(chunkCols[1], chunkCols[0].waterSurfaceY() + 5);
        rejects(() -> V6MainChecker.requireValidChunkColumns(chunkCols, alpine),
                "MC-02 must veto non-level standing water step between adjacent chunk columns");

        // 3. MC-02: Veto > 260m 32m-node bedrock tear in FrozenSituationDomain
        V6ColumnProfile[] tornNodes = new V6ColumnProfile[FrozenSituationDomain.TOTAL_NODES];
        String[] sIds = new String[FrozenSituationDomain.TOTAL_NODES];
        PortState[] ports = new PortState[FrozenSituationDomain.TOTAL_NODES];
        for (int i = 0; i < FrozenSituationDomain.TOTAL_NODES; i++) {
            tornNodes[i] = validDomain.witnessColumnAtNode(i);
            sIds[i] = validDomain.situationAtNode(i);
            ports[i] = validDomain.portAtNode(i);
        }
        tornNodes[10] = withBedrockTopY(tornNodes[9], tornNodes[9].bedrockTopY() + 340);
        FrozenSituationDomain tornDomain = new FrozenSituationDomain(
                0, 0, 0, validDomain.fieldBus(), alpine, validDomain.synthesizer(),
                sIds, ports, tornNodes, validDomain.auditReport());
        var tornReport = V6MainChecker.auditDomain(tornDomain, 0);
        check(!tornReport.passed() && hasCode(tornReport, "MC-02-SEAM-DISCONTINUITY"),
                "MC-02 must veto 340m vertical tear across a single 32m domain step");

        // 4. MC-03: Veto thick cold DENSE_GLACIER_CORE (> 18m) atop high geothermal anomaly (>= 115 mW/m^2)
        V6ColumnProfile hotColdClash = new V6ColumnProfile(
                100, 100, GlaciatedAlpineModule.ID,
                AlpineSituation.ACTIVE_VALLEY_GLACIER_TRUNK.subsystemId(),
                AlpineSituation.ACTIVE_VALLEY_GLACIER_TRUNK.situationId(),
                1800, ScientificRockType.GRANITE, ScientificRockType.GRANITE,
                ScientificDepositType.GLACIAL_TILL, 1, null, 0,
                IcePhase.DENSE_GLACIER_CORE, 28, 0, V6ColumnProfile.NO_WATER, 1, 0,
                LithologyProvenanceVector.single(ScientificRockType.GRANITE), 0.15, 142.0
        );
        var mc03Report = V6MainChecker.auditSingleColumn(hotColdClash, hotColdClash.provenance(), alpine);
        check(!mc03Report.passed() && hasCode(mc03Report, "MC-03-ALPINE-GEOTHERMAL-COLD-ICE-CLASH"),
                "MC-03 must veto thick cold-based dense glacier core over 142 mW/m^2 hydrothermal zone");

        // 5. MC-04a: Veto foreign BASALT erratic boulder where upstream catchment is 100% GRANITE
        LithologyProvenanceVector pureGranite = LithologyProvenanceVector.single(ScientificRockType.GRANITE);
        V6ColumnProfile foreignErratic = new V6ColumnProfile(
                120, 120, GlaciatedAlpineModule.ID,
                AlpineSituation.TERMINAL_AND_RECESSIONAL_MORAINE_LOOPS.subsystemId(),
                AlpineSituation.TERMINAL_AND_RECESSIONAL_MORAINE_LOOPS.situationId(),
                1500, ScientificRockType.GRANITE, ScientificRockType.GRANITE,
                ScientificDepositType.GLACIAL_TILL, 3, ScientificRockType.BASALT, 2,
                IcePhase.NONE, 0, 0, V6ColumnProfile.NO_WATER, 0, 0,
                pureGranite, 0.2, 65.0
        );
        var mc04aReport = V6MainChecker.auditSingleColumn(foreignErratic, pureGranite, alpine);
        check(!mc04aReport.passed() && hasCode(mc04aReport, "MC-04-FOREIGN-ERRATIC-CLAST"),
                "MC-04 must veto foreign basalt erratic absent from upstream granite catchment");

        // 6. MC-04b: Veto gravity-falling TALUS_BRECCIA placed atop DEBRIS_MANTLED_ICE_CORE
        check(ScientificDepositType.TALUS_BRECCIA.gravityFalling(), "TALUS_BRECCIA must be gravity-falling");
        V6ColumnProfile fallingOnIce = new V6ColumnProfile(
                130, 130, GlaciatedAlpineModule.ID,
                AlpineSituation.DEBRIS_MANTLED_SEMI_ABLATED_GLACIER.subsystemId(),
                AlpineSituation.DEBRIS_MANTLED_SEMI_ABLATED_GLACIER.situationId(),
                1600, ScientificRockType.GNEISS, ScientificRockType.GNEISS,
                ScientificDepositType.TALUS_BRECCIA, 2, null, 0,
                IcePhase.DEBRIS_MANTLED_ICE_CORE, 10, 0, V6ColumnProfile.NO_WATER, 0, 0,
                LithologyProvenanceVector.single(ScientificRockType.GNEISS), 0.2, 65.0
        );
        var mc04bReport = V6MainChecker.auditSingleColumn(fallingOnIce, fallingOnIce.provenance(), alpine);
        check(!mc04bReport.passed() && hasCode(mc04bReport, "MC-04-UNSUPPORTED-FALLING-DEPOSIT"),
                "MC-04 must veto gravity-falling deposit placed over ablating ice core");

        // 7. MC-05: Veto column exceeding 8192 natural envelope [-1500, 4000]
        V6ColumnProfile aboveCeiling = withBedrockTopY(baseCol, 4005);
        var mc05High = V6MainChecker.auditSingleColumn(aboveCeiling, aboveCeiling.provenance(), alpine);
        check(!mc05High.passed() && hasCode(mc05High, "MC-05-NATURAL-ENVELOPE-BOUNDS"),
                "MC-05 must veto column above Y=4000 natural ceiling");

        V6ColumnProfile belowFloor = withBedrockTopY(baseCol, -1520);
        var mc05Low = V6MainChecker.auditSingleColumn(belowFloor, belowFloor.provenance(), alpine);
        check(!mc05Low.passed() && hasCode(mc05Low, "MC-05-NATURAL-ENVELOPE-BOUNDS"),
                "MC-05 must veto column below Y=-1500 natural floor");
    }

    private static void verifyMultiThreadedCrossSeamBitwiseDeterminism(V6ModuleRegistry reg) throws Exception {
        V6WorldIdentity id = V6ClimateDraftSpec.DEFAULT.resolveIdentity(314159265L, reg);
        V6PipelineEngine engine = new V6PipelineEngine(id, reg);

        // Coordinates deliberately straddling 512m domain seams and 2048m Pre-Batch tile seams
        int[][] seamCoords = {
                {0, 0}, {511, 511}, {512, 512}, {-512, 512}, {-513, -513},
                {2047, 100}, {2048, 100}, {2047, 2047}, {2048, 2048}, {-2048, -2049},
                {1023, -1024}, {1024, -1025}, {1535, 1536}, {-1536, 2048}
        };

        // Verify smooth non-tearing continuity across exact 1m steps crossing 512m and 2048m boundaries
        V6ColumnProfile left512 = engine.projectColumn(511, 250);
        V6ColumnProfile right512 = engine.projectColumn(512, 250);
        check(Math.abs(left512.bedrockTopY() - right512.bedrockTopY()) <= 6,
                "1m step across 512m Main-Batch domain boundary must be seamless without cliff tear");

        V6ColumnProfile left2048 = engine.projectColumn(2047, 2047);
        V6ColumnProfile right2048 = engine.projectColumn(2048, 2047);
        check(Math.abs(left2048.bedrockTopY() - right2048.bedrockTopY()) <= 6,
                "1m step across 2048m Pre-Batch tile boundary must be seamless without cliff tear");

        // Pass 1: Concurrent forward evaluation across 8 worker threads
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<int[]> orderA = new ArrayList<>(List.of(seamCoords));
            Map<String, V6ColumnProfile> pass1 = evaluateParallel(pool, engine, orderA);

            // Flush both Tier-1 and Tier-2 caches and re-evaluate in shuffled reverse order
            engine.invalidateCaches();
            List<int[]> orderB = new ArrayList<>(List.of(seamCoords));
            Collections.reverse(orderB);
            Collections.shuffle(orderB, new Random(99L));
            Map<String, V6ColumnProfile> pass2 = evaluateParallel(pool, engine, orderB);

            for (int[] coord : seamCoords) {
                String key = coord[0] + "," + coord[1];
                check(pass1.get(key).equals(pass2.get(key)),
                        "Out-of-order concurrent column mismatch at (" + key + ")");
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private static Map<String, V6ColumnProfile> evaluateParallel(
            ExecutorService pool,
            V6PipelineEngine engine,
            List<int[]> coords
    ) throws Exception {
        List<Callable<V6ColumnProfile>> tasks = new ArrayList<>();
        for (int[] c : coords) {
            tasks.add(() -> {
                // Exercise both chunk projection and single-column projection concurrently
                engine.projectChunkColumns(c[0] >> 4, c[1] >> 4);
                return engine.projectColumn(c[0], c[1]);
            });
        }
        List<Future<V6ColumnProfile>> futures = pool.invokeAll(tasks);
        Map<String, V6ColumnProfile> out = new HashMap<>();
        for (int i = 0; i < coords.size(); i++) {
            out.put(coords.get(i)[0] + "," + coords.get(i)[1], futures.get(i).get());
        }
        return out;
    }

    private static AlpinePointContext ctx(
            double distToSummitM,
            double ridgeAffinity,
            double colAffinity,
            double cirqueAffinity,
            double normCrossTrough,
            double longProgress,
            double hangingAffinity,
            int facetCount,
            double beddingDipDeg,
            double ucsMpa,
            double jointDipDeg,
            double thrustAsym,
            double supraElaSupply,
            double heatFluxMwM2,
            double moistureIm,
            ScientificRockType rock,
            double rawBedElevM,
            double localElaM
    ) {
        var crust = new FoundationFieldBus.CrustSample(55.0, 2600.0, 0.0, 0.0);
        var stress = new FoundationFieldBus.TectonicStressSample(
                0.4, 0.7, thrustAsym, rock == ScientificRockType.QUARTZITE ? 0.85 : 0.2, 0.5, jointDipDeg);
        var magma = new FoundationFieldBus.MagmaIntrusionSample(0.4, heatFluxMwM2 > 100 ? 0.7 : 0.0, 0.0, 400.0);
        var geo = new FoundationFieldBus.GeothermalSample(heatFluxMwM2, heatFluxMwM2 >= 105.0);
        var litho = new FoundationFieldBus.Lithology3DSample(
                rock, ucsMpa, 35.0, rock == ScientificRockType.LIMESTONE ? -10.5 : -15.0,
                beddingDipDeg, 0.3, rock == ScientificRockType.QUARTZITE);
        var climate = new FoundationFieldBus.PlanetaryClimateSample(
                43.0, 11.0, 12.0, moistureIm, moistureIm < -25 ? 240.0 : 1200.0,
                6.0, 1.5, 0.006, localElaM, moistureIm < -25 ? "B" : "Dc",
                moistureIm < -25 ? "Im-D_E" : "Im-C", "w");
        SkeletonSample skel = new SkeletonSample(
                3900.0, 2100.0, distToSummitM, ridgeAffinity, colAffinity, cirqueAffinity,
                3250.0, rock != ScientificRockType.LIMESTONE, 3, 1.2, 250.0, 1.4, 60.0,
                normCrossTrough * 120.0, 120.0,
                longProgress, 0.06, supraElaSupply, hangingAffinity, hangingAffinity * 90.0,
                0.5, facetCount, 0.0, 0.0, LithologyProvenanceVector.single(rock), null
        );
        return new AlpinePointContext(0, 0, crust, stress, magma, geo, litho, litho, climate, localElaM, skel, rawBedElevM);
    }

    private static V6ColumnProfile withWater(V6ColumnProfile c, int waterY) {
        return new V6ColumnProfile(
                c.worldX(), c.worldZ(), c.moduleId(), c.subsystemId(), c.situationId(),
                c.bedrockTopY(), c.basalBedrock(), c.surfaceBedrock(),
                c.depositType(), c.depositThicknessBlocks(), c.erraticClastRock(), c.erraticClastBlocks(),
                c.icePhase(), c.iceThicknessBlocks(), c.subglacialCavityBlocks(),
                waterY, 0, 0, c.provenance(), c.localSlopeTan(), c.geothermalFluxMwM2()
        );
    }

    private static V6ColumnProfile withBedrockTopY(V6ColumnProfile c, int bedrockY) {
        return new V6ColumnProfile(
                c.worldX(), c.worldZ(), c.moduleId(), c.subsystemId(), c.situationId(),
                bedrockY, c.basalBedrock(), c.surfaceBedrock(),
                null, 0, null, 0,
                IcePhase.NONE, 0, 0,
                V6ColumnProfile.NO_WATER, 0, 0, c.provenance(), c.localSlopeTan(), c.geothermalFluxMwM2()
        );
    }

    private static boolean hasCode(CheckerRuleRegistry.AuditReport report, String prefix) {
        return report.violations().stream().anyMatch(v -> v.ruleCode().startsWith(prefix));
    }

    private static void rejects(Runnable action, String message) {
        try {
            action.run();
        } catch (RuntimeException expected) {
            checks++;
            return;
        }
        throw new AssertionError("Expected rejection: " + message);
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
