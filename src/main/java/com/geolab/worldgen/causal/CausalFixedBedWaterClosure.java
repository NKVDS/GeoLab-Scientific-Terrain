package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKey;
import com.geolab.worldgen.natural.SparseFinalHydrology;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;

/** Bounded, demand-driven support for a finite fixed-bed water inventory.
 * Reached real dual faces discover WHOLE adjacent routed components; their
 * actual rain histories are credited exactly once. No exterior supply,
 * transient hydraulics, changing-bed history or native publication is proved. */
public final class CausalFixedBedWaterClosure {
    public static final String MODEL = "causal-fixed-bed-finite-water-support-expansion-v1";
    private CausalFixedBedWaterClosure() { }

    public record Limits(int maximumRounds, long maximumWork,
                         CausalFixedBedCatchments.Limits discovery,
                         CausalFixedBedGeometry.Limits geometry,
                         CausalFixedBedRunoffHistory.Limits history,
                         CausalFixedBedSupport.Limits support,
                         SparseFinalHydrology.Limits water) {
        public Limits {
            if (maximumRounds < 1 || maximumRounds > 1024 || maximumWork < 1)
                throw new IllegalArgumentException("Invalid water support expansion admission");
            Objects.requireNonNull(discovery); Objects.requireNonNull(geometry); Objects.requireNonNull(history);
            Objects.requireNonNull(support); Objects.requireNonNull(water);
        }
    }
    public enum Reason { NONE, DISCOVERY_UNKNOWN, GEOMETRY_UNKNOWN, HISTORY_UNKNOWN, SUPPORT_UNKNOWN,
        WATER_UNKNOWN, WORK_EXHAUSTED, ROUND_LIMIT, STRUCTURE_LIMIT, INVALID_GAP }
    public static final class Solution {
        private final CausalFixedBedSupport.Support support;
        private final CausalFixedBedSupport.MergedInventory inventory;
        private final SparseFinalHydrology.Result water;
        private Solution(CausalFixedBedSupport.Support support, CausalFixedBedSupport.MergedInventory inventory,
                         SparseFinalHydrology.Result water) {
            water.requireComplete(); this.support = support; this.inventory = inventory; this.water = water;
        }
        public CausalFixedBedSupport.Support support() { return support; }
        public CausalFixedBedSupport.MergedInventory inventory() { return inventory; }
        public SparseFinalHydrology.Result water() { return water; }
        public boolean publicationAuthorized() { return false; }
        public boolean hydraulicExteriorClosed() { return false; }
    }
    public record Outcome(Optional<Solution> solution, Reason reason, String detail, int rounds,
                          int executedHistories, int selectedCells, long workConsumed,
                          List<SparseFinalHydrology.BoundaryGap> boundaryGaps) {
        public Outcome { solution = Objects.requireNonNull(solution); boundaryGaps = List.copyOf(boundaryGaps); }
        public Solution requireComplete() {
            return solution.orElseThrow(() -> new IllegalStateException("UNKNOWN finite-water support: " + reason + ": " + detail));
        }
    }
    public static Outcome solve(CausalDryProgram geology, CausalRockEvolutionCompiler.Forcing forcing,
                                SparseLandscapeEvolution.Plan plan, int spacing, List<NodeKey> seeds, Limits limits) {
        Objects.requireNonNull(geology); Objects.requireNonNull(forcing); Objects.requireNonNull(plan);
        Objects.requireNonNull(seeds); Objects.requireNonNull(limits); PlanningCancellation.checkpoint();
        if (seeds.isEmpty() || seeds.size() > 4096) throw new IllegalArgumentException("Invalid expansion seed admission");
        return new Search(geology, forcing, plan, spacing, limits).run(seeds);
    }
    private record Edge(String a, String b) implements Comparable<Edge> {
        private Edge { if (a.compareTo(b) > 0) { String t = a; a = b; b = t; } }
        public int compareTo(Edge e) { int c = a.compareTo(e.a); return c == 0 ? b.compareTo(e.b) : c; }
    }
    private static final class Stop extends RuntimeException {
        private final Reason reason;
        private Stop(Reason reason, String detail) { super(detail); this.reason = reason; }
    }
    private static final class Search {
        private final CausalDryProgram geology;
        private final CausalRockEvolutionCompiler.Forcing forcing;
        private final SparseLandscapeEvolution.Plan plan;
        private final int spacing;
        private final Limits limits;
        private final TreeMap<NodeKey, CausalFixedBedCatchments.Component> components = new TreeMap<>();
        private final TreeMap<NodeKey, CausalFixedBedRunoffHistory.History> histories = new TreeMap<>();
        private final TreeSet<NodeKey> cells = new TreeSet<>();
        private List<SparseFinalHydrology.BoundaryGap> gaps = List.of();
        private long used;
        private int rounds;
        private Search(CausalDryProgram geology, CausalRockEvolutionCompiler.Forcing forcing,
                       SparseLandscapeEvolution.Plan plan, int spacing, Limits limits) {
            this.geology = geology; this.forcing = forcing; this.plan = plan; this.spacing = spacing; this.limits = limits;
        }
        private long allowance(long stageMaximum) {
            PlanningCancellation.checkpoint();
            if (used == limits.maximumWork()) throw new Stop(Reason.WORK_EXHAUSTED, "Single total expansion allowance exhausted");
            return Math.min(stageMaximum, limits.maximumWork() - used);
        }
        private void charge(long n) {
            PlanningCancellation.checkpoint();
            if (n < 0 || n > limits.maximumWork() - used)
                throw new Stop(Reason.WORK_EXHAUSTED, "Single total expansion allowance exhausted");
            used += n;
        }
        private void require(boolean complete, Reason reason, String detail) {
            if (!complete) throw new Stop(used == limits.maximumWork() ? Reason.WORK_EXHAUSTED : reason, detail);
        }
        private Outcome run(List<NodeKey> seeds) {
            try {
                List<NodeKey> pending = seeds;
                for (rounds = 1; rounds <= limits.maximumRounds(); rounds++) {
                    var d = limits.discovery();
                    var discovered = CausalFixedBedCatchments.discover(geology, forcing, plan, spacing, pending,
                            new CausalFixedBedCatchments.Limits(d.maximumSelectedNodes(), d.maximumSamples(), allowance(d.maximumWork())));
                    charge(discovered.workConsumed());
                    require(discovered.complete(), Reason.DISCOVERY_UNKNOWN, discovered.reason() + ": " + discovered.detail());
                    for (var c : discovered.components()) {
                        charge(1); var old = components.get(c.sink());
                        if (old != null) {
                            require(old.fingerprint().equals(c.fingerprint()), Reason.SUPPORT_UNKNOWN, "Conflicting rediscovered physical owner");
                            continue;
                        }
                        require(components.size() < limits.support().maximumComponents()
                                        && (long) cells.size() + c.nodes().size() <= limits.support().maximumCells(),
                                Reason.STRUCTURE_LIMIT, "Whole adjacent component exceeds joint admission");
                        for (var n : c.nodes()) {
                            charge(1); require(cells.add(n.key()), Reason.SUPPORT_UNKNOWN, "Distinct components repeat an original cell");
                        }
                        var g = leafGeometry(c);
                        var h = limits.history();
                        var execution = CausalFixedBedRunoffHistory.execute(geology, forcing, plan, spacing, c, g,
                                new CausalFixedBedRunoffHistory.Limits(h.maximumNodes(), h.maximumEdges(), allowance(h.maximumWork())));
                        charge(execution.workConsumed());
                        require(execution.history().isPresent(), Reason.HISTORY_UNKNOWN, execution.reason() + ": " + execution.detail());
                        components.put(c.sink(), c); histories.put(c.sink(), execution.requireComplete());
                    }
                    var s = limits.support(); charge(components.size());
                    var assembled = CausalFixedBedSupport.assemble(geology, forcing, plan, spacing, new ArrayList<>(components.values()),
                            new CausalFixedBedSupport.Limits(s.maximumComponents(), s.maximumCells(), allowance(s.maximumWork())));
                    charge(assembled.workConsumed());
                    require(assembled.support().isPresent(), Reason.SUPPORT_UNKNOWN, assembled.reason() + ": " + assembled.detail());
                    var support = assembled.requireComplete();
                    var g = CausalFixedBedGeometry.fromSupport(geology, plan, spacing, support, geometryLimits());
                    charge(g.workConsumed()); require(g.geometry().isPresent(), Reason.GEOMETRY_UNKNOWN, g.reason() + ": " + g.detail());
                    var geometry = g.requireComplete(); charge(histories.size());
                    var merged = CausalFixedBedSupport.mergeHistories(support, geometry, new ArrayList<>(histories.values()), allowance(s.maximumWork()));
                    charge(merged.workConsumed()); require(merged.inventory().isPresent(), Reason.SUPPORT_UNKNOWN, merged.reason() + ": " + merged.detail());
                    var w = limits.water();
                    var water = SparseFinalHydrology.solveFixedBedInventory(merged.requireComplete(), new SparseFinalHydrology.Limits(
                            w.maximumNodes(), w.maximumTriangles(), allowance(w.maximumWork()), w.maximumHeadIterations(),
                            w.relativeVolumeTolerance(), w.maximumHeadMetres()));
                    charge(water.workConsumed()); gaps = water.boundaryGaps();
                    if (water.status() == SparseFinalHydrology.Status.COMPLETE) {
                        PlanningCancellation.checkpoint();
                        return new Outcome(Optional.of(new Solution(support, merged.requireComplete(), water)), Reason.NONE,
                                "Finite declared inventory contained on actual support; exterior inputs and world publication NOT proved",
                                rounds, histories.size(), cells.size(), used, List.of());
                    }
                    require(water.reason() == SparseFinalHydrology.UnknownReason.BOUNDARY_UNKNOWN && !gaps.isEmpty(),
                            Reason.WATER_UNKNOWN, water.reason() + ": " + water.detail());
                    if (rounds == limits.maximumRounds()) throw new Stop(Reason.ROUND_LIMIT, "Reached real edges require another support round");
                    var outside = new TreeMap<Edge, NodeKey>();
                    for (var edge : geometry.exteriorEdges()) {
                        charge(1); require(outside.putIfAbsent(new Edge(edge.a().id(), edge.b().id()), edge.outside()) == null,
                                Reason.INVALID_GAP, "Duplicate real exterior edge");
                    }
                    var next = new TreeSet<NodeKey>();
                    for (var gap : gaps) {
                        charge(1); var key = outside.get(new Edge(gap.a(), gap.b()));
                        require(key != null && !cells.contains(key), Reason.INVALID_GAP, "Reached edge has no actual absent owner");
                        next.add(key);
                    }
                    require(!next.isEmpty() && next.size() <= 4096, Reason.STRUCTURE_LIMIT, "Missing-owner seed admission exceeded");
                    charge(next.size()); pending = List.copyOf(next);
                }
                throw new AssertionError("Unreachable support round exit");
            } catch (Stop stop) {
                return new Outcome(Optional.empty(), stop.reason, stop.getMessage(), rounds, histories.size(), cells.size(), used, gaps);
            }
        }
        private CausalFixedBedGeometry.Limits geometryLimits() {
            var g = limits.geometry();
            return new CausalFixedBedGeometry.Limits(g.maximumCells(), g.maximumVertices(), g.maximumTriangles(),
                    g.maximumSourceNodes(), allowance(g.maximumWork()));
        }
        private CausalFixedBedGeometry.Geometry leafGeometry(CausalFixedBedCatchments.Component c) {
            var g = CausalFixedBedGeometry.fromComponent(geology, plan, spacing, c, geometryLimits());
            charge(g.workConsumed()); require(g.geometry().isPresent(), Reason.GEOMETRY_UNKNOWN, g.reason() + ": " + g.detail());
            return g.requireComplete();
        }
    }
}
