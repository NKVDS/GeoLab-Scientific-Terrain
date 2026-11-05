package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.List;
import static com.geolab.worldgen.v5.S2TransportedSnowLayerHistory.*;
import com.geolab.worldgen.v5.S2SpatialSnowSourceHistory.Endpoint;
import com.geolab.worldgen.v5.S2SpatialSnowSourceHistory.Event;
import com.geolab.worldgen.v5.S2SpatialSnowSourceHistory.Kind;
import com.geolab.worldgen.v5.S2SpatialSnowSourceHistory.Stage;

/** Artificial mass-accounting examples; no physical layer order or snow-age inference. */
public final class S2TransportedSnowLayerHistoryTest {
    private static int checks;

    public static void main(String[] args) {
        var a = Endpoint.cell(0, 0); var b = Endpoint.cell(1, 0); var boundary = Endpoint.boundary();
        var epoch1 = epoch("winter", -5, 1, 0, true);
        var warm = epoch("thaw", 2, 0, .4, true);
        var cold = epoch("thaw", -5, 0, 0, true);
        var cells = List.of(cell(a, 100, 0, List.of(epoch1, warm)), cell(b, 0, 100, List.of(epoch1, cold)));
        var events = List.of(
                event("a-to-b", "winter", Kind.WIND_RELOCATION, a, b, 100),
                event("outside", "winter", Kind.BOUNDARY_INPUT, boundary, b, 100),
                event("b-to-a", "winter", Kind.AVALANCHE_RELOCATION, b, a, 60),
                event("export", "thaw", Kind.BOUNDARY_OUTPUT, b, boundary, 60));
        var plan = plan(cells, events, 10_000);
        var result = complete(plan);

        check(result.sourceHistory().equals(S2SpatialSnowSourceHistory.evaluate(plan.sourcePlan(), () -> false)),
                "fresh authoritative source ledger retained");
        check(result.transfers().size() == 4 && result.melts().size() == 1, "compact nonzero receipts");
        check(result.transfers().stream().allMatch(r -> r.accountingConvention().equals(RECEIPT_CONVENTION)),
                "transfer receipts label non-physical convention");
        check(result.melts().get(0).accountingConvention().equals(RECEIPT_CONVENTION),
                "melt receipt labels non-physical convention");

        var first = result.transfers().get(0).provenance();
        check(first.size() == 2, "mixed donor has two origins");
        near(first.get(0).snowWater(), 50); near(first.get(1).snowWater(), 50);
        var multiHop = result.transfers().get(2).provenance();
        near(sum(multiHop), 60);
        near(amount(multiHop, OriginKind.INITIAL_UNKNOWN_AGE, 0, 0), 10);
        near(amount(multiHop, OriginKind.DIRECT_CELL_SNOWFALL, 0, 0), 10);
        near(amount(multiHop, OriginKind.DIRECT_CELL_SNOWFALL, 1, 0), 20);
        near(amount(multiHop, OriginKind.EXTERNAL_BOUNDARY_UNKNOWN_PRIOR_AGE, 1, 0), 20);
        check(multiHop.stream().anyMatch(x -> x.cohort().kind() == OriginKind.INITIAL_UNKNOWN_AGE
                && x.cohort().originGridX() == 0), "multi-hop retains original identity");

        var melted = result.melts().get(0).provenance();
        near(sum(melted), 80);
        near(amount(melted, OriginKind.INITIAL_UNKNOWN_AGE, 0, 0), 30);
        near(amount(melted, OriginKind.DIRECT_CELL_SNOWFALL, 0, 0), 30);
        near(amount(melted, OriginKind.DIRECT_CELL_SNOWFALL, 1, 0), 10);
        near(amount(melted, OriginKind.EXTERNAL_BOUNDARY_UNKNOWN_PRIOR_AGE, 1, 0), 10);
        var external = result.cohorts().stream()
                .filter(c -> c.key().kind() == OriginKind.EXTERNAL_BOUNDARY_UNKNOWN_PRIOR_AGE).findFirst().orElseThrow();
        check(external.key().birthEpochId() == null && external.key().boundaryEventId().equals("outside"),
                "external age remains unknown and event provenance retained");
        check(external.observedAblationSeasonEnds() == 2,
                "observed end count is global once per marked epoch, not per hop");

        double admitted = 0, remaining = 0, totalMelted = 0, exported = 0;
        for (var cohort : result.cohorts()) {
            near(cohort.admittedSnowWater(), cohort.finalSnowWater()
                    + cohort.cumulativeMeltedSnowWater() + cohort.cumulativeExportedSnowWater());
            admitted += cohort.admittedSnowWater(); remaining += cohort.finalSnowWater();
            totalMelted += cohort.cumulativeMeltedSnowWater(); exported += cohort.cumulativeExportedSnowWater();
        }
        near(admitted, 400); near(remaining, 260); near(totalMelted, 80); near(exported, 60);
        near(result.finalStocks().stream().flatMap(c -> c.cohorts().stream()).mapToDouble(CohortAmount::snowWater).sum(), 260);
        for (int i = 0; i < result.finalStocks().size(); i++) {
            var ledgerCell = result.sourceHistory().cells().get(i);
            near(result.finalStocks().get(i).cohorts().stream().mapToDouble(CohortAmount::snowWater).sum(),
                    ledgerCell.epochs().get(1).finalSnowWater());
        }
        near(result.sourceHistory().cells().stream().mapToDouble(c -> c.epochs().get(1).finalIce()).sum(), 100);
        check(result.cohorts().stream().noneMatch(c -> c.initialEvidence().contains("ice")),
                "physical ice is carried only by source authority, never a provenance cohort");
        check(result.equals(complete(plan)), "deterministic result and fingerprint");
        check(result.equals(complete(plan(List.of(cells.get(1), cells.get(0)), events, 10_000))),
                "caller cell order canonicalized");
        check(result.fingerprint().matches("[0-9a-f]{64}"), "SHA-256 fingerprint");
        check(!result.fingerprint().equals(complete(new Plan(plan.sourcePlan(), 10_001)).fingerprint()),
                "own work policy bound into fingerprint");
        immutable(() -> result.transfers().clear()); immutable(() -> result.melts().clear());
        immutable(() -> result.finalStocks().clear()); immutable(() -> result.cohorts().clear());
        immutable(() -> result.transfers().get(0).provenance().clear());

        complete(new Plan(plan.sourcePlan(), result.provenanceOperations()));
        failed(new Plan(plan.sourcePlan(), result.provenanceOperations() - 1), Status.WORK_BUDGET);
        failed(new Plan(plan.sourcePlan(), 0), Status.REJECTED);
        failed(new Plan(null, 100), Status.REJECTED); failed(null, Status.REJECTED);
        failure(evaluate(plan, null), Status.REJECTED); failure(evaluate(plan, () -> true), Status.CANCELLED);
        int[] sourcePolls = {0};
        S2SpatialSnowSourceHistory.evaluate(plan.sourcePlan(), () -> { sourcePolls[0]++; return false; });
        int[] polls = {0};
        failure(evaluate(plan, () -> ++polls[0] > sourcePolls[0] + 8), Status.CANCELLED);
        check(polls[0] > sourcePolls[0] + 8, "cancellation reached provenance replay");
        Thread.currentThread().interrupt();
        try { failure(evaluate(plan, () -> false), Status.CANCELLED); check(Thread.currentThread().isInterrupted(), "interrupt retained"); }
        finally { Thread.interrupted(); }
        check(result.equals(complete(plan)), "atomic retry");

        var reversedEpochs = new ArrayList<>(events);
        reversedEpochs.add(0, reversedEpochs.remove(3));
        failed(plan(cells, reversedEpochs, 10_000), Status.REJECTED);
        var badOrder = List.of(event("premature", "winter", Kind.BOUNDARY_OUTPUT, b, boundary, 250),
                event("late-input", "winter", Kind.BOUNDARY_INPUT, boundary, b, 250));
        failed(plan(cells, badOrder, 10_000), Status.REJECTED);
        System.out.println("S2TransportedSnowLayerHistoryTest passed: " + checks + " checks");
    }

    private static double amount(List<CohortAmount> amounts, OriginKind kind, int x, int z) {
        return amounts.stream().filter(a -> a.cohort().kind() == kind
                && a.cohort().originGridX() == x && a.cohort().originGridZ() == z)
                .mapToDouble(CohortAmount::snowWater).sum();
    }
    private static double sum(List<CohortAmount> amounts) { return amounts.stream().mapToDouble(CohortAmount::snowWater).sum(); }
    private static S2SeasonalSnowIceHistory.Epoch epoch(String id, double temperature,
            double precipitation, double melt, boolean end) {
        return new S2SeasonalSnowIceHistory.Epoch(id, 1, 5000, temperature, 0, 0, precipitation,
                0, 2, 0, melt, end, "public hypothetical forcing");
    }
    private static S2SpatialSeasonalSnowIceHistory.Cell cell(Endpoint endpoint, double snow, double ice,
            List<S2SeasonalSnowIceHistory.Epoch> epochs) {
        return new S2SpatialSeasonalSnowIceHistory.Cell(endpoint.gridX(), endpoint.gridZ(), snow, ice,
                "public declared stock", epochs);
    }
    private static Event event(String id, String epoch, Kind kind, Endpoint donor, Endpoint receiver, double amount) {
        return new Event(id, epoch, Stage.AFTER_SNOWFALL_BEFORE_MELT, kind, donor, receiver, amount, "public declared event");
    }
    private static Plan plan(List<S2SpatialSeasonalSnowIceHistory.Cell> cells, List<Event> events, long budget) {
        return new Plan(new S2SpatialSnowSourceHistory.Plan(new S2SpatialSeasonalSnowIceHistory.Plan(
                73, 10, 900, 1000, cells, (long) cells.size() * cells.get(0).epochs().size()), events, 100), budget);
    }
    private static Result complete(Plan plan) {
        var result = evaluate(plan, () -> false);
        check(result.status() == Status.COMPLETE, "complete: " + result.status() + ", source: "
                + S2SpatialSnowSourceHistory.evaluate(plan.sourcePlan(), () -> false).status());
        return result;
    }
    private static void failed(Plan plan, Status status) { failure(evaluate(plan, () -> false), status); }
    private static void failure(Result result, Status status) {
        check(result.status() == status, "status: " + result.status());
        check(result.sourceHistory() == null && result.transfers().isEmpty() && result.melts().isEmpty()
                && result.finalStocks().isEmpty() && result.cohorts().isEmpty()
                && result.provenanceOperations() == 0 && result.fingerprint() == null, "atomic failure");
    }
    private static void immutable(Runnable mutation) { try { mutation.run(); throw new AssertionError("mutable"); } catch (UnsupportedOperationException expected) { checks++; } }
    private static void near(double actual, double expected) { check(Double.isFinite(actual) && Math.abs(actual - expected) <= 1e-9 * Math.max(1, Math.abs(expected)), actual + " != " + expected); }
    private static void check(boolean condition, String message) { checks++; if (!condition) throw new AssertionError(message); }
}
