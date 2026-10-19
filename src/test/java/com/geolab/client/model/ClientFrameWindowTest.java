package com.geolab.client.model;

/** Pure statistics regression; does not prove frame-event registration or game performance. */
public final class ClientFrameWindowTest {
    private static int assertions;
    private static final long MS = 1_000_000L;

    public static void main(String[] args) {
        thresholdsAndPercentiles();
        pausedAndInactiveEndpoints();
        boundedRetention();
        resetAndReportBoundary();
        invalidBounds();
        System.out.println("CLIENT_FRAME_WINDOW_OK assertions=" + assertions + " scope=pure_statistics_not_game_frame_runtime");
    }

    private static void thresholdsAndPercentiles() {
        var window = new ClientFrameWindow(16, 813 * MS);
        check(window.frame(0, false, true) == null, "first endpoint is not a sample");
        long now = 0;
        ClientFrameWindow.Snapshot report = null;
        for (int millis : new int[]{10, 50, 51, 100, 101, 250, 251}) {
            now += millis * MS;
            report = window.frame(now, false, true);
        }
        check(report != null && report.elapsedNanos() == 813 * MS, "one exact window");
        var stats = report.all();
        check(stats.frames() == 7 && stats.percentileSamples() == 7, "all intervals counted");
        check(stats.p50Nanos() == 100 * MS && stats.p95Nanos() == 251 * MS
                && stats.p99Nanos() == 251 * MS && stats.maxNanos() == 251 * MS, "nearest-rank percentiles");
        check(stats.over50Millis() == 5 && stats.over100Millis() == 3 && stats.over250Millis() == 1,
                "threshold comparisons are strict");
        check(report.activeUnpaused().equals(stats), "all active frames are eligible");
    }

    private static void pausedAndInactiveEndpoints() {
        var window = new ClientFrameWindow(16, 50 * MS);
        window.frame(0, false, true);
        window.frame(10 * MS, true, true);
        window.frame(20 * MS, false, true);
        window.frame(30 * MS, false, false);
        window.frame(40 * MS, false, true);
        var report = window.frame(50 * MS, false, true);
        check(report.pausedIntervals() == 2 && report.inactiveIntervals() == 2
                && report.stateTransitions() == 4, "both endpoints classify transitions");
        check(report.activeUnpaused().frames() == 1 && report.activeUnpaused().percentileSamples() == 1,
                "only fully active unpaused interval is eligible");
        check(report.activeUnpaused().p99Nanos() == 10 * MS, "eligible percentile");
        var paused = new ClientFrameWindow(4, MS);
        paused.frame(0, true, false);
        var empty = paused.frame(MS, true, false).activeUnpaused();
        check(empty.frames() == 0 && empty.percentileSamples() == 0 && empty.p99Nanos() == 0,
                "empty population explicitly has zero samples");
    }

    private static void boundedRetention() {
        var window = new ClientFrameWindow(3, 1060 * MS);
        window.frame(0, false, true);
        window.frame(1000 * MS, false, true);
        window.frame(1010 * MS, true, true);
        window.frame(1030 * MS, false, true);
        var report = window.frame(1060 * MS, false, true);
        check(report.overwrittenSamples() == 1 && report.all().frames() == 4
                && report.all().percentileSamples() == 3, "ring bounds percentile sample memory");
        check(report.all().p50Nanos() == 20 * MS && report.all().p99Nanos() == 30 * MS,
                "percentiles use retained latest intervals");
        check(report.all().maxNanos() == 1000 * MS && report.all().over250Millis() == 1,
                "window extrema and thresholds retain overwritten stalls");
        check(report.activeUnpaused().frames() == 2 && report.activeUnpaused().percentileSamples() == 1
                && report.activeUnpaused().p50Nanos() == 30 * MS, "retained subset and total subset are separate");
    }

    private static void resetAndReportBoundary() {
        var window = new ClientFrameWindow(4, 10 * MS);
        window.frame(-20 * MS, false, true);
        var first = window.frame(-10 * MS, false, true);
        check(first.all().frames() == 1, "nanoTime may have negative absolute value");
        var second = window.frame(0, false, true);
        check(second.all().frames() == 1 && second.elapsedNanos() == 10 * MS,
                "report boundary retains previous endpoint without recounting");
        window.reset();
        check(window.frame(1000 * MS, false, true) == null, "world reset discards cross-world gap");
        check(window.frame(1010 * MS, false, true).all().maxNanos() == 10 * MS, "reset removes stale samples");
        check(window.frame(1000 * MS, false, true) == null, "backward clock restarts instead of throwing in game");
        check(window.frame(1010 * MS, false, true).all().frames() == 1, "backward restart recovers");
        var longStall = window.frame(7010 * MS, false, true);
        check(longStall.elapsedNanos() == 6000 * MS && longStall.all().maxNanos() == 6000 * MS,
                "long stalls report actual extended window duration");
    }

    private static void invalidBounds() {
        reject(() -> new ClientFrameWindow(0, MS));
        reject(() -> new ClientFrameWindow(4, 0));
    }

    private static void reject(Runnable work) {
        try { work.run(); throw new AssertionError("invalid bounds admitted"); }
        catch (IllegalArgumentException expected) { assertions++; }
    }
    private static void check(boolean value, String message) {
        assertions++;
        if (!value) throw new AssertionError(message);
    }
}
