package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Same-host transport counterfactual; engineering sensitivity, not grain-mixture calibration. */
public final class V5S1MaterialTransportTest {
    private static int checks;

    public static void main(String[] args) {
        var request = V5S1SceneRequest.defaultScene(73);
        var band = V5S1InheritedWeakBand.create(request);
        var materialMesh = V5S1SceneGenerator.initialMesh(request, band, true);
        var uniformMesh = V5S1SceneGenerator.initialMesh(request, band, true, false);
        requireOnlyDiffusivityChanged(request, materialMesh, uniformMesh);
        var noSwales = V5S1SceneGenerator.initialMesh(request, band, false);
        check(noSwales.nodes().stream().allMatch(n -> n.parameters().diffusivitySquareMetresPerYear()
                        == V5S1Lithology.at(request.seed(), n.xMetres(), n.zMetres())
                            .sedimentDiffusivitySquareMetresPerYear()),
                "three-argument no-swales control retains material transport by default");

        var material = V5S1SceneGenerator.generate(request);
        var uniform = scene(request, uniformMesh);
        check(material.history().initialNodes().equals(uniform.history().initialNodes()),
                "executed counterfactuals begin with identical geometry and physical stocks");
        requireBalances(material.history(), "material");
        requireBalances(uniform.history(), "uniform");
        check(material.history().solidBalance().hillslopeTransferredCubicMetres() > 0
                        && uniform.history().solidBalance().hillslopeTransferredCubicMetres() > 0,
                "both completed executions transport actual existing sediment");
        check(material.history().transfers().stream().anyMatch(t ->
                        t.kind() == SparseLandscapeEvolution.TransferKind.HILLSLOPE && t.solidCubicMetres() > 0),
                "material-dependent diffusion has a positive executed transport debit and credit");

        var graph = new RoutingGraph(materialMesh);
        requireDrainage(graph, initialElevations(materialMesh), request, "initial");
        requireDrainage(graph, stateElevations(material.history().history().getFirst().after()), request, "warm");
        requireDrainage(graph, stateElevations(material.history().nodes()), request, "final");

        var materialField = material.reconstruction().finalField();
        var uniformField = uniform.reconstruction().finalField();
        var materialBlocks = V5S1BlockMapper.map(material);
        var uniformBlocks = V5S1BlockMapper.map(uniform);
        check(materialBlocks.size() == uniformBlocks.size(), "counterfactual native support is identical");
        int continuousCoverColumns = 0, nativeTerrainColumns = 0, nativeSedimentColumns = 0;
        double maximumCoverDifference = 0, maximumSurfaceDifference = 0;
        V5S1BlockColumn maximumCoverWitness = null, integerWitness = null;
        for (int i = 0; i < materialBlocks.size(); i++) {
            var a = materialBlocks.get(i);
            var b = uniformBlocks.get(i);
            check(a.x() == b.x() && a.z() == b.z() && a.lithology() == b.lithology(),
                    "native counterfactuals align on the same metre coordinate and inherited rock");
            var ap = materialField.sample(a.x(), a.z());
            var bp = uniformField.sample(a.x(), a.z());
            double coverDifference = Math.abs(ap.bulkSedimentThicknessMetres() - bp.bulkSedimentThicknessMetres());
            double surfaceDifference = Math.abs(ap.surfaceYMetres() - bp.surfaceYMetres());
            if (coverDifference > 1e-9) continuousCoverColumns++;
            if (coverDifference > maximumCoverDifference) {
                maximumCoverDifference = coverDifference;
                maximumCoverWitness = a;
            }
            maximumSurfaceDifference = Math.max(maximumSurfaceDifference, surfaceDifference);
            if (a.surfaceY() != b.surfaceY() || a.bedrockTopY() != b.bedrockTopY()) nativeTerrainColumns++;
            if (a.surfaceY() - a.bedrockTopY() != b.surfaceY() - b.bedrockTopY()) {
                nativeSedimentColumns++;
                if (integerWitness == null) integerWitness = a;
            }
        }
        check(continuousCoverColumns > 0 && maximumCoverDifference > 1e-9,
                "local material transport changes the actual continuous final sediment-cover field");
        check(nativeTerrainColumns > 0 && nativeSedimentColumns > 0,
                "transport changes native one-metre terrain and integer sediment thickness, not only parameters");
        check(maximumSurfaceDifference > 1e-9, "material transport changes the continuous final terrain surface");
        printWitness("maximum-cover", maximumCoverWitness, material, uniform);
        printWitness("integer-sediment", integerWitness, material, uniform);
        printProfile(maximumCoverWitness, material, uniform);
        System.out.println("V5_S1_MATERIAL_TRANSPORT_OK checks=" + checks
                + " continuous_cover_columns=" + continuousCoverColumns
                + " max_cover_difference_m=" + maximumCoverDifference
                + " max_surface_difference_m=" + maximumSurfaceDifference
                + " native_integer_columns=" + nativeTerrainColumns
                + " native_sediment_columns=" + nativeSedimentColumns
                + " material_hillslope_m3=" + material.history().solidBalance().hillslopeTransferredCubicMetres()
                + " uniform_hillslope_m3=" + uniform.history().solidBalance().hillslopeTransferredCubicMetres()
                + " material_fingerprint=" + material.fingerprint() + " uniform_fingerprint=" + uniform.fingerprint()
                + " calibrated=false native_sections=false actual_world=false");
    }

    private static void requireOnlyDiffusivityChanged(V5S1SceneRequest request,
                                                     SparseLandscapeEvolution.Mesh material,
                                                     SparseLandscapeEvolution.Mesh uniform) {
        check(material.context().equals(uniform.context()) && material.edges().equals(uniform.edges())
                        && material.routingOnlyEdges().equals(uniform.routingOnlyEdges())
                        && material.ports().equals(uniform.ports())
                        && material.boundaryNodeIds().equals(uniform.boundaryNodeIds()),
                "transport counterfactual preserves topology, physical distances, boundaries, and context");
        check(material.nodes().size() == uniform.nodes().size(), "transport comparison preserves every solver node");
        var materialRegolith = V5S1SceneGenerator.regolith(request, material);
        var uniformRegolith = V5S1SceneGenerator.regolith(request, uniform);
        check(V5S1SceneGenerator.dryFailure(request, material).strengthsByNodeId()
                        .equals(V5S1SceneGenerator.dryFailure(request, uniform).strengthsByNodeId()),
                "transport counterfactual retains every inherited dry-failure strength");
        int granite = 0, sandstone = 0;
        for (int i = 0; i < material.nodes().size(); i++) {
            var a = material.nodes().get(i);
            var b = uniform.nodes().get(i);
            var p = a.parameters();
            var lithology = V5S1Lithology.at(request.seed(), a.xMetres(), a.zMetres());
            double expected = lithology == V5S1Lithology.RESISTANT_GRANITE ? .015 : .045;
            check(p.diffusivitySquareMetresPerYear() == expected
                            && b.parameters().diffusivitySquareMetresPerYear()
                                == V5S1SceneGenerator.SEDIMENT_DIFFUSIVITY_SQUARE_METRES_PER_YEAR,
                    "every corner and centre receives its fixed host proxy or exact uniform reference");
            var normalized = new SparseLandscapeEvolution.Node(a.id(), a.xMetres(), a.zMetres(),
                    a.areaSquareMetres(), a.bedrockYMetres(), a.sedimentBulkThicknessMetres(), a.porosity(),
                    a.rainfallMetresPerYear(), a.runoffFraction(), new SparseLandscapeEvolution.Parameters(
                            b.parameters().diffusivitySquareMetresPerYear(), p.streamErodibility(),
                            p.transportConcentration(), p.minimumChannelDischargeCubicMetresPerSecond()));
            check(normalized.equals(b), "only diffusivity changes; initial bed, cover, K, rainfall and stock remain exact");
            check(materialRegolith.parameters(a.id()).equals(uniformRegolith.parameters(a.id())),
                    "transport comparison preserves each regolith constitutive parameter");
            if (lithology == V5S1Lithology.RESISTANT_GRANITE) granite++; else sandstone++;
        }
        check(granite > 0 && sandstone > 0, "both inherited transport domains intersect the real production mesh");
    }

    private static V5S1Scene scene(V5S1SceneRequest request, SparseLandscapeEvolution.Mesh mesh) {
        var plan = V5S1SceneGenerator.plan(request);
        var history = SparseLandscapeEvolution.evolveWithRegolithTalusAndDryFailure(mesh, plan,
                V5S1SceneGenerator.regolith(request, mesh), V5S1SceneGenerator.talus(mesh),
                V5S1SceneGenerator.dryFailure(request, mesh));
        history.requireComplete();
        var initial = initialElevations(mesh);
        var columns = new ArrayList<V5S1Scene.Column>();
        for (int z = 0; z < request.depth(); z++) for (int x = 0; x < request.width(); x++)
            addColumn(columns, initial, history, V5S1SceneGenerator.nodeId(x, z), x, z);
        for (int z = 0; z < request.depth() - 1; z++) for (int x = 0; x < request.width() - 1; x++)
            addColumn(columns, initial, history, V5S1SceneGenerator.centreId(x, z), x, z);
        var frozen = SparseHistoryReconstruction.freeze(mesh, plan, history, V5S1SceneGenerator.triangles(request));
        return new V5S1Scene(request, columns, history, frozen);
    }

    private static void addColumn(List<V5S1Scene.Column> columns, Map<String, Double> initial,
                                  SparseLandscapeEvolution.Result history, String id, int x, int z) {
        var end = history.node(id);
        columns.add(new V5S1Scene.Column(x, z, initial.get(id), end.bedrockYMetres(), end.sedimentBulkThicknessMetres()));
    }

    private static void requireBalances(SparseLandscapeEvolution.Result history, String label) {
        history.requireComplete();
        var solid = history.solidBalance();
        var water = history.waterBalance();
        double solidScale = solid.initialSedimentCubicMetres() + solid.detachedBedrockCubicMetres()
                + solid.suppliedSourceCubicMetres();
        double waterScale = water.rainfallCubicMetres() + water.boundaryInflowCubicMetres();
        check(Math.abs(solid.residualCubicMetres()) <= Math.max(1e-6, solidScale * 1e-9),
                label + " completed solid ledger closes under the unchanged solver tolerance");
        check(Math.abs(water.residualCubicMetres()) <= Math.max(1e-6, waterScale * 1e-9),
                label + " completed water ledger closes under the unchanged solver tolerance");
        check(history.history().size() == 4 && history.history().stream().allMatch(h -> h.complete()),
                label + " completes warm, failure, post-failure reworking, and final dry settlement epochs");
        check(water.outletExportCubicMetres() > 0 && water.retainedRunoffCubicMetres() == 0,
                label + " rainfall drains through the existing outlet without retained runoff");
    }

    private static Map<String, Double> initialElevations(SparseLandscapeEvolution.Mesh mesh) {
        var values = new HashMap<String, Double>();
        mesh.nodes().forEach(n -> values.put(n.id(), n.surfaceYMetres()));
        return values;
    }

    private static Map<String, Double> stateElevations(List<SparseLandscapeEvolution.NodeState> states) {
        var values = new HashMap<String, Double>();
        states.forEach(n -> values.put(n.id(), n.surfaceYMetres()));
        return values;
    }

    private static void requireDrainage(RoutingGraph graph, Map<String, Double> elevations,
                                        V5S1SceneRequest request, String phase) {
        String outlet = V5S1SceneGenerator.nodeId(request.outletX(), request.outletZ());
        for (String id : graph.nodes.keySet())
            check(graph.route(elevations, id).getLast().equals(outlet), phase + " drains every node to the supported outlet");
        var north = graph.route(elevations, "2:4");
        var south = graph.route(elevations, "2:12");
        var shared = new HashSet<>(north);
        shared.retainAll(south);
        double latestConfluenceX = (request.width() - 1) * request.cellSizeMetres() - 64;
        check(shared.stream().anyMatch(id -> !id.equals("2:4") && !id.equals("2:12")
                        && graph.nodes.get(id).xMetres() <= latestConfluenceX),
                phase + " tributaries join at least 64 metres inside the east boundary");
        System.out.println("V5_S1_MATERIAL_TRANSPORT_ROUTES phase=" + phase + " north=" + north + " south=" + south);
    }

    private static final class RoutingGraph {
        final Map<String, SparseLandscapeEvolution.Node> nodes = new HashMap<>();
        final Map<String, Set<String>> adjacent = new HashMap<>();
        RoutingGraph(SparseLandscapeEvolution.Mesh mesh) {
            mesh.nodes().forEach(n -> { nodes.put(n.id(), n); adjacent.put(n.id(), new HashSet<>()); });
            mesh.edges().forEach(e -> connect(e.a(), e.b()));
            mesh.routingOnlyEdges().forEach(e -> connect(e.a(), e.b()));
        }
        void connect(String a, String b) { adjacent.get(a).add(b); adjacent.get(b).add(a); }
        List<String> route(Map<String, Double> elevations, String source) {
            var path = new ArrayList<String>();
            var seen = new HashSet<String>();
            String current = source;
            for (int step = 0; step < nodes.size(); step++) {
                if (!seen.add(current)) throw new AssertionError("routing loop at " + current);
                path.add(current);
                String best = null;
                double steepest = 0;
                var from = nodes.get(current);
                for (String candidate : adjacent.get(current)) {
                    var to = nodes.get(candidate);
                    double slope = (elevations.get(current) - elevations.get(candidate))
                            / Math.hypot(from.xMetres() - to.xMetres(), from.zMetres() - to.zMetres());
                    if (slope > 0 && (slope > steepest || slope == steepest
                            && (best == null || candidate.compareTo(best) < 0))) {
                        best = candidate; steepest = slope;
                    }
                }
                if (best == null) return path;
                current = best;
            }
            throw new AssertionError("route exceeded finite node count");
        }
    }

    private static void printWitness(String label, V5S1BlockColumn at, V5S1Scene material, V5S1Scene uniform) {
        var a = V5S1BlockMapper.column(material, at.x(), at.z());
        var b = V5S1BlockMapper.column(uniform, at.x(), at.z());
        var ap = material.reconstruction().finalField().sample(at.x(), at.z());
        var bp = uniform.reconstruction().finalField().sample(at.x(), at.z());
        int offsetX = V5S1BlockMapper.extentBlocks(material.request().width(), material.request().cellSizeMetres()) / 2;
        int offsetZ = V5S1BlockMapper.extentBlocks(material.request().depth(), material.request().cellSizeMetres()) / 2;
        System.out.println("V5_S1_MATERIAL_TRANSPORT_VIEW label=" + label
                + " world_xyz=" + (at.x() - offsetX) + "," + (a.highestOccupiedY() + 3) + "," + (at.z() - offsetZ)
                + " local_xz=" + at.x() + "," + at.z() + " host=" + a.lithology()
                + " material_bed_surface=" + a.bedrockTopY() + "," + a.surfaceY()
                + " uniform_bed_surface=" + b.bedrockTopY() + "," + b.surfaceY()
                + " material_cover_m=" + ap.bulkSedimentThicknessMetres()
                + " uniform_cover_m=" + bp.bulkSedimentThicknessMetres());
    }

    private static void printProfile(V5S1BlockColumn at, V5S1Scene material, V5S1Scene uniform) {
        int extent = V5S1BlockMapper.extentBlocks(material.request().width(), material.request().cellSizeMetres());
        var samples = new ArrayList<String>();
        for (int offset : new int[]{-16, -8, 0, 8, 16}) {
            int x = Math.max(0, Math.min(extent, at.x() + offset));
            var a = material.reconstruction().finalField().sample(x, at.z());
            var b = uniform.reconstruction().finalField().sample(x, at.z());
            samples.add(x + ":" + at.z() + ":" + a.bulkSedimentThicknessMetres() + "/" + b.bulkSedimentThicknessMetres());
        }
        System.out.println("V5_S1_MATERIAL_TRANSPORT_COVER_PROFILE local_xz_material_uniform_m=" + samples);
    }

    private static void check(boolean value, String label) {
        checks++;
        if (!value) throw new AssertionError(label);
    }
}
