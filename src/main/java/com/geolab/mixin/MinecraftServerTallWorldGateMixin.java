package com.geolab.mixin;

import com.geolab.worldgen.height.TallWorldRuntimeGate;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Covers integrated, dedicated, newly created and previously saved worlds. */
@Mixin(MinecraftServer.class)
abstract class MinecraftServerTallWorldGateMixin {
    @Inject(method = "createLevels", at = @At("HEAD"))
    private void geolab$denyUnadmittedTallStems(CallbackInfo callback) {
        MinecraftServer server = (MinecraftServer) (Object) this;
        TallWorldRuntimeGate.requireConsistentIdentity(
                server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM), server.getWorldData());
        TallWorldRuntimeGate.requireNoUnadmittedTallWorld(
                server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM));
    }
}
