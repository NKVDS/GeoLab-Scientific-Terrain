package com.geolab.client;

import com.geolab.GeoLab;
import com.geolab.worldgen.height.TallWorldRecipeGate;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.TallWorldProductionAdmission;
import com.geolab.worldgen.height.TallWorldEngineGate;
import com.geolab.worldgen.height.TallWorldAdmission;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.network.chat.Component;

/** Only the integrated landscape is selectable. Historical profiles remain
 * readable so opening/recreating an old configuration does not silently change
 * its generator or falsely report it as the integrated profile. */
public final class ScientificTerrainPresetScreen extends Screen {
    private static final Profile INTEGRATED_PROFILE =
        new Profile("geolab.profile.typical", "typical_landscape", "alpine_bare_rock");
    // Compatibility names only, never a list of buttons to render.
    private static final Profile[] KNOWN_PROFILES = {
        INTEGRATED_PROFILE,
        new Profile("geolab.profile.horn", "horn_peak", "horn_peak_alpine"),
        new Profile("geolab.profile.valley", "u_valley", "u_valley_alpine"),
        new Profile("geolab.profile.talus", "talus_rock_glacier", "talus_rock_glacier"),
        new Profile("geolab.profile.labyrinth", "ridge_labyrinth", "ridge_labyrinth"),
        new Profile("geolab.profile.lake", "cirque_lake", "cirque_lake")
    };
    private final CreateWorldScreen parent;
    private Component selected;
    private Component platformStatus = Component.translatable("geolab.terrain_config.platform_pending");

    public ScientificTerrainPresetScreen(CreateWorldScreen parent, WorldCreationContext settings) {
        super(Component.translatable("geolab.terrain_config.title"));
        this.parent = parent;
        this.selected = Component.translatable("geolab.profile.typical");
        if (settings.selectedDimensions().overworld() instanceof NoiseBasedChunkGenerator generator) {
            for (Profile profile : KNOWN_PROFILES) {
                ResourceKey<NoiseGeneratorSettings> key = ResourceKey.create(Registries.NOISE_SETTINGS,
                    Identifier.fromNamespaceAndPath(GeoLab.MODID, "v3/"+profile.id));
                if (generator.generatorSettings().is(key)) this.selected = Component.translatable(profile.titleKey);
            }
        }
    }

    @Override
    protected void init() {
        int buttonWidth = Math.min(300, this.width - 32);
        int left = (this.width - buttonWidth) / 2;
        this.addRenderableWidget(Button.builder(Component.translatable(INTEGRATED_PROFILE.titleKey), button -> {
            this.selected = Component.translatable(INTEGRATED_PROFILE.titleKey);
            applyProfile(INTEGRATED_PROFILE.id, INTEGRATED_PROFILE.biomeId);
        }).bounds(left, 42, buttonWidth, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("geolab.terrain_config.done"), button -> this.onClose())
            .bounds(left, this.height - 30, buttonWidth, 20).build());
    }

    @Override public void onClose() {
        this.minecraft.setScreenAndShow(this.parent);
    }

    private void applyProfile(String profile, String biomeId) {
        TallWorldSpec tallWorld = TallWorldRecipeGate.require(TallWorldSpec.SCIENTIFIC_REGION_PRESET);
        if (!tallWorld.appliesToScientificRegionPreset())
            throw new IllegalStateException("Scientific preset lost its tall-world ownership");
        TallWorldEngineGate.Decision admission = TallWorldEngineGate.evaluate(
            TallWorldSpec.SCIENTIFIC_REGION_PRESET,
            tallWorld,
            TallWorldProductionAdmission.capabilities(),
            false
        );
        platformStatus = Component.translatable("geolab.terrain_config.platform_status", admission.status());
        if (!TallWorldAdmission.canCommit(
                TallWorldSpec.SCIENTIFIC_REGION_PRESET,
                tallWorld,
                TallWorldProductionAdmission.capabilities(),
                false)) {
            GeoLab.LOGGER.warn("Rejected scientific terrain commit before H1b engine admission: status={} missing={}",
                admission.status(), admission.missingCapabilities());
            return;
        }
        ResourceKey<Biome> biomeKey = ResourceKey.create(Registries.BIOME,
            Identifier.fromNamespaceAndPath(GeoLab.MODID, biomeId));
        ResourceKey<NoiseGeneratorSettings> key = ResourceKey.create(Registries.NOISE_SETTINGS,
            Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_tall_bare_rock"));
        this.parent.getUiState().updateDimensions((registryAccess, dimensions) -> {
            Holder<Biome> biome = registryAccess.lookupOrThrow(Registries.BIOME).getOrThrow(biomeKey);
            Holder<NoiseGeneratorSettings> noise = registryAccess.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(key);
            return dimensions.replaceOverworldGenerator(registryAccess, new NoiseBasedChunkGenerator(new FixedBiomeSource(biome), noise));
        });
        GeoLab.LOGGER.info("Selected GeoLab landscape profile {} tallWorldRecipePrepared={} fingerprint={} platformStatus={} admissionAllowed={} missing={}",
            profile, tallWorld.height(), tallWorld.fingerprint(), admission.status(), admission.allowed(), admission.missingCapabilities());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        this.extractMenuBackground(graphics);
        graphics.text(this.font, this.title, this.width / 2 - this.font.width(this.title) / 2, 12, 0xFFFFFFFF, true);
        Component packageName = Component.translatable("geolab.terrain_config.package");
        graphics.text(this.font, packageName, this.width / 2 - this.font.width(packageName) / 2, 27, 0xFFE0E0E0, false);
        Component current = Component.translatable("geolab.terrain_config.selected", this.selected);
        graphics.text(this.font, current, this.width / 2 - this.font.width(current) / 2, this.height - 54, 0xFFA0A0A0, false);
        graphics.text(this.font, this.platformStatus, this.width / 2 - this.font.width(this.platformStatus) / 2,
            this.height - 42, 0xFFFFC060, false);
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    private record Profile(String titleKey, String id, String biomeId) {}
}


