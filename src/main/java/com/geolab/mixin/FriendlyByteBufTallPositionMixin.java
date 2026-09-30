package com.geolab.mixin;

import com.geolab.worldgen.height.TallWorldTransportScope;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import org.spongepowered.asm.mixin.Mixin;

/** Switches only an explicitly scoped scientific connection to lossless keys. */
@Mixin(FriendlyByteBuf.class)
abstract class FriendlyByteBufTallPositionMixin {
    @WrapMethod(method = "readBlockPos(Lio/netty/buffer/ByteBuf;)Lnet/minecraft/core/BlockPos;")
    private static BlockPos geolab$readTallPosition(ByteBuf input, Operation<BlockPos> original) {
        return TallWorldTransportScope.scientific()
                ? TallWorldTransportScope.readBlockPos(input) : original.call(input);
    }
    @WrapMethod(method = "writeBlockPos(Lio/netty/buffer/ByteBuf;Lnet/minecraft/core/BlockPos;)V")
    private static void geolab$writeTallPosition(ByteBuf output, BlockPos position, Operation<Void> original) {
        if (TallWorldTransportScope.scientific()) TallWorldTransportScope.writeBlockPos(output, position);
        else original.call(output, position);
    }
}
