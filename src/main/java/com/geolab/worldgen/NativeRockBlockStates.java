package com.geolab.worldgen;

import com.geolab.worldgen.geology.GeologicalMaterial;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Vanilla-only expression of approved rock evidence; no registry or random texture choices. */
public final class NativeRockBlockStates {
    private NativeRockBlockStates() {}
    public static BlockState state(GeologicalMaterial rock) {
        return switch(rock.proxy()) {
            case STONE->Blocks.STONE.defaultBlockState();case GRANITE->Blocks.GRANITE.defaultBlockState();
            case DIORITE->Blocks.DIORITE.defaultBlockState();case ANDESITE->Blocks.ANDESITE.defaultBlockState();
            case TUFF->Blocks.TUFF.defaultBlockState();case OBSIDIAN->Blocks.OBSIDIAN.defaultBlockState();
            case SANDSTONE->Blocks.SANDSTONE.defaultBlockState();case CALCITE->Blocks.CALCITE.defaultBlockState();
            case DEEPSLATE->Blocks.DEEPSLATE.defaultBlockState();
            case COBBLESTONE->Blocks.COBBLESTONE.defaultBlockState();
            case BASALT->Blocks.BASALT.defaultBlockState().setValue(RotatedPillarBlock.AXIS,axis(rock));
        };
    }
    static Direction.Axis axis(GeologicalMaterial rock){var n=rock.structure();
        double x=Math.abs(n.normalX()),y=Math.abs(n.normalY()),z=Math.abs(n.normalZ());
        return y>=x&&y>=z?Direction.Axis.Y:x>=z?Direction.Axis.X:Direction.Axis.Z;
    }
}
