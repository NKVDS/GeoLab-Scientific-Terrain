package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseLandscapeEvolution.Mesh;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Node;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** One analytic cap on the inherited v22 lowering; no routing or solver changes. */
final class V5S1DrainageConstrainedMainProfile {
    record Witness(String receiver, double drop) {}
    record Candidate(Mesh host, Mesh mesh, double scale, double peak, Map<String, Witness> witnesses) {}
    private record Neighbour(String id, double distance) {}
    private V5S1DrainageConstrainedMainProfile() {}

    static Candidate create(V5S1SceneRequest request, Mesh source) {
        double step = request.cellSizeMetres();
        Map<String, Double> lowering = new HashMap<>();
        var hostNodes = source.nodes().stream().map(n -> {
            double amount = V5S1InheritedMainProfile.loweringMetres(request, n.xMetres() / step, n.zMetres() / step);
            if (!Double.isFinite(amount) || amount < 0 || amount > 1.5) throw new IllegalStateException("invalid lowering");
            lowering.put(n.id(), amount);
            return copy(n, n.bedrockYMetres() + amount);
        }).toList();
        Mesh host = mesh(source, hostNodes);
        V5S1InheritedTributaries.referenceCatchmentArea(host);
        Map<String, Node> nodes = new HashMap<>();
        Map<String, List<Neighbour>> graph = new HashMap<>();
        host.nodes().forEach(n -> { nodes.put(n.id(), n); graph.put(n.id(), new ArrayList<>()); });
        host.edges().forEach(e -> connect(graph, e.a(), e.b(), e.distanceMetres()));
        host.routingOnlyEdges().forEach(e -> connect(graph, e.a(), e.b(), e.distanceMetres()));
        String outlet = V5S1SceneGenerator.nodeId(request.outletX(), request.outletZ());
        Map<String, Witness> witnesses = new HashMap<>();
        double scale = 1;
        for (Node n : host.nodes()) {
            if (!Double.isFinite(n.surfaceYMetres())) throw new IllegalStateException("non-finite host " + n.id());
            if (n.id().equals(outlet)) continue;
            Neighbour best = null;
            double bestSlope = 0;
            for (Neighbour neighbour : graph.get(n.id())) {
                double slope = (n.surfaceYMetres() - nodes.get(neighbour.id()).surfaceYMetres()) / neighbour.distance();
                if (slope > bestSlope || (slope == bestSlope && slope > 0
                        && (best == null || neighbour.id().compareTo(best.id()) < 0))) {
                    best = neighbour; bestSlope = slope;
                }
            }
            if (best == null) throw new IllegalStateException("host lacks strict downhill witness: " + n.id());
            double drop = n.surfaceYMetres() - nodes.get(best.id()).surfaceYMetres();
            witnesses.put(n.id(), new Witness(best.id(), drop));
            double difference = lowering.get(n.id()) - lowering.get(best.id());
            if (difference > 0) scale = Math.min(scale, .5 * drop / difference);
        }
        final double cap = scale;
        double peak = lowering.values().stream().mapToDouble(v -> v * cap).max().orElse(0);
        if (!Double.isFinite(scale) || scale < .25 || peak < .25)
            throw new IllegalStateException("v30 NO_GO insufficient relief: scale=" + scale + " peak=" + peak);
        var result = host.nodes().stream().map(n -> copy(n, n.bedrockYMetres() - cap * lowering.get(n.id()))).toList();
        Mesh candidate = mesh(host, result);
        V5S1InheritedTributaries.referenceCatchmentArea(candidate);
        return new Candidate(host, candidate, scale, peak, Map.copyOf(witnesses));
    }

    private static void connect(Map<String, List<Neighbour>> graph, String a, String b, double distance) {
        graph.get(a).add(new Neighbour(b, distance)); graph.get(b).add(new Neighbour(a, distance));
    }
    private static Node copy(Node n, double bedrock) {
        return new Node(n.id(), n.xMetres(), n.zMetres(), n.areaSquareMetres(), bedrock,
                n.sedimentBulkThicknessMetres(), n.porosity(), n.rainfallMetresPerYear(), n.runoffFraction(), n.parameters());
    }
    private static Mesh mesh(Mesh source, List<Node> nodes) {
        return new Mesh(source.context(), nodes, source.edges(), source.boundaryNodeIds(), source.ports(),
                source.disjointAreaEvidence(), source.completeExteriorSupport(), source.completeBoundaryEvidence(),
                source.routingOnlyEdges());
    }
}
