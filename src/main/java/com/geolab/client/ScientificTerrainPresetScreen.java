package com.geolab.client;

import com.geolab.GeoLab;
import com.geolab.client.model.ScientificTerrainSelectionModel;
import com.geolab.client.model.ScientificTerrainDirectory;
import com.geolab.worldgen.HornPeakDensityFunction;
import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.natural.NaturalExtensionRegistry;
import com.geolab.worldgen.height.*;
import java.util.EnumSet;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.WorldDimensions;

/** Climate -> mountain -> surface directory. Options belong to a separate draft page. */
public final class ScientificTerrainPresetScreen extends Screen {
    private static final String CANONICAL_SETTINGS = "scientific_tall_bare_rock";
    private static final String CANONICAL_BIOME = "alpine_bare_rock";
    private final CreateWorldScreen parent;
    private final ScientificTerrainSelectionModel selection;
    private final ScientificTerrainDirectory directory;
    private ScientificGenerationOptions options;
    private Component platformStatus = Component.empty();

    public ScientificTerrainPresetScreen(CreateWorldScreen parent, WorldCreationContext settings) {
        super(Component.translatable("geolab.terrain_config.title"));
        this.parent = parent;
        options = readOptions(settings);
        selection = new ScientificTerrainSelectionModel(options, NaturalExtensionRegistry.registry(),
                NaturalExtensionRegistry.defaults().naturalSelections());
        directory = new ScientificTerrainDirectory(options.isRegionalAlpine());
    }

    @Override protected void init() {
        var layout = TerrainScreenStyle.layout(width, height);
        var page = directory.page();
        String entry = switch (page) {
            case CLIMATE -> "cold";
            case MOUNTAIN -> "alpine";
            case SURFACE -> "bare_rock";
        };
        addRenderableWidget(new TerrainMenuButton(12, 72, layout.sidebarWidth() - 24, 30,
                Component.translatable("geolab.terrain_directory." + entry), b -> {
                    switch (directory.page()) {
                        case CLIMATE -> directory.enterCold();
                        case MOUNTAIN -> directory.enterAlpine();
                        case SURFACE -> {
                            directory.selectBareRock();
                            if (!selection.options().isRegionalAlpine()) selection.selectRegionalAlpine();
                            options = selection.options();
                        }
                    }
                    platformStatus = Component.empty();
                    rebuildWidgets();
                }, () -> directory.page() == ScientificTerrainDirectory.Page.SURFACE && directory.selected()));
        if (page != ScientificTerrainDirectory.Page.CLIMATE)
            addRenderableWidget(new TerrainMenuButton(12, 112, layout.sidebarWidth() - 24, 24,
                    Component.translatable("geolab.terrain_directory.up"), b -> onClose(), () -> false));
        if (page == ScientificTerrainDirectory.Page.SURFACE && directory.selected()) {
            int buttonWidth = Math.min(112, layout.contentWidth() - 16);
            addRenderableWidget(new TerrainMenuButton(layout.contentLeft() + 10, 136, buttonWidth, 24,
                    Component.translatable("geolab.terrain_directory.configure"),
                    b -> this.minecraft.setScreenAndShow(new ScientificTerrainOptionsScreen(this, selection)), () -> false));
        }
        int cancelWidth = Math.min(116, layout.sidebarWidth() - 24);
        addRenderableWidget(new TerrainMenuButton(12, layout.footerY(), cancelWidth, 22,
                Component.translatable("gui.cancel"), b -> returnToParent(), () -> false));
        Button use = addRenderableWidget(new TerrainMenuButton(layout.contentLeft(), layout.footerY(),
                layout.contentWidth(), 22, Component.translatable("geolab.terrain_directory.use"),
                b -> {
                    try {
                        if (applyOptions()) returnToParent();
                    } catch (RuntimeException failure) {
                        GeoLab.LOGGER.error("Scientific terrain options could not be applied", failure);
                        platformStatus = Component.translatable("geolab.terrain_directory.apply_failed", failure.getMessage());
                    }
                }, () -> directory.selected()));
        use.active = directory.selected() && selection.options().isRegionalAlpine();
    }

    void adoptOptions(ScientificTerrainSelectionModel draft) {
        selection.adopt(draft);
        options = selection.options();
        platformStatus = Component.empty();
    }
    private void returnToParent() { this.minecraft.setScreenAndShow(parent); }
    @Override public void onClose() {
        if (directory.back()) rebuildWidgets();
        else returnToParent();
    }

    private boolean applyOptions() {
        try {
            options = selection.validatedOptions(NaturalExtensionRegistry.registry());
            if (options.isRegionalAlpine()) new com.geolab.worldgen.natural.RegionalAlpinePlanSource(options);
        } catch (IllegalArgumentException invalidDefinitions) {
            rejectDefinitions(invalidDefinitions);
            return false;
        }
        if (options.isNatural() && !options.isRegionalAlpine()) {
            platformStatus = Component.translatable("geolab.terrain_config.natural_warning");
            return false;
        }
        TallWorldSpec tallWorld = TallWorldRecipeGate.require(TallWorldSpec.SCIENTIFIC_REGION_PRESET);
        if (!tallWorld.appliesToScientificRegionPreset())
            throw new IllegalStateException("Scientific preset lost its tall-world ownership");
        TallWorldEngineGate.Decision admission = TallWorldEngineGate.evaluate(
                TallWorldSpec.SCIENTIFIC_REGION_PRESET,
                tallWorld,
                TallWorldProductionAdmission.capabilities(),
                false
        );
        if (!TallWorldAdmission.canCommit(
                TallWorldSpec.SCIENTIFIC_REGION_PRESET,
                tallWorld,
                TallWorldProductionAdmission.capabilities(),
                false)) {
            GeoLab.LOGGER.warn("Rejected scientific terrain commit before H1b engine admission: status={} missing={}",
                    admission.status(), admission.missingCapabilities());
            platformStatus = Component.translatable("geolab.terrain_config.unavailable");
            return false;
        }

        ResourceKey<Biome> biomeKey = ResourceKey.create(Registries.BIOME,
                Identifier.fromNamespaceAndPath(GeoLab.MODID, CANONICAL_BIOME));
        ResourceKey<NoiseGeneratorSettings> settingsKey = ResourceKey.create(Registries.NOISE_SETTINGS,
                Identifier.fromNamespaceAndPath(GeoLab.MODID, CANONICAL_SETTINGS));
        this.parent.getUiState().updateDimensions((RegistryAccess.Frozen registryAccess, WorldDimensions dimensions) -> {
            NoiseGeneratorSettings source = dimensions.overworld() instanceof NoiseBasedChunkGenerator current
                    && containsHorn(current.generatorSettings().value())
                    ? current.generatorSettings().value()
                    : registryAccess.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(settingsKey).value();
            NoiseGeneratorSettings configured = withOptions(source, options);
            Holder<Biome> biome = registryAccess.lookupOrThrow(Registries.BIOME).getOrThrow(biomeKey);
            return dimensions.replaceOverworldGenerator(registryAccess,
                    new NoiseBasedChunkGenerator(new FixedBiomeSource(biome), Holder.direct(configured)));
        });
        GeoLab.LOGGER.info("Selected scientific terrain model={} revision={} optionsFingerprint={} profile={} tallWorldRecipePrepared={} platformStatus={} admissionAllowed={} missing={}",
                options.modelId(), options.revision(), options.fingerprint(), options.profile(), tallWorld.height(), admission.status(),
                admission.allowed(), admission.missingCapabilities());
        platformStatus = Component.empty();
        return true;
    }

    private void rejectDefinitions(IllegalArgumentException rejected) {
        GeoLab.LOGGER.warn("Rejected natural terrain definitions before world profile commit", rejected);
        platformStatus = Component.translatable("geolab.terrain_config.definitions_changed");
    }


    private static boolean containsHorn(NoiseGeneratorSettings settings) {
        boolean[] found = {false};
        settings.noiseRouter().mapAll(new DensityFunction.Visitor() {
            @Override
            public DensityFunction apply(DensityFunction function) {
                if (function instanceof HornPeakDensityFunction) found[0] = true;
                return function;
            }
        });
        return found[0];
    }

    private static NoiseGeneratorSettings withOptions(NoiseGeneratorSettings source,
                                                       ScientificGenerationOptions options) {
        int[] replacements = {0};
        var router = source.noiseRouter().mapAll(new DensityFunction.Visitor() {
            @Override
            public DensityFunction apply(DensityFunction function) {
                if (!(function instanceof HornPeakDensityFunction horn)) return function;
                replacements[0]++;
                return new HornPeakDensityFunction(options.profile(), horn.cellSize(), horn.baseHeight(),
                        horn.peakHeight(), horn.cirqueCount(), horn.variation(), horn.regionalSeed(), options.revision());
            }
        });
        if (replacements[0] == 0) throw new IllegalStateException("Scientific settings contain no Horn density function");
        return new NoiseGeneratorSettings(source.noiseSettings(), source.defaultBlock(), source.defaultFluid(), router,
                source.surfaceRule(), source.spawnTarget(), source.seaLevel(), source.disableMobGeneration(),
                source.aquifersEnabled(), source.oreVeinsEnabled(), source.useLegacyRandomSource());
    }

    private static ScientificGenerationOptions readOptions(WorldCreationContext settings) {
        if (!(settings.selectedDimensions().overworld() instanceof NoiseBasedChunkGenerator generator))
            return ScientificGenerationOptions.defaultOptions();
        ScientificGenerationOptions[] restored = {null};
        Integer[] legacyRevision = {null};
        generator.generatorSettings().value().noiseRouter().mapAll(new DensityFunction.Visitor() {
            @Override
            public DensityFunction apply(DensityFunction function) {
                if (function instanceof HornPeakDensityFunction horn) {
                    if (horn.profile().startsWith(ScientificGenerationOptions.PROFILE_PREFIX)) {
                        restored[0] = ScientificGenerationOptions.fromProfile(horn.profile());
                    } else if (legacyRevision[0] == null) {
                        legacyRevision[0] = horn.generationRevision();
                    }
                }
                return function;
            }
        });
        if (restored[0] != null) return restored[0];
        int revision = isHistoricalV3(generator.generatorSettings())
                || (legacyRevision[0] != null && legacyRevision[0] == 3) ? 3 : 4;
        return new ScientificGenerationOptions(revision, EnumSet.allOf(ScientificGenerationOptions.Module.class));
    }

    private static boolean isHistoricalV3(Holder<NoiseGeneratorSettings> settings) {
        return settings.unwrapKey().map(key -> key.identifier().getNamespace().equals(GeoLab.MODID)
                && key.identifier().getPath().startsWith("v3/")).orElse(false);
    }


    @Override public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        var layout = TerrainScreenStyle.layout(width, height);
        var page = directory.page();
        String section = switch (page) {
            case CLIMATE -> "climate";
            case MOUNTAIN -> "mountain";
            case SURFACE -> "surface";
        };
        TerrainScreenStyle.background(graphics, font, width, height,
                Component.translatable("geolab.terrain_directory." + section));
        graphics.text(font, Component.translatable("geolab.terrain_directory.breadcrumb." + section),
                layout.contentLeft(), 20, TerrainScreenStyle.MUTED, false);
        graphics.text(font, Component.translatable("geolab.terrain_directory.heading." + section),
                layout.contentLeft(), 42, TerrainScreenStyle.TEXT, false);
        graphics.textWithWordWrap(font, Component.translatable("geolab.terrain_directory.description." + section),
                layout.contentLeft(), 64, layout.contentWidth(), TerrainScreenStyle.MUTED);
        if (page == ScientificTerrainDirectory.Page.SURFACE) {
            int cardHeight = Math.max(70, Math.min(106, layout.footerY() - 112));
            TerrainScreenStyle.card(graphics, layout.contentLeft(), 96, layout.contentWidth(), cardHeight);
            graphics.text(font, Component.translatable(directory.selected()
                            ? "geolab.terrain_directory.selected" : "geolab.terrain_directory.choose"),
                    layout.contentLeft() + 10, 106, TerrainScreenStyle.TEXT, false);
            if (directory.selected())
                graphics.text(font, Component.translatable(options.isRegionalAlpineMaterials()
                                ? "geolab.terrain_options.geology_on" : "geolab.terrain_options.geology_off"),
                        layout.contentLeft() + 10, 121, TerrainScreenStyle.MUTED, false);
        }
        if (!platformStatus.getString().isBlank())
            graphics.textWithWordWrap(font, platformStatus, layout.contentLeft(), height - 57,
                    layout.contentWidth(), 0xFFFFBA89);
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }
}

