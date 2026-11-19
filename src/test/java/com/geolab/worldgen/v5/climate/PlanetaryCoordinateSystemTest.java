package com.geolab.worldgen.v5.climate;

public final class PlanetaryCoordinateSystemTest {
    private static int checks;

    public static void main(String[] args) {
        testEquatorLocking();
        testBaseLatitudeMapping();
        testEffectiveLatitudeClamping();
        testDistanceAndHemisphere();
        testElevationConversions();
        System.out.println("PlanetaryCoordinateSystemTest passed: " + checks + " checks");
    }

    private static void testEquatorLocking() {
        check(PlanetaryCoordinateSystem.POLE_DISTANCE_METRES == 90_000, "pole distance locked at 90,000 m");
        check(PlanetaryCoordinateSystem.calculateEquatorZ(0.0) == 0, "equator at spawn lat 0");
        check(PlanetaryCoordinateSystem.calculateEquatorZ(45.0) == 45_000, "equator at spawn lat +45");
        check(PlanetaryCoordinateSystem.calculateEquatorZ(-45.0) == -45_000, "equator at spawn lat -45");
        check(PlanetaryCoordinateSystem.calculateEquatorZ(90.0) == 90_000, "equator at spawn lat +90");
        check(PlanetaryCoordinateSystem.calculateEquatorZ(-90.0) == -90_000, "equator at spawn lat -90");

        try {
            PlanetaryCoordinateSystem.calculateEquatorZ(90.1);
            throw new AssertionError("Invalid latitude accepted");
        } catch (IllegalArgumentException expected) {
            checks++;
        }
        try {
            PlanetaryCoordinateSystem.calculateEquatorZ(-90.1);
            throw new AssertionError("Invalid latitude accepted");
        } catch (IllegalArgumentException expected) {
            checks++;
        }
    }

    private static void testBaseLatitudeMapping() {
        int eqZ = 45_000;
        // At equator, z = eqZ -> baseLatitude = 0
        near(PlanetaryCoordinateSystem.baseLatitude(eqZ, eqZ), 0.0, 1e-9, "equator latitude");
        // At spawn z = 0 -> baseLatitude = 45.0
        near(PlanetaryCoordinateSystem.baseLatitude(0, eqZ), 45.0, 1e-9, "spawn latitude");
        // At North pole, z = eqZ - 90,000 = -45,000 -> baseLatitude = 90.0
        near(PlanetaryCoordinateSystem.baseLatitude(eqZ - 90_000, eqZ), 90.0, 1e-9, "north pole latitude");
        // At South pole, z = eqZ + 90,000 = 135,000 -> baseLatitude = -90.0
        near(PlanetaryCoordinateSystem.baseLatitude(eqZ + 90_000, eqZ), -90.0, 1e-9, "south pole latitude");
    }

    private static void testEffectiveLatitudeClamping() {
        int eqZ = 0;
        long seed = 123456789L;
        // Verify clamping to [-90, +90] even far outside the pole domain
        double extremeNorth = PlanetaryCoordinateSystem.effectiveLatitude(0, -200_000, eqZ, seed);
        check(extremeNorth == 90.0, "extreme north clamped to 90");
        double extremeSouth = PlanetaryCoordinateSystem.effectiveLatitude(0, 200_000, eqZ, seed);
        check(extremeSouth == -90.0, "extreme south clamped to -90");
    }

    private static void testDistanceAndHemisphere() {
        int eqZ = 30_000;
        near(PlanetaryCoordinateSystem.distanceToEquatorMetres(30_000, eqZ), 0.0, 1e-9, "zero distance");
        near(PlanetaryCoordinateSystem.distanceToEquatorKm(45_000, eqZ), 15.0, 1e-9, "distance 15 km");
        near(PlanetaryCoordinateSystem.distanceToEquatorKm(15_000, eqZ), 15.0, 1e-9, "distance 15 km north");

        check(PlanetaryCoordinateSystem.isNorthernHemisphere(20_000, eqZ), "north of equator");
        check(PlanetaryCoordinateSystem.isNorthernHemisphere(eqZ, eqZ), "at equator is north");
        check(!PlanetaryCoordinateSystem.isNorthernHemisphere(40_000, eqZ), "south of equator");
    }

    private static void testElevationConversions() {
        // Sea level block Y = -1024 -> true elevation H = 0 m
        check(PlanetaryCoordinateSystem.toTrueElevation(-1024) == 0, "sea level true elevation");
        check(PlanetaryCoordinateSystem.toBlockY(0) == -1024, "sea level block Y");

        // Y = 1616 -> H = 2640 m
        check(PlanetaryCoordinateSystem.toTrueElevation(1616) == 2640, "alpine plateau true elevation");
        check(PlanetaryCoordinateSystem.toBlockY(2640) == 1616, "alpine plateau block Y");

        // Container floor Y = -2048 -> H = -1024 m
        check(PlanetaryCoordinateSystem.toTrueElevation(-2048) == -1024, "container floor true elevation");
        check(PlanetaryCoordinateSystem.toBlockY(-1024) == -2048, "container floor block Y");

        // Container natural ceiling Y = 4000 -> H = 5024 m
        check(PlanetaryCoordinateSystem.toTrueElevation(4000) == 5024, "container natural ceiling true elevation");
        check(PlanetaryCoordinateSystem.toBlockY(5024) == 4000, "container natural ceiling block Y");
    }

    private static void near(double a, double b, double eps, String msg) {
        check(Math.abs(a - b) <= eps, msg + ": " + a + " vs " + b);
    }

    private static void check(boolean ok, String msg) {
        checks++;
        if (!ok) throw new AssertionError(msg);
    }
}
