package com.geolab.worldgen.v5;

/** Bounded, uncalibrated transport-capacity scenario for the v24 candidate. */
public final class V5S1ValleyFillTransport {
    public static final double BASE_CONCENTRATION = 1e-5;
    public static final double MAX_ADDED_CONCENTRATION = 1.9e-4;

    private V5S1ValleyFillTransport() {}

    /** Spatial capacity contrast derived from the inherited curved trunk and low-reach slope proxy. */
    public static double concentration(V5S1SceneRequest request, double xMetres, double zMetres) {
        double step = request.cellSizeMetres();
        double x = xMetres / step;
        double z = zMetres / step;
        double outletX = request.width() - 1.0;
        double reach = smoothstep((x - .38 * outletX) / (.62 * outletX));
        double centre = V5S1InheritedTributaries.centralTrunkCentreZ(request, x, true);
        double channel = Math.exp(-Math.pow(Math.abs(z - centre) / 2.2, 2));
        double slope = inheritedSlopeProxy(request, x, z);
        double slopeWeight = smoothstep(Math.min(1, slope / .30));
        double value = BASE_CONCENTRATION + MAX_ADDED_CONCENTRATION * reach * channel
                * (.35 + .65 * slopeWeight);
        return Math.max(BASE_CONCENTRATION, Math.min(BASE_CONCENTRATION + MAX_ADDED_CONCENTRATION, value));
    }

    /** Exact transport-disabled control; zero capacity still permits local deposition. */
    public static double transportDisabledConcentration(V5S1SceneRequest request,
                                                        double xMetres, double zMetres) {
        return 0;
    }

    private static double inheritedSlopeProxy(V5S1SceneRequest request, double x, double z) {
        double relief = V5S1SceneGenerator.inheritedRidgeNetworkRelief(request);
        double left = V5S1SceneGenerator.inheritedRidgeNetworkElevation(request,
                Math.max(0, x - .5), z, relief);
        double right = V5S1SceneGenerator.inheritedRidgeNetworkElevation(request,
                Math.min(request.width() - 1.0, x + .5), z, relief);
        return Math.abs(right - left) / request.cellSizeMetres();
    }

    private static double smoothstep(double value) {
        double t = Math.max(0, Math.min(1, value));
        return t * t * (3 - 2 * t);
    }
}
