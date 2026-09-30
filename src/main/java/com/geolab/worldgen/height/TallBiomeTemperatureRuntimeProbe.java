package com.geolab.worldgen.height;

import com.geolab.worldgen.BiomeTemperatureCacheScope;
import it.unimi.dsi.fastutil.longs.Long2FloatLinkedOpenHashMap;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;

/** Exercises the transformed private Biome temperature path on a real host biome. */
public final class TallBiomeTemperatureRuntimeProbe {
    private static final int X = 13;
    private static final int Z = -29;
    private static final int[] SEA_LEVELS = {0, 63, 128};
    private static final int[] HIGH_Y = {2048, 4096, TallWorldSpec.MAX_BLOCK_Y};

    private TallBiomeTemperatureRuntimeProbe() {}

    public record Result(int assertions, int seaLevels, int highCoordinates) {}

    /** Caller must supply a loaded host registry biome after Mixin transformation. */
    public static Result run(Biome biome) {
        if (biome == null) throw new IllegalArgumentException("Biome is required");
        try {
            Method cached = method("getTemperature");
            Method adjusted = method("getHeightAdjustedTemperature");
            Field cacheField = Biome.class.getDeclaredField("temperatureCache");
            cacheField.setAccessible(true);
            @SuppressWarnings("unchecked")
            ThreadLocal<Long2FloatLinkedOpenHashMap> holder =
                    (ThreadLocal<Long2FloatLinkedOpenHashMap>) cacheField.get(biome);
            Long2FloatLinkedOpenHashMap previous = holder.get();
            Long2FloatLinkedOpenHashMap cache = new Long2FloatLinkedOpenHashMap();
            cache.defaultReturnValue(Float.NaN);
            int assertions = 0;
            // This Biome can be shared by normal/tall dimensions. Swap only
            // the current thread's cache, then restore its original map.
            holder.set(cache);
            try {
                for (int seaLevel : SEA_LEVELS) {
                    for (int highY : HIGH_Y) {
                        cache.clear();
                        assertions += pair(biome, cached, adjusted, cache,
                                new BlockPos(X, highY - 4096, Z),
                                new BlockPos(X, highY, Z), seaLevel);
                    }
                    cache.clear();
                    assertions += pair(biome, cached, adjusted, cache,
                            new BlockPos(X, -2048, Z), new BlockPos(X, 2048, Z), seaLevel);
                    cache.clear();
                    assertions += distinctSeaLevel(biome, cached, adjusted, cache, seaLevel);
                }
            } finally {
                holder.set(previous);
            }
            return new Result(assertions, SEA_LEVELS.length, HIGH_Y.length);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Biome temperature probe cannot access pinned 26.2 methods", failure);
        }
    }

    private static int pair(Biome biome, Method cached, Method adjusted,
                            Long2FloatLinkedOpenHashMap cache, BlockPos low, BlockPos high, int seaLevel) {
        check(low.asLong() == high.asLong(), "fixture does not alias Y=" + low.getY() + "/" + high.getY());
        check(!BiomeTemperatureCacheScope.requiresUncachedY(low.getY())
                        && BiomeTemperatureCacheScope.requiresUncachedY(high.getY()),
                "fixture not split by cache boundary");
        float lowExpected = invoke(adjusted, biome, low, seaLevel);
        float highExpected = invoke(adjusted, biome, high, seaLevel);
        check(Float.floatToIntBits(lowExpected) != Float.floatToIntBits(highExpected),
                "height adjustment indistinguishable at sea level " + seaLevel);
        float highFirst = invoke(cached, biome, high, seaLevel);
        check(same(highFirst, highExpected) && cache.size() == 0, "high-first polluted cache");
        float lowActual = invoke(cached, biome, low, seaLevel);
        check(same(lowActual, lowExpected) && cache.size() == 1, "low cache entry missing");
        float highAfterLow = invoke(cached, biome, high, seaLevel);
        check(same(highAfterLow, highExpected) && cache.size() == 1, "high-after-low aliased");
        float lowAfterHigh = invoke(cached, biome, low, seaLevel);
        check(same(lowAfterHigh, lowExpected) && cache.size() == 1, "low cache overwritten");
        check(same(cache.get(low.asLong()), lowExpected), "cache retained wrong value");
        return 8;
    }

    private static int distinctSeaLevel(Biome biome, Method cached, Method adjusted,
                                        Long2FloatLinkedOpenHashMap cache, int seaLevel) {
        BlockPos high = new BlockPos(X, 4096, Z);
        float expected = invoke(adjusted, biome, high, seaLevel);
        float next = invoke(adjusted, biome, high, seaLevel + 23);
        check(!same(expected, next), "fixture sea levels do not affect height correction");
        check(same(invoke(cached, biome, high, seaLevel), expected), "first sea level aliased");
        check(same(invoke(cached, biome, high, seaLevel + 23), next), "second sea level aliased");
        check(cache.isEmpty(), "high-only sea levels polluted cache");
        return 4;
    }

    private static Method method(String name) throws NoSuchMethodException {
        Method method = Biome.class.getDeclaredMethod(name, BlockPos.class, int.class);
        method.setAccessible(true);
        return method;
    }

    private static float invoke(Method method, Biome biome, BlockPos pos, int seaLevel) {
        try {
            return ((Float) method.invoke(biome, pos, seaLevel)).floatValue();
        } catch (IllegalAccessException | InvocationTargetException failure) {
            throw new IllegalStateException("Biome temperature invocation failed at Y=" + pos.getY(), failure);
        }
    }

    private static boolean same(float a, float b) {
        return Float.floatToIntBits(a) == Float.floatToIntBits(b);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new IllegalStateException("Tall biome temperature probe: " + message);
    }
}
