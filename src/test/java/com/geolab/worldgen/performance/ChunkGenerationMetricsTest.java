package com.geolab.worldgen.performance;

public final class ChunkGenerationMetricsTest {
    public static void main(String[] args) {
        var metrics = new ChunkGenerationMetrics();
        for (long chunk = 0; chunk < 250; chunk++) {
            metrics.beginFresh(chunk);
            metrics.stageFinished(chunk, ChunkGenerationMetrics.Stage.NOISE, 100, true);
            metrics.stageFinished(chunk, ChunkGenerationMetrics.Stage.FEATURES, 200, true);
            metrics.stageFinished(chunk, ChunkGenerationMetrics.Stage.FULL, 300, true);
        }
        var full = metrics.drain(1);
        check(full.fullPerSecond() == 250 && full.readyPerSecond() == 0, "FULL is not send-ready or rendered");
        for (long chunk = 0; chunk < 250; chunk++) { metrics.readyToSend(chunk); metrics.readyToSend(chunk); }
        var ready = metrics.drain(1);
        check(ready.readyPerSecond() == 250 && ready.fullPerSecond() == 0, "ready counted once separately");
        metrics.stageFinished(999, ChunkGenerationMetrics.Stage.FULL, 10, true);
        metrics.readyToSend(999);
        check(metrics.drain(1).freshFull() == 0, "loaded FULL without fresh NOISE is not new generation");
        metrics.beginFresh(500);
        metrics.stageFinished(500, ChunkGenerationMetrics.Stage.NOISE, 10, false);
        metrics.stageFinished(500, ChunkGenerationMetrics.Stage.FULL, 10, true);
        var failure = metrics.drain(1);
        check(failure.failed() == 1 && failure.freshFull() == 0 && metrics.pending() == 0, "failed generation not counted as complete");
        for (long chunk = 10000; chunk < 20000; chunk++) metrics.beginFresh(chunk);
        var budget = metrics.drain(5);
        check(metrics.pending() == 8192 && budget.untracked() == 1808, "bounded diagnostics expose discarded tracking");
        check(full.stageCount()[ChunkGenerationMetrics.Stage.NOISE.ordinal()] == 250
                && full.stageNanos()[ChunkGenerationMetrics.Stage.FEATURES.ordinal()] == 50000, "stage durations isolated");
        System.out.println("CHUNK_GENERATION_METRICS_OK checks=6 synthetic=true throughput_verified=false");
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
