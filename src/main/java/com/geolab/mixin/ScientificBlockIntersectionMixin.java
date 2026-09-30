package com.geolab.mixin;

import com.geolab.worldgen.height.collision.TallCollisionVisits;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Preserve the pinned traversal geometry; replace only its visited-set identity. */
@Mixin(BlockGetter.class)
public interface ScientificBlockIntersectionMixin {
    @WrapOperation(method = {"forEachBlockIntersectedBetween", "addCollisionsAlongTravel"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;asLong()J"))
    private static long geolab$losslessVisitedBlock(BlockPos pos, Operation<Long> original) {
        return TallCollisionVisits.active() ? TallCollisionVisits.identity(pos) : original.call(pos);
    }
}
