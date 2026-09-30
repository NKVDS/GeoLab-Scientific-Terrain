package com.geolab.qa.tall;

import com.geolab.GeoLab;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** QA-only bounded hold for the real graphical client PLAY witness. */
public final class TallClientPlayQaObserver {
    private static final int MAX_WAIT_TICKS = 4800;
    private static final long MAX_WAIT_NANOS = 300_000_000_000L;
    private static long waitStarted;
    private static boolean installed;
    private static boolean armed;
    private static boolean loginSeen;
    private static boolean logoutSeen;
    private static boolean failed;
    private static boolean reported;
    private static int waitTicks;
    private static MinecraftServer server;
    private static ServerPlayer player;
    private static String productHash;
    private static String harnessHash;

    private static String runId() {
        String value = System.getProperty("geolab.tallClientPlayRunId", "");
        if (!value.matches("[A-Za-z0-9_-]{8,64}"))
            throw new IllegalStateException("missing isolated tall client PLAY run id");
        return value;
    }

    private TallClientPlayQaObserver() {}

    /** Call once from the isolated QA mod constructor. */
    public static void install() {
        if (!Boolean.getBoolean("geolab.tallClientPlayProbe")) return;
        TallWorldQaPermit.requireEnvironment();
        if (installed) throw new IllegalStateException("Tall client PLAY server observer installed twice");
        installed = true;
        NeoForge.EVENT_BUS.addListener(TallClientPlayQaObserver::onLogin);
        NeoForge.EVENT_BUS.addListener(TallClientPlayQaObserver::onLogout);
        TallClientRenderQaController.install();
        GeoLab.LOGGER.info("GEOLAB_TALL_CLIENT_PLAY_SERVER_OBSERVER_ARMED run_id={} scope=qa_only_bounded_join_disconnect", runId());
    }

    /** Return true while the existing QA success path must keep the server alive. */
    public static boolean awaitClient(MinecraftServer liveServer, String liveProductHash, String liveHarnessHash) {
        if (!installed) throw new IllegalStateException("Tall client PLAY observer was not installed");
        TallWorldQaPermit.requireEnvironment();
        if (!armed) {
            if (!liveServer.isDedicatedServer() || !liveServer.isSameThread())
                throw new IllegalStateException("Tall client PLAY observer requires the dedicated QA server thread");
            productHash = requireHash("product", liveProductHash);
            harnessHash = requireHash("harness", liveHarnessHash);
            requireExpectedHash("product", productHash, System.getProperty("geolab.tallClientPlayProductSha256"));
            requireExpectedHash("harness", harnessHash, System.getProperty("geolab.tallClientPlayHarnessSha256"));
            server = liveServer;
            waitStarted = System.nanoTime();
            armed = true;
            GeoLab.LOGGER.info("GEOLAB_TALL_CLIENT_PLAY_SERVER_WAIT run_id={} product_sha256={} harness_sha256={} max_wait_ticks={} loopback_only=true graphical_client_join_required=true", runId(), productHash, harnessHash, MAX_WAIT_TICKS);
        }
        if (server != liveServer) throw new IllegalStateException("Tall client PLAY observer saw a different server");
        if (failed) throw new IllegalStateException("Tall graphical PLAY observer failed; inspect GEOLAB_TALL_CLIENT_PLAY_SERVER_OBSERVER_FAILED");
        TallClientRenderQaController.tick();
        TallClientInteractionQaController.tick();
        if (logoutSeen) {
            if (logoutSeen && !reported) {
                reported = true;
                GeoLab.LOGGER.info("GEOLAB_TALL_CLIENT_PLAY_SERVER_OBSERVER_OK run_id={} login=true logout=true product_sha256={} harness_sha256={} wait_ticks={} loopback_only=true scope=real_client_join_disconnect", runId(), productHash, harnessHash, waitTicks);
                writeReceipt(true, "client_join_disconnect");
            }
            return false;
        }
        if (++waitTicks >= MAX_WAIT_TICKS || System.nanoTime() - waitStarted > MAX_WAIT_NANOS) {
            fail("client_join_disconnect_timeout");
            throw new IllegalStateException("Graphical client did not complete before bounded QA deadline");
        }
        return true;
    }

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!armed || failed || !(event.getEntity().level() instanceof net.minecraft.server.level.ServerLevel eventLevel)
                || eventLevel.getServer() != server) return;
        if (!(event.getEntity() instanceof ServerPlayer joined)) {
            fail("login_event_was_not_a_ServerPlayer");
            return;
        }
        try {
            if (loginSeen) throw new IllegalStateException("more than one client login observed");
            if (!server.getPlayerList().getPlayers().contains(joined))
                throw new IllegalStateException("login event player missing from live player list");
            if (!"GeoLabTallPlayQA".equals(joined.getGameProfile().name()))
                throw new IllegalStateException("unexpected client username: " + joined.getGameProfile().name());
            SocketAddress remote = joined.connection.getConnection().getRemoteAddress();
            if (!(remote instanceof InetSocketAddress ip) || ip.getAddress() == null || !ip.getAddress().isLoopbackAddress())
                throw new IllegalStateException("graphical client is not loopback TCP: " + remote);
            if (joined.connection.getConnection().isMemoryConnection())
                throw new IllegalStateException("graphical client used an in-memory connection");
            if (joined.connection.getConnection().getInboundProtocol().id() != ConnectionProtocol.PLAY)
                throw new IllegalStateException("server login event was not in PLAY");
            player = joined;
            loginSeen = true;
            TallClientRenderQaController.onLogin(joined, productHash, harnessHash);
            TallClientInteractionQaController.onLogin(joined, productHash, harnessHash);
            GeoLab.LOGGER.info("GEOLAB_TALL_CLIENT_PLAY_SERVER_LOGIN_OK run_id={} username={} protocol=PLAY tcp=true loopback=true product_sha256={} harness_sha256={} scope=real_graphical_client_login", runId(), joined.getGameProfile().name(), productHash, harnessHash);
        } catch (Throwable failure) {
            fail("invalid_graphical_client_login: " + failure.getMessage());
        }
    }

    private static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!armed || failed || !(event.getEntity().level() instanceof net.minecraft.server.level.ServerLevel eventLevel)
                || eventLevel.getServer() != server) return;
        if (!(event.getEntity() instanceof ServerPlayer left) || !loginSeen || left != player) {
            fail("unexpected_client_logout");
            return;
        }
        try {
            TallClientRenderQaController.requireCompletedBeforeLogout();
            TallClientInteractionQaController.requireComplete();
        } catch (Throwable failure) {
            fail("render_incomplete_on_logout: " + failure.getMessage());
            return;
        }
        logoutSeen = true;
        GeoLab.LOGGER.info("GEOLAB_TALL_CLIENT_PLAY_SERVER_LOGOUT_OBSERVED run_id={} username={} wait_ticks={} scope=real_graphical_client_disconnect", runId(), left.getGameProfile().name(), waitTicks);
    }

    private static String requireHash(String label, String value) {
        if (value == null || !value.matches("[0-9a-fA-F]{64}"))
            throw new IllegalStateException("missing frozen " + label + " SHA-256");
        return value.toLowerCase(java.util.Locale.ROOT);
    }

    private static void requireExpectedHash(String label, String actual, String expected) {
        if (expected == null || !expected.matches("[0-9a-fA-F]{64}") || !actual.equalsIgnoreCase(expected))
            throw new IllegalStateException(label + " hash is not frozen to the isolated launch candidate");
    }

    private static void fail(String reason) {
        failed = true;
        GeoLab.LOGGER.error("GEOLAB_TALL_CLIENT_PLAY_SERVER_OBSERVER_FAILED run_id={} reason={} wait_ticks={} login_seen={} logout_seen={} product_sha256={} harness_sha256={}", runId(), reason, waitTicks, loginSeen, logoutSeen, productHash, harnessHash);
        writeReceipt(false, reason);
    }

    private static void writeReceipt(boolean ok, String reason) {
        try {
        Path file = Path.of("qa-evidence", "r22", "tall-client-play-" + runId() + ".txt");
            Files.createDirectories(file.getParent());
            Files.writeString(file, "run_id=" + runId() + "\nproduct_sha256=" + productHash
                    + "\nharness_sha256=" + harnessHash + "\nobserver=" + (ok ? "ok" : "failed")
                    + "\nreason=" + reason + "\nlogin=" + loginSeen + "\nlogout=" + logoutSeen
                    + "\nloopback_only=true\nscope=real_client_join_disconnect\n", StandardCharsets.UTF_8);
        } catch (Throwable receiptFailure) {
            GeoLab.LOGGER.error("GEOLAB_TALL_CLIENT_PLAY_SERVER_RECEIPT_FAILED run_id={}", runId(), receiptFailure);
        }
    }
}
