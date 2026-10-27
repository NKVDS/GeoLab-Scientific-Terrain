package com.geolab.mixin;

import com.geolab.worldgen.height.ScientificChunkIoAccess;
import com.geolab.worldgen.height.TallWorldSpec;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Pinned 26.2 save/unload/flush paths share save(), before any snapshot copy. */
@Mixin(ChunkMap.class)
abstract class ScientificChunkIoMixin implements ScientificChunkIoAccess {
    @Unique private static final ResourceKey<DimensionType> geolab$scientificDimension = ResourceKey.create(
            Registries.DIMENSION_TYPE, Identifier.parse("geolab:scientific_tall_overworld"));
    @Shadow @Final private ServerLevel level;
    @Shadow @Final private AtomicInteger activeChunkWrites;
    @Unique private volatile int geolab$peakWrites;
    @Unique private volatile long geolab$saveWaits;
    @Unique private volatile long geolab$partialResumes;
    @Unique private final Object geolab$capacityLock = new Object();
    @Unique private CompletableFuture<Void> geolab$capacityChanged = new CompletableFuture<>();

    @Override public boolean geolab$boundedChunkIo() {
        return level != null && level.getMinY() == TallWorldSpec.MIN_Y
                && level.getHeight() == TallWorldSpec.HEIGHT
                && level.dimensionTypeRegistration().is(geolab$scientificDimension);
    }
    @Override public int geolab$activeChunkWrites() { return activeChunkWrites.get(); }
    @Override public int geolab$peakChunkWrites() { return geolab$peakWrites; }
    @Override public long geolab$saveBackpressureWaits() { return geolab$saveWaits; }
    @Override public long geolab$capacityResumesWithPendingWrites() { return geolab$partialResumes; }

    @Inject(method = "save", at = @At("HEAD"))
    private void geolab$awaitSnapshotCapacity(ChunkAccess chunk, CallbackInfoReturnable<Boolean> callback) {
        if (!geolab$boundedChunkIo() || !chunk.isUnsaved()) return;
        CompletableFuture<Void> capacity;
        synchronized (geolab$capacityLock) {
            if (activeChunkWrites.get() < MAX_ACTIVE_WRITES) return;
            capacity = geolab$capacityChanged;
        }
        geolab$saveWaits++;
        // Wait for one released slot, not a barrier behind every queued IO task.
        // Do not pump server tasks: a reentrant save could bypass this bound.
        while (true) {
            capacity.join();
            synchronized (geolab$capacityLock) {
                int active = activeChunkWrites.get();
                if (active < MAX_ACTIVE_WRITES) {
                    if (active > 0) geolab$partialResumes++;
                    return;
                }
                capacity = geolab$capacityChanged;
            }
        }
    }

    // Pinned 26.2 callback runs after the native decrement on both success and
    // handled write failure. Sharing the lock with the capacity check avoids a lost wakeup.
    @Inject(method = "lambda$save$0", at = @At("RETURN"), require = 1, expect = 1, allow = 1)
    private void geolab$releaseSnapshotCapacity(ChunkPos pos, Void ignored, Throwable failure,
            CallbackInfoReturnable<Object> callback) {
        if (!geolab$boundedChunkIo()) return;
        CompletableFuture<Void> released;
        synchronized (geolab$capacityLock) {
            released = geolab$capacityChanged;
            geolab$capacityChanged = new CompletableFuture<>();
        }
        released.complete(null);
    }

    @Inject(method = "save", at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/atomic/AtomicInteger;incrementAndGet()I", shift = At.Shift.AFTER))
    private void geolab$observeSnapshotPeak(ChunkAccess chunk, CallbackInfoReturnable<Boolean> callback) {
        if (geolab$boundedChunkIo()) geolab$peakWrites = Math.max(geolab$peakWrites, activeChunkWrites.get());
    }
}
