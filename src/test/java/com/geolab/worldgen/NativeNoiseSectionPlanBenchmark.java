package com.geolab.worldgen;

import com.geolab.worldgen.height.*;
import com.geolab.worldgen.metre.NativeMetreColumnSource;
import com.geolab.worldgen.natural.*;
import com.google.gson.GsonBuilder;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/** Uniform distribution and exact material-selection cost only; no engine writes or throughput acceptance. */
public final class NativeNoiseSectionPlanBenchmark {
    public static void main(String[] args) throws Exception {
        long seed = args.length > 0 ? Long.parseLong(args[0]) : 73;
        String run = args.length > 1 ? args[1] : "current";
        boolean boundary = args.length > 2 && Boolean.parseBoolean(args[2]);
        if (!run.matches("[a-zA-Z0-9_-]+")) throw new IllegalArgumentException("Invalid run identity");
        var output = Path.of("build", "noise-section-plan-" + run + ".json");
        if (Files.exists(output)) throw new IllegalStateException("Refusing to overwrite a prior measurement");
        var defaults = NaturalExtensionRegistry.defaults();
        var options = ScientificGenerationOptions.regionalAlpineMaterials(defaults.naturalSelections(), defaults.definitionsFingerprint());
        long start = System.nanoTime();
        var source = new RegionalAlpinePlanSource(options);
        var prepared = source.prepare(seed);
        var world = prepared.frozen().world();
        var pending = ScientificPlanningLifecycle.planning(world.fingerprint(), ScientificPlanningBootstrap.pendingApproval(world));
        var bridge = ScientificPublicationBootstrap.preparePublication(seed, TallWorldWorldMetadata.from(TallWorldSpec.scientificBareRock()),
                pending, prepared.frozen(), prepared.candidates(), prepared.observations(), prepared.peakRidges());
        var bind = ScientificGenerationBridge.class.getDeclaredMethod("bindRegions", ScientificGenerationBridge.RegionalPlanSource.class);
        bind.setAccessible(true);
        bind.invoke(bridge, (ScientificGenerationBridge.RegionalPlanSource) (s, r) -> source.prepare(s, new NaturalMetrePlanSource.RegionKey(r.x(), r.z())));
        double preparationMs = (System.nanoTime() - start) / 1e6;
        int[][] coordinates = boundary ? new int[][]{{8,8},{23,15},{-1,-1},{0,31},{0,32},{0,-33}}
                : new int[][]{{8,8},{23,15},{-1,-1},{0,31}};
        var results = new ArrayList<Object>();
        for (var coordinate : coordinates) {
            long snapshotStart = System.nanoTime();
            var snapshot = bridge.chunkSnapshot(coordinate[0], coordinate[1]);
            snapshot.requireHeightfield();
            var columns = new ArrayList<NativeMetreColumnSource.Column>(256);
            for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) columns.add(snapshot.column(x, z));
            double snapshotMs = (System.nanoTime() - snapshotStart) / 1e6;
            long compileStart = System.nanoTime();
            var plan = NativeNoiseSectionPlan.compile(columns, snapshot.minY(), snapshot.maxYExclusive(), -1024);
            double compileMs = (System.nanoTime() - compileStart) / 1e6;
            snapshot.requireLive();
            var referenceMs = new ArrayList<Double>();
            var compiledMs = new ArrayList<Double>();
            var referenceCpuMs = new ArrayList<Double>();
            var compiledCpuMs = new ArrayList<Double>();
            long checksum = 0;
            for (int repetition = 0; repetition < 3; repetition++) {
                long a, b;
                if (repetition % 2 == 0) {
                    a = time(() -> reference(columns, snapshot.minY(), snapshot.maxYExclusive()), referenceMs, referenceCpuMs);
                    b = time(() -> compiled(plan, snapshot.minY(), snapshot.maxYExclusive()), compiledMs, compiledCpuMs);
                } else {
                    b = time(() -> compiled(plan, snapshot.minY(), snapshot.maxYExclusive()), compiledMs, compiledCpuMs);
                    a = time(() -> reference(columns, snapshot.minY(), snapshot.maxYExclusive()), referenceMs, referenceCpuMs);
                }
                if (a != b) throw new AssertionError("NOISE selection stream differs");
                checksum = a;
            }
            snapshot.requireLive();
            var stats = plan.statistics();
            var row = new LinkedHashMap<String, Object>();
            row.put("chunk_x", coordinate[0]); row.put("chunk_z", coordinate[1]);
            row.put("snapshot_ms_including_cold_region_if_needed", snapshotMs);
            row.put("compile_ms", compileMs);
            row.put("air_sections", stats.airSections()); row.put("uniform_occupied_sections", stats.uniformOccupiedSections());
            row.put("mixed_sections", stats.mixedSections()); row.put("compressed_noise_runs", stats.runs());
            row.put("reference_selection_ms", referenceMs); row.put("compiled_selection_ms", compiledMs);
            row.put("reference_selection_thread_cpu_ms", referenceCpuMs); row.put("compiled_selection_thread_cpu_ms", compiledCpuMs);
            row.put("selection_checksum", Long.toUnsignedString(checksum, 16));
            results.add(row);
        }
        var record = new LinkedHashMap<String, Object>();
        record.put("recorded_at", java.time.OffsetDateTime.now(java.time.ZoneId.of("Asia/Shanghai")).toString());
        record.put("run", run); record.put("seed", seed); record.put("model", options.modelId());
        record.put("scope", "approved immutable snapshots and NOISE material selection only; no storage, FEATURES, lighting, client or chunk throughput");
        record.put("acceptance", false); record.put("bulk_palette", false);
        record.put("prepared_and_compiled_ms", preparationMs);
        record.put("world_recipe_fingerprint", world.fingerprint()); record.put("approval_fingerprint", bridge.approvalFingerprint());
        var jar = Path.of("build/libs/geolab-0.3.8-playtest.4.jar");
        record.put("product_sha256", java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(jar))));
        record.put("chunks", results);
        Files.writeString(output, new GsonBuilder().setPrettyPrinting().create().toJson(record) + "\n", StandardOpenOption.CREATE_NEW);
        System.out.println("NOISE_SECTION_PLAN_BENCHMARK_SAVED run=" + run + " seed=" + seed + " path=" + output + " acceptance=false bulk_palette=false");
    }

    private static long time(java.util.function.LongSupplier action, List<Double> wall, List<Double> cpu) {
        var bean = ManagementFactory.getThreadMXBean();
        long beforeCpu = bean.isCurrentThreadCpuTimeSupported() && bean.isThreadCpuTimeEnabled() ? bean.getCurrentThreadCpuTime() : -1;
        long start = System.nanoTime(), result = action.getAsLong();
        wall.add((System.nanoTime() - start) / 1e6);
        cpu.add(beforeCpu < 0 ? null : (bean.getCurrentThreadCpuTime() - beforeCpu) / 1e6);
        return result;
    }

    private static long reference(List<NativeMetreColumnSource.Column> columns, int min, int max) {
        long hash = 1;
        for (int y = max - 1; y >= min; y--) for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            var material = NativeNoiseSectionPlanTest.reference(columns.get(z * 16 + x), y, -1024);
            if (material != ScientificNativeChunkFill.NoiseMaterial.AIR) hash = hash * 31 + material.ordinal();
        }
        return hash;
    }

    private static long compiled(NativeNoiseSectionPlan plan, int min, int max) {
        long hash = 1;
        var cursors = new NativeNoiseSectionPlan.DescendingCursor[256];
        for (int i = 0; i < 256; i++) cursors[i] = plan.cursor(i);
        for (int first = max - 16; first >= min; first -= 16) {
            var uniform = plan.uniformMaterial(first);
            if (uniform == ScientificNativeChunkFill.NoiseMaterial.AIR) continue;
            for (int y = first + 15; y >= first; y--) for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                var material = uniform == null ? cursors[z * 16 + x].at(y) : uniform;
                if (material != ScientificNativeChunkFill.NoiseMaterial.AIR) hash = hash * 31 + material.ordinal();
            }
        }
        return hash;
    }
}
