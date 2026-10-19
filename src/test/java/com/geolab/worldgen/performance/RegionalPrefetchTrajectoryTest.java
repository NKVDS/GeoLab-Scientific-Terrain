package com.geolab.worldgen.performance;

import com.geolab.worldgen.SeededV4PlanSource;

public final class RegionalPrefetchTrajectoryTest {
    public static void main(String[] args) {
        check(RegionalPrefetchTrajectory.targets(0, 0, 0, 0, 512).isEmpty(), "stationary creates no speculative work");
        check(RegionalPrefetchTrajectory.targets(0, 0, 300, 0, 512).isEmpty(), "teleport is not a flight prediction");
        check(RegionalPrefetchTrajectory.targets(0, 0, 40, 0, 512).getFirst().equals(new SeededV4PlanSource.RegionKey(1, 0)), "east crossing");
        check(RegionalPrefetchTrajectory.targets(0, 0, -40, 0, 512).getFirst().equals(new SeededV4PlanSource.RegionKey(-1, 0)), "west floor division");
        check(RegionalPrefetchTrajectory.targets(0, 0, 0, -40, 512).getFirst().equals(new SeededV4PlanSource.RegionKey(0, -1)), "north negative coordinate");
        check(RegionalPrefetchTrajectory.targets(-1200, -600, 40, 0, 512).getFirst().equals(new SeededV4PlanSource.RegionKey(0, -1)), "negative region heading home");
        check(RegionalPrefetchTrajectory.targets(0, 0, 40, 40, 512).size() == 1, "diagonal stays one speculative region");
        check(RegionalPrefetchTrajectory.targets(0, 0, 2, 0, 0).isEmpty(), "short trajectory does not reach region");
        check(RegionalPrefetchTrajectory.targets(0, 0, 0, 2, 512).size() == 1, "visible range included");
        try { RegionalPrefetchTrajectory.targets(Double.NaN, 0, 40, 0, 512); throw new AssertionError("nonfinite accepted"); }
        catch (IllegalArgumentException expected) { }
        System.out.println("REGIONAL_PREFETCH_TRAJECTORY_OK checks=10 gameplay=false");
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
