package com.geolab.worldgen.v5.climate;

public final class L7ClimateFieldsTest {
    private static int checks;

    public static void main(String[] args) {
        testSeaLevelTemperatureGradient();
        testSeasonalAmplitudeContinentality();
        testMoisturePotentialDistribution();
        testLapseRateAndTemperatureAtElevation();
        System.out.println("L7ClimateFieldsTest passed: " + checks + " checks");
    }

    private static void testSeaLevelTemperatureGradient() {
        double eqT = L7ClimateFields.calculateSeaLevelTemp(0.0, null);
        double midT = L7ClimateFields.calculateSeaLevelTemp(45.0, null);
        double poleT = L7ClimateFields.calculateSeaLevelTemp(90.0, null);

        check(eqT > 25.0, "equator sea level temperature ~28C: " + eqT);
        check(midT < eqT && midT > 0.0, "mid latitude temp between 0 and eqT: " + midT);
        check(poleT < -15.0, "polar sea level temp below -15C: " + poleT);

        // Thermal codes calibration
        check(L7ClimateFields.calculateSeaLevelTemp(0.0, "A") >= 24.0, "A zone high temp");
        check(L7ClimateFields.calculateSeaLevelTemp(80.0, "F") <= -6.0, "F zone freezing temp");
    }

    private static void testSeasonalAmplitudeContinentality() {
        double aZoneA = L7ClimateFields.calculateSeasonalAmplitude(10.0, "A");
        double aZoneDo = L7ClimateFields.calculateSeasonalAmplitude(45.0, "Do");
        double aZoneDc = L7ClimateFields.calculateSeasonalAmplitude(45.0, "Dc");
        double aZoneE = L7ClimateFields.calculateSeasonalAmplitude(60.0, "E");

        check(aZoneA == 2.0, "A zone is equatorial isothermal (amplitude = 2.0C)");
        check(aZoneDo == 6.0, "Do zone is maritime buffered (amplitude = 6.0C)");
        check(aZoneDc == 18.0, "Dc zone is continental extreme (amplitude = 18.0C)");
        check(aZoneE == 22.0, "E zone is subarctic extreme (amplitude = 22.0C)");
        check(aZoneDc > aZoneDo, "Dc amplitude strictly greater than Do");
    }

    private static void testMoisturePotentialDistribution() {
        double qItcz = L7ClimateFields.calculateMoisturePotential(5.0, null);
        double qSubtropical = L7ClimateFields.calculateMoisturePotential(28.0, null);
        double qStormTrack = L7ClimateFields.calculateMoisturePotential(50.0, null);

        check(qItcz > 0.8, "ITCZ high moisture potential: " + qItcz);
        check(qSubtropical < qItcz, "subtropical subsidence lower moisture");
        check(qStormTrack > qSubtropical, "mid latitude storm track higher than subtropical high");

        check(L7ClimateFields.calculateMoisturePotential(30.0, "Im-A") >= 0.90, "Im-A forced high moisture");
        check(L7ClimateFields.calculateMoisturePotential(50.0, "Im-D_E") <= 0.20, "Im-D_E forced arid moisture");
    }

    private static void testLapseRateAndTemperatureAtElevation() {
        check(L7ClimateFields.LAPSE_RATE == 0.0065, "standard lapse rate 0.0065 C/m");

        // At sea level block Y = -1024, H = 0m
        double tSea = 20.0;
        double aSeason = 10.0;
        double warmSea = L7ClimateFields.temperatureAtElevation(tSea, aSeason, -1024, false);
        near(warmSea, 30.0, 1e-9, "sea level warm season");
        double coldSea = L7ClimateFields.temperatureAtElevation(tSea, aSeason, -1024, true);
        near(coldSea, 10.0, 1e-9, "sea level cold season");

        // At Y = 1616 (H = 2640m)
        double lapse2640 = 0.0065 * 2640.0; // 17.16 C
        double warmAlpine = L7ClimateFields.temperatureAtElevation(tSea, aSeason, 1616, false);
        near(warmAlpine, 30.0 - lapse2640, 1e-9, "alpine warm season lapse");
        double coldAlpine = L7ClimateFields.temperatureAtElevation(tSea, aSeason, 1616, true);
        near(coldAlpine, 10.0 - lapse2640, 1e-9, "alpine cold season lapse");
    }

    private static void near(double a, double b, double eps, String msg) {
        check(Math.abs(a - b) <= eps, msg + ": " + a + " vs " + b);
    }

    private static void check(boolean ok, String msg) {
        checks++;
        if (!ok) throw new AssertionError(msg);
    }
}
