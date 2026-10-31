package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseLandscapeEvolution;

/** Explicit F07 counterfactual; it is not the default playable scene. */
public final class V5S1FiniteBedrockLayerTest {
    private static int checks;

    private V5S1FiniteBedrockLayerTest() {}

    public static void main(String[] args) {
        var request = V5S1SceneRequest.defaultScene(73);
        var standard = V5S1SceneGenerator.generate(request);
        var finite = V5S1SceneGenerator.generateFiniteBedrockLayer(request);
        check(standard.fingerprint().equals("8fe3a45a92f86021e3da706118fe00996f8c6d3bb98a1324f816536bb1685337"),
                "default S1 fingerprint remains frozen while F07 is opt-in");
        check(!standard.fingerprint().equals(finite.fingerprint())
                        && !standard.history().fingerprint().equals(finite.history().fingerprint()),
                "finite-layer candidate has a distinct model and history identity");
        check(finite.history().status() == SparseLandscapeEvolution.Status.COMPLETE,
                "finite-layer candidate completes its bounded chronology");
        V5S1Checks.requireC1(finite, V5S1SceneGenerator.FINITE_BEDROCK_MODEL_VERSION);
        var water = V5S1FinalWater.solve(finite);
        check(water.status() == com.geolab.worldgen.natural.SparseFinalHydrology.Status.COMPLETE
                        && water.parentFingerprint().equals(finite.fingerprint())
                        && Math.abs(water.ledger().residualCubicMetres()) <= 1e-6,
                "finite-layer modern water binds to the executed model, scene, and closed ledger");
        int finiteExtent = V5S1BlockMapper.extentBlocks(request.width(), request.cellSizeMetres());
        var finiteWaterPlan = V5S1FinalWater.compile(finite, java.util.List.of(),
                new com.geolab.worldgen.metre.StagedMetrePatch.Bounds(0, 0, finiteExtent, finiteExtent),
                new com.geolab.worldgen.natural.SparseFinalWaterVoxelPlan.Limits(
                        100_000, 2_000_000, 12_000_000)).requireComplete();
        check(finiteWaterPlan.columns().size() == finiteExtent * finiteExtent,
                "finite-layer v18 water compiles through the playable voxel path without foreign mesh evidence");
        var debris = V5S1DebrisFeatureWitness.compile(finite);
        check(debris.historyFingerprint().equals(finite.history().fingerprint())
                        && debris.meshFingerprint().equals(finite.history().meshFingerprint()),
                "finite-layer debris witness binds to the executed model mesh");
        var mapped = V5S1BlockMapper.map(finite);
        V5S1Checks.requireC2(finite, mapped);
        check(mapped.size() == 66_049, "finite-layer candidate projects the complete one-metre lattice");
        var solid = finite.history().solidBalance();
        check(Math.abs(solid.residualCubicMetres()) <= Math.max(1e-6,
                        solid.initialSedimentCubicMetres() * 1e-9),
                "finite-layer candidate closes the solid ledger");
        check(finite.history().waterBalance().retainedRunoffCubicMetres() == 0,
                "finite-layer candidate retains no unaccounted runoff");
        int changedBedrock = 0, changedSurface = 0;
        for (int i = 0; i < standard.columns().size(); i++) {
            var a = standard.columns().get(i);
            var b = finite.columns().get(i);
            check(a.x() == b.x() && a.z() == b.z() && a.initialElevationMetres() == b.initialElevationMetres(),
                    "finite-layer counterfactual keeps the same spatial support and initial field");
            if (a.bedrockElevationMetres() != b.bedrockElevationMetres()) changedBedrock++;
            if (a.surfaceElevationMetres() != b.surfaceElevationMetres()) changedSurface++;
        }
        var areaById = new java.util.HashMap<String, Double>();
        finite.history().initialNodes().forEach(n -> areaById.put(n.id(), n.areaSquareMetres()));
        double maxFailureDepth = finite.history().transfers().stream()
                .filter(t -> t.kind() == SparseLandscapeEvolution.TransferKind.BEDROCK_SLOPE_FAILURE)
                .mapToDouble(t -> t.solidCubicMetres() / areaById.get(t.fromId())).max().orElse(0);
        check(maxFailureDepth <= V5S1SceneGenerator.F07_BEDROCK_THICKNESS_METRES,
                "finite layer caps every S1 failure debit: max_depth=" + maxFailureDepth);
        check(finite.history().transfers().stream()
                        .filter(t -> t.kind() == SparseLandscapeEvolution.TransferKind.BEDROCK_SLOPE_FAILURE)
                        .allMatch(t -> t.solidCubicMetres() > 0),
                "finite-layer failure transfers carry positive accounted solids");
        System.out.println("V5_S1_FINITE_BEDROCK_LAYER_OK checks=" + checks
                + " standard=" + standard.fingerprint() + " finite=" + finite.fingerprint()
                + " failure_transfers=" + finite.history().transfers().stream()
                        .filter(t -> t.kind() == SparseLandscapeEvolution.TransferKind.BEDROCK_SLOPE_FAILURE).count()
                + " changed_bedrock_columns=" + changedBedrock
                + " changed_surface_columns=" + changedSurface
                + " projected_columns=" + mapped.size()
                + " max_failure_depth_m=" + maxFailureDepth
                + " thickness_m=" + V5S1SceneGenerator.F07_BEDROCK_THICKNESS_METRES
                + " calibrated=false actual_world=false");
    }

    private static void check(boolean value, String label) {
        checks++;
        if (!value) throw new AssertionError(label);
    }
}
