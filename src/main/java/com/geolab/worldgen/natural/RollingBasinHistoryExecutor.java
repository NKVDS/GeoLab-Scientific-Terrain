package com.geolab.worldgen.natural;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Bounded rolling history facade over {@link SparseLandscapeEvolution}.
 *
 * <p>This type deliberately owns no physical model.  It freezes the supplied
 * boundary authority, executes the existing finite-volume kernel once, and
 * turns its immutable transfers into a stable step ledger.  A ledger with
 * incomplete exterior evidence is UNKNOWN; it is never upgraded by a
 * rectangle, a no-flux spelling, or a fixture-only assumption.
 */
public final class RollingBasinHistoryExecutor {
    public static final String VERSION = "rolling-basin-history-executor-v1";

    public enum Status { COMPLETE, UNKNOWN }
    public enum UnknownReason { NONE, INCOMPLETE_BOUNDARY_AUTHORITY, KERNEL_UNKNOWN, CONSERVATION_FAILURE }

    /** Typed authority for the physical exterior used by every rolling run. */
    public record BoundaryAuthority(String contractId, Set<String> exteriorNodeIds,
                                    String sourceInventoryEvidence, boolean complete) {
        public BoundaryAuthority {
            if (contractId == null || contractId.isBlank()) throw new IllegalArgumentException("Boundary contract is required");
            exteriorNodeIds = Collections.unmodifiableSet(new TreeSet<>(Objects.requireNonNull(exteriorNodeIds)));
            sourceInventoryEvidence = sourceInventoryEvidence == null ? "" : sourceInventoryEvidence;
            if (complete && sourceInventoryEvidence.isBlank()) throw new IllegalArgumentException("Complete authority needs inventory evidence");
        }
    }

    /** One immutable receipt for one accepted kernel step. */
    public record StepReceipt(int step, String epochId, String beforeFingerprint, String afterFingerprint,
                              double executedYears, double importedSolidCubicMetres,
                              double exportedSolidCubicMetres, double rainfallCubicMetres,
                              double boundaryInflowCubicMetres, double waterExportCubicMetres,
                              Map<String, Double> portImports, Map<String, Double> portExports,
                              String accountingEvidence) {
        public StepReceipt {
            if (step < 0 || epochId == null || epochId.isBlank()) throw new IllegalArgumentException("Invalid step receipt identity");
            finite(executedYears, importedSolidCubicMetres, exportedSolidCubicMetres,
                    rainfallCubicMetres, boundaryInflowCubicMetres, waterExportCubicMetres);
            nonnegative(executedYears, importedSolidCubicMetres, exportedSolidCubicMetres,
                    rainfallCubicMetres, boundaryInflowCubicMetres, waterExportCubicMetres);
            portImports = immutable(portImports); portExports = immutable(portExports);
            if (accountingEvidence == null || accountingEvidence.isBlank()) throw new IllegalArgumentException("Receipt accounting evidence is required");
        }
    }

    /** Route ownership is recorded only when the kernel emitted a real transfer. */
    public record TopologyChange(int step, String fromNode, String oldDownstream,
                                 String newDownstream, String evidence) {}
    public record OwnershipChange(int step, String nodeId, String oldOwner,
                                  String newOwner, String evidence) {}

    public static final class Result {
        private final Status status; private final UnknownReason reason; private final String detail;
        private final SparseLandscapeEvolution.Result kernel;
        private final Map<String, String> initialTopology, finalTopology, currentTopology;
        private final List<StepReceipt> receipts;
        private final List<TopologyChange> topologyChanges;
        private final List<OwnershipChange> ownershipChanges;
        private final String fingerprint;
        private Result(Status status, UnknownReason reason, String detail,
                       SparseLandscapeEvolution.Result kernel, Map<String, String> initialTopology,
                       Map<String, String> finalTopology, List<StepReceipt> receipts,
                       List<TopologyChange> topologyChanges, List<OwnershipChange> ownershipChanges) {
            this.status = status; this.reason = reason; this.detail = detail; this.kernel = kernel;
            this.initialTopology = immutable(initialTopology); this.finalTopology = immutable(finalTopology);
            currentTopology = this.finalTopology; this.receipts = List.copyOf(receipts);
            this.topologyChanges = List.copyOf(topologyChanges); this.ownershipChanges = List.copyOf(ownershipChanges);
            fingerprint = NaturalDigests.digest(VERSION, status.name(), reason.name(), detail,
                    kernel == null ? "" : kernel.fingerprint(), this.initialTopology.toString(),
                    this.finalTopology.toString(), this.receipts.toString(), this.topologyChanges.toString(), this.ownershipChanges.toString());
        }
        public Status status() { return status; }
        public UnknownReason unknownReason() { return reason; }
        public String detail() { return detail; }
        public String fingerprint() { return fingerprint; }
        public SparseLandscapeEvolution.Result kernelResult() { return kernel; }
        public Map<String, String> initialTopology() { return initialTopology; }
        public Map<String, String> finalTopology() { return finalTopology; }
        public Map<String, String> currentTopology() { return currentTopology; }
        public List<StepReceipt> receipts() { return receipts; }
        public List<TopologyChange> topologyChanges() { return topologyChanges; }
        public List<OwnershipChange> ownershipChanges() { return ownershipChanges; }
        public void requireComplete() { if (status != Status.COMPLETE) throw new IllegalStateException("UNKNOWN: " + reason + ": " + detail); }
    }

    public static Result execute(SparseLandscapeEvolution.Mesh mesh,
                                 SparseLandscapeEvolution.Plan plan,
                                 BoundaryAuthority authority) {
        Objects.requireNonNull(mesh); Objects.requireNonNull(plan); Objects.requireNonNull(authority);
        if (!authority.complete() || !mesh.completeExteriorSupport()
                || !mesh.context().boundaryContractId().equals(authority.contractId())
                || !mesh.boundaryNodeIds().equals(authority.exteriorNodeIds())
                || mesh.ports().stream().anyMatch(p -> p.mode() == SparseLandscapeEvolution.BoundaryMode.UNKNOWN
                    || !p.canonicalContractId().equals(authority.contractId()) || p.supportEvidence().isBlank())) {
            return new Result(Status.UNKNOWN, UnknownReason.INCOMPLETE_BOUNDARY_AUTHORITY,
                    "Boundary authority does not cover every physical exterior face", null, Map.of(), Map.of(), List.of(), List.of(), List.of());
        }
        SparseLandscapeEvolution.Result kernel = SparseLandscapeEvolution.evolve(mesh, plan);
        // The kernel currently exposes routes only on positive transport
        // receipts.  Do not recreate a route by guessing from elevations:
        // flow also uses face distance and supported exterior ports.
        Map<String, String> initial = unknownTopology(mesh);
        if (kernel.status() != SparseLandscapeEvolution.Status.COMPLETE)
            return new Result(Status.UNKNOWN, UnknownReason.KERNEL_UNKNOWN, kernel.unknownReason() + ": " + kernel.detail(), kernel,
                    initial, unknownTopology(mesh), List.of(), List.of(), List.of());
        List<StepReceipt> receipts = receipts(kernel);
        List<TopologyChange> topology = new ArrayList<>();
        Map<String, String> prior = initial; Map<Integer, Map<String, String>> byStep = routesByStep(mesh, kernel);
        for (var e : byStep.entrySet()) {
            Map<String, String> next = e.getValue();
            for (String node : union(prior.keySet(), next.keySet())) {
                String old = prior.getOrDefault(node, "SINK"), now = next.getOrDefault(node, "SINK");
                if (!old.equals(now)) topology.add(new TopologyChange(e.getKey(), node, old, now, "kernel stream transfer"));
            }
            prior = next;
        }
        Map<String, String> finalTopology = unknownTopology(mesh);
        if (!byStep.isEmpty()) finalTopology.putAll(byStep.get(byStep.keySet().stream().max(Integer::compareTo).orElse(0)));
        for (String node : union(prior.keySet(), finalTopology.keySet())) {
            String old = prior.getOrDefault(node, "SINK"), now = finalTopology.getOrDefault(node, "SINK");
            if (!old.equals(now)) topology.add(new TopologyChange(kernel.acceptedSteps(), node, old, now, "final settled surface"));
        }
        List<OwnershipChange> ownership = new ArrayList<>();
        Map<String, String> owner = new TreeMap<>();
        for (var t : kernel.transfers()) if (t.kind() == SparseLandscapeEvolution.TransferKind.STREAM_TRANSPORT) {
            String before = owner.put(t.fromId(), t.toId());
            if (before != null && !before.equals(t.toId())) ownership.add(new OwnershipChange(t.step(), t.fromId(), before, t.toId(), "stream transport receipt"));
        }
        double residual = Math.abs(kernel.solidBalance().residualCubicMetres()) + Math.abs(kernel.waterBalance().residualCubicMetres());
        double scale = 1 + Math.abs(kernel.solidBalance().initialSedimentCubicMetres()) + Math.abs(kernel.waterBalance().rainfallCubicMetres());
        if (!(residual <= plan.limits().relativeBalanceTolerance() * scale))
            return new Result(Status.UNKNOWN, UnknownReason.CONSERVATION_FAILURE, "Kernel conservation residual exceeds declared tolerance", kernel,
                    initial, finalTopology, receipts, topology, ownership);
        return new Result(Status.COMPLETE, UnknownReason.NONE,
                "Rolling ledger over supported sparse kernel; no publication approval", kernel,
                initial, finalTopology, receipts, topology, ownership);
    }

    private static List<StepReceipt> receipts(SparseLandscapeEvolution.Result r) {
        Map<Integer, MutableReceipt> steps = new TreeMap<>();
        for (var t : r.transfers()) {
            MutableReceipt m = steps.computeIfAbsent(t.step(), k -> new MutableReceipt(k, t.epochId()));
            if (t.kind() == SparseLandscapeEvolution.TransferKind.BOUNDARY_IMPORT) m.imported += t.solidCubicMetres();
            if (t.kind() == SparseLandscapeEvolution.TransferKind.BOUNDARY_EXPORT) { m.exported += t.solidCubicMetres(); m.portExports.merge(t.toId(), t.solidCubicMetres(), Double::sum); }
            if (t.kind() == SparseLandscapeEvolution.TransferKind.BOUNDARY_IMPORT) m.portImports.merge(t.fromId(), t.solidCubicMetres(), Double::sum);
        }
        for (var w : r.waterTransfers()) {
            MutableReceipt m = steps.computeIfAbsent(w.step(), k -> new MutableReceipt(k, w.epochId()));
            if (w.kind() == SparseLandscapeEvolution.WaterTransferKind.BOUNDARY_EXPORT) m.waterExport += w.waterCubicMetres();
            // Stored-release water is a continuation inventory, not a boundary
            // port inflow.  The kernel exposes no independently observed
            // per-step boundary inflow, so this receipt field remains zero.
        }
        double years = r.history().stream().mapToDouble(SparseLandscapeEvolution.EpochHistory::executedYears).sum();
        // Transfers can be absent on an inert step.  Materialise those steps so
        // the ledger still covers the complete physical clock.
        int accepted = r.acceptedSteps();
        for (int i = 0; i < accepted; i++) {
            if (!steps.containsKey(i)) steps.put(i, new MutableReceipt(i, epochForStep(r, i)));
        }
        List<StepReceipt> out = new ArrayList<>();
        for (MutableReceipt m : steps.values()) {
            String before = NaturalDigests.digest(VERSION, r.meshFingerprint(), Integer.toString(m.step));
            String after = NaturalDigests.digest(before, m.toString());
            out.add(new StepReceipt(m.step, m.epoch, before, after, years / Math.max(1, accepted), m.imported, m.exported,
                    r.waterBalance().rainfallCubicMetres() / Math.max(1, accepted), m.boundaryInflow, m.waterExport, m.portImports, m.portExports,
                    "kernel epoch totals partitioned across accepted steps; not independently observed per-step"));
        }
        return out;
    }

    private static String epochForStep(SparseLandscapeEvolution.Result r, int step) {
        int offset = 0;
        for (var h : r.history()) {
            if (step < offset + h.acceptedSteps()) return h.epochId();
            offset += h.acceptedSteps();
        }
        return r.history().isEmpty() ? "history" : r.history().get(r.history().size() - 1).epochId();
    }

    private static Map<Integer, Map<String, String>> routesByStep(SparseLandscapeEvolution.Mesh mesh, SparseLandscapeEvolution.Result r) {
        Map<Integer, Map<String, String>> out = new TreeMap<>();
        for (var t : r.transfers()) if (t.kind() == SparseLandscapeEvolution.TransferKind.STREAM_TRANSPORT)
            out.computeIfAbsent(t.step(), k -> new TreeMap<>()).put(t.fromId(), t.toId());
        return out;
    }

    private static Map<String, String> unknownTopology(SparseLandscapeEvolution.Mesh mesh) {
        Map<String, String> out = new TreeMap<>();
        for (var n : mesh.nodes()) out.put(n.id(), "UNOBSERVED");
        return out;
    }

    private static Set<String> union(Set<String> a, Set<String> b) { var x = new TreeSet<>(a); x.addAll(b); return x; }
    private static <K,V> Map<K,V> immutable(Map<K,V> input) { return Collections.unmodifiableMap(new LinkedHashMap<>(new TreeMap<>(input))); }
    private static void finite(double... values) { for (double v : values) if (!Double.isFinite(v)) throw new IllegalArgumentException("Non-finite receipt"); }
    private static void nonnegative(double... values) { finite(values); for (double v : values) if (v < 0) throw new IllegalArgumentException("Negative receipt"); }
    private static final class MutableReceipt {
        final int step; final String epoch; double imported, exported, boundaryInflow, waterExport;
        final Map<String, Double> portImports = new TreeMap<>(), portExports = new TreeMap<>();
        MutableReceipt(int step, String epoch) { this.step = step; this.epoch = epoch; }
        public String toString() { return step + ":" + epoch + ":" + imported + ":" + exported + ":" + boundaryInflow + ":" + waterExport + portImports + portExports; }
    }
}
