package com.geolab.qa.materials;

import com.geolab.GeoLab;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.HexFormat;

/** Isolated bootstrap/section probe. Exits before world creation, never distributed. */
@Mod("geolab_materials_qa")
public final class MaterialsSectionQaMod {
    public MaterialsSectionQaMod(IEventBus bus) {
        if(!Boolean.getBoolean("geolab.materialsSectionVerification") && !Boolean.getBoolean("geolab.v5S1NativeVerification")
                && !Boolean.getBoolean("geolab.v5S1WorldVerification"))
            throw new IllegalStateException("Material QA harness requires its isolated launch");
        if (Boolean.getBoolean("geolab.v5S1WorldVerification")) {
            if (Boolean.getBoolean("geolab.v5S1ExpandedDrainingWorld")) {
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(V5S1ExpandedDrainingWorldProbe::onStarted);
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(V5S1ExpandedDrainingWorldProbe::onTick);
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(V5S1ExpandedDrainingWorldProbe::onStopped);
            } else {
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(V5S1WorldProbe::onStarted);
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(V5S1WorldProbe::onTick);
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(V5S1WorldProbe::onStopped);
            }
        }
        bus.addListener(MaterialsSectionQaMod::onComplete);
    }
    private static void onComplete(FMLLoadCompleteEvent event) {
        event.enqueueWork(()->{
            try {
                var location=GeoLab.class.getProtectionDomain().getCodeSource().getLocation();
                var product=Path.of(location.toURI());
                if(!Files.isRegularFile(product)||!product.toString().endsWith(".jar"))
                    throw new IllegalStateException("Section probe must load the packaged product");
                var actual=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(product)));
                if(!actual.equals(System.getProperty("geolab.materialsSectionProductSha256")))
                    throw new IllegalStateException("Section probe loaded a stale product JAR");
                if (Boolean.getBoolean("geolab.v5S1WorldVerification")) {
                    if (Boolean.getBoolean("geolab.v5S1ExpandedDrainingWorld"))
                        GeoLab.LOGGER.info("V5_S1_EXPANDED_DRAINING_WORLD_PACKAGE_OK sha256={}", actual);
                    else GeoLab.LOGGER.info("V5_S1_WORLD_PACKAGE_OK sha256={}", actual);
                    return;
                }
                if (Boolean.getBoolean("geolab.v5S1NativeVerification")) {
                    V5S1NativeProbe.run();
                    GeoLab.LOGGER.info("V5_S1_PACKAGED_OK sha256={}", actual);
                    System.exit(0);
                    return;
                }
                GenerationMechanismProbe.run();
                MinecraftSectionStorageProbe.main(new String[0]);
                StratifiedNativeSectionStatePlanProbe.run();
                ScientificClientLightDataProbe.run();
                VisibleSkyFastPathProbe.main(new String[0]);
                ScientificSkySourceEventsProbe.verifyTransformed();
                GeoLab.LOGGER.info("SCIENTIFIC_SKY_SOURCE_EVENTS_FML_OK scope=transformed_storage_engine exact_order_masks_nibbles=true actual_world=false");
                String registryProbe = System.getProperty("geolab.tallRegistryProbe");
                try {
                    System.setProperty("geolab.tallRegistryProbe", "true");
                    int checks = com.geolab.worldgen.height.lighting.TallSkyLightRuntimeProbe.run();
                    GeoLab.LOGGER.info("GEOLAB_INCIDENT_SKY_PIPELINE_OK assertions={} scope=real_engine_roof_water_gap_add_remove_high_y_fixture actual_world=false", checks);
                } finally {
                    if (registryProbe == null) System.clearProperty("geolab.tallRegistryProbe");
                    else System.setProperty("geolab.tallRegistryProbe", registryProbe);
                }
                GeoLab.LOGGER.info("GEOLAB_MATERIALS_SECTION_LAUNCH_OK sha256={} scope=bootstrap_real_section_codec_light_only world_started=false",actual);
                System.exit(0);
            } catch(Throwable failure) {
                GeoLab.LOGGER.error("GEOLAB_MATERIALS_SECTION_FAILED",failure);
                System.exit(1);
            }
        });
    }
}
