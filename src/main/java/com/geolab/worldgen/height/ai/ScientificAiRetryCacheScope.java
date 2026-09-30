package com.geolab.worldgen.height.ai;

import com.geolab.worldgen.height.pathfinding.ScientificPathfindingScope;
import java.lang.ref.WeakReference;
import java.lang.ref.ReferenceQueue;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;

/**
 * Separates vanilla's short-lived AI retry caches at the only point where a
 * 4096-block Y alias can enter their local search window. Admission is exact
 * and ordinary levels never enter this helper.
 *
 * <p>Each POI/flower search is local (48 blocks for POIs, 5 for flowers). A
 * cache is retained inside a conservative 512-block owner-Y epoch; the full
 * candidate span is then below 4096, so two cached candidates cannot be
 * aliases. Leaving that epoch, changing level identity, or first adopting a
 * cache clears it before use.</p>
 */
public final class ScientificAiRetryCacheScope {
    private static final int OWNER_Y_EPOCH = 512;
    private static final ReferenceQueue<Object> EXPIRED = new ReferenceQueue<>();
    private static final Map<CacheIdentity, State> STATES = new HashMap<>();

    private ScientificAiRetryCacheScope() {
    }

    public static void onPosition(BlockGetter level, Map<?, ?> cache, BlockPos position) {
        onPosition(level, cache, position, cache);
    }

    /** Bee replaces its map after every failed scan; its goal is the stable owner. */
    public static void onPosition(BlockGetter level, Map<?, ?> cache, BlockPos position, Object owner) {
        boolean scientific = ScientificPathfindingScope.scientific(level);
        int y = position.getY();
        synchronized (STATES) {
            CacheIdentity expired;
            while ((expired = (CacheIdentity) EXPIRED.poll()) != null) STATES.remove(expired);
            CacheIdentity identity = new CacheIdentity(owner, null);
            if (!scientific) {
                // Never touch the ordinary map, but prevent stale epoch reuse
                // after scientific -> ordinary -> the same scientific level.
                STATES.remove(identity);
                return;
            }
            State state = STATES.get(identity);
            if (state == null) {
                cache.clear();
                STATES.put(new CacheIdentity(owner, EXPIRED), new State(level, y));
            } else if (state.level.get() != level || Math.abs((long) y - state.anchorY) > OWNER_Y_EPOCH) {
                cache.clear();
                state.level = new WeakReference<>(level);
                state.anchorY = y;
            }
        }
    }

    static int trackedStateCountForTest() {
        synchronized (STATES) {
            return STATES.size();
        }
    }

    private static final class State {
        WeakReference<BlockGetter> level;
        int anchorY;

        State(BlockGetter level, int anchorY) {
            this.level = new WeakReference<>(level);
            this.anchorY = anchorY;
        }
    }

    /** Mutable maps must be keyed by identity, never Map.equals/hashCode. */
    private static final class CacheIdentity extends WeakReference<Object> {
        private final int hash;
        CacheIdentity(Object owner, ReferenceQueue<Object> queue) {
            super(owner, queue);
            hash = System.identityHashCode(owner);
        }
        @Override public int hashCode() { return hash; }
        @Override public boolean equals(Object other) {
            return this == other || (other instanceof CacheIdentity key && get() != null && get() == key.get());
        }
    }
}
