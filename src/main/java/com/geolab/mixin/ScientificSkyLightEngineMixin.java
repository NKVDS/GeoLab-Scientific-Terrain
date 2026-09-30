package com.geolab.mixin;

import com.geolab.worldgen.height.lighting.ScientificSkyLightPipeline;
import com.geolab.worldgen.height.lighting.ScientificSkyLightRuntime;
import com.geolab.worldgen.height.lighting.ScientificSkyLightStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.level.lighting.SkyLightEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Scientific SkyLightEngine path; all block-node values stay as full XYZ nodes. */
@Mixin(LightEngine.class)
public abstract class ScientificSkyLightEngineMixin implements ScientificSkyLightRuntime {
    @Shadow @Final protected LightChunkGetter chunkSource;
    @Shadow @Final protected net.minecraft.world.level.lighting.LayerLightSectionStorage<?> storage;
    @Unique private ScientificSkyLightPipeline geolab$scientificSky;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void geolab$init(LightChunkGetter source,
            net.minecraft.world.level.lighting.LayerLightSectionStorage<?> sectionStorage, CallbackInfo ci) {
        if ((Object) this instanceof SkyLightEngine
                && com.geolab.worldgen.height.lighting.ScientificBlockLightPipeline.scientific(source)) {
            geolab$scientificSky = ScientificSkyLightPipeline.forSource(source,
                    (ScientificSkyLightStorage) sectionStorage);
        }
    }

    @Inject(method = "checkBlock", at = @At("HEAD"), cancellable = true)
    private void geolab$check(BlockPos pos, CallbackInfo ci) {
        if (geolab$scientificSky != null) { geolab$scientificSky.check(pos); ci.cancel(); }
    }

    @Inject(method = "runLightUpdates", at = @At("HEAD"), cancellable = true)
    private void geolab$run(CallbackInfoReturnable<Integer> cir) {
        if (geolab$scientificSky != null)
            cir.setReturnValue(geolab$scientificSky.run((LightEngine<?, ?>) (Object) this));
    }

    @Inject(method = "hasLightWork", at = @At("HEAD"), cancellable = true)
    private void geolab$hasWork(CallbackInfoReturnable<Boolean> cir) {
        if (geolab$scientificSky != null) cir.setReturnValue(geolab$scientificSky.hasWork());
    }

    @Inject(method = "getLightValue", at = @At("HEAD"), cancellable = true)
    private void geolab$get(BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        if (geolab$scientificSky != null) cir.setReturnValue(geolab$scientificSky.visible(pos));
    }

    @Override public boolean geolab$propagateScientificSkySources(ChunkPos pos) {
        if (geolab$scientificSky == null) return false;
        geolab$scientificSky.enable(pos, true);
        geolab$scientificSky.sources(pos);
        return true;
    }

    @Override public boolean geolab$setScientificSkyEnabled(ChunkPos pos, boolean enable) {
        if (geolab$scientificSky == null) return false;
        geolab$scientificSky.enable(pos, enable);
        return true;
    }
}
