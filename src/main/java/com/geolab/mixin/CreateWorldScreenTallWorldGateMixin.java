package com.geolab.mixin;

import com.geolab.GeoLab;
import com.geolab.worldgen.height.TallWorldAdmission;
import com.geolab.worldgen.height.TallWorldProductionAdmission;
import com.geolab.worldgen.height.TallWorldRecipeGate;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.v5.V5S1ProductionAdmission;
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
    @Unique private static final ResourceKey<DimensionType> SCIENTIFIC_TALL_DIMENSION = ResourceKey.create(
        Registries.DIMENSION_TYPE,
        Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_tall_overworld")
    );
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
                    || selectedPreset.is(SCIENTIFIC_FINITE_BEDROCK_PRESET));
        boolean recreatedScientificWorld = this.recreated && geolab$hasScientificTallDimensions(
            this.uiState.getSettings().selectedDimensions());
        if (!scientificPreset && !recreatedScientificWorld) return;

        TallWorldSpec recipe = TallWorldRecipeGate.require(TallWorldSpec.SCIENTIFIC_REGION_PRESET);
        boolean v5Preset = selectedPreset != null && (selectedPreset.is(SCIENTIFIC_PLAYABLE_PRESET)
                || selectedPreset.is(SCIENTIFIC_FINITE_BEDROCK_PRESET));
        var capabilities = v5Preset ? V5S1ProductionAdmission.capabilities()
                : TallWorldProductionAdmission.capabilities();
        if (TallWorldAdmission.canCommit(TallWorldSpec.SCIENTIFIC_REGION_PRESET,
                recipe, capabilities, false)) return;

        callback.cancel();
        GeoLab.LOGGER.warn("Scientific region world creation blocked: H1b tall-world engine adapter is not admitted");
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
