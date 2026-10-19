import java.nio.file.*;
import java.time.*;
import java.util.*;
import jdk.jfr.consumer.*;

/** Offline evidence only: inclusive stacks are overlapping, execution samples are not waits. */
public class PerfEvidenceJfr {
    static final Map<String, Long> events = new HashMap<>(), categories = new HashMap<>(),
            threads = new HashMap<>(), inclusive = new HashMap<>(), stacks = new HashMap<>(),
            durations = new HashMap<>(), allocations = new HashMap<>(), bins = new HashMap<>();
    static String method(RecordedFrame f) {
        return f.getMethod().getType().getName() + "." + f.getMethod().getName();
    }
    static String category(List<RecordedFrame> frames) {
        String all = frames.stream().map(PerfEvidenceJfr::method).reduce("", (a,b) -> a + "\n" + b);
        if (all.contains("RegionalPlanning") || all.contains("NaturalTerrainField") ||
                all.contains("SeededV4PlanSource") || all.contains("history.") ||
                all.contains("StagedMetrePatch") || all.contains("RegionalAlpine")) return "regional_planning";
        if (all.contains("ScientificNativeChunkFill")) return "native_NOISE";
        if (all.contains("NoiseBasedChunkGenerator.doFill")) return "vanilla_NOISE";
        if (all.contains("AlpineSurfaceFeature")) return "material_FEATURES";
        if (all.contains("ChunkColumnSnapshot") || all.contains("buildChunkSnapshot")) return "snapshot_sampling";
        if (all.contains("world.level.lighting.") || all.contains("ThreadedLevelLightEngine")) return "engine_LIGHT";
        if (all.contains("SurfaceSystem")) return "engine_SURFACE";
        if (all.contains("FindTopSurface") || all.contains("getBaseHeight")) return "height_query";
        if (all.contains("ChunkSerializer") || all.contains("SerializableChunkData") ||
                all.contains("world.level.chunk.storage.") || all.contains("world.level.storage.")) return "storage";
        if (all.contains("CompletableFuture") || all.contains("PriorityConsecutiveExecutor") ||
                all.contains("AbstractQueuedSynchronizer") || all.contains("ConsecutiveExecutor")) return "scheduling_other";
        if (all.contains("com.geolab")) return "geolab_other";
        if (all.contains("net.minecraft")) return "minecraft_other";
        return "runtime_other";
    }
    static void add(Map<String,Long> m, String key, long n) { m.merge(key,n,Long::sum); }
    static void write(Path out, String name, Map<String,Long> values) throws Exception {
        var rows = new ArrayList<>(values.entrySet());
        rows.sort(Map.Entry.<String,Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()));
        var text = new StringBuilder("count_or_value\tkey\n");
        for (var row : rows) text.append(row.getValue()).append('\t').append(row.getKey()).append('\n');
        Files.writeString(out.resolve(name + ".tsv"), text, StandardOpenOption.CREATE_NEW);
    }
    public static void main(String[] args) throws Exception {
        Path input = Path.of(args[0]), out = Path.of(args[3]);
        Instant start = Instant.parse(args[1]), end = Instant.parse(args[2]);
        Files.createDirectories(out);
        long samples = 0, truncated = 0;
        try (var recording = new RecordingFile(input)) {
            while (recording.hasMoreEvents()) {
                var e = recording.readEvent();
                if (e.getStartTime().isBefore(start) || !e.getStartTime().isBefore(end)) continue;
                String type = e.getEventType().getName();
                add(events, type, 1);
                if (type.equals("jdk.ExecutionSample") && e.getStackTrace() != null) {
                    samples++;
                    if (e.getStackTrace().isTruncated()) truncated++;
                    var frames = e.getStackTrace().getFrames();
                    String thread = e.getThread("sampledThread").getJavaName(), cat = category(frames);
                    add(categories, cat, 1); add(threads, thread + " | " + cat, 1);
                    var seen = new HashSet<String>();
                    for (var f : frames) if (seen.add(method(f))) add(inclusive, method(f), 1);
                    add(stacks, thread + " | " + cat + " | " + frames.stream().map(PerfEvidenceJfr::method)
                            .reduce((a,b) -> a + " <- " + b).orElse("empty"), 1);
                    long bin = Duration.between(start, e.getStartTime()).toSeconds() / 5 * 5;
                    add(bins, String.format("%05d",bin) + "s | " + thread + " | " + cat, 1);
                }
                if (type.equals("jdk.JavaMonitorEnter") || type.equals("jdk.ThreadPark") ||
                        type.equals("jdk.GCPhasePause") || type.equals("jdk.GarbageCollection")) {
                    String owner = e.getThread() == null ? "none" : e.getThread().getJavaName();
                    String stack = e.getStackTrace() == null ? "none" : e.getStackTrace().getFrames().stream()
                            .map(PerfEvidenceJfr::method).limit(12).reduce((a,b) -> a + " <- " + b).orElse("empty");
                    add(durations, type + " | " + owner + " | " + stack, e.getDuration().toNanos());
                }
                if (type.equals("jdk.ObjectAllocationSample")) {
                    String object = e.getClass("objectClass").getName();
                    String site = e.getStackTrace() == null ? "none" : e.getStackTrace().getFrames().stream()
                            .map(PerfEvidenceJfr::method).limit(8).reduce((a,b) -> a + " <- " + b).orElse("empty");
                    add(allocations, object + " | " + site, e.getLong("weight"));
                }
            }
        }
        write(out,"events",events); write(out,"categories",categories); write(out,"threads",threads);
        write(out,"inclusive_methods",inclusive); write(out,"stacks",stacks); write(out,"sample_bins",bins);
        write(out,"duration_nanos",durations); write(out,"allocation_sample_weights",allocations);
        Files.writeString(out.resolve("scope.txt"), "input=" + input.toAbsolutePath() + "\nstart=" + start +
                "\nend_exclusive=" + end + "\nsamples=" + samples + "\ntruncated=" + truncated +
                "\nCategories use ordered full-stack classification. Inclusive counts overlap.\n" +
                "Execution samples exclude waiting; allocation weights are statistical, not retained heap.\n",
                StandardOpenOption.CREATE_NEW);
        System.out.println(out + " samples=" + samples + " truncated=" + truncated);
    }
}
