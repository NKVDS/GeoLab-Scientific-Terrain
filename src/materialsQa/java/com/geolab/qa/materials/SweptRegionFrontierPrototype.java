package com.geolab.qa.materials;

import com.geolab.worldgen.SeededV4PlanSource;
import com.geolab.worldgen.performance.RegionalPrefetchTrajectory;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Shadow-only frontier calculation. It neither schedules work nor grants approval. */
final class SweptRegionFrontierPrototype {
    private record Need(SeededV4PlanSource.RegionKey region, double deadlineSeconds) {}
    private static int checks;

    static Map<String, Object> verify() {
        int cases = 0, largest = 0;
        for (double x : new double[]{-2050, -1024, -16, 0, 1016})
            for (double z : new double[]{-1040, -512, 0, 504, 1024})
                for (double angle : new double[]{0, Math.PI / 4, Math.PI / 2, Math.PI, -Math.PI / 4}) {
                    double vx = 33.5 * Math.cos(angle), vz = 33.5 * Math.sin(angle);
                    var frontier = calculate(x, z, vx, vz, 32, 40);
                    largest = Math.max(largest, frontier.size()); cases++;
                    var deadlines = new HashMap<SeededV4PlanSource.RegionKey, Double>();
                    double previous = -1;
                    for (var need : frontier) {
                        check(need.deadlineSeconds() >= previous, "Deadline order"); previous = need.deadlineSeconds();
                        check(deadlines.put(need.region(), need.deadlineSeconds()) == null, "Unique regional key");
                    }
                    // Independent discrete chunk-window oracle, including negative coordinates.
                    for (int frame = 0; frame <= 400; frame++) {
                        double t = frame / 10d;
                        int cx = (int) Math.floor((x + vx * t) / 16), cz = (int) Math.floor((z + vz * t) / 16);
                        var first = SeededV4PlanSource.regionAt((cx - 32) * 16, (cz - 32) * 16);
                        var last = SeededV4PlanSource.regionAt((cx + 32) * 16 + 15, (cz + 32) * 16 + 15);
                        for (int rz = first.z(); rz <= last.z(); rz++) for (int rx = first.x(); rx <= last.x(); rx++) {
                            Double deadline = deadlines.get(new SeededV4PlanSource.RegionKey(rx, rz));
                            check(deadline != null && deadline <= t + 1e-9, "No missed sampled visible region or late deadline");
                        }
                    }
                }
        var example = calculate(0, 0, 33.5, 0, 32, 40);
        var ray = RegionalPrefetchTrajectory.targets(0, 0, 33.5, 0, 512);
        var root = SeededV4PlanSource.regionAt(0, 0);
        long omissions = example.stream().filter(n -> !root.equals(n.region()) && !ray.contains(n.region())).count();
        check(omissions > 0, "Existing center ray omits swept side regions");
        var sampledMisses = new java.util.HashSet<SeededV4PlanSource.RegionKey>();
        for (int frame = 0; frame <= 400; frame++) {
            int cx = (int) Math.floor(33.5 * frame / 10 / 16);
            var first = SeededV4PlanSource.regionAt((cx - 32) * 16, -32 * 16);
            var last = SeededV4PlanSource.regionAt((cx + 32) * 16 + 15, 32 * 16 + 15);
            for (int rz = first.z(); rz <= last.z(); rz++) for (int rx = first.x(); rx <= last.x(); rx++) {
                var key = new SeededV4PlanSource.RegionKey(rx, rz);
                if (!root.equals(key) && !ray.contains(key)) sampledMisses.add(key);
            }
        }
        check(sampledMisses.size() == 2, "Distinguish sampled omissions from conservative overfetch");
        return Map.of("assertions", checks, "trajectories", cases, "largest_frontier", largest,
                "example_center_ray", ray.toString(), "example_swept_regions", example.toString(),
                "example_regions_outside_current_and_hint", omissions,
                "example_sampled_square_regions_outside_current_and_hint", sampledMisses.toString(),
                "scope", "conservative square envelope, shadow only; no extra planning admitted, no cache/CPU increase");
    }

    private static List<Need> calculate(double x, double z, double vx, double vz, int view, double horizon) {
        if (!Double.isFinite(x) || !Double.isFinite(z) || !Double.isFinite(vx) || !Double.isFinite(vz)
                || !Double.isFinite(horizon) || view < 0 || view > 64 || horizon < 0 || horizon > 60
                || Math.hypot(vx, vz) > 200) throw new IllegalArgumentException("Invalid bounded frontier");
        // A tracked chunk extends to its far block, not merely its chunk origin.
        double extent = (view + 1d) * 16;
        var first = SeededV4PlanSource.regionAt(coordinate(Math.min(x, x + vx * horizon) - extent),
                coordinate(Math.min(z, z + vz * horizon) - extent));
        var last = SeededV4PlanSource.regionAt(coordinate(Math.max(x, x + vx * horizon) + extent),
                coordinate(Math.max(z, z + vz * horizon) + extent));
        if ((last.x() - (long) first.x() + 1) * (last.z() - (long) first.z() + 1) > 256)
            throw new IllegalArgumentException("Frontier work bound exceeded; do not silently truncate");
        var result = new ArrayList<Need>();
        for (int rz = first.z(); rz <= last.z(); rz++) for (int rx = first.x(); rx <= last.x(); rx++) {
            var key = new SeededV4PlanSource.RegionKey(rx, rz); var support = SeededV4PlanSource.support(key);
            double[] tx = interval(x, vx, support.minX() - extent, support.minX() + (double) support.width() + extent);
            double[] tz = interval(z, vz, support.minZ() - extent, support.minZ() + (double) support.depth() + extent);
            double enter = Math.max(0, Math.max(tx[0], tz[0]));
            double exit = Math.min(horizon, Math.min(tx[1], tz[1]));
            if (enter <= exit) result.add(new Need(key, enter));
        }
        result.sort(Comparator.comparingDouble(Need::deadlineSeconds).thenComparingInt(n -> n.region().z())
                .thenComparingInt(n -> n.region().x()));
        return List.copyOf(result);
    }

    private static double[] interval(double position, double velocity, double minimum, double maximum) {
        if (velocity == 0) return position >= minimum && position <= maximum
                ? new double[]{Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY}
                : new double[]{Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY};
        double a = (minimum - position) / velocity, b = (maximum - position) / velocity;
        return new double[]{Math.min(a, b), Math.max(a, b)};
    }

    private static int coordinate(double value) {
        if (value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) throw new IllegalArgumentException("Outside integer envelope");
        return (int) Math.floor(value);
    }

    private static void check(boolean value, String reason) {
        checks++;
        if (!value) throw new AssertionError(reason);
    }
}
