package com.geolab.worldgen.v5;

import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Applies gravitational snow analysis to the continuous production-v7 final surface. */
public final class S2RunoffGravitationalSnowRedistribution {
    private S2RunoffGravitationalSnowRedistribution() {}
    public static final String VERSION = "s2-runoff-gravitational-snow-surface-adapter-v1";
    private static final double WORLD_LIMIT = 30_000_000;

    public static S2SpatialGravitationalSnowRedistribution.Result evaluate(
            S2SpatialGravitationalSnowRedistribution.Plan plan, BooleanSupplier cancelled) {
        try {
            preflight(plan, cancelled);
            long seed = plan.climatePlan().seed();
            var surface = new S2RunoffHistory(new S2RockfallHistory(new S2InheritedRelief(seed)));
            return S2SpatialGravitationalSnowRedistribution.evaluateOnSurface(plan, (x, z) -> {
                var column = surface.sample(coordinate(x), coordinate(z), cancelled);
                return column.bedrockY() + column.coverMetres();
            }, surfaceIdentity(seed), cancelled);
        } catch (CancellationException failure) {
            return failure(S2SpatialGravitationalSnowRedistribution.Status.CANCELLED);
        } catch (IllegalArgumentException | NullPointerException failure) {
            return failure(S2SpatialGravitationalSnowRedistribution.Status.REJECTED);
        }
    }

    private static void preflight(S2SpatialGravitationalSnowRedistribution.Plan plan,
            BooleanSupplier cancelled) {
        poll(cancelled);
        if (plan == null || plan.climatePlan() == null || plan.climatePlan().cells() == null
                || cancelled == null)
            throw new IllegalArgumentException("Missing v7 gravitational snow input");
        if (plan.climatePlan().cells().isEmpty() || plan.climatePlan().cells().size() > 256)
            throw new IllegalArgumentException("Invalid v7 gravitational snow cell count");
        double size = plan.climatePlan().cellSizeMetres();
        if (!Double.isFinite(size) || !(size > 0))
            throw new IllegalArgumentException("Invalid v7 gravitational snow cell size");
        for (var cell : plan.climatePlan().cells()) {
            poll(cancelled);
            if (cell == null) throw new IllegalArgumentException("Missing v7 gravitational snow cell");
            for (int offset = -1; offset <= 1; offset++) {
                poll(cancelled);
                coordinate(((double) cell.gridX() + offset + .5) * size);
                coordinate(((double) cell.gridZ() + offset + .5) * size);
            }
        }
    }

    private static int coordinate(double value) {
        if (!Double.isFinite(value) || Math.abs(value) > WORLD_LIMIT)
            throw new IllegalArgumentException("V7 surface coordinate outside world envelope");
        long integral = (long) value;
        if ((double) integral != value)
            throw new IllegalArgumentException("V7 surface requires integral metre coordinates");
        return Math.toIntExact(integral);
    }

    private static String surfaceIdentity(long seed) {
        return S2RunoffHistory.VERSION + "/" + VERSION + "/seed=" + seed;
    }

    private static void poll(BooleanSupplier cancelled) {
        if (Thread.currentThread().isInterrupted()
                || (cancelled != null && cancelled.getAsBoolean()))
            throw new CancellationException("V7 gravitational snow adapter cancelled");
    }

    private static S2SpatialGravitationalSnowRedistribution.Result failure(
            S2SpatialGravitationalSnowRedistribution.Status status) {
        return new S2SpatialGravitationalSnowRedistribution.Result(
                status, List.of(), List.of(), List.of(), null, 0, null);
    }
}
