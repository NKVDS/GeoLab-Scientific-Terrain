package com.geolab.qa.tall.network;

import com.geolab.GeoLab;
import com.geolab.qa.tall.TallWorldQaPermit;
import com.geolab.worldgen.height.TallTransportCapabilityPayload;
import com.geolab.worldgen.height.TallTransportConfigurationTask;
import com.geolab.worldgen.height.TallTransportNetworkRegistration;
import com.geolab.worldgen.height.TallWorldCapabilities;
import com.geolab.worldgen.height.TallWorldHandshake;
import com.geolab.worldgen.height.TallWorldPositionCodec;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.TallWorldTransportConnectionState;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import io.netty.channel.socket.SocketChannel;
import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.PacketProcessor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.configuration.*;
import net.minecraft.network.protocol.cookie.ClientboundCookieRequestPacket;
import net.minecraft.network.protocol.cookie.ServerboundCookieResponsePacket;
import net.minecraft.network.protocol.login.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.EventLoopGroupHolder;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.minecraft.server.network.ServerConnectionListener;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import net.neoforged.neoforge.network.filters.NetworkFilters;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.handling.IPayloadHandler;
import net.neoforged.neoforge.network.payload.*;
import net.neoforged.neoforge.network.registration.ChannelAttributes;
import net.neoforged.neoforge.network.registration.NetworkPayloadSetup;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/**
 * Isolated, GUI-free wire test. It never creates an EmbeddedChannel or marks a
 * server Connection negotiated. All server login/configuration listeners and
 * task dispatch are the real ones installed by the dedicated server.
 *
 * Sources: pinned 26.2.0.76 minecraft-patched sources, Connection.connect,
 * ClientHandshakePacketListenerImpl.handleLoginFinished and
 * ServerConfigurationPacketListenerImpl.startConfiguration/runConfiguration;
 * NeoForge NetworkRegistry / ClientNetworkRegistry and configuration tasks.
 * ClientNetworkRegistry's connection initialization is reproduced only for the
 * actual setup packet received over TCP; its graphical payload context is not
 * used because it links LocalPlayer on the physical dedicated-server runtime.
 * Public registration overview: https://docs.neoforged.net/docs/networking/payload/
 *
 * The client is a minimal packet listener, not Minecraft's graphical client.
 * Registries are decoded but not installed. A QA witness task stays unfinished
 * after the real scientific task; no player is spawned and PLAY is not entered.
 * The concrete headless context calls the common product offer handler. This
 * deliberately does not certify graphical client registration, rendering, PLAY
 * traffic or client startup.
 */
public final class TallTransportTcpQa {
    private static final int WITNESS_PING = 0x47454f4c;
    private static final long CASE_TIMEOUT_NANOS = 25_000_000_000L;
    private static final ConfigurationTask.Type WITNESS_TYPE = new ConfigurationTask.Type(
            Identifier.fromNamespaceAndPath("geolab_tall_qa", "tcp_configuration_witness"));
    private static final TallWorldHandshake CLAIM = TallWorldHandshake.forSpec(TallWorldSpec.scientificBareRock());
    private static final List<String> evidence = new ArrayList<>();
    private static boolean installed;
    private static boolean started;
    private static boolean completed;
    private static MinecraftServer server;
    private static InetSocketAddress endpoint;
    private static volatile Case current;
    private static int nextCase;

    public enum Mode { AGREED, BAD_PROTOCOL, BAD_FINGERPRINT, NO_CHANNEL, BAD_CHANNEL_VERSION }

    private TallTransportTcpQa() {}

    /** Call from the QA mod constructor, passing its mod bus. No automatic hooks. */
    public static void install(IEventBus modBus) {
        check(!installed, "TCP QA already installed");
        modBus.addListener(EventPriority.LOWEST, TallTransportTcpQa::appendWitness);
        installed = true;
    }

    /** Call on the live server thread after the existing isolated-world checks. */
    public static void start(MinecraftServer liveServer) {
        check(installed && !started, "install once before start");
        check(Boolean.getBoolean("geolab.tallWorldQa.network"), "explicit network QA property required");
        TallWorldQaPermit.requireEnvironment();
        check(liveServer.isSameThread() && liveServer.isDedicatedServer(), "dedicated server thread required");
        check(!liveServer.usesAuthentication(), "only the isolated offline QA server is allowed");
        check(liveServer.getPlayerList().getPlayers().isEmpty(), "QA server must have no players");
        check(!TallWorldCapabilities.contractOnly().h1bReady(), "production admission must stay closed");
        check(TallTransportNetworkRegistration.isAuthoritativelyScientific(liveServer), "real saved scientific world required");
        server = liveServer;
        endpoint = findLoopbackEndpoint(liveServer.getConnection());
        started = true;
        GeoLab.LOGGER.info("GEOLAB_TALL_TCP_QA_START endpoint={} modes={} scope=real_server_login_configuration_tcp_minimal_client graphical_client_registration=unverified play=not_entered", endpoint, Mode.values().length);
    }

    /** Pump from ServerTickEvent.Post; return true only after all wire cases pass. */
    public static boolean tick(MinecraftServer liveServer) {
        check(started && server == liveServer && liveServer.isSameThread(), "wrong QA tick context");
        if (completed) return true;
        try {
            if (current == null) {
                if (nextCase == Mode.values().length) {
                    completed = true;
                    GeoLab.LOGGER.info("GEOLAB_TALL_TCP_QA_OK cases={} scope=real_server_login_configuration_tcp_minimal_client server_listener=native client_context=concrete_headless common_product_handler=true graphical_client_registration=unverified play=not_entered", evidence.size());
                    return true;
                }
                openCase(Mode.values()[nextCase++]);
            }
            Case c = current;
            c.processor.processQueuedPackets();
            c.client.tick();
            observeServerConnection(c);
            if (c.failure != null) throw new IllegalStateException("TCP case " + c.mode + " failed", c.failure);
            check(!c.finishedConfiguration, c.mode + " unexpectedly reached finish-configuration");
            if (c.mode == Mode.AGREED && c.witnessReceived) {
                verify(c);
                finish(c);
            } else if (c.mode != Mode.AGREED && !c.client.isConnected()) {
                verify(c);
                finish(c);
            } else if (!c.client.isConnected()) {
                throw new IllegalStateException(c.mode + " disconnected before witness: " + c.disconnectReason);
            } else {
                check(System.nanoTime() - c.startedNanos < CASE_TIMEOUT_NANOS,
                        c.mode + " timed out; stage=" + c.stage + " reason=" + c.disconnectReason);
            }
            return false;
        } catch (Throwable failure) {
            close();
            throw new IllegalStateException("Live loopback configuration QA failed", failure);
        }
    }

    public static String evidence() {
        check(completed, "network evidence is unavailable before all cases pass");
        return String.join("\n", evidence) + "\n";
    }

    /** Call from the parent's failure/shutdown path as well. */
    public static void close() {
        Case c = current;
        if (c != null) {
            if (c.client.isConnected()) c.client.disconnect(Component.literal("GeoLab isolated TCP QA closed"));
            c.processor.close();
        }
    }

    private static void openCase(Mode mode) {
        Case c = new Case(mode);
        current = c;
        ChannelFuture connected = Connection.connect(endpoint, EventLoopGroupHolder.remote(false), c.client);
        connected.syncUninterruptibly();
        // Netty 4.2.15 AbstractNioUnsafe.fulfillConnectPromise completes the
        // promise before firing channelActive. Queue behind that callback on
        // the same event loop: Connection.channel and the lifecycle mixin's
        // binding must exist before we inspect them or send the login packet.
        connected.channel().eventLoop().submit(() -> {
            check(c.client.channel() == connected.channel(), "channelActive did not initialize the client Connection");
            check(c.client.channel() instanceof SocketChannel && !c.client.isMemoryConnection(), "client is not a real TCP socket");
            check(TallWorldTransportConnectionState.connection(connected.channel()) == c.client,
                    "channelActive did not bind the transport Connection");
            c.client.channel().pipeline().addFirst("geolab_qa_wire_counter", new ChannelDuplexHandler() {
                @Override public void channelRead(ChannelHandlerContext context, Object message) throws Exception {
                    if (message instanceof ByteBuf bytes) c.receivedBytes.addAndGet(bytes.readableBytes());
                    super.channelRead(context, message);
                }
                @Override public void write(ChannelHandlerContext context, Object message, ChannelPromise promise) throws Exception {
                    if (message instanceof ByteBuf bytes) c.sentBytes.addAndGet(bytes.readableBytes());
                    super.write(context, message, promise);
                }
            });
        }).syncUninterruptibly();
        c.client.initiateServerboundPlayConnection(endpoint.getHostString(), endpoint.getPort(), new LoginClient(c));
        String name = "GeoTcpQA" + mode.ordinal();
        c.client.send(new ServerboundHelloPacket(name, UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8))));
    }

    private static void appendWitness(RegisterConfigurationTasksEvent event) {
        Case c = current;
        if (!started || c == null || !matches(c, event.getListener().getConnection())) return;
        try {
            check(event.getListener() instanceof ServerConfigurationPacketListenerImpl, "native server configuration listener required");
            c.serverConnection = event.getListener().getConnection();
            c.taskEventSeen = true;
            c.serverHasChannel = event.getListener().hasChannel(TallTransportCapabilityPayload.TYPE);
            c.scientificTaskQueued = event.getConfigurationTasks().stream()
                    .anyMatch(task -> task.type().equals(TallTransportConfigurationTask.TYPE));
            if (c.mode == Mode.NO_CHANNEL) {
                check(!c.serverHasChannel && !c.scientificTaskQueued, "no-channel peer was given a scientific task");
                return; // The product hook already issued its required-capability disconnect.
            }
            check(c.serverHasChannel && c.scientificTaskQueued, "product scientific task was not queued before QA witness");
            event.register(new ConfigurationTask() {
                @Override public Type type() { return WITNESS_TYPE; }
                @Override public void start(Consumer<Packet<?>> sender) {
                    // This is entered only by the native task queue after the
                    // product's handler successfully calls finishCurrentTask.
                    c.serverAgreedAtWitness = TallWorldTransportConnectionState.isNegotiated(c.serverConnection);
                    c.serverProtocolAtWitness = event.getListener().protocol();
                    c.witnessStarted = true;
                    sender.accept(new ClientboundPingPacket(WITNESS_PING));
                    // Deliberately never finish: JOIN/PLAY must remain unreachable.
                }
            });
        } catch (Throwable failure) {
            c.failure = failure;
            event.getListener().disconnect(Component.literal("GeoLab TCP QA witness setup failed"));
        }
    }

    private static void observeServerConnection(Case c) {
        if (c.serverConnection == null) {
            List<Connection> connections = server.getConnection().getConnections();
            synchronized (connections) {
                for (Connection candidate : connections) if (matches(c, candidate)) c.serverConnection = candidate;
            }
        }
        Connection peer = c.serverConnection;
        if (peer != null) {
            check(peer.channel() instanceof SocketChannel && !peer.isMemoryConnection(), "server is not a TCP socket");
            c.serverSocketObserved = true;
            if (peer.getPacketListener() instanceof ServerConfigurationPacketListenerImpl) c.nativeConfigurationObserved = true;
            if (peer.getPacketListener() != null) check(peer.getPacketListener().protocol() != ConnectionProtocol.PLAY, "server entered PLAY");
        }
    }

    private static boolean matches(Case c, Connection peer) {
        return c.client.channel() != null && peer.channel() != null
                && c.client.channel().localAddress().equals(peer.channel().remoteAddress())
                && c.client.channel().remoteAddress().equals(peer.channel().localAddress());
    }

    private static void verify(Case c) {
        observeServerConnection(c);
        check(c.loginFinished && c.networkQueryReceived, c.mode + " never traversed real login and network query");
        check(c.serverSocketObserved && c.nativeConfigurationObserved, c.mode + " native server TCP listener not observed");
        check(c.sentBytes.get() > 0 && c.receivedBytes.get() > 0, c.mode + " missing framed socket bytes");
        check(c.client.getInboundProtocol().id() == ConnectionProtocol.CONFIGURATION, "client left configuration");
        check(server.getPlayerList().getPlayers().isEmpty(), "QA unexpectedly spawned a player");
        if (c.mode == Mode.AGREED) {
            check(c.setupReceived && c.offerReceived && c.ackSent && c.witnessStarted && c.witnessReceived, "incomplete two-way agreement evidence");
            check(c.serverAgreedAtWitness && c.serverProtocolAtWitness == ConnectionProtocol.CONFIGURATION, "server witness ran without agreement in configuration");
            check(TallWorldTransportConnectionState.isNegotiated(c.client), "product client handler did not agree");
            check(c.disconnectReason == null, "positive case disconnected before verification");
        } else {
            check(!c.witnessStarted && !c.witnessReceived && !c.finishedConfiguration, "incompatible peer escaped configuration gate");
            check(c.disconnectReason != null, "missing wire disconnect reason");
            if (c.mode == Mode.BAD_PROTOCOL || c.mode == Mode.BAD_FINGERPRINT) {
                check(c.setupReceived && c.offerReceived && c.ackSent && c.scientificTaskQueued, "bad ACK did not reach the product scientific task");
                check(c.disconnectReason.contains("Scientific transport capability mismatch"), "wrong bad-ACK rejection: " + c.disconnectReason);
            } else if (c.mode == Mode.NO_CHANNEL) {
                check(c.setupReceived && c.taskEventSeen && !c.serverHasChannel && !c.offerReceived && !c.ackSent, "no-channel case did not reach saved-world admission hook");
                check(c.disconnectReason.contains("Scientific transport capability is required"), "wrong no-channel rejection: " + c.disconnectReason);
            } else {
                check(c.setupFailedForTallChannel && !c.setupReceived && !c.offerReceived && !c.ackSent,
                        "registrar-version mismatch was not rejected by NeoForge negotiation");
            }
        }
    }

    private static void finish(Case c) {
        String line = "mode=" + c.mode + " login=true tcp=true configuration=true native_server_listener=true"
                + " setup=" + c.setupReceived + " offer=" + c.offerReceived + " ack=" + c.ackSent
                + " witness=" + c.witnessReceived + " sent_bytes=" + c.sentBytes.get() + " received_bytes=" + c.receivedBytes.get()
                + " play=false client=minimal client_context=concrete_headless graphical_client_registration=unverified reason=" + (c.disconnectReason == null ? "none" : c.disconnectReason.replace('\n', ' '));
        evidence.add(line);
        GeoLab.LOGGER.info("GEOLAB_TALL_TCP_CASE_OK {}", line);
        close();
        current = null;
    }

    private static InetSocketAddress findLoopbackEndpoint(ServerConnectionListener listener) {
        // No public getter exposes the OS-assigned port when server-port=0.
        // Read the pinned native listener's bound futures; never bind another port.
        try {
            Field field = ServerConnectionListener.class.getDeclaredField("channels");
            field.setAccessible(true);
            List<?> channels = (List<?>) field.get(listener);
            synchronized (channels) {
                for (Object value : channels) {
                    if (value instanceof ChannelFuture future && future.channel().isActive()
                            && future.channel().localAddress() instanceof InetSocketAddress address
                            && address.getAddress().isLoopbackAddress()) return address;
                }
            }
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Cannot inspect the pinned server TCP listener", exception);
        }
        throw new IllegalStateException("An explicitly loopback-bound QA TCP listener is required");
    }

    private static Set<ModdedNetworkQueryComponent> channels(Mode mode) {
        Set<ModdedNetworkQueryComponent> result = new LinkedHashSet<>();
        result.add(channel(ExtensibleEnumDataPayload.TYPE.id(), "1", Optional.of(PacketFlow.CLIENTBOUND)));
        result.add(channel(ExtensibleEnumAcknowledgePayload.TYPE.id(), "1", Optional.of(PacketFlow.SERVERBOUND)));
        result.add(channel(FeatureFlagDataPayload.TYPE.id(), "1", Optional.of(PacketFlow.CLIENTBOUND)));
        result.add(channel(FeatureFlagAcknowledgePayload.TYPE.id(), "1", Optional.of(PacketFlow.SERVERBOUND)));
        result.add(channel(SplitPacketPayload.TYPE.id(), "1", Optional.empty()));
        if (mode != Mode.NO_CHANNEL) result.add(channel(TallTransportCapabilityPayload.TYPE.id(),
                Integer.toString(TallWorldPositionCodec.VERSION + (mode == Mode.BAD_CHANNEL_VERSION ? 1 : 0)), Optional.empty()));
        return result;
    }

    private static ModdedNetworkQueryComponent channel(Identifier id, String version, Optional<PacketFlow> flow) {
        return new ModdedNetworkQueryComponent(id, version, flow, true);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }

    private static final class Case {
        final Mode mode;
        final Connection client = new Connection(PacketFlow.CLIENTBOUND);
        final PacketProcessor processor = new PacketProcessor(Thread.currentThread());
        final long startedNanos = System.nanoTime();
        final AtomicLong sentBytes = new AtomicLong();
        final AtomicLong receivedBytes = new AtomicLong();
        volatile Connection serverConnection;
        volatile Throwable failure;
        volatile String stage = "login";
        volatile String disconnectReason;
        volatile boolean loginFinished, networkQueryReceived, setupReceived, setupFailedForTallChannel;
        volatile boolean taskEventSeen, serverHasChannel, scientificTaskQueued, offerReceived, ackSent;
        volatile boolean witnessStarted, witnessReceived, serverAgreedAtWitness, finishedConfiguration;
        volatile boolean serverSocketObserved, nativeConfigurationObserved;
        volatile ConnectionProtocol serverProtocolAtWitness;
        Case(Mode mode) { this.mode = mode; }
        void disconnected(Component reason) { if (disconnectReason == null) disconnectReason = reason.getString(); }
        void fail(String message) { failure = new IllegalStateException(message); client.disconnect(Component.literal(message)); }
    }

    private static final class LoginClient implements ClientLoginPacketListener {
        private final Case c;
        LoginClient(Case c) { this.c = c; }
        @Override public boolean isAcceptingMessages() { return c.client.isConnected(); }
        @Override public void onDisconnect(DisconnectionDetails details) { c.disconnected(details.reason()); }
        @Override public void handleHello(ClientboundHelloPacket packet) { c.fail("Online authentication/encryption is outside this isolated offline QA"); }
        @Override public void handleCompression(ClientboundLoginCompressionPacket packet) { c.client.setupCompression(packet.getCompressionThreshold(), false); }
        @Override public void handleCustomQuery(ClientboundCustomQueryPacket packet) { c.client.send(new ServerboundCustomQueryAnswerPacket(packet.transactionId(), null)); }
        @Override public void handleRequestCookie(ClientboundCookieRequestPacket packet) { c.client.send(new ServerboundCookieResponsePacket(packet.key(), null)); }
        @Override public void handleDisconnect(ClientboundLoginDisconnectPacket packet) { c.disconnected(packet.reason()); c.client.disconnect(packet.reason()); }
        @Override public void onPacketError(Packet packet, Exception cause) { c.failure = cause; c.client.disconnect(Component.literal("QA login packet error")); }
        @Override public void handleLoginFinished(ClientboundLoginFinishedPacket packet) {
            c.loginFinished = true;
            // Capture the real peer before a deliberately incompatible client
            // can be rejected and removed from the server's active list.
            observeServerConnection(c);
            c.stage = "configuration";
            c.client.setupInboundProtocol(ConfigurationProtocols.CLIENTBOUND, new ConfigurationClient(c));
            c.client.send(ServerboundLoginAcknowledgedPacket.INSTANCE);
            c.client.setupOutboundProtocol(ConfigurationProtocols.SERVERBOUND);
            c.client.send(new ServerboundClientInformationPacket(ClientInformation.createDefault()));
        }
    }

    private static final class ConfigurationClient implements ClientConfigurationPacketListener {
        private final Case c;
        private volatile ConnectionType connectionType = ConnectionType.OTHER;
        ConfigurationClient(Case c) { this.c = c; }
        @Override public Connection getConnection() { return c.client; }
        @Override public PacketProcessor getPacketProcessor() { return c.processor; }
        @Override public ConnectionType getConnectionType() { return connectionType; }
        @Override public boolean isAcceptingMessages() { return c.client.isConnected(); }
        @Override public void onDisconnect(DisconnectionDetails details) { c.disconnected(details.reason()); }
        @Override public void onPacketError(Packet packet, Exception cause) { c.failure = cause; c.client.disconnect(Component.literal("QA configuration packet error")); }
        @Override public void send(Packet<?> packet) {
            if (packet instanceof ServerboundCustomPayloadPacket custom && custom.payload() instanceof TallTransportCapabilityPayload payload) {
                check(payload.acknowledgement(), "client unexpectedly sent an offer");
                check(!c.ackSent, "client sent more than one scientific acknowledgement");
                TallWorldHandshake claim = payload.handshake();
                // Corrupt only the outgoing ACK, after the common product client
                // handler has consumed the real TCP offer in the headless context.
                if (c.mode == Mode.BAD_PROTOCOL) claim = new TallWorldHandshake(claim.protocolVersion() + 1, claim.recipeFingerprint());
                if (c.mode == Mode.BAD_FINGERPRINT) claim = new TallWorldHandshake(claim.protocolVersion(), "0".repeat(64));
                packet = new ServerboundCustomPayloadPacket(new TallTransportCapabilityPayload(claim, true));
                c.ackSent = true;
            }
            NetworkRegistry.checkPacket(packet, this);
            c.client.send(packet);
        }
        @Override public void handleCustomPayload(ClientboundCustomPayloadPacket packet) {
            CustomPacketPayload payload = packet.payload();
            if (payload instanceof MinecraftRegisterPayload register) {
                NetworkRegistry.onMinecraftRegister(c.client, register.newChannels());
            } else if (payload instanceof MinecraftUnregisterPayload unregister) {
                NetworkRegistry.onMinecraftUnregister(c.client, unregister.forgottenChannels());
            } else if (payload instanceof ModdedNetworkQueryPayload) {
                check(!c.networkQueryReceived, "duplicate NeoForge network query");
                observeServerConnection(c);
                c.networkQueryReceived = true;
                send(new ModdedNetworkQueryPayload(Map.of(ConnectionProtocol.CONFIGURATION, channels(c.mode))));
            } else if (payload instanceof ModdedNetworkPayload negotiated) {
                check(!c.setupReceived, "duplicate wire payload setup");
                c.setupReceived = true;
                connectionType = ConnectionType.NEOFORGE;
                acceptWireSetup(negotiated.setup());
            } else if (payload instanceof ModdedNetworkSetupFailedPayload failure) {
                c.setupFailedForTallChannel = failure.failureReasons().containsKey(TallTransportCapabilityPayload.TYPE.id());
            } else if (payload instanceof CommonVersionPayload version) {
                NetworkRegistry.checkCommonVersion(this, version);
            } else if (payload instanceof CommonRegisterPayload register) {
                NetworkRegistry.onCommonRegister(this, register);
            } else if (NetworkRegistry.isModdedPayload(payload)) {
                if (payload instanceof TallTransportCapabilityPayload offer) {
                    check(!offer.acknowledgement() && CLAIM.accepts(offer.handshake()), "unexpected server scientific offer");
                    c.offerReceived = true;
                    c.stage = "scientific_offer";
                }
                NetworkPayloadSetup setup = ChannelAttributes.getPayloadSetup(c.client);
                check(setup != null && setup.getChannel(ConnectionProtocol.CONFIGURATION, payload.type().id()) != null,
                        "headless client received an unnegotiated payload: " + payload.type().id());
                HeadlessPayloadContext context = new HeadlessPayloadContext(this);
                if (payload instanceof TallTransportCapabilityPayload offer) {
                    // Preserve the product handler's main-thread execution contract.
                    context.enqueueWork(() -> TallTransportConfigurationTask.handleClient(offer, context));
                } else {
                    CommonPayloadHandlers.handle(payload, context);
                }
            }
        }
        private void acceptWireSetup(NetworkPayloadSetup setup) {
            check(c.networkQueryReceived && c.client.channel().eventLoop().inEventLoop(), "wire setup outside negotiation event loop");
            boolean containsTall = setup.getChannel(ConnectionProtocol.CONFIGURATION, TallTransportCapabilityPayload.TYPE.id()) != null;
            check(containsTall == (c.mode != Mode.NO_CHANNEL), "wire setup did not reflect advertised scientific channel");
            // Exactly the setup decoded from the server's ModdedNetworkPayload,
            // not configureMockConnection or a locally invented channel map.
            // Mirrors pinned ClientNetworkRegistry.configureNeoForgeConnection.
            ChannelAttributes.setPayloadSetup(c.client, setup);
            ChannelAttributes.setConnectionType(c.client, connectionType);
            NetworkFilters.injectIfNecessary(c.client);
            Set<Identifier> listening = new LinkedHashSet<>(NetworkRegistry.getInitialListeningChannels(flow()));
            listening.addAll(setup.getChannels(ConnectionProtocol.CONFIGURATION).keySet());
            send(new MinecraftRegisterPayload(listening));
        }
        @Override public void handlePing(ClientboundPingPacket packet) {
            if (packet.getId() == WITNESS_PING) c.witnessReceived = true;
            else send(new ServerboundPongPacket(packet.getId()));
        }
        @Override public void handleKeepAlive(ClientboundKeepAlivePacket packet) { send(new ServerboundKeepAlivePacket(packet.getId())); }
        @Override public void handleRequestCookie(ClientboundCookieRequestPacket packet) { send(new ServerboundCookieResponsePacket(packet.key(), null)); }
        @Override public void handleDisconnect(ClientboundDisconnectPacket packet) { c.disconnected(packet.reason()); c.client.disconnect(packet.reason()); }
        @Override public void handleSelectKnownPacks(ClientboundSelectKnownPacks packet) { send(new ServerboundSelectKnownPacks(List.of())); }
        @Override public void handleConfigurationFinished(ClientboundFinishConfigurationPacket packet) { c.finishedConfiguration = true; c.fail("QA witness failed to block JOIN/PLAY"); }
        @Override public void handleCodeOfConduct(ClientboundCodeOfConductPacket packet) { c.fail("Unexpected code-of-conduct task in isolated QA"); }
        @Override public void handleResourcePackPush(ClientboundResourcePackPushPacket packet) { c.fail("Unexpected resource-pack task in isolated QA"); }
        @Override public void handleTransfer(ClientboundTransferPacket packet) { c.fail("TCP QA never follows server transfers"); }
        @Override public void handleShowDialog(ClientboundShowDialogPacket packet) { c.fail("Unexpected dialog in isolated QA"); }
        // Decoded configuration data is intentionally discarded. This is not a
        // graphical client, registry installation, or post-configuration PLAY test.
        @Override public void handleRegistryData(ClientboundRegistryDataPacket packet) {}
        @Override public void handleUpdateTags(ClientboundUpdateTagsPacket packet) {}
        @Override public void handleEnabledFeatures(ClientboundUpdateEnabledFeaturesPacket packet) {}
        @Override public void handleResetChat(ClientboundResetChatPacket packet) {}
        @Override public void handleResourcePackPop(ClientboundResourcePackPopPacket packet) {}
        @Override public void handleStoreCookie(ClientboundStoreCookiePacket packet) {}
        @Override public void handleCustomReportDetails(ClientboundCustomReportDetailsPacket packet) {}
        @Override public void handleServerLinks(ClientboundServerLinksPacket packet) {}
        @Override public void handleClearDialog(ClientboundClearDialogPacket packet) {}
    }

    /** Physical-client-free context backed by this case's real socket/listener. */
    private record HeadlessPayloadContext(ConfigurationClient listener) implements IPayloadContext {
        @Override public Player player() { throw new UnsupportedOperationException("No player exists during configuration"); }
        @Override public PacketFlow flow() { return PacketFlow.CLIENTBOUND; }
        @Override public void handle(CustomPacketPayload payload) { handle(new ClientboundCustomPayloadPacket(payload)); }
        @Override public void finishCurrentTask(ConfigurationTask.Type type) {
            throw new UnsupportedOperationException("A client cannot finish a server configuration task locally");
        }
        @Override public CompletableFuture<Void> enqueueWork(Runnable task) {
            return enqueueWork(() -> { task.run(); return null; });
        }
        @Override public <T> CompletableFuture<T> enqueueWork(Supplier<T> task) {
            PacketProcessor processor = listener.getPacketProcessor();
            CompletableFuture<T> work;
            if (processor.isSameThread()) {
                try { work = CompletableFuture.completedFuture(task.get()); }
                catch (Throwable failure) { work = CompletableFuture.failedFuture(failure); }
            } else {
                work = CompletableFuture.supplyAsync(task, processor::scheduleIfPossible);
            }
            // Never swallow async QA failures behind a later timeout.
            return work.whenComplete((value, failure) -> { if (failure != null) listener.c.failure = failure; });
        }
    }

    /** Reuses only common registered handlers (enum/flags/split), not client GUI dispatch. */
    private static final class CommonPayloadHandlers extends NetworkRegistry {
        @SuppressWarnings("unchecked")
        static void handle(CustomPacketPayload payload, HeadlessPayloadContext context) {
            IPayloadHandler<CustomPacketPayload> handler = (IPayloadHandler<CustomPacketPayload>)
                    CLIENTBOUND_HANDLERS.get(ConnectionProtocol.CONFIGURATION).get(payload.type().id());
            check(handler != null, "No physical-client-free registered handler for " + payload.type().id());
            handler.handle(payload, context);
        }
    }
}
