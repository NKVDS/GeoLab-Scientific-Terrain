package com.geolab.worldgen.v5.e2e.contract;

import net.minecraft.server.level.ServerPlayer;

/**
 * Contract bridge wrapper for PlanetPositionPayload, PlanetPositionBroadcaster,
 * and PlanetBannerOverlay.
 */
public final class NetworkBannerContract {

    public boolean isPayloadAvailable() {
        return E2EContractBridge.isClassAvailable(E2EContractBridge.FQCN_PLANET_PAYLOAD);
    }

    public boolean isBroadcasterAvailable() {
        return E2EContractBridge.isClassAvailable(E2EContractBridge.FQCN_PLANET_BROADCASTER);
    }

    public boolean isOverlayAvailable() {
        return E2EContractBridge.isClassAvailable(E2EContractBridge.FQCN_PLANET_BANNER_OVERLAY);
    }

    public Object createPayload(double latitudeDeg, double distanceToEquatorKm, boolean isNorth,
                                 String circulationCell, String climateClassCode, String climateClassName,
                                 String terrainBelt, String landformSkeleton,
                                 int currentBlockY, int trueElevationMetres) {
        Class<?> clazz = E2EContractBridge.requireClass(E2EContractBridge.FQCN_PLANET_PAYLOAD);
        return E2EContractBridge.instantiate(clazz,
                new Class<?>[]{double.class, double.class, boolean.class,
                        String.class, String.class, String.class, String.class, String.class,
                        int.class, int.class},
                latitudeDeg, distanceToEquatorKm, isNorth, circulationCell, climateClassCode, climateClassName,
                terrainBelt, landformSkeleton, currentBlockY, trueElevationMetres);
    }

    public double getPayloadLatitude(Object payload) {
        return (double) E2EContractBridge.invokeInstance(payload, "latitudeDeg", new Class<?>[0]);
    }

    public double getPayloadDistanceKm(Object payload) {
        return (double) E2EContractBridge.invokeInstance(payload, "distanceToEquatorKm", new Class<?>[0]);
    }

    public boolean isPayloadNorth(Object payload) {
        return (boolean) E2EContractBridge.invokeInstance(payload, "isNorth", new Class<?>[0]);
    }

    public String getPayloadCirculation(Object payload) {
        return (String) E2EContractBridge.invokeInstance(payload, "circulationCell", new Class<?>[0]);
    }

    public int getPayloadTrueElevation(Object payload) {
        return (int) E2EContractBridge.invokeInstance(payload, "trueElevationMetres", new Class<?>[0]);
    }

    public void broadcastPlayerPosition(ServerPlayer player) {
        Class<?> clazz = E2EContractBridge.requireClass(E2EContractBridge.FQCN_PLANET_BROADCASTER);
        E2EContractBridge.invokeStatic(clazz, "broadcastPlayerPosition",
                new Class<?>[]{ServerPlayer.class}, player);
    }

    public Object createBannerOverlay() {
        Class<?> clazz = E2EContractBridge.requireClass(E2EContractBridge.FQCN_PLANET_BANNER_OVERLAY);
        return E2EContractBridge.instantiate(clazz, new Class<?>[0]);
    }

    public int getBannerRemainingTicks(Object overlay) {
        return (int) E2EContractBridge.invokeInstance(overlay, "getRemainingTicks", new Class<?>[0]);
    }

    public void tickBanner(Object overlay) {
        E2EContractBridge.invokeInstance(overlay, "tick", new Class<?>[0]);
    }

    public boolean isBannerVisible(Object overlay) {
        return (boolean) E2EContractBridge.invokeInstance(overlay, "isVisible", new Class<?>[0]);
    }
}
