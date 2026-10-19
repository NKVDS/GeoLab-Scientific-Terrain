package com.geolab.worldgen.performance;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/** Opt-in stage evidence; it carries no approval or scheduling authority. */
public final class RegionalPlanningTrace {
    private static final ThreadLocal<Frame> CURRENT = new ThreadLocal<>();
    private static final AtomicLong OWNERS = new AtomicLong();
    private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();
    private static final int LIMIT = 1024;
    private static final Span NONE = new Span();
    private record Frame(Owner owner, int span, String domain) {}
    private static final class Owner {
        final long id = OWNERS.incrementAndGet(), start = System.nanoTime(), epochMillis = System.currentTimeMillis();
        final AtomicInteger spans = new AtomicInteger();
    }
    private RegionalPlanningTrace() {}

    public static Span owner(long seed, int regionX, int regionZ, String profile, Object source) {
        if (!Boolean.getBoolean("geolab.regionalPlanningTrace")) return NONE;
        var owner = new Owner();
        System.out.println("REGIONAL_TRACE_OWNER owner=" + owner.id + " seed=" + seed + " region_x=" + regionX
                + " region_z=" + regionZ + " profile=" + profile + " source_identity=" + System.identityHashCode(source)
                + " epoch_ms=" + owner.epochMillis + " row_limit=" + LIMIT);
        return new Span(new Frame(owner, 0, "region"), "regional-owner", "region", 0);
    }

    public static Span begin(String stage) {
        var frame = CURRENT.get();
        return frame == null ? NONE : new Span(frame, stage, frame.domain(), 0);
    }

    public static Span begin(String stage, String domain) {
        var frame = CURRENT.get();
        return frame == null ? NONE : new Span(frame, stage, domain, 0);
    }

    public static <T> T call(String stage, Supplier<T> work) {
        try (var span = begin(stage)) { return invoke(span, work); }
    }

    /** Capture the owner at submission, then restore the worker's previous frame. */
    public static <T> Supplier<T> task(String stage, String domain, Supplier<T> work) {
        var frame = CURRENT.get();
        if (frame == null) return work;
        long submitted = System.nanoTime();
        return () -> {
            try (var span = new Span(frame, stage, domain, System.nanoTime() - submitted)) {
                return invoke(span, work);
            }
        };
    }

    private static <T> T invoke(Span span, Supplier<T> work) {
        try { T value = work.get(); if (span.frame != null) span.outcome = "returned"; return value; }
        catch (RuntimeException | Error failure) { if (span.frame != null) span.outcome = failure.getClass().getSimpleName(); throw failure; }
    }

    private static long cpu() {
        return THREADS.isCurrentThreadCpuTimeSupported() && THREADS.isThreadCpuTimeEnabled()
                ? THREADS.getCurrentThreadCpuTime() : -1;
    }

    public static final class Span implements AutoCloseable {
        private final Frame previous, parent, frame;
        private final String stage;
        private final long start, cpuStart, queue;
        private String outcome = "closed";
        private boolean closed;
        private Span() { previous = parent = frame = null; stage = ""; start = cpuStart = queue = 0; }
        private Span(Frame parent, String stage, String domain, long queue) {
            previous = CURRENT.get(); this.parent = parent; this.stage = stage; this.queue = queue;
            int id = parent.owner().spans.incrementAndGet();
            frame = new Frame(parent.owner(), id, domain); start = System.nanoTime(); cpuStart = cpu();
            CURRENT.set(frame);
        }
        @Override public void close() {
            if (frame == null || closed) return;
            closed = true;
            long end = System.nanoTime(), cpuEnd = cpu();
            if (previous == null) CURRENT.remove(); else CURRENT.set(previous);
            if (frame.span() <= LIMIT) {
                System.out.println("REGIONAL_TRACE_SPAN owner=" + frame.owner().id + " span=" + frame.span()
                        + " parent=" + parent.span() + " stage=" + stage + " domain=" + frame.domain()
                        + " thread=" + Thread.currentThread().threadId() + " start_ns=" + (start - frame.owner().start)
                        + " end_ns=" + (end - frame.owner().start) + " wall_ns=" + (end - start)
                        + " cpu_ns=" + (cpuStart < 0 || cpuEnd < 0 ? -1 : cpuEnd - cpuStart)
                        + " queue_ns=" + queue + " outcome=" + outcome);
            } else if (frame.span() == LIMIT + 1) {
                System.out.println("REGIONAL_TRACE_LIMIT owner=" + frame.owner().id + " row_limit=" + LIMIT);
            }
        }
    }
}
