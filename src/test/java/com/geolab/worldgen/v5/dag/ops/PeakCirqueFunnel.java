package com.geolab.worldgen.v5.dag.ops;

import java.util.Arrays;
import java.util.Locale;
import java.util.function.IntToDoubleFunction;

/** Reports which production cirque checks pass, without treating directions as distinct cirques. */
final class PeakCirqueFunnel {
    private PeakCirqueFunnel() {}

    static void report(SeededCirqueHistory.Window window, int seed, int x, int z) {
        int side = window.input().side(), centre = z * side + x;
        var bed = window.input().bed();
        var result = window.result();
        IntToDoubleFunction surface = i -> bed[i] - result.wallCut()[i] - result.bedCut()[i]
                + (result.depositedSolid()[i] + result.remainingAlluvialSolid()[i]) / CirqueWallHistory.SOLID_FRACTION;
        int radius = CirqueSummitSources.RADIUS, reach = CirqueSourceProfile.Gate.values().length;
        double[] maxBySector = new double[8], closestCut = new double[8];
        Arrays.fill(closestCut, Double.POSITIVE_INFINITY);
        int[] surviving = new int[reach], regardlessOfCut = new int[reach];
        int n = 0, warmNodes = 0;
        double maxBasalCut = 0, maxBasalMargin = Double.NEGATIVE_INFINITY;
        var progress = new FurthestGate();
        for (int v = -radius; v <= radius; v++) for (int u = -radius; u <= radius; u++) {
            if (u * u + v * v > radius * radius) continue;
            int toe = centre + u + v * side;
            if (result.temperateStages()[toe] > 0) warmNodes++;
            if (result.occupiedStages()[toe] > 0)
                maxBasalMargin = Math.max(maxBasalMargin, result.maxBasalMarginC()[toe]);
            maxBasalCut = Math.max(maxBasalCut, result.bedCut()[toe]);
            if (bed[toe] >= bed[centre] || result.transportedIce()[toe] <= 0) continue;
            int sector = Math.floorMod((int) Math.round(Math.atan2(v,u) * 4 / Math.PI), 8);
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                if (u * dx + v * dz >= 0 || bed[toe + dx + dz * side] >= bed[centre]) continue;
                double cut = result.wallFromToe(toe, dx, dz);
                maxBySector[sector] = Math.max(maxBySector[sector], cut);
                if (cut >= 1) {
                    n++;
                    double distance = Math.hypot(u + dx, v + dz) * CirqueWallHistory.SPACING;
                    closestCut[sector] = Math.min(closestCut[sector], distance);
                }
                progress.reached = -1;
                CirqueSourceProfile.measure(side, centre, toe, dx, dz, surface, result.transportedIce(), progress);
                for (int i = 0; i <= progress.reached; i++) {
                    regardlessOfCut[i]++;
                    if (cut >= 1) surviving[i]++;
                }
            }
        }
        int wx = (window.minNodeX() + x) * CirqueWallHistory.SPACING;
        int wz = (window.minNodeZ() + z) * CirqueWallHistory.SPACING;
        System.out.printf(Locale.ROOT,
                "SUMMIT_CIRQUE_FUNNEL seed=%d x=%d z=%d cut_pairs=%d max_cut_m_E_to_SE_clockwise=%s"
                        + " nearest_metre_cut_m=%s gates=%s surviving=%s regardless_of_cut=%s"
                        + " warm_nodes=%d max_basal_margin_c=%.4f max_basal_cut_m=%.4f%n",
                seed, wx, wz, n, Arrays.toString(maxBySector), Arrays.toString(closestCut),
                Arrays.toString(CirqueSourceProfile.Gate.values()), Arrays.toString(surviving),
                Arrays.toString(regardlessOfCut), warmNodes,
                maxBasalMargin == Double.NEGATIVE_INFINITY ? Double.NaN : maxBasalMargin, maxBasalCut);
    }

    private static final class FurthestGate implements java.util.function.Consumer<CirqueSourceProfile.Gate> {
        private int reached;

        @Override
        public void accept(CirqueSourceProfile.Gate gate) {
            reached = Math.max(reached, gate.ordinal());
        }
    }
}
