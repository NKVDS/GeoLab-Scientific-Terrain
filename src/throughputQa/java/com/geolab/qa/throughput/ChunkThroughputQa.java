package com.geolab.qa.throughput;

import com.geolab.GeoLab;
import com.geolab.worldgen.ScientificChunkMapRuntimeBinder;
import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.height.ScientificPlanningAccess;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.performance.ChunkGenerationMetrics.Stage;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.function.Supplier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.Ticket;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Bounded saturation diagnostic, not a client flight or 32-radius coverage test. */
@Mod("geolab_throughput_qa")
public final class ChunkThroughputQa {
    private static final Set<Long> TARGETS = ConcurrentHashMap.newKeySet();
    private static final Set<Long> FRESH = ConcurrentHashMap.newKeySet();
    private static final Map<Long, Long> READY = new ConcurrentHashMap<>();
    private static final AtomicLongArray COUNTS = new AtomicLongArray(Stage.values().length);
    private static final AtomicLongArray NANOS = new AtomicLongArray(Stage.values().length);
    private static final ArrayList<Long> TICKS = new ArrayList<>();
    private static final long LOADED = System.nanoTime();
    private static volatile ServerLevel level;
    private static volatile String failure;
    private static long started, finished, tickStart;
    private static volatile boolean done;
    private static String productSha, profile;
    private static boolean nativeEnabled;
    private static java.util.Optional<Boolean> worldNativeChoice = java.util.Optional.empty();
    private static Instant startedAt, finishedAt;
    private static final Map<String, String> CONTENT = new LinkedHashMap<>();
    private static final Map<String, Long> ROCK_COUNTS = new LinkedHashMap<>();
    private static final Map<Integer, String> ROCK_STATES = new LinkedHashMap<>();
    private static final boolean REOPEN = Boolean.getBoolean("geolab.throughputReopen");
    private static final Map<String, Object> SNAPSHOTS = new LinkedHashMap<>();
    private static final Map<String, Long> REGENERATED = new ConcurrentHashMap<>();
    private static JsonObject baseline;
    private static String baselineReceiptSha, savedIdentity, savedPlanning;
    private static boolean readFromSave;
    private static long orientedRockBlocks;
    private static boolean savedTargetsVerified;
    private static final int ORIGIN_X = Integer.parseInt(System.getProperty("geolab.throughputOriginX", "8"));
    private static final int ORIGIN_Z = Integer.parseInt(System.getProperty("geolab.throughputOriginZ", "8"));

    public ChunkThroughputQa() {
        String run = System.getProperty("geolab.throughputRun", "");
        Path root = Path.of("").toAbsolutePath().normalize();
        if (!Boolean.getBoolean("geolab.chunkThroughputProbe") || !run.matches("[a-zA-Z0-9_-]{1,64}")
                || !root.endsWith(Path.of("run-chunk-throughput-probe/trials").resolve(run)))
            throw new IllegalStateException("Throughput probe isolation denied");
        try {
            SavedWorldReopenProof.requireSafeRoot(root, run);
            if (REOPEN) {
                baseline = SavedWorldReopenProof.preflight(root, run);
                baselineReceiptSha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                        .digest(Files.readAllBytes(root.resolve("throughput-result.json"))));
            } else if (Files.exists(root.resolve(SavedWorldReopenProof.WORLD_NAME).resolve("level.dat"))) {
                throw new IllegalStateException("Fresh throughput trial refuses existing level.dat");
            }
        } catch (Exception error) { throw new IllegalStateException("Throughput save isolation/preflight denied", error); }
        for (var target : SavedWorldReopenProof.targets(ORIGIN_X, ORIGIN_Z)) TARGETS.add(target.pack());
        NeoForge.EVENT_BUS.addListener(ChunkThroughputQa::onStarted);
        NeoForge.EVENT_BUS.addListener(ChunkThroughputQa::onPreTick);
        NeoForge.EVENT_BUS.addListener(ChunkThroughputQa::onTick);
        NeoForge.EVENT_BUS.addListener(ChunkThroughputQa::onStopped);
    }

    private static void onStarted(ServerStartedEvent event) {
        try {
            level = event.getServer().overworld();
            int structureSets = level.getChunkSource().getGeneratorState().possibleStructureSets().size();
            if (structureSets != 0) throw new IllegalStateException("Current scientific preset structure support changed: " + structureSets);
            GeoLab.LOGGER.info("SCIENTIFIC_STRUCTURE_ROUTE_OK possible_structure_sets=0 current_preset_only=true arbitrary_structure_support=false");
            Path expectedWorld = Path.of("").toAbsolutePath().normalize().resolve(SavedWorldReopenProof.WORLD_NAME);
            if (!event.getServer().getWorldPath(LevelResource.ROOT).toRealPath().equals(expectedWorld))
                throw new IllegalStateException("Actual server world path mismatch");
            Path artifact = Path.of(GeoLab.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            if (!Files.isRegularFile(artifact)) throw new IllegalStateException("Packaged product required");
            productSha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(artifact)));
            var identity = (TallWorldIdentityAccess) event.getServer().getWorldData();
            readFromSave = identity.geolab$readFromSave();
            if (readFromSave != REOPEN) throw new IllegalStateException(REOPEN ? "Reopen created a fresh world" : "Existing save loaded");
            identity.geolab$tallIdentity().orElseThrow().requireMatches(TallWorldSpec.scientificBareRock());
            savedIdentity = identity.geolab$tallIdentity().orElseThrow().toString();
            var lifecycle = ((ScientificPlanningAccess) event.getServer().getWorldData()).geolab$scientificPlanningLifecycle().orElseThrow();
            savedPlanning = lifecycle.toString();
            if (!lifecycle.usable() || level.getHeight() != 8192 || level.getMinY() != -2048 || level.getSeed() != 73)
                throw new IllegalStateException("Default scientific world not approved");
            profile = ScientificChunkMapRuntimeBinder.profileFor((NoiseBasedChunkGenerator) level.getChunkSource().getGenerator());
            var generator = (NoiseBasedChunkGenerator) level.getChunkSource().getGenerator();
            var configured = (com.geolab.worldgen.HornPeakDensityFunction) generator.generatorSettings().value().noiseRouter().finalDensity();
            worldNativeChoice = configured.nativeFill();
            nativeEnabled = worldNativeChoice.orElseGet(() -> Boolean.getBoolean("geolab.experimentalNativeFill"));
            for (var horn : ScientificChunkMapRuntimeBinder.findDensities(level.getChunkSource().randomState()))
                if (!horn.nativeFill().equals(worldNativeChoice)) throw new IllegalStateException("RandomState lost saved native setting");
            if (!profile.equals(Files.readString(Path.of("expected-profile.txt")).trim())
                    || !ScientificGenerationOptions.fromProfile(profile).isRegionalAlpineMaterials())
                throw new IllegalStateException("Default material profile mismatch");
            if (REOPEN) {
                requireBaseline("product_sha256", productSha);
                requireBaseline("profile", profile);
                requireBaseline("saved_world_identity", savedIdentity);
                requireBaseline("saved_planning_lifecycle", savedPlanning);
                if (baseline.get("target_origin_x").getAsInt() != ORIGIN_X || baseline.get("target_origin_z").getAsInt() != ORIGIN_Z)
                    throw new IllegalStateException("Reopen target rectangle differs from saved baseline");
                var gson = new GsonBuilder().serializeNulls().create();
                if (!baseline.get("world_native_fill_choice").equals(gson.toJsonTree(worldNativeChoice.orElse(null)))
                        || baseline.get("native_enabled").getAsBoolean() != nativeEnabled)
                    throw new IllegalStateException("Saved native execution option changed");
                boolean singleton = com.geolab.worldgen.ScientificSingletonPackPolicy.enabled(
                        System.getProperty(com.geolab.worldgen.ScientificSingletonPackPolicy.PROPERTY));
                if (baseline.get("singleton_pack_selected").getAsBoolean() != singleton)
                    throw new IllegalStateException("Reopen runtime singleton execution option changed");
            }
            started = System.nanoTime();
            startedAt = Instant.now();
            for (long key : TARGETS) level.getChunkSource().addTicket(new Ticket(TicketType.PLAYER_LOADING, 32), ChunkPos.unpack(key));
            GeoLab.LOGGER.info("GEOLAB_THROUGHPUT_TRIAL_STARTED sha256={} targets={} view_distance=32 native={} startup_since_mod_ms={} profile={} client=false acceptance=false",
                    productSha, TARGETS.size(), nativeEnabled, (started - LOADED) / 1e6, profile);
            if (Boolean.getBoolean("geolab.throughputEvidence")) startEvidenceSampler();
            Thread watchdog = new Thread(() -> {
                long deadlineSeconds = Long.getLong("geolab.throughputDeadlineSeconds", 600L);
                try { Thread.sleep(Math.multiplyExact(deadlineSeconds, 1000L)); } catch (InterruptedException ignored) { return; }
                if (!done) { failure = deadlineSeconds + " second diagnostic deadline exceeded"; event.getServer().halt(false); }
            }, "GeoLab-throughput-QA-watchdog");
            watchdog.setDaemon(true);
            watchdog.start();
        } catch (Throwable error) {
            failure = error.toString();
            GeoLab.LOGGER.error("GEOLAB_THROUGHPUT_TRIAL_FAILED", error);
            event.getServer().halt(false);
        }
    }

    private static final java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.atomic.LongAdder>
            QUERY_COUNTS = new java.util.concurrent.ConcurrentHashMap<>(), QUERY_NANOS = new java.util.concurrent.ConcurrentHashMap<>();

    public static void queryEvidence(String kind, long nanos) {
        QUERY_COUNTS.computeIfAbsent(kind, ignored -> new java.util.concurrent.atomic.LongAdder()).increment();
        QUERY_NANOS.computeIfAbsent(kind, ignored -> new java.util.concurrent.atomic.LongAdder()).add(nanos);
    }

    /** QA-only bounded snapshots include parked threads; JFR execution samples do not. */
    private static void startEvidenceSampler() {
        Thread sampler = new Thread(() -> {
            var bean = java.lang.management.ManagementFactory.getThreadMXBean();
            for (int sample = 0; sample < 12 && !done; sample++) {
                try {
                    Thread.sleep(15_000);
                    if (done) return;
                    var evidence = new LinkedHashMap<String, Object>();
                    evidence.put("at", Instant.now().toString());
                    evidence.put("product_sha256", productSha);
                    evidence.put("ready_targets", READY.size());
                    evidence.put("fresh_noise_targets", FRESH.size());
                    var observations = new ArrayList<Map<String, Object>>();
                    for (var entry : Thread.getAllStackTraces().entrySet()) {
                        var thread = entry.getKey();
                        if (!(thread.getName().contains("GeoLab") || thread.getName().contains("Worker")
                                || thread.getName().equals("Server thread") || thread.getName().contains("wgen"))) continue;
                        var item = new LinkedHashMap<String, Object>();
                        item.put("id", thread.threadId()); item.put("name", thread.getName());
                        item.put("state", thread.getState().toString());
                        item.put("cpu_nanos", bean.isThreadCpuTimeSupported() ? bean.getThreadCpuTime(thread.threadId()) : -1);
                        item.put("stack", java.util.Arrays.stream(entry.getValue()).map(Object::toString).toList());
                        observations.add(item);
                    }
                    evidence.put("threads", observations);
                    Path root = Path.of("perf-evidence");
                    Files.createDirectories(root);
                    Files.writeString(root.resolve("threads-" + sample + ".json"),
                            new GsonBuilder().setPrettyPrinting().create().toJson(evidence), StandardOpenOption.CREATE_NEW);
                    // A live dump survives a later interrupted launch; never overwrite the original JFR.
                    for (var recording : jdk.jfr.FlightRecorder.getFlightRecorder().getRecordings())
                        if (recording.getState() == jdk.jfr.RecordingState.RUNNING)
                            recording.dump(root.resolve("live-" + sample + "-" + recording.getId() + ".jfr"));
                } catch (InterruptedException stopped) { return; }
                catch (Exception diagnosticFailure) { GeoLab.LOGGER.warn("QA_PERF_EVIDENCE_FAILED", diagnosticFailure); }
            }
        }, "GeoLab-throughput-evidence");
        sampler.setDaemon(true);
        sampler.start();
    }

    public static CompletableFuture<ChunkAccess> stage(ServerLevel world, ChunkAccess chunk, Stage stage,
            Supplier<CompletableFuture<ChunkAccess>> work) {
        if (REOPEN && !done && world.dimension().equals(Level.OVERWORLD) && TARGETS.contains(chunk.getPos().pack())
                && (stage == Stage.NOISE || stage == Stage.SURFACE || stage == Stage.FEATURES)) {
            REGENERATED.merge(stage + ":" + chunk.getPos(), 1L, Long::sum);
            failure = "Saved target regeneration attempted: " + stage + " " + chunk.getPos();
            return CompletableFuture.failedFuture(new IllegalStateException(failure));
        }
        if (world != level || started == 0 || done) return work.get();
        if (stage == Stage.NOISE && TARGETS.contains(chunk.getPos().pack())
                && !chunk.getPersistedStatus().isOrAfter(ChunkStatus.NOISE)) FRESH.add(chunk.getPos().pack());
        long start = System.nanoTime();
        try {
            return work.get().whenComplete((result, error) -> {
                COUNTS.incrementAndGet(stage.ordinal());
                NANOS.addAndGet(stage.ordinal(), System.nanoTime() - start);
                if (error != null) failure = stage + ": " + error;
            });
        } catch (RuntimeException | Error error) { failure = stage + ": " + error; throw error; }
    }

    public static void ready(ServerLevel world, LevelChunk chunk) {
        if (world != level || started == 0 || !TARGETS.contains(chunk.getPos().pack())) return;
        if (!chunk.isLightCorrect() || chunk.getSections().length != 512 || chunk.getPersistedStatus() != ChunkStatus.FULL)
            failure = "Send-ready chunk has incomplete lighting/status/height: " + chunk.getPos();
        READY.putIfAbsent(chunk.getPos().pack(), System.nanoTime() - started);
    }

    private static void onPreTick(ServerTickEvent.Pre event) { if (level != null && !done) tickStart = System.nanoTime(); }
    private static void onTick(ServerTickEvent.Post event) {
        if (level == null || done || started == 0) return;
        if (TICKS.size() < 100_000 && tickStart != 0) TICKS.add(System.nanoTime() - tickStart);
        if (REOPEN) for (long key : TARGETS) {
            var pos = ChunkPos.unpack(key);
            var loaded = level.getChunkSource().getChunkNow(pos.x(), pos.z());
            if (loaded != null && loaded.isLightCorrect() && loaded.getPersistedStatus() == ChunkStatus.FULL) ready(level, loaded);
        }
        if (failure != null || READY.size() == TARGETS.size()) {
            finished = System.nanoTime();
            finishedAt = Instant.now();
            done = true;
            GeoLab.LOGGER.info("GEOLAB_THROUGHPUT_TRIAL_FINISHED ready={} fresh={} targets={} elapsed_ms={} failure={} acceptance=false",
                    READY.size(), FRESH.size(), TARGETS.size(), (finished - started) / 1e6, failure);
            if (failure == null && READY.size() == TARGETS.size()) try {
                // Content verification deliberately runs after the timed interval.
                for (var rock : com.geolab.worldgen.geology.ScientificRockType.values()) {
                    ROCK_COUNTS.put(rock.blockId(), 0L);
                    for (var state : com.geolab.GeoLabRockBlocks.block(rock).getStateDefinition().getPossibleStates())
                        ROCK_STATES.put(Block.getId(state), rock.blockId());
                }
                for (long key : TARGETS.stream().sorted().toList()) {
                    var pos = ChunkPos.unpack(key);
                    LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x(), pos.z());
                    if (chunk == null) throw new IllegalStateException("Completed target unloaded");
                    CONTENT.put(pos.toString(), contentHash(chunk));
                    var snapshot = SavedWorldReopenProof.snapshot(chunk);
                    SNAPSHOTS.put(pos.toString(), snapshot);
                    for (Object count : ((Map<?, ?>) snapshot.get("dedicated_rock_axis_counts")).values())
                        orientedRockBlocks += ((Number) count).longValue();
                }
                if (ScientificGenerationOptions.fromProfile(profile).usesDedicatedRocks() && orientedRockBlocks == 0)
                    throw new IllegalStateException("Dedicated-rock profile has no oriented rock axis evidence in targets");
                if (REOPEN) {
                    var gson = new GsonBuilder().create();
                    if (!baseline.get("semantic_block_and_height_hashes").equals(gson.toJsonTree(CONTENT)))
                        throw new IllegalStateException("Saved block/height hashes changed");
                    if (!baseline.get("save_reopen_chunk_snapshots").equals(gson.toJsonTree(SNAPSHOTS)))
                        throw new IllegalStateException("Saved semantic blocks/heights/rock axes/high-Y/light samples changed");
                    if (!baseline.get("dedicated_rock_blocks_after_timed_interval").equals(gson.toJsonTree(ROCK_COUNTS)))
                        throw new IllegalStateException("Saved dedicated rock totals changed");
                    if (!REGENERATED.isEmpty() || !FRESH.isEmpty()) throw new IllegalStateException("Saved targets regenerated");
                }
            } catch (Exception error) { failure = "Content validation: " + error; }
            event.getServer().halt(false);
        }
    }

    private static void onStopped(ServerStoppedEvent event) {
        try {
            if (finished == 0) finished = System.nanoTime();
            if (failure == null && READY.size() == 128 && SNAPSHOTS.size() == 128) try {
                SavedWorldReopenProof.requireSavedTargets(Path.of("").toAbsolutePath().normalize(),
                        SavedWorldReopenProof.targets(ORIGIN_X, ORIGIN_Z));
                savedTargetsVerified = true;
            } catch (Exception error) { failure = "Post-stop persisted target validation: " + error; }
            var result = new LinkedHashMap<String, Object>();
            result.put("run", System.getProperty("geolab.throughputRun"));
            result.put("save_reopen_proof_format", SavedWorldReopenProof.FORMAT);
            result.put("mode", REOPEN ? "saved-world-reopen" : "fresh-generation");
            result.put("read_from_save", readFromSave);
            result.put("saved_target_region_payloads_verified_after_stop", savedTargetsVerified);
            result.put("saved_world_identity", savedIdentity);
            result.put("saved_planning_lifecycle", savedPlanning);
            result.put("baseline_receipt_sha256", baselineReceiptSha);
            result.put("regenerated_target_stages", REGENERATED);
            result.put("oriented_rock_blocks_verified", orientedRockBlocks);
            result.put("save_reopen_chunk_snapshots", SNAPSHOTS);
            result.put("product_sha256", productSha);
            result.put("profile", profile);
            result.put("seed", 73);
            var queryEvidence = new LinkedHashMap<String, Object>();
            for (String kind : java.util.List.of("base_height", "base_column", "find_top_surface")) {
                queryEvidence.put(kind + "_calls", QUERY_COUNTS.containsKey(kind) ? QUERY_COUNTS.get(kind).sum() : 0);
                queryEvidence.put(kind + "_nanos", QUERY_NANOS.containsKey(kind) ? QUERY_NANOS.get(kind).sum() : 0);
            }
            result.put("qa_height_query_evidence_cumulative", queryEvidence);
            result.put("started_at", startedAt == null ? null : startedAt.toString());
            result.put("finished_at", finishedAt == null ? null : finishedAt.toString());
            result.put("native_enabled", nativeEnabled);
            result.put("world_native_fill_choice", worldNativeChoice.orElse(null));
            result.put("legacy_jvm_native_fill", Boolean.getBoolean("geolab.experimentalNativeFill"));
            result.put("jfr_enabled", true);
            result.put("scope", "128 target chunks, real engine including neighbors and ready-to-send; no client, no flight, no full 32-radius coverage");
            result.put("acceptance", false);
            result.put("save_reopen_acceptance", REOPEN && failure == null && readFromSave && savedTargetsVerified
                    && READY.size() == 128 && SNAPSHOTS.size() == 128 && FRESH.isEmpty() && REGENERATED.isEmpty());
            result.put("target_chunks", TARGETS.size());
            result.put("target_origin_x", ORIGIN_X);
            result.put("target_origin_z", ORIGIN_Z);
            result.put("target_width", 16);
            result.put("target_depth", 8);
            result.put("fresh_noise_targets", FRESH.size());
            result.put("send_ready_targets", READY.size());
            result.put("elapsed_ms", (finished - started) / 1e6);
            result.put("target_ready_per_second", READY.size() * 1e9 / (finished - started));
            result.put("failure", failure);
            result.put("semantic_block_and_height_hashes", CONTENT);
            result.put("dedicated_rocks_selected", profile != null && ScientificGenerationOptions.fromProfile(profile).usesDedicatedRocks());
            result.put("terrain_remediation_selected", profile != null && ScientificGenerationOptions.fromProfile(profile).isTerrainRemediation());
            result.put("singleton_pack_selected", com.geolab.worldgen.ScientificSingletonPackPolicy.enabled(System.getProperty(com.geolab.worldgen.ScientificSingletonPackPolicy.PROPERTY)));
            result.put("planning_integer_memo_selected", com.geolab.worldgen.metre.PlanningIntegerFieldMemo.enabled());
            result.put("planning_exposure_memo_selected", com.geolab.worldgen.metre.PlanningIntegerFieldMemo.exposureEnabled());
            result.put("planning_river_memo_selected", com.geolab.worldgen.metre.PlanningIntegerFieldMemo.riverEnabled());
            result.put("planning_runoff_numeric_selected", com.geolab.worldgen.geology.MaterialRunoff.numericOnlyEnabled());
            result.put("host_support_pruning_selected", com.geolab.worldgen.natural.NaturalTerrainField.supportPruningEnabled());
            result.put("uncached_height_projection_selected", com.geolab.worldgen.metre.PlanningIntegerFieldMemo.uncachedHeightProjectionEnabled());
            result.put("parallel_parent_rivers_selected", com.geolab.worldgen.natural.RegionalLakePlanSource.parallelRiversEnabled());
            result.put("geological_numeric_controls_selected", com.geolab.worldgen.geology.GeologicalEnvironment.numericControlsEnabled());
            result.put("material_binding_fingerprint_selected", com.geolab.worldgen.metre.SpatialMetreMaterialLedger.bindingFingerprintEnabled());
            result.put("planning_permeability_memo_selected", com.geolab.worldgen.metre.PlanningIntegerFieldMemo.permeabilityEnabled());
            result.put("lake_topology_prefilter_selected", com.geolab.worldgen.metre.SeededV4WetAssembler.lakeTopologyPrefilterEnabled());
            result.put("dedicated_rock_blocks_after_timed_interval", ROCK_COUNTS);
            var stages = new LinkedHashMap<String, Object>();
            for (var stage : Stage.values()) {
                int i = stage.ordinal(); long count = COUNTS.get(i);
                stages.put(stage.name(), Map.of("count", count, "total_ms", NANOS.get(i) / 1e6,
                        "mean_ms", count == 0 ? 0 : NANOS.get(i) / 1e6 / count, "includes_wait", true));
            }
            result.put("all_dependency_stages", stages);
            TICKS.sort(Long::compare);
            result.put("tick_samples", TICKS.size());
            result.put("tick_p95_ms", TICKS.isEmpty() ? 0 : TICKS.get((TICKS.size() - 1) * 95 / 100) / 1e6);
            result.put("tick_max_ms", TICKS.isEmpty() ? 0 : TICKS.getLast() / 1e6);
            var latencies = new LinkedHashMap<String, Object>();
            READY.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e -> latencies.put(ChunkPos.unpack(e.getKey()).toString(), e.getValue() / 1e6));
            result.put("ready_latencies_ms", latencies);
            Files.writeString(Path.of(REOPEN ? "throughput-reopen-result.json" : "throughput-result.json"),
                    new GsonBuilder().serializeNulls().setPrettyPrinting().create().toJson(result), StandardOpenOption.CREATE_NEW);
            if (failure != null || !savedTargetsVerified || READY.size() != 128 || SNAPSHOTS.size() != 128 || FRESH.size() != (REOPEN ? 0 : 128)
                    || !REGENERATED.isEmpty())
                throw new IllegalStateException("Diagnostic incomplete/nonfresh: " + failure);
            GeoLab.LOGGER.info("GEOLAB_THROUGHPUT_TRIAL_SAVED sha256={} acceptance=false", productSha);
        } catch (Throwable error) { GeoLab.LOGGER.error("GEOLAB_THROUGHPUT_TRIAL_FAILED", error); }
    }

    private static void requireBaseline(String field, String actual) {
        if (!baseline.has(field) || !baseline.get(field).getAsString().equals(actual))
            throw new IllegalStateException("Reopen baseline mismatch: " + field);
    }

    private static String contentHash(LevelChunk chunk) throws Exception {
        var hash = MessageDigest.getInstance("SHA-256");
        int last = -1, run = 0;
        byte[] bytes = new byte[4];
        int air = Block.getId(Blocks.AIR.defaultBlockState());
        for (var section : chunk.getSections()) {
            if (section.hasOnlyAir()) {
                if (last != air && run != 0) { hashInt(hash, bytes, last); hashInt(hash, bytes, run); run = 0; }
                last = air; run += 4096; continue;
            }
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                int state = Block.getId(section.getBlockState(x, y, z));
                String rock = ROCK_STATES.get(state);
                if (rock != null) ROCK_COUNTS.compute(rock, (key, count) -> count + 1);
                if (last != state && run != 0) { hashInt(hash, bytes, last); hashInt(hash, bytes, run); run = 0; }
                last = state; run++;
            }
        }
        hashInt(hash, bytes, last); hashInt(hash, bytes, run);
        for (var type : new Heightmap.Types[]{Heightmap.Types.WORLD_SURFACE, Heightmap.Types.OCEAN_FLOOR,
                Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES})
            for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) hashInt(hash, bytes, chunk.getHeight(type, x, z));
        return HexFormat.of().formatHex(hash.digest());
    }
    private static void hashInt(MessageDigest hash, byte[] bytes, int value) {
        for (int i = 0; i < 4; i++) bytes[i] = (byte) (value >>> (i * 8));
        hash.update(bytes);
    }
}
