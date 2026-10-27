package com.geolab.worldgen.height;

/** Scoped tall-world IO bounds and per-ChunkMap diagnostic counters. */
public interface ScientificChunkIoAccess {
    int MAX_SEND_BATCH = 8;
    int MAX_ACTIVE_WRITES = 8;

    boolean geolab$boundedChunkIo();
    int geolab$activeChunkWrites();
    int geolab$peakChunkWrites();
    long geolab$saveBackpressureWaits();
    long geolab$capacityResumesWithPendingWrites();
}
