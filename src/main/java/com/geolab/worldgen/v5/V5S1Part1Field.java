package com.geolab.worldgen.v5;

/**
 * Deterministic, continuous alpine field used by the playable continuation.
 *
 * <p>The field is deliberately analytic: long ridges, broad U-shaped troughs,
 * cirque hollows and talus aprons are derived from shared coordinate fields,
 * rather than stamped as independent decorations. It is a playable Part 1
 * continuation and does not change the frozen finite S1 history. Surface and
 * snow thresholds are relative to the inherited outlet elevation datum.</p>
 */
public final class V5S1Part1Field {
    public enum Feature { BARE_SLOPE, RIDGE, U_VALLEY, CIRQUE, TALUS }

    public record Sample(double surface, double valleyDepth, double cirqueDepth,
                         double talusRise, int snowLayers, Feature feature) {
        public Sample {
            if (!Double.isFinite(surface) || surface < -2048 || surface > 6142
                    || !Double.isFinite(valleyDepth) || valleyDepth < 0
                    || !Double.isFinite(cirqueDepth) || cirqueDepth < 0
                    || !Double.isFinite(talusRise) || talusRise < 0
                    || snowLayers < 0 || snowLayers > 8 || feature == null)
                throw new IllegalArgumentException("Invalid V5 Part 1 field sample");
        }
    }

    private V5S1Part1Field() {}

    public static Sample sample(long seed, int x, int z) {
        double phase = seed * 0.000173;
        double longWave = 18.0 * Math.sin((x + seed * 0.00031) / 390.0)
                + 14.0 * Math.cos((z - seed * 0.00021) / 315.0)
                + 7.0 * Math.sin((x + z) / 147.0 + phase);
        double ridgeField = 24.0 * Math.abs(Math.sin((x - z * 0.31 + seed * 0.0011) / 245.0))
                + 10.0 * Math.sin((x + z) / 87.0 + phase);
        double valleyOne = 48.0 * gaussian(z - 0.23 * x - 76.0 * Math.sin(phase), 118.0);
        double valleyTwo = 32.0 * gaussian(z + 0.37 * x + 190.0 * Math.cos(phase), 155.0);
        double valleyDepth = Math.max(valleyOne, valleyTwo);
        double cirqueA = 34.0 * gaussian2(x - 420.0 * Math.sin(phase), z + 330.0 * Math.cos(phase), 128.0);
        double cirqueB = 27.0 * gaussian2(x + 610.0 * Math.cos(phase), z - 510.0 * Math.sin(phase), 96.0);
        double cirqueDepth = Math.max(cirqueA, cirqueB);
        double talusA = 12.0 * gaussian2(x - 330.0 * Math.cos(phase), z - 270.0 * Math.sin(phase), 74.0);
        double talusB = 9.0 * gaussian2(x + 540.0 * Math.sin(phase), z + 420.0 * Math.cos(phase), 58.0);
        double talusRise = Math.max(talusA, talusB);
        double surface = 166.0 + longWave + ridgeField - valleyDepth - cirqueDepth + talusRise;
        int snow = snowLayers(surface, x, z, seed, valleyDepth, cirqueDepth);
        Feature feature = cirqueDepth >= 18.0 ? Feature.CIRQUE
                : talusRise >= 5.0 ? Feature.TALUS
                : valleyDepth >= 22.0 ? Feature.U_VALLEY
                : ridgeField >= 19.0 ? Feature.RIDGE : Feature.BARE_SLOPE;
        return new Sample(surface, valleyDepth, cirqueDepth, talusRise, snow, feature);
    }

    private static int snowLayers(double surface, int x, int z, long seed,
                                  double valleyDepth, double cirqueDepth) {
        double cold = clamp((surface - 122.0) / 92.0, 0.0, 1.0);
        double exposure = 0.5 + 0.5 * Math.sin((x * 0.013 - z * 0.009) + seed * 0.00041);
        double shelter = 0.45 * clamp(valleyDepth / 55.0, 0.0, 1.0)
                + 0.35 * clamp(cirqueDepth / 40.0, 0.0, 1.0);
        double deposited = cold * clamp(0.18 + shelter + (1.0 - exposure) * 0.55, 0.0, 1.0);
        if (deposited < 0.32) return 0;
        return Math.min(8, 1 + (int) Math.floor(7.0 * deposited));
    }

    private static double gaussian(double distance, double scale) {
        double t = distance / scale;
        return Math.exp(-t * t);
    }

    private static double gaussian2(double x, double z, double scale) {
        return gaussian(Math.hypot(x, z), scale);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
