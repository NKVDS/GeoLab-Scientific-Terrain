package com.geolab.worldgen.causal;

import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKey;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;

/** Checked union of actual fixed-bed routed components, followed by disjoint
 * executed-inventory composition. No fictitious joint evolution/mesh is made.
 * This enables joint final-water topology, NOT exterior hydraulic source closure. */
public final class CausalFixedBedSupport {
    public static final String MODEL = "causal-fixed-bed-disjoint-support-union-v1";
    public static final String EXECUTOR = "canonical-route-support-and-executed-inventory-union-v1";
    private CausalFixedBedSupport() { }
    public record Limits(int maximumComponents, int maximumCells, long maximumWork) {
        public Limits {
            if (maximumComponents < 1 || maximumComponents > 4096 || maximumCells < 1 || maximumCells > 1_000_000
                    || maximumWork < 1) throw new IllegalArgumentException("Invalid joint support admission");
        }
    }
    public enum Reason { NONE, FOREIGN_INPUT, STRUCTURE_LIMIT, WORK_EXHAUSTED, OVERLAPPING_OWNERS, INVALID_UNION }
    public record Outcome(Optional<Support> support, Reason reason, String detail, long workConsumed) {
        public Outcome { support = Objects.requireNonNull(support); }
        public Support requireComplete() { return support.orElseThrow(() -> new IllegalStateException("UNKNOWN joint support: " + reason + ": " + detail)); }
    }
    public static final class Support {
        private final String geometrySource, physicalSource, topology, fingerprint;
        private final List<CausalFixedBedCatchments.Component> components;
        private final List<NodeKey> cells;
        private final List<CausalFixedBedCatchments.CutFace> cut;
        private final double area;
        private Support(String geometrySource, List<CausalFixedBedCatchments.Component> components,
                        List<NodeKey> cells, List<CausalFixedBedCatchments.CutFace> cut, double area) {
            this.geometrySource = geometrySource; this.components = List.copyOf(components); this.cells = List.copyOf(cells);
            this.cut = List.copyOf(cut); this.area = area; physicalSource = components.getFirst().sourceFingerprint();
            topology = GeologicalHistory.digest(MODEL, EXECUTOR, geometrySource,
                    components.stream().map(CausalFixedBedCatchments.Component::topologyFingerprint).toList().toString(), cells.toString(), cut.toString());
            fingerprint = GeologicalHistory.digest(MODEL, EXECUTOR, topology, physicalSource,
                    components.stream().map(CausalFixedBedCatchments.Component::fingerprint).toList().toString());
        }
        public String fingerprint() { return fingerprint; }
        public String topologyFingerprint() { return topology; }
        public List<CausalFixedBedCatchments.Component> components() { return components; }
        public List<NodeKey> cells() { return cells; }
        public List<CausalFixedBedCatchments.CutFace> cut() { return cut; }
        public double areaSquareMetres() { return area; }
        public boolean publicationAuthorized() { return false; }
        boolean bindsGeometry(CausalDryProgram geology, SparseLandscapeEvolution.Plan history, int spacing) {
            return geometrySource.equals(GeologicalHistory.digest(MODEL, EXECUTOR, geology.fingerprint(), history.fingerprint(), Integer.toString(spacing)));
        }
    }

    /** Repeated identical discoveries are coalesced, never credited twice.
     * Distinct physical owners may not claim overlapping original cells. */
    public static Outcome assemble(CausalDryProgram geology, CausalRockEvolutionCompiler.Forcing forcing,
                                   SparseLandscapeEvolution.Plan history, int spacing,
                                   List<CausalFixedBedCatchments.Component> input, Limits limits) {
        Objects.requireNonNull(geology); Objects.requireNonNull(forcing); Objects.requireNonNull(history);
        Objects.requireNonNull(input); Objects.requireNonNull(limits); PlanningCancellation.checkpoint();
        if (input.isEmpty() || input.size() > limits.maximumComponents())
            return new Outcome(Optional.empty(), Reason.STRUCTURE_LIMIT, "Joint component count admission before input iteration", 0);
        var w = new Work(limits.maximumWork());
        try {
            var components = new TreeMap<NodeKey, CausalFixedBedCatchments.Component>();
            for (var c : input) {
                w.add(1);
                if (c == null || !c.bindsForcing(geology, history, spacing, forcing))
                    throw new Halt(Reason.FOREIGN_INPUT, "Joint components must bind the identical actual geology/forcing/history/lattice");
                var prior = components.putIfAbsent(c.sink(), c);
                if (prior != null && !prior.fingerprint().equals(c.fingerprint()))
                    throw new Halt(Reason.OVERLAPPING_OWNERS, "Conflicting physical components at the same sink");
            }
            long count = 0;
            for (var c : components.values()) { w.add(1); count = Math.addExact(count, c.nodes().size()); }
            if (count > limits.maximumCells()) throw new Halt(Reason.STRUCTURE_LIMIT, "Complete joint cell count exceeds admission");
            w.require(count);
            var nodes = new TreeMap<NodeKey, CausalFixedBedCatchments.Node>();
            var cuts = new TreeMap<DirectedCut, CausalFixedBedCatchments.CutFace>(); double area = 0;
            for (var c : components.values()) {
                for (var n : c.nodes()) {
                    w.add(1);
                    if (nodes.putIfAbsent(n.key(), n) != null) throw new Halt(Reason.OVERLAPPING_OWNERS, "Distinct routed components repeat a control area");
                    area += n.areaSquareMetres();
                }
                for (var cut : c.cut()) {
                    w.add(1);
                    if (cuts.putIfAbsent(new DirectedCut(cut.inside(), cut.outside()), cut) != null)
                        throw new Halt(Reason.INVALID_UNION, "Repeated directed source cut");
                }
            }
            if (!Double.isFinite(area)) throw new Halt(Reason.INVALID_UNION, "Nonfinite joint source area");
            var exterior = new ArrayList<CausalFixedBedCatchments.CutFace>();
            for (var entry : cuts.entrySet()) {
                w.add(1); var face = entry.getValue();
                if (nodes.containsKey(face.outside())) {
                    var reverse = cuts.get(new DirectedCut(face.outside(), face.inside()));
                    if (reverse == null || !face.outsideReceiver().equals(nodes.get(face.outside()).receiver())
                            || nodes.get(face.inside()).receiver().filter(face.outside()::equals).isPresent()
                            || nodes.get(face.outside()).receiver().filter(face.inside()::equals).isPresent())
                        throw new Halt(Reason.INVALID_UNION, "Internal routed cuts do not agree on actual routes");
                } else exterior.add(face);
            }
            w.add(nodes.size() + exterior.size() + components.size());
            String source = GeologicalHistory.digest(MODEL, EXECUTOR, geology.fingerprint(), history.fingerprint(), Integer.toString(spacing));
            var support = new Support(source, List.copyOf(components.values()), List.copyOf(nodes.keySet()), exterior, area);
            PlanningCancellation.checkpoint();
            return new Outcome(Optional.of(support), Reason.NONE, "Canonical disjoint original control areas; hydraulic exterior NOT closed", w.used);
        } catch (Halt h) { return new Outcome(Optional.empty(), h.reason, h.getMessage(), w.used); }
        catch (IllegalArgumentException | ArithmeticException invalid) { return new Outcome(Optional.empty(), Reason.INVALID_UNION, invalid.getMessage(), w.used); }
    }

    /** A real union ledger, not a fabricated single execution/mesh fingerprint. */
    public static final class MergedInventory implements CausalFixedBedRunoffHistory.Inventory {
        private final CausalFixedBedGeometry.Geometry geometry;
        private final List<String> sourceHistoryFingerprints, sourceExecutionFingerprints;
        private final Map<String, Double> retained;
        private final SparseLandscapeEvolution.WaterBalance ledger;
        private final String fingerprint;
        private final long work;
        private MergedInventory(CausalFixedBedGeometry.Geometry geometry, List<String> histories, List<String> executions,
                                Map<String, Double> retained, SparseLandscapeEvolution.WaterBalance ledger, long work) {
            this.geometry = geometry; sourceHistoryFingerprints = List.copyOf(histories); sourceExecutionFingerprints = List.copyOf(executions);
            this.retained = Collections.unmodifiableMap(new TreeMap<>(retained)); this.ledger = ledger; this.work = work;
            fingerprint = GeologicalHistory.digest(MODEL, EXECUTOR, "actual-disjoint-executions/no-synthetic-joint-mesh",
                    geometry.fingerprint(), sourceHistoryFingerprints.toString(), sourceExecutionFingerprints.toString(), this.retained.toString(), ledger.toString());
        }
        public CausalFixedBedGeometry.Geometry geometry() { return geometry; }
        public String fingerprint() { return fingerprint; }
        public Map<String, Double> retainedByGeometryVertex() { return retained; }
        public SparseLandscapeEvolution.WaterBalance ledger() { return ledger; }
        public List<String> sourceHistoryFingerprints() { return sourceHistoryFingerprints; }
        public List<String> sourceExecutionFingerprints() { return sourceExecutionFingerprints; }
        public long workConsumed() { return work; }
        public boolean publicationAuthorized() { return false; }
        public boolean hydraulicExteriorClosed() { return false; }
    }
    public record InventoryOutcome(Optional<MergedInventory> inventory, Reason reason, String detail, long workConsumed) {
        public InventoryOutcome { inventory = Objects.requireNonNull(inventory); }
        public MergedInventory requireComplete() { return inventory.orElseThrow(() -> new IllegalStateException("UNKNOWN joint inventory: " + reason + ": " + detail)); }
    }

    public static InventoryOutcome mergeHistories(Support support, CausalFixedBedGeometry.Geometry geometry,
                                                   List<CausalFixedBedRunoffHistory.History> histories, long maximumWork) {
        Objects.requireNonNull(support); Objects.requireNonNull(geometry); Objects.requireNonNull(histories);
        if (maximumWork < 1) throw new IllegalArgumentException("Invalid inventory composition allowance");
        var w = new Work(maximumWork);
        try {
            w.add(1);
            if (!geometry.componentTopologyFingerprint().equals(Optional.of(support.topologyFingerprint()))
                    || !geometry.cells().equals(support.cells()) || histories.size() != support.components().size())
                throw new Halt(Reason.FOREIGN_INPUT, "Joint geometry/exact history-set binding differs");
            w.require(histories.size());
            var byComponent = new TreeMap<String, CausalFixedBedRunoffHistory.History>();
            for (var h : histories) {
                w.add(1);
                if (h == null || !h.physicalSourceFingerprint().equals(support.physicalSource)
                        || byComponent.putIfAbsent(h.componentFingerprint(), h) != null)
                    throw new Halt(Reason.FOREIGN_INPUT, "Duplicate or foreign source history would replay rainfall");
            }
            var accounts = new TreeSet<String>(); var retained = new TreeMap<String, Double>();
            var historyIds = new ArrayList<String>(); var executionIds = new ArrayList<String>();
            double rain = 0, nonRunoff = 0, runoff = 0, boundaryInflow = 0, out = 0, stored = 0, residual = 0;
            for (var c : support.components()) {
                w.add(1); var h = byComponent.get(c.fingerprint());
                if (h == null || !h.geometry().componentTopologyFingerprint().equals(Optional.of(c.topologyFingerprint()))
                        || !accounts.add(h.executionFingerprint())) throw new Halt(Reason.FOREIGN_INPUT, "Missing exact executed component or repeated execution account");
                historyIds.add(h.fingerprint()); executionIds.add(h.executionFingerprint());
                for (var entry : h.retainedByGeometryVertex().entrySet()) {
                    w.add(1);
                    if (retained.putIfAbsent(entry.getKey(), entry.getValue()) != null)
                        throw new Halt(Reason.OVERLAPPING_OWNERS, "Two histories claim the same retained-stock vertex");
                }
                var l = h.ledger(); rain += l.rainfallCubicMetres(); nonRunoff += l.nonRunoffCubicMetres(); runoff += l.runoffCubicMetres();
                boundaryInflow += l.boundaryInflowCubicMetres(); out += l.outletExportCubicMetres(); stored += l.retainedRunoffCubicMetres(); residual += l.residualCubicMetres();
            }
            double actual = 0; for (double v : retained.values()) { w.add(1); actual += v; }
            if (!Double.isFinite(rain + nonRunoff + runoff + boundaryInflow + out + stored + residual + actual)
                    || boundaryInflow != 0 || out != 0 || Math.abs(actual - stored) > 1e-10 * Math.max(1, stored))
                throw new Halt(Reason.INVALID_UNION, "Actual disjoint inventories/ledgers fail finite joint conservation");
            w.add(retained.size() + historyIds.size() + 1L);
            var result = new MergedInventory(geometry, historyIds, executionIds, retained,
                    new SparseLandscapeEvolution.WaterBalance(rain, nonRunoff, runoff, boundaryInflow, out, stored, residual), w.used);
            PlanningCancellation.checkpoint();
            return new InventoryOutcome(Optional.of(result), Reason.NONE, "Actual disjoint finite histories; joint water solve still required", w.used);
        } catch (Halt h) { return new InventoryOutcome(Optional.empty(), h.reason, h.getMessage(), w.used); }
        catch (IllegalArgumentException | ArithmeticException invalid) { return new InventoryOutcome(Optional.empty(), Reason.INVALID_UNION, invalid.getMessage(), w.used); }
    }
    private record DirectedCut(NodeKey inside, NodeKey outside) implements Comparable<DirectedCut> {
        public int compareTo(DirectedCut c) { int n = inside.compareTo(c.inside); return n == 0 ? outside.compareTo(c.outside) : n; }
    }
    private static final class Halt extends RuntimeException {
        private final Reason reason;
        private Halt(Reason reason, String detail) { super(detail); this.reason = reason; }
    }
    private static final class Work {
        private final long maximum; private long used;
        private Work(long maximum) { this.maximum = maximum; }
        private void require(long n) {
            PlanningCancellation.checkpoint();
            if (n < 0 || n > maximum - used) throw new Halt(Reason.WORK_EXHAUSTED, "Joint-support/inventory allowance exhausted");
        }
        private void add(long n) { require(n); used += n; }
    }
}
