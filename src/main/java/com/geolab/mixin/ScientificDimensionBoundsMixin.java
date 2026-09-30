package com.geolab.mixin;

import com.geolab.worldgen.height.ScientificTallCodecBounds;
import com.geolab.worldgen.height.TallWorldSpec;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.serialization.Codec;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Decoder accepts a single tall tuple; the engine remains behind H1b admission. */
@Mixin(DimensionType.class)
abstract class ScientificDimensionBoundsMixin {
    @Shadow @Final private int minY;
    @Shadow @Final private int height;
    @Shadow @Final private int logicalHeight;

    @WrapOperation(method = "lambda$createDirectCodec$0", at = @At(value = "INVOKE",
            target = "Lcom/mojang/serialization/Codec;intRange(II)Lcom/mojang/serialization/Codec;"))
    private static Codec<Integer> geolab$dimensionField(int min, int max, Operation<Codec<Integer>> original) {
        return ScientificTallCodecBounds.dimensionField(min, max);
    }

    // Constructor's first MAX_Y read is its upper-bound comparison. The
    // tail check immediately restores the native limit for all other tuples.
    @WrapOperation(method = "<init>", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/level/dimension/DimensionType;MAX_Y:I", ordinal = 0))
    private int geolab$tallTop(Operation<Integer> original) {
        return TallWorldSpec.MAX_BLOCK_Y;
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void geolab$rejectOtherExpandedTuples(CallbackInfo callback) {
        boolean tall = ScientificTallCodecBounds.tallTuple(this.minY, this.height)
                && this.logicalHeight == TallWorldSpec.HEIGHT;
        if (!tall && (long) this.minY + this.height > (long) DimensionType.MAX_Y + 1)
            throw new IllegalStateException("Only the scientific 8192 tuple may exceed vanilla dimension bounds");
        if (this.minY == TallWorldSpec.MIN_Y && !tall)
            throw new IllegalStateException("Scientific dimension minimum requires exact 8192 tuple");
    }
}
