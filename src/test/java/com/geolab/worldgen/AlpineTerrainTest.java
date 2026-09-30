package com.geolab.worldgen;

import static com.geolab.worldgen.AlpineRegionPlanner.*;

/** Tests actual analytic columns, not just labels in a plan. */
public final class AlpineTerrainTest {
    private static int assertions;
    private static AlpineTerrain terrain(long seed, String profile) {
        return new AlpineTerrain(seed, profile, (x, z) -> 106 + 18 * Math.sin(x / 170) + 11 * Math.cos(z / 240));
    }

    public static void main(String[] args) {
        long start = System.nanoTime();
        AlpineTerrain terrain = terrain(42, "typical_landscape");
        double worstSeam = 0;
        for (int region = -3; region <= 3; region++) for (int along = -1500; along < 1500; along += 7) {
            int edge = region * REGION_SIZE;
            var a = terrain.column(edge - 1, along); var b = terrain.column(edge, along);
            var c = terrain.column(along, edge - 1); var d = terrain.column(along, edge);
            double jump = Math.max(Math.abs(a.surface() - b.surface()), Math.abs(c.surface() - d.surface()));
            worstSeam = Math.max(worstSeam, jump);
            check(jump < 0.6, "regional surface seam " + edge + " " + along + " jump=" + jump);
            check(!b.hasWater() && !d.hasWater(), "local lake leaks across plan boundary");
        }
        int lakes = 0, wetColumns = 0, cavities = 0;
        double minDepth = Double.POSITIVE_INFINITY, maxDepth = 0;
        for (String profile : new String[]{"typical_landscape", "cirque_lake", "horn_peak", "u_valley", "talus_rock_glacier", "ridge_labyrinth"}) {
            AlpineTerrain t = terrain(73, profile);
            for (int rx = -2; rx <= 2; rx++) for (int rz = -2; rz <= 2; rz++) {
                Plan p = t.planner().plan(rx, rz);
                for (Event lake : p.events(Kind.LAKE_BASIN)) {
                    int x = (int)Math.round(lake.start().x()), z = (int)Math.round(lake.start().z());
                    var sample = t.column(x, z);
                    check(sample.hasWater(), "missing lake center");
                    check(Math.abs(sample.waterLevel() - Math.floor(lake.start().y())) < 0.001, "wrong lake level");
                    double depth = sample.waterLevel() - sample.surface();
                    check(Math.abs(depth - lake.depth()) < 0.15, "lake center depth lost");
                    check(sample.density(sample.surface() - 2) > 0, "lake bed perforated");
                    minDepth = Math.min(minDepth, depth); maxDepth = Math.max(maxDepth, depth); lakes++;
                }
                for (int dx = 0; dx < REGION_SIZE; dx += 13) for (int dz = 0; dz < REGION_SIZE; dz += 13) {
                    int x = rx * REGION_SIZE + dx, z = rz * REGION_SIZE + dz;
                    var col = t.column(x, z);
                    check(Double.isFinite(col.surface()) && col.surface() > 7 && col.surface() < 315, "out of world");
                    check(col.density(-64) > 0 && col.density(319) < 0, "density bounds");
                    if (col.hasWater()) {
                        wetColumns++;
                        check(col.waterLevel() > col.waterBottom(), "empty water volume");
                        int bedProbe = (int)Math.floor(col.waterBottom()) - 1;
                        check(col.density(bedProbe) > 0 || col.networkWaterAt(bedProbe), "unplanned perforation of lake floor");
                    }
                    if (col.cavityRoof() > col.cavityFloor()) {
                        cavities++;
                        check(col.surface() - col.cavityRoof() >= 5, "unsupported cave roof");
                        check(col.density((col.cavityFloor() + col.cavityRoof()) / 2) < 0, "cave not carved");
                    }
                }
            }
        }
        check(lakes > 100 && wetColumns > 500, "hydrology not realized");
        check(cavities > 0, "no underground geometry");
        check(minDepth < 10 && maxDepth > 45, "depth history lacks range");
        check(!terrain.column(300, 300).equals(terrain(43, "typical_landscape").column(300, 300)), "seed ignored by geometry");
        check(terrain.column(-900, 170).equals(terrain(42, "typical_landscape").column(-900, 170)), "nondeterministic columns");
        System.out.printf("GEOMETRY_TEST_OK assertions=%d lakes=%d wet_columns=%d cavities=%d depths=%.1f..%.1f seam=%.4f elapsed_ms=%.1f%n",
            assertions, lakes, wetColumns, cavities, minDepth, maxDepth, worstSeam, (System.nanoTime() - start) / 1e6);
    }

    private static void check(boolean ok, String message) {
        assertions++;
        if (!ok) throw new AssertionError(message);
    }
}
