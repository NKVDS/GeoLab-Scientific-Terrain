package com.geolab.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;

/**
 * Vanilla ice/snow blocks, but generation-owned environmental placement.
 * This is a prevention policy, not a tick-based restorer: player block edits,
 * mining, liquid interactions and unrelated biomes retain their normal behavior.
 *
 * Target API verified against minecraft-patched-26.2.0.76-sources.jar:
 * Biome.shouldFreeze/shouldSnow and IceBlock/SnowLayerBlock.randomTick.
 */
public final class StaticClimateControl {
    public static final TagKey<Biome> MANAGED_BIOMES = TagKey.create(Registries.BIOME,
            Identifier.fromNamespaceAndPath("geolab", "static_climate"));

    private StaticClimateControl() {}

    public static boolean isManaged(LevelReader level, BlockPos pos) {
        return level.getBiome(pos).is(MANAGED_BIOMES);
    }
}
