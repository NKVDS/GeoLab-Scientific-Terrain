package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.natural.GlobalNaturalHistory.NodeKey;
import com.geolab.worldgen.natural.GlobalNaturalHistory.Source;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.Identity;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeData;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.TreeSet;

/** Complete finite initial dry-graph catchments on the global square-CV
 * lattice. No rectangle clips receiver or upstream searches. A COMPLETE result
 * certifies only the sampled initial steepest-descent graph, not a continuous
 * divide, whole-history zero flux, water surface, lake storage, or publication.
 * The source must deterministically bind this spacing and all node facts in its
 * fingerprint. Initial facts are not historical boundary receipts. */
public final class InitialDrainageGraph {
    public static final String VERSION = "initial-global-dry-drainage-v2";
    public static final String LIMITATION = "Initial dry graph only: no continuous or whole-history divide, hillslope closure, lake level/storage, finite-water release, or native publication authority";
    private InitialDrainageGraph() {}

    /** Bounds all sampled nodes (including exterior probes), all node/face
     * visits and the total downstream transitions across the entire request.
     * None of these allowances is reset for another seed or basin. */
    public record Limits(int spacingMetres, int maximumNodes, long maximumWork, int maximumDownstreamSteps) {
        public Limits {
            if (spacingMetres < 2 || spacingMetres > 65_536 || maximumNodes < 1 || maximumWork < 1 || maximumDownstreamSteps < 0)
                throw new IllegalArgumentException("Invalid fixed initial drainage budget");
        }
    }
    public enum Status { COMPLETE, UNKNOWN }
    public enum UnknownReason { NONE, NODE_EXHAUSTED, WORK_EXHAUSTED, DOWNSTREAM_EXHAUSTED, INVALID_SOURCE, INVALID_ADDRESS }


    /** A null target is an initial local sink. Equal or uphill neighbours never
     * receive flow, so flat plateaux remain separate sinks rather than an
     * invented flat-resolution network. */
    public record Receiver(NodeKey target, double slope, double dropMetres) {
        public boolean isSink() { return target == null; }
    }
    /** Includes the original material, rainfall and runoff facts unmodified. */
    public record BasinNode(NodeKey key, NodeData data, double areaSquareMetres, Receiver receiver) {
        public BasinNode { Objects.requireNonNull(key); Objects.requireNonNull(data); Objects.requireNonNull(receiver); }
    }
    /** Every crossing lattice face appears in both directions. These are
     * initial receiver-exclusion observations, NEVER NO_FLUX history receipts.
     * Each full square-CV face has width and centre distance equal to spacing. */
    public record BoundaryFace(NodeKey from, NodeKey to, boolean fromInside, NodeData fromData, NodeData toData,
                               Receiver fromReceiver, Receiver toReceiver, double distanceMetres, double faceWidthMetres) {
        public BoundaryFace {
            Objects.requireNonNull(from); Objects.requireNonNull(to); Objects.requireNonNull(fromData); Objects.requireNonNull(toData);
            Objects.requireNonNull(fromReceiver); Objects.requireNonNull(toReceiver);
        }
        public String id() { return "face/" + from.id() + "->" + to.id(); }
        public NodeKey inside() { return fromInside ? from : to; }
        public NodeKey outside() { return fromInside ? to : from; }
    }
    public static final class Basin {
        private final String id, fingerprint, sourceFingerprint, hostFingerprint;
        private final int spacing;
        private final NodeKey sink;
        private final Map<NodeKey, BasinNode> nodes;
        private final Map<String, BoundaryFace> boundaryFaces;
        private Basin(String sourceFingerprint, String hostFingerprint, int spacing, NodeKey sink,
                      Map<NodeKey, BasinNode> nodes, Map<String, BoundaryFace> boundaryFaces) {
            this.sourceFingerprint = sourceFingerprint; this.hostFingerprint = hostFingerprint;
            this.spacing = spacing; this.sink = sink;
            this.nodes = immutable(nodes); this.boundaryFaces = immutable(boundaryFaces);
            id = basinId(sourceFingerprint, spacing, sink);
            fingerprint = NaturalDigests.digest(VERSION, id, hostFingerprint, this.nodes.toString(), this.boundaryFaces.toString(), LIMITATION);
        }
        public String id() { return id; }
        public String fingerprint() { return fingerprint; }
        public String sourceFingerprint() { return sourceFingerprint; }
        public String hostFingerprint() { return hostFingerprint; }
        public int spacingMetres() { return spacing; }
        public NodeKey sink() { return sink; }
        public Map<NodeKey, BasinNode> nodes() { return nodes; }
        public Map<String, BoundaryFace> boundaryFaces() { return boundaryFaces; }
        public String limitation() { return LIMITATION; }
    }
    /** UNKNOWN retains counts and resolved seed sinks solely as diagnostics.
     * Its basins map is empty even if some requested basins closed beforehand. */
    public static final class Result {
        private final Status status;
        private final UnknownReason reason;
        private final String detail, fingerprint;
        private final String sourceFingerprint;
        private final int spacing;
        private final long consumedWork;
        private final int sampledNodes, evaluatedReceivers, discoveredUpstreamNodes, downstreamSteps;
        private final Map<NodeKey, NodeKey> seedSinks;
        private final Map<String, Basin> basins;
        private Result(Status status, UnknownReason reason, String detail, Search search, Map<String, Basin> complete) {
            this.status = status; this.reason = reason; this.detail = detail;
            sourceFingerprint = search.sourceFingerprint; spacing = search.limits.spacingMetres();
            consumedWork = search.work; sampledNodes = search.data.size(); evaluatedReceivers = search.receivers.size();
            discoveredUpstreamNodes = search.discoveredUpstreamNodes; downstreamSteps = search.downstreamSteps;
            seedSinks = immutable(search.seedSinks);
            basins = status == Status.COMPLETE ? immutable(complete) : Map.of();
            var signatures = new TreeMap<String, String>();
            basins.forEach((id, basin) -> signatures.put(id, basin.fingerprint()));
            fingerprint = NaturalDigests.digest(VERSION, search.sourceFingerprint, Integer.toString(search.limits.spacingMetres()),
                    status.name(), reason.name(), signatures.toString(), LIMITATION);
        }
        public Status status() { return status; }
        public UnknownReason reason() { return reason; }
        public String detail() { return detail; }
        public String fingerprint() { return fingerprint; }
        public long consumedWork() { return consumedWork; }
        public long workConsumed() { return consumedWork; }
        public int sampledNodes() { return sampledNodes; }
        public int evaluatedReceivers() { return evaluatedReceivers; }
        public int discoveredUpstreamNodes() { return discoveredUpstreamNodes; }
        public int downstreamSteps() { return downstreamSteps; }
        public Map<NodeKey, NodeKey> seedSinks() { return seedSinks; }
        public Map<String, Basin> basins() { return basins; }
        public String limitation() { return LIMITATION; }
        public void requireComplete() {
            if (status != Status.COMPLETE) throw new IllegalStateException("UNKNOWN initial drainage: " + reason + ": " + detail);
        }
        public Basin basinFor(NodeKey seed) {
            requireComplete();
            NodeKey sink = seedSinks.get(seed);
            if (sink == null) throw new IllegalArgumentException("Node was not a requested initial drainage seed");
            return basins.get(basinId(sourceFingerprint, spacing, sink));
        }
    }

    public static Result discover(Identity identity, Collection<NodeKey> seeds, Source source, Limits limits) {
        Objects.requireNonNull(identity); Objects.requireNonNull(limits);
        if (seeds == null || seeds.isEmpty()) throw new IllegalArgumentException("No initial drainage seed nodes");
        var orderedSeeds = new TreeSet<NodeKey>();
        for (NodeKey key : seeds) orderedSeeds.add(Objects.requireNonNull(key));
        var search = new Search(identity, source, limits);
        var completed = new TreeMap<String, Basin>();
        try {
            search.validateSource();
            var sinks = new TreeSet<NodeKey>();
            for (NodeKey seed : orderedSeeds) {
                NodeKey sink = search.sink(seed);
                search.seedSinks.put(seed, sink); sinks.add(sink);
            }
            for (NodeKey sink : sinks) {
                Basin basin = search.basin(sink); completed.put(basin.id(), basin);
            }
            search.validateSource();
            return new Result(Status.COMPLETE, UnknownReason.NONE,
                    "All global upstream receivers closed for " + completed.size() + " finite initial basin(s); " + LIMITATION, search, completed);
        } catch (Halt halt) {
            return new Result(Status.UNKNOWN, halt.reason, halt.getMessage(), search, Map.of());
        } catch (RuntimeException invalid) {
            com.geolab.worldgen.performance.PlanningCancellation.rethrowIfCancelled(invalid);
            return new Result(Status.UNKNOWN, UnknownReason.INVALID_SOURCE,
                    invalid.getClass().getSimpleName() + ": " + invalid.getMessage(), search, Map.of());
        }
    }

    /** Canonical undirected adjacency of the unbounded lattice, not a window. */
    public static List<NodeKey> neighbours(NodeKey key) {
        Objects.requireNonNull(key);
        try {
            return GlobalNaturalHistory.neighbours(key);
        } catch (ArithmeticException overflow) {
            throw new IllegalArgumentException("Global initial drainage neighbour address overflow", overflow);
        }
    }
    public static double areaSquareMetres(NodeKey key, int spacingMetres) {
        Objects.requireNonNull(key);
        if (spacingMetres < 2 || spacingMetres > 65_536) throw new IllegalArgumentException("Invalid global initial drainage spacing");
        return (double) spacingMetres * spacingMetres;
    }
    public static String basinId(String sourceFingerprint, int spacingMetres, NodeKey sink) {
        text(sourceFingerprint); Objects.requireNonNull(sink);
        if (spacingMetres < 2 || spacingMetres > 65_536) throw new IllegalArgumentException("Invalid initial basin spacing");
        return "initial-basin/" + NaturalDigests.digest(VERSION, sourceFingerprint, Integer.toString(spacingMetres), sink.id());
    }

    private static final class Search {
        final Identity identity;
        final Source source;
        final Limits limits;
        final double distance;
        final Map<NodeKey, NodeData> data = new HashMap<>();
        final Map<NodeKey, Receiver> receivers = new HashMap<>();
        final Map<NodeKey, NodeKey> resolvedSinks = new HashMap<>();
        final Map<NodeKey, NodeKey> seedSinks = new TreeMap<>();
        String sourceFingerprint = "", hostFingerprint = "";
        long work;
        int downstreamSteps, discoveredUpstreamNodes;
        Search(Identity identity, Source source, Limits limits) {
            this.identity = identity; this.source = source; this.limits = limits;
            distance = limits.spacingMetres();
        }
        void tick() {
            if (work == limits.maximumWork()) throw new Halt(UnknownReason.WORK_EXHAUSTED, "Fixed initial source/node/face budget exhausted; no allowance was reset");
            work++;
        }
        void validateSource() {
            tick();
            if (source == null) throw new Halt(UnknownReason.INVALID_SOURCE, "Missing initial physical node source");
            String fingerprint = source.fingerprint(), host = source.hostFingerprint();
            text(fingerprint); text(host);
            if (!identity.hostFingerprint().equals(host)) throw new Halt(UnknownReason.INVALID_SOURCE, "Initial source differs from the recipe's frozen host");
            int spacing = source.spacingMetres();
            if (spacing != 0 && spacing != limits.spacingMetres())
                throw new Halt(UnknownReason.INVALID_SOURCE, "Initial source spacing differs from the fixed drainage grid");
            if (!sourceFingerprint.isEmpty() && (!sourceFingerprint.equals(fingerprint) || !hostFingerprint.equals(host)))
                throw new Halt(UnknownReason.INVALID_SOURCE, "Initial physical source identity changed during discovery");
            sourceFingerprint = fingerprint; hostFingerprint = host;
        }
        NodeData read(NodeKey key) {
            tick();
            NodeData value = data.get(key);
            if (value != null) return value;
            if (data.size() == limits.maximumNodes()) throw new Halt(UnknownReason.NODE_EXHAUSTED, "Fixed sampled-node budget exhausted including exterior probes");
            double x = xMetres(key, limits.spacingMetres()), z = zMetres(key, limits.spacingMetres());
            if (!Double.isFinite(x) || !Double.isFinite(z)) throw new Halt(UnknownReason.INVALID_ADDRESS, "Nonfinite global node address: " + key.id());
            value = source.node(key);
            if (value == null) throw new Halt(UnknownReason.INVALID_SOURCE, "Missing initial physical node: " + key.id());
            double surface = value.surfaceYMetres();
            if (!Double.isFinite(surface) || value.bedrockYMetres() < TallWorldSpec.NATURAL_MIN_Y || surface > TallWorldSpec.NATURAL_MAX_Y)
                throw new Halt(UnknownReason.INVALID_SOURCE, "Initial physical node outside the scientific natural envelope: " + key.id());
            // Reuse the existing finite material/rain inventory validator.
            new SparseLandscapeEvolution.Node(key.id(), x, z, areaSquareMetres(key, limits.spacingMetres()),
                    value.bedrockYMetres(), value.sedimentBulkThicknessMetres(), value.porosity(),
                    value.rainfallMetresPerYear(), value.runoffFraction(), value.parameters());
            data.put(key, value); return value;
        }
        Receiver receiver(NodeKey key) {
            tick();
            Receiver cached = receivers.get(key);
            if (cached != null) return cached;
            NodeData here = read(key);
            NodeKey target = null; double slope = 0, drop = 0;
            List<NodeKey> adjacent;
            try { adjacent = neighbours(key); }
            catch (IllegalArgumentException invalid) { throw new Halt(UnknownReason.INVALID_ADDRESS, invalid.getMessage()); }
            for (NodeKey other : adjacent) {
                tick(); NodeData there = read(other);
                double actual = Math.hypot(xMetres(key, limits.spacingMetres()) - xMetres(other, limits.spacingMetres()),
                        zMetres(key, limits.spacingMetres()) - zMetres(other, limits.spacingMetres()));
                if (!Double.isFinite(actual) || Math.abs(actual - distance) > 1e-9 * Math.max(1, actual))
                    throw new Halt(UnknownReason.INVALID_ADDRESS, "Global lattice separation is below address resolution: " + key.id());
                double d = here.surfaceYMetres() - there.surfaceYMetres(), s = d / distance;
                // Match the globally addressed history receiver rule, including numeric ties.
                if (s > slope || s > 0 && s == slope && (target == null || other.compareTo(target) < 0)) {
                    target = other; slope = s; drop = d;
                }
            }
            Receiver result = new Receiver(target, slope, drop);
            receivers.put(key, result); return result;
        }
        NodeKey sink(NodeKey seed) {
            var path = new ArrayList<NodeKey>();
            NodeKey current = seed, sink;
            while (true) {
                tick();
                NodeKey known = resolvedSinks.get(current);
                if (known != null) { sink = known; break; }
                path.add(current);
                Receiver route = receiver(current);
                if (route.isSink()) { sink = current; break; }
                if (downstreamSteps == limits.maximumDownstreamSteps())
                    throw new Halt(UnknownReason.DOWNSTREAM_EXHAUSTED, "Fixed total downstream transition allowance exhausted before a sink");
                downstreamSteps++; current = route.target();
            }
            for (NodeKey key : path) resolvedSinks.put(key, sink);
            return sink;
        }
        Basin basin(NodeKey sink) {
            var members = new TreeSet<NodeKey>(); var pending = new TreeSet<NodeKey>();
            members.add(sink); pending.add(sink); discoveredUpstreamNodes++;
            while (!pending.isEmpty()) {
                tick(); NodeKey inside = pending.pollFirst();
                for (NodeKey outside : neighbours(inside)) {
                    tick(); Receiver route = receiver(outside);
                    if (inside.equals(route.target()) && members.add(outside)) {
                        discoveredUpstreamNodes++; pending.add(outside);
                    }
                }
            }
            var basinNodes = new TreeMap<NodeKey, BasinNode>(); var faces = new TreeMap<String, BoundaryFace>();
            for (NodeKey key : members) {
                tick(); NodeData here = read(key); Receiver route = receiver(key);
                if (route.isSink() != key.equals(sink) || !route.isSink() && !members.contains(route.target()))
                    throw new Halt(UnknownReason.INVALID_SOURCE, "Initial receiver closure inconsistent at " + key.id());
                basinNodes.put(key, new BasinNode(key, here, areaSquareMetres(key, limits.spacingMetres()), route));
                for (NodeKey outside : neighbours(key)) {
                    tick();
                    if (members.contains(outside)) continue;
                    NodeData there = read(outside); Receiver exterior = receiver(outside);
                    if (!exterior.isSink() && members.contains(exterior.target())) throw new Halt(UnknownReason.INVALID_SOURCE, "Uncollected global upstream receiver at " + outside.id());
                    BoundaryFace forward = new BoundaryFace(key, outside, true, here, there, route, exterior, distance, distance);
                    BoundaryFace reverse = new BoundaryFace(outside, key, false, there, here, exterior, route, distance, distance);
                    faces.put(forward.id(), forward); faces.put(reverse.id(), reverse);
                }
            }
            return new Basin(sourceFingerprint, hostFingerprint, limits.spacingMetres(), sink, basinNodes, faces);
        }
    }
    private static final class Halt extends RuntimeException {
        private static final long serialVersionUID = 1L;
        final UnknownReason reason;
        Halt(UnknownReason reason, String detail) { super(detail); this.reason = reason; }
    }
    private static <K extends Comparable<? super K>, V> Map<K, V> immutable(Map<K, V> values) {
        return Collections.unmodifiableMap(new TreeMap<>(values));
    }
    private static void text(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing stable initial drainage source identity");
    }

    public static double xMetres(NodeKey key, int spacingMetres) { return key.xMetres(spacingMetres); }
    public static double zMetres(NodeKey key, int spacingMetres) { return key.zMetres(spacingMetres); }

    /** Actual initial host/material/rain facts on the one production topology.
     * Parameters/runoff remain explicit caller recipe inputs; no future
     * receiver, history, finite lake stock or boundary flux is fabricated. */
    public static Source naturalSource(NaturalTerrainField field, int spacingMetres,
                                       SparseLandscapeEvolution.Parameters parameters, double runoffFraction) {
        Objects.requireNonNull(field); Objects.requireNonNull(parameters);
        if (spacingMetres < 2 || spacingMetres > 65_536 || !Double.isFinite(runoffFraction) || runoffFraction < 0 || runoffFraction > 1)
            throw new IllegalArgumentException("Invalid global initial physical source recipe");
        return new Source() {
            private final String fingerprint = NaturalDigests.digest(VERSION, field.fingerprint(), Integer.toString(spacingMetres),
                    parameters.toString(), Double.toHexString(runoffFraction), "global-square-centres; actual-initial-bare-rock-host");
            @Override public String fingerprint() { return fingerprint; }
            @Override public String hostFingerprint() { return field.fingerprint(); }
            @Override public int spacingMetres() { return spacingMetres; }
            @Override public NodeData node(NodeKey key) {
                double x = xMetres(key, spacingMetres), z = zMetres(key, spacingMetres);
                var control = field.at(x, z);
                return new NodeData(field.height(x, z), 0, 0,
                        control.precipitationMetresPerSecond() * SparseLandscapeEvolution.SECONDS_PER_YEAR, runoffFraction, parameters);
            }
        };
    }
}
