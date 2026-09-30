package com.geolab.qa.tall;

import com.geolab.worldgen.height.TallWorldHandshake;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.TallWorldTransportConnectionState;
import com.geolab.worldgen.height.TallWorldTransportScope;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.HandlerNames;
import net.minecraft.network.PacketDecoder;
import net.minecraft.network.PacketEncoder;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.PacketType;
import net.minecraft.network.protocol.ProtocolInfoBuilder;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.CommonPacketTypes;
import net.minecraft.network.protocol.game.GamePacketTypes;
import net.minecraft.network.protocol.game.ServerGamePacketListener;
import net.minecraft.network.protocol.game.ServerboundConfigurationAcknowledgedPacket;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.filters.GenericPacketSplitter;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.payload.SplitPacketPayload;

/** Real transformed NeoForge splitter + native packet codecs; not a socket/login test. */
final class TallSplitPacketProbe {
    private static int assertions;
    private static final PacketType<Fixture> TYPE = new PacketType<>(PacketFlow.SERVERBOUND,
            Identifier.fromNamespaceAndPath("geolab_tall_qa", "split_position"));
    private static final StreamCodec<FriendlyByteBuf, Fixture> CODEC = new StreamCodec<>() {
        public Fixture decode(FriendlyByteBuf input) {
            return new Fixture(input.readBlockPos(), input.readByteArray(5 * 1024 * 1024));
        }
        public void encode(FriendlyByteBuf output, Fixture fixture) {
            output.writeBlockPos(fixture.position());
            output.writeByteArray(fixture.bytes());
        }
    };
    private record Fixture(BlockPos position, byte[] bytes) implements Packet<ServerGamePacketListener> {
        public PacketType<Fixture> type() { return TYPE; }
        public void handle(ServerGamePacketListener listener) { throw new UnsupportedOperationException("QA codec only"); }
    }

    static int run() throws Exception {
        assertions = 0;
        ProtocolInfo<ServerGamePacketListener> protocol = ProtocolInfoBuilder
                .<ServerGamePacketListener, FriendlyByteBuf>serverboundProtocol(ConnectionProtocol.PLAY, builder -> builder
                    .addPacket(TYPE, CODEC)
                    .addPacket(CommonPacketTypes.SERVERBOUND_CUSTOM_PAYLOAD, ServerboundCustomPayloadPacket.STREAM_CODEC)
                    .addPacket(GamePacketTypes.SERVERBOUND_CONFIGURATION_ACKNOWLEDGED,
                            ServerboundConfigurationAcknowledgedPacket.STREAM_CODEC))
                .bind(FriendlyByteBuf::new);
        exercise(protocol, false, new BlockPos(29_999_984, 64, -29_999_984));
        exercise(protocol, true, new BlockPos(29_999_984, 6143, -29_999_984));
        rejectMissingFirst(protocol);
        rejectTinyFragmentFlood(protocol);
        rejectCumulativePayloadOverflow(protocol);
        rejectTrailingBytes(protocol);
        rejectTerminalControlPacket(protocol);
        check(!TallWorldTransportScope.scientific(), "splitter scope restored");
        com.geolab.GeoLab.LOGGER.info("GEOLAB_TALL_SPLIT_PACKET_PROBE_OK assertions={} scope=native_splitter_embedded_no_socket", assertions);
        return assertions;
    }

    private static void exercise(ProtocolInfo<ServerGamePacketListener> protocol, boolean scientific, BlockPos position)
            throws Exception {
        byte[] bytes = new byte[2_200_013];
        for (int i = 0; i < bytes.length; i++) bytes[i] = (byte) (i * 31 + (i >>> 7));
        Fixture fixture = new Fixture(position, bytes);
        Connection sender = new Connection(PacketFlow.CLIENTBOUND);
        Connection receiver = new Connection(PacketFlow.SERVERBOUND) {
            @Override public ProtocolInfo<?> getInboundProtocol() { return protocol; }
        };
        if (scientific) {
            var claim = TallWorldHandshake.forSpec(TallWorldSpec.scientificBareRock());
            TallWorldTransportConnectionState.negotiate(sender, claim, claim);
            TallWorldTransportConnectionState.negotiate(receiver, claim, claim);
        }
        GenericPacketSplitter receiveSplitter = new GenericPacketSplitter();
        EmbeddedChannel encode = new EmbeddedChannel();
        encode.pipeline().addLast(HandlerNames.ENCODER, new PacketEncoder<>(protocol));
        encode.pipeline().addLast(GenericPacketSplitter.CHANNEL_HANDLER_NAME, new GenericPacketSplitter());
        EmbeddedChannel decode = new EmbeddedChannel(new PacketDecoder<>(protocol));
        TallWorldTransportConnectionState.bind(encode, sender);
        TallWorldTransportConnectionState.bind(decode, receiver);
        AtomicReference<Fixture> received = new AtomicReference<>();
        IPayloadContext context = (IPayloadContext) Proxy.newProxyInstance(IPayloadContext.class.getClassLoader(),
                new Class<?>[]{IPayloadContext.class}, (proxy, method, arguments) -> switch (method.getName()) {
                    case "connection" -> receiver;
                    case "protocol" -> ConnectionProtocol.PLAY;
                    case "handle" -> { received.set((Fixture) arguments[0]); yield null; }
                    case "enqueueWork" -> {
                        if (arguments[0] instanceof Runnable task) { task.run(); yield CompletableFuture.completedFuture(null); }
                        yield CompletableFuture.completedFuture(((Supplier<?>) arguments[0]).get());
                    }
                    case "toString" -> "QA splitter payload context";
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        Method receive = GenericPacketSplitter.class.getDeclaredMethod("receivedPacket", SplitPacketPayload.class, IPayloadContext.class);
        receive.setAccessible(true);
        try {
            check(encode.writeOutbound(fixture), "splitter produced bytes");
            int fragments = 0;
            int contentBytes = 0;
            ByteBuf frame;
            while ((frame = encode.readOutbound()) != null) {
                check(decode.writeInbound(frame), "fragment decoded by native PacketDecoder");
                ServerboundCustomPayloadPacket part = decode.readInbound();
                check(part.payload() instanceof SplitPacketPayload, "splitter emitted NeoForge fragment");
                contentBytes += ((SplitPacketPayload) part.payload()).payload().length - 1;
                try { receive.invoke(receiveSplitter, part.payload(), context); }
                catch (InvocationTargetException failure) { throw new IllegalStateException("split reassembly failed", failure.getCause()); }
                fragments++;
            }
            check(fragments >= 2, "fixture traversed split branch");
            if (scientific) check(contentBytes == 1 + 12 + net.minecraft.network.VarInt.getByteSize(bytes.length) + bytes.length,
                    "scientific split payload excludes backing-array padding");
            Fixture result = received.get();
            check(result != null && result.position().equals(position), "full XYZ preserved across splitter science=" + scientific);
            check(Arrays.equals(result.bytes(), bytes), "reassembled bytes match exactly");
        } finally {
            decode.pipeline().remove(PacketDecoder.class);
            encode.finishAndReleaseAll();
            decode.finishAndReleaseAll();
            TallWorldTransportConnectionState.unbind(encode, sender);
            TallWorldTransportConnectionState.unbind(decode, receiver);
            TallWorldTransportConnectionState.forget(sender);
            TallWorldTransportConnectionState.forget(receiver);
        }
    }

    private static void rejectMissingFirst(ProtocolInfo<ServerGamePacketListener> protocol) throws Exception {
        try (GuardedReceiver receiver = new GuardedReceiver(protocol)) {
            receiver.expectRejected(() -> receiver.receive(fragment(2, new byte[]{0})),
                    "missing first fragment");
        }
    }

    private static void rejectTinyFragmentFlood(ProtocolInfo<ServerGamePacketListener> protocol) throws Exception {
        try (GuardedReceiver receiver = new GuardedReceiver(protocol)) {
            SplitPacketPayload first = fragment(1, new byte[]{0});
            SplitPacketPayload continuation = fragment(0, new byte[]{0});
            receiver.expectAccepted(() -> {
                receiver.receive(first);
                for (int i = 1; i < 1024; i++) receiver.receive(continuation);
            }, "1024 one-byte fragments are the inclusive fragment boundary");
            check(receiver.bufferCount() == 1024, "tiny fragments actually reached native receive buffers");
            check(receiver.fragmentCount() == 1024 && receiver.accumulatedBytes() == 1024,
                    "fragment and byte counters track tiny native buffers");
            receiver.expectRejected(() -> receiver.receive(continuation), "too many fragments");
        }
    }

    private static void rejectCumulativePayloadOverflow(ProtocolInfo<ServerGamePacketListener> protocol)
            throws Exception {
        try (GuardedReceiver receiver = new GuardedReceiver(protocol)) {
            // Realistic sub-2MiB individual fragments: rejection must depend on
            // their accumulated native buffer size, not one oversized fragment.
            SplitPacketPayload first = fragment(1, new byte[1024 * 1024]);
            SplitPacketPayload continuation = fragment(0, new byte[1024 * 1024]);
            receiver.expectAccepted(() -> {
                receiver.receive(first);
                for (int i = 1; i < 8; i++) receiver.receive(continuation);
            }, "exactly eight MiB remains the inclusive reassembly boundary");
            check(receiver.bufferCount() == 8 && receiver.accumulatedBytes() == 8L * 1024 * 1024,
                    "eight MiB is retained by the native partial-frame buffers");
            receiver.expectRejected(() -> receiver.receive(fragment(0, new byte[]{0})),
                    "exceeds 8 MiB reassembly bound");
        }
    }

    private static void rejectTrailingBytes(ProtocolInfo<ServerGamePacketListener> protocol) throws Exception {
        try (GuardedReceiver receiver = new GuardedReceiver(protocol)) {
            byte[] encoded = encodeScientific(protocol, receiver.connection,
                    new Fixture(new BlockPos(-17, 6143, 31), new byte[]{3, 1, 4, 1, 5}));
            byte[] withTrailing = Arrays.copyOf(encoded, encoded.length + 1);
            withTrailing[encoded.length] = (byte) 0xA5;
            receiver.expectAccepted(() -> receiver.receive(fragment(1, encoded)),
                    "valid fixture prefix was accepted before trailing final fragment");
            receiver.expectRejected(() -> receiver.receive(fragment(2,
                    Arrays.copyOfRange(withTrailing, encoded.length, withTrailing.length))), "trailing bytes");
        }
    }

    private static void rejectTerminalControlPacket(ProtocolInfo<ServerGamePacketListener> protocol)
            throws Exception {
        try (GuardedReceiver receiver = new GuardedReceiver(protocol)) {
            byte[] encoded = encodeScientific(protocol, receiver.connection,
                    ServerboundConfigurationAcknowledgedPacket.INSTANCE);
            check(encoded.length == 1 && (encoded[0] & 0x80) == 0,
                    "native terminal control packet contains only its small fixture protocol id");
            // The real native packet has no body. Its accepted, noncanonical
            // two-byte VarInt lets each split fragment contain one byte; this
            // avoids testing only the min-fragment or trailing-byte rejection.
            byte[] splitEncoding = {(byte) (encoded[0] | 0x80), 0};
            FriendlyByteBuf direct = new FriendlyByteBuf(Unpooled.wrappedBuffer(splitEncoding));
            try {
                TallWorldTransportConnectionState.withPacketDecodeChecked(receiver.connection,
                        ConnectionProtocol.PLAY, () -> {
                            Packet<?> decoded = protocol.codec().decode(direct);
                            check(decoded == ServerboundConfigurationAcknowledgedPacket.INSTANCE
                                            && decoded.isTerminal() && !direct.isReadable(),
                                    "native codec independently accepts and fully consumes terminal test bytes");
                        });
            } finally {
                direct.release();
            }
            receiver.expectAccepted(() -> receiver.receive(fragment(1, new byte[]{splitEncoding[0]})),
                    "terminal packet first byte retained without decoding");
            receiver.expectRejected(() -> receiver.receive(fragment(2, new byte[]{splitEncoding[1]})),
                    "cannot change connection protocol");
        }
    }

    private static byte[] encodeScientific(ProtocolInfo<ServerGamePacketListener> protocol,
                                          Connection connection, Packet<? super ServerGamePacketListener> packet)
            throws Exception {
        FriendlyByteBuf output = new FriendlyByteBuf(Unpooled.buffer());
        try {
            TallWorldTransportConnectionState.withPacketEncodeChecked(connection, ConnectionProtocol.PLAY,
                    () -> protocol.codec().encode(output, packet));
            byte[] bytes = new byte[output.readableBytes()];
            output.getBytes(output.readerIndex(), bytes);
            return bytes;
        } finally {
            output.release();
        }
    }

    private static SplitPacketPayload fragment(int state, byte[] content) {
        byte[] bytes = new byte[content.length + 1];
        bytes[0] = (byte) state;
        System.arraycopy(content, 0, bytes, 1, content.length);
        return new SplitPacketPayload(bytes);
    }

    /**
     * Actual transformed receive method behind a deliberately swallowing async
     * future, matching the failure behavior of NeoForge's main-thread guard.
     * Disconnect is observed as an explicit context call, not a socket closure.
     */
    private static final class GuardedReceiver implements AutoCloseable {
        private final GenericPacketSplitter splitter = new GenericPacketSplitter();
        private final Connection connection;
        private final IPayloadContext context;
        private final Method receive;
        private final Field buffers;
        private final Field fragmentCount;
        private final Field accumulatedBytes;
        private final ExecutorService executor = Executors.newSingleThreadExecutor();
        private final AtomicInteger disconnects = new AtomicInteger();
        private final AtomicInteger handled = new AtomicInteger();
        private final AtomicReference<Throwable> swallowed = new AtomicReference<>();
        private final AtomicBoolean scopeAfterAction = new AtomicBoolean();

        GuardedReceiver(ProtocolInfo<ServerGamePacketListener> protocol) throws ReflectiveOperationException {
            connection = new Connection(PacketFlow.SERVERBOUND) {
                @Override public ProtocolInfo<?> getInboundProtocol() { return protocol; }
            };
            receive = GenericPacketSplitter.class.getDeclaredMethod("receivedPacket",
                    SplitPacketPayload.class, IPayloadContext.class);
            receive.setAccessible(true);
            buffers = readableField("receivedBuffers");
            fragmentCount = readableField("geolab$fragmentCount");
            accumulatedBytes = readableField("geolab$accumulatedBytes");
            context = (IPayloadContext) Proxy.newProxyInstance(IPayloadContext.class.getClassLoader(),
                    new Class<?>[]{IPayloadContext.class}, (proxy, method, arguments) -> switch (method.getName()) {
                        case "connection" -> connection;
                        case "protocol" -> ConnectionProtocol.PLAY;
                        case "disconnect" -> { disconnects.incrementAndGet(); yield null; }
                        case "handle" -> { handled.incrementAndGet(); yield null; }
                        case "enqueueWork" -> {
                            // Already running on this test's one main-executor thread.
                            if (arguments[0] instanceof Runnable task) {
                                task.run();
                                yield CompletableFuture.completedFuture(null);
                            }
                            yield CompletableFuture.completedFuture(((Supplier<?>) arguments[0]).get());
                        }
                        case "toString" -> "QA guarded scientific splitter context";
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
            var claim = TallWorldHandshake.forSpec(TallWorldSpec.scientificBareRock());
            TallWorldTransportConnectionState.negotiate(connection, claim, claim);
        }

        private static Field readableField(String name) throws ReflectiveOperationException {
            Field field = GenericPacketSplitter.class.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        }

        private void receive(SplitPacketPayload payload) {
            try {
                receive.invoke(splitter, payload, context);
            } catch (InvocationTargetException failure) {
                Throwable cause = failure.getCause();
                if (cause instanceof RuntimeException runtime) throw runtime;
                if (cause instanceof Error error) throw error;
                throw new IllegalStateException("Native split receive threw checked exception", cause);
            } catch (IllegalAccessException impossible) {
                throw new AssertionError(impossible);
            }
        }

        private CompletableFuture<Void> runGuarded(Runnable action) throws Exception {
            swallowed.set(null);
            CompletableFuture<Void> future = CompletableFuture.runAsync(() -> {
                try { action.run(); }
                finally { scopeAfterAction.set(TallWorldTransportScope.scientific()); }
            }, executor).exceptionally(failure -> {
                swallowed.set(failure.getCause() == null ? failure : failure.getCause());
                return null; // Exactly why explicit disconnect must be verified.
            });
            future.get(20, TimeUnit.SECONDS);
            return future;
        }

        private void expectAccepted(Runnable action, String label) throws Exception {
            runGuarded(action);
            check(swallowed.get() == null && disconnects.get() == 0, label);
            check(!scopeAfterAction.get(), label + ": executor transport scope restored");
        }

        private void expectRejected(Runnable action, String expectedMessage) throws Exception {
            CompletableFuture<Void> guarded = runGuarded(action);
            Throwable failure = swallowed.get();
            check(guarded.isDone() && !guarded.isCompletedExceptionally(),
                    "async guard swallowed failure without surfacing an exceptional future");
            check(failure instanceof IllegalStateException && failure.getMessage().contains(expectedMessage),
                    "production validator rejected the intended case: " + expectedMessage);
            check(disconnects.get() == 1, "explicit disconnect despite swallowed failure: " + expectedMessage);
            check(bufferCount() == 0, "native receive buffers cleared: " + expectedMessage);
            check(fragmentCount() == 0 && accumulatedBytes() == 0,
                    "fragment accounting cleared: " + expectedMessage);
            check(handled.get() == 0, "invalid reassembly never delivered: " + expectedMessage);
            check(!scopeAfterAction.get(), "failure restored executor transport scope: " + expectedMessage);
        }

        private int bufferCount() throws IllegalAccessException { return ((List<?>) buffers.get(splitter)).size(); }
        private int fragmentCount() throws IllegalAccessException { return fragmentCount.getInt(splitter); }
        private long accumulatedBytes() throws IllegalAccessException { return accumulatedBytes.getLong(splitter); }

        @Override public void close() throws InterruptedException {
            executor.shutdownNow();
            try {
                if (!executor.awaitTermination(5, TimeUnit.SECONDS))
                    throw new IllegalStateException("QA splitter guard executor did not stop");
            } finally {
                TallWorldTransportConnectionState.forget(connection);
            }
        }
    }

    private static void check(boolean pass, String reason) {
        assertions++;
        if (!pass) throw new IllegalStateException(reason);
    }
}
