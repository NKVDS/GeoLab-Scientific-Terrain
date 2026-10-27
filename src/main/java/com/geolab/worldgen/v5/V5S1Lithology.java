package com.geolab.worldgen.v5;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A bounded inherited rock-domain control, not a random surface decoration or
 * a reconstructed regional geology map. Its values affect both incision and
 * the exposed native bedrock projection.
 */
public enum V5S1Lithology {
    RESISTANT_GRANITE(0.18, .00005),
    WEAKER_SANDSTONE(0.42, .0001);

    private static final String MODEL = "v5-s1-inherited-lithology-bands-v1";
    private final double streamErodibility;
    private final double bareRockProductionMetresPerYear;

    V5S1Lithology(double streamErodibility, double bareRockProductionMetresPerYear) {
        this.streamErodibility = streamErodibility;
        this.bareRockProductionMetresPerYear = bareRockProductionMetresPerYear;
    }

    public double streamErodibility() { return streamErodibility; }
    /** Engineering sensitivity values, not measured alpine weathering rates. */
    public double bareRockProductionMetresPerYear() { return bareRockProductionMetresPerYear; }
    /** Accesses the Minecraft registry only from a native block-realization path. */
    public BlockState nativeState() {
        return this == RESISTANT_GRANITE ? Blocks.GRANITE.defaultBlockState() : Blocks.SANDSTONE.defaultBlockState();
    }

    /** A seed-rotated, continuous 48m-scale inherited band field. */
    public static V5S1Lithology at(long seed, double xMetres, double zMetres) {
        double angle = 0.22 + unit(seed) * 0.7;
        double offset = (unit(seed ^ 0x9E3779B97F4A7C15L) - .5) * 18;
        double transverse = -Math.sin(angle) * xMetres + Math.cos(angle) * zMetres + offset;
        return Math.sin(transverse * Math.PI / 48.0) >= 0 ? RESISTANT_GRANITE : WEAKER_SANDSTONE;
    }

    public static String model() { return MODEL; }

    private static double unit(long seed) {
        long h = (seed ^ (seed >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return ((h ^ (h >>> 31)) >>> 11) * 0x1.0p-53;
    }
}
