package com.geolab.worldgen.natural;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Independent finite-inventory tests; no native/world or channel-flow claim. */
public final class SparseReservoirContinuationTest {
    private static int checks;
    private static final SparseFinalHydrology.Limits HYDROLOGY =
            new SparseFinalHydrology.Limits(2_000, 4_000, 2_000_000, 96, 1e-10, 100);
    private static final SparseReservoirContinuation.Limits LIMITS =
            new SparseReservoirContinuation.Limits(HYDROLOGY, 16, 32, 100_000, 1_000_000, 4_000_000);

    private SparseReservoirContinuationTest() { }

    public static void main(String[] args) {
        fillHoldFillSpillAndHold();
        exactEvidenceAndImmutableBranches();
        actualDryBedDeposition();
        changedBedMergedFootprintRefusal();
        unknownBoundariesAndTiedSaddle();
        finiteBudgets();
        existingExecutionWaterIsNotNewStock();
        oldStaticSolveUnchanged();
        replayAcrossStepsAndRenamedReceipts();
        System.out.println("SPARSE_RESERVOIR_CONTINUATION_TEST_OK checks=" + checks
                + " exact_pl_storage=true dry_executed_beds=true stream_discharge=false"
                + " landscape_flow_coupled=false native_world_approved=false game_tested=false");
    }

    private static void fillHoldFillSpillAndHold() {
        var f = SparseFinalHydrologyTest.square(0, 0, 4, 0, 0, true);
        var boundary = outletBoundary(f);
        var first = complete(first(f, List.of(receipt(f, "fill-one", .25)), boundary, 1, LIMITS));
        close(first.stepLedger().priorStoredCubicMetres(), 0, "initially no reservoir stock");
        close(first.cumulativeLedger().storedCubicMetres(), .25, "first finite input stored");
        var held = complete(step(first, f, List.of(), boundary, 2, LIMITS));
        close(held.stepLedger().priorStoredCubicMetres(), .25, "hold carries only current stock");
        close(held.stepLedger().deliveredCubicMetres(), 0, "hold adds no input");
        close(held.cumulativeLedger().storedCubicMetres(), .25, "no-input hold preserves volume");
        close(held.water().lakes().get(0).surfaceYMetres(), first.water().lakes().get(0).surfaceYMetres(),
                "same bed and stock preserve head");
        var second = complete(step(held, f, List.of(receipt(f, "fill-two", .25)), boundary, 1, LIMITS));
        close(second.cumulativeLedger().deliveredCubicMetres(), .5, "additional fill counted once");
        close(second.cumulativeLedger().storedCubicMetres(), .5, "second fill stored");
        check(second.water().lakes().get(0).surfaceYMetres() > first.water().lakes().get(0).surfaceYMetres(),
                "finite additional fill raises the actual head");
        double capacity = totalVolume(f, 4);
        var spilled = complete(step(second, f, List.of(receipt(f, "spill", capacity + 3 - .5)), boundary, 2, LIMITS));
        close(spilled.stepLedger().priorStoredCubicMetres(), .5, "spill step carries the preceding half cubic metre");
        close(spilled.cumulativeLedger().storedCubicMetres(), capacity, "unique actual outlet limits PL storage");
        close(spilled.cumulativeLedger().exportedCubicMetres(), 3, "only finite surplus leaves");
        close(spilled.water().lakes().get(0).surfaceYMetres(), 4, "spill head equals geometric sill");
        close(spilled.intervalMeanExportByPortCubicMetresPerYear().get("port/v/0/0"), 1.5,
                "export divided by interval is explicitly m3/year");
        close(spilled.cumulativeExportByPortCubicMetres().get("port/v/0/0"), 3, "port cumulative export");
        check(!spilled.streamDischargeJustified() && !spilled.landscapeFlowCoupled()
                && !spilled.publicationAuthorized() && !spilled.water().nativeBlockQuantizationPerformed(),
                "interval mean is not channel discharge, coupling, quantization or publication authority");
        var afterSpill = complete(step(spilled, f, List.of(), boundary, 5, LIMITS));
        close(afterSpill.stepLedger().deliveredCubicMetres(), 0, "post-spill hold has no delivered stock");
        close(afterSpill.stepLedger().exportedCubicMetres(), 0, "old export cannot be exported again");
        close(afterSpill.cumulativeLedger().storedCubicMetres(), capacity, "retained stock not repeatedly credited");
        close(afterSpill.cumulativeLedger().exportedCubicMetres(), 3, "cumulative old export remains exactly once");
        check(afterSpill.intervalMeanExportByPortCubicMetresPerYear().isEmpty(), "no fresh export means no interval mean");
        check(afterSpill.previousFingerprint().equals(spilled.fingerprint()), "exact preceding reservoir identity retained");
        close(afterSpill.cumulativeLedger().residualCubicMetres(), 0, "full fill/hold/spill history closes");
    }

    private static void exactEvidenceAndImmutableBranches() {
        var f = SparseFinalHydrologyTest.square(0, 0, 4, 0, 0, false);
        var walls = SparseFinalHydrologyTest.walls(f, 20);
        var previous = complete(first(f, List.of(receipt(f, "original", .5)), walls, 1, LIMITS));
        String fingerprint = previous.fingerprint(), water = previous.water().fingerprint();
        var ledger = previous.cumulativeLedger();
        var foreignParent = SparseReservoirContinuation.step(previous, "foreign-parent", f.mesh(), f.plan(), f.execution(),
                f.frozen(), List.of(), walls, 1, LIMITS);
        hydraulicUnknown(foreignParent, SparseFinalHydrology.UnknownReason.FOREIGN_EVIDENCE);
        var other = SparseFinalHydrologyTest.square(0, 0, 5, 0, 0, false);
        unknown(SparseReservoirContinuation.step(previous, f.id(), other.mesh(), other.plan(), other.execution(),
                other.frozen(), List.of(), walls, 1, LIMITS), SparseReservoirContinuation.Reason.FOREIGN_BED);
        hydraulicUnknown(SparseReservoirContinuation.step(previous, f.id(), f.mesh(), f.plan(), f.execution(),
                other.frozen(), List.of(), walls, 1, LIMITS), SparseFinalHydrology.UnknownReason.FOREIGN_EVIDENCE);
        var changedBoundary = new ArrayList<>(walls);
        var original = changedBoundary.remove(0);
        changedBoundary.add(new SparseFinalHydrology.BoundarySupport(original.a(), original.b(), f.id(),
                "foreign-geometry", original.kind(), original.containedThroughHeadMetres(), original.portId(), "Wrong bed"));
        hydraulicUnknown(step(previous, f, List.of(), changedBoundary, 1, LIMITS), SparseFinalHydrology.UnknownReason.FOREIGN_EVIDENCE);
        var alternatePlan = dryPlan("unrelated-execution", false);
        var unrelated = SparseLandscapeEvolution.evolve(f.mesh(), alternatePlan);
        unrelated.requireComplete();
        var unrelatedFrozen = SparseHistoryReconstruction.freeze(f.mesh(), alternatePlan, unrelated, f.frozen().triangles());
        unknown(SparseReservoirContinuation.step(previous, f.id(), f.mesh(), alternatePlan, unrelated,
                unrelatedFrozen, List.of(), walls, 1, LIMITS), SparseReservoirContinuation.Reason.FOREIGN_BED);
        check(previous.fingerprint().equals(fingerprint) && previous.water().fingerprint().equals(water)
                && previous.cumulativeLedger().equals(ledger), "failed branches leave prior state exactly immutable");
        var successfulBranch = complete(step(previous, f, List.of(), walls, 1, LIMITS));
        close(successfulBranch.cumulativeLedger().storedCubicMetres(), .5, "valid branch remains usable after failures");
        rejectsMutation(() -> previous.cumulativeExportByPortCubicMetres().put("forged", 1.0), "port inventory immutable");
    }

    private static void replayAcrossStepsAndRenamedReceipts() {
        var f = SparseFinalHydrologyTest.square(0, 0, 4, 0, 0, false);
        var original = receipt(f, "source-once", .5); var walls = SparseFinalHydrologyTest.walls(f, 20);
        var previous = complete(first(f, List.of(original), walls, 1, LIMITS));
        unknown(step(previous, f, List.of(original), walls, 1, LIMITS), SparseReservoirContinuation.Reason.REPLAYED_SOURCE);
        var fullyRenamed = new SparseFinalHydrology.WaterReceipt("fully-renamed-receipt", "fully-renamed-account", f.id(),
                f.frozen().finalField().fingerprint(), original.sourceExecutionFingerprint(), "c/0/0", .5, .5,
                "Same consumed process event with both receipt and account renamed");
        unknown(first(f, List.of(original, fullyRenamed), walls, 1, LIMITS), SparseReservoirContinuation.Reason.REPLAYED_SOURCE);
        unknown(step(previous, f, List.of(fullyRenamed), walls, 1, LIMITS), SparseReservoirContinuation.Reason.REPLAYED_SOURCE);
        var renamed = new SparseFinalHydrology.WaterReceipt("new-receipt-name", original.sourceAccountId(), f.id(),
                f.frozen().finalField().fingerprint(), "independent-looking-renamed-process", "c/0/0", .5, .5, "Renamed consumed account");
        unknown(step(previous, f, List.of(renamed), walls, 1, LIMITS), SparseReservoirContinuation.Reason.REPLAYED_SOURCE);
        var reusedId = new SparseFinalHydrology.WaterReceipt(original.id(), "new-account", f.id(),
                f.frozen().finalField().fingerprint(), "new-process", "c/0/0", .5, .5, "Renamed account with old receipt ID");
        unknown(step(previous, f, List.of(reusedId), walls, 1, LIMITS), SparseReservoirContinuation.Reason.REPLAYED_SOURCE);
        for (String source : List.of(previous.fingerprint(), previous.water().fingerprint(), previous.executionFingerprint(),
                previous.checkpointFingerprint())) {
            var replay = new SparseFinalHydrology.WaterReceipt("history-replay", "history-replay-account", f.id(),
                    f.frozen().finalField().fingerprint(), source, "c/0/0", .5, .5, "Already retained/exported history is not a source");
            unknown(step(previous, f, List.of(replay), walls, 1, LIMITS), SparseReservoirContinuation.Reason.REPLAYED_SOURCE);
        }
        close(previous.cumulativeLedger().deliveredCubicMetres(), .5, "replays do not mutate delivered ledger");
    }

    private static void actualDryBedDeposition() {
        var original = SparseFinalHydrologyTest.square(0, 0, 4, 0, 0, false);
        var nodes = new ArrayList<SparseLandscapeEvolution.Node>();
        for (var n : original.mesh().nodes()) nodes.add(new SparseLandscapeEvolution.Node(n.id(), n.xMetres(), n.zMetres(),
                n.areaSquareMetres(), n.bedrockYMetres(), n.id().equals("v/0/0") ? 1 : 0, n.porosity(), 0, 0,
                new SparseLandscapeEvolution.Parameters(.2, 0, 0, 0)));
        var mesh = new SparseLandscapeEvolution.Mesh(original.mesh().context(), nodes, original.mesh().edges(),
                original.mesh().boundaryNodeIds(), original.mesh().ports(), original.mesh().disjointAreaEvidence(), true,
                original.mesh().completeBoundaryEvidence());
        var initialPlan = dryPlan("dry-inherited-sediment", false);
        var initialExecution = SparseLandscapeEvolution.evolve(mesh, initialPlan); initialExecution.requireComplete();
        var initialFrozen = SparseHistoryReconstruction.freeze(mesh, initialPlan, initialExecution, original.frozen().triangles());
        var before = new SparseFinalHydrologyTest.Fixture("actual-dry-prefix", mesh, initialPlan, initialExecution, initialFrozen);
        var previous = complete(first(before, List.of(receipt(before, "before-deposition", .5)),
                SparseFinalHydrologyTest.walls(before, 20), 1, LIMITS));
        var diffusion = dryPlan("actual-dry-diffusion", true);
        var checkpoint = initialExecution.checkpoint();
        var execution = SparseLandscapeEvolution.evolve(mesh, checkpoint, checkpoint.fingerprint(), diffusion);
        execution.requireComplete();
        check(execution.previousCheckpoint().fingerprint().equals(checkpoint.fingerprint()), "new bed has the exact executed prefix");
        check(execution.solidBalance().hillslopeTransferredCubicMetres() > 0, "actual dry diffusion transfers finite solid");
        check(execution.node("c/0/0").surfaceYMetres() > initialExecution.node("c/0/0").surfaceYMetres(),
                "executed deposition raises the real basin bed");
        var frozen = SparseHistoryReconstruction.freeze(mesh, diffusion, execution, original.frozen().triangles());
        var after = new SparseFinalHydrologyTest.Fixture("actual-dry-deposited-bed", mesh, diffusion, execution, frozen);
        var next = complete(step(previous, after, List.of(), SparseFinalHydrologyTest.walls(after, 20), 1, LIMITS));
        close(next.cumulativeLedger().storedCubicMetres(), .5, "actual bed update carries only the original finite water");
        check(!next.geometryFingerprint().equals(previous.geometryFingerprint()), "changed executed bed invalidates old geometry identity");
        check(Math.abs(next.water().sample(1, 1).depthMetres() - previous.water().sample(1, 1).depthMetres()) > 1e-5,
                "depth responds to actual sediment deposition, not a preserved water template");
        hydraulicUnknown(step(previous, after, List.of(), SparseFinalHydrologyTest.walls(before, 20), 1, LIMITS),
                SparseFinalHydrology.UnknownReason.FOREIGN_EVIDENCE);
    }

    private static void unknownBoundariesAndTiedSaddle() {
        var f = SparseFinalHydrologyTest.square(0, 0, 4, 0, 0, false);
        hydraulicUnknown(first(f, List.of(receipt(f, "unclosed", totalVolume(f, 4) + 1)), List.of(), 1, LIMITS),
                SparseFinalHydrology.UnknownReason.BOUNDARY_UNKNOWN);
        var two = SparseFinalHydrologyTest.doubleBowl();
        var atSaddle = SparseFinalHydrologyTest.receipt(two, "tied-saddle", "v/1/0", 1);
        hydraulicUnknown(first(two, List.of(atSaddle), SparseFinalHydrologyTest.walls(two, 20), 1, LIMITS),
                SparseFinalHydrology.UnknownReason.ROUTING_AMBIGUOUS);
    }

    private static void changedBedMergedFootprintRefusal() {
        var original = SparseFinalHydrologyTest.doubleBowl();
        var nodes = new ArrayList<SparseLandscapeEvolution.Node>();
        for (var n : original.mesh().nodes()) nodes.add(new SparseLandscapeEvolution.Node(n.id(), n.xMetres(), n.zMetres(),
                n.areaSquareMetres(), n.bedrockYMetres(), n.id().equals("v/0/0") ? 1 : 0, n.porosity(), 0, 0,
                new SparseLandscapeEvolution.Parameters(.2, 0, 0, 0)));
        var mesh = new SparseLandscapeEvolution.Mesh(original.mesh().context(), nodes, original.mesh().edges(),
                original.mesh().boundaryNodeIds(), original.mesh().ports(), original.mesh().disjointAreaEvidence(), true,
                original.mesh().completeBoundaryEvidence());
        var initialPlan = dryPlan("two-basin-dry-prefix", false);
        var initialExecution = SparseLandscapeEvolution.evolve(mesh, initialPlan); initialExecution.requireComplete();
        var initialFrozen = SparseHistoryReconstruction.freeze(mesh, initialPlan, initialExecution, original.frozen().triangles());
        var before = new SparseFinalHydrologyTest.Fixture("two-basin-before", mesh, initialPlan, initialExecution, initialFrozen);
        var previous = complete(first(before, List.of(receipt(before, "merged-before-bed-change", totalVolume(before, 2) + 1)),
                SparseFinalHydrologyTest.walls(before, 20), 1, LIMITS));
        check(previous.water().lakes().size() == 1 && previous.water().lakes().get(0).surfaceYMetres() > 2,
                "prior finite inventory is an actual merged pool above the shared saddle");
        var plan = dryPlan("two-basin-actual-deposition", true); var checkpoint = initialExecution.checkpoint();
        var execution = SparseLandscapeEvolution.evolve(mesh, checkpoint, checkpoint.fingerprint(), plan);
        execution.requireComplete();
        check(execution.solidBalance().hillslopeTransferredCubicMetres() > 0
                && execution.node("c/0/0").surfaceYMetres() > initialExecution.node("c/0/0").surfaceYMetres(),
                "merged-pool bed update executes real dry deposition instead of replacing the initial shape");
        var frozen = SparseHistoryReconstruction.freeze(mesh, plan, execution, original.frozen().triangles());
        var after = new SparseFinalHydrologyTest.Fixture("two-basin-after", mesh, plan, execution, frozen);
        check(!frozen.finalField().fingerprint().equals(initialFrozen.finalField().fingerprint()), "merged-pool executed bed really changes");
        var refusal = step(previous, after, List.of(), SparseFinalHydrologyTest.walls(after, 20), 1, LIMITS);
        hydraulicUnknown(refusal, SparseFinalHydrology.UnknownReason.ROUTING_AMBIGUOUS);
        check(refusal.detail().contains("Carried pool") || refusal.detail().contains("prior wet footprint"),
                "refusal is carried-footprint remapping, not a fresh tied-stock fixture");
        close(previous.cumulativeLedger().storedCubicMetres(), totalVolume(before, 2) + 1,
                "ambiguous footprint cannot debit or reassign the predecessor pool");
    }

    private static void finiteBudgets() {
        var f = SparseFinalHydrologyTest.square(0, 0, 4, 0, 0, false);
        var walls = SparseFinalHydrologyTest.walls(f, 20);
        var previous = complete(first(f, List.of(receipt(f, "admitted", .5)), walls, 1, LIMITS));
        var budgets = List.of(
                new SparseReservoirContinuation.Limits(HYDROLOGY, 1, 32, 100_000, 1_000_000, 4_000_000),
                new SparseReservoirContinuation.Limits(HYDROLOGY, 16, 32, 1, 1_000_000, 4_000_000),
                new SparseReservoirContinuation.Limits(HYDROLOGY, 16, 32, 100_000, 1, 4_000_000),
                new SparseReservoirContinuation.Limits(HYDROLOGY, 16, 32, 100_000, 1_000_000, 1));
        for (var budget : budgets) unknown(step(previous, f, List.of(), walls, 1, budget), SparseReservoirContinuation.Reason.BUDGET_EXHAUSTED);
        var accounts = new SparseReservoirContinuation.Limits(HYDROLOGY, 16, 1, 100_000, 1_000_000, 4_000_000);
        unknown(step(previous, f, List.of(receipt(f, "over-account-bound", .1)), walls, 1, accounts),
                SparseReservoirContinuation.Reason.BUDGET_EXHAUSTED);
        var hydro = new SparseFinalHydrology.Limits(2_000, 4_000, 1, 96, 1e-10, 100);
        var hydroBudget = new SparseReservoirContinuation.Limits(hydro, 16, 32, 100_000, 1_000_000, 4_000_000);
        hydraulicUnknown(step(previous, f, List.of(), walls, 1, hydroBudget), SparseFinalHydrology.UnknownReason.WORK_EXHAUSTED);
        close(previous.cumulativeLedger().storedCubicMetres(), .5, "budget failures do not consume predecessor");
    }

    private static void existingExecutionWaterIsNotNewStock() {
        var retained = SparseFinalHydrologyTest.square(0, 0, 4, 2.0 / 3, 0, false);
        check(retained.execution().waterBalance().retainedRunoffCubicMetres() > 0, "retained-water fixture actually holds water");
        unknown(first(retained, List.of(), List.of(), 1, LIMITS), SparseReservoirContinuation.Reason.EXECUTION_WATER_PRESENT);
        var source = SparseFinalHydrologyTest.square(0, 0, 0, 2, 0, true);
        var ports = new ArrayList<SparseLandscapeEvolution.BoundaryPort>();
        for (var p : source.mesh().ports()) ports.add(p.allowWaterExport() ? new SparseLandscapeEvolution.BoundaryPort(
                p.id(), p.canonicalContractId(), p.supportEvidence(), p.inside(), p.outside(), p.mode(), -1,
                p.inflowWaterCubicMetresPerSecond(), p.allowWaterExport(), p.allowSolidExport(), p.sourceSolidCubicMetres(),
                p.sourceDeliveryCubicMetresPerYear(), p.exportTransportConcentration()) : p);
        var mesh = new SparseLandscapeEvolution.Mesh(source.mesh().context(), source.mesh().nodes(), source.mesh().edges(),
                source.mesh().boundaryNodeIds(), ports, source.mesh().disjointAreaEvidence(), true, source.mesh().completeBoundaryEvidence());
        var execution = SparseLandscapeEvolution.evolve(mesh, source.plan()); execution.requireComplete();
        var frozen = SparseHistoryReconstruction.freeze(mesh, source.plan(), execution, source.frozen().triangles());
        var exported = new SparseFinalHydrologyTest.Fixture("actually-exported-history", mesh, source.plan(), execution, frozen);
        check(exported.execution().waterBalance().outletExportCubicMetres() > 0, "export fixture actually exports water");
        unknown(first(exported, List.of(), outletBoundary(exported), 1, LIMITS), SparseReservoirContinuation.Reason.EXECUTION_WATER_PRESENT);
    }

    private static void oldStaticSolveUnchanged() {
        var f = SparseFinalHydrologyTest.square(0, 0, 4, 2.0 / 3, 0, false);
        var a = SparseFinalHydrology.solveBound(f.id(), f.mesh(), f.plan(), f.execution(), f.frozen(), List.of(), List.of(), HYDROLOGY);
        var b = SparseFinalHydrology.solveBound(f.id(), f.mesh(), f.plan(), f.execution(), f.frozen(), List.of(), List.of(), HYDROLOGY);
        a.requireComplete(); b.requireComplete();
        close(a.lakes().get(0).surfaceYMetres(), 2, "legacy finite FV stock still inverts to exact PL head");
        close(a.ledger().continuousTriangleStorageCubicMetres(), 2.0 / 3, "legacy stock unchanged");
        check(a.fingerprint().equals(b.fingerprint()), "legacy static solve remains deterministic");
    }

    private static SparseLandscapeEvolution.Plan dryPlan(String id, boolean diffusion) {
        return new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch(id, .5, 0,
                Set.of(diffusion ? SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION : SparseLandscapeEvolution.Process.STREAM_EROSION))),
                new SparseLandscapeEvolution.Limits(2_000, 4_000, 256, 2_000_000, .25, 1e-8, .2, 1e-8));
    }

    private static List<SparseFinalHydrology.BoundarySupport> outletBoundary(SparseFinalHydrologyTest.Fixture f) {
        return SparseFinalHydrologyTest.supportedBoundary(f,
                List.of(SparseFinalHydrologyTest.outlet(f, "v/0/0", "v/1/0", "port/v/0/0")), 20);
    }
    private static SparseFinalHydrology.WaterReceipt receipt(SparseFinalHydrologyTest.Fixture f, String id, double amount) {
        return SparseFinalHydrologyTest.receipt(f, id, "c/0/0", amount);
    }
    private static SparseReservoirContinuation.Outcome first(SparseFinalHydrologyTest.Fixture f,
            List<SparseFinalHydrology.WaterReceipt> receipts, List<SparseFinalHydrology.BoundarySupport> boundary,
            double years, SparseReservoirContinuation.Limits limits) {
        return SparseReservoirContinuation.first(f.id(), f.mesh(), f.plan(), f.execution(), f.frozen(), receipts, boundary, years, limits);
    }
    private static SparseReservoirContinuation.Outcome step(SparseReservoirContinuation.State previous, SparseFinalHydrologyTest.Fixture f,
            List<SparseFinalHydrology.WaterReceipt> receipts, List<SparseFinalHydrology.BoundarySupport> boundary,
            double years, SparseReservoirContinuation.Limits limits) {
        return SparseReservoirContinuation.step(previous, f.id(), f.mesh(), f.plan(), f.execution(), f.frozen(), receipts, boundary, years, limits);
    }
    private static double totalVolume(SparseFinalHydrologyTest.Fixture f, double head) {
        double sum = 0;
        for (var t : f.frozen().triangles()) sum += SparseFinalHydrology.triangleWaterVolume(point(f, t.a()), point(f, t.b()), point(f, t.c()), head);
        return sum;
    }
    private static SparseFinalHydrology.Point point(SparseFinalHydrologyTest.Fixture f, String id) {
        var n = f.execution().node(id); return new SparseFinalHydrology.Point(n.xMetres(), n.zMetres(), n.surfaceYMetres());
    }
    private static SparseReservoirContinuation.State complete(SparseReservoirContinuation.Outcome outcome) {
        check(outcome.state().isPresent() && outcome.reason() == SparseReservoirContinuation.Reason.NONE,
                "Expected COMPLETE, got " + outcome.reason() + ": " + outcome.detail());
        var state = outcome.requireComplete();
        close(state.stepLedger().residualCubicMetres(), 0, "step mass closure");
        close(state.cumulativeLedger().residualCubicMetres(), 0, "cumulative mass closure");
        return state;
    }
    private static void unknown(SparseReservoirContinuation.Outcome outcome, SparseReservoirContinuation.Reason reason) {
        check(outcome.state().isEmpty() && outcome.reason() == reason, "Expected " + reason + ", got " + outcome.reason() + ": " + outcome.detail());
        rejects(outcome::requireComplete, "UNKNOWN continuation cannot mint a state");
    }
    private static void hydraulicUnknown(SparseReservoirContinuation.Outcome outcome, SparseFinalHydrology.UnknownReason reason) {
        unknown(outcome, SparseReservoirContinuation.Reason.HYDROLOGY_UNKNOWN);
        check(outcome.hydraulicResult().isPresent() && outcome.hydraulicResult().get().reason() == reason,
                "Expected hydraulic " + reason + ", got " + outcome.detail());
        rejects(() -> outcome.hydraulicResult().orElseThrow().ledger(), "UNKNOWN shared solve has no authoritative partial ledger");
    }
    private static void close(double actual, double expected, String message) {
        check(Math.abs(actual - expected) <= 2e-8 * Math.max(1, Math.abs(expected)), message + ": " + actual + " != " + expected);
    }
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    private static void rejects(Runnable action, String message) {
        checks++; try { action.run(); throw new AssertionError(message); } catch (IllegalArgumentException | IllegalStateException expected) { }
    }
    private static void rejectsMutation(Runnable action, String message) {
        checks++; try { action.run(); throw new AssertionError(message); } catch (UnsupportedOperationException expected) { }
    }
}
