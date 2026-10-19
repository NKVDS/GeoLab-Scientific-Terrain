package com.geolab.worldgen;

import java.lang.reflect.Field;

/** Pure policy and lifecycle checks; never starts a scheduler, game, or bean sampler. */
public final class ScientificServerStallWatchdogTest {
    private static int checks;

    public static void main(String[] args) throws ReflectiveOperationException {
        check(!ScientificServerStallWatchdog.eligible(4_999_999_999L, 0, 0, 0), "under stall threshold");
        check(ScientificServerStallWatchdog.eligible(5_000_000_000L, 0, 0, 0), "inclusive stall threshold");
        check(ScientificServerStallWatchdog.eligible(-5_000_000_000L, -10_000_000_000L, 0, 0), "negative nanoTime origin");
        check(!ScientificServerStallWatchdog.eligible(34_999_999_999L, 0, 5_000_000_000L, 1), "report interval");
        check(ScientificServerStallWatchdog.eligible(35_000_000_000L, 0, 5_000_000_000L, 1), "inclusive report interval");
        check(!ScientificServerStallWatchdog.eligible(200_000_000_000L, 0, 0, 6), "session cap");
        check(!ScientificServerStallWatchdog.eligible(200_000_000_000L, 0, 0, -1), "invalid count");
        check(!ScientificServerStallWatchdog.eligible(100_000_000_000L, 99_999_999_999L, 0, 0), "heartbeat saturation does not trigger");
        check(ScientificServerStallWatchdog.delta(9, 4) == 5, "interval delta");
        check(ScientificServerStallWatchdog.delta(9, -1) == -1, "first baseline unavailable");
        check(ScientificServerStallWatchdog.delta(-1, 4) == -1, "unsupported counter");
        check(ScientificServerStallWatchdog.delta(2, 4) == -1, "reset counter");
        StackTraceElement[] frames = new StackTraceElement[80];
        for (int i = 0; i < frames.length; i++) frames[i] = new StackTraceElement("Fixture", "frame" + i, "Fixture.java", i);
        String stack = ScientificServerStallWatchdog.formatStack(frames);
        check(stack.split("\\|").length == 40 && stack.contains("frame39(") && !stack.contains("frame40("), "forty-frame limit");
        check(ScientificServerStallWatchdog.formatStack(new StackTraceElement[0]).isEmpty(), "empty stack");

        check(field(ScientificServerStallWatchdog.class, "executor").get(null) == null, "no automatic executor");
        ScientificServerStallWatchdog.observe(null);
        check(current() == null, "null admission ignored");
        ScientificServerStallWatchdog.observe(Thread.currentThread());
        Object first = current();
        check(field(first.getClass(), "thread").get(first) == Thread.currentThread(), "thread only observation");
        ScientificServerStallWatchdog.observe(Thread.currentThread());
        check(current() == first, "repeated observation preserves report cap");
        Field heartbeat = field(first.getClass(), "heartbeatNanos");
        heartbeat.setLong(first, 1);
        ScientificServerStallWatchdog.heartbeat();
        check(heartbeat.getLong(first) != 1, "admitted thread heartbeat");
        ScientificServerStallWatchdog.reset();
        check(current() == null && field(first.getClass(), "thread").get(first) == null, "reset clears both current and captured session reference");
        ScientificServerStallWatchdog.heartbeat();
        check(current() == null, "heartbeat cannot reopen reset session");
        ScientificServerStallWatchdog.observe(Thread.currentThread());
        Object second = current();
        check(field(second.getClass(), "epoch").getLong(second) > field(first.getClass(), "epoch").getLong(first), "new session new epoch");
        ScientificServerStallWatchdog.close();
        ScientificServerStallWatchdog.close();
        check(current() == null && field(second.getClass(), "thread").get(second) == null, "idempotent close clears refs");
        check(field(ScientificServerStallWatchdog.class, "executor").get(null) == null, "pure tests never install scheduler");
        System.out.println("PASS server-watchdog policy/lifecycle checks=" + checks + " scheduler_started=false game=false");
    }

    private static Object current() throws ReflectiveOperationException {
        return field(ScientificServerStallWatchdog.class, "session").get(null);
    }

    private static Field field(Class<?> type, String name) throws ReflectiveOperationException {
        Field result = type.getDeclaredField(name);
        result.setAccessible(true);
        return result;
    }

    private static void check(boolean passed, String message) {
        if (!passed) throw new AssertionError(message);
        checks++;
    }
}
