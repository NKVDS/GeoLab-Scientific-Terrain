package com.geolab.qa.v6;

import com.geolab.GeoLab;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.v6.carrier.V6BlockPalette;
import com.geolab.worldgen.v6.carrier.V6ChunkGenerator;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.core.V6WorldNbt;
import com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor;
import java.io.OutputStream;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Exercises production world creation, chunk tickets, generation, lighting, save and reopen. */
@Mod("geolab_v6_native_qa")
public final class V6NativeWorldQa {
    private static final Logger LOGGER = LoggerFactory.getLogger(V6NativeWorldQa.class);
    private static final String WORLD_NAME = "v6-native-world";
    private static final int[][] ROUTE_OFFSETS = {
        {0, 0}, {20, 8}, {40, -13}, {60, 18}, {82, 30}, {110, 17},
        {140, -10}, {175, -32}, {215, -26}, {245, -40}, {275, -65}
    };
    private static final int[] SAMPLE_LOCAL = {0, 5, 10, 15};
    private static final int[] SAMPLE_DEPTH = {0, -1, -7, -31, -96};
    private static final int SECTION_VOLUME = 16 * 16 * 16;

    private final Path runRoot = Path.of(System.getProperty("user.dir")).toRealPath();
    private final Path worldRoot = runRoot.resolve(WORLD_NAME);
    private final String runId = System.getProperty("geolab.v6NativeRunId", "");
    private final String phase = System.getProperty("geolab.v6NativePhase", "");
    private final String profile = System.getProperty("geolab.v6NativeProfile", "");
    private final String productSha = System.getProperty("geolab.v6NativeProductSha", "");
    private final String qaSha = System.getProperty("geolab.v6NativeQaSha", "");
    private final long expectedSeed = Long.parseLong(System.getProperty("geolab.v6NativeSeed", ""));
    private final boolean reopen = "reopen".equals(phase);
    private final boolean oracle = "oracle".equals(phase);
    private final boolean upgrade = "upgrade".equals(phase);
    private final boolean compatibility = oracle || upgrade;
    private final boolean flight = "flight".equals(profile);
    private final boolean fluid = "fluid".equals(profile);
    private final boolean carrierProbe = Boolean.getBoolean("geolab.v6NativeCarrierProbe");
    private final int radius = flight ? 2 : fluid ? 1 : 0;
    private final int ticketRadius = fluid ? radius + 2 : radius;
    private final Properties freshReceipt;
    private final Properties oracleReceipt;
    private final List<ChunkPos> continuationChunks;
    private final V6WorldIdentity reopenedIdentity;
    private final Properties receipt = new Properties();
    private final MessageDigest witnesses = MessageDigest.getInstance("SHA-256");
    private final Set<ChunkPos> visited = new LinkedHashSet<>();
    private final List<ChunkPos> fluidTickets = new ArrayList<>();
    private V6NativeFluidProbe fluidProbe;
    private V6NativeFluidProbe.Fixture fluidFixture;
    private long fluidStartTick;
    private final Set<String> situations = new TreeSet<>();
    private final Set<String> surfaceBlocks = new TreeSet<>();
    private final ArrayList<Long> tickNanos = new ArrayList<>();
    private final StringBuilder routeMeasurements = new StringBuilder(
            "stop\tchunk_x\tchunk_z\tfull_chunks\tload_ms\taudit_ms\tloaded_holders\theap_bytes\t"
                    + "surface_y_min\tsurface_y_max\tnon_air_sections_max\tmixed_sections_max\tpacked_block_bytes_max\n");

    private MinecraftServer server;
    private ServerLevel level;
    private V6ChunkGenerator generator;
    private V6WorldIdentity identity;
    private List<ChunkPos> route;
    private ChunkPos activeCenter;
    private ChunkPos nextCenter;
    private CompletableFuture<?> loading;
    private long start;
    private long ticketStart;
    private long nextTicketTick;
    private long deadline;
    private long tickStart;
    private long loadNanos;
    private long auditNanos;
    private long peakHeap;
    private long initialHeap;
    private long initialGcCount;
    private long initialGcMillis;
    private int initialHolders;
    private int peakHolders;
    private int drainTicks;
    private int unloadedTargets;
    private int routeIndex;
    private int sampledColumns;
    private int sampleBlocks;
    private int surfaceMin = Integer.MAX_VALUE;
    private int surfaceMax = Integer.MIN_VALUE;
    private int maxNonAir;
    private int maxMixed;
    private int maxPackedBytes;
    private int minFloor = Integer.MAX_VALUE;
    private int maxFloor = Integer.MIN_VALUE;
    private boolean done;
    private boolean failed;
    private String originalSemanticSha;

    public V6NativeWorldQa(IEventBus ignored) throws Exception {
        require(runId.matches("[A-Za-z0-9_-]{8,64}")
                && (compatibility ? runRoot.getFileName().toString().equals(phase)
                        && runRoot.getParent().getFileName().toString().equals(runId)
                        : runRoot.getFileName().toString().equals(runId))
                && (compatibility || reopen || "fresh".equals(phase)) && (flight || fluid || "quick".equals(profile)),
                "The V6 companion must run in its isolated Gradle trial");
        require(staged(GeoLab.class, productSha) && staged(V6NativeWorldQa.class, qaSha),
                "The V6 case must execute the exact staged JAR pair");
        require(Files.notExists(runRoot.resolve(phase + ".properties")), "Trial already has a " + phase + " receipt");
        if (reopen || compatibility) {
            freshReceipt = readProperties(runRoot.resolve(compatibility ? "control.properties" : "fresh.properties"));
            require((compatibility || runId.equals(freshReceipt.getProperty("run_id")))
                            && profile.equals(freshReceipt.getProperty("profile"))
                            && (upgrade || productSha.equals(freshReceipt.getProperty("product_sha256")))
                            && (compatibility || qaSha.equals(freshReceipt.getProperty("qa_sha256"))),
                    "Reopen requires the same fresh trial and staged JAR pair");
            V6WorldIdentity saved = readSavedIdentity();
            reopenedIdentity = saved;
            require(saved.worldSeed() == expectedSeed
                            && (!compatibility || Integer.toString(saved.formatVersion())
                                    .equals(freshReceipt.getProperty("generation_format")))
                            && saved.generationIdentity().equals(freshReceipt.getProperty("generation_identity")),
                    "The saved V6 generation identity differs from the fresh receipt");
            List<ChunkPos> expected = decodeChunks(freshReceipt.getProperty("visited_chunks"));
            int sections = verifyOnDisk(expected);
            require(Integer.toString(sections).equals(freshReceipt.getProperty("disk_sections")),
                    "The on-disk section census changed before reopen");
            continuationChunks = compatibility ? continuationRoute(freshReceipt.getProperty("spawn")) : List.of();
            if (compatibility) requireAbsentOnDisk(continuationChunks);
            oracleReceipt = upgrade ? readProperties(runRoot.resolve("oracle.properties")) : null;
            if (upgrade) {
                require(runId.equals(oracleReceipt.getProperty("run_id"))
                                && "oracle".equals(oracleReceipt.getProperty("phase"))
                                && qaSha.equals(oracleReceipt.getProperty("qa_sha256"))
                                && freshReceipt.getProperty("product_sha256").equals(oracleReceipt.getProperty("product_sha256"))
                                && freshReceipt.getProperty("semantic_sha256").equals(oracleReceipt.getProperty("original_semantic_sha256"))
                                && saved.generationIdentity().equals(oracleReceipt.getProperty("generation_identity")),
                        "Upgrade requires an exact legacy-product continuation oracle");
            }
            LOGGER.info("GEOLAB_V6_NATIVE_PREFLIGHT run_id={} saved_chunks={} disk_sections={}", runId, expected.size(), sections);
        } else {
            freshReceipt = null;
            oracleReceipt = null;
            continuationChunks = List.of();
            reopenedIdentity = null;
            require(Files.notExists(worldRoot), "Fresh trial already has a world");
        }
        NeoForge.EVENT_BUS.addListener(this::onStarted);
        NeoForge.EVENT_BUS.addListener(this::onTickStart);
        NeoForge.EVENT_BUS.addListener(this::onTickEnd);
        NeoForge.EVENT_BUS.addListener(this::onStopped);
    }

    private void onStarted(ServerStartedEvent event) {
        server = event.getServer();
        try {
            level = server.overworld();
            require(server.getWorldPath(LevelResource.ROOT).toRealPath().equals(worldRoot)
                            && WORLD_NAME.equals(server.getWorldData().getLevelName())
                            && server.getWorldGenSettings().options().seed() == expectedSeed,
                    "A different world or seed was loaded");
            require(level.getMinY() == TallWorldSpec.MIN_Y
                            && level.getHeight() == TallWorldSpec.HEIGHT
                            && level.getChunkSource().getGenerator() instanceof V6ChunkGenerator,
                    "The preset did not select the production 8192 V6 generator");
            generator = (V6ChunkGenerator) level.getChunkSource().getGenerator();
            identity = generator.boundIdentity().orElseThrow();
            require(identity.worldSeed() == expectedSeed, "Generator and world seeds differ");
            if (fluid) {
                boolean monsoon=expectedSeed==4293595612900914243L;
                boolean oceanic=expectedSeed==-3788939384591287680L;
                require(identity.spawnLatitudeDeg()==(monsoon ? 28.0 : oceanic ? 45.0 : 43.0)
                                && (monsoon ? "C" : oceanic ? "Do" : "Dc").equals(identity.climateThermalCode())
                                && (monsoon || oceanic ? "Im-A" : "Im-C").equals(identity.moistureClass())
                                && (oceanic ? "f" : "w").equals(identity.seasonCode())
                        && (monsoon ? "ELEVATED_ALPINE_PLATEAU" : "DEEPLY_INCISED_RANGE").equals(identity.mountainSkeleton()),
                        "Incorrect production climate for the fluid fixture");
            }
            if (reopenedIdentity != null) require(identity.equals(reopenedIdentity),
                    "Runtime rewrote the exact saved V6 identity during reopen");
            BlockPos spawn = level.getRespawnData().pos();
            if (compatibility) require((spawn.getX() + "," + spawn.getY() + "," + spawn.getZ())
                    .equals(freshReceipt.getProperty("spawn")), "Upgrade changed the legacy spawn");
            var summit = nearestSummit(spawn);
            if (fluid) fluidFixture = V6NativeFluidProbe.locate(generator.pipelineEngine().orElseThrow());
            route = makeRoute(spawn, summit);
            if (carrierProbe) {
                // The witness-only baseline can use a product JAR built before this optional probe.
                Class.forName("com.geolab.worldgen.v6.carrier.V6NativeCarrierRegression")
                        .getMethod("run", ServerLevel.class, V6ChunkGenerator.class)
                        .invoke(null, level, generator);
                verifyReach(54012L, "F", 71.0, "Im-C", "f", "DEEPLY_INCISED_RANGE", -2423, -4257, "icefall");
                verifyReach(74L, "A", 8.0, "Im-A", "f", "DEEPLY_INCISED_RANGE", 547, 70, "cascade");
                verifyReach(51338L, "Do", 46.5, "Im-A", "f", "ELEVATED_ALPINE_PLATEAU", -715, 565, "medial");
                if (identity.formatVersion()>=16) {
                    verifyReach(73L, "F", 70.0, "Im-C", "f", "DEEPLY_INCISED_RANGE", -1352, -2260, "frozen_lake");
                    verifyReach(73L, "B", 29.0, "Im-D_E", "w", "FAULT_BLOCK_ESCARPMENT", -472, -163, "dry_bed");
                }
            }
            put("spawn", spawn.getX() + "," + spawn.getY() + "," + spawn.getZ());
            put("nearest_summit", summit.getX() + "," + summit.getY() + "," + summit.getZ());
            put("jvm_uptime_at_world_ready_ms", ManagementFactory.getRuntimeMXBean().getUptime());
            start = System.nanoTime();
            deadline = start + TimeUnit.MINUTES.toNanos(flight ? 10 : 4);
            var gc = gcMetrics();
            initialGcCount = gc.count();
            initialGcMillis = gc.millis();
            initialHeap = usedHeap();
            initialHolders = level.getChunkSource().getLoadedChunksCount();
            nextTicketTick = level.getGameTime() + 10;
            LOGGER.info("GEOLAB_V6_NATIVE_START run_id={} phase={} profile={} seed={} spawn={} nearest_summit={} identity={}",
                    runId, phase, profile, expectedSeed, spawn, summit, identity.generationIdentity());
        } catch (Exception failure) {
            fail(failure);
        }
    }

    private void onTickStart(ServerTickEvent.Pre event) {
        if (event.getServer() == server) tickStart = System.nanoTime();
    }

    private void onTickEnd(ServerTickEvent.Post event) {
        if (event.getServer() != server || done || failed || level == null) return;
        long beforeAudit = System.nanoTime();
        if (tickStart != 0) tickNanos.add(beforeAudit - tickStart);
        try {
            require(beforeAudit < deadline, "Native V6 case exceeded its deadline at stop " + routeIndex);
            peakHeap = Math.max(peakHeap, usedHeap());
            var source = level.getChunkSource();
            peakHolders = Math.max(peakHolders, source.getLoadedChunksCount());
            if (loading != null) {
                if (!loading.isDone()) return;
                loading.join();
                LevelChunk center = source.getChunkNow(nextCenter.x(), nextCenter.z());
                if (center == null) return;
                long elapsed = beforeAudit - ticketStart;
                if (carrierProbe && routeIndex == 0) verifySnapshotEncoding(center);
                loadNanos += elapsed;
                int routeMin = Integer.MAX_VALUE;
                int routeMax = Integer.MIN_VALUE;
                int nonAir = 0;
                int mixed = 0;
                int packed = 0;
                int count = 0;
                for (int dz = -radius; dz <= radius; dz++) {
                    for (int dx = -radius; dx <= radius; dx++) {
                        int x = nextCenter.x() + dx, z = nextCenter.z() + dz;
                        LevelChunk chunk = source.getChunkNow(x, z);
                        require(chunk != null, "The completed ticket range has a missing full chunk at " + x + "," + z);
                        ChunkSnapshot sample = auditChunk(chunk);
                        routeMin = Math.min(routeMin, sample.min());
                        routeMax = Math.max(routeMax, sample.max());
                        nonAir = Math.max(nonAir, sample.nonAir());
                        mixed = Math.max(mixed, sample.mixed());
                        packed = Math.max(packed, sample.packedBytes());
                        visited.add(chunk.getPos());
                        count++;
                    }
                }
                long audit = System.nanoTime() - beforeAudit;
                auditNanos += audit;
                routeMeasurements.append(routeIndex + 1).append('\t').append(nextCenter.x()).append('\t')
                        .append(nextCenter.z()).append('\t').append(count).append('\t').append(millis(elapsed))
                        .append('\t').append(millis(audit)).append('\t').append(source.getLoadedChunksCount())
                        .append('\t').append(usedHeap()).append('\t').append(routeMin).append('\t').append(routeMax)
                        .append('\t').append(nonAir).append('\t').append(mixed).append('\t').append(packed).append('\n');
                LOGGER.info("GEOLAB_V6_NATIVE_STOP run_id={} phase={} hop={} chunk={} load_ms={} "
                                + "surface_y={}..{} non_air_sections_max={} mixed_sections_max={} heap_bytes={}",
                        runId, phase, routeIndex + 1, nextCenter, millis(elapsed),
                        routeMin, routeMax, nonAir, mixed, usedHeap());
                if (activeCenter != null && !fluid) source.removeTicketWithRadius(TicketType.PLAYER_LOADING, activeCenter, radius);
                activeCenter = nextCenter;
                nextCenter = null;
                loading = null;
                routeIndex++;
                if (compatibility && routeIndex == decodeChunks(freshReceipt.getProperty("visited_chunks")).size()) {
                    originalSemanticSha = HexFormat.of().formatHex(witnesses.digest());
                    require(originalSemanticSha.equals(freshReceipt.getProperty("semantic_sha256")),
                            "Legacy saved chunks changed their exact original native witness");
                    LOGGER.info("GEOLAB_V6_NATIVE_LEGACY_WITNESS run_id={} phase={} semantic_sha256={}",
                            runId, phase, originalSemanticSha);
                }
                nextTicketTick = level.getGameTime() + (flight ? 12 : 2);
                return;
            }
            if (level.getGameTime() < nextTicketTick) return;
            if (routeIndex < route.size()) {
                nextCenter = route.get(routeIndex);
                ticketStart = System.nanoTime();
                loading = source.addTicketAndLoadWithRadius(fluid ? TicketType.FORCED : TicketType.PLAYER_LOADING, nextCenter, ticketRadius);
                if (fluid) fluidTickets.add(nextCenter);
                return;
            }
            if (fluid && fluidProbe == null) {
                fluidProbe = new V6NativeFluidProbe(level, generator.pipelineEngine().orElseThrow(), reopen, fluidFixture);
                fluidProbe.begin();
                fluidStartTick = level.getGameTime();
                return;
            }
            if (fluid && level.getGameTime() - fluidStartTick < 200) return;
            if (fluid && !fluidTickets.isEmpty()) {
                fluidProbe.finish().forEach(this::put);
                put("fluid_native_ticks_elapsed", level.getGameTime() - fluidStartTick);
                for (ChunkPos center : fluidTickets) source.removeTicketWithRadius(TicketType.FORCED, center, ticketRadius);
                fluidTickets.clear();
                activeCenter = null;
            }
            if (activeCenter != null) {
                source.removeTicketWithRadius(TicketType.PLAYER_LOADING, activeCenter, radius);
                activeCenter = null;
            }
            drainTicks++;
            unloadedTargets = 0;
            for (ChunkPos pos : visited) {
                if (source.getChunkNow(pos.x(), pos.z()) == null) unloadedTargets++;
            }
            // Native spawn can keep some targets resident.
            if (drainTicks >= 20 && (unloadedTargets > 0 || drainTicks >= 100)) finish();
        } catch (Exception failure) {
            fail(failure);
        }
    }

    private void verifyReach(long seed, String zone, double latitude, String moisture, String season,
                             String skeleton, int x, int z, String feature) {
        var draft = new com.geolab.worldgen.v6.core.V6ClimateDraftSpec("DESIGNATED_SYSTEM",
                V6WorldIdentity.GLACIATED_ALPINE_ID, zone, latitude, moisture, season, skeleton);
        var test = new V6ChunkGenerator(generator.getBiomeSource(), java.util.Optional.of(draft));
        test.restoreWorldIdentity(draft.resolveIdentity(seed,generator.pipelineEngine().orElseThrow().registry(),
                V6WorldIdentity.HYDROGRAPHY_VERSION));
        var chunk = new net.minecraft.world.level.chunk.ProtoChunk(new ChunkPos(x >> 4, z >> 4),
                net.minecraft.world.level.chunk.UpgradeData.EMPTY, level, level.palettedContainerFactory(), null);
        var blender = net.minecraft.world.level.levelgen.blending.Blender.empty();
        var random = level.getChunkSource().randomState();
        test.createBiomes(random, blender, level.structureManager(), chunk).join();
        test.fillFromNoise(blender, random, level.structureManager(), chunk).join();
        var engine = test.pipelineEngine().orElseThrow();
        var column = engine.projectColumn(x, z);
        var top = new BlockPos(x, column.topY(), z);
        var state = chunk.getBlockState(top);
        if (feature.equals("frozen_lake")) {
            require(column.situationId().endsWith("/ice_covered_lake") && column.hasStandingWater()
                            && column.waterSurfaceY()-column.solidOrIceTopY()==5
                            && state.is(net.minecraft.world.level.block.Blocks.ICE),
                    "Wrong natural lake depth or surface ice phase");
            for (int dy=1;dy<5;dy++) {
                var water=chunk.getBlockState(top.below(dy));
                require(water.is(net.minecraft.world.level.block.Blocks.WATER) && water.getFluidState().isSource(),
                        "Missing still water below the ice at depth "+dy);
            }
            require(chunk.getBlockState(top.below(5)).blocksMotion(),"Missing lake floor beneath the ice");
        } else if (feature.equals("dry_bed")) {
            require(column.situationId().endsWith("/ephemeral_bed") && !column.hasSurfaceWater()
                            && state.getFluidState().isEmpty() && chunk.getBlockState(top.above()).getFluidState().isEmpty(),
                    "An ephemeral bed acquired a permanent surface flow");
        } else if (feature.equals("medial")) {
            require(column.erraticClastBlocks() == 1 && column.iceThicknessBlocks() >= 8
                    && state.is(com.geolab.GeoLabRockBlocks.block(column.erraticClastRock()))
                    && chunk.getBlockState(top.below()).is(com.geolab.GeoLabRockBlocks.depositBlock(
                            com.geolab.worldgen.geology.ScientificDepositType.GLACIAL_TILL))
                    && chunk.getBlockState(top.below(2)).is(net.minecraft.world.level.block.Blocks.PACKED_ICE),
                    "The ice junction must publish a ridge clast and till over native ice");
        } else {
            require(column.topY() - column.bedrockTopY() == 3, "Expected a two-metre lip above the stream");
            for (int dy = 0; dy < 3; dy++) {
                var layer = chunk.getBlockState(top.below(dy));
                if (feature.equals("icefall")) {
                    require(layer.is(dy == 2 ? net.minecraft.world.level.block.Blocks.BLUE_ICE
                            : net.minecraft.world.level.block.Blocks.PACKED_ICE), "Wrong icefall layer at depth " + dy);
                } else {
                    require(layer.is(net.minecraft.world.level.block.Blocks.WATER)
                            && layer.getFluidState().isSource() == (dy == 2), "Water must fall into the receiving bed");
                }
            }
        }
        put("native_" + feature, seed + "@" + x + "," + top.getY() + "," + z + " " + state);
        engine.invalidateCaches();
    }

    private void verifySnapshotEncoding(LevelChunk center) {
        var snapshot = SerializableChunkData.copyOf(level, center);
        // Exercise a mutation between identical deep sections without touching the world.
        var edited = snapshot.sectionData().stream().filter(part -> part.chunkSection() != null)
                .skip(2).findFirst().orElseThrow().chunkSection();
        edited.setBlockState(4, 7, 9, net.minecraft.world.level.block.Blocks.GOLD_BLOCK.defaultBlockState());
        var encoded = snapshot.write().getListOrEmpty("sections");
        var identities = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<CompoundTag, Boolean>());
        int count = 0, index = 0;
        for (var entry : snapshot.sectionData()) {
            var section = entry.chunkSection();
            var actual = encoded.getCompound(index++).orElseThrow();
            if (section == null) continue;
            var expected = new CompoundTag();
            expected.store("block_states", snapshot.containerFactory().blockStatesContainerCodec(), section.getStates());
            expected.store("biomes", snapshot.containerFactory().biomeContainerCodec(), section.getBiomes());
            for (String key : List.of("block_states", "biomes")) {
                var tag = actual.getCompound(key).orElseThrow();
                require(tag.equals(expected.getCompound(key).orElseThrow()), "Native palette mismatch at " + entry.y());
                require(identities.add(tag), "Mutable NBT alias at " + entry.y());
            }
            count++;
        }
        require(count == 512, "Missing snapshot section");
        put("snapshot_independent_palette_tags", identities.size());
    }

    private List<ChunkPos> makeRoute(BlockPos spawn, BlockPos summit) {
        if (fluid) return fluidFixture.route();
        if (compatibility) {
            var legacy = new ArrayList<>(decodeChunks(freshReceipt.getProperty("visited_chunks")));
            legacy.addAll(continuationChunks);
            return List.copyOf(legacy);
        }
        ChunkPos origin = chunkOf(spawn.getX(), spawn.getZ());
        Set<ChunkPos> route = new LinkedHashSet<>();
        route.add(origin);
        route.add(chunkOf(summit.getX(), summit.getZ()));
        int count = flight ? ROUTE_OFFSETS.length : 4;
        for (int i = 1; i < count; i++) {
            int[] offset = ROUTE_OFFSETS[i];
            route.add(new ChunkPos(origin.x() + offset[0], origin.z() + offset[1]));
        }
        return List.copyOf(route);
    }

    private BlockPos nearestSummit(BlockPos spawn) {
        var engine = generator.pipelineEngine().orElseThrow();
        var bus = engine.fieldBusForBlock(spawn.getX(), spawn.getZ());
        var skeleton = TectonicSkeletonExtractor.sampleAt(bus, spawn.getX(), spawn.getZ());
        int x = (int) Math.round(skeleton.primarySummitX());
        int z = (int) Math.round(skeleton.primarySummitZ());
        return new BlockPos(x, engine.projectColumn(x, z).topY(), z);
    }

    private ChunkSnapshot auditChunk(LevelChunk chunk) {
        require(chunk.getPersistedStatus() == ChunkStatus.FULL && chunk.isLightCorrect()
                        && chunk.getMinY() == TallWorldSpec.MIN_Y && chunk.getHeight() == TallWorldSpec.HEIGHT,
                "Missing full tall and lit chunk: " + chunk.getPos());
        ChunkPos pos = chunk.getPos();
        var engine = generator.pipelineEngine().orElseThrow();
        var fieldBus = engine.fieldBusForBlock(pos.getMinBlockX(), pos.getMinBlockZ());
        updateInt(pos.x());
        updateInt(pos.z());
        int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
        for (int localZ : SAMPLE_LOCAL) {
            int z = pos.getMinBlockZ() + localZ;
            for (int localX : SAMPLE_LOCAL) {
                int x = pos.getMinBlockX() + localX;
                var predicted = engine.projectColumn(x, z);
                int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, localX, localZ);
                int floor = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, localX, localZ);
                require(top == predicted.topY() && floor <= top && floor >= predicted.bedrockTopY(),
                        "Native surface/floor mismatch at " + x + "," + z + " actual="
                                + top + "/" + floor + " projected=" + predicted.topY() + "/" + predicted.bedrockTopY());
                int actual = Block.getId(chunk.getBlockState(new BlockPos(x, top, z)));
                require(Block.getId(predicted.materialAt(top, fieldBus, V6BlockPalette.INSTANCE)) == actual,
                        "Native surface material differs from projection at " + x + "," + z);
                surfaceBlocks.add(BuiltInRegistries.BLOCK.getKey(chunk.getBlockState(new BlockPos(x, top, z)).getBlock()).toString());
                situations.add(predicted.situationId());
                updateInt(top);
                updateInt(floor);
                updateInt(actual);
                for (int depth : SAMPLE_DEPTH) {
                    int y = predicted.bedrockTopY() + depth;
                    var state = chunk.getBlockState(new BlockPos(x, y, z));
                    require(state.equals(predicted.materialAt(y, fieldBus, V6BlockPalette.INSTANCE)),
                            "Native strata differ from projection at " + x + "," + y + "," + z);
                    updateInt(Block.getId(state));
                    sampleBlocks++;
                }
                // Include representative states on both extremes of the native vertical carrier.
                updateInt(Block.getId(chunk.getBlockState(new BlockPos(x, chunk.getMinY(), z))));
                require(chunk.getBlockState(new BlockPos(x, chunk.getMaxY(), z)).isAir(),
                        "Air above the V6 natural envelope was obstructed");
                sampleBlocks += 3;
                sampledColumns++;
                min = Math.min(min, top);
                max = Math.max(max, top);
                minFloor = Math.min(minFloor, floor);
                maxFloor = Math.max(maxFloor, floor);
            }
        }
        var sections = chunk.getSections();
        require(sections.length == TallWorldSpec.HEIGHT / 16, "Unexpected section index space " + sections.length);
        int nonAir = 0, mixed = 0, packedBytes = 0;
        for (var section : sections) {
            if (section.hasOnlyAir()) continue;
            nonAir++;
            int bits = section.getStates().bitsPerEntry();
            if (bits > 0) {
                mixed++;
                int perLong = Long.SIZE / bits;
                packedBytes += Long.BYTES * ((SECTION_VOLUME + perLong - 1) / perLong);
            }
        }
        require(nonAir > 0, "V6 chunk has no filled section");
        surfaceMin = Math.min(surfaceMin, min);
        surfaceMax = Math.max(surfaceMax, max);
        maxNonAir = Math.max(maxNonAir, nonAir);
        maxMixed = Math.max(maxMixed, mixed);
        maxPackedBytes = Math.max(maxPackedBytes, packedBytes);
        return new ChunkSnapshot(min, max, nonAir, mixed, packedBytes);
    }

    private void finish() {
        require(visited.size() >= route.size() && surfaceMax > surfaceMin && sampledColumns > 0,
                "The flight route did not produce distinct native heights");
        String semanticSha = HexFormat.of().formatHex(witnesses.digest());
        String visitedChunks = encodeChunks(visited);
        if (reopen) {
            require(semanticSha.equals(freshReceipt.getProperty("semantic_sha256"))
                            && visitedChunks.equals(freshReceipt.getProperty("visited_chunks"))
                            && identity.generationIdentity().equals(freshReceipt.getProperty("generation_identity")),
                    "Independent reopen changed the native witness, route, or generation identity");
        }
        if (upgrade) {
            require(semanticSha.equals(oracleReceipt.getProperty("semantic_sha256"))
                            && visitedChunks.equals(oracleReceipt.getProperty("visited_chunks"))
                            && identity.generationIdentity().equals(oracleReceipt.getProperty("generation_identity")),
                    "Upgraded product changed virgin legacy-world terrain compared with the archived product");
        }
        Collections.sort(tickNanos);
        var gc = gcMetrics();
        put("run_id", runId);
        put("phase", phase);
        put("profile", profile);
        put("carrier_probe", carrierProbe);
        put("product_sha256", productSha);
        put("qa_sha256", qaSha);
        put("world_height", level.getHeight());
        put("world_min_y", level.getMinY());
        put("seed", expectedSeed);
        put("generation_identity", identity.generationIdentity());
        put("generation_format", identity.formatVersion());
        put("semantic_sha256", semanticSha);
        if (compatibility) {
            put("original_semantic_sha256", originalSemanticSha);
            put("control_run_id", freshReceipt.getProperty("run_id"));
            put("control_product_sha256", freshReceipt.getProperty("product_sha256"));
            put("legacy_saved_witness_verified", true);
            put("virgin_legacy_continuation_verified", upgrade);
            put("continuation_chunks", encodeChunks(continuationChunks));
            put("identity_rewritten", false);
            put("independent_legacy_reopen_verified", true);
        }
        put("visited_chunks", visitedChunks);
        put("full_chunks", visited.size());
        put("unloaded_full_chunks", unloadedTargets);
        put("ticket_hops", route.size());
        put("ticket_radius", ticketRadius);
        put("audited_radius", radius);
        put("drain_ticks", drainTicks);
        put("elapsed_ms", millis(System.nanoTime() - start));
        put("ticket_wait_total_ms", millis(loadNanos));
        put("witness_audit_total_ms", millis(auditNanos));
        put("sampled_columns", sampledColumns);
        put("sampled_block_states", sampleBlocks);
        put("surface_y_min", surfaceMin);
        put("surface_y_max", surfaceMax);
        put("surface_relief_m", surfaceMax - surfaceMin);
        put("ocean_floor_y_min", minFloor);
        put("ocean_floor_y_max", maxFloor);
        put("surface_blocks", String.join(",", surfaceBlocks));
        put("situations", String.join(",", situations));
        put("non_air_sections_max", maxNonAir);
        put("mixed_sections_max", maxMixed);
        put("logical_packed_block_bytes_max", maxPackedBytes);
        put("initial_holders", initialHolders);
        put("peak_holders", peakHolders);
        put("final_holders", level.getChunkSource().getLoadedChunksCount());
        put("heap_limit_bytes", Runtime.getRuntime().maxMemory());
        put("heap_initial_bytes", initialHeap);
        put("heap_peak_sampled_bytes", peakHeap);
        put("heap_final_bytes", usedHeap());
        put("gc_count", gc.count() - initialGcCount);
        put("gc_ms", gc.millis() - initialGcMillis);
        put("tick_samples", tickNanos.size());
        put("tick_p50_ns", quantile(0.5));
        put("tick_p95_ns", quantile(0.95));
        put("tick_max_ns", tickNanos.getLast());
        put("server_average_tick_ns", server.getAverageTickTimeNanos());
        put("scope", compatibility ? "dedicated_server_archived_legacy_oracle_and_patched_upgrade"
                : fluid ? "dedicated_server_natural_flowing_edge_200_native_fluid_ticks"
                : "dedicated_server_full_native_chunks_save_independent_reopen");
        put("player_connected", false);
        put("client_rendering_tested", false);
        put("explicit_gc_requests", 0);
        var engine = generator.pipelineEngine().orElseThrow();
        var preCache = engine.preBatchCacheMetrics();
        var mainCache = engine.mainDomainCacheMetrics();
        put("pre_cache_reported_retained_bytes", preCache.retainedBytes());
        put("pre_cache_entries", preCache.retainedEntries());
        put("pre_cache_evictions", preCache.evictions());
        put("main_cache_reported_retained_bytes", mainCache.retainedBytes());
        put("main_cache_entries", mainCache.retainedEntries());
        put("main_cache_evictions", mainCache.evictions());
        put("thread_peak_count", ManagementFactory.getThreadMXBean().getPeakThreadCount());
        done = true;
        server.halt(false);
    }

    private void onStopped(ServerStoppedEvent event) {
        if (!done || failed || event.getServer() != server) return;
        try {
            require(identity.equals(readSavedIdentity()), "Saved identity differs from the active generator");
            put("disk_sections", verifyOnDisk(visited));
            put("independent_reopen_verified", reopen);
            Files.writeString(runRoot.resolve(phase + "-route.tsv"), routeMeasurements, StandardOpenOption.CREATE_NEW);
            try (var output = Files.newOutputStream(runRoot.resolve(phase + ".properties"), StandardOpenOption.CREATE_NEW)) {
                receipt.store(output, "GeoLab V6 native " + phase);
            }
            LOGGER.info("GEOLAB_V6_NATIVE_SAVED run_id={} phase={} chunks={} relief_m={} heap_peak_bytes={} "
                            + "full_chunks_unloaded={} semantic_sha256={}", runId, phase, visited.size(), surfaceMax - surfaceMin,
                    peakHeap, unloadedTargets, receipt.getProperty("semantic_sha256"));
        } catch (Exception failure) {
            fail(failure);
        }
    }

    private V6WorldIdentity readSavedIdentity() throws Exception {
        Path levelDat = worldRoot.resolve("level.dat");
        require(Files.isRegularFile(levelDat) && levelDat.toRealPath().equals(levelDat), "Missing native level.dat");
        var rootTag = NbtIo.readCompressed(levelDat, NbtAccounter.create(16 * 1024 * 1024));
        return V6WorldNbt.read(rootTag.getCompound("Data").orElseThrow()).orElseThrow();
    }

    private int verifyOnDisk(Iterable<ChunkPos> positions) throws Exception {
        Path directory = worldRoot.resolve("dimensions/minecraft/overworld/region");
        require(Files.isDirectory(directory) && directory.toRealPath().equals(directory),
                "Missing Anvil region storage: " + directory);
        int sections = 0;
        try (var storage = new RegionFileStorage(new RegionStorageInfo(WORLD_NAME, Level.OVERWORLD, "chunk"), directory, false)) {
            for (ChunkPos pos : positions) {
                require(Files.isRegularFile(directory.resolve("r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca")),
                        "Missing Anvil file for " + pos);
                var chunk = storage.read(pos);
                require(chunk != null && SerializableChunkData.getChunkStatusFromTag(chunk) == ChunkStatus.FULL
                                && chunk.getBooleanOr("isLightOn", false)
                                && chunk.getIntOr("xPos", Integer.MIN_VALUE) == pos.x()
                                && chunk.getIntOr("zPos", Integer.MIN_VALUE) == pos.z(),
                        "Missing disk preflight FULL and light-correct chunk at " + pos);
                int diskSections = chunk.getListOrEmpty("sections").size();
                require(diskSections > 0 && diskSections <= TallWorldSpec.HEIGHT / 16 + 2,
                        "Invalid saved section count " + diskSections + " at " + pos);
                sections += diskSections;
            }
        }
        return sections;
    }

    private void requireAbsentOnDisk(List<ChunkPos> positions) throws Exception {
        Path directory = worldRoot.resolve("dimensions/minecraft/overworld/region");
        try (var storage = new RegionFileStorage(new RegionStorageInfo(WORLD_NAME, Level.OVERWORLD, "chunk"), directory, false)) {
            for (ChunkPos pos : positions) {
                require(storage.read(pos) == null, "Legacy continuation fixture was already generated at " + pos);
            }
        }
    }

    private static List<ChunkPos> continuationRoute(String spawn) {
        String[] components = spawn.split(",");
        require(components.length == 3, "Missing legacy spawn fixture");
        ChunkPos origin = chunkOf(Integer.parseInt(components[0]), Integer.parseInt(components[2]));
        return List.of(new ChunkPos(origin.x() + 400, origin.z() + 220),
                new ChunkPos(origin.x() + 440, origin.z() + 207),
                new ChunkPos(origin.x() + 480, origin.z() + 238));
    }

    private boolean staged(Class<?> type, String expectedSha) throws Exception {
        if (!expectedSha.matches("[a-f0-9]{64}")) return false;
        Path jar = Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI()).toRealPath();
        if (!jar.getParent().equals(runRoot.resolve("mods"))) return false;
        var md = MessageDigest.getInstance("SHA-256");
        try (var stream = new DigestInputStream(Files.newInputStream(jar), md)) {
            stream.transferTo(OutputStream.nullOutputStream());
        }
        return expectedSha.equals(HexFormat.of().formatHex(md.digest()));
    }

    private void fail(Exception failure) {
        failed = true;
        LOGGER.error("GEOLAB_V6_NATIVE_FAILED run_id={} phase={} hop={}", runId, phase, routeIndex + 1, failure);
        if (!done && server != null) server.halt(false);
    }

    private static ChunkPos chunkOf(int x, int z) {
        return new ChunkPos(Math.floorDiv(x, 16), Math.floorDiv(z, 16));
    }

    private static Properties readProperties(Path path) throws Exception {
        var result = new Properties();
        try (var input = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            result.load(input);
        }
        return result;
    }

    private static String encodeChunks(Iterable<ChunkPos> chunks) {
        var result = new ArrayList<String>();
        for (ChunkPos pos : chunks) result.add(pos.x() + "," + pos.z());
        return String.join(";", result);
    }

    private static List<ChunkPos> decodeChunks(String text) {
        var result = new ArrayList<ChunkPos>();
        for (String token : text.split(";")) {
            String[] xy = token.split(",");
            result.add(new ChunkPos(Integer.parseInt(xy[0]), Integer.parseInt(xy[1])));
        }
        return result;
    }

    private void updateInt(int value) {
        witnesses.update((byte) (value >>> 24));
        witnesses.update((byte) (value >>> 16));
        witnesses.update((byte) (value >>> 8));
        witnesses.update((byte) value);
    }

    private long quantile(double fraction) {
        return tickNanos.get(Math.max(0, (int) Math.ceil(tickNanos.size() * fraction) - 1));
    }

    private static long millis(long nanos) {
        return TimeUnit.NANOSECONDS.toMillis(nanos);
    }

    private static long usedHeap() {
        return ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed();
    }

    private static GcMetrics gcMetrics() {
        long count = 0, millis = 0;
        for (var bean : ManagementFactory.getGarbageCollectorMXBeans()) {
            count += Math.max(0, bean.getCollectionCount());
            millis += Math.max(0, bean.getCollectionTime());
        }
        return new GcMetrics(count, millis);
    }

    private void put(String key, Object value) {
        receipt.setProperty(key, value.toString());
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }

    private record ChunkSnapshot(int min, int max, int nonAir, int mixed, int packedBytes) {}
    private record GcMetrics(long count, long millis) {}
}
