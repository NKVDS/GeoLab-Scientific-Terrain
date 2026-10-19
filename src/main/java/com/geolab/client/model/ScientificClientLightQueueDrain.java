package com.geolab.client.model;

import java.util.Arrays;
import java.util.Deque;
import java.util.function.LongSupplier;

/** Cooperative FIFO drain: a started native action cannot be interrupted. */
public final class ScientificClientLightQueueDrain {
    public static final long BUDGET_NANOS = 2_000_000L;
    public static final int MAX_ACTIONS = 128;
    private static final LongSupplier CLOCK = System::nanoTime;
    private static long calls, attempted, completed, budgetStops, capStops, failures;
    private static long inputs;
    private static int depth, peakDepth;
    private static boolean nonempty;
    private static long nonemptySince, longestNonemptyNanos;
    private static final Timings ACTION_TIMES = new Timings();
    private static final Timings DRAIN_TIMES = new Timings();

    private ScientificClientLightQueueDrain() {}

    public static int drain(Deque<Runnable> queue) {
        return drain(queue, CLOCK);
    }

    /** Clock injection is for deterministic queue-policy tests; no per-call allocations. */
    public static int drain(Deque<Runnable> queue, LongSupplier clock) {
        calls++;
        if (queue.isEmpty()) return 0;
        long start = clock.getAsLong();
        observeDepth(queue.size(), start);
        int done = 0;
        try {
            while (true) {
                Runnable action = queue.pollFirst();
                if (action == null) return done;
                long actionStart = clock.getAsLong();
                observeDepth(queue.size(), actionStart);
                attempted++;
                boolean succeeded = false;
                try {
                    action.run();
                    succeeded = true;
                } finally {
                    ACTION_TIMES.add(clock.getAsLong() - actionStart);
                    // Native semantics: a throwing action is consumed, its throwable propagates,
                    // and every later action remains queued. Never catch, retry, or suppress it.
                    if (succeeded) completed++;
                    else failures++;
                }
                done++;
                if (queue.isEmpty()) return done;
                if (done >= MAX_ACTIONS) { capStops++; return done; }
                if (clock.getAsLong() - start >= BUDGET_NANOS) { budgetStops++; return done; }
            }
        } finally {
            long end = clock.getAsLong();
            DRAIN_TIMES.add(end - start);
            observeDepth(queue.size(), end);
        }
    }

    /** Native enqueue RETURN hook; no action references, wrapping, or queue traversal. */
    public static void enqueued(int queueDepth) { enqueued(queueDepth, CLOCK.getAsLong()); }

    public static void enqueued(int queueDepth, long now) {
        inputs++;
        observeDepth(queueDepth, now);
    }

    private static void observeDepth(int queueDepth, long now) {
        depth = queueDepth;
        peakDepth = Math.max(peakDepth, depth);
        if (depth > 0 && !nonempty) { nonempty = true; nonemptySince = now; }
        else if (depth == 0 && nonempty) {
            longestNonemptyNanos = Math.max(longestNonemptyNanos, now - nonemptySince);
            nonempty = false;
        }
    }

    /** Single client-thread counters. Only a five-second report allocates this snapshot. */
    public static WindowMetrics takeWindowMetrics() {
        return takeWindowMetrics(CLOCK.getAsLong());
    }

    public static WindowMetrics takeWindowMetrics(long now) {
        long nonemptyNanos = nonempty ? now - nonemptySince : 0;
        WindowMetrics result = new WindowMetrics(calls, attempted, completed, budgetStops, capStops, failures,
                inputs, depth, peakDepth, nonemptyNanos, Math.max(longestNonemptyNanos, nonemptyNanos),
                ACTION_TIMES.take(), DRAIN_TIMES.take());
        calls = attempted = completed = budgetStops = capStops = failures = 0;
        inputs = longestNonemptyNanos = 0;
        peakDepth = depth;
        return result;
    }

    /** World transitions discard observations rather than pretending they belong to a new queue. */
    public static void reset() {
        calls = attempted = completed = budgetStops = capStops = failures = inputs = 0;
        depth = peakDepth = 0;
        nonempty = false;
        nonemptySince = longestNonemptyNanos = 0;
        ACTION_TIMES.reset();
        DRAIN_TIMES.reset();
    }

    public record WindowMetrics(long calls, long attempted, long completed,
                                long budgetStops, long actionCapStops, long failures,
                                long inputs, int depth, int peakDepth, long nonemptyNanos,
                                long longestNonemptyNanos, TimingMetrics actions, TimingMetrics drains) {}

    public record TimingMetrics(long samples, int retained, long overwritten, long totalNanos,
                                long p50Nanos, long p95Nanos, long p99Nanos, long maxNanos,
                                long over2Millis, long over50Millis, long over100Millis) {}

    private static final class Timings {
        private final long[] values = new long[4096];
        private int cursor, retained;
        private long samples, total, max, over2, over50, over100;
        private void add(long nanos) {
            values[cursor] = nanos;
            cursor = (cursor + 1) % values.length;
            retained = Math.min(retained + 1, values.length);
            samples++;
            total += nanos;
            max = Math.max(max, nanos);
            if (nanos > 2_000_000L) over2++;
            if (nanos > 50_000_000L) over50++;
            if (nanos > 100_000_000L) over100++;
        }
        private TimingMetrics take() {
            long[] sorted = Arrays.copyOf(values, retained);
            Arrays.sort(sorted);
            TimingMetrics result = new TimingMetrics(samples, retained, samples - retained, total,
                    percentile(sorted, 50), percentile(sorted, 95), percentile(sorted, 99), max,
                    over2, over50, over100);
            reset();
            return result;
        }
        private static long percentile(long[] sorted, int percent) {
            return sorted.length == 0 ? 0 : sorted[(sorted.length * percent + 99) / 100 - 1];
        }
        private void reset() {
            cursor = retained = 0;
            samples = total = max = over2 = over50 = over100 = 0;
        }
    }
}
