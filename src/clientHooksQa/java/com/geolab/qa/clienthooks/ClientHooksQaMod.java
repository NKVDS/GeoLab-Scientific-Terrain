package com.geolab.qa.clienthooks;

import java.nio.file.Path;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod("geolab_client_hooks_qa")
public final class ClientHooksQaMod {
    public ClientHooksQaMod(IEventBus bus) {
        if (!Boolean.getBoolean("geolab.tallClientClassProbe") || !Path.of("").toAbsolutePath().normalize()
                .getFileName().toString().equals("run-tall-client-class-probe"))
            throw new IllegalStateException("Client hook QA must never run in a player instance");
        bus.addListener(NativeRenderAllocationProbe::onGather);
        bus.addListener(ClientHooksQaMod::verifyReceivedChunkTransform);
        bus.addListener(SodiumPackedStorageProbe::onGather);
    }

    private static void verifyReceivedChunkTransform(net.neoforged.neoforge.data.event.GatherDataEvent.Client event) {
        try {
            var chunk = Class.forName("net.minecraft.world.level.chunk.LevelChunk", false,
                    ClientHooksQaMod.class.getClassLoader());
            if (java.util.Arrays.stream(chunk.getDeclaredMethods())
                    .noneMatch(method -> method.getName().contains("geolab$compactReceivedChunk")))
                throw new AssertionError("Received chunk mixin missing in client distribution");
            com.geolab.GeoLab.LOGGER.info("V5_PACKED_CLIENT_TRANSFORM_OK game_window=false actual_client_world=false");
            var data = Class.forName("net.minecraft.world.level.chunk.PalettedContainer$Data", false,
                    ClientHooksQaMod.class.getClassLoader());
            for (String hook : new String[]{"geolab$sharedSize", "geolab$sharedWrite"})
                if (java.util.Arrays.stream(data.getDeclaredMethods())
                        .noneMatch(method -> method.getName().contains(hook)))
                    throw new AssertionError("Shared packet hook missing in client distribution: " + hook);
            com.geolab.GeoLab.LOGGER.info("V5_PACKED_WIRE_CLIENT_TRANSFORM_OK size_hook=true write_hook=true game_window=false actual_client_world=false");
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Received chunk client transform failed", failure);
        }
    }
}
