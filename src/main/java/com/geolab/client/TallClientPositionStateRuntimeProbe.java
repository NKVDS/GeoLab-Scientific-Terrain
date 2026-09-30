package com.geolab.client;

import com.geolab.worldgen.height.FullPositionTokenIndex;
import com.geolab.worldgen.height.TallWorldSpec;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.SortedSet;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.BlockDestructionProgress;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Bounded high-Y fixture for the two client maps whose native keys are longs.
 *
 * <p>The fixture invokes the transformed native classes directly. It does not create a
 * Minecraft window or a live ClientLevel. A prediction handler uses its real constructor;
 * the ClientLevel fixture is allocated without running the constructor solely because that
 * constructor requires a live packet connection, registries, and renderer services. Only the
 * private maps needed by destroyBlockProgress are initialized before invoking that real method;
 * this is an allocated-fields-not-live fixture, not a live client-world claim.
 */
public final class TallClientPositionStateRuntimeProbe {
    private static final int MIN_Y = TallWorldSpec.MIN_Y;
    private static final int HIGH_Y = 4096;
    private static final int LOW_Y = 0;
    private static final int MAX_Y = TallWorldSpec.MAX_BLOCK_Y;

    private TallClientPositionStateRuntimeProbe() {}

    public record Result(int assertions, int predictionEntries, int destructionEntries) {}

    public static Result run() {
        if (!Boolean.getBoolean("geolab.tallClientClassProbe"))
            throw new IllegalStateException("Client position-state probe requires the isolated client datagen run");
        int assertions = 0;
        PredictionResult prediction = runPredictionFixture();
        assertions += prediction.assertions;
        DestructionResult destruction = runDestructionFixture();
        assertions += destruction.assertions;
        return new Result(assertions, prediction.entries, destruction.entries);
    }

    private static PredictionResult runPredictionFixture() {
        BlockStatePredictionHandler handler = new BlockStatePredictionHandler();
        require(handler instanceof ScientificPredictionAccess, "prediction access mixin not applied");
        FullPositionTokenIndex positions = new FullPositionTokenIndex();
        setField(handler, "geolab$positions", positions);

        BlockPos[] samples = {
            new BlockPos(17, MIN_Y, -31), new BlockPos(17, LOW_Y, -31),
            new BlockPos(17, HIGH_Y, -31), new BlockPos(17, MAX_Y, -31)
        };
        int assertions = 0;
        for (BlockPos sample : samples) {
            long token = positions.retain(sample);
            require(token != sample.asLong(), "boundary prediction fixture must not use vanilla packed key");
            require(positions.resolve(token).equals(sample), "prediction token retained complete boundary position");
            positions.release(sample);
            assertions += 2;
        }
        BlockPos high = samples[2];
        long highToken = positions.retain(high);

        Long2ObjectOpenHashMap<Object> states = predictionStates(handler);
        Object state = newPredictionState(1, Blocks.STONE.defaultBlockState(), Vec3.ZERO);
        states.put(highToken, state);
        BlockState diamond = Blocks.DIAMOND_BLOCK.defaultBlockState();
        require(handler.updateKnownServerState(high, diamond),
                "prediction update must read the full-position token");
        assertions++;
        require(readState(state, "blockState") == diamond,
                "prediction update must write the high-Y state");
        assertions++;
        for (int i : new int[] {0, 1, 3}) {
            require(!handler.updateKnownServerState(samples[i], Blocks.GOLD_BLOCK.defaultBlockState()),
                    "prediction update must not alias an unretained boundary position");
            assertions++;
        }

        RecordingClientLevel sink = allocateClientFixture(RecordingClientLevel.class);
        sink.calls = new ArrayList<>();
        // A recording sink lets the actual native restore loop complete. We
        // do not accept an arbitrary NullPointerException as success evidence.
        handler.endPredictionsUpTo(1, sink);
        require(sink.calls.size() == 1 && sink.calls.getFirst().position().equals(high)
                && sink.calls.getFirst().state() == diamond, "native restore receives complete high-Y position and state");
        assertions++;
        require(states.isEmpty(), "prediction entry removed after native endPredictionsUpTo");
        require(positions.size() == 0, "prediction full-position token released after restore");
        assertions += 2;
        for (int i = 0; i < samples.length; i++) {
            long token = positions.retain(samples[i]);
            states.put(token, newPredictionState(i + 2, Blocks.STONE.defaultBlockState(), Vec3.ZERO));
        }
        sink.calls.clear();
        handler.endPredictionsUpTo(3, sink);
        require(sink.calls.size() == 2 && states.size() == 2 && positions.size() == 2,
                "prediction sequence limit restores only acknowledged entries");
        require(sink.calls.stream().allMatch(call -> call.position().equals(samples[0]) || call.position().equals(samples[1])),
                "partial restore keeps unacknowledged high positions intact");
        assertions += 2;
        handler.endPredictionsUpTo(5, sink);
        require(sink.calls.size() == 4 && states.isEmpty() && positions.size() == 0,
                "all remaining native prediction entries and handles drain");
        for (BlockPos sample : samples) {
            require(sink.calls.stream().filter(call -> call.position().equals(sample)).count() == 1,
                    "each boundary position restores exactly once");
            assertions++;
        }
        assertions++;
        return new PredictionResult(assertions, samples.length);
    }

    private static DestructionResult runDestructionFixture() {
        ClientLevel level = blankClientLevel();
        require(level instanceof ScientificDestructionPositions, "destruction access mixin not applied");
        FullPositionTokenIndex positions = new FullPositionTokenIndex();
        setField(level, "geolab$destructionPositions", positions);
        setField(level, "destroyingBlocks", new Int2ObjectOpenHashMap<BlockDestructionProgress>());
        Long2ObjectOpenHashMap<SortedSet<BlockDestructionProgress>> progress = new Long2ObjectOpenHashMap<>();
        setField(level, "destructionProgress", progress);
        ClientLevel.ClientLevelData levelData = new ClientLevel.ClientLevelData(Difficulty.NORMAL, false, false);
        setField(level, "levelData", levelData);
        setField(level, "clientLevelData", levelData);

        BlockPos high = new BlockPos(-11, HIGH_Y, 23);
        BlockPos low = new BlockPos(-11, LOW_Y, 23);
        BlockPos bottom = new BlockPos(-11, MIN_Y, 23);
        BlockPos top = new BlockPos(-11, MAX_Y, 23);
        level.destroyBlockProgress(7, high, 3);
        long highToken = ((ScientificDestructionPositions) level).geolab$destructionKey(high);
        require(highToken != high.asLong(), "high-Y destruction fixture must not use vanilla packed key");
        require(progress.size() == 1 && progress.containsKey(highToken),
                "destruction map writes a token for the high-Y position");
        require(((ScientificDestructionPositions) level).geolab$destructionPosition(highToken).equals(high),
                "destruction token resolves complete high-Y position");
        int assertions = 3;

        level.destroyBlockProgress(7, low, 4);
        long lowToken = ((ScientificDestructionPositions) level).geolab$destructionKey(low);
        require(lowToken != highToken, "different Y positions receive different destruction tokens");
        require(!progress.containsKey(highToken) && progress.containsKey(lowToken),
                "moving one destruction id removes the old high-Y entry");
        assertions += 2;

        level.destroyBlockProgress(7, bottom, 5);
        long bottomToken = ((ScientificDestructionPositions) level).geolab$destructionKey(bottom);
        require(bottomToken != bottom.asLong() && bottomToken != lowToken,
                "minimum-boundary destruction position receives a distinct token");
        require(!progress.containsKey(lowToken) && progress.containsKey(bottomToken),
                "moving to the minimum boundary removes the prior entry");
        assertions += 2;

        level.destroyBlockProgress(7, top, 6);
        long topToken = ((ScientificDestructionPositions) level).geolab$destructionKey(top);
        require(topToken != top.asLong() && topToken != bottomToken,
                "maximum-boundary destruction position receives a distinct token");
        require(!progress.containsKey(bottomToken) && progress.containsKey(topToken),
                "moving to the maximum boundary removes the prior entry");
        assertions += 2;

        level.destroyBlockProgress(7, low, -1);
        require(progress.isEmpty() && positions.size() == 0,
                "removing destruction progress releases the full-position token");
        assertions++;
        return new DestructionResult(assertions, 4);
    }

    @SuppressWarnings("unchecked")
    private static Long2ObjectOpenHashMap<Object> predictionStates(BlockStatePredictionHandler handler) {
        return (Long2ObjectOpenHashMap<Object>) getField(handler, "serverVerifiedStates");
    }

    private static Object newPredictionState(int sequence, BlockState state, Vec3 playerPosition) {
        try {
            Class<?> type = Class.forName(BlockStatePredictionHandler.class.getName() + "$ServerVerifiedState",
                    true, BlockStatePredictionHandler.class.getClassLoader());
            Constructor<?> constructor = type.getDeclaredConstructor(int.class, BlockState.class, Vec3.class);
            constructor.setAccessible(true);
            return constructor.newInstance(sequence, state, playerPosition);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot construct the pinned prediction state fixture", failure);
        }
    }

    private static Object readState(Object state, String name) {
        return getField(state, name);
    }

    private static ClientLevel blankClientLevel() {
        return allocateClientFixture(ClientLevel.class);
    }

    private static <T extends ClientLevel> T allocateClientFixture(Class<T> type) {
        try {
            Field field = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
            field.setAccessible(true);
            Object unsafe = field.get(null);
            return type.cast(unsafe.getClass().getMethod("allocateInstance", Class.class)
                    .invoke(unsafe, type));
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("ClientLevel fixture requires constructor-free allocation", failure);
        }
    }

    private record RestoreCall(BlockPos position, BlockState state, Vec3 playerPosition) {}

    /** Only a receiver spy; its constructor is deliberately never invoked. */
    private static final class RecordingClientLevel extends ClientLevel {
        private List<RestoreCall> calls;

        private RecordingClientLevel() {
            super(null, null, null, null, 0, 0, null, false, 0L, 0);
            throw new IllegalStateException("Recording client fixture must not run a native world constructor");
        }

        @Override public void syncBlockState(BlockPos position, BlockState state, Vec3 playerPosition) {
            calls.add(new RestoreCall(position.immutable(), state, playerPosition));
        }
    }

    private static Object getField(Object target, String name) {
        try {
            Field field = findField(target.getClass(), name);
            field.setAccessible(true);
            return field.get(target);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Missing transformed fixture field: " + name, failure);
        }
    }

    private static void setField(Object target, String name, Object value) {
        try {
            Field field = findField(target.getClass(), name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot set transformed fixture field: " + name, failure);
        }
    }

    private static Field findField(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                return current.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                // Continue through the native class hierarchy for Level-owned state.
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }

    private record PredictionResult(int assertions, int entries) {}
    private record DestructionResult(int assertions, int entries) {}
}
