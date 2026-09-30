package com.geolab.mixin;

import com.geolab.worldgen.height.ScientificTallCodecBounds;
import com.geolab.worldgen.height.TallWorldSpec;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.NoiseSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Noise-settings decoder follows exactly the same scientific bound tuple. */
@Mixin(NoiseSettings.class)
abstract class ScientificNoiseBoundsMixin {
    @WrapOperation(method = "lambda$static$0", at = @At(value = "INVOKE",
            target = "Lcom/mojang/serialization/Codec;intRange(II)Lcom/mojang/serialization/Codec;"))
    private static Codec<Integer> geolab$noiseField(int min, int max, Operation<Codec<Integer>> original) {
        return ScientificTallCodecBounds.noiseField(min, max);
    }

    @Inject(method = "guardY", at = @At("HEAD"), cancellable = true)
    private static void geolab$rejectOtherExpandedNoise(NoiseSettings settings,
            CallbackInfoReturnable<DataResult<NoiseSettings>> callback) {
        boolean tall = ScientificTallCodecBounds.tallTuple(settings.minY(), settings.height());
        if (!tall && (settings.minY() == TallWorldSpec.MIN_Y
                || settings.height() == TallWorldSpec.HEIGHT
                || (long) settings.minY() + settings.height() > (long) DimensionType.MAX_Y + 1))
            callback.setReturnValue(DataResult.error(() -> "Only exact scientific 8192 noise bounds may exceed vanilla"));
    }

    @WrapOperation(method = "guardY", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/level/dimension/DimensionType;MAX_Y:I", ordinal = 0))
    private static int geolab$tallNoiseTop(Operation<Integer> original) {
        return TallWorldSpec.MAX_BLOCK_Y;
    }
}
