package com.geolab.qa.tall.mixin;

import com.geolab.qa.tall.TallWorldQaPermit;
import com.geolab.worldgen.height.TallWorldRuntimeGate;
import net.minecraft.core.Registry;
import net.minecraft.world.level.dimension.LevelStem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** QA-only runtime permit after production identity consistency checks have passed. */
@Mixin(value = TallWorldRuntimeGate.class, remap = false)
public abstract class QaRuntimeGateMixin {
    @Inject(method = "requireNoUnadmittedTallWorld", at = @At("HEAD"), cancellable = true, remap = false)
    private static void geolab$qaPermit(Registry<LevelStem> dimensions, CallbackInfo callback) {
        TallWorldQaPermit.requireRuntime(dimensions);
        callback.cancel();
    }
}
