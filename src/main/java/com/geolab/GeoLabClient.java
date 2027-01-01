package com.geolab;

import com.geolab.client.GeoLabClientEvents;
import com.geolab.client.S2PlanetaryClientHudSync;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;

/** Client-only entrypoint kept separate so dedicated servers never load GUI classes. */
@Mod(value = GeoLab.MODID, dist = Dist.CLIENT)
public final class GeoLabClient {
    public GeoLabClient(IEventBus modEventBus) {
        com.geolab.client.ScientificClientFrameTelemetry.install();
        com.geolab.client.V6DistantHorizonsCompatibility.install();
        GeoLabClientEvents.init();
        com.geolab.client.gui.FieldSurveyHud.init();
        modEventBus.addListener(com.geolab.client.gui.FieldSurveyHud::keys);
        modEventBus.addListener(com.geolab.client.gui.FieldSurveyHud::network);
        NeoForge.EVENT_BUS.addListener(GeoLabClientEvents::registerCommands);
        modEventBus.addListener(GeoLabClientEvents::registerPresetEditor);
        modEventBus.addListener(com.geolab.worldgen.height.TallTransportClientNetworkRegistration::registerPayloads);
        modEventBus.addListener(S2PlanetaryClientHudSync::registerPayloads);
        if (Boolean.getBoolean("geolab.tallClientClassProbe"))
            modEventBus.addListener(com.geolab.client.TallClientClassRuntimeProbe::onGather);
        if (Boolean.getBoolean("geolab.tallClientPlayProbe"))
            com.geolab.client.TallClientPlayRuntimeProbe.install();
        if (Boolean.getBoolean("geolab.tallClientRenderProbe")) {
            com.geolab.client.TallClientRenderRuntimeProbe.install();
            com.geolab.client.TallClientRenderController.install();
        }
    }
}
