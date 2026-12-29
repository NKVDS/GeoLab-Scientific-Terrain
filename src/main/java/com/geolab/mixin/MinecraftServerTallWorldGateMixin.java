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
        com.geolab.worldgen.v5.V5S1WorldLifecycle.beforeLevels(
                server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM), server.getWorldData(),
                server.getWorldGenSettings().options().seed());
        com.geolab.worldgen.v5.S2WorldLifecycle.beforeLevels(
                server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM), server.getWorldData(),
                server.getWorldGenSettings().options().seed());
        com.geolab.worldgen.v6.carrier.V6WorldLifecycle.beforeLevels(
                server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM), server.getWorldData(),
                server.getWorldGenSettings().options().seed());
        TallWorldRuntimeGate.requireConsistentIdentity(
                server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM), server.getWorldData());
        TallWorldRuntimeGate.requireNoUnadmittedTallWorld(
                server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM));
    }

    @Inject(method = "createLevels", at = @At("RETURN"))
    private void geolab$boundFiniteV5World(CallbackInfo callback) {
        MinecraftServer server = (MinecraftServer) (Object) this;
        if (server.overworld().getChunkSource().getGenerator() instanceof com.geolab.worldgen.v5.V5S1ChunkGenerator v5
                && !v5.isPlayable()) {
            // Keep the reachable area eight metres inside the explicit finite exterior.
            server.overworld().getWorldBorder().setCenter(0.5, 0.5);
            server.overworld().getWorldBorder().setSize(v5.finiteBorderDiameterMetres());
        }
    }
}
