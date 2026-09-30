package com.geolab.worldgen.height;

import io.netty.buffer.Unpooled;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** In-process saved-identity and capability-wire checks, not a live login. */
public final class TallTransportSavedClientContractTest {
    private static int assertions;

    private TallTransportSavedClientContractTest() {}

    public static void main(String[] args) {
        TallWorldSpec spec = TallWorldSpec.scientificBareRock();
        TallWorldHandshake claim = TallWorldHandshake.forSpec(spec);
        CompoundTag saved = new CompoundTag();
        TallWorldIdentityNbt.write(saved, TallWorldWorldMetadata.from(spec));
        TallWorldWorldMetadata reloaded = TallWorldIdentityNbt.read(saved).orElseThrow();
        check(reloaded.matches(spec) && claim.recipeFingerprint().equals(reloaded.recipeFingerprint()),
                "saved identity and client/server claim diverged");
        CompoundTag corrupt = saved.copy();
        corrupt.getCompound(TallWorldIdentityNbt.KEY).orElseThrow().putString("recipe_fingerprint", "wrong");
        try { TallWorldIdentityNbt.read(corrupt); throw new AssertionError("wrong saved recipe accepted"); }
        catch (IllegalStateException expected) { assertions++; }

        for (boolean ack : new boolean[] {false, true}) {
            TallTransportCapabilityPayload payload = new TallTransportCapabilityPayload(claim, ack);
            FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
            try {
                TallTransportCapabilityPayload.STREAM_CODEC.encode(buffer, payload);
                check(TallTransportCapabilityPayload.STREAM_CODEC.decode(buffer).equals(payload)
                        && buffer.readableBytes() == 0, "capability wire roundtrip failed");
            } finally { buffer.release(); }
        }

        Connection client = new Connection(PacketFlow.CLIENTBOUND);
        try {
            Response response = new Response();
            TallTransportConfigurationTask.handleClient(new TallTransportCapabilityPayload(claim, false),
                    context(client, ConnectionProtocol.CONFIGURATION, PacketFlow.CLIENTBOUND, response));
            check(response.disconnected.get() == null && response.reply.get() instanceof TallTransportCapabilityPayload ack
                            && ack.acknowledgement() && claim.accepts(ack.handshake()),
                    "canonical server offer did not produce canonical client ACK");
            check(TallWorldTransportConnectionState.isNegotiated(client), "client did not agree the offer");
        } finally { TallTransportConfigurationTask.forget(client); }

        TallWorldHandshake wrongRecipe = new TallWorldHandshake(claim.protocolVersion(), "0".repeat(64));
        TallWorldHandshake wrongVersion = new TallWorldHandshake(claim.protocolVersion() + 1,
                claim.recipeFingerprint());
        for (TallWorldHandshake wrong : new TallWorldHandshake[] {wrongRecipe, wrongVersion}) {
            rejectClientOffer(wrong);
            rejectServerAck(claim, wrong);
        }
        Connection stale = new Connection(PacketFlow.CLIENTBOUND);
        try {
            TallTransportClientNetworkRegistration.registerScientificClaim(stale, wrongRecipe);
            Response response = new Response();
            TallTransportConfigurationTask.handleClient(new TallTransportCapabilityPayload(claim, false),
                    context(stale, ConnectionProtocol.CONFIGURATION, PacketFlow.CLIENTBOUND, response));
            check(response.disconnected.get() != null && response.reply.get() == null
                            && TallWorldTransportConnectionState.phase(stale) == null,
                    "stale client-local claim was not rejected before negotiation");
        } finally { TallTransportConfigurationTask.forget(stale); }
        System.out.println("TALL_TRANSPORT_SAVED_CLIENT_CONTRACT_OK assertions=" + assertions);
    }

    private static void rejectClientOffer(TallWorldHandshake wrong) {
        Connection connection = new Connection(PacketFlow.CLIENTBOUND);
        try {
            Response response = new Response();
            TallTransportConfigurationTask.handleClient(new TallTransportCapabilityPayload(wrong, false),
                    context(connection, ConnectionProtocol.CONFIGURATION, PacketFlow.CLIENTBOUND, response));
            check(response.disconnected.get() != null && response.reply.get() == null
                            && TallWorldTransportConnectionState.phase(connection) == TallWorldTransportConnectionState.Phase.REJECTED,
                    "incompatible server offer was not rejected");
        } finally { TallTransportConfigurationTask.forget(connection); }
    }

    private static void rejectServerAck(TallWorldHandshake local, TallWorldHandshake wrong) {
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        try {
            TallWorldTransportConnectionState.begin(connection, local);
            Response response = new Response();
            TallTransportConfigurationTask.handleServer(new TallTransportCapabilityPayload(wrong, true),
                    context(connection, ConnectionProtocol.CONFIGURATION, PacketFlow.SERVERBOUND, response));
            check(response.disconnected.get() != null && response.finished.get() == null
                            && TallWorldTransportConnectionState.phase(connection) == TallWorldTransportConnectionState.Phase.REJECTED,
                    "incompatible client ACK was not rejected");
        } finally { TallTransportConfigurationTask.forget(connection); }
    }

    private static IPayloadContext context(Connection connection, ConnectionProtocol protocol, PacketFlow flow, Response response) {
        return (IPayloadContext) Proxy.newProxyInstance(TallTransportSavedClientContractTest.class.getClassLoader(),
                new Class<?>[] {IPayloadContext.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "connection" -> connection;
                    case "protocol" -> protocol;
                    case "flow" -> flow;
                    case "finishCurrentTask" -> { response.finished.set(args[0]); yield null; }
                    case "disconnect" -> { response.disconnected.set(args[0]); yield null; }
                    case "reply" -> { response.reply.set(args[0]); yield null; }
                    case "toString" -> "TallTransportSavedClientContractTestContext";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException("Unexpected context method: " + method);
                });
    }

    private static void check(boolean result, String message) {
        assertions++;
        if (!result) throw new AssertionError(message);
    }

    private static final class Response {
        final AtomicReference<Object> reply = new AtomicReference<>();
        final AtomicReference<Object> disconnected = new AtomicReference<>();
        final AtomicReference<Object> finished = new AtomicReference<>();
    }
}
