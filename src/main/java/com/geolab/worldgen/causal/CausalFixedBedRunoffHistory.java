package com.geolab.worldgen.causal;

import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKey;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKind;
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

/** Actual finite runoff execution on a naturally closed STATIC routed graph.
 * Its geometric cut remains an unwitnessed hydraulic exterior. This producer
 * creates neither a water receipt nor an executed triangulation reconstruction.
 * Completed output retains only detached inventory, ledgers and bed geometry. */
public final class CausalFixedBedRunoffHistory {
    public static final String MODEL = "causal-fixed-bed-executed-runoff-inventory-v1";
    public static final String EXECUTOR = "full-dual-route-history-to-original-vertices-v1";
    private CausalFixedBedRunoffHistory() { }

    public record Limits(int maximumNodes, int maximumEdges, long maximumWork) {
        public Limits {
            if (maximumNodes < 1 || maximumNodes > 1_000_000 || maximumEdges < 1 || maximumEdges > 4_000_000
                    || maximumWork < 1) throw new IllegalArgumentException("Invalid fixed-bed history admission");
        }
    }
    public enum Reason { NONE, FOREIGN_INPUT, STRUCTURE_LIMIT, WORK_EXHAUSTED, HISTORY_UNKNOWN, INVALID_HISTORY }
    /** Only actual executed leaf inventories or their checked disjoint union. */
    public sealed interface Inventory permits History, CausalFixedBedSupport.MergedInventory {
        String fingerprint();
        CausalFixedBedGeometry.Geometry geometry();
        Map<String, Double> retainedByGeometryVertex();
        SparseLandscapeEvolution.WaterBalance ledger();
    }
    public static final class History implements Inventory {
        private final String fingerprint, executionFingerprint, meshFingerprint, planFingerprint;
        private final String componentFingerprint, physicalSourceFingerprint;
        private final CausalFixedBedGeometry.Geometry geometry;
        private final Map<String, Double> retainedByGeometryVertex;
        private final SparseLandscapeEvolution.WaterBalance ledger;
        private final long work;
        private History(CausalFixedBedGeometry.Geometry geometry, Map<String, Double> retained,
                        SparseLandscapeEvolution.Result execution, CausalFixedBedCatchments.Component component, long work) {
            this.geometry = geometry; retainedByGeometryVertex = Collections.unmodifiableMap(new TreeMap<>(retained));
            ledger = execution.waterBalance(); executionFingerprint = execution.fingerprint();
            meshFingerprint = execution.meshFingerprint(); planFingerprint = execution.planFingerprint(); this.work = work;
            componentFingerprint = component.fingerprint(); physicalSourceFingerprint = component.sourceFingerprint();
            fingerprint = GeologicalHistory.digest(MODEL, EXECUTOR, geometry.fingerprint(), executionFingerprint,
                    meshFingerprint, planFingerprint, retainedByGeometryVertex.toString(), ledger.toString());
        }
        public String fingerprint() { return fingerprint; }
        public String executionFingerprint() { return executionFingerprint; }
        public String meshFingerprint() { return meshFingerprint; }
        public String planFingerprint() { return planFingerprint; }
        public String componentFingerprint() { return componentFingerprint; }
        public String physicalSourceFingerprint() { return physicalSourceFingerprint; }
        public CausalFixedBedGeometry.Geometry geometry() { return geometry; }
        public Map<String, Double> retainedByGeometryVertex() { return retainedByGeometryVertex; }
        public SparseLandscapeEvolution.WaterBalance ledger() { return ledger; }
        public long workConsumed() { return work; }
        public boolean hydraulicExteriorClosed() { return false; }
        public boolean publicationAuthorized() { return false; }
    }
    public record Outcome(Optional<History> history, Reason reason, String detail, long workConsumed) {
        public Outcome { history = Objects.requireNonNull(history); }
        public History requireComplete() {
            return history.orElseThrow(() -> new IllegalStateException("UNKNOWN fixed-bed runoff: " + reason + ": " + detail));
        }
    }

    public static Outcome execute(CausalDryProgram geology, CausalRockEvolutionCompiler.Forcing forcing,
                                  SparseLandscapeEvolution.Plan plan, int spacing,
                                  CausalFixedBedCatchments.Component component,
                                  CausalFixedBedGeometry.Geometry geometry, Limits limits) {
        Objects.requireNonNull(geology); Objects.requireNonNull(forcing); Objects.requireNonNull(plan);
        Objects.requireNonNull(component); Objects.requireNonNull(geometry); Objects.requireNonNull(limits);
        PlanningCancellation.checkpoint();
        if (!component.bindsForcing(geology, plan, spacing, forcing) || spacing != geometry.spacingMetres()
                || !geometry.geologyFingerprint().equals(geology.fingerprint())
                || !geometry.componentTopologyFingerprint().equals(Optional.of(component.topologyFingerprint())))
            return new Outcome(Optional.empty(), Reason.FOREIGN_INPUT, "Geology/forcing/history/full-dual geometry binding differs", 0);
        var w = new Work(limits.maximumWork());
        try {
            long count = component.nodes().size();
            if (count > limits.maximumNodes() || count > plan.limits().maximumNodes())
                throw new Halt(Reason.STRUCTURE_LIMIT, "Full routed component exceeds node admission");
            w.require(count + component.cut().size() + plan.epochs().size());
            var byKey = new TreeMap<NodeKey, SparseLandscapeEvolution.Node>();
            for (var n : component.nodes()) {
                w.add(1);
                byKey.put(n.key(), new SparseLandscapeEvolution.Node(n.key().id(), n.key().xMetres(spacing), n.key().zMetres(spacing),
                        n.areaSquareMetres(), n.surfaceYMetres(), 0, forcing.sedimentPorosity(),
                        forcing.rainfallMetresPerYear(), forcing.runoffFraction(), forcing.parameters()));
            }
            var edges = new ArrayList<SparseLandscapeEvolution.Edge>();
            for (NodeKey key : byKey.keySet()) for (NodeKey other : adjacent(key)) {
                w.add(1);
                if (byKey.containsKey(other) && key.compareTo(other) < 0) {
                    if (edges.size() == limits.maximumEdges() || edges.size() == plan.limits().maximumEdges())
                        throw new Halt(Reason.STRUCTURE_LIMIT, "Full routed component exceeds edge admission");
                    double d = spacing / Math.sqrt(2);
                    edges.add(new SparseLandscapeEvolution.Edge(key.id() + "|" + other.id(), key.id(), other.id(), d, d));
                }
            }
            var ports = new ArrayList<SparseLandscapeEvolution.BoundaryPort>(); var boundary = new TreeSet<String>();
            for (var cut : component.cut()) {
                w.add(1); boundary.add(cut.inside().id());
                ports.add(SparseLandscapeEvolution.BoundaryPort.noFlux(cut.inside().id() + "|" + cut.outside().id(),
                        component.fingerprint(), byKey.get(cut.inside()).endpoint(), new SparseLandscapeEvolution.Endpoint(
                                cut.outside().id(), cut.outside().xMetres(spacing), cut.outside().zMetres(spacing))));
            }
            // These faces close only the zero-geomorphic discrete routing
            // history proven by the component. They are NOT final-water walls.
            var context = new SparseLandscapeEvolution.Context(MODEL, geology.fingerprint(), plan.fingerprint(),
                    component.fingerprint(), TallWorldSpec.scientificBareRock());
            w.add(count + edges.size() + ports.size());
            var mesh = new SparseLandscapeEvolution.Mesh(context, List.copyOf(byKey.values()), edges, boundary, ports,
                    "Complete barycentric dual cells on global square-centre lattice", true,
                    "All-neighbour routed closure; inactive/zero geomorphic rates; no head feedback; NOT hydraulic containment");
            // Reserve the declared executor bound before starting its private
            // allocation/work; do not silently change the scientific plan.
            w.require(plan.limits().maximumWork());
            var execution = SparseLandscapeEvolution.evolve(mesh, plan);
            w.add(execution.workConsumed());
            if (execution.status() != SparseLandscapeEvolution.Status.COMPLETE)
                throw new Halt(Reason.HISTORY_UNKNOWN, execution.unknownReason() + ": " + execution.detail());
            var retained = new TreeMap<String, Double>(); double sum = 0;
            for (var n : component.nodes()) {
                w.add(1); var v = execution.node(n.key().id());
                if (Double.doubleToLongBits(v.bedrockYMetres()) != Double.doubleToLongBits(n.surfaceYMetres())
                        || v.sedimentBulkThicknessMetres() != 0 || v.mobileSolidCubicMetres() != 0
                        || !Double.isFinite(v.retainedRunoffCubicMetres()) || v.retainedRunoffCubicMetres() < 0)
                    throw new Halt(Reason.INVALID_HISTORY, "Executed bed/stock violates invariant bare-bed history");
                long shift = n.key().kind() == NodeKind.CENTRE ? 6 : 0;
                var key = new CausalFixedBedGeometry.VertexKey(Math.addExact(Math.multiplyExact(n.key().x(), 12), shift),
                        Math.addExact(Math.multiplyExact(n.key().z(), 12), shift));
                var vertex = geometry.vertices().get(key);
                if (vertex == null || !vertex.basis().equals(List.of(n.key()))
                        || Double.doubleToLongBits(vertex.bedYMetres()) != Double.doubleToLongBits(v.surfaceYMetres()))
                    throw new Halt(Reason.INVALID_HISTORY, "Original retained-stock vertex absent from exact PL subdivision");
                if (v.retainedRunoffCubicMetres() > 0) retained.put(key.id(), v.retainedRunoffCubicMetres());
                sum += v.retainedRunoffCubicMetres();
            }
            var ledger = execution.waterBalance();
            if (!Double.isFinite(sum) || Math.abs(sum - ledger.retainedRunoffCubicMetres()) > 1e-10 * Math.max(1, sum)
                    || ledger.boundaryInflowCubicMetres() != 0 || ledger.outletExportCubicMetres() != 0)
                throw new Halt(Reason.INVALID_HISTORY, "Detached inventory differs from actual finite executed ledger");
            w.add(retained.size() + 1L);
            var result = new History(geometry, retained, execution, component, w.used);
            PlanningCancellation.checkpoint();
            return new Outcome(Optional.of(result), Reason.NONE, "Executed finite runoff only; exterior hydraulic inflow/spill remains unproven", w.used);
        } catch (Halt h) {
            return new Outcome(Optional.empty(), h.reason, h.getMessage(), w.used);
        } catch (IllegalArgumentException | IllegalStateException | ArithmeticException invalid) {
            return new Outcome(Optional.empty(), Reason.INVALID_HISTORY, invalid.getMessage(), w.used);
        }
    }
    private static List<NodeKey> adjacent(NodeKey k) {
        long x = k.x(), z = k.z();
        if (k.kind() == NodeKind.CORNER) return List.of(new NodeKey(x - 1, z - 1, NodeKind.CENTRE),
                new NodeKey(x, z - 1, NodeKind.CENTRE), new NodeKey(x, z, NodeKind.CENTRE), new NodeKey(x - 1, z, NodeKind.CENTRE));
        return List.of(new NodeKey(x, z, NodeKind.CORNER), new NodeKey(x + 1, z, NodeKind.CORNER),
                new NodeKey(x + 1, z + 1, NodeKind.CORNER), new NodeKey(x, z + 1, NodeKind.CORNER));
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
            if (n < 0 || n > maximum - used) throw new Halt(Reason.WORK_EXHAUSTED, "Fixed mesh/execution/detachment allowance exhausted");
        }
        private void add(long n) { require(n); used += n; }
    }
}
