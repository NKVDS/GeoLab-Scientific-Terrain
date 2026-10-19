package com.geolab.worldgen.performance;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import java.util.function.ToLongFunction;

/**
 * Bounded retained-weight LRU; loaders run on callers, outside the cache monitor.
 * A flight may commit only while it still owns its key in the current generation.
 * Invalidation rejects its waiting readers immediately, but cannot interrupt arbitrary
 * caller loaders: revoked loaders keep their work slot until they actually exit.
 * Successful delivery linearizes at commit; invalidation cannot recall an already
 * delivered object. Consumers must independently enforce any live approval authority.
 */
public final class ByteBudgetSingleFlightCache<K, V> {
    public record Metrics(int active, int retainedEntries, long retainedBytes, long budgetBytes,
            long loads, long completed, long failed, long hits, long joins, long oversized,
            long evictions, long rejected, long lastWeightBytes, long maximumWeightBytes) {}
    private record Entry<V>(V value, long bytes) {}
    private static final class Flight<V> {
        final long generation;
        final CompletableFuture<V> future = new CompletableFuture<>();
        InvalidatedPreparationException revoked;
        Flight(long generation) { this.generation = generation; }
    }
    public static final class InvalidatedPreparationException extends IllegalStateException {
        private InvalidatedPreparationException() { super("Cache preparation invalidated before delivery"); }
    }
    private static final ThreadLocal<Integer> LOADING = ThreadLocal.withInitial(() -> 0);
    private final long byteBudget;
    private final int maximumFlights;
    private final boolean retainFailures;
    private final ToLongFunction<V> weight;
    private final Map<K, Entry<V>> ready = new LinkedHashMap<>(16, .75f, true);
    private final Map<K, Flight<V>> flights = new LinkedHashMap<>();
    private final Map<K, RuntimeException> failures = new LinkedHashMap<>(16, .75f, true);
    private long retainedBytes;
    private long generation;
    private int activePreparations;
    private int waitingReaders;
    private long loads, completed, failed, hits, joins, oversized, evictions, rejected;
    private long lastWeightBytes, maximumWeightBytes;

    public ByteBudgetSingleFlightCache(long byteBudget, int maximumFlights,
            boolean retainFailures, ToLongFunction<V> weight) {
        if (byteBudget < 1 || maximumFlights < 1 || weight == null)
            throw new IllegalArgumentException("Invalid cache budget");
        this.byteBudget = byteBudget; this.maximumFlights = maximumFlights;
        this.retainFailures = retainFailures; this.weight = weight;
    }

    public V get(K key, Supplier<V> loader) {
        return get(key, null, loader);
    }

    /** Reject callers bound before invalidateAll(), even if a newer ready entry exists. */
    public V get(K key, long expectedGeneration, Supplier<V> loader) {
        return get(key, Long.valueOf(expectedGeneration), loader);
    }

    /** Read only a committed entry. A miss never starts or waits for preparation. */
    public synchronized java.util.Optional<V> getIfReady(K key, long expectedGeneration) {
        if (key == null) throw new IllegalArgumentException("Missing cache key");
        if (expectedGeneration != generation) throw new InvalidatedPreparationException();
        Entry<V> hit = ready.get(key);
        if (hit != null) { hits++; return java.util.Optional.of(hit.value()); }
        RuntimeException failure = failures.get(key);
        if (failure != null) throw failure;
        return java.util.Optional.empty();
    }

    private V get(K key, Long expectedGeneration, Supplier<V> loader) {
        if (key == null || loader == null) throw new IllegalArgumentException("Missing cache key/loader");
        Flight<V> flight;
        boolean leader;
        synchronized (this) {
            if (expectedGeneration != null && expectedGeneration.longValue() != generation)
                throw new InvalidatedPreparationException();
            Entry<V> hit = ready.get(key);
            if (hit != null) { hits++; return hit.value(); }
            RuntimeException failure = failures.get(key);
            if (failure != null) throw failure;
            // Nested misses/joins are rejected, including cross-cache cycles. A loader
            // must prepare directly, never synchronously await another cache loader.
            if (LOADING.get() != 0) throw new IllegalStateException("Recursive cache preparation is forbidden");
            flight = flights.get(key);
            leader = flight == null;
            if (leader) {
                if (activePreparations >= maximumFlights) {
                    rejected++;
                    throw new IllegalStateException("Concurrent preparation budget exhausted");
                }
                flight = new Flight<>(generation);
                flights.put(key, flight);
                activePreparations++;
            } else { waitingReaders++; joins++; }
        }
        if (!leader) {
            try { return await(flight.future); }
            finally { synchronized (this) { waitingReaders--; } }
        }
        return load(key, flight, loader);
    }

    /** Shares synchronous flights without blocking the submitting thread. Returned
     * readers cannot cancel the shared leader, including queued preparations. */
    public CompletableFuture<V> getAsync(K key, long expectedGeneration, Supplier<V> loader, Executor executor) {
        if (key == null || loader == null || executor == null)
            throw new IllegalArgumentException("Missing asynchronous cache request");
        Flight<V> flight;
        synchronized (this) {
            if (expectedGeneration != generation)
                return CompletableFuture.failedFuture(new InvalidatedPreparationException());
            Entry<V> hit = ready.get(key);
            if (hit != null) { hits++; return CompletableFuture.completedFuture(hit.value()); }
            RuntimeException failure = failures.get(key);
            if (failure != null) return CompletableFuture.failedFuture(failure);
            if (LOADING.get() != 0)
                return CompletableFuture.failedFuture(new IllegalStateException("Recursive cache preparation is forbidden"));
            flight = flights.get(key);
            if (flight != null) { joins++; return flight.future.copy(); }
            if (activePreparations >= maximumFlights) {
                rejected++;
                return CompletableFuture.failedFuture(new IllegalStateException("Concurrent preparation budget exhausted"));
            }
            flight = new Flight<>(generation);
            flights.put(key, flight);
            activePreparations++;
        }
        Flight<V> selected = flight;
        try {
            executor.execute(() -> {
                try { load(key, selected, loader); }
                catch (RuntimeException | Error deliveredToReaders) { /* Already delivered by load. */ }
            });
        } catch (RuntimeException | Error rejection) {
            synchronized (this) {
                rejected++;
                selected.future.completeExceptionally(selected.revoked == null ? rejection : selected.revoked);
                flights.remove(key, selected);
                activePreparations--;
            }
        }
        return selected.future.copy();
    }

    private V load(K key, Flight<V> flight, Supplier<V> loader) {
        LOADING.set(LOADING.get() + 1);
        V value = null;
        Throwable rejectedLoad = null;
        try {
            synchronized (this) { requireCurrent(key, flight); loads++; }
            value = java.util.Objects.requireNonNull(loader.get(), "Null cache result");
            long bytes = weight.applyAsLong(value);
            if (bytes < 0) throw new IllegalStateException("Negative retained cache weight");
            synchronized (this) {
                requireCurrent(key, flight);
                lastWeightBytes = bytes;
                maximumWeightBytes = Math.max(maximumWeightBytes, bytes);
                if (bytes <= byteBudget) {
                    while (!ready.isEmpty() && retainedBytes > byteBudget - bytes) {
                        K eldest = ready.keySet().iterator().next();
                        retainedBytes -= ready.remove(eldest).bytes();
                        evictions++;
                    }
                    ready.put(key, new Entry<>(value, bytes));
                    retainedBytes += bytes;
                } else oversized++;
                completed++;
                flights.remove(key, flight);
            }
        } catch (Throwable failure) {
            synchronized (this) {
                failed++;
                // A revoked leader may finish with a value, exception, or Error. None
                // belongs to the new flight and none may poison its failure cache.
                if (flight.revoked != null) failure = flight.revoked;
                else if (retainFailures && failure instanceof RuntimeException rejected && !isExecutorRejection(failure)) {
                    failures.put(key, rejected);
                    while (failures.size() > 64) failures.remove(failures.keySet().iterator().next());
                }
                flights.remove(key, flight);
                rejectedLoad = failure;
            }
        } finally {
            synchronized (this) { activePreparations--; }
            LOADING.remove();
        }
        // Completion may run downstream loaders inline. Publish only after
        // releasing the monitor, work slot and recursive-loading context.
        if (rejectedLoad != null) {
            flight.future.completeExceptionally(rejectedLoad);
            if (rejectedLoad instanceof RuntimeException rejected) throw rejected;
            if (rejectedLoad instanceof Error error) throw error;
            throw new CompletionException(rejectedLoad);
        }
        flight.future.complete(value);
        return value;
    }

    private static boolean isExecutorRejection(Throwable failure) {
        var seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Throwable, Boolean>());
        for (Throwable cause = failure; cause != null && seen.add(cause); cause = cause.getCause())
            if (cause instanceof java.util.concurrent.RejectedExecutionException) return true;
        return false;
    }

    private void requireCurrent(K key, Flight<V> flight) {
        if (flight.revoked != null) throw flight.revoked;
        if (flight.generation != generation || flights.get(key) != flight)
            throw new InvalidatedPreparationException();
    }

    /** Evict one key and revoke its flight; other keys and the global generation survive. */
    public void invalidate(K key) {
        if (key == null) throw new IllegalArgumentException("Missing cache key");
        Flight<V> flight;
        synchronized (this) {
            Entry<V> removed = ready.remove(key);
            if (removed != null) retainedBytes -= removed.bytes();
            failures.remove(key);
            flight = flights.remove(key);
            if (flight != null) flight.revoked = new InvalidatedPreparationException();
        }
        if (flight != null) flight.future.completeExceptionally(flight.revoked);
    }

    /** Start a new generation; old loaders retain their slots until termination. */
    public void invalidateAll() {
        java.util.List<Flight<V>> revoked;
        synchronized (this) {
            generation = Math.addExact(generation, 1);
            ready.clear();
            retainedBytes = 0;
            failures.clear();
            revoked = java.util.List.copyOf(flights.values());
            for (var flight : revoked) flight.revoked = new InvalidatedPreparationException();
            flights.clear();
        }
        for (var flight : revoked) flight.future.completeExceptionally(flight.revoked);
    }

    private static <V> V await(CompletableFuture<V> future) {
        try { return future.join(); }
        catch (CompletionException failure) {
            if (failure.getCause() instanceof RuntimeException rejected) throw rejected;
            if (failure.getCause() instanceof Error error) throw error;
            throw failure;
        }
    }

    public synchronized long retainedBytes() { return retainedBytes; }
    public long byteBudget() { return byteBudget; }
    public synchronized int size() { return ready.size(); }
    public synchronized long generation() { return generation; }
    /** Includes revoked loaders still running; LRU eviction/invalidation never resets it. */
    public synchronized int activePreparations() { return activePreparations; }
    public synchronized Metrics metrics() {
        return new Metrics(activePreparations, ready.size(), retainedBytes, byteBudget, loads,
                completed, failed, hits, joins, oversized, evictions, rejected, lastWeightBytes, maximumWeightBytes);
    }
    /** Diagnostic rendezvous only, never an admission check. */
    synchronized int waitingReaders() { return waitingReaders; }
}
