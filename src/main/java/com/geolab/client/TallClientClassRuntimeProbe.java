package com.geolab.client;

import com.geolab.GeoLab;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.data.event.GatherDataEvent;

/** Client-distribution class/mixin validation in datagen, without a game window or world. */
public final class TallClientClassRuntimeProbe {
    private TallClientClassRuntimeProbe() {}

    public static void onGather(GatherDataEvent.Client event) {
        try {
            Path work = Path.of("").toAbsolutePath().normalize();
            if (!Boolean.getBoolean("geolab.tallClientClassProbe")
                    || !work.getFileName().toString().equals("run-tall-client-class-probe"))
                throw new IllegalStateException("Client class probe requires its isolated datagen directory");
            String source = GeoLab.class.getProtectionDomain().getCodeSource().getLocation().toString();
            if (!source.contains(".jar")) throw new IllegalStateException("Client probe must load a packaged JAR");
            Path artifact = Path.of(GeoLab.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            String sha256 = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(artifact)));
            String[] classes = {
                "net.minecraft.client.gui.screens.worldselection.CreateWorldScreen",
                "com.geolab.client.ScientificTerrainPresetScreen",
                "com.geolab.client.ScientificTerrainSettingsScreen",
                "com.geolab.client.ScientificWorldPreparationScreen",
                "com.geolab.client.ScientificClientFrameTelemetry",
                "com.geolab.client.model.ClientFrameWindow",
                "net.minecraft.client.multiplayer.ClientLevel",
                "net.minecraft.client.multiplayer.ClientPacketListener",
                "net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler",
                "net.minecraft.client.renderer.extract.LevelExtractor",
                "net.minecraft.client.renderer.ViewArea",
                "net.minecraft.client.RotatingSectionStorage"
            };
            for (String name : classes) Class.forName(name, false, GeoLab.class.getClassLoader()).getDeclaredMethods();
            boolean v5CreationHook = java.util.Arrays.stream(
                    net.minecraft.client.gui.screens.worldselection.CreateWorldScreen.class.getDeclaredFields())
                    .anyMatch(field -> field.getName().contains("geolab$v5Prepared")
                            && field.getType() == com.geolab.worldgen.v5.V5S1WorldLifecycle.Prepared.class);
            if (!v5CreationHook) throw new IllegalStateException("V5 client creation mixin not applied");
            GeoLab.LOGGER.info("V5_S1_CLIENT_CLASS_OK creation_hook=true game_window=false actual_world=false rendering=false");
            boolean lightDataHook = java.util.Arrays.stream(net.minecraft.client.multiplayer.ClientPacketListener.class.getDeclaredMethods())
                    .anyMatch(method -> method.getName().contains("geolab$compactDecodedFullLight")
                            && method.getReturnType() == net.minecraft.world.level.chunk.DataLayer.class);
            if (!lightDataHook) throw new IllegalStateException("Client light decode mixin not applied");
            GeoLab.LOGGER.info("GEOLAB_CLIENT_LIGHT_DATA_TRANSFORM_OK scope=packaged_client_distribution listener_interception=true actual_world=false live_flight=false");
            Class.forName("com.geolab.client.ScientificClientStallWatchdog", false,
                    GeoLab.class.getClassLoader()).getDeclaredMethods();
            GeoLab.LOGGER.info("GEOLAB_CLIENT_STALL_WATCHDOG_CLASS_OK background_started=false live_stall=unverified");
            if (!com.geolab.mixin.ScientificClientLightQueueAccessor.class.isAssignableFrom(
                    net.minecraft.client.multiplayer.ClientLevel.class))
                throw new IllegalStateException("Client light queue accessor mixin not applied");
            BlockStatePredictionHandler prediction = new BlockStatePredictionHandler();
            if (!(prediction instanceof ScientificPredictionAccess)) throw new IllegalStateException("Prediction mixin not applied");
            if (prediction.updateKnownServerState(new BlockPos(17, 4096, -31), Blocks.STONE.defaultBlockState()))
                throw new IllegalStateException("An empty ordinary prediction handler accepted a phantom position");
            int before = prediction.currentSequence();
            prediction.startPredicting();
            if (!prediction.isPredicting() || prediction.currentSequence() != before + 1)
                throw new IllegalStateException("Ordinary prediction sequence changed");
            prediction.close();
            if (prediction.isPredicting()) throw new IllegalStateException("Ordinary prediction close failed");
            var positionState = TallClientPositionStateRuntimeProbe.run();
            var sections = TallClientSectionStorageRuntimeProbe.run();
            var renderWindow = ScientificRenderSectionWindowRuntimeProbe.run();
            var lightDrain = ScientificClientLightDrainRuntimeProbe.run();
            ScientificClientLightPayloadRuntimeProbe.run();
            GeoLab.LOGGER.info("GEOLAB_CLIENT_LIGHT_ENQUEUE_PROBE_OK native_action_identity=true scientific_input_depth_peak=true ordinary_gate=true failed_enqueue_unchanged=true scope=transformed_native_queue_fixture live_world=false");
            GeoLab.LOGGER.info("GEOLAB_CLIENT_LIGHT_DRAIN_PROBE_OK assertions={} fifo_tail_actions={} native_large_drain={} budget_ms=2 safety_actions=128 scope=transformed_native_poll_queue_fixture live_world=false frame_recovery=unverified",
                    lightDrain.assertions(), lightDrain.fifoActions(), lightDrain.nativeLargeDrain());
            GeoLab.LOGGER.info("GEOLAB_TALL_CLIENT_POSITION_STATE_PROBE_OK assertions={} prediction_entries={} destruction_entries={} scope=real_native_classes_high_y_fixture allocated_fields_not_live_client_world=unconstructed gpu=unverified frame_time=unverified",
                    positionState.assertions(), positionState.predictionEntries(), positionState.destructionEntries());
            GeoLab.LOGGER.info("GEOLAB_TALL_CLIENT_SECTIONS_PROBE_OK assertions={} tall_entries={} ordinary_entries={} scope=native_storage_inert_render_values gpu=unverified frame_time=unverified",
                    sections.assertions(), sections.tallEntries(), sections.ordinaryEntries());
            GeoLab.LOGGER.info("GEOLAB_CLIENT_RENDER_WINDOW_PROBE_OK assertions={} radius32_entries={} native_radius32_entries={} tracker_constructor_hook=true view_area_transform=true scope=headless_native_tracker_and_inert_render_values game_window=false gpu=unverified frame_time=unverified",
                    renderWindow.assertions(), renderWindow.radius32Entries(), renderWindow.nativeRadius32Entries());
            GeoLab.LOGGER.info("GEOLAB_TALL_CLIENT_CLASS_PROBE_OK classes={} ordinary_prediction_checks=4 sha256={} scope=client_distribution_class_transform game_window=false high_client_world=unverified rendering=unverified", classes.length, sha256);
        } catch (Exception failure) {
            throw new IllegalStateException("GEOLAB_TALL_CLIENT_CLASS_PROBE_FAILED", failure);
        }
    }
}
