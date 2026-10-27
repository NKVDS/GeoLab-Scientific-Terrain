package com.geolab.worldgen.v5;

import com.geolab.worldgen.height.TallWorldSpec;

/**
 * Deterministic outer-world adapter for the playable V5 development route.
 *
 * <p>The frozen S1 scene remains authoritative in its reviewed support. Outside
 * that support this adapter supplies a continuous, dry, traversable alpine
 * continuation. It is intentionally not part of the S1 scientific inventory,
 * landform locator, or the 79-item acceptance claim.</p>
 */
public final class V5S1PlayableContinuation {
    // Bump whenever the outer field, seam, snow or lithology mapping changes.
    public static final String MODEL_VERSION = "v5-s1-provisional-analytic-continuation-v2";
    private static final double TRANSITION_METRES = 768.0;
    private V5S1PlayableContinuation() {}

    public static V5S1BlockColumn column(V5S1Scene scene, int worldX, int worldZ) {
        int extentX = V5S1BlockMapper.extentBlocks(scene.request().width(), scene.request().cellSizeMetres());
        int extentZ = V5S1BlockMapper.extentBlocks(scene.request().depth(), scene.request().cellSizeMetres());
        int halfX = extentX / 2, halfZ = extentZ / 2;
        var inside = V5S1BlockMapper.worldColumn(scene, worldX, worldZ);
        if (inside.isPresent()) return inside.orElseThrow();

        int edgeX = clamp(worldX, -halfX, halfX);
        int edgeZ = clamp(worldZ, -halfZ, halfZ);
        var edge = V5S1BlockMapper.worldColumn(scene, edgeX, edgeZ).orElseThrow();
        double distance = Math.hypot(worldX - edgeX, worldZ - edgeZ);
        double edgeSlope = 0.04 * distance;
        long seed = scene.request().seed();
        var field = V5S1Part1Field.sample(seed, worldX, worldZ);
        // The analytic field describes relief above the same outlet datum as S1.
        double outer = scene.request().baseElevationMetres() + field.surface();
        double blend = smooth(clamp(distance / TRANSITION_METRES, 0.0, 1.0));
        double surface = edge.surfaceY() + edgeSlope + blend * (outer - edge.surfaceY() - edgeSlope);
        if (!Double.isFinite(surface)) throw new IllegalStateException("V5 playable continuation produced non-finite height");
        int top = (int) Math.floor(surface);
        int bedrock = Math.max(TallWorldSpec.MIN_Y + 8,
                (int) Math.floor(surface - 8.0 - 3.0 * noise01(worldX, worldZ, seed)));
        return new V5S1BlockColumn(worldX, worldZ, Math.min(bedrock, top), top, surface - top,
                field.snowLayers(),
                V5S1Lithology.at(seed, worldX, worldZ));
    }

    private static int clamp(int value, int min, int max) { return Math.max(min, Math.min(max, value)); }
    private static double clamp(double value, double min, double max) { return Math.max(min, Math.min(max, value)); }
    private static double smooth(double t) { return t * t * (3.0 - 2.0 * t); }
    private static double noise01(int x, int z, long seed) {
        long value = seed ^ (long) x * 0x9E3779B97F4A7C15L ^ (long) z * 0xC2B2AE3D27D4EB4FL;
        value ^= value >>> 30; value *= 0xBF58476D1CE4E5B9L;
        value ^= value >>> 27; value *= 0x94D049BB133111EBL;
        value ^= value >>> 31;
        return (value >>> 11) * 0x1.0p-53;
    }
}
