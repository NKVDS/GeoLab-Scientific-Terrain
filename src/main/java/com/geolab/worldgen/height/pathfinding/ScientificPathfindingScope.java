package com.geolab.worldgen.height.pathfinding;

import com.geolab.worldgen.height.TallWorldSpec;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.PathNavigationRegion;

/** Exact admission predicate for tall pathfinding caches; ordinary levels stay vanilla. */
public final class ScientificPathfindingScope {
    private static final ResourceKey<net.minecraft.world.level.dimension.DimensionType> TYPE =
            ResourceKey.create(Registries.DIMENSION_TYPE,
                    Identifier.fromNamespaceAndPath("geolab", "scientific_tall_overworld"));

    private ScientificPathfindingScope() {
    }

    public static boolean scientific(BlockGetter level) {
        if (Boolean.getBoolean("geolab.tallRegistryProbe")
                && level instanceof ScientificPathfindingProbeSource
                && level.getMinY() == TallWorldSpec.MIN_Y
                && level.getHeight() == TallWorldSpec.HEIGHT) return true;
        if (level instanceof PathNavigationRegion region
                && region instanceof ScientificPathfindingLevelAccess access)
            return scientific(access.geolab$pathfindingLevel());
        if (level instanceof Level world) return scientific(world);
        // Only the disposable in-process QA probe may admit an artificial source.
        return Boolean.getBoolean("geolab.tallRegistryProbe")
                && level instanceof ScientificPathfindingProbeSource
                && level.getMinY() == TallWorldSpec.MIN_Y
                && level.getHeight() == TallWorldSpec.HEIGHT;
    }

    public static boolean scientific(CollisionGetter level) {
        return scientific((BlockGetter) level);
    }

    private static boolean scientific(Level world) {
        return world.dimension().equals(Level.OVERWORLD)
                && world.dimensionTypeRegistration().is(TYPE)
                && world.getMinY() == TallWorldSpec.MIN_Y
                && world.getHeight() == TallWorldSpec.HEIGHT;
    }

    public static int slot(int x, int y, int z) {
        int h = x * 0x9E3779B9 + y * 0x85EBCA6B + z * 0xC2B2AE35;
        h ^= h >>> 16;
        return h & 4095;
    }
}
