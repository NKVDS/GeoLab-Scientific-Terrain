package com.geolab.mixin;

import com.geolab.client.ScientificPredictionAccess;
import com.geolab.worldgen.height.FullPositionTokenIndex;
import com.geolab.worldgen.height.lighting.ScientificBlockLightPipeline;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Keep native sequencing, teleport and NeoForge snapshot restore logic; replace only map addresses. */
@Mixin(BlockStatePredictionHandler.class)
abstract class ScientificPredictionPositionMixin implements ScientificPredictionAccess {
    @Unique private FullPositionTokenIndex geolab$positions;
    @Unique private boolean geolab$bound;

    @Override public void geolab$bindScientificLevel(BlockGetter level) {
        if (geolab$bound) throw new IllegalStateException("Prediction handler cannot migrate between levels");
        geolab$bound = true;
        if (ScientificBlockLightPipeline.scientific(level)) geolab$positions = new FullPositionTokenIndex();
    }

    @WrapOperation(method = "retainKnownServerState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos;asLong()J"))
    private long geolab$retainPosition(BlockPos pos, Operation<Long> original) {
        return geolab$positions == null ? original.call(pos) : geolab$positions.retain(pos);
    }

    @WrapOperation(method = {"updateKnownServerState", "retainSnapshot"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos;asLong()J"))
    private long geolab$lookupPosition(BlockPos pos, Operation<Long> original) {
        return geolab$positions == null ? original.call(pos) : geolab$positions.find(pos);
    }

    @WrapOperation(method = "endPredictionsUpTo", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos;of(J)Lnet/minecraft/core/BlockPos;"))
    private BlockPos geolab$restoreFullPosition(long key, Operation<BlockPos> original) {
        return geolab$positions == null ? original.call(key) : geolab$positions.remove(key);
    }
}
