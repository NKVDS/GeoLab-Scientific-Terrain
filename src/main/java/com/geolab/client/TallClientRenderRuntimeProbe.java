package com.geolab.client;

import com.geolab.GeoLab;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.neoforged.neoforge.client.IRenderableSection;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Real graphical-client render witness for the isolated tall-world QA client.
 *
 * <p>The interaction/observer probe owns teleports and block placement. This
 * class only observes the native client render loop after that probe has put the
 * player at a station. It never constructs a level, section, framebuffer, or
 * render fixture. A passing marker proves that the real framebuffer was written
 * and that the real renderer exposed the expected non-empty section origin; it
 * is not a ray-tracing or performance certification.</p>
 */
public final class TallClientRenderRuntimeProbe {
    public static final int[] STATION_Y = {-2048, 0, 4096, 6143};
    private static final int REQUIRED_FRAMES = 10;
    private static final int REQUIRED_VISIBLE_FRAMES = 3;
    private static final int MAX_FRAMES = 240;
    private static final int MAX_STATION_TICKS = 600;
    private static final long MAX_STATION_NANOS = 60_000_000_000L;
    private static final double POSITION_EPSILON = 0.25;
    private static final float ROTATION_EPSILON = 0.75F;

    private static volatile boolean installed;
    private static volatile boolean failed;
    private static volatile Throwable failure;
    private static volatile int activeStation = -1;
    private static volatile int activeY;
    private static volatile int frames;
    private static volatile int visibleFrames;
    private static volatile boolean screenshotPending;
    private static volatile boolean screenshotComplete;
    private static volatile String screenshotHash;
    private static volatile String screenshotPath;
    private static volatile int observedSectionCount;
    private static volatile int distinctSectionOriginCount;
    private static volatile double lastCameraY;
    private static volatile int stationTicks;
    private static volatile long stationStartedNanos;

    private TallClientRenderRuntimeProbe() {}

    /** Installs the observer on the real client event bus for the isolated run only. */
    public static void install() {
        if (!Boolean.getBoolean("geolab.tallClientRenderProbe")) return;
        if (installed) throw new IllegalStateException("Tall client render probe installed twice");
        Path work = Path.of(System.getProperty("user.dir", "")).toAbsolutePath().normalize();
        if (!Objects.equals(work.getFileName().toString(), "run-tall-client-render-probe")) {
            throw new IllegalStateException("Tall client render probe requires its isolated run directory");
        }
        installed = true;
        NeoForge.EVENT_BUS.addListener(TallClientRenderRuntimeProbe::onAfterLevel);
        GeoLab.LOGGER.info("GEOLAB_TALL_CLIENT_RENDER_PROBE_ARMED scope=real_after_level_framebuffer");
    }

    /**
     * Starts observation for one server-controlled station. The caller must
     * leave the player/camera at the station; this method does not teleport.
     */
    public static void beginStation(int stationIndex, int y) {
        requireInstalled();
        if (stationIndex < 0 || stationIndex >= STATION_Y.length) {
            throw new IllegalArgumentException("unknown tall render station index: " + stationIndex);
        }
        if (STATION_Y[stationIndex] != y) {
            throw new IllegalArgumentException("station Y does not match the versioned render contract: index="
                    + stationIndex + " y=" + y);
        }
        throwIfFailed();
        if (activeStation >= 0 && !stationComplete(activeStation)) {
            throw new IllegalStateException("previous tall render station is still active");
        }
        activeStation = stationIndex;
        activeY = y;
        frames = 0;
        visibleFrames = 0;
        screenshotPending = false;
        screenshotComplete = false;
        screenshotHash = null;
        screenshotPath = null;
        observedSectionCount = 0;
        distinctSectionOriginCount = 0;
        lastCameraY = Double.NaN;
        stationTicks = 0;
        stationStartedNanos = System.nanoTime();
        GeoLab.LOGGER.info("GEOLAB_TALL_CLIENT_RENDER_STATION_BEGIN station={} y={} target=8,{},12 camera=10.5,{},12.5 yaw=90 pitch=30",
                stationIndex, y, y, y + 1.0);
    }

    /** Returns true only after the asynchronous framebuffer PNG write and hash complete. */
    public static boolean stationComplete(int stationIndex) {
        return activeStation == stationIndex && screenshotComplete && !failed;
    }

    public static String stationScreenshotHash(int stationIndex) {
        if (!stationComplete(stationIndex)) throw new IllegalStateException("station screenshot is not complete");
        return screenshotHash;
    }

    public static boolean failed() {
        return failed;
    }

    public static void throwIfFailed() {
        if (!failed) return;
        throw new IllegalStateException("GEOLAB_TALL_CLIENT_RENDER_PROBE_FAILED", failure);
    }

    /** Poll hook for the interaction probe's client tick; failure is fail-closed. */
    public static void poll() {
        if (!installed || activeStation < 0 || screenshotComplete || failed) return;
        if (++stationTicks >= MAX_STATION_TICKS || System.nanoTime() - stationStartedNanos >= MAX_STATION_NANOS) {
            fail(new IllegalStateException("station did not complete the real render and screenshot before timeout"
                    + "; frames=" + frames + "; visible_frames=" + visibleFrames
                    + "; screenshot_pending=" + screenshotPending));
        }
    }

    private static void onAfterLevel(RenderLevelStageEvent.AfterLevel event) {
        if (!installed || activeStation < 0 || screenshotComplete || failed) return;
        try {
            Minecraft minecraft = Minecraft.getInstance();
            ClientPacketListener listener = require(minecraft.getConnection(), "real client packet listener");
            Connection connection = listener.getConnection();
            check(!connection.isMemoryConnection(), "render witness must use a real TCP client connection");
            check(connection.getInboundProtocol().id() == ConnectionProtocol.PLAY,
                    "render witness must observe a PLAY connection");
            ClientLevel level = require(minecraft.level, "real ClientLevel");
            check(level.getMinY() == -2048 && level.getHeight() == 8192 && level.getMaxY() == 6143,
                    "render witness received unexpected tall-world bounds");
            LocalPlayer player = require(minecraft.player, "real LocalPlayer");
            check(player.level() == level, "Minecraft player belongs to the rendered ClientLevel");
            check(minecraft.options.getCameraType().isFirstPerson() && player.isSpectator(),
                    "render witness requires server-controlled spectator first-person camera");
            check(close(player.getX(), 10.5) && close(player.getY(), activeY + 1.0)
                            && close(player.getZ(), 12.5),
                    "client player is not at the server-controlled render station");
            check(closeRotation(player.getYRot(), 90.0F) && closeRotation(player.getXRot(), 30.0F),
                    "client player camera rotation is not at the render station contract");

            LevelRenderState renderState = event.getLevelRenderState();
            check(renderState.cameraRenderState.initialized, "native camera was not initialized");
            lastCameraY = renderState.cameraRenderState.pos.y;
            check(Double.isFinite(lastCameraY), "native camera Y is not finite");
            check(close(renderState.cameraRenderState.pos.x, player.getX())
                            && close(lastCameraY, player.getEyeY())
                            && close(renderState.cameraRenderState.pos.z, player.getZ())
                            && closeRotation(renderState.cameraRenderState.yRot, 90.0F)
                            && closeRotation(renderState.cameraRenderState.xRot, 30.0F),
                    "native render camera does not match server-controlled first-person station");

            int expectedSectionY = Math.floorDiv(activeY, 16) * 16;
            boolean targetVisible = false;
            int sections = 0;
            java.util.HashSet<String> origins = new java.util.HashSet<>();
            for (IRenderableSection section : event.getRenderableSections()) {
                BlockPos origin = section.getRenderOrigin();
                String key = origin.getX() + "," + origin.getY() + "," + origin.getZ();
                origins.add(key);
                sections++;
                if (origin.getX() == 0 && origin.getY() == expectedSectionY && origin.getZ() == 0
                        && !section.isEmpty()) {
                    targetVisible = true;
                }
            }
            observedSectionCount = Math.max(observedSectionCount, sections);
            distinctSectionOriginCount = Math.max(distinctSectionOriginCount, origins.size());
            frames++;
            if (targetVisible) visibleFrames++;

            if (!screenshotPending && frames >= REQUIRED_FRAMES
                    && visibleFrames >= REQUIRED_VISIBLE_FRAMES) {
                captureScreenshot(minecraft, activeStation, activeY);
            } else if (!screenshotPending && frames >= MAX_FRAMES) {
                fail(new IllegalStateException("expected non-empty render section origin was never visible: 0,"
                        + expectedSectionY + ",0"));
            }
        } catch (Throwable throwable) {
            fail(throwable);
        }
    }

    private static void captureScreenshot(Minecraft minecraft, int station, int y) {
        screenshotPending = true;
        String runId = System.getProperty("geolab.tallClientPlayRunId", "");
        check(runId.matches("[A-Za-z0-9_-]{8,64}"), "missing fresh render run id");
        String name = String.format(Locale.ROOT, "tall-render-%s-station-%d-y%d.png", runId, station, y);
        Path expected = minecraft.gameDirectory.toPath().toAbsolutePath().normalize()
                .resolve("screenshots").resolve(name);
        if (Files.exists(expected)) {
            fail(new IllegalStateException("render screenshot path already exists; fresh evidence required: " + expected));
            return;
        }
        screenshotPath = expected.toString();
        Screenshot.grab(minecraft.gameDirectory, name, minecraft.gameRenderer.mainRenderTarget(), 1, ignored -> {
            try {
                if (!Files.isRegularFile(expected)) throw new IOException("screenshot file was not written");
                byte[] bytes = Files.readAllBytes(expected);
                if (bytes.length == 0) throw new IOException("screenshot file is empty");
                screenshotHash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
                if (failed) return;
                GeoLab.LOGGER.info("GEOLAB_TALL_CLIENT_RENDER_STATION_OK run_id={} station={} y={} frames={} visible_frames={} section_origins={} max_visible_sections={} camera_y={} screenshot={} screenshot_sha256={} scope=real_after_level_framebuffer gpu=unverified ray_tracing=unverified frame_time=unverified",
                        runId, station, y, frames, visibleFrames, distinctSectionOriginCount, observedSectionCount,
                        lastCameraY, expected, screenshotHash);
                screenshotComplete = true;
            } catch (Throwable throwable) {
                fail(throwable);
            }
        });
    }

    private static boolean close(double actual, double expected) {
        return Math.abs(actual - expected) <= POSITION_EPSILON;
    }

    private static boolean closeRotation(float actual, float expected) {
        float delta = Math.abs(actual - expected) % 360.0F;
        return Math.min(delta, 360.0F - delta) <= ROTATION_EPSILON;
    }

    private static void requireInstalled() {
        if (!installed) throw new IllegalStateException("tall client render probe is not installed");
    }

    private static <T> T require(T value, String message) {
        if (value == null) throw new IllegalStateException(message);
        return value;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }

    private static void fail(Throwable throwable) {
        if (failed || screenshotComplete) return;
        failed = true;
        failure = throwable;
        GeoLab.LOGGER.error("GEOLAB_TALL_CLIENT_RENDER_STATION_FAILED station={} y={} frames={} visible_frames={}",
                activeStation, activeY, frames, visibleFrames, throwable);
    }
}
