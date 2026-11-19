package com.geolab.worldgen.v5.dag;

import com.geolab.GeoLabRockBlocks;
import com.geolab.worldgen.geology.ScientificDepositType;
import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.v5.S2Checks;
import com.geolab.worldgen.v5.S2SeededPipeline;
import java.util.Objects;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Continuous monotonic vertical horizon column at 1m voxel resolution:
 * {@code MIN_Y <= bedrockTop <= regolithTop <= talusTop <= tillTop <= gravelTop <= siltTop (= groundTop) <= waterTop}.
 *
 * <p>Preserves provenance separation from {@code G1} directly into proprietary teaching blocks
 * in {@code G2a} ({@code ChunkStatus.NOISE}) while guaranteeing zero negative layer thicknesses
 * and 100% solid support under cohesionless {@code ColoredFallingBlock} deposits.</p>
 */
public record ColumnHorizons(
        int bedrockTop,
        int regolithTop,
        int talusTop,
        int tillTop,
        int gravelTop,
        int siltTop,
        int waterTop,
        int snowBlocks,
        int snowLayers,
        ScientificRockType bedrockRock,
        Direction.Axis bedrockAxis
) {
    public ColumnHorizons {
        Objects.requireNonNull(bedrockRock, "bedrockRock");
        Objects.requireNonNull(bedrockAxis, "bedrockAxis");
        if (bedrockTop < TallWorldSpec.NATURAL_MIN_Y
                || regolithTop < bedrockTop
                || talusTop < regolithTop
                || tillTop < talusTop
                || gravelTop < tillTop
                || siltTop < gravelTop
                || waterTop < siltTop
                || siltTop > TallWorldSpec.NATURAL_MAX_Y
                || waterTop > TallWorldSpec.NATURAL_MAX_Y) {
            throw new IllegalStateException("C1: non-monotonic or out-of-bounds ColumnHorizons: bedrock="
                    + bedrockTop + ", regolith=" + regolithTop + ", talus=" + talusTop
                    + ", till=" + tillTop + ", gravel=" + gravelTop + ", silt=" + siltTop
                    + ", water=" + waterTop);
        }
        // Standing water prevents dry snowpack accumulation on the water surface itself.
        S2Checks.requireC1Column(bedrockTop, Math.max(siltTop, waterTop), snowBlocks, snowLayers);
    }

    public int groundTop() { return siltTop; }

    public int fluidOrGroundTop() { return Math.max(siltTop, waterTop); }

    public int top() {
        return fluidOrGroundTop() + snowBlocks + (snowLayers == 0 ? 0 : 1);
    }

    public S2SeededPipeline.Projection toLegacyProjection() {
        return new S2SeededPipeline.Projection(bedrockTop, fluidOrGroundTop(), snowBlocks, snowLayers);
    }

    /** Maps voxel elevation {@code y} to its exact proprietary GeoLab rock/deposit or fluid/snow state. */
    public BlockState stateAt(int y) {
        if (y <= bedrockTop) {
            BlockState base = GeoLabRockBlocks.block(bedrockRock).defaultBlockState();
            return bedrockRock.oriented() ? base.setValue(RotatedPillarBlock.AXIS, bedrockAxis) : base;
        }
        if (y <= regolithTop) {
            return GeoLabRockBlocks.depositBlock(ScientificDepositType.WEATHERED_REGOLITH).defaultBlockState();
        }
        if (y <= talusTop) {
            return GeoLabRockBlocks.depositBlock(ScientificDepositType.TALUS_BRECCIA).defaultBlockState();
        }
        if (y <= tillTop) {
            return GeoLabRockBlocks.depositBlock(ScientificDepositType.GLACIAL_TILL).defaultBlockState();
        }
        if (y <= gravelTop) {
            return GeoLabRockBlocks.depositBlock(ScientificDepositType.ALLUVIAL_GRAVEL).defaultBlockState();
        }
        if (y <= siltTop) {
            return GeoLabRockBlocks.depositBlock(ScientificDepositType.ALLUVIAL_SILT).defaultBlockState();
        }
        if (y <= waterTop) {
            return Blocks.WATER.defaultBlockState();
        }
        int snowBase = fluidOrGroundTop();
        if (y <= snowBase + snowBlocks) {
            return Blocks.SNOW_BLOCK.defaultBlockState();
        }
        if (snowLayers > 0 && y == top()) {
            return Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, snowLayers);
        }
        return Blocks.AIR.defaultBlockState();
    }
}
