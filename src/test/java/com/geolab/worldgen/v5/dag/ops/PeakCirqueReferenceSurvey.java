package com.geolab.worldgen.v5.dag.ops;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.function.Consumer;

/** Geometry-only check on real terrain. The DTM cannot supply paleo ice or wall receipts. */
final class PeakCirqueReferenceSurvey {
    private static final String HEADER = "east_m,north_m,surface_m";
    private static final int SPACING = CirqueWallHistory.SPACING;
    private static final int WIDE_FLANK_REACH = 5;
    private static final int BORDER = Math.max(CirqueSourceProfile.OUTLET_REACH, WIDE_FLANK_REACH + 2);

    static void report(Path directory) throws IOException {
        for (String name : new String[]{"cwm-clyd", "cwm-cneifion", "cwm-idwal"}) {
            Grid grid = Grid.read(directory.resolve(name + ".csv"));
            if (name.equals("cwm-idwal")) grid = grid.centerSubset(67);
            report(directory, name, grid, 1, "-legacy");
            report(directory, name, grid, WIDE_FLANK_REACH, "");
        }
    }

    static void reportBasins(Path directory) throws IOException {
        for (String name : new String[]{"cwm-clyd", "cwm-cneifion", "cwm-idwal"}) {
            var grid = Grid.read(directory.resolve(name + ".csv"));
            var drainage = new CirqueDrainageBasins(grid.side, SPACING, grid.bed);
            int matches = 0;
            try (var writer = Files.newBufferedWriter(directory.resolve(name + "-basins.csv"))) {
                writer.write("outlet_e,outlet_n,floor_nodes,upstream_nodes,width_m,length_m,head_m,left_m,right_m,drop_m\n");
                for (int i = 0; i < grid.bed.length; i++) {
                    var basin = drainage.measure(i);
                    if (basin == null) continue;
                    matches++;
                    writer.write(String.format(Locale.ROOT, "%d,%d,%d,%d,%.1f,%.1f,%.1f,%.1f,%.1f,%.2f%n",
                            grid.east(i), grid.north(i), basin.floor().cardinality(), basin.upstreamCells(),
                            basin.floorWidth(), basin.floorLength(), basin.headRelief(), basin.leftRelief(),
                            basin.rightRelief(), basin.outletDrop()));
                }
            }
            System.out.printf("OBSERVED_DRAINAGE_BASINS site=%s side=%d matching_outlet_nodes=%d%n",
                    name, grid.side, matches);
            if (name.equals("cwm-idwal")) verifyIdwal(directory, grid, drainage);
        }
    }

    private static void verifyIdwal(Path directory, Grid grid, CirqueDrainageBasins drainage) throws IOException {
        // National Trust and Geograph locate the stream in this part of the shore.
        // This 24 m node is the last sampled point near lake level, not a surveyed cirque boundary.
        int mouth = grid.nodeAt(264672, 359832);
        int lake = grid.nodeAt(264432, 359232);
        int legacyFalseMouth = grid.nodeAt(264144, 359160);
        var basin = drainage.measure(mouth, detail -> System.out.println("IDWAL_OUTFLOW " + detail));
        boolean crossesMouth = false;
        try (var writer = Files.newBufferedWriter(directory.resolve("cwm-idwal-lake-route.csv"))) {
            writer.write("east_m,north_m,surface_m,routing_m\n");
            for (int node = lake; node >= 0; node = drainage.downstream(node)) {
                crossesMouth |= node == mouth;
                writer.write(String.format(Locale.ROOT, "%d,%d,%.3f,%.3f%n", grid.east(node), grid.north(node),
                        grid.bed[node], drainage.routingElevation(node)));
            }
        }
        if (basin == null || !crossesMouth || !basin.floor().get(lake)
                || drainage.measure(legacyFalseMouth) != null || drainage.measure(lake) != null)
            throw new AssertionError("Idwal comparison: route must cross the northern outlet and reject the control points");
        try (var writer = Files.newBufferedWriter(directory.resolve("cwm-idwal-outflow-floor.csv"))) {
            writer.write("east_m,north_m\n");
            for (int i = basin.floor().nextSetBit(0); i >= 0; i = basin.floor().nextSetBit(i + 1))
                writer.write(grid.east(i) + "," + grid.north(i) + "\n");
        }
        System.out.println("IDWAL_OUTFLOW_OK north_slot=true lake_interior_rejected=true west_false_mouth_rejected=true");
    }

    private static void report(Path directory, String name, Grid grid, int flankReach, String suffix)
            throws IOException {
        double[] hypotheticalIce = new double[grid.bed.length];
        Arrays.fill(hypotheticalIce, 1.0);
        var counter = new FurthestGate();
        int[] counts = new int[CirqueSourceProfile.Gate.values().length];
        try (var writer = Files.newBufferedWriter(directory.resolve(name + suffix + "-profiles.csv"))) {
            writer.write("toe_e,toe_n,back_e,back_n,mouth_e,mouth_n,wall_grade,floor_grade,lip_m,outlet_drop_m\n");
            for (int z = BORDER; z < grid.side - BORDER; z++) for (int x = BORDER; x < grid.side - BORDER; x++) {
                int toe = z * grid.side + x;
                for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                    if (dx == 0 && dz == 0) continue;
                    int back = toe + dx + dz * grid.side;
                    counter.reached = -1;
                    // The local rocky side supplies the inland direction only; it is not a measured summit.
                    var profile = CirqueSourceProfile.measure(grid.side, back, toe, dx, dz, i -> grid.bed[i],
                            hypotheticalIce, counter, flankReach);
                    for (int i = 0; i <= counter.reached; i++) counts[i]++;
                    if (profile != null)
                        writer.write(String.format(Locale.ROOT, "%d,%d,%d,%d,%d,%d,%.6f,%.6f,%.3f,%.3f%n",
                                grid.east(toe), grid.north(toe), grid.east(back), grid.north(back),
                                grid.east(profile.mouth()), grid.north(profile.mouth()), profile.wallGrade(),
                                profile.floorGrade(), profile.lipRise(), profile.outletDrop()));
                }
            }
        }
        System.out.printf("OBSERVED_CIRQUE_GEOMETRY site=%s side=%d flank_reach=%d gates=%s counts=%s%n",
                name, grid.side, flankReach, Arrays.toString(CirqueSourceProfile.Gate.values()), Arrays.toString(counts));
    }

    private static final class FurthestGate implements Consumer<CirqueSourceProfile.Gate> {
        int reached;

        @Override
        public void accept(CirqueSourceProfile.Gate gate) { reached = Math.max(reached, gate.ordinal()); }
    }

    private record Grid(int side, int minEast, int maxNorth, double[] bed) {
        int east(int node) { return minEast + node % side * SPACING; }
        int north(int node) { return maxNorth - node / side * SPACING; }
        int nodeAt(int east, int north) {
            int x = (east - minEast) / SPACING, z = (maxNorth - north) / SPACING;
            int index = z * side + x;
            if (x < 0 || z < 0 || x >= side || z >= side || east(index) != east || north(index) != north)
                throw new IllegalArgumentException("Missing reference node " + east + "," + north);
            return index;
        }

        Grid centerSubset(int width) {
            if (side < width || (side - width) % 2 != 0)
                throw new IllegalArgumentException("Cannot reproduce centred reference window");
            int delta = (side - width) / 2;
            double[] subset = new double[width * width];
            for (int z = 0; z < width; z++)
                System.arraycopy(bed, (delta + z) * side + delta, subset, z * width, width);
            return new Grid(width, minEast + delta * SPACING, maxNorth - delta * SPACING, subset);
        }

        static Grid read(Path file) throws IOException {
            var lines = Files.readAllLines(file);
            int count = lines.size() - 1;
            int side = (int) Math.sqrt(count);
            if (side * side != count || side <= 2 * BORDER || !HEADER.equals(lines.getFirst()))
                throw new IOException("Invalid terrain grid: " + file);
            var first = lines.get(1).split(",", -1);
            double[] bed = new double[count];
            var grid = new Grid(side, Integer.parseInt(first[0]), Integer.parseInt(first[1]), bed);
            for (int i = 0; i < count; i++) {
                var row = lines.get(i + 1).split(",", -1);
                if (row.length != 3 || Integer.parseInt(row[0]) != grid.east(i)
                        || Integer.parseInt(row[1]) != grid.north(i)
                        || !Double.isFinite(bed[i] = Double.parseDouble(row[2])))
                    throw new IOException("Invalid terrain row " + (i + 2) + ": " + file);
            }
            return grid;
        }
    }

    private PeakCirqueReferenceSurvey() {}
}
