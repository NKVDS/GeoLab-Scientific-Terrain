package com.geolab.mixin;

import com.geolab.worldgen.BiomeTemperatureCacheScope;
import com.geolab.worldgen.StaticClimateControl;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Weather-freezing runs even when it is not raining; disabling snowfall alone is insufficient. */
@Mixin(Biome.class)
abstract class BiomeStaticClimateMixin {
    @Shadow
    private float getHeightAdjustedTemperature(BlockPos pos, int seaLevel) {
        throw new AssertionError("Mixin shadow");
    }

    @Inject(method = "getTemperature(Lnet/minecraft/core/BlockPos;I)F", at = @At("HEAD"), cancellable = true)
    private void geolab$avoidPackedTemperatureAlias(BlockPos pos, int seaLevel,
                                                      CallbackInfoReturnable<Float> callback) {
        if (BiomeTemperatureCacheScope.requiresUncachedTemperature(pos)) {
            callback.setReturnValue(this.getHeightAdjustedTemperature(pos, seaLevel));
        }
    }

    @Inject(method = "shouldFreeze(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Z)Z",
            at = @At("HEAD"), cancellable = true)
    private void geolab$noUnplannedIce(LevelReader level, BlockPos pos, boolean checkNeighbors,
                                      CallbackInfoReturnable<Boolean> callback) {
        if (StaticClimateControl.isManaged(level, pos)) callback.setReturnValue(false);
    }

    @Inject(method = "shouldSnow", at = @At("HEAD"), cancellable = true)
    private void geolab$noUnplannedSnow(LevelReader level, BlockPos pos,
                                       CallbackInfoReturnable<Boolean> callback) {
        if (StaticClimateControl.isManaged(level, pos)) callback.setReturnValue(false);
    }
}