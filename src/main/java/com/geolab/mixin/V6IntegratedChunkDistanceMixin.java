package com.geolab.mixin;

import com.geolab.worldgen.height.lighting.ScientificBlockLightPipeline;
import com.geolab.worldgen.v6.carrier.V6RuntimeChunkBudget;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.server.IntegratedServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(IntegratedServer.class)
abstract class V6IntegratedChunkDistanceMixin {
    @Unique
    private static final int GEOLAB_V6_MAX_DISTANCE =
            V6RuntimeChunkBudget.configuredMaximum(Integer.getInteger("geolab.v6.integratedChunkDistance",
                    V6RuntimeChunkBudget.defaultMaximum(Runtime.getRuntime().maxMemory())));

    // The integrated server and client share a heap. Bound both the view and simulation ticket radii.
    @ModifyExpressionValue(method = "tickServer",
            at = @At(value = "INVOKE", target = "Ljava/lang/Math;max(II)I", remap = false),
            require = 2, allow = 2)
    private int geolab$limitIntegratedChunkDistance(int requested) {
        IntegratedServer server = (IntegratedServer) (Object) this;
        var level = server.overworld();
        if (level != null && ScientificBlockLightPipeline.scientific(level)) {
            return V6RuntimeChunkBudget.effectiveDistance(requested, GEOLAB_V6_MAX_DISTANCE);
        }
        return requested;
    }
}
