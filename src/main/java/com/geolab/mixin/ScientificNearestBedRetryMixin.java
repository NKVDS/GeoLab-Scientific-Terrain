package com.geolab.mixin;

import com.geolab.worldgen.height.ai.ScientificAiRetryCacheScope;
import it.unimi.dsi.fastutil.longs.Long2LongMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Clears NearestBedSensor's retry map on scientific vertical alias-band changes. */
@Mixin(targets = "net.minecraft.world.entity.ai.sensing.NearestBedSensor")
abstract class ScientificNearestBedRetryMixin {
    @Shadow @Final private Long2LongMap batchCache;

    @Inject(method = "doTick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Mob;)V", at = @At("HEAD"))
    private void geolab$separateAliasBands(ServerLevel level, Mob body, CallbackInfo callback) {
        ScientificAiRetryCacheScope.onPosition(level, this.batchCache, body.blockPosition());
    }
}
