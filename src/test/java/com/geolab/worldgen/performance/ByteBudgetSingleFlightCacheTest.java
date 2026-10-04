package com.geolab.worldgen.performance;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Plain-main concurrency and retained-budget regression. */
public final class ByteBudgetSingleFlightCacheTest {
    private static int assertions;

    public static void main(String[] args) throws Exception {
        evictionAndFailures();
        singleFlightAndIndependentLoaders();
        recursionAndFlightBudget();
        invalidateAllRejectsLeaderAndWaiters();
        keyInvalidationCannotRemoveReplacement();
        revokedFailuresCannotPoisonReplacement();
        invalidationAndEvictionPreserveWorkBudget();
        failureLifecycleAndGenerationBinding();
        System.out.println("BYTE_BUDGET_SINGLE_FLIGHT_OK assertions=" + assertions);
    }

    private static void evictionAndFailures() {
        var cache = new ByteBudgetSingleFlightCache<String, String>(10, 4, true, String::length);
        cache.get("a", () -> "1234");
        cache.get("b", () -> "5678");
        check(cache.get("a", () -> { throw new AssertionError("Unexpected reload"); }).equals("1234"), "LRU hit");
        cache.get("c", () -> "abcdef");
        check(cache.size() == 2 && cache.retainedBytes() == 10, "byte budget includes retained values");
        var reloads = new AtomicInteger();
        cache.get("b", () -> { reloads.incrementAndGet(); return "5678"; });
        check(reloads.get() == 1 && cache.retainedBytes() <= cache.byteBudget(), "least-recent entry was evicted");
        var large = new Object();
        var oversized = new ByteBudgetSingleFlightCache<String, Object>(1, 2, false, value -> 2);
        check(oversized.get("large", () -> large) == large && oversized.size() == 0,
                "oversized preparation is returned but not retained");
        var failure = new IllegalStateException("rejected preparation");
        var attempts = new AtomicInteger();
        for (int i = 0; i < 2; i++) {
            try {
                cache.get("failed", () -> { attempts.incrementAndGet(); throw failure; });
                throw new AssertionError("Expected retained failure");
            } catch (IllegalStateException expected) {
                check(expected == failure, "failure retains the exact preparation rejection");
            }
        }
        check(attempts.get() == 1, "retained failure is not prepared again");
        var retry = new ByteBudgetSingleFlightCache<String, String>(10, 1, false, String::length);
        blocked("rejected", () -> retry.get("key", () -> { throw failure; }));
        check(retry.get("key", () -> "ok").equals("ok"), "nonretained failure permits a later retry");
    }

    private static void singleFlightAndIndependentLoaders() throws Exception {
        var cache = new ByteBudgetSingleFlightCache<String, Object>(10, 16, false, value -> 1);
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var count = new AtomicInteger();
        var value = new Object();
        try (var executor = Executors.newFixedThreadPool(12)) {
            var first = executor.submit(() -> cache.get("same", () -> {
                count.incrementAndGet(); entered.countDown(); await(release); return value;
            }));
            await(entered);
            var readers = new java.util.ArrayList<java.util.concurrent.Future<Object>>();
            for (int i = 0; i < 10; i++) readers.add(executor.submit(() -> cache.get("same", () -> {
                count.incrementAndGet(); return new Object();
            })));
            var separate = executor.submit(() -> cache.get("independent", Object::new));
            check(separate.get(2, TimeUnit.SECONDS) != null, "distinct-key loader does not wait for the preparation monitor");
            release.countDown();
            check(first.get(5, TimeUnit.SECONDS) == value, "leader receives prepared object");
            for (var reader : readers) check(reader.get(5, TimeUnit.SECONDS) == value, "same-key reader shares immutable result");
            check(count.get() == 1, "one same-key preparation");
        } finally { release.countDown(); }
    }

    private static void recursionAndFlightBudget() throws Exception {
        var first = new ByteBudgetSingleFlightCache<String, String>(10, 1, false, String::length);
        var second = new ByteBudgetSingleFlightCache<String, String>(10, 1, false, String::length);
        first.get("ready", () -> "hit");
        check(first.get("outer", () -> first.get("ready", () -> "wrong")).equals("hit"), "nested ready hits are safe");
        blocked("Recursive", () -> first.get("recursive", () -> first.get("recursive", () -> "wrong")));
        blocked("Recursive", () -> first.get("cross", () -> second.get("cross", () -> "wrong")));
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var executor = Executors.newSingleThreadExecutor()) {
            var running = executor.submit(() -> first.get("running", () -> { entered.countDown(); await(release); return "x"; }));
            await(entered);
            blocked("Concurrent preparation budget", () -> first.get("overflow", () -> "x"));
            release.countDown();
            check(running.get(5, TimeUnit.SECONDS).equals("x"), "budget rejection does not cancel existing flight");
        } finally { release.countDown(); }
    }

    private static void invalidateAllRejectsLeaderAndWaiters() throws Exception {
        var cache = new ByteBudgetSingleFlightCache<String, String>(10, 2, true, String::length);
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        long oldGeneration = cache.generation();
        try (var executor = Executors.newFixedThreadPool(2)) {
            var leader = executor.submit(() -> cache.get("key", oldGeneration, () -> {
                entered.countDown(); await(release); return "old";
            }));
            await(entered);
            var reader = executor.submit(() -> cache.get("key", () -> {
                throw new AssertionError("Waiting reader must not prepare");
            }));
            awaitReaders(cache, 1);
            cache.invalidateAll();
            invalidated(reader);
            check(cache.waitingReaders() == 0, "revoked waiting reader exits before old loader is released");
            check(cache.activePreparations() == 1, "revoked leader still owns a work slot");
            check(cache.generation() == oldGeneration + 1, "global invalidation advances generation");
            check(cache.size() == 0 && cache.retainedBytes() == 0, "revocation retains no old ready value");
            blocked("invalidated", () -> cache.get("key", oldGeneration, () -> "stale caller"));
            check(cache.get("key", cache.generation(), () -> "new").equals("new"), "new generation can prepare");
            release.countDown();
            invalidated(leader);
            check(cache.get("key", () -> { throw new AssertionError("Old leader replaced new value"); }).equals("new"),
                    "old result cannot overwrite the new generation");
            check(cache.size() == 1 && cache.retainedBytes() == 3 && cache.activePreparations() == 0,
                    "new generation retains exact weight after old leader terminates");
        } finally { release.countDown(); }
    }

    private static void keyInvalidationCannotRemoveReplacement() throws Exception {
        var cache = new ByteBudgetSingleFlightCache<String, String>(10, 2, false, String::length);
        cache.get("other", () -> "ok");
        long generation = cache.generation();
        var enteredOld = new CountDownLatch(1);
        var releaseOld = new CountDownLatch(1);
        var enteredNew = new CountDownLatch(1);
        var releaseNew = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(3)) {
            var old = executor.submit(() -> cache.get("key", () -> {
                enteredOld.countDown(); await(releaseOld); return "old";
            }));
            await(enteredOld);
            cache.invalidate("key");
            check(cache.generation() == generation && cache.size() == 1,
                    "single-key invalidation preserves unrelated entries and global generation");
            var replacement = executor.submit(() -> cache.get("key", () -> {
                enteredNew.countDown(); await(releaseNew); return "new";
            }));
            await(enteredNew);
            releaseOld.countDown();
            invalidated(old);
            var follower = executor.submit(() -> cache.get("key", () -> {
                throw new AssertionError("Old cleanup removed replacement flight");
            }));
            awaitReaders(cache, 1);
            check(cache.activePreparations() == 1, "old cleanup releases only its own work slot");
            releaseNew.countDown();
            check(replacement.get(5, TimeUnit.SECONDS).equals("new") && follower.get(5, TimeUnit.SECONDS).equals("new"),
                    "replacement remains a single shared flight");
            check(cache.retainedBytes() == 5, "unrelated and replacement retained weights are exact");
            cache.invalidate("key");
            check(cache.retainedBytes() == 2 && cache.size() == 1, "single-key ready eviction subtracts its weight once");
        } finally { releaseOld.countDown(); releaseNew.countDown(); }
    }

    private static void revokedFailuresCannotPoisonReplacement() throws Exception {
        var cache = new ByteBudgetSingleFlightCache<String, String>(10, 2, true, String::length);
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var failure = new IllegalStateException("old failure");
        try (var executor = Executors.newSingleThreadExecutor()) {
            var old = executor.submit(() -> cache.get("key", () -> {
                entered.countDown(); await(release); throw failure;
            }));
            await(entered);
            cache.invalidateAll();
            check(cache.get("key", () -> "new").equals("new"), "replacement commits before revoked failure exits");
            release.countDown();
            invalidated(old);
            check(cache.get("key", () -> { throw new AssertionError("Failure poisoned replacement"); }).equals("new"),
                    "revoked failure is not retained in the new generation");
            cache.invalidate("key");
            check(cache.get("key", () -> "retry").equals("retry"), "old failure cannot reappear after replacement eviction");
        } finally { release.countDown(); }
    }

    private static void invalidationAndEvictionPreserveWorkBudget() throws Exception {
        var cache = new ByteBudgetSingleFlightCache<String, String>(1, 2, false, String::length);
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var old = executor.submit(() -> cache.get("old", () -> {
                entered.countDown(); await(release); return "x";
            }));
            await(entered);
            cache.get("ready-a", () -> "a");
            cache.get("ready-b", () -> "b");
            check(cache.size() == 1 && cache.retainedBytes() == 1 && cache.activePreparations() == 1,
                    "LRU eviction changes retained bytes without forgetting live work");
            cache.invalidateAll();
            var enteredNew = new CountDownLatch(1);
            var newFlight = executor.submit(() -> cache.get("new", () -> {
                enteredNew.countDown(); await(release); return "y";
            }));
            await(enteredNew);
            check(cache.activePreparations() == 2, "old revoked work and new work share the same limit");
            cache.invalidateAll();
            cache.invalidateAll();
            blocked("Concurrent preparation budget", () -> cache.get("overflow", () -> "z"));
            check(cache.activePreparations() == 2, "repeated invalidation never resets the work budget");
            release.countDown();
            invalidated(old); invalidated(newFlight);
            check(cache.activePreparations() == 0 && cache.size() == 0 && cache.retainedBytes() == 0,
                    "revoked work is released only after both loaders finish");
            check(cache.get("later", () -> "z").equals("z"), "capacity is reusable after revoked work terminates");
        } finally { release.countDown(); }
    }

    private static void failureLifecycleAndGenerationBinding() {
        var cache = new ByteBudgetSingleFlightCache<String, String>(1, 1, true, String::length);
        var failure = new IllegalStateException("retained failure");
        blocked("retained failure", () -> cache.get("failed", () -> { throw failure; }));
        cache.get("a", () -> "a");
        cache.get("b", () -> "b");
        blocked("retained failure", () -> cache.get("failed", () -> {
            throw new AssertionError("Value eviction erased preparation rejection");
        }));
        cache.invalidate("failed");
        check(cache.get("failed", () -> "f").equals("f"), "explicit key invalidation clears retained failure");
        long staleGeneration = cache.generation();
        cache.invalidateAll();
        cache.get("failed", () -> "n");
        blocked("invalidated", () -> cache.get("failed", staleGeneration, () -> "wrong"));
        blocked("rejected", () -> cache.get("failure", () -> { throw new IllegalStateException("rejected"); }));
        cache.invalidateAll();
        check(cache.get("failure", () -> "r").equals("r"), "global invalidation clears retained failures");
    }

    private static void invalidated(java.util.concurrent.Future<?> future) throws Exception {
        try { future.get(5, TimeUnit.SECONDS); throw new AssertionError("Expected invalidated preparation"); }
        catch (java.util.concurrent.ExecutionException expected) {
            check(expected.getCause() instanceof ByteBudgetSingleFlightCache.InvalidatedPreparationException,
                    "leader and waiting reader receive the explicit revocation rejection: " + expected.getCause());
        }
    }

    private static void awaitReaders(ByteBudgetSingleFlightCache<?, ?> cache, int count) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (cache.waitingReaders() != count) {
            if (System.nanoTime() >= deadline) throw new AssertionError("Timed out waiting for cache reader rendezvous");
            Thread.onSpinWait();
        }
    }

    private static void await(CountDownLatch latch) {
        try { if (!latch.await(5, TimeUnit.SECONDS)) throw new AssertionError("Timed out waiting for test rendezvous"); }
        catch (InterruptedException failure) { Thread.currentThread().interrupt(); throw new AssertionError(failure); }
    }
    private static void blocked(String detail, Runnable action) {
        try { action.run(); throw new AssertionError("Expected rejection: " + detail); }
        catch (IllegalStateException expected) { check(expected.getMessage().contains(detail), expected.toString()); }
    }
    private static void check(boolean condition, String detail) {
        assertions++;
        if (!condition) throw new AssertionError(detail);
    }
}
