package com.geolab.worldgen.height;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import io.netty.channel.Channel;
import io.netty.util.AttributeKey;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;

/**
 * Connection-owned negotiation state for scientific transport.
 *
 * <p>The map is weak because a state must not keep a disconnected Minecraft
 * {@link Connection} alive. A scientific packet is only allowed after both
 * local and peer handshake claims agree; rejected or half-negotiated peers do
 * not silently fall back to vanilla transport.</p>
 */
public final class TallWorldTransportConnectionState {
    public enum Phase { OFFERED, AGREED, REJECTED }

    private static final Map<Connection, State> STATES =
            Collections.synchronizedMap(new WeakHashMap<>());
    public static final AttributeKey<Connection> CHANNEL_CONNECTION =
            AttributeKey.valueOf("geolab:tall_transport_connection");

    private TallWorldTransportConnectionState() {}

    public static void begin(Connection connection, TallWorldHandshake local) {
        requireConnection(connection);
        requireHandshake(local);
        synchronized (STATES) {
            State previous = STATES.get(connection);
            if (previous != null) {
                throw new IllegalStateException("Scientific transport negotiation already started: " + previous.phase());
            }
            STATES.put(connection, new State(local, Phase.OFFERED));
        }
    }

    public static void complete(Connection connection, TallWorldHandshake peer) {
        requireConnection(connection);
        requireHandshake(peer);
        synchronized (STATES) {
            State current = STATES.get(connection);
            if (current == null) throw new IllegalStateException("Scientific transport offer is missing");
            if (current.phase() != Phase.OFFERED) {
                throw new IllegalStateException("Scientific transport negotiation is already " + current.phase());
            }
            if (!current.local().accepts(peer)) {
                STATES.put(connection, new State(current.local(), Phase.REJECTED));
                throw new IllegalStateException("Scientific transport capability mismatch; connection rejected");
            }
            STATES.put(connection, new State(current.local(), Phase.AGREED));
        }
    }

    /** Convenience for deterministic tests and in-process connections. */
    public static void negotiate(Connection connection, TallWorldHandshake local, TallWorldHandshake peer) {
        begin(connection, local);
        complete(connection, peer);
    }

    public static Phase phase(Connection connection) {
        synchronized (STATES) {
            State state = STATES.get(connection);
            return state == null ? null : state.phase();
        }
    }

    public static boolean scientific(Connection connection) {
        synchronized (STATES) {
            State state = STATES.get(connection);
            return state != null && state.phase() == Phase.AGREED;
        }
    }

    public static void requireScientific(Connection connection) {
        synchronized (STATES) {
            State state = STATES.get(connection);
            if (state == null || state.phase() != Phase.AGREED) {
                throw new IllegalStateException("Scientific transport requires an agreed connection handshake");
            }
        }
    }

    /** Run a real packet codec/handler under the connection's negotiated position width. */
    public static <T> T withPacketDecode(Connection connection, Supplier<T> decoder) {
        return withPacket(connection, decoder);
    }

    /** Run a real packet codec/handler under the connection's negotiated position width. */
    public static <T> T withPacketEncode(Connection connection, Supplier<T> encoder) {
        return withPacket(connection, encoder);
    }

    public static void withPacketDecode(Connection connection, Runnable decoder) {
        withPacket(connection, decoder);
    }

    public static void withPacketEncode(Connection connection, Runnable encoder) {
        withPacket(connection, encoder);
    }

    /** Handshake packets are deliberately ordinary-width and may run before agreement. */
    public static <T> T withHandshakeDecode(Connection connection, Supplier<T> decoder) {
        requireConnection(connection);
        requireAction(decoder);
        return TallWorldTransportScope.withOrdinary(decoder);
    }

    /** Handshake packets are deliberately ordinary-width and may run before agreement. */
    public static <T> T withHandshakeEncode(Connection connection, Supplier<T> encoder) {
        requireConnection(connection);
        requireAction(encoder);
        return TallWorldTransportScope.withOrdinary(encoder);
    }

    public static void withHandshakeDecode(Connection connection, Runnable decoder) {
        requireConnection(connection);
        requireAction(decoder);
        TallWorldTransportScope.withOrdinary(decoder);
    }

    public static void withHandshakeEncode(Connection connection, Runnable encoder) {
        requireConnection(connection);
        requireAction(encoder);
        TallWorldTransportScope.withOrdinary(encoder);
    }

    /**
     * Explicit fail-closed admission check for a high scientific world. This
     * must be called before selecting a tall dimension; no vanilla fallback is
     * valid when the peer rejected or never completed the capability offer.
     */
    public static void requireScientificWorld(Connection connection) {
        requireScientific(connection);
    }

    /**
     * Ordinary connections execute without a scope; agreed connections execute
     * with the lossless scope. A rejected or half-negotiated connection fails
     * before any packet bytes are read or written.
     */
    public static <T> T withPacket(Connection connection, Supplier<T> action) {
        requireConnection(connection);
        requireAction(action);
        ensureUsable(connection);
        if (!scientific(connection)) return TallWorldTransportScope.withOrdinary(action);
        return TallWorldTransportScope.withScientific(action);
    }

    public static void withPacket(Connection connection, Runnable action) {
        requireConnection(connection);
        requireAction(action);
        ensureUsable(connection);
        if (!scientific(connection)) TallWorldTransportScope.withOrdinary(action);
        else TallWorldTransportScope.withScientific(action);
    }

    /** Remove state when the channel is closed; subsequent high-world use fails closed. */
    public static void forget(Connection connection) {
        if (connection != null) STATES.remove(connection);
    }

    /** Called by the Connection lifecycle mixin before packet codecs run. */
    public static void bind(Channel channel, Connection connection) {
        if (channel == null || connection == null) throw new NullPointerException();
        channel.attr(CHANNEL_CONNECTION).set(connection);
    }

    /** Called by the Connection lifecycle mixin on channel close. */
    public static void unbind(Channel channel, Connection connection) {
        if (channel != null) channel.attr(CHANNEL_CONNECTION).remove();
        forget(connection);
    }

    public static Connection connection(Channel channel) {
        return channel == null ? null : channel.attr(CHANNEL_CONNECTION).get();
    }

    @FunctionalInterface
    public interface CheckedAction { void run() throws Exception; }

    public static void withPacketEncodeChecked(Connection connection, CheckedAction action) throws Exception {
        requireConnection(connection);
        requireAction(action);
        ensureUsable(connection);
        if (!scientific(connection)) {
            try (TallWorldTransportScope.Scope ignored = TallWorldTransportScope.enterOrdinary()) {
                action.run();
            }
        } else {
            try (TallWorldTransportScope.Scope ignored = TallWorldTransportScope.enterScientific()) {
                action.run();
            }
        }
    }

    public static void withPacketDecodeChecked(Connection connection, CheckedAction action) throws Exception {
        withPacketEncodeChecked(connection, action);
    }

    /** Codec entry point that keeps configuration/login/control traffic ordinary. */
    public static void withPacketEncodeChecked(Connection connection, ConnectionProtocol protocol,
                                               CheckedAction action) throws Exception {
        requireConnection(connection);
        requireAction(action);
        if (protocol == null) throw new NullPointerException("protocol");
        Phase phase = phase(connection);
        if (protocol.isPlay()) {
            // Connections with no scientific offer are ordinary vanilla peers.
            // Once an offer exists, however, PLAY is fail-closed until the
            // capability exchange agrees; there is no silent fallback.
            if (phase == Phase.OFFERED || phase == Phase.REJECTED) {
                throw new IllegalStateException("PLAY transport requires an agreed scientific capability handshake");
            }
            if (phase == Phase.AGREED) {
                try (TallWorldTransportScope.Scope ignored = TallWorldTransportScope.enterScientific()) {
                    action.run();
                }
                return;
            }
            try (TallWorldTransportScope.Scope ignored = TallWorldTransportScope.enterOrdinary()) {
                action.run();
            }
            return;
        }
        // CONFIGURATION, LOGIN, STATUS and HANDSHAKING never use the 12-byte
        // position representation, including on an agreed connection.
        try (TallWorldTransportScope.Scope ignored = TallWorldTransportScope.enterOrdinary()) {
            action.run();
        }
    }

    public static void withPacketDecodeChecked(Connection connection, ConnectionProtocol protocol,
                                               CheckedAction action) throws Exception {
        withPacketEncodeChecked(connection, protocol, action);
    }


    private static void ensureUsable(Connection connection) {
        Phase phase = phase(connection);
        if (phase == Phase.OFFERED || phase == Phase.REJECTED)
            throw new IllegalStateException("Packet transport requires a completed scientific handshake");
    }

    /** True only when this connection has explicitly completed the claim exchange. */
    public static boolean isNegotiated(Connection connection) {
        return scientific(connection);
    }

    private static void requireConnection(Connection connection) {
        if (connection == null) throw new NullPointerException("connection");
    }

    private static void requireHandshake(TallWorldHandshake handshake) {
        if (handshake == null) throw new NullPointerException("handshake");
    }

    private static void requireAction(Object action) {
        if (action == null) throw new NullPointerException("action");
    }

    private record State(TallWorldHandshake local, Phase phase) {}
}
