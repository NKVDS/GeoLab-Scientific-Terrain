package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.List;
import static com.geolab.worldgen.v5.S2SpatialSnowSourceHistory.*;

/** Artificial inputs exercise accounting only; they are not calibrated alpine observations. */
public final class S2SpatialSnowSourceHistoryTest {
    private static int checks;
    private static final Endpoint A = Endpoint.cell(-1, 0), B = Endpoint.cell(1, 0);
    private static final Endpoint EDGE = Endpoint.boundary();

    public static void main(String[] args) {
        var seasons = List.of(epoch("winter", -5, 1, 0), epoch("summer", 2, 0, .1));
        var cells = List.of(cell(A, 0, 10, seasons), cell(B, 0, 10, seasons));
        var events = List.of(event("wind", "winter", Kind.WIND_RELOCATION, A, B, 40),
                event("slide", "winter", Kind.AVALANCHE_RELOCATION, B, A, 10),
                event("gravity", "winter", Kind.GRAVITATIONAL_RELOCATION, A, B, 2),
                event("import", "winter", Kind.BOUNDARY_INPUT, EDGE, A, 5),
                event("export", "winter", Kind.BOUNDARY_OUTPUT, B, EDGE, 7));
        var p = plan(cells, events, 13);
        var result = complete(p);
        check(result.operations() == 13, "two visits per cell-epoch plus transfers");
        var baseline = S2SpatialSeasonalSnowIceHistory.evaluate(p.climatePlan(), () -> false);
        check(result.climateSpatialFingerprint().equals(baseline.fingerprint()), "exact climate and seed identity");
        check(result.cells().get(0).gridX() == -1, "canonical support order");
        near(result.cells().get(0).epochs().get(0).finalSnowWater(), 73);
        near(result.cells().get(1).epochs().get(0).finalSnowWater(), 125);
        near(result.cells().get(0).epochs().get(1).finalSnowWater(), 53);
        near(result.cells().get(1).epochs().get(1).finalSnowWater(), 105);
        near(result.events().get(0).donorSnowBefore(), 100);
        near(result.events().get(0).donorSnowAfter(), 60);
        near(result.events().get(0).receiverSnowBefore(), 100);
        near(result.events().get(0).receiverSnowAfter(), 140);
        near(result.totals().get(0).internalInput(), 52);
        near(result.totals().get(0).internalOutput(), 52);
        near(result.totals().get(0).boundaryInput(), 5);
        near(result.totals().get(0).boundaryOutput(), 7);
        audit(result, .9);
        check(result.equals(complete(p)), "deterministic retry");
        check(result.equals(complete(plan(List.of(cells.get(1), cells.get(0)), events, 13))), "cell order invariant");
        check(result.fingerprint().matches("[0-9a-f]{64}"), "SHA-256 output");
        check(!result.fingerprint().equals(complete(plan(cells, events, 14)).fingerprint()), "budget bound");
        var seeded = new S2SpatialSeasonalSnowIceHistory.Plan(74, 10, 900, 1000, cells, 4);
        check(!result.fingerprint().equals(complete(new Plan(seeded, events, 13)).fingerprint()), "seed bound");
        var reordered = List.of(events.get(1), events.get(0), events.get(2), events.get(3), events.get(4));
        var reorderedResult = complete(plan(cells, reordered, 13));
        near(reorderedResult.totals().get(0).finalSnowWater(), result.totals().get(0).finalSnowWater());
        check(!result.fingerprint().equals(reorderedResult.fingerprint()), "ordered transfer identity");
        var changedEvidence = new ArrayList<>(events);
        var original = events.get(0);
        changedEvidence.set(0, new Event(original.id(), original.epochId(), original.stage(), original.kind(),
                original.donor(), original.receiver(), original.snowWaterCubicMetres(), "other evidence"));
        check(!result.fingerprint().equals(complete(plan(cells, changedEvidence, 13)).fingerprint()), "event evidence bound");

        // A transfer can shelter ice from a melt request which exhausted snow in the baseline.
        var warm = List.of(epoch("warm", 2, 0, .1), epoch("warm2", 2, 0, .1));
        var warmCells = List.of(cell(A, 0, 100, warm), cell(B, 0, 100, warm));
        var incoming = List.of(event("in", "warm", Kind.BOUNDARY_INPUT, EDGE, A, 30),
                event("pass", "warm", Kind.WIND_RELOCATION, A, B, 10));
        var protectedIce = complete(plan(warmCells, incoming, 10));
        var warmBaseline = S2SpatialSeasonalSnowIceHistory.evaluate(plan(warmCells, incoming, 10).climatePlan(), () -> false);
        near(protectedIce.cells().get(0).epochs().get(0).meltedIce(), 0);
        near(protectedIce.cells().get(0).epochs().get(0).meltedSnowWater(), 20);
        near(protectedIce.cells().get(1).epochs().get(0).meltedIce(), 10 / .9);
        near(protectedIce.cells().get(1).epochs().get(1).initialIce(), 100 - 10 / .9);
        check(protectedIce.cells().get(0).epochs().get(0).finalIce()
                > warmBaseline.cells().get(0).history().steps().get(0).finalIce(), "baseline final stock not reused");
        audit(protectedIce, .9);
        failed(plan(warmCells, List.of(incoming.get(1), incoming.get(0)), 10), Status.REJECTED);
        var noEvents = complete(plan(warmCells, List.of(), 8));
        for (int c = 0; c < 2; c++) for (int e = 0; e < 2; e++) {
            var actual = noEvents.cells().get(c).epochs().get(e);
            var expected = warmBaseline.cells().get(c).history().steps().get(e);
            near(actual.finalSnowWater(), expected.finalSnowWater());
            near(actual.finalIce(), expected.finalIce()); near(actual.meltWater(), expected.meltWater());
        }
        var rain = List.of(epoch("rain", 5, 1, 1));
        var wet = complete(plan(List.of(cell(A, 3, 2, rain)), List.of(), 2));
        var wetStep = wet.cells().get(0).epochs().get(0);
        near(wetStep.rainWater(), 100); near(wetStep.directSnowfallWater(), 0);
        near(wetStep.meltedSnowWater(), 3); near(wetStep.meltedIce(), 2);
        near(wetStep.meltWater(), 4.8); near(wetStep.liquidOutflowWater(), 104.8);
        near(wetStep.finalSnowWater(), 0); near(wetStep.finalIce(), 0); audit(wet, .9);
        var equalDensity = plan(List.of(cell(A, 0, 2, rain)), List.of(), 2);
        var waterIce = new S2SpatialSeasonalSnowIceHistory.Plan(73, 10, 1000, 1000,
                equalDensity.climatePlan().cells(), 1);
        near(complete(new Plan(waterIce, List.of(), 2)).cells().get(0).epochs().get(0).meltWater(), 2);

        failed(plan(cells, events, 11), Status.WORK_BUDGET);
        failed(new Plan(p.climatePlan(), events, 0), Status.REJECTED);
        failed(new Plan(p.climatePlan(), events, MAXIMUM_OPERATIONS + 1), Status.REJECTED);
        failed(new Plan(null, events, 12), Status.REJECTED);
        failed(new Plan(p.climatePlan(), null, 12), Status.REJECTED);
        failed((Plan) null, Status.REJECTED);
        failure(evaluate(p, null), Status.REJECTED);
        var climateBudget = new S2SpatialSeasonalSnowIceHistory.Plan(73, 10, 900, 1000, cells, 3);
        failed(new Plan(climateBudget, events, 12), Status.WORK_BUDGET);
        for (Kind kind : Kind.values()) {
            Endpoint from = kind == Kind.BOUNDARY_INPUT ? EDGE : A;
            Endpoint to = kind == Kind.BOUNDARY_OUTPUT ? EDGE : B;
            for (double bad : new double[] {-1, 0, Double.NaN, Double.POSITIVE_INFINITY})
                failed(plan(cells, List.of(event("bad", "winter", kind, from, to, bad)), 9), Status.REJECTED);
        }
        for (Kind kind : List.of(Kind.WIND_RELOCATION, Kind.AVALANCHE_RELOCATION, Kind.GRAVITATIONAL_RELOCATION)) {
            failed(plan(cells, List.of(event("bad", "winter", kind, EDGE, B, 1)), 9), Status.REJECTED);
            failed(plan(cells, List.of(event("bad", "winter", kind, A, EDGE, 1)), 9), Status.REJECTED);
        }
        failed(plan(cells, List.of(event("bad", "winter", Kind.BOUNDARY_INPUT, A, B, 1)), 9), Status.REJECTED);
        failed(plan(cells, List.of(event("bad", "winter", Kind.BOUNDARY_OUTPUT, A, B, 1)), 9), Status.REJECTED);
        failed(plan(cells, List.of(event("bad", "winter", Kind.WIND_RELOCATION, A, A, 1)), 9), Status.REJECTED);
        failed(plan(cells, List.of(event("bad", "winter", Kind.WIND_RELOCATION, A, Endpoint.cell(9, 9), 1)), 9), Status.REJECTED);
        failed(plan(cells, List.of(event("bad", "unknown", Kind.WIND_RELOCATION, A, B, 1)), 9), Status.REJECTED);
        failed(plan(cells, List.of(event("bad", "winter", Kind.WIND_RELOCATION, A, B, 101)), 9), Status.REJECTED);
        failed(plan(cells, List.of(event("bad", "winter", Kind.BOUNDARY_INPUT,
                new Endpoint(EndpointKind.DOMAIN_BOUNDARY, 1, 0), B, 1)), 9), Status.REJECTED);
        failed(plan(cells, List.of(event("bad", "winter", Kind.BOUNDARY_INPUT, EDGE, EDGE, 1)), 9), Status.REJECTED);
        failed(plan(cells, List.of(events.get(0), events.get(0)), 10), Status.REJECTED);
        failed(plan(cells, List.of(event("late", "summer", Kind.WIND_RELOCATION, A, B, 1), events.get(0)), 10), Status.REJECTED);
        failed(plan(cells, List.of(new Event("bad", "winter", null, Kind.WIND_RELOCATION, A, B, 1, "test")), 9), Status.REJECTED);
        failed(plan(cells, List.of(new Event("bad", "winter", Stage.AFTER_SNOWFALL_BEFORE_MELT, null, A, B, 1, "test")), 9), Status.REJECTED);
        failed(plan(cells, List.of(event(" ", "winter", Kind.WIND_RELOCATION, A, B, 1)), 9), Status.REJECTED);
        var nullEvents = new ArrayList<Event>(); nullEvents.add(null);
        failed(plan(cells, nullEvents, 9), Status.REJECTED);
        var enormous = List.of(epoch("huge", -5, 0, 0));
        failed(plan(List.of(cell(A, Double.MAX_VALUE, 0, enormous)),
                List.of(event("overflow", "huge", Kind.BOUNDARY_INPUT, EDGE, A, Double.MAX_VALUE)), 3), Status.REJECTED);

        failure(evaluate(p, () -> true), Status.CANCELLED);
        int[] climatePolls = {0};
        S2SpatialSeasonalSnowIceHistory.evaluate(p.climatePlan(), () -> { climatePolls[0]++; return false; });
        int[] polls = {0};
        failure(evaluate(p, () -> ++polls[0] > climatePolls[0] + 20), Status.CANCELLED);
        check(polls[0] > climatePolls[0] + 20, "cancelled during own work");
        Thread.currentThread().interrupt();
        try { failure(evaluate(p, () -> false), Status.CANCELLED); check(Thread.currentThread().isInterrupted(), "interrupt retained"); }
        finally { Thread.interrupted(); }
        check(result.equals(complete(p)), "retry after refusals and cancellation");
        immutable(() -> result.cells().clear()); immutable(() -> result.cells().get(0).epochs().clear());
        immutable(() -> result.events().clear()); immutable(() -> result.totals().clear());
        var mutable = new ArrayList<>(events); var copiedPlan = plan(cells, mutable, 13); mutable.clear();
        check(result.equals(complete(copiedPlan)), "defensive input event snapshot");
        System.out.println("S2SpatialSnowSourceHistoryTest passed: " + checks + " checks");
    }

    private static void audit(Result result, double ratio) {
        for (var cell : result.cells()) {
            double priorSnow = -1, priorIce = -1;
            for (var step : cell.epochs()) {
                if (priorSnow >= 0) { near(step.initialSnowWater(), priorSnow); near(step.initialIce(), priorIce); }
                near(step.initialSnowWater() + step.directSnowfallWater() + step.internalInput() + step.boundaryInput(),
                        step.finalSnowWater() + step.meltedSnowWater() + step.internalOutput() + step.boundaryOutput());
                near(step.initialIce(), step.finalIce() + step.meltedIce());
                near(step.meltWater(), step.meltedSnowWater() + step.meltedIce() * ratio);
                near(step.precipitationWater(), step.directSnowfallWater() + step.rainWater());
                near(step.initialSnowWater() + step.initialIce() * ratio + step.precipitationWater()
                                + step.internalInput() + step.boundaryInput(),
                        step.finalSnowWater() + step.finalIce() * ratio + step.liquidOutflowWater()
                                + step.internalOutput() + step.boundaryOutput());
                near(step.waterResidual(), 0); priorSnow = step.finalSnowWater(); priorIce = step.finalIce();
            }
        }
        for (int e = 0; e < result.totals().size(); e++) {
            var total = result.totals().get(e); double snow = 0, ice = 0, liquid = 0;
            for (var cell : result.cells()) { var step = cell.epochs().get(e);
                snow += step.finalSnowWater(); ice += step.finalIce(); liquid += step.liquidOutflowWater(); }
            near(total.finalSnowWater(), snow); near(total.finalIce(), ice); near(total.liquidOutflowWater(), liquid);
            near(total.internalInput(), total.internalOutput());
            near(total.initialSnowWater() + total.initialIce() * ratio + total.precipitationWater() + total.boundaryInput(),
                    total.finalSnowWater() + total.finalIce() * ratio + total.liquidOutflowWater() + total.boundaryOutput());
            near(total.waterResidual(), 0);
        }
    }
    private static S2SeasonalSnowIceHistory.Epoch epoch(String id, double temp, double precipitation, double melt) {
        return new S2SeasonalSnowIceHistory.Epoch(id, 1, 5000, temp, 0, 0, precipitation, 0, 2, 0, melt, false, "artificial forcing");
    }
    private static S2SpatialSeasonalSnowIceHistory.Cell cell(Endpoint key, double snow, double ice,
            List<S2SeasonalSnowIceHistory.Epoch> epochs) {
        return new S2SpatialSeasonalSnowIceHistory.Cell(key.gridX(), key.gridZ(), snow, ice, "declared stock", epochs);
    }
    private static Event event(String id, String epoch, Kind kind, Endpoint from, Endpoint to, double volume) {
        return new Event(id, epoch, Stage.AFTER_SNOWFALL_BEFORE_MELT, kind, from, to, volume, "artificial transfer");
    }
    private static Plan plan(List<S2SpatialSeasonalSnowIceHistory.Cell> cells, List<Event> events, long budget) {
        return new Plan(new S2SpatialSeasonalSnowIceHistory.Plan(73, 10, 900, 1000, cells,
                (long) cells.size() * cells.get(0).epochs().size()), events, budget);
    }
    private static Result complete(Plan plan) { var result = evaluate(plan, () -> false); check(result.status() == Status.COMPLETE, "complete: " + result.status()); return result; }
    private static void failed(Plan plan, Status status) { failure(evaluate(plan, () -> false), status); }
    private static void failure(Result result, Status status) {
        check(result.status() == status, "status: " + result.status() + " expected " + status);
        check(result.cells().isEmpty() && result.events().isEmpty() && result.totals().isEmpty()
                && result.fingerprint() == null && result.climateSpatialFingerprint() == null && result.operations() == 0, "atomic failure");
    }
    private static void immutable(Runnable mutation) { try { mutation.run(); throw new AssertionError("mutable"); } catch (UnsupportedOperationException expected) { checks++; } }
    private static void near(double actual, double expected) { check(Double.isFinite(actual) && Math.abs(actual - expected) <= 1e-9 * Math.max(1, Math.abs(expected)), actual + " != " + expected); }
    private static void check(boolean condition, String message) { checks++; if (!condition) throw new AssertionError(message); }
}
