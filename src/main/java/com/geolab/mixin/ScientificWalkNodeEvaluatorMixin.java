package com.geolab.mixin;

import com.geolab.worldgen.height.pathfinding.ScientificPathfindingKey;
import com.geolab.worldgen.height.pathfinding.ScientificPathfindingScope;
import com.geolab.worldgen.height.pathfinding.ScientificNodeEvaluatorAccess;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WalkNodeEvaluator.class)
abstract class ScientificWalkNodeEvaluatorMixin {
    @Unique private final Object2ObjectOpenHashMap<ScientificPathfindingKey, PathType> geolab$pathTypes =
            new Object2ObjectOpenHashMap<>();

    @Inject(method = "prepare", at = @At("HEAD"))
    private void geolab$prepare(net.minecraft.world.level.PathNavigationRegion level,
                                net.minecraft.world.entity.Mob entity, CallbackInfo callback) {
        geolab$pathTypes.clear();
    }

    @Inject(method = "done", at = @At("HEAD"))
    private void geolab$done(CallbackInfo callback) {
        geolab$pathTypes.clear();
    }

    @Inject(method = "getCachedPathType", at = @At("HEAD"), cancellable = true)
    private void geolab$get(int x, int y, int z, CallbackInfoReturnable<PathType> callback) {
        ScientificNodeEvaluatorAccess base = (ScientificNodeEvaluatorAccess) this;
        PathfindingContext currentContext = base.geolab$pathfindingContext();
        if (currentContext == null || !ScientificPathfindingScope.scientific(currentContext.level())) return;
        ScientificPathfindingKey key = new ScientificPathfindingKey(x, y, z);
        callback.setReturnValue(geolab$pathTypes.computeIfAbsent(key,
                ignored -> ((WalkNodeEvaluator) (Object) this).getPathTypeOfMob(currentContext, x, y, z, base.geolab$pathfindingMob())));
    }
}
