package com.geolab.mixin;

import com.geolab.worldgen.height.TallWorldTransportConnectionState;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import java.util.List;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketDecoder;
import net.minecraft.network.PacketListener;
import net.minecraft.network.ProtocolInfo;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Wraps the actual PacketDecoder codec body in the negotiated connection scope. */
@Mixin(PacketDecoder.class)
abstract class TallPacketDecoderTransportMixin<T extends PacketListener> {
    @Shadow private ProtocolInfo<T> protocolInfo;

    @WrapMethod(method = "decode")
    private void geolab$decode(ChannelHandlerContext context, ByteBuf input, List<Object> output,
                                Operation<Void> original) throws Exception {
        Connection connection = TallWorldTransportConnectionState.connection(context.channel());
        if (connection == null) {
            try (var ignored = com.geolab.worldgen.height.TallWorldTransportScope.enterOrdinary()) {
                original.call(context, input, output);
            }
            return;
        }
        TallWorldTransportConnectionState.withPacketDecodeChecked(connection,
                protocolInfo.id(),
                () -> original.call(context, input, output));
    }
}
