package com.geolab.worldgen;

import net.minecraft.core.BlockPos;

/**
 * Scope for the vanilla {@code Biome} temperature cache.
 *
 * <p>{@link BlockPos#asLong()} allocates twelve bits to Y in the locked
 * Minecraft 26.2.0.76 source, so its lossless signed range is -2048..2047.
 * The scientific dimension extends to Y 6143; allowing those coordinates into
 * Biome's cache aliases them with a lower coordinate (for example 2048 with
 * -2048). The cache must therefore be bypassed outside the packed range. This
 * is coordinate-scoped rather than a global/tall-world flag: all ordinary
 * legal dimension coordinates retain vanilla caching and semantics.</p>
 */
public final class BiomeTemperatureCacheScope {
    /** Vanilla 26.2 BlockPos.PACKED_Y_LENGTH; do not widen without a source update. */
    public static final int PACKED_Y_LENGTH = 12;
    public static final int PACKED_MIN_Y = -(1 << (PACKED_Y_LENGTH - 1));
    public static final int PACKED_MAX_Y = (1 << (PACKED_Y_LENGTH - 1)) - 1;

    private BiomeTemperatureCacheScope() {}

    /** True only when {@code BlockPos.asLong()} cannot preserve the Y value. */
    public static boolean requiresUncachedY(int y) {
        return y < PACKED_MIN_Y || y > PACKED_MAX_Y;
    }

    /** True only when {@code BlockPos.asLong()} cannot preserve this Y value. */
    public static boolean requiresUncachedTemperature(BlockPos pos) {
        return requiresUncachedY(pos.getY());
    }
}