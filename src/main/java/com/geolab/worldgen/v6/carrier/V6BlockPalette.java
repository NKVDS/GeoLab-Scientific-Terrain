package com.geolab.worldgen.v6.carrier;

import com.geolab.GeoLabRockBlocks;
import com.geolab.worldgen.geology.ScientificDepositType;
import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Minecraft adapter for the same material decisions used in offline geologic sections. */
public enum V6BlockPalette implements V6ColumnProfile.Palette<BlockState> {
    INSTANCE;

    @Override public BlockState rock(ScientificRockType rock) {
        return GeoLabRockBlocks.block(rock).defaultBlockState();
    }

    @Override public BlockState deposit(ScientificDepositType type) {
        return GeoLabRockBlocks.depositBlock(type).defaultBlockState();
    }

    @Override public BlockState soil(V6ColumnProfile.Cover cover, ScientificDepositType parent) {
        return switch (cover) {
            case NONE -> deposit(parent);
            case SKELETAL -> Blocks.COARSE_DIRT.defaultBlockState();
            case WET_SOIL -> Blocks.MUD.defaultBlockState();
            case SNOWBED, TUNDRA -> Blocks.MOSS_BLOCK.defaultBlockState();
            case STEPPE -> Blocks.ROOTED_DIRT.defaultBlockState();
            case MEADOW -> Blocks.GRASS_BLOCK.defaultBlockState();
        };
    }

    @Override public BlockState plant(V6ColumnProfile.Plant plant) {
        return switch (plant) {
            case GRASS -> Blocks.SHORT_GRASS.defaultBlockState();
            case DRY_GRASS -> Blocks.SHORT_DRY_GRASS.defaultBlockState();
            case SHRUB -> Blocks.BUSH.defaultBlockState();
            case FERN -> Blocks.FERN.defaultBlockState();
            case MOSS -> Blocks.MOSS_CARPET.defaultBlockState();
            case NONE -> air();
        };
    }

    @Override public BlockState air() { return Blocks.AIR.defaultBlockState(); }
    @Override public BlockState blueIce() { return Blocks.BLUE_ICE.defaultBlockState(); }
    @Override public BlockState packedIce() { return Blocks.PACKED_ICE.defaultBlockState(); }
    @Override public BlockState ice() { return Blocks.ICE.defaultBlockState(); }

    @Override public BlockState movingWater(int level) {
        return Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, level);
    }

    @Override public BlockState water(boolean falling) {
        BlockState water = Blocks.WATER.defaultBlockState();
        return falling ? water.setValue(LiquidBlock.LEVEL, 8) : water;
    }

    @Override public BlockState snow(int layers) {
        return layers == 8 ? Blocks.SNOW_BLOCK.defaultBlockState()
                : Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, layers);
    }
}
