package com.geolab.worldgen;

import com.geolab.GeoLab;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.util.Arrays;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Bounded server-heartbeat evidence. No server, world, queue, or player objects are retained. */
public final class ScientificServerStallWatchdog {
    private static final Object LIFECYCLE_LOCK = new Object();
    private static volatile Session session;
    private static long nextEpoch;
    private static ScheduledExecutorService executor;

    private ScientificServerStallWatchdog() {}

    /** Install on scientific server admission, not while merely loading this class. */
    public static void install() {
        synchronized (LIFECYCLE_LOCK) {
            if (executor != null) return;
            ScheduledExecutorService candidate = null;
            try {
                candidate = Executors.newSingleThreadScheduledExecutor(task -> {
                    Thread thread = new Thread(task, "GeoLab-Server-StallWatchdog");
                    thread.setDaemon(true);
                    thread.setPriority(Thread.MIN_PRIORITY);
                    return thread;
                });
                candidate.scheduleWithFixedDelay(new Sampler(), 5, 5, TimeUnit.SECONDS);
                executor = candidate;
            } catch (Throwable ignored) {
                if (candidate != null) {
                    try { candidate.shutdown(); } catch (Throwable cleanupFailure) { /* Optional diagnostic. */ }
                }
            }
        }
    }

    /** Caller must prove scientific admission before passing its server thread. */
    public static void observe(Thread serverThread) {
        if (serverThread == null) return;
        synchronized (LIFECYCLE_LOCK) {
            Session current = session;
            if (current == null || current.thread != serverThread) {
                clearSession();
                session = new Session(++nextEpoch, serverThread, System.nanoTime());
            } else {
                current.heartbeatNanos = System.nanoTime();
            }
        }
    }

    /** Call only on the admitted server tick thread. */
    public static void heartbeat() {
        Session current = session;
        if (current != null && Thread.currentThread() == current.thread)
            current.heartbeatNanos = System.nanoTime();
    }

    /** Clears references immediately; an idle sampler may remain until close. */
    public static void reset() {
        synchronized (LIFECYCLE_LOCK) { clearSession(); }
    }

    /** Server-stop cleanup, without waiting for, interrupting, or cancelling any game thread. */
    public static void close() {
        ScheduledExecutorService previous;
        synchronized (LIFECYCLE_LOCK) {
            clearSession();
            previous = executor;
            executor = null;
        }
        if (previous != null) {
            try { previous.shutdown(); } catch (Throwable ignored) { /* Diagnostic cleanup only. */ }
        }
    }

    private static void clearSession() {
        Session previous = session;
        session = null;
        if (previous != null) previous.thread = null;
    }

    static boolean eligible(long now, long heartbeat, long lastReport, int reports) {
        return now - heartbeat >= 5_000_000_000L && reports >= 0 && reports < 6
                && (reports == 0 || now - lastReport >= 30_000_000_000L);
    }

    static long delta(long current, long previous) {
        return current < 0 || previous < 0 || current < previous ? -1 : current - previous;
    }

    static String formatStack(StackTraceElement[] frames) {
        int length = Math.min(frames.length, 40);
        StringBuilder result = new StringBuilder(length * 48);
        for (int i = 0; i < length; i++) {
            if (i != 0) result.append('|');
            result.append(frames[i]);
        }
        return result.toString();
    }

    private static final class Session {
        private final long epoch;
        private volatile Thread thread;
        private volatile long heartbeatNanos;
        private volatile long lastReportNanos;
        private volatile int reports;
        private Session(long epoch, Thread thread, long heartbeatNanos) {
            this.epoch = epoch;
            this.thread = thread;
            this.heartbeatNanos = heartbeatNanos;
        }
    }

    /** Management baselines belong exclusively to this sampler, never lifecycle/tick callbacks. */
    private static final class Sampler implements Runnable {
        private final MemoryMXBean memory = ManagementFactory.getMemoryMXBean();
        private final GarbageCollectorMXBean[] collectors =
                ManagementFactory.getGarbageCollectorMXBeans().toArray(GarbageCollectorMXBean[]::new);
        private final long[] lastCounts = new long[collectors.length];
        private final long[] lastTimes = new long[collectors.length];
        private long baselineEpoch = -1;
        private long lastCpuNanos = -1;
        private long lastSampleNanos;
        private boolean hasBaseline;

        @Override public void run() {
            try {
                Session current = session;
                long now = System.nanoTime();
                if (current == null || !eligible(now, current.heartbeatNanos, current.lastReportNanos, current.reports)) return;
                Thread thread = current.thread;
                if (thread == null || session != current) return;
                if (baselineEpoch != current.epoch) resetBaseline(current.epoch);
                var heap = memory.getHeapMemoryUsage();
                long cpu = processCpuTime();
                long cpuDelta = delta(cpu, lastCpuNanos);
                long elapsed = hasBaseline ? now - lastSampleNanos : -1;
                long countDelta = collectors.length == 0 ? -1 : 0;
                long timeDelta = collectors.length == 0 ? -1 : 0;
                for (int i = 0; i < collectors.length; i++) {
                    long count = collectors[i].getCollectionCount();
                    long time = collectors[i].getCollectionTime();
                    long countChange = delta(count, lastCounts[i]);
                    long timeChange = delta(time, lastTimes[i]);
                    countDelta = countDelta < 0 || countChange < 0 ? -1 : countDelta + countChange;
                    timeDelta = timeDelta < 0 || timeChange < 0 ? -1 : timeDelta + timeChange;
                    lastCounts[i] = count;
                    lastTimes[i] = time;
                }
                String stack = formatStack(thread.getStackTrace());
                int ordinal;
                long stalled;
                synchronized (LIFECYCLE_LOCK) {
                    long finished = System.nanoTime();
                    if (session != current || current.thread != thread
                            || !eligible(finished, current.heartbeatNanos, current.lastReportNanos, current.reports)) {
                        resetBaseline(-1);
                        return;
                    }
                    stalled = finished - current.heartbeatNanos;
                    current.lastReportNanos = finished;
                    ordinal = ++current.reports;
                }
                // No lifecycle lock across potentially blocking appenders.
                if (session != current || current.thread != thread) return;
                GeoLab.LOGGER.warn("GEOLAB_SERVER_STALL epoch={} stalled_for_seconds={} reports_in_session={} sample_seconds={} heap_used_bytes={} heap_committed_bytes={} heap_max_bytes={} gc_collections_delta={} gc_time_delta_ms={} process_cpu_time_ms={} process_cpu_delta_ms={} process_cpu_cores={} server_thread_state={} server_stack={} stack_frames_max=40 unavailable=-1 scope=scientific_server_only no_world_data=true watchdog_limitations=stw_pauses_watchdog_and_live_heartbeat_saturation_not_detected",
                        current.epoch, stalled / 1e9, ordinal, elapsed < 0 ? -1.0 : elapsed / 1e9,
                        heap.getUsed(), heap.getCommitted(), heap.getMax(), countDelta, timeDelta,
                        cpu < 0 ? -1.0 : cpu / 1e6, cpuDelta < 0 ? -1.0 : cpuDelta / 1e6,
                        cpuDelta < 0 || elapsed <= 0 ? -1.0 : (double) cpuDelta / elapsed, thread.getState(), stack);
                lastCpuNanos = cpu;
                lastSampleNanos = now;
                hasBaseline = true;
            } catch (Throwable ignored) {
                resetBaseline(-1);
                // Evidence capture must not escape into game execution or stop later checks.
            }
        }

        private void resetBaseline(long epoch) {
            baselineEpoch = epoch;
            Arrays.fill(lastCounts, -1);
            Arrays.fill(lastTimes, -1);
            lastCpuNanos = -1;
            hasBaseline = false;
        }

        private static long processCpuTime() {
            try {
                var bean = ManagementFactory.getOperatingSystemMXBean();
                return bean instanceof com.sun.management.OperatingSystemMXBean extended
                        ? extended.getProcessCpuTime() : -1;
            } catch (RuntimeException ignored) { return -1; }
        }
    }
}
