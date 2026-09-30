package com.geolab.mixin;

import com.geolab.worldgen.height.collision.TallCollisionVisits;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Entity.class)
abstract class ScientificEntityIntersectionMixin {
    @Shadow @Final private LongSet visitedBlocks;

    @WrapMethod(method = "checkInsideBlocks(Ljava/util/List;Lnet/minecraft/world/entity/InsideBlockEffectApplier$StepBasedCollector;)V")
    private void geolab$visitMovementWithFullCoordinates(List<?> movements,
            InsideBlockEffectApplier.StepBasedCollector effects, Operation<Void> original) {
        Entity entity = (Entity) (Object) this;
        boolean scientific = TallCollisionVisits.scientific(entity.level());
        if (scientific) visitedBlocks.clear();
        try {
            TallCollisionVisits.withLevel(entity.level(), () -> {
                original.call(movements, effects);
                return null;
            });
        } finally {
            if (scientific) visitedBlocks.clear(); // Also discard ephemeral tokens on exceptional exits.
        }
    }

    // Name verified against the pinned bytecode, not inferred from lambda ordering.
    @WrapOperation(method = "lambda$checkInsideBlocks$0", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos;asLong()J"))
    private long geolab$losslessEntityVisit(BlockPos pos, Operation<Long> original) {
        return TallCollisionVisits.active() ? TallCollisionVisits.identity(pos) : original.call(pos);
    }
}
