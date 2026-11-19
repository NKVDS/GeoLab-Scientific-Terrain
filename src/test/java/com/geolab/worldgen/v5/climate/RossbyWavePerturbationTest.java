package com.geolab.worldgen.v5.climate;

import java.util.Random;

public final class RossbyWavePerturbationTest {
    private static int checks;

    public static void main(String[] args) {
        testDeterminism();
        testAmplitudeBounds();
        testBoundaryAttenuation();
        testContinuityAndGradient();
        System.out.println("RossbyWavePerturbationTest passed: " + checks + " checks");
    }

    private static void testDeterminism() {
        long seed = 987654321L;
        int eqZ = 20_000;
        for (int i = 0; i < 100; i++) {
            double x = i * 250.0;
            double z = i * 150.0;
            double v1 = RossbyWavePerturbation.sample(x, z, eqZ, seed);
            double v2 = RossbyWavePerturbation.sample(x, z, eqZ, seed);
            check(v1 == v2, "sample must be deterministic across calls");
        }
    }

    private static void testAmplitudeBounds() {
        long seed = 42L;
        int eqZ = 0;
        Random rng = new Random(101);
        double maxObserved = 0.0;

        for (int i = 0; i < 50_000; i++) {
            double x = (rng.nextDouble() - 0.5) * 200_000.0;
            double z = (rng.nextDouble() - 0.5) * 180_000.0;
            double wave = RossbyWavePerturbation.sample(x, z, eqZ, seed);
            check(Math.abs(wave) <= RossbyWavePerturbation.MAX_AMPLITUDE_DEG,
                    "Rossby wave amplitude exceeded maximum limit: " + wave);
            maxObserved = Math.max(maxObserved, Math.abs(wave));
        }
        check(maxObserved > 4.5, "Rossby wave amplitude should exhibit significant meander (> 4.5°)");
    }

    private static void testBoundaryAttenuation() {
        long seed = 555L;
        int eqZ = 45_000;
        // At equator (baseLat = 0), perturbation must attenuate smoothly to 0.0
        for (int x = -50_000; x <= 50_000; x += 5_000) {
            double atEquator = RossbyWavePerturbation.sample(x, eqZ, eqZ, seed);
            near(atEquator, 0.0, 1e-12, "equator perturbation must attenuate to 0");
        }
        // At North Pole (z = eqZ - 90,000, baseLat = 90.0)
        for (int x = -50_000; x <= 50_000; x += 5_000) {
            double atNorthPole = RossbyWavePerturbation.sample(x, eqZ - 90_000, eqZ, seed);
            near(atNorthPole, 0.0, 1e-12, "north pole perturbation must attenuate to 0");
        }
        // At South Pole (z = eqZ + 90,000, baseLat = -90.0)
        for (int x = -50_000; x <= 50_000; x += 5_000) {
            double atSouthPole = RossbyWavePerturbation.sample(x, eqZ + 90_000, eqZ, seed);
            near(atSouthPole, 0.0, 1e-12, "south pole perturbation must attenuate to 0");
        }
    }

    private static void testContinuityAndGradient() {
        long seed = 777L;
        int eqZ = 0;
        double z = -45_000.0; // 45° N latitude
        for (double x = 0; x < 100_000; x += 2_000) {
            double gradAnalytic = RossbyWavePerturbation.sampleGradientX(x, z, eqZ, seed);
            double h = 1.0;
            double gradNum = (RossbyWavePerturbation.sample(x + h, z, eqZ, seed)
                    - RossbyWavePerturbation.sample(x - h, z, eqZ, seed)) / (2.0 * h);
            near(gradAnalytic, gradNum, 1e-4, "gradient matches numeric derivative");
        }
    }

    private static void near(double a, double b, double eps, String msg) {
        check(Math.abs(a - b) <= eps, msg + ": " + a + " vs " + b);
    }

    private static void check(boolean ok, String msg) {
        checks++;
        if (!ok) throw new AssertionError(msg);
    }
}
