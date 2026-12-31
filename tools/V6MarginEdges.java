// SPDX-License-Identifier: AGPL-3.0-only
// java -cp GeoLabSurvey.jar tools/V6MarginEdges.java format10 format11
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.survey.SurveyPalette;
import com.geolab.worldgen.v6.survey.V6TerrainSurvey;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Check changes on the edge of a cropped survey against actual ice voxels beyond it. */
final class V6MarginEdges {
    static boolean ice(V6ColumnProfile p, int y) {
        if (y <= p.bedrockTopY() || y > p.solidOrIceTopY()) return false;
        return switch (p.materialWithStrata(y, null, SurveyPalette.NAMES)) {
            case "packed", "blue", "ice" -> true;
            default -> false;
        };
    }

    static int[] check(Path dir, int format) throws Exception {
        var meta = new Properties();
        try (var in = Files.newBufferedReader(dir.resolve("survey.properties"))) {
            meta.load(in);
        }
        if (Integer.parseInt(meta.getProperty("format")) != format) throw new AssertionError("Wrong format");
        var climate = new String[]{"thermal", "latitude", "moisture", "season", "skeleton"};
        for (int i = 0; i < climate.length; i++) climate[i] = meta.getProperty(climate[i]);
        var engine = V6TerrainSurvey.engine(Long.parseLong(meta.getProperty("seed")), climate, 0, format);
        int side = Integer.parseInt(meta.getProperty("side_m"));
        int xmin = Integer.parseInt(meta.getProperty("x")) - side/2;
        int zmin = Integer.parseInt(meta.getProperty("z")) - side/2;
        int[] margins = new int[4 * (side-1)];
        int n = 0;
        try (var lines = Files.newBufferedReader(dir.resolve("columns.csv"))) {
            if (!lines.readLine().split(",")[14].equals("ice_m")) throw new AssertionError("Unexpected columns");
            for (int row = 0; row < side*side; row++) {
                String line = lines.readLine();
                int i = row % side, j = row / side;
                if (i != 0 && i != side-1 && j != 0 && j != side-1) continue;
                var fields = line.split(",");
                int x = i + xmin, z = j + zmin;
                var p = engine.projectColumn(x, z);
                if (x != Integer.parseInt(fields[0]) || z != Integer.parseInt(fields[1])
                        || p.bedrockTopY() != Integer.parseInt(fields[4])
                        || p.iceThicknessBlocks() != Integer.parseInt(fields[14]))
                    throw new AssertionError("Point and chunk disagree at " + x + "," + z);
                int depth = p.iceThicknessBlocks();
                if (depth > 0) {
                    boolean touching = false;
                    for (var q : new V6ColumnProfile[]{engine.projectColumn(x-1, z), engine.projectColumn(x+1, z),
                            engine.projectColumn(x, z-1), engine.projectColumn(x, z+1)}) {
                        for (int y = p.bedrockTopY()+1; y <= p.solidOrIceTopY(); y++) {
                            if (ice(p, y) && ice(q, y)) {
                                touching = true;
                                break;
                            }
                        }
                        if (touching) break;
                    }
                    margins[n] = touching ? depth : -depth;
                }
                n++;
            }
        }
        if (n != margins.length) throw new AssertionError("Missing perimeter");
        engine.invalidateCaches();
        return margins;
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("format10 format11");
        for (String site : new String[]{"geo", "ridge", "firn", "cold", "portal", "pond"}) {
            int[] old = check(Path.of(args[0], site), 10);
            int[] next = check(Path.of(args[1], site), 11);
            int changed = 0, volume = 0, kept = 0;
            for (int i = 0; i < old.length; i++) {
                if (old[i] == next[i]) {
                    if (old[i] < 0) kept++;
                    continue;
                }
                if (old[i] >= 0 || old[i] < -4 || next[i] != 0)
                    throw new AssertionError("Lost edge contact in " + site + " at " + i);
                changed++;
                volume -= old[i];
            }
            System.out.printf("V6_EDGE_OK site=%s perimeter=%d removed=%d volume=%d retained_islands=%d%n",
                    site, old.length, changed, volume, kept);
        }
    }
}
