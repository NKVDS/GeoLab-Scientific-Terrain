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
                "com.geolab.client.ScientificTerrainOptionsScreen",
                "com.geolab.client.TerrainMenuButton",
                "com.geolab.client.TerrainCreationProgressScreen",
                "net.minecraft.client.multiplayer.ClientLevel",
                "net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler",
                "net.minecraft.client.renderer.extract.LevelExtractor",
                "net.minecraft.client.renderer.ViewArea",
                "net.minecraft.client.RotatingSectionStorage"
            };
            for (String name : classes) Class.forName(name, false, GeoLab.class.getClassLoader()).getDeclaredMethods();
            if (!com.geolab.mixin.CreateWorldScreenInvoker.class.isAssignableFrom(
                    net.minecraft.client.gui.screens.worldselection.CreateWorldScreen.class))
                throw new IllegalStateException("Regional creation invoker did not transform the actual CreateWorldScreen");
            GeoLab.LOGGER.info("REGIONAL_CLIENT_CREATION_CLASSES_OK invoker_applied=true visual_layout=unverified");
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
            GeoLab.LOGGER.info("GEOLAB_TALL_CLIENT_POSITION_STATE_PROBE_OK assertions={} prediction_entries={} destruction_entries={} scope=real_native_classes_high_y_fixture allocated_fields_not_live_client_world=unconstructed gpu=unverified frame_time=unverified",
                    positionState.assertions(), positionState.predictionEntries(), positionState.destructionEntries());
            GeoLab.LOGGER.info("GEOLAB_TALL_CLIENT_SECTIONS_PROBE_OK assertions={} tall_entries={} ordinary_entries={} scope=native_storage_inert_render_values gpu=unverified frame_time=unverified",
                    sections.assertions(), sections.tallEntries(), sections.ordinaryEntries());
            GeoLab.LOGGER.info("GEOLAB_TALL_CLIENT_CLASS_PROBE_OK classes={} ordinary_prediction_checks=4 sha256={} scope=client_distribution_class_transform game_window=false high_client_world=unverified rendering=unverified", classes.length, sha256);
        } catch (Exception failure) {
            throw new IllegalStateException("GEOLAB_TALL_CLIENT_CLASS_PROBE_FAILED", failure);
        }
    }
}
