package com.geolab.worldgen.v5;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Bounded LRU with per-key single-flight construction outside the cache lock. */
final class S2BoundedPatchCache<K, V> {
    private static final int MAX_BUILDERS = 4;
    private final int limit;
    private final Semaphore buildSlots;
    private final Map<K, V> values;
    private final ConcurrentHashMap<K, CompletableFuture<V>> inFlight = new ConcurrentHashMap<>();

    S2BoundedPatchCache(int limit) {
        this(limit, Math.max(1, Math.min(MAX_BUILDERS, Runtime.getRuntime().availableProcessors())));
    }

    S2BoundedPatchCache(int limit, int maxConcurrentBuilds) {
        if (limit < 1) throw new IllegalArgumentException("Cache limit must be positive");
        if (maxConcurrentBuilds < 1) throw new IllegalArgumentException("Build limit must be positive");
        this.limit = limit;
        this.buildSlots = new Semaphore(Math.min(limit, maxConcurrentBuilds));
        this.values = new LinkedHashMap<>(limit, .75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<K, V> entry) {
                return size() > S2BoundedPatchCache.this.limit;
            }
        };
    }

    V get(K key, BooleanSupplier cancelled, Supplier<V> builder) {
        Objects.requireNonNull(key); Objects.requireNonNull(cancelled); Objects.requireNonNull(builder);
        check(cancelled);
        V cached = cached(key);
        if (cached != null) return cached;

        while (true) {
            CompletableFuture<V> active = inFlight.get(key);
            if (active != null) return await(active, cancelled);
            acquire(cancelled);
            cached = cached(key);
            if (cached != null) { buildSlots.release(); return cached; }
            var created = new CompletableFuture<V>();
            active = inFlight.putIfAbsent(key, created);
            if (active != null) {
                buildSlots.release();
                return await(active, cancelled);
            }
            try {
                cached = cached(key);
                if (cached != null) {
                    created.complete(cached);
                    return cached;
                }
                V ready = Objects.requireNonNull(builder.get());
                check(cancelled);
                synchronized (values) { values.put(key, ready); }
                created.complete(ready);
                return ready;
            } catch (Throwable failure) {
                created.completeExceptionally(failure);
                throw propagate(failure);
            } finally {
                inFlight.remove(key, created);
                buildSlots.release();
            }
        }
    }

    int cachedSize() { synchronized (values) { return values.size(); } }

    int maxConcurrentBuilds() { return buildSlots.availablePermits(); }

    List<V> cachedValues() { synchronized (values) { return List.copyOf(values.values()); } }

    private V cached(K key) { synchronized (values) { return values.get(key); } }

    private void acquire(BooleanSupplier cancelled) {
        while (true) {
            check(cancelled);
            try {
                if (buildSlots.tryAcquire(10, TimeUnit.MILLISECONDS)) return;
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new CancellationException("Interrupted while waiting for terrain patch capacity");
            }
        }
    }

    private static <V> V await(CompletableFuture<V> active, BooleanSupplier cancelled) {
        while (true) {
            check(cancelled);
            try {
                return active.get(10, TimeUnit.MILLISECONDS);
            } catch (TimeoutException ignored) {
                // Poll cancellation while sharing another worker's patch build.
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new CancellationException("Interrupted while waiting for terrain patch");
            } catch (ExecutionException failed) {
                throw propagate(failed.getCause());
            }
        }
    }

    private static void check(BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted())
            throw new CancellationException("Terrain patch construction cancelled");
    }

    private static RuntimeException propagate(Throwable failure) {
        if (failure instanceof RuntimeException runtime) return runtime;
        if (failure instanceof Error error) throw error;
        return new IllegalStateException("Terrain patch construction failed", failure);
    }
}
