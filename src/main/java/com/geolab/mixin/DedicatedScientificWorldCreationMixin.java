package com.geolab.mixin;

import com.geolab.worldgen.height.TallWorldAdmission;
import com.geolab.worldgen.height.TallWorldProductionAdmission;
import com.geolab.worldgen.height.TallWorldRecipeGate;
import com.geolab.worldgen.height.TallWorldSpec;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.levelgen.WorldDimensions;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Dedicated new-world admission, before resolving the preset's dimensions.
 * In pinned MC 26.2, Main's existing-level-data branch does not call
 * DedicatedServerProperties.createDimensions -> WorldDimensionData.create.
 * Do not move this check to registry decoding or general server-level loading.
 */
@Mixin(targets = "net.minecraft.server.dedicated.DedicatedServerProperties$WorldDimensionData")
abstract class DedicatedScientificWorldCreationMixin {
    @Shadow @Final private String levelType;

    @Inject(method = "create", at = @At("HEAD"))
    private void geolab$requireTallWorldBeforeDimensions(HolderLookup.Provider registries,
                                                        CallbackInfoReturnable<WorldDimensions> callback) {
        if (!TallWorldRecipeGate.permits(this.levelType)) return;
        TallWorldSpec recipe = TallWorldRecipeGate.require(this.levelType);
        TallWorldAdmission.requireCommit(recipe.presetId(), recipe,
            TallWorldProductionAdmission.capabilities(), false);
    }
}
