package com.geolab.mixin;

import com.geolab.worldgen.height.TallWorldProductionAdmission;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.ScientificPlanningAccess;
import com.geolab.worldgen.height.ScientificPlanningBootstrap;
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
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(CreateWorldScreen.class)
abstract class ClientNewWorldIdentityMixin {
    @Shadow @Final private WorldCreationUiState uiState;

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
        if (ScientificGenerationOptions.fromProfile(profile).isNatural())
            throw new IllegalStateException("Natural metre terrain is diagnostics-only; new-world creation is not certified");
        ((TallWorldIdentityAccess) data).geolab$identifyNewScientificWorld(
                TallWorldSpec.SCIENTIFIC_REGION_PRESET, TallWorldProductionAdmission.capabilities());
        ScientificChunkMapRuntimeBinder.attachFreshPlanning((ScientificPlanningAccess) data,
                context.options().seed(), profile);
        return data;
    }
}
