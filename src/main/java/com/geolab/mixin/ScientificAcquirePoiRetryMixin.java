package com.geolab.mixin;

import com.geolab.worldgen.height.ai.ScientificAiRetryCacheScope;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.behavior.declarative.MemoryAccessor;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.core.Holder;
import org.apache.commons.lang3.mutable.MutableLong;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Clears AcquirePoi's captured retry map only on a scientific Y-alias-band transition. */
@Mixin(targets = "net.minecraft.world.entity.ai.behavior.AcquirePoi")
abstract class ScientificAcquirePoiRetryMixin {
    @Inject(method = "lambda$create$3", at = @At("HEAD"))
    private static void geolab$separateAliasBands(
            boolean onlyIfAdult, MutableLong nextScheduledStart, Long2ObjectMap<?> batchCache,
            Predicate<Holder<PoiType>> poiType, BiPredicate<ServerLevel, BlockPos> validPoi,
            MemoryAccessor<?, ?> memory, Optional<Byte> onPoiAcquisitionEvent,
            ServerLevel level, PathfinderMob body, long timestamp,
            CallbackInfoReturnable<Boolean> callback) {
        ScientificAiRetryCacheScope.onPosition(level, batchCache, body.blockPosition());
    }
}
