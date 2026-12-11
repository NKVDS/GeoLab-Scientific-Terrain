package com.geolab.worldgen.v5.dag.ops;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;

/** Replays terrain-only basin geometry before any peak wall is required to have an ice or rock debit. */
final class PeakCirqueGeometryAudit {
    private static final int SPACING = CirqueWallHistory.SPACING;
    private static final int TOE_RADIUS = CirqueSummitSources.RADIUS;
    private static final int[] RADII = {CirqueSummitSources.supportRadius(CirqueSummitSources.SourceMode.DRAINAGE_BASINS), 33, 54};
    private static final int[][] PEAKS_73 = {{72, 744}, {0, 600}, {-288, 912}};
    private static final int[][] PEAKS_74 = {{-120, 816}, {-192, 576}, {-288, 840}};

    static void report(Path build, String model) throws IOException {
        for (String name : List.of("cwm-clyd", "cwm-cneifion", "cwm-idwal")) {
            Grid grid = read(build.resolve("cirque-reference").resolve(name + ".csv"), true);
            var drainage = new CirqueDrainageBasins(grid.side, SPACING, grid.before);
            // Only the Idwal north outflow is independently checked against mapped drainage.
            if (name.equals("cwm-idwal")) {
                int mouth = grid.at(264672, 359832);
                var basin = drainage.measure(mouth);
                if (basin == null || drainage.measure(grid.at(264144, 359160)) != null
                        || drainage.measure(grid.at(264432, 359232)) != null)
                    throw new AssertionError("Lost the surveyed Idwal outlet or its negative controls");
                printBasin(name, grid, basin, "mapped_outflow");
            } else {
                for (int i = 0; i < grid.before.length; i++) {
                    var basin = drainage.measure(i);
                    if (basin != null) printBasin(name, grid, basin, "candidate_only");
                }
            }
        }
        for (int seed : new int[]{73, 74}) {
            var grid = read(build.resolve("cirque-scale-" + model + "-" + seed + ".csv"), false);
            for (int[] peak : seed == 73 ? PEAKS_73 : PEAKS_74) for (int radius : RADII) {
                var local = grid.window(peak[0], peak[1], radius);
                reportNearPeak(seed, local, local.before, radius, "antecedent_bed");
                reportNearPeak(seed, local, local.after, radius, "evolved_surface");
            }
        }
    }

    private static void reportNearPeak(int seed, Grid grid, double[] surface, int radius, String stage) {
        var basins = new CirqueDrainageBasins(grid.side, SPACING, surface);
        int centre = radius * grid.side + radius;
        var outlets = new BitSet(surface.length);
        var steepToes = new BitSet(surface.length);
        for (int z = -TOE_RADIUS; z <= TOE_RADIUS; z++) for (int x = -TOE_RADIUS; x <= TOE_RADIUS; x++) {
            if (x * x + z * z > TOE_RADIUS * TOE_RADIUS) continue;
            int toe = centre + z * grid.side + x;
            if (surface[toe] >= surface[centre]) continue;
            boolean steep = false;
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                if (dx * x + dz * z >= 0) continue;
                int wall = toe + dz * grid.side + dx;
                if (surface[wall] < surface[centre] && CirqueDrainageBasins.steepWall(surface[wall] - surface[toe],
                        SPACING * Math.hypot(dx, dz))) steep = true;
            }
            if (!steep) continue;
            steepToes.set(toe);
            for (int mouth = basins.downstream(toe); mouth >= 0; mouth = basins.downstream(mouth)) {
                if (x * (mouth % grid.side - toe % grid.side) + z * (mouth / grid.side - toe / grid.side) > 0)
                    outlets.set(mouth);
            }
        }
        var rejected = new EnumMap<CirqueDrainageBasins.Rejection, Integer>(CirqueDrainageBasins.Rejection.class);
        var matches = new ArrayList<CirqueDrainageBasins.Basin>();
        for (int mouth = outlets.nextSetBit(0); mouth >= 0; mouth = outlets.nextSetBit(mouth + 1)) {
            var basin = basins.measure(mouth, null, key -> rejected.merge(key, 1, Integer::sum));
            if (basin != null) matches.add(basin);
        }
        long sectors = 0;
        for (var basin : matches) {
            var shared = (BitSet) basin.upstream().clone();
            shared.and(steepToes);
            for (int i = shared.nextSetBit(0); i >= 0; i = shared.nextSetBit(i + 1)) {
                int sector = (int)Math.round(4 * Math.atan2(i / grid.side - radius, i % grid.side - radius) / Math.PI) & 7;
                sectors |= 1L << sector;
            }
        }
        String name = "seed=" + seed + " peak=" + grid.x(centre) + "," + grid.z(centre)
                + " stage=" + stage + " radius_m=" + radius * SPACING;
        System.out.printf("CIRQUE_GEOMETRY %s steep_toes=%d outlets=%d matching_outlets=%d steep_sector_mask=%02x rejected=%s%n",
                name, steepToes.cardinality(), outlets.cardinality(), matches.size(), sectors, rejected);
        matches.stream().max(java.util.Comparator.comparingInt(b -> b.floor().cardinality()))
                .ifPresent(basin -> printBasin(name, grid, basin, "largest_floor"));
    }

    private static void printBasin(String name, Grid grid, CirqueDrainageBasins.Basin basin, String role) {
        System.out.printf(Locale.ROOT, "CIRQUE_GEOMETRY_BASIN %s role=%s outlet=%d,%d floor_m2=%d "
                        + "width_m=%.1f length_m=%.1f head_m=%.1f left_m=%.1f right_m=%.1f drop_m=%.2f%n",
                name, role, grid.x(basin.outlet()), grid.z(basin.outlet()), basin.floor().cardinality() * SPACING * SPACING,
                basin.floorWidth(), basin.floorLength(), basin.headRelief(), basin.leftRelief(), basin.rightRelief(), basin.outletDrop());
    }

    private static Grid read(Path path, boolean surveyed) throws IOException {
        var rows = Files.readAllLines(path);
        int count = rows.size() - 1, side = (int)Math.sqrt(count), sign = surveyed ? -1 : 1;
        String header = surveyed ? "east_m,north_m,surface_m" : "x_m,z_m,antecedent_bed_m,surface_m,";
        if (side < 3 || side * side != count || !rows.getFirst().startsWith(header))
            throw new IOException("Invalid grid " + path);
        var first = rows.get(1).split(",");
        double[] before = new double[count], after = surveyed ? before : new double[count];
        var grid = new Grid(side, Integer.parseInt(first[0]), Integer.parseInt(first[1]), sign, before, after);
        for (int i = 0; i < count; i++) {
            var row = rows.get(i + 1).split(",");
            if (Integer.parseInt(row[0]) != grid.x(i) || Integer.parseInt(row[1]) != grid.z(i))
                throw new IOException("Unaligned grid node " + i + " in " + path);
            before[i] = Double.parseDouble(row[2]);
            if (!surveyed) after[i] = Double.parseDouble(row[3]);
        }
        return grid;
    }

    private record Grid(int side, int x0, int z0, int sign, double[] before, double[] after) {
        int x(int i) { return x0 + (i % side) * SPACING; }
        int z(int i) { return z0 + (i / side) * SPACING * sign; }
        int at(int x, int z) {
            int col = (x - x0) / SPACING, row = sign * (z - z0) / SPACING, i = row * side + col;
            if (col < 0 || col >= side || row < 0 || row >= side || x(i) != x || z(i) != z)
                throw new IllegalArgumentException("Missing node " + x + "," + z);
            return i;
        }
        Grid window(int x, int z, int radius) {
            int dx = radius * SPACING, side2 = 2 * radius + 1;
            int start = at(x - dx, z - sign * dx);
            at(x + dx, z + sign * dx);
            double[] previous = new double[side2 * side2], current = previous.clone();
            for (int row = 0; row < side2; row++) {
                System.arraycopy(before, start + row * side, previous, row * side2, side2);
                System.arraycopy(after, start + row * side, current, row * side2, side2);
            }
            return new Grid(side2, x - dx, z - sign * dx, sign, previous, current);
        }
    }

    private PeakCirqueGeometryAudit() {}
}
