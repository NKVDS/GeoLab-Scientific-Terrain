package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.height.ScientificChunkIoAccess;
import com.geolab.worldgen.v5.V5S1ChunkGenerator;
import java.lang.management.ManagementFactory;
import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.concurrent.TimeUnit;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;

/** Bounded native save/unload diagnostic; no player, renderer or artificial unload tick. */
final class V5S1ExplorationProbe {
    private static final int BATCHES = 8;
    private static final int PER_BATCH = 8;
    private enum Phase { BASELINE, VISIT, DRAIN, SAMPLE, DONE }

    private final boolean reopen;
    private final boolean streaming;
    private final long started = System.nanoTime();
    private final ArrayList<WeakReference<LevelChunk>> chunks = new ArrayList<>();
    private final StringBuilder samples = new StringBuilder(
            "batch\ttargets\tvisit_ms\tflush_ms\tunload_ticks\tvisible_holders\tpeak_visible_holders\tweak_references_alive\theap_used_bytes\tactive_writes\tloaded_targets\tgc_requested\n");
    private Phase phase = Phase.BASELINE;
    private int ticks, batch, phaseTicks, stableTicks, lastHolders = -1;
    private int baselineHolders, peakHolders, baselineTicks, maxUnloadTicks, editsVerified;
    private long baselineHeap, finalHeap, visitMillis, flushMillis;
    private long peakSampledHeap, maxVisitMillis;
    private int batchFlushes, gcRequests;

    V5S1ExplorationProbe(boolean reopen, boolean streaming) {
        this.reopen = reopen;
        this.streaming = streaming;
    }

    boolean tick(ServerLevel level) {
        if (++ticks > 2400 || System.nanoTime() - started > TimeUnit.SECONDS.toNanos(150))
            throw new IllegalStateException("Exploration diagnostic deadline: phase=" + phase + " batch=" + batch);
        var source = level.getChunkSource();
        peakHolders = Math.max(peakHolders, source.getLoadedChunksCount());
        peakSampledHeap = Math.max(peakSampledHeap, usedHeap());
        var io = (ScientificChunkIoAccess) source.chunkMap;
        if (io.geolab$activeChunkWrites() > ScientificChunkIoAccess.MAX_ACTIVE_WRITES
                || io.geolab$peakChunkWrites() > ScientificChunkIoAccess.MAX_ACTIVE_WRITES)
            throw new IllegalStateException("Exploration exceeded the native snapshot bound");
        switch (phase) {
            case BASELINE -> {
                if (phaseTicks++ == 0) source.save(true);
                int holders = source.getLoadedChunksCount();
                stableTicks = holders == lastHolders ? stableTicks + 1 : 0;
                lastHolders = holders;
                if (phaseTicks >= 20 && stableTicks >= 5) {
                    baselineHolders = holders;
                    baselineTicks = phaseTicks;
                    source.chunkMap.synchronize(false).join();
                    baselineHeap = usedHeap();
                    phase = Phase.VISIT;
                    phaseTicks = 0;
                    stableTicks = 0;
                }
            }
            case VISIT -> {
                long before = System.nanoTime();
                visitBatch(level);
                visitMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - before);
                maxVisitMillis = Math.max(maxVisitMillis, visitMillis);
                if (streaming) {
                    // Keep visiting without a per-batch flush, IO join or GC request.
                    flushMillis = 0;
                    phase = Phase.SAMPLE;
                    stableTicks = 0;
                } else {
                    before = System.nanoTime();
                    source.save(true);
                    source.chunkMap.synchronize(false).join();
                    batchFlushes++;
                    flushMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - before);
                    phase = Phase.DRAIN;
                }
                phaseTicks = 0;
            }
            case DRAIN -> {
                phaseTicks++;
                stableTicks = loadedTargets(level) == 0 && (!streaming || io.geolab$activeChunkWrites() == 0)
                        ? stableTicks + 1 : 0;
                if (stableTicks >= 5) {
                    maxUnloadTicks = Math.max(maxUnloadTicks, phaseTicks);
                    if (streaming) {
                        finalHeap = usedHeap();
                        complete(level);
                    } else {
                        source.chunkMap.synchronize(false).join();
                        // Advisory only: collection/heap measurements are recorded, not pass thresholds.
                        System.gc();
                        gcRequests++;
                        phase = Phase.SAMPLE;
                    }
                    stableTicks = 0;
                }
            }
            case SAMPLE -> {
                if (++stableTicks < (streaming ? 2 : 5)) return false;
                int loaded = loadedTargets(level);
                int writes = io.geolab$activeChunkWrites();
                if (!streaming && (loaded != 0 || writes != 0))
                    throw new IllegalStateException("Exploration targets or saves remained active after drain");
                finalHeap = usedHeap();
                int alive = aliveReferences();
                samples.append(batch + 1).append('\t').append(chunks.size()).append('\t')
                        .append(visitMillis).append('\t').append(flushMillis).append('\t').append(phaseTicks)
                        .append('\t').append(source.getLoadedChunksCount()).append('\t').append(peakHolders)
                        .append('\t').append(alive).append('\t').append(finalHeap).append('\t').append(writes)
                        .append('\t').append(loaded).append('\t').append(!streaming).append('\n');
                GeoLab.LOGGER.info("V5_EXPLORATION_BATCH reopen={} batch={} targets={} weak_alive={} visible_holders={} heap_used_bytes={} visit_ms={} flush_ms={} streaming={} loaded_targets={} active_writes={} gc_requested={} native_ticks=true client=false",
                        reopen, batch + 1, chunks.size(), alive, source.getLoadedChunksCount(), finalHeap,
                        visitMillis, flushMillis, streaming, loaded, writes, !streaming);
                if (++batch == BATCHES) {
                    if (streaming) {
                        phase = Phase.DRAIN;
                        phaseTicks = 0;
                        stableTicks = 0;
                    } else complete(level);
                } else {
                    phase = Phase.VISIT;
                    phaseTicks = 0;
                    stableTicks = 0;
                }
            }
            case DONE -> { return true; }
        }
        return phase == Phase.DONE;
    }

    private void complete(ServerLevel level) {
        var io = (ScientificChunkIoAccess) level.getChunkSource().chunkMap;
        if (loadedTargets(level) != 0 || io.geolab$activeChunkWrites() != 0)
            throw new IllegalStateException("Exploration completed before native unload/save drain");
        phase = Phase.DONE;
        GeoLab.LOGGER.info("V5_EXPLORATION_OK reopen={} batches={} targets={} edits_verified={} weak_collected={} max_unload_ticks={} peak_visible_holders={} streaming={} batch_flushes={} gc_requests={} peak_sampled_heap_bytes={} max_visit_ms={} client=false",
                reopen, BATCHES, chunks.size(), editsVerified, chunks.size() - aliveReferences(),
                maxUnloadTicks, peakHolders, streaming, batchFlushes, gcRequests, peakSampledHeap, maxVisitMillis);
    }

    private void visitBatch(ServerLevel level) {
        var generator = (V5S1ChunkGenerator) level.getChunkSource().getGenerator();
        for (int i = batch * PER_BATCH; i < (batch + 1) * PER_BATCH; i++) {
            var pos = target(i);
            var chunk = level.getChunk(pos.x(), pos.z());
            int x = pos.getMinBlockX() + 4, z = pos.getMinBlockZ() + 4;
            var marker = new BlockPos(x, generator.column(x, z).orElseThrow().highestOccupiedY() + 5, z);
            if (reopen) {
                if (!chunk.getBlockState(marker).is(Blocks.EMERALD_BLOCK))
                    throw new IllegalStateException("Exploration edit lost on independent reopen: " + marker);
                editsVerified++;
            } else {
                if (!chunk.getBlockState(marker).isAir()
                        || !level.setBlock(marker, Blocks.EMERALD_BLOCK.defaultBlockState(), 3))
                    throw new IllegalStateException("Exploration marker could not be written: " + marker);
            }
            chunks.add(new WeakReference<>(chunk));
            peakHolders = Math.max(peakHolders, level.getChunkSource().getLoadedChunksCount());
        }
    }

    private static ChunkPos target(int index) {
        int group = index / PER_BATCH, local = index % PER_BATCH;
        return new ChunkPos(256 + group * 64 + local % 4, 256 + local / 4);
    }

    private int loadedTargets(ServerLevel level) {
        int loaded = 0;
        for (int i = 0; i < chunks.size(); i++) {
            var pos = target(i);
            if (level.getChunkSource().getChunkNow(pos.x(), pos.z()) != null) loaded++;
        }
        return loaded;
    }

    private int aliveReferences() {
        int alive = 0;
        for (var reference : chunks) if (reference.get() != null) alive++;
        return alive;
    }

    private static long usedHeap() { return ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed(); }

    String receipt(Path root) throws Exception {
        if (phase != Phase.DONE || chunks.size() != BATCHES * PER_BATCH
                || editsVerified != (reopen ? BATCHES * PER_BATCH : 0))
            throw new IllegalStateException("Exploration diagnostic did not complete");
        Files.writeString(root.resolve(reopen ? "exploration-reopen.tsv" : "exploration-fresh.tsv"),
                samples, StandardOpenOption.CREATE_NEW);
        return "\nexploration=true\nexploration_streaming=" + streaming
                + "\nexploration_batch_flushes=" + batchFlushes + "\nexploration_gc_requests=" + gcRequests
                + "\nexploration_batches=" + batch
                + "\nexploration_targets=" + chunks.size() + "\nexploration_loaded_after_drain=0"
                + "\nexploration_edits_verified=" + editsVerified
                + "\nexploration_weak_collected=" + (chunks.size() - aliveReferences())
                + "\nexploration_baseline_visible_holders=" + baselineHolders
                + "\nexploration_peak_visible_holders=" + peakHolders
                + "\nexploration_baseline_ticks=" + baselineTicks
                + "\nexploration_max_unload_ticks=" + maxUnloadTicks
                + "\nexploration_baseline_heap_bytes_without_gc=" + baselineHeap
                + "\nexploration_final_heap_used_bytes=" + finalHeap
                + "\nexploration_peak_sampled_heap_bytes=" + peakSampledHeap
                + "\nexploration_max_visit_ms=" + maxVisitMillis
                + "\nexploration_elapsed_ms=" + TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
    }
}
