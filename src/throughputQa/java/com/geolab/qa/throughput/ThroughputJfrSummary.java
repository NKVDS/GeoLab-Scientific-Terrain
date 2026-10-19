package com.geolab.qa.throughput;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import jdk.jfr.consumer.RecordingFile;

/** Read-only structured JFR analysis; excludes startup and final save from chunk samples. */
public final class ThroughputJfrSummary {
    public static void main(String[] args) throws Exception {
        Path root = Path.of(args[0]);
        var result = JsonParser.parseString(Files.readString(root.resolve("throughput-result.json"))).getAsJsonObject();
        Instant start, end;
        if (result.has("started_at")) {
            start = Instant.parse(result.get("started_at").getAsString());
            end = Instant.parse(result.get("finished_at").getAsString());
        } else {
            // First frozen baseline predates structured wall-clock fields.
            if (!result.get("run").getAsString().equals("baseline-20261007-a")) throw new IllegalStateException("No phase boundaries");
            start = Instant.parse("2026-10-07T02:16:30.027Z");
            end = Instant.parse("2026-10-07T02:17:11.145Z");
        }
        Map<String, Long> methods = new HashMap<>(), categories = new HashMap<>(), threads = new HashMap<>();
        long samples = 0;
        try (var recording = new RecordingFile(root.resolve("throughput.jfr"))) {
            while (recording.hasMoreEvents()) {
                var event = recording.readEvent();
                if (!event.getEventType().getName().equals("jdk.ExecutionSample") || event.getStackTrace() == null
                        || event.getStartTime().isBefore(start) || event.getStartTime().isAfter(end)) continue;
                samples++;
                var frames = event.getStackTrace().getFrames();
                var top = frames.getFirst().getMethod();
                methods.merge(top.getType().getName() + "." + top.getName(), 1L, Long::sum);
                threads.merge(event.getThread("sampledThread").getJavaName(), 1L, Long::sum);
                String category = "other";
                for (var frame : frames) {
                    String type = frame.getMethod().getType().getName(), name = frame.getMethod().getName();
                    if (type.equals("com.geolab.worldgen.AlpineSurfaceFeature")) { category = "native_material_FEATURES"; break; }
                    if (type.equals("net.minecraft.world.level.levelgen.SurfaceSystem")) { category = "engine_SURFACE"; break; }
                    if (type.equals("net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator") && name.startsWith("doFill")) { category = "engine_NOISE"; break; }
                    if (type.startsWith("com.geolab.worldgen.natural.NaturalTerrainField")) { category = "regional_terrain_sampling"; break; }
                    if (type.startsWith("net.minecraft.world.level.lighting.")) { category = "engine_LIGHT"; break; }
                }
                categories.merge(category, 1L, Long::sum);
            }
        }
        var output = new LinkedHashMap<String, Object>();
        output.put("run", result.get("run").getAsString());
        output.put("started_at", start.toString()); output.put("finished_at", end.toString());
        output.put("execution_samples", samples);
        output.put("categories", sorted(categories)); output.put("threads", sorted(threads));
        var topMethods = new LinkedHashMap<String, Long>();
        sorted(methods).entrySet().stream().limit(30).forEach(e -> topMethods.put(e.getKey(), e.getValue()));
        output.put("top_methods", topMethods);
        output.put("scope", "statistical CPU samples only; stage futures additionally include waits; not acceptance");
        String json = new GsonBuilder().setPrettyPrinting().create().toJson(output);
        Files.writeString(root.resolve("throughput-jfr-summary.json"), json, StandardOpenOption.CREATE_NEW);
        System.out.println(json);
    }
    private static LinkedHashMap<String, Long> sorted(Map<String, Long> map) {
        var result = new LinkedHashMap<String, Long>();
        map.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed()).forEach(e -> result.put(e.getKey(), e.getValue()));
        return result;
    }
}
