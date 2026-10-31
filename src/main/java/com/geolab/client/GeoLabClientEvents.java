package com.geolab.client;

import com.geolab.GeoLab;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.neoforged.neoforge.client.event.RegisterPresetEditorsEvent;

public final class GeoLabClientEvents {
    private static final ResourceKey<WorldPreset> SCIENTIFIC_REGION_TERRAIN = ResourceKey.create(
        Registries.WORLD_PRESET,
        Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain")
    );
    private static final ResourceKey<WorldPreset> SCIENTIFIC_REGION_TERRAIN_PLAYABLE = ResourceKey.create(
        Registries.WORLD_PRESET,
        Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_playable")
    );
    private static final ResourceKey<WorldPreset> SCIENTIFIC_REGION_TERRAIN_FINITE_BEDROCK = ResourceKey.create(
        Registries.WORLD_PRESET,
        Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_playable_finite_bedrock")
    );

    private GeoLabClientEvents() {}

    public static void registerPresetEditor(RegisterPresetEditorsEvent event) {
        event.register(SCIENTIFIC_REGION_TERRAIN, ScientificTerrainPresetScreen::new);
        event.register(SCIENTIFIC_REGION_TERRAIN_PLAYABLE, ScientificTerrainPresetScreen::new);
        event.register(SCIENTIFIC_REGION_TERRAIN_FINITE_BEDROCK, ScientificTerrainPresetScreen::new);
        GeoLab.LOGGER.info("Registered Scientific Region Terrain preset editor");
    }
}


