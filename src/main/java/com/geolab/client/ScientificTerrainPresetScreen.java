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
import java.util.List;
import java.util.Map;

/** Version and module choices for the single integrated scientific landscape. */
public final class ScientificTerrainPresetScreen extends Screen {
    private static final String CANONICAL_SETTINGS = "scientific_tall_bare_rock";
    private static final String CANONICAL_BIOME = "alpine_bare_rock";
    private static final Map<ScientificGenerationOptions.Module, String> MODULE_KEYS = Map.of(
            ScientificGenerationOptions.Module.REGIONAL, "geolab.terrain_config.module.regional",
            ScientificGenerationOptions.Module.MOUNTAIN, "geolab.terrain_config.module.mountain",
            ScientificGenerationOptions.Module.PEAK_RIDGE, "geolab.terrain_config.module.peak_ridge",
            ScientificGenerationOptions.Module.DEBRIS, "geolab.terrain_config.module.debris",
            ScientificGenerationOptions.Module.LAKES, "geolab.terrain_config.module.lakes",
            ScientificGenerationOptions.Module.FLUVIAL, "geolab.terrain_config.module.fluvial",
            ScientificGenerationOptions.Module.ANCIENT_ICE, "geolab.terrain_config.module.ancient_ice",
            ScientificGenerationOptions.Module.RELICT_TONGUE, "geolab.terrain_config.module.relict_tongue");

    private final CreateWorldScreen parent;
    private final ScientificTerrainSelectionModel selection;
    private ScientificGenerationOptions options;
    private Component platformStatus = Component.empty();
    private int modulePage;

    public ScientificTerrainPresetScreen(CreateWorldScreen parent, WorldCreationContext settings) {
        super(Component.translatable("geolab.terrain_config.title"));
        this.parent = parent;
        this.options = readOptions(settings);
        this.selection = new ScientificTerrainSelectionModel(options, NaturalExtensionRegistry.registry(),
                NaturalExtensionRegistry.defaults().naturalSelections());
    }

    @Override
    protected void init() {
        int contentWidth = Math.max(160, Math.min(600, this.width - 32));
        int left = (this.width - contentWidth) / 2;
        int segmentGap = 4;
        int segmentWidth = (contentWidth - 2 * segmentGap) / 3;
        addRenderableWidget(Button.builder(versionLabel(3), button -> setRevision(3))
                .bounds(left, 46, segmentWidth, 20).build());
        addRenderableWidget(Button.builder(versionLabel(4), button -> setRevision(4))
                .bounds(left + segmentWidth + segmentGap, 46, segmentWidth, 20).build());
        addRenderableWidget(Button.builder(Component.translatable(options.isRegionalAlpine()
                        ? "geolab.terrain_config.regional_active" : "geolab.terrain_config.regional"), button -> {
                    selection.selectRegionalAlpine();
                    changedModel();
                }).bounds(left + 2 * (segmentWidth + segmentGap), 46,
                        contentWidth - 2 * (segmentWidth + segmentGap), 20)
                .tooltip(Tooltip.create(Component.translatable("geolab.terrain_config.regional_scope"))).build());
        addRenderableWidget(Button.builder(Component.translatable(options.isRegionalAlpineMaterials()
                        ? "geolab.terrain_config.materials_active" : "geolab.terrain_config.materials"),button->{
                    selection.selectRegionalAlpineMaterials();
                    changedModel();
                }).bounds(left,70,contentWidth,20)
                .tooltip(Tooltip.create(Component.translatable("geolab.terrain_config.materials_scope"))).build());

        int rows = Math.max(1, (this.height - 94 - 96) / 24);
        int pageSize = rows * (options.isNatural() ? 1 : 2);
        int entryCount = options.isNatural() ? selection.modules().size() : ScientificGenerationOptions.Module.values().length;
        int pageCount = ScientificTerrainSelectionModel.pageCount(entryCount, pageSize);
        modulePage = Math.min(modulePage, pageCount - 1);
        if (options.isNatural()) {
            int index = 0;
            for (var module : ScientificTerrainSelectionModel.page(selection.modules(), modulePage, pageSize)) {
                String id = module.id().value();
                int y = 94 + index++ * 24;
                Checkbox checkbox = Checkbox.builder(Component.literal(this.font.plainSubstrByWidth(id, contentWidth - 58)), this.font)
                        .pos(left, y).maxWidth(contentWidth - 30).selected(selection.naturalEnabled(id))
                        .onValueChange((changed, selected) -> {
                            try {
                                selection.setNaturalEnabled(id, selected);
                                options = selection.options();
                                applyOptions();
                            } catch (IllegalArgumentException rejected) {
                                rejectDefinitions(rejected);
                                rebuildWidgets();
                            }
                        }).build();
                checkbox.setTooltip(Tooltip.create(Component.literal(id + "\n" + module.genesis())));
                addRenderableWidget(checkbox);
                addRenderableWidget(Button.builder(Component.literal("..."), button ->
                                this.minecraft.setScreenAndShow(new NaturalModuleSettingsScreen(this, selection, module, () -> {
                                    options = selection.options();
                                    applyOptions();
                                })))
                        .bounds(left + contentWidth - 24, y, 24, 20)
                        .tooltip(Tooltip.create(Component.translatable("geolab.terrain_config.module_settings"))).build());
            }
        } else {
            int columnGap = 10;
            int columnWidth = (contentWidth - columnGap) / 2;
            int index = 0;
            for (ScientificGenerationOptions.Module module : ScientificTerrainSelectionModel.page(
                    List.of(ScientificGenerationOptions.Module.values()), modulePage, pageSize)) {
                int column = index % 2;
                int row = index / 2;
                Checkbox checkbox = Checkbox.builder(Component.translatable(MODULE_KEYS.get(module)), this.font)
                        .pos(left + column * (columnWidth + columnGap), 94 + row * 24)
                        .maxWidth(columnWidth).selected(options.enabled(module))
                        .onValueChange((changed, selected) -> setModule(module, selected)).build();
                checkbox.active = options.revision() == 4;
                addRenderableWidget(checkbox);
                index++;
            }
        }

        Button previous = addRenderableWidget(Button.builder(Component.literal("<"), button -> {
            modulePage--;
            rebuildWidgets();
        }).bounds(left, this.height - 91, 24, 20)
                .tooltip(Tooltip.create(Component.translatable("geolab.terrain_config.previous_page"))).build());
        previous.active = modulePage > 0;
        Button next = addRenderableWidget(Button.builder(Component.literal(">"), button -> {
            modulePage++;
            rebuildWidgets();
        }).bounds(left + contentWidth - 24, this.height - 91, 24, 20)
                .tooltip(Tooltip.create(Component.translatable("geolab.terrain_config.next_page"))).build());
        next.active = modulePage + 1 < pageCount;

        int buttonWidth = Math.min(300, this.width - 32);
        int buttonLeft = (this.width - buttonWidth) / 2;
        Button done = addRenderableWidget(Button.builder(Component.translatable("geolab.terrain_config.done"), button -> {
            if (applyOptions()) this.onClose();
        })
                .bounds(buttonLeft, this.height - 30, buttonWidth, 20).build());
        done.active = !options.isNatural() || options.isRegionalAlpine();
        if (options.isNatural() && !options.isRegionalAlpine())
            done.setTooltip(Tooltip.create(Component.translatable("geolab.terrain_config.natural_warning")));
    }

    private Component versionLabel(int revision) {
        return Component.translatable(!options.isNatural() && revision == options.revision()
                ? "geolab.terrain_config.version_active" : "geolab.terrain_config.version", revision);
    }

    private void setRevision(int revision) {
        selection.selectLegacy(revision);
        changedModel();
    }

    private void setModule(ScientificGenerationOptions.Module module, boolean enabled) {
        selection.setLegacyModule(module, enabled);
        options = selection.options();
        applyOptions();
    }

    private void changedModel() {
        options = selection.options();
        modulePage = 0;
        rebuildWidgets();
        applyOptions();
    }

    @Override public void onClose() {
        this.minecraft.setScreenAndShow(this.parent);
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

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        this.extractMenuBackground(graphics);
        graphics.text(this.font, this.title, this.width / 2 - this.font.width(this.title) / 2, 12, 0xFFFFFFFF, true);
        Component packageName = Component.translatable(options.isRegionalAlpine() ? "geolab.terrain_config.regional_package"
                : options.isNatural() ? "geolab.terrain_config.natural_package" : "geolab.terrain_config.package");
        graphics.text(this.font, packageName, this.width / 2 - this.font.width(packageName) / 2, 27, 0xFFE0E0E0, false);
        if (options.isNatural()) {
            graphics.textWithWordWrap(this.font, Component.translatable(options.isRegionalAlpine()
                            ? "geolab.terrain_config.regional_scope" : "geolab.terrain_config.natural_warning"),
                    (this.width - Math.min(600, this.width - 32)) / 2, 71, Math.min(600, this.width - 32), 0xFFFFC060);
        }
        int rows = Math.max(1, (this.height - 94 - 96) / 24);
        int entryCount = options.isNatural() ? selection.modules().size() : ScientificGenerationOptions.Module.values().length;
        Component page = Component.translatable("geolab.terrain_config.page", modulePage + 1,
                ScientificTerrainSelectionModel.pageCount(entryCount, rows * (options.isNatural() ? 1 : 2)));
        graphics.text(this.font, page, this.width / 2 - this.font.width(page) / 2, this.height - 85, 0xFFE0E0E0, false);
        Component current = options.isNatural()
                ? Component.translatable("geolab.terrain_config.natural_selected", options.naturalSelections().size(), entryCount)
                : options.revision() == 3
                ? Component.translatable("geolab.terrain_config.v3_selected")
                : Component.translatable("geolab.terrain_config.selected", options.revision(),
                        options.enabled().size(), ScientificGenerationOptions.Module.values().length);
        graphics.text(this.font, current, this.width / 2 - this.font.width(current) / 2,
                this.height - 54, 0xFFA0A0A0, false);
        graphics.text(this.font, this.font.plainSubstrByWidth(this.platformStatus.getString(), this.width - 32),
                16, this.height - 43, 0xFFFFC060, false);
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }
}
