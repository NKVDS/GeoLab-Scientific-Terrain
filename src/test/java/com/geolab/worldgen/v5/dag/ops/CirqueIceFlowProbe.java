package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.S2GlenShear;
import java.util.Arrays;

/** Bounded, closed-window experiment for ice transport across a snow mass-balance transition. */
final class CirqueIceFlowProbe {
    private static final double GRAVITY_LOAD = 917 * 9.8;
    private static final double SECONDS_PER_YEAR = 365 * 86_400.0;
    private static final double STEP_YEARS = .25;
    private static final double SPACING = CirqueWallHistory.SPACING;
    // Scenario softness for cold ice, to be varied independently of the mass balance.
    private static final double GLEN_A = 2.4e-25;
    private static final int YEARS = 40;

    record Result(double[] ice, double[] cumulativeMelt, double accumulation, double melt, double residual) {}

    static Result evolve(int side, double[] bed, double[] annualBalance, boolean transport) {
        return evolve(side, bed, annualBalance, transport, STEP_YEARS);
    }

    static Result evolve(int side, double[] bed, double[] annualBalance, boolean transport, double stepYears) {
        double[] ice = new double[bed.length];
        double[] change = new double[bed.length];
        double[] cumulativeMelt = new double[bed.length];
        double accumulation = 0;
        double melt = 0;
        for (int step = 0; step < Math.round(YEARS / stepYears); step++) {
            Arrays.fill(change, 0);
            if (transport) {
                for (int z = 0; z < side; z++) {
                    for (int x = 0; x < side; x++) {
                        int i = z * side + x;
                        if (x + 1 < side) transfer(i, i + 1, bed, ice, change, stepYears);
                        if (z + 1 < side) transfer(i, i + side, bed, ice, change, stepYears);
                    }
                }
            }
            for (int i = 0; i < ice.length; i++) {
                double transported = ice[i] + change[i];
                double balance = annualBalance[i] * stepYears;
                double applied = Math.max(-transported, balance);
                ice[i] = transported + applied;
                accumulation += Math.max(0, applied);
                double localMelt = Math.max(0, -applied);
                cumulativeMelt[i] += localMelt;
                melt += localMelt;
            }
        }
        double residual = Arrays.stream(ice).sum() + melt - accumulation;
        if (Math.abs(residual) > 1e-9 * Math.max(1, accumulation))
            throw new AssertionError("ice transport budget did not close: " + residual);
        return new Result(ice, cumulativeMelt, accumulation, melt, residual);
    }

    private static void transfer(int a, int b, double[] bed, double[] ice, double[] change, double stepYears) {
        double difference = (bed[a] + ice[a]) - (bed[b] + ice[b]);
        if (difference == 0) return;
        int donor = difference > 0 ? a : b;
        if (ice[donor] == 0) return;
        int receiver = difference > 0 ? b : a;
        double gradient = Math.abs(difference) / SPACING;
        double forcing = GRAVITY_LOAD * gradient / Math.hypot(1, gradient);
        double normalThickness = ice[donor] / Math.hypot(1, gradient);
        double flux = S2GlenShear.slab(GLEN_A, forcing, normalThickness, 0, 0).fluxPerUnitWidthSquareMetresPerSecond();
        // Bound each of the four exchanges by the donor inventory and the explicit head difference.
        double moved = Math.min(flux * SECONDS_PER_YEAR * stepYears / SPACING,
                .125 * Math.min(ice[donor], Math.abs(difference)));
        change[donor] -= moved;
        change[receiver] += moved;
    }

    static void verify() {
        double[] bed = new double[25], balance = new double[25];
        for (int z = 0; z < 5; z++) {
            for (int x = 0; x < 5; x++) {
                bed[z * 5 + x] = -12 * x;
                balance[z * 5 + x] = x < 2 ? 2 : -.1;
            }
        }
        Result control = evolve(5, bed, balance, false);
        Result flow = evolve(5, bed, balance, true);
        if (control.ice()[12] != 0 || control.melt() != 0 || flow.ice()[12] <= 1
                || flow.cumulativeMelt()[12] <= 0 || flow.accumulation() != control.accumulation())
            throw new AssertionError("only transported ice can occupy and melt in the ablation zone");
        System.out.printf(java.util.Locale.ROOT,
                "CIRQUE_ICE_FLOW_PROBE_OK ablation_zone_ice_m=%.3f ice_melt_m3=%.3f%n",
                flow.ice()[12], flow.melt() * SPACING * SPACING);
    }

    private CirqueIceFlowProbe() {}
}
