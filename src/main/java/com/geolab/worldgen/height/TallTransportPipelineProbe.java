package com.geolab.worldgen.height;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.PacketEncoder;
import net.minecraft.network.PacketDecoder;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.ProtocolInfoBuilder;
import net.minecraft.network.protocol.game.ServerGamePacketListener;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;

/**
 * Optional packaged-runtime probe for the actual PacketEncoder/PacketDecoder
 * handlers. It requires the transport mixins to be registered and transformed;
 * otherwise the scientific frame-width assertion intentionally fails.
 */
public final class TallTransportPipelineProbe {
    private TallTransportPipelineProbe() {}

    public record Result(int assertions, int ordinaryBytes, int scientificBytes) {}

    public static Result run() {
        if (!Boolean.getBoolean("geolab.tallRegistryProbe"))
            throw new IllegalStateException("Transport pipeline probe requires the isolated registry QA process");
        int[] assertions = {0};
        ProtocolInfo<ServerGamePacketListener> protocol = ProtocolInfoBuilder
                .<ServerGamePacketListener, FriendlyByteBuf>serverboundProtocol
                (ConnectionProtocol.PLAY, builder -> builder.addPacket(
                        net.minecraft.network.protocol.game.GamePacketTypes.SERVERBOUND_PLAYER_ACTION,
                        ServerboundPlayerActionPacket.STREAM_CODEC))
                .bind(b -> new FriendlyByteBuf(b));
        ServerboundPlayerActionPacket packet = new ServerboundPlayerActionPacket(
                ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK,
                new BlockPos(29_999_984, 2_048, -29_999_984), Direction.UP, 7);
        Connection ordinary = new Connection(PacketFlow.SERVERBOUND);
        Connection scientific = new Connection(PacketFlow.SERVERBOUND);
        TallWorldHandshake claim = TallWorldHandshake.forSpec(TallWorldSpec.scientificBareRock());
        TallWorldTransportConnectionState.negotiate(scientific, claim, claim);
        int ordinaryBytes = encode(protocol, ordinary, packet);
        int scientificBytes = encode(protocol, scientific, packet);
        require(++assertions[0], scientificBytes == ordinaryBytes + 4,
                "transformed PacketEncoder did not add four scientific position bytes");
        Connection scientificDecode = new Connection(PacketFlow.SERVERBOUND);
        TallWorldTransportConnectionState.negotiate(scientificDecode, claim, claim);
        decode(protocol, scientificDecode, packet, assertions);
        verifyBlockedPlay(protocol, packet, claim, ordinaryBytes, assertions);
        Connection lifecycle = new Connection(PacketFlow.SERVERBOUND);
        EmbeddedChannel live = new EmbeddedChannel(lifecycle);
        require(++assertions[0], TallWorldTransportConnectionState.connection(live) == lifecycle,
                "Connection.channelActive did not bind actual channel");
        TallWorldTransportConnectionState.negotiate(lifecycle, claim, claim);
        TallTransportConfigurationTask.registerLocalClaim(lifecycle, claim);
        live.finishAndReleaseAll();
        require(++assertions[0], TallWorldTransportConnectionState.connection(live) == null
                && TallWorldTransportConnectionState.phase(lifecycle) == null,
                "Connection.channelInactive did not release binding and negotiated state");
        try {
            TallTransportConfigurationTask.taskFor(lifecycle);
            throw new IllegalStateException("Closed channel retained a strong configuration claim");
        } catch (IllegalStateException expected) {
            require(++assertions[0], expected.getMessage().startsWith("No scientific transport claim"),
                    "unexpected claim cleanup failure");
        }
        TallWorldTransportConnectionState.forget(ordinary);
        TallWorldTransportConnectionState.forget(scientific);
        TallWorldTransportConnectionState.forget(scientificDecode);
        return new Result(assertions[0], ordinaryBytes, scientificBytes);
    }

    private static int encode(ProtocolInfo<ServerGamePacketListener> protocol, Connection connection,
                              ServerboundPlayerActionPacket packet) {
        EmbeddedChannel channel = new EmbeddedChannel(new PacketEncoder<ServerGamePacketListener>(protocol));
        TallWorldTransportConnectionState.bind(channel, connection);
        try {
            channel.writeOutbound(packet);
            ByteBuf frame = channel.readOutbound();
            if (frame == null) throw new IllegalStateException("PacketEncoder produced no frame");
            int bytes = frame.readableBytes();
            frame.release();
            return bytes;
        } finally {
            TallWorldTransportConnectionState.unbind(channel, connection);
            channel.finishAndReleaseAll();
        }
    }

    private static void decode(ProtocolInfo<ServerGamePacketListener> protocol, Connection connection,
                               ServerboundPlayerActionPacket expected, int[] assertions) {
        EmbeddedChannel channel = new EmbeddedChannel(new PacketDecoder<ServerGamePacketListener>(protocol));
        TallWorldTransportConnectionState.bind(channel, connection);
        ByteBuf frame = Unpooled.buffer();
        try {
            Connection sender = new Connection(PacketFlow.SERVERBOUND);
            TallWorldHandshake claim = TallWorldHandshake.forSpec(TallWorldSpec.scientificBareRock());
            TallWorldTransportConnectionState.negotiate(sender, claim, claim);
            EmbeddedChannel encoder = new EmbeddedChannel(new PacketEncoder<ServerGamePacketListener>(protocol));
            TallWorldTransportConnectionState.bind(encoder, sender);
            try {
                encoder.writeOutbound(expected);
                ByteBuf encoded = encoder.readOutbound();
                if (encoded == null) throw new IllegalStateException("Actual encoder produced no bytes");
                try { frame.writeBytes(encoded); } finally { encoded.release(); }
            } finally {
                TallWorldTransportConnectionState.unbind(encoder, sender);
                encoder.finishAndReleaseAll();
            }
            channel.writeInbound(frame.retain());
            Object decoded = channel.readInbound();
            require(++assertions[0], decoded instanceof ServerboundPlayerActionPacket,
                    "PacketDecoder did not produce the expected packet type");
            require(++assertions[0], ((ServerboundPlayerActionPacket) decoded).getPos().equals(expected.getPos()),
                    "PacketDecoder lost scientific BlockPos");
        } finally {
            frame.release();
            TallWorldTransportConnectionState.unbind(channel, connection);
            channel.finishAndReleaseAll();
        }
    }

    private static void verifyBlockedPlay(ProtocolInfo<ServerGamePacketListener> protocol,
                                          ServerboundPlayerActionPacket packet, TallWorldHandshake claim, int ordinaryBytes,
                                          int[] assertions) {
        TallWorldHandshake[] peers = {
                null,
                new TallWorldHandshake(claim.protocolVersion() + 1, claim.recipeFingerprint()),
                new TallWorldHandshake(claim.protocolVersion(), "0".repeat(64))};
        for (TallWorldHandshake peer : peers) {
            String phase = peer == null ? "OFFERED" : "REJECTED";
            Connection sender = blockedConnection(claim, peer);
            EmbeddedChannel encoder = new EmbeddedChannel(new PacketEncoder<ServerGamePacketListener>(protocol));
            TallWorldTransportConnectionState.bind(encoder, sender);
            try {
                expectHandshakeFailure(() -> encoder.writeOutbound(packet), assertions,
                        phase + " PLAY packet was encoded");
                require(++assertions[0], encoder.readOutbound() == null,
                        phase + " PLAY packet produced bytes");
            } finally {
                TallWorldTransportConnectionState.unbind(encoder, sender);
                encoder.finishAndReleaseAll();
            }

            Connection receiver = blockedConnection(claim, peer);
            EmbeddedChannel decoder = new EmbeddedChannel(new PacketDecoder<ServerGamePacketListener>(protocol));
            TallWorldTransportConnectionState.bind(decoder, receiver);
            ByteBuf frame = Unpooled.buffer().writeByte(0);
            try {
                expectHandshakeFailure(() -> decoder.writeInbound(frame.retain()), assertions,
                        phase + " PLAY packet was decoded");
                require(++assertions[0], frame.readerIndex() == 0 && decoder.readInbound() == null,
                        phase + " PLAY frame was consumed");
            } finally {
                // ByteToMessageDecoder retains rejected input for a final decode on close.
                decoder.pipeline().remove(PacketDecoder.class);
                frame.release();
                TallWorldTransportConnectionState.unbind(decoder, receiver);
                decoder.finishAndReleaseAll();
            }
        }
        require(++assertions[0], !TallWorldTransportScope.scientific()
                        && encode(protocol, new Connection(PacketFlow.SERVERBOUND), packet) == ordinaryBytes,
                "Rejected scientific peer changed an unrelated ordinary connection");
    }

    private static Connection blockedConnection(TallWorldHandshake local, TallWorldHandshake peer) {
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        TallWorldTransportConnectionState.begin(connection, local);
        if (peer != null) {
            try {
                TallWorldTransportConnectionState.complete(connection, peer);
                throw new IllegalStateException("Incompatible scientific transport claim was accepted");
            } catch (IllegalStateException expected) {
                if (TallWorldTransportConnectionState.phase(connection)
                        != TallWorldTransportConnectionState.Phase.REJECTED) throw expected;
            }
        }
        return connection;
    }

    private static void expectHandshakeFailure(Runnable packet, int[] assertions, String message) {
        try {
            packet.run();
            throw new IllegalStateException(message);
        } catch (RuntimeException failure) {
            for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
                if (cause instanceof IllegalStateException
                        && cause.getMessage() != null
                        && cause.getMessage().contains("agreed scientific capability handshake")) {
                    assertions[0]++;
                    return;
                }
            }
            throw failure;
        }
    }

    private static void require(int assertion, boolean condition, String message) {
        if (!condition) throw new IllegalStateException("assertion=" + assertion + ": " + message);
    }
}
