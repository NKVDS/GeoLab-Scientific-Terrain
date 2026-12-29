package com.geolab.worldgen.v6.spi;

import com.geolab.worldgen.geology.ScientificRockType;

/**
 * Read-only typed geophysical and planetary field bus produced by Pre-Batch (PG)
 * and frozen after PreChecker (PC) admission.
 *
 * <p>All landform modules query this bus without knowing internal sampling details
 * or mutating shared state, guaranteeing O(1) modular decoupling.</p>
 */
public interface FoundationFieldBus {

    record CrustSample(
            double thicknessKm,
            double isostaticBaseElevationM,
            double gradientX,
            double gradientZ
    ) {}

    record TectonicStressSample(
            double principalAzimuthRad,
            double compressiveIntensity,
            double thrustProximity,
            double shearProximity,
            double jointStrikeRad,
            double jointDipDeg
    ) {}

    record MagmaIntrusionSample(
            double plutonIntensity,
            double hydrothermalStockIntensity,
            double volcanicConduitIntensity,
            double nearestContactDistanceM
    ) {}

    record GeothermalSample(
            double heatFluxMwM2,
            boolean hydrothermalAnomaly
    ) {}

    record Lithology3DSample(
            ScientificRockType rockType,
            double ucsMpa,
            double frictionAngleDeg,
            double permeabilityLog10,
            double beddingDipDeg,
            double beddingStrikeRad,
            boolean contactMetamorphicAureole
    ) {}

    record PlanetaryClimateSample(
            double latitudeDeg,
            double meanSeaLevelTempC,
            double seasonalAmpC,
            double moistureIndexIm,
            double annualPrecipMm,
            double windU,
            double windV,
            double lapseRateCPerM,
            double baselineElaElevationM,
            String thermalCode,
            String moistureClass,
            String seasonCode
    ) {}

    record PointQuery(FoundationFieldBus bus, int worldX, int elevationM, int worldZ) {}

    @FunctionalInterface
    interface LithologyColumn {
        ScientificRockType rockAt(int elevationM);
    }

    FieldKey<CrustSample> CRUST = FieldKey.primary("geolab:crust_isostasy", CrustSample.class);
    FieldKey<TectonicStressSample> TECTONIC_STRESS = FieldKey.primary("geolab:tectonic_stress", TectonicStressSample.class);
    FieldKey<MagmaIntrusionSample> MAGMA_INTRUSION = FieldKey.primary("geolab:magma_intrusion", MagmaIntrusionSample.class);
    FieldKey<GeothermalSample> GEOTHERMAL = FieldKey.primary("geolab:geothermal_flux", GeothermalSample.class);
    FieldKey<Lithology3DSample> BEDROCK_LITHOLOGY_3D = FieldKey.primary("geolab:bedrock_lithology_3d", Lithology3DSample.class);
    FieldKey<PlanetaryClimateSample> PLANETARY_CLIMATE = FieldKey.primary("geolab:planetary_climate", PlanetaryClimateSample.class);
    FieldKey<Double> LOCAL_ELA_ELEVATION_M = FieldKey.primary("geolab:local_ela_m", Double.class);

    long worldSeed();

    CrustSample crustAt(int worldX, int worldZ);

    TectonicStressSample stressAt(int worldX, int worldZ);

    MagmaIntrusionSample magmaAt(int worldX, int worldZ);

    GeothermalSample geothermalAt(int worldX, int worldZ);

    Lithology3DSample lithologyAt(int worldX, int elevationM, int worldZ);

    default LithologyColumn lithologyColumnAt(int worldX, int worldZ) {
        return elevationM -> lithologyAt(worldX, elevationM, worldZ).rockType();
    }

    PlanetaryClimateSample climateAt(int worldX, int worldZ);

    double localElaElevationM(int worldX, int worldZ);

    @SuppressWarnings("unchecked")
    default <T> T query2D(FieldKey<T> key, int worldX, int worldZ) {
        return query3D(key, worldX, (int) Math.round(crustAt(worldX, worldZ).isostaticBaseElevationM()), worldZ);
    }

    @SuppressWarnings("unchecked")
    default <T> T query3D(FieldKey<T> key, int worldX, int elevationM, int worldZ) {
        if (key.isDerived()) {
            return key.derivedComputer().apply(new PointQuery(this, worldX, elevationM, worldZ));
        }
        if (CRUST.equals(key)) return (T) crustAt(worldX, worldZ);
        if (TECTONIC_STRESS.equals(key)) return (T) stressAt(worldX, worldZ);
        if (MAGMA_INTRUSION.equals(key)) return (T) magmaAt(worldX, worldZ);
        if (GEOTHERMAL.equals(key)) return (T) geothermalAt(worldX, worldZ);
        if (BEDROCK_LITHOLOGY_3D.equals(key)) return (T) lithologyAt(worldX, elevationM, worldZ);
        if (PLANETARY_CLIMATE.equals(key)) return (T) climateAt(worldX, worldZ);
        if (LOCAL_ELA_ELEVATION_M.equals(key)) return (T) Double.valueOf(localElaElevationM(worldX, worldZ));
        throw new IllegalArgumentException("Unknown primary FieldKey on FoundationFieldBus: " + key);
    }
}
