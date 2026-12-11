package com.geolab.qa.s2snowworld;

import com.geolab.GeoLab;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.v5.S2AlpineSnowHistory;
import com.geolab.worldgen.v5.S2InheritedRelief;
import com.geolab.worldgen.v5.S2RockfallHistory;
import com.geolab.worldgen.v5.S2RunoffHistory;
import com.geolab.worldgen.v5.S2SeededAlpineChunkGenerator;
import com.geolab.worldgen.v5.S2WorldNbt;
import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Properties;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Isolated two-JVM proof that native S2 snow survives an ordinary save and reopen. */
@Mod("geolab_s2_snow_world_qa")
public final class S2SnowWorldQaMod {
    private static final Logger LOGGER = LoggerFactory.getLogger(S2SnowWorldQaMod.class);
    private static final boolean RIDGE = Boolean.getBoolean("geolab.s2RidgeSnowWorldQa");
    private static final boolean HORN = Boolean.getBoolean("geolab.s2HornWorldQa");
    private static final boolean PEAK = Boolean.getBoolean("geolab.s2PeakRealismWorldQa");
    // Both transects verify adjacent native chunks, disk payloads and their own material/shape evidence.
    private static final boolean RETREAT = Boolean.getBoolean("geolab.s2RetreatWorldQa") || HORN || PEAK;
    private static final String WORLD_NAME = "GeoLab-S2-Snow-World-QA";
    private static final String MODEL = PEAK ? System.getProperty("geolab.s2PeakRealismModel", S2SeededAlpineChunkGenerator.MODEL)
            : HORN ? "s2-cirque-horn-family-v20" : RETREAT ? "s2-retreat-ground-v18" : RIDGE ? "s2-ridge-snow-drift-v17" : S2AlpineSnowHistory.VERSION;
    private static final String SCOPE = PEAK ? "s2_" + MODEL.substring(MODEL.lastIndexOf('-')+1) + "_peak_realism"
            : HORN ? "s2_v20_horn_family" : RETREAT ? "s2_v18_retreat_transect" : RIDGE ? "s2_v17_seed73_ridge_snow_reopen_v1"
            : "s2_v8_seed73_47chunk_fresh_save_reopen_v2";
    private static final long SEED = HORN || PEAK ? Long.getLong("geolab.s2HornSeed",73L) : 73L;
    private static final ChunkPos TARGET = PEAK && S2MacroPatchEngine.hasAspectMelt(MODEL)
            ? (SEED == 73 ? new ChunkPos(-8,52) : new ChunkPos(-3,55))
            : PEAK && SEED == 73 && (S2MacroPatchEngine.EXPOSED_HEADWALL_VERSION.equals(MODEL)
            || S2MacroPatchEngine.BASAL_SEDIMENT_VERSION.equals(MODEL)
            || S2MacroPatchEngine.FACE_RECESSION_VERSION.equals(MODEL)
            || S2MacroPatchEngine.STRATIGRAPHIC_HEADWALL_VERSION.equals(MODEL)
            || S2MacroPatchEngine.hasDegreeDaySnow(MODEL))
            ? new ChunkPos(3,46) : HORN || PEAK ? new ChunkPos(SEED==73 ? 0 : -15,45)
            : RETREAT ? new ChunkPos(49,-42) : RIDGE ? new ChunkPos(-7, -7) : new ChunkPos(25, 25);
    private static final ChunkPos NEIGHBOR = new ChunkPos(TARGET.x()-1,TARGET.z());
    private static final String TARGET_COORDS = TARGET.x() + "," + TARGET.z();
    private static final int EXPECTED_CHUNKS = RETREAT ? 2 : RIDGE ? 1 : 47;
    private static final int MAX_CHUNK_BYTES = 64 * 1024 * 1024;
    private static Path root;
    private static String runId;
    private static String phase;
    private static String productSha;
    private static String qaSha;
    private static MinecraftServer server;
    private static Snapshot snapshot;
    private static Properties retreatCover;
    private static String generatorCodecJson;
    private static long chunkBatchNanos;
    private static long chunkBatchMillis;
    private static int chunkBatchCount;
    private static boolean passed;
    private static boolean halted;

    public S2SnowWorldQaMod(IEventBus ignored) throws Exception {
        require(Boolean.getBoolean("geolab.s2SnowWorldQa"), "QA companion requires its isolated Gradle launch");
        root = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        runId = System.getProperty("geolab.s2SnowWorldRunId", "");
        phase = System.getProperty("geolab.s2SnowWorldPhase", "");
        productSha = System.getProperty("geolab.s2SnowProductSha256", "");
        qaSha = System.getProperty("geolab.s2SnowQaSha256", "");
        requireIdentity();
        Path product = codeSource(GeoLab.class), qa = codeSource(S2SnowWorldQaMod.class);
        require(product.getParent().equals(root.resolve("mods")) && qa.getParent().equals(root.resolve("mods"))
                        && !product.equals(qa) && sha256(product).equals(productSha) && sha256(qa).equals(qaSha),
                "QA must execute the exact staged product and companion JARs");
        try (var files = Files.list(root.resolve("mods"))) {
            var staged = files.toList();
            require(staged.size() == 2 && staged.contains(product) && staged.contains(qa),
                    "QA requires exactly the two staged JARs");
        }
        Path world = root.resolve(WORLD_NAME);
        if (phase.equals("fresh")) {
            require(!Files.exists(world), "Fresh phase refuses an existing world directory");
            require(!Files.exists(root.resolve("s2-snow-world-fresh.properties")), "Fresh receipt already exists");
            if (PEAK && S2MacroPatchEngine.hasAspectMelt(MODEL)) {
                String packName = "geolab-aspect-melt-qa";
                Path pack = root.resolve(packName);
                require(Files.isRegularFile(pack.resolve("pack.mcmeta")), "Staged aspect-melt pack is missing");
                Files.createDirectories(world.resolve("datapacks"));
                Files.move(pack, world.resolve("datapacks").resolve(packName));
            }
        } else {
            require(phase.equals("reopen"), "Unknown QA phase");
            Properties fresh = loadReceipt(root.resolve("s2-snow-world-fresh.properties"));
            requireReceiptIdentity(fresh, "fresh");
            DiskChunk disk = readDiskChunk(world);
            requireSavedFullChunk(disk.tag());
            if (RETREAT) {
                var next = readDiskChunk(world, NEIGHBOR);
                requireSavedFullChunk(next.tag(), NEIGHBOR);
                require(next.payloadSha256().equals(fresh.getProperty("neighbor_payload_sha256")), "Neighbor changed before reopen");
            }
            require(disk.payloadSha256().equals(fresh.getProperty("disk_payload_sha256")),
                    "Saved target payload changed before reopen loading");
            requireLevelData(world);
            require(!Files.exists(root.resolve("s2-snow-world-reopen.properties")), "Reopen receipt already exists");
            LOGGER.info("GEOLAB_S2_SNOW_WORLD_PREFLIGHT_OK run_id={} phase=reopen product_sha256={} qa_sha256={} disk_payload_sha256={}",
                    runId, productSha, qaSha, disk.payloadSha256());
        }
        NeoForge.EVENT_BUS.addListener(S2SnowWorldQaMod::onStarted);
        NeoForge.EVENT_BUS.addListener(S2SnowWorldQaMod::onStopped);
    }

    private static void onStarted(ServerStartedEvent event) {
        server = event.getServer();
        try {
            require(server.getWorldData().getLevelName().equals(WORLD_NAME), "Unexpected world name");
            require(server.getWorldGenSettings().options().seed() == SEED, "Unexpected world seed");
            Path actualWorld = server.getWorldPath(LevelResource.ROOT).toRealPath();
            require(actualWorld.equals(root.resolve(WORLD_NAME).toRealPath()), "Server opened a non-isolated world");
            var level = server.overworld();
            require(level.getMinY() == TallWorldSpec.MIN_Y && level.getMaxY() == TallWorldSpec.MAX_BLOCK_Y,
                    "Unexpected S2 world height envelope");
            require(level.getChunkSource().getGenerator() instanceof S2SeededAlpineChunkGenerator,
                    "Preset did not select the real S2 generator");
            JsonObject encoded = ChunkGenerator.CODEC.encodeStart(
                    RegistryOps.create(JsonOps.INSTANCE, level.registryAccess()), level.getChunkSource().getGenerator())
                    .getOrThrow().getAsJsonObject();
            require(encoded.has("type") && "geolab:s2_seeded_alpine".equals(encoded.get("type").getAsString())
                            && encoded.has("model") && MODEL.equals(encoded.get("model").getAsString()),
                    "Runtime generator dispatch identity is not the requested S2 model: " + encoded);
            generatorCodecJson = encoded.toString();
            LevelChunk targetChunk = null;
            long batchStarted = System.nanoTime();
            int radius = RIDGE || RETREAT ? 0 : 3;
            for (int dz = -radius; dz <= radius; dz++) for (int dx = -radius; dx <= radius; dx++) {
                if ((dx == -3 && dz == -3) || (dx == 3 && dz == 3)) continue;
                int chunkX = TARGET.x() + dx, chunkZ = TARGET.z() + dz;
                LevelChunk loaded = level.getChunk(chunkX, chunkZ);
                require(loaded.getPersistedStatus() == ChunkStatus.FULL,
                        "Batch runtime chunk is not FULL: " + chunkX + "," + chunkZ);
                chunkBatchCount++;
                if (dx == 0 && dz == 0) targetChunk = loaded;
            }
            if (RETREAT) {
                var neighbor=level.getChunk(NEIGHBOR.x(),NEIGHBOR.z());
                require(neighbor.getPersistedStatus()==ChunkStatus.FULL && neighbor.isLightCorrect(), "Neighbor not ready");
                chunkBatchCount++;
                retreatCover=PEAK ? HornTransect.inspectRealism(level,TARGET,MODEL) : HORN ? HornTransect.inspect(level,SEED) : RetreatTransect.inspect(level,targetChunk,neighbor);
            }
            chunkBatchNanos = System.nanoTime() - batchStarted;
            chunkBatchMillis = java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(chunkBatchNanos);
            require(chunkBatchCount == EXPECTED_CHUNKS && chunkBatchNanos > 0 && targetChunk != null,
                    "Requested chunk batch was not completed");
            require(targetChunk.isLightCorrect(), "Target runtime chunk is not light-correct");
            if (RETREAT) {
                snapshot = new Snapshot(retreatCover.getProperty("transect_sha256"),0,0,0,0,0,0,0,0,"");
            } else snapshot = inspect(level, targetChunk);
            if (RIDGE) retreatCover = S2RetreatCoverProbe.verify(level.palettedContainerFactory());
            if (phase.equals("reopen")) {
                Properties fresh = loadReceipt(root.resolve("s2-snow-world-fresh.properties"));
                if (RIDGE || RETREAT) for (var key : retreatCover.stringPropertyNames())
                    require(retreatCover.getProperty(key).equals(fresh.getProperty(key)), "Detached cover replay differs: " + key);
                require(snapshot.semanticSha256().equals(fresh.getProperty("semantic_sha256")),
                        "Reopened target differs from the fresh runtime snapshot");
                require(generatorCodecJson.equals(fresh.getProperty("generator_codec_json")),
                        "Reopened generator codec identity differs from fresh phase");
            }
            passed = true;
            LOGGER.info("GEOLAB_S2_SNOW_WORLD_OK run_id={} phase={} product_sha256={} qa_sha256={} scope={} seed={} chunk={} chunk_batch_count={} chunk_batch_nanos={} chunk_batch_millis={} semantic_sha256={} snow_witness={} surface_y_min={} surface_y_max={}",
                    runId, phase, productSha, qaSha, SCOPE, SEED, TARGET_COORDS, chunkBatchCount, chunkBatchNanos, chunkBatchMillis,
                    snapshot.semanticSha256(), snapshot.snowWitness(),
                    snapshot.minSurfaceY(), snapshot.maxSurfaceY());
        } catch (Throwable failure) {
            passed = false;
            LOGGER.error("GEOLAB_S2_SNOW_WORLD_FAILED run_id={} phase={} scope={}", runId, phase, SCOPE, failure);
        } finally {
            halted = true;
            server.halt(false);
        }
    }

    private static void onStopped(ServerStoppedEvent event) {
        if (!passed || !halted || server != event.getServer() || snapshot == null) return;
        try {
            Path world = root.resolve(WORLD_NAME);
            requireLevelData(world);
            DiskChunk disk = readDiskChunk(world);
            requireSavedFullChunk(disk.tag());
            Properties receipt = new Properties();
            if (RIDGE || RETREAT) receipt.putAll(retreatCover);
            if (RETREAT) {
                var next=readDiskChunk(world, NEIGHBOR);
                requireSavedFullChunk(next.tag(),NEIGHBOR);
                receipt.setProperty("neighbor_payload_sha256",next.payloadSha256());
            }
            receipt.setProperty("run_id", runId);
            receipt.setProperty("phase", phase);
            receipt.setProperty("scope", SCOPE);
            receipt.setProperty("product_sha256", productSha);
            receipt.setProperty("qa_sha256", qaSha);
            receipt.setProperty("generator_type", "geolab:s2_seeded_alpine");
            receipt.setProperty("generator_model", MODEL);
            receipt.setProperty("generator_codec_json", generatorCodecJson);
            receipt.setProperty("seed", Long.toString(SEED));
            receipt.setProperty("chunk", TARGET_COORDS);
            receipt.setProperty("chunk_batch_count", Integer.toString(chunkBatchCount));
            receipt.setProperty("chunk_batch_nanos", Long.toString(chunkBatchNanos));
            receipt.setProperty("chunk_batch_millis", Long.toString(chunkBatchMillis));
            receipt.setProperty("persisted_status", "minecraft:full");
            receipt.setProperty("light_correct", "true");
            if (!RETREAT) {
            receipt.setProperty("oracle_block_reads", Long.toString(snapshot.blockReads()));
            receipt.setProperty("oracle_height_reads", Long.toString(snapshot.heightReads()));
            receipt.setProperty("light_samples", Integer.toString(snapshot.lightSamples()));
            receipt.setProperty("snow_columns", Integer.toString(snapshot.snowColumns()));
            receipt.setProperty("snow_block_states", Integer.toString(snapshot.snowBlockStates()));
            receipt.setProperty("layered_snow_states", Integer.toString(snapshot.layeredSnowStates()));
            receipt.setProperty("surface_y_min", Integer.toString(snapshot.minSurfaceY()));
            receipt.setProperty("surface_y_max", Integer.toString(snapshot.maxSurfaceY()));
            receipt.setProperty("snow_witness", snapshot.snowWitness());
            String[] witness = snapshot.snowWitness().split(",");
            require(witness.length == 4, "Internal snow witness encoding mismatch");
            receipt.setProperty("snow_witness_x", witness[0]);
            receipt.setProperty("snow_witness_y", witness[1]);
            receipt.setProperty("snow_witness_z", witness[2]);
            receipt.setProperty("snow_witness_layers", witness[3]);
            }
            receipt.setProperty("semantic_sha256", snapshot.semanticSha256());
            receipt.setProperty("disk_payload_sha256", disk.payloadSha256());
            receipt.setProperty("reopen_disk_preflight_full", Boolean.toString(phase.equals("reopen")));
            Path output = root.resolve("s2-snow-world-" + phase + ".properties");
            try (var stream = Files.newOutputStream(output, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                receipt.store(stream, "GeoLab isolated S2 native snow " + phase + " receipt");
            }
            LOGGER.info("GEOLAB_S2_SNOW_WORLD_SAVED_OK run_id={} phase={} product_sha256={} qa_sha256={} disk_payload_sha256={}",
                    runId, phase, productSha, qaSha, disk.payloadSha256());
        } catch (Throwable failure) {
            LOGGER.error("GEOLAB_S2_SNOW_WORLD_FAILED run_id={} phase={} reason=post_stop_disk", runId, phase, failure);
        }
    }

    private static Snapshot inspect(net.minecraft.server.level.ServerLevel level, LevelChunk chunk) throws Exception {
        var oracle = RIDGE ? null : new S2AlpineSnowHistory(SEED,
                new S2RunoffHistory(new S2RockfallHistory(new S2InheritedRelief(SEED))));
        var horizons = RIDGE ? new S2MacroPatchEngine(SEED,S2WorldNbt.prepare(SEED,MODEL,
                S2WorldNbt.generationIdentity(MODEL))).projectChunkColumns(TARGET.x(), TARGET.z()) : null;
        if (RIDGE) {
            requireSnowLayers(chunk, -103, 2959, -102, 5);
            requireSnowLayers(chunk, -104, 2960, -97, 6);
        }
        MessageDigest semantic = MessageDigest.getInstance("SHA-256");
        long blockReads = 0, heightReads = 0;
        int snowColumns = 0, snowBlocks = 0, layered = 0;
        int minSurface = Integer.MAX_VALUE, maxSurface = Integer.MIN_VALUE, lightSamples = 0;
        String witness = null;
        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            int wx = TARGET.getMinBlockX() + x, wz = TARGET.getMinBlockZ() + z;
            var column = RIDGE ? null : oracle.sample(wx, wz);
            var horizon = RIDGE ? horizons[z * 16 + x] : null;
            boolean snowColumn = false;
            for (int y = level.getMinY(); y <= level.getMaxY(); y++) {
                BlockState expected = RIDGE ? horizon.stateAt(y) : oracleState(column, y);
                BlockState actual = chunk.getBlockState(mutable.set(wx, y, wz));
                require(actual.equals(expected), "Oracle mismatch at " + wx + "," + y + "," + wz
                        + ": expected " + expected + " found " + actual);
                update(semantic, actual.toString());
                if (actual.is(Blocks.SNOW_BLOCK)) {
                    snowBlocks++;
                    snowColumn = true;
                    if (witness == null) witness = wx + "," + y + "," + wz + ",8";
                } else if (actual.is(Blocks.SNOW)) {
                    int layers = actual.getValue(SnowLayerBlock.LAYERS);
                    require(layers >= 1 && layers <= 7, "Invalid native snow layers");
                    layered++;
                    snowColumn = true;
                    witness = witness == null || witness.endsWith(",8") ? wx + "," + y + "," + wz + "," + layers : witness;
                }
                blockReads++;
            }
            if (snowColumn) snowColumns++;
            for (var type : new Heightmap.Types[]{Heightmap.Types.WORLD_SURFACE, Heightmap.Types.OCEAN_FLOOR,
                    Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES}) {
                int expectedFirst = level.getMinY();
                for (int y = level.getMaxY(); y >= level.getMinY(); y--) {
                    if (type.isOpaque().test(RIDGE ? horizon.stateAt(y) : oracleState(column, y))) { expectedFirst = y + 1; break; }
                }
                int actualFirst = chunk.getOrCreateHeightmapUnprimed(type).getFirstAvailable(x, z);
                require(actualFirst == expectedFirst, "Heightmap mismatch " + type + " at " + wx + "," + wz);
                update(semantic, type.name() + "=" + actualFirst);
                heightReads++;
                if (type == Heightmap.Types.WORLD_SURFACE) {
                    int visibleY = actualFirst - 1;
                    minSurface = Math.min(minSurface, visibleY);
                    maxSurface = Math.max(maxSurface, visibleY);
                }
            }
            int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
            mutable.set(wx, top + 1, wz);
            int sky = level.getBrightness(LightLayer.SKY, mutable), block = level.getBrightness(LightLayer.BLOCK, mutable);
            require(sky == 15 && block == 0, "Open-sky light mismatch at " + mutable);
            update(semantic, "light=" + sky + "," + block);
            lightSamples++;
        }
        require(snowColumns > 0 && snowBlocks + layered > 0 && witness != null, "Target has no visible native snow");
        return new Snapshot(HexFormat.of().formatHex(semantic.digest()), blockReads, heightReads, lightSamples,
                snowColumns, snowBlocks, layered, minSurface, maxSurface, witness);
    }

    private static void requireSnowLayers(LevelChunk chunk, int x, int y, int z, int layers) {
        BlockState actual = chunk.getBlockState(new BlockPos(x, y, z));
        require(actual.is(Blocks.SNOW) && actual.getValue(SnowLayerBlock.LAYERS) == layers,
                "Native ridge snow witness mismatch at " + x + "," + y + "," + z + ": " + actual);
    }

    private static BlockState oracleState(S2AlpineSnowHistory.Column column, int y) {
        if (y <= column.terrain().rockTop()) return Blocks.STONE.defaultBlockState();
        if (y <= column.terrain().surfaceTop()) return Blocks.GRAVEL.defaultBlockState();
        if (y <= column.terrain().surfaceTop() + column.snowBlocks()) return Blocks.SNOW_BLOCK.defaultBlockState();
        if (column.snowLayers() > 0 && y == column.topY())
            return Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, column.snowLayers());
        return Blocks.AIR.defaultBlockState();
    }

    private static void requireLevelData(Path world) throws Exception {
        world = world.toAbsolutePath().normalize();
        require(Files.isDirectory(world) && world.toRealPath().equals(world), "Saved world missing/aliased");
        Path levelDat = world.resolve("level.dat");
        require(Files.isRegularFile(levelDat) && levelDat.toRealPath().equals(levelDat), "Saved level.dat missing/aliased");
        CompoundTag levelData = NbtIo.readCompressed(levelDat, NbtAccounter.create(16 * 1024 * 1024))
                .getCompound("Data").orElseThrow();
        require(WORLD_NAME.equals(levelData.getString("LevelName").orElseThrow()), "Saved level name mismatch");

        if (RIDGE || RETREAT) {
            var saved = S2WorldNbt.read(levelData).orElseThrow();
            require(saved.equals(S2WorldNbt.prepare(SEED, MODEL, S2WorldNbt.generationIdentity(MODEL))),
                    "Saved planetary generation identity differs from the tested default");
        }
        Path settingsDir = world;
        for (String segment : new String[]{"data", "minecraft"}) {
            settingsDir = settingsDir.resolve(segment);
            require(Files.isDirectory(settingsDir) && settingsDir.toRealPath().equals(settingsDir),
                    "Pinned world-gen settings directory missing/aliased: " + settingsDir);
        }
        Path settingsFile = settingsDir.resolve("world_gen_settings.dat");
        require(Files.isRegularFile(settingsFile) && settingsFile.toRealPath().equals(settingsFile),
                "Saved world-gen settings missing/aliased");
        CompoundTag worldGen = NbtIo.readCompressed(settingsFile, NbtAccounter.create(16 * 1024 * 1024))
                .getCompound("data").orElseThrow();
        require(worldGen.getLong("seed").orElseThrow() == SEED, "Saved seed mismatch");
        CompoundTag generator = worldGen.getCompoundOrEmpty("dimensions")
                .getCompoundOrEmpty("minecraft:overworld").getCompoundOrEmpty("generator");
        require("geolab:s2_seeded_alpine".equals(generator.getStringOr("type", ""))
                        && MODEL.equals(generator.getStringOr("model", "")),
                "Saved world-gen settings lost requested S2 generator identity");
    }

    private static DiskChunk readDiskChunk(Path world) throws Exception {
        return readDiskChunk(world, TARGET);
    }
    private static DiskChunk readDiskChunk(Path world, ChunkPos pos) throws Exception {
        world = world.toAbsolutePath().normalize();
        require(Files.isDirectory(world) && world.toRealPath().equals(world), "Saved world missing/aliased");
        Path regionDir = world;
        for (String segment : new String[]{"dimensions", "minecraft", "overworld", "region"}) {
            regionDir = regionDir.resolve(segment);
            require(Files.isDirectory(regionDir) && regionDir.toRealPath().equals(regionDir),
                    "Pinned overworld region directory missing/aliased: " + regionDir);
        }
        Path region = regionDir.resolve("r." + Math.floorDiv(pos.x(), 32) + "."
                + Math.floorDiv(pos.z(), 32) + ".mca");
        require(Files.isRegularFile(region) && region.toRealPath().equals(region), "Saved target region missing/aliased");
        try (var input = new RandomAccessFile(region.toFile(), "r")) {
            require(input.length() >= 8192, "Truncated MCA header");
            input.seek(4L * ((pos.x() & 31) + (pos.z() & 31) * 32));
            int entry = input.readInt(), sector = entry >>> 8, sectors = entry & 255;
            require(sector >= 2 && sectors > 0 && 4096L * (sector + sectors) <= input.length(),
                    "Missing/truncated target chunk payload");
            input.seek(sector * 4096L);
            int length = input.readInt(), version = input.readUnsignedByte();
            require(length > 1 && length <= sectors * 4096 - 4 && length <= MAX_CHUNK_BYTES,
                    "Invalid target chunk payload length");
            require((version & 128) == 0, "External MCA payload is not accepted by this proof");
            var compression = RegionFileVersion.fromId(version);
            require(compression != null, "Unknown MCA compression id " + version);
            byte[] bytes = new byte[length - 1];
            input.readFully(bytes);
            String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
            try (var decoded = new DataInputStream(compression.wrap(new ByteArrayInputStream(bytes)))) {
                return new DiskChunk(NbtIo.read(decoded, NbtAccounter.create(MAX_CHUNK_BYTES)), hash);
            }
        }
    }

    private static void requireSavedFullChunk(CompoundTag chunk) {
        requireSavedFullChunk(chunk,TARGET);
    }
    private static void requireSavedFullChunk(CompoundTag chunk, ChunkPos pos) {
        require(chunk.getIntOr("xPos", Integer.MIN_VALUE) == pos.x()
                        && chunk.getIntOr("zPos", Integer.MIN_VALUE) == pos.z(),
                "Saved target coordinates mismatch");
        require("minecraft:full".equals(chunk.getStringOr("Status", ""))
                        && chunk.getBooleanOr("isLightOn", false),
                "Saved target is not FULL/light-correct");
        var heights = chunk.getCompoundOrEmpty("Heightmaps");
        for (String name : new String[]{"WORLD_SURFACE", "OCEAN_FLOOR", "MOTION_BLOCKING", "MOTION_BLOCKING_NO_LEAVES"})
            require(heights.getLongArray(name).filter(values -> values.length > 0).isPresent(),
                    "Saved target lacks heightmap " + name);
    }

    private static void requireIdentity() throws Exception {
        require(runId.matches("[A-Za-z0-9_-]{8,64}") && root.getFileName().toString().equals(runId)
                        && root.toRealPath().equals(root) && productSha.matches("[a-f0-9]{64}")
                        && qaSha.matches("[a-f0-9]{64}"), "Run directory or SHA identity mismatch");
        Path trials = root.getParent();
        require(trials != null && "trials".equals(trials.getFileName().toString())
                        && trials.getParent() != null && "s2-snow-world-runtime".equals(trials.getParent().getFileName().toString())
                        && trials.getParent().getParent() != null && "build".equals(trials.getParent().getParent().getFileName().toString()),
                "QA is outside the isolated build trial directory");
        var properties = new Properties();
        try (var input = Files.newInputStream(root.resolve("server.properties"))) { properties.load(input); }
        require(WORLD_NAME.equals(properties.getProperty("level-name"))
                        && "geolab:s2_seeded_alpine".equals(properties.getProperty("level-type"))
                        && Long.toString(SEED).equals(properties.getProperty("level-seed"))
                        && "127.0.0.1".equals(properties.getProperty("server-ip"))
                        && "0".equals(properties.getProperty("server-port"))
                        && "2".equals(properties.getProperty("view-distance"))
                        && "2".equals(properties.getProperty("simulation-distance")),
                "Pinned isolated server.properties mismatch");
    }

    private static void requireReceiptIdentity(Properties receipt, String expectedPhase) {
        require(runId.equals(receipt.getProperty("run_id")) && expectedPhase.equals(receipt.getProperty("phase"))
                        && SCOPE.equals(receipt.getProperty("scope")) && productSha.equals(receipt.getProperty("product_sha256"))
                        && qaSha.equals(receipt.getProperty("qa_sha256")) && MODEL.equals(receipt.getProperty("generator_model"))
                        && receipt.getProperty("generator_codec_json", "").contains("\"type\":\"geolab:s2_seeded_alpine\"")
                        && receipt.getProperty("generator_codec_json", "").contains("\"model\":\"" + MODEL + "\"")
                        && Long.toString(SEED).equals(receipt.getProperty("seed")) && TARGET_COORDS.equals(receipt.getProperty("chunk"))
                        && Integer.toString(EXPECTED_CHUNKS).equals(receipt.getProperty("chunk_batch_count"))
                        && receipt.getProperty("chunk_batch_nanos", "").matches("[1-9][0-9]*")
                        && receipt.getProperty("chunk_batch_millis", "").matches("[0-9]+")
                        && "minecraft:full".equals(receipt.getProperty("persisted_status"))
                        && "true".equals(receipt.getProperty("light_correct"))
                        && receipt.getProperty("semantic_sha256", "").matches("[a-f0-9]{64}")
                        && receipt.getProperty("disk_payload_sha256", "").matches("[a-f0-9]{64}"),
                "Fresh receipt identity/evidence mismatch");
    }

    private static Properties loadReceipt(Path path) throws Exception {
        require(Files.isRegularFile(path) && path.toRealPath().equals(path), "Required receipt missing/aliased: " + path);
        var receipt = new Properties();
        try (var input = Files.newInputStream(path)) { receipt.load(input); }
        return receipt;
    }

    private static Path codeSource(Class<?> type) throws Exception {
        return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI()).toRealPath();
    }

    private static String sha256(Path path) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)));
    }

    private static void update(MessageDigest digest, String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        digest.update((byte) bytes.length);
        digest.update((byte) (bytes.length >>> 8));
        digest.update(bytes);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }

    private record DiskChunk(CompoundTag tag, String payloadSha256) {}
    private record Snapshot(String semanticSha256, long blockReads, long heightReads, int lightSamples,
                            int snowColumns, int snowBlockStates, int layeredSnowStates,
                            int minSurfaceY, int maxSurfaceY, String snowWitness) {}
}
