package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.height.ScientificChunkIoAccess;
import com.geolab.worldgen.v5.V5S1ChunkGenerator;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;

/** Real delayed IOWorker plus native flush in the disposable V5 world only. */
final class V5S1SavePressureProbe {
    record Result(int dirtyChunks, int peakSnapshots, long waits, long partialResumes,
            int activeAfterFlush, int editsVerified) {}

    private V5S1SavePressureProbe() {}

    static Result run(ServerLevel level, V5S1ChunkGenerator generator, boolean reopen) throws Exception {
        var map = level.getChunkSource().chunkMap;
        var access = (ScientificChunkIoAccess) map;
        var chunks = new ArrayList<LevelChunk>();
        var markers = new ArrayList<BlockPos>();
        for (int z = 20; z < 24; z++) for (int x = 20; x < 24; x++) {
            var chunk = level.getChunk(x, z);
            int ax = x * 16 + 5, az = z * 16 + 5;
            var marker = new BlockPos(ax, generator.column(ax, az).orElseThrow().highestOccupiedY() + 2, az);
            if (reopen && !level.getBlockState(marker).is(Blocks.GOLD_BLOCK))
                throw new AssertionError("Save-pressure edit lost after independent-JVM reopen at " + marker);
            markers.add(marker);
            chunks.add(chunk);
        }
        level.getChunkSource().save(true);
        map.synchronize(false).join();
        if (access.geolab$activeChunkWrites() != 0) throw new AssertionError("Initial flush did not drain writes");
        // Fresh edits must be persisted by the pressure flush, not the initial
        // drain, so independent-JVM reopening also detects dropped saves.
        if (!reopen) for (var marker : markers) level.setBlock(marker, Blocks.GOLD_BLOCK.defaultBlockState(), 3);
        for (var chunk : chunks) chunk.markUnsaved();

        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var exercised = new AtomicBoolean();
        long before = access.geolab$saveBackpressureWaits();
        long partialBefore = access.geolab$capacityResumesWithPendingWrites();
        // A deletion of a nonexistent isolated-fixture key delays the same
        // native worker without manufacturing any chunk snapshot or save data.
        var gate = map.write(new ChunkPos(1024, 1024), () -> {
            entered.countDown();
            try {
                if (!release.await(5, TimeUnit.SECONDS)) throw new AssertionError("IO test gate deadline");
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(interrupted);
            }
            return (CompoundTag) null;
        });
        Thread monitor = null;
        try {
            if (!entered.await(2, TimeUnit.SECONDS)) throw new AssertionError("Native IOWorker gate not entered");
            monitor = Thread.ofPlatform().daemon().name("v5-save-pressure-release").start(() -> {
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(4);
                while (System.nanoTime() < deadline) {
                    if (access.geolab$saveBackpressureWaits() > before) {
                        exercised.set(access.geolab$activeChunkWrites() == ScientificChunkIoAccess.MAX_ACTIVE_WRITES);
                        break;
                    }
                    LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(1));
                }
                release.countDown();
            });
            level.getChunkSource().save(true);
        } finally {
            release.countDown();
            if (monitor != null) monitor.join(5000);
            gate.join();
        }
        long partialResumes = access.geolab$capacityResumesWithPendingWrites() - partialBefore;
        if (!exercised.get() || partialResumes < 1 || access.geolab$activeChunkWrites() != 0
                || access.geolab$peakChunkWrites() != ScientificChunkIoAccess.MAX_ACTIVE_WRITES
                || chunks.stream().anyMatch(LevelChunk::isUnsaved))
            throw new AssertionError("Native save pressure failed: exercised=" + exercised
                    + " active=" + access.geolab$activeChunkWrites() + " peak=" + access.geolab$peakChunkWrites()
                    + " partial_resumes=" + partialResumes);
        GeoLab.LOGGER.info("V5_SAVE_PRESSURE_OK reopen={} dirty_chunks=16 peak_snapshots={} waits={} partial_resumes={} active_after_flush=0 edits_verified={} actual_io_worker=true native_flush=true client=false",
                reopen, access.geolab$peakChunkWrites(), access.geolab$saveBackpressureWaits() - before,
                partialResumes, reopen ? 16 : 0);
        return new Result(chunks.size(), access.geolab$peakChunkWrites(),
                access.geolab$saveBackpressureWaits() - before, partialResumes,
                access.geolab$activeChunkWrites(), reopen ? markers.size() : 0);
    }
}
