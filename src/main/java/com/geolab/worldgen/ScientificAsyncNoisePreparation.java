package com.geolab.worldgen;

import com.geolab.worldgen.metre.ChunkColumnSnapshot;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.RandomState;

/** Transfers immutable read snapshots across the engine's asynchronous NOISE task. */
public final class ScientificAsyncNoisePreparation {
    private record Prepared(ScientificGenerationBridge bridge, List<ChunkColumnSnapshot> snapshots) {}
    private record PreparedChunk(ScientificGenerationBridge bridge, ChunkColumnSnapshot snapshot) {
        void requireLive(ScientificGenerationBridge expected) {
            if (bridge != expected) throw new IllegalStateException("Scientific chunk plan belongs to another publication");
            bridge.approvalFingerprint();
            snapshot.requireWorldOwner(bridge);
            snapshot.requireLive();
        }
    }
    private static final ConcurrentHashMap<ChunkAccess, Prepared> IN_FLIGHT = new ConcurrentHashMap<>();
    // Values retain evidence, never the ChunkAccess key. Completed FEATURES release
    // eagerly; discarded partial chunks can be reclaimed before reaching FEATURES.
    private static final java.util.Map<ChunkAccess, PreparedChunk> MATERIALS = new java.util.WeakHashMap<>();
    private ScientificAsyncNoisePreparation() {}

    public static CompletableFuture<ChunkAccess> fill(RandomState randomState, ChunkAccess chunk,
            Supplier<CompletableFuture<ChunkAccess>> engineFill) {
        var bridge = scientificBridge(randomState);
        if (bridge == null)
            return engineFill.get();
        var pos = chunk.getPos();
        // This continuation invokes the engine only after approval and the positive
        // interpolation halo are ready, before the engine acquires section palettes.
        return bridge.prepareNoiseSnapshots(pos.x(), pos.z()).thenCompose(snapshots -> {
            var prepared = new Prepared(bridge, snapshots);
            if (IN_FLIGHT.putIfAbsent(chunk, prepared) != null)
                throw new IllegalStateException("Duplicate scientific NOISE fill for one chunk");
            try {
                var filling = engineFill.get();
                return filling.whenComplete((ignored, failure) -> {
                    IN_FLIGHT.remove(chunk, prepared);
                    if (failure == null) {
                        var center = new PreparedChunk(bridge, snapshots.getFirst());
                        center.requireLive(bridge);
                        synchronized (MATERIALS) { MATERIALS.put(chunk, center); }
                    }
                });
            } catch (RuntimeException | Error failure) {
                IN_FLIGHT.remove(chunk, prepared);
                throw failure;
            }
        }).copy();
    }

    public static ChunkAccess doFill(ChunkAccess chunk, Supplier<ChunkAccess> fill) {
        var prepared = IN_FLIGHT.get(chunk);
        return prepared == null ? fill.get() : prepared.bridge().withNoiseSnapshots(prepared.snapshots(), fill);
    }

    /** Known-coordinate height/column queries prepare their exact engine interpolation halo. */
    public static <T> CompletableFuture<T> query(RandomState randomState, int blockX, int blockZ, Supplier<T> query) {
        java.util.Objects.requireNonNull(query, "density query");
        var bridge = scientificBridge(randomState);
        if (bridge == null) return CompletableFuture.completedFuture(query.get());
        return bridge.prepareNoiseSnapshots(Math.floorDiv(blockX, 16), Math.floorDiv(blockZ, 16))
                .thenApply(snapshots -> bridge.withNoiseSnapshots(snapshots, query)).copy();
    }

    /** Restored partial chunks prepare asynchronously; live NOISE transfers bypass regional LRU. */
    public static CompletableFuture<ChunkAccess> features(RandomState randomState, ChunkAccess chunk,
            Supplier<CompletableFuture<ChunkAccess>> engineFeatures) {
        var bridge = scientificBridge(randomState);
        if (bridge == null) return engineFeatures.get();
        PreparedChunk retained;
        synchronized (MATERIALS) { retained = MATERIALS.get(chunk); }
        var pos = chunk.getPos();
        var preparation = retained == null
                ? bridge.chunkSnapshotAsync(pos.x(), pos.z()).thenApply(snapshot -> new PreparedChunk(bridge, snapshot))
                : CompletableFuture.completedFuture(retained);
        return preparation.thenCompose(prepared -> {
            try {
                prepared.requireLive(bridge);
                synchronized (MATERIALS) { MATERIALS.put(chunk, prepared); }
                return engineFeatures.get().whenComplete((ignored, failure) -> releaseMaterials(chunk, prepared));
            } catch (RuntimeException | Error failure) {
                releaseMaterials(chunk, prepared);
                throw failure;
            }
        }).copy();
    }

    /** FEATURES consumes its exact NOISE owner even after regional cache eviction. */
    public static ChunkColumnSnapshot materialSnapshot(ScientificGenerationBridge bridge, ChunkAccess chunk) {
        PreparedChunk prepared;
        synchronized (MATERIALS) { prepared = MATERIALS.get(chunk); }
        if (prepared == null)
            throw new IllegalStateException("Scientific FEATURES queried without its prepared chunk plan");
        prepared.requireLive(bridge);
        var pos = chunk.getPos();
        if (!prepared.snapshot().contains(Math.toIntExact((long) pos.x() * 16), Math.toIntExact((long) pos.z() * 16)))
            throw new IllegalStateException("Scientific FEATURES plan belongs to another chunk");
        return prepared.snapshot();
    }

    private static void releaseMaterials(ChunkAccess chunk, PreparedChunk prepared) {
        synchronized (MATERIALS) { MATERIALS.remove(chunk, prepared); }
    }

    private static ScientificGenerationBridge scientificBridge(RandomState randomState) {
        var densities = ScientificChunkMapRuntimeBinder.findDensities(randomState);
        if (densities.isEmpty() || densities.getFirst().generationRevision() != ScientificGenerationBridge.GENERATION_REVISION)
            return null;
        var bridge = densities.getFirst().requireScientificPublication();
        for (var density : densities)
            if (density.generationRevision() != ScientificGenerationBridge.GENERATION_REVISION
                    || density.requireScientificPublication() != bridge)
                throw new IllegalStateException("Mixed scientific chunk publications");
        return bridge;
    }
}
