package com.geolab.worldgen.v5;

import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.natural.SparseFootSlopeAccumulation;
import com.geolab.worldgen.natural.SparseFootSlopeNativeProjection;
import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import java.util.ArrayList;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/** Read-only, hypothetical F08 transaction on a verified final S1 state. */
public final class V5S1FootSlopePostprocess {
    private static final String VERSION = "v5-s1-foot-slope-postprocess-v2-footprint";
    private static final int MAX_SAMPLES = 65536;

    public record Result(String sceneFingerprint, String historyFingerprint, String meshFingerprint,
                         String talusFingerprint, String reconstructionFingerprint,
                         SparseFootSlopeAccumulation.Result transaction,
                         SparseFootSlopeNativeProjection.Result projection, String fingerprint) {
        public boolean productionConnected() { return false; }
    }

    private V5S1FootSlopePostprocess() {}

    public static Result evaluate(V5S1Scene scene, java.util.List<SparseFootSlopeAccumulation.Route> routes,
                                  Map<String, Double> capacities, double criticalSlope,
                                  double heightTolerance, double volumeTolerance, int maximumMoves,
                                  int minX, int minZ, int width, int depth) {
        Objects.requireNonNull(scene);
        if (width < 1 || depth < 1 || (long) width * depth > MAX_SAMPLES
                || (long) minX + width - 1 > Integer.MAX_VALUE
                || (long) minZ + depth - 1 > Integer.MAX_VALUE)
            throw new IllegalArgumentException("Invalid or excessive native sample window");
        var history = scene.history();
        history.requireComplete();
        var mesh = V5S1SceneGenerator.initialMeshForModel(history.context().parentId(), scene.request());
        if (!mesh.fingerprint().equals(history.meshFingerprint()))
            throw new IllegalArgumentException("Foreign scene mesh");
        var talus = V5S1SceneGenerator.talus(mesh);
        if (history.talusModel().isEmpty() || !talus.fingerprint().equals(history.talusModel().orElseThrow().fingerprint()))
            throw new IllegalArgumentException("Foreign scene talus model");
        var plan = V5S1SceneGenerator.plan(scene.request());
        if (!history.planFingerprint().equals(plan.fingerprint())) {
            plan = V5S1SceneGenerator.planLegacyV14(scene.request());
            if (!history.planFingerprint().equals(plan.fingerprint()))
                throw new IllegalArgumentException("Foreign scene history plan");
        }
        var reconstruction = SparseHistoryReconstruction.freeze(mesh, plan, history,
                V5S1SceneGenerator.triangles(scene.request()));
        if (!reconstruction.fingerprint().equals(scene.reconstruction().fingerprint()))
            throw new IllegalArgumentException("Foreign scene reconstruction");

        var finalNodes = new ArrayList<SparseLandscapeEvolution.Node>();
        var stock = new TreeMap<String, Double>();
        for (var node : mesh.nodes()) {
            var end = history.node(node.id());
            finalNodes.add(new SparseLandscapeEvolution.Node(node.id(), node.xMetres(), node.zMetres(),
                    node.areaSquareMetres(), end.bedrockYMetres(), end.sedimentBulkThicknessMetres(),
                    node.porosity(), node.rainfallMetresPerYear(), node.runoffFraction(), node.parameters()));
            stock.put(node.id(), end.sedimentSolidCubicMetres());
        }
        var finalMesh = new SparseLandscapeEvolution.Mesh(mesh.context(), finalNodes, mesh.edges(),
                mesh.boundaryNodeIds(), mesh.ports(), mesh.disjointAreaEvidence(), mesh.completeExteriorSupport(),
                mesh.completeBoundaryEvidence(), mesh.routingOnlyEdges());
        var transaction = SparseFootSlopeAccumulation.settle(finalMesh, stock, routes, capacities,
                criticalSlope, heightTolerance, volumeTolerance, maximumMoves);
        // Receiver capacity is a property of the complete one-metre footprint,
        // not of the value at its south-west corner. Use the exact clipped
        // piecewise-linear integral so sloping triangles cannot create or lose
        // solid capacity through point-sample aliasing.
        var samples = reconstruction.finalField().sampleNativeFootprints(minX, minZ, width, depth);
        var ownership = new TreeMap<String, java.util.List<SparseFootSlopeNativeProjection.NativeCoordinate>>();
        transaction.finalSolidByNode().forEach((id, value) -> {
            if (value > transaction.initialSolidByNode().get(id)) ownership.put(id, new ArrayList<>());
        });
        for (var sample : samples.samples()) {
            if (!sample.supported()) continue;
            // Footprint samples represent [x,x+1]x[z,z+1]; ownership follows
            // the physical centre, with the existing deterministic tie-break.
            var basis = reconstruction.finalField().pointBasis(sample.column().xMetres(),
                    sample.column().zMetres(), count -> {});
            var owner = basis.weights().stream().max(java.util.Comparator
                    .comparingDouble(SparseHistoryReconstruction.BasisWeight::weight)
                    .thenComparing(SparseHistoryReconstruction.BasisWeight::nodeId, java.util.Comparator.reverseOrder()))
                    .orElseThrow().nodeId();
            if (ownership.containsKey(owner)) ownership.get(owner).add(
                    new SparseFootSlopeNativeProjection.NativeCoordinate(sample.x(), sample.z()));
        }
        var projection = SparseFootSlopeNativeProjection.project(transaction, samples, ownership, volumeTolerance);
        String fingerprint = GeologicalHistory.digest(VERSION, scene.fingerprint(), history.fingerprint(),
                mesh.fingerprint(), talus.fingerprint(), reconstruction.fingerprint(), finalMesh.fingerprint(),
                transaction.fingerprint(), samples.fingerprint(), projection.fingerprint());
        return new Result(scene.fingerprint(), history.fingerprint(), mesh.fingerprint(), talus.fingerprint(),
                reconstruction.fingerprint(), transaction, projection, fingerprint);
    }
}
