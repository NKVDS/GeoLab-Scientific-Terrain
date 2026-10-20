package com.geolab.worldgen;

import com.geolab.worldgen.metre.StagedMetrePatch;

/**
 * Engine-independent addressing for the existing seeded V4 publication regions.
 * These partitions locate stored evidence; they do not prescribe landforms.
 * Keep the long intermediates, floor division and exact integer conversions:
 * negative coordinates and out-of-world support must retain their saved semantics.
 */
public final class SeededV4RegionAddressing {
    public static final StagedMetrePatch.Bounds SUPPORT = new StagedMetrePatch.Bounds(-1024, -512, 2048, 1024);

    private SeededV4RegionAddressing() {}

    public record RegionKey(int x, int z) {}

    public static boolean contains(int x, int z) {
        return x >= SUPPORT.minX() && z >= SUPPORT.minZ()
                && x < SUPPORT.minX() + SUPPORT.width() && z < SUPPORT.minZ() + SUPPORT.depth();
    }

    public static RegionKey regionAt(int x, int z) {
        return new RegionKey(Math.toIntExact(Math.floorDiv((long) x - SUPPORT.minX(), SUPPORT.width())),
                Math.toIntExact(Math.floorDiv((long) z - SUPPORT.minZ(), SUPPORT.depth())));
    }

    public static StagedMetrePatch.Bounds support(RegionKey key) {
        return new StagedMetrePatch.Bounds(
                Math.toIntExact((long) SUPPORT.minX() + (long) key.x() * SUPPORT.width()),
                Math.toIntExact((long) SUPPORT.minZ() + (long) key.z() * SUPPORT.depth()),
                SUPPORT.width(), SUPPORT.depth());
    }
}
