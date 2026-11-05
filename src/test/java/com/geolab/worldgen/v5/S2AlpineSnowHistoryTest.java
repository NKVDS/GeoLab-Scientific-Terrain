package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.concurrent.CancellationException;

/** Pure finite-history fixtures; the prescribed climate is not calibration evidence. */
public final class S2AlpineSnowHistoryTest {
    private static final long SEED = 73;
    private static int checks;

    public static void main(String[] args) {
        try { S2BoundedPatchCacheTest.verify(); }
        catch (Exception failure) { throw new AssertionError("bounded patch cache concurrency", failure); }
        partitionIndependent(S2AlpineSnowHistoryTest::steepSurface, "negative steep slope");
        partitionIndependent(S2AlpineSnowHistoryTest::bowlSurface, "negative concave bowl");
        flatSeasonalOracleAndClosure();
        downhillTransportAndClosure();
        cancellationAndRetry();
        nativeProjection();
        cacheOrderAndBoundaryInterpolation();
        playableWorldBounds();
        productionV7Column();
        System.out.println("S2AlpineSnowHistoryTest passed: " + checks + " checks");
    }

    private static void partitionIndependent(S2AlpineSnowHistory.SurfaceSource surface, String label) {
        var large = S2AlpineSnowHistory.evolve(SEED, surface, -4, -4, 4, 4, () -> false);
        var small = S2AlpineSnowHistory.evolve(SEED, surface, -3, -3, 2, 2, () -> false);
        for (int z = -3; z < -1; z++) for (int x = -3; x < -1; x++)
            check(large.cell(x, z).equals(small.cell(x, z)), label + " depends on patch origin or size");
    }

    private static void flatSeasonalOracleAndClosure() {
        double elevation = 128;
        var flat = S2AlpineSnowHistory.evolve(SEED, (x, z, cancelled) -> column(elevation),
                0, 0, 1, 1, () -> false).cell(0, 0);
        var epochs = new ArrayList<S2SeasonalSnowIceHistory.Epoch>();
        double offset = S2AlpineSnowHistory.temperatureOffset(SEED);
        for (int epoch = 0; epoch < S2AlpineSnowHistory.EPOCHS; epoch++) {
            boolean cold = epoch % 2 == 0;
            epochs.add(new S2SeasonalSnowIceHistory.Epoch("e" + epoch, .5, elevation,
                    (cold ? -8 : 1.3) + offset, 128, -.0065, cold ? .6 : .3,
                    0, 2, 0, .5, false, "explicit alpine fixture forcing"));
        }
        double area = S2AlpineSnowHistory.CELL_SIZE * S2AlpineSnowHistory.CELL_SIZE;
        var site = new S2SeasonalSnowIceHistory.Site("flat synthetic surface", "one snow cell",
                area, 0, 0, "zero initial snow and ice");
        var oracle = S2SeasonalSnowIceHistory.evaluate(new S2SeasonalSnowIceHistory.Plan(site,
                900, S2AlpineSnowHistory.WATER_DENSITY, epochs, epochs.size()), () -> false);
        check(oracle.status() == S2SeasonalSnowIceHistory.Status.COMPLETE, "seasonal oracle rejected");
        for (int epoch = 0; epoch < S2AlpineSnowHistory.EPOCHS; epoch++) {
            var actual = flat.history().get(epoch);
            var expected = oracle.steps().get(epoch);
            near(actual.initialSnowWater(), expected.initialSnowWater() / area, "oracle initial depth");
            near(actual.snowfallWater(), expected.snowfallWater() / area, "oracle snowfall depth");
            near(actual.rainWater(), expected.rainWater() / area, "oracle rain depth");
            near(actual.meltedSnowWater(), expected.meltedSnowWater() / area, "oracle melt depth");
            near(actual.finalSnowWater(), expected.finalSnowWater() / area, "oracle final depth");
            near(actual.outgoingSnowWater(), 0, "flat outgoing snow");
            near(actual.incomingSnowWater(), 0, "flat incoming snow");
            closure(actual);
        }
    }

    private static void downhillTransportAndClosure() {
        relocated(S2AlpineSnowHistory.evolve(SEED, S2AlpineSnowHistoryTest::steepSurface,
                -2, -2, 4, 4, () -> false), "38.7 degree slope");
        relocated(S2AlpineSnowHistory.evolve(SEED, S2AlpineSnowHistoryTest::bowlSurface,
                -4, -4, 4, 4, () -> false), "supercritical concave bowl");
    }

    private static void relocated(S2AlpineSnowHistory.Patch patch, String label) {
        boolean outgoing = false, incoming = false;
        for (var cell : patch.cells()) for (var step : cell.history()) {
            outgoing |= step.outgoingSnowWater() > 0;
            incoming |= step.incomingSnowWater() > 0;
            closure(step);
        }
        check(outgoing, label + " did not shed snow above capacity");
        check(incoming, label + " did not receive relocated snow downhill");
    }

    private static void cancellationAndRetry() {
        var expected = new S2AlpineSnowHistory(SEED, S2AlpineSnowHistoryTest::bowlSurface)
                .sample(-32, -32);
        var service = new S2AlpineSnowHistory(SEED, S2AlpineSnowHistoryTest::bowlSurface);
        int[] polls = {0};
        try {
            service.sample(-32, -32, () -> ++polls[0] > 40);
            throw new AssertionError("mid-work cancellation ignored");
        } catch (CancellationException expectedCancellation) {
            check(polls[0] > 40, "cancellation did not occur during work");
        }
        check(expected.equals(service.sample(-32, -32)), "retry after cancellation changed result");
    }

    private static void nativeProjection() {
        var snow = new S2AlpineSnowHistory.Column(column(100), .1);
        near(snow.snowDepthMetres(), .1 * S2AlpineSnowHistory.WATER_DENSITY
                / S2AlpineSnowHistory.DISPLAY_SNOW_DENSITY, "density conversion");
        double projected = snow.snowEighths() / 8.0;
        check(projected <= snow.snowDepthMetres(), "native eighth projection exceeded physical depth");
        check(snow.snowDepthMetres() - projected < .125, "native eighth projection lost a full layer");
        check(snow.snowBlocks() == 0 && snow.snowLayers() == 2 && snow.topY() == 101,
                "native block/layer projection");
    }

    private static void cacheOrderAndBoundaryInterpolation() {
        var first = new S2AlpineSnowHistory(SEED, S2AlpineSnowHistoryTest::bowlSurface);
        var original = first.sample(8, 8);
        for (int patch = 1; patch <= 18; patch++) first.sample(patch * 64 + 8, 8);
        var afterEviction = first.sample(8, 8);
        var reverse = new S2AlpineSnowHistory(SEED, S2AlpineSnowHistoryTest::bowlSurface);
        for (int patch = 18; patch >= 1; patch--) reverse.sample(patch * 64 + 8, 8);
        check(original.equals(afterEviction), "finite cache eviction changed recomputed column");
        check(original.equals(reverse.sample(8, 8)), "finite cache access order changed column");

        var interpolated = new S2AlpineSnowHistory(SEED, S2AlpineSnowHistoryTest::steepSurface);
        for (int x : new int[] {-65, -64, -63, 63, 64, 65}) {
            int gx = Math.floorDiv(x - S2AlpineSnowHistory.CELL_SIZE / 2,
                    S2AlpineSnowHistory.CELL_SIZE);
            double tx = Math.floorMod(x - S2AlpineSnowHistory.CELL_SIZE / 2,
                    S2AlpineSnowHistory.CELL_SIZE) / (double) S2AlpineSnowHistory.CELL_SIZE;
            double left = S2AlpineSnowHistory.evolve(SEED, S2AlpineSnowHistoryTest::steepSurface,
                    gx, 0, 1, 1, () -> false).cell(gx, 0).snowWaterDepth();
            double right = S2AlpineSnowHistory.evolve(SEED, S2AlpineSnowHistoryTest::steepSurface,
                    gx + 1, 0, 1, 1, () -> false).cell(gx + 1, 0).snowWaterDepth();
            near(interpolated.sample(x, 8).snowWaterDepth(), left * (1 - tx) + right * tx,
                    "bilinear snow across signed patch boundary at x=" + x);
        }
    }

    private static void playableWorldBounds() {
        var snow = new S2AlpineSnowHistory(SEED, S2AlpineSnowHistoryTest::flatSurface);
        check(Double.isFinite(snow.sample(30_000_000, 30_000_000).snowWaterDepth()),
                "positive finite world corner rejected");
        check(Double.isFinite(snow.sample(-30_000_000, -30_000_000).snowWaterDepth()),
                "negative finite world corner rejected");
        rejectedWorldSample(snow, 30_000_001, 0);
        rejectedWorldSample(snow, -30_000_001, 0);
    }

    private static void rejectedWorldSample(S2AlpineSnowHistory snow, int x, int z) {
        try {
            snow.sample(x, z);
            throw new AssertionError("outside playable world accepted at " + x + "," + z);
        } catch (IllegalArgumentException expected) { checks++; }
    }

    private static void productionV7Column() {
        var v7 = new S2RunoffHistory(new S2RockfallHistory(new S2InheritedRelief(SEED)));
        var snow = new S2AlpineSnowHistory(SEED, v7).sample(400, 400);
        check(snow.terrain().equals(v7.sample(400, 400)), "snow column did not retain actual v7 terrain");
        check(snow.snowWaterDepth() > 0, "seed 73 v7 column has no retained snow at 400,400");
    }

    private static S2RockfallHistory.Column steepSurface(int x, int z,
            java.util.function.BooleanSupplier cancelled) {
        return column(500 - .8 * x + .05 * z);
    }

    private static S2RockfallHistory.Column bowlSurface(int x, int z,
            java.util.function.BooleanSupplier cancelled) {
        return column(180 + .8 * (Math.abs(x + 40) + Math.abs(z + 40)));
    }

    private static S2RockfallHistory.Column flatSurface(int x, int z,
            java.util.function.BooleanSupplier cancelled) {
        return column(128);
    }

    private static S2RockfallHistory.Column column(double surface) {
        return new S2RockfallHistory.Column(surface, 0);
    }

    private static void closure(S2AlpineSnowHistory.Step step) {
        near(step.initialSnowWater() + step.snowfallWater() + step.incomingSnowWater()
                        - step.outgoingSnowWater() - step.meltedSnowWater() - step.finalSnowWater(),
                step.waterResidual(), "step water closure");
        near(step.waterResidual(), 0, "step residual");
    }

    private static void near(double actual, double expected, String message) {
        check(Double.isFinite(actual) && Math.abs(actual - expected)
                <= 1e-10 * Math.max(1, Math.abs(expected)), message + ": " + actual + " != " + expected);
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
