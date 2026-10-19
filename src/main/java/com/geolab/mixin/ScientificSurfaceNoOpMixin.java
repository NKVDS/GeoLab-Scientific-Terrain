package com.geolab.mixin;

import com.geolab.worldgen.ScientificSurfaceNoOp;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NoiseBasedChunkGenerator.class)
abstract class ScientificSurfaceNoOpMixin {
    @Inject(method = "buildSurface(Lnet/minecraft/server/level/WorldGenRegion;Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/chunk/ChunkAccess;)V",
            at = @At("HEAD"), cancellable = true)
    private void geolab$skipConstantStone(WorldGenRegion region, StructureManager structures,
            RandomState random, ChunkAccess chunk, CallbackInfo callback) {
        if (ScientificSurfaceNoOp.applicable((NoiseBasedChunkGenerator) (Object) this, region, random, chunk)) callback.cancel();
    }
}
