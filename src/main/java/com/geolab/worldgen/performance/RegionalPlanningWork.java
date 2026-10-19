package com.geolab.worldgen.performance;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.function.Function;
import java.util.List;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.concurrent.atomic.AtomicBoolean;

/** Bounded CPU workers, not asynchronous chunk publication or unapproved generation. */
public final class RegionalPlanningWork {
    private static final int WORKERS=Math.max(1,Math.min(4,Runtime.getRuntime().availableProcessors()-2));
    private static final ThreadLocal<Boolean> ON_WORKER=ThreadLocal.withInitial(()->false);
    private static final ThreadPoolExecutor EXECUTOR=new ThreadPoolExecutor(WORKERS,WORKERS,30,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(32),task->{var t=new Thread(task,"GeoLab physical domain");t.setDaemon(true);return t;},
            new ThreadPoolExecutor.AbortPolicy());
    static {EXECUTOR.allowCoreThreadTimeOut(true);}
    private RegionalPlanningWork() {}
    public static <T> CompletableFuture<T> submit(Supplier<T> work) {
        var cancelled=PlanningCancellation.capture();
        try {
            return CompletableFuture.supplyAsync(()->{
                ON_WORKER.set(true);
                try {return PlanningCancellation.run(cancelled,work);}
                finally {ON_WORKER.remove();}
            },EXECUTOR);
        } catch (RejectedExecutionException overload) {
            // Saturation is an observable admission failure, never caller-thread work.
            return CompletableFuture.failedFuture(overload);
        }
    }
    /** One small admission window per owner; joining never changes result order. */
    public static <T,R> List<R> mapOrdered(List<T> items,Function<T,R> work) {
        if(ON_WORKER.get())throw new IllegalStateException("A planning worker cannot join its own pool");
        java.util.Objects.requireNonNull(work);
        var input=List.copyOf(items);
        var pending=new ArrayDeque<CompletableFuture<R>>();
        var result=new ArrayList<R>(input.size());
        var abandoned=new AtomicBoolean();
        var cancellation=PlanningCancellation.capture();
        int next=0;
        try {
            while(next<input.size()||!pending.isEmpty()) {
                PlanningCancellation.checkpoint();
                while(next<input.size()&&pending.size()<WORKERS) {
                    T item=input.get(next++);
                    pending.addLast(submit(RegionalPlanningTrace.task("ordered-map-item",Integer.toString(next-1),
                            ()->PlanningCancellation.run(()->abandoned.get()||cancellation.getAsBoolean(),()->work.apply(item)))));
                }
                result.add(await(pending.getFirst()));
                pending.removeFirst();
            }
            return List.copyOf(result);
        } finally {
            abandoned.set(true);
            for(var request:pending)request.cancel(false);
        }
    }
    public static <T> T await(CompletableFuture<T> future) {
        for(;;) {
            PlanningCancellation.checkpoint();
            try {return future.get(25,TimeUnit.MILLISECONDS);}
            catch(java.util.concurrent.TimeoutException waiting) {}
            catch(InterruptedException interrupted) {Thread.currentThread().interrupt();throw new CompletionException(interrupted);}
            catch(java.util.concurrent.ExecutionException failure) {
                if(failure.getCause() instanceof RuntimeException runtime)throw runtime;
                if(failure.getCause() instanceof Error error)throw error;
                throw new CompletionException(failure.getCause());
            }
        }
    }
}
