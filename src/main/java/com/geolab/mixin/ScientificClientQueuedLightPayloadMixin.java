package com.geolab.mixin;

import com.geolab.client.model.ScientificClientLightPayload;
import com.geolab.worldgen.height.lighting.ScientificBlockLightPipeline;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ClientPacketListener.class)
abstract class ScientificClientQueuedLightPayloadMixin {
    @Shadow private ClientLevel level;
    @Shadow private void applyLightData(int x, int z, ClientboundLightUpdatePacketData data, boolean rebuild) { throw new AssertionError(); }
    @Shadow private void enableChunkLight(LevelChunk chunk, int x, int z) { throw new AssertionError(); }

    @Redirect(method = "handleLevelChunkWithLight(Lnet/minecraft/network/protocol/game/ClientboundLevelChunkWithLightPacket;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;queueLightUpdate(Ljava/lang/Runnable;)V"),
            require = 1, expect = 1, allow = 1)
    private void geolab$captureCombinedLight(ClientLevel target, Runnable nativeAction, ClientboundLevelChunkWithLightPacket packet) {
        if (!ScientificBlockLightPipeline.scientific(target)) {
            target.queueLightUpdate(nativeAction);
            return;
        }
        ScientificClientLightPayload payload = ScientificClientLightPayload.capture(packet.getLightData());
        target.queueLightUpdate(payload == null ? nativeAction : geolab$capturedLightAction(packet.getX(), packet.getZ(), payload, true));
    }

    @Redirect(method = "handleLightUpdatePacket(Lnet/minecraft/network/protocol/game/ClientboundLightUpdatePacket;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;queueLightUpdate(Ljava/lang/Runnable;)V"),
            require = 1, expect = 1, allow = 1)
    private void geolab$captureStandaloneLight(ClientLevel target, Runnable nativeAction, ClientboundLightUpdatePacket packet) {
        if (!ScientificBlockLightPipeline.scientific(target)) {
            target.queueLightUpdate(nativeAction);
            return;
        }
        ScientificClientLightPayload payload = ScientificClientLightPayload.capture(packet.getLightData());
        target.queueLightUpdate(payload == null ? nativeAction : geolab$capturedLightAction(packet.getX(), packet.getZ(), payload, false));
    }

    @Unique
    private Runnable geolab$capturedLightAction(int x, int z, ScientificClientLightPayload payload, boolean combined) {
        // This factory has no packet/lightData/nativeAction parameter for a lambda to retain.
        return () -> {
            ClientLevel current = this.level;
            // Preserve native RETURN hooks, including renderer light-ready admission.
            // Expanded arrays exist only for this action, never in the backlog.
            this.applyLightData(x, z, payload.nativeData(x, z, current.getChunkSource().getLightEngine()), !combined);
            if (combined) {
                LevelChunk chunk = this.level.getChunkSource().getChunk(x, z, false);
                if (chunk != null) this.enableChunkLight(chunk, x, z);
            }
        };
    }
}
