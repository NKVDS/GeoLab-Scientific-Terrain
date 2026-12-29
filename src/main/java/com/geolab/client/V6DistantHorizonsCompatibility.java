package com.geolab.client;

import com.geolab.GeoLab;
import com.geolab.worldgen.height.lighting.ScientificBlockLightPipeline;
import com.geolab.worldgen.v6.carrier.V6DistantHorizonsGuard;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** Client entrypoint isolates all Minecraft client references from dedicated servers. */
public final class V6DistantHorizonsCompatibility {
    private static volatile MinecraftServer scientificServer;
    private static V6DistantHorizonsGuard guard;
    private static boolean installed;

    private V6DistantHorizonsCompatibility() {}

    public static void install() {
        if (installed) return;
        installed = true;
        guard = new V6DistantHorizonsGuard(
                V6DistantHorizonsGuard.discover(V6DistantHorizonsCompatibility.class.getClassLoader(),
                        GeoLab.LOGGER::warn).orElse(null), GeoLab.LOGGER::info, GeoLab.LOGGER::warn);
        NeoForge.EVENT_BUS.addListener(V6DistantHorizonsCompatibility::onLevelLoad);
        NeoForge.EVENT_BUS.addListener(V6DistantHorizonsCompatibility::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(V6DistantHorizonsCompatibility::onClientTick);
        NeoForge.EVENT_BUS.addListener(V6DistantHorizonsCompatibility::onServerStopped);
    }

    private static void onLevelLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level
                && ScientificBlockLightPipeline.scientific(level)) {
            scientificServer = level.getServer();
            Minecraft.getInstance().execute(V6DistantHorizonsCompatibility::update);
        }
        if (event.getLevel().isClientSide()) {
            Minecraft.getInstance().execute(V6DistantHorizonsCompatibility::update);
        }
    }

    private static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            Minecraft.getInstance().execute(V6DistantHorizonsCompatibility::update);
        }
    }

    private static void onServerStopped(ServerStoppedEvent event) {
        if (scientificServer == event.getServer()) scientificServer = null;
    }

    private static void onClientTick(ClientTickEvent.Pre event) {
        update();
    }

    private static void update() {
        Minecraft client = Minecraft.getInstance();
        MinecraftServer server = client.getSingleplayerServer();
        boolean scientific = server != null && server == scientificServer;
        // The server identity survives client dimension changes but ends on disconnect.
        guard.update(server, scientific);
    }

    public static boolean active() {
        return guard != null && guard.active();
    }
}
