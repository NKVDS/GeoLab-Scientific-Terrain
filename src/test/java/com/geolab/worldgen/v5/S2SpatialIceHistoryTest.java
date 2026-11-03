package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Artificial interval climate arithmetic only; not calibrated climate or glacier acceptance. */
public final class S2SpatialIceHistoryTest {
    private static int checks;
    private static final long SEED = 91827;

    public static void main(String[] args) {
        var a = cell(-2, -1, 10, List.of(epoch("cold", 2, 500, -5, .9, .1),
                epoch("warm", 1, 500, 3, .2, .1)));
        var b = cell(1, 2, 20, List.of(epoch("cold", 2, 600, -4, .45, .2),
                epoch("warm", 1, 600, 4, .1, 1)));
        var plan = plan(List.of(a, b), 4);
        var result = complete(plan);
        check(result.cells().size() == 2 && result.totals().size() == 2, "two cells and two epochs");
        check(result.cells().get(0).gridX() == -2, "canonical cell order");
        var relief = new S2InheritedRelief(SEED);
        for (var report : result.cells()) {
            near(report.centreX(), (report.gridX() + .5) * 10, "global lattice x midpoint");
            near(report.centreZ(), (report.gridZ() + .5) * 10, "global lattice z midpoint");
            near(report.areaSquareMetres(), 100, "square metre area");
            near(report.bedElevationMetres(), relief.elevation(report.centreX(), report.centreZ()),
                    "actual inherited seed bed sampled at midpoint");
        }
        near(result.cells().get(0).centreX(), -15, "negative grid x midpoint");
        near(result.cells().get(0).centreZ(), -5, "negative grid z midpoint");
        double[][] initial = {{10, 210}, {20, 120}};
        double[][] accumulation = {{200, 0}, {100, 0}};
        double[][] requested = {{0, 100. / 3}, {0, 4000. / 9}};
        double[][] melted = {{0, 100. / 3}, {0, 120}};
        double[][] rain = {{0, 20}, {0, 10}};
        double[][] finalIce = {{210, 530. / 3}, {120, 0}};
        for (int c = 0; c < 2; c++) {
            var steps = result.cells().get(c).history().steps();
            for (int e = 0; e < 2; e++) {
                var step = steps.get(e);
                near(step.initialIce(), initial[c][e], "independent initial stock");
                near(step.accumulatedIce(), accumulation[c][e], "independent cold accumulation");
                near(step.requestedMeltIce(), requested[c][e], "independent interval melt demand");
                near(step.meltedIce(), melted[c][e], "finite melt limited by cell stock");
                near(step.rainWater(), rain[c][e], "rain cubic metres");
                near(step.finalIce(), finalIce[c][e], "independent final stock");
                near(step.accumulatedIce() * 900, step.snowWater() * 1000, "snow density mass units");
                near(step.meltedIce() * 900, step.meltWater() * 1000, "melt density mass units");
                near(step.iceResidual(), 0, "cell ice conservation");
                near(step.waterResidual(), 0, "cell water conservation");
            }
        }
        for (int e = 0; e < 2; e++) {
            var total = result.totals().get(e);
            check(total.epochId().equals(e == 0 ? "cold" : "warm"), "chronological total id");
            near(total.durationYears(), e == 0 ? 2 : 1, "matching total interval");
            near(total.initialIce(), initial[0][e] + initial[1][e], "independent total initial");
            near(total.accumulatedIce(), accumulation[0][e] + accumulation[1][e], "independent total accumulation");
            near(total.meltedIce(), melted[0][e] + melted[1][e], "independent total finite melt");
            near(total.rainWater(), rain[0][e] + rain[1][e], "independent total rain");
            near(total.meltWater(), (melted[0][e] + melted[1][e]) * .9, "total melt water units");
            near(total.finalIce(), finalIce[0][e] + finalIce[1][e], "independent total final");
        }
        check(result.fingerprint().matches("[0-9a-f]{64}"), "SHA-256 receipt");
        check(result.equals(complete(plan)), "repeatable full receipt");
        check(result.equals(complete(plan(List.of(b, a), 4))), "shuffled cells identical full receipt");
        check(result.fingerprint().equals(complete(plan(List.of(a, b), 100)).fingerprint()),
                "sufficient work allowance does not change physical fingerprint");
        var changedSeed = complete(new S2SpatialIceHistory.Plan(SEED + 1, 10, 900, 1000, List.of(a, b), 4));
        near(changedSeed.cells().get(0).bedElevationMetres(),
                new S2InheritedRelief(SEED + 1).elevation(-15, -5), "different seed uses its own bed");
        check(!result.fingerprint().equals(changedSeed.fingerprint()), "seed contributes to receipt");

        // A huge stock leaves the caller's prescribed surface and lapse temperature intact.
        var prescribed = new S2SurfaceIceHistory.Epoch("prescribed", 1, 500, 5, 0, -.01,
                0, 0, 2, 0, 0, "artificial prescribed surface and lapse evidence");
        var huge = complete(plan(List.of(cell(0, 0, 1e12, List.of(prescribed))), 1));
        var empty = complete(plan(List.of(cell(0, 0, 0, List.of(prescribed))), 1));
        near(huge.cells().get(0).history().steps().get(0).temperatureCelsius(), 0,
                "surface not derived from volume divided by area");
        near(empty.cells().get(0).history().steps().get(0).temperatureCelsius(), 0, "same prescribed empty surface");
        near(empty.cells().get(0).history().steps().get(0).finalIce(), 0, "coldness or elevation cannot create stock");

        rejected(plan(List.of(a, a), 4));
        rejected(plan(List.of(a, cell(1, 2, 0, List.of(epoch("different", 2, 600, -4, .45, 0), b.epochs().get(1)))), 4));
        rejected(plan(List.of(a, cell(1, 2, 0, List.of(epoch("cold", 1, 600, -4, .45, 0), b.epochs().get(1)))), 4));
        rejected(plan(List.of(a, cell(1, 2, 0, List.of(b.epochs().get(0)))), 4));
        double bed = relief.elevation(-15, -5);
        rejected(plan(List.of(cell(-2, -1, 0, List.of(epoch("below bed", 1, bed - 1, -5, 0, 0)))), 1));
        complete(plan(List.of(cell(-2, -1, 0, List.of(epoch("at bed", 1, bed, -5, 0, 0)))), 1));
        failed(S2SpatialIceHistory.evaluate(plan, () -> true), S2SpatialIceHistory.Status.CANCELLED);
        int[] polls = {0};
        failed(S2SpatialIceHistory.evaluate(plan, () -> ++polls[0] > 20), S2SpatialIceHistory.Status.CANCELLED);
        check(polls[0] > 20, "late cancellation polled");
        check(result.equals(complete(plan)), "retry after cancellation reproduces receipt");
        Thread.currentThread().interrupt();
        try {
            failed(S2SpatialIceHistory.evaluate(plan, () -> false), S2SpatialIceHistory.Status.CANCELLED);
            check(Thread.currentThread().isInterrupted(), "interrupt retained");
        } finally { Thread.interrupted(); }
        failed(S2SpatialIceHistory.evaluate(plan(List.of(a, b), 1), () -> false), S2SpatialIceHistory.Status.WORK_BUDGET);
        failed(S2SpatialIceHistory.evaluate(plan(List.of(a, b), 3), () -> false), S2SpatialIceHistory.Status.WORK_BUDGET);
        check(result.equals(complete(plan)), "retry after budget exhaustion reproduces receipt");
        complete(plan(List.of(cell(-3_000_000, 2_999_999, 0, List.of(epoch("edge", 1, 500, -5, 0, 0)))), 1));
        rejected(plan(List.of(cell(-3_000_001, 0, 0, a.epochs())), 4));
        rejected(plan(List.of(cell(3_000_000, 0, 0, a.epochs())), 4));
        rejected(plan(List.of(cell(0, -3_000_001, 0, a.epochs())), 4));
        rejected(plan(List.of(cell(0, 3_000_000, 0, a.epochs())), 4));
        rejected(plan(List.of(cell(Integer.MAX_VALUE, Integer.MIN_VALUE, 0, a.epochs())), 4));
        rejected(null);
        failed(S2SpatialIceHistory.evaluate(plan, null), S2SpatialIceHistory.Status.REJECTED);
        rejected(plan(List.of(), 4));
        rejected(plan(Arrays.asList(a, null), 4));
        rejected(plan(List.of(cell(0, 0, -1, a.epochs())), 4));
        rejected(plan(List.of(cell(0, 0, 0, Arrays.asList(a.epochs().get(0), null))), 4));
        rejected(new S2SpatialIceHistory.Plan(SEED, 10, 1100, 1000, List.of(a), 4));
        for (double invalid : new double[] {0, -1, Double.NaN, Double.POSITIVE_INFINITY}) {
            rejected(new S2SpatialIceHistory.Plan(SEED, invalid, 900, 1000, List.of(a), 4));
            rejected(new S2SpatialIceHistory.Plan(SEED, 10, invalid, 1000, List.of(a), 4));
            rejected(new S2SpatialIceHistory.Plan(SEED, 10, 900, invalid, List.of(a), 4));
        }
        rejected(plan(List.of(a), 0));
        rejected(plan(List.of(a), 262145));

        var mutableEpochs = new ArrayList<>(a.epochs());
        var copiedCell = cell(-2, -1, 10, mutableEpochs);
        mutableEpochs.clear();
        check(copiedCell.epochs().size() == 2, "cell defensively copies epochs");
        var mutableCells = new ArrayList<>(List.of(copiedCell, b));
        var copiedPlan = plan(mutableCells, 4);
        mutableCells.clear();
        check(result.equals(complete(copiedPlan)), "plan defensively copies cells");
        immutable(() -> copiedCell.epochs().clear());
        immutable(() -> copiedPlan.cells().clear());
        immutable(() -> result.cells().clear());
        immutable(() -> result.totals().clear());
        immutable(() -> result.cells().get(0).history().steps().clear());
        System.out.println("S2SpatialIceHistoryTest checks=" + checks);
    }

    private static S2SurfaceIceHistory.Epoch epoch(String id, double years, double surface,
            double temperature, double precipitation, double melt) {
        return new S2SurfaceIceHistory.Epoch(id, years, surface, temperature, 0, 0,
                precipitation, 0, 2, 0, melt, "artificial constant interval climate arithmetic fixture");
    }
    private static S2SpatialIceHistory.Cell cell(int x, int z, double initial, List<S2SurfaceIceHistory.Epoch> epochs) {
        return new S2SpatialIceHistory.Cell(x, z, initial, "artificial initial stock, not observed glacier evidence", epochs);
    }
    private static S2SpatialIceHistory.Plan plan(List<S2SpatialIceHistory.Cell> cells, long budget) {
        return new S2SpatialIceHistory.Plan(SEED, 10, 900, 1000, cells, budget);
    }
    private static S2SpatialIceHistory.Result complete(S2SpatialIceHistory.Plan plan) {
        var result = S2SpatialIceHistory.evaluate(plan, () -> false);
        check(result.status() == S2SpatialIceHistory.Status.COMPLETE, "expected COMPLETE got " + result.status());
        return result;
    }
    private static void rejected(S2SpatialIceHistory.Plan plan) {
        failed(S2SpatialIceHistory.evaluate(plan, () -> false), S2SpatialIceHistory.Status.REJECTED);
    }
    private static void failed(S2SpatialIceHistory.Result result, S2SpatialIceHistory.Status expected) {
        check(result.status() == expected, "expected " + expected + " got " + result.status());
        check(result.cells().isEmpty() && result.totals().isEmpty() && result.fingerprint() == null, "atomic failure");
    }
    private static void immutable(Runnable action) {
        try { action.run(); throw new AssertionError("mutable list"); }
        catch (UnsupportedOperationException expected) { checks++; }
    }
    private static void near(double actual, double expected, String message) {
        check(Double.isFinite(actual) && Math.abs(actual - expected) <= 1e-10 * Math.max(1, Math.abs(expected)),
                message + ": expected " + expected + " got " + actual);
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }
}
