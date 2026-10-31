package com.geolab.worldgen.v5;

/** Bounded inherited swale geometry; this is not a calibrated erosion model. */
final class V5S1InheritedTributaries {
    static final String VERSION = "smooth-side-swales-to-central-trunk-v1";
    private static final double AMPLITUDE_METRES = 10;
    private static final double SUPPORT_RADIUS_IN_GRID_CELLS = 3.0;

    private V5S1InheritedTributaries() {}

    static double incisionsMetres(V5S1SceneRequest request, double x, double z) {
        double westStart = (request.width() - 1) * .12;
        double confluence = (request.width() - 1) * .38;
        if (x >= confluence) {
            double r = clamp((x - confluence) / (request.width() - 1 - confluence), 0, 1);
            double central = 2 * AMPLITUDE_METRES * (1 - smootherstep(r));
            return central * compactCrossChannel(request, z, request.outletZ());
        }
        return incision(request, x, z, -1, westStart, confluence)
                + incision(request, x, z, 1, westStart, confluence);
    }

    private static double incision(V5S1SceneRequest request, double x, double z, int side,
                                   double westStart, double confluence) {
        double t = clamp((x - westStart) / (confluence - westStart), 0, 1);
        double along = smoothstep(t);
        double centreZ = request.outletZ() + side * (request.depth() - 1) * .24 * (1 - along);
        double envelope = smoothstep(clamp((x - westStart) / Math.max(1, westStart), 0, 1));
        return AMPLITUDE_METRES * envelope * compactCrossChannel(request, z, centreZ);
    }

    private static double compactCrossChannel(V5S1SceneRequest request, double z, double centreZ) {
        double boundaryClearance = Math.min(centreZ, request.depth() - 1 - centreZ);
        double supportRadius = Math.min(SUPPORT_RADIUS_IN_GRID_CELLS, boundaryClearance * .45);
        double distance = Math.abs(z - centreZ) / supportRadius;
        double crossChannel = smoothstep(clamp(1 - distance, 0, 1));
        return crossChannel;
    }

    private static double smoothstep(double value) {
        value = clamp(value, 0, 1);
        return value * value * (3 - 2 * value);
    }

    private static double smootherstep(double value) {
        value = clamp(value, 0, 1);
        return value * value * value * (value * (value * 6 - 15) + 10);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
