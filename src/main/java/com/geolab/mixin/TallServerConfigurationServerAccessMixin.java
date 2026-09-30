package com.geolab.mixin;

import com.geolab.worldgen.height.TallConfigurationServerAccess;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;

/** Exposes the pinned server field to the transport registration gate. */
@Mixin(ServerCommonPacketListenerImpl.class)
abstract class TallServerConfigurationServerAccessMixin implements TallConfigurationServerAccess {
    @Shadow @Final protected MinecraftServer server;

    @Override
    public MinecraftServer geolab$server() {
        return server;
    }
}
