package com.geolab.worldgen.metre;

/** Explicit voxel approximation of moving water, independent of discharge or
 * lake storage. Uses only vanilla water's 1..8 fluid amounts (ninths of a metre).
 * Positive occupancy is represented by at least the minimum vanilla amount.
 * This is a rendering proxy with an explicit bounded depth/head error, never
 * additional discharge, stored water, or permission to incise the bed. */
public record VanillaWaterColumn(int firstAirY, int topLevel, double modeledDepth,
                                 double representedDepth, double depthError, double headError) {
    public static final String VERSION = "vanilla-flow-depth-ninths-v1";
    public VanillaWaterColumn {
        if (topLevel < 0 || topLevel > 7 || !Double.isFinite(modeledDepth + representedDepth + depthError + headError)
                || modeledDepth <= 0 || representedDepth <= 0 || Math.abs(depthError) > 1.0 / 9 + 1e-9
                || Math.abs(headError) > 1 + 1.0 / 9 + 1e-9)
            throw new IllegalArgumentException("Invalid vanilla water approximation");
    }
    public static VanillaWaterColumn realize(double bedY, double headY) {
        double depth = headY - bedY;
        if (!Double.isFinite(bedY + headY) || depth <= 0) throw new IllegalArgumentException("No positive water depth");
        int full = (int) Math.floor(depth);
        int amount = Math.max(1, (int) Math.round((depth - full) * 9));
        // Vanilla has no isolated full-height top fluid state. Eight ninths
        // is the closest top surface; lower cells have water above them.
        amount = Math.min(8, amount);
        int solid = Math.toIntExact((long) Math.floor(bedY));
        int first = Math.addExact(solid, Math.addExact(full, 2));
        double represented = full + amount / 9.0;
        return new VanillaWaterColumn(first, 8 - amount, depth, represented,
                represented - depth, solid + 1 + represented - headY);
    }
    public int levelAt(int y) { return y == firstAirY - 1 ? topLevel : 0; }
}
