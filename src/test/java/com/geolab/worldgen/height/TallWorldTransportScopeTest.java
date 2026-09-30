package com.geolab.worldgen.height;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.ConnectionProtocol;

public final class TallWorldTransportScopeTest {
    public static void main(String[] args) throws Exception {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try (TallWorldTransportScope.Scope ignored = TallWorldTransportScope.enterScientific()) {
            TallWorldTransportScope.writeBlockPos(buffer, new BlockPos(17, 4096, -23));
            check(buffer.readableBytes() == 12, "scientific key width");
            check(TallWorldTransportScope.readBlockPos(buffer).equals(new BlockPos(17, 4096, -23)), "round trip");
        } finally { buffer.release(); }
        check(!TallWorldTransportScope.scientific(), "scope restores vanilla mode");
        TallWorldTransportScope.Scope outer = TallWorldTransportScope.enterScientific();
        TallWorldTransportScope.Scope inner = TallWorldTransportScope.enterScientific();
        check(TallWorldTransportScope.scientific(), "nested scope active");
        inner.close();
        inner.close();
        outer.close();
        check(!TallWorldTransportScope.scientific(), "nested scopes restore vanilla mode");
        TallWorldTransportScope.Scope wrongOrderOuter = TallWorldTransportScope.enterScientific();
        TallWorldTransportScope.Scope wrongOrderInner = TallWorldTransportScope.enterScientific();
        try { wrongOrderOuter.close(); throw new AssertionError("wrong-order close accepted"); }
        catch (IllegalStateException expected) { }
        wrongOrderInner.close();
        wrongOrderOuter.close();
        Connection ordinary = new Connection(PacketFlow.SERVERBOUND);
        Connection scientific = new Connection(PacketFlow.SERVERBOUND);
        TallWorldHandshake claim = TallWorldHandshake.forSpec(TallWorldSpec.scientificBareRock());
        TallWorldTransportConnectionState.withPacketEncode(ordinary, () -> {
            FriendlyByteBuf packet = new FriendlyByteBuf(Unpooled.buffer());
            try { packet.writeBlockPos(new BlockPos(1, 2048, 2)); check(packet.readableBytes() == 8, "ordinary packet width");
                check(!TallWorldTransportScope.scientific(), "ordinary connection entered scientific scope"); }
            finally { packet.release(); }
        });
        TallWorldTransportConnectionState.withPacketEncodeChecked(ordinary, ConnectionProtocol.PLAY, () ->
                check(!TallWorldTransportScope.scientific(), "unoffered ordinary PLAY entered scientific scope"));
        TallWorldTransportConnectionState.begin(scientific, claim);
        try {
            TallWorldTransportConnectionState.withPacketEncodeChecked(scientific, ConnectionProtocol.PLAY, () -> { });
            throw new AssertionError("half-negotiated packet accepted");
        } catch (IllegalStateException expected) { }
        TallWorldTransportConnectionState.withPacketEncodeChecked(scientific, ConnectionProtocol.CONFIGURATION, () ->
                check(!TallWorldTransportScope.scientific(), "configuration packet entered scientific scope"));
        TallWorldTransportConnectionState.complete(scientific, claim);
        TallWorldTransportConnectionState.withPacketEncode(scientific, () -> {
            check(TallWorldTransportScope.scientific(), "scientific connection did not enter scope");
            FriendlyByteBuf packet = new FriendlyByteBuf(Unpooled.buffer());
            try { TallWorldTransportScope.writeBlockPos(packet, new BlockPos(1, 2048, 2)); check(packet.readableBytes() == 12, "scientific helper width"); }
            finally { packet.release(); }
        });
        TallWorldTransportScope.withScientific(() -> {
            TallWorldTransportConnectionState.withPacketEncode(ordinary, () ->
                    check(!TallWorldTransportScope.scientific(), "ordinary packet inherited scientific scope"));
            check(TallWorldTransportScope.scientific(), "outer scientific scope was not restored");
            TallWorldTransportConnectionState.withHandshakeEncode(ordinary, () ->
                    check(!TallWorldTransportScope.scientific(), "handshake inherited scientific scope"));
            check(TallWorldTransportScope.scientific(), "handshake changed outer scope");
        });
        TallWorldTransportConnectionState.forget(scientific);
        check(TallWorldTransportConnectionState.phase(scientific) == null, "connection state cleanup");
        Connection mismatch = new Connection(PacketFlow.SERVERBOUND);
        TallWorldTransportConnectionState.begin(mismatch, claim);
        try {
            TallWorldTransportConnectionState.complete(mismatch,
                    new TallWorldHandshake(claim.protocolVersion() + 1, claim.recipeFingerprint()));
            throw new AssertionError("mismatched capability accepted");
        } catch (IllegalStateException expected) { }
        check(TallWorldTransportConnectionState.phase(mismatch)
                == TallWorldTransportConnectionState.Phase.REJECTED, "mismatch did not reject connection");
        try {
            TallWorldTransportConnectionState.withPacketEncodeChecked(mismatch, ConnectionProtocol.PLAY, () -> { });
            throw new AssertionError("rejected PLAY packet accepted");
        } catch (IllegalStateException expected) { }
        TallWorldTransportConnectionState.forget(mismatch);
        System.out.println("TallWorldTransportScopeTest passed");
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
