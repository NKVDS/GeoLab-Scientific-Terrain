package com.geolab.client;

import com.geolab.client.model.ScientificClientLightQueueDrain;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.lighting.ScientificBlockLightPipeline;
import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;

/** Real transformed pollLightUpdates on allocated-fields fixtures; no window or live world. */
public final class ScientificClientLightDrainRuntimeProbe {
    private ScientificClientLightDrainRuntimeProbe() {}

    public record Result(int assertions, int fifoActions, int nativeLargeDrain) {}

    public static Result run() {
        if (!Boolean.getBoolean("geolab.tallClientClassProbe"))
            throw new IllegalStateException("Light drain probe requires isolated client datagen");
        int assertions = 0;
        Fixture scientific = fixture(true, true);
        Fixture ordinary = fixture(false, false);
        Fixture ordinaryTall = fixture(false, true);
        Fixture wrongBounds = fixture(true, false);
        require(ScientificBlockLightPipeline.scientific(scientific), "scientific fixture admission");
        require(!ScientificBlockLightPipeline.scientific(ordinary)
                && !ScientificBlockLightPipeline.scientific(ordinaryTall)
                && !ScientificBlockLightPipeline.scientific(wrongBounds), "identity and bounds gates");
        assertions += 2;
        ScientificClientLightQueueDrain.reset();
        Runnable nativeAction = () -> {};
        for (Fixture fixture : new Fixture[] {ordinary, ordinaryTall, wrongBounds}) {
            fixture.queueLightUpdate(nativeAction);
            require(queue(fixture).peekFirst() == nativeAction, "native enqueue retains action identity");
            queue(fixture).clear(); assertions++;
        }
        require(ScientificClientLightQueueDrain.takeWindowMetrics().inputs() == 0,
                "ordinary identity/bounds enqueue gates do not report scientific inputs"); assertions++;
        scientific.queueLightUpdate(nativeAction);
        scientific.queueLightUpdate(nativeAction);
        var arrivals = ScientificClientLightQueueDrain.takeWindowMetrics();
        require(arrivals.inputs() == 2 && arrivals.depth() == 2 && arrivals.peakDepth() == 2,
                "transformed native enqueue reports exact inputs and O(1) depth peak"); assertions++;
        require(queue(scientific).peekFirst() == nativeAction && queue(scientific).peekLast() == nativeAction,
                "scientific enqueue hook never wraps or substitutes native actions"); assertions++;
        try { scientific.queueLightUpdate(null); throw new IllegalStateException("native null enqueue accepted"); }
        catch (NullPointerException expected) {
            require(ScientificClientLightQueueDrain.takeWindowMetrics().inputs() == 0
                    && queue(scientific).size() == 2, "failed native enqueue does not count an input or change queue");
            assertions++;
        }
        scientific.pollLightUpdates();
        var executed = ScientificClientLightQueueDrain.takeWindowMetrics();
        require(executed.attempted() == 2 && executed.actions().samples() == 2 && executed.depth() == 0,
                "transformed poll reports executed native tasks and emptied queue"); assertions++;
        ScientificClientLightQueueDrain.reset();
        for (Fixture fixture : new Fixture[] {scientific, ordinary, ordinaryTall, wrongBounds}) {
            fixture.pollLightUpdates();
            require(queue(fixture).isEmpty(), "empty transformed queue"); assertions++;
        }

        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < 1100; i++) {
            int id = i;
            scientific.queueLightUpdate(() -> order.add(id));
        }
        scientific.pollLightUpdates();
        require(!order.isEmpty() && order.size() <= ScientificClientLightQueueDrain.MAX_ACTIONS
                && queue(scientific).size() == 1100 - order.size(), "large scientific queue partially retained");
        assertions++;
        int frames = 1;
        while (!queue(scientific).isEmpty()) {
            require(++frames <= 1100, "at least one queued action progresses per call");
            scientific.pollLightUpdates();
        }
        require(order.size() == 1100, "all large-queue actions eventually execute exactly once"); assertions++;
        for (int i = 0; i < order.size(); i++) { require(order.get(i) == i, "FIFO prefix and retained tail"); assertions++; }

        for (Fixture fixture : new Fixture[] {ordinary, ordinaryTall, wrongBounds}) {
            int[] count = {0};
            for (int i = 0; i < 1100; i++) fixture.queueLightUpdate(() -> count[0]++);
            fixture.pollLightUpdates();
            require(count[0] == 1100 && queue(fixture).isEmpty(), "ordinary native >=1000 drains whole snapshot");
            assertions++;
            for (int i = 0; i < 100; i++) fixture.queueLightUpdate(() -> count[0]++);
            fixture.pollLightUpdates();
            require(count[0] == 1110 && queue(fixture).size() == 90, "ordinary native small-queue quota unchanged");
            queue(fixture).clear(); assertions++;
        }

        order.clear();
        scientific.queueLightUpdate(() -> {
            order.add(0);
            scientific.queueLightUpdate(() -> order.add(2));
            burn(4_000_000L);
        });
        scientific.queueLightUpdate(() -> order.add(1));
        scientific.pollLightUpdates();
        require(order.equals(List.of(0)) && queue(scientific).size() == 2,
                "single heavy native action overshoots without admitting next; append preserved"); assertions++;
        while (!queue(scientific).isEmpty()) scientific.pollLightUpdates();
        require(order.equals(List.of(0, 1, 2)), "appended action stays FIFO after original tail"); assertions++;

        for (Fixture fixture : new Fixture[] {scientific, ordinary}) {
            for (boolean error : new boolean[] {false, true}) {
                Throwable failure = error ? new AssertionError("inert native action") : new IllegalStateException("inert native action");
                int[] completed = {0};
                fixture.queueLightUpdate(() -> { if (failure instanceof Error fatal) throw fatal; throw (RuntimeException) failure; });
                fixture.queueLightUpdate(() -> completed[0]++);
                try { fixture.pollLightUpdates(); throw new IllegalStateException("action failure swallowed"); }
                catch (RuntimeException | Error actual) { require(actual == failure, "native throwable identity"); assertions++; }
                require(queue(fixture).size() == 1 && completed[0] == 0, "failed action consumed; untouched tail retained"); assertions++;
                fixture.pollLightUpdates();
                require(queue(fixture).isEmpty() && completed[0] == 1, "post-failure tail executes exactly once"); assertions++;
            }
        }
        ScientificClientLightQueueDrain.reset();
        return new Result(assertions, 1103, 1100);
    }

    private static void burn(long nanos) {
        long start = System.nanoTime();
        while (System.nanoTime() - start < nanos) Thread.onSpinWait();
    }

    private static Fixture fixture(boolean identity, boolean tall) {
        try {
            Field singleton = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
            singleton.setAccessible(true);
            Object unsafe = singleton.get(null);
            Fixture fixture = (Fixture) unsafe.getClass().getMethod("allocateInstance", Class.class).invoke(unsafe, Fixture.class);
            fixture.tall = tall;
            fixture.type = Holder.Reference.createStandAlone(new HolderOwner<DimensionType>() {},
                    ResourceKey.create(Registries.DIMENSION_TYPE, Identifier.fromNamespaceAndPath(
                            identity ? "geolab" : "minecraft", identity ? "scientific_tall_overworld" : "overworld")));
            Field queue = ClientLevel.class.getDeclaredField("lightUpdateQueue");
            queue.setAccessible(true);
            queue.set(fixture, new ArrayDeque<Runnable>());
            return fixture;
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot allocate inert ClientLevel queue fixture", failure);
        }
    }

    @SuppressWarnings("unchecked")
    private static Deque<Runnable> queue(Fixture fixture) {
        try {
            Field field = ClientLevel.class.getDeclaredField("lightUpdateQueue");
            field.setAccessible(true);
            return (Deque<Runnable>) field.get(fixture);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot inspect inert queue", failure);
        }
    }

    private static final class Fixture extends ClientLevel {
        private boolean tall;
        private Holder<DimensionType> type;
        private Fixture() {
            super(null, null, null, null, 0, 0, null, false, 0L, 0);
            throw new IllegalStateException("Fixture constructor must not run");
        }
        @Override public ResourceKey<Level> dimension() { return Level.OVERWORLD; }
        @Override public Holder<DimensionType> dimensionTypeRegistration() { return type; }
        @Override public int getMinY() { return tall ? TallWorldSpec.MIN_Y : -64; }
        @Override public int getHeight() { return tall ? TallWorldSpec.HEIGHT : 384; }
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }
}
