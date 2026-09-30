package com.geolab.worldgen.height;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Packaged-JAR probe of the transformed Minecraft transport entry points.
 * This is an in-memory codec test, not a network handshake or connection test.
 */
public final class TallTransportRuntimeProbe {
    public record Result(int assertions, int scientificPositionBytes, int ordinaryPositionBytes) {}

    private int assertions;

    private TallTransportRuntimeProbe() {}

    public static Result run() throws InterruptedException {
        TallTransportRuntimeProbe probe = new TallTransportRuntimeProbe();
        probe.require(!TallWorldTransportScope.scientific(), "Transport probe must start outside scientific scope");
        BlockPos[] positions = {
            new BlockPos(0, 0, 0),
            new BlockPos(-29_999_984, 4_096, 29_999_984),
            new BlockPos(29_999_984, 2_047, -29_999_984),
            new BlockPos(-29_999_984, 2_048, -29_999_984)
        };
        for (BlockPos pos : positions) {
            probe.staticPosition(true, pos, pos, 12);
            probe.instancePosition(true, pos, pos, 12);
            probe.streamPosition(true, pos, pos, 12);
        }
        BlockPos ordinary = new BlockPos(-29_999_984, 2_047, 29_999_984);
        probe.staticPosition(false, ordinary, ordinary, 8);
        probe.instancePosition(false, ordinary, ordinary, 8);
        probe.streamPosition(false, ordinary, ordinary, 8);
        // The ordinary packed codec remains eight bytes and cannot represent Y >= 2048.
        BlockPos overflow = new BlockPos(29_999_984, 2_048, -29_999_984);
        BlockPos packedOverflow = new BlockPos(overflow.getX(), -2_048, overflow.getZ());
        probe.staticPosition(false, overflow, packedOverflow, 8);
        probe.instancePosition(false, overflow, packedOverflow, 8);
        probe.streamPosition(false, overflow, packedOverflow, 8);
        probe.globalPosition(true, positions[1], positions[1]);
        int globalScientificBytes = probe.globalPosition(true, ordinary, ordinary);
        int globalOrdinaryBytes = probe.globalPosition(false, ordinary, ordinary);
        probe.require(globalScientificBytes - globalOrdinaryBytes == 4,
                "GlobalPos scientific position frame must add exactly four bytes");
        probe.blockHit(true, positions[1], positions[1]);
        probe.blockHit(false, ordinary, ordinary);

        probe.require(!TallWorldTransportScope.scientific(), "Scientific scope leaked after round trips");
        TallWorldTransportScope.withScientific(() -> {
            probe.require(TallWorldTransportScope.scientific(), "Scientific scope not active");
            TallWorldTransportScope.withScientific(() ->
                    probe.require(TallWorldTransportScope.scientific(), "Nested withScientific not active"));
            probe.require(TallWorldTransportScope.scientific(), "Nested withScientific discarded outer scope");
            try (TallWorldTransportScope.Scope nested = TallWorldTransportScope.enterScientific()) {
                probe.require(TallWorldTransportScope.scientific(), "Nested scope not active");
            }
            probe.require(TallWorldTransportScope.scientific(), "Nested close discarded outer scope");
            AtomicReference<Throwable> workerFailure = new AtomicReference<>();
            Thread worker = new Thread(() -> {
                try {
                    probe.require(!TallWorldTransportScope.scientific(), "Scope leaked to another thread");
                    probe.staticPosition(false, ordinary, ordinary, 8);
                } catch (Throwable failure) {
                    workerFailure.set(failure);
                }
            }, "geolab-ordinary-transport-probe");
            worker.start();
            try {
                worker.join();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted waiting for transport probe worker", interrupted);
            }
            if (workerFailure.get() != null) throw new IllegalStateException("Ordinary worker failed", workerFailure.get());
            probe.require(TallWorldTransportScope.scientific(), "Worker changed caller scope");
        });
        probe.require(!TallWorldTransportScope.scientific(), "Outer close leaked scientific scope");
        try {
            TallWorldTransportScope.withScientific((Runnable) () -> {
                throw new IllegalStateException("expected scope-unwind sentinel");
            });
            throw new AssertionError("Expected scoped exception");
        } catch (IllegalStateException expected) {
            probe.require("expected scope-unwind sentinel".equals(expected.getMessage()), "Wrong scoped exception");
        }
        probe.require(!TallWorldTransportScope.scientific(), "Exception leaked scientific scope");
        return new Result(probe.assertions, 12, 8);
    }

    private void staticPosition(boolean scientific, BlockPos value, BlockPos expected, int length) {
        ByteBuf data = Unpooled.buffer();
        try {
            scoped(scientific, () -> FriendlyByteBuf.writeBlockPos(data, value));
            require(data.readableBytes() == length, "Static BlockPos frame length: " + value);
            if (scientific) require(data.getInt(0) == value.getX() && data.getInt(4) == value.getY()
                    && data.getInt(8) == value.getZ(), "Scientific BlockPos frame order: " + value);
            BlockPos decoded = scopedRead(scientific, () -> FriendlyByteBuf.readBlockPos(data));
            require(decoded.equals(expected) && !data.isReadable(), "Static BlockPos round trip: " + value);
        } finally {
            data.release();
        }
    }

    private void instancePosition(boolean scientific, BlockPos value, BlockPos expected, int length) {
        FriendlyByteBuf data = new FriendlyByteBuf(Unpooled.buffer());
        try {
            scoped(scientific, () -> { data.writeBlockPos(value); });
            require(data.readableBytes() == length, "Instance BlockPos frame length: " + value);
            BlockPos decoded = scopedRead(scientific, data::readBlockPos);
            require(decoded.equals(expected) && !data.isReadable(), "Instance BlockPos round trip: " + value);
        } finally {
            data.release();
        }
    }

    private void streamPosition(boolean scientific, BlockPos value, BlockPos expected, int length) {
        ByteBuf data = Unpooled.buffer();
        try {
            scoped(scientific, () -> BlockPos.STREAM_CODEC.encode(data, value));
            require(data.readableBytes() == length, "BlockPos STREAM_CODEC frame length: " + value);
            BlockPos decoded = scopedRead(scientific, () -> BlockPos.STREAM_CODEC.decode(data));
            require(decoded.equals(expected) && !data.isReadable(), "BlockPos STREAM_CODEC round trip: " + value);
        } finally {
            data.release();
        }
    }

    private int globalPosition(boolean scientific, BlockPos value, BlockPos expected) {
        ByteBuf data = Unpooled.buffer();
        try {
            GlobalPos original = GlobalPos.of(Level.OVERWORLD, value);
            scoped(scientific, () -> GlobalPos.STREAM_CODEC.encode(data, original));
            int posBytes = scientific ? 12 : 8;
            int prefixBytes = data.readableBytes() - posBytes;
            require(prefixBytes > 0, "GlobalPos dimension prefix missing");
            if (scientific) require(data.getInt(prefixBytes) == value.getX()
                    && data.getInt(prefixBytes + 4) == value.getY()
                    && data.getInt(prefixBytes + 8) == value.getZ(), "GlobalPos position frame order");
            GlobalPos decoded = scopedRead(scientific, () -> GlobalPos.STREAM_CODEC.decode(data));
            require(decoded.dimension().equals(Level.OVERWORLD) && decoded.pos().equals(expected)
                    && !data.isReadable(), "GlobalPos STREAM_CODEC round trip");
            return prefixBytes + posBytes;
        } finally {
            data.release();
        }
    }

    private void blockHit(boolean scientific, BlockPos value, BlockPos expected) {
        FriendlyByteBuf data = new FriendlyByteBuf(Unpooled.buffer());
        try {
            Vec3 location = new Vec3(value.getX() + .25, value.getY() + .5, value.getZ() + .75);
            BlockHitResult original = new BlockHitResult(location, Direction.UP, value, true, true);
            scoped(scientific, () -> data.writeBlockHitResult(original));
            // Direction ordinal (VarInt), three floats and two booleans follow the position.
            require(data.readableBytes() == (scientific ? 12 : 8) + 1 + 12 + 2,
                    "BlockHitResult frame length");
            BlockHitResult decoded = scopedRead(scientific, data::readBlockHitResult);
            require(decoded.getBlockPos().equals(expected) && decoded.getDirection() == Direction.UP
                    && decoded.isInside() && decoded.isWorldBorderHit()
                    && decoded.getLocation().equals(location) && !data.isReadable(),
                    "BlockHitResult round trip");
        } finally {
            data.release();
        }
    }

    private static void scoped(boolean scientific, Runnable action) {
        if (scientific) TallWorldTransportScope.withScientific(action);
        else action.run();
    }

    private static <T> T scopedRead(boolean scientific, java.util.function.Supplier<T> action) {
        return scientific ? TallWorldTransportScope.withScientific(action) : action.get();
    }

    private void require(boolean condition, String message) {
        assertions++;
        if (!condition) throw new IllegalStateException(message);
    }
}
