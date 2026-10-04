package com.geolab.worldgen.performance;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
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

    private V get(K key, Long expectedGeneration, Supplier<V> loader) {
        if (key == null || loader == null) throw new IllegalArgumentException("Missing cache key/loader");
        Flight<V> flight;
        boolean leader;
        synchronized (this) {
            if (expectedGeneration != null && expectedGeneration.longValue() != generation)
                throw new InvalidatedPreparationException();
            Entry<V> hit = ready.get(key);
            if (hit != null) return hit.value();
            RuntimeException failure = failures.get(key);
            if (failure != null) throw failure;
            // Nested misses/joins are rejected, including cross-cache cycles. A loader
            // must prepare directly, never synchronously await another cache loader.
            if (LOADING.get() != 0) throw new IllegalStateException("Recursive cache preparation is forbidden");
            flight = flights.get(key);
            leader = flight == null;
            if (leader) {
                if (activePreparations >= maximumFlights)
                    throw new IllegalStateException("Concurrent preparation budget exhausted");
                flight = new Flight<>(generation);
                flights.put(key, flight);
                activePreparations++;
            } else waitingReaders++;
        }
        if (!leader) {
            try { return await(flight.future); }
            finally { synchronized (this) { waitingReaders--; } }
        }
        LOADING.set(LOADING.get() + 1);
        try {
            V value = java.util.Objects.requireNonNull(loader.get(), "Null cache result");
            long bytes = weight.applyAsLong(value);
            if (bytes < 0) throw new IllegalStateException("Negative retained cache weight");
            synchronized (this) {
                requireCurrent(key, flight);
                if (bytes <= byteBudget) {
                    while (!ready.isEmpty() && retainedBytes > byteBudget - bytes) {
                        K eldest = ready.keySet().iterator().next();
                        retainedBytes -= ready.remove(eldest).bytes();
                    }
                    ready.put(key, new Entry<>(value, bytes));
                    retainedBytes += bytes;
                }
                flight.future.complete(value);
                flights.remove(key, flight);
            }
            return value;
        } catch (Throwable failure) {
            synchronized (this) {
                // A revoked leader may finish with a value, exception, or Error. None
                // belongs to the new flight and none may poison its failure cache.
                if (flight.revoked != null) failure = flight.revoked;
                else if (retainFailures && failure instanceof RuntimeException rejected) {
                    failures.put(key, rejected);
                    while (failures.size() > 64) failures.remove(failures.keySet().iterator().next());
                }
                flight.future.completeExceptionally(failure);
                flights.remove(key, flight);
            }
            if (failure instanceof RuntimeException rejected) throw rejected;
            if (failure instanceof Error error) throw error;
            throw new CompletionException(failure);
        } finally {
            synchronized (this) { activePreparations--; }
            LOADING.remove();
        }
    }

    private void requireCurrent(K key, Flight<V> flight) {
        if (flight.revoked != null) throw flight.revoked;
        if (flight.generation != generation || flights.get(key) != flight)
            throw new InvalidatedPreparationException();
    }

    /** Evict one key and revoke its flight; other keys and the global generation survive. */
    public synchronized void invalidate(K key) {
        if (key == null) throw new IllegalArgumentException("Missing cache key");
        Entry<V> removed = ready.remove(key);
        if (removed != null) retainedBytes -= removed.bytes();
        failures.remove(key);
        Flight<V> flight = flights.remove(key);
        if (flight != null) revoke(flight);
    }

    /** Start a new generation; old loaders retain their slots until termination. */
    public synchronized void invalidateAll() {
        generation = Math.addExact(generation, 1);
        ready.clear();
        retainedBytes = 0;
        failures.clear();
        for (Flight<V> flight : flights.values()) revoke(flight);
        flights.clear();
    }

    private static <V> void revoke(Flight<V> flight) {
        flight.revoked = new InvalidatedPreparationException();
        flight.future.completeExceptionally(flight.revoked);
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
    /** Diagnostic rendezvous only, never an admission check. */
    synchronized int waitingReaders() { return waitingReaders; }
}
