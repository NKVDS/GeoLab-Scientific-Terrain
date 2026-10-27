package com.geolab.mixin;

import com.geolab.worldgen.v5.V5S1ChunkGenerator;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.progress.LevelLoadListener;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.ServerLevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pinned 26.2 setInitialSpawn: a finite domain cannot use vanilla's unbounded biome search. */
@Mixin(MinecraftServer.class)
abstract class V5S1SpawnMixin {
    @Inject(method = "setInitialSpawn", at = @At("HEAD"), cancellable = true)
    private static void geolab$finiteSpawn(ServerLevel level, ServerLevelData data, boolean bonus, boolean debug,
            LevelLoadListener listener, CallbackInfo callback) {
        if (!(level.getChunkSource().getGenerator() instanceof V5S1ChunkGenerator v5)) return;
        var feet = v5.spawnPosition();
        level.getChunkAt(feet);
        if (!level.getBlockState(feet.below()).isSolid() || !level.getBlockState(feet).isAir()
                || !level.getBlockState(feet.above()).isAir())
            throw new IllegalStateException("V5 finite scene has no safe supported spawn");
        data.setSpawn(LevelData.RespawnData.of(level.dimension(), feet, 0.0F, 0.0F));
        callback.cancel();
    }
}
