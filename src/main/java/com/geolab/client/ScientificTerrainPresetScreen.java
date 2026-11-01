package com.geolab.client;

import com.geolab.GeoLab;
import com.geolab.client.model.ScientificTerrainSelectionModel;
import com.geolab.worldgen.HornPeakDensityFunction;
import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.natural.NaturalExtensionRegistry;
import com.geolab.worldgen.height.TallWorldAdmission;
import com.geolab.worldgen.height.TallWorldEngineGate;
import com.geolab.worldgen.height.TallWorldProductionAdmission;
import com.geolab.worldgen.height.TallWorldRecipeGate;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.v5.V5S1ChunkGenerator;
import com.geolab.worldgen.v5.V5S1SceneGenerator;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.Tooltip;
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

import java.util.EnumSet;

/** Directory navigation and explicit commit; configuration lives on a separate draft page. */
public final class ScientificTerrainPresetScreen extends Screen {
    private static final String CANONICAL_SETTINGS = "scientific_tall_bare_rock";
    private static final String CANONICAL_BIOME = "alpine_bare_rock";
    private final CreateWorldScreen parent;
    private ScientificTerrainSelectionModel selection;
    private ScientificGenerationOptions options;
    private Component platformStatus = Component.empty();
    private int directoryDepth;
    private boolean bareRockSelected;
    private final boolean v5Development;
    private final boolean v5Playable;
    private final String v5ModelVersion;

    public ScientificTerrainPresetScreen(CreateWorldScreen parent, WorldCreationContext settings) {
        super(Component.translatable("geolab.terrain_config.title"));
        this.parent = parent;
        this.v5Development = settings.selectedDimensions().overworld() instanceof V5S1ChunkGenerator
                || Boolean.getBoolean("geolab.v5S1Development");
        var selectedGenerator = settings.selectedDimensions().overworld() instanceof V5S1ChunkGenerator generator
                ? generator : null;
        this.v5Playable = selectedGenerator != null && selectedGenerator.isPlayable()
                || Boolean.getBoolean("geolab.v5S1Playable");
        this.v5ModelVersion = selectedGenerator == null
                ? (Boolean.getBoolean("geolab.v5S1FiniteBedrock")
                    ? V5S1SceneGenerator.FINITE_BEDROCK_MODEL_VERSION
                    : V5S1SceneGenerator.MAIN_TRUNK_PROFILE_MODEL_VERSION)
                : selectedGenerator.modelVersion();
        this.options = readOptions(settings);
        this.selection = new ScientificTerrainSelectionModel(options, NaturalExtensionRegistry.registry(),
                NaturalExtensionRegistry.defaults().naturalSelections());
        if (options.isRegionalAlpine()) this.selection.setNativeFill(readNativeFill(settings));
        this.bareRockSelected = v5Development || options.isRegionalAlpine();
        this.directoryDepth = bareRockSelected ? 2 : 0;
    }

    @Override
    protected void init() {
        int sidebar = sidebarWidth();
        if (directoryDepth > 0) addRenderableWidget(Button.builder(Component.literal("<"), button -> {
            directoryDepth--;
            rebuildWidgets();
        }).bounds(16, 42, 24, 20)
                .tooltip(Tooltip.create(Component.translatable("geolab.terrain_config.parent_directory"))).build());
        String item = directoryDepth == 0 ? "cold" : directoryDepth == 1 ? "alpine" : "bare_rock";
        addRenderableWidget(Button.builder(Component.translatable("geolab.terrain_config.directory." + item), button -> {
            if (directoryDepth < 2) directoryDepth++;
            else {
                if (!options.isRegionalAlpine()) selection.selectRegionalAlpine();
                options = selection.options();
                bareRockSelected = true;
            }
            rebuildWidgets();
        }).bounds(20, 78, sidebar - 16, 24)
                .tooltip(Tooltip.create(Component.translatable("geolab.terrain_config.directory." + item))).build());

        int right = sidebar + 32;
        int rightWidth = this.width - right - 16;
        int configureY = Math.min(145, this.height - 74);
        if (!v5Development && bareRockSelected && options.isRegionalAlpineMaterials()) {
            int paletteY = Math.max(138, 112 + this.font.wordWrapHeight(currentModelLabel(), rightWidth) + 6);
            Checkbox palette = addRenderableWidget(Checkbox.builder(
                            Component.translatable("geolab.terrain_config.dedicated_rocks"), this.font)
                    .pos(right, paletteY).maxWidth(rightWidth - Checkbox.getBoxSize(this.font) - 4)
                    .selected(options.usesDedicatedRocks())
                    .onValueChange((box, value) -> {
                        selection.setDedicatedRocks(value);
                        options = selection.options();
                        platformStatus = Component.empty();
                        rebuildWidgets();
                    }).build());
            palette.setTooltip(Tooltip.create(Component.translatable("geolab.terrain_config.dedicated_rocks_scope")));
            palette.active = !options.isTerrainRemediation();
            configureY = paletteY + palette.getHeight() + 8;
        }
        Button configure = addRenderableWidget(Button.builder(Component.translatable("geolab.terrain_config.configure"), button ->
                this.minecraft.setScreenAndShow(new ScientificTerrainSettingsScreen(this, selection, accepted -> {
                    selection = accepted;
                    options = selection.options();
                    platformStatus = Component.empty();
                }))).bounds(right, configureY, rightWidth, 20).build());
        configure.active = bareRockSelected && !v5Development;
        int buttonWidth = Math.min(520, this.width - 32);
        int buttonLeft = (this.width - buttonWidth) / 2;
        int half = (buttonWidth - 4) / 2;
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), button -> onClose())
                .bounds(buttonLeft, this.height - 28, half, 20).build());
        Button done = addRenderableWidget(Button.builder(Component.translatable("geolab.terrain_config.done"), button -> {
            if (applyOptions()) this.onClose();
        })
                .bounds(buttonLeft + half + 4, this.height - 28, buttonWidth - half - 4, 20).build());
        done.active = bareRockSelected && (v5Development || options.supportsFreshWorldCreation());
        if (!v5Development && !options.supportsFreshWorldCreation())
            done.setTooltip(Tooltip.create(Component.translatable("geolab.terrain_config.natural_warning")));
    }

    private int sidebarWidth() { return Math.max(88, Math.min(156, this.width / 3)); }

    private Component currentModelLabel() {
        if (v5Development) return Component.translatable(
                V5S1SceneGenerator.FINITE_BEDROCK_MODEL_VERSION.equals(v5ModelVersion)
                        ? "geolab.terrain_config.v5_s1_finite_bedrock"
                        : V5S1SceneGenerator.MAIN_TRUNK_PROFILE_MODEL_VERSION.equals(v5ModelVersion)
                                ? "geolab.terrain_config.v5_s1_main_trunk_profile"
                        : V5S1SceneGenerator.HANGING_VALLEY_MODEL_VERSION.equals(v5ModelVersion)
                                ? "geolab.terrain_config.v5_s1_hanging_valley"
                        : V5S1SceneGenerator.VALLEY_FILL_MODEL_VERSION.equals(v5ModelVersion)
                                ? "geolab.terrain_config.v5_s1_valley_fill"
                        : V5S1SceneGenerator.EXPERIMENTAL_FINITE_SOURCE_FILL_MODEL_VERSION.equals(v5ModelVersion)
                                ? "geolab.terrain_config.v5_s1_finite_source_fill"
                        : V5S1SceneGenerator.SHELTERED_SNOW_MODEL_VERSION.equals(v5ModelVersion)
                                ? "geolab.terrain_config.v5_s1_sheltered_snow"
                        : V5S1SceneGenerator.HETEROGENEOUS_SNOW_MODEL_VERSION.equals(v5ModelVersion)
                                ? "geolab.terrain_config.v5_s1_heterogeneous_snow"
                        : V5S1SceneGenerator.EXPANDED_DRAINING_MODEL_VERSION.equals(v5ModelVersion)
                                ? "geolab.terrain_config.v5_s1_expanded_draining"
                        : V5S1SceneGenerator.VARIABLE_TRIBUTARY_WIDTH_MODEL_VERSION.equals(v5ModelVersion)
                                ? "geolab.terrain_config.v5_s1_variable_width"
                                : v5Playable ? "geolab.terrain_config.v5_s1_playable"
                                : "geolab.terrain_config.v5_s1_development");
        return Component.translatable(options.isTerrainRemediation() ? "geolab.terrain_config.terrain_remediation"
                : options.usesDedicatedRocks() ? "geolab.terrain_config.materials_v3"
                : options.isRegionalAlpineMaterials() ? "geolab.terrain_config.materials"
                : options.isRegionalAlpine() ? "geolab.terrain_config.regional_model"
                : "geolab.terrain_config.version", options.revision());
    }

    @Override public void onClose() {
        this.minecraft.setScreenAndShow(this.parent);
    }

    private boolean applyOptions() {
        if (v5Development) return applyV5Development();
        try {
            options = selection.validatedOptions(NaturalExtensionRegistry.registry());
            if (options.isRegionalAlpine()) new com.geolab.worldgen.natural.RegionalAlpinePlanSource(options);
        } catch (IllegalArgumentException invalidDefinitions) {
            rejectDefinitions(invalidDefinitions);
            return false;
        }
        if (!options.supportsFreshWorldCreation()) {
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
            NoiseGeneratorSettings configured = withOptions(source, options, selection.nativeFillEnabled());
            Holder<Biome> biome = registryAccess.lookupOrThrow(Registries.BIOME).getOrThrow(biomeKey);
            return dimensions.replaceOverworldGenerator(registryAccess,
                    new NoiseBasedChunkGenerator(new FixedBiomeSource(biome), Holder.direct(configured)));
        });
        GeoLab.LOGGER.info("Selected scientific terrain model={} revision={} optionsFingerprint={} profile={} tallWorldRecipePrepared={} platformStatus={} admissionAllowed={} missing={} nativeFill={}",
                options.modelId(), options.revision(), options.fingerprint(), options.profile(), tallWorld.height(), admission.status(),
                admission.allowed(), admission.missingCapabilities(), selection.nativeFillEnabled());
        platformStatus = Component.empty();
        return true;
    }

    /** Explicit development launch only; normal product selection remains unchanged. */
    private boolean applyV5Development() {
        var spec = TallWorldRecipeGate.require(TallWorldSpec.SCIENTIFIC_REGION_PRESET);
        if (!TallWorldAdmission.canCommit(TallWorldSpec.SCIENTIFIC_REGION_PRESET, spec,
                com.geolab.worldgen.v5.V5S1ProductionAdmission.capabilities(), false)) {
            platformStatus = Component.translatable("geolab.terrain_config.unavailable");
            return false;
        }
        ResourceKey<Biome> biomeKey = ResourceKey.create(Registries.BIOME,
                Identifier.fromNamespaceAndPath(GeoLab.MODID, CANONICAL_BIOME));
        parent.getUiState().updateDimensions((registryAccess, dimensions) -> {
            var biome = registryAccess.lookupOrThrow(Registries.BIOME).getOrThrow(biomeKey);
            return dimensions.replaceOverworldGenerator(registryAccess,
                            v5Playable
                            ? new com.geolab.worldgen.v5.V5S1PlayableChunkGenerator(
                                    new FixedBiomeSource(biome), v5ModelVersion,
                                    java.util.Optional.empty(), java.util.Optional.empty())
                            : new V5S1ChunkGenerator(
                                    new FixedBiomeSource(biome), v5ModelVersion,
                                    java.util.Optional.empty(), java.util.Optional.empty()));
        });
        GeoLab.LOGGER.info("Selected V5 S1 {} development scene; full Part 1 is incomplete",
                V5S1SceneGenerator.FINITE_BEDROCK_MODEL_VERSION.equals(v5ModelVersion)
                        ? "finite-bedrock candidate"
                        : V5S1SceneGenerator.MAIN_TRUNK_PROFILE_MODEL_VERSION.equals(v5ModelVersion)
                                ? "main-trunk profile"
                        : V5S1SceneGenerator.HANGING_VALLEY_MODEL_VERSION.equals(v5ModelVersion)
                                ? "single-tributary hanging-valley mouth profile"
                        : V5S1SceneGenerator.VALLEY_FILL_MODEL_VERSION.equals(v5ModelVersion)
                                ? "local valley-floor fill"
                        : V5S1SceneGenerator.EXPERIMENTAL_FINITE_SOURCE_FILL_MODEL_VERSION.equals(v5ModelVersion)
                                ? "finite-source valley-floor fill engineering prototype"
                        : V5S1SceneGenerator.SHELTERED_SNOW_MODEL_VERSION.equals(v5ModelVersion)
                                ? "upwind-sheltered snow"
                        : V5S1SceneGenerator.HETEROGENEOUS_SNOW_MODEL_VERSION.equals(v5ModelVersion)
                                ? "lithology-dependent source layer and upwind-sheltered snow"
                        : V5S1SceneGenerator.EXPANDED_DRAINING_MODEL_VERSION.equals(v5ModelVersion)
                                ? "512 m drainage-constrained valley and sheltered snow; low-supply control"
                        : V5S1SceneGenerator.VARIABLE_TRIBUTARY_WIDTH_MODEL_VERSION.equals(v5ModelVersion)
                                ? "variable tributary width" : v5Playable ? "playable" : "finite");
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
                                                       ScientificGenerationOptions options, boolean nativeFill) {
        int[] replacements = {0};
        var router = source.noiseRouter().mapAll(new DensityFunction.Visitor() {
            @Override
            public DensityFunction apply(DensityFunction function) {
                if (!(function instanceof HornPeakDensityFunction horn)) return function;
                replacements[0]++;
                return new HornPeakDensityFunction(options.profile(), horn.cellSize(), horn.baseHeight(),
                        horn.peakHeight(), horn.cirqueCount(), horn.variation(), horn.regionalSeed(), options.revision(),
                        java.util.Optional.of(nativeFill));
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

    private static boolean readNativeFill(WorldCreationContext settings) {
        if (!(settings.selectedDimensions().overworld() instanceof NoiseBasedChunkGenerator generator)) return false;
        boolean[] enabled = {false};
        generator.generatorSettings().value().noiseRouter().mapAll(new DensityFunction.Visitor() {
            @Override public DensityFunction apply(DensityFunction function) {
                if (function instanceof HornPeakDensityFunction horn && horn.nativeFill().orElse(false)) enabled[0] = true;
                return function;
            }
        });
        return enabled[0];
    }

    private static boolean isHistoricalV3(Holder<NoiseGeneratorSettings> settings) {
        return settings.unwrapKey().map(key -> key.identifier().getNamespace().equals(GeoLab.MODID)
                && key.identifier().getPath().startsWith("v3/")).orElse(false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        this.extractMenuBackground(graphics);
        graphics.centeredText(this.font, this.title, this.width / 2, 16, 0xFFFFFFFF);
        int sidebar = sidebarWidth();
        graphics.fill(12, 68, sidebar + 12, this.height - 48, 0xA0181C20);
        graphics.fill(sidebar + 12, 68, sidebar + 13, this.height - 48, 0xFF5D676A);
        Component directory = Component.translatable("geolab.terrain_config.directory."
                + (directoryDepth == 0 ? "root" : directoryDepth == 1 ? "cold" : "alpine"));
        graphics.text(this.font, directory, directoryDepth == 0 ? 20 : 48, 48, 0xFFDFDFDF);
        int right = sidebar + 32;
        int rightWidth = this.width - right - 16;
        graphics.textWithWordWrap(this.font, Component.translatable(bareRockSelected
                        ? "geolab.terrain_config.regional_package" : "geolab.terrain_config.directory.root"),
                right, 78, rightWidth, 0xFFFFFFFF);
        if (bareRockSelected) {
            graphics.textWithWordWrap(this.font, currentModelLabel(), right, 112, rightWidth, 0xFFB0BEC0);
        }
        graphics.text(this.font, this.font.plainSubstrByWidth(this.platformStatus.getString(), this.width - 32),
                16, this.height - 42, 0xFFFFC060, false);
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }
}
