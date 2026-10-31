package com.geolab.worldgen.v5;

/** Focused contract for the v22 S15 bounded main-trunk longitudinal slice. */
public final class V5S1MainTrunkProfileTest {
    private static int checks;

    public static void main(String[] args) {
        var request = V5S1SceneRequest.defaultScene(73L);
        String v21Model = V5S1SceneGenerator.CURVED_CENTRAL_TRUNK_MODEL_VERSION;
        String v22Model = V5S1SceneGenerator.MAIN_TRUNK_PROFILE_MODEL_VERSION;
        check(V5S1SceneGenerator.isSupportedModel(v22Model), "v22 model is supported");
        check(V5S1WorldNbt.requireGenerationIdentity(V5S1ChunkGenerator.MAIN_TRUNK_PROFILE_GENERATION_IDENTITY)
                .equals(V5S1ChunkGenerator.MAIN_TRUNK_PROFILE_GENERATION_IDENTITY), "finite v22 identity is accepted");
        check(V5S1WorldNbt.requireGenerationIdentity(V5S1PlayableChunkGenerator.MAIN_TRUNK_PROFILE_GENERATION_IDENTITY)
                .equals(V5S1PlayableChunkGenerator.MAIN_TRUNK_PROFILE_GENERATION_IDENTITY), "playable v22 identity is accepted");

        var v21 = V5S1SceneGenerator.initialMeshForModel(v21Model, request);
        var v22 = V5S1SceneGenerator.initialMeshForModel(v22Model, request);
        check(v21.edges().equals(v22.edges()) && v21.routingOnlyEdges().equals(v22.routingOnlyEdges()),
                "v22 preserves the v21 routing graph");
        double confluence = (request.width() - 1) * .38;
        double outlet = request.width() - 1.0;
        boolean changed = false;
        for (int i = 0; i < v21.nodes().size(); i++) {
            var before = v21.nodes().get(i);
            var after = v22.nodes().get(i);
            check(before.id().equals(after.id()), "node IDs remain stable");
            check(before.parameters().equals(after.parameters()), "material inputs remain stable");
            check(before.areaSquareMetres() == after.areaSquareMetres(), "control-volume areas remain stable");
            check(after.bedrockYMetres() <= before.bedrockYMetres() + 1e-12,
                    "v22 never raises v21 initial bedrock");
            if (after.bedrockYMetres() < before.bedrockYMetres() - 1e-12) {
                double x = before.xMetres() / request.cellSizeMetres();
                check(x > confluence && x < outlet, "lowering stays inside the main-trunk reach");
                changed = true;
            }
        }
        check(changed, "v22 lowers a visible main-trunk slice");
        check(V5S1InheritedTributaries.referenceCatchmentArea(v22).size() == v22.nodes().size(),
                "every initial node drains through the admitted east outlet");

        double centre = request.outletZ();
        check(V5S1InheritedMainProfile.loweringMetres(request, confluence, centre) == 0,
                "profile is continuous at confluence");
        check(V5S1InheritedMainProfile.loweringMetres(request, outlet, centre) == 0,
                "profile is continuous at east outlet");
        int basinCount = V5S1InheritedMainProfile.basinCount(request);
        check(basinCount >= 2 && basinCount <= 4, "seed selects a bounded basin count");
        double span = request.width() - 1.0 - confluence;
        double basinLowering = V5S1InheritedMainProfile.loweringMetres(request,
                confluence + span * V5S1InheritedMainProfile.basinCentre(request, 0), centre);
        double sillLowering = V5S1InheritedMainProfile.loweringMetres(request,
                confluence + span * V5S1InheritedMainProfile.sillCentre(request, 0), centre);
        check(basinLowering > sillLowering, "basin is cut deeper than the intervening rock sill");
        check(basinCount == V5S1InheritedMainProfile.basinCount(request), "profile count is deterministic for a seed");
        var counts = new java.util.HashSet<Integer>();
        for (long seed = 0; seed < 24; seed++) {
            var seeded = V5S1SceneRequest.defaultScene(seed);
            counts.add(V5S1InheritedMainProfile.basinCount(seeded));
            double previous = 0;
            for (int i = 0; i < V5S1InheritedMainProfile.basinCount(seeded); i++) {
                double current = V5S1InheritedMainProfile.basinCentre(seeded, i);
                check(current > previous && current > .12 && current < .88,
                        "seeded basin centres remain ordered inside the compact support");
                previous = current;
            }
        }
        check(counts.containsAll(java.util.Set.of(2, 3, 4)), "seeds produce variable basin quantity");
        double peak = 0;
        for (int i = 0; i <= 200; i++) {
            double x = confluence + (outlet - confluence) * i / 200.0;
            double value = V5S1InheritedMainProfile.loweringMetres(request, x, centre);
            check(Double.isFinite(value) && value >= 0 && value <= V5S1InheritedMainProfile.MAX_LOWERING_METRES,
                    "profile remains finite and bounded");
            peak = Math.max(peak, value);
        }
        check(peak > 0, "profile contains a nonzero basin cut");

        var scene = V5S1SceneGenerator.generateModel(v22Model, request);
        check(scene.history().context().parentId().equals(v22Model), "history records v22 identity");
        check(scene.history().waterBalance().retainedRunoffCubicMetres() == 0,
                "v22 retains no runoff and reaches the east outlet");
        check(scene.history().waterBalance().outletExportCubicMetres() > 0,
                "v22 exports runoff at the east outlet");
        try {
            check(V5S1Archive.read(V5S1Archive.write(scene)).fingerprint().equals(scene.fingerprint()),
                    "v22 archive round-trip preserves fingerprint");
        } catch (java.io.IOException invalid) {
            throw new AssertionError("v22 archive round-trip failed", invalid);
        }
        System.out.println("V5_S1_MAIN_TRUNK_PROFILE_OK checks=" + checks + " basins=" + basinCount
                + " peak_lowering_m=" + peak);
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
