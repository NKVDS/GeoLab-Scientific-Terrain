package com.geolab.worldgen.height;

import com.geolab.GeoLab;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Properties;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.dedicated.DedicatedServerProperties;
import net.minecraft.world.level.dimension.LevelStem;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/** Packaged-JAR registry decoding probe; runs only in its disposable QA directory. */
public final class TallRegistryRuntimeProbe {
    private TallRegistryRuntimeProbe() {}

    public static void onStarted(ServerStartedEvent event) {
        var server = event.getServer();
        try {
            require(server.getWorldData().getLevelName().startsWith("geolab-tall-registry-probe-"),
                    "Refusing to probe a non-QA save");
            String source = GeoLab.class.getProtectionDomain().getCodeSource().getLocation().toString();
            require(source.contains(".jar"), "Probe requires the packaged mod JAR: " + source);
            Path artifact = Path.of(GeoLab.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            String artifactHash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(Files.readAllBytes(artifact)));
            var registries = server.registryAccess();
            var dimension = registries.lookupOrThrow(Registries.DIMENSION_TYPE).getOrThrow(
                    key(Registries.DIMENSION_TYPE, "scientific_tall_overworld")).value();
            var noise = registries.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(
                    key(Registries.NOISE_SETTINGS, "scientific_tall_bare_rock")).value();
            registries.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(
                    key(Registries.WORLD_PRESET, "scientific_region_terrain"));
            require(dimension.minY() == TallWorldSpec.MIN_Y
                    && dimension.height() == TallWorldSpec.HEIGHT
                    && dimension.logicalHeight() == TallWorldSpec.HEIGHT,
                    "Decoded dimension bounds do not match the scientific recipe");
            require(noise.noiseSettings().minY() == TallWorldSpec.MIN_Y
                    && noise.noiseSettings().height() == TallWorldSpec.HEIGHT,
                    "Decoded noise bounds do not match the scientific recipe");
            for (var level : server.getAllLevels()) {
                require(level.dimensionType().height() != TallWorldSpec.HEIGHT,
                        "Probe must not open a tall world");
            }
            require(!TallWorldAdmission.canCommit(TallWorldSpec.SCIENTIFIC_REGION_PRESET,
                    TallWorldSpec.scientificBareRock(), TallWorldCapabilities.contractOnly(), false),
                    "H1b admission unexpectedly opened");
            Class.forName("net.minecraft.world.level.chunk.storage.SerializableChunkData", true,
                    server.getClass().getClassLoader());
            require(!TallWorldTransportScope.scientific(), "Scientific transport scope leaked into server startup");
            verifyDedicatedAdmission(registries);
            int rejectedStems = TallRuntimeAdmissionProbe.run(registries);
            var identity = TallWorldIdentityRuntimeProbe.run(server);
            var temperature = TallBiomeTemperatureRuntimeProbe.run(registries.lookupOrThrow(Registries.BIOME)
                    .getOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS).value());
            GeoLab.LOGGER.info("GEOLAB_TALL_BIOME_TEMPERATURE_PROBE_OK assertions={} sea_levels={} high_coordinates={} scope=transformed_real_biome_shared_cache",
                    temperature.assertions(), temperature.seaLevels(), temperature.highCoordinates());
            int pathAssertions = com.geolab.worldgen.height.pathfinding.ScientificPathfindingRuntimeProbe.run(server.overworld());
            int collisionAssertions = com.geolab.worldgen.height.collision.TallCollisionRuntimeProbe.run();
            var sections = TallSectionRuntimeProbe.run(registries);
            int heightmapAssertions = TallHeightmapRuntimeProbe.run(registries);
            com.geolab.worldgen.metre.ApprovedMetreChunkRuntimeProbe.run(registries);
            int entitySectionAssertions = TallEntitySectionRuntimeProbe.run(server.overworld());
            var blockEntityTicks = TallBlockEntityTickRuntimeProbe.run(registries);
            var poi = TallPoiRuntimeProbe.run(registries);
            var transport = TallTransportRuntimeProbe.run();
            var pipeline = TallTransportPipelineProbe.run();
            int configurationAssertions = TallTransportConfigurationProbe.run(server);
            int blockLightAssertions = com.geolab.worldgen.height.lighting.TallBlockLightRuntimeProbe.run();
            GeoLab.LOGGER.info("GEOLAB_TALL_MIXIN_PROBE_OK section_data_class_loaded=true transformed_startup_reached=true transport_scope=closed");
            GeoLab.LOGGER.info("GEOLAB_TALL_SECTION_PROBE_OK tall_sections={} ordinary_sections={} assertions={} evidence={} scope=serializer_anvil_close_reopen live_world_reload=unverified",
                    sections.tallSections(), sections.ordinarySections(), sections.assertions(), sections.evidenceDirectory());
            GeoLab.LOGGER.info("GEOLAB_TALL_ARTIFACT_PROBE_OK sha256={}", artifactHash);
            GeoLab.LOGGER.info("GEOLAB_TALL_HEIGHTMAP_PROBE_OK assertions={} scope=real_protochunk_incremental_prime_raw_codec live_world_reload=unverified", heightmapAssertions);
            GeoLab.LOGGER.info("GEOLAB_TALL_ENTITY_SECTIONS_PROBE_OK assertions={} scope=native_section_index_real_unspawned_entities live_entity_manager=unverified", entitySectionAssertions);
            GeoLab.LOGGER.info("GEOLAB_TALL_BLOCK_ENTITY_TICKS_PROBE_OK assertions={} evidence={} scope=real_chest_inventory_tick_codec_disk_roundtrip live_world_reload=unverified", blockEntityTicks.assertions(), blockEntityTicks.evidence());
            GeoLab.LOGGER.info("GEOLAB_TALL_POI_PROBE_OK assertions={} tall_points={} ordinary_points={} evidence={} scope=native_poi_manager_section_storage_close_reopen live_world_reload=unverified", poi.assertions(), poi.tallPoints(), poi.ordinaryPoints(), poi.evidenceDirectory());
            GeoLab.LOGGER.info("GEOLAB_TALL_ADMISSION_PROBE_OK dedicated_scientific=denied ordinary_presets=3 unchanged=true scope=dimension_selection_only");
            GeoLab.LOGGER.info("GEOLAB_TALL_RUNTIME_GATE_PROBE_OK rejected_effective_stems={} scope=decoded_registry_no_level_instantiation", rejectedStems);
            GeoLab.LOGGER.info("GEOLAB_TALL_IDENTITY_PROBE_OK assertions={} evidence={} scope=primary_leveldata_nbt_close_reopen live_world_reload=unverified new_world_creation=closed",
                    identity.assertions(), identity.evidenceDirectory());
            GeoLab.LOGGER.info("GEOLAB_TALL_COLLISION_PROBE_OK assertions={} scope=transformed_traversal_artificial_source live_entity_callbacks=unverified", collisionAssertions);
            GeoLab.LOGGER.info("GEOLAB_TALL_PATH_CACHE_PROBE_OK assertions={} scope=transformed_path_cache_and_node_evaluator artificial_source=true full_path_traversal=unverified", pathAssertions);
            GeoLab.LOGGER.info("GEOLAB_TALL_TRANSPORT_PROBE_OK assertions={} scientific_bytes={} ordinary_bytes={} live_handshake=unverified",
                    transport.assertions(), transport.scientificPositionBytes(), transport.ordinaryPositionBytes());
            GeoLab.LOGGER.info("GEOLAB_TALL_PIPELINE_PROBE_OK assertions={} scientific_bytes={} ordinary_bytes={} scope=transformed_embedded_channel live_handshake=unverified",
                    pipeline.assertions(), pipeline.scientificBytes(), pipeline.ordinaryBytes());
            GeoLab.LOGGER.info("GEOLAB_TALL_CONFIGURATION_PROBE_OK assertions={} scope=real_handlers_proxy_context live_handshake=unverified", configurationAssertions);
            GeoLab.LOGGER.info("GEOLAB_TALL_BLOCK_LIGHT_PROBE_OK assertions={} scope=transformed_engine_artificial_chunks live_world=unverified",
                    blockLightAssertions);
            int skyLightAssertions = com.geolab.worldgen.height.lighting.TallSkyLightRuntimeProbe.run();
            GeoLab.LOGGER.info("GEOLAB_TALL_SKY_LIGHT_PROBE_OK assertions={} scope=ordinary_scientific_translation_differential_artificial_chunks live_world=unverified",
                    skyLightAssertions);
            GeoLab.LOGGER.info("GEOLAB_TALL_REGISTRY_PROBE_OK dimension_min={} dimension_height={} noise_min={} noise_height={} preset=geolab:scientific_region_terrain source={} admission=closed",
                    dimension.minY(), dimension.height(), noise.noiseSettings().minY(),
                    noise.noiseSettings().height(), source);
        } catch (Throwable failure) {
            GeoLab.LOGGER.error("GEOLAB_TALL_REGISTRY_PROBE_FAILED", failure);
        } finally {
            server.halt(false);
        }
    }

    private static <T> ResourceKey<T> key(ResourceKey<? extends net.minecraft.core.Registry<T>> registry, String path) {
        return ResourceKey.create(registry, Identifier.fromNamespaceAndPath(GeoLab.MODID, path));
    }

    private static void verifyDedicatedAdmission(RegistryAccess registries) {
        for (String preset : new String[] {"minecraft:normal", "minecraft:large_biomes", "minecraft:amplified"}) {
            Properties properties = new Properties();
            properties.setProperty("level-type", preset);
            properties.setProperty("level-seed", "17");
            var dimensions = new DedicatedServerProperties(properties).createDimensions(registries);
            var type = dimensions.get(LevelStem.OVERWORLD).orElseThrow().type().value();
            require(type.minY() == -64 && type.height() == 384,
                    "Ordinary preset changed at the real dedicated boundary: " + preset);
            var expected = registries.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(ResourceKey.create(
                    Registries.WORLD_PRESET, Identifier.parse(preset))).value().createWorldDimensions()
                    .get(LevelStem.OVERWORLD).orElseThrow().generator();
            var actual = dimensions.get(LevelStem.OVERWORLD).orElseThrow().generator();
            require(actual instanceof net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator actualNoise
                    && expected instanceof net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator expectedNoise
                    && actualNoise.generatorSettings().equals(expectedNoise.generatorSettings()),
                    "Ordinary preset was silently replaced by another generator: " + preset);
        }
        Properties scientific = new Properties();
        scientific.setProperty("level-type", TallWorldSpec.SCIENTIFIC_REGION_PRESET);
        scientific.setProperty("level-seed", "17");
        var dimensions = new DedicatedServerProperties(scientific).createDimensions(registries);
        var scientificType = dimensions.get(LevelStem.OVERWORLD).orElseThrow().type().value();
        require(scientificType.minY() == TallWorldSpec.MIN_Y && scientificType.height() == TallWorldSpec.HEIGHT,
                "Admitted dedicated scientific preset lost its canonical height");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
