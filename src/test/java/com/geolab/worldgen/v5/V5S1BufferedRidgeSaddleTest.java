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

/** Prescribed v29: 512 m domain, support x=48..256 m/z=320..448 m; not calibrated. */
public final class V5S1BufferedRidgeSaddleTest {
    private static final String SADDLE = id(9, 24);
    private V5S1BufferedRidgeSaddleTest() {}

    public static void main(String[] args) {
        var request = new V5S1SceneRequest(73, 33, 33, 16, 1000, .8, 1000, 32, 16);
        Mesh baseline = V5S1SceneGenerator.experimentalFiniteSourceFillInitialMesh(request);
        String baselineDrainage = drainage(baseline);
        System.out.println("V29_BASELINE_INITIAL drainage=" + baselineDrainage + " profile=" + profile(baseline, false));
        if (!baselineDrainage.equals("complete")) diagnoseBaseline(request);
        require(baselineDrainage.equals("complete"), "v26 baseline initial drainage");
        Mesh active = V5S1SceneGenerator.experimentalBufferedRidgeSaddleInitialMesh(request, true);
        Mesh control = V5S1SceneGenerator.experimentalBufferedRidgeSaddleInitialMesh(request, false);
        List<Triangle> triangles = V5S1SceneGenerator.triangles(request);
        Map<String, Double> a = heights(active, false), c = heights(control, false);
        String ad = drainage(active), cd = drainage(control);
        System.out.println("V29_INITIAL active=" + profile(active, false) + " control=" + profile(control, false)
                + " links_active=" + links(triangles, a) + " links_control=" + links(triangles, c)
                + " links_v26=" + links(triangles, heights(baseline, false))
                + " drainage_active=" + ad + " drainage_control=" + cd + " drainage_v26=" + baselineDrainage);
        require(ad.equals("complete") && cd.equals("complete"), "initial drainage");
        require(valid(triangles, a), "initial active surface topology or profiles");
        require(nonSaddle(triangles, c), "initial control saddle or unresolved link");
        require(sameInputs(active, baseline) && sameInputs(control, baseline), "inputs other than geometry changed");

        V5S1Scene activeScene = V5S1SceneGenerator.generateExperimentalBufferedRidgeSaddle(request, true);
        V5S1Scene controlScene = V5S1SceneGenerator.generateExperimentalBufferedRidgeSaddle(request, false);
        V5S1Scene baselineScene = V5S1SceneGenerator.generateExperimentalFiniteSourceFill(request);
        boolean epochsOk = epochs("active", active, activeScene);
        epochsOk &= epochs("control", control, controlScene);
        epochsOk &= epochs("v26", baseline, baselineScene);
        Mesh af = withStates(active, activeScene.history().nodes());
        Mesh cf = withStates(control, controlScene.history().nodes());
        Mesh bf = withStates(baseline, baselineScene.history().nodes());
        Map<String, Double> as = heights(af, false), cs = heights(cf, false);
        Map<String, Double> ab = heights(af, true), cb = heights(cf, true);
        double surfaceDelta = as.get(SADDLE) - cs.get(SADDLE), bedrockDelta = ab.get(SADDLE) - cb.get(SADDLE);
        int mappedDelta = V5S1BlockMapper.column(activeScene, 144, 384).bedrockTopY()
                - V5S1BlockMapper.column(controlScene, 144, 384).bedrockTopY();
        System.out.println("V29_FINAL active_surface=" + profile(af, false) + " control_surface=" + profile(cf, false)
                + " v26_surface=" + profile(bf, false) + " active_bedrock=" + profile(af, true)
                + " control_bedrock=" + profile(cf, true) + " v26_bedrock=" + profile(bf, true)
                + " active_surface_links=" + links(triangles, as) + " control_surface_links=" + links(triangles, cs)
                + " v26_surface_links=" + links(triangles, heights(bf, false))
                + " active_bedrock_links=" + links(triangles, ab) + " control_bedrock_links=" + links(triangles, cb)
                + " v26_bedrock_links=" + links(triangles, heights(bf, true))
                + " drainage=" + List.of(drainage(af), drainage(cf), drainage(bf))
                + " surface_delta=" + surfaceDelta + " bedrock_delta=" + bedrockDelta
                + " mapped_diagnostic_delta=" + mappedDelta);
        budget("active", activeScene); budget("control", controlScene); budget("v26", baselineScene);
        require(epochsOk, "stage drainage or retained water");
        require(drainage(af).equals("complete") && drainage(cf).equals("complete")
                && drainage(bf).equals("complete"), "final drainage");
        require(valid(triangles, as) && valid(triangles, ab), "final active surface or bedrock topology");
        require(nonSaddle(triangles, cs), "final control saddle or unresolved link");
        require(surfaceDelta <= -.5 && bedrockDelta <= -.5 && mappedDelta <= -1, "same-site effect");
        require(activeScene.history().planFingerprint().equals(controlScene.history().planFingerprint())
                && activeScene.history().planFingerprint().equals(baselineScene.history().planFingerprint()), "plan differs");
        System.out.println("V29_FEASIBLE actual_world=false calibrated=false");
    }

    private static boolean sameInputs(Mesh candidate, Mesh baseline) {
        if (!candidate.edges().equals(baseline.edges()) || !candidate.routingOnlyEdges().equals(baseline.routingOnlyEdges())
                || !candidate.boundaryNodeIds().equals(baseline.boundaryNodeIds())
                || candidate.ports().size() != baseline.ports().size()
                || candidate.nodes().size() != baseline.nodes().size()) return false;
        for (int i = 0; i < baseline.ports().size(); i++) {
            var a = candidate.ports().get(i); var b = baseline.ports().get(i);
            if (!a.id().equals(b.id()) || !a.supportEvidence().equals(b.supportEvidence())
                    || !a.inside().equals(b.inside()) || !a.outside().equals(b.outside()) || a.mode() != b.mode()
                    || a.externalSurfaceYMetres() != b.externalSurfaceYMetres()
                    || a.inflowWaterCubicMetresPerSecond() != b.inflowWaterCubicMetresPerSecond()
                    || a.allowWaterExport() != b.allowWaterExport() || a.allowSolidExport() != b.allowSolidExport()
                    || a.sourceSolidCubicMetres() != b.sourceSolidCubicMetres()
                    || a.sourceDeliveryCubicMetresPerYear() != b.sourceDeliveryCubicMetresPerYear()
                    || a.exportTransportConcentration() != b.exportTransportConcentration()) return false;
        }
        for (int i = 0; i < baseline.nodes().size(); i++) {
            Node a = candidate.nodes().get(i), b = baseline.nodes().get(i);
            if (!a.id().equals(b.id()) || a.xMetres() != b.xMetres() || a.zMetres() != b.zMetres()
                    || a.bedrockYMetres() < b.bedrockYMetres() || a.areaSquareMetres() != b.areaSquareMetres()
                    || a.sedimentBulkThicknessMetres() != b.sedimentBulkThicknessMetres() || a.porosity() != b.porosity()
                    || a.rainfallMetresPerYear() != b.rainfallMetresPerYear() || a.runoffFraction() != b.runoffFraction()
                    || !a.parameters().equals(b.parameters())) return false;
        }
        return true;
    }

    private static boolean epochs(String label, Mesh mesh, V5S1Scene scene) {
        boolean ok = true;
        for (var epoch : scene.history().history()) {
            String before = drainage(withStates(mesh, epoch.before())), after = drainage(withStates(mesh, epoch.after()));
            double waterBefore = maxRetained(epoch.before()), waterAfter = maxRetained(epoch.after());
            System.out.println("V29_EPOCH " + label + " id=" + epoch.epochId() + " complete=" + epoch.complete()
                    + " before=" + before + " after=" + after + " retained_before=" + waterBefore
                    + " retained_after=" + waterAfter);
            ok &= epoch.complete() && before.equals("complete") && after.equals("complete")
                    && waterBefore == 0 && waterAfter == 0;
        }
        return ok;
    }

    private static double maxRetained(List<NodeState> states) {
        return states.stream().mapToDouble(NodeState::retainedRunoffCubicMetres).max().orElse(0);
    }

    private static Mesh withStates(Mesh mesh, List<NodeState> states) {
        Map<String, NodeState> byId = new HashMap<>();
        states.forEach(state -> byId.put(state.id(), state));
        var nodes = mesh.nodes().stream().map(n -> {
            NodeState s = byId.get(n.id());
            return new Node(n.id(), n.xMetres(), n.zMetres(), n.areaSquareMetres(), s.bedrockYMetres(),
                    s.sedimentBulkThicknessMetres(), n.porosity(), n.rainfallMetresPerYear(), n.runoffFraction(), n.parameters());
        }).toList();
        return new Mesh(mesh.context(), nodes, mesh.edges(), mesh.boundaryNodeIds(), mesh.ports(),
                mesh.disjointAreaEvidence(), mesh.completeExteriorSupport(), mesh.completeBoundaryEvidence(), mesh.routingOnlyEdges());
    }

    private static Map<String, Double> heights(Mesh mesh, boolean bedrock) {
        Map<String, Double> values = new HashMap<>();
        mesh.nodes().forEach(n -> values.put(n.id(), bedrock ? n.bedrockYMetres() : n.surfaceYMetres()));
        return values;
    }

    private static Map<String, Double> profile(Mesh mesh, boolean bedrock) {
        Map<String, Double> values = new TreeMap<>();
        mesh.nodes().stream().filter(n -> n.xMetres() >= 80 && n.xMetres() <= 208
                && n.zMetres() >= 352 && n.zMetres() <= 416)
                .forEach(n -> values.put(n.id(), bedrock ? n.bedrockYMetres() : n.surfaceYMetres()));
        return values;
    }

    private static String drainage(Mesh mesh) {
        try { V5S1InheritedTributaries.referenceCatchmentArea(mesh); return "complete"; }
        catch (IllegalStateException failure) { return failure.getMessage(); }
    }

    private static void diagnoseBaseline(V5S1SceneRequest request) {
        for (String model : List.of(V5S1SceneGenerator.MODEL_VERSION,
                V5S1SceneGenerator.VARIABLE_TRIBUTARY_WIDTH_MODEL_VERSION,
                V5S1SceneGenerator.SECOND_ORDER_TRIBUTARY_MODEL_VERSION,
                V5S1SceneGenerator.CURVED_CENTRAL_TRUNK_MODEL_VERSION,
                V5S1SceneGenerator.MAIN_TRUNK_PROFILE_MODEL_VERSION,
                V5S1SceneGenerator.HANGING_VALLEY_MODEL_VERSION,
                V5S1SceneGenerator.VALLEY_FILL_MODEL_VERSION,
                V5S1SceneGenerator.EXPERIMENTAL_FINITE_SOURCE_FILL_MODEL_VERSION)) {
            try {
                Mesh mesh = V5S1SceneGenerator.initialMeshForModel(model, request);
                System.out.println("V29_BASELINE_COMPARE model=" + model + " drainage=" + drainage(mesh)
                        + " node=" + routingNeighbourhood(mesh, "29:16"));
            } catch (RuntimeException failure) {
                System.out.println("V29_BASELINE_COMPARE model=" + model + " error="
                        + failure.getClass().getName() + ": " + failure.getMessage());
            }
        }
    }

    private static String routingNeighbourhood(Mesh mesh, String focus) {
        Map<String, Node> nodes = new HashMap<>();
        mesh.nodes().forEach(n -> nodes.put(n.id(), n));
        Map<String, String> values = new TreeMap<>();
        Node node = nodes.get(focus);
        if (node == null) return "missing=" + focus;
        values.put("focus:" + focus, nodeValues(node));
        mesh.edges().forEach(e -> addRoutingNeighbour(values, nodes, focus, e.a(), e.b(), "face:" + e.id()));
        mesh.routingOnlyEdges().forEach(e -> addRoutingNeighbour(values, nodes, focus, e.a(), e.b(), "routing:" + e.id()));
        return values.toString();
    }

    private static void addRoutingNeighbour(Map<String, String> values, Map<String, Node> nodes,
                                            String focus, String a, String b, String edge) {
        if (!a.equals(focus) && !b.equals(focus)) return;
        String neighbour = a.equals(focus) ? b : a;
        values.put(edge + ":" + neighbour, nodeValues(nodes.get(neighbour)));
    }

    private static String nodeValues(Node node) {
        return "bedrock=" + node.bedrockYMetres() + ",surface=" + node.surfaceYMetres();
    }

    private static void budget(String label, V5S1Scene scene) {
        System.out.println("V29_BUDGET " + label + " solid_residual=" + scene.history().solidBalance().residualCubicMetres()
                + " water_residual=" + scene.history().waterBalance().residualCubicMetres());
    }

    private static boolean valid(List<Triangle> triangles, Map<String, Double> h) {
        if (!link(triangles, h, SADDLE).equals(List.of(2, 2))
                || !link(triangles, h, id(7, 24)).equals(List.of(1, 0))
                || !link(triangles, h, id(11, 24)).equals(List.of(1, 0))) return false;
        for (int x = 6; x < 12; x++) {
            double delta = h.get(id(x + 1, 24)) - h.get(id(x, 24));
            if ((x == 6 || x == 9 || x == 10) ? delta < 2 : delta > -2) return false;
        }
        for (int x : List.of(7, 9, 11)) {
            double crest = h.get(id(x, 24));
            if (crest - h.get(id(x, 23)) < 2 || crest - h.get(id(x, 25)) < 2) return false;
        }
        return true;
    }

    private static String id(int x, int z) { return V5S1SceneGenerator.nodeId(x, z); }
    private static String links(List<Triangle> triangles, Map<String, Double> h) {
        return "peak7=" + link(triangles, h, id(7, 24)) + ",saddle=" + link(triangles, h, SADDLE)
                + ",peak11=" + link(triangles, h, id(11, 24));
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
                || graph.keySet().stream().anyMatch(key -> h.get(key).equals(h.get(focus)))) return List.of(-1, -1);
        return List.of(components(graph, h, h.get(focus), false), components(graph, h, h.get(focus), true));
    }
    private static int components(Map<String, Set<String>> graph, Map<String, Double> h, double focus, boolean upper) {
        Set<String> remaining = new HashSet<>(graph.keySet());
        remaining.removeIf(key -> upper ? h.get(key) <= focus : h.get(key) >= focus);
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
        if (!condition) throw new AssertionError("v29 NO_GO: " + reason);
    }
}
