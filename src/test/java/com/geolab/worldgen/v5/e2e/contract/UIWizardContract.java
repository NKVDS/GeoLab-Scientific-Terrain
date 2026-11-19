package com.geolab.worldgen.v5.e2e.contract;

import java.util.Optional;

/**
 * Contract bridge wrapper for ClimateTerrainDecisionDraft and ScientificTerrainPresetScreen.
 */
public final class UIWizardContract {

    public boolean isDecisionDraftAvailable() {
        return E2EContractBridge.isClassAvailable(E2EContractBridge.FQCN_CLIMATE_DRAFT);
    }

    public boolean isPresetScreenAvailable() {
        return E2EContractBridge.isClassAvailable(E2EContractBridge.FQCN_PRESET_SCREEN);
    }

    public Object createDecisionDraft() {
        Class<?> clazz = E2EContractBridge.requireClass(E2EContractBridge.FQCN_CLIMATE_DRAFT);
        return E2EContractBridge.instantiate(clazz, new Class<?>[0]);
    }

    public boolean isValidC1(Object draft) {
        return (boolean) E2EContractBridge.invokeInstance(draft, "isValidC1", new Class<?>[0]);
    }

    public Object getViolationReason(Object draft) {
        return E2EContractBridge.invokeInstance(draft, "getViolationReason", new Class<?>[0]);
    }

    public Object toIdentity(Object draft, long seed, String model, String generationIdentity, int minY, int height) {
        return E2EContractBridge.invokeInstance(draft, "toIdentity",
                new Class<?>[]{long.class, String.class, String.class, int.class, int.class},
                seed, model, generationIdentity, minY, height);
    }

    public void setThermalZone(Object draft, String thermalCode) {
        E2EContractBridge.invokeInstance(draft, "setThermalZone", new Class<?>[]{String.class}, thermalCode);
    }

    public void setSpawnLatitude(Object draft, double latDeg) {
        E2EContractBridge.invokeInstance(draft, "setSpawnLatitude", new Class<?>[]{double.class}, latDeg);
    }

    public void setMoisture(Object draft, String moistureClass, String seasonCode) {
        E2EContractBridge.invokeInstance(draft, "setMoisture",
                new Class<?>[]{String.class, String.class}, moistureClass, seasonCode);
    }

    public void setMountainSkeleton(Object draft, String skeleton) {
        E2EContractBridge.invokeInstance(draft, "setMountainSkeleton", new Class<?>[]{String.class}, skeleton);
    }

    public boolean isPresetScreenFourPageWizard() {
        Optional<Class<?>> screenOpt = E2EContractBridge.findClass(E2EContractBridge.FQCN_PRESET_SCREEN);
        if (screenOpt.isEmpty()) return false;
        Class<?> clazz = screenOpt.get();
        try {
            clazz.getDeclaredMethod("getCurrentPage");
            clazz.getDeclaredMethod("nextPage");
            clazz.getDeclaredMethod("previousPage");
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }
}
