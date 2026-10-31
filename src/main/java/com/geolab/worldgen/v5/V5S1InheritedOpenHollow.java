package com.geolab.worldgen.v5;

/**
 * Smooth negative inherited bedrock relief upstream of the sill, supplied before
 * evolution. This engineering input is an open valley hollow, not a calibrated
 * origin model, a closed basin, a pond inventory or an ice-cirque claim.
 */
public final class V5S1InheritedOpenHollow {
    public static final String VERSION = "compact-smooth-open-bedrock-hollow-v1";
    public static final double DEPTH_METRES = 4;
    public static final double WEST_FOOT_FRACTION = .24;
    public static final double CENTRE_FRACTION = .38;
    public static final double EAST_FOOT_FRACTION = .54;
    private static final double HALF_WIDTH_GRID_CELLS = 3;

    private V5S1InheritedOpenHollow() {}

    /** Positive lowering depth in physical local coordinates, for corners and centres alike. */
    public static double depthMetres(V5S1SceneRequest request, double xMetres, double zMetres) {
        double length = (request.width() - 1) * request.cellSizeMetres();
        double x = xMetres / length;
        if (x <= WEST_FOOT_FRACTION || x >= EAST_FOOT_FRACTION) return 0;
        double radius = Math.min(HALF_WIDTH_GRID_CELLS, (request.depth() - 1) * .2)
                * request.cellSizeMetres();
        double lateral = Math.abs(zMetres - request.outletZ() * request.cellSizeMetres()) / radius;
        if (lateral >= 1) return 0;
        double along = x <= CENTRE_FRACTION
                ? smoothstep((x - WEST_FOOT_FRACTION) / (CENTRE_FRACTION - WEST_FOOT_FRACTION))
                : 1 - smoothstep((x - CENTRE_FRACTION) / (EAST_FOOT_FRACTION - CENTRE_FRACTION));
        return DEPTH_METRES * along * (1 - smoothstep(lateral));
    }

    public static boolean supports(V5S1SceneRequest request, double xMetres, double zMetres) {
        return depthMetres(request, xMetres, zMetres) > 0;
    }

    private static double smoothstep(double t) { return t * t * (3 - 2 * t); }
}
