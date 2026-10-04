package com.geolab.mixin;

import com.geolab.worldgen.ScientificNativeChunkFill;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Pinned doFill HEAD: cancels only a completed explicitly opted-in experimental fill. */
@Mixin(NoiseBasedChunkGenerator.class)
abstract class ScientificNativeChunkFillMixin {
    @Inject(method = "doFill", at = @At("HEAD"), cancellable = true)
    private void geolab$leasedNativeFill(Blender blender, StructureManager structures,
            RandomState randomState, ChunkAccess chunk, int cellMinY, int cellCountY,
            CallbackInfoReturnable<ChunkAccess> callback) {
        if (ScientificNativeChunkFill.fillIfApplicable((NoiseBasedChunkGenerator) (Object) this,
                blender, structures, randomState, chunk, cellMinY, cellCountY))
            callback.setReturnValue(chunk);
    }
}
