package com.geolab.worldgen.performance;

import java.util.HashMap;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** Bounded lightweight requests; column construction never runs on a submitting thread. */
public final class SnapshotPreparationExecutor<K, V> {
    public record Metrics(int active, int queued, int pending, int peakPending, long submitted,
            long joined, long completed, long failed, long rejected, long queueWaitNanos,
            long maximumQueueWaitNanos, long workNanos) {}

    private final HashMap<K, CompletableFuture<V>> pending = new HashMap<>();
    private final ThreadPoolExecutor workers;
    private int active, peakPending;
    private long submitted, joined, completed, failed, rejected, queueWaitNanos, maximumQueueWaitNanos, workNanos;

    public SnapshotPreparationExecutor(int workerCount, int queueCapacity) {
        if (workerCount < 1 || queueCapacity < 1) throw new IllegalArgumentException("Positive snapshot capacity required");
        workers = new ThreadPoolExecutor(workerCount, workerCount, 30, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(queueCapacity), task -> {
                    var thread = new Thread(task, "GeoLab snapshot preparation");
                    thread.setDaemon(true);
                    return thread;
                }, new ThreadPoolExecutor.AbortPolicy());
        workers.allowCoreThreadTimeOut(true);
    }

    public CompletableFuture<V> submit(K key, Supplier<V> work) {
        java.util.Objects.requireNonNull(key);
        java.util.Objects.requireNonNull(work);
        synchronized (this) {
            var existing = pending.get(key);
            if (existing != null) {
                joined++;
                return existing.copy();
            }
            var leader = new CompletableFuture<V>();
            long queuedAt = System.nanoTime();
            pending.put(key, leader);
            try {
                workers.execute(() -> run(key, leader, work, queuedAt));
                submitted++;
                peakPending = Math.max(peakPending, pending.size());
            } catch (RejectedExecutionException overload) {
                pending.remove(key, leader);
                rejected++;
                // No caller-runs, retry loop, AIR result, or sticky failed entry.
                leader.completeExceptionally(overload);
            }
            return leader.copy();
        }
    }

    private void run(K key, CompletableFuture<V> leader, Supplier<V> work, long queuedAt) {
        long started = System.nanoTime();
        synchronized (this) {
            active++;
            long wait = started - queuedAt;
            queueWaitNanos += wait;
            maximumQueueWaitNanos = Math.max(maximumQueueWaitNanos, wait);
        }
        V value = null;
        Throwable failure = null;
        try { value = java.util.Objects.requireNonNull(work.get(), "Null snapshot result"); }
        catch (Throwable rejectedWork) { failure = rejectedWork; }
        synchronized (this) {
            pending.remove(key, leader);
            workNanos += System.nanoTime() - started;
            if (failure == null) completed++;
            else failed++;
        }
        try {
            // Engine continuations may run here, but never occupy region/caller threads.
            if (failure == null) leader.complete(value);
            else leader.completeExceptionally(failure);
        } finally {
            synchronized (this) { active--; }
        }
    }

    public synchronized Metrics metrics() {
        return new Metrics(active, workers.getQueue().size(), pending.size(), peakPending,
                submitted, joined, completed, failed, rejected, queueWaitNanos, maximumQueueWaitNanos, workNanos);
    }

    /** Test/lifecycle close drains admitted requests; it never abandons queued futures. */
    public void shutdown() { workers.shutdown(); }
    public boolean awaitTermination(long timeout, TimeUnit unit) throws InterruptedException {
        return workers.awaitTermination(timeout, unit);
    }
}
