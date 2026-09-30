package com.geolab.worldgen.height;

import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.PacketFlow;

/** Connection/protocol gate checks; actual codec hooks require bootstrapped QA. */
public final class TallChunkPacketLimitsConnectionTest {
    private static int assertions;

    public static void main(String[] args) throws Exception {
        Connection ordinary = new Connection(PacketFlow.CLIENTBOUND);
        Connection scientific = new Connection(PacketFlow.CLIENTBOUND);
        TallWorldHandshake claim = TallWorldHandshake.forSpec(TallWorldSpec.scientificBareRock());
        try {
            TallWorldTransportConnectionState.withPacketDecodeChecked(ordinary, ConnectionProtocol.PLAY,
                    () -> checkLimit(2_097_152, "unoffered ordinary PLAY"));
            TallWorldTransportConnectionState.begin(scientific, claim);
            rejectsPlay(scientific, "offered PLAY remains closed");
            TallWorldTransportConnectionState.withPacketDecodeChecked(scientific, ConnectionProtocol.CONFIGURATION,
                    () -> checkLimit(2_097_152, "offered configuration"));
            TallWorldTransportConnectionState.complete(scientific, claim);
            TallWorldTransportConnectionState.withPacketDecodeChecked(scientific, ConnectionProtocol.PLAY,
                    () -> checkLimit(6_291_456, "agreed scientific PLAY"));
            TallWorldTransportConnectionState.withPacketDecodeChecked(scientific, ConnectionProtocol.CONFIGURATION,
                    () -> checkLimit(2_097_152, "agreed configuration remains ordinary"));
            try (var ignored = TallWorldTransportScope.enterScientific()) {
                TallWorldTransportConnectionState.withPacketDecodeChecked(ordinary, ConnectionProtocol.PLAY,
                        () -> checkLimit(2_097_152, "ordinary connection masks outer scientific scope"));
                TallWorldTransportConnectionState.withPacketDecodeChecked(scientific, ConnectionProtocol.CONFIGURATION,
                        () -> checkLimit(2_097_152, "configuration masks outer scientific scope"));
            }
            checkLimit(2_097_152, "connection codec scope cleaned up");
        } finally {
            TallWorldTransportConnectionState.forget(ordinary);
            TallWorldTransportConnectionState.forget(scientific);
        }
        Connection mismatch = new Connection(PacketFlow.CLIENTBOUND);
        try {
            TallWorldTransportConnectionState.begin(mismatch, claim);
            try {
                TallWorldTransportConnectionState.complete(mismatch,
                        new TallWorldHandshake(claim.protocolVersion() + 1, claim.recipeFingerprint()));
                throw new AssertionError("Mismatched protocol accepted");
            } catch (IllegalStateException expected) { assertions++; }
            rejectsPlay(mismatch, "rejected PLAY remains closed");
        } finally {
            TallWorldTransportConnectionState.forget(mismatch);
        }
        checkLimit(2_097_152, "rejected decode did not leak scientific scope");
        System.out.println("TALL_CHUNK_PACKET_LIMITS_CONNECTION_OK assertions=" + assertions);
    }

    private static void rejectsPlay(Connection connection, String label) throws Exception {
        try {
            TallWorldTransportConnectionState.withPacketDecodeChecked(connection, ConnectionProtocol.PLAY,
                    () -> { throw new AssertionError("Blocked codec body was reached"); });
            throw new AssertionError(label);
        } catch (IllegalStateException expected) { assertions++; }
    }

    private static void checkLimit(int expected, String label) {
        assertions++;
        if (TallChunkPacketLimits.currentSectionBufferLimit() != expected) throw new AssertionError(label);
    }
}
