package com.geolab.mixin;

import com.geolab.worldgen.height.pathfinding.ScientificPathfindingKey;
import com.geolab.worldgen.height.pathfinding.ScientificPathfindingScope;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathTypeCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps the native fixed-size path cache lossless only for an admitted scientific level. */
@Mixin(PathTypeCache.class)
abstract class ScientificPathTypeCacheMixin {
    @Unique private final ScientificPathfindingKey[] geolab$keys = new ScientificPathfindingKey[4096];
    @Unique private final PathType[] geolab$values = new PathType[4096];
    @Unique private boolean geolab$scientificSeen;

    @Inject(method = "getOrCompute", at = @At("HEAD"), cancellable = true)
    private void geolab$get(BlockGetter level, BlockPos pos, CallbackInfoReturnable<PathType> callback) {
        if (!ScientificPathfindingScope.scientific(level)) return;
        geolab$scientificSeen = true;
        ScientificPathfindingKey key = new ScientificPathfindingKey(pos.getX(), pos.getY(), pos.getZ());
        int slot = ScientificPathfindingScope.slot(key.x(), key.y(), key.z());
        if (!key.equals(geolab$keys[slot])) {
            geolab$keys[slot] = key;
            geolab$values[slot] = ScientificWalkNodeEvaluatorInvoker.geolab$getPathTypeFromState(level, pos);
        }
        callback.setReturnValue(geolab$values[slot]);
    }

    @Inject(method = "invalidate", at = @At("HEAD"))
    private void geolab$invalidate(BlockPos pos, CallbackInfo callback) {
        if (!geolab$scientificSeen) return;
        ScientificPathfindingKey key = new ScientificPathfindingKey(pos.getX(), pos.getY(), pos.getZ());
        int slot = ScientificPathfindingScope.slot(key.x(), key.y(), key.z());
        if (!key.equals(geolab$keys[slot])) return;
        geolab$keys[slot] = null;
        geolab$values[slot] = null;
    }
}
