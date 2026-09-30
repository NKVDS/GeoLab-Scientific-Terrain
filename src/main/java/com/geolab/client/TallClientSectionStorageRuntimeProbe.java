package com.geolab.client;

import com.geolab.worldgen.height.TallWorldSpec;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.RotatingSectionStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;

/** Pinned native client storage, with inert render values: not GPU or frame-time proof. */
public final class TallClientSectionStorageRuntimeProbe {
    private TallClientSectionStorageRuntimeProbe() {}

    public record Result(int assertions, int tallEntries, int ordinaryEntries) {}

    public static Result run() {
        if (!Boolean.getBoolean("geolab.tallClientClassProbe"))
            throw new IllegalStateException("Client section probe requires the isolated client datagen run");
        int assertions = 0;
        int min = TallWorldSpec.MIN_Y >> 4;
        int max = TallWorldSpec.MAX_BLOCK_Y >> 4;
        RotatingSectionStorage<Value> tall = new RotatingSectionStorage<>(2, min, max, Value::new);
        require(tall.size() == 25 * 512, "full-height client section allocation"); assertions++;
        require(tall.height() == 512 && tall.minY() == min && tall.maxY() == max, "section bounds"); assertions++;
        int[][] centers = {{0, min, 0}, {-2, 0, -3}, {1_874_990, max, -1_874_990}};
        for (int[] center : centers) {
            SectionPos position = SectionPos.of(center[0], center[1], center[2]);
            require(tall.repositionCenter(position), "camera reposition must invalidate"); assertions++;
            require(!tall.repositionCenter(position), "unchanged camera must not invalidate"); assertions++;
            Set<Integer> indices = new HashSet<>();
            Set<Long> positions = new HashSet<>();
            for (int x = center[0] - 2; x <= center[0] + 2; x++)
                for (int z = center[2] - 2; z <= center[2] + 2; z++)
                    for (int y = min; y <= max; y++) {
                        Value value = tall.getValue(x, y, z);
                        require(value != null && value.node == SectionPos.asLong(x, y, z), "full section address");
                        require(indices.add(value.index) && positions.add(value.node), "section slots do not alias");
                        require(tall.getValueAt(new BlockPos((x << 4) + 15, (y << 4) + 15, (z << 4) + 15)) == value,
                                "BlockPos lookup retains full Y");
                        assertions += 3;
                    }
            require(indices.size() == tall.size(), "every allocated slot addressed exactly once"); assertions++;
            require(tall.getValue(center[0], min - 1, center[2]) == null
                    && tall.getValue(center[0], max + 1, center[2]) == null, "vertical bounds do not wrap"); assertions++;
            require(tall.getValue(center[0] + 3, 0, center[2]) == null, "horizontal view bounds"); assertions++;
        }
        int[] visited = {0};
        tall.forEach(value -> visited[0]++);
        require(visited[0] == tall.size(), "native forEach covers all render values"); assertions++;
        int iterated = 0;
        for (Value value : tall) iterated++;
        require(iterated == tall.size(), "native iterator omits a render value: " + iterated + "/" + tall.size()); assertions++;
        RotatingSectionStorage<Value> ordinary = new RotatingSectionStorage<>(2, -4, 19, Value::new);
        ordinary.repositionCenter(SectionPos.of(-2, 0, -3));
        require(ordinary.size() == 600 && ordinary.height() == 24, "ordinary allocation unchanged"); assertions++;
        require(ordinary.getValue(-2, 19, -3) != null && ordinary.getValue(-2, 20, -3) == null,
                "ordinary bounds unchanged"); assertions++;
        return new Result(assertions, tall.size(), ordinary.size());
    }

    private static final class Value implements RotatingSectionStorage.Value {
        private final int index;
        private long node;
        private Value(int index, long node) { this.index = index; this.node = node; }
        @Override public long getSectionNode() { return node; }
        @Override public void setSectionNode(long node) { this.node = node; }
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }
}
