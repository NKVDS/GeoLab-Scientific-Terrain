package com.geolab.mixin;

import com.geolab.worldgen.height.lighting.ScientificLightPages;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The native copy still owns the sky metadata; install pages before volatile publication. */
@Mixin(targets = {
        "net.minecraft.world.level.lighting.SkyLightSectionStorage$SkyDataLayerStorageMap",
        "net.minecraft.world.level.lighting.BlockLightSectionStorage$BlockDataLayerStorageMap"
})
abstract class ScientificLightSnapshotMixin {
    @Inject(method = "copy", at = @At("RETURN"))
    private void geolab$copyLightIndex(CallbackInfoReturnable<?> result) {
        var source = ((ScientificLightPages.Access) this).geolab$lightPages();
        if (source == null) return;
        var copy = (ScientificLightPages.Access) result.getReturnValue();
        // Both the covariant method and its synthetic bridge may be transformed.
        if (copy.geolab$lightPages() == null) copy.geolab$attachLightPages(source.copy());
    }
}
