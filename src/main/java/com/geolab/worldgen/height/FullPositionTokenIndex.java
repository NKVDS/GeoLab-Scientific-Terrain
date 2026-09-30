package com.geolab.worldgen.height;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;

/**
 * Local in-memory handles for a map whose native API accepts long keys.
 * Handles are never BlockPos encodings and must never be saved or sent.
 * Both directions retain complete coordinates; removals release both entries.
 */
public final class FullPositionTokenIndex {
    public static final long ABSENT = 0L;
    private final Map<BlockPos, Long> forward = new HashMap<>();
    private final Map<Long, BlockPos> reverse = new HashMap<>();
    private long next;

    public long retain(BlockPos position) {
        Long old = forward.get(position);
        if (old != null) return old;
        long token = Math.incrementExact(next);
        next = token;
        BlockPos copy = position.immutable();
        forward.put(copy, token);
        reverse.put(token, copy);
        return token;
    }

    public long find(BlockPos position) { return forward.getOrDefault(position, ABSENT); }

    public BlockPos resolve(long token) {
        BlockPos position = reverse.get(token);
        if (position == null) throw new IllegalStateException("Unknown full-position handle: " + token);
        return position;
    }

    public BlockPos remove(long token) {
        BlockPos position = reverse.remove(token);
        if (position == null) throw new IllegalStateException("Unknown full-position handle: " + token);
        forward.remove(position);
        return position;
    }

    public void release(BlockPos position) {
        Long token = forward.remove(position);
        if (token != null) reverse.remove(token);
    }

    public int size() { return forward.size(); }
}
