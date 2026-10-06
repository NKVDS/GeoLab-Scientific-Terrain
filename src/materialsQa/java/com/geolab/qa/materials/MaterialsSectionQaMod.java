package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.MinecraftSectionStorageProbe;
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
        if(!Boolean.getBoolean("geolab.materialsSectionVerification"))
            throw new IllegalStateException("Material QA harness requires its isolated launch");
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
                MinecraftSectionStorageProbe.main(new String[0]);
                GeoLab.LOGGER.info("GEOLAB_MATERIALS_SECTION_LAUNCH_OK sha256={} scope=bootstrap_real_section_codec_only world_started=false",actual);
                System.exit(0);
            } catch(Throwable failure) {
                GeoLab.LOGGER.error("GEOLAB_MATERIALS_SECTION_FAILED",failure);
                System.exit(1);
            }
        });
    }
}
