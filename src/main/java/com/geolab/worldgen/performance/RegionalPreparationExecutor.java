package com.geolab.worldgen.performance;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Outer region jobs must never occupy the physical-domain pool they await. */
public final class RegionalPreparationExecutor {
    public record Metrics(int active, int queued, long completed) {}
    private static final ThreadPoolExecutor WORKERS = new ThreadPoolExecutor(
            2, 2, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(32), task -> {
                var thread = new Thread(task, "GeoLab regional preparation");
                thread.setDaemon(true);
                return thread;
            }, new ThreadPoolExecutor.AbortPolicy());
    static { WORKERS.allowCoreThreadTimeOut(true); }
    private RegionalPreparationExecutor() {}
    public static Executor executor() { return WORKERS; }
    public static Metrics metrics() {
        return new Metrics(WORKERS.getActiveCount(), WORKERS.getQueue().size(), WORKERS.getCompletedTaskCount());
    }
}
