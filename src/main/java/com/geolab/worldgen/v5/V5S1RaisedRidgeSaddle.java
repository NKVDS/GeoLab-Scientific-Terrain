package com.geolab.worldgen.v5;

/** Fixed, uncalibrated additive v28 candidate; coordinates are 16 m grid units. */
final class V5S1RaisedRidgeSaddle {
    private V5S1RaisedRidgeSaddle() {}

    static double elevation(double x, double z, double original, boolean saddle) {
        double envelope = smooth((x - 3) / 3) * smooth((16 - x) / 3)
                * smooth((z - 8) / 4) * smooth((16 - z) / 4);
        double peaks = 32 * (tent(x, 7, 2) + tent(x, 11, 2));
        double fill = saddle ? 0 : 32 * tent(x, 9, 2);
        return original + envelope * (48 + peaks + fill);
    }

    private static double tent(double x, double centre, double radius) {
        return Math.max(0, 1 - Math.abs(x - centre) / radius);
    }

    private static double smooth(double x) {
        double t = Math.max(0, Math.min(1, x));
        return t * t * (3 - 2 * t);
    }
}
