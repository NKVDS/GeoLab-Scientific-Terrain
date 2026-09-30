package com.geolab.mixin;

import com.geolab.worldgen.height.lighting.ScientificBlockLightPipeline;
import com.geolab.worldgen.height.lighting.ScientificBlockLightRuntime;
import com.geolab.worldgen.height.lighting.ScientificBlockLightStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.BlockLightEngine;
import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Replaces all long-packed block-node consumers only on scientific block-light engines. */
@Mixin(LightEngine.class)
public abstract class ScientificBlockLightEngineMixin implements ScientificBlockLightRuntime {
    @Shadow @Final protected LightChunkGetter chunkSource;
    @Shadow @Final protected LayerLightSectionStorage<?> storage;
    @Unique private ScientificBlockLightPipeline geolab$scientificPipeline;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void geolab$init(LightChunkGetter source, LayerLightSectionStorage<?> sectionStorage, CallbackInfo ci) {
        if ((Object) this instanceof BlockLightEngine && ScientificBlockLightPipeline.scientific(source))
            geolab$scientificPipeline = ScientificBlockLightPipeline.forChunkSource(
                    source, (ScientificBlockLightStorage) sectionStorage);
    }

    @Inject(method = "checkBlock", at = @At("HEAD"), cancellable = true)
    private void geolab$check(BlockPos pos, CallbackInfo ci) {
        if (geolab$scientificPipeline != null) {
            geolab$scientificPipeline.check(pos);
            ci.cancel();
        }
    }

    @Inject(method = "runLightUpdates", at = @At("HEAD"), cancellable = true)
    private void geolab$run(CallbackInfoReturnable<Integer> cir) {
        if (geolab$scientificPipeline != null)
            cir.setReturnValue(geolab$scientificPipeline.run((LightEngine<?, ?>) (Object) this));
    }

    @Inject(method = "hasLightWork", at = @At("HEAD"), cancellable = true)
    private void geolab$hasWork(CallbackInfoReturnable<Boolean> cir) {
        if (geolab$scientificPipeline != null)
            cir.setReturnValue(geolab$scientificPipeline.hasWork());
    }

    @Inject(method = "getLightValue", at = @At("HEAD"), cancellable = true)
    private void geolab$get(BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        if (geolab$scientificPipeline != null)
            cir.setReturnValue(geolab$scientificPipeline.visible(pos));
    }

    @Override public boolean geolab$propagateScientificSources(ChunkPos pos) {
        if (geolab$scientificPipeline == null) return false;
        ((LightEngine<?, ?>) (Object) this).setLightEnabled(pos, true);
        geolab$scientificPipeline.sources(chunkSource.getChunkForLighting(pos.x(), pos.z()));
        return true;
    }
}
