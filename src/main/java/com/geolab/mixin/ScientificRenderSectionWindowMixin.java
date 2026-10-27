package com.geolab.mixin;

import com.geolab.client.ScientificRenderSectionStorage;
import com.geolab.worldgen.height.TallWorldSpec;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.RotatingSectionStorage;
import net.minecraft.client.SectionUpdateTracker;
import net.minecraft.client.renderer.ViewArea;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({ViewArea.class, SectionUpdateTracker.class})
abstract class ScientificRenderSectionWindowMixin {
    @WrapOperation(method = "<init>", at = @At(value = "NEW",
            target = "(IIILnet/minecraft/client/RotatingSectionStorage$ValueCreator;)Lnet/minecraft/client/RotatingSectionStorage;"),
            require = 1, expect = 1, allow = 1)
    private <T extends RotatingSectionStorage.Value> RotatingSectionStorage<T> geolab$boundedScientificSections(
            int radius, int minY, int maxY, RotatingSectionStorage.ValueCreator<T> creator,
            Operation<RotatingSectionStorage<T>> original) {
        if (minY == (TallWorldSpec.MIN_Y >> 4) && maxY == (TallWorldSpec.MAX_BLOCK_Y >> 4)) {
            return new ScientificRenderSectionStorage<>(radius, minY, maxY, creator);
        }
        return original.call(radius, minY, maxY, creator);
    }
}
