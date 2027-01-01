package com.geolab;

import com.geolab.worldgen.HornPeakDensityFunction;
import com.geolab.worldgen.AlpineSurfaceFeature;
import com.geolab.worldgen.AlpineRuntimeAudit;
import com.geolab.worldgen.StaticClimateRuntimeAudit;
import com.geolab.worldgen.ScientificRuntimeAudit;
import com.geolab.worldgen.ShortOutletRuntimeAudit;
import com.geolab.worldgen.height.TallRegistryRuntimeProbe;
import com.geolab.worldgen.height.TallProductionRuntimeProbe;
import com.geolab.worldgen.v6.carrier.V6ScenicSpawn;
import net.neoforged.neoforge.common.NeoForge;
import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.slf4j.Logger;

@Mod(GeoLab.MODID)
public class GeoLab {
    public static final String MODID = "geolab";
    public static final Logger LOGGER = LogUtils.getLogger();

    public GeoLab(IEventBus modEventBus, ModContainer modContainer) {
        com.geolab.worldgen.ScientificChunkMapRuntimeBinder.install(
                new com.geolab.worldgen.ScientificSpatialPublicationFactory(
                        new com.geolab.worldgen.SeededV4PlanSource()));
        LOGGER.info("GeoLab seeded V4 generation enabled; all declared V4 modules are active by default");
        modEventBus.addListener(GeoLab::registerDensityFunctions);
        modEventBus.addListener(GeoLabRockBlocks::register);
        modEventBus.addListener(com.geolab.worldgen.causal.CausalDryIdentityAttachment::register);
        modEventBus.addListener(com.geolab.worldgen.height.TallTransportNetworkRegistration::registerPayloads);
        modEventBus.addListener(com.geolab.worldgen.height.TallTransportNetworkRegistration::registerConfigurationTask);
        modEventBus.addListener(com.geolab.worldgen.v5.S2PlanetaryHudSync::registerPayloads);
        modEventBus.addListener(com.geolab.worldgen.v6.carrier.V6FieldSurvey::register);
        NeoForge.EVENT_BUS.addListener(com.geolab.worldgen.v5.S2PlanetaryHudSync::onPlayerLoggedIn);
        if (Boolean.getBoolean("geolab.runtimeAudit")) {
            NeoForge.EVENT_BUS.addListener(AlpineRuntimeAudit::onStarted);
            NeoForge.EVENT_BUS.addListener(AlpineRuntimeAudit::onTick);
        }
        if (Boolean.getBoolean("geolab.staticClimateAudit")) {
            NeoForge.EVENT_BUS.addListener(StaticClimateRuntimeAudit::onStarted);
            NeoForge.EVENT_BUS.addListener(StaticClimateRuntimeAudit::onTick);
        }
        NeoForge.EVENT_BUS.addListener(GeoLabCommands::register);
        NeoForge.EVENT_BUS.addListener(GeoLabCommands::onStopping);
        NeoForge.EVENT_BUS.addListener(V6ScenicSpawn::onCreateSpawn);
        NeoForge.EVENT_BUS.addListener(com.geolab.worldgen.ScientificRegionalPrefetch::onTick);
        NeoForge.EVENT_BUS.addListener(com.geolab.worldgen.ScientificRegionalPrefetch::onStopped);
        NeoForge.EVENT_BUS.addListener(com.geolab.worldgen.ScientificGenerationTelemetry::onTick);
        NeoForge.EVENT_BUS.addListener(com.geolab.worldgen.ScientificGenerationTelemetry::onStopped);
        if(Boolean.getBoolean("geolab.shortOutletAudit")){
            NeoForge.EVENT_BUS.addListener(ShortOutletRuntimeAudit::onStarted);
            NeoForge.EVENT_BUS.addListener(ShortOutletRuntimeAudit::onTick);
        }
        if(Boolean.getBoolean("geolab.scientificAudit")){
            NeoForge.EVENT_BUS.addListener(ScientificRuntimeAudit::onStarted);
            NeoForge.EVENT_BUS.addListener(ScientificRuntimeAudit::onTick);
        }
        if (Boolean.getBoolean("geolab.tallRegistryProbe")) {
            NeoForge.EVENT_BUS.addListener(TallRegistryRuntimeProbe::onStarted);
        }
        if (Boolean.getBoolean("geolab.seededV4Probe")) {
            NeoForge.EVENT_BUS.addListener(com.geolab.worldgen.SeededV4RuntimeProbe::onStarted);
            NeoForge.EVENT_BUS.addListener(com.geolab.worldgen.SeededV4RuntimeProbe::onTick);
        }
        if (Boolean.getBoolean("geolab.tallProductionProbe")) {
            TallProductionRuntimeProbe.initialize();
            NeoForge.EVENT_BUS.addListener(TallProductionRuntimeProbe::onStarted);
            NeoForge.EVENT_BUS.addListener(TallProductionRuntimeProbe::onTick);
            NeoForge.EVENT_BUS.addListener(TallProductionRuntimeProbe::onStopped);
        }
        LOGGER.info("GeoLab loading: scientific region terrain enabled");
    }

    private static void registerDensityFunctions(RegisterEvent event) {
        if (event.getRegistryKey().equals(Registries.CHUNK_GENERATOR)) {
            event.register(Registries.CHUNK_GENERATOR, helper -> helper.register(
                    Identifier.fromNamespaceAndPath(MODID, "v5_s1_finite"),
                    com.geolab.worldgen.v5.V5S1ChunkGenerator.CODEC));
            event.register(Registries.CHUNK_GENERATOR, helper -> helper.register(
                    Identifier.fromNamespaceAndPath(MODID, "v5_s1_playable"),
                    com.geolab.worldgen.v5.V5S1PlayableChunkGenerator.CODEC));
            event.register(Registries.CHUNK_GENERATOR, helper -> helper.register(
                    Identifier.fromNamespaceAndPath(MODID, "s2_seeded_alpine"),
                    com.geolab.worldgen.v5.S2SeededAlpineChunkGenerator.CODEC));
            event.register(Registries.CHUNK_GENERATOR, helper -> helper.register(
                    Identifier.fromNamespaceAndPath(MODID, "v6_scientific_terrain"),
                    com.geolab.worldgen.v6.carrier.V6ChunkGenerator.CODEC));
        }
        if (event.getRegistryKey().equals(Registries.FEATURE)) {
            event.register(Registries.FEATURE, helper -> {
                helper.register(Identifier.fromNamespaceAndPath(MODID, "alpine_surface"), new AlpineSurfaceFeature());
                helper.register(Identifier.fromNamespaceAndPath(MODID, "s2_planned_microform"),
                        new com.geolab.worldgen.v5.dag.S2PlannedMicroformFeature());
            });
        }
        if (event.getRegistryKey().equals(Registries.DENSITY_FUNCTION_TYPE)) {
            event.register(Registries.DENSITY_FUNCTION_TYPE, helper ->
                helper.register(Identifier.fromNamespaceAndPath(MODID, "horn_peak_height"), HornPeakDensityFunction.CODEC.codec()));
        }
    }
}
