package com.geolab.worldgen;

import static com.geolab.worldgen.AlpineRegionPlanner.*;

/** Samples the full water route and lake margins, not only lake centers. */
public final class AlpineHydrologyTest {
    private static int assertions;
    public static void main(String[] args) {
        AlpineTerrain terrain = new AlpineTerrain(937135, "typical_landscape", (x, z) -> 100 + 25 * Math.sin(x / 210) * Math.cos(z / 170));
        int surfaceRoutes = 0, coveredRoutes = 0, wet = 0, exposures = 0;
        for (int rx = -8; rx <= 8; rx++) for (int rz = -8; rz <= 8; rz++) {
            Plan p = terrain.planner().plan(rx, rz);
            for (var exposure : terrain.network(p).exposures()) {
                exposures++;
                check(!exposure.feed().equals(exposure.returnPoint()), "same inlet and return");
                for (var cell : exposure.surfaceWater()) {
                    var c = terrain.column(cell.x(),cell.z());
                    check(c.surface() < cell.y() && c.networkWaterAt(cell.y()), "surface exposure lost");
                }
            }
            for (Event route : p.events()) {
                if (route.kind() != Kind.SEEPAGE_LINK && route.kind() != Kind.DEBRIS_SEEPAGE_LINK) continue;
                var physical = terrain.network(p).links().stream().filter(link -> link.eventId() == route.id()).findFirst().orElseThrow();
                check(physical.branches().size() >= 4, "missing seepage branches");
                for (var branch : physical.branches()) {
                    SeepageNetwork.requireFaceConnected(branch.voxels());
                    for (var voxel : branch.voxels()) {
                        var c = terrain.column(voxel.x(), voxel.z());
                        check(c.networkWaterAt(voxel.y()), "network water lost");
                        check(c.density(voxel.y()) < 0, "sealed seepage path");
                    }
                }
                if (physical.style() == SeepageNetwork.Style.COLLAPSED_COLLECTOR) {
                    check(physical.chambers() > 0, "collapse event without collapse geometry"); coveredRoutes++;
                } else surfaceRoutes++;
            }
            // Dense sampling around entire basins catches later bank operations
            // accidentally filling an already-carved neighboring water volume.
            for (Event lake : p.events(Kind.LAKE_BASIN)) {
                int size = (int)Math.ceil(lake.width() * 1.1);
                for (int dx = -size; dx <= size; dx += 3) for (int dz = -size; dz <= size; dz += 3) {
                    int x = (int)Math.floor(lake.start().x()) + dx, z = (int)Math.floor(lake.start().z()) + dz;
                    var c = terrain.column(x, z);
                    if (!c.hasWater()) continue;
                    int y = (int)Math.ceil(c.waterLevel()) - 1;
                    if (y <= c.waterBottom()) continue;
                    wet++;
                    check(c.density(y) < 0, "water assigned inside rock " + p.key() + " " + x + "," + y + "," + z);
                    for (int[] offset : new int[][]{{1,0},{-1,0},{0,1},{0,-1}}) {
                        var neighbor = terrain.column(x + offset[0], z + offset[1]);
                        check(neighbor.hasWater() || neighbor.networkWaterAt(y) || neighbor.density(y) >= 0,
                            "unplanned bank leak " + p.key() + " " + x + "," + y + "," + z
                                + " offset=" + java.util.Arrays.toString(offset) + " source=" + c + " neighbor=" + neighbor);
                    }
                }
            }
        }
        check(surfaceRoutes > 30 && coveredRoutes > 5 && wet > 1000, "insufficient water coverage");
        System.out.printf("HYDROLOGY_TEST_OK assertions=%d fine_networks=%d collapsed_networks=%d wet_columns=%d exposures=%d%n", assertions, surfaceRoutes, coveredRoutes, wet, exposures);
    }

    private static void check(boolean ok, String message) {
        assertions++;
        if (!ok) throw new AssertionError(message);
    }
}
