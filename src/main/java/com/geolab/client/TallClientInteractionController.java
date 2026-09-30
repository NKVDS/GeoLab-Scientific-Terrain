package com.geolab.client;

import com.geolab.GeoLab;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Opt-in isolated PLAY witness; calls native game-mode actions, never writes client blocks itself. */
public final class TallClientInteractionController {
    private static final int[] Y = {-2048, 0, 4096, 6143};
    private static final String PREFIX = "GEOLAB_TALL_INTERACTION ";
    private static boolean installed, started, complete, placementSent, breakingSent, placed, broken, ack;
    private static int station = -1, stable, ticks;
    private static long deadline;
    private static Throwable failure;

    private TallClientInteractionController() {}
    public static void install() {
        if (!Boolean.getBoolean("geolab.tallClientInteractionProbe")) return;
        if (installed || !Boolean.getBoolean("geolab.tallClientPlayProbe"))
            throw new IllegalStateException("Interaction witness needs one real PLAY probe");
        installed = true;
        NeoForge.EVENT_BUS.addListener(TallClientInteractionController::message);
    }
    public static void begin() {
        if (!installed || started) throw new IllegalStateException("Invalid interaction start");
        started = true; resetDeadline(); send("geolab_tall_interaction_start");
    }
    public static boolean tick() {
        if (!started || failure != null) throw new IllegalStateException("Interaction controller failed", failure);
        if (complete) return true;
        if (++ticks > 1200 || System.nanoTime() > deadline)
            throw new IllegalStateException("Client interaction timed out at station=" + station
                    + " placement=" + placementSent + " serverPlaced=" + placed + " breaking=" + breakingSent);
        if (station < 0 || ack) return false;
        Minecraft minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        if (player == null || minecraft.level == null || minecraft.gameMode == null || minecraft.gui.screen() != null)
            return false;
        int y = Y[station];
        BlockPos source = new BlockPos(8, y, 12), target = source.east();
        BlockPos alias = new BlockPos(9, y >= 2048 ? y - 4096 : y + 4096, 12);
        if (!placementSent) {
            if (!player.isCreative() || !player.getAbilities().flying || !player.getMainHandItem().is(Items.CHEST)
                    || Math.abs(player.getX() - 11.5) > .1 || Math.abs(player.getY() - y) > .1
                    || !minecraft.level.getBlockState(source).is(Blocks.STONE)
                    || !minecraft.level.getBlockState(target).isAir()
                    || !minecraft.level.getBlockState(alias).is(Blocks.GOLD_BLOCK)) { stable = 0; return false; }
            if (++stable < 5) return false;
            // Use the client's real crosshair ray result; do not manufacture a BlockHitResult.
            if (!(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
                    || !hit.getBlockPos().equals(source) || hit.getDirection() != Direction.EAST) return false;
            placementSent = true;
            minecraft.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
            GeoLab.LOGGER.info("GEOLAB_TALL_INTERACTION_CLIENT_PLACE_SENT run_id={} station={} y={} ray=real_crosshair", runId(), station, y);
        } else if (placed && !breakingSent) {
            if (!minecraft.level.getBlockState(target).is(Blocks.CHEST)
                    || !(minecraft.level.getBlockEntity(target) instanceof ChestBlockEntity)) return false;
            if (!(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
                    || !hit.getBlockPos().equals(target)) return false;
            breakingSent = true;
            minecraft.gameMode.startDestroyBlock(target, hit.getDirection());
            GeoLab.LOGGER.info("GEOLAB_TALL_INTERACTION_CLIENT_BREAK_SENT run_id={} station={} y={} ray=real_crosshair", runId(), station, y);
        } else if (broken && breakingSent && minecraft.level.getBlockState(target).isAir()
                && minecraft.level.getBlockEntity(target) == null
                && minecraft.level.getBlockState(alias).is(Blocks.GOLD_BLOCK)) {
            ack = true;
            send("geolab_tall_interaction_ack " + runId() + " " + station);
            GeoLab.LOGGER.info("GEOLAB_TALL_INTERACTION_CLIENT_STATION_OK run_id={} station={} y={} server_confirmed=true alias_intact=true", runId(), station, y);
        }
        return false;
    }
    private static void message(ClientChatReceivedEvent.System event) {
        String value = event.getMessage().getString();
        if (!installed || !value.startsWith(PREFIX)) return;
        try {
            String[] fields = value.substring(PREFIX.length()).split(" ");
            if (!started || !fields[0].equals(runId())) throw new IllegalStateException("Wrong interaction run");
            if (fields.length == 4 && fields[1].equals("station")) {
                int next = Integer.parseInt(fields[2]);
                if (next != station + 1 || next >= Y.length || Integer.parseInt(fields[3]) != Y[next]
                        || (station >= 0 && !ack)) throw new IllegalStateException("Out-of-order station");
                station = next; stable = 0; placementSent = breakingSent = placed = broken = ack = false; resetDeadline();
            } else if (fields.length == 3 && fields[1].equals("placed") && placementSent && !placed
                    && Integer.parseInt(fields[2]) == station) { placed = true;
            } else if (fields.length == 3 && fields[1].equals("broken") && breakingSent && !broken
                    && Integer.parseInt(fields[2]) == station) { broken = true;
            } else if (fields.length == 2 && fields[1].equals("complete") && station == Y.length - 1 && ack) {
                complete = true;
                GeoLab.LOGGER.info("GEOLAB_TALL_INTERACTION_CLIENT_OK run_id={} stations=4 scope=native_game_mode_real_crosshair_server_confirmed ui_input=unverified", runId());
            } else throw new IllegalStateException("Unexpected interaction response: " + value);
        } catch (Throwable problem) { failure = problem; }
    }
    private static void send(String command) {
        var connection = Minecraft.getInstance().getConnection();
        if (connection == null) throw new IllegalStateException("Missing PLAY connection");
        connection.sendCommand(command);
    }
    private static void resetDeadline() { ticks = 0; deadline = System.nanoTime() + 90_000_000_000L; }
    private static String runId() { return System.getProperty("geolab.tallClientPlayRunId"); }
}
