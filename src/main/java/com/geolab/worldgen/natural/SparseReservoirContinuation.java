package com.geolab.worldgen.natural;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** Conservative quasi-static reservoir steps on exact, dry executed beds.
 * This is NOT landscape-flow coupling: no stream discharge, erosion, transient
 * hydraulic or publication authority follows from an interval export average.
 * Branching a state is deterministic, not authority to merge/spend both branches.
 * One independent source execution may supply at most one receipt in an entire
 * lineage, even under renamed receipt IDs/accounts. Split deliveries from one
 * event are deliberately unsupported by this bounded operator.
 */
public final class SparseReservoirContinuation {
    public static final String VERSION = "sparse-finite-reservoir-continuation-v1";
    private SparseReservoirContinuation() { }

    public record Limits(SparseFinalHydrology.Limits hydrology, int maximumSteps,
                         int maximumAccounts, int maximumHistoryEntries,
                         long maximumTextCharacters, long maximumWork) {
        public Limits {
            Objects.requireNonNull(hydrology);
            if (maximumSteps < 1 || maximumAccounts < 1 || maximumHistoryEntries < 1
                    || maximumTextCharacters < 1 || maximumWork < 1)
                throw new IllegalArgumentException("Invalid reservoir continuation budget");
        }
    }
    public enum Reason { NONE, BUDGET_EXHAUSTED, FOREIGN_BED, EXECUTION_WATER_PRESENT,
        REPLAYED_SOURCE, UNSUPPORTED_CONTINUATION, HYDROLOGY_UNKNOWN, NONFINITE_OR_UNBALANCED }
    public record StepLedger(double priorStoredCubicMetres, double deliveredCubicMetres,
                             double storedCubicMetres, double exportedCubicMetres,
                             double residualCubicMetres) { }
    public record CumulativeLedger(double deliveredCubicMetres, double storedCubicMetres,
                                   double exportedCubicMetres, double residualCubicMetres) { }
    public record Outcome(Optional<State> state, Reason reason, String detail, long workConsumed,
                          Optional<SparseFinalHydrology.Result> hydraulicResult) {
        public State requireComplete() {
            return state.orElseThrow(() -> new IllegalStateException("UNKNOWN reservoir: " + reason + ": " + detail));
        }
    }

    /** Only successful solves mint a state; all views and provenance are immutable. */
    public static final class State {
        private final String fingerprint, meshFingerprint, topologyFingerprint, executionFingerprint,
                checkpointFingerprint, previousFingerprint;
        private final SparseFinalHydrology.Result water;
        private final Set<String> receiptIds, sourceAccounts, sourceExecutions, forbiddenSources;
        private final Map<String, Double> cumulativeExportByPort, intervalMeanExportByPort;
        private final StepLedger stepLedger;
        private final CumulativeLedger cumulativeLedger;
        private final int steps;
        private final double intervalYears;
        private State(String mesh, String topology, String execution, String checkpoint, String previous,
                      SparseFinalHydrology.Result water, Set<String> ids, Set<String> accounts, Set<String> executions,
                      Set<String> forbidden, Map<String, Double> exports, Map<String, Double> means,
                      StepLedger step, CumulativeLedger cumulative, int steps, double years) {
            meshFingerprint = mesh; topologyFingerprint = topology; executionFingerprint = execution;
            checkpointFingerprint = checkpoint; previousFingerprint = previous; this.water = water;
            receiptIds = Collections.unmodifiableSet(new TreeSet<>(ids));
            sourceAccounts = Collections.unmodifiableSet(new TreeSet<>(accounts));
            sourceExecutions = Collections.unmodifiableSet(new TreeSet<>(executions));
            cumulativeExportByPort = Collections.unmodifiableMap(new TreeMap<>(exports));
            intervalMeanExportByPort = Collections.unmodifiableMap(new TreeMap<>(means));
            stepLedger = step; cumulativeLedger = cumulative; this.steps = steps; intervalYears = years;
            fingerprint = NaturalDigests.digest(VERSION, mesh, topology, execution, checkpoint, previous,
                    water.fingerprint(), receiptIds.toString(), sourceAccounts.toString(), sourceExecutions.toString(),
                    forbidden.toString(), cumulativeExportByPort.toString(), intervalMeanExportByPort.toString(),
                    step.toString(), cumulative.toString(), Integer.toString(steps), Double.toHexString(years));
            var blocked = new TreeSet<>(forbidden); blocked.add(fingerprint);
            forbiddenSources = Collections.unmodifiableSet(blocked);
        }
        public String fingerprint() { return fingerprint; }
        public String previousFingerprint() { return previousFingerprint; }
        public String executionFingerprint() { return executionFingerprint; }
        public String checkpointFingerprint() { return checkpointFingerprint; }
        public String geometryFingerprint() { return water.finalGeometryFingerprint(); }
        public SparseFinalHydrology.Result water() { return water; }
        public StepLedger stepLedger() { return stepLedger; }
        public CumulativeLedger cumulativeLedger() { return cumulativeLedger; }
        public Map<String, Double> cumulativeExportByPortCubicMetres() { return cumulativeExportByPort; }
        /** Interval diagnostic in m3/year, NOT an instantaneous hydraulic discharge. */
        public Map<String, Double> intervalMeanExportByPortCubicMetresPerYear() { return intervalMeanExportByPort; }
        public double intervalYears() { return intervalYears; }
        public int steps() { return steps; }
        public boolean publicationAuthorized() { return false; }
        public boolean streamDischargeJustified() { return false; }
        public boolean landscapeFlowCoupled() { return false; }
    }

    public static Outcome first(String parentFingerprint, SparseLandscapeEvolution.Mesh mesh,
                                SparseLandscapeEvolution.Plan plan, SparseLandscapeEvolution.Result execution,
                                SparseHistoryReconstruction.Frozen frozen,
                                List<SparseFinalHydrology.WaterReceipt> receipts,
                                List<SparseFinalHydrology.BoundarySupport> boundary,
                                double intervalYears, Limits limits) {
        return execute(null, parentFingerprint, mesh, plan, execution, frozen, receipts, boundary, intervalYears, limits);
    }
    public static Outcome step(State previous, String parentFingerprint, SparseLandscapeEvolution.Mesh mesh,
                               SparseLandscapeEvolution.Plan plan, SparseLandscapeEvolution.Result execution,
                               SparseHistoryReconstruction.Frozen frozen,
                               List<SparseFinalHydrology.WaterReceipt> receipts,
                               List<SparseFinalHydrology.BoundarySupport> boundary,
                               double intervalYears, Limits limits) {
        Objects.requireNonNull(previous);
        return execute(previous, parentFingerprint, mesh, plan, execution, frozen, receipts, boundary, intervalYears, limits);
    }

    private static Outcome execute(State previous, String parent, SparseLandscapeEvolution.Mesh mesh,
                                   SparseLandscapeEvolution.Plan plan, SparseLandscapeEvolution.Result execution,
                                   SparseHistoryReconstruction.Frozen frozen,
                                   List<SparseFinalHydrology.WaterReceipt> receipts,
                                   List<SparseFinalHydrology.BoundarySupport> boundary,
                                   double years, Limits limits) {
        Objects.requireNonNull(limits); var work = new Work(limits.maximumWork());
        SparseFinalHydrology.Result water = null;
        try {
            Objects.requireNonNull(mesh); Objects.requireNonNull(plan); Objects.requireNonNull(execution);
            Objects.requireNonNull(frozen); Objects.requireNonNull(receipts); Objects.requireNonNull(boundary);
            if (parent == null || parent.isBlank() || !Double.isFinite(years) || years <= 0)
                throw new Refusal(Reason.FOREIGN_BED, "Nonempty parent and positive finite interval required");
            int steps = previous == null ? 1 : previous.steps + 1;
            if (steps < 1 || steps > limits.maximumSteps()
                    || mesh.nodes().size() > limits.hydrology().maximumNodes()
                    || frozen.triangles().size() > limits.hydrology().maximumTriangles()
                    || (long) receipts.size() + (previous == null ? 0 : previous.sourceAccounts.size()) > limits.maximumAccounts()
                    || (long) receipts.size() + (previous == null ? 0 : previous.sourceExecutions.size()) > limits.maximumAccounts())
                throw new Refusal(Reason.BUDGET_EXHAUSTED, "Geometry, steps or cumulative account admission exceeded");
            long entries = (long) execution.transfers().size() + execution.waterTransfers().size()
                    + mesh.edges().size() + mesh.routingOnlyEdges().size() + mesh.ports().size()
                    + boundary.size() + plan.epochs().size() + execution.initialNodes().size() + execution.nodes().size()
                    + 3L * receipts.size();
            for (var epoch : execution.history()) {
                work.add(1); entries += 1L + epoch.before().size() + epoch.after().size();
            }
            var priorCheckpoint = execution.previousCheckpoint();
            if (priorCheckpoint != null) entries += (long) priorCheckpoint.stages().size() + priorCheckpoint.nodes().size()
                    + priorCheckpoint.remainingSolidSources().size() + priorCheckpoint.remainingIceSources().size()
                    + priorCheckpoint.originalIceSources().size();
            if (previous != null) entries += (long) previous.forbiddenSources.size() + previous.water.wetTriangles().size()
                    + previous.water.lakes().size() + previous.cumulativeExportByPort.size()
                    + previous.receiptIds.size() + previous.sourceAccounts.size() + previous.sourceExecutions.size();
            if (entries > limits.maximumHistoryEntries())
                throw new Refusal(Reason.BUDGET_EXHAUSTED, "Execution history/continuation memory admission exceeded");
            work.add(entries + mesh.nodes().size() + frozen.triangles().size() + receipts.size());
            var context = mesh.context();
            long characters = textSize(parent, context.parentId(), context.hostFingerprint(), context.stageId(),
                    context.boundaryContractId(), mesh.disjointAreaEvidence(), mesh.completeBoundaryEvidence(),
                    execution.detail(), execution.fingerprint(), execution.sourceFingerprint(), execution.meshFingerprint(),
                    execution.planFingerprint(), frozen.fingerprint(), frozen.initial().fingerprint(), frozen.finalField().fingerprint());
            for (var receipt : receipts) characters += textSize(receipt.id(), receipt.sourceAccountId(), receipt.parentFingerprint(),
                    receipt.finalGeometryFingerprint(), receipt.sourceExecutionFingerprint(), receipt.receivingNodeId(), receipt.evidence());
            for (var support : boundary) characters += textSize(support.a(), support.b(), support.parentFingerprint(),
                    support.finalGeometryFingerprint(), support.portId(), support.evidence());
            for (var node : mesh.nodes()) characters += node.id().length();
            for (var edge : mesh.edges()) characters += textSize(edge.id(), edge.a(), edge.b());
            for (var edge : mesh.routingOnlyEdges()) characters += textSize(edge.id(), edge.a(), edge.b());
            for (String id : mesh.boundaryNodeIds()) characters += id.length();
            for (var triangle : frozen.triangles()) characters += textSize(triangle.id(), triangle.a(), triangle.b(), triangle.c());
            for (var port : mesh.ports()) characters += textSize(port.id(), port.canonicalContractId(), port.supportEvidence(),
                    port.inside().nodeId(), port.outside().nodeId());
            for (var epoch : plan.epochs()) characters += epoch.id().length();
            for (var transfer : execution.transfers()) characters += textSize(transfer.epochId(), transfer.fromId(), transfer.toId());
            for (var transfer : execution.waterTransfers()) characters += textSize(transfer.epochId(), transfer.fromId(), transfer.toId());
            for (var node : execution.initialNodes()) characters += node.id().length();
            for (var node : execution.nodes()) characters += node.id().length();
            for (var epoch : execution.history()) {
                characters += textSize(epoch.epochId(), epoch.beforeFingerprint(), epoch.afterFingerprint());
                for (var node : epoch.before()) characters += node.id().length();
                for (var node : epoch.after()) characters += node.id().length();
            }
            for (String id : execution.remainingSolidSources().keySet()) characters += id.length();
            if (priorCheckpoint != null) {
                characters += textSize(priorCheckpoint.fingerprint(), priorCheckpoint.lastResultFingerprint());
                for (var stage : priorCheckpoint.stages()) characters += textSize(stage.sourceFingerprint(),
                        stage.resultFingerprint(), stage.planFingerprint());
                for (var node : priorCheckpoint.nodes()) characters += node.id().length();
                for (String id : priorCheckpoint.remainingSolidSources().keySet()) characters += id.length();
                for (String id : priorCheckpoint.remainingIceSources().keySet()) characters += id.length();
                for (String id : priorCheckpoint.originalIceSources().keySet()) characters += id.length();
            }
            if (previous != null) {
                for (String s : previous.receiptIds) characters += s.length();
                for (String s : previous.sourceAccounts) characters += s.length();
                for (String s : previous.sourceExecutions) characters += s.length();
                for (String s : previous.forbiddenSources) characters += s.length();
                for (String s : previous.cumulativeExportByPort.keySet()) characters += s.length();
            }
            // Allow the fixed-size digests minted below before retaining new lineage metadata.
            if (characters > limits.maximumTextCharacters() - 1024)
                throw new Refusal(Reason.BUDGET_EXHAUSTED, "Continuation text memory admission exceeded");
            requireDry(execution);
            String meshId = mesh.fingerprint();
            String topology = NaturalDigests.digest(VERSION, meshId, frozen.triangles().toString());
            if (previous != null) {
                if (!meshId.equals(previous.meshFingerprint) || !topology.equals(previous.topologyFingerprint))
                    throw new Refusal(Reason.FOREIGN_BED, "Exact initial mesh/context/domain/topology changed");
                if (!execution.fingerprint().equals(previous.executionFingerprint)
                        && (priorCheckpoint == null || !priorCheckpoint.fingerprint().equals(previous.checkpointFingerprint)))
                    throw new Refusal(Reason.FOREIGN_BED, "Bed is not a direct executed continuation of the previous exact geometry");
            }
            // Legacy checkpoint minting refuses constitutive identities it cannot preserve.
            String checkpoint;
            try { checkpoint = execution.checkpoint().fingerprint(); }
            catch (IllegalArgumentException | IllegalStateException unsupported) {
                throw new Refusal(Reason.UNSUPPORTED_CONTINUATION, unsupported.getMessage());
            }
            var ids = new TreeSet<String>(); var accounts = new TreeSet<String>();
            var sourceExecutions = new TreeSet<String>(); var forbidden = new TreeSet<String>();
            var exported = new TreeMap<String, Double>();
            if (previous != null) {
                ids.addAll(previous.receiptIds); accounts.addAll(previous.sourceAccounts);
                sourceExecutions.addAll(previous.sourceExecutions);
                forbidden.addAll(previous.forbiddenSources); exported.putAll(previous.cumulativeExportByPort);
            }
            forbidden.add(parent); forbidden.add(execution.fingerprint()); forbidden.add(checkpoint);
            for (var receipt : receipts) {
                if (!ids.add(receipt.id()) || !accounts.add(receipt.sourceAccountId())
                        || !sourceExecutions.add(receipt.sourceExecutionFingerprint())
                        || forbidden.contains(receipt.sourceExecutionFingerprint())
                        || forbidden.contains(receipt.sourceAccountId()) || forbidden.contains(receipt.id()))
                    throw new Refusal(Reason.REPLAYED_SOURCE, "Receipt ID/account/source execution already consumed or source is this reservoir's executed/exported history");
            }
            var carried = new TreeMap<String, Double>();
            var pools = new java.util.ArrayList<SparseFinalHydrology.CarriedPool>();
            if (previous != null) for (var lake : previous.water.lakes()) {
                carried.merge(lake.focus().nodeId(), lake.waterCubicMetres(), Double::sum);
                pools.add(new SparseFinalHydrology.CarriedPool(lake.focus().nodeId(), lake.waterCubicMetres(), lake.triangleIds()));
            }
            var h = limits.hydrology();
            var remaining = new SparseFinalHydrology.Limits(h.maximumNodes(), h.maximumTriangles(),
                    Math.min(h.maximumWork(), work.remaining()), h.maximumHeadIterations(), h.relativeVolumeTolerance(), h.maximumHeadMetres());
            water = SparseFinalHydrology.solveBoundCarried(parent, mesh, plan, execution, frozen, receipts, boundary,
                    remaining, carried, pools, previous != null && !previous.geometryFingerprint().equals(frozen.finalField().fingerprint()),
                    previous == null ? VERSION : previous.fingerprint());
            work.add(water.workConsumed());
            if (water.status() != SparseFinalHydrology.Status.COMPLETE)
                throw new Refusal(Reason.HYDROLOGY_UNKNOWN, water.reason() + ": " + water.detail());
            var ledger = water.ledger();
            double old = previous == null ? 0 : previous.cumulativeLedger.storedCubicMetres();
            double delivered = ledger.newReceiptInputCubicMetres(), stored = ledger.continuousTriangleStorageCubicMetres();
            double out = ledger.finalExportCubicMetres();
            double cumulativeDelivered = delivered + (previous == null ? 0 : previous.cumulativeLedger.deliveredCubicMetres());
            double cumulativeExported = out + (previous == null ? 0 : previous.cumulativeLedger.exportedCubicMetres());
            var step = new StepLedger(old, delivered, stored, out, old + delivered - stored - out);
            var cumulative = new CumulativeLedger(cumulativeDelivered, stored, cumulativeExported,
                    cumulativeDelivered - stored - cumulativeExported);
            checkBalance(step.residualCubicMetres(), old + delivered, h.relativeVolumeTolerance());
            checkBalance(cumulative.residualCubicMetres(), cumulativeDelivered, h.relativeVolumeTolerance());
            var means = new TreeMap<String, Double>();
            for (var export : water.exports()) {
                exported.merge(export.portId(), export.cubicMetres(), Double::sum);
                double mean = export.cubicMetres() / years;
                if (!Double.isFinite(mean) || mean <= 0)
                    throw new Refusal(Reason.NONFINITE_OR_UNBALANCED, "Interval mean export is not representable");
                means.put(export.portId(), mean);
            }
            forbidden.add(water.fingerprint());
            var state = new State(meshId, topology, execution.fingerprint(), checkpoint,
                    previous == null ? "" : previous.fingerprint(), water, ids, accounts, sourceExecutions, forbidden,
                    exported, means, step, cumulative, steps, years);
            return new Outcome(Optional.of(state), Reason.NONE,
                    "Finite quasi-static reservoir only; dry bed updates, no landscape-flow coupling or publication approval",
                    work.used, Optional.of(water));
        } catch (Refusal refusal) {
            return new Outcome(Optional.empty(), refusal.reason, refusal.getMessage(), work.used, Optional.ofNullable(water));
        } catch (IllegalArgumentException | IllegalStateException invalid) {
            return new Outcome(Optional.empty(), Reason.FOREIGN_BED, invalid.getMessage(), work.used, Optional.ofNullable(water));
        }
    }

    private static void requireDry(SparseLandscapeEvolution.Result execution) {
        var w = execution.waterBalance(); var continuation = execution.continuationWaterBalance();
        if (w.rainfallCubicMetres() != 0 || w.runoffCubicMetres() != 0 || w.nonRunoffCubicMetres() != 0
                || w.boundaryInflowCubicMetres() != 0 || w.retainedRunoffCubicMetres() != 0
                || w.outletExportCubicMetres() != 0 || w.residualCubicMetres() != 0
                || continuation.initialStoredCubicMetres() != 0 || continuation.releasedStoredCubicMetres() != 0)
            throw new Refusal(Reason.EXECUTION_WATER_PRESENT, "Executed bed already accounts physical water; it cannot fund a second reservoir");
        var previous = execution.previousCheckpoint();
        if (previous != null) {
            var p = previous.waterBalance();
            if (p.initialWaterEquivalentAndSourcesCubicMetres() != 0 || p.surveyedIceWaterEquivalentCubicMetres() != 0
                    || p.precipitationCubicMetres() != 0 || p.boundaryLiquidInflowCubicMetres() != 0
                    || p.nonRunoffCubicMetres() != 0 || p.exportedWaterEquivalentCubicMetres() != 0
                    || p.finalWaterEquivalentAndSourcesCubicMetres() != 0 || p.residualCubicMetres() != 0)
                throw new Refusal(Reason.EXECUTION_WATER_PRESENT, "Bed chronology contains already-accounted water");
        }
        for (var node : execution.nodes()) if (node.retainedRunoffCubicMetres() != 0)
            throw new Refusal(Reason.EXECUTION_WATER_PRESENT, "Bed vertex already carries water");
    }
    private static long textSize(String... values) {
        long count = 0; for (String value : values) count += value.length(); return count;
    }
    private static void checkBalance(double residual, double scale, double tolerance) {
        if (!Double.isFinite(residual) || !Double.isFinite(scale) || Math.abs(residual) > tolerance * Math.max(1, scale))
            throw new Refusal(Reason.NONFINITE_OR_UNBALANCED, "Reservoir step/cumulative finite stock does not close");
    }
    private static final class Refusal extends RuntimeException {
        final Reason reason;
        Refusal(Reason reason, String detail) { super(detail); this.reason = reason; }
    }
    private static final class Work {
        final long maximum; long used;
        Work(long maximum) { this.maximum = maximum; }
        void add(long count) {
            PlanningCancellation.checkpoint();
            if (count < 0 || count > maximum - used)
                throw new Refusal(Reason.BUDGET_EXHAUSTED, "Reservoir continuation work exhausted");
            used += count;
        }
        long remaining() {
            if (used >= maximum) throw new Refusal(Reason.BUDGET_EXHAUSTED, "No work remains for shared hydrology");
            return maximum - used;
        }
    }
}
