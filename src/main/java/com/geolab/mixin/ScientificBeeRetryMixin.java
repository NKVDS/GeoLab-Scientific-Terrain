package com.geolab.mixin;

import com.geolab.worldgen.height.ai.ScientificAiRetryCacheScope;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.bee.Bee;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Clears Bee's short-lived flower retry cache on scientific vertical band changes. */
@Mixin(targets = "net.minecraft.world.entity.animal.bee.Bee$BeePollinateGoal")
abstract class ScientificBeeRetryMixin {
    @Shadow @Final private Bee this$0;
    @Shadow private Long2LongOpenHashMap unreachableFlowerCache;

    @Inject(method = "findNearbyFlower", at = @At("HEAD"))
    private void geolab$separateAliasBands(CallbackInfoReturnable<java.util.Optional<BlockPos>> callback) {
        ScientificAiRetryCacheScope.onPosition(this.this$0.level(), this.unreachableFlowerCache, this.this$0.blockPosition(), this);
    }
}
