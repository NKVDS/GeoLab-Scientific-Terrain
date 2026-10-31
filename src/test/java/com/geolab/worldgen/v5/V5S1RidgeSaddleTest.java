package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseHistoryReconstruction.Triangle;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Mesh;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Node;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;

/** Rejected experimental feasibility scenario: 16 m mesh, x=4..15/z=9..15, peaks x=7/11,
 * saddle x=9,z=12, profile offsets -12,0,12,24,16,8,16,24,12,0,-12,-24 m,
 * transverse fall 6 m/cell and two-cell smooth edge blend. Control fills the dip.
 * All dimensions and thresholds are uncalibrated and fixed before the first run. */
public final class V5S1RidgeSaddleTest {
    private static final String CENTRE = V5S1SceneGenerator.nodeId(9, 12);
    private V5S1RidgeSaddleTest() {}

    public static void main(String[] args) {
        var request = V5S1SceneRequest.defaultScene(73);
        Mesh activeMesh = V5S1SceneGenerator.experimentalRidgeSaddleInitialMesh(request, true);
        Mesh controlMesh = V5S1SceneGenerator.experimentalRidgeSaddleInitialMesh(request, false);
        Mesh baseline = V5S1SceneGenerator.experimentalFiniteSourceFillInitialMesh(request);
        var triangles = V5S1SceneGenerator.triangles(request);
        Map<String, Double> initial = heights(activeMesh);
        Map<String, Double> controlInitial = heights(controlMesh);
        String activeDrainage = drainage(activeMesh);
        String controlDrainage = drainage(controlMesh);
        String baselineDrainage = drainage(baseline);
        System.out.println("V27_REJECTED_INITIAL profile=" + profile(initial) + " centre_bands=" + centreBands(initial)
                + " control=" + profile(controlInitial)
                + " link=" + link(triangles, initial, CENTRE) + " active_drainage=" + activeDrainage
                + " control_drainage=" + controlDrainage + " v26_drainage=" + baselineDrainage);
        System.out.println("V27_ROUTING_NODE active=" + routingNode(activeMesh, "6:13")
                + " control=" + routingNode(controlMesh, "6:13")
                + " v26=" + routingNode(baseline, "6:13"));
        require(activeDrainage.equals("complete") && controlDrainage.equals("complete")
                && baselineDrainage.equals("complete"), "initial drainage unresolved; experiment rejected before evolution");

        V5S1Scene active = V5S1SceneGenerator.generateExperimentalRidgeSaddle(request, true);
        V5S1Scene control = V5S1SceneGenerator.generateExperimentalRidgeSaddle(request, false);
        Map<String, Double> result = new HashMap<>();
        activeMesh.nodes().forEach(n -> result.put(n.id(), active.history().node(n.id()).bedrockYMetres()));
        double difference = result.get(CENTRE) - control.history().node(CENTRE).bedrockYMetres();
        int mapped = V5S1BlockMapper.column(active, 9 * 16, 12 * 16).bedrockTopY()
                - V5S1BlockMapper.column(control, 9 * 16, 12 * 16).bedrockTopY();
        Mesh finalMesh = finalMesh(activeMesh, active);
        System.out.println("V27_FINAL profile=" + profile(result) + " centre_bands=" + centreBands(result)
                + " link=" + link(triangles, result, CENTRE)
                + " transverse=" + transverse(result) + " delta_m=" + difference + " mapped_diagnostic_delta=" + mapped
                + " drainage=" + drainage(finalMesh)
                + " solid_residual=" + active.history().solidBalance().residualCubicMetres()
                + " water_residual=" + active.history().waterBalance().residualCubicMetres());

        require(valid(triangles, initial), "initial field is not a resolved saddle");
        require(valid(triangles, result), "final field is not a resolved saddle");
        require(drainage(activeMesh).equals("complete") && drainage(finalMesh).equals("complete"),
                "initial or final drainage has an unresolved sink");
        require(difference <= -.5 && mapped <= -1, "saddle has no signed same-site mapped bedrock change");
        require(active.history().planFingerprint().equals(control.history().planFingerprint()), "chronology changed");
        require(activeMesh.edges().equals(baseline.edges())
                && activeMesh.routingOnlyEdges().equals(baseline.routingOnlyEdges())
                && activeMesh.boundaryNodeIds().equals(baseline.boundaryNodeIds()), "mesh topology changed");
        for (int i = 0; i < baseline.nodes().size(); i++) {
            Node before = baseline.nodes().get(i), after = activeMesh.nodes().get(i);
            require(before.id().equals(after.id()) && before.xMetres() == after.xMetres()
                    && before.zMetres() == after.zMetres() && before.areaSquareMetres() == after.areaSquareMetres()
                    && before.parameters().equals(after.parameters()) && before.porosity() == after.porosity()
                    && before.rainfallMetresPerYear() == after.rainfallMetresPerYear()
                    && before.runoffFraction() == after.runoffFraction()
                    && before.sedimentBulkThicknessMetres() == after.sedimentBulkThicknessMetres(),
                    "non-geometric node input changed");
        }
        require(V5S1SceneGenerator.dryFailure(request, baseline, true, true).strengthsByNodeId().equals(
                V5S1SceneGenerator.dryFailure(request, activeMesh, true, true).strengthsByNodeId()),
                "failure strength changed");
        V5S1Checks.requireC1(active, activeMesh, V5S1SceneGenerator.plan(request),
                V5S1SceneGenerator.dryFailure(request, activeMesh, true, true));
        V5S1Checks.requireC1(control, controlMesh, V5S1SceneGenerator.plan(request),
                V5S1SceneGenerator.dryFailure(request, controlMesh, true, true));
        negativeControls(activeMesh, triangles);
        System.out.println("V5_S1_V27_RIDGE_SADDLE_OK actual_world=false calibrated=false");
    }

    private static Map<String, Double> heights(Mesh mesh) {
        Map<String, Double> values = new HashMap<>();
        mesh.nodes().forEach(n -> values.put(n.id(), n.bedrockYMetres()));
        return values;
    }

    private static Mesh finalMesh(Mesh source, V5S1Scene scene) {
        var nodes = source.nodes().stream().map(n -> {
            var state = scene.history().node(n.id());
            return new Node(n.id(), n.xMetres(), n.zMetres(), n.areaSquareMetres(), state.bedrockYMetres(),
                    state.sedimentBulkThicknessMetres(), n.porosity(), n.rainfallMetresPerYear(),
                    n.runoffFraction(), n.parameters());
        }).toList();
        return new Mesh(source.context(), nodes, source.edges(), source.boundaryNodeIds(), source.ports(),
                source.disjointAreaEvidence(), source.completeExteriorSupport(), source.completeBoundaryEvidence(),
                source.routingOnlyEdges());
    }

    private static String drainage(Mesh mesh) {
        try { V5S1InheritedTributaries.referenceCatchmentArea(mesh); return "complete"; }
        catch (IllegalStateException failure) { return failure.getMessage(); }
    }

    private static String routingNode(Mesh mesh, String id) {
        Map<String, Node> nodes = new HashMap<>();
        mesh.nodes().forEach(node -> nodes.put(node.id(), node));
        Node focus = nodes.get(id);
        if (focus == null) return "missing=" + id;
        var neighbours = new java.util.TreeMap<String, String>();
        mesh.edges().forEach(edge -> addNeighbour(neighbours, nodes, id, edge.a(), edge.b(),
                "face:" + edge.id(), edge.distanceMetres()));
        mesh.routingOnlyEdges().forEach(edge -> addNeighbour(neighbours, nodes, id, edge.a(), edge.b(),
                "routing:" + edge.id(), edge.distanceMetres()));
        return "node=" + id + ",bedrock=" + focus.bedrockYMetres() + ",surface=" + focus.surfaceYMetres()
                + ",neighbors=" + neighbours;
    }

    private static void addNeighbour(Map<String, String> neighbours, Map<String, Node> nodes, String focus,
                                     String a, String b, String edge, double distance) {
        if (!a.equals(focus) && !b.equals(focus)) return;
        String id = a.equals(focus) ? b : a;
        Node node = nodes.get(id);
        neighbours.put(edge, id + "(bedrock=" + node.bedrockYMetres() + ",surface="
                + node.surfaceYMetres() + ",distance=" + distance + ")");
    }

    private static List<Double> profile(Map<String, Double> h) {
        var values = new ArrayList<Double>();
        for (int x = 5; x <= 13; x++) {
            values.add(h.get(V5S1SceneGenerator.nodeId(x, 12)));
            if (x < 13) values.add((h.get(V5S1SceneGenerator.nodeId(x, 12))
                    + h.get(V5S1SceneGenerator.nodeId(x + 1, 12))) / 2);
        }
        return values;
    }

    private static List<Double> centreBands(Map<String, Double> h) {
        var values = new ArrayList<Double>();
        for (int x = 5; x < 13; x++) {
            values.add(h.get(V5S1SceneGenerator.centreId(x, 11)));
            values.add(h.get(V5S1SceneGenerator.centreId(x, 12)));
        }
        return values;
    }

    private static List<Double> transverse(Map<String, Double> h) {
        return List.of(h.get(V5S1SceneGenerator.nodeId(9, 11)), h.get(CENTRE),
                h.get(V5S1SceneGenerator.nodeId(9, 13)));
    }

    private static boolean valid(List<Triangle> triangles, Map<String, Double> h) {
        double c = h.get(CENTRE), left = h.get(V5S1SceneGenerator.nodeId(7, 12));
        double right = h.get(V5S1SceneGenerator.nodeId(11, 12));
        return link(triangles, h, CENTRE).equals(List.of(2, 2))
                && link(triangles, h, V5S1SceneGenerator.nodeId(7, 12)).equals(List.of(1, 0))
                && link(triangles, h, V5S1SceneGenerator.nodeId(11, 12)).equals(List.of(1, 0))
                && left >= c + 2 && right >= c + 2
                && left > h.get(V5S1SceneGenerator.nodeId(6, 12))
                && left > h.get(V5S1SceneGenerator.nodeId(8, 12))
                && right > h.get(V5S1SceneGenerator.nodeId(10, 12))
                && right > h.get(V5S1SceneGenerator.nodeId(12, 12))
                && c >= h.get(V5S1SceneGenerator.nodeId(9, 11)) + 2
                && c >= h.get(V5S1SceneGenerator.nodeId(9, 13)) + 2
                && c > h.get(V5S1SceneGenerator.nodeId(9, 10))
                && c > h.get(V5S1SceneGenerator.nodeId(9, 14));
    }

    private static List<Integer> link(List<Triangle> triangles, Map<String, Double> h, String centre) {
        Map<String, Set<String>> adjacency = new HashMap<>();
        for (Triangle triangle : triangles) {
            var vertices = List.of(triangle.a(), triangle.b(), triangle.c());
            if (!vertices.contains(centre)) continue;
            var others = vertices.stream().filter(v -> !v.equals(centre)).toList();
            adjacency.computeIfAbsent(others.get(0), k -> new HashSet<>()).add(others.get(1));
            adjacency.computeIfAbsent(others.get(1), k -> new HashSet<>()).add(others.get(0));
        }
        if (adjacency.size() != 8 || adjacency.values().stream().anyMatch(neighbours -> neighbours.size() != 2)
                || adjacency.keySet().stream().anyMatch(id -> h.get(id).equals(h.get(centre)))) return List.of(-1, -1);
        return List.of(components(adjacency, id -> h.get(id) - h.get(centre), false),
                components(adjacency, id -> h.get(id) - h.get(centre), true));
    }

    private static int components(Map<String, Set<String>> graph, ToDoubleFunction<String> delta, boolean upper) {
        Set<String> remaining = new HashSet<>(graph.keySet());
        remaining.removeIf(id -> upper ? delta.applyAsDouble(id) <= 0 : delta.applyAsDouble(id) >= 0);
        int count = 0;
        while (!remaining.isEmpty()) {
            count++;
            var queue = new ArrayDeque<String>();
            String start = remaining.iterator().next(); remaining.remove(start); queue.add(start);
            while (!queue.isEmpty()) for (String next : graph.get(queue.remove()))
                if (remaining.remove(next)) queue.add(next);
        }
        return count;
    }

    private static void negativeControls(Mesh mesh, List<Triangle> triangles) {
        for (int fixture = 0; fixture < 4; fixture++) {
            final int kind = fixture;
            Map<String, Double> h = new HashMap<>();
            mesh.nodes().forEach(n -> {
                double x = n.xMetres() / 16 - 9, z = n.zMetres() / 16 - 12;
                double value = switch (kind) {
                    case 0 -> -x - Math.abs(z); // monotone ridge
                    case 1 -> Math.abs(x) + Math.abs(z); // trough
                    case 2 -> x * x - z * z - (x < -1 ? 100 : 0); // severed
                    default -> 0; // flat platform
                };
                h.put(n.id(), value);
            });
            require(!valid(triangles, h), "negative fixture accepted: " + fixture);
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError("v27 NO_GO: " + message);
    }
}
