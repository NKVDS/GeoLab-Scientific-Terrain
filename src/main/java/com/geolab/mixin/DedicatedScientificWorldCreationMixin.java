package com.geolab.mixin;

import com.geolab.worldgen.height.TallWorldAdmission;
import com.geolab.worldgen.height.TallWorldProductionAdmission;
import com.geolab.worldgen.height.TallWorldRecipeGate;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.v5.S2SeededAlpineChunkGenerator;
import com.geolab.worldgen.v5.V5S1ProductionAdmission;
import com.geolab.worldgen.v5.V5S1ChunkGenerator;
import com.geolab.worldgen.v5.V5S1SceneGenerator;
import com.geolab.worldgen.v6.carrier.V6ChunkGenerator;
import com.geolab.worldgen.v6.carrier.V6ProductionAdmission;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.dimension.LevelStem;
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
        var capabilities = TallWorldSpec.isV6Preset(this.levelType)
                ? V6ProductionAdmission.capabilities()
                : (TallWorldSpec.isV5S1Preset(this.levelType)
                    || TallWorldSpec.isV5S2Preset(this.levelType))
                    ? V5S1ProductionAdmission.capabilities()
                    : TallWorldProductionAdmission.capabilities();
        TallWorldAdmission.requireCommit(recipe.presetId(), recipe, capabilities, false);
    }

    @Inject(method = "create", at = @At("RETURN"))
    private void geolab$requireShelteredSnowIdentity(HolderLookup.Provider registries,
                                                   CallbackInfoReturnable<WorldDimensions> callback) {
        if (TallWorldSpec.isV6Preset(this.levelType)) {
            boolean v6Matches = callback.getReturnValue().get(LevelStem.OVERWORLD)
                    .map(stem -> stem.generator() instanceof V6ChunkGenerator)
                    .orElse(false);
            if (!v6Matches) throw new IllegalStateException("V6 preset has incompatible generator identity");
            return;
        }
        if (TallWorldSpec.isV5S2Preset(this.levelType)) {
            boolean s2Matches = callback.getReturnValue().get(LevelStem.OVERWORLD)
                    .map(stem -> stem.generator() instanceof S2SeededAlpineChunkGenerator generator
                            && S2SeededAlpineChunkGenerator.isSupportedModel(generator.modelVersion()))
                    .orElse(false);
            if (!s2Matches) throw new IllegalStateException("S2 preset has incompatible generator identity");
            return;
        }
        boolean heterogeneous = TallWorldSpec.SCIENTIFIC_REGION_HETEROGENEOUS_SNOW_PRESET.equals(this.levelType)
                || TallWorldSpec.SCIENTIFIC_REGION_HETEROGENEOUS_SNOW_FINITE_PRESET.equals(this.levelType);
        boolean expanded = TallWorldSpec.SCIENTIFIC_REGION_EXPANDED_DRAINING_PRESET.equals(this.levelType)
                || TallWorldSpec.SCIENTIFIC_REGION_EXPANDED_DRAINING_FINITE_PRESET.equals(this.levelType);
        boolean playable = TallWorldSpec.SCIENTIFIC_REGION_SHELTERED_SNOW_PRESET.equals(this.levelType)
                || TallWorldSpec.SCIENTIFIC_REGION_HETEROGENEOUS_SNOW_PRESET.equals(this.levelType)
                || TallWorldSpec.SCIENTIFIC_REGION_EXPANDED_DRAINING_PRESET.equals(this.levelType);
        boolean finite = TallWorldSpec.SCIENTIFIC_REGION_SHELTERED_SNOW_FINITE_PRESET.equals(this.levelType)
                || TallWorldSpec.SCIENTIFIC_REGION_HETEROGENEOUS_SNOW_FINITE_PRESET.equals(this.levelType)
                || TallWorldSpec.SCIENTIFIC_REGION_EXPANDED_DRAINING_FINITE_PRESET.equals(this.levelType);
        if (!playable && !finite) return;
        String expectedModel = expanded ? V5S1SceneGenerator.EXPANDED_DRAINING_MODEL_VERSION
                : heterogeneous ? V5S1SceneGenerator.HETEROGENEOUS_SNOW_MODEL_VERSION
                : V5S1SceneGenerator.SHELTERED_SNOW_MODEL_VERSION;
        boolean matches = callback.getReturnValue().get(LevelStem.OVERWORLD)
                .map(stem -> stem.generator() instanceof V5S1ChunkGenerator generator
                        && expectedModel.equals(generator.modelVersion())
                        && generator.isPlayable() == playable).orElse(false);
        if (!matches) throw new IllegalStateException("Snow preset has incompatible generator identity");
    }
}
