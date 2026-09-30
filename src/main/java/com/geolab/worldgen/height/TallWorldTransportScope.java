package com.geolab.worldgen.height;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Supplier;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;

/** Per-thread lossless block-position transport for an explicitly scientific connection. */
public final class TallWorldTransportScope {
    private static final ThreadLocal<Deque<Token>> SCOPES = ThreadLocal.withInitial(ArrayDeque::new);
    private TallWorldTransportScope() {}
    public static boolean scientific() {
        Token top = SCOPES.get().peek();
        return top != null && top.mode == Mode.SCIENTIFIC;
    }
    public static Scope enterScientific() {
        Token token = new Token(Thread.currentThread());
        SCOPES.get().push(token);
        return token;
    }
    public static Scope enterOrdinary() {
        Token token = new Token(Thread.currentThread(), Mode.ORDINARY);
        SCOPES.get().push(token);
        return token;
    }
    public static <T> T withScientific(Supplier<T> action) {
        try (Scope ignored = enterScientific()) { return action.get(); }
    }
    public static void withScientific(Runnable action) {
        try (Scope ignored = enterScientific()) { action.run(); }
    }
    public static <T> T withOrdinary(Supplier<T> action) {
        try (Scope ignored = enterOrdinary()) { return action.get(); }
    }
    public static void withOrdinary(Runnable action) {
        try (Scope ignored = enterOrdinary()) { action.run(); }
    }
    public static BlockPos readBlockPos(ByteBuf input) {
        return new BlockPos(input.readInt(), input.readInt(), input.readInt());
    }
    public static void writeBlockPos(ByteBuf output, BlockPos position) {
        output.writeInt(position.getX());
        output.writeInt(position.getY());
        output.writeInt(position.getZ());
    }
    @FunctionalInterface
    public interface Scope extends AutoCloseable { @Override void close(); }

    /** A scope is owner-thread bound, LIFO, and idempotent. */
    private static final class Token implements Scope {
        private final Thread owner;
        private final Mode mode;
        private boolean closed;

        private Token(Thread owner) { this(owner, Mode.SCIENTIFIC); }
        private Token(Thread owner, Mode mode) { this.owner = owner; this.mode = mode; }

        @Override
        public void close() {
            if (closed) return;
            if (Thread.currentThread() != owner) {
                throw new IllegalStateException("Scientific transport scope closed from a different thread");
            }
            Deque<Token> stack = SCOPES.get();
            if (stack.peek() != this) {
                throw new IllegalStateException("Scientific transport scopes must close in LIFO order");
            }
            stack.pop();
            closed = true;
        }
    }

    private enum Mode { SCIENTIFIC, ORDINARY }
}
