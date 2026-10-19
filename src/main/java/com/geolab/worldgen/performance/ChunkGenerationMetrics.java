package com.geolab.worldgen.performance;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;

/** Bounded fresh-NOISE lineage; FULL and send-ready are distinct from rendering. */
public final class ChunkGenerationMetrics {
    public enum Stage { NOISE, SURFACE, FEATURES, INITIALIZE_LIGHT, LIGHT, FULL }
    public record Window(double seconds, long freshFull, long freshReady, long failed, long untracked,
                         long[] stageCount, long[] stageNanos) {
        public double fullPerSecond() { return freshFull / seconds; }
        public double readyPerSecond() { return freshReady / seconds; }
    }
    private static final int CAPACITY = 8192;
    private final java.util.Map<Long, Boolean> generating = new ConcurrentHashMap<>();
    private final java.util.Map<Long, Boolean> awaitingReady = new ConcurrentHashMap<>();
    private final AtomicLongArray count = new AtomicLongArray(Stage.values().length);
    private final AtomicLongArray nanos = new AtomicLongArray(Stage.values().length);
    private final AtomicLong full = new AtomicLong(), ready = new AtomicLong(), failed = new AtomicLong(), untracked = new AtomicLong();

    public synchronized void beginFresh(long chunk) {
        if (generating.containsKey(chunk) || awaitingReady.containsKey(chunk)) return;
        if (generating.size() + awaitingReady.size() >= CAPACITY) { untracked.incrementAndGet(); return; }
        generating.put(chunk, Boolean.TRUE);
    }
    public void stageFinished(long chunk, Stage stage, long elapsedNanos, boolean success) {
        if (elapsedNanos < 0) throw new IllegalArgumentException("Negative stage duration");
        count.incrementAndGet(stage.ordinal());
        nanos.addAndGet(stage.ordinal(), elapsedNanos);
        if (!success) {
            generating.remove(chunk);
            awaitingReady.remove(chunk);
            failed.incrementAndGet();
        } else if (stage == Stage.FULL) {
            synchronized (this) {
                if (generating.remove(chunk) != null) {
                    awaitingReady.put(chunk, Boolean.TRUE);
                    full.incrementAndGet();
                }
            }
        }
    }
    public void readyToSend(long chunk) {
        if (awaitingReady.remove(chunk) != null) ready.incrementAndGet();
    }
    public Window drain(double seconds) {
        if (!Double.isFinite(seconds) || seconds <= 0) throw new IllegalArgumentException("Invalid measurement window");
        var counts = new long[Stage.values().length];
        var durations = new long[counts.length];
        for (int i = 0; i < counts.length; i++) { counts[i] = count.getAndSet(i, 0); durations[i] = nanos.getAndSet(i, 0); }
        return new Window(seconds, full.getAndSet(0), ready.getAndSet(0), failed.getAndSet(0), untracked.getAndSet(0), counts, durations);
    }
    public int pending() { return generating.size() + awaitingReady.size(); }
}
