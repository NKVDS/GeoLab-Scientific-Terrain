package com.geolab.qa.tall.mixin;

import com.geolab.qa.tall.TallWorldQaPermit;
import com.geolab.worldgen.height.TallWorldAdmission;
import com.geolab.worldgen.height.TallWorldCapabilities;
import com.geolab.worldgen.height.TallWorldSpec;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** QA-only bypass; the production admission gate remains closed and unchanged. */
@Mixin(value = TallWorldAdmission.class, remap = false)
public abstract class QaAdmissionMixin {
    @Inject(method = "requireCommit", at = @At("HEAD"), cancellable = true, remap = false)
    private static void geolab$qaPermit(String selectedPreset, TallWorldSpec spec,
            TallWorldCapabilities capabilities, boolean existingWorld,
            CallbackInfoReturnable<TallWorldSpec> callback) {
        callback.setReturnValue(TallWorldQaPermit.requireCreation(selectedPreset, spec, existingWorld));
    }
}
