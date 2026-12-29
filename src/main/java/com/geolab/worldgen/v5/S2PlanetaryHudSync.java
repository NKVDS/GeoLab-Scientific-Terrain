package com.geolab.worldgen.v5;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.WorldData;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Common/server registration & login dispatcher for {@link S2PlanetaryHudPayload}.
 * Keeps client classes isolated from server startup.
 */
public final class S2PlanetaryHudSync {
    private S2PlanetaryHudSync() {}

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1")
                .optional()
                .playToClient(S2PlanetaryHudPayload.TYPE, S2PlanetaryHudPayload.STREAM_CODEC);
    }

    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        MinecraftServer server = player.level().getServer();
        if (server == null) {
            return;
        }
        WorldData worldData = server.getWorldData();
        S2PlanetaryHudPayload payload = resolvePayload(server, worldData);
        if (player.connection.hasChannel(S2PlanetaryHudPayload.TYPE)) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    public static S2PlanetaryHudPayload resolvePayload(MinecraftServer server, WorldData worldData) {
        if (worldData instanceof com.geolab.worldgen.v6.core.V6WorldAccess v6) {
            var v6Id = v6.geolab$v6Identity();
            if (v6Id.isPresent()) {
                return S2PlanetaryHudPayload.fromV6Identity(v6Id.get());
            }
        }
        if (server.overworld() != null
                && server.overworld().getChunkSource().getGenerator() instanceof com.geolab.worldgen.v6.carrier.V6ChunkGenerator v6Gen) {
            long seed = server.getWorldGenSettings().options().seed();
            return S2PlanetaryHudPayload.fromV6Identity(v6Gen.boundIdentity().orElseGet(() -> v6Gen.resolveWorldIdentity(seed)));
        }
        if (worldData instanceof S2WorldAccess s2) {
            var fullId = s2.geolab$s2Identity();
            if (fullId.isPresent()) {
                return S2PlanetaryHudPayload.fromIdentity(fullId.get());
            }
            if (s2.geolab$s2Seed().isPresent() && s2.geolab$s2Model().isPresent()) {
                long seed = s2.geolab$s2Seed().getAsLong();
                String model = s2.geolab$s2Model().get();
                String genId = s2.geolab$s2GenerationIdentity()
                        .orElseGet(() -> S2WorldNbt.generationIdentity(model));
                return S2PlanetaryHudPayload.fromIdentity(S2WorldNbt.prepare(seed, model, genId));
            }
        }
        if (server.overworld() != null
                && server.overworld().getChunkSource().getGenerator() instanceof S2SeededAlpineChunkGenerator s2Gen) {
            long seed = server.getWorldGenSettings().options().seed();
            return S2PlanetaryHudPayload.fromIdentity(s2Gen.resolveWorldIdentity(seed));
        }
        return S2PlanetaryHudPayload.inactive();
    }
}
