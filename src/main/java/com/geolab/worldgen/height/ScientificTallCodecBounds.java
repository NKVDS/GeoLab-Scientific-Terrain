package com.geolab.worldgen.height;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.world.level.dimension.DimensionType;

/** Narrow single-value codec exception; does not certify engine readiness. */
public final class ScientificTallCodecBounds {
    private ScientificTallCodecBounds() {}

    public static Codec<Integer> dimensionField(int min, int max) {
        if (min == DimensionType.MIN_Y && max == DimensionType.MAX_Y)
            return exception(min, max, TallWorldSpec.MIN_Y);
        if (max == DimensionType.Y_SIZE && (min == 16 || min == 0))
            return exception(min, max, TallWorldSpec.HEIGHT);
        return Codec.intRange(min, max);
    }

    public static Codec<Integer> noiseField(int min, int max) {
        if (min == DimensionType.MIN_Y && max == DimensionType.MAX_Y)
            return exception(min, max, TallWorldSpec.MIN_Y);
        if (min == 0 && max == DimensionType.Y_SIZE)
            return exception(min, max, TallWorldSpec.HEIGHT);
        return Codec.intRange(min, max);
    }

    private static Codec<Integer> exception(int min, int max, int allowed) {
        return Codec.INT.validate(value -> value >= min && value <= max || value == allowed
            ? DataResult.success(value)
            : DataResult.error(() -> "Value " + value + " outside [" + min + ", " + max
                + "] and scientific exception " + allowed));
    }

    public static boolean tallTuple(int minY, int height) {
        return minY == TallWorldSpec.MIN_Y && height == TallWorldSpec.HEIGHT;
    }
}
