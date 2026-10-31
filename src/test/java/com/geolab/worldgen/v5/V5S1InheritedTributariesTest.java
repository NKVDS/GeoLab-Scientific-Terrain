package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Graph and native-column regression for bounded inherited side swales. */
public final class V5S1InheritedTributariesTest {
    private static int checks;

    public static void main(String[] args) {
        var request = V5S1SceneRequest.defaultScene(73);
        var withSwales = scene(request, true);
        var withoutSwales = scene(request, false);
        var epochIds = V5S1SceneGenerator.plan(request).epochs().stream()
                .map(SparseLandscapeEvolution.Epoch::id).toList();
        check(epochIds.size() == 4 && withSwales.history().history().stream()
                        .map(SparseLandscapeEvolution.EpochHistory::epochId).toList().equals(epochIds)
                        && withoutSwales.history().history().stream()
                        .map(SparseLandscapeEvolution.EpochHistory::epochId).toList().equals(epochIds),
                "both swale counterfactuals execute every production epoch through final settlement");
        var initial = V5S1SceneGenerator.initialMesh(request);
        var noSwaleInitial = V5S1SceneGenerator.initialMesh(request, V5S1InheritedWeakBand.create(request), false);

        var initialById = nodeElevations(initial.nodes());
        var warmById = stateElevations(withSwales.history().history().getFirst().after());
        var finalById = stateElevations(withSwales.history().nodes());
        var northInitial = route(initial, initialById, "2:4");
        var southInitial = route(initial, initialById, "2:12");
        var northControl = route(noSwaleInitial, nodeElevations(noSwaleInitial.nodes()), "2:4");
        var southControl = route(noSwaleInitial, nodeElevations(noSwaleInitial.nodes()), "2:12");
        check(!northInitial.equals(northControl) || !southInitial.equals(southControl),
                "side-swale initial routes differ from the same-seed no-swales counterfactual");
        var northWarm = route(initial, warmById, "2:4");
        var southWarm = route(initial, warmById, "2:12");
        var northFinal = route(initial, finalById, "2:4");
        var southFinal = route(initial, finalById, "2:12");
        int initialSinks = sinkCount(initial, initialById);
        int warmSinks = sinkCount(initial, warmById);
        int finalSinks = sinkCount(initial, finalById);
        check(initialSinks == 0 && warmSinks == 0 && finalSinks == 0,
                "all finite nodes route to the declared east outlet on initial, pre-failure warm, and final v15 surfaces");
        requireInternalConfluence(northInitial, southInitial, "initial");
        requireInternalConfluence(northWarm, southWarm, "warm");
        requireInternalConfluence(northFinal, southFinal, "final");

        int changedInitialIntegerNodes = 0;
        for (var node : initial.nodes()) {
            int with = (int) Math.floor(initialById.get(node.id()));
            int control = (int) Math.floor(nodeElevations(noSwaleInitial.nodes()).get(node.id()));
            if (with != control) changedInitialIntegerNodes++;
        }
        var wetBlocks = V5S1BlockMapper.map(withSwales);
        var controlBlocks = V5S1BlockMapper.map(withoutSwales);
        int changedMappedColumns = 0;
        for (int i = 0; i < wetBlocks.size(); i++) {
            var a = wetBlocks.get(i);
            var b = controlBlocks.get(i);
            if (a.surfaceY() != b.surfaceY() || a.bedrockTopY() != b.bedrockTopY()) changedMappedColumns++;
        }
        check(changedInitialIntegerNodes > 0, "swales alter actual integer initial node elevations");
        var noSwaleInitialById = nodeElevations(noSwaleInitial.nodes());
        check(initial.nodes().stream().filter(n -> n.xMetres() == 0 || n.xMetres() == 256
                        || n.zMetres() == 0 || n.zMetres() == 256)
                        .allMatch(n -> initialById.get(n.id()).equals(noSwaleInitialById.get(n.id()))),
                "compact swale support leaves every finite boundary elevation unchanged");
        check(changedMappedColumns > 0, "same-seed no-swales history differs in mapped integer terrain columns");
        var bounds = new com.geolab.worldgen.metre.StagedMetrePatch.Bounds(0, 0, 256, 256);
        var dryHydrology = V5S1FinalWater.compile(withSwales, List.of(), bounds,
                new com.geolab.worldgen.natural.SparseFinalWaterVoxelPlan.Limits(100_000, 2_000_000, 12_000_000))
                .requireComplete();
        check(dryHydrology.accounting().observedContinuousWaterCubicMetres() == 0,
                "final hydrology completes without inventing water on the inherited swale surface");
        check(withSwales.history().waterBalance().outletExportCubicMetres() > 0,
                "executed rainfall has positive export through the declared east outlet");

        System.out.println("V5_S1_INHERITED_TRIBUTARIES_OK initial_routes=" + northInitial + "|" + southInitial
                + " warm_routes=" + northWarm + "|" + southWarm + " final_routes=" + northFinal + "|" + southFinal
                + " mapped_integer_columns=" + changedMappedColumns + " initial_integer_nodes="
                + changedInitialIntegerNodes + " sinks=" + initialSinks + "/" + warmSinks + "/" + finalSinks
                + " outlet_export_m3=" + withSwales.history().waterBalance().outletExportCubicMetres()
                + " hydrology_fingerprint=" + dryHydrology.fingerprint()
                + " checks=" + checks + " calibrated=false");
    }

    private static V5S1Scene scene(V5S1SceneRequest request, boolean swales) {
        var mesh = V5S1SceneGenerator.initialMesh(request, V5S1InheritedWeakBand.create(request), swales);
        var history = SparseLandscapeEvolution.evolveWithRegolithTalusAndDryFailure(mesh,
                V5S1SceneGenerator.plan(request), V5S1SceneGenerator.regolith(request, mesh),
                V5S1SceneGenerator.talus(mesh), V5S1SceneGenerator.dryFailure(request, mesh));
        history.requireComplete();
        var columns = new ArrayList<V5S1Scene.Column>();
        var initial = nodeElevations(mesh.nodes());
        for (int z = 0; z < request.depth(); z++) for (int x = 0; x < request.width(); x++) {
            String id = V5S1SceneGenerator.nodeId(x, z);
            var after = history.node(id);
            columns.add(new V5S1Scene.Column(x, z, initial.get(id), after.bedrockYMetres(),
                    after.sedimentBulkThicknessMetres()));
        }
        for (int z = 0; z < request.depth() - 1; z++) for (int x = 0; x < request.width() - 1; x++) {
            String id = V5S1SceneGenerator.centreId(x, z);
            var after = history.node(id);
            columns.add(new V5S1Scene.Column(x, z, initial.get(id), after.bedrockYMetres(),
                    after.sedimentBulkThicknessMetres()));
        }
        var reconstruction = SparseHistoryReconstruction.freeze(mesh, V5S1SceneGenerator.plan(request),
                history, V5S1SceneGenerator.triangles(request));
        var snow = V5S1SnowSnapshot.compile(request, history.fingerprint(), reconstruction.finalField(),
                V5S1SnowSnapshot.Forcing.development(request), V5S1SnowSnapshot.Limits.development());
        return new V5S1Scene(request, columns, history, reconstruction, snow);
    }

    private static Map<String, Double> nodeElevations(List<SparseLandscapeEvolution.Node> nodes) {
        var values = new HashMap<String, Double>();
        for (var node : nodes) values.put(node.id(), node.surfaceYMetres());
        return values;
    }

    private static Map<String, Double> stateElevations(List<SparseLandscapeEvolution.NodeState> nodes) {
        var values = new HashMap<String, Double>();
        for (var node : nodes) values.put(node.id(), node.bedrockYMetres() + node.sedimentBulkThicknessMetres());
        return values;
    }

    private static List<String> route(SparseLandscapeEvolution.Mesh mesh, Map<String, Double> elevation,
                                      String source) {
        var nodes = new HashMap<String, SparseLandscapeEvolution.Node>();
        var adjacent = new HashMap<String, Set<String>>();
        for (var node : mesh.nodes()) { nodes.put(node.id(), node); adjacent.put(node.id(), new HashSet<>()); }
        for (var edge : mesh.edges()) connect(adjacent, edge.a(), edge.b());
        for (var edge : mesh.routingOnlyEdges()) connect(adjacent, edge.a(), edge.b());
        var path = new ArrayList<String>();
        var seen = new HashSet<String>();
        String current = source;
        for (int step = 0; step < nodes.size(); step++) {
            path.add(current);
            if (!seen.add(current)) throw new AssertionError("routing loop at " + current);
            String best = null;
            double steepest = 0;
            var from = nodes.get(current);
            for (String candidate : adjacent.get(current)) {
                var to = nodes.get(candidate);
                double distance = Math.hypot(from.xMetres() - to.xMetres(), from.zMetres() - to.zMetres());
                double slope = (elevation.get(current) - elevation.get(candidate)) / distance;
                if (slope > 0 && (slope > steepest || (slope == steepest
                        && ("node/" + candidate).compareTo("node/" + best) < 0))) {
                    best = candidate;
                    steepest = slope;
                }
            }
            if (best == null) return List.copyOf(path);
            current = best;
        }
        throw new AssertionError("route exceeded finite mesh");
    }

    private static int sinkCount(SparseLandscapeEvolution.Mesh mesh, Map<String, Double> elevation) {
        int sinks = 0;
        for (var node : mesh.nodes()) {
            var path = route(mesh, elevation, node.id());
            if (!path.getLast().equals("16:8")) sinks++;
        }
        return sinks;
    }

    private static void requireInternalConfluence(List<String> a, List<String> b, String phase) {
        var shared = new HashSet<>(a);
        shared.retainAll(b);
        check(shared.stream().anyMatch(id -> {
            double x = Integer.parseInt(id.substring(0, id.indexOf(':'))) + (id.endsWith(":centre") ? .5 : 0);
            return x <= 12 && !id.equals("2:4") && !id.equals("2:12");
        }), phase + " tributary routes meet at a shared internal receiver");
        check(a.getLast().equals("16:8") && b.getLast().equals("16:8"),
                phase + " routes remain strictly downhill to the supported east outlet node");
    }

    private static void connect(Map<String, Set<String>> adjacent, String a, String b) {
        adjacent.get(a).add(b);
        adjacent.get(b).add(a);
    }

    private static void check(boolean value, String label) {
        checks++;
        if (!value) throw new AssertionError(label);
    }
}
