package com.geolab.client;

import com.geolab.worldgen.height.TallWorldSpec;
import java.util.HashSet;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Random;
import java.util.Set;
import net.minecraft.client.RotatingSectionStorage;
import net.minecraft.client.SectionUpdateTracker;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LevelHeightAccessor;

/** Exercises the actual transformed tracker and compares a window against pinned native storage. */
public final class ScientificRenderSectionWindowRuntimeProbe {
    private static final int MIN = TallWorldSpec.MIN_Y >> 4;
    private static final int MAX = TallWorldSpec.MAX_BLOCK_Y >> 4;
    private int checks;

    private ScientificRenderSectionWindowRuntimeProbe() {}
    public record Result(int assertions, int radius32Entries, int nativeRadius32Entries) {}

    public static Result run() throws ReflectiveOperationException {
        if (!Boolean.getBoolean("geolab.tallClientClassProbe"))
            throw new IllegalStateException("Render window probe requires the isolated client datagen run");
        return new ScientificRenderSectionWindowRuntimeProbe().verify();
    }

    private Result verify() throws ReflectiveOperationException {
        for (Class<?> target : new Class<?>[] {ViewArea.class, SectionUpdateTracker.class}) {
            check(java.util.Arrays.stream(target.getDeclaredMethods())
                    .anyMatch(method -> method.getName().contains("geolab$boundedScientificSections")),
                    "allocation hook missing from " + target.getName());
        }
        var large = new ScientificRenderSectionStorage<>(32, MIN, MAX, Value::new);
        check(large.verticalDepth() == 112 && large.size() == 65 * 65 * 112 && large.height() == 512,
                "radius32 retains a bounded tall vertical view window");
        large.repositionCenter(SectionPos.of(0, 62, 0));
        Value retained = large.getValue(0, 62, 0);
        long moves = moves(large);
        large.repositionCenter(SectionPos.of(1, 62, 0));
        check(moves(large) - moves == 65 * 65, "horizontal movement only resets the incoming slab");
        check(large.getValue(0, 62, 0) == retained, "overlapping meshes retain their slot");
        moves = moves(large);
        large.repositionCenter(SectionPos.of(1, 63, 0));
        check(moves(large) - moves == 65 * 65, "vertical movement only resets the incoming slab");
        large.repositionCenter(SectionPos.of(-1_874_990, MAX, 1_874_990));
        check(large.size() == 65 * 65 * 112 && large.getValue(-1_874_990, MAX, 1_874_990) != null,
                "teleport retains the allocation bound and full Y");
        checkIteration(large);

        int[] created = {0};
        var window = new ScientificRenderSectionStorage<>(2, MIN, MAX, (index, node) -> {
            created[0]++;
            return new Value(index, node);
        });
        var nativeStorage = new RotatingSectionStorage<>(2, MIN, MAX, Value::new);
        check(window.getValue(0, MIN, 0) == null, "unpositioned window has no addressable sections");
        int[][] centers = {{0, 0, 0}, {1, 0, 0}, {1, 1, 0}, {1, 1, -1},
                {-2, MIN, -3}, {-2, MIN - 1, -3}, {-2, MIN - 400, -3},
                {7, MAX, -11}, {7, MAX + 1, -11}, {7, MAX + 400, -11},
                {1_874_990, 256, -1_874_990}, {-1_874_990, -64, 1_874_990}};
        for (int[] center : centers) compareWindow(window, nativeStorage, SectionPos.of(center[0], center[1], center[2]));
        Random random = new Random(20261025);
        for (int i = 0; i < 128; i++) compareWindow(window, nativeStorage,
                SectionPos.of(random.nextInt(4001) - 2000, random.nextInt(640) + MIN - 64, random.nextInt(4001) - 2000));
        check(created[0] == 25 * window.verticalDepth() && window.size() == created[0],
                "exploration allocates no new render values");
        checkIteration(window);
        var zero = new ScientificRenderSectionStorage<>(0, MIN, MAX, Value::new);
        zero.repositionCenter(SectionPos.of(-1, MAX, -1));
        check(zero.size() == 6 && zero.getValue(-1, MAX, -1) != null, "zero-radius vertical window");
        var fullHeight = new ScientificRenderSectionStorage<>(3, -2, 1, Value::new);
        fullHeight.repositionCenter(SectionPos.of(-7, -1, 9));
        check(fullHeight.height() == 4 && fullHeight.size() == 7 * 7 * 4
                && fullHeight.getValue(-7, -2, 9) != null && fullHeight.getValue(-7, 1, 9) != null,
                "shorter-than-window span");
        verifyNativeTracker();
        return new Result(checks, large.size(), 65 * 65 * 512);
    }

    private void compareWindow(ScientificRenderSectionStorage<Value> window,
            RotatingSectionStorage<Value> nativeStorage, SectionPos center) {
        check(window.repositionCenter(center), "changed camera invalidates graph");
        check(!window.repositionCenter(center), "unchanged camera does not invalidate graph");
        nativeStorage.repositionCenter(center);
        check(window.height() == nativeStorage.height() && window.minY() == nativeStorage.minY()
                && window.maxY() == nativeStorage.maxY() && window.radius() == nativeStorage.radius()
                && window.centerSectionPos().equals(center), "world/graph metadata preserved");
        Set<Integer> indices = new HashSet<>();
        Set<Long> nodes = new HashSet<>();
        int lowY = Math.clamp(center.y() - (window.verticalDepth() - 1) / 2,
                MIN, MAX - window.verticalDepth() + 1);
        for (int x = center.x() - 3; x <= center.x() + 3; x++) {
            for (int z = center.z() - 3; z <= center.z() + 3; z++) {
                for (int y = MIN - 1; y <= MAX + 1; y++) {
                    Value actual = window.getValue(x, y, z);
                    boolean inWindow = Math.abs(x - center.x()) <= 2 && Math.abs(z - center.z()) <= 2
                            && y >= lowY && y < lowY + window.verticalDepth();
                    if (!inWindow) {
                        check(actual == null, "window boundary cannot wrap to an unrelated section");
                    } else {
                        Value expected = nativeStorage.getValue(x, y, z);
                        check(actual != null && expected != null && actual.node == expected.node,
                                "window addresses match independent native storage");
                        check(actual.node == SectionPos.asLong(x, y, z), "absolute full-Y section node");
                        check(indices.add(actual.index) && nodes.add(actual.node), "no aliased section slots");
                        check(window.getValueAt(new BlockPos((x << 4) + 15, (y << 4) + 15, (z << 4) + 15)) == actual
                                && window.getValue(actual.node) == actual, "all lookup forms agree");
                    }
                }
            }
        }
        check(indices.size() == window.size(), "every retained slot addressed once");
    }

    private void verifyNativeTracker() throws ReflectiveOperationException {
        var tracker = new SectionUpdateTracker(LevelHeightAccessor.create(TallWorldSpec.MIN_Y, TallWorldSpec.HEIGHT), 32);
        var storageField = SectionUpdateTracker.class.getDeclaredField("storage");
        storageField.setAccessible(true);
        check(storageField.get(tracker) instanceof ScientificRenderSectionStorage<?>, "real tracker uses the allocation hook");
        check(tracker.size() == 274_625, "real tracker radius32 allocation bound");
        tracker.repositionCamera(SectionPos.of(0, 62, 0));
        long node = SectionPos.asLong(0, 62, 0);
        var state = tracker.getDirtyState(node);
        check(state != null && state.isDirty(), "incoming native state starts dirty");
        state.setNotDirty();
        tracker.repositionCamera(SectionPos.of(1, 63, 0));
        check(tracker.getDirtyState(node) == state && !state.isDirty(), "overlap retains native clean state");
        tracker.setDirty(0, 62, 0, true);
        check(state.isDirty() && state.isDirtyFromPlayer(), "native player edit tracking");
        tracker.repositionCamera(SectionPos.of(1, 200, 0));
        check(tracker.getDirtyState(node) == null, "departed section not addressable");
        tracker.setDirty(0, 62, 0, true);
        tracker.repositionCamera(SectionPos.of(1, 63, 0));
        state = tracker.getDirtyState(node);
        check(state != null && state.isDirty() && !state.isDirtyFromPlayer(), "returning section rebuilds from world data");
        var ordinary = new SectionUpdateTracker(LevelHeightAccessor.create(-64, 384), 2);
        check(storageField.get(ordinary).getClass() == RotatingSectionStorage.class && ordinary.size() == 600,
                "ordinary tracker uses original native allocation");
        ordinary.repositionCamera(SectionPos.of(0, 0, 0));
        check(ordinary.getDirtyState(SectionPos.asLong(0, 19, 0)) != null, "ordinary full-height access unchanged");
        var adjacent = new SectionUpdateTracker(LevelHeightAccessor.create(TallWorldSpec.MIN_Y, TallWorldSpec.HEIGHT - 16), 2);
        check(storageField.get(adjacent).getClass() == RotatingSectionStorage.class, "adjacent nonmatching height is native");
    }

    private void checkIteration(ScientificRenderSectionStorage<Value> storage) {
        Set<Integer> indices = new HashSet<>();
        Iterator<Value> iterator = storage.iterator();
        while (iterator.hasNext()) check(indices.add(iterator.next().index), "iterator visits each slot once");
        check(indices.size() == storage.size(), "iterator includes last slot for releaseAllBuffers");
        try { iterator.next(); throw new IllegalStateException("iterator did not reject exhaustion"); }
        catch (NoSuchElementException expected) { checks++; }
        int[] visits = {0};
        storage.forEach(value -> visits[0]++);
        check(visits[0] == storage.size(), "forEach covers release slots");
        visits[0] = 0;
        storage.spliterator().forEachRemaining(value -> visits[0]++);
        check(visits[0] == storage.size(), "spliterator covers release slots");
    }

    private static long moves(ScientificRenderSectionStorage<Value> storage) {
        long moves = 0;
        for (Value value : storage) moves += value.moves;
        return moves;
    }

    private void check(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
        checks++;
    }

    private static final class Value implements RotatingSectionStorage.Value {
        private final int index;
        private long node;
        private int moves;
        private Value(int index, long node) { this.index = index; this.node = node; }
        @Override public long getSectionNode() { return node; }
        @Override public void setSectionNode(long node) { this.node = node; moves++; }
    }
}
