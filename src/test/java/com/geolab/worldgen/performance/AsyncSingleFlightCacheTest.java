package com.geolab.worldgen.performance;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Async submission, cancellation isolation, rejection and queued epoch regression. */
public final class AsyncSingleFlightCacheTest {
    private static int checks;
    public static void main(String[] args) throws Exception {
        sharedReaders();
        queuedInvalidation();
        rejectionAndRecursion();
        downstreamLoadOutsideScope();
        invalidationCallbacksOutsideMonitor();
        readOnlyAvailability();
        wrappedExecutorRejectionCanRetry();
        System.out.println("ASYNC_SINGLE_FLIGHT_CACHE_OK checks=" + checks);
    }

    private static void sharedReaders() throws Exception {
        var cache = new ByteBudgetSingleFlightCache<String, String>(8, 2, true, String::length);
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var calls = new AtomicInteger();
        try (var workers = Executors.newSingleThreadExecutor(); var reader = Executors.newSingleThreadExecutor()) {
            var first = cache.getAsync("key", cache.generation(), () -> {
                calls.incrementAndGet(); entered.countDown(); await(release); return "value";
            }, workers);
            check(entered.await(5, TimeUnit.SECONDS), "loader running independently of submitter");
            var second = cache.getAsync("key", cache.generation(), () -> "wrong", workers);
            var sync = reader.submit(() -> cache.get("key", () -> "wrong"));
            check(!first.isDone() && !second.isDone(), "submission returned before loader completion");
            check(first.cancel(false), "one reader can cancel");
            release.countDown();
            check(second.get(5, TimeUnit.SECONDS).equals("value"), "other async reader survived cancellation");
            check(sync.get(5, TimeUnit.SECONDS).equals("value"), "sync reader shares async leader");
            check(calls.get() == 1 && cache.retainedBytes() == 5, "one preparation and exact retained weight");
            check(cache.getAsync("key", cache.generation(), () -> "wrong", workers).join().equals("value"), "ready async hit");
        } finally { release.countDown(); }
    }

    private static void queuedInvalidation() throws Exception {
        var cache = new ByteBudgetSingleFlightCache<String, String>(8, 2, true, String::length);
        var queue = new java.util.ArrayList<Runnable>();
        var calls = new AtomicInteger();
        long oldGeneration = cache.generation();
        var stale = cache.getAsync("key", oldGeneration, () -> { calls.incrementAndGet(); return "old"; }, queue::add);
        check(cache.activePreparations() == 1, "queued task consumes a work slot");
        cache.invalidateAll();
        failed(stale, "invalidated");
        check(cache.activePreparations() == 1, "revoked queued task retains slot until it exits");
        var current = cache.getAsync("key", cache.generation(), () -> "new", queue::add);
        queue.getFirst().run();
        check(calls.get() == 0, "revoked queued task never starts expensive loader");
        check(cache.activePreparations() == 1, "old cleanup does not remove replacement");
        queue.getLast().run();
        check(current.join().equals("new") && cache.activePreparations() == 0, "replacement finishes with no leaked slot");
        failed(cache.getAsync("key", oldGeneration, () -> "wrong", Runnable::run), "invalidated");
    }

    private static void rejectionAndRecursion() {
        var cache = new ByteBudgetSingleFlightCache<String, String>(8, 2, true, String::length);
        failed(cache.getAsync("key", cache.generation(), () -> "wrong", task -> {
            throw new RejectedExecutionException("bounded queue full");
        }), "bounded queue");
        check(cache.activePreparations() == 0, "executor rejection releases admission");
        check(cache.getAsync("key", cache.generation(), () -> "ok", Runnable::run).join().equals("ok"), "rejection is not cached as scientific failure");
        var nested = new ByteBudgetSingleFlightCache<String, String>(8, 2, false, String::length);
        cache.get("outer", () -> {
            failed(nested.getAsync("inner", nested.generation(), () -> "bad", Runnable::run), "Recursive");
            return "x";
        });
        failed(nested.getAsync("failure", nested.generation(), () -> { throw new IllegalStateException("scientific rejection"); }, Runnable::run), "scientific rejection");
        check(nested.activePreparations() == 0, "failed loader releases slot");
        var oversized = new ByteBudgetSingleFlightCache<String, String>(1, 1, false, String::length);
        check(oversized.getAsync("large", oversized.generation(), () -> "large", Runnable::run).join().equals("large")
                && oversized.size() == 0, "oversized result delivered but not retained");
    }

    private static void failed(CompletableFuture<?> future, String message) {
        try { future.join(); throw new AssertionError("Expected failure: " + message); }
        catch (java.util.concurrent.CompletionException failure) {
            check(failure.getCause().getMessage().contains(message), "correct async failure: " + message);
        }
    }
    private static void downstreamLoadOutsideScope() {
        var first = new ByteBudgetSingleFlightCache<String, String>(8, 1, false, String::length);
        var next = new ByteBudgetSingleFlightCache<String, String>(8, 1, false, String::length);
        var queue = new java.util.ArrayList<Runnable>();
        var result = first.getAsync("region", first.generation(), () -> "region", queue::add)
                .thenApply(region -> {
                    check(!Thread.holdsLock(first) && first.activePreparations() == 0, "continuation runs outside monitor/work slot");
                    return next.get("snapshot", () -> "ok");
                });
        queue.getFirst().run();
        check(result.join().equals("ok"), "downstream snapshot cache is not a recursive loader");
    }
    private static void invalidationCallbacksOutsideMonitor() {
        var cache = new ByteBudgetSingleFlightCache<String, String>(8, 2, false, String::length);
        var queue = new java.util.ArrayList<Runnable>();
        var first = cache.getAsync("key", cache.generation(), () -> "old", queue::add);
        var recovery = first.handle((value, failure) -> {
            check(failure != null && !Thread.holdsLock(cache), "revocation notification outside monitor");
            return cache.getAsync("key", cache.generation(), () -> "new", queue::add);
        }).thenCompose(future -> future);
        cache.invalidateAll();
        queue.getFirst().run();
        queue.getLast().run();
        check(recovery.join().equals("new") && cache.activePreparations() == 0,
                "revocation callbacks cannot corrupt in-flight iteration or replacement");
    }
    private static void readOnlyAvailability() {
        var cache = new ByteBudgetSingleFlightCache<String, String>(8, 1, true, String::length);
        var queue = new java.util.ArrayList<Runnable>();
        long generation = cache.generation();
        check(cache.getIfReady("key", generation).isEmpty() && cache.activePreparations() == 0,
                "missing read-only entry does not initiate preparation");
        var pending = cache.getAsync("key", generation, () -> "ready", queue::add);
        check(cache.getIfReady("key", generation).isEmpty() && cache.metrics().joins() == 0,
                "read-only entry does not join an in-flight preparation");
        queue.getFirst().run();
        check(cache.getIfReady("key", generation).orElseThrow().equals(pending.join()),
                "read-only entry exposes committed value");
        cache.invalidateAll();
        check(cache.getIfReady("key", cache.generation()).isEmpty(), "invalidation removes READY availability");
        try { cache.getIfReady("key", generation); throw new AssertionError("stale read generation accepted"); }
        catch (ByteBudgetSingleFlightCache.InvalidatedPreparationException expected) { checks++; }
        failed(cache.getAsync("failed", cache.generation(), () -> {
            throw new IllegalStateException("scientific failure");
        }, Runnable::run), "scientific failure");
        try { cache.getIfReady("failed", cache.generation()); throw new AssertionError("failure disguised as PENDING"); }
        catch (IllegalStateException expected) {
            check(expected.getMessage().contains("scientific failure"), "read-only entry preserves scientific rejection");
        }
    }
    private static void wrappedExecutorRejectionCanRetry() {
        var cache = new ByteBudgetSingleFlightCache<String, String>(8, 1, true, String::length);
        failed(cache.getAsync("key", cache.generation(), () -> {
            throw new IllegalStateException("regional preparation blocked",
                    new RejectedExecutionException("temporary planning queue full"));
        }, Runnable::run), "regional preparation blocked");
        check(cache.getIfReady("key", cache.generation()).isEmpty(), "executor failure is PENDING for retry");
        check(cache.getAsync("key", cache.generation(), () -> "ready", Runnable::run).join().equals("ready"),
                "wrapped executor rejection is not retained as a scientific failure");
    }
    private static void await(CountDownLatch latch) {
        try { if (!latch.await(5, TimeUnit.SECONDS)) throw new AssertionError("fixture timeout"); }
        catch (InterruptedException failure) { Thread.currentThread().interrupt(); throw new AssertionError(failure); }
    }
    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
