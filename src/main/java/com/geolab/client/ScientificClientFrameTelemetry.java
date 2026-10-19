package com.geolab.client;

import com.geolab.GeoLab;
import com.geolab.client.model.ClientFrameWindow;
import com.geolab.client.model.ScientificClientLightQueueDrain;
import com.geolab.mixin.ScientificClientLightQueueAccessor;
import com.geolab.worldgen.height.lighting.ScientificBlockLightPipeline;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.neoforged.neoforge.client.event.FlipFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Consecutive CPU-side frame endpoints, not GPU completion or a performance pass. */
public final class ScientificClientFrameTelemetry {
    private static final int CAPACITY = 4096;
    private static final ClientFrameWindow WINDOW = new ClientFrameWindow(CAPACITY, 5_000_000_000L);
    private static ClientLevel observedLevel;
    private static boolean installed;
    private static ResourceSampler resources;

    private ScientificClientFrameTelemetry() {}

    /** Call once from client setup; no property, player data or renderer integration needed. */
    public static void install() {
        if (installed) return;
        installed = true;
        ScientificClientStallWatchdog.install();
        NeoForge.EVENT_BUS.addListener(ScientificClientFrameTelemetry::onFrame);
    }

    private static void onFrame(FlipFrameEvent event) {
        Minecraft client = Minecraft.getInstance();
        ClientLevel level = client.level;
        if (level == null || !ScientificBlockLightPipeline.scientific(level)) {
            if (observedLevel != null) {
                WINDOW.reset();
                if (resources != null) resources.reset();
                ScientificClientLightQueueDrain.reset();
                ScientificClientStallWatchdog.reset();
            }
            observedLevel = null;
            return;
        }
        if (level != observedLevel) {
            WINDOW.reset();
            if (resources != null) resources.reset();
            ScientificClientLightQueueDrain.reset();
            ScientificClientStallWatchdog.reset();
            var server = client.getSingleplayerServer();
            ScientificClientStallWatchdog.observe(Thread.currentThread(),
                    server == null ? null : server.getRunningThread());
            observedLevel = level;
        }
        ScientificClientStallWatchdog.heartbeat();
        if (client.isPaused() && client.getSingleplayerServer() != null)
            com.geolab.worldgen.ScientificServerStallWatchdog.reset();
        var report = WINDOW.frame(System.nanoTime(), client.isPaused(), client.isWindowActive());
        if (report == null) return;
        GeoLab.LOGGER.info("GEOLAB_CLIENT_FRAME_WINDOW window_seconds={} frames={} retained={} overwritten={} paused_intervals={} inactive_intervals={} state_transitions={} paused_now={} window_active_now={} endpoint=neoforge_flip_frame percentile_scope=retained_latest_{} strict_thresholds=true gpu_complete=false acceptance=false",
                report.elapsedNanos() / 1e9, report.all().frames(), report.all().percentileSamples(),
                report.overwrittenSamples(), report.pausedIntervals(), report.inactiveIntervals(),
                report.stateTransitions(), client.isPaused(), client.isWindowActive(), CAPACITY);
        logDistribution("all_scientific", report.all());
        logDistribution("active_unpaused_both_endpoints", report.activeUnpaused());
        if (resources == null) resources = new ResourceSampler();
        resources.log(level);
        var drain = ScientificClientLightQueueDrain.takeWindowMetrics();
        GeoLab.LOGGER.info("GEOLAB_CLIENT_LIGHT_DRAIN calls={} inputs={} attempted={} completed={} budget_stops={} action_cap_stops={} failures={} queue_depth={} queue_peak_depth={} backlog_nonempty_ms={} backlog_nonempty_max_ms={} oldest_action_age_sampled=false oldest_action_age_reason=no_per_action_timestamps budget_ms=2 action_cap=128 preempt_single_action=false subsequent_light_engine_budgeted=false acceptance=false",
                drain.calls(), drain.inputs(), drain.attempted(), drain.completed(), drain.budgetStops(),
                drain.actionCapStops(), drain.failures(), drain.depth(), drain.peakDepth(),
                drain.nonemptyNanos() / 1e6, drain.longestNonemptyNanos() / 1e6);
        logLightTimings("native_action_including_throw", drain.actions());
        logLightTimings("nonempty_drain_including_throw", drain.drains());
    }

    private static void logLightTimings(String population, ScientificClientLightQueueDrain.TimingMetrics stats) {
        GeoLab.LOGGER.info("GEOLAB_CLIENT_LIGHT_TIME population={} samples={} retained={} overwritten={} total_ms={} p50_ms={} p95_ms={} p99_ms={} max_ms={} over_2_ms={} over_50_ms={} over_100_ms={} percentile_scope=retained_latest_4096 strict_thresholds=true metric=client_thread_wall_clock acceptance=false",
                population, stats.samples(), stats.retained(), stats.overwritten(), stats.totalNanos() / 1e6,
                stats.p50Nanos() / 1e6, stats.p95Nanos() / 1e6, stats.p99Nanos() / 1e6,
                stats.maxNanos() / 1e6, stats.over2Millis(), stats.over50Millis(), stats.over100Millis());
    }

    private static void logDistribution(String population, ClientFrameWindow.Distribution stats) {
        GeoLab.LOGGER.info("GEOLAB_CLIENT_FRAME_TAIL population={} frames={} percentile_samples={} p50_ms={} p95_ms={} p99_ms={} max_ms={} over_50_ms={} over_100_ms={} over_250_ms={} metric=flip_to_flip_wall_clock gpu_complete=false acceptance=false",
                population, stats.frames(), stats.percentileSamples(), stats.p50Nanos() / 1e6,
                stats.p95Nanos() / 1e6, stats.p99Nanos() / 1e6, stats.maxNanos() / 1e6,
                stats.over50Millis(), stats.over100Millis(), stats.over250Millis());
    }

    /** Unsupported counters and a missing/reset baseline must never look like zero activity. */
    static long counterDelta(long current, long previous) {
        return current < 0 || previous < 0 || current < previous ? -1 : current - previous;
    }

    /** Read only at the existing report cadence; no chunk, section, or task-queue walks. */
    private static final class ResourceSampler {
        private final MemoryMXBean memory = ManagementFactory.getMemoryMXBean();
        private final GarbageCollectorMXBean[] collectors =
                ManagementFactory.getGarbageCollectorMXBeans().toArray(GarbageCollectorMXBean[]::new);
        private final long[] previousCounts = new long[collectors.length];
        private final long[] previousTimes = new long[collectors.length];
        private final com.sun.management.OperatingSystemMXBean operatingSystem;
        private long previousCpuNanos = -1;
        private long previousSampleNanos;

        private ResourceSampler() {
            var bean = ManagementFactory.getOperatingSystemMXBean();
            operatingSystem = bean instanceof com.sun.management.OperatingSystemMXBean extended ? extended : null;
            reset();
        }

        private void reset() {
            Arrays.fill(previousCounts, -1);
            Arrays.fill(previousTimes, -1);
            previousCpuNanos = -1;
            previousSampleNanos = 0;
        }

        private void log(ClientLevel level) {
            long now = System.nanoTime();
            long elapsed = previousSampleNanos == 0 ? -1 : now - previousSampleNanos;
            MemoryUsage heap = memory.getHeapMemoryUsage();
            long gcCountDelta = collectors.length == 0 ? -1 : 0;
            long gcTimeDelta = collectors.length == 0 ? -1 : 0;
            for (int i = 0; i < collectors.length; i++) {
                long count = collectors[i].getCollectionCount();
                long time = collectors[i].getCollectionTime();
                long countDelta = counterDelta(count, previousCounts[i]);
                long timeDelta = counterDelta(time, previousTimes[i]);
                gcCountDelta = gcCountDelta < 0 || countDelta < 0 ? -1 : gcCountDelta + countDelta;
                gcTimeDelta = gcTimeDelta < 0 || timeDelta < 0 ? -1 : gcTimeDelta + timeDelta;
                previousCounts[i] = count;
                previousTimes[i] = time;
            }
            long cpuNanos = -1;
            double cpuLoad = -1;
            if (operatingSystem != null) {
                try {
                    cpuNanos = operatingSystem.getProcessCpuTime();
                    cpuLoad = operatingSystem.getProcessCpuLoad();
                } catch (RuntimeException ignored) {
                    // Optional VM-specific counters must not interrupt client frames.
                }
            }
            long cpuDelta = counterDelta(cpuNanos, previousCpuNanos);
            int lightQueueDepth = level instanceof ScientificClientLightQueueAccessor access
                    ? access.geolab$lightUpdateQueue().size() : -1;
            GeoLab.LOGGER.info("GEOLAB_CLIENT_RESOURCES sample_seconds={} heap_used_bytes={} heap_committed_bytes={} heap_max_bytes={} gc_collections_delta={} gc_time_delta_ms={} process_cpu_time_ms={} process_cpu_delta_ms={} process_cpu_load={} process_cpu_cores={} client_loaded_chunks={} light_update_queue_depth={} pending_mc_tasks_sampled=false pending_mc_tasks_reason=linear_queue_size unavailable=-1 resource_scope=jvm_process gc_time_is_collector_time=true acceptance=false",
                    elapsed < 0 ? -1.0 : elapsed / 1e9, heap.getUsed(), heap.getCommitted(), heap.getMax(),
                    gcCountDelta, gcTimeDelta, cpuNanos < 0 ? -1.0 : cpuNanos / 1e6,
                    cpuDelta < 0 ? -1.0 : cpuDelta / 1e6, cpuLoad,
                    cpuDelta < 0 || elapsed <= 0 ? -1.0 : (double) cpuDelta / elapsed,
                    level.getChunkSource().getLoadedChunksCount(), lightQueueDepth);
            previousCpuNanos = cpuNanos;
            previousSampleNanos = now;
        }
    }
}
