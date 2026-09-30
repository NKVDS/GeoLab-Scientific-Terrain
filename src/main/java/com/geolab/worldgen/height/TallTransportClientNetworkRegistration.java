package com.geolab.worldgen.height;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.world.level.storage.WorldData;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client-only registration helper; keep client event types out of common
 * classes. The split follows NeoForge's separate client payload registration
 * event (pinned 26.2.0.76 source; see also the 26.1 payload documentation).
 */
public final class TallTransportClientNetworkRegistration {
    private TallTransportClientNetworkRegistration() {}

    public static void registerPayloads(RegisterClientPayloadHandlersEvent event) {
        event.register(TallTransportCapabilityPayload.TYPE, TallTransportClientNetworkRegistration::handleClientOffer);
    }

    private static void handleClientOffer(TallTransportCapabilityPayload payload, IPayloadContext context) {
        handleClientOffer(payload, context, () -> {
            IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
            return server == null ? null : new LocalServerIdentity(
                    server.getConnection().getConnections(), server.getWorldData());
        });
    }

    static void handleClientOffer(TallTransportCapabilityPayload payload, IPayloadContext context,
                                  Supplier<LocalServerIdentity> localServer) {
        if (context.protocol() == ConnectionProtocol.CONFIGURATION
                && context.flow() == PacketFlow.CLIENTBOUND && !payload.acknowledgement()) {
            Connection connection = context.connection();
            if (connection.isMemoryConnection()) {
                LocalServerIdentity source = localServer.get();
                if (source == null) {
                    context.disconnect(Component.literal("Scientific local server is unavailable"));
                    return;
                }
                try {
                    registerSavedLocalClaim(connection, source.connections(), source.worldData());
                } catch (IllegalStateException invalid) {
                    context.disconnect(Component.literal(invalid.getMessage()));
                    return;
                }
            }
        }
        TallTransportConfigurationTask.handleClient(payload, context);
    }

    record LocalServerIdentity(List<Connection> connections, WorldData worldData) {}

    /** A memory connection must belong to this server and its identity must come from the save. */
    static void registerSavedLocalClaim(Connection client, List<Connection> serverConnections, WorldData worldData) {
        if (!client.isMemoryConnection())
            throw new IllegalStateException("Scientific local client is not an in-memory connection");
        boolean paired;
        synchronized (serverConnections) {
            paired = serverConnections.stream().anyMatch(server -> isMatchingLocalPeer(client, server));
        }
        if (!paired) throw new IllegalStateException("Scientific local connection does not belong to the active server");
        if (!(worldData instanceof TallWorldIdentityAccess identity) || !identity.geolab$readFromSave())
            throw new IllegalStateException("Scientific local world has no saved identity");
        TallWorldWorldMetadata metadata = identity.geolab$tallIdentity()
                .orElseThrow(() -> new IllegalStateException("Scientific local world has no saved identity"));
        metadata.requireMatches(TallWorldSpec.scientificBareRock());
        registerScientificClaim(client, new TallWorldHandshake(TallWorldPositionCodec.VERSION, metadata.recipeFingerprint()));
    }

    private static boolean isMatchingLocalPeer(Connection client, Connection server) {
        if (!server.isMemoryConnection() || client.channel() == null || server.channel() == null) return false;
        var clientChannel = client.channel();
        var serverChannel = server.channel();
        return clientChannel.localAddress() != null && clientChannel.remoteAddress() != null
                && clientChannel.localAddress().equals(serverChannel.remoteAddress())
                && clientChannel.remoteAddress().equals(serverChannel.localAddress());
    }

    /** Call only after the client has authoritative scientific-world identity. */
    public static void registerScientificClaim(Connection connection, TallWorldHandshake claim) {
        TallTransportConfigurationTask.registerLocalClaim(connection, claim);
    }
}
