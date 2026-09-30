package com.geolab.mixin;

import com.geolab.worldgen.height.TallWorldTransportConnectionState;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketEncoder;
import net.minecraft.network.PacketListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.protocol.Packet;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Wraps the actual PacketEncoder codec body in the negotiated connection scope. */
@Mixin(PacketEncoder.class)
abstract class TallPacketEncoderTransportMixin<T extends PacketListener> {
    @Shadow private ProtocolInfo<T> protocolInfo;

    @WrapMethod(method = "encode")
    private void geolab$encode(ChannelHandlerContext context, Packet<T> packet, ByteBuf output,
                                Operation<Void> original) throws Exception {
        Connection connection = TallWorldTransportConnectionState.connection(context.channel());
        if (connection == null) {
            try (var ignored = com.geolab.worldgen.height.TallWorldTransportScope.enterOrdinary()) {
                original.call(context, packet, output);
            }
            return;
        }
        TallWorldTransportConnectionState.withPacketEncodeChecked(connection,
                protocolInfo.id(),
                () -> original.call(context, packet, output));
    }
}
