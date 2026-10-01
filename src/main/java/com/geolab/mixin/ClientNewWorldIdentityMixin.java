package com.geolab.mixin;

import com.geolab.worldgen.height.TallWorldProductionAdmission;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.ScientificPlanningAccess;
import com.geolab.worldgen.height.ScientificPlanningBootstrap;
import com.geolab.worldgen.ScientificChunkMapRuntimeBinder;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.world.level.storage.PrimaryLevelData;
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
        ((TallWorldIdentityAccess) data).geolab$identifyNewScientificWorld(
                TallWorldSpec.SCIENTIFIC_REGION_PRESET, TallWorldProductionAdmission.capabilities());
        ScientificChunkMapRuntimeBinder.attachFreshPlanning((ScientificPlanningAccess) data,
                uiState.getSettings().options().seed());
        return data;
    }
}
