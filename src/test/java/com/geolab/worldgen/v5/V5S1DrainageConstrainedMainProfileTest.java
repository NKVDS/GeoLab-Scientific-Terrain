package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseLandscapeEvolution.Mesh;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Node;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.NodeState;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Fixed v30 feasibility checks; not native-world or production admission evidence. */
public final class V5S1DrainageConstrainedMainProfileTest {
    private V5S1DrainageConstrainedMainProfileTest() {}

    public static void main(String[] args) {
        for (int size : List.of(17, 33)) check(size, false);
        for (int size : List.of(17, 33)) check(size, true);
    }

    private static void check(int size, boolean evolve) {
        var request = new V5S1SceneRequest(73, size, size, 16, 1000, .8, 1000, size - 1, size / 2);
        Mesh old = V5S1SceneGenerator.experimentalFiniteSourceFillInitialMesh(request);
        String oldDrainage = drainage(old);
        System.out.println("V30_OLD size=" + size + " drainage=" + oldDrainage);
        if (size == 33) require(!oldDrainage.equals("complete") && oldDrainage.contains("29:16"), "v26 negative control");
        var candidate = V5S1SceneGenerator.experimentalDrainageConstrainedMainProfile(request);
        Mesh host = candidate.host(), mesh = candidate.mesh();
        System.out.println("V30_INITIAL size=" + size + " scale=" + candidate.scale() + " peak=" + candidate.peak()
                + " host_drainage=" + drainage(host) + " candidate_drainage=" + drainage(mesh));
        require(candidate.scale() >= .25 && candidate.scale() <= 1 && candidate.peak() >= .25, "amplitude");
        require(drainage(host).equals("complete") && drainage(mesh).equals("complete"), "initial drainage");
        require(host.edges().equals(mesh.edges()) && host.routingOnlyEdges().equals(mesh.routingOnlyEdges())
                && host.boundaryNodeIds().equals(mesh.boundaryNodeIds()) && host.nodes().size() == mesh.nodes().size(), "topology");
        require(host.ports().size() == mesh.ports().size(), "port count");
        for (int i = 0; i < host.ports().size(); i++) {
            var a = host.ports().get(i); var b = mesh.ports().get(i);
            require(a.id().equals(b.id()) && a.supportEvidence().equals(b.supportEvidence())
                    && a.inside().equals(b.inside()) && a.outside().equals(b.outside()) && a.mode() == b.mode()
                    && a.externalSurfaceYMetres() == b.externalSurfaceYMetres()
                    && a.inflowWaterCubicMetresPerSecond() == b.inflowWaterCubicMetresPerSecond()
                    && a.allowWaterExport() == b.allowWaterExport() && a.allowSolidExport() == b.allowSolidExport()
                    && a.sourceSolidCubicMetres() == b.sourceSolidCubicMetres()
                    && a.sourceDeliveryCubicMetresPerYear() == b.sourceDeliveryCubicMetresPerYear()
                    && a.exportTransportConcentration() == b.exportTransportConcentration(), "port physics");
        }
        Map<String, Node> h = nodes(host), m = nodes(mesh), original = nodes(old);
        for (Node n : host.nodes()) {
            Node after = m.get(n.id());
            Node source = original.get(n.id());
            double delta = n.bedrockYMetres() - after.bedrockYMetres();
            require(Double.isFinite(delta) && delta >= -1e-10 && delta <= 1.5 + 1e-10, "subtractive range " + n.id());
            double requested = V5S1InheritedMainProfile.loweringMetres(request, n.xMetres() / 16, n.zMetres() / 16);
            require(n.bedrockYMetres() == source.bedrockYMetres() + requested
                    && n.parameters().equals(source.parameters()) && n.sedimentBulkThicknessMetres() == source.sedimentBulkThicknessMetres()
                    && n.areaSquareMetres() == source.areaSquareMetres() && n.porosity() == source.porosity()
                    && n.rainfallMetresPerYear() == source.rainfallMetresPerYear()
                    && n.runoffFraction() == source.runoffFraction(), "host differs from v26 " + n.id());
            require(Math.abs(delta - candidate.scale() * requested) <= 1e-10, "profile " + n.id());
            if (requested == 0) require(n.bedrockYMetres() == after.bedrockYMetres(), "endpoint " + n.id());
            require(n.areaSquareMetres() == after.areaSquareMetres() && n.xMetres() == after.xMetres()
                    && n.zMetres() == after.zMetres() && n.porosity() == after.porosity()
                    && n.sedimentBulkThicknessMetres() == after.sedimentBulkThicknessMetres()
                    && n.rainfallMetresPerYear() == after.rainfallMetresPerYear()
                    && n.runoffFraction() == after.runoffFraction() && n.parameters().equals(after.parameters()), "node inputs " + n.id());
        }
        require(candidate.witnesses().size() == host.nodes().size() - 1, "witness count");
        candidate.witnesses().forEach((id, witness) -> {
            double hostDrop = h.get(id).surfaceYMetres() - h.get(witness.receiver()).surfaceYMetres();
            double actual = m.get(id).surfaceYMetres() - m.get(witness.receiver()).surfaceYMetres();
            require(hostDrop == witness.drop() && actual + 1e-10 >= .5 * hostDrop && actual > 0, "witness " + id);
        });
        if (!evolve) return;
        V5S1Scene scene = V5S1SceneGenerator.generateExperimentalDrainageConstrainedMainProfile(request);
        var history = scene.history();
        history.requireComplete();
        require(history.planFingerprint().equals(V5S1SceneGenerator.plan(request).fingerprint()), "chronology fingerprint");
        require(history.history().size() == 4, "four epochs");
        boolean epochsOk = true;
        for (var epoch : history.history()) {
            String before = drainage(withStates(mesh, epoch.before())), after = drainage(withStates(mesh, epoch.after()));
            double retainedBefore = retained(epoch.before()), retainedAfter = retained(epoch.after());
            System.out.println("V30_EPOCH size=" + size + " id=" + epoch.epochId() + " before=" + before
                    + " after=" + after + " retained_before=" + retainedBefore + " retained_after=" + retainedAfter);
            epochsOk &= epoch.complete() && before.equals("complete") && after.equals("complete")
                    && retainedBefore == 0 && retainedAfter == 0;
        }
        var solid = history.solidBalance(); var water = history.waterBalance();
        double area = mesh.nodes().stream().mapToDouble(Node::areaSquareMetres).sum();
        double rain = area * request.rainfallMetresPerYear() * request.durationYears();
        double solidTolerance = Math.max(1e-6, solid.detachedBedrockCubicMetres() * 1e-8);
        double waterTolerance = Math.max(1e-6, rain * 1e-8);
        System.out.println("V30_BUDGET size=" + size + " solid=" + solid.residualCubicMetres()
                + " water=" + water.residualCubicMetres());
        require(epochsOk, "epoch drainage or retention");
        require(Double.isFinite(solid.residualCubicMetres()) && Math.abs(solid.residualCubicMetres()) <= solidTolerance
                && Double.isFinite(water.residualCubicMetres()) && Math.abs(water.residualCubicMetres()) <= waterTolerance, "budgets");
        System.out.println("V30_FEASIBLE size=" + size + " actual_world=false calibrated=false");
    }

    private static Map<String, Node> nodes(Mesh mesh) {
        Map<String, Node> result = new HashMap<>(); mesh.nodes().forEach(n -> result.put(n.id(), n)); return result;
    }
    private static double retained(List<NodeState> states) {
        return states.stream().mapToDouble(NodeState::retainedRunoffCubicMetres).max().orElse(0);
    }
    private static Mesh withStates(Mesh mesh, List<NodeState> states) {
        Map<String, NodeState> byId = new HashMap<>(); states.forEach(s -> byId.put(s.id(), s));
        var result = mesh.nodes().stream().map(n -> {
            NodeState s = byId.get(n.id());
            return new Node(n.id(), n.xMetres(), n.zMetres(), n.areaSquareMetres(), s.bedrockYMetres(),
                    s.sedimentBulkThicknessMetres(), n.porosity(), n.rainfallMetresPerYear(), n.runoffFraction(), n.parameters());
        }).toList();
        return new Mesh(mesh.context(), result, mesh.edges(), mesh.boundaryNodeIds(), mesh.ports(),
                mesh.disjointAreaEvidence(), mesh.completeExteriorSupport(), mesh.completeBoundaryEvidence(), mesh.routingOnlyEdges());
    }
    private static String drainage(Mesh mesh) {
        try { V5S1InheritedTributaries.referenceCatchmentArea(mesh); return "complete"; }
        catch (IllegalStateException failure) { return failure.getMessage(); }
    }
    private static void require(boolean condition, String reason) {
        if (!condition) throw new AssertionError("v30 NO_GO: " + reason);
    }
}
