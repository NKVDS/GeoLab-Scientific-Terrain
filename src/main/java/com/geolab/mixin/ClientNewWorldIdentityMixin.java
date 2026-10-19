package com.geolab.mixin;

import com.geolab.worldgen.height.TallWorldProductionAdmission;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.ScientificPlanningAccess;
import com.geolab.worldgen.ScientificFreshWorldPreparation;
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

    @Inject(method = "onCreate", at = @At("HEAD"), cancellable = true)
    private void geolab$prepareBeforeCreation(CallbackInfo callback) {
        var selected = uiState.getWorldType().preset();
        if (selected == null || selected.unwrapKey().isEmpty()
                || !TallWorldSpec.SCIENTIFIC_REGION_PRESET.equals(selected.unwrapKey().orElseThrow().identifier().toString())
                || geolab$prepared != null) return;
        callback.cancel();
        CreateWorldScreen parent = (CreateWorldScreen) (Object) this;
        Minecraft minecraft = Minecraft.getInstance();
        try {
            var context = uiState.getSettings();
            var overworld = context.selectedDimensions().bake(context.datapackDimensions())
                    .dimensions().getValue(LevelStem.OVERWORLD);
            if (overworld == null || !(overworld.generator() instanceof NoiseBasedChunkGenerator generator))
                throw new IllegalStateException("Scientific preset requires its final baked overworld noise generator");
            String profile = ScientificChunkMapRuntimeBinder.profileFor(generator);
            ScientificGenerationOptions.fromProfile(profile).requireFreshWorldCreation();
            long seed = context.options().seed();
            var capabilities = TallWorldProductionAdmission.capabilities();
            minecraft.setScreenAndShow(new ScientificWorldPreparationScreen(parent,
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
                || !TallWorldSpec.SCIENTIFIC_REGION_PRESET.equals(selected.unwrapKey().orElseThrow().identifier().toString())) return data;
        var context = uiState.getSettings();
        // Mirror onCreate's bake: datapack overrides can replace the UI selection.
        var overworld = context.selectedDimensions().bake(context.datapackDimensions())
                .dimensions().getValue(LevelStem.OVERWORLD);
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
