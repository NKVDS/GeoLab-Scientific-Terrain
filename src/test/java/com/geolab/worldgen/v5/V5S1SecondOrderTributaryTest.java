package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseLandscapeEvolution;

/** Focused contract for the v20 bounded second-order tributary slice. */
public final class V5S1SecondOrderTributaryTest {
    public static void main(String[] args) {
        var request = V5S1SceneRequest.defaultScene(73L);
        check(V5S1SceneGenerator.isSupportedModel(V5S1SceneGenerator.SECOND_ORDER_TRIBUTARY_MODEL_VERSION),
                "v20 model is supported");
        check(V5S1WorldNbt.requireGenerationIdentity(V5S1ChunkGenerator.SECOND_ORDER_TRIBUTARY_GENERATION_IDENTITY)
                .equals(V5S1ChunkGenerator.SECOND_ORDER_TRIBUTARY_GENERATION_IDENTITY), "finite v20 identity is accepted");
        check(V5S1WorldNbt.requireGenerationIdentity(V5S1PlayableChunkGenerator.SECOND_ORDER_TRIBUTARY_GENERATION_IDENTITY)
                .equals(V5S1PlayableChunkGenerator.SECOND_ORDER_TRIBUTARY_GENERATION_IDENTITY), "playable v20 identity is accepted");
        check(V5S1WorldNbt.requireGenerationIdentity(V5S1ChunkGenerator.VARIABLE_TRIBUTARY_WIDTH_GENERATION_IDENTITY)
                .equals(V5S1ChunkGenerator.VARIABLE_TRIBUTARY_WIDTH_GENERATION_IDENTITY), "v19 remains accepted");

        var v19 = V5S1SceneGenerator.initialMeshForModel(
                V5S1SceneGenerator.VARIABLE_TRIBUTARY_WIDTH_MODEL_VERSION, request);
        var v20 = V5S1SceneGenerator.initialMeshForModel(
                V5S1SceneGenerator.SECOND_ORDER_TRIBUTARY_MODEL_VERSION, request);
        check(v19.edges().equals(v20.edges()) && v19.routingOnlyEdges().equals(v20.routingOnlyEdges()),
                "v20 preserves the routing graph");
        boolean branchChanged = false;
        for (int i = 0; i < v19.nodes().size(); i++) {
            var before = v19.nodes().get(i);
            var after = v20.nodes().get(i);
            check(before.id().equals(after.id()), "node IDs remain stable");
            check(before.parameters().equals(after.parameters()), "material inputs remain stable");
            check(before.areaSquareMetres() == after.areaSquareMetres(), "control-volume areas remain stable");
            if (before.bedrockYMetres() != after.bedrockYMetres()) {
                double x = before.xMetres() / request.cellSizeMetres();
                check(x >= .045 * (request.width() - 1) && x <= .305 * (request.width() - 1),
                        "changed nodes stay in the declared branch reach");
                branchChanged = true;
            }
        }
        check(branchChanged, "v20 adds a visible second-order branch");
        var referenceArea = V5S1InheritedTributaries.referenceCatchmentArea(V5S1SceneGenerator.initialMesh(request,
                V5S1InheritedWeakBand.create(request), false));
        double sampleX = 2.5;
        double sampleZ = 2.3;
        var baseline = V5S1InheritedTributaries.incisionsMetres(request, sampleX, sampleZ, referenceArea, false);
        var first = V5S1InheritedTributaries.incisionsMetres(request, sampleX, sampleZ, referenceArea, true);
        var repeated = V5S1InheritedTributaries.incisionsMetres(request, sampleX, sampleZ, referenceArea, true);
        check(first > baseline, "sample lies inside the new branch envelope");
        check(Double.doubleToLongBits(first) == Double.doubleToLongBits(repeated), "branch is deterministic");
        var scene = V5S1SceneGenerator.generateModel(V5S1SceneGenerator.SECOND_ORDER_TRIBUTARY_MODEL_VERSION, request);
        check(scene.history().context().parentId().equals(V5S1SceneGenerator.SECOND_ORDER_TRIBUTARY_MODEL_VERSION),
                "history records v20 identity");
        try {
            check(V5S1Archive.read(V5S1Archive.write(scene)).fingerprint().equals(scene.fingerprint()),
                    "v20 archive round-trip preserves fingerprint");
        } catch (java.io.IOException invalid) {
            throw new AssertionError("v20 archive round-trip failed", invalid);
        }
        System.out.println("V5_S1_SECOND_ORDER_TRIBUTARY_OK checks=15");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
