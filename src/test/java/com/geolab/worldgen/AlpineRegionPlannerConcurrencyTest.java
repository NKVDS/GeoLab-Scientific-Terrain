package com.geolab.worldgen;

import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public final class AlpineRegionPlannerConcurrencyTest {
    public static void main(String[] args) throws Exception {
        independentKeysOverlap();
        sameKeySharesOneCompilation();
        flightsAreBoundedAndRetryable();
        failedKeyCanRetry();
        System.out.println("ALPINE_PLANNER_CONCURRENCY_OK different_keys_parallel=true same_key_single_flight=true bounded_flights=true deterministic=true retry=true");
    }

    private static void independentKeysOverlap() throws Exception {
        var entered = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        var firstProbe = ThreadLocal.withInitial(() -> true);
        var planner = new AlpineRegionPlanner(73, "cirque_lake", 8, (x, z) -> {
            if (firstProbe.get()) { firstProbe.set(false); entered.countDown(); await(release); }
            return 150;
        });
        try (var threads = Executors.newFixedThreadPool(2)) {
            var a = threads.submit(() -> planner.plan(-10, 13));
            var b = threads.submit(() -> planner.plan(11, -14));
            try { require(entered.await(5, TimeUnit.SECONDS), "Unrelated keys serialized during foundation sampling"); }
            finally { release.countDown(); }
            var serial = new AlpineRegionPlanner(73, "cirque_lake", 8, (x, z) -> 150);
            require(a.get(5, TimeUnit.SECONDS).equals(serial.plan(-10, 13)), "First key changed with overlap");
            require(b.get(5, TimeUnit.SECONDS).equals(serial.plan(11, -14)), "Second key changed with overlap");
            require(planner.stats().compiled() == 2, "Parallel compilation count wrong");
        } finally { release.countDown(); }
    }

    private static void sameKeySharesOneCompilation() throws Exception {
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var samples = new AtomicInteger();
        var planner = new AlpineRegionPlanner(73, "horn_peak", 8, (x, z) -> {
            samples.incrementAndGet(); entered.countDown(); await(release); return 150;
        });
        try (var threads = Executors.newFixedThreadPool(8)) {
            var requests = new ArrayList<java.util.concurrent.Future<AlpineRegionPlanner.Plan>>();
            for (int i = 0; i < 8; i++) requests.add(threads.submit(() -> planner.plan(-2, -3)));
            try { require(entered.await(5, TimeUnit.SECONDS), "Same-key owner not entered"); }
            finally { release.countDown(); }
            var expected = requests.getFirst().get(5, TimeUnit.SECONDS);
            for (var request : requests) require(request.get(5, TimeUnit.SECONDS) == expected, "Same key returned duplicate plan instance");
            require(planner.stats().compiled() == 1 && planner.stats().hits() == 7, "Same-key stats changed");
            require(samples.get() == 15 * expected.attempts(), "Same key compiled more than once");
        } finally { release.countDown(); }
    }

    private static void failedKeyCanRetry() {
        var fail = new AtomicBoolean(true);
        var planner = new AlpineRegionPlanner(73, "horn_peak", 1, (x, z) -> {
            if (fail.get()) throw new IllegalStateException("foundation failure");
            return 150;
        });
        try { planner.plan(0, 0); throw new AssertionError("Expected foundation failure"); }
        catch (IllegalStateException expected) { require(expected.getMessage().equals("foundation failure"), "Failure type changed"); }
        fail.set(false);
        var plan = planner.plan(0, 0);
        require(AlpineRegionPlanner.validate(plan).isEmpty() && planner.stats().compiled() == 1, "Failed key retained");
        planner.plan(1, 1);
        require(planner.stats().cached() == 1, "Cache no longer bounded");
        require(planner.plan(0, 0).equals(plan), "Eviction/recompile changed deterministic plan");
    }

    private static void flightsAreBoundedAndRetryable() throws Exception {
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var samples = new AtomicInteger();
        var planner = new AlpineRegionPlanner(73, "horn_peak", 1, (x, z) -> {
            samples.incrementAndGet(); entered.countDown(); await(release); return 150;
        });
        try (var threads = Executors.newFixedThreadPool(2)) {
            var owner = threads.submit(() -> planner.plan(0, 0));
            try {
                require(entered.await(5, TimeUnit.SECONDS), "Bounded owner did not start");
                try { planner.plan(1, 1); throw new AssertionError("Excess flight admitted"); }
                catch (RejectedExecutionException expected) {
                    require(expected.getMessage().contains("PENDING"), "Overload reason is not observable");
                }
                require(samples.get() == 1 && planner.stats().compiled() == 0, "Rejected key computed inline");
                var joined = threads.submit(() -> planner.plan(0, 0));
                release.countDown();
                var plan = owner.get(5, TimeUnit.SECONDS);
                require(joined.get(5, TimeUnit.SECONDS) == plan, "Existing key did not join full-capacity owner");
                require(planner.stats().compiled() == 1 && planner.stats().hits() == 1, "Join consumed another slot");
                var retry = planner.plan(1, 1);
                require(AlpineRegionPlanner.validate(retry).isEmpty() && planner.stats().compiled() == 2,
                        "Rejected key could not retry after owner released slot");
                require(planner.stats().cached() == 1, "Bounded flight changed cache capacity");
            } finally { release.countDown(); }
        }
    }

    private static void await(CountDownLatch latch) {
        try { require(latch.await(10, TimeUnit.SECONDS), "Latch timed out"); }
        catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new AssertionError(interrupted); }
    }
    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
