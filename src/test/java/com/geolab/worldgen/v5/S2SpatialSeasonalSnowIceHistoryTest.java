package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Artificial scenario forcing only, not observed or calibrated paleo-climate. */
public final class S2SpatialSeasonalSnowIceHistoryTest {
    private static int checks;
    private static final long SEED = 73;
    public static void main(String[] args) {
        var a = cell(-2, -1, 10, 20, List.of(epoch("winter", 2, 500, -5, .9, .1, false),
                epoch("summer", 1, 500, 3, .2, .1, true)));
        var b = cell(1, 2, 0, 40, List.of(epoch("winter", 2, 600, -4, .45, .2, false),
                epoch("summer", 1, 600, 4, .1, 1, true)));
        var plan = plan(List.of(a, b), 4);
        var result = complete(plan);
        check(result.cells().size() == 2 && result.totals().size() == 2, "two selected cells");
        check(result.cells().get(0).gridX() == -2, "canonical coordinate order");
        var relief = new S2InheritedRelief(SEED);
        for (var report : result.cells()) {
            near(report.centreX(), (report.gridX() + .5) * 10, "global x midpoint");
            near(report.centreZ(), (report.gridZ() + .5) * 10, "global z midpoint");
            near(report.areaSquareMetres(), 100, "support is cell area");
            near(report.bedElevationMetres(), relief.elevation(report.centreX(), report.centreZ()), "seed midpoint bed");
        }
        double[][] initialSnow = {{10, 190}, {0, 90}};
        double[][] initialIce = {{20, 20}, {40, 40}};
        double[][] precipitation = {{180, 20}, {90, 10}};
        double[][] snowfall = {{180, 0}, {90, 0}};
        double[][] meltedSnow = {{0, 30}, {0, 90}};
        double[][] meltedIce = {{0, 0}, {0, 40}};
        double[][] finalSnow = {{190, 160}, {90, 0}};
        double[][] finalIce = {{20, 20}, {40, 0}};
        for (int c = 0; c < 2; c++) {
            var report = result.cells().get(c);
            var input = c == 0 ? a : b;
            var site = new S2SeasonalSnowIceHistory.Site(S2InheritedRelief.VERSION + "/seed=" + SEED,
                    "lattice/size=" + Double.toHexString(10) + "/gx=" + input.gridX() + "/gz=" + input.gridZ(),
                    100, input.initialSnowWaterCubicMetres(), input.initialIceCubicMetres(), input.initialEvidence());
            var direct = S2SeasonalSnowIceHistory.evaluate(new S2SeasonalSnowIceHistory.Plan(
                    site, 900, 1000, input.epochs(), 2), () -> false);
            check(report.history().equals(direct), "exact lower ledger and source identity");
            for (int e = 0; e < 2; e++) {
                var step = report.history().steps().get(e);
                near(step.initialSnowWater(), initialSnow[c][e], "independent snow stock");
                near(step.initialIce(), initialIce[c][e], "independent ice stock");
                near(step.precipitationWater(), precipitation[c][e], "cell precipitation");
                near(step.snowfallWater(), snowfall[c][e], "cell snowfall");
                near(step.rainWater(), precipitation[c][e] - snowfall[c][e], "cell rain");
                near(step.meltedSnowWater(), meltedSnow[c][e], "snow first melt");
                near(step.meltedIce(), meltedIce[c][e], "ice melt after snow");
                near(step.finalSnowWater(), finalSnow[c][e], "retained seasonal snow");
                near(step.finalIce(), finalIce[c][e], "no automatic ice creation");
                near(step.meltWater(), meltedSnow[c][e] + .9 * meltedIce[c][e], "melt water units");
                near(step.waterResidual(), 0, "cell closure");
                check(step.ablationSeasonEnd() == (e == 1), "season marker preserved");
            }
        }
        for (int e = 0; e < 2; e++) {
            var total = result.totals().get(e);
            check(total.epochId().equals(e == 0 ? "winter" : "summer"), "shared epoch id");
            near(total.durationYears(), e == 0 ? 2 : 1, "shared duration");
            check(total.ablationSeasonEnd() == (e == 1), "shared season boundary");
            near(total.initialSnowWater(), initialSnow[0][e] + initialSnow[1][e], "global initial snow");
            near(total.initialIce(), initialIce[0][e] + initialIce[1][e], "global initial ice");
            near(total.precipitationWater(), precipitation[0][e] + precipitation[1][e], "global precipitation");
            near(total.snowfallWater(), snowfall[0][e] + snowfall[1][e], "global snowfall");
            near(total.rainWater(), e == 0 ? 0 : 30, "global rain");
            near(total.meltedSnowWater(), meltedSnow[0][e] + meltedSnow[1][e], "global melted snow");
            near(total.meltedIce(), meltedIce[0][e] + meltedIce[1][e], "global melted ice");
            near(total.finalSnowWater(), finalSnow[0][e] + finalSnow[1][e], "global final snow");
            near(total.finalIce(), finalIce[0][e] + finalIce[1][e], "global final ice");
            near(total.initialSnowWater() + .9 * total.initialIce() + total.precipitationWater(),
                    total.finalSnowWater() + .9 * total.finalIce() + total.rainWater() + total.meltWater(),
                    "global water mass closure");
            near(total.waterResidual(), 0, "global residual");
        }
        check(result.fingerprint().matches("[0-9a-f]{64}"), "SHA-256 receipt");
        check(result.equals(complete(plan)), "repeat determinism");
        check(result.equals(complete(plan(List.of(b, a), 4))), "input order invariant");
        check(result.equals(complete(plan(List.of(a, b), 100))), "sufficient budget invariant");
        var changed = complete(new S2SpatialSeasonalSnowIceHistory.Plan(SEED + 1, 10, 900, 1000, List.of(a, b), 4));
        near(changed.cells().get(0).bedElevationMetres(), new S2InheritedRelief(SEED + 1).elevation(-15, -5), "changed seed bed");
        check(!result.fingerprint().equals(changed.fingerprint()), "seed bound receipt");
        var empty = complete(plan(List.of(cell(0, 0, 0, 0, a.epochs())), 2));
        near(empty.cells().get(0).history().steps().get(1).finalIce(), 0, "retention cannot create ice");
        near(empty.cells().get(0).history().steps().get(1).finalSnowWater(), 150, "empty site retains snowfall");
        var huge = complete(plan(List.of(cell(0, 0, 1e12, 1e12, a.epochs())), 2));
        near(huge.cells().get(0).history().steps().get(1).temperatureCelsius(), 3, "surface independent of stock");
        rejected(plan(List.of(a, a), 4));
        rejected(plan(List.of(a, cell(1, 2, 0, 0, List.of(b.epochs().get(1), b.epochs().get(0)))), 4));
        rejected(plan(List.of(a, cell(1, 2, 0, 0, List.of(epoch("winter", 1, 600, -4, 0, 0, false), b.epochs().get(1)))), 4));
        rejected(plan(List.of(a, cell(1, 2, 0, 0, List.of(epoch("winter", 2, 600, -4, 0, 0, true), b.epochs().get(1)))), 4));
        rejected(plan(List.of(a, cell(1, 2, 0, 0, List.of(b.epochs().get(0)))), 4));
        double bed = relief.elevation(-15, -5);
        rejected(plan(List.of(cell(-2, -1, 0, 0, List.of(epoch("below", 1, bed - 1, -5, 0, 0, false)))), 1));
        complete(plan(List.of(cell(-2, -1, 0, 0, List.of(epoch("at", 1, bed, -5, 0, 0, false)))), 1));
        failed(S2SpatialSeasonalSnowIceHistory.evaluate(plan, () -> true), S2SpatialSeasonalSnowIceHistory.Status.CANCELLED);
        int[] polls = {0};
        failed(S2SpatialSeasonalSnowIceHistory.evaluate(plan, () -> ++polls[0] > 25), S2SpatialSeasonalSnowIceHistory.Status.CANCELLED);
        check(polls[0] > 25, "late cancellation after the first cell");
        check(result.equals(complete(plan)), "retry after cancellation");
        Thread.currentThread().interrupt();
        try {
            failed(S2SpatialSeasonalSnowIceHistory.evaluate(plan, () -> false), S2SpatialSeasonalSnowIceHistory.Status.CANCELLED);
            check(Thread.currentThread().isInterrupted(), "interrupt retained");
        } finally { Thread.interrupted(); }
        check(result.equals(complete(plan)), "retry after interrupt");
        failed(S2SpatialSeasonalSnowIceHistory.evaluate(plan(List.of(a, b), 3), () -> false), S2SpatialSeasonalSnowIceHistory.Status.WORK_BUDGET);
        check(result.equals(complete(plan)), "retry after work budget");
        for (int[] coordinate : new int[][] {{-3_000_001, 0}, {3_000_000, 0}, {0, -3_000_001}, {0, 3_000_000},
                {Integer.MAX_VALUE, Integer.MIN_VALUE}}) {
            rejected(plan(List.of(cell(coordinate[0], coordinate[1], 0, 0, a.epochs())), 2));
        }
        complete(plan(List.of(cell(-3_000_000, 2_999_999, 0, 0,
                List.of(epoch("edge", 1, 5000, -5, 0, 0, true)))), 1));
        rejected(null);
        rejected(plan(List.of(), 2));
        rejected(plan(Arrays.asList(a, null), 4));
        failed(S2SpatialSeasonalSnowIceHistory.evaluate(plan, null), S2SpatialSeasonalSnowIceHistory.Status.REJECTED);
        rejected(plan(List.of(cell(0, 0, -1, 0, a.epochs())), 2));
        rejected(plan(List.of(cell(0, 0, 0, -1, a.epochs())), 2));
        rejected(plan(List.of(cell(0, 0, 0, 0, Arrays.asList(a.epochs().get(0), null))), 2));
        rejected(plan(List.of(cell(0, 0, 0, 0, List.of(a.epochs().get(0), a.epochs().get(0)))), 2));
        rejected(plan(List.of(a), 0));
        rejected(plan(List.of(a), 262145));
        for (double invalid : new double[] {0, -1, Double.NaN, Double.POSITIVE_INFINITY}) {
            rejected(new S2SpatialSeasonalSnowIceHistory.Plan(SEED, invalid, 900, 1000, List.of(a), 2));
            rejected(new S2SpatialSeasonalSnowIceHistory.Plan(SEED, 10, invalid, 1000, List.of(a), 2));
            rejected(new S2SpatialSeasonalSnowIceHistory.Plan(SEED, 10, 900, invalid, List.of(a), 2));
        }
        rejected(new S2SpatialSeasonalSnowIceHistory.Plan(SEED, 10, 1100, 1000, List.of(a), 2));
        var tooMany = new ArrayList<S2SpatialSeasonalSnowIceHistory.Cell>();
        for (int i = 0; i < 257; i++) tooMany.add(cell(i, 0, 0, 0, a.epochs()));
        rejected(plan(tooMany, 1024));
        var tooLong = new ArrayList<S2SeasonalSnowIceHistory.Epoch>();
        for (int i = 0; i < 1025; i++) tooLong.add(epoch("e" + i, 1, 500, -5, 0, 0, false));
        rejected(plan(List.of(cell(0, 0, 0, 0, tooLong)), 1025));
        var mutableEpochs = new ArrayList<>(a.epochs());
        var copiedCell = cell(-2, -1, 10, 20, mutableEpochs);
        mutableEpochs.clear();
        check(copiedCell.epochs().size() == 2, "cell snapshot");
        var mutableCells = new ArrayList<>(List.of(copiedCell, b));
        var copiedPlan = plan(mutableCells, 4);
        mutableCells.clear();
        check(result.equals(complete(copiedPlan)), "plan snapshot");
        immutable(() -> copiedCell.epochs().clear());
        immutable(() -> copiedPlan.cells().clear());
        immutable(() -> result.cells().clear());
        immutable(() -> result.totals().clear());
        immutable(() -> result.cells().get(0).history().steps().clear());
        elevationLapseContrast();
        check(checks >= 100, "at least 100 assertions");
        System.out.println("S2SpatialSeasonalSnowIceHistoryTest checks=" + checks);
    }
    /** Explicit artificial lapse formula only; no real climate or glacier occurrence claim. */
    private static void elevationLapseContrast() {
        var relief = new S2InheritedRelief(73);
        var cells = new ArrayList<S2SpatialSeasonalSnowIceHistory.Cell>();
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) {
            double bed = relief.elevation((x + .5) * 128, (z + .5) * 128);
            var winter = new S2SeasonalSnowIceHistory.Epoch("winter", 1, bed, 0, 128, -.0065,
                    .8, -1, 1, 0, 0, false, "artificial shared winter lapse forcing");
            var summer = new S2SeasonalSnowIceHistory.Epoch("summer", 1, bed, 5, 128, -.0065,
                    0, -1, 1, 0, .1, true, "artificial shared summer lapse forcing");
            cells.add(cell(x, z, 0, 0, List.of(winter, summer)));
        }
        var result = complete(new S2SpatialSeasonalSnowIceHistory.Plan(73, 128, 900, 1000, cells, 128));
        check(result.cells().size() == 64, "64 explicitly selected disjoint scenario supports");
        var lowest = result.cells().get(0);
        var highest = lowest;
        for (var report : result.cells()) {
            if (report.bedElevationMetres() < lowest.bedElevationMetres()) lowest = report;
            if (report.bedElevationMetres() > highest.bedElevationMetres()) highest = report;
            near(report.bedElevationMetres(), relief.elevation(report.centreX(), report.centreZ()),
                    "explicit surface equals sampled midpoint bed");
            near(report.history().steps().get(0).temperatureCelsius(),
                    -.0065 * (report.bedElevationMetres() - 128), "explicit winter lapse formula");
            near(report.history().steps().get(1).temperatureCelsius(),
                    5 - .0065 * (report.bedElevationMetres() - 128), "explicit summer lapse formula");
            near(report.history().steps().get(1).finalIce(), 0, "lapse scenario creates no ice");
        }
        check(highest.bedElevationMetres() > lowest.bedElevationMetres(), "sampled elevation contrast");
        check(lowest.history().steps().get(0).temperatureCelsius()
                > highest.history().steps().get(0).temperatureCelsius(), "lower cell is warmer");
        check(lowest.history().steps().get(0).snowfallWater()
                < highest.history().steps().get(0).snowfallWater(), "lower warmer cell receives less winter snow");
        check(lowest.history().steps().get(1).finalSnowWater()
                < highest.history().steps().get(1).finalSnowWater(), "lower warmer cell retains less summer-end snow");
    }
    private static S2SeasonalSnowIceHistory.Epoch epoch(String id, double years, double surface,
            double temperature, double precipitation, double melt, boolean end) {
        return new S2SeasonalSnowIceHistory.Epoch(id, years, surface, temperature, 0, 0,
                precipitation, 0, 2, 0, melt, end, "artificial scenario forcing");
    }
    private static S2SpatialSeasonalSnowIceHistory.Cell cell(int x, int z, double snow, double ice,
            List<S2SeasonalSnowIceHistory.Epoch> epochs) {
        return new S2SpatialSeasonalSnowIceHistory.Cell(x, z, snow, ice, "artificial initial stocks", epochs);
    }
    private static S2SpatialSeasonalSnowIceHistory.Plan plan(List<S2SpatialSeasonalSnowIceHistory.Cell> cells, long budget) {
        return new S2SpatialSeasonalSnowIceHistory.Plan(SEED, 10, 900, 1000, cells, budget);
    }
    private static S2SpatialSeasonalSnowIceHistory.Result complete(S2SpatialSeasonalSnowIceHistory.Plan plan) {
        var result = S2SpatialSeasonalSnowIceHistory.evaluate(plan, () -> false);
        check(result.status() == S2SpatialSeasonalSnowIceHistory.Status.COMPLETE, "expected COMPLETE got " + result.status());
        return result;
    }
    private static void rejected(S2SpatialSeasonalSnowIceHistory.Plan plan) {
        failed(S2SpatialSeasonalSnowIceHistory.evaluate(plan, () -> false), S2SpatialSeasonalSnowIceHistory.Status.REJECTED);
    }
    private static void failed(S2SpatialSeasonalSnowIceHistory.Result result, S2SpatialSeasonalSnowIceHistory.Status status) {
        check(result.status() == status, "expected " + status + " got " + result.status());
        check(result.cells().isEmpty() && result.totals().isEmpty() && result.fingerprint() == null, "atomic failure");
    }
    private static void immutable(Runnable action) {
        try { action.run(); throw new AssertionError("mutable"); }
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
