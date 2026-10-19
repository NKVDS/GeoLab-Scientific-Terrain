package com.geolab.qa.materials.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.function.IntSupplier;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Isolated fixture substitutes ticket priority only; native task/propagation code remains intact. */
@Mixin(ThreadedLevelLightEngine.class)
abstract class ThreadedLightQueueFixtureMixin {
    @WrapOperation(method = "addTask(IILnet/minecraft/server/level/ThreadedLevelLightEngine$TaskType;Ljava/lang/Runnable;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ChunkMap;getChunkQueueLevel(J)Ljava/util/function/IntSupplier;"))
    private IntSupplier geolabqa$priority(ChunkMap map, long pos, Operation<IntSupplier> original) {
        if (map == null && Boolean.getBoolean("geolab.causalThreadedLightProbe")) return () -> 0;
        return original.call(map, pos);
    }
}
