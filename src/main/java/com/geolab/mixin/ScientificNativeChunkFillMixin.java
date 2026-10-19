package com.geolab.mixin;

import com.geolab.worldgen.ScientificNativeChunkFill;
import com.geolab.worldgen.ScientificAsyncNoisePreparation;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.concurrent.CompletableFuture;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Mixin;

/** Prepare outside engine section acquisition, then scope exact NOISE reads. */
@Mixin(NoiseBasedChunkGenerator.class)
abstract class ScientificNativeChunkFillMixin {
    @WrapMethod(method = "fillFromNoise")
    private CompletableFuture<ChunkAccess> geolab$prepareNoise(Blender blender, RandomState randomState,
            StructureManager structures, ChunkAccess chunk, Operation<CompletableFuture<ChunkAccess>> original) {
        var generator = (NoiseBasedChunkGenerator) (Object) this;
        if (generator.generatorSettings().value().isAquifersEnabled() || !blender.isEmpty())
            return original.call(blender, randomState, structures, chunk);
        return ScientificAsyncNoisePreparation.fill(randomState, chunk,
                () -> original.call(blender, randomState, structures, chunk));
    }

    @WrapMethod(method = "doFill")
    private ChunkAccess geolab$leasedNativeFill(Blender blender, StructureManager structures,
            RandomState randomState, ChunkAccess chunk, int cellMinY, int cellCountY,
            Operation<ChunkAccess> original) {
        return ScientificAsyncNoisePreparation.doFill(chunk, () -> {
            if (ScientificNativeChunkFill.fillIfApplicable((NoiseBasedChunkGenerator) (Object) this,
                    blender, structures, randomState, chunk, cellMinY, cellCountY)) return chunk;
            return original.call(blender, structures, randomState, chunk, cellMinY, cellCountY);
        });
    }
}
