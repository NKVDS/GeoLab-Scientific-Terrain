package com.geolab.worldgen.performance;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public final class SnapshotPreparationExecutorTest {
    private static int checks;

    public static void main(String[] args) throws Exception {
        boundedAdmissionAndRetry();
        cancellationOnlyAffectsReader();
        failedAndRevokedWorkCanRetry();
        completedRegionDoesNotComputeOnCaller();
        regionalCompletionRemainsAvailable();
        shutdownDrainsAdmittedWork();
        System.out.println("SNAPSHOT_PREPARATION_EXECUTOR PASS checks=" + checks + " scenarios=6");
    }

    private static void boundedAdmissionAndRetry() throws Exception {
        var executor = new SnapshotPreparationExecutor<Integer, Integer>(2, 2);
        var entered = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        var loads = new AtomicInteger();
        try {
            var one = executor.submit(1, () -> { entered.countDown(); await(release); return 1; });
            var two = executor.submit(2, () -> { entered.countDown(); await(release); return 2; });
            require(entered.await(5, TimeUnit.SECONDS), "Workers entered");
            var three = executor.submit(3, () -> { loads.incrementAndGet(); return 3; });
            var four = executor.submit(4, () -> { loads.incrementAndGet(); return 4; });
            var joined = executor.submit(3, () -> { throw new AssertionError("Duplicate queued work"); });
            expect(executor.submit(5, () -> { throw new AssertionError("Rejected work ran inline"); }),
                    RejectedExecutionException.class);
            var full = executor.metrics();
            require(full.active() == 2 && full.queued() == 2 && full.pending() == 4, "Finite admission");
            require(full.peakPending() == 4 && full.rejected() == 1 && full.joined() == 1, "Admission receipts");
            require(loads.get() == 0, "Queued work not calculated before admission");
            release.countDown();
            CompletableFuture.allOf(one, two, three, four, joined).get(5, TimeUnit.SECONDS);
            require(loads.get() == 2 && joined.join() == 3, "Every accepted task delivered once");
            require(executor.submit(5, () -> 5).get(5, TimeUnit.SECONDS) == 5, "Rejected key retries successfully");
            require(executor.metrics().pending() == 0, "Pending keys released");
            require(executor.metrics().maximumQueueWaitNanos() > 0, "Queue wait recorded");
        } finally { release.countDown(); close(executor); }
        expect(executor.submit(6, () -> 6), RejectedExecutionException.class);
        require(executor.metrics().pending() == 0, "Shutdown rejection releases key");
    }

    private static void cancellationOnlyAffectsReader() throws Exception {
        var executor = new SnapshotPreparationExecutor<Integer, Integer>(1, 1);
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var loads = new AtomicInteger();
        try {
            var first = executor.submit(1, () -> { loads.incrementAndGet(); entered.countDown(); await(release); return 7; });
            require(entered.await(5, TimeUnit.SECONDS), "Shared worker entered");
            var second = executor.submit(1, () -> { throw new AssertionError("Duplicate running work"); });
            require(first.cancel(true), "First reader cancelled");
            require(!second.isDone(), "Cancellation does not propagate to shared leader");
            release.countDown();
            require(second.get(5, TimeUnit.SECONDS) == 7 && loads.get() == 1, "Shared result survives cancellation");
        } finally { release.countDown(); close(executor); }
    }

    private static void failedAndRevokedWorkCanRetry() throws Exception {
        var executor = new SnapshotPreparationExecutor<Integer, Integer>(1, 2);
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var approved = new AtomicBoolean(true);
        var columns = new AtomicInteger();
        try {
            var blocker = executor.submit(0, () -> { entered.countDown(); await(release); return 0; });
            require(entered.await(5, TimeUnit.SECONDS), "Approval test worker entered");
            var queued = executor.submit(1, () -> {
                if (!approved.get()) throw new IllegalStateException("Approval revoked before execution");
                columns.incrementAndGet(); return 1;
            });
            approved.set(false);
            release.countDown();
            blocker.get(5, TimeUnit.SECONDS);
            expect(queued, IllegalStateException.class);
            require(columns.get() == 0, "Live approval checked before column construction");
            require(executor.submit(1, () -> 1).get(5, TimeUnit.SECONDS) == 1, "Failure is not sticky");
            expect(executor.submit(2, () -> { throw new AssertionError("work failure"); }), AssertionError.class);
            require(executor.submit(2, () -> 2).get(5, TimeUnit.SECONDS) == 2, "Error releases request key");
            require(executor.metrics().failed() == 2 && executor.metrics().pending() == 0, "Failures measured and released");
        } finally { release.countDown(); close(executor); }
    }

    private static void completedRegionDoesNotComputeOnCaller() throws Exception {
        var executor = new SnapshotPreparationExecutor<Integer, Integer>(1, 2);
        Thread caller = Thread.currentThread();
        try {
            var request = CompletableFuture.completedFuture(1).thenCompose(key -> executor.submit(key, () -> {
                require(Thread.currentThread() != caller, "Ready region must not calculate on caller");
                require(Thread.currentThread().getName().equals("GeoLab snapshot preparation"), "Dedicated snapshot worker");
                return 9;
            }));
            require(request.get(5, TimeUnit.SECONDS) == 9, "Ready region delivered");
        } finally { close(executor); }
    }

    private static void regionalCompletionRemainsAvailable() throws Exception {
        var regions = java.util.concurrent.Executors.newFixedThreadPool(2);
        var snapshots = new SnapshotPreparationExecutor<Integer, Integer>(2, 2);
        var cache = new ByteBudgetSingleFlightCache<Integer, Integer>(16, 16, true, value -> 1);
        var regionRelease = new CountDownLatch(1);
        var snapshotEntered = new CountDownLatch(2);
        var snapshotRelease = new CountDownLatch(1);
        try {
            var one = cache.getAsync(1, 0, () -> { await(regionRelease); return 1; }, regions)
                    .thenCompose(key -> snapshots.submit(key, () -> { snapshotEntered.countDown(); await(snapshotRelease); return key; }));
            var two = cache.getAsync(2, 0, () -> { await(regionRelease); return 2; }, regions)
                    .thenCompose(key -> snapshots.submit(key, () -> { snapshotEntered.countDown(); await(snapshotRelease); return key; }));
            regionRelease.countDown();
            require(snapshotEntered.await(5, TimeUnit.SECONDS), "Both snapshot workers blocked");
            require(cache.getAsync(3, 0, () -> 3, regions).get(5, TimeUnit.SECONDS) == 3,
                    "Region three completes while snapshot continuations remain occupied");
            snapshotRelease.countDown();
            CompletableFuture.allOf(one, two).get(5, TimeUnit.SECONDS);
        } finally {
            regionRelease.countDown(); snapshotRelease.countDown(); regions.shutdown();
            require(regions.awaitTermination(5, TimeUnit.SECONDS), "Regions terminated"); close(snapshots);
        }
    }

    private static void shutdownDrainsAdmittedWork() throws Exception {
        var executor = new SnapshotPreparationExecutor<Integer, Integer>(1, 1);
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try {
            var running = executor.submit(1, () -> { entered.countDown(); await(release); return 1; });
            require(entered.await(5, TimeUnit.SECONDS), "Shutdown worker entered");
            var queued = executor.submit(2, () -> 2);
            executor.shutdown();
            expect(executor.submit(3, () -> 3), RejectedExecutionException.class);
            release.countDown();
            require(running.get(5, TimeUnit.SECONDS) == 1 && queued.get(5, TimeUnit.SECONDS) == 2,
                    "Shutdown finishes both running and queued work");
            require(executor.metrics().pending() == 0, "Shutdown leaves no unresolved admitted keys");
        } finally { release.countDown(); close(executor); }
    }

    private static void expect(CompletableFuture<?> future, Class<? extends Throwable> type) {
        try { future.join(); throw new AssertionError("Expected " + type.getName()); }
        catch (CompletionException failure) { require(type.isInstance(failure.getCause()), "Explicit typed failure"); }
    }

    private static void await(CountDownLatch latch) {
        try { if (!latch.await(10, TimeUnit.SECONDS)) throw new AssertionError("Timed out"); }
        catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new AssertionError(interrupted); }
    }

    private static void close(SnapshotPreparationExecutor<?, ?> executor) throws InterruptedException {
        executor.shutdown();
        require(executor.awaitTermination(5, TimeUnit.SECONDS), "Admitted work drains on shutdown");
    }

    private static synchronized void require(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
