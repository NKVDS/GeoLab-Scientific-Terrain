package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseGlacialHistory;
import com.geolab.worldgen.v5.climate.ElevationMappingMatrix;
import com.geolab.worldgen.v5.climate.L7ClimateFields;
import com.geolab.worldgen.v5.climate.PlanetaryCoordinateSystem;
import java.util.List;
import java.util.Objects;

/** Domain-centre L7 forcing for an explicitly hypothesised palaeoclimate year on the same regional bed. */
public record S2GlacierClimate(long seed, int equatorZ, long planetWaveSeed,
                               ElevationMappingMatrix.RegionalProfile profile, String moistureClass, String seasonCode,
                               double airTemperatureOffsetC) {
    public S2GlacierClimate(long seed, int equatorZ, long planetWaveSeed,
                            ElevationMappingMatrix.RegionalProfile profile, String moistureClass, String seasonCode) {
        this(seed, equatorZ, planetWaveSeed, profile, moistureClass, seasonCode, 0);
    }

    public S2GlacierClimate {
        Objects.requireNonNull(profile);
        Objects.requireNonNull(moistureClass);
        Objects.requireNonNull(seasonCode);
        if (!Double.isFinite(airTemperatureOffsetC)) throw new IllegalArgumentException("finite air offset required");
    }

    /**
     * Two half years. The request's annual reference precipitation supplies metres of water.
     * Moisture potential and the explicit wetness multiplier scale that reference. The cold:warm
     * partition is 2:1 as in the modern seasonal model; the two weights have annual mean one.
     */
    public List<SparseGlacialHistory.Epoch> year(S2InheritedGlacierEvolution.Domain domain, String id,
                                                 double temperatureAnomalyC, double precipitationScale) {
        if (domain.seed() != seed || !profile.equals(domain.regionalProfile()))
            throw new IllegalArgumentException("Climate and inherited glacier bed must share the same seed and regional profile");
        if (id == null || id.isBlank() || !Double.isFinite(temperatureAnomalyC)
                || !Double.isFinite(precipitationScale) || precipitationScale < 0)
            throw new IllegalArgumentException("A named year with finite temperature and precipitation forcing is required");
        double x = (domain.minGridX() + .5 * domain.width()) * domain.cellSizeMetres();
        double z = (domain.minGridZ() + .5 * domain.depth()) * domain.cellSizeMetres();
        var fields = L7ClimateFields.sampleFields(x, z, equatorZ, planetWaveSeed, profile.thermalCode(), moistureClass, seasonCode);
        double temperature = fields.seaLevelTempC() + airTemperatureOffsetC + temperatureAnomalyC;
        double precipitation = fields.moisturePotential() * precipitationScale;
        String support = "conditional L7 glacier year at " + x + "," + z + " climate=" + this
                + " anomalyC=" + temperatureAnomalyC + " precipitationScale=" + precipitationScale;
        return List.of(season(id + "/cold", temperature - fields.seasonalAmplitudeC(), fields.lapseRate(),
                        precipitation * (4.0 / 3), support),
                season(id + "/warm", temperature + fields.seasonalAmplitudeC(), fields.lapseRate(),
                        precipitation * (2.0 / 3), support));
    }

    private static SparseGlacialHistory.Epoch season(String id, double seaTemperature, double lapseRate,
                                                      double precipitationMultiplier, String support) {
        return new SparseGlacialHistory.Epoch(id, .5, new SparseGlacialHistory.Climate(
                seaTemperature, PlanetaryCoordinateSystem.SEA_LEVEL_BLOCK_Y, -lapseRate, precipitationMultiplier,
                0, 2, 0, .8, support));
    }
}
