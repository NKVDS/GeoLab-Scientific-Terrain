package com.geolab.mixin;

import com.geolab.worldgen.ScientificGenerationTelemetry;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkMap.class)
abstract class ScientificChunkSendTimingMixin {
    @Shadow @Final private ServerLevel level;
    @Inject(method = "onChunkReadyToSend", at = @At("RETURN"))
    private void geolab$sendReady(ChunkHolder holder, LevelChunk chunk, CallbackInfo callback) {
        ScientificGenerationTelemetry.ready(level, chunk);
    }
}
