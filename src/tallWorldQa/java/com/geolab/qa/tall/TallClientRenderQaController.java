package com.geolab.qa.tall;

import com.geolab.GeoLab;
import com.geolab.worldgen.height.TallWorldTransportConnectionState;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Bounded QA-only real command/teleport/ack loop. Never registers in the product JAR. */
public final class TallClientRenderQaController {
    private static final int[] YS = {-2048, 0, 4096, 6143};
    private static final String PREFIX = "GEOLAB_TALL_RENDER_CONTROL ";
    private static final int MAX_STATION_TICKS = 1200;
    private static final long MAX_STATION_NANOS = 90_000_000_000L;
    private static final Map<BlockPos, BlockState> ORIGINAL_BLOCKS = new LinkedHashMap<>();
    private static final String[] HASHES = new String[4];
    private static boolean installed;
    private static boolean started;
    private static boolean completed;
    private static boolean failed;
    private static int station = -1;
    private static int stationTicks;
    private static long stationStarted;
    private static ServerPlayer player;
    private static GameType oldGameType;
    private static Vec3 oldPosition;
    private static float oldYaw;
    private static float oldPitch;
    private static boolean oldFlying;
    private static String productHash;
    private static String harnessHash;

    private TallClientRenderQaController() {}

    public static void install() {
        if (!Boolean.getBoolean("geolab.tallClientRenderProbe")) return;
        TallWorldQaPermit.requireEnvironment();
        int revision = Integer.parseInt(TallWorldQaPermit.WORLD_NAME.substring(
                TallWorldQaPermit.WORLD_NAME.lastIndexOf("-r") + 2));
        if (revision < 20)
            throw new IllegalStateException("render QA requires a new r20-or-later world and receipts; r19 is immutable evidence");
        if (installed || !Boolean.getBoolean("geolab.tallClientPlayProbe"))
            throw new IllegalStateException("render controller requires isolated PLAY observer");
        installed = true;
        NeoForge.EVENT_BUS.addListener(TallClientRenderQaController::registerCommands);
    }

    public static void onLogin(ServerPlayer joined, String product, String harness) {
        if (!installed) return;
        if (player != null) throw new IllegalStateException("render controller accepts one real client");
        player = joined;
        productHash = product;
        harnessHash = harness;
    }

    public static void tick() {
        if (!installed || !started || completed) return;
        if (failed) throw new IllegalStateException("render station controller failed");
        if (++stationTicks >= MAX_STATION_TICKS || System.nanoTime() - stationStarted >= MAX_STATION_NANOS) {
            failed = true;
            restore();
            throw new IllegalStateException("real render client did not acknowledge station " + station);
        }
    }

    public static void requireCompletedBeforeLogout() {
        if (!installed) return;
        if (!completed || failed) {
            restore();
            throw new IllegalStateException("render client disconnected before all four server-acknowledged stations");
        }
    }

    private static void registerCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("geolab_tall_render")
                .then(Commands.literal("start")
                        .then(Commands.argument("run_id", StringArgumentType.word())
                                .executes(context -> start(context.getSource(),
                                        StringArgumentType.getString(context, "run_id")))))
                .then(Commands.literal("ack")
                        .then(Commands.argument("run_id", StringArgumentType.word())
                                .then(Commands.argument("station", IntegerArgumentType.integer(0, 3))
                                        .then(Commands.argument("sha256", StringArgumentType.word())
                                                .executes(context -> acknowledge(context.getSource(),
                                                        StringArgumentType.getString(context, "run_id"),
                                                        IntegerArgumentType.getInteger(context, "station"),
                                                        StringArgumentType.getString(context, "sha256"))))))));
    }

    private static int start(CommandSourceStack source, String run) {
        try {
            requireCaller(source, run);
            if (started) throw new IllegalStateException("render run already started");
            if (Files.exists(receiptPath())) throw new IllegalStateException("render receipt already exists; fresh run id required");
            oldGameType = player.gameMode.getGameModeForPlayer();
            oldPosition = player.position();
            oldYaw = player.getYRot();
            oldPitch = player.getXRot();
            oldFlying = player.getAbilities().flying;
            started = true;
            if (!player.isSpectator() && !player.setGameMode(GameType.SPECTATOR))
                throw new IllegalStateException("server could not enable stable spectator observation");
            beginStation(0);
            return 1;
        } catch (Throwable failure) {
            return fail(source, failure);
        }
    }

    private static int acknowledge(CommandSourceStack source, String run, int receivedStation, String hash) {
        try {
            requireCaller(source, run);
            if (!started || completed || receivedStation != station || HASHES[station] != null
                    || !hash.matches("[0-9a-f]{64}"))
                throw new IllegalStateException("invalid, duplicate, or out-of-order render acknowledgement");
            if (!atStation(player, YS[station]) || !player.isSpectator()
                    || !player.level().getBlockState(new BlockPos(8, YS[station], 12)).is(Blocks.GLOWSTONE))
                throw new IllegalStateException("live server player or target no longer matches render station");
            HASHES[station] = hash;
            GeoLab.LOGGER.info("GEOLAB_TALL_CLIENT_RENDER_SERVER_STATION_ACK run_id={} station={} y={} screenshot_sha256={} scope=real_client_command_ack_server_position_checked framebuffer=client_attested",
                    runId(), station, YS[station], hash);
            if (station + 1 < YS.length) {
                beginStation(station + 1);
            } else {
                restore();
                Path receipt = receiptPath();
                Files.createDirectories(receipt.getParent());
                Files.writeString(receipt, "run_id=" + runId() + "\nproduct_sha256=" + productHash
                                + "\nharness_sha256=" + harnessHash
                                + "\nstations=4\nstation_y=-2048,0,4096,6143\n"
                                + "screenshot_sha256=" + String.join(",", HASHES)
                                + "\nobserver=ok\nscope=real_server_teleports_and_client_capture_acknowledgements\n"
                                + "framebuffer=client_attested\ngpu=unverified\nray_tracing=unverified\nframe_time=unverified\n",
                        StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                completed = true;
                player.sendSystemMessage(Component.literal(PREFIX + "complete " + runId()));
                GeoLab.LOGGER.info("GEOLAB_TALL_CLIENT_RENDER_SERVER_OK run_id={} stations=4 product_sha256={} harness_sha256={} scope=real_server_teleports_and_client_capture_acknowledgements framebuffer=client_attested gpu=unverified ray_tracing=unverified frame_time=unverified",
                        runId(), productHash, harnessHash);
            }
            return 1;
        } catch (Throwable failure) {
            return fail(source, failure);
        }
    }

    private static void beginStation(int next) {
        restoreBlocks();
        station = next;
        int y = YS[station];
        // Small disposable observation volume around a real target block. No chunk/renderer fixtures.
        for (int x = 7; x <= 11; x++) for (int z = 11; z <= 13; z++)
            for (int blockY = y; blockY <= Math.min(6143, y + 4); blockY++) {
                BlockPos position = new BlockPos(x, blockY, z);
                if (player.level().getBlockEntity(position) != null)
                    throw new IllegalStateException("render volume overlaps a block entity: " + position);
                ORIGINAL_BLOCKS.put(position, player.level().getBlockState(position));
                player.level().setBlock(position, Blocks.AIR.defaultBlockState(), 3);
            }
        player.level().setBlock(new BlockPos(8, y, 12), Blocks.GLOWSTONE.defaultBlockState(), 3);
        player.setDeltaMovement(Vec3.ZERO);
        // This native server teleport sends ClientboundPlayerPositionPacket and requires the ordinary client ack.
        if (!player.teleportTo(player.level(), 10.5, y + 1.0, 12.5, Set.of(), 90.0F, 30.0F, true))
            throw new IllegalStateException("native server teleport rejected render station " + station);
        stationTicks = 0;
        stationStarted = System.nanoTime();
        player.sendSystemMessage(Component.literal(PREFIX + "station " + runId() + " " + station + " " + y));
        GeoLab.LOGGER.info("GEOLAB_TALL_CLIENT_RENDER_SERVER_STATION run_id={} station={} y={} player=10.5,{},12.5 yaw=90 pitch=30 target=8,{},12 scope=real_server_teleport",
                runId(), station, y, y + 1.0, y);
    }

    private static void requireCaller(CommandSourceStack source, String run) {
        TallWorldQaPermit.requireEnvironment();
        if (!installed || failed || player == null || source.getEntity() != player
                || !runId().equals(run) || !player.level().getServer().isSameThread()
                || player.level() != player.level().getServer().overworld()
                || !TallWorldTransportConnectionState.scientific(player.connection.getConnection()))
            throw new IllegalStateException("render command is not from the one accepted scientific QA player");
    }

    private static int fail(CommandSourceStack source, Throwable failure) {
        failed = true;
        try { restore(); } catch (Throwable restoration) { failure.addSuppressed(restoration); }
        source.sendFailure(Component.literal("Tall render QA failed: " + failure.getMessage()));
        GeoLab.LOGGER.error("GEOLAB_TALL_CLIENT_RENDER_SERVER_FAILED run_id={} station={}", runId(), station, failure);
        return 0;
    }

    private static void restore() {
        restoreBlocks();
        if (player != null && oldPosition != null) {
            if (!player.teleportTo(player.level(), oldPosition.x, oldPosition.y, oldPosition.z, Set.of(), oldYaw, oldPitch, true))
                throw new IllegalStateException("could not restore the server player after render QA");
            if (player.gameMode.getGameModeForPlayer() != oldGameType && !player.setGameMode(oldGameType))
                throw new IllegalStateException("could not restore the player game mode after render QA");
            player.getAbilities().flying = oldFlying;
            player.onUpdateAbilities();
            oldPosition = null;
        }
    }

    private static void restoreBlocks() {
        if (player == null) return;
        var entries = new ArrayList<>(ORIGINAL_BLOCKS.entrySet());
        for (var entry : entries) player.level().setBlock(entry.getKey(), entry.getValue(), 3);
        for (var entry : entries)
            if (!player.level().getBlockState(entry.getKey()).equals(entry.getValue()))
                throw new IllegalStateException("render observation block was not restored: " + entry.getKey());
        ORIGINAL_BLOCKS.clear();
    }

    private static boolean atStation(ServerPlayer observed, int y) {
        return close(observed.getX(), 10.5) && close(observed.getY(), y + 1.0)
                && close(observed.getZ(), 12.5) && close(observed.getYRot(), 90.0) && close(observed.getXRot(), 30.0);
    }
    private static boolean close(double actual, double expected) { return Math.abs(actual - expected) <= 0.1; }
    private static Path receiptPath() { return Path.of("qa-evidence", "render", "tall-client-render-" + runId() + ".txt"); }
    private static String runId() {
        String value = System.getProperty("geolab.tallClientPlayRunId", "");
        if (!value.matches("[A-Za-z0-9_-]{8,64}")) throw new IllegalStateException("missing isolated render run id");
        return value;
    }
}
