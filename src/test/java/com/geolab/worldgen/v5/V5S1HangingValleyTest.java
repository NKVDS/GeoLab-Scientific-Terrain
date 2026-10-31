package com.geolab.worldgen.v5;

/** Focused contract for the v23 bounded single-tributary hanging-mouth slice. */
public final class V5S1HangingValleyTest {
    private static int checks;

    public static void main(String[] args) {
        var request = V5S1SceneRequest.defaultScene(73L);
        verifyShallowDownhillMargin(request);
        String model = V5S1SceneGenerator.HANGING_VALLEY_MODEL_VERSION;
        check(model.equals("v5-s1-inherited-open-hollow-single-hanging-tributary-mouth-history-v23"),
                "v23 has a new explicit model identity");
        check(V5S1SceneGenerator.isSupportedModel(model), "v23 model is supported");
        check(V5S1WorldNbt.requireGenerationIdentity(V5S1ChunkGenerator.HANGING_VALLEY_GENERATION_IDENTITY)
                .equals(V5S1ChunkGenerator.HANGING_VALLEY_GENERATION_IDENTITY), "finite v23 identity is accepted");
        check(V5S1WorldNbt.requireGenerationIdentity(V5S1PlayableChunkGenerator.HANGING_VALLEY_GENERATION_IDENTITY)
                .equals(V5S1PlayableChunkGenerator.HANGING_VALLEY_GENERATION_IDENTITY), "playable v23 identity is accepted");

        var v22 = V5S1SceneGenerator.initialMeshForModel(
                V5S1SceneGenerator.MAIN_TRUNK_PROFILE_MODEL_VERSION, request);
        var v23 = V5S1SceneGenerator.initialMeshForModel(model, request);
        double safeScale = V5S1InheritedHangingValley.pathSafeScale(request,
                (x, z) -> meshNode(v22, (int) Math.rint(x), (int) Math.rint(z)).bedrockYMetres());
        check(v22.edges().equals(v23.edges()) && v22.routingOnlyEdges().equals(v23.routingOnlyEdges()),
                "v23 preserves the v22 graph and routing topology");
        check(v22.ports().size() == v23.ports().size(), "v23 preserves finite boundary-port count");
        for (int i = 0; i < v22.ports().size(); i++) {
            var a = v22.ports().get(i);
            var b = v23.ports().get(i);
            check(a.id().equals(b.id()) && a.mode() == b.mode()
                            && a.inside().equals(b.inside()) && a.outside().equals(b.outside())
                            && a.externalSurfaceYMetres() == b.externalSurfaceYMetres()
                            && a.allowWaterExport() == b.allowWaterExport(),
                    "v23 preserves finite outlet/boundary geometry");
        }
        double start = (request.width() - 1) * .20;
        double confluence = V5S1InheritedHangingValley.peakX(request);
        double end = (request.width() - 1) * .56;
        double changed = 0;
        for (int i = 0; i < v22.nodes().size(); i++) {
            var before = v22.nodes().get(i);
            var after = v23.nodes().get(i);
            check(before.id().equals(after.id()), "node IDs remain stable");
            check(before.parameters().equals(after.parameters()), "material inputs remain stable");
            check(before.areaSquareMetres() == after.areaSquareMetres(), "control-volume areas remain stable");
            check(after.bedrockYMetres() <= before.bedrockYMetres() + 1e-12,
                    "v23 never raises v22 initial bedrock");
            double delta = before.bedrockYMetres() - after.bedrockYMetres();
            check(delta <= V5S1InheritedHangingValley.MAX_LOWERING_METRES + 1e-12,
                    "additional lowering stays within its bound");
            if (delta > 1e-12) {
                double x = before.xMetres() / request.cellSizeMetres();
                double z = before.zMetres() / request.cellSizeMetres();
                check(x > start && x < end, "cut stays near the selected tributary mouth");
                check(Math.abs(z - V5S1InheritedHangingValley.centreZ(request, x))
                                < 2.35 + 1e-12,
                        "cut stays inside one tributary's compact channel support");
                changed = Math.max(changed, delta);
            }
        }
        check(changed > 0, "v23 has a nonzero localized mouth profile");
        check(V5S1InheritedHangingValley.loweringMetres(request, start, 5, safeScale) == 0,
                "tributary-side profile begins continuously at zero");
        check(V5S1InheritedHangingValley.loweringMetres(request, end, request.outletZ(), safeScale) == 0,
                "trunk-side profile returns smoothly to zero");
        check(V5S1InheritedHangingValley.loweringMetres(request, start - 1, 5, safeScale) == 0
                        && V5S1InheritedHangingValley.loweringMetres(request, end + 1, request.outletZ(), safeScale) == 0,
                "profile is exactly zero outside finite support");
        check(V5S1InheritedHangingValley.loweringMetres(request, confluence, 0, safeScale) == 0,
                "cross-channel support fades to zero at the edge");
        double peak = V5S1InheritedHangingValley.loweringMetres(request, confluence,
                V5S1InheritedHangingValley.centreZ(request, confluence), safeScale);
        check(peak > V5S1InheritedHangingValley.loweringMetres(request, confluence - .25,
                        V5S1InheritedHangingValley.centreZ(request, confluence - .25), safeScale)
                        && peak > V5S1InheritedHangingValley.loweringMetres(request, confluence + .25,
                        V5S1InheritedHangingValley.centreZ(request, confluence + .25), safeScale),
                "maximum profile lowering is at the tributary-main-valley confluence");
        check(Math.abs(V5S1InheritedHangingValley.centreZ(request, confluence - 1e-6)
                        - V5S1InheritedHangingValley.centreZ(request, confluence + 1e-6)) < 1e-4,
                "centreline crosses the confluence continuously");
        check(safeScale > 0, "v22 downhill margin admits a nonzero bounded cut");
        for (int xi = (int) Math.floor(start); xi <= Math.ceil(end); xi++) {
            double z0 = Math.rint(V5S1InheritedHangingValley.centreZ(request, xi));
            double z1 = Math.rint(V5S1InheritedHangingValley.centreZ(request, xi + 1));
            double before = meshNode(v22, xi, (int) z0).bedrockYMetres()
                    - V5S1InheritedHangingValley.loweringMetres(request, xi, z0, safeScale);
            double after = meshNode(v22, xi + 1, (int) z1).bedrockYMetres()
                    - V5S1InheritedHangingValley.loweringMetres(request, xi + 1, z1, safeScale);
            check(after <= before - .1 + 1e-9, "discrete tributary-to-trunk path remains downhill");
        }

        var scene22 = V5S1SceneGenerator.generateModel(
                V5S1SceneGenerator.MAIN_TRUNK_PROFILE_MODEL_VERSION, request);
        var scene23 = V5S1SceneGenerator.generateModel(model, request);
        check(scene23.history().context().parentId().equals(model), "history records the v23 identity");
        int visibleBlockDifference = 0;
        for (int z = 0; z <= (request.depth() - 1) * request.cellSizeMetres(); z++) {
            for (int x = (int) Math.floor(start * request.cellSizeMetres());
                 x < (int) Math.ceil(confluence * request.cellSizeMetres()); x++) {
                var a = V5S1BlockMapper.column(scene22, x, z);
                var b = V5S1BlockMapper.column(scene23, x, z);
                visibleBlockDifference = Math.max(visibleBlockDifference, a.surfaceY() - b.surfaceY());
            }
        }
        check(visibleBlockDifference >= 1, "existing block mapping exposes at least one block of relative relief");
        check(V5S1InheritedTributaries.referenceCatchmentArea(v23).size() == v23.nodes().size(),
                "all initial nodes drain to the admitted east outlet");
        check(scene23.history().waterBalance().retainedRunoffCubicMetres() == 0,
                "v23 has no retained runoff");
        check(scene23.history().waterBalance().outletExportCubicMetres() > 0,
                "v23 exports runoff at the east outlet");
        try {
            check(V5S1Archive.read(V5S1Archive.write(scene23)).fingerprint().equals(scene23.fingerprint()),
                    "v23 archive round-trip preserves the fingerprint");
        } catch (java.io.IOException invalid) {
            throw new AssertionError("v23 archive round-trip failed", invalid);
        }

        check(V5S1SceneGenerator.MODEL_VERSION.equals("v5-s1-inherited-open-hollow-history-v17"),
                "v17 default identity remains unchanged");
        String[] finite = {V5S1ChunkGenerator.GENERATION_IDENTITY,
                "finite/" + V5S1SceneGenerator.FINITE_BEDROCK_MODEL_VERSION,
                "finite/" + V5S1SceneGenerator.VARIABLE_TRIBUTARY_WIDTH_MODEL_VERSION,
                V5S1ChunkGenerator.SECOND_ORDER_TRIBUTARY_GENERATION_IDENTITY,
                V5S1ChunkGenerator.CURVED_CENTRAL_TRUNK_GENERATION_IDENTITY,
                V5S1ChunkGenerator.MAIN_TRUNK_PROFILE_GENERATION_IDENTITY};
        String[] playable = {V5S1PlayableChunkGenerator.GENERATION_IDENTITY,
                V5S1PlayableChunkGenerator.FINITE_BEDROCK_GENERATION_IDENTITY,
                V5S1PlayableChunkGenerator.VARIABLE_TRIBUTARY_WIDTH_GENERATION_IDENTITY,
                V5S1PlayableChunkGenerator.SECOND_ORDER_TRIBUTARY_GENERATION_IDENTITY,
                V5S1PlayableChunkGenerator.CURVED_CENTRAL_TRUNK_GENERATION_IDENTITY,
                V5S1PlayableChunkGenerator.MAIN_TRUNK_PROFILE_GENERATION_IDENTITY};
        for (String identity : finite)
            check(V5S1WorldNbt.requireGenerationIdentity(identity).equals(identity), "legacy finite identity remains readable");
        for (String identity : playable)
            check(V5S1WorldNbt.requireGenerationIdentity(identity).equals(identity), "legacy playable identity remains readable");
        System.out.println("V5_S1_HANGING_VALLEY_OK checks=" + checks + " max_cut_m=" + changed
                + " visible_block_difference=" + visibleBlockDifference);
    }

    private static void verifyShallowDownhillMargin(V5S1SceneRequest request) {
        double scale = V5S1InheritedHangingValley.pathSafeScale(request, (x, z) -> 1000 - .11 * x);
        check(scale > 0 && scale < 1, "shallow downhill margin scales the mouth profile");
        int start = (int) Math.floor((request.width() - 1) * .20);
        int end = (int) Math.ceil((request.width() - 1) * .56);
        for (int x = start; x <= end; x++) {
            double z0 = Math.rint(V5S1InheritedHangingValley.centreZ(request, x));
            double z1 = Math.rint(V5S1InheritedHangingValley.centreZ(request, x + 1));
            double before = 1000 - .11 * x
                    - V5S1InheritedHangingValley.loweringMetres(request, x, z0, scale);
            double after = 1000 - .11 * (x + 1)
                    - V5S1InheritedHangingValley.loweringMetres(request, x + 1, z1, scale);
            check(before - after >= .1 - 1e-9, "shallow path keeps its downhill reserve on both sides of the mouth");
        }
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    private static com.geolab.worldgen.natural.SparseLandscapeEvolution.Node meshNode(
            com.geolab.worldgen.natural.SparseLandscapeEvolution.Mesh mesh, int x, int z) {
        return mesh.nodes().stream().filter(node -> node.id().equals(V5S1SceneGenerator.nodeId(x, z)))
                .findFirst().orElseThrow();
    }
}
