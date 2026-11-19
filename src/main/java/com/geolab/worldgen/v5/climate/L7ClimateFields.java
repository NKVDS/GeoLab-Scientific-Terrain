package com.geolab.worldgen.v5.climate;

/**
 * Continuous L7 physical climate fields driving tall-world thermodynamics, hydrology,
 * snow accumulation, and weathering. All physical projections use true elevation H = Y + 1024.
 */
public final class L7ClimateFields {
    public static final double LAPSE_RATE = 0.0065; // °C / m (Standard Earth tropospheric lapse rate)
    public static final int SEA_LEVEL_Y = -1024;

    public record PhysicalFields(
            TriCellAtmosphericCirculation.WindVector windVector,
            TriCellAtmosphericCirculation.CellType cellType,
            TriCellAtmosphericCirculation.WindBelt windBelt,
            double seaLevelTempC,
            double seasonalAmplitudeC,
            double moisturePotential,
            double lapseRate
    ) {}

    private L7ClimateFields() {}

    public static PhysicalFields sampleFields(double x, double z, double equatorZ, long planetWaveSeed,
                                             String thermalCode, String moistureClass, String seasonCode) {
        double effLat = PlanetaryCoordinateSystem.effectiveLatitude(x, z, equatorZ, planetWaveSeed);
        var cell = TriCellAtmosphericCirculation.cellForLatitude(effLat);
        var belt = TriCellAtmosphericCirculation.windBeltForLatitude(effLat);
        var wind = TriCellAtmosphericCirculation.sampleWind(x, z, effLat, planetWaveSeed);

        double tSea = calculateSeaLevelTemp(effLat, thermalCode);
        double aSeason = calculateSeasonalAmplitude(effLat, thermalCode);
        double q0 = calculateMoisturePotential(effLat, moistureClass);

        return new PhysicalFields(wind, cell, belt, tSea, aSeason, q0, LAPSE_RATE);
    }

    public static double calculateSeaLevelTemp(double effectiveLatDeg, String thermalCode) {
        double abs = Math.abs(effectiveLatDeg);
        double baseT = 28.0 - 48.0 * Math.pow(Math.sin(Math.toRadians(abs)), 2.5);

        if (thermalCode != null) {
            String code = thermalCode.trim().toUpperCase();
            switch (code) {
                case "A" -> { return Math.max(24.0, baseT + 3.0); }
                case "C" -> { return Math.clamp(baseT, 14.0, 22.0); }
                case "B" -> { return Math.clamp(baseT, 15.0, 24.0); }
                case "DO" -> { return Math.clamp(baseT, 8.0, 14.0); }
                case "DC" -> { return Math.clamp(baseT, 5.0, 12.0); }
                case "E" -> { return Math.clamp(baseT, -5.0, 3.0); }
                case "F" -> { return Math.min(-6.0, baseT - 2.0); }
                default -> {}
            }
        }

        return baseT;
    }

    public static double calculateSeasonalAmplitude(double effectiveLatDeg, String thermalCode) {
        double abs = Math.abs(effectiveLatDeg);
        double latFactor = Math.sin(Math.toRadians(abs));

        if (thermalCode != null) {
            String code = thermalCode.trim().toUpperCase();
            switch (code) {
                case "A" -> { return 2.0; } // Equatorial isothermal
                case "DO" -> { return 6.0; } // Oceanic maritime buffered
                case "DC" -> { return 18.0; } // Continental extreme
                case "E" -> { return 22.0; } // Subarctic extreme
                case "B" -> { return 14.0; }
                case "C" -> { return 9.0; }
                case "F" -> { return 16.0; }
                default -> {}
            }
        }

        return 2.0 + 16.0 * latFactor;
    }

    public static double calculateMoisturePotential(double effectiveLatDeg, String moistureClass) {
        double abs = Math.abs(effectiveLatDeg);
        // Double peak: ITCZ (0°-10°) and Westerlies (45°-55°)
        double itcz = Math.exp(-Math.pow(abs / 12.0, 2.0));
        double westerlies = 0.75 * Math.exp(-Math.pow((abs - 50.0) / 12.0, 2.0));
        double q0 = Math.max(itcz, westerlies);

        if (moistureClass != null) {
            String m = moistureClass.trim().toUpperCase();
            if ("IM-A".equals(m)) q0 = Math.max(q0, 0.90);
            else if ("IM-B".equals(m)) q0 = Math.max(q0, 0.65);
            else if ("IM-C".equals(m)) q0 = Math.clamp(q0, 0.35, 0.60);
            else if ("IM-D/E".equals(m) || "IM-D_E".equals(m)) q0 = Math.min(q0, 0.20);
        }

        return Math.clamp(q0, 0.05, 1.0);
    }

    /** Projects sea-level temperature to true elevation H = Y + 1024. */
    public static double temperatureAtElevation(double seaLevelTempC, double seasonalAmplitudeC,
                                                int blockY, boolean coldSeason) {
        int trueElevation = PlanetaryCoordinateSystem.toTrueElevation(blockY);
        double seasonalOffset = coldSeason ? -seasonalAmplitudeC : seasonalAmplitudeC;
        return seaLevelTempC + seasonalOffset - LAPSE_RATE * trueElevation;
    }
}
