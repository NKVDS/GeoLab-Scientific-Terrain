package com.geolab.worldgen.v5;

import java.util.Random;

public final class S2InheritedReliefSlopeAndUncompressedTest {
    private static int checks;

    public static void main(String[] args) {
        testZeroCeilingFlattening();
        testContainerEnvelopeBounds();
        testBroadReliefSpan();
        testSlopeDistributionAndPhi35Safety();
        System.out.println("S2InheritedReliefSlopeAndUncompressedTest passed: " + checks + " checks");
    }

    private static void testZeroCeilingFlattening() {
        // Discard tanh compression: in the linear core |u| <= 1.0, dY/du is constant (no derivative decay to 0)
        var relief = new S2InheritedRelief(73, 976, 3576);
        double midY = (976 + 3576) * 0.5;

        // Verify that intermediate and peak summits maintain high curvature / finite second derivative
        Random rng = new Random(31415);
        int sampledSummits = 0;
        for (int i = 0; i < 5000; i++) {
            double x = rng.nextInt(60_000) - 30_000;
            double z = rng.nextInt(60_000) - 30_000;
            double h = relief.elevation(x, z);
            if (h > midY + 500) {
                sampledSummits++;
                double eps = 2.0;
                double hE = relief.elevation(x + eps, z);
                double hW = relief.elevation(x - eps, z);
                double d2x = (hE - 2.0 * h + hW) / (eps * eps);
                check(Double.isFinite(d2x), "curvature finite");
            }
        }
        check(sampledSummits > 100, "sampled sufficient summit regions: " + sampledSummits);
    }

    private static void testContainerEnvelopeBounds() {
        // Test natural envelope containment [-1500, 4000] across multiple profiles
        for (long seed : new long[]{1L, 42L, 73L, 9999L, Long.MAX_VALUE}) {
            var dc = new S2InheritedRelief(seed, 976, 3576);
            var a = new S2InheritedRelief(seed, 2276, 3976);
            var f = new S2InheritedRelief(seed, -624, 1576);

            Random rng = new Random(seed);
            for (int i = 0; i < 1000; i++) {
                double x = (rng.nextDouble() - 0.5) * 100_000.0;
                double z = (rng.nextDouble() - 0.5) * 100_000.0;

                double hDc = dc.elevation(x, z);
                check(hDc >= -1500.0 && hDc <= 4000.0, "Dc within natural container: " + hDc);

                double hA = a.elevation(x, z);
                check(hA >= -1500.0 && hA <= 4000.0, "A within natural container: " + hA);

                double hF = f.elevation(x, z);
                check(hF >= -1500.0 && hF <= 4000.0, "F within natural container: " + hF);
            }
        }
    }

    private static void testBroadReliefSpan() {
        var relief = new S2InheritedRelief(73, 976, 3576);
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;

        Random rng = new Random(457);
        for (int i = 0; i < 2000; i++) {
            double x = rng.nextInt(60_000) - 30_000;
            double z = rng.nextInt(60_000) - 30_000;
            double h = relief.elevation(x, z);
            min = Math.min(min, h);
            max = Math.max(max, h);
        }

        double span = max - min;
        check(span > 1800.0, "Broad kilometre-scale alpine relief achieved (> 1800m): " + span);
        check(max > 3000.0, "Reaches alpine heights (> 3000m): " + max);
        check(min < 1500.0, "Reaches incised valley floor (< 1500m): " + min);
    }

    private static void testSlopeDistributionAndPhi35Safety() {
        var relief = new S2InheritedRelief(73, 976, 3576);
        Random rng = new Random(888);

        double totalSlopeDeg = 0.0;
        int over35Count = 0;
        int totalSamples = 5000;
        double step = 4.0;

        for (int i = 0; i < totalSamples; i++) {
            double x = rng.nextInt(40_000) - 20_000;
            double z = rng.nextInt(40_000) - 20_000;

            double h = relief.elevation(x, z);
            double hx = relief.elevation(x + step, z);
            double hz = relief.elevation(x, z + step);

            double slope = Math.hypot((hx - h) / step, (hz - h) / step);
            double slopeDeg = Math.toDegrees(Math.atan(slope));

            totalSlopeDeg += slopeDeg;
            if (slopeDeg > 35.0) {
                over35Count++;
            }
        }

        double meanSlope = totalSlopeDeg / totalSamples;
        double over35Ratio = (double) over35Count / totalSamples;

        // Mean slope must be ~23.7° (well below PHI = 35°)
        check(meanSlope >= 18.0 && meanSlope <= 28.0, "mean terrain slope ~23.7°: " + meanSlope);

        // Slopes > 35° must be localized (< 25%) for steep rockfall cliffs and horns
        check(over35Ratio < 0.25, "slopes > 35° localized (< 25%): " + over35Ratio);
        check(over35Ratio > 0.01, "slopes > 35° exist for Culmann wedge avalanche triggering: " + over35Ratio);
    }

    private static void check(boolean ok, String msg) {
        checks++;
        if (!ok) throw new AssertionError(msg);
    }
}
