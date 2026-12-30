// SPDX-License-Identifier: AGPL-3.0-only
// java -cp GeoLabSurvey.jar tools/V6IceTransects.java 9 10 73 50001 50002 88341
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.survey.V6TerrainSurvey;

/** Same 10 transects per site as the V6.9 survey. Count edge samples including intersections. */
final class V6IceTransects {
    private static final String[][] CLIMATES = {
            {"Dc", "43.0", "Im-C", "w", "DEEPLY_INCISED_RANGE"},
            {"Do", "46.5", "Im-A", "f", "ELEVATED_ALPINE_PLATEAU"},
            {"F", "71.0", "Im-C", "f", "DEEPLY_INCISED_RANGE"}
    };

    public static void main(String[] args) {
        if (args.length < 3) throw new IllegalArgumentException("old_format new_format seed [seed ...]");
        int first = Integer.parseInt(args[0]), last = Integer.parseInt(args[1]);
        if (first >= last) throw new IllegalArgumentException("Expected increasing format numbers");
        System.out.println("seed,climate,format,samples,ice_columns,gross_m,net_m,pairs,gross_gt15,net_gt15,"
                + "top_gt15,max_gross,max_net,max_top");
        for (int i = 2; i < args.length; i++) {
            long seed = Long.parseLong(args[i]);
            for (var climate : CLIMATES) {
                var a = V6TerrainSurvey.engine(seed, climate, 0, first);
                var b = V6TerrainSurvey.engine(seed, climate, 0, last);
                var left = new Stats();
                var right = new Stats();
                for (int k = -5; k < 5; k++) {
                    left.previous = right.previous = null;
                    // Process a whole line on each bus. Alternating per metre would evict
                    // the tectonic stencil on every single projection.
                    var line = new V6ColumnProfile[2432];
                    for (int step = -1216; step < 1216; step++) {
                        int x = k % 2 == 0 ? step : 231 * k + 38;
                        int z = k % 2 == 0 ? k * 236 + 97 : step;
                        line[step + 1216] = a.projectColumn(x, z);
                    }
                    for (var old : line) {
                        int x = old.worldX(), z = old.worldZ();
                        var current = b.projectColumn(x, z);
                        if (old.bedrockTopY() != current.bedrockTopY() || old.surfaceBedrock() != current.surfaceBedrock())
                            throw new AssertionError("Different bed at " + x + "," + z);
                        left.sample(old);
                        right.sample(current);
                    }
                }
                left.print(seed, climate[0], first);
                right.print(seed, climate[0], last);
                a.invalidateCaches();
                b.invalidateCaches();
            }
        }
    }

    private static final class Stats {
        V6ColumnProfile previous;
        int count, ice, gross, net, pairs, gross15, net15, top15, maxGross, maxNet, maxTop;

        static int net(V6ColumnProfile c) {
            return c.iceThicknessBlocks() - c.subglacialCavityBlocks();
        }

        void sample(V6ColumnProfile c) {
            count++;
            if (c.iceThicknessBlocks() > 0) ice++;
            gross += c.iceThicknessBlocks();
            net += net(c);
            if (previous != null && (c.iceThicknessBlocks() > 0 || previous.iceThicknessBlocks() > 0)) {
                int dg = Math.abs(c.iceThicknessBlocks() - previous.iceThicknessBlocks());
                int dn = Math.abs(net(c) - net(previous));
                int dt = Math.abs(c.topY() - previous.topY());
                pairs++;
                if (dg > 15) gross15++;
                if (dn > 15) net15++;
                if (dt > 15) top15++;
                maxGross = Math.max(maxGross, dg);
                maxNet = Math.max(maxNet, dn);
                maxTop = Math.max(maxTop, dt);
            }
            previous = c;
        }

        void print(long seed, String thermal, int format) {
            System.out.printf("%d,%s,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d%n",
                    seed, thermal, format, count, ice, gross, net, pairs, gross15, net15, top15, maxGross, maxNet, maxTop);
        }
    }
}
