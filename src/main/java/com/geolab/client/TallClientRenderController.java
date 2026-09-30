package com.geolab.client;

import com.geolab.GeoLab;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.common.NeoForge;

/** QA-only command/response controller; every teleport is performed by the live server. */
public final class TallClientRenderController {
    private static final String PREFIX = "GEOLAB_TALL_RENDER_CONTROL ";
    private static final int MAX_WAIT_TICKS = 1200;
    private static final long MAX_WAIT_NANOS = 90_000_000_000L;
    private static boolean installed;
    private static boolean started;
    private static boolean completed;
    private static boolean stationStarted;
    private static boolean acknowledgementSent;
    private static int station = -1;
    private static int nextStation;
    private static int stableTicks;
    private static int waitTicks;
    private static long waitStarted;
    private static Throwable failure;
    private static final String[] HASHES = new String[4];

    private TallClientRenderController() {}

    public static void install() {
        if (!Boolean.getBoolean("geolab.tallClientRenderProbe")) return;
        if (installed || !Boolean.getBoolean("geolab.tallClientPlayProbe"))
            throw new IllegalStateException("render controller requires one isolated PLAY probe");
        installed = true;
        NeoForge.EVENT_BUS.addListener(TallClientRenderController::onSystemMessage);
    }

    /** Called only after the real PLAY probe has received and checked all four marker heights. */
    public static void begin() {
        if (!installed || started) throw new IllegalStateException("invalid render controller start");
        started = true;
        resetDeadline();
        sendCommand("start " + runId());
        GeoLab.LOGGER.info("GEOLAB_TALL_CLIENT_RENDER_CONTROL_BEGIN run_id={} scope=real_server_command_teleports", runId());
    }

    /** Returns true only after all four captures have been acknowledged by the live server. */
    public static boolean tick() {
        if (!started) throw new IllegalStateException("render controller was not started");
        if (failure != null) throw new IllegalStateException("render control failed", failure);
        TallClientRenderRuntimeProbe.throwIfFailed();
        if (completed) return true;
        if (++waitTicks >= MAX_WAIT_TICKS || System.nanoTime() - waitStarted >= MAX_WAIT_NANOS)
            throw new IllegalStateException("render station/control reply timed out; station=" + station);
        if (station < 0 || acknowledgementSent) return false;
        Minecraft minecraft = Minecraft.getInstance();
        if (!stationStarted) {
            var player = minecraft.player;
            int y = TallClientRenderRuntimeProbe.STATION_Y[station];
            if (player == null || minecraft.level == null || minecraft.gui.screen() != null
                    || !player.isSpectator() || !minecraft.options.getCameraType().isFirstPerson()
                    || !close(player.getX(), 10.5) || !close(player.getY(), y + 1.0)
                    || !close(player.getZ(), 12.5) || !close(player.getYRot(), 90.0)
                    || !close(player.getXRot(), 30.0)
                    || !minecraft.level.getBlockState(new BlockPos(8, y, 12)).is(Blocks.GLOWSTONE)) {
                stableTicks = 0;
                return false;
            }
            if (++stableTicks < 5) return false;
            TallClientRenderRuntimeProbe.beginStation(station, y);
            stationStarted = true;
        }
        TallClientRenderRuntimeProbe.poll();
        TallClientRenderRuntimeProbe.throwIfFailed();
        if (TallClientRenderRuntimeProbe.stationComplete(station)) {
            String hash = TallClientRenderRuntimeProbe.stationScreenshotHash(station);
            HASHES[station] = hash;
            acknowledgementSent = true;
            nextStation = station + 1;
            resetDeadline();
            sendCommand("ack " + runId() + " " + station + " " + hash);
        }
        return false;
    }

    // Pinned NeoForge 26.2.0.76 ClientChatReceivedEvent.System is raised by
    // native ClientPacketListener system-chat processing, not a fabricated callback.
    private static void onSystemMessage(ClientChatReceivedEvent.System event) {
        String text = event.getMessage().getString();
        if (!installed || !text.startsWith(PREFIX)) return;
        try {
            if (!started) throw new IllegalStateException("server control arrived before client request");
            String[] parts = text.substring(PREFIX.length()).split(" ");
            if (parts.length < 2 || !parts[1].equals(runId()))
                throw new IllegalStateException("render control run id mismatch");
            if (parts[0].equals("station") && parts.length == 4) {
                int received = Integer.parseInt(parts[2]);
                int y = Integer.parseInt(parts[3]);
                if (received != nextStation || received >= HASHES.length
                        || y != TallClientRenderRuntimeProbe.STATION_Y[received]
                        || (station >= 0 && !acknowledgementSent))
                    throw new IllegalStateException("render station reply is duplicated or out of order");
                station = received;
                stationStarted = acknowledgementSent = false;
                stableTicks = 0;
                resetDeadline();
            } else if (parts[0].equals("complete") && parts.length == 2
                    && nextStation == HASHES.length && acknowledgementSent
                    && Arrays.stream(HASHES).allMatch(value -> value != null && value.matches("[0-9a-f]{64}"))) {
                completed = true;
                GeoLab.LOGGER.info("GEOLAB_TALL_CLIENT_RENDER_OK run_id={} stations=4 station_y=-2048,0,4096,6143 screenshot_sha256={} scope=real_server_teleports_and_native_after_level_framebuffer gpu=unverified ray_tracing=unverified frame_time=unverified",
                        runId(), String.join(",", HASHES));
            } else {
                throw new IllegalStateException("unexpected render control reply: " + text);
            }
        } catch (Throwable invalid) {
            failure = invalid;
        }
    }

    private static void sendCommand(String arguments) {
        var listener = Minecraft.getInstance().getConnection();
        if (listener == null) throw new IllegalStateException("missing real PLAY packet listener");
        // Native sendCommand sends ServerboundChatCommandPacket. No local position or rotation writes.
        listener.sendCommand("geolab_tall_render " + arguments);
    }

    private static void resetDeadline() { waitTicks = 0; waitStarted = System.nanoTime(); }
    private static boolean close(double actual, double expected) { return Math.abs(actual - expected) <= 0.1; }
    private static String runId() {
        String value = System.getProperty("geolab.tallClientPlayRunId", "");
        if (!value.matches("[A-Za-z0-9_-]{8,64}")) throw new IllegalStateException("missing render run id");
        return value;
    }
}
