package com.geolab.worldgen.performance;

import com.geolab.worldgen.SeededV4PlanSource;
import java.util.List;

/** One nearest not-current region on a 40-second forward corridor plus visible range. */
public final class RegionalPrefetchTrajectory {
    private RegionalPrefetchTrajectory() {}
    public static List<SeededV4PlanSource.RegionKey> targets(double x, double z, double velocityX,
            double velocityZ, int visibleBlocks) {
        if (!Double.isFinite(x) || !Double.isFinite(z) || !Double.isFinite(velocityX) || !Double.isFinite(velocityZ)
                || visibleBlocks < 0 || visibleBlocks > 1024) throw new IllegalArgumentException("Invalid prefetch trajectory");
        double speed = Math.hypot(velocityX, velocityZ);
        if (speed < 2 || speed > 200) return List.of();
        double distance = Math.min(4096, speed * 40 + visibleBlocks);
        double dx = velocityX / speed, dz = velocityZ / speed;
        var current = SeededV4PlanSource.regionAt(coordinate(x), coordinate(z));
        for (double step = 128; step <= distance + 127; step += 128) {
            double offset = Math.min(step, distance);
            var region = SeededV4PlanSource.regionAt(coordinate(x + dx * offset), coordinate(z + dz * offset));
            if (!current.equals(region)) return List.of(region);
        }
        return List.of();
    }
    private static int coordinate(double value) {
        if (value < Integer.MIN_VALUE || value > Integer.MAX_VALUE)
            throw new IllegalArgumentException("Prefetch outside integer world envelope");
        return (int) Math.floor(value);
    }
}
