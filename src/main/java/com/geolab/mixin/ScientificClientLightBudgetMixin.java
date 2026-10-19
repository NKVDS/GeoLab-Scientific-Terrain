package com.geolab.mixin;

import com.geolab.client.model.ScientificClientLightQueueDrain;
import com.geolab.worldgen.height.lighting.ScientificBlockLightPipeline;
import java.util.Deque;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The scientific high-world queue retains native FIFO actions across client frames. */
@Mixin(ClientLevel.class)
abstract class ScientificClientLightBudgetMixin {
    @Shadow @Final private Deque<Runnable> lightUpdateQueue;

    @Inject(method = "queueLightUpdate(Ljava/lang/Runnable;)V", at = @At("RETURN"), require = 1)
    private void geolab$observeLightEnqueue(Runnable action, CallbackInfo callback) {
        if (!ScientificBlockLightPipeline.scientific((ClientLevel) (Object) this)) return;
        ScientificClientLightQueueDrain.enqueued(lightUpdateQueue.size());
    }

    @Inject(method = "pollLightUpdates()V", at = @At("HEAD"), cancellable = true, require = 1)
    private void geolab$budgetLightUpdates(CallbackInfo callback) {
        if (!ScientificBlockLightPipeline.scientific((ClientLevel) (Object) this)) return;
        ScientificClientLightQueueDrain.drain(lightUpdateQueue);
        callback.cancel();
    }
}
