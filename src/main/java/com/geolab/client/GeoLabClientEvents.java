package com.geolab.client;

import com.geolab.GeoLab;
import com.geolab.client.gui.PlanetaryHeaderBanner;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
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
    private static final ResourceKey<WorldPreset> SCIENTIFIC_REGION_TERRAIN_HANGING_VALLEY = ResourceKey.create(
        Registries.WORLD_PRESET,
        Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_playable_hanging_valley")
    );
    private static final ResourceKey<WorldPreset> SCIENTIFIC_REGION_TERRAIN_HANGING_VALLEY_FINITE = ResourceKey.create(
        Registries.WORLD_PRESET,
        Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_hanging_valley_finite")
    );
    private static final ResourceKey<WorldPreset> SCIENTIFIC_REGION_TERRAIN_VALLEY_FILL = ResourceKey.create(
        Registries.WORLD_PRESET,
        Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_playable_valley_fill")
    );
    private static final ResourceKey<WorldPreset> SCIENTIFIC_REGION_TERRAIN_VALLEY_FILL_FINITE = ResourceKey.create(
        Registries.WORLD_PRESET,
        Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_valley_fill_finite")
    );
    private static final ResourceKey<WorldPreset> SCIENTIFIC_REGION_TERRAIN_FINITE_SOURCE_FILL = ResourceKey.create(
        Registries.WORLD_PRESET,
        Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_playable_finite_source_fill")
    );
    private static final ResourceKey<WorldPreset> SCIENTIFIC_REGION_TERRAIN_FINITE_SOURCE_FILL_FINITE = ResourceKey.create(
        Registries.WORLD_PRESET,
        Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_finite_source_fill")
    );
    private static final ResourceKey<WorldPreset> SHELTERED_SNOW = ResourceKey.create(
        Registries.WORLD_PRESET, Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_playable_sheltered_snow"));
    private static final ResourceKey<WorldPreset> SHELTERED_SNOW_FINITE = ResourceKey.create(
        Registries.WORLD_PRESET, Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_sheltered_snow_finite"));
    private static final ResourceKey<WorldPreset> HETEROGENEOUS_SNOW = ResourceKey.create(
        Registries.WORLD_PRESET, Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_playable_heterogeneous_snow"));
    private static final ResourceKey<WorldPreset> HETEROGENEOUS_SNOW_FINITE = ResourceKey.create(
        Registries.WORLD_PRESET, Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_heterogeneous_snow_finite"));
    private static final ResourceKey<WorldPreset> EXPANDED_DRAINING = ResourceKey.create(
        Registries.WORLD_PRESET, Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_playable_expanded_draining"));
    private static final ResourceKey<WorldPreset> EXPANDED_DRAINING_FINITE = ResourceKey.create(
        Registries.WORLD_PRESET, Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_expanded_draining_finite"));
    public static final ResourceKey<WorldPreset> S2_SEEDED_ALPINE = ResourceKey.create(
        Registries.WORLD_PRESET,
        Identifier.fromNamespaceAndPath(GeoLab.MODID, "s2_seeded_alpine")
    );
    public static final ResourceKey<WorldPreset> V6_SCIENTIFIC_TERRAIN = ResourceKey.create(
        Registries.WORLD_PRESET,
        Identifier.fromNamespaceAndPath(GeoLab.MODID, "v6_scientific_terrain")
    );

    private GeoLabClientEvents() {}

    public static void init() {
        PlanetaryHeaderBanner.init();
    }

    public static void registerPresetEditor(RegisterPresetEditorsEvent event) {
        event.register(SCIENTIFIC_REGION_TERRAIN, ScientificTerrainPresetScreen::new);
        event.register(SCIENTIFIC_REGION_TERRAIN_PLAYABLE, ScientificTerrainPresetScreen::new);
        event.register(SCIENTIFIC_REGION_TERRAIN_FINITE_BEDROCK, ScientificTerrainPresetScreen::new);
        event.register(SCIENTIFIC_REGION_TERRAIN_HANGING_VALLEY, ScientificTerrainPresetScreen::new);
        event.register(SCIENTIFIC_REGION_TERRAIN_HANGING_VALLEY_FINITE, ScientificTerrainPresetScreen::new);
        event.register(SCIENTIFIC_REGION_TERRAIN_VALLEY_FILL, ScientificTerrainPresetScreen::new);
        event.register(SCIENTIFIC_REGION_TERRAIN_VALLEY_FILL_FINITE, ScientificTerrainPresetScreen::new);
        event.register(SCIENTIFIC_REGION_TERRAIN_FINITE_SOURCE_FILL, ScientificTerrainPresetScreen::new);
        event.register(SCIENTIFIC_REGION_TERRAIN_FINITE_SOURCE_FILL_FINITE, ScientificTerrainPresetScreen::new);
        event.register(SHELTERED_SNOW, ScientificTerrainPresetScreen::new);
        event.register(SHELTERED_SNOW_FINITE, ScientificTerrainPresetScreen::new);
        event.register(HETEROGENEOUS_SNOW, ScientificTerrainPresetScreen::new);
        event.register(HETEROGENEOUS_SNOW_FINITE, ScientificTerrainPresetScreen::new);
        event.register(EXPANDED_DRAINING, ScientificTerrainPresetScreen::new);
        event.register(EXPANDED_DRAINING_FINITE, ScientificTerrainPresetScreen::new);
        event.register(S2_SEEDED_ALPINE, ScientificTerrainPresetScreen::new);
        event.register(V6_SCIENTIFIC_TERRAIN, ScientificTerrainPresetScreen::new);
        GeoLab.LOGGER.info("Registered Scientific Region Terrain, S2 Seeded Alpine, and V6 Scientific Terrain preset editors");
    }

    public static void registerCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("geolab")
                .then(Commands.literal("survey").executes(c -> {
                    if (com.geolab.client.gui.FieldSurveyHud.cycleMode()) return 1;
                    c.getSource().sendFailure(Component.literal("地貌识别需要已连接的 V6 主世界。"));
                    return 0;
                }))
                .then(Commands.literal("planet")
                        .executes(c -> {
                            PlanetaryHeaderBanner.trigger();
                            c.getSource().sendSuccess(() -> Component.literal("GeoLab 行星定位横幅已激活"), false);
                            return 1;
                        })
                        .then(Commands.argument("mode", StringArgumentType.word()).executes(c -> {
                            String mode = StringArgumentType.getString(c, "mode");
                            if ("pin".equalsIgnoreCase(mode) || "toggle".equalsIgnoreCase(mode)) {
                                boolean nowPinned = PlanetaryHeaderBanner.togglePinned();
                                c.getSource().sendSuccess(() -> Component.literal(
                                        nowPinned ? "GeoLab 行星定位横幅已设为 [常驻显示]" : "GeoLab 行星定位横幅已隐藏"), false);
                            } else if ("hide".equalsIgnoreCase(mode) || "off".equalsIgnoreCase(mode)) {
                                PlanetaryHeaderBanner.hide();
                                c.getSource().sendSuccess(() -> Component.literal("GeoLab 行星定位横幅已隐藏"), false);
                            } else {
                                PlanetaryHeaderBanner.trigger();
                                c.getSource().sendSuccess(() -> Component.literal("GeoLab 行星定位横幅已激活"), false);
                            }
                            return 1;
                        }))));
    }
}
