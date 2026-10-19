package com.geolab.worldgen.causal;

import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKey;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKind;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;

/** QA support discovery, not a triangulation, water-head solve or publication
 * authority. A globally fixed bare bed admits exact closure of its discrete
 * strict-downhill routing graph. Changing beds must use another producer.
 * Full lattice control volumes are retained, including at the discovered cut;
 * neither a request rectangle nor a truncated nodal area is a divide. */
public final class CausalFixedBedCatchments {
    public static final String MODEL = "causal-fixed-bed-full-dual-catchments-v1";
    public static final String EXECUTOR = "bounded-bidirectional-route-closure-v1";
    private CausalFixedBedCatchments() { }

    public record Limits(int maximumSelectedNodes, int maximumSamples, long maximumWork) {
        public Limits {
            if (maximumSelectedNodes < 1 || maximumSelectedNodes > 1_000_000
                    || maximumSamples < 1 || maximumSamples > 5_000_000 || maximumWork < 1)
                throw new IllegalArgumentException("Invalid catchment discovery admission");
        }
    }
    public enum Reason { NONE, CHANGING_BED_UNSUPPORTED, SOURCE_SUPPORT_UNKNOWN,
        SELECTED_NODE_LIMIT, SAMPLE_LIMIT, WORK_EXHAUSTED, NONFINITE_INPUT }

    /** Runoff is a unit-multiplier rate, not an independently spendable receipt.
     * Epoch multipliers/durations have NOT been applied or credited as water. */
    public record Node(NodeKey key, double surfaceYMetres, double areaSquareMetres,
                       Optional<NodeKey> receiver, double upstreamRunoffCubicMetresPerYear) { }
    public record CutFace(NodeKey inside, NodeKey outside, Optional<NodeKey> outsideReceiver) { }

    public static final class Component {
        private final String geometrySourceFingerprint, topologyFingerprint, sourceFingerprint, fingerprint;
        private final NodeKey sink;
        private final List<Node> nodes;
        private final List<CutFace> cut;
        private final double area, rain, runoff, maximumEpochRainfallMultiplier;
        private final boolean diffusionActive, streamsActive;
        private Component(String geometrySource, String source, NodeKey sink, List<Node> nodes, List<CutFace> cut,
                          double area, double rain, double runoff, double maximumEpochRainfallMultiplier,
                          boolean diffusionActive, boolean streamsActive) {
            geometrySourceFingerprint = geometrySource; sourceFingerprint = source; this.sink = sink;
            this.nodes = List.copyOf(nodes); this.cut = List.copyOf(cut);
            this.area = area; this.rain = rain; this.runoff = runoff;
            this.maximumEpochRainfallMultiplier = maximumEpochRainfallMultiplier;
            this.diffusionActive = diffusionActive; this.streamsActive = streamsActive;
            topologyFingerprint = GeologicalHistory.digest(MODEL, EXECUTOR, geometrySource, sink.toString(),
                    this.nodes.stream().map(Node::key).toList().toString(), this.cut.toString());
            fingerprint = GeologicalHistory.digest(MODEL, EXECUTOR, source, sink.toString(),
                    this.nodes.toString(), this.cut.toString(), Double.toHexString(area),
                    Double.toHexString(rain), Double.toHexString(runoff));
        }
        public String sourceFingerprint() { return sourceFingerprint; }
        public String topologyFingerprint() { return topologyFingerprint; }
        public String fingerprint() { return fingerprint; }
        public NodeKey sink() { return sink; }
        public List<Node> nodes() { return nodes; }
        public List<CutFace> cut() { return cut; }
        public double areaSquareMetres() { return area; }
        public double rainfallCubicMetresPerYear() { return rain; }
        public double runoffCubicMetresPerYear() { return runoff; }
        public boolean publicationAuthorized() { return false; }
        boolean bindsGeometry(CausalDryProgram geology, SparseLandscapeEvolution.Plan history, int spacingMetres) {
            return geometrySourceFingerprint.equals(GeologicalHistory.digest(MODEL, EXECUTOR, geology.fingerprint(),
                    history.fingerprint(), Integer.toString(spacingMetres)));
        }
        boolean bindsForcing(CausalDryProgram geology, SparseLandscapeEvolution.Plan history, int spacingMetres,
                             CausalRockEvolutionCompiler.Forcing forcing) {
            return bindsGeometry(geology, history, spacingMetres)
                    && sourceFingerprint.equals(GeologicalHistory.digest(geometrySourceFingerprint, forcing.toString()));
        }
    }
    public record Outcome(List<Component> components, Reason reason, String detail,
                          int sampledNodes, long workConsumed) {
        public Outcome { components = List.copyOf(components); }
        public boolean complete() { return reason == Reason.NONE; }
        public List<Component> requireComplete() {
            if (!complete()) throw new IllegalStateException("UNKNOWN catchment: " + reason + ": " + detail);
            return components;
        }
    }

    /** Seeds choose observations only. Once closure succeeds, any seed in the
     * same routed component produces the same component identity and contents.
     * No arbitrary Source/Exterior callback can certify the invariant bed. */
    public static Outcome discover(CausalDryProgram geology, CausalRockEvolutionCompiler.Forcing forcing,
                                   SparseLandscapeEvolution.Plan history, int spacingMetres,
                                   List<NodeKey> seeds, Limits limits) {
        Objects.requireNonNull(geology); Objects.requireNonNull(forcing); Objects.requireNonNull(history);
        Objects.requireNonNull(seeds); Objects.requireNonNull(limits); PlanningCancellation.checkpoint();
        if (spacingMetres < 2 || spacingMetres > 65_536 || seeds.isEmpty() || seeds.size() > 4096)
            throw new IllegalArgumentException("Invalid lattice/seed admission");
        var search = new Search(geology, forcing, spacingMetres, limits);
        try {
            double maximumMultiplier = 0;
            boolean diffusionActive = false, streamsActive = false;
            for (var epoch : history.epochs()) {
                search.work(1);
                search.number(forcing.rainfallMetresPerYear() * epoch.rainfallMultiplier());
                maximumMultiplier = Math.max(maximumMultiplier, epoch.rainfallMultiplier());
                diffusionActive |= epoch.processes().contains(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION);
                streamsActive |= epoch.processes().contains(SparseLandscapeEvolution.Process.STREAM_EROSION);
            }
            if (!fixed(forcing, diffusionActive, streamsActive))
                return new Outcome(List.of(), Reason.CHANGING_BED_UNSUPPORTED,
                        "Active geomorphic coefficients require whole-history coupled support, not an initial divide", 0, search.used);
            // Inputs have no initial sediment/mobile stock, boundary stock, or
            // head feedback. Every active operator has zero geomorphic rate.
            var orderedSeeds = new TreeSet<NodeKey>();
            for (NodeKey seed : seeds) { search.work(1); orderedSeeds.add(Objects.requireNonNull(seed)); }
            for (NodeKey seed : orderedSeeds) search.include(seed);
            search.close();
            String geometrySource = GeologicalHistory.digest(MODEL, EXECUTOR, geology.fingerprint(),
                    history.fingerprint(), Integer.toString(spacingMetres));
            String source = GeologicalHistory.digest(geometrySource, forcing.toString());
            var components = search.freeze(geometrySource, source, maximumMultiplier, diffusionActive, streamsActive);
            PlanningCancellation.checkpoint();
            return new Outcome(components, Reason.NONE,
                    "Complete fixed-bed routed components; no hydraulic/backwater, continuous divide or native authority",
                    search.samples.size(), search.used);
        } catch (Halt unknown) {
            return new Outcome(List.of(), unknown.reason, unknown.getMessage(), search.samples.size(), search.used);
        }
    }

    public record RateOutcome(Optional<Component> component, Reason reason, long workConsumed) {
        public RateOutcome { component = Objects.requireNonNull(component); }
        public Component requireComplete() {
            return component.orElseThrow(() -> new IllegalStateException("UNKNOWN fixed-bed rates: " + reason));
        }
    }

    /** Reuses actual frozen routes/full areas without a source, neighbour
     * search or another closure. This computes rates only, never water stock.
     * The original ordered history remains fixed; no new morphodynamics or
     * water-head feedback may be smuggled in through changed forcing. */
    public static RateOutcome recomputeRunoff(Component topology, CausalRockEvolutionCompiler.Forcing forcing, long maximumWork) {
        Objects.requireNonNull(topology); Objects.requireNonNull(forcing); PlanningCancellation.checkpoint();
        if (maximumWork < 1) throw new IllegalArgumentException("Invalid rate-work admission");
        if (!fixed(forcing, topology.diffusionActive, topology.streamsActive))
            return new RateOutcome(Optional.empty(), Reason.CHANGING_BED_UNSUPPORTED, 0);
        var work = new RateWork(maximumWork);
        try {
            work.tick(); work.number(forcing.rainfallMetresPerYear() * topology.maximumEpochRainfallMultiplier);
            var discharge = new TreeMap<NodeKey, Double>();
            double rain = 0, runoff = 0;
            for (var node : topology.nodes) {
                work.tick(); double localRain = work.number(node.areaSquareMetres() * forcing.rainfallMetresPerYear());
                double localRunoff = work.number(localRain * forcing.runoffFraction());
                rain = work.number(rain + localRain); runoff = work.number(runoff + localRunoff);
                discharge.put(node.key(), localRunoff);
            }
            var order = new ArrayList<>(topology.nodes);
            order.sort(Comparator.comparingDouble(Node::surfaceYMetres).reversed().thenComparing(n -> n.key().id()));
            for (var node : order) {
                work.tick();
                if (node.receiver().isPresent()) {
                    NodeKey target = node.receiver().orElseThrow();
                    discharge.put(target, work.number(discharge.get(target) + discharge.get(node.key())));
                }
            }
            var nodes = new ArrayList<Node>();
            for (var n : topology.nodes) {
                work.tick(); nodes.add(new Node(n.key(), n.surfaceYMetres(), n.areaSquareMetres(), n.receiver(), discharge.get(n.key())));
            }
            String source = GeologicalHistory.digest(topology.geometrySourceFingerprint, forcing.toString());
            var component = new Component(topology.geometrySourceFingerprint, source, topology.sink, nodes, topology.cut,
                    topology.area, rain, runoff, topology.maximumEpochRainfallMultiplier, topology.diffusionActive, topology.streamsActive);
            PlanningCancellation.checkpoint();
            return new RateOutcome(Optional.of(component), Reason.NONE, work.used);
        } catch (Halt unknown) {
            return new RateOutcome(Optional.empty(), unknown.reason, work.used);
        }
    }

    private static boolean fixed(CausalRockEvolutionCompiler.Forcing forcing, boolean diffusionActive, boolean streamsActive) {
        var p = forcing.parameters();
        return (!diffusionActive || p.diffusivitySquareMetresPerYear() == 0)
                && (!streamsActive || p.streamErodibility() == 0 && p.transportConcentration() == 0);
    }
    private static final class RateWork {
        private final long maximum;
        private long used;
        private RateWork(long maximum) { this.maximum = maximum; }
        private void tick() {
            PlanningCancellation.checkpoint();
            if (used == maximum) throw new Halt(Reason.WORK_EXHAUSTED, "Rate allowance exhausted");
            used++;
        }
        private double number(double value) {
            if (!Double.isFinite(value)) throw new Halt(Reason.NONFINITE_INPUT, "Nonfinite rate accumulation");
            return value;
        }
    }

    private record Route(double surface, Optional<NodeKey> receiver) { }
    private static final class Halt extends RuntimeException {
        private final Reason reason;
        private Halt(Reason reason, String detail) { super(detail); this.reason = reason; }
    }
    private static final class Search {
        private final CausalDryProgram geology;
        private final CausalRockEvolutionCompiler.Forcing forcing;
        private final int spacing;
        private final Limits limits;
        private final Map<NodeKey, Double> samples = new TreeMap<>();
        private final Map<NodeKey, Route> routes = new TreeMap<>();
        private final TreeSet<NodeKey> selected = new TreeSet<>();
        private final ArrayDeque<NodeKey> pending = new ArrayDeque<>();
        private long used;
        private Search(CausalDryProgram geology, CausalRockEvolutionCompiler.Forcing forcing, int spacing, Limits limits) {
            this.geology = geology; this.forcing = forcing; this.spacing = spacing; this.limits = limits;
        }
        private void work(long count) {
            PlanningCancellation.checkpoint();
            if (count > limits.maximumWork() - used) throw new Halt(Reason.WORK_EXHAUSTED, "One discovery allowance exhausted");
            used += count;
        }
        private double number(double value) {
            if (!Double.isFinite(value)) throw new Halt(Reason.NONFINITE_INPUT, "Nonfinite physical rate/geometry");
            return value;
        }
        private double surface(NodeKey key) {
            work(1); Double cached = samples.get(key); if (cached != null) return cached;
            if (samples.size() == limits.maximumSamples()) throw new Halt(Reason.SAMPLE_LIMIT, "Fringe sample admission exhausted");
            double x = key.xMetres(spacing), z = key.zMetres(spacing);
            if (!geology.declaration().outputDomain().contains(x, z))
                throw new Halt(Reason.SOURCE_SUPPORT_UNKNOWN, "Required real source node unavailable: " + key.id());
            work(1L + geology.declaration().history().frame().changes().size());
            double y = number(geology.surfaceY(x, z)); samples.put(key, y); return y;
        }
        private Route route(NodeKey key) {
            work(1); Route existing = routes.get(key); if (existing != null) return existing;
            double y = surface(key), best = 0; NodeKey receiver = null;
            // Same internal edge distance and node/name tie rule as the
            // square-centre solver, without a fabricated exterior port.
            double distance = spacing / Math.sqrt(2);
            for (NodeKey neighbour : neighbours(key)) {
                work(1); double slope = number((y - surface(neighbour)) / distance);
                if (slope > 0 && (slope > best || slope == best && neighbour.id().compareTo(receiver.id()) < 0)) {
                    best = slope; receiver = neighbour;
                }
            }
            var result = new Route(y, Optional.ofNullable(receiver)); routes.put(key, result); return result;
        }
        private void include(NodeKey key) {
            work(1); if (selected.contains(key)) return;
            if (selected.size() == limits.maximumSelectedNodes())
                throw new Halt(Reason.SELECTED_NODE_LIMIT, "Full physical component exceeds admission; no radius cut");
            selected.add(key); pending.add(key);
        }
        private void close() {
            while (!pending.isEmpty()) {
                work(1); NodeKey key = pending.removeFirst();
                var own = route(key); if (own.receiver().isPresent()) include(own.receiver().orElseThrow());
                for (NodeKey neighbour : neighbours(key)) {
                    work(1);
                    if (route(neighbour).receiver().filter(key::equals).isPresent()) include(neighbour);
                }
            }
        }
        private List<Component> freeze(String geometrySource, String source, double maximumMultiplier,
                                       boolean diffusionActive, boolean streamsActive) {
            // Strict descent makes a DAG. Descending height/name accumulation
            // is fixed independently of BFS order; reverse order resolves sinks.
            var descending = new ArrayList<>(selected);
            descending.sort(Comparator.<NodeKey>comparingDouble(key -> routes.get(key).surface()).reversed()
                    .thenComparing(NodeKey::id));
            var sinkByNode = new TreeMap<NodeKey, NodeKey>();
            for (int i = descending.size() - 1; i >= 0; i--) {
                work(1); NodeKey key = descending.get(i); var receiver = routes.get(key).receiver();
                NodeKey sink = receiver.isEmpty() ? key : sinkByNode.get(receiver.orElseThrow());
                if (sink == null) throw new IllegalStateException("Strict routing closure lost its receiver");
                sinkByNode.put(key, sink);
            }
            var discharge = new TreeMap<NodeKey, Double>();
            for (NodeKey key : selected) {
                work(1); discharge.put(key, number(number(area(key) * forcing.rainfallMetresPerYear()) * forcing.runoffFraction()));
            }
            for (NodeKey key : descending) {
                work(1); var receiver = routes.get(key).receiver();
                if (receiver.isPresent()) {
                    NodeKey target = receiver.orElseThrow();
                    discharge.put(target, number(discharge.get(target) + discharge.get(key)));
                }
            }
            var members = new TreeMap<NodeKey, List<NodeKey>>();
            for (NodeKey key : selected) { work(1); members.computeIfAbsent(sinkByNode.get(key), ignored -> new ArrayList<>()).add(key); }
            var result = new ArrayList<Component>();
            for (var entry : members.entrySet()) {
                var nodes = new ArrayList<Node>(); var cut = new ArrayList<CutFace>();
                double totalArea = 0, rain = 0, runoff = 0;
                for (NodeKey key : entry.getValue()) {
                    work(1); Route route = routes.get(key); double a = area(key);
                    totalArea = number(totalArea + a);
                    double localRain = number(a * forcing.rainfallMetresPerYear());
                    rain = number(rain + localRain); runoff = number(runoff + number(localRain * forcing.runoffFraction()));
                    nodes.add(new Node(key, route.surface(), a, route.receiver(), discharge.get(key)));
                    for (NodeKey outside : neighbours(key)) {
                        work(1); if (entry.getKey().equals(sinkByNode.get(outside))) continue;
                        Route external = routes.get(outside);
                        if (external == null || external.receiver().filter(key::equals).isPresent()
                                || route.receiver().filter(outside::equals).isPresent())
                            throw new IllegalStateException("Unclosed routed cut cannot freeze");
                        cut.add(new CutFace(key, outside, external.receiver()));
                    }
                }
                result.add(new Component(geometrySource, source, entry.getKey(), nodes, cut, totalArea, rain, runoff,
                        maximumMultiplier, diffusionActive, streamsActive));
            }
            return List.copyOf(result);
        }
        private double area(NodeKey key) {
            // Four complete adjacent squares meet at a corner; a centre owns
            // four triangle thirds. These are NOT clipped by observation bounds.
            return (double) spacing * spacing * (key.kind() == NodeKind.CORNER ? 2 : 1) / 3;
        }
    }

    private static List<NodeKey> neighbours(NodeKey key) {
        long x = key.x(), z = key.z();
        if (key.kind() == NodeKind.CENTRE)
            return List.of(new NodeKey(x, z, NodeKind.CORNER), new NodeKey(x + 1, z, NodeKind.CORNER),
                    new NodeKey(x + 1, z + 1, NodeKind.CORNER), new NodeKey(x, z + 1, NodeKind.CORNER));
        return List.of(new NodeKey(x - 1, z - 1, NodeKind.CENTRE), new NodeKey(x, z - 1, NodeKind.CENTRE),
                new NodeKey(x, z, NodeKind.CENTRE), new NodeKey(x - 1, z, NodeKind.CENTRE));
    }
}
