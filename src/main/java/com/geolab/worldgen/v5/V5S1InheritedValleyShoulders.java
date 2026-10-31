package com.geolab.worldgen.v5;

import java.util.function.ToDoubleBiFunction;

/** Bounded, interrupted one-flank valley-shoulder widening for the v25 slice. */
final class V5S1InheritedValleyShoulders {
    static final String VERSION = "bounded-interrupted-asymmetric-valley-shoulders-v4";
    static final double MAX_LOWERING_METRES = 4.0;
    private static final double START_FRACTION = .43;
    private static final double FIRST_END_FRACTION = .55;
    private static final double SECOND_START_FRACTION = .68;
    private static final double END_FRACTION = .88;
    private static final double INNER_WALL_DISTANCE_CELLS = 1.2;
    private static final double OUTER_WALL_DISTANCE_CELLS = 3.6;
    private static final double MAX_WIDENING_CELLS = .3;

    private V5S1InheritedValleyShoulders() {}

    /** The transverse wall profile needs enough nodes for an interior shoulder and a gap. */
    static boolean supports(V5S1SceneRequest request) {
        return request.width() >= 13 && request.depth() >= 11;
    }

    static double loweringMetres(V5S1SceneRequest request, double x, double z, double scale,
                                 ToDoubleBiFunction<Double, Double> sourceSurface) {
        if (!(scale >= 0 && scale <= 1)) throw new IllegalArgumentException("Invalid shoulder scale");
        double applied = unscaledLoweringMetres(request, x, z, sourceSurface) * scale;
        if (applied > MAX_LOWERING_METRES + 1e-9)
            throw new IllegalStateException("v25 applied inherited widening exceeds its 4 m lowering bound: " + applied);
        return applied;
    }

    static double unscaledLoweringMetres(V5S1SceneRequest request, double x, double z,
                                         ToDoubleBiFunction<Double, Double> sourceSurface) {
        if (!supports(request) || x <= 0 || x >= request.width() - 1) return 0;
        double span = request.width() - 1.0;
        double along = interruptedEnvelope((x / span - START_FRACTION)
                / (END_FRACTION - START_FRACTION));
        if (along <= 0) return 0;
        double trunk = V5S1InheritedTributaries.centralTrunkCentreZ(request, x, true);
        double distance = side(request) * (z - trunk);
        double t = (distance - INNER_WALL_DISTANCE_CELLS)
                / (OUTER_WALL_DISTANCE_CELLS - INNER_WALL_DISTANCE_CELLS);
        if (t <= 0 || t >= 1) return 0;
        double shift = MAX_WIDENING_CELLS * Math.sin(Math.PI * t) * Math.sin(Math.PI * t);
        double sourceZ = trunk + side(request) * distance;
        double compressedZ = trunk + side(request) * (distance - shift);
        double source = sourceSurface.applyAsDouble(x, sourceZ);
        double compressed = sourceSurface.applyAsDouble(x, compressedZ);
        double lowering = source - compressed;
        if (!(lowering > 0))
            throw new IllegalStateException("v25 widening support is not on an outward-rising v24 wall at x=" + x
                    + ", z=" + z + ", source=" + source + ", mapped=" + compressed);
        return lowering * along;
    }

    static int side(V5S1SceneRequest request) {
        return (request.seed() & 1L) == 0 ? -1 : 1;
    }

    static double innerWallDistanceCells() { return INNER_WALL_DISTANCE_CELLS; }
    static double outerWallDistanceCells() { return OUTER_WALL_DISTANCE_CELLS; }
    static double maximumWideningCells() { return MAX_WIDENING_CELLS; }

    static double interruptedEnvelope(double normalizedX) {
        double t = clamp(normalizedX, 0, 1);
        double firstEnd = (FIRST_END_FRACTION - START_FRACTION)
                / (END_FRACTION - START_FRACTION);
        double secondStart = (SECOND_START_FRACTION - START_FRACTION)
                / (END_FRACTION - START_FRACTION);
        double first = smoothstep(t / firstEnd) * (1 - smoothstep((t - firstEnd) / .10));
        double second = smoothstep((t - secondStart) / .10)
                * (1 - smoothstep((t - .90) / .10));
        return Math.max(0, Math.min(1, Math.max(first, second)));
    }

    private static double smoothstep(double value) {
        double t = clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
