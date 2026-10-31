package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseHistoryReconstruction.Triangle;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Mesh;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Node;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.NodeState;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Result;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Prescribed v32: 512 m domain, support x=48..256 m/z=320..448 m; not calibrated. */
public final class V5S1AlternatingRidgeSaddleTest {
    private static final String SADDLE = id(9, 24);
    private V5S1AlternatingRidgeSaddleTest() {}

    public static void main(String[] args) {
        var request = new V5S1SceneRequest(73, 33, 33, 16, 1000, .8, 1000, 32, 16);
        Mesh baseline = V5S1SceneGenerator.experimentalDrainageConstrainedMainProfile(request).mesh();
        String baselineDrainage = drainage(baseline);
        System.out.println("V32_BASELINE_INITIAL drainage=" + baselineDrainage + " profile=" + profile(baseline, false));
        require(baselineDrainage.equals("complete"), "v30 baseline initial drainage");
        Mesh active = V5S1SceneGenerator.experimentalAlternatingRidgeSaddleInitialMesh(request, true);
        Mesh control = V5S1SceneGenerator.experimentalAlternatingRidgeSaddleInitialMesh(request, false);
        List<Triangle> triangles = V5S1SceneGenerator.triangles(request);
        Map<String, Double> a = heights(active, false), c = heights(control, false);
        String ad = drainage(active), cd = drainage(control);
        System.out.println("V32_INITIAL active=" + profile(active, false) + " control=" + profile(control, false)
                + " links_active=" + links(triangles, a) + " links_control=" + links(triangles, c)
                + " links_v30=" + links(triangles, heights(baseline, false))
                + " drainage_active=" + ad + " drainage_control=" + cd + " drainage_v30=" + baselineDrainage
                + " active_valid=" + valid(triangles, a) + " control_non_saddle=" + nonSaddle(triangles, c)
                + " same_inputs=" + (sameInputs(active, baseline) && sameInputs(control, baseline)));
        require(ad.equals("complete") && cd.equals("complete"), "initial drainage");
        require(valid(triangles, a), "initial active surface topology or profiles");
        require(nonSaddle(triangles, c), "initial control saddle or unresolved link");
        require(sameInputs(active, baseline) && sameInputs(control, baseline), "inputs other than geometry changed");
        require(active.nodes().equals(V5S1SceneGenerator.experimentalConstrainedRidgeSaddleInitialMesh(request, true).nodes())
                && control.nodes().equals(V5S1SceneGenerator.experimentalConstrainedRidgeSaddleInitialMesh(request, false).nodes()),
                "v31 geometry or node inputs changed");

        Result activeRaw = V5S1SceneGenerator.evolveExperimentalAlternatingRidgeSaddleRaw(request, true);
        Result controlRaw = V5S1SceneGenerator.evolveExperimentalAlternatingRidgeSaddleRaw(request, false);
        Result baselineRaw = SparseLandscapeEvolution.evolveWithRegolithTalusAndDryFailure(baseline,
                V5S1SceneGenerator.plan(request), V5S1SceneGenerator.regolith(request, baseline),
                V5S1SceneGenerator.talus(baseline), V5S1SceneGenerator.dryFailure(request, baseline, true, true));
        boolean epochsOk = diagnose("active", active, activeRaw);
        epochsOk &= diagnose("control", control, controlRaw);
        epochsOk &= diagnose("v30", baseline, baselineRaw);
        require(activeRaw.status() == SparseLandscapeEvolution.Status.COMPLETE
                && controlRaw.status() == SparseLandscapeEvolution.Status.COMPLETE
                && baselineRaw.status() == SparseLandscapeEvolution.Status.COMPLETE, "incomplete raw history");
        require(stable(active, activeRaw) && stable(control, controlRaw), "funded final edge unstable");
        Result repeatActive = V5S1SceneGenerator.evolveExperimentalAlternatingRidgeSaddleRaw(request, true);
        Result repeatControl = V5S1SceneGenerator.evolveExperimentalAlternatingRidgeSaddleRaw(request, false);
        require(repeatActive.status() == SparseLandscapeEvolution.Status.COMPLETE
                && repeatControl.status() == SparseLandscapeEvolution.Status.COMPLETE
                && repeatActive.fingerprint().equals(activeRaw.fingerprint())
                && repeatControl.fingerprint().equals(controlRaw.fingerprint()), "repeat determinism");
        require(balanced(active, request, activeRaw) && balanced(control, request, controlRaw)
                && balanced(baseline, request, baselineRaw), "budget residual");
        V5S1Scene activeScene = V5S1SceneGenerator.generateExperimentalAlternatingRidgeSaddle(request, true);
        V5S1Scene controlScene = V5S1SceneGenerator.generateExperimentalAlternatingRidgeSaddle(request, false);
        V5S1Scene baselineScene = V5S1SceneGenerator.generateExperimentalDrainageConstrainedMainProfile(request);
        Mesh af = withStates(active, activeScene.history().nodes());
        Mesh cf = withStates(control, controlScene.history().nodes());
        Mesh bf = withStates(baseline, baselineScene.history().nodes());
        Map<String, Double> as = heights(af, false), cs = heights(cf, false);
        Map<String, Double> ab = heights(af, true), cb = heights(cf, true);
        double surfaceDelta = as.get(SADDLE) - cs.get(SADDLE), bedrockDelta = ab.get(SADDLE) - cb.get(SADDLE);
        int mappedDelta = V5S1BlockMapper.column(activeScene, 144, 384).bedrockTopY()
                - V5S1BlockMapper.column(controlScene, 144, 384).bedrockTopY();
        System.out.println("V32_FINAL active_surface=" + profile(af, false) + " control_surface=" + profile(cf, false)
                + " v30_surface=" + profile(bf, false) + " active_bedrock=" + profile(af, true)
                + " control_bedrock=" + profile(cf, true) + " v30_bedrock=" + profile(bf, true)
                + " active_surface_links=" + links(triangles, as) + " control_surface_links=" + links(triangles, cs)
                + " v30_surface_links=" + links(triangles, heights(bf, false))
                + " active_bedrock_links=" + links(triangles, ab) + " control_bedrock_links=" + links(triangles, cb)
                + " v30_bedrock_links=" + links(triangles, heights(bf, true))
                + " drainage=" + List.of(drainage(af), drainage(cf), drainage(bf))
                + " surface_delta=" + surfaceDelta + " bedrock_delta=" + bedrockDelta
                + " mapped_diagnostic_delta=" + mappedDelta);
        budget("active", activeScene); budget("control", controlScene); budget("v30", baselineScene);
        require(epochsOk, "stage drainage or retained water");
        require(drainage(af).equals("complete") && drainage(cf).equals("complete")
                && drainage(bf).equals("complete"), "final drainage");
        require(valid(triangles, as) && valid(triangles, ab), "final active surface or bedrock topology");
        require(nonSaddle(triangles, cs), "final control saddle or unresolved link");
        require(surfaceDelta <= -.5 && bedrockDelta <= -.5 && mappedDelta <= -1, "same-site effect");
        require(activeScene.history().planFingerprint().equals(controlScene.history().planFingerprint())
                && activeScene.history().planFingerprint().equals(baselineScene.history().planFingerprint()), "plan differs");
        System.out.println("V32_FEASIBLE actual_world=false calibrated=false");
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

    private static boolean stable(Mesh mesh, Result result) {
        Map<String, NodeState> states = new HashMap<>();
        result.nodes().forEach(n -> states.put(n.id(), n));
        for (var edge : mesh.edges()) if (!stableEdge(states.get(edge.a()), states.get(edge.b()), edge.distanceMetres())) return false;
        for (var edge : mesh.routingOnlyEdges()) if (!stableEdge(states.get(edge.a()), states.get(edge.b()), edge.distanceMetres())) return false;
        return true;
    }

    private static boolean stableEdge(NodeState a, NodeState b, double distance) {
        double drop = a.surfaceYMetres() - b.surfaceYMetres();
        NodeState donor = drop >= 0 ? a : b;
        double rounding = 8 * Math.ulp(Math.max(Math.abs(a.surfaceYMetres()), Math.abs(b.surfaceYMetres())));
        return donor.sedimentBulkThicknessMetres() <= 1e-7 || Math.abs(drop) - .7 * distance <= 1e-7 + rounding;
    }

    private static boolean balanced(Mesh mesh, V5S1SceneRequest request, Result result) {
        double rain = mesh.nodes().stream().mapToDouble(Node::areaSquareMetres).sum()
                * request.rainfallMetresPerYear() * request.durationYears();
        double solid = result.solidBalance().residualCubicMetres(), water = result.waterBalance().residualCubicMetres();
        return Double.isFinite(solid) && Math.abs(solid) <= Math.max(1e-6,
                result.solidBalance().detachedBedrockCubicMetres() * 1e-8)
                && Double.isFinite(water) && Math.abs(water) <= Math.max(1e-6, rain * 1e-8);
    }

    private static boolean diagnose(String label, Mesh mesh, Result result) {
        System.out.println("V32_RAW " + label + " status=" + result.status() + " reason=" + result.unknownReason()
                + " detail=" + result.detail() + " index91=" + mesh.nodes().get(91).id()
                + " index92=" + mesh.nodes().get(92).id() + " recorded_epochs=" + result.history().size()
                + " initial_drainage=" + drainage(withStates(mesh, result.initialNodes()))
                + " initial_max_retained=" + maxRetained(result.initialNodes())
                + " current_drainage=" + drainage(withStates(mesh, result.nodes()))
                + " current_max_retained=" + maxRetained(result.nodes())
                + " solid_residual=" + result.solidBalance().residualCubicMetres()
                + " water_residual=" + result.waterBalance().residualCubicMetres());
        boolean ok = true;
        for (var epoch : result.history()) {
            String before = drainage(withStates(mesh, epoch.before())), after = drainage(withStates(mesh, epoch.after()));
            double waterBefore = maxRetained(epoch.before()), waterAfter = maxRetained(epoch.after());
            System.out.println("V32_EPOCH " + label + " id=" + epoch.epochId() + " complete=" + epoch.complete()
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

    private static void budget(String label, V5S1Scene scene) {
        System.out.println("V32_BUDGET " + label + " solid_residual=" + scene.history().solidBalance().residualCubicMetres()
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
        if (!condition) throw new AssertionError("v32 NO_GO: " + reason);
    }
}
