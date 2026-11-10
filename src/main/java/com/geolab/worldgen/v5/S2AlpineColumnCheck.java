package com.geolab.worldgen.v5;

/** Independent C1 checks for the metre-snow experiment's continuous-to-block projection.
 * Rock/cover round to metre tops; snow is truncated to vanilla eighth-metre layers.
 * This checks representability, not scientific calibration or landform identity. */
public final class S2AlpineColumnCheck {
    public record Projection(int rockTop, int groundTop, int snowBlocks, int snowLayers,
                             double unrepresentedSnowWaterMetres) {
        public int top() { return groundTop + snowBlocks + (snowLayers == 0 ? 0 : 1); }
    }

    private S2AlpineColumnCheck() {}

    public static Projection check(S2AlpineSnowHistory.Column column, int minY, int height) {
        if (column == null || height <= 0) throw new IllegalArgumentException("Missing alpine projection");
        var terrain = column.terrain();
        double rock = terrain.bedrockY(), cover = terrain.coverMetres();
        if (!Double.isFinite(rock) || !Double.isFinite(cover) || cover < 0
                || !Double.isFinite(rock + cover))
            throw new IllegalArgumentException("Invalid alpine ground inventory");
        long rockTop = Math.round(rock), groundTop = Math.round(rock + cover);
        double eighths = StrictMath.floor(column.snowWaterDepth()
                * S2AlpineSnowHistory.WATER_DENSITY / S2AlpineSnowHistory.DISPLAY_SNOW_DENSITY * 8);
        if (!Double.isFinite(eighths) || eighths < 0 || eighths > 4096)
            throw new IllegalArgumentException("Snow projection exceeds bounded support");
        int units = (int) eighths;
        long top = groundTop + (units + 7) / 8;
        if (rockTop < minY || groundTop < rockTop || top >= (long) minY + height)
            throw new IllegalArgumentException("Alpine projection outside native world envelope");
        double representedWater = units / 8.0 * S2AlpineSnowHistory.DISPLAY_SNOW_DENSITY
                / S2AlpineSnowHistory.WATER_DENSITY;
        double residual = column.snowWaterDepth() - representedWater;
        double quantum = S2AlpineSnowHistory.DISPLAY_SNOW_DENSITY
                / S2AlpineSnowHistory.WATER_DENSITY / 8.0;
        double tolerance = 16 * Math.ulp(Math.max(1, column.snowWaterDepth()));
        if (residual < -tolerance || residual > quantum + tolerance)
            throw new IllegalStateException("Unbounded snow quantization residual");
        return new Projection((int) rockTop, (int) groundTop, units / 8, units % 8, residual);
    }
}
