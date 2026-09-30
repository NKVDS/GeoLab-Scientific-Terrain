package com.geolab.worldgen.height.ai;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.pathfinding.ScientificPathfindingProbeSource;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;

/** Focused proof for the AI retry-cache vertical alias guard. */
public final class ScientificAiRetryCacheScopeProbe {
    private ScientificAiRetryCacheScopeProbe() {}

    public static void main(String[] args) {
        String old = System.getProperty("geolab.tallRegistryProbe");
        try {
            System.setProperty("geolab.tallRegistryProbe", "true");
            BlockGetter tall = source(true);
            Long2LongOpenHashMap cache = new Long2LongOpenHashMap();
            cache.put(11L, 101L);
            cache.put(22L, 202L);
            ScientificAiRetryCacheScope.onPosition(tall, cache, new BlockPos(7, -2000, 13));
            check(cache.isEmpty(), "first scientific adoption clears stale map");
            cache.put(11L, 101L);
            cache.put(22L, 202L);
            ScientificAiRetryCacheScope.onPosition(tall, cache, new BlockPos(8, -1490, 13));
            check(cache.size() == 2, "owner movement inside 512-block epoch retains unrelated entries");
            ScientificAiRetryCacheScope.onPosition(tall, cache, new BlockPos(7, -1488, 13));
            check(cache.size() == 2, "same scientific epoch remains lossless");
            ScientificAiRetryCacheScope.onPosition(tall, cache, new BlockPos(7, -1487 + 513, 13));
            check(cache.isEmpty(), "leaving anchored 512-block epoch clears potentially aliased retry entries");
            cache.put(33L, 303L);
            ScientificAiRetryCacheScope.onPosition(tall, cache, new BlockPos(9, -974 + 1, 13));
            check(cache.size() == 1 && cache.get(33L) == 303L,
                    "small movement in the new scientific epoch retains unrelated entries");

            BlockGetter ordinary = source(false);
            cache.put(44L, 404L);
            ScientificAiRetryCacheScope.onPosition(ordinary, cache, new BlockPos(7, 0, 13));
            ScientificAiRetryCacheScope.onPosition(ordinary, cache, new BlockPos(7, 4096, 13));
            check(cache.size() == 2, "ordinary worlds remain untouched");

            Long2LongOpenHashMap preExisting = new Long2LongOpenHashMap();
            preExisting.put(55L, 505L);
            ScientificAiRetryCacheScope.onPosition(ordinary, preExisting, new BlockPos(7, 0, 13));
            ScientificAiRetryCacheScope.onPosition(tall, preExisting, new BlockPos(7, 0, 13));
            check(preExisting.isEmpty(), "first scientific use clears stale pre-admission entries");
            cache.put(66L, 606L);
            ScientificAiRetryCacheScope.onPosition(tall, cache, new BlockPos(7, -973, 13));
            check(cache.isEmpty(), "returning from ordinary invalidates old epoch");
            cache.put(77L, 707L);
            ScientificAiRetryCacheScope.onPosition(source(true), cache, new BlockPos(7, -973, 13));
            check(cache.isEmpty(), "different scientific level identity clears stale cache");
            Long2LongOpenHashMap aliasCache = new Long2LongOpenHashMap();
            long low = new BlockPos(7, -2048, 13).asLong();
            long high = new BlockPos(7, 2048, 13).asLong();
            check(low == high, "fixture proves real vanilla packed Y alias");
            ScientificAiRetryCacheScope.onPosition(tall, aliasCache, new BlockPos(7, -2001, 13));
            aliasCache.put(low, 808L);
            // Repeated small jumps must not move the epoch anchor indefinitely.
            for (int y = -1801; y <= 1999; y += 200)
                ScientificAiRetryCacheScope.onPosition(tall, aliasCache, new BlockPos(7, y, 13));
            ScientificAiRetryCacheScope.onPosition(tall, aliasCache, new BlockPos(7, 2000, 13));
            check(!aliasCache.containsKey(high), "incremental movement cannot retain opposite-Y retry marker");
            Object goal = new Object();
            Long2LongOpenHashMap original = new Long2LongOpenHashMap();
            ScientificAiRetryCacheScope.onPosition(tall, original, new BlockPos(0, 0, 0), goal);
            Long2LongOpenHashMap replacement = new Long2LongOpenHashMap();
            replacement.put(1L, 999L);
            ScientificAiRetryCacheScope.onPosition(tall, replacement, new BlockPos(0, 1, 0), goal);
            check(replacement.get(1L) == 999L, "Bee replacement map keeps its legitimate retry countdown");
            ScientificAiRetryCacheScope.onPosition(tall, replacement, new BlockPos(0, 4096, 0), goal);
            check(replacement.isEmpty(), "stable Bee owner still clears opposite-height retry countdown");
            System.out.println("AI_RETRY_CACHE_ALIAS_GUARD_OK");
        } finally {
            if (old == null) System.clearProperty("geolab.tallRegistryProbe");
            else System.setProperty("geolab.tallRegistryProbe", old);
        }
    }

    private static BlockGetter source(boolean admitted) {
        Class<?>[] interfaces = admitted
                ? new Class<?>[]{BlockGetter.class, ScientificPathfindingProbeSource.class}
                : new Class<?>[]{BlockGetter.class};
        return (BlockGetter) Proxy.newProxyInstance(
                ScientificAiRetryCacheScopeProbe.class.getClassLoader(), interfaces,
                (proxy, method, args) -> {
                    if (method.getName().equals("getMinY")) return TallWorldSpec.MIN_Y;
                    if (method.getName().equals("getHeight")) return TallWorldSpec.HEIGHT;
                    if (method.getReturnType() == boolean.class) return false;
                    if (method.getReturnType() == int.class) return 0;
                    return null;
                });
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}

