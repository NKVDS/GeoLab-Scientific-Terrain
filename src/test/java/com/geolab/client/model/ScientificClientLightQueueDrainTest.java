package com.geolab.client.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.LongSupplier;

/** Deterministic admission/retention tests and controlled-arrival capacity simulation. */
public final class ScientificClientLightQueueDrainTest {
    private static int checks;

    public static void main(String[] args) {
        ScientificClientLightQueueDrain.takeWindowMetrics();
        Clock clock = new Clock();
        Deque<Runnable> queue = new ArrayDeque<>();
        check(ScientificClientLightQueueDrain.drain(queue, clock) == 0 && clock.reads == 0, "empty avoids clock");
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < 1100; i++) {
            int id = i;
            queue.addLast(() -> order.add(id));
        }
        check(ScientificClientLightQueueDrain.drain(queue, clock) == 128 && queue.size() == 972, "constant clock reaches safety cap");
        while (!queue.isEmpty()) ScientificClientLightQueueDrain.drain(queue, clock);
        check(order.size() == 1100, "no lost or duplicated backlog entries");
        for (int i = 0; i < 1100; i++) check(order.get(i) == i, "FIFO after multiple calls");

        clock.now = 0;
        for (int i = 0; i < 5; i++) queue.addLast(() -> clock.now += 500_000L);
        check(ScientificClientLightQueueDrain.drain(queue, clock) == 4 && queue.size() == 1 && clock.now == 2_000_000L,
                "2ms equality stops before admitting next action");
        ScientificClientLightQueueDrain.drain(queue, clock);
        clock.now = 0;
        queue.addLast(() -> clock.now += 20_000_000L);
        queue.addLast(() -> clock.now += 1);
        check(ScientificClientLightQueueDrain.drain(queue, clock) == 1 && queue.size() == 1, "one heavy action progresses and overshoots");
        ScientificClientLightQueueDrain.drain(queue, clock);

        order.clear();
        queue.addLast(() -> {
            order.add(0);
            queue.addLast(() -> order.add(2));
            clock.now += ScientificClientLightQueueDrain.BUDGET_NANOS;
        });
        queue.addLast(() -> order.add(1));
        check(ScientificClientLightQueueDrain.drain(queue, clock) == 1 && queue.size() == 2, "append retained behind original tail");
        ScientificClientLightQueueDrain.drain(queue, clock);
        check(order.equals(List.of(0, 1, 2)), "append FIFO exactly once");

        Runnable[] selfAppending = new Runnable[1];
        selfAppending[0] = () -> queue.addLast(selfAppending[0]);
        queue.addLast(selfAppending[0]);
        check(ScientificClientLightQueueDrain.drain(queue, clock) == 128 && queue.size() == 1,
                "self-append and fixed clock cannot run indefinitely");
        queue.clear();

        for (boolean error : new boolean[] {false, true}) {
            Throwable failure = error ? new AssertionError("test") : new IllegalStateException("test");
            int[] tail = {0};
            queue.addLast(() -> { if (failure instanceof Error fatal) throw fatal; throw (RuntimeException) failure; });
            queue.addLast(() -> tail[0]++);
            try { ScientificClientLightQueueDrain.drain(queue, clock); throw new AssertionError("failure swallowed"); }
            catch (RuntimeException | Error actual) { check(actual == failure, "original throwable identity"); }
            check(queue.size() == 1 && tail[0] == 0, "failed item consumed, tail untouched");
            ScientificClientLightQueueDrain.drain(queue, clock);
            check(tail[0] == 1 && queue.isEmpty(), "later action completed once");
        }
        var metrics = ScientificClientLightQueueDrain.takeWindowMetrics();
        check(metrics.attempted() == metrics.completed() + 2 && metrics.failures() == 2, "attempted/completed/failure counters distinguish throws");
        check(metrics.budgetStops() == 3 && metrics.actionCapStops() == 9, "real time/cap exhaustion counters");
        var cleared = ScientificClientLightQueueDrain.takeWindowMetrics();
        check(cleared.attempted() == 0 && cleared.completed() == 0 && cleared.calls() == 0, "window snapshot clears counters");
        telemetryEdges();
        System.out.println("PASS queue-policy fixed-clock tests checks=" + checks);
        for (long cost : new long[] {0, 50_000, 500_000, 1_000_000, 1_100_000, 1_500_000, 2_000_000, 5_000_000, 20_000_000})
            simulate(110, cost);
        simulate(200, 1_100_000L);
        simulate(110, 500_000L, 1000);
        simulate(110, 1_500_000L, 1000);
        simulate(110, 2_000_000L, 1000);
        System.out.println("PASS queue-policy telemetry and capacity tests checks=" + checks);
    }

    private static void telemetryEdges() {
        ScientificClientLightQueueDrain.reset();
        Clock clock = new Clock();
        Deque<Runnable> queue = new ArrayDeque<>();
        clock.now = -100;
        queue.addLast(() -> clock.now += 2_000_000L);
        ScientificClientLightQueueDrain.enqueued(queue.size(), clock.now);
        queue.addLast(() -> clock.now += 50_000_000L);
        ScientificClientLightQueueDrain.enqueued(queue.size(), clock.now);
        clock.now += 10;
        var incoming = ScientificClientLightQueueDrain.takeWindowMetrics(clock.now);
        check(incoming.inputs() == 2 && incoming.depth() == 2 && incoming.peakDepth() == 2, "native input and depth counters");
        check(incoming.nonemptyNanos() == 10 && incoming.longestNonemptyNanos() == 10,
                "nonempty age starts at negative/zero-capable monotonic timestamp, not task age");
        clock.now += 20;
        var nextWindow = ScientificClientLightQueueDrain.takeWindowMetrics(clock.now);
        check(nextWindow.inputs() == 0 && nextWindow.nonemptyNanos() == 30,
                "window reset retains continuous nonempty duration");
        ScientificClientLightQueueDrain.drain(queue, clock);
        ScientificClientLightQueueDrain.drain(queue, clock);
        var durations = ScientificClientLightQueueDrain.takeWindowMetrics(clock.now);
        check(durations.actions().samples() == 2 && durations.actions().totalNanos() == 52_000_000L
                && durations.actions().maxNanos() == 50_000_000L && durations.actions().p50Nanos() == 2_000_000L
                && durations.actions().p95Nanos() == 50_000_000L, "task totals and nearest-rank timing tails");
        check(durations.actions().over2Millis() == 1 && durations.actions().over50Millis() == 0,
                "timing thresholds are strict at equality");
        check(durations.drains().samples() == 2 && durations.drains().totalNanos() == 52_000_000L,
                "drain duration includes final action even when queue empties");
        check(durations.depth() == 0 && durations.nonemptyNanos() == 0
                && durations.longestNonemptyNanos() == 2_000_030L,
                "nonempty interval ends when final native action is polled, not when task completes");
        Throwable failure = new AssertionError("timed throw");
        queue.addLast(() -> { clock.now += 100_000_001L; throw (AssertionError) failure; });
        ScientificClientLightQueueDrain.enqueued(queue.size(), clock.now);
        queue.addLast(() -> clock.now++);
        ScientificClientLightQueueDrain.enqueued(queue.size(), clock.now);
        try { ScientificClientLightQueueDrain.drain(queue, clock); throw new AssertionError("failure swallowed"); }
        catch (AssertionError actual) { check(actual == failure, "timing preserves throwing action identity"); }
        var throwing = ScientificClientLightQueueDrain.takeWindowMetrics(clock.now);
        check(throwing.failures() == 1 && throwing.completed() == 0 && throwing.depth() == 1,
                "throw leaves native tail and records failure");
        check(throwing.actions().maxNanos() == 100_000_001L && throwing.actions().over100Millis() == 1
                && throwing.drains().maxNanos() == 100_000_001L,
                "finally records action and drain durations for throwing action");
        ScientificClientLightQueueDrain.reset();
        var reset = ScientificClientLightQueueDrain.takeWindowMetrics(clock.now);
        check(reset.inputs() == 0 && reset.depth() == 0 && reset.nonemptyNanos() == 0
                && reset.actions().samples() == 0, "world reset clears queue observation and timing baseline");
        ScientificClientLightQueueDrain.enqueued(1, 0);
        check(ScientificClientLightQueueDrain.takeWindowMetrics(10).nonemptyNanos() == 10,
                "zero monotonic enqueue timestamp is a valid nonempty baseline");
        ScientificClientLightQueueDrain.reset();
        queue.clear();
        for (int i = 0; i < 5000; i++) {
            long duration = i + 1;
            queue.addLast(() -> clock.now += duration);
        }
        while (!queue.isEmpty()) ScientificClientLightQueueDrain.drain(queue, clock);
        var bounded = ScientificClientLightQueueDrain.takeWindowMetrics(clock.now).actions();
        check(bounded.samples() == 5000 && bounded.retained() == 4096 && bounded.overwritten() == 904
                && bounded.totalNanos() == 12_502_500L && bounded.maxNanos() == 5000L
                && bounded.p50Nanos() == 2952L && bounded.p99Nanos() == 4960L,
                "bounded timing ring retains latest samples with whole-window totals and max");
        ScientificClientLightQueueDrain.reset();
    }

    private static void simulate(int arrivalPerSecond, long actionNanos) {
        simulate(arrivalPerSecond, actionNanos, 0);
    }

    private static void simulate(int arrivalPerSecond, long actionNanos, int initialBacklog) {
        Deque<Runnable> queue = new ArrayDeque<>();
        Clock clock = new Clock();
        int arrived = 0, drained = 0, maxDepth = 0;
        long maxDrainNanos = 0;
        int frames = 60 * 120;
        Runnable action = () -> clock.now += actionNanos;
        for (int i = 0; i < initialBacklog; i++) queue.addLast(action);
        for (int frame = 0; frame < frames; frame++) {
            int target = (int) ((long) (frame + 1) * arrivalPerSecond / 60);
            while (arrived < target) { queue.addLast(action); arrived++; }
            maxDepth = Math.max(maxDepth, queue.size());
            long start = clock.now;
            drained += ScientificClientLightQueueDrain.drain(queue, clock);
            maxDrainNanos = Math.max(maxDrainNanos, clock.now - start);
        }
        check(arrived + initialBacklog == drained + queue.size(), "simulation conserves all arrivals and initial backlog");
        if (arrivalPerSecond == 110 && actionNanos < 2_000_000L) check(queue.isEmpty(), "controlled 110/s stable below 2ms/action");
        if (actionNanos >= 2_000_000L) check(queue.size() == initialBacklog + (arrivalPerSecond - 60) * 120, "one/frame capacity retains growing backlog");
        var metrics = ScientificClientLightQueueDrain.takeWindowMetrics();
        System.out.printf(java.util.Locale.ROOT,
                "SIM seconds=120 scheduled_fps=60 arrivals_per_s=%d action_ms=%.3f initial_backlog=%d arrivals=%d drained=%d backlog=%d max_depth=%d max_drain_ms=%.3f budget_stops=%d cap_stops=%d queue_work_alone_allows_60fps=%s real_lighting=false overhead_excluded=true%n",
                arrivalPerSecond, actionNanos / 1e6, initialBacklog, arrived, drained, queue.size(), maxDepth,
                maxDrainNanos / 1e6, metrics.budgetStops(), metrics.actionCapStops(), maxDrainNanos <= 1_000_000_000L / 60);
    }

    private static final class Clock implements LongSupplier {
        private long now;
        private int reads;
        @Override public long getAsLong() { reads++; return now; }
    }

    private static void check(boolean passed, String message) {
        if (!passed) throw new AssertionError(message);
        checks++;
    }
}
