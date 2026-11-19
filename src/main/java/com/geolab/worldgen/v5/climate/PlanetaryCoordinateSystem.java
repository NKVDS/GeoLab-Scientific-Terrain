package com.geolab.worldgen.v5.climate;

/**
 * Pure-Java planetary coordinate framework for GeoLab tall-world simulation.
 * Meridional resolution is strictly locked at 90,000 m (1,000 m = 1° latitude).
 * Axis orientation: -Z is North (+90° at North Pole), +Z is South (-90° at South Pole).
 * True elevation: H = Y + 1024, with sea level at Y = -1024 (H = 0 m).
 */
public final class PlanetaryCoordinateSystem {
    public static final int POLE_DISTANCE_METRES = 90_000;
    public static final double METRES_PER_DEGREE = 1_000.0;
    public static final double MIN_LATITUDE = -90.0;
    public static final double MAX_LATITUDE = 90.0;
    public static final int SEA_LEVEL_BLOCK_Y = -1024;

    private PlanetaryCoordinateSystem() {}

    /** Locks equator Z coordinate from spawn latitude: Z_eq = 1000 * spawnLatitudeDeg. */
    public static int calculateEquatorZ(double spawnLatitudeDeg) {
        if (!Double.isFinite(spawnLatitudeDeg) || spawnLatitudeDeg < MIN_LATITUDE || spawnLatitudeDeg > MAX_LATITUDE)
            throw new IllegalArgumentException("Invalid spawn latitude: " + spawnLatitudeDeg);
        return (int) Math.round(spawnLatitudeDeg * METRES_PER_DEGREE);
    }

    /** Analytic unperturbed base latitude: phi_base(z) = (equatorZ - z) / 1000.0. */
    public static double baseLatitude(double z, double equatorZ) {
        return (equatorZ - z) / METRES_PER_DEGREE;
    }

    /** Effective latitude including Rossby wave meander: clamp(phi_base + Delta_phi, -90, 90). */
    public static double effectiveLatitude(double x, double z, double equatorZ, long planetWaveSeed) {
        double baseLat = baseLatitude(z, equatorZ);
        double wave = RossbyWavePerturbation.sample(x, z, equatorZ, planetWaveSeed);
        return clampLatitude(baseLat + wave);
    }

    /** True distance to equator in metres: |z - equatorZ|. */
    public static double distanceToEquatorMetres(double z, double equatorZ) {
        return Math.abs(z - equatorZ);
    }

    /** True distance to equator in kilometres: |z - equatorZ| / 1000.0. */
    public static double distanceToEquatorKm(double z, double equatorZ) {
        return distanceToEquatorMetres(z, equatorZ) / METRES_PER_DEGREE;
    }

    /** Northern hemisphere check (-Z direction from equator is North). */
    public static boolean isNorthernHemisphere(double z, double equatorZ) {
        return z <= equatorZ;
    }

    /** Clamps latitude to [-90.0, +90.0]. */
    public static double clampLatitude(double latDeg) {
        return Math.clamp(latDeg, MIN_LATITUDE, MAX_LATITUDE);
    }

    /** Converts block Y in 8192 container (sea level Y = -1024) to true elevation H = Y + 1024. */
    public static int toTrueElevation(int blockY) {
        return blockY - SEA_LEVEL_BLOCK_Y;
    }

    /** Converts true elevation H to block Y = H - 1024. */
    public static int toBlockY(int trueElevationMetres) {
        return trueElevationMetres + SEA_LEVEL_BLOCK_Y;
    }
}
