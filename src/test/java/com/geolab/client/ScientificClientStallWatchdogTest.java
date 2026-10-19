package com.geolab.client;

/** Pure boundary checks; no executor, world, thread stack, or MXBean sampling. */
public final class ScientificClientStallWatchdogTest {
    private static int checks;

    public static void main(String[] args) throws ReflectiveOperationException {
        check(!ScientificClientStallWatchdog.eligible(0, 0, 0, 0), "not stalled at origin");
        check(!ScientificClientStallWatchdog.eligible(4_999_999_999L, 0, 0, 0), "under threshold at origin");
        check(!ScientificClientStallWatchdog.eligible(4_999_999_999L, 1, 0, 0), "under five seconds");
        check(ScientificClientStallWatchdog.eligible(5_000_000_001L, 1, 0, 0), "five-second threshold");
        check(!ScientificClientStallWatchdog.eligible(35_000_000_000L, 1, 6_000_000_000L, 1), "thirty-second limiter");
        check(ScientificClientStallWatchdog.eligible(36_000_000_001L, 1, 6_000_000_000L, 1), "limiter opens after thirty seconds");
        check(!ScientificClientStallWatchdog.eligible(100_000_000_000L, 1, 6_000_000_000L, 6), "six-report epoch cap");
        check(!ScientificClientStallWatchdog.eligible(4_000_000_000L, 1, 0, 0), "no early report");
        check(ScientificClientStallWatchdog.eligible(5_000_000_001L, 0, 0, 0), "nanoTime origin can be zero");
        check(ScientificClientStallWatchdog.eligible(-5_000_000_000L, -10_000_000_000L, 0, 0), "nanoTime origin can be negative");
        check(!ScientificClientStallWatchdog.eligible(100_000_000_000L, 1, 0, -1), "invalid negative report count");
        check(!ScientificClientStallWatchdog.eligible(36_000_000_001L, 35_000_000_001L, 6_000_000_000L, 1), "recovered heartbeat blocks reserved report");
        check(ScientificClientStallWatchdog.eligible(5_000_000_001L, 1, 0, 0), "new epoch opens independent cap");
        ScientificClientStallWatchdog.observe(Thread.currentThread(), null);
        check(field("enabled").getBoolean(null) && field("renderThread").get(null) == Thread.currentThread(), "observe records only threads");
        long before = field("epoch").getLong(null);
        ScientificClientStallWatchdog.heartbeat();
        ScientificClientStallWatchdog.observe(Thread.currentThread(), null);
        check(field("epoch").getLong(null) == before, "repeat observation does not reset per-world cap");
        ScientificClientStallWatchdog.reset();
        check(!field("enabled").getBoolean(null) && field("renderThread").get(null) == null
                && field("serverThread").get(null) == null, "reset disables and clears both references");
        ScientificClientStallWatchdog.heartbeat();
        check(field("lastHeartbeatNanos").getLong(null) == 0, "disabled heartbeat cannot reactivate");
        check(!field("started").getBoolean(null), "pure tests never initialize executor or management beans");
        System.out.println("PASS stall-watchdog fake-clock boundaries checks=" + checks
                + " limitation=watchdog_scheduler_and_getStackTrace_can_pause_during_STW");
    }

    private static java.lang.reflect.Field field(String name) throws ReflectiveOperationException {
        var field = ScientificClientStallWatchdog.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static void check(boolean passed, String message) {
        if (!passed) throw new AssertionError(message);
        checks++;
    }
}
