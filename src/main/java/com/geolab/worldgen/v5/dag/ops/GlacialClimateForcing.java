package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.S2WorldNbt;
import com.geolab.worldgen.v5.climate.ElevationMappingMatrix;
import com.geolab.worldgen.v5.climate.L7ClimateFields;
import com.geolab.worldgen.v5.climate.PlanetaryCoordinateSystem;
import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;

/** Conditional air-temperature reconstruction from the saved neutral reference ELA. */
public final class GlacialClimateForcing {
    private GlacialClimateForcing() {}

    public static double airTemperatureOffset(S2WorldNbt.Identity identity) {
        if (identity == null) return 0;
        return airTemperatureOffset(identity.model(), identity.equatorZ(), identity.planetWaveSeed(),
                identity.climateThermalCode(), identity.moistureClass());
    }

    public static double airTemperatureOffset(String model, int equatorZ, long planetWaveSeed,
                                               String thermalCode, String moistureClass) {
        if (!S2MacroPatchEngine.hasConsistentGlacialClimate(model)) return 0;
        double latitude = PlanetaryCoordinateSystem.effectiveLatitude(0, 0, equatorZ, planetWaveSeed);
        double amplitude = L7ClimateFields.calculateSeasonalAmplitude(latitude, thermalCode);
        double moisture = L7ClimateFields.calculateMoisturePotential(latitude, moistureClass);
        double ela = ElevationMappingMatrix.effectiveElaMetres(thermalCode, moistureClass);
        double originalMean = L7ClimateFields.calculateSeaLevelTemp(latitude, thermalCode) - L7ClimateFields.LAPSE_RATE * ela;

        // Invert the same snow-phase and positive-degree-day model used downstream.
        // Season-neutral precipitation constrains one regional air offset. The saved
        // precipitation season and local terrain can then move the actual balance line.
        // ELA alone is insufficient to infer a unique real-world temperature:
        // https://doi.org/10.3189/S0022143000002276
        double low = -amplitude, high = amplitude + 2;
        for (int i = 0; i < 48; i++) {
            double mean = .5 * (low + high);
            double snow = GlacialSnowSeason.snowWater(mean, mean, amplitude, moisture, 0);
            double melt = RetreatGroundOperator.annualSnowMeltFromPositiveDegreeDays(mean, amplitude);
            if (snow > melt) low = mean;
            else high = mean;
        }
        return .5 * (low + high) - originalMean;
    }

    public static L7ClimateFields.PhysicalFields withAirTemperatureOffset(L7ClimateFields.PhysicalFields fields,
                                                                          double offsetC) {
        if (offsetC == 0) return fields;
        return new L7ClimateFields.PhysicalFields(fields.windVector(), fields.cellType(), fields.windBelt(),
                fields.seaLevelTempC() + offsetC, fields.seasonalAmplitudeC(), fields.moisturePotential(), fields.lapseRate());
    }

    public static L7ClimateFields.PhysicalFields sampleFields(double x, double z, S2WorldNbt.Identity identity) {
        var fields = L7ClimateFields.sampleFields(x, z, identity.equatorZ(), identity.planetWaveSeed(),
                identity.climateThermalCode(), identity.moistureClass(), identity.seasonCode());
        return withAirTemperatureOffset(fields, airTemperatureOffset(identity));
    }
}
