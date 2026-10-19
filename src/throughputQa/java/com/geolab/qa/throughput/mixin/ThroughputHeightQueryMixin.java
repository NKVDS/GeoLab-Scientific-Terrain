package com.geolab.qa.throughput.mixin;

import com.geolab.qa.throughput.ChunkThroughputQa;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(NoiseBasedChunkGenerator.class)
abstract class ThroughputHeightQueryMixin {
    @WrapMethod(method = "getBaseHeight")
    private int geolabqa$height(int x, int z, Heightmap.Types type, LevelHeightAccessor accessor,
            RandomState state, Operation<Integer> original) {
        long start = System.nanoTime();
        try { return original.call(x, z, type, accessor, state); }
        finally { ChunkThroughputQa.queryEvidence("base_height", System.nanoTime() - start); }
    }

    @WrapMethod(method = "getBaseColumn")
    private NoiseColumn geolabqa$column(int x, int z, LevelHeightAccessor accessor,
            RandomState state, Operation<NoiseColumn> original) {
        long start = System.nanoTime();
        try { return original.call(x, z, accessor, state); }
        finally { ChunkThroughputQa.queryEvidence("base_column", System.nanoTime() - start); }
    }
}
