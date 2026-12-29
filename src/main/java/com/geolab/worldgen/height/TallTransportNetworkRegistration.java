package com.geolab.worldgen.height;

import net.minecraft.network.Connection;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.storage.WorldData;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.bus.api.SubscribeEvent;

/** Parent-facing NeoForge registration hooks; intentionally not self-registered. */
public final class TallTransportNetworkRegistration {
    private TallTransportNetworkRegistration() {}

    @SubscribeEvent
    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar(Integer.toString(TallWorldPositionCodec.VERSION))
                .optional()
                .configurationBidirectional(TallTransportCapabilityPayload.TYPE,
                        TallTransportCapabilityPayload.STREAM_CODEC,
                        TallTransportConfigurationTask::handleServer);
    }

    @SubscribeEvent
    public static void registerConfigurationTask(RegisterConfigurationTasksEvent event) {
        if (!(event.getListener() instanceof TallConfigurationServerAccess access)) {
            throw new IllegalStateException("Scientific transport server access mixin is not applied");
        }
        MinecraftServer server = access.geolab$server();
        if (server == null) throw new IllegalStateException("Configuration listener has no MinecraftServer");
        if (!hasScientificIdentity(server)) {
            // The central world gate normally rejects this combination before
            // startup. Do not silently downgrade if an invalid level slips in.
            for (var level : server.getAllLevels()) {
                if (ScientificTallCodecBounds.tallTuple(level.getMinY(), level.getHeight())) {
                    event.getListener().disconnect(Component.literal("Scientific world is missing its saved identity"));
                    return;
                }
            }
            return;
        }
        if (!isAuthoritativelyScientific(server)) {
            event.getListener().disconnect(Component.literal("Scientific world identity does not match effective dimensions"));
            return;
        }
        if (!event.getListener().hasChannel(TallTransportCapabilityPayload.TYPE)) {
            event.getListener().disconnect(Component.literal("Scientific transport capability is required"));
            return;
        }
        registerScientificConfigurationTask(event,
                TallWorldHandshake.forSpec(TallWorldSpec.scientificBareRock()));
    }

    public static void registerScientificConfigurationTask(RegisterConfigurationTasksEvent event,
                                                           TallWorldHandshake claim) {
        Connection connection = event.getListener().getConnection();
        if (claim == null) throw new NullPointerException("claim");
        TallWorldHandshake canonical = TallWorldHandshake.forSpec(TallWorldSpec.scientificBareRock());
        if (!canonical.accepts(claim)) throw new IllegalArgumentException("Unsupported scientific transport claim");
        if (!event.getListener().hasChannel(TallTransportCapabilityPayload.TYPE)) {
            throw new IllegalStateException("Scientific transport capability is not available on this connection");
        }
        TallTransportConfigurationTask.registerLocalClaim(connection, claim);
        event.register(new TallTransportConfigurationTask(connection, claim));
    }

    /** Saved identity and the live effective overworld must agree exactly. */
    public static boolean isAuthoritativelyScientific(MinecraftServer server) {
        if (server == null || server.overworld() == null) return false;
        WorldData data = server.getWorldData();
        if (!(data instanceof TallWorldIdentityAccess access)) return false;
        var metadata = access.geolab$tallIdentity();
        if (metadata.isEmpty()) return false;
        metadata.orElseThrow().requireMatches(TallWorldSpec.scientificBareRock());
        var overworld = server.overworld();
        for (var level : server.getAllLevels()) {
            if (level != overworld && ScientificTallCodecBounds.tallTuple(level.getMinY(), level.getHeight()))
                return false;
        }
        ResourceKey<DimensionType> dimensionKey = ResourceKey.create(Registries.DIMENSION_TYPE,
                Identifier.parse("geolab:scientific_tall_overworld"));
        if (!overworld.dimensionTypeRegistration().is(dimensionKey)
                || overworld.dimensionType().minY() != TallWorldSpec.MIN_Y
                || overworld.dimensionType().height() != TallWorldSpec.HEIGHT
                || overworld.dimensionType().logicalHeight() != TallWorldSpec.HEIGHT) return false;
        if (overworld.getChunkSource().getGenerator() instanceof com.geolab.worldgen.v5.V5S1ChunkGenerator v5)
            return v5.requireScene().request().seed() == server.getWorldGenSettings().options().seed()
                    && com.geolab.worldgen.v5.V5S1WorldLifecycle.matches(data, v5);
        if (overworld.getChunkSource().getGenerator() instanceof com.geolab.worldgen.v5.S2SeededAlpineChunkGenerator s2)
            return s2.boundSeed().isPresent()
                    && s2.boundSeed().getAsLong() == server.getWorldGenSettings().options().seed()
                    && com.geolab.worldgen.v5.S2WorldLifecycle.matches(data, s2);
        if (overworld.getChunkSource().getGenerator() instanceof com.geolab.worldgen.v6.carrier.V6ChunkGenerator v6)
            return v6.boundSeed().isPresent()
                    && v6.boundSeed().getAsLong() == server.getWorldGenSettings().options().seed()
                    && com.geolab.worldgen.v6.carrier.V6WorldLifecycle.matches(data, v6);
        if (!(overworld.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator generator)) return false;
        return hasSupportedScientificNoise(generator.generatorSettings());
    }

    static boolean hasSupportedScientificNoise(Holder<NoiseGeneratorSettings> settings) {
        return TallWorldRuntimeGate.isAdmittedNoiseSettings(settings)
                && !settings.value().aquifersEnabled()
                && settings.value().noiseSettings().minY() == TallWorldSpec.MIN_Y
                && settings.value().noiseSettings().height() == TallWorldSpec.HEIGHT;
    }

    private static boolean hasScientificIdentity(MinecraftServer server) {
        if (server == null || !(server.getWorldData() instanceof TallWorldIdentityAccess access)) return false;
        return access.geolab$tallIdentity().isPresent();
    }
}
