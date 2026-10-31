package com.geolab.worldgen.v5;

/** Focused contract for the v21 bounded curved central-trunk slice. */
public final class V5S1CurvedCentralTrunkTest {
    public static void main(String[] args) {
        var request = V5S1SceneRequest.defaultScene(73L);
        String v20Model = V5S1SceneGenerator.SECOND_ORDER_TRIBUTARY_MODEL_VERSION;
        String v21Model = V5S1SceneGenerator.CURVED_CENTRAL_TRUNK_MODEL_VERSION;
        check(V5S1SceneGenerator.isSupportedModel(v21Model), "v21 model is supported");
        check(V5S1WorldNbt.requireGenerationIdentity(V5S1ChunkGenerator.CURVED_CENTRAL_TRUNK_GENERATION_IDENTITY)
                .equals(V5S1ChunkGenerator.CURVED_CENTRAL_TRUNK_GENERATION_IDENTITY), "finite v21 identity is accepted");
        check(V5S1WorldNbt.requireGenerationIdentity(V5S1PlayableChunkGenerator.CURVED_CENTRAL_TRUNK_GENERATION_IDENTITY)
                .equals(V5S1PlayableChunkGenerator.CURVED_CENTRAL_TRUNK_GENERATION_IDENTITY), "playable v21 identity is accepted");

        double confluence = (request.width() - 1) * .38;
        double outlet = request.width() - 1;
        check(V5S1InheritedTributaries.centralTrunkCentreZ(request, confluence, true) == request.outletZ(),
                "bend is zero at confluence");
        check(V5S1InheritedTributaries.centralTrunkCentreZ(request, outlet, true) == request.outletZ(),
                "bend is zero at outlet");
        double maximumOffset = 0;
        for (int i = 0; i <= 100; i++) {
            double x = confluence + (outlet - confluence) * i / 100.0;
            double offset = Math.abs(V5S1InheritedTributaries.centralTrunkCentreZ(request, x, true)
                    - request.outletZ());
            check(offset <= 1.25 + 1e-12, "bend remains bounded");
            maximumOffset = Math.max(maximumOffset, offset);
        }
        check(maximumOffset > 0, "bend has visible interior offset");

        var v20 = V5S1SceneGenerator.initialMeshForModel(v20Model, request);
        var v21 = V5S1SceneGenerator.initialMeshForModel(v21Model, request);
        check(v20.edges().equals(v21.edges()) && v20.routingOnlyEdges().equals(v21.routingOnlyEdges()),
                "v21 preserves routing graph");
        boolean changed = false;
        for (int i = 0; i < v20.nodes().size(); i++) {
            var before = v20.nodes().get(i);
            var after = v21.nodes().get(i);
            check(before.id().equals(after.id()), "node IDs remain stable");
            check(before.parameters().equals(after.parameters()), "material inputs remain stable");
            check(before.areaSquareMetres() == after.areaSquareMetres(), "control-volume areas remain stable");
            if (before.bedrockYMetres() != after.bedrockYMetres()) {
                double x = before.xMetres() / request.cellSizeMetres();
                check(x >= confluence && x <= outlet, "changed nodes stay in central-trunk reach");
                changed = true;
            }
        }
        check(changed, "v21 changes the central trunk geometry");
        check(V5S1SceneGenerator.plan(request).equals(V5S1SceneGenerator.plan(request)),
                "chronology remains deterministic");
        var scene = V5S1SceneGenerator.generateModel(v21Model, request);
        check(scene.history().context().parentId().equals(v21Model), "history records v21 identity");
        try {
            check(V5S1Archive.read(V5S1Archive.write(scene)).fingerprint().equals(scene.fingerprint()),
                    "v21 archive round-trip preserves fingerprint");
        } catch (java.io.IOException invalid) {
            throw new AssertionError("v21 archive round-trip failed", invalid);
        }
        System.out.println("V5_S1_CURVED_CENTRAL_TRUNK_OK checks=18");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
