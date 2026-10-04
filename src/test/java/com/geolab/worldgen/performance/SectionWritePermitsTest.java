package com.geolab.worldgen.performance;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Storage exclusion only; actual native-loop/approval integration is tested separately. */
public final class SectionWritePermitsTest {
    private static int assertions;

    public static void main(String[] args) {
        verify();
        System.out.println("SECTION_WRITE_PERMITS_OK assertions=" + assertions);
    }

    public static void verify() {
        Object owner = new Object();
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread first = new Thread(() -> {
            try {
                SectionWritePermits.withPermit(owner, () -> { entered.countDown(); await(release); });
            } catch (Throwable error) { failure.set(error); }
        }, "section-permit-holder");
        first.start();
        try {
            await(entered);
            blocked(() -> SectionWritePermits.withPermit(owner, () -> {
                throw new AssertionError("same storage must not overlap");
            }));
            SectionWritePermits.withPermit(new Object(), () -> check(true, "different owner overlaps"));
        } finally { release.countDown(); join(first); }
        check(failure.get() == null, "holder completed without failure");
        SectionWritePermits.withPermit(owner, () -> check(true, "permit released after completion"));

        RuntimeException injected = new RuntimeException("injected permit callback failure");
        try {
            SectionWritePermits.withPermit(owner, () -> { throw injected; });
            throw new AssertionError("expected callback exception");
        } catch (RuntimeException error) { check(error == injected, "exception identity preserved"); }
        SectionWritePermits.withPermit(owner, () -> check(true, "exception releases permit"));
        AssertionError injectedError = new AssertionError("injected storage error");
        try {
            SectionWritePermits.withPermit(owner, () -> { throw injectedError; });
            throw new AssertionError("expected callback error");
        } catch (AssertionError error) { check(error == injectedError, "error identity preserved"); }
        SectionWritePermits.withPermit(owner, () -> check(true, "error releases permit"));
        SectionWritePermits.withPermit(owner, () -> blocked(() ->
                SectionWritePermits.withPermit(owner, () -> { throw new AssertionError("nested writer admitted"); })));
        SectionWritePermits.withPermit(owner, () -> check(true, "nested rejection does not leak permit"));

        Object equalA = new String("same"), equalB = new String("same");
        SectionWritePermits.withPermit(equalA, () -> SectionWritePermits.withPermit(equalB,
                () -> check(true, "equal but distinct storage owners do not collide")));
        try { SectionWritePermits.withPermit(owner, null); throw new AssertionError("null callback admitted"); }
        catch (NullPointerException expected) { check(true, "invalid callback rejected before acquisition"); }
        SectionWritePermits.withPermit(owner, () -> check(true, "invalid callback leaves no permit"));
    }

    private static void blocked(Runnable writes) {
        try { writes.run(); throw new AssertionError("expected active-writer rejection"); }
        catch (IllegalStateException expected) {
            check(expected.getMessage().contains("active writer"), "busy permit fails immediately");
        }
    }
    private static void await(CountDownLatch latch) {
        try { if (!latch.await(10, TimeUnit.SECONDS)) throw new AssertionError("permit test latch timed out"); }
        catch (InterruptedException error) { Thread.currentThread().interrupt(); throw new AssertionError(error); }
    }
    private static void join(Thread thread) {
        try { thread.join(10000); if (thread.isAlive()) throw new AssertionError("permit holder did not finish"); }
        catch (InterruptedException error) { Thread.currentThread().interrupt(); throw new AssertionError(error); }
    }
    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
}
