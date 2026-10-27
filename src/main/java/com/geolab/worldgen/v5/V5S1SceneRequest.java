package com.geolab.worldgen.v5;

/** Immutable, bounded input for the first V5 alpine bare-rock scene. */
public record V5S1SceneRequest(
        long seed,
        int width,
        int depth,
        double cellSizeMetres,
        double baseElevationMetres,
        double rainfallMetresPerYear,
        double durationYears,
        int outletX,
        int outletZ) {

    public V5S1SceneRequest {
        if (width < 5 || depth < 5 || width > 33 || depth > 33 || depth % 2 == 0)
            throw new IllegalArgumentException("S1 requires 5..33 nodes per axis and odd depth");
        if (!(Double.isFinite(cellSizeMetres) && cellSizeMetres >= 4 && cellSizeMetres <= 32))
            throw new IllegalArgumentException("Solver spacing must be 4..32 metres; blocks remain one metre");
        if (!(Double.isFinite(baseElevationMetres) && baseElevationMetres >= 800 && baseElevationMetres <= 1400))
            throw new IllegalArgumentException("Inherited outlet bed must be Y=800..1400");
        if (!(Double.isFinite(rainfallMetresPerYear) && rainfallMetresPerYear >= 0 && rainfallMetresPerYear <= 2))
            throw new IllegalArgumentException("Rainfall must be 0..2 metres/year");
        if (!(Double.isFinite(durationYears) && durationYears > 0 && durationYears <= 2000))
            throw new IllegalArgumentException("Duration must be positive and at most 2000 years");
        if (outletX != width - 1 || outletZ != depth / 2)
            throw new IllegalArgumentException("Outlet must be the centre of the eastern boundary");
    }

    public static V5S1SceneRequest defaultScene(long seed) {
        return new V5S1SceneRequest(seed, 17, 17, 16.0, 1000.0, 0.8, 1000.0, 16, 8);
    }
}
