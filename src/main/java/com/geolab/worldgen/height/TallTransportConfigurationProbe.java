package com.geolab.worldgen.height;

import io.netty.channel.embedded.EmbeddedChannel;
import java.lang.reflect.Proxy;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.PacketFlow;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Bounded handler-surface probe using the pinned NeoForge IPayloadContext API. */
public final class TallTransportConfigurationProbe {
    private TallTransportConfigurationProbe() {}

    public static int run(net.minecraft.server.MinecraftServer server) {
        if (!Boolean.getBoolean("geolab.tallRegistryProbe"))
            throw new IllegalStateException("Configuration probe requires isolated registry QA");
        TallWorldHandshake claim = TallWorldHandshake.forSpec(TallWorldSpec.scientificBareRock());
        Connection ordinary = new Connection(PacketFlow.SERVERBOUND);
        var profile = new com.mojang.authlib.GameProfile(new java.util.UUID(0, 26), "GeoLabTransportQA");
        var listener = new net.minecraft.server.network.ServerConfigurationPacketListenerImpl(server, ordinary,
                net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false));
        require(listener instanceof TallConfigurationServerAccess access && access.geolab$server() == server,
                "real transformed configuration listener lost server access");
        var event = new net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent(listener);
        TallTransportNetworkRegistration.registerConfigurationTask(event);
        require(event.getConfigurationTasks().isEmpty() && TallWorldTransportConnectionState.phase(ordinary) == null,
                "ordinary real server started scientific negotiation");
        Connection serverConnection = new Connection(PacketFlow.SERVERBOUND);
        TallWorldTransportConnectionState.begin(serverConnection, claim);
        AtomicReference<Object> serverFinished = new AtomicReference<>();
        AtomicReference<Object> serverDisconnect = new AtomicReference<>();
        TallTransportConfigurationTask.handleServer(
                new TallTransportCapabilityPayload(claim, true),
                context(serverConnection, PacketFlow.SERVERBOUND, serverFinished, serverDisconnect, null));
        require(serverDisconnect.get() == null, "server handler disconnected matching acknowledgement");
        require(serverFinished.get() != null, "server handler did not finish configuration task");
        require(TallWorldTransportConnectionState.isNegotiated(serverConnection), "server did not agree claim");

        Connection clientConnection = new Connection(PacketFlow.CLIENTBOUND);
        AtomicReference<Object> clientReply = new AtomicReference<>();
        AtomicReference<Object> clientDisconnect = new AtomicReference<>();
        TallTransportConfigurationTask.handleClient(
                new TallTransportCapabilityPayload(claim, false),
                context(clientConnection, PacketFlow.CLIENTBOUND, new AtomicReference<>(), clientDisconnect, clientReply));
        require(clientDisconnect.get() == null, "client rejected canonical server offer");
        require(clientReply.get() instanceof TallTransportCapabilityPayload reply && reply.acknowledgement(),
                "client did not produce an acknowledgement payload");
        require(TallWorldTransportConnectionState.isNegotiated(clientConnection), "client did not agree claim");
        TallTransportConfigurationTask.forget(serverConnection);
        TallTransportConfigurationTask.forget(clientConnection);
        int assertions = 8;
        TallWorldHandshake[] wrong = {
                new TallWorldHandshake(claim.protocolVersion() + 1, claim.recipeFingerprint()),
                new TallWorldHandshake(claim.protocolVersion(), "0".repeat(64))};
        for (TallWorldHandshake bad : wrong) {
            Connection rejected = new Connection(PacketFlow.CLIENTBOUND);
            AtomicReference<Object> disconnect = new AtomicReference<>();
            AtomicReference<Object> reply = new AtomicReference<>();
            TallTransportConfigurationTask.handleClient(new TallTransportCapabilityPayload(bad, false),
                    context(rejected, PacketFlow.CLIENTBOUND, new AtomicReference<>(), disconnect, reply));
            require(disconnect.get() != null && reply.get() == null, "mismatched offer not rejected");
            require(TallWorldTransportConnectionState.phase(rejected) == TallWorldTransportConnectionState.Phase.REJECTED,
                    "mismatched offer left a usable connection");
            TallTransportConfigurationTask.forget(rejected);
            assertions += 2;
        }
        Connection loop = new Connection(PacketFlow.CLIENTBOUND);
        AtomicReference<Object> disconnect = new AtomicReference<>();
        TallTransportConfigurationTask.handleClient(new TallTransportCapabilityPayload(claim, true),
                context(loop, PacketFlow.CLIENTBOUND, new AtomicReference<>(), disconnect, new AtomicReference<>()));
        require(disconnect.get() != null && !TallWorldTransportConnectionState.scientific(loop), "ack loop accepted");
        assertions++;
        Connection unsolicited = new Connection(PacketFlow.SERVERBOUND);
        disconnect.set(null);
        AtomicReference<Object> finish = new AtomicReference<>();
        TallTransportConfigurationTask.handleServer(new TallTransportCapabilityPayload(claim, true),
                context(unsolicited, PacketFlow.SERVERBOUND, finish, disconnect, null));
        require(disconnect.get() != null && finish.get() == null, "unsolicited acknowledgement accepted");
        assertions++;
        assertions += verifyDeadline(claim, false);
        assertions += verifyDeadline(claim, true);
        return assertions;
    }

    /** Real Connection and scheduled event-loop clock, not a wall-clock sleep. */
    private static int verifyDeadline(TallWorldHandshake claim, boolean acknowledge) {
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(connection);
        freezeEmbeddedTime(channel);
        try {
            AtomicReference<Object> sent = new AtomicReference<>();
            new TallTransportConfigurationTask(connection, claim).run(sent::set);
            require(sent.get() instanceof TallTransportCapabilityPayload offer && !offer.acknowledgement(),
                    "actual task did not send capability offer");
            require(TallWorldTransportConnectionState.phase(connection) == TallWorldTransportConnectionState.Phase.OFFERED,
                    "actual task did not enter OFFERED state");
            advanceEmbeddedTime(channel, 9, TimeUnit.SECONDS);
            channel.runScheduledPendingTasks();
            require(channel.isOpen(), "ACK deadline fired before ten seconds");
            if (acknowledge) {
                AtomicReference<Object> finish = new AtomicReference<>();
                AtomicReference<Object> disconnected = new AtomicReference<>();
                TallTransportConfigurationTask.handleServer(new TallTransportCapabilityPayload(claim, true),
                        context(connection, PacketFlow.SERVERBOUND, finish, disconnected, null));
                require(finish.get() != null && disconnected.get() == null,
                        "timely acknowledgement failed configuration handler");
            }
            advanceEmbeddedTime(channel, 2, TimeUnit.SECONDS);
            channel.runScheduledPendingTasks();
            channel.runPendingTasks();
            if (acknowledge) {
                require(channel.isOpen() && TallWorldTransportConnectionState.isNegotiated(connection),
                        "cancelled ACK timeout disconnected agreed connection");
                return 5;
            }
            require(!channel.isOpen(), "missing ACK did not close actual connection after ten seconds");
            require(connection.getDisconnectionDetails() != null
                    && connection.getDisconnectionDetails().reason().getString().contains("timed out"),
                    "missing ACK disconnect lost explicit timeout reason");
            require(TallWorldTransportConnectionState.phase(connection) == null
                    && TallWorldTransportConnectionState.connection(channel) == null,
                    "deadline disconnect retained negotiated state or channel binding");
            return 6;
        } finally {
            channel.finishAndReleaseAll();
            TallTransportConfigurationTask.forget(connection);
        }
    }

    private static void freezeEmbeddedTime(EmbeddedChannel channel) {
        try {
            EmbeddedChannel.class.getMethod("freezeTime").invoke(channel);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Netty EmbeddedChannel.freezeTime unavailable at runtime", e);
        }
    }

    private static void advanceEmbeddedTime(EmbeddedChannel channel, long amount, TimeUnit unit) {
        try {
            EmbeddedChannel.class.getMethod("advanceTimeBy", long.class, TimeUnit.class)
                    .invoke(channel, amount, unit);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Netty EmbeddedChannel.advanceTimeBy unavailable at runtime", e);
        }
    }

    private static IPayloadContext context(Connection connection, PacketFlow flow,
                                           AtomicReference<Object> finished,
                                           AtomicReference<Object> disconnected,
                                           AtomicReference<Object> reply) {
        return (IPayloadContext) Proxy.newProxyInstance(
                TallTransportConfigurationProbe.class.getClassLoader(),
                new Class<?>[] {IPayloadContext.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "connection" -> connection;
                    case "protocol" -> ConnectionProtocol.CONFIGURATION;
                    case "flow" -> flow;
                    case "finishCurrentTask" -> {
                        if (flow == PacketFlow.CLIENTBOUND)
                            throw new UnsupportedOperationException("Client cannot finish a server configuration task");
                        finished.set(args == null ? null : args[0]); yield null;
                    }
                    case "disconnect" -> { disconnected.set(args == null ? null : args[0]); yield null; }
                    case "reply" -> { if (reply != null) reply.set(args == null ? null : args[0]); yield null; }
                    case "toString" -> "TallTransportConfigurationProbeContext";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == (args == null ? null : args[0]);
                    default -> throw new UnsupportedOperationException("Unhandled context method: " + method);
                });
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
