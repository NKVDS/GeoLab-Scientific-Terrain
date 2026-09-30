package com.geolab.worldgen.height;

import com.geolab.GeoLab;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.configuration.ICustomConfigurationTask;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.minecraft.resources.Identifier;

/**
 * NeoForge configuration task and payload handlers for the explicit offer/ack
 * exchange. Parent integration registers this task and both payload handlers
 * on the configuration phase; no ordinary connection is required to use it.
 */
public final class TallTransportConfigurationTask implements ICustomConfigurationTask {
    public static final Type TYPE = new Type(Identifier.fromNamespaceAndPath("geolab", "tall_transport"));
    private static final Map<Connection, TallWorldHandshake> LOCAL_CLAIMS = new ConcurrentHashMap<>();
    private static final Map<Connection, ScheduledFuture<?>> DEADLINES = new ConcurrentHashMap<>();
    private static final long ACK_TIMEOUT_MILLIS = 10_000L;

    private static boolean traceEnabled() {
        return Boolean.getBoolean("geolab.tallHandshakeTrace");
    }

    private static String handshakeSummary(TallWorldHandshake handshake) {
        return handshake == null ? "null"
                : "protocol=" + handshake.protocolVersion() + " fingerprint=" + handshake.recipeFingerprint();
    }

    private final Connection connection;
    private final TallWorldHandshake local;

    public TallTransportConfigurationTask(Connection connection, TallWorldHandshake local) {
        if (connection == null || local == null) throw new NullPointerException();
        this.connection = connection;
        this.local = local;
    }

    /** Parent calls this for a client connection before configuration payloads arrive. */
    public static void registerLocalClaim(Connection connection, TallWorldHandshake local) {
        if (connection == null || local == null) throw new NullPointerException();
        LOCAL_CLAIMS.put(connection, local);
    }

    public static void forget(Connection connection) {
        LOCAL_CLAIMS.remove(connection);
        cancelDeadline(connection);
        TallWorldTransportConnectionState.forget(connection);
    }

    @Override
    public Type type() { return TYPE; }

    @Override
    public void run(Consumer<CustomPacketPayload> sender) {
        TallWorldTransportConnectionState.begin(connection, local);
        scheduleDeadline(connection);
        if (traceEnabled()) {
            GeoLab.LOGGER.info("GEOLAB_TALL_HANDSHAKE_SERVER_OFFER connection={} phase={} {}",
                    connection, TallWorldTransportConnectionState.phase(connection), handshakeSummary(local));
        }
        sender.accept(new TallTransportCapabilityPayload(local, false));
    }

    /** Server-side handler for the client's acknowledgement. */
    public static void handleServer(TallTransportCapabilityPayload payload, IPayloadContext context) {
        Connection connection = context.connection();
        if (traceEnabled()) {
            GeoLab.LOGGER.info("GEOLAB_TALL_HANDSHAKE_SERVER_HANDLER connection={} protocol={} flow={} ack={} {}",
                    connection, context.protocol(), context.flow(), payload.acknowledgement(),
                    handshakeSummary(payload.handshake()));
        }
        if (context.protocol() != ConnectionProtocol.CONFIGURATION || context.flow() != PacketFlow.SERVERBOUND) {
            context.disconnect(net.minecraft.network.chat.Component.literal("Scientific transport capability arrived outside configuration"));
            return;
        }
        if (!payload.acknowledgement()) {
            context.disconnect(net.minecraft.network.chat.Component.literal("Scientific transport offer expected an acknowledgement"));
            return;
        }
        try {
            // The server task's local offer was installed by its constructor.
            TallWorldTransportConnectionState.complete(connection, payload.handshake());
            cancelDeadline(connection);
            if (traceEnabled()) {
                GeoLab.LOGGER.info("GEOLAB_TALL_HANDSHAKE_SERVER_ACK_ACCEPTED connection={} phase={} {}",
                        connection, TallWorldTransportConnectionState.phase(connection),
                        handshakeSummary(payload.handshake()));
            }
            context.finishCurrentTask(TYPE);
            if (traceEnabled()) {
                GeoLab.LOGGER.info("GEOLAB_TALL_HANDSHAKE_SERVER_TASK_FINISHED connection={} phase={}",
                        connection, TallWorldTransportConnectionState.phase(connection));
            }
        } catch (IllegalStateException mismatch) {
            cancelDeadline(connection);
            if (traceEnabled()) {
                GeoLab.LOGGER.warn("GEOLAB_TALL_HANDSHAKE_SERVER_REJECTED connection={} phase={} reason={}",
                        connection, TallWorldTransportConnectionState.phase(connection), mismatch.getMessage());
            }
            context.disconnect(net.minecraft.network.chat.Component.literal(mismatch.getMessage()));
        }
    }

    /** Client-side handler for the server's offer. */
    public static void handleClient(TallTransportCapabilityPayload payload, IPayloadContext context) {
        Connection connection = context.connection();
        if (traceEnabled()) {
            GeoLab.LOGGER.info("GEOLAB_TALL_HANDSHAKE_CLIENT_HANDLER connection={} protocol={} flow={} ack={} {}",
                    connection, context.protocol(), context.flow(), payload.acknowledgement(),
                    handshakeSummary(payload.handshake()));
        }
        if (context.protocol() != ConnectionProtocol.CONFIGURATION || context.flow() != PacketFlow.CLIENTBOUND) {
            context.disconnect(net.minecraft.network.chat.Component.literal("Scientific transport capability arrived outside configuration"));
            return;
        }
        if (payload.acknowledgement()) {
            context.disconnect(net.minecraft.network.chat.Component.literal("Scientific transport acknowledgement loop"));
            return;
        }
        // A client may join an existing scientific server without a local save;
        // validate against the canonical supported recipe instead. A locally
        // supplied claim, when present, must still match that canonical claim.
        TallWorldHandshake local = TallWorldHandshake.forSpec(TallWorldSpec.scientificBareRock());
        TallWorldHandshake configured = LOCAL_CLAIMS.get(connection);
        if (traceEnabled()) {
            GeoLab.LOGGER.info("GEOLAB_TALL_HANDSHAKE_CLIENT_VALIDATING connection={} configured={} expected={} offer={}",
                    connection, handshakeSummary(configured), handshakeSummary(local), handshakeSummary(payload.handshake()));
        }
        if (configured != null && !configured.accepts(local)) {
            context.disconnect(net.minecraft.network.chat.Component.literal("Client scientific recipe is unsupported"));
            return;
        }
        try {
            TallWorldTransportConnectionState.begin(connection, local);
            TallWorldTransportConnectionState.complete(connection, payload.handshake());
            cancelDeadline(connection);
            if (traceEnabled()) {
                GeoLab.LOGGER.info("GEOLAB_TALL_HANDSHAKE_CLIENT_VALIDATED connection={} phase={} offer={}",
                        connection, TallWorldTransportConnectionState.phase(connection),
                        handshakeSummary(payload.handshake()));
            }
            context.reply(new TallTransportCapabilityPayload(local, true));
            if (traceEnabled()) {
                GeoLab.LOGGER.info("GEOLAB_TALL_HANDSHAKE_CLIENT_REPLY_SENT connection={} phase={} ack=true {}",
                        connection, TallWorldTransportConnectionState.phase(connection), handshakeSummary(local));
            }
        } catch (IllegalStateException mismatch) {
            cancelDeadline(connection);
            if (traceEnabled()) {
                GeoLab.LOGGER.warn("GEOLAB_TALL_HANDSHAKE_CLIENT_REJECTED connection={} phase={} reason={}",
                        connection, TallWorldTransportConnectionState.phase(connection), mismatch.getMessage());
            }
            context.disconnect(net.minecraft.network.chat.Component.literal(mismatch.getMessage()));
        }
    }

    /** Parent hook for the server configuration event. */
    public static TallTransportConfigurationTask taskFor(Connection connection) {
        TallWorldHandshake local = LOCAL_CLAIMS.get(connection);
        if (local == null) throw new IllegalStateException("No scientific transport claim for connection");
        return new TallTransportConfigurationTask(connection, local);
    }

    private static void scheduleDeadline(Connection connection) {
        cancelDeadline(connection);
        ScheduledFuture<?> deadline = connection.channel().eventLoop().schedule(() -> {
            if (TallWorldTransportConnectionState.phase(connection) == TallWorldTransportConnectionState.Phase.OFFERED) {
                connection.disconnect(net.minecraft.network.chat.Component.literal(
                        "Scientific transport capability acknowledgement timed out"));
            }
        }, ACK_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
        DEADLINES.put(connection, deadline);
    }

    private static void cancelDeadline(Connection connection) {
        ScheduledFuture<?> deadline = DEADLINES.remove(connection);
        if (deadline != null) deadline.cancel(false);
    }
}
