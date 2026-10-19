package com.geolab.qa.clienthooks.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Independent observer at the same native extension point used by Sodium. */
@Mixin(ClientPacketListener.class)
abstract class NativeLightReturnMixin {
    @Unique private int geolabqa$nativeLightReturns;

    @Inject(method = "applyLightData", at = @At("RETURN"))
    private void geolabqa$observe(int x, int z, ClientboundLightUpdatePacketData data,
            boolean rebuild, CallbackInfo callback) {
        geolabqa$nativeLightReturns++;
    }
}
