package com.geolab.worldgen.v5;

import java.util.function.ToDoubleBiFunction;

/** Bounded subtractive high-tributary-to-main-valley mouth profile for v23. */
final class V5S1InheritedHangingValley {
    static final String VERSION = "bounded-single-tributary-hanging-mouth-v3";
    static final double MAX_LOWERING_METRES = 4.0;
    private static final double START_FRACTION = .20;
    private static final double CONFLUENCE_FRACTION = .38;
    private static final double DOWNSTREAM_END_FRACTION = .56;
    private static final double SUPPORT_RADIUS_GRID_CELLS = 2.35;
    private static final double MINIMUM_PATH_DROP_METRES = .1;

    private V5S1InheritedHangingValley() {}

    static double loweringMetres(V5S1SceneRequest request, double x, double z, double safeScale) {
        return MAX_LOWERING_METRES * safeScale * rawUnitLowering(request, x, z);
    }

    /** Bound amplitude against the v22 centreline's measured discrete downhill margin. */
    static double pathSafeScale(V5S1SceneRequest request, ToDoubleBiFunction<Double, Double> v22Elevation) {
        double start = (request.width() - 1) * START_FRACTION;
        double end = (request.width() - 1) * DOWNSTREAM_END_FRACTION;
        double scale = 1;
        for (int xi = Math.max(0, (int) Math.floor(start)); xi <= Math.ceil(end); xi++) {
            double z0 = Math.rint(centreZ(request, xi));
            double z1 = Math.rint(centreZ(request, xi + 1));
            // A cut that fades downstream reduces the original downhill drop.
            double decrease = MAX_LOWERING_METRES
                    * (rawUnitLowering(request, xi, z0) - rawUnitLowering(request, xi + 1, z1));
            if (decrease <= 0) continue;
            double drop = v22Elevation.applyAsDouble((double) xi, z0)
                    - v22Elevation.applyAsDouble((double) xi + 1, z1);
            scale = Math.min(scale, Math.max(0, drop - MINIMUM_PATH_DROP_METRES) / decrease);
        }
        return clamp(scale, 0, 1);
    }

    static double peakX(V5S1SceneRequest request) {
        return (request.width() - 1) * CONFLUENCE_FRACTION;
    }

    static double rawUnitLowering(V5S1SceneRequest request, double x, double z) {
        double start = (request.width() - 1) * START_FRACTION;
        double confluence = peakX(request);
        double end = (request.width() - 1) * DOWNSTREAM_END_FRACTION;
        if (x <= start || x >= end) return 0;
        double along = x <= confluence
                ? smoothstep((x - start) / (confluence - start))
                : 1 - smoothstep((x - confluence) / (end - confluence));
        double centreZ = centreZ(request, x);
        double clearance = Math.min(centreZ, request.depth() - 1 - centreZ);
        double radius = Math.min(SUPPORT_RADIUS_GRID_CELLS, clearance * .45);
        if (!(radius > 0)) return 0;
        return along * smoothstep(1 - Math.abs(z - centreZ) / radius);
    }

    static double tributaryCentreZ(V5S1SceneRequest request, double x) {
        double westStart = (request.width() - 1) * .12;
        double confluence = peakX(request);
        double t = clamp((x - westStart) / (confluence - westStart), 0, 1);
        return request.outletZ() - (request.depth() - 1) * .24 * (1 - smoothstep(t));
    }

    static double centreZ(V5S1SceneRequest request, double x) {
        double confluence = peakX(request);
        if (x <= confluence) return tributaryCentreZ(request, x);
        double end = (request.width() - 1) * DOWNSTREAM_END_FRACTION;
        double t = smoothstep((x - confluence) / (end - confluence));
        double trunkZ = V5S1InheritedTributaries.centralTrunkCentreZ(request, x, true);
        return request.outletZ() + (trunkZ - request.outletZ()) * t;
    }

    private static double smoothstep(double value) {
        double t = clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
