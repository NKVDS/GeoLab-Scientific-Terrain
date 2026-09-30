package com.geolab.client;

import com.geolab.GeoLab;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.TallWorldTransportConnectionState;
import java.nio.file.Path;
import java.nio.file.Files;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.security.MessageDigest;
import java.util.HexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Bounded graphical-client witness for the isolated tall-world QA server.
 *
 * <p>This probe never creates a client, connection, level, or packet fixture.
 * The caller must launch an ordinary NeoForge client with
 * {@code --quickPlayMultiplayer host:port};
 * the listeners only observe the real login and the real {@link ClientLevel}
 * created by {@link net.minecraft.client.multiplayer.ClientPacketListener}.
 * It is inert unless the dedicated QA system property is set and is not a
 * product feature.</p>
 */
public final class TallClientPlayRuntimeProbe {
    private static final int[] MARKER_Y = {-2048, 0, 4096, 6143};
    private static final int MAX_PRELOGIN_TICKS = 2400;
    private static final long MAX_PRELOGIN_NANOS = 180_000_000_000L;
    private static final int MAX_PLAY_TICKS = 600;
    private static boolean installed;
    private static boolean loggedIn;
    private static boolean completed;
    private static boolean failed;
    private static boolean markersVerified;
    private static int ticks;
    private static int playStartTick;
    private static int assertions;
    private static long firstTickNanos;
    private static String lastScreen;
    private static Connection connection;
    private static ClientLevel level;
    private static String runId() {
        String value = System.getProperty("geolab.tallClientPlayRunId", "");
        if (!value.matches("[A-Za-z0-9_-]{8,64}"))
            throw new IllegalStateException("missing isolated tall client PLAY run id");
        return value;
    }
    private static String expectedProductHash() {
        String value = System.getProperty("geolab.tallClientPlayProductSha256", "");
        if (!value.matches("[0-9a-fA-F]{64}"))
            throw new IllegalStateException("missing frozen client PLAY product SHA-256");
        return value.toLowerCase(java.util.Locale.ROOT);
    }

    private TallClientPlayRuntimeProbe() {}

    /** Register only from the client entrypoint of the isolated QA launch. */
    public static void install() {
        if (!Boolean.getBoolean("geolab.tallClientPlayProbe")) return;
        if (installed) throw new IllegalStateException("Tall client PLAY probe installed twice");
        Path work = Path.of(System.getProperty("user.dir", "")).toAbsolutePath().normalize();
        String requiredDirectory = Boolean.getBoolean("geolab.tallClientRenderProbe")
                ? "run-tall-client-render-probe" : "run-tall-client-play-probe";
        if (!work.getFileName().toString().equals(requiredDirectory))
            throw new IllegalStateException("Tall client PLAY probe requires its isolated run directory");
        try {
            Path jar = Path.of(GeoLab.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            if (!jar.getFileName().toString().endsWith(".jar"))
                throw new IllegalStateException("client PLAY witness requires packaged product JAR: " + jar);
            String actual = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(jar)));
            if (!actual.equals(expectedProductHash()))
                throw new IllegalStateException("client product JAR is not the frozen server candidate: " + actual);
        } catch (Exception failure) {
            throw new IllegalStateException("cannot verify frozen graphical client product JAR", failure);
        }
        installed = true;
        TallClientInteractionController.install();
        NeoForge.EVENT_BUS.addListener(TallClientPlayRuntimeProbe::onLoggingIn);
        NeoForge.EVENT_BUS.addListener(TallClientPlayRuntimeProbe::onLoggingOut);
        NeoForge.EVENT_BUS.addListener(TallClientPlayRuntimeProbe::onClientTick);
        GeoLab.LOGGER.info("GEOLAB_TALL_CLIENT_PLAY_PROBE_ARMED run_id={} scope=real_graphical_client_tcp_login", runId());
    }

    private static void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        if (!installed || loggedIn) return;
        try {
            connection = event.getConnection();
            level = (ClientLevel) event.getPlayer().level();
            check(connection != null, "client login has a connection");
            check(!connection.isMemoryConnection(), "PLAY witness must use a real TCP connection");
            SocketAddress remote = connection.getRemoteAddress();
            check(remote instanceof InetSocketAddress ip
                            && ip.getAddress() != null
                            && ip.getAddress().isLoopbackAddress(),
                    "PLAY witness must connect to loopback TCP");
            check(connection.getInboundProtocol().id() == ConnectionProtocol.PLAY,
                    "client login event must already be in PLAY");
            check(TallWorldTransportConnectionState.scientific(connection),
                    "client PLAY connection has an agreed scientific transport claim");
            check(level != null, "client login has a real ClientLevel");
            check(level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD),
                    "client joined the scientific overworld");
            check(level.getMinY() == TallWorldSpec.MIN_Y
                            && level.getHeight() == TallWorldSpec.HEIGHT
                            && level.getMaxY() == TallWorldSpec.MAX_BLOCK_Y,
                    "client received the exact 8192-block bounds");
            loggedIn = true;
            playStartTick = ticks;
            GeoLab.LOGGER.info("GEOLAB_TALL_CLIENT_PLAY_LOGIN_OK run_id={} protocol=PLAY tcp=true scientific_transport=agreed min_y={} height={} max_y={} scope=real_client_level_login",
                    runId(), level.getMinY(), level.getHeight(), level.getMaxY());
        } catch (Throwable failure) {
            fail(failure);
        }
    }

    private static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        if (!installed || !loggedIn || completed || failed) return;
        // A normal client disconnect is expected only after the positive
        // marker witness. Disconnecting earlier is a fail-closed result.
        fail(new IllegalStateException("client disconnected before the requested PLAY/render witness completed"));
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        if (!installed || completed || failed) return;
        ticks++;
        if (!loggedIn) {
            if (firstTickNanos == 0) firstTickNanos = System.nanoTime();
            var screen = Minecraft.getInstance().gui.screen();
            String current = screen == null ? "none" : screen.getClass().getName();
            if (!current.equals(lastScreen) || ticks % 200 == 0) {
                GeoLab.LOGGER.info("GEOLAB_TALL_CLIENT_PRELOGIN_STATE run_id={} ticks={} screen={} elapsed_ms={}",
                        runId(), ticks, current, (System.nanoTime() - firstTickNanos) / 1_000_000);
                lastScreen = current;
            }
            if (ticks >= MAX_PRELOGIN_TICKS || System.nanoTime() - firstTickNanos >= MAX_PRELOGIN_NANOS)
                fail(new IllegalStateException("client did not enter PLAY before bounded deadline; screen=" + current));
            return;
        }
        try {
            check(Minecraft.getInstance().level == level, "Minecraft holds the logged-in ClientLevel");
            check(connection.getInboundProtocol().id() == ConnectionProtocol.PLAY,
                    "client remains in PLAY while receiving the world");
            check(TallWorldTransportConnectionState.scientific(connection),
                    "client transport remains scientifically negotiated");

            if (markersVerified) {
                if (Boolean.getBoolean("geolab.tallClientInteractionProbe")
                        ? TallClientInteractionController.tick() : TallClientRenderController.tick()) {
                    completed = true;
                    Minecraft.getInstance().stop();
                }
                return;
            }

            // x=8,z=8 is deliberately in native chunk (0,0), not a synthetic
            // fixture. The marker packet must populate this real ClientLevel.
            LevelChunk chunk = level.getChunkSource().getChunk(0, 0, ChunkStatus.FULL, false);
            if (chunk == null) {
                timeoutIfNeeded();
                return;
            }

            for (int y : MARKER_Y) {
                BlockPos pos = new BlockPos(8, y, 8);
                if (!chunk.getBlockState(pos).is(Blocks.CHEST)) {
                    timeoutIfNeeded();
                    return;
                }
                BlockEntity blockEntity = chunk.getBlockEntity(pos);
                if (!(blockEntity instanceof ChestBlockEntity chest)) {
                    timeoutIfNeeded();
                    return;
                }
                // Chests do not send their saved custom name or inventory in
                // the ordinary chunk block-entity update. Test the native
                // block/BE and adjacent immutable station markers instead.
                if (!chunk.getBlockState(pos.east(2)).is(Blocks.STONE)
                        || !chunk.getBlockState(pos.west(2)).is(Blocks.COMPOSTER)) {
                    timeoutIfNeeded();
                    return;
                }
                check(level.isInsideBuildHeight(y), "client accepts marker Y=" + y);
            }
            check(level.getBlockState(new BlockPos(13, 4096, 10)).isAir(),
                    "client retained the server's high-Y removal");
            assertions += MARKER_Y.length * 2 + 4;
            markersVerified = true;
            GeoLab.LOGGER.info("GEOLAB_TALL_CLIENT_PLAY_OK run_id={} assertions={} ticks={} protocol=PLAY tcp=true scientific_transport=agreed client_level_min_y={} client_level_height={} marker_chunk=0,0 marker_y=-2048,0,4096,6143 scope=real_client_play_level_and_chunk_packet gpu=unverified rendering=unverified frame_time=unverified",
                    runId(), assertions, ticks, level.getMinY(), level.getHeight());
            if (Boolean.getBoolean("geolab.tallClientInteractionProbe")) {
                TallClientInteractionController.begin();
            } else if (Boolean.getBoolean("geolab.tallClientRenderProbe")) {
                TallClientRenderController.begin();
            } else {
                completed = true;
                Minecraft.getInstance().stop();
            }
        } catch (Throwable failure) {
            fail(failure);
        }
    }

    private static void timeoutIfNeeded() {
        if (ticks - playStartTick < MAX_PLAY_TICKS) return;
        fail(new IllegalStateException("client chunk was not received or marker was not synchronized"));
    }

    private static void fail(Throwable failure) {
        if (completed || failed) return;
        failed = true;
        GeoLab.LOGGER.error("GEOLAB_TALL_CLIENT_PLAY_FAILED run_id={} ticks={} assertions={}", runId(), ticks, assertions, failure);
        Minecraft.getInstance().stop();
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new IllegalStateException(message);
    }
}
