package com.geolab.qa.tall;

import com.geolab.GeoLab;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Disposable real PLAY interaction witness, absent from the product JAR. */
public final class TallClientInteractionQaController {
    private static final int[] Y = {-2048, 0, 4096, 6143};
    private static final String PREFIX = "GEOLAB_TALL_INTERACTION ";
    private static final Map<BlockPos, BlockState> ORIGINAL = new LinkedHashMap<>();
    private static ServerPlayer player;
    private static boolean installed, started, complete, failed, rightClick, leftClick, placed, broken;
    private static int station, ticks, oldSlot;
    private static long deadline;
    private static Vec3 oldPosition;
    private static float oldYaw, oldPitch;
    private static GameType oldMode;
    private static boolean oldFlying;
    private static ItemStack oldItem;
    private static String productHash, harnessHash;

    private TallClientInteractionQaController() {}

    public static void install() {
        if (!Boolean.getBoolean("geolab.tallClientInteractionProbe")) return;
        TallWorldQaPermit.requireEnvironment();
        if (installed || !Boolean.getBoolean("geolab.tallClientPlayProbe"))
            throw new IllegalStateException("Invalid interaction QA environment");
        installed = true;
        NeoForge.EVENT_BUS.addListener(TallClientInteractionQaController::commands);
        NeoForge.EVENT_BUS.addListener(TallClientInteractionQaController::rightClick);
        NeoForge.EVENT_BUS.addListener(TallClientInteractionQaController::leftClick);
    }

    public static void onLogin(ServerPlayer joined, String product, String harness) {
        if (!installed) return;
        if (player != null) throw new IllegalStateException("Interaction QA accepts one client");
        player = joined; productHash = product; harnessHash = harness;
    }

    private static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("geolab_tall_interaction_start").executes(context -> {
            TallWorldQaPermit.requireEnvironment();
            if (context.getSource().getEntity() != player || player == null || started || failed)
                throw new IllegalStateException("Unexpected interaction QA caller");
            started = true;
            oldPosition = player.position(); oldYaw = player.getYRot(); oldPitch = player.getXRot();
            oldMode = player.gameMode.getGameModeForPlayer(); oldFlying = player.getAbilities().flying;
            oldSlot = player.getInventory().getSelectedSlot(); oldItem = player.getInventory().getItem(0).copy();
            if (!player.setGameMode(GameType.CREATIVE) && !player.isCreative())
                throw new IllegalStateException("Could not enter creative test mode");
            player.getInventory().setSelectedSlot(0);
            player.getInventory().setItem(0, new ItemStack(Items.CHEST, 64));
            player.inventoryMenu.broadcastChanges();
            player.getAbilities().flying = true; player.onUpdateAbilities();
            beginStation(0);
            return 1;
        }));
        event.getDispatcher().register(Commands.literal("geolab_tall_interaction_ack")
                .then(Commands.argument("run_id", StringArgumentType.word())
                .then(Commands.argument("station", IntegerArgumentType.integer(0, 3)).executes(context -> {
            if (context.getSource().getEntity() != player || player == null || !started || complete || failed || !broken
                    || !runId().equals(StringArgumentType.getString(context, "run_id"))
                    || station != IntegerArgumentType.getInteger(context, "station")
                    || !player.level().getBlockState(target()).isAir()
                    || !player.level().getBlockState(alias()).is(Blocks.GOLD_BLOCK))
                throw new IllegalStateException("Invalid interaction acknowledgement");
            if (station < Y.length - 1) beginStation(station + 1);
            else {
                restore();
                try {
                    Path receipt = Path.of("qa-evidence", "interaction", "tall-interaction-" + runId() + ".txt");
                    Files.createDirectories(receipt.getParent());
                    Files.writeString(receipt, "run_id=" + runId() + "\nproduct_sha256=" + productHash
                            + "\nharness_sha256=" + harnessHash + "\nstations=4\nstation_y=-2048,0,4096,6143\n"
                            + "placed=4\nbroken=4\nblock_entities=4\nalias_sentinels=intact\nrestored=true\n"
                            + "scope=real_client_native_gamemode_calls_server_player_events\nobserver=ok\n"
                            + "ui_input=unverified\nnatural_terrain=unverified\nperformance=unverified\n",
                            StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                } catch (java.io.IOException exception) { throw new IllegalStateException(exception); }
                complete = true;
                tell("complete");
                GeoLab.LOGGER.info("GEOLAB_TALL_INTERACTION_SERVER_OK run_id={} stations=4 product_sha256={} harness_sha256={}", runId(), productHash, harnessHash);
            }
            return 1;
        }))));
    }

    private static BlockPos source() { return new BlockPos(8, Y[station], 12); }
    private static BlockPos target() { return source().east(); }
    private static BlockPos alias() {
        int y = Y[station];
        return new BlockPos(9, y >= 2048 ? y - 4096 : y + 4096, 12);
    }

    private static void beginStation(int next) {
        restoreBlocks(); station = next; ticks = 0; deadline = System.nanoTime() + 90_000_000_000L;
        rightClick = leftClick = placed = broken = false;
        int y = Y[station];
        for (int x = 7; x <= 13; x++) for (int z = 11; z <= 13; z++)
            for (int by = Math.max(-2048, y - 1); by <= Math.min(6143, y + 3); by++)
                rememberAndSet(new BlockPos(x, by, z), Blocks.AIR.defaultBlockState());
        rememberAndSet(alias(), Blocks.GOLD_BLOCK.defaultBlockState());
        player.level().setBlock(source(), Blocks.STONE.defaultBlockState(), 3);
        player.setDeltaMovement(Vec3.ZERO);
        if (!player.teleportTo(player.level(), 11.5, y, 12.5, Set.of(), 90, 30, true))
            throw new IllegalStateException("Interaction station teleport failed");
        tell("station " + station + " " + y);
    }

    private static void rememberAndSet(BlockPos position, BlockState state) {
        if (player.level().getBlockEntity(position) != null)
            throw new IllegalStateException("Interaction test overlaps an existing block entity");
        ORIGINAL.putIfAbsent(position, player.level().getBlockState(position));
        player.level().setBlock(position, state, 3);
    }

    // Pinned NeoForge 26.2 sources: native interaction hooks, only server-side player events count.
    // https://github.com/neoforged/NeoForge/blob/26.2.x/src/main/java/net/neoforged/neoforge/event/entity/player/PlayerInteractEvent.java
    private static void rightClick(PlayerInteractEvent.RightClickBlock event) {
        if (installed && started && !complete && !failed && event.getEntity() == player
                && source().equals(event.getPos())) rightClick = true;
    }
    private static void leftClick(PlayerInteractEvent.LeftClickBlock event) {
        if (installed && started && !complete && !failed && event.getEntity() == player
                && target().equals(event.getPos())) leftClick = true;
    }

    public static void tick() {
        if (!installed || !started || complete) return;
        if (failed) throw new IllegalStateException("Interaction QA previously failed");
        try {
            if (++ticks > 1200 || System.nanoTime() > deadline) throw new IllegalStateException("Station timed out: " + station);
            if (!player.level().getBlockState(alias()).is(Blocks.GOLD_BLOCK))
                throw new IllegalStateException("4096-offset alias sentinel was modified");
            if (!placed && rightClick && player.level().getBlockState(target()).is(Blocks.CHEST)
                    && player.level().getBlockEntity(target()) instanceof ChestBlockEntity) {
                placed = true;
                GeoLab.LOGGER.info("GEOLAB_TALL_INTERACTION_SERVER_PLACED run_id={} station={} y={} native_right_click=true chest_entity=true alias_intact=true", runId(), station, Y[station]);
                tell("placed " + station);
            } else if (placed && !broken && leftClick && player.level().getBlockState(target()).isAir()
                    && player.level().getBlockEntity(target()) == null) {
                GeoLab.LOGGER.info("GEOLAB_TALL_INTERACTION_SERVER_BROKEN run_id={} station={} y={} native_left_click=true removed=true alias_intact=true", runId(), station, Y[station]);
                // Await explicit client observation of the server-confirmed removal before teleporting.
                broken = true;
                tell("broken " + station);
            }
        } catch (Exception failure) {
            failed = true;
            restore();
            GeoLab.LOGGER.error("GEOLAB_TALL_INTERACTION_SERVER_FAILED run_id={}", runId(), failure);
            throw new IllegalStateException("Interaction witness failed", failure);
        }
    }

    public static void requireComplete() {
        if (installed && (!complete || failed)) {
            restore();
            throw new IllegalStateException("Client disconnected before interaction witness finished");
        }
    }

    private static void tell(String text) { player.sendSystemMessage(Component.literal(PREFIX + runId() + " " + text)); }
    private static String runId() {
        String value = System.getProperty("geolab.tallClientPlayRunId", "");
        if (!value.matches("[A-Za-z0-9_-]{8,64}")) throw new IllegalStateException("Invalid interaction run ID");
        return value;
    }
    private static void restoreBlocks() {
        for (var entry : ORIGINAL.entrySet()) player.level().setBlock(entry.getKey(), entry.getValue(), 3);
        for (var entry : ORIGINAL.entrySet()) if (!player.level().getBlockState(entry.getKey()).equals(entry.getValue()))
            throw new IllegalStateException("Could not restore interaction fixture");
        ORIGINAL.clear();
    }
    private static void restore() {
        if (player == null || oldPosition == null) return;
        restoreBlocks();
        player.getInventory().setItem(0, oldItem); player.getInventory().setSelectedSlot(oldSlot);
        player.inventoryMenu.broadcastChanges();
        player.setGameMode(oldMode); player.getAbilities().flying = oldFlying; player.onUpdateAbilities();
        if (!player.teleportTo(player.level(), oldPosition.x, oldPosition.y, oldPosition.z, Set.of(), oldYaw, oldPitch, true))
            throw new IllegalStateException("Could not restore interaction player");
        oldPosition = null;
    }
}
