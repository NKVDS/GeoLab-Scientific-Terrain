package com.geolab.mixin;

import com.geolab.worldgen.height.TallWorldTransportConnectionState;
import com.geolab.worldgen.height.TallWorldTransportScope;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import java.util.List;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.HandlerNames;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.PacketEncoder;
import net.minecraft.network.protocol.Packet;
import net.neoforged.neoforge.network.filters.GenericPacketSplitter;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.payload.SplitPacketPayload;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Pinned NeoForge 26.2.0.76 GenericPacketSplitter calls protocol codecs directly,
 * bypassing PacketEncoder/Decoder. Carry the same negotiated scope across both
 * native calls; ordinary/configuration traffic keeps its original wire format.
 */
@Mixin(value = GenericPacketSplitter.class, remap = false)
abstract class ScientificPacketSplitterScopeMixin {
    @Shadow @Final private List<byte[]> receivedBuffers;
    private static final int GEOLAB_MAX_REASSEMBLED = 8 * 1024 * 1024;
    @Unique private long geolab$accumulatedBytes;
    @Unique private int geolab$fragmentCount;

    @WrapOperation(method = "encode", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/FriendlyByteBuf;array()[B"), require = 1, expect = 1, allow = 1)
    private byte[] geolab$exactScientificBytes(FriendlyByteBuf buffer, Operation<byte[]> original) {
        byte[] bytes = original.call(buffer);
        // Native splitter sizes its last fragment from backing capacity, not the
        // encoded length. Never transmit allocator padding in the v2 protocol.
        return TallWorldTransportScope.scientific() ? java.util.Arrays.copyOf(bytes, buffer.writerIndex()) : bytes;
    }

    @WrapOperation(method = "receivedPacket", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/codec/StreamCodec;decode(Ljava/lang/Object;)Ljava/lang/Object;"),
            require = 1, expect = 1, allow = 1)
    private Object geolab$consumeScientificFrame(StreamCodec<?, ?> codec, Object input, Operation<Object> original) {
        Object packet = original.call(codec, input);
        if (TallWorldTransportScope.scientific() && input instanceof ByteBuf bytes && bytes.isReadable())
            throw new IllegalStateException("Scientific split packet has trailing bytes");
        if (TallWorldTransportScope.scientific() && packet instanceof Packet<?> decoded && decoded.isTerminal())
            throw new IllegalStateException("Scientific split packet cannot change connection protocol");
        return packet;
    }

    @WrapMethod(method = "encode")
    private void geolab$encode(ChannelHandlerContext context, Packet<?> packet, List<Object> output,
                               Operation<Void> original) throws Exception {
        Connection connection = TallWorldTransportConnectionState.connection(context.channel());
        if (connection == null || !(context.pipeline().get(HandlerNames.ENCODER) instanceof PacketEncoder<?> encoder)) {
            try (var ignored = TallWorldTransportScope.enterOrdinary()) { original.call(context, packet, output); }
            return;
        }
        TallWorldTransportConnectionState.withPacketEncodeChecked(connection, encoder.getProtocolInfo().id(),
                () -> original.call(context, packet, output));
    }

    @WrapMethod(method = "receivedPacket")
    private void geolab$receive(SplitPacketPayload payload, IPayloadContext context, Operation<Void> original)
            throws Exception {
        Connection connection = context.connection();
        try {
          TallWorldTransportConnectionState.withPacketDecodeChecked(connection, context.protocol(), () -> {
            // Bound only this opt-in PLAY representation. Do not modify other mods'
            // ordinary/configuration reassembly policy or the outer compression cap.
            if (context.protocol() == ConnectionProtocol.PLAY && TallWorldTransportScope.scientific()) {
                try {
                    byte[] bytes = payload.payload();
                    if (bytes.length < 2 || (bytes[0] != 0 && bytes[0] != 1 && bytes[0] != 2))
                        throw new IllegalStateException("Invalid scientific split packet fragment");
                    if (bytes[0] != 1 && receivedBuffers.isEmpty())
                        throw new IllegalStateException("Scientific split packet missing first fragment");
                    if (bytes[0] == 1 && !receivedBuffers.isEmpty())
                        throw new IllegalStateException("Scientific split packet interrupted before completion");
                    if (receivedBuffers.isEmpty()) {
                        geolab$fragmentCount = 0;
                        geolab$accumulatedBytes = 0;
                    }
                    if (++geolab$fragmentCount > 1024)
                        throw new IllegalStateException("Scientific split packet has too many fragments");
                    geolab$accumulatedBytes += bytes.length - 1L;
                    if (geolab$accumulatedBytes > GEOLAB_MAX_REASSEMBLED)
                        throw new IllegalStateException("Scientific split packet exceeds 8 MiB reassembly bound");
                    original.call(payload, context);
                    if (receivedBuffers.isEmpty()) {
                        geolab$fragmentCount = 0;
                        geolab$accumulatedBytes = 0;
                    }
                } catch (Exception | Error failure) {
                    receivedBuffers.clear();
                    throw failure;
                }
            } else {
                original.call(payload, context);
            }
          });
        } catch (Exception | Error failure) {
            if (TallWorldTransportConnectionState.phase(connection) != null) {
                receivedBuffers.clear();
                geolab$fragmentCount = 0;
                geolab$accumulatedBytes = 0;
                // The framework's asynchronous main-thread guard logs exceptions;
                // it does not reliably route them to Connection.exceptionCaught.
                context.disconnect(net.minecraft.network.chat.Component.literal("Invalid scientific split packet"));
            }
            throw failure;
        }
    }
}
