package com.geolab.worldgen.performance;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Deterministic mechanism probe, not evidence that FB0016 took these paths. */
public final class RegionalCompletionStarvationProbe {
    public static void main(String[] args) throws Exception {
        inlineCompletionOccupiesPreparationWorkers();
        separateContinuationExecutorReleasesPreparationWorkers();
        completedHitRunsObserverOnCaller();
        oversizedEntriesArePreparedAgain();
        System.out.println("REGIONAL_COMPLETION_PROBE PASS scenarios=4 incident_cause_proven=false");
    }

    private static void inlineCompletionOccupiesPreparationWorkers() throws Exception {
        var executor = workers("probe-region");
        var loaderRelease = new CountDownLatch(1);
        var callbackRelease = new CountDownLatch(1);
        var enteredCallbacks = new CountDownLatch(2);
        var cache = new ByteBudgetSingleFlightCache<Integer, Integer>(16, 16, true, value -> 1);
        try {
            var first = cache.getAsync(1, 0, () -> { await(loaderRelease); return 1; }, executor);
            var second = cache.getAsync(2, 0, () -> { await(loaderRelease); return 2; }, executor);
            var observerOne = first.thenApply(value -> {
                enteredCallbacks.countDown(); await(callbackRelease); return value;
            });
            var observerTwo = second.thenApply(value -> {
                enteredCallbacks.countDown(); await(callbackRelease); return value;
            });
            loaderRelease.countDown();
            require(enteredCallbacks.await(5, TimeUnit.SECONDS), "Both callbacks must enter");
            require(cache.activePreparations() == 0, "Completed loaders release cache slots");
            var thirdLoads = new AtomicInteger();
            var third = cache.getAsync(3, 0, () -> { thirdLoads.incrementAndGet(); return 3; }, executor);
            require(executor.getQueue().size() == 1 && thirdLoads.get() == 0 && !third.isDone(),
                    "Both region workers remain occupied by inline observers");
            require(cache.get(1, () -> { throw new AssertionError("Ready entry lost"); }) == 1,
                    "Ready cache entry remains usable; this is worker occupation, not a cache lock");
            callbackRelease.countDown();
            require(third.get(5, TimeUnit.SECONDS) == 3, "Queued work resumes after observers exit");
            CompletableFuture.allOf(observerOne, observerTwo).get(5, TimeUnit.SECONDS);
        } finally {
            loaderRelease.countDown(); callbackRelease.countDown(); close(executor);
        }
    }

    private static void separateContinuationExecutorReleasesPreparationWorkers() throws Exception {
        var executor = workers("probe-region");
        var continuations = workers("probe-snapshot");
        var loaderRelease = new CountDownLatch(1);
        var callbackRelease = new CountDownLatch(1);
        var enteredCallbacks = new CountDownLatch(2);
        var cache = new ByteBudgetSingleFlightCache<Integer, Integer>(16, 16, true, value -> 1);
        try {
            var first = cache.getAsync(1, 0, () -> { await(loaderRelease); return 1; }, executor);
            var second = cache.getAsync(2, 0, () -> { await(loaderRelease); return 2; }, executor);
            var observerOne = first.thenApplyAsync(value -> {
                enteredCallbacks.countDown(); await(callbackRelease); return value;
            }, continuations);
            var observerTwo = second.thenApplyAsync(value -> {
                enteredCallbacks.countDown(); await(callbackRelease); return value;
            }, continuations);
            loaderRelease.countDown();
            require(enteredCallbacks.await(5, TimeUnit.SECONDS), "Async callbacks must enter");
            require(cache.getAsync(3, 0, () -> 3, executor).get(5, TimeUnit.SECONDS) == 3,
                    "Third region finishes while snapshot observers remain blocked");
            callbackRelease.countDown();
            CompletableFuture.allOf(observerOne, observerTwo).get(5, TimeUnit.SECONDS);
        } finally {
            loaderRelease.countDown(); callbackRelease.countDown();
            close(executor); close(continuations);
        }
    }

    private static void oversizedEntriesArePreparedAgain() {
        var cache = new ByteBudgetSingleFlightCache<Integer, Integer>(16, 16, true, value -> 17);
        var loads = new AtomicInteger();
        for (int i = 0; i < 4; i++) {
            require(cache.getAsync(1, 0, () -> { loads.incrementAndGet(); return 7; }, Runnable::run).join() == 7,
                    "Oversized objects are delivered, never converted to missing/AIR");
        }
        require(loads.get() == 4 && cache.size() == 0 && cache.retainedBytes() == 0,
                "Sequential requests recompute oversized entries by design");
        var metrics = cache.metrics();
        require(metrics.loads() == 4 && metrics.completed() == 4 && metrics.oversized() == 4
                        && metrics.lastWeightBytes() == 17 && metrics.maximumWeightBytes() == 17,
                "Oversized nonretention is observable without scanning entries");
    }

    private static void completedHitRunsObserverOnCaller() {
        var cache = new ByteBudgetSingleFlightCache<Integer, Integer>(16, 16, true, value -> 1);
        require(cache.get(1, () -> 7) == 7, "Ready entry seeded");
        Thread caller = Thread.currentThread();
        require(cache.getAsync(1, 0, () -> { throw new AssertionError("Ready hit loaded"); }, Runnable::run)
                        .thenApply(value -> {
                            require(Thread.currentThread() == caller, "Completed hit callback must run on caller");
                            return value;
                        }).join() == 7,
                "Ready hit observer result");
    }

    private static ThreadPoolExecutor workers(String name) {
        return new ThreadPoolExecutor(2, 2, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(32), task -> {
            var thread = new Thread(task, name); thread.setDaemon(true); return thread;
        }, new ThreadPoolExecutor.AbortPolicy());
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) throw new AssertionError("Probe rendezvous timed out");
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt(); throw new AssertionError(interrupted);
        }
    }

    private static void close(ThreadPoolExecutor executor) throws InterruptedException {
        executor.shutdownNow();
        require(executor.awaitTermination(5, TimeUnit.SECONDS), "Probe workers must terminate");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
