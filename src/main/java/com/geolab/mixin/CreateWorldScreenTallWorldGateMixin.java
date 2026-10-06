package com.geolab.mixin;

import com.geolab.GeoLab;
import com.geolab.worldgen.height.TallWorldAdmission;
import com.geolab.worldgen.height.TallWorldProductionAdmission;
import com.geolab.worldgen.height.TallWorldRecipeGate;
import com.geolab.worldgen.height.TallWorldSpec;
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
    @Unique private static final ResourceKey<DimensionType> SCIENTIFIC_TALL_DIMENSION = ResourceKey.create(
        Registries.DIMENSION_TYPE,
        Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_tall_overworld")
    );
    @Unique private static final ResourceKey<NoiseGeneratorSettings> SCIENTIFIC_TALL_NOISE = ResourceKey.create(
        Registries.NOISE_SETTINGS,
        Identifier.fromNamespaceAndPath(GeoLab.MODID, "scientific_tall_bare_rock")
    );

    @Unique private static final java.util.concurrent.ExecutorService GEOLAB_PLANNER =
            java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                var thread = new Thread(r, "GeoLab regional planning"); thread.setDaemon(true); return thread;
            });
    @Unique private String geolab$preparedProfile;
    @Unique private long geolab$preparedSeed;
    @Shadow @Final private WorldCreationUiState uiState;
    @Shadow private boolean recreated;

    @Inject(method = "onCreate", at = @At("HEAD"), cancellable = true)
    private void geolab$requireTallWorldBeforeCreation(CallbackInfo callback) {
        Holder<WorldPreset> selectedPreset = this.uiState.getWorldType().preset();
        boolean scientificPreset = selectedPreset != null && selectedPreset.is(SCIENTIFIC_PRESET);
        boolean recreatedScientificWorld = this.recreated && geolab$hasScientificTallDimensions(
            this.uiState.getSettings().selectedDimensions());
        if (!scientificPreset && !recreatedScientificWorld) return;

        TallWorldSpec recipe = TallWorldRecipeGate.require(TallWorldSpec.SCIENTIFIC_REGION_PRESET);
        if (TallWorldAdmission.canCommit(TallWorldSpec.SCIENTIFIC_REGION_PRESET,
                recipe, TallWorldProductionAdmission.capabilities(), false)) {
            CreateWorldScreen createScreen = (CreateWorldScreen)(Object)this;
            Minecraft minecraft = Minecraft.getInstance();
            try {
                var context = uiState.getSettings();
                var overworld = context.selectedDimensions().bake(context.datapackDimensions()).dimensions().getValue(LevelStem.OVERWORLD);
                if (overworld == null || !(overworld.generator() instanceof NoiseBasedChunkGenerator generator))
                    throw new IllegalStateException("Scientific preset requires a final baked noise generator");
                String profile = com.geolab.worldgen.ScientificChunkMapRuntimeBinder.profileFor(generator);
                com.geolab.worldgen.ScientificWorldCreationPolicy.requireCreatable(
                        com.geolab.worldgen.ScientificGenerationOptions.fromProfile(profile));
                long seed = context.options().seed();
                if (profile.equals(geolab$preparedProfile) && seed == geolab$preparedSeed) {
                    geolab$preparedProfile = null; // one attempt, never a saved approval
                    return;
                }
                callback.cancel();
                var progress = new com.geolab.client.TerrainCreationProgressScreen(createScreen);
                minecraft.setScreenAndShow(progress);
                java.util.concurrent.CompletableFuture.runAsync(() ->
                        com.geolab.worldgen.ScientificChunkMapRuntimeBinder.preflightNewWorld(seed, profile), GEOLAB_PLANNER)
                        .whenComplete((ignored, failure) -> minecraft.execute(() -> {
                            if (minecraft.gui.screen() != progress) return; // cancellation cannot create a world later
                            if (failure != null) { geolab$showPlanningFailure(createScreen, failure); return; }
                            geolab$preparedSeed = seed;
                            geolab$preparedProfile = profile;
                            minecraft.setScreenAndShow(createScreen);
                            try { ((CreateWorldScreenInvoker)createScreen).geolab$createPreparedWorld(); }
                            catch (RuntimeException failed) { geolab$showPlanningFailure(createScreen, failed); }
                            finally { geolab$preparedProfile = null; }
                        }));
            } catch (RuntimeException failure) {
                callback.cancel();
                geolab$showPlanningFailure(createScreen, failure);
            }
            return;
        }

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
    private void geolab$showPlanningFailure(CreateWorldScreen parent, Throwable failure) {
        while (failure instanceof java.util.concurrent.CompletionException && failure.getCause() != null) failure = failure.getCause();
        GeoLab.LOGGER.error("Scientific regional world creation failed", failure);
        var minecraft = Minecraft.getInstance();
        minecraft.setScreenAndShow(new AlertScreen(() -> minecraft.setScreenAndShow(parent),
                Component.translatable("geolab.terrain_creation.failed"),
                Component.translatable("geolab.terrain_directory.apply_failed", String.valueOf(failure.getMessage()))));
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
