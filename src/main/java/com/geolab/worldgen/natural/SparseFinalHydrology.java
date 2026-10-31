package com.geolab.worldgen.natural;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** Finite, quasi-static standing water on the executed piecewise-linear bed.
 * Lower-star connectivity includes every triangle edge, not only the solver's
 * positive-conductance graph. Heights are inverted from clipped-triangle
 * volumes; control-volume runoff is an inventory, never a hydraulic head.
 * Ambiguous partial allocation across simultaneous saddles is UNKNOWN.
 * A COMPLETE result is not a stream-discharge, fluid-tick, native-block,
 * evaporation/infiltration, landform or publication authorization. */
public final class SparseFinalHydrology {
    public static final String VERSION = "sparse-final-finite-water-v1";
    private SparseFinalHydrology() {}

    public record Limits(int maximumNodes, int maximumTriangles, long maximumWork,
                         int maximumHeadIterations, double relativeVolumeTolerance,
                         double maximumHeadMetres) {
        public Limits {
            finite(relativeVolumeTolerance, maximumHeadMetres);
            if (maximumNodes < 1 || maximumTriangles < 1 || maximumWork < 1
                    || maximumHeadIterations < 1 || maximumHeadIterations > 256
                    || relativeVolumeTolerance <= 0 || relativeVolumeTolerance > 1e-6
                    || maximumHeadMetres < -1500 || maximumHeadMetres > 6143)
                throw new IllegalArgumentException("Invalid fixed final-water budget/envelope");
        }
        public static Limits conservative() { return new Limits(100_000, 200_000, 8_000_000, 96, 1e-10, 6143); }
    }

    /** An additional finite process receipt, NOT a second copy of the executed
     * rainfall, imported water, retained water or previously used stock.
     * One source account may appear only once in this solve. */
    public record WaterReceipt(String id, String sourceAccountId, String parentFingerprint,
                               String finalGeometryFingerprint, String sourceExecutionFingerprint,
                               String receivingNodeId, double finiteSourceCubicMetres,
                               double deliveredCubicMetres, String evidence) {
        public WaterReceipt {
            text(id); text(sourceAccountId); text(parentFingerprint); text(finalGeometryFingerprint);
            text(sourceExecutionFingerprint); text(receivingNodeId); text(evidence);
            finite(finiteSourceCubicMetres, deliveredCubicMetres);
            if (finiteSourceCubicMetres < 0 || deliveredCubicMetres < 0 || deliveredCubicMetres > finiteSourceCubicMetres)
                throw new IllegalArgumentException("Receipt exceeds its finite physical source");
        }
    }

    public enum BoundaryKind { CONTAINED_THROUGH_HEAD, SUPPORTED_OUTLET }
    /** Explicit evidence for one entire exterior triangle edge. Containment is
     * finite and final-geometry-bound. An outlet must name an actual exporting
     * mesh port with a supported downstream datum. A historical NO_FLUX face
     * alone is deliberately not a final hydraulic wall. */
    public record BoundarySupport(String a, String b, String parentFingerprint,
                                  String finalGeometryFingerprint, BoundaryKind kind,
                                  double containedThroughHeadMetres, String portId, String evidence) {
        public BoundarySupport {
            text(a); text(b); text(parentFingerprint); text(finalGeometryFingerprint); text(evidence);
            Objects.requireNonNull(kind); finite(containedThroughHeadMetres);
            if (a.equals(b)) throw new IllegalArgumentException("Repeated boundary vertex");
            if (a.compareTo(b) > 0) { String swap = a; a = b; b = swap; }
            if (kind == BoundaryKind.SUPPORTED_OUTLET) text(portId);
            else if (portId != null && !portId.isEmpty()) throw new IllegalArgumentException("Containment is not a port");
            portId = portId == null ? "" : portId;
        }
    }

    public enum Status { COMPLETE, UNKNOWN }
    public enum UnknownReason {
        NONE, INCOMPLETE_PARENT, FOREIGN_EVIDENCE, REPLAYED_STOCK, BOUNDARY_UNKNOWN,
        ROUTING_AMBIGUOUS, WORK_EXHAUSTED, HEAD_UNRESOLVED, NONFINITE_OR_UNBALANCED
    }
    public record Focus(String nodeId, double xMetres, double zMetres, double bedYMetres) {}
    public record Point(double xMetres, double zMetres, double bedYMetres) {
        public Point { finite(xMetres, zMetres, bedYMetres); }
    }
    public record WetTriangle(String triangleId, String lakeId, double surfaceYMetres,
                              List<Point> shorelinePolygon, double waterCubicMetres) {
        public WetTriangle { shorelinePolygon = List.copyOf(shorelinePolygon); }
    }
    public record Lake(String id, Focus focus, double surfaceYMetres, double waterCubicMetres,
                       double nextSpillYMetres, List<String> triangleIds, String parentFingerprint) {
        public Lake { triangleIds = List.copyOf(triangleIds); }
    }
    public record Export(String portId, double cubicMetres, double downstreamDatumYMetres,
                         String supportEvidence, String parentFingerprint) {}
    /** Actual exterior edge reached by finite stock. A gap is a request for
     * missing support, never an outlet, wall or partially approved lake. */
    public record BoundaryGap(String a, String b, double activationHeadMetres, String evidence) {
        public BoundaryGap {
            text(a); text(b); text(evidence); finite(activationHeadMetres);
            if (a.equals(b)) throw new IllegalArgumentException("Repeated gap vertex");
            if (a.compareTo(b) > 0) { String swap = a; a = b; b = swap; }
        }
    }
    public record Ledger(double retainedFiniteVolumeInputCubicMetres, double newReceiptInputCubicMetres,
                         double continuousTriangleStorageCubicMetres, double finalExportCubicMetres,
                         double residualCubicMetres) {}
    public record WaterColumn(double xMetres, double zMetres, double bedYMetres,
                              Optional<String> lakeId, Optional<Double> surfaceYMetres) {
        public double depthMetres() { return surfaceYMetres.map(h -> Math.max(0, h - bedYMetres)).orElse(0.0); }
    }
    /** Local observation, not a new source account. Full-cube containment uses
     * a conservative ORIGINAL triangle maximum, not a mean bed or centre ray. */
    public record WaterFootprint(int x, int z, String resultFingerprint, String finalGeometryFingerprint,
                                 Map<String, Double> waterByLakeCubicMetres, Optional<String> uniformLakeId,
                                 double maximumSurfaceBoundMetres, Optional<Double> uniformHeadMetres) {
        public WaterFootprint { waterByLakeCubicMetres = Collections.unmodifiableMap(new TreeMap<>(waterByLakeCubicMetres)); }
        public double waterCubicMetres() { double sum = 0; for (double v : waterByLakeCubicMetres.values()) sum += v; return sum; }
    }

    /** Observation-only views share this parent result and its one water ledger. */
    public static final class Observation {
        private final Result result;
        private final NaturalSparseParentPlan.Window window;
        private Observation(Result result, NaturalSparseParentPlan.Window window) {
            result.requireComplete(); this.result = result; this.window = Objects.requireNonNull(window);
        }
        public String parentFingerprint() { return result.parentFingerprint(); }
        public WaterColumn at(int x, int z) {
            var b = window.bounds();
            if ((long) x < b.minX() || (long) z < b.minZ()
                    || (long) x >= (long) b.minX() + b.width() || (long) z >= (long) b.minZ() + b.depth())
                throw new IllegalArgumentException("Coordinate outside hydrology observation");
            return result.sample(x, z);
        }
    }

    public static final class Result {
        private final Status status;
        private final UnknownReason reason;
        private final String detail, parentFingerprint, geometryFingerprint, fingerprint;
        private final long workConsumed;
        private final List<Lake> lakes;
        private final List<WetTriangle> triangles;
        private final List<Export> exports;
        private final List<BoundaryGap> boundaryGaps;
        private final Ledger ledger;
        private final SparseHistoryReconstruction.FrozenField field;
        private final Map<String, WetTriangle> wetByTriangle;
        private Result(Status status, UnknownReason reason, String detail, String parentFingerprint,
                       SparseHistoryReconstruction.FrozenField field, Work work, List<Lake> lakes,
                       List<WetTriangle> triangles, List<Export> exports, Ledger ledger, String inputs,
                       List<BoundaryGap> boundaryGaps) {
            this.status = status; this.reason = reason; this.detail = detail; this.parentFingerprint = parentFingerprint;
            this.field = field; geometryFingerprint = field == null ? "" : field.fingerprint();
            workConsumed = work.used; this.lakes = List.copyOf(lakes); this.triangles = List.copyOf(triangles);
            this.exports = List.copyOf(exports); this.ledger = ledger;
            this.boundaryGaps = List.copyOf(boundaryGaps);
            var wet = new TreeMap<String, WetTriangle>();
            for (var t : triangles) if (wet.putIfAbsent(t.triangleId(), t) != null)
                throw new IllegalStateException("Overlapping positive-volume lake polygons");
            wetByTriangle = Collections.unmodifiableMap(wet);
            fingerprint = NaturalDigests.digest(VERSION, parentFingerprint, geometryFingerprint, inputs,
                    status.name(), reason.name(), detail, this.lakes.toString(), this.triangles.toString(),
                    this.exports.toString(), String.valueOf(ledger), Long.toString(workConsumed), this.boundaryGaps.toString());
        }
        public Status status() { return status; }
        public UnknownReason reason() { return reason; }
        public String detail() { return detail; }
        public String parentFingerprint() { return parentFingerprint; }
        public String finalGeometryFingerprint() { return geometryFingerprint; }
        public String fingerprint() { return fingerprint; }
        public long workConsumed() { return workConsumed; }
        public List<BoundaryGap> boundaryGaps() { return boundaryGaps; }
        public List<Lake> lakes() { requireComplete(); return lakes; }
        public List<WetTriangle> wetTriangles() { requireComplete(); return triangles; }
        public List<Export> exports() { requireComplete(); return exports; }
        public Ledger ledger() { requireComplete(); return ledger; }
        public boolean publicationAuthorized() { return false; }
        public boolean streamDischargeJustified() { return false; }
        public boolean nativeBlockQuantizationPerformed() { return false; }
        public String modelLimits() {
            return "Exact PL sublevel topology and triangle storage; quasi-static surface equilibration only; "
                    + "no infiltration, evaporation, transient hydraulics, stream discharge or native block quantization; "
                    + "finite declared inventory only, not proof of absent exterior hydraulic inputs";
        }
        public void requireComplete() {
            if (status != Status.COMPLETE) throw new IllegalStateException("UNKNOWN final water: " + reason + ": " + detail);
        }
        public Observation observe(NaturalSparseParentPlan.Window window) { return new Observation(this, window); }
        public WaterColumn sample(double x, double z) {
            requireComplete(); var bed = field.sample(x, z); var wet = wetByTriangle.get(bed.triangleId());
            boolean submerged = wet != null && bed.surfaceYMetres() < wet.surfaceYMetres();
            return new WaterColumn(x, z, bed.surfaceYMetres(), submerged ? Optional.of(wet.lakeId()) : Optional.empty(),
                    submerged ? Optional.of(wet.surfaceYMetres()) : Optional.empty());
        }
        public WaterFootprint footprint(int x, int z, java.util.function.LongConsumer consumer) {
            requireComplete(); Objects.requireNonNull(consumer);
            var patches = field.surfaceFootprint(x, z, consumer);
            var volumes = new TreeMap<String, Double>(); String uniform = null; Double head = null;
            boolean allSameLake = true; double maximumBed = Double.NEGATIVE_INFINITY;
            for (var patch : patches) {
                PlanningCancellation.checkpoint(); consumer.accept(1L + patch.polygon().size());
                maximumBed = Math.max(maximumBed, patch.sourceTriangleMaximumSurfaceYMetres());
                var wet = wetByTriangle.get(patch.triangleId());
                if (wet == null) { allSameLake = false; continue; }
                if (uniform == null) { uniform = wet.lakeId(); head = wet.surfaceYMetres(); }
                else if (!uniform.equals(wet.lakeId()) || Double.compare(head, wet.surfaceYMetres()) != 0) allSameLake = false;
                var polygon = new ArrayList<Point>();
                for (var p : patch.polygon()) polygon.add(new Point(p.xMetres(), p.zMetres(), p.surfaceYMetres()));
                double volume = polygonVolume(clip(polygon, wet.surfaceYMetres()), wet.surfaceYMetres());
                if (volume > 0) volumes.merge(wet.lakeId(), volume, Double::sum);
            }
            consumer.accept(volumes.size() + 1L); finite(maximumBed);
            return new WaterFootprint(x, z, fingerprint, geometryFingerprint, volumes,
                    allSameLake ? Optional.ofNullable(uniform) : Optional.empty(), maximumBed,
                    allSameLake ? Optional.ofNullable(head) : Optional.empty());
        }
        List<SparseFinalPhaseColumnPlan.SourcePatch> phasePatches(int x, int z, java.util.function.LongConsumer work,
                                                                 java.util.function.IntConsumer admitCandidate) {
            requireComplete();
            var patches = field.surfaceFootprint(x, z, work, admitCandidate);
            var result = new ArrayList<SparseFinalPhaseColumnPlan.SourcePatch>(patches.size());
            for (var patch : patches) {
                PlanningCancellation.checkpoint(); work.accept(1);
                var wet = wetByTriangle.get(patch.triangleId());
                result.add(new SparseFinalPhaseColumnPlan.SourcePatch(patch,
                        wet == null ? Optional.empty() : Optional.of(new SparseFinalPhaseColumnPlan.LakeHead(wet.lakeId(), wet.surfaceYMetres()))));
            }
            work.accept(result.size()); return List.copyOf(result);
        }
        List<SparseCertifiedPhaseColumnPlan.SourceTriangle> originalPhaseTriangles(int x, int z,
                java.util.function.LongConsumer work, java.util.function.IntConsumer admitCandidate) {
            requireComplete();
            var originals=field.originalSurfaceTriangles(x,z,work,admitCandidate);
            var result=new ArrayList<SparseCertifiedPhaseColumnPlan.SourceTriangle>(originals.size());
            for(var triangle:originals) {
                PlanningCancellation.checkpoint(); work.accept(1);
                var wet=wetByTriangle.get(triangle.id());
                result.add(new SparseCertifiedPhaseColumnPlan.SourceTriangle(triangle,wet==null?Optional.empty()
                        :Optional.of(new SparseCertifiedPhaseColumnPlan.LakeHead(wet.lakeId(),wet.surfaceYMetres()))));
            }
            work.accept(result.size()); return List.copyOf(result);
        }
    }

    public static Result solve(NaturalSparseParentPlan.Result parent, Limits limits) {
        return solve(parent, List.of(), List.of(), limits);
    }
    public static Result solve(NaturalSparseParentPlan.Result parent, List<WaterReceipt> receipts,
                               List<BoundarySupport> boundary, Limits limits) {
        Objects.requireNonNull(parent); Objects.requireNonNull(limits);
        if (parent.status() != NaturalSparseParentPlan.Status.COMPLETE)
            return unknown(parent.fingerprint(), null, new Work(limits.maximumWork()), UnknownReason.INCOMPLETE_PARENT,
                    parent.reason() + ": " + parent.detail(), "incomplete-parent");
        return solveBound(parent.fingerprint(), parent.mesh(), parent.plan(), parent.evolution(), parent.reconstruction(), receipts, boundary, limits);
    }

    /** The frozen reconstruction must be the exact verifier output for this
     * mesh/plan/execution. The caller owns the authoritative parent identity. */
    public static Result solveBound(String parentFingerprint, SparseLandscapeEvolution.Mesh mesh,
                                    SparseLandscapeEvolution.Plan plan, SparseLandscapeEvolution.Result execution,
                                    SparseHistoryReconstruction.Frozen reconstruction, List<WaterReceipt> receipts,
                                    List<BoundarySupport> boundary, Limits limits) {
        return solveBoundInternal(parentFingerprint, mesh, plan, execution, reconstruction, receipts, boundary, limits, true);
    }
    /** Conditional equilibration of one actual fixed-bed component inventory.
     * No exterior receipts, head walls or exporting ports are synthesized.
     * COMPLETE closes only this finite input on its exact bed, not the world's
     * exterior hydraulic inflow, coupled basins or evolving geomorphic history. */
    public static Result solveFixedBedInventory(com.geolab.worldgen.causal.CausalFixedBedRunoffHistory.Inventory history,
                                                Limits limits) {
        Objects.requireNonNull(history); Objects.requireNonNull(limits);
        var geometry = history.geometry(); var field = geometry.field(); var work = new Work(limits.maximumWork());
        String inputs = NaturalDigests.digest("fixed-dual-inventory/no-exterior-hydraulic-authority-v1", history.fingerprint(), limits.toString());
        try {
            work.consume(1);
            long n = geometry.vertices().size(), t = geometry.pieces().size();
            if (n > limits.maximumNodes() || t > limits.maximumTriangles())
                throw halt(UnknownReason.WORK_EXHAUSTED, "Full-dual final geometry exceeds node/triangle admission");
            work.consume(n + t + history.retainedByGeometryVertex().size());
            var solver = new Solver(history, limits, work);
            return solver.run(inputs);
        } catch (Halt halted) {
            return unknown(history.fingerprint(), field, work, halted.reason, halted.getMessage(), inputs, halted.gaps);
        } catch (ArithmeticException | IllegalArgumentException | IllegalStateException invalid) {
            return unknown(history.fingerprint(), field, work, UnknownReason.NONFINITE_OR_UNBALANCED, invalid.getMessage(), inputs);
        }
    }
    static Result solveBoundPolygonReference(String parentFingerprint, SparseLandscapeEvolution.Mesh mesh,
                                             SparseLandscapeEvolution.Plan plan, SparseLandscapeEvolution.Result execution,
                                             SparseHistoryReconstruction.Frozen reconstruction, List<WaterReceipt> receipts,
                                             List<BoundarySupport> boundary, Limits limits) {
        return solveBoundInternal(parentFingerprint, mesh, plan, execution, reconstruction, receipts, boundary, limits, false);
    }
    private static Result solveBoundInternal(String parentFingerprint, SparseLandscapeEvolution.Mesh mesh,
                                             SparseLandscapeEvolution.Plan plan, SparseLandscapeEvolution.Result execution,
                                             SparseHistoryReconstruction.Frozen reconstruction, List<WaterReceipt> receipts,
                                             List<BoundarySupport> boundary, Limits limits, boolean scalarVolume) {
        return solveBoundInternal(parentFingerprint, mesh, plan, execution, reconstruction, receipts, boundary,
                limits, scalarVolume, null, List.of(), false, "");
    }
    record CarriedPool(String focusNodeId, double cubicMetres, List<String> wetTriangleIds) { }

    /** Package-only explicit stock path; public historical-water semantics remain unchanged. */
    static Result solveBoundCarried(String parentFingerprint, SparseLandscapeEvolution.Mesh mesh,
                                   SparseLandscapeEvolution.Plan plan, SparseLandscapeEvolution.Result execution,
                                   SparseHistoryReconstruction.Frozen reconstruction, List<WaterReceipt> receipts,
                                   List<BoundarySupport> boundary, Limits limits, Map<String, Double> carried,
                                   List<CarriedPool> pools, boolean changedBed, String lineage) {
        return solveBoundInternal(parentFingerprint, mesh, plan, execution, reconstruction, receipts, boundary,
                limits, true, carried, pools, changedBed, lineage);
    }
    private static Result solveBoundInternal(String parentFingerprint, SparseLandscapeEvolution.Mesh mesh,
                                             SparseLandscapeEvolution.Plan plan, SparseLandscapeEvolution.Result execution,
                                             SparseHistoryReconstruction.Frozen reconstruction, List<WaterReceipt> receipts,
                                             List<BoundarySupport> boundary, Limits limits, boolean scalarVolume,
                                             Map<String, Double> carried, List<CarriedPool> pools,
                                             boolean changedBed, String lineage) {
        text(parentFingerprint); Objects.requireNonNull(mesh); Objects.requireNonNull(plan); Objects.requireNonNull(execution);
        Objects.requireNonNull(limits); Objects.requireNonNull(receipts); Objects.requireNonNull(boundary);
        var work = new Work(limits.maximumWork());
        var field = reconstruction == null ? null : reconstruction.finalField();
        String inputs = plan.fingerprint();
        try {
            work.consume(1);
            // Refuse unaffordable ownership before copying or serializing any external inventory.
            long inputWork = (long) mesh.nodes().size() + mesh.ports().size()
                    + (reconstruction == null ? 0 : reconstruction.triangles().size())
                    + receipts.size() + boundary.size();
            if (carried != null) {
                inputWork += carried.size() + pools.size();
                for (var pool : pools) inputWork += pool.wetTriangleIds().size();
            }
            work.requireAvailable(inputWork);
            if (mesh.nodes().size() > limits.maximumNodes()
                    || reconstruction != null && reconstruction.triangles().size() > limits.maximumTriangles())
                throw halt(UnknownReason.WORK_EXHAUSTED, "Sparse geometry exceeds fixed final-hydrology limits");
            if (execution.status() != SparseLandscapeEvolution.Status.COMPLETE || reconstruction == null
                    || !mesh.completeExteriorSupport() || mesh.ports().stream().anyMatch(p -> p.mode() == SparseLandscapeEvolution.BoundaryMode.UNKNOWN))
                throw halt(UnknownReason.INCOMPLETE_PARENT, "Final hydrology requires a COMPLETE supported physical history");
            if (!execution.meshFingerprint().equals(mesh.fingerprint()) || !execution.planFingerprint().equals(plan.fingerprint())
                    || !execution.context().equals(mesh.context()))
                throw halt(UnknownReason.FOREIGN_EVIDENCE, "Executed history belongs to a different mesh/plan/context");
            String frozenBinding = NaturalDigests.digest(SparseHistoryReconstruction.VERSION, mesh.fingerprint(), plan.fingerprint(),
                    execution.fingerprint(), reconstruction.triangles().toString(), reconstruction.initial().fingerprint(), field.fingerprint());
            if (!frozenBinding.equals(reconstruction.fingerprint()))
                throw halt(UnknownReason.FOREIGN_EVIDENCE, "Reconstruction does not bind this exact executed history");
            work.consume(inputWork);
            receipts = List.copyOf(receipts); boundary = List.copyOf(boundary);
            receipts = receipts.stream().sorted(Comparator.comparing(WaterReceipt::id)).toList();
            boundary = boundary.stream().sorted(Comparator.comparing(BoundarySupport::a).thenComparing(BoundarySupport::b)).toList();
            inputs = NaturalDigests.digest(plan.fingerprint(), execution.fingerprint(), receipts.toString(), boundary.toString(), limits.toString());
            if (carried != null) inputs = NaturalDigests.digest("explicit-reservoir-carried-stock-v1", inputs,
                    lineage, carried.toString(), pools.toString(), Boolean.toString(changedBed));
            var solver = new Solver(parentFingerprint, mesh, execution, reconstruction, receipts, boundary,
                    limits, work, scalarVolume, carried, pools, changedBed);
            return solver.run(inputs);
        } catch (Halt halted) {
            return unknown(parentFingerprint, field, work, halted.reason, halted.getMessage(), inputs, halted.gaps);
        } catch (ArithmeticException | IllegalArgumentException | IllegalStateException invalid) {
            return unknown(parentFingerprint, field, work, UnknownReason.NONFINITE_OR_UNBALANCED, invalid.getMessage(), inputs);
        }
    }

    private record EdgeKey(int a, int b) implements Comparable<EdgeKey> {
        EdgeKey { if (a > b) { int swap = a; a = b; b = swap; } }
        @Override public int compareTo(EdgeKey other) { int c = Integer.compare(a, other.a); return c == 0 ? Integer.compare(b, other.b) : c; }
    }
    private static final class TerrainTriangle {
        final String id;
        final int a, b, c;
        TerrainTriangle(String id, int a, int b, int c) { this.id = id; this.a = a; this.b = b; this.c = c; }
    }
    private record Terminal(double head, String portId, String evidence, boolean unknown, BoundaryGap gap) {}
    private static final class Basin {
        final int ordinal;
        final Focus focus;
        final double birth;
        final List<Basin> children;
        final List<Integer> ownTriangles = new ArrayList<>();
        final List<Terminal> terminals = new ArrayList<>();
        Basin parent;
        int[] triangles;
        double stock;
        State state;
        Basin(int ordinal, Focus focus, double birth, List<Basin> children) {
            this.ordinal = ordinal; this.focus = focus; this.birth = birth; this.children = List.copyOf(children);
            children.forEach(c -> c.parent = this);
        }
    }
    private record Pool(Basin basin, double head, double volume, double nextSpill) {}
    private record InvertedHead(double head, double localResidualLimit) { }
    private record State(List<Pool> pools, List<Terminal> drains, double overflow) {
        State { pools = List.copyOf(pools); drains = List.copyOf(drains); }
        double stored() { double sum = 0; for (Pool p : pools) sum += p.volume; return sum; }
    }
    private static final class Work {
        final long limit;
        long used;
        Work(long limit) { this.limit = limit; }
        void consume(long count) {
            PlanningCancellation.checkpoint();
            requireAvailable(count);
            used += count;
        }
        void requireAvailable(long count) {
            if (count < 0 || count > limit - used) throw halt(UnknownReason.WORK_EXHAUSTED, "Fixed solve/topology/hypsometry/export allowance exhausted");
        }
    }
    private static final class Halt extends RuntimeException {
        private static final long serialVersionUID = 1L;
        final UnknownReason reason;
        final List<BoundaryGap> gaps;
        Halt(UnknownReason reason, String detail) { this(reason, detail, List.of()); }
        Halt(UnknownReason reason, String detail, List<BoundaryGap> gaps) {
            super(detail); this.reason = reason; this.gaps = List.copyOf(gaps);
        }
    }
    private static Halt halt(UnknownReason reason, String detail) { return new Halt(reason, detail); }
    private static Result unknown(String parent, SparseHistoryReconstruction.FrozenField field, Work work,
                                  UnknownReason reason, String detail, String inputs) {
        return unknown(parent, field, work, reason, detail, inputs, List.of());
    }
    private static Result unknown(String parent, SparseHistoryReconstruction.FrozenField field, Work work,
                                  UnknownReason reason, String detail, String inputs, List<BoundaryGap> gaps) {
        return new Result(Status.UNKNOWN, reason, detail, parent, field, work, List.of(), List.of(), List.of(), null, inputs, gaps);
    }

    private record BedVertex(String id, double xMetres, double zMetres, double surfaceYMetres,
                             double retainedRunoffCubicMetres) implements SparseLandscapeEvolution.FinalBedVertex { }
    private static final class Solver {
        final String parent;
        final SparseLandscapeEvolution.Result execution;
        final SparseHistoryReconstruction.FrozenField field;
        final List<SparseHistoryReconstruction.Triangle> sourceTriangles;
        final List<SparseLandscapeEvolution.BoundaryPort> boundaryPorts;
        final double expectedRetainedInput;
        final Limits limits;
        final Work work;
        final List<WaterReceipt> receipts;
        final List<BoundarySupport> boundary;
        final boolean scalarVolume;
        final String completionDetail;
        List<CarriedPool> carriedPools = List.of();
        boolean changedCarriedBed;
        final List<? extends SparseLandscapeEvolution.FinalBedVertex> vertices;
        final Map<String, Integer> vertexIndex = new TreeMap<>();
        final List<TerrainTriangle> triangles = new ArrayList<>();
        final Map<EdgeKey, List<Integer>> edgeTriangles = new TreeMap<>();
        final List<List<Integer>> neighbours = new ArrayList<>();
        final List<Basin> basins = new ArrayList<>();
        final Map<String, SparseLandscapeEvolution.BoundaryPort> ports = new TreeMap<>();
        final Map<String, Double> exported = new TreeMap<>();
        final Map<String, String> exportEvidence = new TreeMap<>();
        Basin[] owner;
        double retainedInput, receiptInput, tolerance;
        Solver(String parent, SparseLandscapeEvolution.Mesh mesh, SparseLandscapeEvolution.Result execution,
               SparseHistoryReconstruction.Frozen frozen, List<WaterReceipt> receipts, List<BoundarySupport> boundary,
               Limits limits, Work work, boolean scalarVolume) {
            this(parent, mesh, execution, frozen, receipts, boundary, limits, work, scalarVolume, null, List.of(), false);
        }
        Solver(String parent, SparseLandscapeEvolution.Mesh mesh, SparseLandscapeEvolution.Result execution,
               SparseHistoryReconstruction.Frozen frozen, List<WaterReceipt> receipts, List<BoundarySupport> boundary,
               Limits limits, Work work, boolean scalarVolume, Map<String, Double> carried,
               List<CarriedPool> pools, boolean changedBed) {
            this.parent = parent; this.execution = execution; field = frozen.finalField();
            sourceTriangles = frozen.triangles(); boundaryPorts = mesh.ports();
            expectedRetainedInput = carried == null ? execution.waterBalance().retainedRunoffCubicMetres()
                    : carried.values().stream().mapToDouble(Double::doubleValue).sum();
            this.receipts = receipts; this.boundary = boundary; this.limits = limits; this.work = work;
            this.scalarVolume = scalarVolume;
            completionDetail = "Finite standing-water solve; no native/world approval";
            if (carried == null) {
                vertices = execution.nodes().stream().sorted(Comparator.comparing(SparseLandscapeEvolution.NodeState::id)).toList();
            } else {
                var known = new TreeSet<String>();
                for (var node : execution.nodes()) known.add(node.id());
                for (String id : carried.keySet()) if (!known.contains(id))
                    throw halt(UnknownReason.FOREIGN_EVIDENCE, "Carried stock names a missing bed vertex");
                vertices = execution.nodes().stream().map(n -> new BedVertex(n.id(), n.xMetres(), n.zMetres(),
                        n.surfaceYMetres(), carried.getOrDefault(n.id(), 0.0)))
                        .sorted(Comparator.comparing(BedVertex::id)).toList();
                carriedPools = pools; changedCarriedBed = changedBed;
            }
        }
        Solver(com.geolab.worldgen.causal.CausalFixedBedRunoffHistory.Inventory history, Limits limits, Work work) {
            parent = history.fingerprint(); execution = null; field = history.geometry().field();
            sourceTriangles = history.geometry().pieces().stream().map(t -> new SparseHistoryReconstruction.Triangle(
                    t.id(), t.a().id(), t.b().id(), t.c().id())).toList();
            boundaryPorts = List.of(); receipts = List.of(); boundary = List.of();
            expectedRetainedInput = history.ledger().retainedRunoffCubicMetres();
            this.limits = limits; this.work = work; scalarVolume = true;
            completionDetail = "Conditional fixed-bed inventory equilibrium; exterior hydraulic inflow NOT closed; no native/world approval";
            vertices = history.geometry().vertices().values().stream().map(v -> new BedVertex(v.key().id(),
                    v.xMetres(), v.zMetres(), v.bedYMetres(), history.retainedByGeometryVertex().getOrDefault(v.key().id(), 0.0)))
                    .sorted(Comparator.comparing(BedVertex::id)).toList();
        }
        Result run(String inputs) {
            geometry();
            buildTopology();
            validateCarriedFootprints();
            inventories();
            finalBoundary();
            for (Basin basin : basins) {
                var indices = new TreeSet<Integer>(basin.ownTriangles);
                for (Basin child : basin.children) for (int t : child.triangles) { work.consume(1); indices.add(t); }
                work.consume(indices.size());
                basin.triangles = indices.stream().mapToInt(Integer::intValue).toArray();
                basin.state = solveBasin(basin);
            }
            Basin root = owner[0]; while (root.parent != null) root = root.parent;
            if (root.state.overflow > tolerance)
                throw halt(UnknownReason.BOUNDARY_UNKNOWN, "Finite water exceeds the supported final head envelope");
            var lakes = new ArrayList<Lake>(); var wet = new ArrayList<WetTriangle>();
            for (Pool pool : root.state.pools) {
                if (pool.volume <= 0) continue;
                String id = "lake/" + NaturalDigests.digest(VERSION, parent, pool.basin.focus.toString());
                var wetIds = new ArrayList<String>(); double actual = 0;
                for (int t : pool.basin.triangles) {
                    work.consume(1); var triangle = triangles.get(t); var polygon = clipped(triangle, pool.head);
                    double volume = polygonVolume(polygon, pool.head);
                    if (volume > 0) {
                        wetIds.add(triangle.id); actual += volume;
                        wet.add(new WetTriangle(triangle.id, id, pool.head, polygon, volume));
                    }
                }
                finite(actual);
                lakes.add(new Lake(id, pool.basin.focus, pool.head, actual, pool.nextSpill, wetIds, parent));
            }
            lakes.sort(Comparator.comparing(Lake::id)); wet.sort(Comparator.comparing(WetTriangle::triangleId));
            var exports = new ArrayList<Export>(); double out = 0, stored = 0;
            for (var e : exported.entrySet()) {
                work.consume(1); var p = ports.get(e.getKey()); out += e.getValue();
                exports.add(new Export(p.id(), e.getValue(), p.externalSurfaceYMetres(), exportEvidence.get(p.id()), parent));
            }
            for (Lake lake : lakes) stored += lake.waterCubicMetres();
            double residual = retainedInput + receiptInput - stored - out;
            finite(stored, out, residual);
            if (Math.abs(residual) > limits.relativeVolumeTolerance() * Math.max(1, retainedInput + receiptInput))
                throw halt(UnknownReason.NONFINITE_OR_UNBALANCED, "Clipped continuous water storage/export does not close the finite input inventory: " + residual);
            return new Result(Status.COMPLETE, UnknownReason.NONE, completionDetail, parent,
                    field, work, lakes, wet, exports, new Ledger(retainedInput, receiptInput, stored, out, residual), inputs, List.of());
        }

        private void validateCarriedFootprints() {
            if (!changedCarriedBed) return;
            var byId = new TreeMap<String, TerrainTriangle>();
            for (var triangle : triangles) { work.consume(1); byId.put(triangle.id, triangle); }
            for (var pool : carriedPools) {
                work.consume(1); Basin recipient = owner[index(pool.focusNodeId())];
                if (!recipient.children.isEmpty() || !recipient.focus.nodeId().equals(pool.focusNodeId()))
                    throw halt(UnknownReason.ROUTING_AMBIGUOUS, "Carried pool focus is no longer the same unique basin minimum");
                for (String id : pool.wetTriangleIds()) {
                    work.consume(4); var triangle = byId.get(id);
                    if (triangle == null || owner[triangle.a] != recipient || owner[triangle.b] != recipient
                            || owner[triangle.c] != recipient)
                        throw halt(UnknownReason.ROUTING_AMBIGUOUS, "Changed bed cannot prove one recipient for the entire prior wet footprint");
                }
            }
        }

        private void geometry() {
            work.consume((long) vertices.size() * logWork(vertices.size()));
            for (int i = 0; i < vertices.size(); i++) { vertexIndex.put(vertices.get(i).id(), i); neighbours.add(new ArrayList<>()); }
            for (var t : sourceTriangles) {
                work.consume(4); int a = index(t.a()), b = index(t.b()), c = index(t.c());
                int ti = triangles.size(); triangles.add(new TerrainTriangle(t.id(), a, b, c));
                for (EdgeKey edge : List.of(new EdgeKey(a, b), new EdgeKey(b, c), new EdgeKey(c, a)))
                    edgeTriangles.computeIfAbsent(edge, unused -> new ArrayList<>()).add(ti);
            }
            for (var entry : edgeTriangles.entrySet()) {
                work.consume(1); var e = entry.getKey();
                if (entry.getValue().size() < 1 || entry.getValue().size() > 2)
                    throw halt(UnknownReason.FOREIGN_EVIDENCE, "Nonmanifold final triangulation");
                neighbours.get(e.a).add(e.b); neighbours.get(e.b).add(e.a);
            }
            boundaryPorts.forEach(p -> ports.put(p.id(), p));
        }
        private int index(String id) {
            Integer i = vertexIndex.get(id);
            if (i == null) throw halt(UnknownReason.FOREIGN_EVIDENCE, "Unknown final triangle/receipt vertex: " + id);
            return i;
        }
        private Comparator<Integer> heightOrder() {
            return Comparator.comparingDouble((Integer i) -> vertices.get(i).surfaceYMetres())
                    .thenComparingDouble(i -> vertices.get(i).xMetres()).thenComparingDouble(i -> vertices.get(i).zMetres())
                    .thenComparing(i -> vertices.get(i).id());
        }
        private Focus focus(int i) { var v = vertices.get(i); return new Focus(v.id(), v.xMetres(), v.zMetres(), v.surfaceYMetres()); }
        private int lowerFocus(Basin a, Basin b) {
            int c = Double.compare(a.focus.bedYMetres(), b.focus.bedYMetres());
            if (c == 0) c = Double.compare(a.focus.xMetres(), b.focus.xMetres());
            if (c == 0) c = Double.compare(a.focus.zMetres(), b.focus.zMetres());
            return c == 0 ? a.focus.nodeId().compareTo(b.focus.nodeId()) : c;
        }
        private void buildTopology() {
            Integer[] order = new Integer[vertices.size()]; for (int i = 0; i < order.length; i++) order[i] = i;
            Arrays.sort(order, heightOrder()); owner = new Basin[order.length];
            int[] union = new int[order.length]; Arrays.fill(union, -1); Basin[] activeTree = new Basin[order.length];
            for (int start = 0; start < order.length;) {
                int end = start + 1; double height = vertices.get(order[start]).surfaceYMetres();
                while (end < order.length && Double.compare(vertices.get(order[end]).surfaceYMetres(), height) == 0) end++;
                var prior = new HashMap<Integer, List<Basin>>();
                for (int at = start; at < end; at++) {
                    int i = order[at]; var old = new ArrayList<Basin>();
                    for (int neighbour : neighbours.get(i)) {
                        work.consume(1);
                        if (union[neighbour] >= 0) old.add(activeTree[find(union, neighbour)]);
                    }
                    prior.put(i, old);
                }
                for (int at = start; at < end; at++) union[order[at]] = order[at];
                for (int at = start; at < end; at++) for (int neighbour : neighbours.get(order[at])) {
                    work.consume(1); if (union[neighbour] >= 0) join(union, order[at], neighbour);
                }
                var groups = new TreeMap<Integer, List<Integer>>();
                for (int at = start; at < end; at++) groups.computeIfAbsent(find(union, order[at]), unused -> new ArrayList<>()).add(order[at]);
                for (var group : groups.entrySet()) {
                    work.consume(1); var old = new TreeMap<Integer, Basin>();
                    for (int i : group.getValue()) for (Basin basin : prior.get(i)) old.put(basin.ordinal, basin);
                    Basin basin;
                    if (old.size() == 1) basin = old.firstEntry().getValue();
                    else {
                        Focus minimum = focus(group.getValue().stream().min(heightOrder()).orElseThrow());
                        if (!old.isEmpty()) minimum = old.values().stream().min(this::lowerFocus).orElseThrow().focus;
                        basin = new Basin(basins.size(), minimum, height, List.copyOf(old.values())); basins.add(basin);
                    }
                    activeTree[group.getKey()] = basin;
                    for (int i : group.getValue()) owner[i] = basin;
                }
                start = end;
            }
            for (int ti = 0; ti < triangles.size(); ti++) {
                work.consume(1); var t = triangles.get(ti);
                int minimum = List.of(t.a, t.b, t.c).stream().min(heightOrder()).orElseThrow();
                owner[minimum].ownTriangles.add(ti);
            }
        }
        private void inventories() {
            for (int i = 0; i < vertices.size(); i++) {
                work.consume(1); var v = vertices.get(i); finite(v.retainedRunoffCubicMetres());
                if (v.retainedRunoffCubicMetres() < 0) throw halt(UnknownReason.NONFINITE_OR_UNBALANCED, "Negative retained stock");
                retainedInput += v.retainedRunoffCubicMetres(); credit(i, v.retainedRunoffCubicMetres());
            }
            if (!near(retainedInput, expectedRetainedInput, 1e-8))
                throw halt(UnknownReason.FOREIGN_EVIDENCE, "Node retained stock differs from executed water ledger");
            var consumedHistory = new TreeSet<String>();
            consumedHistory.add(parent);
            if (execution != null) { consumedHistory.add(execution.fingerprint()); consumedHistory.add(execution.sourceFingerprint()); }
            var previous = execution == null ? null : execution.previousCheckpoint();
            if (previous != null) {
                consumedHistory.add(previous.fingerprint());
                for (var stage : previous.stages()) {
                    work.consume(1); consumedHistory.add(stage.sourceFingerprint()); consumedHistory.add(stage.resultFingerprint());
                }
            }
            var ids = new TreeSet<String>(); var accounts = new TreeSet<String>();
            for (WaterReceipt receipt : receipts) {
                work.consume(1);
                if (!receipt.parentFingerprint().equals(parent) || !receipt.finalGeometryFingerprint().equals(field.fingerprint()))
                    throw halt(UnknownReason.FOREIGN_EVIDENCE, "Water receipt belongs to another parent/final geometry");
                if (!ids.add(receipt.id()) || !accounts.add(receipt.sourceAccountId())
                        || consumedHistory.contains(receipt.sourceExecutionFingerprint())
                        || receipt.sourceAccountId().startsWith("retained/"))
                    throw halt(UnknownReason.REPLAYED_STOCK, "One finite source cannot be imported twice or replay this parent's water history");
                receiptInput += receipt.deliveredCubicMetres(); credit(index(receipt.receivingNodeId()), receipt.deliveredCubicMetres());
            }
            finite(retainedInput, receiptInput);
            tolerance = limits.relativeVolumeTolerance() * Math.max(1, retainedInput + receiptInput) / Math.max(8, basins.size() * 8.0);
        }
        private void credit(int vertex, double volume) {
            if (volume == 0) return;
            Basin basin = owner[vertex];
            // Every minimum in a lower-star component is a possible recipient.
            // A high-node stock is routed only when that recipient is unique.
            if (!basin.children.isEmpty()) throw halt(UnknownReason.ROUTING_AMBIGUOUS,
                    "Final stored/received water at " + vertices.get(vertex).id() + " can reach multiple proven basins");
            basin.stock += volume; finite(basin.stock);
        }
        private void finalBoundary() {
            var supplied = new TreeMap<EdgeKey, BoundarySupport>();
            for (BoundarySupport support : boundary) {
                work.consume(1);
                if (!support.parentFingerprint().equals(parent) || !support.finalGeometryFingerprint().equals(field.fingerprint()))
                    throw halt(UnknownReason.FOREIGN_EVIDENCE, "Final boundary support belongs to another bed/parent");
                var edge = new EdgeKey(index(support.a()), index(support.b()));
                if (!edgeTriangles.containsKey(edge) || edgeTriangles.get(edge).size() != 1 || supplied.putIfAbsent(edge, support) != null)
                    throw halt(UnknownReason.FOREIGN_EVIDENCE, "Final boundary receipt is duplicate or not a physical exterior edge");
            }
            for (var entry : edgeTriangles.entrySet()) {
                if (entry.getValue().size() != 1) continue;
                work.consume(1); var edge = entry.getKey(); int low = heightOrder().compare(edge.a, edge.b) <= 0 ? edge.a : edge.b;
                double bed = vertices.get(low).surfaceYMetres(); var support = supplied.get(edge);
                Terminal terminal;
                String a = vertices.get(edge.a).id(), b = vertices.get(edge.b).id();
                if (support == null) terminal = new Terminal(bed, "", "Unwitnessed exterior triangle edge", true,
                        new BoundaryGap(a, b, bed, "Unwitnessed exterior triangle edge"));
                else if (support.kind() == BoundaryKind.CONTAINED_THROUGH_HEAD)
                    terminal = new Terminal(Math.max(bed, support.containedThroughHeadMetres()), "", support.evidence(), true,
                            new BoundaryGap(a, b, Math.max(bed, support.containedThroughHeadMetres()), support.evidence()));
                else {
                    var port = ports.get(support.portId());
                    if (port == null || port.mode() != SparseLandscapeEvolution.BoundaryMode.SUPPORTED || !port.allowWaterExport())
                        throw halt(UnknownReason.FOREIGN_EVIDENCE, "No real supported exporting port for final exterior edge");
                    proveExteriorPort(edge, triangles.get(entry.getValue().get(0)), port);
                    terminal = new Terminal(Math.max(bed, port.externalSurfaceYMetres()), port.id(), support.evidence(), false, null);
                }
                Basin basin = owner[low];
                while (basin.parent != null && basin.parent.birth <= terminal.head) { work.consume(1); basin = basin.parent; }
                basin.terminals.add(terminal);
            }
        }
        private void proveExteriorPort(EdgeKey edge, TerrainTriangle triangle, SparseLandscapeEvolution.BoundaryPort port) {
            work.consume(3); var a = vertices.get(edge.a); var b = vertices.get(edge.b);
            if (!port.inside().nodeId().equals(a.id()) && !port.inside().nodeId().equals(b.id()))
                throw halt(UnknownReason.FOREIGN_EVIDENCE, "Port's physical crossing is not on the supplied exterior edge");
            int opposite = triangle.a != edge.a && triangle.a != edge.b ? triangle.a
                    : triangle.b != edge.a && triangle.b != edge.b ? triangle.b : triangle.c;
            var inner = vertices.get(opposite); var outer = port.outside();
            double inSide = cross(a.xMetres(), a.zMetres(), b.xMetres(), b.zMetres(), inner.xMetres(), inner.zMetres());
            double outSide = cross(a.xMetres(), a.zMetres(), b.xMetres(), b.zMetres(), outer.xMetres(), outer.zMetres());
            if (!(inSide * outSide < 0))
                throw halt(UnknownReason.FOREIGN_EVIDENCE, "Supported port does not cross out of this actual boundary triangle");
        }

        private State solveBasin(Basin basin) {
            work.consume(1); double target = basin.parent == null ? limits.maximumHeadMetres() : Math.min(limits.maximumHeadMetres(), basin.parent.birth);
            if (basin.birth > target) throw halt(UnknownReason.BOUNDARY_UNKNOWN, "Basin activation lies above the supported water envelope");
            if (basin.children.isEmpty()) return fill(basin, basin.stock, target);
            double overflow = 0, need = 0; var needy = new ArrayList<Basin>(); var drains = new ArrayList<Terminal>();
            for (Basin child : basin.children) {
                work.consume(1); overflow += child.state.overflow; drains.addAll(child.state.drains);
                double missing = volume(child, basin.birth) - child.state.stored();
                if (missing > tolerance && child.state.drains.isEmpty()) { need += missing; needy.add(child); }
            }
            if (!drains.isEmpty()) {
                if (overflow > tolerance) {
                    if (!needy.isEmpty() || distinctPorts(drains).size() != 1)
                        throw halt(UnknownReason.ROUTING_AMBIGUOUS, "Overflow meets several underfilled basins/receiving outlets at one saddle");
                    export(distinctPorts(drains).get(0), overflow);
                }
                return combinedChildren(basin, distinctPorts(drains));
            }
            if (overflow + tolerance >= need) {
                double stock = Math.max(0, overflow - need);
                for (Basin child : basin.children) stock += volume(child, basin.birth);
                return fill(basin, stock, target);
            }
            if (overflow > tolerance) {
                if (needy.size() != 1 || needy.get(0).state.pools.size() != 1)
                    throw halt(UnknownReason.ROUTING_AMBIGUOUS, "Partial saddle overflow has no unique supported receiving pool");
                Basin receiver = needy.get(0); Pool pool = receiver.state.pools.get(0);
                receiver.state = fill(pool.basin, pool.volume + overflow, basin.birth);
                if (receiver.state.overflow > tolerance) throw halt(UnknownReason.NONFINITE_OR_UNBALANCED, "Partial transfer unexpectedly exceeded receiving capacity");
            }
            return combinedChildren(basin, List.of());
        }
        private State combinedChildren(Basin basin, List<Terminal> drains) {
            var pools = new ArrayList<Pool>();
            for (Basin child : basin.children) pools.addAll(child.state.pools);
            return new State(pools, drains, 0);
        }
        private List<Terminal> distinctPorts(List<Terminal> input) {
            var byId = new TreeMap<String, Terminal>(); input.forEach(t -> byId.putIfAbsent(t.portId, t)); return List.copyOf(byId.values());
        }
        private State fill(Basin basin, double stock, double target) {
            work.consume(1); finite(stock);
            Terminal exit = null; var firstExits = new ArrayList<Terminal>();
            for (Terminal terminal : basin.terminals) {
                work.consume(1);
                if (terminal.head > target) continue;
                if (exit == null || terminal.head < exit.head) {
                    exit = terminal; firstExits.clear(); firstExits.add(terminal);
                } else if (Double.compare(terminal.head, exit.head) == 0) firstExits.add(terminal);
            }
            double capHead = exit == null ? target : exit.head;
            double capacity = volume(basin, capHead);
            if (stock > capacity + tolerance) {
                var pool = new Pool(basin, capHead, capacity, capHead);
                if (exit != null) {
                    var gaps = new ArrayList<BoundaryGap>();
                    for (Terminal terminal : firstExits) {
                        work.consume(1); if (terminal.unknown) gaps.add(terminal.gap);
                    }
                    if (!gaps.isEmpty()) throw new Halt(UnknownReason.BOUNDARY_UNKNOWN,
                            "Finite water reaches unclosed final exterior", gaps);
                    if (distinctPorts(firstExits).size() != 1)
                        throw halt(UnknownReason.ROUTING_AMBIGUOUS, "Finite water reaches simultaneous supported outlets without a unique receiver");
                    export(exit, stock - capacity); return new State(List.of(pool), List.of(exit), 0);
                }
                if (basin.parent == null || target < basin.parent.birth)
                    throw halt(UnknownReason.BOUNDARY_UNKNOWN, "Finite water cannot be closed within the declared head envelope");
                return new State(List.of(pool), List.of(), stock - capacity);
            }
            double head, residualLimit = tolerance;
            if (stock <= 0) head = basin.birth;
            else if (Math.abs(capacity - stock) <= tolerance) head = capHead;
            else {
                var inverted = invert(basin, stock, basin.birth, capHead);
                head = inverted.head(); residualLimit = inverted.localResidualLimit();
            }
            double actual = volume(basin, head);
            if (Math.abs(actual - stock) > residualLimit)
                throw halt(UnknownReason.HEAD_UNRESOLVED, "Finite-water triangle hypsometry failed its fixed residual tolerance");
            return new State(List.of(new Pool(basin, head, actual, capHead)), List.of(), 0);
        }
        private void export(Terminal outlet, double amount) {
            work.consume(1); finite(amount);
            if (outlet.unknown || !ports.containsKey(outlet.portId) || amount < 0)
                throw halt(UnknownReason.FOREIGN_EVIDENCE, "Uncertified final inventory export");
            exported.merge(outlet.portId, amount, Double::sum); exportEvidence.put(outlet.portId, outlet.evidence);
        }
        private InvertedHead invert(Basin basin, double stock, double low, double high) {
            double lastHead = Double.NaN, lastVolume = Double.NaN;
            for (int i = 0; i < limits.maximumHeadIterations(); i++) {
                work.consume(1); double middle = low + (high - low) * .5; double v = volume(basin, middle);
                lastHead = middle; lastVolume = v;
                if (Math.abs(v - stock) <= tolerance) return new InvertedHead(middle, tolerance);
                if (middle == low || middle == high) {
                    double other = middle == low ? high : low, otherVolume = volume(basin, other);
                    double selected = Math.abs(v - stock) <= Math.abs(otherVolume - stock) ? middle : other;
                    double selectedVolume = selected == middle ? v : otherVolume;
                    // No representable intermediate head remains. The local
                    // iteration target may be overallocated across empty tree
                    // nodes. Accept rounding only within the ORIGINAL global
                    // scientific residual; run() still checks their full sum.
                    double globalLimit = limits.relativeVolumeTolerance() * Math.max(1, retainedInput + receiptInput);
                    if (Math.abs(selectedVolume - stock) <= globalLimit)
                        return new InvertedHead(selected, globalLimit);
                    throw halt(UnknownReason.HEAD_UNRESOLVED, "No representable head satisfies finite-volume tolerance; low=" + low
                            + " high=" + high + " stock=" + stock + " nearest_volume=" + selectedVolume
                            + " local_tolerance=" + tolerance + " global_tolerance=" + globalLimit);
                }
                if (v < stock) low = middle; else high = middle;
            }
            throw halt(UnknownReason.HEAD_UNRESOLVED, "Fixed hypsometry inversion iteration allowance exhausted; stock=" + stock
                    + " tolerance=" + tolerance + " low=" + low + " high=" + high + " last_head=" + lastHead + " last_volume=" + lastVolume);
        }
        private double volume(Basin basin, double head) {
            double total = 0;
            for (int t : basin.triangles) {
                work.consume(1);
                var triangle = triangles.get(t);
                if (!scalarVolume) { total += polygonVolume(clipped(triangle, head), head); continue; }
                var a = vertices.get(triangle.a); var b = vertices.get(triangle.b); var c = vertices.get(triangle.c);
                total += triangleWaterVolumeScalar(a.xMetres(), a.zMetres(), a.surfaceYMetres(),
                        b.xMetres(), b.zMetres(), b.surfaceYMetres(), c.xMetres(), c.zMetres(), c.surfaceYMetres(), head);
            }
            finite(total); return total;
        }
        private List<Point> clipped(TerrainTriangle t, double head) {
            return clip(List.of(point(t.a), point(t.b), point(t.c)), head);
        }
        private Point point(int vertex) { var v = vertices.get(vertex); return new Point(v.xMetres(), v.zMetres(), v.surfaceYMetres()); }
    }

    /** Analytic integral of max(head - linear bed, 0), using a single plane
     * clip and the exact linear integral on each polygon fan triangle. */
    public static double triangleWaterVolume(Point a, Point b, Point c, double headMetres) {
        finite(headMetres);
        if (!(cross(a.xMetres(), a.zMetres(), b.xMetres(), b.zMetres(), c.xMetres(), c.zMetres()) > 0))
            throw new IllegalArgumentException("Water triangle must have positive counter-clockwise area");
        return polygonVolume(clip(List.of(a, b, c), headMetres), headMetres);
    }

    /** Same C->A->B->C clip order and polygon-fan additions as the reference.
     * Only repeated volume probes use this; published shoreline polygons still
     * use clip(), and no geometry cache or scratch escapes the solver. */
    static double triangleWaterVolumeScalar(double ax, double az, double ay,
                                             double bx, double bz, double by,
                                             double cx, double cz, double cy, double head) {
        finitePoint(ax, az, ay); finitePoint(bx, bz, by); finitePoint(cx, cz, cy);
        if (!Double.isFinite(head)) throw new IllegalArgumentException("Nonfinite final water quantity");
        boolean aw = ay < head, bw = by < head, cw = cy < head;
        int mask = (aw ? 1 : 0) | (bw ? 2 : 0) | (cw ? 4 : 0);
        double cax = 0, caz = 0, abx = 0, abz = 0, bcx = 0, bcz = 0;
        if (cw != aw) {
            double fraction = (head - cy) / (ay - cy);
            cax = cx + fraction * (ax - cx); caz = cz + fraction * (az - cz);
            finitePoint(cax, caz, head);
        }
        if (aw != bw) {
            double fraction = (head - ay) / (by - ay);
            abx = ax + fraction * (bx - ax); abz = az + fraction * (bz - az);
            finitePoint(abx, abz, head);
        }
        if (bw != cw) {
            double fraction = (head - by) / (cy - by);
            bcx = bx + fraction * (cx - bx); bcz = bz + fraction * (cz - bz);
            finitePoint(bcx, bcz, head);
        }
        double volume = 0;
        switch (mask) {
            case 0 -> { }
            case 1 -> volume += fanVolume(cax, caz, head, ax, az, ay, abx, abz, head, head);
            case 2 -> volume += fanVolume(abx, abz, head, bx, bz, by, bcx, bcz, head, head);
            case 4 -> volume += fanVolume(cax, caz, head, bcx, bcz, head, cx, cz, cy, head);
            case 3 -> {
                volume += fanVolume(cax, caz, head, ax, az, ay, bx, bz, by, head);
                volume += fanVolume(cax, caz, head, bx, bz, by, bcx, bcz, head, head);
            }
            case 5 -> {
                volume += fanVolume(ax, az, ay, abx, abz, head, bcx, bcz, head, head);
                volume += fanVolume(ax, az, ay, bcx, bcz, head, cx, cz, cy, head);
            }
            case 6 -> {
                volume += fanVolume(cax, caz, head, abx, abz, head, bx, bz, by, head);
                volume += fanVolume(cax, caz, head, bx, bz, by, cx, cz, cy, head);
            }
            case 7 -> volume += fanVolume(ax, az, ay, bx, bz, by, cx, cz, cy, head);
            default -> throw new AssertionError(mask);
        }
        if (!Double.isFinite(volume)) throw new IllegalArgumentException("Nonfinite final water quantity");
        return volume;
    }
    private static double fanVolume(double ax, double az, double ay,
                                    double bx, double bz, double by,
                                    double cx, double cz, double cy, double head) {
        double area2 = Math.abs(cross(ax, az, bx, bz, cx, cz));
        return area2 / 6 * ((head - ay) + (head - by) + (head - cy));
    }
    private static void finitePoint(double x, double z, double y) {
        if (!Double.isFinite(x) || !Double.isFinite(z) || !Double.isFinite(y))
            throw new IllegalArgumentException("Nonfinite final water quantity");
    }
    private static List<Point> clip(List<Point> polygon, double head) {
        var out = new ArrayList<Point>(); Point previous = polygon.get(polygon.size() - 1); boolean previousWet = previous.bedYMetres() < head;
        for (Point current : polygon) {
            boolean currentWet = current.bedYMetres() < head;
            if (currentWet != previousWet) {
                double fraction = (head - previous.bedYMetres()) / (current.bedYMetres() - previous.bedYMetres());
                out.add(new Point(previous.xMetres() + fraction * (current.xMetres() - previous.xMetres()),
                        previous.zMetres() + fraction * (current.zMetres() - previous.zMetres()), head));
            }
            if (currentWet) out.add(current);
            previous = current; previousWet = currentWet;
        }
        return List.copyOf(out);
    }
    private static double polygonVolume(List<Point> polygon, double head) {
        if (polygon.size() < 3) return 0;
        double volume = 0; var a = polygon.get(0);
        for (int i = 1; i + 1 < polygon.size(); i++) {
            var b = polygon.get(i); var c = polygon.get(i + 1);
            double area2 = Math.abs(cross(a.xMetres(), a.zMetres(), b.xMetres(), b.zMetres(), c.xMetres(), c.zMetres()));
            volume += area2 / 6 * ((head - a.bedYMetres()) + (head - b.bedYMetres()) + (head - c.bedYMetres()));
        }
        finite(volume); return volume;
    }
    private static double cross(double ax, double az, double bx, double bz, double cx, double cz) {
        return (bx - ax) * (cz - az) - (bz - az) * (cx - ax);
    }
    private static int find(int[] union, int i) {
        int root = i; while (union[root] != root) root = union[root];
        while (i != root) { int next = union[i]; union[i] = root; i = next; } return root;
    }
    private static void join(int[] union, int a, int b) { int x = find(union, a), y = find(union, b); if (x != y) union[Math.max(x, y)] = Math.min(x, y); }
    private static int logWork(int n) { return 1 + (n <= 1 ? 0 : 32 - Integer.numberOfLeadingZeros(n - 1)); }
    private static boolean near(double a, double b, double relative) { return Math.abs(a - b) <= relative * Math.max(1, Math.max(Math.abs(a), Math.abs(b))); }
    private static void finite(double... values) { for (double value : values) if (!Double.isFinite(value)) throw new IllegalArgumentException("Nonfinite final water quantity"); }
    private static void text(String value) { if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing final water identity/evidence"); }
}
