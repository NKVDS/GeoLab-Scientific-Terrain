package com.geolab.worldgen;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.SurfaceRules;

/** Only the exact constant-STONE, fixed bare-rock surface is observationally a no-op. */
public final class ScientificSurfaceNoOp {
    private static final Identifier BARE_ROCK = Identifier.fromNamespaceAndPath("geolab", "alpine_bare_rock");
    private ScientificSurfaceNoOp() {}

    public static boolean applicable(NoiseBasedChunkGenerator generator, WorldGenRegion region,
            RandomState random, ChunkAccess chunk) {
        var settings = generator.generatorSettings().value();
        if (SharedConstants.DEBUG_DISABLE_SURFACE || SharedConstants.debugVoidTerrain(chunk.getPos())
                || chunk.getMinY() != -2048 || chunk.getHeight() != 8192
                || settings.defaultBlock() != Blocks.STONE.defaultBlockState()
                || !constantStone(settings.surfaceRule()) || !(generator.getBiomeSource() instanceof FixedBiomeSource fixed)
                || fixed.possibleBiomes().size() != 1
                || !fixed.possibleBiomes().iterator().next().is(net.minecraft.resources.ResourceKey.create(Registries.BIOME, BARE_ROCK)))
            return false;
        var densities = ScientificChunkMapRuntimeBinder.findDensities(random);
        if (densities.isEmpty() || densities.getFirst().generationRevision() != ScientificGenerationBridge.GENERATION_REVISION)
            return false;
        var bridge = densities.getFirst().requireScientificPublication();
        for (var density : densities)
            if (density.generationRevision() != ScientificGenerationBridge.GENERATION_REVISION
                    || density.requireScientificPublication() != bridge) return false;
        bridge.requireWorld(region);
        bridge.approvalFingerprint();
        // BiomeManager can read edited/saved neighbors, not just the fixed source.
        var actualBiomes = new java.util.HashSet<net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>>();
        var center = region.getCenter();
        for (int z = center.z() - 1; z <= center.z() + 1; z++)
            for (int x = center.x() - 1; x <= center.x() + 1; x++)
                region.getChunk(x, z).collectBiomesInPalette(actualBiomes);
        if (!noSurfaceExtensions(actualBiomes)) return false;
        return true;
    }

    static boolean constantStone(SurfaceRules.RuleSource source) {
        var stone = SurfaceRules.state(Blocks.STONE.defaultBlockState());
        return source.equals(stone) || source.equals(SurfaceRules.sequence(stone));
    }

    static boolean noSurfaceExtensions(java.util.Set<net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>> biomes) {
        return !biomes.isEmpty() && biomes.stream().noneMatch(biome ->
                biome.is(net.minecraft.world.level.biome.Biomes.ERODED_BADLANDS)
                || biome.is(net.minecraft.world.level.biome.Biomes.FROZEN_OCEAN)
                || biome.is(net.minecraft.world.level.biome.Biomes.DEEP_FROZEN_OCEAN));
    }
}
