package com.geolab.worldgen.performance;

import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public final class RegionalPlanningWorkTest {
    public static void main(String[] args) throws Exception {
        int workers = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() - 2));
        var entered = new CountDownLatch(workers);
        var release = new CountDownLatch(1);
        var requests = new ArrayList<CompletableFuture<Integer>>();
        var queuedLoads = new AtomicInteger();
        var rejectedRan = new AtomicBoolean();
        Thread caller = Thread.currentThread();
        try {
            for (int i = 0; i < workers; i++) requests.add(RegionalPlanningWork.submit(() -> {
                require(Thread.currentThread() != caller, "Work ran on submitting thread");
                entered.countDown(); await(release); return 1;
            }));
            require(entered.await(5, TimeUnit.SECONDS), "Workers did not enter");
            for (int i = 0; i < 32; i++) requests.add(RegionalPlanningWork.submit(() -> {
                require(Thread.currentThread() != caller, "Queued work ran on submitting thread");
                queuedLoads.incrementAndGet(); return 2;
            }));
            var rejected = RegionalPlanningWork.submit(() -> { rejectedRan.set(true); return 3; });
            require(rejected.isCompletedExceptionally(), "Saturation must return an immediate rejection future");
            try { RegionalPlanningWork.await(rejected); throw new AssertionError("Rejection not observable"); }
            catch (RejectedExecutionException expected) {}
            require(!rejectedRan.get() && queuedLoads.get() == 0, "Saturated work calculated on caller");
        } finally {
            release.countDown();
            CompletableFuture.allOf(requests.toArray(CompletableFuture[]::new)).get(5, TimeUnit.SECONDS);
        }
        require(queuedLoads.get() == 32, "Accepted queued work lost");
        require(RegionalPlanningWork.await(RegionalPlanningWork.submit(() -> 42)) == 42, "Retry after saturation failed");

        var enteredAgain = new CountDownLatch(workers);
        var releaseAgain = new CountDownLatch(1);
        var blockers = new ArrayList<CompletableFuture<Integer>>();
        var cancelledRan = new AtomicBoolean();
        try {
            for (int i = 0; i < workers; i++) blockers.add(RegionalPlanningWork.submit(() -> {
                enteredAgain.countDown(); await(releaseAgain); return 1;
            }));
            require(enteredAgain.await(5, TimeUnit.SECONDS), "Cancellation workers did not enter");
            var cancelled = RegionalPlanningWork.submit(() -> { cancelledRan.set(true); return 2; });
            require(cancelled.cancel(false), "Queued reader did not cancel");
        } finally {
            releaseAgain.countDown();
            CompletableFuture.allOf(blockers.toArray(CompletableFuture[]::new)).get(5, TimeUnit.SECONDS);
        }
        // The FIFO sentinel confirms the cancelled queued task has been dequeued.
        RegionalPlanningWork.await(RegionalPlanningWork.submit(() -> 0));
        require(!cancelledRan.get(), "Cancelled queued work still ran");
        var failure = RegionalPlanningWork.submit(() -> { throw new AssertionError("domain failure"); });
        try { failure.join(); throw new AssertionError("Failure lost"); }
        catch (CompletionException expected) { require(expected.getCause() instanceof AssertionError, "Failure type lost"); }
        var items=java.util.stream.IntStream.range(0,50).boxed().toList();
        var active=new AtomicInteger();var peak=new AtomicInteger();
        var mapped=RegionalPlanningWork.mapOrdered(items,i->{
            require(Thread.currentThread()!=caller,"Ordered map ran on caller");
            int running=active.incrementAndGet();peak.accumulateAndGet(running,Math::max);
            try {return i*3;} finally {active.decrementAndGet();}
        });
        require(mapped.equals(items.stream().map(i->i*3).toList()),"Ordered map changed item order");
        require(peak.get()<=workers,"Ordered map expanded worker budget");
        require(RegionalPlanningWork.mapOrdered(java.util.List.<Integer>of(),i->i).isEmpty(),"Empty map submitted work");
        var attempted=new AtomicInteger();
        try {RegionalPlanningWork.mapOrdered(items,i->{attempted.incrementAndGet();throw new AssertionError("mapped failure");});throw new AssertionError("Mapped error lost");}
        catch(AssertionError expected){require("mapped failure".equals(expected.getMessage()),"Mapped failure type lost");}
        RegionalPlanningWork.await(RegionalPlanningWork.submit(()->0));
        require(attempted.get()<=workers,"Failed map admitted work outside its initial window");
        var cancel=new AtomicBoolean();
        try {PlanningCancellation.run(cancel::get,()->RegionalPlanningWork.mapOrdered(items,i->{cancel.set(true);PlanningCancellation.checkpoint();return i;}));throw new AssertionError("Mapped cancellation lost");}
        catch(PlanningCancellation.Cancelled expected){}
        RegionalPlanningWork.await(RegionalPlanningWork.submit(()->0));
        try {RegionalPlanningWork.await(RegionalPlanningWork.submit(()->RegionalPlanningWork.mapOrdered(items,i->i)));throw new AssertionError("Nested pool join admitted");}
        catch(IllegalStateException expected){require(expected.getMessage().contains("own pool"),"Nested join reason lost");}
        require(RegionalPlanningWork.await(RegionalPlanningWork.submit(()->42))==42,"Ordered failure damaged pool");
        System.out.println("REGIONAL_PLANNING_WORK_OK workers=" + workers + " queue=32 caller_runs=false rejected=true retry=true cancellation=true");
    }

    private static void await(CountDownLatch latch) {
        try { require(latch.await(10, TimeUnit.SECONDS), "Latch timed out"); }
        catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new AssertionError(interrupted); }
    }
    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
