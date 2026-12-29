package com.geolab.mixin;

import com.geolab.GeoLab;
import com.geolab.worldgen.height.TallWorldAdmission;
import com.geolab.worldgen.height.TallWorldProductionAdmission;
import com.geolab.worldgen.height.TallWorldRecipeGate;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.v5.S2SeededAlpineChunkGenerator;
import com.geolab.worldgen.v5.V5S1ProductionAdmission;
import com.geolab.worldgen.v5.V5S1ChunkGenerator;
import com.geolab.worldgen.v5.V5S1SceneGenerator;
import com.geolab.worldgen.v6.carrier.V6ChunkGenerator;
import com.geolab.worldgen.v6.carrier.V6ProductionAdmission;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Guard actual client creation, even when the preset editor was never opened. */
@Mixin(CreateWorldScreen.class)
abstract class CreateWorldScreenTallWorldGateMixin {
    @Unique private static final ResourceKey<WorldPreset> SCIENTIFIC_PRESET = ResourceKey.create(
        Registries.WORLD_PRESET,
        Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain")
    );
    @Unique private static final ResourceKey<WorldPreset> SCIENTIFIC_PLAYABLE_PRESET = ResourceKey.create(
        Registries.WORLD_PRESET,
        Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_playable")
    );
    @Unique private static final ResourceKey<WorldPreset> SCIENTIFIC_FINITE_BEDROCK_PRESET = ResourceKey.create(
        Registries.WORLD_PRESET,
        Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_playable_finite_bedrock")
    );
    @Unique private static final ResourceKey<WorldPreset> SCIENTIFIC_HANGING_VALLEY_PRESET = ResourceKey.create(
        Registries.WORLD_PRESET,
        Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_playable_hanging_valley")
    );
    @Unique private static final ResourceKey<WorldPreset> SCIENTIFIC_HANGING_VALLEY_FINITE_PRESET = ResourceKey.create(
        Registries.WORLD_PRESET,
        Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_hanging_valley_finite")
    );
    @Unique private static final ResourceKey<WorldPreset> SCIENTIFIC_VALLEY_FILL_PRESET = ResourceKey.create(
        Registries.WORLD_PRESET,
        Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_playable_valley_fill")
    );
    @Unique private static final ResourceKey<WorldPreset> SCIENTIFIC_VALLEY_FILL_FINITE_PRESET = ResourceKey.create(
        Registries.WORLD_PRESET,
        Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_valley_fill_finite")
    );
    @Unique private static final ResourceKey<WorldPreset> SCIENTIFIC_FINITE_SOURCE_FILL_PRESET = ResourceKey.create(
        Registries.WORLD_PRESET,
        Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_playable_finite_source_fill")
    );
    @Unique private static final ResourceKey<WorldPreset> SCIENTIFIC_FINITE_SOURCE_FILL_FINITE_PRESET = ResourceKey.create(
        Registries.WORLD_PRESET,
        Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_finite_source_fill")
    );
    @Unique private static final ResourceKey<DimensionType> SCIENTIFIC_TALL_DIMENSION = ResourceKey.create(
        Registries.DIMENSION_TYPE,
        Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_tall_overworld")
    );
    @Unique private static final ResourceKey<WorldPreset> SHELTERED_SNOW = ResourceKey.create(
        Registries.WORLD_PRESET, Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_playable_sheltered_snow"));
    @Unique private static final ResourceKey<WorldPreset> SHELTERED_SNOW_FINITE = ResourceKey.create(
        Registries.WORLD_PRESET, Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_sheltered_snow_finite"));
    @Unique private static final ResourceKey<WorldPreset> HETEROGENEOUS_SNOW = ResourceKey.create(
        Registries.WORLD_PRESET, Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_playable_heterogeneous_snow"));
    @Unique private static final ResourceKey<WorldPreset> HETEROGENEOUS_SNOW_FINITE = ResourceKey.create(
        Registries.WORLD_PRESET, Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_heterogeneous_snow_finite"));
    @Unique private static final ResourceKey<WorldPreset> EXPANDED_DRAINING = ResourceKey.create(
        Registries.WORLD_PRESET, Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_playable_expanded_draining"));
    @Unique private static final ResourceKey<WorldPreset> EXPANDED_DRAINING_FINITE = ResourceKey.create(
        Registries.WORLD_PRESET, Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_region_terrain_expanded_draining_finite"));
    @Unique private static final ResourceKey<WorldPreset> S2_SEEDED_ALPINE = ResourceKey.create(
        Registries.WORLD_PRESET, Identifier.fromNamespaceAndPath(GeoLab.MODID, "s2_seeded_alpine"));
    @Unique private static final ResourceKey<WorldPreset> V6_SCIENTIFIC_TERRAIN = ResourceKey.create(
        Registries.WORLD_PRESET, Identifier.fromNamespaceAndPath(GeoLab.MODID, "v6_scientific_terrain"));
    @Unique private static final ResourceKey<NoiseGeneratorSettings> SCIENTIFIC_TALL_NOISE = ResourceKey.create(
        Registries.NOISE_SETTINGS,
        Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_tall_bare_rock")
    );

    @Shadow @Final private WorldCreationUiState uiState;
    @Shadow private boolean recreated;

    @Inject(method = "onCreate", at = @At("HEAD"), cancellable = true)
    private void geolab$requireTallWorldBeforeCreation(CallbackInfo callback) {
        Holder<WorldPreset> selectedPreset = this.uiState.getWorldType().preset();
        boolean scientificPreset = selectedPreset != null
                && (selectedPreset.is(SCIENTIFIC_PRESET) || selectedPreset.is(SCIENTIFIC_PLAYABLE_PRESET)
                    || selectedPreset.is(SCIENTIFIC_FINITE_BEDROCK_PRESET)
                    || selectedPreset.is(SCIENTIFIC_HANGING_VALLEY_PRESET)
                    || selectedPreset.is(SCIENTIFIC_HANGING_VALLEY_FINITE_PRESET)
                    || selectedPreset.is(SCIENTIFIC_VALLEY_FILL_PRESET)
                    || selectedPreset.is(SCIENTIFIC_VALLEY_FILL_FINITE_PRESET)
                    || selectedPreset.is(SCIENTIFIC_FINITE_SOURCE_FILL_PRESET)
                    || selectedPreset.is(SCIENTIFIC_FINITE_SOURCE_FILL_FINITE_PRESET)
                    || selectedPreset.is(SHELTERED_SNOW) || selectedPreset.is(SHELTERED_SNOW_FINITE)
                    || selectedPreset.is(HETEROGENEOUS_SNOW) || selectedPreset.is(HETEROGENEOUS_SNOW_FINITE)
                    || selectedPreset.is(EXPANDED_DRAINING) || selectedPreset.is(EXPANDED_DRAINING_FINITE)
                    || selectedPreset.is(S2_SEEDED_ALPINE)
                    || selectedPreset.is(V6_SCIENTIFIC_TERRAIN));
        boolean recreatedScientificWorld = this.recreated && geolab$hasScientificTallDimensions(
            this.uiState.getSettings().selectedDimensions());
        if (!scientificPreset && !recreatedScientificWorld) return;

        TallWorldSpec recipe = TallWorldRecipeGate.require(TallWorldSpec.SCIENTIFIC_REGION_PRESET);
        boolean v6Preset = selectedPreset != null && selectedPreset.is(V6_SCIENTIFIC_TERRAIN);
        boolean s2Preset = selectedPreset != null && selectedPreset.is(S2_SEEDED_ALPINE);
        boolean v5Preset = selectedPreset != null && (selectedPreset.is(SCIENTIFIC_PLAYABLE_PRESET)
                || selectedPreset.is(SCIENTIFIC_FINITE_BEDROCK_PRESET)
                || selectedPreset.is(SCIENTIFIC_HANGING_VALLEY_PRESET)
                || selectedPreset.is(SCIENTIFIC_HANGING_VALLEY_FINITE_PRESET)
                || selectedPreset.is(SCIENTIFIC_VALLEY_FILL_PRESET)
                || selectedPreset.is(SCIENTIFIC_VALLEY_FILL_FINITE_PRESET)
                || selectedPreset.is(SCIENTIFIC_FINITE_SOURCE_FILL_PRESET)
                || selectedPreset.is(SCIENTIFIC_FINITE_SOURCE_FILL_FINITE_PRESET)
                || selectedPreset.is(SHELTERED_SNOW) || selectedPreset.is(SHELTERED_SNOW_FINITE)
                || selectedPreset.is(HETEROGENEOUS_SNOW) || selectedPreset.is(HETEROGENEOUS_SNOW_FINITE)
                || selectedPreset.is(EXPANDED_DRAINING) || selectedPreset.is(EXPANDED_DRAINING_FINITE));
        boolean heterogeneous = selectedPreset != null && (selectedPreset.is(HETEROGENEOUS_SNOW)
                || selectedPreset.is(HETEROGENEOUS_SNOW_FINITE));
        boolean expanded = selectedPreset != null && (selectedPreset.is(EXPANDED_DRAINING)
                || selectedPreset.is(EXPANDED_DRAINING_FINITE));
        boolean snowPlayable = selectedPreset != null && (selectedPreset.is(SHELTERED_SNOW)
                || selectedPreset.is(HETEROGENEOUS_SNOW) || selectedPreset.is(EXPANDED_DRAINING));
        boolean snowFinite = selectedPreset != null && (selectedPreset.is(SHELTERED_SNOW_FINITE)
                || selectedPreset.is(HETEROGENEOUS_SNOW_FINITE) || selectedPreset.is(EXPANDED_DRAINING_FINITE));
        String expectedSnowModel = expanded ? V5S1SceneGenerator.EXPANDED_DRAINING_MODEL_VERSION
                : heterogeneous ? V5S1SceneGenerator.HETEROGENEOUS_SNOW_MODEL_VERSION
                : V5S1SceneGenerator.SHELTERED_SNOW_MODEL_VERSION;
        boolean snowMatches = !(snowPlayable || snowFinite) || this.uiState.getSettings().selectedDimensions()
                .get(LevelStem.OVERWORLD).map(stem -> stem.generator() instanceof V5S1ChunkGenerator generator
                        && expectedSnowModel.equals(generator.modelVersion())
                        && generator.isPlayable() == snowPlayable).orElse(false);
        boolean s2Matches = !s2Preset || this.uiState.getSettings().selectedDimensions()
                .get(LevelStem.OVERWORLD).map(stem -> stem.generator() instanceof S2SeededAlpineChunkGenerator generator
                        && S2SeededAlpineChunkGenerator.isSupportedModel(generator.modelVersion())).orElse(false);
        boolean v6Matches = !v6Preset || this.uiState.getSettings().selectedDimensions()
                .get(LevelStem.OVERWORLD).map(stem -> stem.generator() instanceof V6ChunkGenerator).orElse(false);
        var capabilities = v6Preset ? V6ProductionAdmission.capabilities()
                : (v5Preset || s2Preset) ? V5S1ProductionAdmission.capabilities()
                : TallWorldProductionAdmission.capabilities();
        if (snowMatches && s2Matches && v6Matches && TallWorldAdmission.canCommit(TallWorldSpec.SCIENTIFIC_REGION_PRESET,
                recipe, capabilities, false)) return;

        callback.cancel();
        GeoLab.LOGGER.warn("Scientific region world creation blocked: preset identity mismatch or engine not admitted");
        CreateWorldScreen createScreen = (CreateWorldScreen) (Object) this;
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.setScreenAndShow(new AlertScreen(
            () -> minecraft.setScreenAndShow(createScreen),
            Component.translatable("geolab.tall_world.creation_blocked.title"),
            Component.translatable("geolab.tall_world.creation_blocked.message")
        ));
    }

    @Unique
    private boolean geolab$hasScientificTallDimensions(WorldDimensions dimensions) {
        return dimensions.get(LevelStem.OVERWORLD)
            .map(stem -> stem.type().is(SCIENTIFIC_TALL_DIMENSION)
                || stem.generator() instanceof NoiseBasedChunkGenerator generator
                    && generator.generatorSettings().is(SCIENTIFIC_TALL_NOISE))
            .orElse(false);
    }
}
