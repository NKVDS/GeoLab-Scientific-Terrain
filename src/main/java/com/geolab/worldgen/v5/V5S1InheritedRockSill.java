package com.geolab.worldgen.v5;

/** Compact inherited bedrock relief, supplied before any evolution; not calibrated. */
public final class V5S1InheritedRockSill {
    public static final String VERSION = "compact-smooth-central-rock-sill-v1";
    public static final double HEIGHT_METRES = 6;
    public static final double WEST_FOOT_FRACTION = .42;
    public static final double CREST_FRACTION = .64;
    public static final double EAST_FOOT_FRACTION = .80;
    private static final double HALF_WIDTH_GRID_CELLS = 3;

    private V5S1InheritedRockSill() {}

    /** Physical local coordinates, shared by corners, triangle centres and QA. */
    public static double reliefMetres(V5S1SceneRequest request, double xMetres, double zMetres) {
        double length = (request.width() - 1) * request.cellSizeMetres();
        double x = xMetres / length;
        if (x <= WEST_FOOT_FRACTION || x >= EAST_FOOT_FRACTION) return 0;
        double radius = Math.min(HALF_WIDTH_GRID_CELLS, (request.depth() - 1) * .2)
                * request.cellSizeMetres();
        double lateral = Math.abs(zMetres - request.outletZ() * request.cellSizeMetres()) / radius;
        if (lateral >= 1) return 0;
        double along = x <= CREST_FRACTION
                ? smoothstep((x - WEST_FOOT_FRACTION) / (CREST_FRACTION - WEST_FOOT_FRACTION))
                : 1 - smoothstep((x - CREST_FRACTION) / (EAST_FOOT_FRACTION - CREST_FRACTION));
        return HEIGHT_METRES * along * (1 - smoothstep(lateral));
    }

    public static boolean supports(V5S1SceneRequest request, double xMetres, double zMetres) {
        return reliefMetres(request, xMetres, zMetres) > 0;
    }

    private static double smoothstep(double t) { return t * t * (3 - 2 * t); }
}
