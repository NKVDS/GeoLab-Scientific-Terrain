package com.geolab.worldgen.v5.e2e.contract;

import java.util.Optional;

/**
 * Contract bridge wrapper for PlanetaryCoordinateSystem, L7ClimateFields,
 * TriCellAtmosphericCirculation, RossbyWavePerturbation, and ElevationMappingMatrix.
 */
public final class PlanetaryContract {

    public boolean isPlanetaryCoordinateSystemAvailable() {
        return E2EContractBridge.isClassAvailable(E2EContractBridge.FQCN_PLANETARY_COORDINATE_SYSTEM);
    }

    public boolean isL7ClimateFieldsAvailable() {
        return E2EContractBridge.isClassAvailable(E2EContractBridge.FQCN_L7_CLIMATE_FIELDS);
    }

    public boolean isCirculationAvailable() {
        return E2EContractBridge.isClassAvailable(E2EContractBridge.FQCN_TRICELL_CIRCULATION);
    }

    public boolean isRossbyWaveAvailable() {
        return E2EContractBridge.isClassAvailable(E2EContractBridge.FQCN_ROSSBY_WAVE);
    }

    public boolean isElevationMatrixAvailable() {
        return E2EContractBridge.isClassAvailable(E2EContractBridge.FQCN_ELEVATION_MATRIX);
    }

    public double baseLatitude(double z, double equatorZ) {
        Class<?> clazz = E2EContractBridge.requireClass(E2EContractBridge.FQCN_PLANETARY_COORDINATE_SYSTEM);
        return (double) E2EContractBridge.invokeStatic(clazz, "baseLatitude",
                new Class<?>[]{double.class, double.class}, z, equatorZ);
    }

    public double effectiveLatitude(double x, double z, double equatorZ, long planetWaveSeed) {
        Class<?> clazz = E2EContractBridge.requireClass(E2EContractBridge.FQCN_PLANETARY_COORDINATE_SYSTEM);
        return (double) E2EContractBridge.invokeStatic(clazz, "effectiveLatitude",
                new Class<?>[]{double.class, double.class, double.class, long.class},
                x, z, equatorZ, planetWaveSeed);
    }

    public double distanceToEquatorMetres(double z, double equatorZ) {
        Class<?> clazz = E2EContractBridge.requireClass(E2EContractBridge.FQCN_PLANETARY_COORDINATE_SYSTEM);
        return (double) E2EContractBridge.invokeStatic(clazz, "distanceToEquatorMetres",
                new Class<?>[]{double.class, double.class}, z, equatorZ);
    }

    public int calculateEquatorZ(double spawnLatitudeDeg) {
        Class<?> clazz = E2EContractBridge.requireClass(E2EContractBridge.FQCN_PLANETARY_COORDINATE_SYSTEM);
        return (int) E2EContractBridge.invokeStatic(clazz, "calculateEquatorZ",
                new Class<?>[]{double.class}, spawnLatitudeDeg);
    }

    public Object sampleCirculation(double effectiveLat) {
        Class<?> clazz = E2EContractBridge.requireClass(E2EContractBridge.FQCN_TRICELL_CIRCULATION);
        return E2EContractBridge.invokeStatic(clazz, "sample",
                new Class<?>[]{double.class}, effectiveLat);
    }

    public double calculateRossbyWave(double x, double z, long planetWaveSeed) {
        Class<?> clazz = E2EContractBridge.requireClass(E2EContractBridge.FQCN_ROSSBY_WAVE);
        return (double) E2EContractBridge.invokeStatic(clazz, "sampleWave",
                new Class<?>[]{double.class, double.class, long.class}, x, z, planetWaveSeed);
    }

    public Object sampleL7Fields(double x, double z, double equatorZ, long planetWaveSeed,
                                 String thermalCode, String moistureClass, String seasonCode) {
        Class<?> clazz = E2EContractBridge.requireClass(E2EContractBridge.FQCN_L7_CLIMATE_FIELDS);
        return E2EContractBridge.invokeStatic(clazz, "sampleFields",
                new Class<?>[]{double.class, double.class, double.class, long.class,
                        String.class, String.class, String.class},
                x, z, equatorZ, planetWaveSeed, thermalCode, moistureClass, seasonCode);
    }

    public Object queryElevationMatrix(String climateCode, int index) {
        Class<?> clazz = E2EContractBridge.requireClass(E2EContractBridge.FQCN_ELEVATION_MATRIX);
        return E2EContractBridge.invokeStatic(clazz, "lookup",
                new Class<?>[]{String.class, int.class}, climateCode, index);
    }

    /**
     * Checks if S2WorldNbt.Identity record has been upgraded to Batch 3 fields.
     */
    public boolean isIdentityBatch3Extended() {
        Optional<Class<?>> idOpt = E2EContractBridge.findClass(E2EContractBridge.FQCN_S2_WORLD_NBT_IDENTITY);
        if (idOpt.isEmpty()) return false;
        Class<?> clazz = idOpt.get();
        try {
            clazz.getDeclaredMethod("poleDistanceMetres");
            clazz.getDeclaredMethod("spawnLatitudeDeg");
            clazz.getDeclaredMethod("equatorZ");
            clazz.getDeclaredMethod("planetWaveSeed");
            clazz.getDeclaredMethod("climateThermalCode");
            clazz.getDeclaredMethod("moistureClass");
            clazz.getDeclaredMethod("seasonCode");
            clazz.getDeclaredMethod("terrainBelt");
            clazz.getDeclaredMethod("landformSkeleton");
            clazz.getDeclaredMethod("regionalMinY");
            clazz.getDeclaredMethod("regionalMaxY");
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }
}
