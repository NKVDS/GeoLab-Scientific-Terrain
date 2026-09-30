package com.geolab.mixin;

import com.geolab.worldgen.height.TallChunkPacketLimits;
import com.geolab.worldgen.height.TallWorldTransportScope;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Only the receive constructor's section-array bound changes, within scientific scope. */
@Mixin(ClientboundLevelChunkPacketData.class)
abstract class TallChunkPacketLimitsMixin {
    // The pinned receive constructor has exactly one such bound; the sending
    // constructor and all framing/compression/split-packet limits are untouched.
    // Source: https://github.com/SpongePowered/Mixin/blob/master/src/main/java/org/spongepowered/asm/mixin/injection/ModifyConstant.java
    @ModifyConstant(method = "<init>(Lnet/minecraft/network/RegistryFriendlyByteBuf;II)V",
            constant = @Constant(intValue = 2_097_152), require = 1, expect = 1, allow = 1)
    private static int geolab$boundedScientificSectionArray(int original) {
        return TallWorldTransportScope.scientific()
                ? TallChunkPacketLimits.currentSectionBufferLimit() : original;
    }

    @WrapOperation(method = "<init>(Lnet/minecraft/network/RegistryFriendlyByteBuf;II)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/network/RegistryFriendlyByteBuf;readVarInt()I"),
            require = 1, expect = 1, allow = 1)
    private static int geolab$validateScientificSectionLength(RegistryFriendlyByteBuf input,
                                                             Operation<Integer> original) {
        int length = original.call(input);
        // Preserve ordinary/configuration receive semantics, including native
        // rejection of a malformed negative length. Scientific allocation is
        // explicitly checked before new byte[length], not silently truncated.
        return TallWorldTransportScope.scientific()
                ? TallChunkPacketLimits.validateSectionBufferLength(length) : length;
    }
}
