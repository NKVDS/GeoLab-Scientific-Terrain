package com.geolab.worldgen.natural;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/** Atomic finite snapshot transfer between two disjoint, already executed
 * physical supports sharing an exact final-bed edge. This closes actual final
 * exports into one terminal sink within this component;
 * it does not certify historical exterior conditions or transient discharge.
 * Splits, receiver exports, continuations and backwater require a joint solver. */
public final class SparseFinalWaterTransfer {
    public static final String VERSION = "sparse-final-terminal-water-transfer-v1";
    private SparseFinalWaterTransfer() { }

    /** solveBound callers own the authoritative shared identity/source binding;
     * of() obtains it directly from the compiled parent, never from region IDs. */
    public record Parent(NaturalSparseParentPlan.Identity identity, String sourceFingerprint,
                         String fingerprint, SparseLandscapeEvolution.Mesh mesh,
                         SparseLandscapeEvolution.Plan plan, SparseLandscapeEvolution.Result execution,
                         SparseHistoryReconstruction.Frozen reconstruction) {
        public Parent {
            Objects.requireNonNull(identity); text(sourceFingerprint); text(fingerprint); Objects.requireNonNull(mesh); Objects.requireNonNull(plan);
            Objects.requireNonNull(execution); Objects.requireNonNull(reconstruction);
            if (!identity.hostFingerprint().equals(mesh.context().hostFingerprint()))
                throw new IllegalArgumentException("Parent shared identity differs from its physical host");
        }
        public static Parent of(NaturalSparseParentPlan.Result parent) {
            parent.requireComplete();
            return new Parent(parent.identity(), parent.sourceFingerprint(), parent.fingerprint(), parent.mesh(), parent.plan(), parent.evolution(), parent.reconstruction());
        }
    }
    /** The entire actual port export is delivered once. No caller-selected
     * quantity, renamed source account or partial allocation is accepted. */
    public record Route(String portId, String receivingNodeId) {
        public Route { text(portId); text(receivingNodeId); }
    }
    public record Limits(long maximumWork, int maximumRoutes, SparseFinalHydrology.Limits water) {
        public Limits {
            if (maximumWork < 1 || maximumRoutes < 1) throw new IllegalArgumentException("Missing transfer allowance");
            Objects.requireNonNull(water);
        }
    }
    public enum Reason {
        NONE, WORK_EXHAUSTED, FOREIGN_CONTEXT, OVERLAPPING_SUPPORT, UNSUPPORTED_HISTORY,
        INVALID_ROUTE, UNASSIGNED_EXPORT, DONOR_UNKNOWN, RECEIVER_UNKNOWN,
        RECEIVER_EXPORT, BACKWATER_UNRESOLVED, NONFINITE_OR_UNBALANCED
    }
    public record Transfer(String portId, String receivingNodeId, String sourceAccountId,
                           String sourceWaterFingerprint, String receivingParentFingerprint,
                           double cubicMetres, double downstreamDatumYMetres) { }
    public record Ledger(double retainedInputCubicMetres, double internalTransferCubicMetres,
                         double finalStorageCubicMetres, double residualCubicMetres) { }
    public record Outcome(Optional<Program> program, Reason reason, String detail, long workConsumed) {
        public Outcome { Objects.requireNonNull(program); Objects.requireNonNull(reason); Objects.requireNonNull(detail); }
        public boolean complete() { return program.isPresent(); }
        public Program requireComplete() {
            return program.orElseThrow(() -> new IllegalStateException("UNKNOWN water transfer: " + reason + ": " + detail));
        }
    }
    /** Detached outputs only: no parent meshes, evolution histories or scratch. */
    public static final class Program {
        private final SparseFinalHydrology.Result donor, receiver;
        private final List<Transfer> transfers;
        private final Ledger ledger;
        private final String fingerprint, sharedIdentityFingerprint, sourceFingerprint;
        private Program(NaturalSparseParentPlan.Identity identity, String sourceFingerprint,
                        SparseFinalHydrology.Result donor, SparseFinalHydrology.Result receiver,
                        List<Transfer> transfers, Ledger ledger) {
            this.donor = donor; this.receiver = receiver; this.transfers = List.copyOf(transfers); this.ledger = ledger;
            sharedIdentityFingerprint = identity.fingerprint(); this.sourceFingerprint = sourceFingerprint;
            fingerprint = NaturalDigests.digest(VERSION, sharedIdentityFingerprint, sourceFingerprint,
                    donor.fingerprint(), receiver.fingerprint(), transfers.toString(), ledger.toString());
        }
        public String fingerprint() { return fingerprint; }
        public String sharedIdentityFingerprint() { return sharedIdentityFingerprint; }
        public String sourceFingerprint() { return sourceFingerprint; }
        public SparseFinalHydrology.Result donor() { return donor; }
        public SparseFinalHydrology.Result receiver() { return receiver; }
        public List<Transfer> transfers() { return transfers; }
        public Ledger ledger() { return ledger; }
        public boolean publicationAuthorized() { return false; }
        public boolean streamDischargeJustified() { return false; }
    }

    public static Outcome compile(Parent donor, List<SparseFinalHydrology.BoundarySupport> donorBoundary,
                                  Parent receiver, List<SparseFinalHydrology.BoundarySupport> receiverBoundary,
                                  List<Route> routes, Limits limits) {
        Objects.requireNonNull(donor); Objects.requireNonNull(receiver); Objects.requireNonNull(donorBoundary);
        Objects.requireNonNull(receiverBoundary); Objects.requireNonNull(routes); Objects.requireNonNull(limits);
        var work = new Work(limits.maximumWork());
        try {
            work.consume(1);
            long inventory = (long) routes.size() + donorBoundary.size() + receiverBoundary.size()
                    + donor.mesh().nodes().size() + receiver.mesh().nodes().size()
                    + donor.mesh().ports().size() + receiver.mesh().ports().size()
                    + donor.reconstruction().triangles().size() + receiver.reconstruction().triangles().size();
            work.requireAvailable(inventory);
            var wl = limits.water();
            if (routes.size() > limits.maximumRoutes() || donor.mesh().nodes().size() > wl.maximumNodes()
                    || receiver.mesh().nodes().size() > wl.maximumNodes()
                    || donor.reconstruction().triangles().size() > wl.maximumTriangles()
                    || receiver.reconstruction().triangles().size() > wl.maximumTriangles())
                throw halt(Reason.WORK_EXHAUSTED, "Geometry/routes exceed limits before input ownership");
            work.consume(inventory);
            if (!donor.identity().equals(receiver.identity()) || !donor.sourceFingerprint().equals(receiver.sourceFingerprint())
                    || !donor.mesh().context().stageId().equals(receiver.mesh().context().stageId())
                    || !donor.mesh().context().world().equals(receiver.mesh().context().world())
                    || !sameEvolution(donor.plan(), receiver.plan()))
                throw halt(Reason.FOREIGN_CONTEXT, "Transfer requires the same physical context and executed epoch/model plan");
            requireIndependentHistory(donor); requireIndependentHistory(receiver);
            if (donor.fingerprint().equals(receiver.fingerprint()) || !bounds(donor).disjoint(bounds(receiver)))
                throw halt(Reason.OVERLAPPING_SUPPORT, "Disjoint finite control-area supports cannot be established by AABB separation");
            donorBoundary = List.copyOf(donorBoundary); receiverBoundary = List.copyOf(receiverBoundary);
            var byPort = new TreeMap<String, SparseLandscapeEvolution.BoundaryPort>();
            for (var port : donor.mesh().ports()) byPort.put(port.id(), port);
            var receiverNodes = new TreeMap<String, SparseLandscapeEvolution.Node>();
            for (var node : receiver.mesh().nodes()) receiverNodes.put(node.id(), node);
            var byRoute = new TreeMap<String, Route>();
            double minimumDatum = Double.POSITIVE_INFINITY;
            for (var route : routes) {
                work.consume(1);
                if (byRoute.putIfAbsent(route.portId(), route) != null)
                    throw halt(Reason.INVALID_ROUTE, "One physical export cannot be split or spent twice");
                var port = byPort.get(route.portId()); var node = receiverNodes.get(route.receivingNodeId());
                if (port == null || node == null || port.mode() != SparseLandscapeEvolution.BoundaryMode.SUPPORTED
                        || !port.allowWaterExport() || !port.outside().equals(node.endpoint())
                        || port.externalSurfaceYMetres() != receiver.execution().node(node.id()).surfaceYMetres())
                    throw halt(Reason.INVALID_ROUTE, "Port endpoint/datum must equal the actual receiving final-bed node");
                minimumDatum = Math.min(minimumDatum, port.externalSurfaceYMetres());
            }
            var source = solve(donor, donorBoundary, List.of(), limits, work);
            if (source.status() != SparseFinalHydrology.Status.COMPLETE)
                throw halt(Reason.DONOR_UNKNOWN, source.reason() + ": " + source.detail());
            var receipts = new ArrayList<SparseFinalHydrology.WaterReceipt>();
            var transfers = new ArrayList<Transfer>();
            double transferred = 0;
            for (var export : source.exports()) {
                work.consume(1); var route = byRoute.get(export.portId());
                if (route == null) throw halt(Reason.UNASSIGNED_EXPORT, "Missing receiver for actual export " + export.portId());
                if (!Double.isFinite(export.cubicMetres()) || export.cubicMetres() <= 0)
                    throw halt(Reason.NONFINITE_OR_UNBALANCED, "Nonpositive/nonfinite actual export");
                String account = "final-transfer/" + NaturalDigests.digest(VERSION, source.fingerprint(), export.portId());
                // Match the canonical source-port sum order even with several
                // exports; digest ordering must not change FP accumulation.
                receipts.add(new SparseFinalHydrology.WaterReceipt("final-transfer/" + export.portId(), account, receiver.fingerprint(),
                        receiver.reconstruction().finalField().fingerprint(), source.fingerprint(), route.receivingNodeId(),
                        export.cubicMetres(), export.cubicMetres(), "Whole actual finite export; " + export.supportEvidence()));
                transfers.add(new Transfer(export.portId(), route.receivingNodeId(), account, source.fingerprint(), receiver.fingerprint(),
                        export.cubicMetres(), export.downstreamDatumYMetres()));
                transferred += export.cubicMetres();
            }
            var sink = solve(receiver, receiverBoundary, receipts, limits, work);
            if (sink.status() != SparseFinalHydrology.Status.COMPLETE)
                throw halt(Reason.RECEIVER_UNKNOWN, sink.reason() + ": " + sink.detail());
            requireInterfaces(donor, donorBoundary, receiver, byRoute, work);
            if (!sink.exports().isEmpty()) throw halt(Reason.RECEIVER_EXPORT, "Receiver is not a terminal sink; enlarge the physical component");
            if (!byRoute.isEmpty()) requireNoBackwater(receiver, sink, minimumDatum, wl, work);
            double input = source.ledger().retainedFiniteVolumeInputCubicMetres() + sink.ledger().retainedFiniteVolumeInputCubicMetres();
            double storage = source.ledger().continuousTriangleStorageCubicMetres() + sink.ledger().continuousTriangleStorageCubicMetres();
            double residual = input - storage;
            double tolerance = wl.relativeVolumeTolerance() * (Math.max(1, source.ledger().retainedFiniteVolumeInputCubicMetres())
                    + Math.max(1, sink.ledger().retainedFiniteVolumeInputCubicMetres() + transferred));
            if (!Double.isFinite(input) || !Double.isFinite(storage) || !Double.isFinite(transferred) || !Double.isFinite(residual)
                    || source.ledger().finalExportCubicMetres() != transferred || sink.ledger().newReceiptInputCubicMetres() != transferred
                    || Math.abs(residual) > tolerance)
                throw halt(Reason.NONFINITE_OR_UNBALANCED, "Component inventory fails exact internal transfer/original solve tolerances");
            PlanningCancellation.checkpoint();
            return new Outcome(Optional.of(new Program(donor.identity(), donor.sourceFingerprint(), source, sink,
                    transfers, new Ledger(input, transferred, storage, residual))),
                    Reason.NONE, "Finite terminal transfer only; historical/natural/transient/native obligations remain separate", work.used);
        } catch (Halt stopped) {
            return new Outcome(Optional.empty(), stopped.reason, stopped.getMessage(), work.used);
        }
    }

    private static void requireIndependentHistory(Parent parent) {
        var e = parent.execution();
        if (e.status() != SparseLandscapeEvolution.Status.COMPLETE
                || !e.sourceFingerprint().equals(parent.mesh().fingerprint())
                || e.continuationWaterBalance().initialStoredCubicMetres() != 0
                || e.waterBalance().boundaryInflowCubicMetres() != 0 || e.waterBalance().outletExportCubicMetres() != 0)
            throw halt(Reason.UNSUPPORTED_HISTORY, "This transfer version admits independent rainfall histories with no inherited/imported/exported water");
    }
    private static boolean sameEvolution(SparseLandscapeEvolution.Plan a, SparseLandscapeEvolution.Plan b) {
        var x = a.limits(); var y = b.limits();
        // Region-specific remaining-work reservations are not physical epochs.
        return a.epochs().equals(b.epochs()) && x.maximumNodes() == y.maximumNodes() && x.maximumEdges() == y.maximumEdges()
                && x.maximumSteps() == y.maximumSteps() && x.maximumStepYears() == y.maximumStepYears()
                && x.minimumStepYears() == y.minimumStepYears() && x.cflFraction() == y.cflFraction()
                && x.relativeBalanceTolerance() == y.relativeBalanceTolerance();
    }
    private static SparseFinalHydrology.Result solve(Parent parent, List<SparseFinalHydrology.BoundarySupport> boundary,
                                                      List<SparseFinalHydrology.WaterReceipt> receipts, Limits limits, Work work) {
        work.requireAvailable(1); var w = limits.water();
        var allowance = new SparseFinalHydrology.Limits(w.maximumNodes(), w.maximumTriangles(), Math.min(w.maximumWork(), work.limit - work.used),
                w.maximumHeadIterations(), w.relativeVolumeTolerance(), w.maximumHeadMetres());
        var result = SparseFinalHydrology.solveBound(parent.fingerprint(), parent.mesh(), parent.plan(), parent.execution(),
                parent.reconstruction(), receipts, boundary, allowance);
        work.consume(result.workConsumed()); return result;
    }
    private static void requireNoBackwater(Parent parent, SparseFinalHydrology.Result water, double datum,
                                            SparseFinalHydrology.Limits limits, Work work) {
        // Use a storage lower bound, not the approximate bisection head alone.
        // Raising ANY present lake to datum requires at least this much water
        // in its already-wet triangles. Compare against ALL receiver input:
        // conservative for multiple basins, without guessing head-error metres.
        double input = water.ledger().retainedFiniteVolumeInputCubicMetres() + water.ledger().newReceiptInputCubicMetres();
        double margin = limits.relativeVolumeTolerance() * Math.max(1, input);
        var triangles = new TreeMap<String, SparseHistoryReconstruction.Triangle>();
        for (var triangle : parent.reconstruction().triangles()) { work.consume(1); triangles.put(triangle.id(), triangle); }
        var capacity = new TreeMap<String, Double>();
        for (var wet : water.wetTriangles()) {
            work.consume(1); var t = triangles.get(wet.triangleId());
            double volume = SparseFinalHydrology.triangleWaterVolume(point(parent.execution().node(t.a())),
                    point(parent.execution().node(t.b())), point(parent.execution().node(t.c())), datum);
            capacity.merge(wet.lakeId(), volume, Double::sum);
        }
        for (var lake : water.lakes()) {
            work.consume(1); double lowerBound = capacity.getOrDefault(lake.id(), 0.0);
            if (!(lake.surfaceYMetres() < datum) || !Double.isFinite(lowerBound) || !(lowerBound - input > margin))
                throw halt(Reason.BACKWATER_UNRESOLVED, "Insufficient receiver storage margin below actual port datum; joint backwater solve required");
        }
    }
    private static SparseFinalHydrology.Point point(SparseLandscapeEvolution.NodeState n) {
        return new SparseFinalHydrology.Point(n.xMetres(), n.zMetres(), n.surfaceYMetres());
    }
    private record Position(double x, double z) implements Comparable<Position> {
        Position { if (x == 0) x = 0; if (z == 0) z = 0; }
        static Position of(SparseLandscapeEvolution.NodeState n) { return new Position(n.xMetres(), n.zMetres()); }
        @Override public int compareTo(Position other) {
            int c = Double.compare(x, other.x); return c == 0 ? Double.compare(z, other.z) : c;
        }
    }
    private record InterfaceEdge(Position a, Position b) implements Comparable<InterfaceEdge> {
        InterfaceEdge { if (a.compareTo(b) > 0) { var swap = a; a = b; b = swap; } }
        static InterfaceEdge of(SparseLandscapeEvolution.NodeState a, SparseLandscapeEvolution.NodeState b) {
            return new InterfaceEdge(Position.of(a), Position.of(b));
        }
        @Override public int compareTo(InterfaceEdge other) {
            int c = a.compareTo(other.a); return c == 0 ? b.compareTo(other.b) : c;
        }
    }
    private static final class Face {
        final SparseLandscapeEvolution.NodeState a, b, opposite;
        int incidence = 1;
        Face(SparseLandscapeEvolution.NodeState a, SparseLandscapeEvolution.NodeState b, SparseLandscapeEvolution.NodeState opposite) {
            if (Position.of(a).compareTo(Position.of(b)) > 0) { var swap = a; a = b; b = swap; }
            this.a = a; this.b = b; this.opposite = opposite;
        }
    }
    private static void requireInterfaces(Parent donor, List<SparseFinalHydrology.BoundarySupport> boundary,
                                          Parent receiver, TreeMap<String, Route> routes, Work work) {
        // Both solves have already verified their frozen bindings. An exact
        // shared edge plus its receiving opposite vertex supplies a continuous
        // downhill PL path, rather than a fictitious off-support conduit.
        var faces = new TreeMap<InterfaceEdge, Face>();
        for (var t : receiver.reconstruction().triangles()) {
            work.consume(6);
            var a = receiver.execution().node(t.a()); var b = receiver.execution().node(t.b()); var c = receiver.execution().node(t.c());
            addFace(faces, a, b, c); addFace(faces, b, c, a); addFace(faces, c, a, b);
        }
        var matched = new java.util.TreeSet<String>();
        for (var support : boundary) {
            work.consume(1);
            if (support.kind() != SparseFinalHydrology.BoundaryKind.SUPPORTED_OUTLET) continue;
            var route = routes.get(support.portId());
            if (route == null) continue; // An actual unassigned export was rejected before receiver solve.
            var a = donor.execution().node(support.a()); var b = donor.execution().node(support.b());
            var key = InterfaceEdge.of(a, b); var face = faces.get(key);
            if (Position.of(a).compareTo(Position.of(b)) > 0) { var swap = a; a = b; b = swap; }
            if (face == null || face.incidence != 1 || !face.opposite.id().equals(route.receivingNodeId())
                    || a.surfaceYMetres() != face.a.surfaceYMetres() || b.surfaceYMetres() != face.b.surfaceYMetres()
                    || !(face.opposite.surfaceYMetres() < Math.min(a.surfaceYMetres(), b.surfaceYMetres())))
                throw halt(Reason.INVALID_ROUTE, "Outlet requires an exact shared exterior edge, continuous final bed and directly downhill receiving triangle");
            matched.add(route.portId());
        }
        if (!matched.containsAll(routes.keySet()))
            throw halt(Reason.INVALID_ROUTE, "Every declared route must have an actual shared supported exterior edge");
    }
    private static void addFace(TreeMap<InterfaceEdge, Face> faces, SparseLandscapeEvolution.NodeState a,
                                 SparseLandscapeEvolution.NodeState b, SparseLandscapeEvolution.NodeState c) {
        var face = new Face(a, b, c); var previous = faces.putIfAbsent(InterfaceEdge.of(a, b), face);
        if (previous != null) previous.incidence++;
    }
    private record Bounds(double minX, double minZ, double maxX, double maxZ) {
        boolean disjoint(Bounds other) {
            return maxX <= other.minX || other.maxX <= minX || maxZ <= other.minZ || other.maxZ <= minZ;
        }
    }
    private static Bounds bounds(Parent parent) {
        double minX = Double.POSITIVE_INFINITY, minZ = minX, maxX = Double.NEGATIVE_INFINITY, maxZ = maxX;
        for (var n : parent.mesh().nodes()) {
            minX = Math.min(minX, n.xMetres()); minZ = Math.min(minZ, n.zMetres());
            maxX = Math.max(maxX, n.xMetres()); maxZ = Math.max(maxZ, n.zMetres());
        }
        return new Bounds(minX, minZ, maxX, maxZ);
    }
    private static final class Work {
        final long limit; long used;
        Work(long limit) { this.limit = limit; }
        void requireAvailable(long amount) {
            PlanningCancellation.checkpoint();
            if (amount < 0 || amount > limit - used) throw halt(Reason.WORK_EXHAUSTED, "Fixed final-transfer allowance exhausted");
        }
        void consume(long amount) { requireAvailable(amount); used += amount; }
    }
    private static final class Halt extends RuntimeException {
        private static final long serialVersionUID = 1L;
        final Reason reason;
        Halt(Reason reason, String detail) { super(detail); this.reason = reason; }
    }
    private static Halt halt(Reason reason, String detail) { return new Halt(reason, detail); }
    private static void text(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing transfer identity");
    }
}
