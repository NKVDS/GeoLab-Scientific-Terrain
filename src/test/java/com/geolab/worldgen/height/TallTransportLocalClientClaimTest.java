package com.geolab.worldgen.height;

import io.netty.bootstrap.Bootstrap;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.DefaultEventLoopGroup;
import io.netty.channel.local.LocalAddress;
import io.netty.channel.local.LocalChannel;
import io.netty.channel.local.LocalServerChannel;
import io.netty.channel.embedded.EmbeddedChannel;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.world.level.storage.WorldData;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** In-process local-channel provenance check, not a client login or production admission. */
public final class TallTransportLocalClientClaimTest {
    private static int assertions;

    private TallTransportLocalClientClaimTest() {}

    public static void main(String[] args) {
        TallWorldSpec spec = TallWorldSpec.scientificBareRock();
        TallWorldHandshake claim = TallWorldHandshake.forSpec(spec);
        TallTransportCapabilityPayload offer = new TallTransportCapabilityPayload(claim, false);
        try (LocalConnections channels = new LocalConnections()) {
            Connection loadedScientific = channels.connect();
            acknowledgeLocalClaim(channels, loadedScientific, spec, offer, claim, true,
                    "saved scientific local world was not acknowledged");

            Connection freshScientific = channels.connect();
            acknowledgeLocalClaim(channels, freshScientific, spec, offer, claim, false,
                    "fresh scientific local world was not acknowledged");

            Connection ordinary = channels.connect();
            reject(ordinary, offer, source(channels, saved(Optional.empty(), true)),
                    "ordinary local world accepted scientific offer");
            reject(channels.connect(), offer, source(channels, saved(Optional.empty(), false)),
                    "fresh local world without identity was accepted");
            reject(channels.connect(), offer, source(channels, saved(Optional.of(
                    new TallWorldWorldMetadata(TallWorldWorldMetadata.FORMAT_VERSION, "wrong-preset",
                            spec.fingerprint(), spec.minY(), spec.height())), true)),
                    "mismatched saved recipe was accepted");

            Connection wrongPeer = channels.connect();
            Connection scientificPeer = channels.peerOf(loadedScientific);
            reject(wrongPeer, offer, new TallTransportClientNetworkRegistration.LocalServerIdentity(
                    Collections.synchronizedList(new ArrayList<>(List.of(scientificPeer))),
                    saved(Optional.of(TallWorldWorldMetadata.from(spec)), true)),
                    "identity from another local connection was accepted");
            reject(channels.connect(), offer, null, "absent active integrated server was accepted");

            Connection wrongOffer = channels.connect();
            Response mismatch = new Response();
            TallTransportClientNetworkRegistration.handleClientOffer(new TallTransportCapabilityPayload(
                    new TallWorldHandshake(claim.protocolVersion() + 1, claim.recipeFingerprint()), false),
                    context(wrongOffer, mismatch),
                    () -> source(channels, saved(Optional.of(TallWorldWorldMetadata.from(spec)), true)));
            check(mismatch.disconnected.get() != null && mismatch.reply.get() == null,
                    "incompatible peer offer was acknowledged");

            reject(channels.connect(), offer, null, ConnectionProtocol.PLAY, PacketFlow.CLIENTBOUND,
                    "malformed protocol context was accepted");
            reject(channels.connect(), offer, null, ConnectionProtocol.CONFIGURATION, PacketFlow.SERVERBOUND,
                    "malformed flow context was accepted");
        }

        Connection remote = new Connection(PacketFlow.CLIENTBOUND);
        EmbeddedChannel remoteChannel = new EmbeddedChannel(remote);
        try {
            Response accepted = new Response();
            TallTransportClientNetworkRegistration.handleClientOffer(offer, context(remote, accepted),
                    () -> { throw new AssertionError("remote connection consulted local world"); });
            check(accepted.disconnected.get() == null && accepted.reply.get() instanceof TallTransportCapabilityPayload ack
                            && ack.acknowledgement() && claim.accepts(ack.handshake()),
                    "remote scientific offer lost canonical fallback");
            check(TallWorldTransportConnectionState.isNegotiated(remote), "remote offer did not negotiate");
        } finally {
            TallTransportConfigurationTask.forget(remote);
            remoteChannel.finishAndReleaseAll();
        }
        System.out.println("TALL_TRANSPORT_LOCAL_CLIENT_CLAIM_OK assertions=" + assertions);
    }

    private static void reject(Connection client, TallTransportCapabilityPayload offer,
                               TallTransportClientNetworkRegistration.LocalServerIdentity source, String message) {
        reject(client, offer, source, ConnectionProtocol.CONFIGURATION, PacketFlow.CLIENTBOUND, message);
    }

    private static void reject(Connection client, TallTransportCapabilityPayload offer,
                               TallTransportClientNetworkRegistration.LocalServerIdentity source,
                               ConnectionProtocol protocol, PacketFlow flow, String message) {
        Response response = new Response();
        TallTransportClientNetworkRegistration.handleClientOffer(offer, context(client, response, protocol, flow),
                () -> source);
        check(response.disconnected.get() != null && response.reply.get() == null
                        && TallWorldTransportConnectionState.phase(client) == null, message);
        try {
            TallTransportConfigurationTask.taskFor(client);
            throw new AssertionError(message + ": a local claim was registered");
        } catch (IllegalStateException expected) {
            assertions++;
        }
    }

    private static void acknowledgeLocalClaim(LocalConnections channels, Connection client, TallWorldSpec spec,
                                              TallTransportCapabilityPayload offer, TallWorldHandshake claim,
                                              boolean readFromSave, String message) {
        Response response = new Response();
        TallTransportClientNetworkRegistration.handleClientOffer(offer, context(client, response),
                () -> source(channels, saved(Optional.of(TallWorldWorldMetadata.from(spec)), readFromSave)));
        check(response.disconnected.get() == null && response.reply.get() instanceof TallTransportCapabilityPayload ack
                        && ack.acknowledgement() && claim.accepts(ack.handshake()), message);
        check(TallWorldTransportConnectionState.isNegotiated(client), "local connection was not negotiated");
        check(TallTransportConfigurationTask.taskFor(client) != null, "local claim was not registered");
    }

    private static TallTransportClientNetworkRegistration.LocalServerIdentity source(
            LocalConnections channels, WorldData data) {
        return new TallTransportClientNetworkRegistration.LocalServerIdentity(channels.serverConnections, data);
    }

    private static WorldData saved(Optional<TallWorldWorldMetadata> metadata, boolean readFromSave) {
        return (WorldData) Proxy.newProxyInstance(WorldData.class.getClassLoader(),
                new Class<?>[] {WorldData.class, TallWorldIdentityAccess.class}, (proxy, method, args) -> {
                    return switch (method.getName()) {
                        case "geolab$tallIdentity" -> metadata;
                        case "geolab$readFromSave" -> readFromSave;
                        default -> throw new AssertionError("Unexpected world data call: " + method.getName());
                    };
                });
    }

    private static IPayloadContext context(Connection connection, Response response) {
        return context(connection, response, ConnectionProtocol.CONFIGURATION, PacketFlow.CLIENTBOUND);
    }

    private static IPayloadContext context(Connection connection, Response response,
                                           ConnectionProtocol protocol, PacketFlow flow) {
        return (IPayloadContext) Proxy.newProxyInstance(IPayloadContext.class.getClassLoader(),
                new Class<?>[] {IPayloadContext.class}, (proxy, method, args) -> {
                    return switch (method.getName()) {
                        case "connection" -> connection;
                        case "protocol" -> protocol;
                        case "flow" -> flow;
                        case "reply" -> { response.reply.set(args[0]); yield null; }
                        case "disconnect" -> { response.disconnected.set((Component) args[0]); yield null; }
                        default -> throw new AssertionError("Unexpected payload context call: " + method.getName());
                    };
                });
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        assertions++;
    }

    private static final class Response {
        private final AtomicReference<Object> reply = new AtomicReference<>();
        private final AtomicReference<Component> disconnected = new AtomicReference<>();
    }

    private static final class LocalConnections implements AutoCloseable {
        private final DefaultEventLoopGroup group = new DefaultEventLoopGroup(1);
        private final List<Connection> serverConnections = Collections.synchronizedList(new ArrayList<>());
        private final List<Connection> clients = new ArrayList<>();
        private final Channel listener = new ServerBootstrap().group(group).channel(LocalServerChannel.class)
                .childHandler(new ChannelInitializer<LocalChannel>() {
                    @Override protected void initChannel(LocalChannel channel) {
                        Connection server = new Connection(PacketFlow.SERVERBOUND);
                        server.configurePacketHandler(channel.pipeline());
                        serverConnections.add(server);
                    }
                }).localAddress(LocalAddress.ANY).bind().syncUninterruptibly().channel();

        private Connection connect() {
            Connection client = new Connection(PacketFlow.CLIENTBOUND);
            new Bootstrap().group(group).channel(LocalChannel.class)
                    .handler(new ChannelInitializer<LocalChannel>() {
                        @Override protected void initChannel(LocalChannel channel) {
                            client.configurePacketHandler(channel.pipeline());
                        }
                    }).connect(listener.localAddress()).syncUninterruptibly();
            clients.add(client);
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (client.channel() == null || serverConnections.size() < clients.size()
                    || serverConnections.stream().anyMatch(connection -> connection.channel() == null)) {
                if (System.nanoTime() > deadline) throw new AssertionError("local server peer did not connect");
                Thread.onSpinWait();
            }
            check(client.isMemoryConnection(), "test client was not an in-memory connection");
            return client;
        }

        private Connection peerOf(Connection client) {
            synchronized (serverConnections) {
                return serverConnections.stream().filter(peer ->
                        peer.channel().remoteAddress().equals(client.channel().localAddress()))
                        .findFirst().orElseThrow();
            }
        }

        @Override public void close() {
            for (Connection connection : clients) {
                TallTransportConfigurationTask.forget(connection);
                connection.channel().close().syncUninterruptibly();
            }
            listener.close().syncUninterruptibly();
            group.shutdownGracefully().syncUninterruptibly();
        }
    }
}
