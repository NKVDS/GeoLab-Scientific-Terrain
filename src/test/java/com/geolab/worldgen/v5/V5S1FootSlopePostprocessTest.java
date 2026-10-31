package com.geolab.worldgen.v5;

import java.util.List;
import java.util.Map;
import com.geolab.worldgen.natural.SparseFootSlopeAccumulation;

public final class V5S1FootSlopePostprocessTest {
    public static void main(String[] args) {
        var scene = V5S1SceneGenerator.generate(V5S1SceneRequest.defaultScene(73));
        var result = V5S1FootSlopePostprocess.evaluate(scene, List.of(), Map.of(), .7, 1e-7, 1e-7,
                100, 0, 0, 8, 8);
        require(!result.productionConnected(), "postprocess must not claim production connection");
        require(result.sceneFingerprint().equals(scene.fingerprint()), "scene identity");
        require(result.historyFingerprint().equals(scene.history().fingerprint()), "history identity");
        require(result.reconstructionFingerprint().equals(scene.reconstruction().fingerprint()), "reconstruction identity");
        require(result.projection().requestedSolidCubicMetres() == 0, "empty transaction has no deposit");
        var repeated = V5S1FootSlopePostprocess.evaluate(scene, List.of(), Map.of(), .7, 1e-7, 1e-7,
                100, 0, 0, 8, 8);
        require(result.fingerprint().equals(repeated.fingerprint()), "deterministic identity");
        var mesh = V5S1SceneGenerator.initialMeshForModel(scene.history().context().parentId(), scene.request());
        String donor = null, receiver = null;
        for (var edge : mesh.edges()) {
            var a = scene.history().node(edge.a());
            var b = scene.history().node(edge.b());
            var high = a.surfaceYMetres() > b.surfaceYMetres() ? a : b;
            var low = high == a ? b : a;
            if (high.sedimentSolidCubicMetres() > 1e-5
                    && high.surfaceYMetres() - low.surfaceYMetres() > 1e-4 * edge.distanceMetres() + 1e-6) {
                donor = high.id(); receiver = low.id(); break;
            }
        }
        require(donor != null, "fixture has a downhill sediment route");
        var funded = V5S1FootSlopePostprocess.evaluate(scene,
                List.of(new SparseFootSlopeAccumulation.Route("route", List.of(donor, receiver))),
                Map.of(receiver, 1.0), 1e-4, 1e-7, 1e-7, 100, -1000, -1000, 1, 1);
        require(funded.projection().requestedSolidCubicMetres() > 0, "funded transaction");
        require(funded.projection().depositedSolidCubicMetres() == 0, "unsupported window cannot deposit");
        require(Math.abs(funded.projection().omittedSolidCubicMetres()
                - funded.projection().requestedSolidCubicMetres()) < 1e-7, "omission conserves budget");
        var foreign = V5S1SceneGenerator.generate(V5S1SceneRequest.defaultScene(74));
        var mismatched = new V5S1Scene(scene.request(), scene.columns(), scene.history(), foreign.reconstruction(), scene.snow());
        try {
            V5S1FootSlopePostprocess.evaluate(mismatched, List.of(), Map.of(), .7, 1e-7, 1e-7,
                    100, 0, 0, 8, 8);
            throw new AssertionError("foreign reconstruction accepted");
        } catch (IllegalArgumentException expected) {
            require(expected.getMessage().contains("reconstruction"), "foreign reconstruction rejected");
        }
        try {
            V5S1FootSlopePostprocess.evaluate(scene, List.of(), Map.of(), .7, 1e-7, 1e-7,
                    100, 0, 0, 65537, 1);
            throw new AssertionError("oversized window accepted");
        } catch (IllegalArgumentException expected) {
            require(expected.getMessage().contains("window"), "window bound");
        }
        System.out.println("V5_S1_FOOT_SLOPE_POSTPROCESS_OK checks=12 production_connected=false");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
