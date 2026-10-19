package com.geolab.worldgen;

import com.geolab.worldgen.performance.RegionalPrefetchTrajectory;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Server-thread hints; no chunk loading, palette acquisition or player/save edits. */
public final class ScientificRegionalPrefetch {
    private record Position(Object dimension, double x, double z) {}
    private record Hint(SeededV4PlanSource.RegionKey key, CompletableFuture<Void> future) {}
    private static final Map<ServerPlayer, Position> POSITIONS = new WeakHashMap<>();
    private static final Map<ScientificGenerationBridge, Hint> HINTS = new WeakHashMap<>();
    private ScientificRegionalPrefetch() {}

    public static void onTick(ServerTickEvent.Post event) {
        var server = event.getServer();
        if (Math.floorMod(server.getTickCount(), 20) != 0) return;
        for (var player : server.getPlayerList().getPlayers()) {
            var level = player.level();
            var previous = POSITIONS.put(player, new Position(level.dimension(), player.getX(), player.getZ()));
            if (!Level.OVERWORLD.equals(level.dimension())) continue;
            double vx = player.getDeltaMovement().x * 20, vz = player.getDeltaMovement().z * 20;
            if (previous != null && previous.dimension().equals(level.dimension())) {
                vx = player.getX() - previous.x();
                vz = player.getZ() - previous.z();
            }
            var targets = RegionalPrefetchTrajectory.targets(player.getX(), player.getZ(), vx, vz,
                    Math.min(64, server.getPlayerList().getViewDistance()) * 16);
            if (targets.isEmpty()) continue;
            var densities = ScientificChunkMapRuntimeBinder.findDensities(level.getChunkSource().randomState());
            if (densities.isEmpty() || densities.getFirst().generationRevision() != ScientificGenerationBridge.GENERATION_REVISION)
                continue;
            var bridge = densities.getFirst().requireScientificPublication();
            var key = targets.getFirst();
            var prior = HINTS.get(bridge);
            // At most one speculative flight per world; actual demands share its
            // cache flight. Never repeatedly retry a rejected hint every tick.
            if (prior != null && (!prior.future().isDone() || prior.key().equals(key))) continue;
            HINTS.put(bridge, new Hint(key, bridge.prefetchRegion(key)));
        }
    }

    public static void onStopped(ServerStoppedEvent event) {
        POSITIONS.clear();
        HINTS.clear();
    }
}
