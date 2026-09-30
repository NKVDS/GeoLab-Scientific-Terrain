package com.geolab.mixin;

import com.geolab.worldgen.height.TallWorldTransportConnectionState;
import com.geolab.worldgen.height.TallTransportConfigurationTask;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Binds the Minecraft Connection handler to its Netty channel for codec wrappers. */
@Mixin(Connection.class)
abstract class TallConnectionTransportLifecycleMixin {
    @Inject(method = "channelActive", at = @At("TAIL"))
    private void geolab$bind(ChannelHandlerContext context, CallbackInfo callback) {
        TallWorldTransportConnectionState.bind(context.channel(), (Connection) (Object) this);
    }

    @Inject(method = "channelInactive", at = @At("HEAD"))
    private void geolab$unbind(ChannelHandlerContext context, CallbackInfo callback) {
        TallWorldTransportConnectionState.unbind(context.channel(), (Connection) (Object) this);
        TallTransportConfigurationTask.forget((Connection) (Object) this);
    }
}
