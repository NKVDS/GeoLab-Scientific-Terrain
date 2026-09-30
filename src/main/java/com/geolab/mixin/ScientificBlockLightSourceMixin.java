package com.geolab.mixin;

import com.geolab.worldgen.height.lighting.ScientificBlockLightRuntime;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.lighting.BlockLightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** BlockLightEngine owns the source scan; cancel its lightPos.asLong() enqueue. */
@Mixin(BlockLightEngine.class)
public abstract class ScientificBlockLightSourceMixin {
    @Inject(method = "propagateLightSources", at = @At("HEAD"), cancellable = true)
    private void geolab$sources(ChunkPos pos, CallbackInfo ci) {
        if (((ScientificBlockLightRuntime) this).geolab$propagateScientificSources(pos)) ci.cancel();
    }
}
