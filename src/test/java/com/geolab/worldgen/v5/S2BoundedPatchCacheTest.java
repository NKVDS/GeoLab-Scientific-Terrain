package com.geolab.worldgen.v5;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class S2BoundedPatchCacheTest {
    private S2BoundedPatchCacheTest() {}

    public static void main(String[] args) throws Exception {
        verify();
        System.out.println("S2BoundedPatchCacheTest passed: 3 checks");
    }

    static void verify() throws Exception {
        differentKeysBuildInParallel();
        sameKeyBuildsOnce();
        failedBuildCanRetryAndCacheStaysBounded();
    }

    private static void differentKeysBuildInParallel() throws Exception {
        var cache = new S2BoundedPatchCache<Integer, Integer>(2);
        var ready = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> cache.get(1, () -> false, () -> build(ready, release, 11)));
            var b = pool.submit(() -> cache.get(2, () -> false, () -> build(ready, release, 22)));
            require(ready.await(2, TimeUnit.SECONDS), "distinct patches serialized during construction");
            release.countDown();
            require(a.get() == 11 && b.get() == 22, "distinct patch results changed");
        } finally {
            release.countDown();
        }
    }

    private static void sameKeyBuildsOnce() throws Exception {
        var cache = new S2BoundedPatchCache<Integer, Integer>(2);
        var builds = new AtomicInteger();
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> cache.get(7, () -> false, () -> {
                builds.incrementAndGet(); entered.countDown(); await(release); return 70;
            }));
            require(entered.await(2, TimeUnit.SECONDS), "single-flight builder did not start");
            var b = pool.submit(() -> cache.get(7, () -> false, () -> {
                builds.incrementAndGet(); return 71;
            }));
            release.countDown();
            require(a.get() == 70 && b.get() == 70 && builds.get() == 1,
                    "same patch did not share one build");
        } finally {
            release.countDown();
        }
    }

    private static void failedBuildCanRetryAndCacheStaysBounded() {
        var cache = new S2BoundedPatchCache<Integer, Integer>(1);
        try {
            cache.get(1, () -> false, () -> { throw new IllegalStateException("fixture"); });
            throw new AssertionError("failed build was accepted");
        } catch (IllegalStateException expected) {
            require("fixture".equals(expected.getMessage()), "wrong construction failure");
        }
        require(cache.get(1, () -> false, () -> 1) == 1, "failed build blocked retry");
        require(cache.get(2, () -> false, () -> 2) == 2 && cache.cachedSize() == 1,
                "completed cache exceeded its bound");
    }

    private static int build(CountDownLatch ready, CountDownLatch release, int value) {
        ready.countDown(); await(release); return value;
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(2, TimeUnit.SECONDS)) throw new AssertionError("fixture timed out");
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt(); throw new AssertionError(interrupted);
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
