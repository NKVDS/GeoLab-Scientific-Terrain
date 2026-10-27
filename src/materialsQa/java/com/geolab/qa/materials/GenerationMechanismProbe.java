package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.height.ScientificChunkIoAccess;
import com.google.gson.GsonBuilder;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** QA-only native dependency/collection oracle; inert objects, no world or connection. */
public final class GenerationMechanismProbe {
    private static int checks;
    private GenerationMechanismProbe() {}

    public static void run() throws Exception {
        var result = new LinkedHashMap<String, Object>();
        result.put("scope", "native classes with allocated fields; no world, network, renderer or timing acceptance");
        result.put("product_sha256", System.getProperty("geolab.materialsSectionProductSha256"));
        result.put("generation_full_dependencies", dependencies(ChunkPyramid.GENERATION_PYRAMID));
        result.put("loading_full_dependencies", dependencies(ChunkPyramid.LOADING_PYRAMID));

        var memory = fixture(true, 256, 0);
        var memoryBatch = collect(memory);
        check(memoryBatch.size() == 256, "Native memory collection exceeds quota9");
        check(memory.sender().isPending(new ChunkPos(0, 0).pack()) == false, "Collected entry removed");
        var network = fixture(false, 256, 0);
        check(collect(network).size() == 9, "Native network collection respects quota9");
        result.put("native_memory_ready256_quota9_collected", memoryBatch.size());
        result.put("native_network_ready256_quota9_collected", 9);

        var prototypeRows = new ArrayList<Map<String, Object>>();
        for (int quota : new int[]{1, 9, 13, 64}) {
            var fixture = fixture(true, 256, 7);
            var emitted = new HashSet<Long>();
            int largest = 0, batches = 0;
            while (emitted.size() < 256) {
                var available = collect(fixture);
                // Counterfactual adapter over the actual native selection/removal:
                // defer the sorted suffix without dropping it or changing readiness.
                var accepted = deferSuffix(fixture.sender(), available, quota);
                largest = Math.max(largest, accepted.size()); batches++;
                check(!accepted.isEmpty() && accepted.size() <= quota, "Bounded forward progress");
                int previousDistance = -1;
                for (var chunk : accepted) {
                    long key = chunk.getPos().pack();
                    check(emitted.add(key), "No duplicate emission");
                    check(!fixture.sender().isPending(key), "Emitted key no longer pending");
                    int distance = new ChunkPos(0, 0).distanceSquared(chunk.getPos());
                    check(distance >= previousDistance, "Native nearest-ready order retained");
                    previousDistance = distance;
                }
                for (long key : fixture.readyKeys())
                    check(fixture.sender().isPending(key) != emitted.contains(key), "Exact pending partition");
                for (long key : fixture.blockedKeys())
                    check(fixture.sender().isPending(key), "Unready chunk remains pending");
                check(batches <= 256, "Finite drain");
            }
            check(largest == quota, "Quota exercised");
            check(collect(fixture).isEmpty(), "Unready entries never sent");
            prototypeRows.add(Map.of("quota", quota, "largest_batch", largest,
                    "collection_rounds", batches, "emitted_unique", emitted.size(),
                    "blocked_still_pending", fixture.blockedKeys().size()));
        }
        result.put("qa_only_bounded_suffix_prototype", prototypeRows);
        result.put("qa_only_swept_region_frontier", SweptRegionFrontierPrototype.verify());
        result.put("workload", Map.of("view_radius", 32, "square_envelope_chunks", 65 * 65,
                "speed_blocks_per_second", 33.5, "axis_new_chunks_per_second", 65 * 33.5 / 16,
                "diagonal_continuum_new_chunks_per_second", 65 * 33.5 * Math.sqrt(2) / 16,
                "meaning", "conservative square-window continuum frontier; not exact native tracking shape or a benchmark"));
        result.put("assertions", checks);
        Files.writeString(Path.of("generation-mechanism-result.json"),
                new GsonBuilder().setPrettyPrinting().create().toJson(result));
        GeoLab.LOGGER.info("GENERATION_MECHANISM_PROBE_OK assertions={} native_memory_batch=256 native_network_batch=9 bounded_prototype_max=64 world_started=false actual_send=false client_performance=unverified", checks);
    }

    private static List<Map<String, Object>> dependencies(ChunkPyramid pyramid) {
        var rows = new ArrayList<Map<String, Object>>();
        var full = pyramid.getStepTo(ChunkStatus.FULL);
        for (var status : ChunkStatus.getStatusList()) {
            int radius = full.getAccumulatedRadiusOf(status);
            check(radius >= 0, "Nonnegative dependency radius");
            rows.add(Map.of("status", status.getName(), "full_accumulated_radius", radius,
                    "one_target_square_positions", (2 * radius + 1) * (2 * radius + 1),
                    "target16x8_union_square_positions", (16 + 2 * radius) * (8 + 2 * radius)));
        }
        return rows;
    }

    private record Fixture(PlayerChunkSender sender, ChunkMap map, Set<Long> readyKeys, Set<Long> blockedKeys) {}

    private static Fixture fixture(boolean memory, int readyCount, int blockedCount) throws Exception {
        return fixture(memory, readyCount, blockedCount, null, 9f);
    }

    public static int verifyScientificSendBudget(ServerLevel scientific, ServerLevel ordinary) throws Exception {
        int startChecks = checks;
        check(((ScientificChunkIoAccess) scientific.getChunkSource().chunkMap).geolab$boundedChunkIo(), "Scientific scope active");
        check(!((ScientificChunkIoAccess) ordinary.getChunkSource().chunkMap).geolab$boundedChunkIo(), "Ordinary scope excluded");
        for (boolean memory : new boolean[]{true, false}) {
            for (int quota : new int[]{1, 9, 64}) {
                // Network selection can stop behind closer unready keys; test
                // readiness preservation with the native local ready-first path.
                var fixture = fixture(memory, 256, memory ? 16 : 0, scientific, quota);
                var emitted = new HashSet<Long>();
                int rounds = 0, previousDistance = -1;
                while (emitted.size() < fixture.readyKeys().size()) {
                    var batch = collect(fixture);
                    check(!batch.isEmpty() && batch.size() <= Math.min(quota, ScientificChunkIoAccess.MAX_SEND_BATCH),
                            "Actual transformed sender respects quota and tall batch cap");
                    for (var chunk : batch) {
                        long key = chunk.getPos().pack();
                        int distance = new ChunkPos(0, 0).distanceSquared(chunk.getPos());
                        check(emitted.add(key), "Actual sender has no duplicates");
                        check(distance >= previousDistance, "Actual sender retains nearest-ready order across batches");
                        previousDistance = distance;
                    }
                    for (long key : fixture.readyKeys())
                        check(fixture.sender().isPending(key) != emitted.contains(key), "Actual pending partition is exact");
                    for (long key : fixture.blockedKeys())
                        check(fixture.sender().isPending(key), "Unready entries remain pending");
                    check(++rounds <= 256, "Actual sender drains in bounded rounds");
                }
                check(collect(fixture).isEmpty(), "Actual sender never emits blocked entries");
            }
            var fixture = fixture(memory, 256, 0, ordinary, 9f);
            check(collect(fixture).size() == (memory ? 256 : 9), "Ordinary native batch behavior preserved");
        }
        GeoLab.LOGGER.info("SCIENTIFIC_SEND_BUDGET_OK checks={} actual_transformed_collection=true max_batch={} ready=256 no_loss=true ordinary_native_preserved=true actual_network_send=false",
                checks - startChecks, ScientificChunkIoAccess.MAX_SEND_BATCH);
        return checks - startChecks;
    }

    private static Fixture fixture(boolean memory, int readyCount, int blockedCount, ServerLevel level, float quota) throws Exception {
        var map = allocate(ChunkMap.class);
        set(map, "level", level);
        var holders = new Long2ObjectLinkedOpenHashMap<ChunkHolder>();
        set(map, "visibleChunkMap", holders);
        var sender = new PlayerChunkSender(memory);
        set(sender, "batchQuota", quota);
        var ready = new HashSet<Long>(); var blocked = new HashSet<Long>();
        for (int i = 0; i < readyCount + blockedCount; i++) {
            var pos = new ChunkPos(i % 16, i / 16);
            var chunk = allocate(LevelChunk.class); set(chunk, "chunkPos", pos);
            var holder = allocate(ChunkHolder.class);
            set(holder, "tickingChunkFuture", CompletableFuture.completedFuture(ChunkResult.of(chunk)));
            boolean isReady = i < readyCount;
            set(holder, "sendSync", isReady ? CompletableFuture.completedFuture(null) : new CompletableFuture<>());
            holders.put(pos.pack(), holder); sender.markChunkPendingToSend(chunk);
            (isReady ? ready : blocked).add(pos.pack());
        }
        return new Fixture(sender, map, Set.copyOf(ready), Set.copyOf(blocked));
    }

    @SuppressWarnings("unchecked")
    private static List<LevelChunk> collect(Fixture fixture) throws Exception {
        Method method = PlayerChunkSender.class.getDeclaredMethod("collectChunksToSend", ChunkMap.class, ChunkPos.class);
        method.setAccessible(true);
        return (List<LevelChunk>) method.invoke(fixture.sender(), fixture.map(), new ChunkPos(0, 0));
    }

    private static List<LevelChunk> deferSuffix(PlayerChunkSender sender, List<LevelChunk> nativeBatch, int quota) {
        if (quota < 1 || quota > 64) throw new IllegalArgumentException("Prototype quota outside native range");
        int accepted = Math.min(quota, nativeBatch.size());
        for (int i = accepted; i < nativeBatch.size(); i++) sender.markChunkPendingToSend(nativeBatch.get(i));
        return List.copyOf(nativeBatch.subList(0, accepted));
    }

    @SuppressWarnings("unchecked")
    private static <T> T allocate(Class<T> type) throws Exception {
        Field singleton = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe"); singleton.setAccessible(true);
        Object unsafe = singleton.get(null);
        return (T) unsafe.getClass().getMethod("allocateInstance", Class.class).invoke(unsafe, type);
    }

    private static void set(Object target, String name, Object value) throws Exception {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try { Field field = type.getDeclaredField(name); field.setAccessible(true); field.set(target, value); return; }
            catch (NoSuchFieldException absent) { }
        }
        throw new NoSuchFieldException(name);
    }

    private static void check(boolean condition, String description) {
        checks++;
        if (!condition) throw new AssertionError(description);
    }
}
