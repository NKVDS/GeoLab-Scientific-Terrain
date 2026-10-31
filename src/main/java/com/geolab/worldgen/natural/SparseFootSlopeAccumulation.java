package com.geolab.worldgen.natural;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * A bounded, explicit path transaction for wall-foot sediment deposition.
 *
 * <p>This is a typed precondition for a future F08/S27 production operator,
 * not a replacement for TALUS relaxation. It consumes only stocks already
 * present in the supplied mesh and capacities explicitly supplied by a caller.
 * It creates no exterior source, no new path, and no voxel geometry. A caller
 * must therefore provide the physical receiver-capacity evidence before this
 * transaction can be connected to world generation.</p>
 */
public final class SparseFootSlopeAccumulation {
    public static final String VERSION = "sparse-foot-slope-accumulation-v1";

    public record Route(String id, List<String> nodeIds) {
        public Route {
            if (id == null || id.isBlank() || nodeIds == null || nodeIds.size() < 2)
                throw new IllegalArgumentException("Foot-slope route needs an id and at least two nodes");
            nodeIds = List.copyOf(nodeIds);
            if (nodeIds.stream().anyMatch(Objects::isNull)
                    || nodeIds.stream().distinct().count() != nodeIds.size())
                throw new IllegalArgumentException("Foot-slope route nodes must be distinct and non-null");
        }
    }

    public record Move(String routeId, String donorId, String receiverId, double solidCubicMetres) {
        public Move {
            if (routeId == null || routeId.isBlank() || donorId == null || receiverId == null
                    || donorId.equals(receiverId) || !Double.isFinite(solidCubicMetres)
                    || solidCubicMetres <= 0)
                throw new IllegalArgumentException("Invalid foot-slope deposition move");
        }
    }

    public record Refusal(String routeId, String reason) {
        public Refusal {
            if (routeId == null || routeId.isBlank() || reason == null || reason.isBlank())
                throw new IllegalArgumentException("Invalid foot-slope refusal");
        }
    }

    public record Result(Map<String, Double> initialSolidByNode,
                         Map<String, Double> finalSolidByNode,
                         Map<String, Double> initialCapacityByNode,
                         Map<String, Double> remainingCapacityByNode,
                         List<Move> moves, List<Refusal> refusals,
                         String fingerprint) {
        public Result {
            initialSolidByNode = immutable(initialSolidByNode);
            finalSolidByNode = immutable(finalSolidByNode);
            initialCapacityByNode = immutable(initialCapacityByNode);
            remainingCapacityByNode = immutable(remainingCapacityByNode);
            moves = List.copyOf(moves);
            refusals = List.copyOf(refusals);
            if (fingerprint == null || fingerprint.isBlank())
                throw new IllegalArgumentException("Missing foot-slope result identity");
            if (!initialSolidByNode.keySet().equals(finalSolidByNode.keySet()))
                throw new IllegalArgumentException("Foot-slope final stock changed node support");
            var replayedStock = new TreeMap<>(initialSolidByNode);
            var replayedCapacity = new TreeMap<>(initialCapacityByNode);
            for (Move move : moves) {
                Double donor = replayedStock.get(move.donorId());
                Double receiver = replayedStock.get(move.receiverId());
                Double room = replayedCapacity.get(move.receiverId());
                if (donor == null || receiver == null || room == null || donor < move.solidCubicMetres()
                        || room < move.solidCubicMetres())
                    throw new IllegalArgumentException("Foot-slope move is not funded by stock and capacity");
                replayedStock.put(move.donorId(), donor - move.solidCubicMetres());
                replayedStock.put(move.receiverId(), receiver + move.solidCubicMetres());
                replayedCapacity.put(move.receiverId(), room - move.solidCubicMetres());
            }
            if (!replayedStock.equals(finalSolidByNode) || !replayedCapacity.equals(remainingCapacityByNode))
                throw new IllegalArgumentException("Foot-slope move ledger does not replay to its declared result");
        }

        public double depositedSolidCubicMetres() {
            return moves.stream().mapToDouble(Move::solidCubicMetres).sum();
        }

        public double solidResidualCubicMetres() {
            return initialSolidByNode.values().stream().mapToDouble(Double::doubleValue).sum()
                    - finalSolidByNode.values().stream().mapToDouble(Double::doubleValue).sum();
        }

        private static Map<String, Double> immutable(Map<String, Double> source) {
            var copy = new TreeMap<String, Double>();
            source.forEach((id, value) -> {
                if (id == null || id.isBlank() || value == null || !Double.isFinite(value) || value < 0)
                    throw new IllegalArgumentException("Invalid foot-slope ledger value");
                copy.put(id, value);
            });
            return Collections.unmodifiableMap(copy);
        }
    }

    private SparseFootSlopeAccumulation() {}

    /**
     * Applies routes in canonical route order. Each route carries existing
     * stock from one node to its next node until the supplied capacity or the
     * critical-slope excess is exhausted. A refusal leaves the current ledger
     * intact and is never silently converted into a partial external import.
     */
    public static Result settle(SparseLandscapeEvolution.Mesh mesh,
                                Map<String, Double> initialSolidByNode,
                                List<Route> routes,
                                Map<String, Double> receiverCapacityByNode,
                                double criticalSlope, double heightToleranceMetres,
                                double solidVolumeToleranceCubicMetres,
                                int maximumMoves) {
        Objects.requireNonNull(mesh); Objects.requireNonNull(initialSolidByNode);
        Objects.requireNonNull(routes); Objects.requireNonNull(receiverCapacityByNode);
        if (!Double.isFinite(criticalSlope) || criticalSlope <= 0
                || !Double.isFinite(heightToleranceMetres) || heightToleranceMetres <= 0
                || !Double.isFinite(solidVolumeToleranceCubicMetres) || solidVolumeToleranceCubicMetres <= 0
                || maximumMoves < 1)
            throw new IllegalArgumentException("Foot-slope transaction needs positive finite bounds");
        var nodes = new TreeMap<String, SparseLandscapeEvolution.Node>();
        mesh.nodes().forEach(node -> nodes.put(node.id(), node));
        var stock = canonicalStock(nodes.keySet(), initialSolidByNode);
        var initial = new TreeMap<>(stock);
        var capacity = new TreeMap<String, Double>();
        receiverCapacityByNode.forEach((id, value) -> {
            if (!nodes.containsKey(id) || value == null || !Double.isFinite(value) || value < 0)
                throw new IllegalArgumentException("Foot-slope capacity references a foreign or invalid node: " + id);
            capacity.put(id, value);
        });
        var initialCapacity = new TreeMap<>(capacity);
        var links = links(mesh);
        var orderedRoutes = routes.stream().sorted(java.util.Comparator.comparing(Route::id)).toList();
        if (orderedRoutes.stream().map(Route::id).distinct().count() != orderedRoutes.size())
            throw new IllegalArgumentException("Foot-slope route identities must be unique");
        var solidExportNodes = new HashSet<String>();
        mesh.ports().stream().filter(SparseLandscapeEvolution.BoundaryPort::allowSolidExport)
                .forEach(port -> solidExportNodes.add(port.inside().nodeId()));
        var moves = new ArrayList<Move>();
        var refusals = new ArrayList<Refusal>();
        for (var route : orderedRoutes) {
            validateRoute(route, nodes.keySet(), links, solidExportNodes);
            for (int i = 1; i < route.nodeIds().size(); i++)
                if (!capacity.containsKey(route.nodeIds().get(i)))
                    throw new IllegalArgumentException("Foot-slope route lacks explicit receiver capacity: "
                            + route.nodeIds().get(i));
            String donorId = route.nodeIds().getFirst();
            for (int i = 1; i < route.nodeIds().size(); i++) {
                String receiverId = route.nodeIds().get(i);
                double available = stock.get(donorId);
                double room = capacity.getOrDefault(receiverId, 0.0);
                if (!(available > solidVolumeToleranceCubicMetres)) {
                    refusals.add(new Refusal(route.id(), "SOURCE_STOCK_EXHAUSTED:" + donorId));
                    break;
                }
                if (!(room > solidVolumeToleranceCubicMetres)) {
                    refusals.add(new Refusal(route.id(), "RECEIVER_CAPACITY_EXHAUSTED:" + receiverId));
                    break;
                }
                var donor = nodes.get(donorId); var receiver = nodes.get(receiverId);
                double donorArea = solidArea(donor), receiverArea = solidArea(receiver);
                double donorSurface = donor.bedrockYMetres() + available / donorArea;
                double receiverSurface = receiver.bedrockYMetres()
                        + stock.get(receiverId) / receiverArea;
                double excess = donorSurface - receiverSurface
                        - criticalSlope * distance(donor, receiver);
                if (!(excess > heightToleranceMetres)) {
                    refusals.add(new Refusal(route.id(), "NO_DOWNHILL_CAPACITY:" + donorId + "->" + receiverId));
                    break;
                }
                double slopeCapacity = excess / (1 / donorArea + 1 / receiverArea);
                double volume = Math.min(available, Math.min(room, slopeCapacity));
                if (!(Double.isFinite(volume) && volume > solidVolumeToleranceCubicMetres)) {
                    refusals.add(new Refusal(route.id(), "BELOW_REPRESENTABLE_VOLUME:" + donorId + "->" + receiverId));
                    break;
                }
                if (moves.size() == maximumMoves)
                    throw new IllegalArgumentException("Foot-slope transaction move budget exhausted");
                stock.put(donorId, available - volume);
                stock.put(receiverId, stock.get(receiverId) + volume);
                capacity.put(receiverId, room - volume);
                moves.add(new Move(route.id(), donorId, receiverId, volume));
                donorId = receiverId;
            }
        }
        double residual = initial.values().stream().mapToDouble(Double::doubleValue).sum()
                - stock.values().stream().mapToDouble(Double::doubleValue).sum();
        if (Math.abs(residual) > Math.max(solidVolumeToleranceCubicMetres, 1e-10))
            throw new IllegalStateException("Foot-slope transaction lost solid inventory: " + residual);
        String fingerprint = NaturalDigests.digest(VERSION, mesh.fingerprint(), initial.toString(),
                capacity.toString(), orderedRoutes.toString(), Double.toHexString(criticalSlope),
                initialCapacity.toString(), Double.toHexString(heightToleranceMetres),
                Double.toHexString(solidVolumeToleranceCubicMetres), moves.toString(), refusals.toString());
        return new Result(initial, stock, initialCapacity, capacity, moves, refusals, fingerprint);
    }

    private static Map<String, Double> canonicalStock(Set<String> ids, Map<String, Double> supplied) {
        if (!supplied.keySet().equals(ids))
            throw new IllegalArgumentException("Foot-slope stock must cover exactly the mesh nodes");
        var result = new TreeMap<String, Double>();
        supplied.forEach((id, value) -> {
            if (value == null || !Double.isFinite(value) || value < 0)
                throw new IllegalArgumentException("Invalid foot-slope stock at " + id);
            result.put(id, value);
        });
        return result;
    }

    private static Set<String> links(SparseLandscapeEvolution.Mesh mesh) {
        var result = new HashSet<String>();
        mesh.edges().forEach(edge -> result.add(pair(edge.a(), edge.b())));
        mesh.routingOnlyEdges().forEach(edge -> result.add(pair(edge.a(), edge.b())));
        return result;
    }

    private static void validateRoute(Route route, Set<String> ids, Set<String> links,
                                      Set<String> solidExportNodes) {
        for (int i = 0; i < route.nodeIds().size(); i++) {
            if (!ids.contains(route.nodeIds().get(i)))
                throw new IllegalArgumentException("Foot-slope route references foreign node: " + route.nodeIds().get(i));
            if (solidExportNodes.contains(route.nodeIds().get(i)))
                throw new IllegalArgumentException("Foot-slope route touches a solid-export boundary node");
            if (i > 0 && !links.contains(pair(route.nodeIds().get(i - 1), route.nodeIds().get(i))))
                throw new IllegalArgumentException("Foot-slope route crosses an unsupplied mesh edge");
        }
    }

    private static String pair(String a, String b) {
        return a.compareTo(b) < 0 ? a + "\u0000" + b : b + "\u0000" + a;
    }

    private static double solidArea(SparseLandscapeEvolution.Node node) {
        return node.areaSquareMetres() * (1 - node.porosity());
    }

    private static double distance(SparseLandscapeEvolution.Node a, SparseLandscapeEvolution.Node b) {
        return Math.hypot(a.xMetres() - b.xMetres(), a.zMetres() - b.zMetres());
    }
}
