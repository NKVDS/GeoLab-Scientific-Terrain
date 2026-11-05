package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.List;
import static com.geolab.worldgen.v5.S2SpatialSnowLayerHistory.*;

/** Artificial seasonal scenarios, not dated snow observations or glacier occurrence evidence. */
public final class S2SpatialSnowLayerHistoryTest {
    private static int checks;

    public static void main(String[] args) {
        var seasons = List.of(epoch("winter1", -5, 1, 0, false), epoch("summer1", 2, 0, .1, true),
                epoch("winter2", -5, 1, 0, false), epoch("summer2", 2, 0, .6, true));
        var a = cell(-2, -1, 10, 20, seasons);
        var b = cell(1, 2, 0, 0, seasons);
        var p = plan(List.of(b, a), 8, 100);
        var result = complete(p);
        var spatial = S2SpatialSeasonalSnowIceHistory.evaluate(p.spatialPlan(), () -> false);
        check(result.spatialFingerprint().equals(spatial.fingerprint()), "original spatial identity retained");
        check(result.totals().equals(spatial.totals()), "original spatial totals retained exactly");
        check(result.cells().get(0).gridX() == -2, "canonical grid ordering");
        var relief = new S2InheritedRelief(73);
        long consumed = 0;
        for (int i = 0; i < result.cells().size(); i++) {
            var report = result.cells().get(i);
            var original = spatial.cells().get(i);
            var input = i == 0 ? a : b;
            near(report.centreX(), (report.gridX() + .5) * 10);
            near(report.centreZ(), (report.gridZ() + .5) * 10);
            near(report.bedElevationMetres(), relief.elevation(report.centreX(), report.centreZ()));
            near(report.areaSquareMetres(), 100);
            check(report.seasonalHistory().equals(original.history()), "exact completed ledger retained");
            check(report.history().seasonalFingerprint().equals(original.history().fingerprint()), "layer ledger linkage");
            var directPlan = new S2SnowLayerHistory.Plan(
                    S2SpatialSeasonalSnowIceHistory.seasonalPlan(p.spatialPlan(), input), 100 - consumed);
            var direct = S2SnowLayerHistory.evaluate(directPlan, () -> false);
            check(report.history().equals(direct), "same cell identity and exact direct layer chronology");
            var receipt = S2SnowLayerHistory.attachValidated(directPlan, original.history(), () -> false);
            consumed += receipt.layerOperations();
            double remaining = 0;
            for (var layer : report.history().layers()) {
                near(layer.initialSnowWater(), layer.finalSnowWater() + layer.cumulativeMeltWater());
                double melted = report.history().epochs().stream().flatMap(e -> e.surfaceMeltByLayer().stream())
                        .filter(m -> m.layerId().equals(layer.id())).mapToDouble(S2SnowLayerHistory.LayerMelt::snowWaterMelted).sum();
                near(melted, layer.cumulativeMeltWater());
                remaining += layer.finalSnowWater();
                check(layer.source() != S2SnowLayerHistory.Source.EPOCH_SNOWFALL
                        || layer.sourceEpochId().startsWith("winter"), "snowfall provenance retained");
            }
            near(remaining, report.seasonalHistory().steps().get(3).finalSnowWater());
            for (int e = 0; e < seasons.size(); e++) {
                var step = report.seasonalHistory().steps().get(e);
                var trace = report.history().epochs().get(e);
                check(trace.epochId().equals(step.epochId()), "epoch correspondence");
                near(trace.initialSnowWater(), step.initialSnowWater());
                near(trace.snowfallWater(), step.snowfallWater());
                near(trace.finalSnowWater(), step.finalSnowWater());
                near(trace.meltedSnowWater(), step.meltedSnowWater());
                near(trace.initialSnowWater() + trace.snowfallWater(), trace.finalSnowWater() + trace.meltedSnowWater());
                near(trace.surfaceMeltByLayer().stream().mapToDouble(S2SnowLayerHistory.LayerMelt::snowWaterMelted).sum(),
                        trace.meltedSnowWater());
            }
        }
        check(consumed == result.layerOperations(), "global budget counts actual per-cell layer operations");
        check(result.layerOperations() > 1, "nontrivial layer work");
        var finalB = result.cells().get(1);
        near(finalB.seasonalHistory().steps().get(3).finalIce(), 0);
        near(finalB.history().layers().get(0).finalSnowWater(), 60);
        check(finalB.history().layers().get(0).ablationSeasonEndsSurvived() == 2, "old layer survives both ends");
        check(finalB.history().epochs().get(3).surfaceMeltByLayer().get(0).layerId().equals("snowfall:winter2"),
                "surface snow melted before older layer");
        check(result.equals(complete(p)), "repeat determinism");
        check(result.equals(complete(plan(List.of(a, b), 8, 100))), "input order invariant");
        check(result.fingerprint().matches("[0-9a-f]{64}"), "SHA-256 fingerprint");
        var changedSeed = complete(new Plan(new S2SpatialSeasonalSnowIceHistory.Plan(74, 10, 900, 1000,
                List.of(a, b), 8), 100));
        check(!result.fingerprint().equals(changedSeed.fingerprint()), "seed bound fingerprint");
        check(!result.fingerprint().equals(complete(plan(List.of(a, b), 8, 101)).fingerprint()),
                "layer budget bound fingerprint");
        var noBoundary = new ArrayList<>(seasons);
        noBoundary.set(3, epoch("summer2", 2, 0, .6, false));
        check(!result.fingerprint().equals(complete(plan(List.of(cell(-2, -1, 10, 20, noBoundary),
                cell(1, 2, 0, 0, noBoundary)), 8, 100)).fingerprint()), "season boundary bound fingerprint");
        complete(plan(List.of(a, b), 8, consumed));
        failed(evaluate(plan(List.of(a, b), 8, consumed - 1), () -> false), Status.WORK_BUDGET);
        failed(evaluate(plan(List.of(a, b), 8, 1), () -> false), Status.WORK_BUDGET);
        failed(evaluate(plan(List.of(a, b), 7, 100), () -> false), Status.WORK_BUDGET);
        failed(evaluate(plan(List.of(a, cell(1, 2, -1, 0, seasons)), 8, 100), () -> false), Status.REJECTED);
        failed(evaluate(plan(List.of(a, a), 8, 100), () -> false), Status.REJECTED);
        failed(evaluate(new Plan(null, 100), () -> false), Status.REJECTED);
        failed(evaluate(null, () -> false), Status.REJECTED);
        failed(evaluate(p, null), Status.REJECTED);
        failed(evaluate(plan(List.of(a, b), 8, 0), () -> false), Status.REJECTED);
        failed(evaluate(plan(List.of(a, b), 8, S2SnowLayerHistory.MAXIMUM_LAYER_OPERATIONS + 1), () -> false), Status.REJECTED);
        failed(evaluate(p, () -> true), Status.CANCELLED);
        int[] spatialPolls = {0};
        S2SpatialSeasonalSnowIceHistory.evaluate(p.spatialPlan(), () -> { spatialPolls[0]++; return false; });
        int[] polls = {0};
        failed(evaluate(p, () -> ++polls[0] > spatialPolls[0] + 6), Status.CANCELLED);
        check(polls[0] > spatialPolls[0] + 6, "cancellation reached layer tracing");
        Thread.currentThread().interrupt();
        try {
            failed(evaluate(p, () -> false), Status.CANCELLED);
            check(Thread.currentThread().isInterrupted(), "interrupt retained");
        } finally { Thread.interrupted(); }
        check(result.equals(complete(p)), "retry after atomic refusal and cancellation");

        var noSnow = List.of(epoch("cold", -5, 0, 0, true));
        var empty = complete(plan(List.of(cell(0, 0, 0, 0, noSnow), cell(1, 0, 0, 0, noSnow)), 2, 1));
        check(empty.layerOperations() == 0, "snow-free cells consume no layer work");
        check(empty.cells().stream().allMatch(c -> c.history().layers().isEmpty()), "snow-free support has no cohorts");
        var oneSnow = List.of(epoch("cold", -5, 1, 0, true));
        var exact = complete(plan(List.of(cell(-1, 0, 0, 0, oneSnow), cell(1, 0, 0, 0, noSnow)), 2, 4));
        check(exact.layerOperations() == 4, "zero budget remainder permits zero-work trailing cell");
        immutable(() -> result.cells().clear());
        immutable(() -> result.totals().clear());
        immutable(() -> result.cells().get(0).history().layers().clear());
        var mutableCells = new ArrayList<>(result.cells());
        var mutableTotals = new ArrayList<>(result.totals());
        var copy = new Result(Status.COMPLETE, result.spatialFingerprint(), mutableCells, mutableTotals,
                result.layerOperations(), result.fingerprint());
        mutableCells.clear(); mutableTotals.clear();
        check(copy.equals(result), "defensive result snapshots");
        System.out.println("S2SpatialSnowLayerHistoryTest passed: " + checks + " checks");
    }

    private static S2SeasonalSnowIceHistory.Epoch epoch(String id, double temperature,
            double precipitation, double melt, boolean end) {
        return new S2SeasonalSnowIceHistory.Epoch(id, 1, 5000, temperature, 0, 0, precipitation,
                0, 2, 0, melt, end, "artificial seasonal forcing");
    }
    private static S2SpatialSeasonalSnowIceHistory.Cell cell(int x, int z, double snow, double ice,
            List<S2SeasonalSnowIceHistory.Epoch> epochs) {
        return new S2SpatialSeasonalSnowIceHistory.Cell(x, z, snow, ice, "declared initial stocks", epochs);
    }
    private static Plan plan(List<S2SpatialSeasonalSnowIceHistory.Cell> cells, long visits, long layerBudget) {
        return new Plan(new S2SpatialSeasonalSnowIceHistory.Plan(73, 10, 900, 1000, cells, visits), layerBudget);
    }
    private static Result complete(Plan plan) {
        var result = evaluate(plan, () -> false);
        check(result.status() == Status.COMPLETE, "expected complete, got " + result.status());
        return result;
    }
    private static void failed(Result result, Status status) {
        check(result.status() == status, "expected " + status + ", got " + result.status());
        check(result.cells().isEmpty() && result.totals().isEmpty(), "atomic report lists");
        check(result.spatialFingerprint() == null && result.fingerprint() == null && result.layerOperations() == 0,
                "atomic identity and work count");
    }
    private static void immutable(Runnable mutation) {
        try { mutation.run(); throw new AssertionError("mutable output"); }
        catch (UnsupportedOperationException expected) { checks++; }
    }
    private static void near(double actual, double expected) {
        check(Double.isFinite(actual) && Math.abs(actual - expected) <= 1e-10 * Math.max(1, Math.abs(expected)),
                "arithmetic " + actual + " != " + expected);
    }
    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
