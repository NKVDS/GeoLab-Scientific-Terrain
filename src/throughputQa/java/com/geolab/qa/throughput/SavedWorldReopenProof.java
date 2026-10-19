package com.geolab.qa.throughput;

import com.geolab.GeoLabRockBlocks;
import com.geolab.worldgen.geology.ScientificRockType;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;
import net.minecraft.world.level.levelgen.Heightmap;

/** Disk preflight is read-only; runtime snapshots use registry names, never numeric state IDs. */
public final class SavedWorldReopenProof {
    public static final String WORLD_NAME = "GeoLab-Throughput-QA";
    public static final int FORMAT = 1;
    private static final int MAX_CHUNK_BYTES = 64 * 1024 * 1024;
    private SavedWorldReopenProof() {}

    public static java.util.List<ChunkPos> targets(int originX, int originZ) {
        int endX = Math.addExact(originX, 16), endZ = Math.addExact(originZ, 8);
        require(originX >= -1_874_999 && originZ >= -1_874_999 && endX <= 1_875_000 && endZ <= 1_875_000,
                "Target rectangle outside supported world border");
        var result = new java.util.ArrayList<ChunkPos>(128);
        for (int z = originZ; z < endZ; z++) for (int x = originX; x < endX; x++) result.add(new ChunkPos(x, z));
        return java.util.List.copyOf(result);
    }

    public static void requireSafeRoot(Path root, String run) throws Exception {
        root = root.toAbsolutePath().normalize();
        require(run.matches("[a-zA-Z0-9_-]{1,64}")
                && root.endsWith(Path.of("run-chunk-throughput-probe/trials").resolve(run)), "Isolation denied");
        require(root.toRealPath().equals(root), "QA root aliases/symlinks denied");
        var properties = new Properties();
        try (var input = Files.newInputStream(root.resolve("server.properties"))) { properties.load(input); }
        require(WORLD_NAME.equals(properties.getProperty("level-name")), "QA world-name override denied");
        require("127.0.0.1".equals(properties.getProperty("server-ip"))
                && "0".equals(properties.getProperty("server-port")), "QA loopback/ephemeral-port required");
        Path world = root.resolve(WORLD_NAME);
        if (Files.exists(world)) require(world.toRealPath().equals(world), "QA world aliases/symlinks denied");
    }

    /** Also callable by a parent-owned JavaExec before FML starts: projectDir, existing trial id. */
    public static void main(String[] args) throws Exception {
        require(args.length == 2, "Expected project directory and existing trial id");
        Path root = Path.of(args[0]).toAbsolutePath().normalize()
                .resolve("run-chunk-throughput-probe/trials").resolve(args[1]);
        JsonObject baseline = preflight(root, args[1]);
        System.out.println("GEOLAB_SAVE_REOPEN_PREFLIGHT_OK targets=128 product_sha256="
                + baseline.get("product_sha256").getAsString());
    }

    public static JsonObject preflight(Path root, String run) throws Exception {
        requireSafeRoot(root, run);
        require(!Files.exists(root.resolve("throughput-reopen-result.json")), "Reopen receipt already exists; never overwrite");
        var baseline = JsonParser.parseString(Files.readString(root.resolve("throughput-result.json"))).getAsJsonObject();
        require(baseline.has("save_reopen_proof_format") && baseline.get("save_reopen_proof_format").getAsInt() == FORMAT,
                "Fresh trial with reopen proof format 1 required; old fixtures cannot prove persistence");
        require(run.equals(baseline.get("run").getAsString()), "Baseline run mismatch");
        require("fresh-generation".equals(baseline.get("mode").getAsString())
                && !baseline.get("read_from_save").getAsBoolean()
                && baseline.get("saved_target_region_payloads_verified_after_stop").getAsBoolean(),
                "Fresh baseline must have verified post-stop disk payloads");
        require(baseline.get("failure").isJsonNull() && baseline.get("fresh_noise_targets").getAsInt() == 128
                && baseline.get("send_ready_targets").getAsInt() == 128 && baseline.get("target_chunks").getAsInt() == 128,
                "Successful fresh 128-target baseline required");
        require(baseline.get("profile").getAsString().equals(Files.readString(root.resolve("expected-profile.txt")).trim()),
                "Baseline expected-profile mismatch");
        require(baseline.get("product_sha256").getAsString().matches("[0-9a-f]{64}"), "Invalid baseline product SHA");
        requireOriginalMods(root, baseline.get("product_sha256").getAsString());
        var snapshots = baseline.getAsJsonObject("save_reopen_chunk_snapshots");
        var legacyHashes = baseline.getAsJsonObject("semantic_block_and_height_hashes");
        require(snapshots != null && snapshots.size() == 128 && legacyHashes != null && legacyHashes.size() == 128,
                "Complete baseline snapshots required");
        require(baseline.has("target_origin_x") && baseline.has("target_origin_z"), "Baseline target origin required");
        var targets = targets(baseline.get("target_origin_x").getAsInt(), baseline.get("target_origin_z").getAsInt());
        for (var pos : targets) {
            require(snapshots.has(pos.toString()) && legacyHashes.has(pos.toString()), "Baseline missing " + pos);
            var snapshot = snapshots.getAsJsonObject(pos.toString());
            require(snapshot.get("block_and_height_sha256").getAsString().matches("[0-9a-f]{64}")
                    && snapshot.get("light_samples_sha256").getAsString().matches("[0-9a-f]{64}")
                    && snapshot.get("section_count").getAsInt() == 512, "Incomplete snapshot " + pos);
        }
        requireSavedTargets(root, targets);
        return baseline;
    }

    private static void requireOriginalMods(Path root, String productSha) throws Exception {
        Path mods = root.resolve("mods");
        require(Files.isDirectory(mods) && mods.toRealPath().equals(mods), "Original QA mods directory missing/aliased");
        java.util.List<Path> entries;
        try (var files = Files.list(mods)) { entries = files.toList(); }
        require(entries.size() == 2 && entries.stream().allMatch(path -> Files.isRegularFile(path)
                && path.getFileName().toString().endsWith(".jar")), "Reopen requires exactly the original product and throughput QA jars");
        Path qa = mods.resolve("geolab-throughput-qa-1.jar");
        require(entries.contains(qa), "Original throughput QA companion is missing");
        for (Path jar : entries) require(jar.toRealPath().equals(jar), "Original mods jar alias/symlink denied " + jar);
        Path product = entries.stream().filter(path -> !path.equals(qa)).findFirst().orElseThrow();
        require(product.getFileName().toString().startsWith("geolab-"), "Unexpected staged product name");
        String stagedSha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(product)));
        require(productSha.equals(stagedSha), "Original staged product SHA differs from saved baseline");
        try (var jar = new java.util.jar.JarFile(qa.toFile())) {
            for (String entry : new String[]{"META-INF/neoforge.mods.toml", "geolab-throughput-qa.mixins.json",
                    "com/geolab/qa/throughput/ChunkThroughputQa.class", "com/geolab/qa/throughput/SavedWorldReopenProof.class"})
                require(jar.getJarEntry(entry) != null, "Original QA jar lacks save/reopen probe entry " + entry);
        }
    }

    public static void requireSavedTargets(Path root, java.util.List<ChunkPos> targets) throws Exception {
        Path world = root.toAbsolutePath().normalize().resolve(WORLD_NAME);
        Path levelData = world.resolve("level.dat");
        require(Files.isRegularFile(levelData), "Existing level.dat required; fresh creation denied");
        require(levelData.toRealPath().equals(levelData), "level.dat aliases/symlinks denied");
        Path regionDirectory = overworldRegionDirectory(world);
        for (var pos : targets) {
            var chunk = readChunk(regionDirectory, pos);
            require(chunk.getIntOr("xPos", Integer.MIN_VALUE) == pos.x() && chunk.getIntOr("zPos", Integer.MIN_VALUE) == pos.z(),
                    "Saved chunk coordinates mismatch " + pos);
            require("minecraft:full".equals(chunk.getStringOr("Status", "")) && chunk.getBooleanOr("isLightOn", false),
                    "Saved target missing FULL/light-correct status " + pos);
            require(chunk.getIntOr("yPos", Integer.MIN_VALUE) == -128, "Saved target minimum section mismatch " + pos);
            var sectionYs = new java.util.HashSet<Integer>();
            for (var section : chunk.getListOrEmpty("sections").compoundStream().toList()) {
                int y = section.getInt("Y").orElse((int) section.getByteOr("Y", (byte) 0));
                require(y >= -129 && y <= 384, "Saved section outside tall light halo " + pos + " y=" + y);
                if (section.contains("block_states")) require(sectionYs.add(y), "Duplicate saved block section " + pos + " y=" + y);
            }
            require(sectionYs.size() == 512, "Saved target lost block sections " + pos);
            for (int y = -128; y <= 383; y++) require(sectionYs.contains(y), "Saved target missing section " + pos + " y=" + y);
            var heights = chunk.getCompoundOrEmpty("Heightmaps");
            for (String type : new String[]{"WORLD_SURFACE", "OCEAN_FLOOR", "MOTION_BLOCKING", "MOTION_BLOCKING_NO_LEAVES"})
                require(heights.getLongArray(type).filter(values -> values.length > 0).isPresent(), "Saved heightmap missing " + pos + " " + type);
        }
    }

    public static Path overworldRegionDirectory(Path world) throws Exception {
        world = world.toAbsolutePath().normalize();
        require(Files.isDirectory(world) && world.toRealPath().equals(world), "QA world missing/aliased");
        // Pinned 26.2 DimensionType.getStorageFolder: name.identifier().resolveAgainst(baseFolder.resolve("dimensions")).
        // Even minecraft:overworld now uses dimensions/minecraft/overworld; never fall back to the old root/region layout.
        Path directory = world;
        for (String segment : new String[]{"dimensions", "minecraft", "overworld", "region"}) {
            directory = directory.resolve(segment);
            require(directory.startsWith(world) && Files.isDirectory(directory)
                    && directory.toRealPath().equals(directory) && directory.toRealPath().startsWith(world),
                    "Pinned overworld storage directory missing/outside/aliased " + directory);
        }
        return directory;
    }

    // Use Minecraft's compression decoder, but open the MCA itself read-only (RegionFile can create/write headers).
    private static net.minecraft.nbt.CompoundTag readChunk(Path regionDir, ChunkPos pos) throws Exception {
        Path region = regionDir.resolve("r." + (pos.x() >> 5) + "." + (pos.z() >> 5) + ".mca");
        require(Files.isRegularFile(region) && region.toRealPath().equals(region), "Saved region missing/aliased " + region);
        try (var input = new RandomAccessFile(region.toFile(), "r")) {
            require(input.length() >= 8192, "Truncated MCA header");
            input.seek(4L * ((pos.x() & 31) + (pos.z() & 31) * 32));
            int entry = input.readInt(), sector = entry >>> 8, sectors = entry & 255;
            require(sector >= 2 && sectors > 0 && 4096L * (sector + sectors) <= input.length(), "Missing/truncated target " + pos);
            input.seek(sector * 4096L);
            int length = input.readInt(), version = input.readUnsignedByte();
            require(length > 1 && length <= sectors * 4096 - 4 && length <= MAX_CHUNK_BYTES, "Invalid target payload " + pos);
            require((version & 128) == 0, "External MCA payload not supported by this proof; stop rather than regenerate");
            var compression = RegionFileVersion.fromId(version);
            require(compression != null, "Unknown MCA compression " + version);
            byte[] bytes = new byte[length - 1];
            input.readFully(bytes);
            try (var decoded = new DataInputStream(compression.wrap(new ByteArrayInputStream(bytes)))) {
                return NbtIo.read(decoded, NbtAccounter.create(MAX_CHUNK_BYTES));
            }
        }
    }

    public static Map<String, Object> snapshot(LevelChunk chunk) throws Exception {
        var content = MessageDigest.getInstance("SHA-256");
        var light = MessageDigest.getInstance("SHA-256");
        var states = new IdentityHashMap<BlockState, String>();
        var rocks = new IdentityHashMap<Block, ScientificRockType>();
        for (var rock : ScientificRockType.values()) rocks.put(GeoLabRockBlocks.block(rock), rock);
        var axisCounts = new LinkedHashMap<String, Long>();
        var axisWitnesses = new LinkedHashMap<String, String>();
        var rockCounts = new LinkedHashMap<String, Long>();
        for (var rock : ScientificRockType.values()) rockCounts.put(rock.blockId(), 0L);
        BlockState last = null;
        int run = 0;
        var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        for (int sectionIndex = 0; sectionIndex < chunk.getSections().length; sectionIndex++) {
            var section = chunk.getSections()[sectionIndex];
            if (section.hasOnlyAir()) {
                if (last != air && run != 0) { stateRun(content, states, last, run); run = 0; }
                last = air; run += 4096; continue;
            }
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                var state = section.getBlockState(x, y, z);
                var rock = rocks.get(state.getBlock());
                if (rock != null) {
                    rockCounts.merge(rock.blockId(), 1L, Long::sum);
                    if (rock.oriented()) {
                        String key = rock.blockId() + ":" + state.getValue(RotatedPillarBlock.AXIS).getName();
                        axisCounts.merge(key, 1L, Long::sum);
                        axisWitnesses.putIfAbsent(key, (chunk.getPos().getMinBlockX() + x) + ","
                                + (chunk.getMinY() + sectionIndex * 16 + y) + "," + (chunk.getPos().getMinBlockZ() + z));
                    }
                }
                if (last != state && run != 0) { stateRun(content, states, last, run); run = 0; }
                last = state; run++;
            }
        }
        stateRun(content, states, last, run);
        int maxSurface = Integer.MIN_VALUE;
        for (var type : new Heightmap.Types[]{Heightmap.Types.WORLD_SURFACE, Heightmap.Types.OCEAN_FLOOR,
                Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES}) {
            text(content, type.name());
            for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                int height = chunk.getHeight(type, x, z);
                integer(content, height);
                if (type == Heightmap.Types.WORLD_SURFACE) maxSurface = Math.max(maxSurface, height);
            }
        }
        var position = new BlockPos.MutableBlockPos();
        // Every section, including beyond the vanilla packed-Y envelope, at stable 3x3 column probes.
        int samples = 0;
        for (int y = chunk.getMinY(); y < chunk.getMinY() + chunk.getHeight(); y += 8)
            for (int z : new int[]{0, 7, 15}) for (int x : new int[]{0, 7, 15}) {
                position.set(chunk.getPos().getMinBlockX() + x, y, chunk.getPos().getMinBlockZ() + z);
                integer(light, y); integer(light, x); integer(light, z);
                integer(light, chunk.getLevel().getBrightness(LightLayer.SKY, position));
                integer(light, chunk.getLevel().getBrightness(LightLayer.BLOCK, position));
                samples++;
            }
        var highY = new LinkedHashMap<String, String>();
        for (int y : new int[]{-2048, -1, 0, 2031, 2032, 2047, 2048, 4095, 4096, 6143}) {
            position.set(chunk.getPos().getMinBlockX() + 7, y, chunk.getPos().getMinBlockZ() + 7);
            var state = chunk.getBlockState(position);
            int sky = chunk.getLevel().getBrightness(LightLayer.SKY, position);
            int block = chunk.getLevel().getBrightness(LightLayer.BLOCK, position);
            highY.put(Integer.toString(y), canonical(state) + "|sky=" + sky + "|block=" + block);
            if (y == 6143) require(state.isAir() && sky == 15 && block == 0, "Upper envelope open-sky light invalid " + chunk.getPos());
        }
        var result = new LinkedHashMap<String, Object>();
        result.put("block_and_height_sha256", HexFormat.of().formatHex(content.digest()));
        result.put("light_samples_sha256", HexFormat.of().formatHex(light.digest()));
        result.put("light_sample_count", samples);
        result.put("high_y_block_and_light", highY);
        result.put("dedicated_rock_counts", rockCounts);
        result.put("dedicated_rock_axis_counts", axisCounts);
        result.put("dedicated_rock_axis_witnesses", axisWitnesses);
        result.put("max_surface_y", maxSurface);
        result.put("min_y", chunk.getMinY());
        result.put("height", chunk.getHeight());
        result.put("section_count", chunk.getSections().length);
        return result;
    }

    private static void stateRun(MessageDigest hash, IdentityHashMap<BlockState, String> states, BlockState state, int count) {
        text(hash, states.computeIfAbsent(state, SavedWorldReopenProof::canonical)); integer(hash, count);
    }
    private static String canonical(BlockState state) {
        var result = new StringBuilder(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
        state.getProperties().stream().sorted(java.util.Comparator.comparing(Property::getName))
                .forEach(property -> result.append('|').append(property.getName()).append('=').append(propertyValue(state, property)));
        return result.toString();
    }
    private static <T extends Comparable<T>> String propertyValue(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }
    private static void text(MessageDigest hash, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8); integer(hash, bytes.length); hash.update(bytes);
    }
    private static void integer(MessageDigest hash, int value) {
        hash.update((byte) value); hash.update((byte) (value >>> 8)); hash.update((byte) (value >>> 16)); hash.update((byte) (value >>> 24));
    }
    public static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
