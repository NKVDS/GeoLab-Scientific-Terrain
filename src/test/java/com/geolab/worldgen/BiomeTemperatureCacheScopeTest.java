package com.geolab.worldgen;

/** Regression tests for the coordinate-only temperature-cache scope. */
public final class BiomeTemperatureCacheScopeTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static int packedY(int y) {
        return y & ((1 << BiomeTemperatureCacheScope.PACKED_Y_LENGTH) - 1);
    }

    public static void main(String[] args) {
        check(BiomeTemperatureCacheScope.PACKED_MIN_Y == -2048, "unexpected packed minimum");
        check(BiomeTemperatureCacheScope.PACKED_MAX_Y == 2047, "unexpected packed maximum");
        check(!BiomeTemperatureCacheScope.requiresUncachedY(-2048),
                "packed minimum changed ordinary semantics");
        check(!BiomeTemperatureCacheScope.requiresUncachedY(2047),
                "packed maximum changed ordinary semantics");
        check(BiomeTemperatureCacheScope.requiresUncachedY(2048),
                "first high-Y alias was not bypassed");
        check(BiomeTemperatureCacheScope.requiresUncachedY(6143),
                "scientific top was not bypassed");
        check(BiomeTemperatureCacheScope.requiresUncachedY(-2049),
                "below packed range was not bypassed");

        // The collision that motivated this scope: vanilla's packed key cannot
        // distinguish these Y values, while the biome's height adjustment can.
        check(packedY(2048) == packedY(-2048),
                "first regression fixture no longer aliases as expected");
        check(packedY(4096) == packedY(0),
                "second regression fixture no longer aliases as expected");
        System.out.println("BiomeTemperatureCacheScopeTest passed");
    }
}