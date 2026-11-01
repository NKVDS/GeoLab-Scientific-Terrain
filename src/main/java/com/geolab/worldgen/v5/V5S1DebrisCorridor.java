package com.geolab.worldgen.v5;

import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.NodeState;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Scene-bound observation stations for actual failure-origin transfers under the
 * existing well-mixed passive-scalar assumption. A route is a temporal causal
 * explanation, not a particle trajectory, walking path, or exclusive-origin
 * gravel volume. Final retained mass is the origin's total at the receiver;
 * it must not be interpreted as the minimum leg volume surviving this path.
 */
public final class V5S1DebrisCorridor {
    public static final String VERSION = "v5-s1-observable-failure-corridor-v1";
    private static final double MIN_SOURCE_VOLUME = 1e-7;

    public record Limits(int maximumRoutes, int maximumStations, int maximumSearchStates, long maximumWork) {
        public Limits {
            if (maximumRoutes < 1 || maximumRoutes > 256 || maximumStations < 3 || maximumStations > 256
                    || maximumSearchStates < 1 || maximumSearchStates > 1_000_000
                    || maximumWork < 1 || maximumWork > 64_000_000)
                throw new IllegalArgumentException("Invalid bounded debris-corridor limits");
        }
        public static Limits development() { return new Limits(8, 64, 250_000, 5_000_000); }
    }

    public enum Kind { SOURCE, TRANSFER, DEPOSIT }

    public record Station(Kind kind, String nodeId, int localX, int localZ, int worldX, int worldZ,
                          int surfaceY, int snowLayers, double beforeSurfaceElevationMetres,
                          double surfaceElevationMetres, double bedrockElevationMetres,
                          double sedimentThicknessMetres) {
        public Station {
            Objects.requireNonNull(kind); Objects.requireNonNull(nodeId);
            if (nodeId.isBlank() || localX < 0 || localZ < 0 || snowLayers < 0 || snowLayers > 8
                    || !finite(beforeSurfaceElevationMetres, surfaceElevationMetres, bedrockElevationMetres,
                            sedimentThicknessMetres) || sedimentThicknessMetres < 0
                    || surfaceY != (int) Math.floor(surfaceElevationMetres))
                throw new IllegalArgumentException("Invalid debris observation station");
        }
    }

    /** Exact source-tagged event, with its immutable full-history transfer index. */
    public record Leg(int transferIndex, TransferKind kind, String fromAccount, String toAccount,
                      double sourceSolidCubicMetres) {
        public Leg {
            Objects.requireNonNull(kind); Objects.requireNonNull(fromAccount); Objects.requireNonNull(toAccount);
            if (transferIndex < 0 || fromAccount.equals(toAccount)
                    || !Double.isFinite(sourceSolidCubicMetres) || sourceSolidCubicMetres <= 0)
                throw new IllegalArgumentException("Invalid source-tagged corridor event");
        }
    }

    /** Actual one-metre samples along each station segment, never generated geometry. */
    public record ProfileSample(int localX, int localZ, int worldX, int worldZ,
                                double beforeSurfaceElevationMetres, double surfaceElevationMetres,
                                double bedrockElevationMetres, double sedimentThicknessMetres,
                                int surfaceY, int snowLayers) {}

    public record Route(String id, String sourceNodeId, String receiverNodeId,
                        double releasedSolidCubicMetres, double retainedSourceSolidCubicMetres,
                        List<Station> stations, List<Leg> legs, List<ProfileSample> profile) {
        public Route {
            Objects.requireNonNull(id); Objects.requireNonNull(sourceNodeId); Objects.requireNonNull(receiverNodeId);
            stations = List.copyOf(stations); legs = List.copyOf(legs); profile = List.copyOf(profile);
            if (id.isBlank() || sourceNodeId.equals(receiverNodeId) || stations.size() < 3 || legs.size() < 2
                    || !finite(releasedSolidCubicMetres, retainedSourceSolidCubicMetres)
                    || releasedSolidCubicMetres <= 0 || retainedSourceSolidCubicMetres <= 0
                    || retainedSourceSolidCubicMetres > releasedSolidCubicMetres + Math.max(1e-7, releasedSolidCubicMetres * 1e-8)
                    || stations.getFirst().kind() != Kind.SOURCE || stations.getLast().kind() != Kind.DEPOSIT
                    || !stations.getFirst().nodeId().equals(sourceNodeId)
                    || !stations.getLast().nodeId().equals(receiverNodeId) || profile.isEmpty())
                throw new IllegalArgumentException("Invalid observable source corridor");
            String account = sourceNodeId + "/bedrock"; int index = -1;
            for (Leg leg : legs) {
                if (leg.transferIndex() <= index || !leg.fromAccount().equals(account))
                    throw new IllegalArgumentException("Corridor events are not a chronological account chain");
                index = leg.transferIndex(); account = leg.toAccount();
            }
            if (legs.getFirst().kind() != TransferKind.BEDROCK_SLOPE_FAILURE
                    || !account.equals(receiverNodeId + "/sediment"))
                throw new IllegalArgumentException("Corridor endpoints do not bind the source and final sediment");
        }
    }

    /** No scene, field or mutable history ownership is retained by the guide. */
    public static final class Result {
        private final String sceneFingerprint, historyFingerprint, provenanceFingerprint, fingerprint;
        private final List<Route> routes;
        private final List<String> omissionIds;
        private Result(V5S1FailureProvenance.Result provenance, List<Route> routes, List<String> omissions) {
            sceneFingerprint = provenance.sceneFingerprint(); historyFingerprint = provenance.historyFingerprint();
            provenanceFingerprint = provenance.fingerprint(); this.routes = List.copyOf(routes);
            omissionIds = List.copyOf(omissions);
            fingerprint = GeologicalHistory.digest(VERSION, sceneFingerprint, historyFingerprint,
                    provenanceFingerprint, this.routes.toString(), omissionIds.toString());
        }
        public String sceneFingerprint() { return sceneFingerprint; }
        public String historyFingerprint() { return historyFingerprint; }
        public String provenanceFingerprint() { return provenanceFingerprint; }
        public String fingerprint() { return fingerprint; }
        public List<Route> routes() { return routes; }
        public List<String> omissionIds() { return omissionIds; }
    }

    private V5S1DebrisCorridor() {}

    public static Result compile(V5S1Scene scene) { return compile(scene, Limits.development()); }

    public static Result compile(V5S1Scene scene, Limits limits) {
        Objects.requireNonNull(scene); Objects.requireNonNull(limits);
        Work work = new Work(limits); work.add(1);
        var provenance = V5S1FailureProvenance.compile(scene);
        if (provenance.releasedBySource().isEmpty()) return new Result(provenance, List.of(), List.of());
        var witness = V5S1DebrisFeatureWitness.compile(scene);
        Map<String, V5S1DebrisFeatureWitness.ProjectionSite> projected = new TreeMap<>();
        for (var site : witness.projectionSites()) { work.add(1); projected.put(site.nodeId(), site); }
        Map<String, NodeState> before = beforeFailure(scene);
        Map<String, List<V5S1FailureProvenance.Move>> incoming = new HashMap<>();
        for (var move : provenance.moves()) {
            work.add(1); incoming.computeIfAbsent(move.toAccount(), ignored -> new ArrayList<>()).add(move);
        }
        var origins = new ArrayList<>(provenance.releasedBySource().keySet());
        origins.sort(Comparator.<String>comparingDouble(provenance.releasedBySource()::get).reversed().thenComparing(id -> id));
        List<Route> routes = new ArrayList<>(); List<String> omissions = new ArrayList<>();
        int maxX = V5S1BlockMapper.extentBlocks(scene.request().width(), scene.request().cellSizeMetres());
        int maxZ = V5S1BlockMapper.extentBlocks(scene.request().depth(), scene.request().cellSizeMetres());
        for (String source : origins) {
            work.add(1);
            if (routes.size() >= limits.maximumRoutes()) break;
            NodeState sourceNode = scene.history().node(source);
            Station start = sourceStation(scene, before, sourceNode, provenance.releasedBySource().get(source), maxX, maxZ, work);
            if (start == null) { omissions.add(source + ":source-not-exposed-at-native-node"); continue; }
            var receivers = new ArrayList<>(projected.keySet());
            receivers.sort(Comparator.<String>comparingDouble(id -> provenance.retainedByNode()
                    .getOrDefault(id, Map.of()).getOrDefault(source, 0.0)).reversed().thenComparing(id -> id));
            boolean found = false;
            for (String receiver : receivers) {
                work.add(1);
                double retained = provenance.retainedByNode().getOrDefault(receiver, Map.of()).getOrDefault(source, 0.0);
                if (source.equals(receiver) || retained <= MIN_SOURCE_VOLUME) continue;
                List<Leg> legs = temporalPath(incoming, source, receiver, work);
                if (legs.isEmpty() || legs.stream().noneMatch(l -> l.kind() == TransferKind.TALUS
                        || l.kind() == TransferKind.HILLSLOPE || l.kind() == TransferKind.STREAM_TRANSPORT)) continue;
                var deposit = projected.get(receiver);
                var endColumn = V5S1BlockMapper.column(scene, deposit.localX(), deposit.localZ());
                if (endColumn.surfaceMaterial() != V5S1Scene.Material.SEDIMENT) continue;
                List<Station> stations = new ArrayList<>(); stations.add(start);
                for (int i = 0; i < legs.size() - 1; i++) {
                    work.add(1); String id = physicalNode(legs.get(i).toAccount());
                    NodeState node = scene.history().node(id);
                    int x = (int) Math.round(node.xMetres()), z = (int) Math.round(node.zMetres());
                    if (node.xMetres() != x || node.zMetres() != z) continue;
                    Station prior = stations.getLast();
                    if (prior.localX() == x && prior.localZ() == z) continue;
                    stations.add(station(scene, before, Kind.TRANSFER, id, x, z, maxX, maxZ, work));
                    if (stations.size() >= limits.maximumStations()) break;
                }
                if (stations.size() >= limits.maximumStations()) { omissions.add(source + ":station-bound"); continue; }
                Station prior = stations.getLast();
                if (prior.localX() == deposit.localX() && prior.localZ() == deposit.localZ() && stations.size() > 1)
                    stations.removeLast();
                stations.add(station(scene, before, Kind.DEPOSIT, receiver, deposit.localX(), deposit.localZ(), maxX, maxZ, work));
                if (stations.stream().map(s -> s.worldX() + ":" + s.worldZ()).distinct().count() < 3) continue;
                List<ProfileSample> profile = profile(scene, before, stations, maxX, maxZ, work);
                String id = GeologicalHistory.digest(VERSION, scene.fingerprint(), source, receiver, legs.toString()).substring(0, 24);
                routes.add(new Route(id, source, receiver, provenance.releasedBySource().get(source), retained,
                        stations, legs, profile)); found = true; break;
            }
            if (!found) omissions.add(source + ":no-projected-temporal-transport-chain");
        }
        work.add(1);
        return new Result(provenance, routes, omissions);
    }

    private static Map<String, NodeState> beforeFailure(V5S1Scene scene) {
        String epoch = scene.history().transfers().stream().filter(t -> t.kind() == TransferKind.BEDROCK_SLOPE_FAILURE)
                .map(t -> t.epochId()).distinct().reduce((a, b) -> {
                    throw new IllegalArgumentException("Corridor requires one explicit failure interval");
                }).orElseThrow();
        var map = new TreeMap<String, NodeState>();
        scene.history().history().stream().filter(e -> e.epochId().equals(epoch)).findFirst().orElseThrow()
                .before().forEach(n -> map.put(n.id(), n));
        return map;
    }

    private static Station sourceStation(V5S1Scene scene, Map<String, NodeState> before, NodeState node,
                                          double released, int maxX, int maxZ, Work work) {
        work.add(1); int x = (int) Math.round(node.xMetres()), z = (int) Math.round(node.zMetres());
        if (node.xMetres() != x || node.zMetres() != z || released / node.areaSquareMetres() < .5
                || (int) Math.floor(before.get(node.id()).bedrockYMetres()) - (int) Math.floor(node.bedrockYMetres()) < 1)
            return null;
        var column = V5S1BlockMapper.column(scene, x, z);
        if (column.surfaceMaterial() != V5S1Scene.Material.BARE_ROCK || column.snowLayers() != 0) return null;
        return station(scene, before, Kind.SOURCE, node.id(), x, z, maxX, maxZ, work);
    }

    private static List<Leg> temporalPath(Map<String, List<V5S1FailureProvenance.Move>> incoming,
                                         String source, String receiver, Work work) {
        String account = receiver + "/sediment"; int beforeIndex = Integer.MAX_VALUE;
        List<Leg> reversed = new ArrayList<>();
        while (!account.equals(source + "/bedrock")) {
            work.state(); V5S1FailureProvenance.Move last = null;
            var candidates = incoming.getOrDefault(account, List.of());
            for (int i = candidates.size() - 1; i >= 0; i--) {
                work.add(1); var candidate = candidates.get(i);
                if (candidate.transferIndex() < beforeIndex
                        && candidate.sourceSolidCubicMetres().getOrDefault(source, 0.0) > MIN_SOURCE_VOLUME) {
                    last = candidate; break;
                }
            }
            if (last == null || last.fromAccount().endsWith("/export")) return List.of();
            reversed.add(new Leg(last.transferIndex(), last.kind(), last.fromAccount(), last.toAccount(),
                    last.sourceSolidCubicMetres().get(source)));
            account = last.fromAccount(); beforeIndex = last.transferIndex();
        }
        Collections.reverse(reversed);
        return List.copyOf(reversed);
    }

    private static Station station(V5S1Scene scene, Map<String, NodeState> before, Kind kind, String node,
                                    int x, int z, int maxX, int maxZ, Work work) {
        work.add(1); var column = V5S1BlockMapper.column(scene, x, z);
        var point = scene.reconstruction().finalField().sample(x, z);
        return new Station(kind, node, x, z, x - maxX / 2, z - maxZ / 2, column.surfaceY(), column.snowLayers(),
                priorSurface(scene, before, x, z, work), point.surfaceYMetres(), point.bedrockYMetres(),
                point.bulkSedimentThicknessMetres());
    }

    private static List<ProfileSample> profile(V5S1Scene scene, Map<String, NodeState> before,
                                              List<Station> stations, int maxX, int maxZ, Work work) {
        List<ProfileSample> result = new ArrayList<>();
        for (int i = 1; i < stations.size(); i++) {
            Station a = stations.get(i - 1), b = stations.get(i);
            int steps = Math.max(Math.abs(b.localX() - a.localX()), Math.abs(b.localZ() - a.localZ()));
            for (int step = i == 1 ? 0 : 1; step <= steps; step++) {
                work.add(1); double fraction = steps == 0 ? 0 : step / (double) steps;
                int x = (int) Math.round(a.localX() + fraction * (b.localX() - a.localX()));
                int z = (int) Math.round(a.localZ() + fraction * (b.localZ() - a.localZ()));
                var point = scene.reconstruction().finalField().sample(x, z);
                var column = V5S1BlockMapper.column(scene, x, z);
                result.add(new ProfileSample(x, z, x - maxX / 2, z - maxZ / 2,
                        priorSurface(scene, before, x, z, work), point.surfaceYMetres(), point.bedrockYMetres(),
                        point.bulkSedimentThicknessMetres(), column.surfaceY(), column.snowLayers()));
            }
        }
        return List.copyOf(result);
    }

    private static double priorSurface(V5S1Scene scene, Map<String, NodeState> before, int x, int z, Work work) {
        var basis = scene.reconstruction().finalField().pointBasis(x, z, work::add);
        double rock = 0, bulk = 0;
        for (var weight : basis.weights()) {
            work.add(1); var node = Objects.requireNonNull(before.get(weight.nodeId()));
            rock += weight.weight() * node.bedrockYMetres();
            bulk += weight.weight() * node.sedimentBulkThicknessMetres();
        }
        return rock + Math.max(0, bulk);
    }

    private static String physicalNode(String account) {
        int slash = account.lastIndexOf('/');
        if (slash < 1) throw new IllegalArgumentException("Unknown provenance material account");
        return account.substring(0, slash);
    }

    private static boolean finite(double... values) {
        for (double value : values) if (!Double.isFinite(value)) return false;
        return true;
    }

    private static final class Work {
        private final Limits limits; private long used; private int states;
        private Work(Limits limits) { this.limits = limits; }
        void add(long count) {
            PlanningCancellation.checkpoint();
            if (count < 0 || count > limits.maximumWork() - used)
                throw new IllegalStateException("Debris-corridor work budget exceeded");
            used += count;
        }
        void state() {
            add(1);
            if (++states > limits.maximumSearchStates())
                throw new IllegalStateException("Debris-corridor temporal-state budget exceeded");
        }
    }
}
