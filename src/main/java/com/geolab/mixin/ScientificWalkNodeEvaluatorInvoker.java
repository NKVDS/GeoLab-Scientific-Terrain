package com.geolab.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Accesses vanilla's exact path-state classifier without copying its rules. */
@Mixin(WalkNodeEvaluator.class)
public interface ScientificWalkNodeEvaluatorInvoker {
    @Invoker("getPathTypeFromState")
    static PathType geolab$getPathTypeFromState(BlockGetter level, BlockPos pos) {
        throw new AssertionError();
    }
}
