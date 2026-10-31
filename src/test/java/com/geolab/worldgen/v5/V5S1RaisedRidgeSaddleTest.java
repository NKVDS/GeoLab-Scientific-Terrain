package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseHistoryReconstruction.Triangle;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Mesh;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Node;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.NodeState;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Rejected fixed v28 experiment: debris blocks drainage; never native-world acceptance. */
public final class V5S1RaisedRidgeSaddleTest {
    private static final String SADDLE = V5S1SceneGenerator.nodeId(9, 12);
    private V5S1RaisedRidgeSaddleTest() {}

    public static void main(String[] args) {
        var request = V5S1SceneRequest.defaultScene(73);
        Mesh active = V5S1SceneGenerator.experimentalRaisedRidgeSaddleInitialMesh(request, true);
        Mesh control = V5S1SceneGenerator.experimentalRaisedRidgeSaddleInitialMesh(request, false);
        Mesh baseline = V5S1SceneGenerator.experimentalFiniteSourceFillInitialMesh(request);
        List<Triangle> triangles = V5S1SceneGenerator.triangles(request);
        Map<String, Double> a = heights(active), c = heights(control);
        String ad = drainage(active), cd = drainage(control), bd = drainage(baseline);
        System.out.println("V28_INITIAL active=" + profile(active) + " control=" + profile(control)
                + " v26=" + profile(baseline));
        System.out.println("V28_INITIAL links_active=" + links(triangles, a) + " links_control="
                + links(triangles, c) + " drainage_active=" + ad + " drainage_control=" + cd
                + " drainage_v26=" + bd);
        require(ad.equals("complete") && cd.equals("complete") && bd.equals("complete"), "initial drainage");
        require(valid(triangles, a), "initial active surface topology or profiles");
        require(nonSaddle(triangles, c), "initial control saddle or unresolved link");
        require(sameInputs(active, baseline) && sameInputs(control, baseline), "inputs other than elevation changed");

        V5S1Scene activeScene = V5S1SceneGenerator.generateExperimentalRaisedRidgeSaddle(request, true);
        V5S1Scene controlScene = V5S1SceneGenerator.generateExperimentalRaisedRidgeSaddle(request, false);
        V5S1Scene baselineScene = V5S1SceneGenerator.generateExperimentalFiniteSourceFill(request);
        boolean epochsComplete = checkEpochDrainage("active", active, activeScene);
        epochsComplete &= checkEpochDrainage("control", control, controlScene);
        epochsComplete &= checkEpochDrainage("v26", baseline, baselineScene);
        Mesh activeFinal = finalMesh(active, activeScene), controlFinal = finalMesh(control, controlScene);
        Mesh baselineFinal = finalMesh(baseline, baselineScene);
        Map<String, Double> af = heights(activeFinal), cf = heights(controlFinal);
        Map<String, Double> activeBedrock = bedrock(activeFinal), controlBedrock = bedrock(controlFinal);
        double surfaceDelta = af.get(SADDLE) - cf.get(SADDLE);
        double bedrockDelta = activeScene.history().node(SADDLE).bedrockYMetres()
                - controlScene.history().node(SADDLE).bedrockYMetres();
        int mappedDelta = V5S1BlockMapper.column(activeScene, 144, 192).bedrockTopY()
                - V5S1BlockMapper.column(controlScene, 144, 192).bedrockTopY();
        String afd = drainage(activeFinal), cfd = drainage(controlFinal), bfd = drainage(baselineFinal);
        System.out.println("V28_FINAL active=" + profile(activeFinal) + " control=" + profile(controlFinal)
                + " v26=" + profile(baselineFinal) + " bedrock_active=" + bedrockProfile(activeFinal)
                + " bedrock_control=" + bedrockProfile(controlFinal) + " bedrock_v26=" + bedrockProfile(baselineFinal)
                + " surface_links_active=" + links(triangles, af) + " surface_links_control=" + links(triangles, cf)
                + " surface_links_v26=" + links(triangles, heights(baselineFinal))
                + " bedrock_links_active=" + links(triangles, activeBedrock)
                + " bedrock_links_control=" + links(triangles, controlBedrock)
                + " bedrock_links_v26=" + links(triangles, bedrock(baselineFinal))
                + " drainage_active=" + afd + " drainage_control=" + cfd + " drainage_v26=" + bfd
                + " surface_delta=" + surfaceDelta
                + " bedrock_delta=" + bedrockDelta + " mapped_diagnostic_delta=" + mappedDelta);
        printBudget("active", activeScene);
        printBudget("control", controlScene);
        printBudget("v26", baselineScene);
        require(activeScene.history().nodes().stream().allMatch(n -> n.retainedRunoffCubicMetres() == 0)
                && controlScene.history().nodes().stream().allMatch(n -> n.retainedRunoffCubicMetres() == 0),
                "unsupported retained runoff after post-failure rainfall");
        require(epochsComplete, "epoch drainage unresolved");
        require(afd.equals("complete") && cfd.equals("complete"), "final drainage");
        require(valid(triangles, af), "final active surface topology or profiles");
        require(valid(triangles, activeBedrock), "final active bedrock topology or profiles");
        require(nonSaddle(triangles, cf), "final control saddle or unresolved link");
        require(surfaceDelta <= -.5 && bedrockDelta <= -.5 && mappedDelta <= -1, "same-site signed effect");
        require(activeScene.history().planFingerprint().equals(controlScene.history().planFingerprint()), "plan differs");
        System.out.println("V28_FEASIBLE actual_world=false calibrated=false");
    }

    private static boolean sameInputs(Mesh candidate, Mesh baseline) {
        if (!candidate.edges().equals(baseline.edges()) || !candidate.routingOnlyEdges().equals(baseline.routingOnlyEdges())
                || !candidate.boundaryNodeIds().equals(baseline.boundaryNodeIds())
                || candidate.nodes().size() != baseline.nodes().size()) return false;
        for (int i = 0; i < baseline.nodes().size(); i++) {
            Node a = candidate.nodes().get(i), b = baseline.nodes().get(i);
            if (!a.id().equals(b.id()) || a.xMetres() != b.xMetres() || a.zMetres() != b.zMetres()
                    || a.bedrockYMetres() < b.bedrockYMetres() || a.areaSquareMetres() != b.areaSquareMetres()
                    || (a.zMetres() <= 128 && a.bedrockYMetres() != b.bedrockYMetres())
                    || a.sedimentBulkThicknessMetres() != b.sedimentBulkThicknessMetres()
                    || a.porosity() != b.porosity() || a.rainfallMetresPerYear() != b.rainfallMetresPerYear()
                    || a.runoffFraction() != b.runoffFraction() || !a.parameters().equals(b.parameters())) return false;
        }
        return true;
    }

    private static Mesh finalMesh(Mesh mesh, V5S1Scene scene) {
        return meshWithStates(mesh, scene.history().nodes());
    }

    private static Mesh meshWithStates(Mesh mesh, List<NodeState> states) {
        Map<String, NodeState> byId = new HashMap<>();
        states.forEach(state -> byId.put(state.id(), state));
        var nodes = mesh.nodes().stream().map(n -> {
            var state = byId.get(n.id());
            return new Node(n.id(), n.xMetres(), n.zMetres(), n.areaSquareMetres(), state.bedrockYMetres(),
                    state.sedimentBulkThicknessMetres(), n.porosity(), n.rainfallMetresPerYear(),
                    n.runoffFraction(), n.parameters());
        }).toList();
        return new Mesh(mesh.context(), nodes, mesh.edges(), mesh.boundaryNodeIds(), mesh.ports(),
                mesh.disjointAreaEvidence(), mesh.completeExteriorSupport(), mesh.completeBoundaryEvidence(),
                mesh.routingOnlyEdges());
    }

    private static boolean checkEpochDrainage(String label, Mesh mesh, V5S1Scene scene) {
        boolean complete = true;
        for (var epoch : scene.history().history()) {
            Mesh beforeMesh = meshWithStates(mesh, epoch.before()), afterMesh = meshWithStates(mesh, epoch.after());
            String before = drainage(beforeMesh), after = drainage(afterMesh);
            System.out.println("V28_EPOCH " + label + " id=" + epoch.epochId()
                    + " before=" + before + " after=" + after
                    + " max_retained_before=" + maxRetained(epoch.before())
                    + " max_retained_after=" + maxRetained(epoch.after())
                    + " sink_before=" + neighbourhood(beforeMesh, "16:11")
                    + " sink_after=" + neighbourhood(afterMesh, "16:11"));
            complete &= before.equals("complete") && after.equals("complete");
        }
        return complete;
    }

    private static double maxRetained(List<NodeState> states) {
        return states.stream().mapToDouble(NodeState::retainedRunoffCubicMetres).max().orElse(0);
    }

    private static String neighbourhood(Mesh mesh, String focus) {
        Map<String, Node> nodes = new HashMap<>();
        mesh.nodes().forEach(n -> nodes.put(n.id(), n));
        Map<String, String> values = new TreeMap<>();
        values.put(focus, nodeValues(nodes.get(focus)));
        mesh.edges().forEach(e -> addNeighbour(values, nodes, focus, e.a(), e.b()));
        mesh.routingOnlyEdges().forEach(e -> addNeighbour(values, nodes, focus, e.a(), e.b()));
        return values.toString();
    }

    private static void addNeighbour(Map<String, String> values, Map<String, Node> nodes,
                                     String focus, String a, String b) {
        if (a.equals(focus)) values.put(b, nodeValues(nodes.get(b)));
        if (b.equals(focus)) values.put(a, nodeValues(nodes.get(a)));
    }

    private static String nodeValues(Node node) {
        return "surface=" + node.surfaceYMetres() + ",bedrock=" + node.bedrockYMetres()
                + ",sediment=" + node.sedimentBulkThicknessMetres();
    }

    private static void printBudget(String label, V5S1Scene scene) {
        System.out.println("V28_BUDGET " + label + " solid_residual="
                + scene.history().solidBalance().residualCubicMetres() + " water_residual="
                + scene.history().waterBalance().residualCubicMetres());
    }

    private static Map<String, Double> heights(Mesh mesh) {
        Map<String, Double> h = new HashMap<>();
        mesh.nodes().forEach(n -> h.put(n.id(), n.surfaceYMetres()));
        return h;
    }

    private static Map<String, Double> bedrock(Mesh mesh) {
        Map<String, Double> h = new HashMap<>();
        mesh.nodes().forEach(n -> h.put(n.id(), n.bedrockYMetres()));
        return h;
    }

    private static Map<String, Double> profile(Mesh mesh) {
        Map<String, Double> result = new TreeMap<>();
        mesh.nodes().stream().filter(n -> n.xMetres() >= 48 && n.xMetres() <= 256
                && n.zMetres() >= 128 && n.zMetres() <= 256)
                .forEach(n -> result.put(n.id(), n.surfaceYMetres()));
        return result;
    }

    private static Map<String, Double> bedrockProfile(Mesh mesh) {
        Map<String, Double> result = new TreeMap<>();
        mesh.nodes().stream().filter(n -> n.xMetres() >= 48 && n.xMetres() <= 256
                && n.zMetres() >= 128 && n.zMetres() <= 256)
                .forEach(n -> result.put(n.id(), n.bedrockYMetres()));
        return result;
    }

    private static String drainage(Mesh mesh) {
        try { V5S1InheritedTributaries.referenceCatchmentArea(mesh); return "complete"; }
        catch (IllegalStateException failure) { return failure.getMessage(); }
    }

    private static boolean valid(List<Triangle> triangles, Map<String, Double> h) {
        if (!link(triangles, h, SADDLE).equals(List.of(2, 2))
                || !link(triangles, h, id(7, 12)).equals(List.of(1, 0))
                || !link(triangles, h, id(11, 12)).equals(List.of(1, 0))) return false;
        for (int x = 6; x < 12; x++) {
            double delta = h.get(id(x + 1, 12)) - h.get(id(x, 12));
            if ((x == 6 || x == 9 || x == 10) ? delta < 2 : delta > -2) return false;
        }
        for (int x : List.of(7, 9, 11)) {
            double crest = h.get(id(x, 12));
            if (crest - h.get(id(x, 11)) < 2 || crest - h.get(id(x, 13)) < 2) return false;
        }
        return true;
    }

    private static String id(int x, int z) { return V5S1SceneGenerator.nodeId(x, z); }

    private static String links(List<Triangle> triangles, Map<String, Double> h) {
        return "peak7=" + link(triangles, h, id(7, 12)) + ",saddle=" + link(triangles, h, SADDLE)
                + ",peak11=" + link(triangles, h, id(11, 12));
    }

    private static boolean nonSaddle(List<Triangle> triangles, Map<String, Double> h) {
        List<Integer> result = link(triangles, h, SADDLE);
        return !result.equals(List.of(-1, -1)) && !result.equals(List.of(2, 2));
    }

    private static List<Integer> link(List<Triangle> triangles, Map<String, Double> h, String focus) {
        Map<String, Set<String>> graph = new HashMap<>();
        for (Triangle triangle : triangles) {
            var vertices = List.of(triangle.a(), triangle.b(), triangle.c());
            if (!vertices.contains(focus)) continue;
            var other = vertices.stream().filter(v -> !v.equals(focus)).toList();
            graph.computeIfAbsent(other.get(0), k -> new HashSet<>()).add(other.get(1));
            graph.computeIfAbsent(other.get(1), k -> new HashSet<>()).add(other.get(0));
        }
        if (graph.size() != 8 || graph.values().stream().anyMatch(v -> v.size() != 2)
                || graph.keySet().stream().anyMatch(id -> h.get(id).equals(h.get(focus)))) return List.of(-1, -1);
        return List.of(components(graph, h, h.get(focus), false), components(graph, h, h.get(focus), true));
    }

    private static int components(Map<String, Set<String>> graph, Map<String, Double> h, double focus, boolean upper) {
        Set<String> remaining = new HashSet<>(graph.keySet());
        remaining.removeIf(id -> upper ? h.get(id) <= focus : h.get(id) >= focus);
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

    private static void require(boolean condition, String reason) {
        if (!condition) throw new AssertionError("v28 NO_GO: " + reason);
    }
}
