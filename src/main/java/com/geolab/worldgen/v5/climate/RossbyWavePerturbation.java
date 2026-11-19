package com.geolab.worldgen.v5.climate;

/**
 * Continuous, seed-deterministic planetary Rossby wave meander perturbation.
 * Multi-harmonic planetary wave series (wavelengths 24 km, 14 km, 36 km)
 * modulated by a smooth latitudinal envelope peaking in the mid-latitude baroclinic zone (45°).
 * Perturbation is strictly bounded in [-6.0°, +6.0°] and continuously attenuates to 0 at the equator and poles.
 */
public final class RossbyWavePerturbation {
    public static final double MAX_AMPLITUDE_DEG = 6.0;

    // Harmonic wavelengths (metres)
    private static final double LAMBDA_X1 = 24_000.0;
    private static final double LAMBDA_Z1 = 32_000.0;
    private static final double LAMBDA_X2 = 14_000.0;
    private static final double LAMBDA_Z2 = 28_000.0;
    private static final double LAMBDA_X3 = 36_000.0;

    private static final double K_X1 = 2.0 * Math.PI / LAMBDA_X1;
    private static final double K_Z1 = 2.0 * Math.PI / LAMBDA_Z1;
    private static final double K_X2 = 2.0 * Math.PI / LAMBDA_X2;
    private static final double K_Z2 = -2.0 * Math.PI / LAMBDA_Z2;
    private static final double K_X3 = 2.0 * Math.PI / LAMBDA_X3;

    private static final double A1 = 3.6;
    private static final double A2 = 1.6;
    private static final double A3 = 0.8;

    private RossbyWavePerturbation() {}

    /**
     * Continuous, seed-deterministic Rossby wave meander perturbation in degrees.
     * Guaranteed bounded in [-6.0, +6.0].
     */
    public static double sample(double x, double z, double equatorZ, long planetWaveSeed) {
        double baseLat = PlanetaryCoordinateSystem.baseLatitude(z, equatorZ);
        double absLat = Math.abs(baseLat);
        if (absLat >= 90.0) return 0.0;

        // Envelope peaks at 45 deg, attenuates smoothly to 0 at equator and poles
        double norm = absLat / 90.0;
        double envelope = 4.0 * norm * (1.0 - norm);

        double phi1 = hashPhase(planetWaveSeed, 1);
        double phi2 = hashPhase(planetWaveSeed, 2);
        double phi3 = hashPhase(planetWaveSeed, 3);

        double wave = A1 * Math.sin(K_X1 * x + K_Z1 * z + phi1)
                    + A2 * Math.sin(K_X2 * x + K_Z2 * z + phi2)
                    + A3 * Math.cos(K_X3 * x + phi3);

        return Math.clamp(envelope * wave, -MAX_AMPLITUDE_DEG, MAX_AMPLITUDE_DEG);
    }

    /** Spatial gradient d(Delta_phi)/dx for wind vector deflection along Rossby wave tangent. */
    public static double sampleGradientX(double x, double z, double equatorZ, long planetWaveSeed) {
        double eps = 16.0;
        double wPlus = sample(x + eps, z, equatorZ, planetWaveSeed);
        double wMinus = sample(x - eps, z, equatorZ, planetWaveSeed);
        return (wPlus - wMinus) / (2.0 * eps);
    }

    private static double hashPhase(long seed, int index) {
        long h = seed ^ (index * 0x9E3779B97F4A7C15L);
        h ^= h >>> 30; h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 27; h *= 0x94D049BB133111EBL;
        h ^= (h >>> 31);
        return (h & 0xFFFF) / 65536.0 * (2.0 * Math.PI);
    }
}
