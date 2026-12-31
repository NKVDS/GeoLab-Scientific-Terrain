// SPDX-License-Identifier: AGPL-3.0-only
// java -cp GeoLabSurvey.jar tools/V6IceSample.java 50001 50002 88341 63013 71717 52675
import com.geolab.worldgen.v6.survey.V6TerrainSurvey;

/** Fixed lattice per seed. Select by net ice before tracing any bodies. */
final class V6IceSample {
    public static void main(String[] args) {
        System.out.println("seed,format,samples,hits,x,z,net_m");
        for (String key : args) {
            long seed = Long.parseLong(key);
            var engine = V6TerrainSurvey.engine(seed, new String[]{"Dc","42.5","Im-B","w","DEEPLY_INCISED_RANGE"}, 0, 11);
            int bx = 0, bz = 0, peak = 0, hits = 0, sites = 0;
            for (int z = -1024; z <= 1024; z += 128) {
                for (int x = -1024; x <= 1024; x += 128) {
                    var c = engine.projectColumn(x, z);
                    int h = c.iceThicknessBlocks() - c.subglacialCavityBlocks();
                    sites++;
                    if (h > 0) hits++;
                    if (h > peak) {
                        peak = h;
                        bx = x;
                        bz = z;
                    }
                }
            }
            System.out.printf("%d,11,%d,%d,%d,%d,%d%n", seed, sites, hits, bx, bz, peak);
            engine.invalidateCaches();
        }
    }
}
