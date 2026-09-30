package com.geolab.mixin;

import com.geolab.worldgen.height.pathfinding.ScientificPathfindingKey;
import com.geolab.worldgen.height.pathfinding.ScientificPathfindingScope;
import com.geolab.worldgen.height.pathfinding.ScientificNodeEvaluatorAccess;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.NodeEvaluator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Replaces NodeEvaluator's 8-bit-Y hash map key only in scientific path searches. */
@Mixin(NodeEvaluator.class)
abstract class ScientificNodeEvaluatorMixin implements ScientificNodeEvaluatorAccess {
    @Shadow protected net.minecraft.world.level.pathfinder.PathfindingContext currentContext;
    @Shadow protected net.minecraft.world.entity.Mob mob;
    @Unique private final Object2ObjectOpenHashMap<ScientificPathfindingKey, Node> geolab$nodes =
            new Object2ObjectOpenHashMap<>();

    @Override public net.minecraft.world.level.pathfinder.PathfindingContext geolab$pathfindingContext() {
        return currentContext;
    }

    @Override public net.minecraft.world.entity.Mob geolab$pathfindingMob() {
        return mob;
    }

    @Override public void geolab$setPathfindingContext(net.minecraft.world.level.pathfinder.PathfindingContext context) {
        currentContext = context;
    }

    @Override public void geolab$setPathfindingMob(net.minecraft.world.entity.Mob value) {
        mob = value;
    }

    @Inject(method = "prepare", at = @At("HEAD"))
    private void geolab$prepare(net.minecraft.world.level.PathNavigationRegion level,
                                net.minecraft.world.entity.Mob entity, CallbackInfo callback) {
        geolab$nodes.clear();
    }

    @Inject(method = "done", at = @At("HEAD"))
    private void geolab$done(CallbackInfo callback) {
        geolab$nodes.clear();
    }

    @Inject(method = "getNode(III)Lnet/minecraft/world/level/pathfinder/Node;", at = @At("HEAD"), cancellable = true)
    private void geolab$getNode(int x, int y, int z, CallbackInfoReturnable<Node> callback) {
        if (currentContext == null || !ScientificPathfindingScope.scientific(currentContext.level())) return;
        ScientificPathfindingKey key = new ScientificPathfindingKey(x, y, z);
        callback.setReturnValue(geolab$nodes.computeIfAbsent(key, ignored -> new Node(x, y, z)));
    }
}
