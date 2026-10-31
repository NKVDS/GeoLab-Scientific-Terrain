package com.geolab.worldgen.v5;

/** Fixed seed-73 feasibility geometry, in grid coordinates; not a calibrated origin. */
final class V5S1InheritedRidgeSaddle {
    private V5S1InheritedRidgeSaddle() {}

    static double elevation(double x, double z, double original, double anchor, boolean saddle) {
        // Support x=4..15, z=9..15; unchanged at the support and domain edges.
        double along = smooth((x - 4) / 2) * smooth((15 - x) / 2);
        double across = smooth((z - 9) / 2) * smooth((15 - z) / 2);
        double weight = along * across;
        double[] heights = { -12, 0, 12, 24, 16, 8, 16, 24, 12, 0, -12, -24 };
        double p = Math.max(0, Math.min(11, x - 4));
        int i = Math.min(10, (int) Math.floor(p));
        double t = p - i;
        double longitudinal = heights[i] * (1 - t) + heights[i + 1] * t;
        // The control retains both peaks and fills the central dip to the peak height.
        if (!saddle) longitudinal += 16 * Math.max(0, 1 - Math.abs(x - 9) / 2);
        double target = anchor + longitudinal - 6 * Math.abs(z - 12);
        return original + weight * (target - original);
    }

    private static double smooth(double x) {
        double t = Math.max(0, Math.min(1, x));
        return t * t * (3 - 2 * t);
    }
}
