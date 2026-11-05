package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.List;
import static com.geolab.worldgen.v5.S2SpatialGravitationalSnowRedistribution.*;

/** Synthetic height fields test accounting only, not real avalanche terrain. */
public final class S2SpatialGravitationalSnowRedistributionTest {
    private static int checks;
    private static final BedSampler VALLEY = (x, z) -> {
        // U-shaped across x, descending along z; one exterior edge continues downhill.
        double gx = x / 10 - .5, gz = z / 10 - .5;
        return 200 + 18 * Math.abs(gx) - 12 * gz;
    };
    private static final BedSampler BASIN = (x, z) -> {
        double gx = x / 10 - .5, gz = z / 10 - .5;
        return 100 + 15 * (Math.abs(gx - 1) + Math.abs(gz - 1));
    };

    public static void main(String[] args) {
        var p = plan(73, 900, epochs(-5, 0), .1, .02, .005, .08, 10000);
        var result = complete(p, VALLEY, "test-only-u-v-valley");
        check(result.cells().size() == 9, "3x3 geometry");
        check(!result.generatedEvents().isEmpty(), "generated transfers");
        check(result.generatedEvents().stream().anyMatch(e -> e.kind() == S2SpatialSnowSourceHistory.Kind.GRAVITATIONAL_RELOCATION), "internal gravitational relocation");
        check(result.generatedEvents().stream().noneMatch(e -> e.kind() == S2SpatialSnowSourceHistory.Kind.AVALANCHE_RELOCATION), "not labelled avalanche");
        check(result.generatedEvents().stream().anyMatch(e -> e.kind() == S2SpatialSnowSourceHistory.Kind.BOUNDARY_OUTPUT), "explicit analysis-boundary output");
        check(result.generatedEvents().stream().allMatch(e -> e.stage() == S2SpatialSnowSourceHistory.Stage.AFTER_SNOWFALL_BEFORE_MELT), "fixed stage");
        check(result.generatedEvents().stream().allMatch(e -> e.kind() != S2SpatialSnowSourceHistory.Kind.BOUNDARY_INPUT), "never creates snow");
        check(result.eventReceipts().equals(result.snowSourceHistory().events()), "receipts retained");
        check(result.snowSourceHistory().cells().size() == 9, "source ledger retained");
        check(result.operations() > result.snowSourceHistory().operations(), "generator work included");
        check(result.operations() <= p.maximumOperations(), "bounded actual work");
        check(result.fingerprint().matches("[0-9a-f]{64}"), "fingerprint");
        check(result.equals(complete(p, VALLEY, "test-only-u-v-valley")), "deterministic retry");
        publicSurfaceSamplerPath(p);
        for (int i = 1; i < result.generatedEvents().size(); i++)
            check(epochIndex(result.generatedEvents().get(i - 1).epochId()) <= epochIndex(result.generatedEvents().get(i).epochId()), "epoch nondecreasing");

        var basin = complete(p, BASIN, "test-only-closed-basin");
        var pit = basin.cells().stream().filter(c -> c.gridX() == 1 && c.gridZ() == 1).findFirst().orElseThrow();
        near(pit.steepestDownSlopeDegrees(), 0);
        check(basin.generatedEvents().stream().noneMatch(e -> e.donor().gridX() == 1 && e.donor().gridZ() == 1), "pit retains snow");
        var pitHistory = basin.snowSourceHistory().cells().stream()
                .filter(c -> c.gridX() == 1 && c.gridZ() == 1).findFirst().orElseThrow();
        check(pitHistory.epochs().get(1).initialSnowWater() > pitHistory.epochs().get(0).initialSnowWater(), "multi-source accumulation continues");
        check(basin.generatedEvents().stream().filter(e -> e.receiver().kind() == S2SpatialSnowSourceHistory.EndpointKind.CELL
                && e.receiver().gridX() == 1 && e.receiver().gridZ() == 1).map(e -> e.donor().gridX() + ":" + e.donor().gridZ()).distinct().count() > 1,
                "multiple donors converge");
        for (var event : basin.generatedEvents()) {
            check(event.evidence().contains("uncalibrated"), "evidence boundary");
            check(event.snowWaterCubicMetres() > 0 && Double.isFinite(event.snowWaterCubicMetres()), "finite transfer");
        }

        // Warm forcing changes snow/ice closure after redistribution; source history is authoritative.
        var warm = plan(73, 900, epochs(3, .2), .1, .02, .005, .08, 10000);
        var warmResult = complete(warm, BASIN, "test-only-closed-basin");
        check(warmResult.snowSourceHistory().totals().stream().mapToDouble(S2SpatialSnowSourceHistory.EpochTotal::meltWater).sum() > 0, "melt applied after transfers");
        for (var cell : warmResult.snowSourceHistory().cells())
            check(cell.epochs().get(1).initialIce() == cell.epochs().get(0).finalIce(), "ice continuity");
        check(!result.fingerprint().equals(warmResult.fingerprint()), "hot/cold forcing bound");
        check(!result.fingerprint().equals(complete(plan(74, 900, epochs(-5, 0), .1, .02, .005, .08, 10000), VALLEY, "test-only-u-v-valley").fingerprint()), "seed bound");
        check(!warmResult.fingerprint().equals(complete(plan(73, 800, epochs(3, .2), .1, .02, .005, .08, 10000), BASIN, "test-only-closed-basin").fingerprint()), "density bound");
        check(!result.fingerprint().equals(complete(plan(73, 900, epochs(-5, 0), .11, .02, .005, .08, 10000), VALLEY, "test-only-u-v-valley").fingerprint()), "trigger bound");
        check(!result.fingerprint().equals(complete(plan(73, 900, epochs(-5, 0), .1, .021, .005, .08, 10000), VALLEY, "test-only-u-v-valley").fingerprint()), "capacity bound");
        check(!result.fingerprint().equals(complete(p, VALLEY, "other-test-height-field").fingerprint()), "height identity bound");

        failed(rectangle(2, 3, 73, epochs(-5, 0), 10000), VALLEY, Status.REJECTED);
        failed(rectangle(3, 2, 73, epochs(-5, 0), 10000), VALLEY, Status.REJECTED);
        var missing = new ArrayList<>(p.climatePlan().cells()); missing.remove(4);
        failed(new Plan(new S2SpatialSeasonalSnowIceHistory.Plan(73, 10, 900, 1000, missing, 20), .1, .02, .005, .08, 10000), VALLEY, Status.REJECTED);
        failed(parameters(p, -1, .02, .005, .08, 10000), VALLEY, Status.REJECTED);
        failed(parameters(p, 90, .02, .005, .08, 10000), VALLEY, Status.REJECTED);
        failed(parameters(p, .1, 0, .005, .08, 10000), VALLEY, Status.REJECTED);
        failed(parameters(p, .1, .004, .005, .08, 10000), VALLEY, Status.REJECTED);
        failed(parameters(p, .1, .02, .005, 0, 10000), VALLEY, Status.REJECTED);
        failed(parameters(p, .1, .02, .005, .08, 0), VALLEY, Status.REJECTED);
        failed(parameters(p, .1, .02, .005, .08, MAXIMUM_OPERATIONS + 1), VALLEY, Status.REJECTED);
        failed(parameters(p, Double.NaN, .02, .005, .08, 10000), VALLEY, Status.REJECTED);
        failed(p, (x, z) -> Double.NaN, Status.REJECTED);
        failed(p, VALLEY, "", Status.REJECTED);
        failed(null, VALLEY, Status.REJECTED);
        failed(parameters(p, .1, .02, .005, .08, 1), VALLEY, Status.WORK_BUDGET);
        failure(evaluate(p, VALLEY, "test-only-u-v-valley", () -> true), Status.CANCELLED);
        int[] polls = {0};
        failure(evaluate(p, VALLEY, "test-only-u-v-valley", () -> ++polls[0] > 50), Status.CANCELLED);
        check(polls[0] > 50, "mid-work cancellation");
        Thread.currentThread().interrupt();
        try { failure(evaluate(p, VALLEY, "test-only-u-v-valley", () -> false), Status.CANCELLED);
            check(Thread.currentThread().isInterrupted(), "interrupt retained"); }
        finally { Thread.interrupted(); }
        check(result.equals(complete(p, VALLEY, "test-only-u-v-valley")), "retry after failures");
        immutable(() -> result.cells().clear()); immutable(() -> result.generatedEvents().clear());
        immutable(() -> result.eventReceipts().clear()); immutable(() -> result.snowSourceHistory().cells().clear());
        System.out.println("S2SpatialGravitationalSnowRedistributionTest passed: " + checks + " checks");
    }

    private static int epochIndex(String id) { return Integer.parseInt(id.substring(1)); }
    private static void publicSurfaceSamplerPath(Plan plan) {
        SurfaceSampler surface = (x, z) -> 200 + 18 * Math.abs(x / 10 - .5) - 12 * (z / 10 - .5);
        var first = evaluateOnSurface(plan, surface, "continuous-final-surface-v1", () -> false);
        var retry = evaluateOnSurface(plan, surface, "continuous-final-surface-v1", () -> false);
        check(first.status() == Status.COMPLETE, "public final-surface evaluation complete");
        check(first.equals(retry), "public final-surface evaluation deterministic");

        var otherIdentity = evaluateOnSurface(plan, surface, "continuous-final-surface-v2", () -> false);
        check(otherIdentity.status() == Status.COMPLETE
                && !first.fingerprint().equals(otherIdentity.fingerprint()), "surface identity bound");
        var otherSurface = evaluateOnSurface(plan, (x, z) -> surface.elevation(x, z) + x * .01,
                "continuous-final-surface-v1", () -> false);
        check(otherSurface.status() == Status.COMPLETE
                && !first.fingerprint().equals(otherSurface.fingerprint()), "final surface samples bound");

        failure(evaluateOnSurface(plan, surface, "", () -> false), Status.REJECTED);
        failure(evaluateOnSurface(plan, surface, null, () -> false), Status.REJECTED);
    }
    private static List<S2SeasonalSnowIceHistory.Epoch> epochs(double temperature, double melt) {
        return List.of(epoch("e0", temperature, melt), epoch("e1", temperature, melt));
    }
    private static S2SeasonalSnowIceHistory.Epoch epoch(String id, double temperature, double melt) {
        return new S2SeasonalSnowIceHistory.Epoch(id, 1, 1000, temperature, 0, 0, 1,
                0, 2, 0, melt, false, "test-only artificial climate input");
    }
    private static Plan plan(long seed, double iceDensity, List<S2SeasonalSnowIceHistory.Epoch> epochs,
            double trigger, double atTrigger, double minimum, double decay, long budget) {
        return new Plan(climate(3, 3, seed, iceDensity, epochs), trigger, atTrigger, minimum, decay, budget);
    }
    private static Plan rectangle(int width, int height, long seed,
            List<S2SeasonalSnowIceHistory.Epoch> epochs, long budget) {
        return new Plan(climate(width, height, seed, 900, epochs), .1, .02, .005, .08, budget);
    }
    private static S2SpatialSeasonalSnowIceHistory.Plan climate(int width, int height, long seed,
            double iceDensity, List<S2SeasonalSnowIceHistory.Epoch> epochs) {
        var cells = new ArrayList<S2SpatialSeasonalSnowIceHistory.Cell>();
        for (int z = 0; z < height; z++) for (int x = 0; x < width; x++)
            cells.add(new S2SpatialSeasonalSnowIceHistory.Cell(x, z, 0, 5,
                    "test-only initial inventory", epochs));
        return new S2SpatialSeasonalSnowIceHistory.Plan(seed, 10, iceDensity, 1000, cells,
                (long) cells.size() * epochs.size());
    }
    private static Plan parameters(Plan p, double trigger, double atTrigger, double minimum, double decay, long budget) {
        return new Plan(p.climatePlan(), trigger, atTrigger, minimum, decay, budget);
    }
    private static Result complete(Plan p, BedSampler sampler, String identity) {
        var result = evaluate(p, sampler, identity, () -> false);
        check(result.status() == Status.COMPLETE, "complete, got " + result.status()); return result;
    }
    private static void failed(Plan p, BedSampler sampler, Status status) { failed(p, sampler, "test-only-height-field", status); }
    private static void failed(Plan p, BedSampler sampler, String identity, Status status) {
        failure(evaluate(p, sampler, identity, () -> false), status);
    }
    private static void failure(Result result, Status status) {
        check(result.status() == status, "status " + result.status() + " expected " + status);
        check(result.cells().isEmpty() && result.generatedEvents().isEmpty() && result.eventReceipts().isEmpty()
                && result.snowSourceHistory() == null && result.operations() == 0 && result.fingerprint() == null, "atomic failure");
    }
    private static void immutable(Runnable mutation) { try { mutation.run(); throw new AssertionError("mutable"); }
        catch (UnsupportedOperationException expected) { checks++; } }
    private static void near(double actual, double expected) { check(Double.isFinite(actual)
            && Math.abs(actual - expected) <= 1e-9 * Math.max(1, Math.abs(expected)), actual + " != " + expected); }
    private static void check(boolean condition, String message) { checks++; if (!condition) throw new AssertionError(message); }
}
