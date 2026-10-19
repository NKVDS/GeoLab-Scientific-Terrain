package com.geolab.client.model;

import java.util.Arrays;

/** Fixed-memory wall-clock cadence statistics; no Minecraft or GPU dependency. */
public final class ClientFrameWindow {
    public record Distribution(long frames, int percentileSamples, long p50Nanos, long p95Nanos,
                               long p99Nanos, long maxNanos, long over50Millis,
                               long over100Millis, long over250Millis) {}
    public record Snapshot(long elapsedNanos, long pausedIntervals, long inactiveIntervals,
                           long stateTransitions, long overwrittenSamples,
                           Distribution all, Distribution activeUnpaused) {}

    private static final byte PAUSED = 1;
    private static final byte INACTIVE = 2;
    private final long reportIntervalNanos;
    private final long[] intervals;
    private final byte[] flags;
    private final long[] scratch;
    private final Counts all = new Counts();
    private final Counts activeUnpaused = new Counts();
    private boolean initialized;
    private boolean previousPaused;
    private boolean previousActive;
    private long previousTime;
    private long windowStart;
    private long pausedIntervals;
    private long inactiveIntervals;
    private long stateTransitions;
    private int stored;
    private int cursor;

    public ClientFrameWindow(int capacity, long reportIntervalNanos) {
        if (capacity < 1 || reportIntervalNanos < 1)
            throw new IllegalArgumentException("Invalid frame telemetry bounds");
        this.reportIntervalNanos = reportIntervalNanos;
        intervals = new long[capacity];
        flags = new byte[capacity];
        scratch = new long[capacity];
    }

    /** Returns a report only when the window elapses; the first endpoint is not a frame. */
    public Snapshot frame(long now, boolean paused, boolean active) {
        if (!initialized) {
            initialized = true;
            previousTime = windowStart = now;
            previousPaused = paused;
            previousActive = active;
            return null;
        }
        long duration = now - previousTime;
        if (duration < 0) {
            reset();
            return frame(now, paused, active);
        }
        // Conservatively classify a transition interval using both endpoints.
        boolean pausedInterval = previousPaused || paused;
        boolean inactiveInterval = !previousActive || !active;
        if (previousPaused != paused || previousActive != active) stateTransitions++;
        previousTime = now;
        previousPaused = paused;
        previousActive = active;
        intervals[cursor] = duration;
        flags[cursor] = (byte) ((pausedInterval ? PAUSED : 0) | (inactiveInterval ? INACTIVE : 0));
        cursor = (cursor + 1) % intervals.length;
        stored = Math.min(stored + 1, intervals.length);
        all.add(duration);
        if (pausedInterval) pausedIntervals++;
        if (inactiveInterval) inactiveIntervals++;
        if (!pausedInterval && !inactiveInterval) activeUnpaused.add(duration);
        long elapsed = now - windowStart;
        if (elapsed < reportIntervalNanos) return null;
        var report = new Snapshot(elapsed, pausedIntervals, inactiveIntervals, stateTransitions,
                all.frames - stored, distribution(all, false), distribution(activeUnpaused, true));
        clearWindow();
        windowStart = now;
        return report;
    }

    /** World exit/change resets endpoints as well as counters; no cross-world interval. */
    public void reset() {
        initialized = false;
        clearWindow();
    }

    private Distribution distribution(Counts counts, boolean gameplayOnly) {
        int samples = 0;
        for (int i = 0; i < stored; i++)
            if (!gameplayOnly || flags[i] == 0) scratch[samples++] = intervals[i];
        Arrays.sort(scratch, 0, samples);
        return new Distribution(counts.frames, samples, percentile(samples, 50), percentile(samples, 95),
                percentile(samples, 99), counts.max, counts.over50, counts.over100, counts.over250);
    }

    private long percentile(int samples, int percent) {
        return samples == 0 ? 0 : scratch[(int) (((long) samples * percent + 99) / 100) - 1];
    }

    private void clearWindow() {
        all.clear();
        activeUnpaused.clear();
        pausedIntervals = inactiveIntervals = stateTransitions = 0;
        stored = cursor = 0;
    }

    private static final class Counts {
        long frames, max, over50, over100, over250;
        void add(long nanos) {
            frames++;
            max = Math.max(max, nanos);
            if (nanos > 50_000_000L) over50++;
            if (nanos > 100_000_000L) over100++;
            if (nanos > 250_000_000L) over250++;
        }
        void clear() { frames = max = over50 = over100 = over250 = 0; }
    }
}
