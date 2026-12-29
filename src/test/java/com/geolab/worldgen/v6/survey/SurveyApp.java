// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.survey;

import com.geolab.worldgen.v6.carrier.V6CommandDiagnostics;
import com.geolab.worldgen.v6.carrier.V6ObservationSearch;
import java.util.Arrays;
import java.util.Locale;

/** Small desktop-free launcher. All three operations use the game model directly. */
public final class SurveyApp {
    private SurveyApp() {}

    public static void main(String[] args) throws Exception {
        System.setProperty("java.awt.headless", "true");
        if (args.length == 0 || args[0].equals("--help")) {
            System.out.println("""
                    GeoLab / Alpine survey   ·   Java 25   ·   AGPL-3.0-only
                    survey [directory [seed x z [thermal latitude moisture season skeleton]]]
                    locate seed x z radius [thermal latitude moisture season skeleton]
                    explain seed x z [thermal latitude moisture season skeleton]
                    Defaults for survey and climate: 73  -421  -358  Dc 42.5 Im-B w DEEPLY_INCISED_RANGE
                    With no directory, survey writes five field sheets in a new build/v6-survey folder.
                    This is an offline model utility. It cannot be installed as a Minecraft mod.
                    """);
            return;
        }
        if (args[0].equals("survey")) {
            V6TerrainSurvey.main(Arrays.copyOfRange(args, 1, args.length));
            return;
        }
        boolean locate = args[0].equals("locate");
        int count = locate ? 5 : 4;
        if ((!locate && !args[0].equals("explain")) || (args.length != count && args.length != count + 5)) {
            throw new IllegalArgumentException("Use --help for survey, locate and explain usage.");
        }
        long seed = Long.parseLong(args[1]);
        int x = V6TerrainSurvey.coordinate(args[2]), z = V6TerrainSurvey.coordinate(args[3]);
        var engine = V6TerrainSurvey.engine(seed, args, count);
        if (locate) {
            var bounds = new V6ObservationSearch.Bounds(-29_999_984, -29_999_984, 29_999_983, 29_999_983);
            var result = V6ObservationSearch.searchSituation(engine, "tarn", x + .5, z + .5,
                    Integer.parseInt(args[4]), bounds, () -> false);
            System.out.println(result.status() + " domains=" + result.visitedDomains());
            result.match().ifPresent(m -> {
                System.out.printf(Locale.ROOT, "target=%d,%d,%d shore=%d,%d,%d distance=%.2f m%n%s%n",
                        m.targetX(), m.targetY(), m.targetZ(), m.landingX(), m.landingY(), m.landingZ(),
                        m.distanceMetres(), m.detailSummary());
                System.out.println("/geolab explain " + m.targetX() + " " + m.targetZ());
            });
        } else {
            V6CommandDiagnostics.buildExplainReport(engine, x, z).lines().forEach(System.out::println);
        }
    }
}
