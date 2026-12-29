package com.geolab.mixin;

import com.geolab.worldgen.height.TallWorldProductionAdmission;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.ScientificPlanningAccess;
import com.geolab.worldgen.ScientificFreshWorldPreparation;
import com.geolab.worldgen.v5.S2SeededAlpineChunkGenerator;
import com.geolab.worldgen.v5.S2WorldLifecycle;
import com.geolab.worldgen.v5.V5S1ChunkGenerator;
import com.geolab.worldgen.v5.V5S1WorldLifecycle;
import com.geolab.worldgen.v5.V5S1ProductionAdmission;
import com.geolab.worldgen.v6.carrier.V6ChunkGenerator;
import com.geolab.worldgen.v6.carrier.V6ProductionAdmission;
import com.geolab.worldgen.v6.carrier.V6WorldLifecycle;
import com.geolab.client.ScientificWorldPreparationScreen;
import net.minecraft.client.Minecraft;
import com.geolab.worldgen.ScientificChunkMapRuntimeBinder;
import com.geolab.worldgen.ScientificGenerationOptions;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.dimension.LevelStem;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CreateWorldScreen.class)
abstract class ClientNewWorldIdentityMixin {
    @Shadow @Final private WorldCreationUiState uiState;
    @Shadow private void onCreate() {}
    @Unique private ScientificFreshWorldPreparation.Prepared geolab$prepared;
    @Unique private V5S1WorldLifecycle.Prepared geolab$v5Prepared;
    @Unique private S2WorldLifecycle.Prepared geolab$s2Prepared;
    @Unique private V6WorldLifecycle.Prepared geolab$v6Prepared;

    @Inject(method = "onCreate", at = @At("HEAD"), cancellable = true)
    private void geolab$prepareBeforeCreation(CallbackInfo callback) {
        var selected = uiState.getWorldType().preset();
        if (selected == null || selected.unwrapKey().isEmpty()
                || !TallWorldSpec.isScientificRegionPreset(selected.unwrapKey().orElseThrow().identifier().toString())
                || geolab$prepared != null || geolab$v5Prepared != null || geolab$s2Prepared != null || geolab$v6Prepared != null) return;
        callback.cancel();
        CreateWorldScreen parent = (CreateWorldScreen) (Object) this;
        Minecraft minecraft = Minecraft.getInstance();
        try {
            var context = uiState.getSettings();
            var overworld = context.selectedDimensions().bake(context.datapackDimensions())
                    .dimensions().getValue(LevelStem.OVERWORLD);
            if (context.selectedDimensions().overworld() instanceof V5S1ChunkGenerator requested
                    && (overworld == null || overworld.generator() != requested))
                throw new IllegalStateException("A data pack replaced the selected V5 development generator");
            if (context.selectedDimensions().overworld() instanceof S2SeededAlpineChunkGenerator requested
                    && (overworld == null || overworld.generator() != requested))
                throw new IllegalStateException("A data pack replaced the selected S2 alpine generator");
            if (context.selectedDimensions().overworld() instanceof V6ChunkGenerator requested
                    && (overworld == null || overworld.generator() != requested))
                throw new IllegalStateException("A data pack replaced the selected V6 scientific generator");
            long seed = context.options().seed();
            if (overworld != null && overworld.generator() instanceof V6ChunkGenerator v6) {
                var capabilities = V6ProductionAdmission.capabilities();
                minecraft.setScreenAndShow(new ScientificWorldPreparationScreen<>(parent,
                        () -> V6WorldLifecycle.prepareFresh(v6, seed, capabilities), prepared -> {
                    geolab$v6Prepared = prepared;
                    try { onCreate(); }
                    finally { geolab$v6Prepared = null; }
                }));
                return;
            }
            if (overworld != null && overworld.generator() instanceof V5S1ChunkGenerator v5) {
                var capabilities = V5S1ProductionAdmission.capabilities();
                minecraft.setScreenAndShow(new ScientificWorldPreparationScreen<>(parent,
                        () -> V5S1WorldLifecycle.prepareFresh(v5, seed, capabilities), prepared -> {
                    geolab$v5Prepared = prepared;
                    try { onCreate(); }
                    finally { geolab$v5Prepared = null; }
                }));
                return;
            }
            if (overworld != null && overworld.generator() instanceof S2SeededAlpineChunkGenerator s2) {
                var capabilities = V5S1ProductionAdmission.capabilities();
                minecraft.setScreenAndShow(new ScientificWorldPreparationScreen<>(parent,
                        () -> S2WorldLifecycle.prepareFresh(s2, seed, capabilities), prepared -> {
                    geolab$s2Prepared = prepared;
                    try { onCreate(); }
                    finally { geolab$s2Prepared = null; }
                }));
                return;
            }
            if (overworld == null || !(overworld.generator() instanceof NoiseBasedChunkGenerator generator))
                throw new IllegalStateException("Scientific preset requires its final baked overworld noise generator");
            String profile = ScientificChunkMapRuntimeBinder.profileFor(generator);
            ScientificGenerationOptions.fromProfile(profile).requireFreshWorldCreation();
            var capabilities = TallWorldProductionAdmission.capabilities();
            minecraft.setScreenAndShow(new ScientificWorldPreparationScreen<>(parent,
                    () -> ScientificFreshWorldPreparation.prepare(seed, profile, capabilities), prepared -> {
                geolab$prepared = prepared;
                try { onCreate(); }
                finally { geolab$prepared = null; }
            }));
        } catch (RuntimeException failure) {
            ScientificWorldPreparationScreen.showFailure(minecraft, parent, failure);
        }
    }

    @ModifyVariable(method = "onCreate", at = @At("STORE"), ordinal = 0)
    private PrimaryLevelData geolab$identifyFreshWorld(PrimaryLevelData data) {
        var selected = uiState.getWorldType().preset();
        if (selected == null || selected.unwrapKey().isEmpty()
                || !TallWorldSpec.isScientificRegionPreset(selected.unwrapKey().orElseThrow().identifier().toString())) return data;
        var context = uiState.getSettings();
        // Mirror onCreate's bake: datapack overrides can replace the UI selection.
        var overworld = context.selectedDimensions().bake(context.datapackDimensions())
                .dimensions().getValue(LevelStem.OVERWORLD);
        if (overworld != null && overworld.generator() instanceof V5S1ChunkGenerator v5) {
            if (geolab$v5Prepared == null) throw new IllegalStateException("V5 fresh-world preparation is missing");
            geolab$v5Prepared.commit(v5, data, context.options().seed(), V5S1ProductionAdmission.capabilities());
            return data;
        }
        if (overworld != null && overworld.generator() instanceof S2SeededAlpineChunkGenerator s2) {
            if (geolab$s2Prepared == null) throw new IllegalStateException("S2 fresh-world preparation is missing");
            geolab$s2Prepared.commit(s2, data, context.options().seed(), V5S1ProductionAdmission.capabilities());
            return data;
        }
        if (overworld != null && overworld.generator() instanceof V6ChunkGenerator v6) {
            if (geolab$v6Prepared == null) throw new IllegalStateException("V6 fresh-world preparation is missing");
            geolab$v6Prepared.commit(v6, data, context.options().seed(), V6ProductionAdmission.capabilities());
            return data;
        }
        if (overworld == null || !(overworld.generator() instanceof NoiseBasedChunkGenerator generator))
            throw new IllegalStateException("Scientific preset requires its final baked overworld noise generator");
        String profile = ScientificChunkMapRuntimeBinder.profileFor(generator);
        ScientificGenerationOptions.fromProfile(profile).requireFreshWorldCreation();
        if (geolab$prepared == null) throw new IllegalStateException("Scientific fresh-world preparation is missing");
        geolab$prepared.commit((TallWorldIdentityAccess) data, (ScientificPlanningAccess) data,
                context.options().seed(), profile, TallWorldProductionAdmission.capabilities());
        return data;
    }
}
