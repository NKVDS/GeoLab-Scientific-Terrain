package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseDryBedrockSlopeFailure;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A bounded inherited rock-domain control, not a random surface decoration or
 * a reconstructed regional geology map. Its values affect both incision and
 * the exposed native bedrock projection.
 */
public enum V5S1Lithology {
    RESISTANT_GRANITE(0.18, .00005, 20_000, .015),
    WEAKER_SANDSTONE(0.42, .0001, 10_000, .045);

    private static final String MODEL = "v5-s1-inherited-lithology-bands-v3";
    private final double streamErodibility;
    private final double bareRockProductionMetresPerYear;
    private final SparseDryBedrockSlopeFailure.Strength dryFailureStrength;
    // Local engineering transport proxy tied to inherited host lithology.
    private final double sedimentDiffusivitySquareMetresPerYear;

    V5S1Lithology(double streamErodibility, double bareRockProductionMetresPerYear,
                  double dryFailureCohesionPa, double sedimentDiffusivitySquareMetresPerYear) {
        this.streamErodibility = streamErodibility;
        this.bareRockProductionMetresPerYear = bareRockProductionMetresPerYear;
        this.sedimentDiffusivitySquareMetresPerYear = sedimentDiffusivitySquareMetresPerYear;
        this.dryFailureStrength = new SparseDryBedrockSlopeFailure.Strength(
                dryFailureCohesionPa, 2_700, Math.toRadians(35));
    }

    public double streamErodibility() { return streamErodibility; }
    /** Engineering sensitivity values, not measured alpine weathering rates. */
    public double bareRockProductionMetresPerYear() { return bareRockProductionMetresPerYear; }
    /** Local host-domain proxy, not a grain-mixture property or measured lithology rate. */
    public double sedimentDiffusivitySquareMetresPerYear() { return sedimentDiffusivitySquareMetresPerYear; }
    /** Uncalibrated engineering sensitivity: only cohesion differs between the inherited rock domains. */
    public SparseDryBedrockSlopeFailure.Strength dryFailureStrength() { return dryFailureStrength; }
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
