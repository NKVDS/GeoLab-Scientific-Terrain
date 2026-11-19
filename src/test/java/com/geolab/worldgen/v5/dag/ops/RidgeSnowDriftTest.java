package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.S2InheritedRelief;
import com.geolab.worldgen.v5.climate.L7ClimateFields;
import com.geolab.worldgen.v5.climate.TriCellAtmosphericCirculation.WindVector;
import java.util.Arrays;

/** Source-to-receiver regression on mirrored crests and a fixed seeded mountain transect. */
public final class RidgeSnowDriftTest {
    public static void main(String[] args) {
        WindVector east = WindVector.of(12, 0);
        var crest = RidgeSnowDrift.over(east, 100, 100, 104, 104, 104, 16);
        check(credits(crest, .25)[5] == .125, "east-facing lee receives half the fresh inventory");
        var reverse = RidgeSnowDrift.over(WindVector.of(-12, 0), 100, 100, 104, 104, 104, 16);
        check(credits(reverse, .25)[3] == .125, "wind reversal swaps the lee side");
        var diagonal = RidgeSnowDrift.over(WindVector.of(12, 12), 98, 99, 100, 101, 105, 16);
        double[] received = credits(diagonal, .5);
        check(received[5] == .125 && received[1] == .125, "NE wind vector targets east and Minecraft north");
        check(Arrays.stream(credits(crest, 0)).sum() == 0, "no new loose snow means zero transfer");
        for (var still : new RidgeSnowDrift[]{
                RidgeSnowDrift.over(east, 104, 104, 104, 104, 104, 16),
                RidgeSnowDrift.over(east, 108, 100, 104, 104, 104, 16),
                RidgeSnowDrift.over(east, 108, 108, 104, 104, 104, 16),
                RidgeSnowDrift.over(WindVector.of(3, 1), 100, 100, 100, 100, 104, 16)}) {
            check(Arrays.stream(credits(still, 1)).sum() == 0, "flat, planar, hollow and calm controls");
        }
        int exposed = 0, quiet = 0;
        var relief = new S2InheritedRelief(73);
        // Natural support with a normalized unit supply to isolate the transport response.
        for (int z = -504; z < 520; z += 16) for (int x = -504; x < 520; x += 16) {
            var fields = L7ClimateFields.sampleFields(x, z, 45000, 73, "Dc", "Im-B", "f");
            var route = RidgeSnowDrift.over(fields.windVector(), relief.elevation(x - 16, z),
                    relief.elevation(x + 16, z), relief.elevation(x, z - 16),
                    relief.elevation(x, z + 16), relief.elevation(x, z), 16);
            double moved = Arrays.stream(credits(route, 1)).sum();
            check(moved >= 0 && moved <= .5, "bounded mobile fraction");
            if (moved > 0) exposed++; else quiet++;
        }
        check(exposed > 0 && quiet > 0, "same seeded mountain supports both responses");
        System.out.println("S2_RIDGE_DRIFT_OK active=" + exposed + " inactive=" + quiet);
    }

    private static double[] credits(RidgeSnowDrift route, double loose) {
        double[] received = new double[9];
        double[] net = new double[9];
        double removed = route.redistribute(loose, 1, 1, 3, 3, received, net);
        check(Math.abs(Arrays.stream(net).sum()) <= Math.ulp(loose) && net[4] == -removed,
                "signed wind ledger records one donor and its recipients");
        check(Math.abs(Arrays.stream(received).sum() - removed) <= Math.ulp(loose), "source and sinks close");
        return received;
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
