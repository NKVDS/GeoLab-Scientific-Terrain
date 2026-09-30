package com.geolab.mixin;

import com.geolab.worldgen.height.lighting.ScientificSkyLightRuntime;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.lighting.SkyLightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyLightEngine.class)
public abstract class ScientificSkyLightSourceMixin {
    @Inject(method = "propagateLightSources", at = @At("HEAD"), cancellable = true)
    private void geolab$sources(ChunkPos pos, CallbackInfo ci) {
        if (((ScientificSkyLightRuntime) this).geolab$propagateScientificSkySources(pos)) ci.cancel();
    }

    @Inject(method = "setLightEnabled", at = @At("HEAD"), cancellable = true)
    private void geolab$enabled(ChunkPos pos, boolean enable, CallbackInfo ci) {
        if (((ScientificSkyLightRuntime) this).geolab$setScientificSkyEnabled(pos, enable)) ci.cancel();
    }
}
