package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseDryBedrockSlopeFailure;
import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Mesh;
import java.util.ArrayList;
import java.util.TreeMap;

/** Explicit, uncalibrated inherited source inventory experiment; never a saved-model default. */
final class V5S1HeterogeneousFailureLayer {
    static final String MODEL = "v5-s1-experimental-heterogeneous-failure-layer-history-v34";
    static final double SHALLOW_DEPTH_METRES = 1;
    static final double DEEP_DEPTH_METRES = 4;

    enum Layer { INHERITED_LITHOLOGY, INHERITED_BAND, UNIFORM_SHALLOW_CONTROL, UNIFORM_DEEP_CONTROL }

    private V5S1HeterogeneousFailureLayer() {}

    static Mesh initialMesh(V5S1SceneRequest request) {
        return V5S1SceneGenerator.withExperimentalContext(
                V5S1SceneGenerator.experimentalFiniteSourceFillInitialMesh(request), MODEL, request);
    }

    /** Absolute bases are fixed once from the initial mesh, never lowered again after release. */
    static SparseDryBedrockSlopeFailure failure(V5S1SceneRequest request, Mesh mesh, Layer layer) {
        var original = V5S1SceneGenerator.dryFailure(request, mesh, true, false);
        var band = V5S1InheritedWeakBand.create(request);
        var bases = new TreeMap<String, Double>();
        for (var node : mesh.nodes()) {
            double depth = switch (layer) {
                case INHERITED_LITHOLOGY -> switch (V5S1Lithology.at(request.seed(), node.xMetres(), node.zMetres())) {
                    case RESISTANT_GRANITE -> SHALLOW_DEPTH_METRES;
                    case WEAKER_SANDSTONE -> DEEP_DEPTH_METRES;
                };
                case UNIFORM_SHALLOW_CONTROL -> SHALLOW_DEPTH_METRES;
                case UNIFORM_DEEP_CONTROL -> DEEP_DEPTH_METRES;
                case INHERITED_BAND -> SHALLOW_DEPTH_METRES + (DEEP_DEPTH_METRES - SHALLOW_DEPTH_METRES)
                        * (band.streamMultiplierAt(node.xMetres(), node.zMetres()) - 1);
            };
            bases.put(node.id(), node.bedrockYMetres() - depth);
        }
        return new SparseDryBedrockSlopeFailure(mesh, original.parameters(), original.strengthsByNodeId(),
                original.releasePolicy(), bases, original.parameterEvidence()
                        + "; v34 replaces uniform depth with " + layer
                        + "; hypothetical inherited susceptible layer: granite 1 m, sandstone 4 m;"
                        + " rejected band control: depth=1+3*(existing stream multiplier-1); fixed absolute bases;"
                        + " uncalibrated input inventory, no simulated weathering or fracture-depth law");
    }

    static V5S1Scene generate(V5S1SceneRequest request) {
        return generate(request, Layer.INHERITED_LITHOLOGY);
    }

    static V5S1Scene generate(V5S1SceneRequest request, Layer layer) {
        Mesh mesh = initialMesh(request);
        var plan = V5S1SceneGenerator.plan(request);
        var failure = failure(request, mesh, layer);
        var history = SparseLandscapeEvolution.evolveWithRegolithTalusAndDryFailure(mesh, plan,
                V5S1SceneGenerator.regolith(request, mesh), V5S1SceneGenerator.talus(mesh), failure);
        history.requireComplete();
        var initial = new java.util.HashMap<String, Double>();
        mesh.nodes().forEach(n -> initial.put(n.id(), n.bedrockYMetres()));
        var columns = new ArrayList<V5S1Scene.Column>();
        for (int z = 0; z < request.depth(); z++) for (int x = 0; x < request.width(); x++) {
            var n = history.node(V5S1SceneGenerator.nodeId(x, z));
            columns.add(new V5S1Scene.Column(x, z, initial.get(n.id()), n.bedrockYMetres(),
                    n.sedimentBulkThicknessMetres()));
        }
        for (int z = 0; z < request.depth() - 1; z++) for (int x = 0; x < request.width() - 1; x++) {
            var n = history.node(V5S1SceneGenerator.centreId(x, z));
            columns.add(new V5S1Scene.Column(x, z, initial.get(n.id()), n.bedrockYMetres(),
                    n.sedimentBulkThicknessMetres()));
        }
        var scene = new V5S1Scene(request, columns, history,
                SparseHistoryReconstruction.freeze(mesh, plan, history, V5S1SceneGenerator.triangles(request)));
        V5S1Checks.requireC1(scene, mesh, plan, failure);
        return scene;
    }
}
