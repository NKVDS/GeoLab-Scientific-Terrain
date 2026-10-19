package com.geolab.qa.materials;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.SurfaceRules;

/** Real engine rule equality, including decoded record semantics, not JSON string matching. */
public final class ScientificSurfaceNoOpProbe {
    public static void verify() throws Exception {
        var stone = SurfaceRules.state(Blocks.STONE.defaultBlockState());
        require(constantStone(stone));
        require(constantStone(SurfaceRules.sequence(stone)));
        require(!constantStone(SurfaceRules.state(Blocks.SANDSTONE.defaultBlockState())));
        require(!constantStone(SurfaceRules.sequence(stone, stone)));
        require(!constantStone(SurfaceRules.ifTrue(SurfaceRules.ON_FLOOR, stone)));
        require(!constantStone(SurfaceRules.sequence(SurfaceRules.ifTrue(SurfaceRules.ON_FLOOR, stone))));
        var decoded = SurfaceRules.RuleSource.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,
                com.google.gson.JsonParser.parseString("{\"type\":\"minecraft:sequence\",\"sequence\":[{\"type\":\"minecraft:block\",\"result_state\":{\"Name\":\"minecraft:stone\"}}]}"))
                .getOrThrow();
        require(constantStone(decoded));
        var lookup = net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME);
        require(!noSurfaceExtensions(java.util.Set.of()));
        require(!noSurfaceExtensions(java.util.Set.of(lookup.getOrThrow(net.minecraft.world.level.biome.Biomes.FROZEN_OCEAN))));
        require(!noSurfaceExtensions(java.util.Set.of(lookup.getOrThrow(net.minecraft.world.level.biome.Biomes.ERODED_BADLANDS))));
        require(noSurfaceExtensions(java.util.Set.of(lookup.getOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS))));
        require(!noSurfaceExtensions(java.util.Set.of(lookup.getOrThrow(net.minecraft.world.level.biome.Biomes.DEEP_FROZEN_OCEAN))));
        require(!noSurfaceExtensions(java.util.Set.of(lookup.getOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS),
                lookup.getOrThrow(net.minecraft.world.level.biome.Biomes.FROZEN_OCEAN))));
        com.geolab.GeoLab.LOGGER.info("SURFACE_NO_OP_RULE_PROBE_OK checks=13 conditional_and_foreign_rules_and_extension_biomes_preserved=true");
    }
    private static boolean constantStone(SurfaceRules.RuleSource source) throws Exception {
        var method = com.geolab.worldgen.ScientificSurfaceNoOp.class.getDeclaredMethod("constantStone", SurfaceRules.RuleSource.class);
        method.setAccessible(true);
        return (boolean) method.invoke(null, source);
    }
    private static boolean noSurfaceExtensions(java.util.Set<net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>> biomes) throws Exception {
        var method = com.geolab.worldgen.ScientificSurfaceNoOp.class.getDeclaredMethod("noSurfaceExtensions", java.util.Set.class);
        method.setAccessible(true);
        return (boolean) method.invoke(null, biomes);
    }
    private static void require(boolean condition) { if (!condition) throw new AssertionError("Surface no-op scope differs"); }
}
