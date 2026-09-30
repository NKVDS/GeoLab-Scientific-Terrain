package com.geolab.mixin;

import com.geolab.worldgen.height.ai.ScientificAiRetryCacheScope;
import it.unimi.dsi.fastutil.longs.Long2LongMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.behavior.declarative.MemoryAccessor;
import org.apache.commons.lang3.mutable.MutableLong;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Clears SetClosestHomeAsWalkTarget's captured retry map on scientific band changes. */
@Mixin(targets = "net.minecraft.world.entity.ai.behavior.SetClosestHomeAsWalkTarget")
abstract class ScientificSetClosestHomeRetryMixin {
    @Inject(method = "lambda$create$2", at = @At("HEAD"))
    private static void geolab$separateAliasBands(
            MutableLong lastUpdate, Long2LongMap batchCache, MemoryAccessor<?, ?> walkTarget,
            float speedModifier, ServerLevel level, PathfinderMob body, long timestamp,
            CallbackInfoReturnable<Boolean> callback) {
        ScientificAiRetryCacheScope.onPosition(level, batchCache, body.blockPosition());
    }
}
