package com.geolab.worldgen;

import com.geolab.GeoLab;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.performance.ChunkGenerationMetrics;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Default lightweight counters, not an automatic gameplay acceptance claim. */
public final class ScientificGenerationTelemetry {
    private static final class State {
        final ChunkGenerationMetrics metrics = new ChunkGenerationMetrics();
        long lastReport = System.nanoTime();
    }
    private static final Map<ServerLevel, State> LEVELS = new WeakHashMap<>();
    private ScientificGenerationTelemetry() {}
    private static synchronized State state(ServerLevel level) {
        if (!(level.getLevelData() instanceof TallWorldIdentityAccess identity)
                || identity.geolab$tallIdentity().isEmpty()) return null;
        return LEVELS.computeIfAbsent(level, ignored -> new State());
    }
    public static CompletableFuture<ChunkAccess> stage(ServerLevel level, ChunkAccess chunk,
            ChunkGenerationMetrics.Stage stage, Supplier<CompletableFuture<ChunkAccess>> work) {
        var state = state(level);
        if (state == null) return work.get();
        long key = chunk.getPos().pack();
        if (stage == ChunkGenerationMetrics.Stage.NOISE && !(chunk instanceof ImposterProtoChunk)
                && !chunk.getPersistedStatus().isOrAfter(ChunkStatus.NOISE) && !chunk.isUpgrading())
            state.metrics.beginFresh(key);
        long start = System.nanoTime();
        try {
            var future = work.get();
            return future.whenComplete((result, failure) -> state.metrics.stageFinished(key, stage,
                    System.nanoTime() - start, failure == null));
        } catch (RuntimeException | Error failure) {
            state.metrics.stageFinished(key, stage, System.nanoTime() - start, false);
            throw failure;
        }
    }
    public static void ready(ServerLevel level, ChunkAccess chunk) {
        var state = state(level);
        if (state != null) state.metrics.readyToSend(chunk.getPos().pack());
    }
    public static void onTick(ServerTickEvent.Post event) {
        long now = System.nanoTime();
        synchronized (ScientificGenerationTelemetry.class) {
            for (var entry : LEVELS.entrySet()) {
                if (entry.getKey().getServer() != event.getServer()) continue;
                ScientificServerStallWatchdog.install();
                ScientificServerStallWatchdog.observe(Thread.currentThread());
                var state = entry.getValue();
                double seconds = (now - state.lastReport) / 1_000_000_000.0;
                if (seconds < 5) continue;
                state.lastReport = now;
                var window = state.metrics.drain(seconds);
                if (window.freshFull() == 0 && window.freshReady() == 0 && state.metrics.pending() == 0
                        && window.failed() == 0 && window.untracked() == 0) continue;
                GeoLab.LOGGER.info("GEOLAB_CHUNK_THROUGHPUT window_seconds={} fresh_full={} fresh_full_per_second={} fresh_send_ready={} fresh_send_ready_per_second={} pending={} failed={} untracked={} minimum_target=200 margin_target=250 rendered=false acceptance=false",
                        seconds, window.freshFull(), window.fullPerSecond(), window.freshReady(), window.readyPerSecond(),
                        state.metrics.pending(), window.failed(), window.untracked());
                var regionWorkers = com.geolab.worldgen.performance.RegionalPreparationExecutor.metrics();
                var snapshots = ScientificGenerationBridge.snapshotMetrics();
                GeoLab.LOGGER.info("GEOLAB_PREPARATION_WORKERS regional_active={} regional_queued={} regional_completed={} snapshot_active={} snapshot_queued={} snapshot_pending={} snapshot_peak_pending={} snapshot_submitted={} snapshot_joined={} snapshot_completed={} snapshot_failed={} snapshot_rejected={} snapshot_queue_wait_ms={} snapshot_max_queue_wait_ms={} snapshot_work_ms={} counters=cumulative active_includes_completion_callbacks=true acceptance=false",
                        regionWorkers.active(), regionWorkers.queued(), regionWorkers.completed(),
                        snapshots.active(), snapshots.queued(), snapshots.pending(), snapshots.peakPending(),
                        snapshots.submitted(), snapshots.joined(), snapshots.completed(), snapshots.failed(), snapshots.rejected(),
                        snapshots.queueWaitNanos() / 1e6, snapshots.maximumQueueWaitNanos() / 1e6, snapshots.workNanos() / 1e6);
                try {
                    var densities = ScientificChunkMapRuntimeBinder.findDensities(entry.getKey().getChunkSource().randomState());
                    if (!densities.isEmpty() && densities.getFirst().generationRevision() == ScientificGenerationBridge.GENERATION_REVISION) {
                        var regions = densities.getFirst().requireScientificPublication().regionCacheMetrics();
                        GeoLab.LOGGER.info("GEOLAB_REGION_CACHE active={} entries={} retained_bytes={} budget_bytes={} loads={} completed={} failed={} hits={} joins={} oversized={} evictions={} rejected={} last_weight_bytes={} maximum_weight_bytes={} counters=cumulative repeated_key_loads_unproven=true acceptance=false",
                                regions.active(), regions.retainedEntries(), regions.retainedBytes(), regions.budgetBytes(),
                                regions.loads(), regions.completed(), regions.failed(), regions.hits(), regions.joins(), regions.oversized(),
                                regions.evictions(), regions.rejected(), regions.lastWeightBytes(), regions.maximumWeightBytes());
                    }
                } catch (RuntimeException unavailable) {
                    // A lifecycle transition may revoke observation; diagnostics cannot authorize or block generation.
                    GeoLab.LOGGER.info("GEOLAB_REGION_CACHE unavailable=true lifecycle_transition_possible=true acceptance=false");
                }
                for (var stage : ChunkGenerationMetrics.Stage.values()) {
                    int i = stage.ordinal();
                    if (window.stageCount()[i] != 0)
                        GeoLab.LOGGER.info("GEOLAB_CHUNK_STAGE stage={} completed={} total_ms={} mean_ms={} includes_wait=true",
                                stage, window.stageCount()[i], window.stageNanos()[i] / 1_000_000.0,
                                window.stageNanos()[i] / 1_000_000.0 / window.stageCount()[i]);
                }
            }
        }
    }
    public static synchronized void onStopped(ServerStoppedEvent event) {
        LEVELS.keySet().removeIf(level -> level.getServer() == event.getServer());
        ScientificServerStallWatchdog.close();
    }
}
