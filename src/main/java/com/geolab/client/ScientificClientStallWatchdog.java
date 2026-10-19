package com.geolab.client;

import com.geolab.GeoLab;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;
import java.util.Arrays;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ThreadFactory;

/**
 * Best-effort evidence capture for a stalled scientific client render thread.
 * The sampler never retains a world/client object and never touches game state.
 */
public final class ScientificClientStallWatchdog {
    private static final long STALL_NANOS = 5_000_000_000L;
    private static final long REPORT_INTERVAL_NANOS = 30_000_000_000L;
    private static final int MAX_REPORTS_PER_EPOCH = 6;
    private static final int MAX_STACK_FRAMES = 40;
    private static final Object LIFECYCLE_LOCK = new Object();
    private static volatile Thread renderThread;
    private static volatile Thread serverThread;
    private static volatile long epoch;
    private static volatile long lastHeartbeatNanos;
    private static volatile long lastReportNanos;
    private static volatile int reports;
    private static volatile boolean enabled;
    private static boolean started;

    private ScientificClientStallWatchdog() {}

    /** Starts the one daemon sampler. Safe to call repeatedly from client setup. */
    public static void install() {
        synchronized (LIFECYCLE_LOCK) {
            if (started) return;
            try {
                ScheduledExecutorService sampler = Executors.newSingleThreadScheduledExecutor(new WatchdogThreadFactory());
                sampler.scheduleWithFixedDelay(new Sampler(), 5, 5, TimeUnit.SECONDS);
                started = true;
            } catch (Throwable ignored) {
                // Optional evidence collection must not prevent client setup.
            }
        }
    }

    /** Enable an epoch without retaining the ClientLevel or Minecraft instance. */
    public static void observe(Thread render, Thread server) {
        if (render == null) return;
        synchronized (LIFECYCLE_LOCK) {
            if (!enabled || renderThread != render || serverThread != server) {
                epoch++;
                reports = 0;
                lastReportNanos = 0;
            }
            renderThread = render;
            serverThread = server;
            enabled = true;
            lastHeartbeatNanos = System.nanoTime();
        }
    }

    /** Main-thread heartbeat. It stores no world identity, only a monotonically changing epoch. */
    public static void heartbeat() {
        if (!enabled) return;
        lastHeartbeatNanos = System.nanoTime();
    }

    /** Convenience entry point; the caller must already have checked the scientific world gate. */
    public static void heartbeat(Thread render, Thread server) {
        observe(render, server);
    }

    /** Clears thread references and disables reporting for the current world. */
    public static void reset() {
        synchronized (LIFECYCLE_LOCK) {
            enabled = false;
            renderThread = null;
            serverThread = null;
            lastHeartbeatNanos = 0;
            epoch++;
            reports = 0;
            lastReportNanos = 0;
        }
    }

    /** Package-visible deterministic hook used by the pure fake-clock boundary test. */
    static boolean eligible(long now, long heartbeat, long lastReport, int reportCount) {
        return now - heartbeat >= STALL_NANOS
                && (reportCount == 0 || now - lastReport >= REPORT_INTERVAL_NANOS)
                && reportCount >= 0 && reportCount < MAX_REPORTS_PER_EPOCH;
    }

    private static final class Sampler implements Runnable {
        private final MemoryMXBean memory = ManagementFactory.getMemoryMXBean();
        private final GarbageCollectorMXBean[] collectors =
                ManagementFactory.getGarbageCollectorMXBeans().toArray(GarbageCollectorMXBean[]::new);
        private final long[] lastGcCounts = new long[collectors.length];
        private final long[] lastGcTimes = new long[collectors.length];
        private long lastSampleEpoch = -1;
        private long previousProcessCpuNanos = -1;
        private long previousSampleNanos;
        private boolean hasBaseline;

        @Override public void run() {
            try {
                long now = System.nanoTime();
                long sampledEpoch = epoch;
                if (!enabled || !eligible(now, lastHeartbeatNanos, lastReportNanos, reports)) return;
                Thread render = renderThread;
                Thread server = serverThread;
                if (render == null) return;
                if (sampledEpoch != epoch || !enabled) return;
                if (lastSampleEpoch != sampledEpoch) {
                    Arrays.fill(lastGcCounts, -1);
                    Arrays.fill(lastGcTimes, -1);
                    previousProcessCpuNanos = -1;
                    hasBaseline = false;
                    lastSampleEpoch = sampledEpoch;
                }
                report(now, sampledEpoch, render, server);
            } catch (Throwable ignored) {
                // Diagnostics must never alter client execution, including under a partially torn-down VM.
            }
        }

        private void report(long now, long sampledEpoch, Thread render, Thread server) {
            MemoryUsage heap = memory.getHeapMemoryUsage();
            long cpu = processCpuTime();
            long cpuDelta = delta(cpu, previousProcessCpuNanos);
            long elapsed = hasBaseline ? now - previousSampleNanos : -1;
            long gcCountDelta = 0;
            long gcTimeDelta = 0;
            boolean gcSupported = collectors.length > 0;
            for (int i = 0; i < collectors.length; i++) {
                long count = collectors[i].getCollectionCount();
                long time = collectors[i].getCollectionTime();
                long countDelta = delta(count, lastGcCounts[i]);
                long timeDelta = delta(time, lastGcTimes[i]);
                gcCountDelta = gcCountDelta < 0 || countDelta < 0 ? -1 : gcCountDelta + countDelta;
                gcTimeDelta = gcTimeDelta < 0 || timeDelta < 0 ? -1 : gcTimeDelta + timeDelta;
                lastGcCounts[i] = count;
                lastGcTimes[i] = time;
            }
            if (!gcSupported) { gcCountDelta = -1; gcTimeDelta = -1; }
            String renderStack = stack(render);
            String serverStack = server == null ? "unavailable" : stack(server);
            int ordinal;
            long stalledNanos;
            synchronized (LIFECYCLE_LOCK) {
                long finished = System.nanoTime();
                if (sampledEpoch != epoch || !enabled
                        || !eligible(finished, lastHeartbeatNanos, lastReportNanos, reports)) {
                    hasBaseline = false;
                    lastSampleEpoch = -1;
                    return;
                }
                stalledNanos = finished - lastHeartbeatNanos;
                lastReportNanos = finished;
                ordinal = ++reports;
            }
            // Logging may block on an appender; never hold the heartbeat/lifecycle lock for it.
            if (sampledEpoch != epoch || !enabled) return;
            GeoLab.LOGGER.warn("GEOLAB_CLIENT_STALL epoch={} stalled_for_seconds={} reports_in_epoch={} sample_seconds={} heap_used_bytes={} heap_committed_bytes={} heap_max_bytes={} gc_collections_delta={} gc_time_delta_ms={} process_cpu_time_ms={} process_cpu_delta_ms={} process_cpu_cores={} render_thread_state={} render_stack={} server_thread_state={} server_stack={} stack_frames_max={} unavailable=-1 scope=scientific_client_only world_identity=opaque no_world_data=true watchdog_limitations=stops_during_stw",
                    sampledEpoch, Math.max(0, stalledNanos) / 1e9, ordinal, elapsed < 0 ? -1.0 : elapsed / 1e9,
                    heap.getUsed(), heap.getCommitted(), heap.getMax(), gcCountDelta, gcTimeDelta,
                    cpu < 0 ? -1.0 : cpu / 1e6, cpuDelta < 0 ? -1.0 : cpuDelta / 1e6,
                    cpuDelta < 0 || elapsed <= 0 ? -1.0 : (double) cpuDelta / elapsed,
                    render.getState(), renderStack, server == null ? "unavailable" : server.getState(), serverStack, MAX_STACK_FRAMES);
            previousProcessCpuNanos = cpu;
            previousSampleNanos = now;
            hasBaseline = true;
        }
    }

    private static long processCpuTime() {
        try {
            var bean = ManagementFactory.getOperatingSystemMXBean();
            return bean instanceof com.sun.management.OperatingSystemMXBean extended
                    ? extended.getProcessCpuTime() : -1;
        } catch (RuntimeException ignored) { return -1; }
    }

    private static long delta(long current, long previous) {
        return current < 0 || previous < 0 || current < previous ? -1 : current - previous;
    }

    private static String stack(Thread thread) {
        try {
            StackTraceElement[] frames = thread.getStackTrace();
            StringBuilder result = new StringBuilder(Math.min(frames.length, MAX_STACK_FRAMES) * 48);
            int length = Math.min(frames.length, MAX_STACK_FRAMES);
            for (int i = 0; i < length; i++) {
                if (i != 0) result.append('|');
                result.append(frames[i]);
            }
            return result.toString();
        } catch (RuntimeException ignored) { return "unavailable"; }
    }

    private static final class WatchdogThreadFactory implements ThreadFactory {
        @Override public Thread newThread(Runnable task) {
            Thread thread = new Thread(task, "GeoLab-Client-StallWatchdog");
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY);
            return thread;
        }
    }
}
