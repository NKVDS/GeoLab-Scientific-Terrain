package com.geolab.mixin;

import com.geolab.client.ScientificDestructionPositions;
import com.geolab.client.ScientificPredictionAccess;
import com.geolab.worldgen.height.FullPositionTokenIndex;
import com.geolab.worldgen.height.lighting.ScientificBlockLightPipeline;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import java.util.SortedSet;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.BlockDestructionProgress;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class ScientificClientPositionMapsMixin implements ScientificDestructionPositions {
    @Shadow @Final private BlockStatePredictionHandler blockStatePredictionHandler;
    @Shadow @Final private Long2ObjectMap<SortedSet<BlockDestructionProgress>> destructionProgress;
    @Unique private FullPositionTokenIndex geolab$destructionPositions;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void geolab$bindScientificMaps(CallbackInfo callback) {
        ClientLevel level = (ClientLevel) (Object) this;
        ((ScientificPredictionAccess) blockStatePredictionHandler).geolab$bindScientificLevel(level);
        if (ScientificBlockLightPipeline.scientific(level)) geolab$destructionPositions = new FullPositionTokenIndex();
    }

    @WrapOperation(method = "destroyBlockProgress", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos;asLong()J"))
    private long geolab$retainDestructionPosition(BlockPos pos, Operation<Long> original) {
        return geolab$destructionPositions == null ? original.call(pos) : geolab$destructionPositions.retain(pos);
    }

    @WrapOperation(method = "removeProgress", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos;asLong()J"))
    private long geolab$lookupDestructionPosition(BlockPos pos, Operation<Long> original) {
        return geolab$destructionPositions == null ? original.call(pos) : geolab$destructionPositions.find(pos);
    }

    @Inject(method = "removeProgress", at = @At("RETURN"))
    private void geolab$releaseFinishedDestruction(BlockDestructionProgress progress, CallbackInfo callback) {
        if (geolab$destructionPositions != null && !destructionProgress.containsKey(geolab$destructionPositions.find(progress.getPos())))
            geolab$destructionPositions.release(progress.getPos());
    }

    @Override public long geolab$destructionKey(BlockPos pos) {
        return geolab$destructionPositions == null ? pos.asLong() : geolab$destructionPositions.find(pos);
    }

    @Override public BlockPos geolab$destructionPosition(long key) {
        return geolab$destructionPositions == null ? BlockPos.of(key) : geolab$destructionPositions.resolve(key);
    }
}
