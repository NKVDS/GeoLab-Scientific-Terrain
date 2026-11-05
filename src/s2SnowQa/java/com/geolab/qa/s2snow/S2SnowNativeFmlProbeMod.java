package com.geolab.qa.s2snow;

import com.geolab.GeoLab;
import com.geolab.worldgen.v5.S2AlpineSnowHistory;
import com.geolab.worldgen.v5.S2InheritedRelief;
import com.geolab.worldgen.v5.S2RockfallHistory;
import com.geolab.worldgen.v5.S2RunoffHistory;
import com.geolab.worldgen.v5.S2SeededAlpineChunkGenerator;
import com.geolab.worldgen.v5.S2SeededAlpineRegion;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.Properties;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Disposable FML-loaded native S2 adapter probe; exits before server/world setup. */
@Mod("geolab_s2_snow_qa")
public final class S2SnowNativeFmlProbeMod {
    private static final Logger LOGGER = LoggerFactory.getLogger(S2SnowNativeFmlProbeMod.class);
    private static final String SCOPE = "s2_v8_one_detached_protochunk_native_snow_codec";
    private static final long SEED = 73L;
    private static final ChunkPos CHUNK_POS = new ChunkPos(25, 25);

    public S2SnowNativeFmlProbeMod(IEventBus bus) {
        if (!Boolean.getBoolean("geolab.s2SnowFmlProbe"))
            throw new IllegalStateException("S2 snow QA companion requires its isolated Gradle probe");
        bus.addListener(this::onLoadComplete);
    }

    private void onLoadComplete(FMLLoadCompleteEvent event) {
        event.enqueueWork(() -> {
            try {
                runFixture();
                System.out.flush();
                System.err.flush();
                System.exit(0);
            } catch (Throwable failure) {
                LOGGER.error("GEOLAB_S2_SNOW_FML_FAILED scope={}", SCOPE, failure);
                failure.printStackTrace(System.err);
                System.err.flush();
                System.exit(1);
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static void runFixture() throws Exception {
        Path root = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        String runId = System.getProperty("geolab.s2SnowFmlRunId", "");
        String productSha = System.getProperty("geolab.s2SnowProductSha256", "");
        String qaSha = System.getProperty("geolab.s2SnowQaSha256", "");
        requireTrialIdentity(root, runId, productSha, qaSha);

        Path product = codeSource(GeoLab.class);
        Path qa = codeSource(S2SnowNativeFmlProbeMod.class);
        if (!product.getParent().equals(root.resolve("mods")) || !qa.getParent().equals(root.resolve("mods"))
                || product.equals(qa) || !sha256(product).equals(productSha) || !sha256(qa).equals(qaSha))
            throw new IllegalStateException("Probe must execute the exact staged product and QA JARs");
        try (var files = Files.list(root.resolve("mods"))) {
            var staged = files.toList();
            if (staged.size() != 2 || !staged.contains(product) || !staged.contains(qa))
                throw new IllegalStateException("Probe requires exactly two staged JARs");
        }
        requireNoWorld(root);

        var lookup = VanillaRegistries.createLookup();
        Registry<Biome> biomes = (Registry<Biome>) MappedRegistry.class
                .getConstructor(net.minecraft.resources.ResourceKey.class, com.mojang.serialization.Lifecycle.class)
                .newInstance(Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        lookup.lookupOrThrow(Registries.BIOME).listElements()
                .forEach(holder -> Registry.register(biomes, holder.key(), holder.value()));
        biomes.freeze();
        var registries = new ArrayList<Registry<?>>();
        BuiltInRegistries.REGISTRY.forEach(registries::add);
        registries.add(biomes);
        var access = (RegistryAccess) Class.forName("net.minecraft.core.RegistryAccess$ImmutableRegistryAccess")
                .getConstructor(java.util.List.class).newInstance(registries);

        var biome = access.lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS);
        var generator = new S2SeededAlpineChunkGenerator(new FixedBiomeSource(biome));
        verifyCodecIdentities(generator, access);

        var zero = DensityFunctions.constant(0);
        var settings = new NoiseGeneratorSettings(new NoiseSettings(-64, 384, 1, 2),
                Blocks.STONE.defaultBlockState(), Blocks.WATER.defaultBlockState(),
                new NoiseRouter(zero, zero, zero, zero, zero, zero, zero, zero, zero, zero,
                        zero, zero, zero, zero, zero),
                SurfaceRules.state(Blocks.STONE.defaultBlockState()), java.util.List.of(),
                63, false, false, false, false);
        RandomState random = RandomState.create(settings, lookup.lookupOrThrow(Registries.NOISE), SEED);
        generator.createState(lookup.lookupOrThrow(Registries.STRUCTURE_SET), random, SEED);
        var oracle = new S2AlpineSnowHistory(SEED,
                new S2RunoffHistory(new S2RockfallHistory(new S2InheritedRelief(SEED))));

        LevelHeightAccessor height = LevelHeightAccessor.create(generator.getMinY(), generator.getGenDepth());
        var factory = PalettedContainerFactory.create(access);
        var chunk = new ProtoChunk(CHUNK_POS, UpgradeData.EMPTY, height, factory, null);
        generator.fillFromNoise(Blender.empty(), random, null, chunk).join();

        long reads = 0;
        int snowColumns = 0, snowBlockColumns = 0, layeredColumns = 0;
        int snowBlocks = 0, layerStates = 0;
        net.minecraft.core.BlockPos corruptionPos = null;
        BlockState corruptionExpected = null;
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            int worldX = chunk.getPos().getMinBlockX() + x;
            int worldZ = chunk.getPos().getMinBlockZ() + z;
            var column = generator.getBaseColumn(worldX, worldZ, height, random);
            var oracleColumn = oracle.sample(worldX, worldZ);
            boolean columnSnow = false, columnBlock = false, columnLayer = false;
            for (int y = height.getMinY(); y <= height.getMaxY(); y++) {
                var expected = oracleState(oracleColumn, y);
                var baseState = column.getBlock(y);
                var actual = chunk.getBlockState(new net.minecraft.core.BlockPos(worldX, y, worldZ));
                requireOracleState(baseState, expected, "base-column", worldX, y, worldZ);
                requireOracleState(actual, expected, "native fill", worldX, y, worldZ);
                if (actual.is(Blocks.SNOW_BLOCK)) {
                    snowBlocks++;
                    columnSnow = columnBlock = true;
                } else if (actual.is(Blocks.SNOW)) {
                    int layers = actual.getValue(SnowLayerBlock.LAYERS);
                    if (layers < 1 || layers > 7) throw new AssertionError("Invalid partial snow layers");
                    layerStates++;
                    columnSnow = columnLayer = true;
                }
                if (corruptionPos == null && (actual.is(Blocks.SNOW_BLOCK) || actual.is(Blocks.SNOW))) {
                    corruptionPos = new net.minecraft.core.BlockPos(worldX, y, worldZ);
                    corruptionExpected = expected;
                }
                reads++;
            }
            if (columnSnow) snowColumns++;
            if (columnBlock) snowBlockColumns++;
            if (columnLayer) layeredColumns++;
            for (var type : new Heightmap.Types[]{Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG}) {
                int expectedFirst = height.getMinY();
                for (int y = height.getMaxY(); y >= height.getMinY(); y--) {
                    if (type.isOpaque().test(oracleState(oracleColumn, y))) {
                        expectedFirst = y + 1;
                        break;
                    }
                }
                int nativeFirst = chunk.getOrCreateHeightmapUnprimed(type).getFirstAvailable(x, z);
                int queriedFirst = generator.getBaseHeight(worldX, worldZ, type, height, random);
                if (nativeFirst != expectedFirst || queriedFirst != expectedFirst)
                    throw new AssertionError("S2 heightmap/base-height mismatch for " + type + " at " + worldX + "," + worldZ);
            }
        }
        if (snowColumns == 0 || snowBlocks + layerStates == 0)
            throw new AssertionError("Seed 73 chunk 25,25 contained no visible native snow");
        if (corruptionPos == null || corruptionExpected == null)
            throw new AssertionError("No snow state was available for the oracle corruption check");
        BlockState corrupted = corruptionExpected.is(Blocks.SNOW_BLOCK)
                ? Blocks.AIR.defaultBlockState()
                : corruptionExpected.setValue(SnowLayerBlock.LAYERS,
                        corruptionExpected.getValue(SnowLayerBlock.LAYERS) == 1 ? 2 : 1);
        chunk.setBlockState(corruptionPos, corrupted, 0);
        boolean corruptionRejected = false;
        try {
            requireOracleState(chunk.getBlockState(corruptionPos), corruptionExpected, "corruption check",
                    corruptionPos.getX(), corruptionPos.getY(), corruptionPos.getZ());
        } catch (AssertionError expectedFailure) {
            corruptionRejected = true;
        } finally {
            chunk.setBlockState(corruptionPos, corruptionExpected, 0);
        }
        if (!corruptionRejected || !chunk.getBlockState(corruptionPos).equals(corruptionExpected))
            throw new AssertionError("Independent oracle failed to reject and restore a corrupted snow state");

        requireNoWorld(root);
        Properties receipt = new Properties();
        receipt.setProperty("run_id", runId);
        receipt.setProperty("product_sha256", productSha);
        receipt.setProperty("qa_sha256", qaSha);
        receipt.setProperty("scope", SCOPE);
        receipt.setProperty("status", "completed_before_world_storage");
        receipt.setProperty("codec_v8_roundtrip", "true");
        receipt.setProperty("codec_v7_roundtrip", "true");
        receipt.setProperty("codec_default_v1_roundtrip", "true");
        receipt.setProperty("fill_base_column_parity", "true");
        receipt.setProperty("heightmap_base_height_parity", "true");
        receipt.setProperty("oracle_corruption_rejected", "true");
        receipt.setProperty("seed", Long.toString(SEED));
        receipt.setProperty("chunk", "25,25");
        receipt.setProperty("reads", Long.toString(reads));
        receipt.setProperty("snow_columns", Integer.toString(snowColumns));
        receipt.setProperty("snow_block_columns", Integer.toString(snowBlockColumns));
        receipt.setProperty("layered_columns", Integer.toString(layeredColumns));
        receipt.setProperty("snow_blocks", Integer.toString(snowBlocks));
        receipt.setProperty("layer_states", Integer.toString(layerStates));
        try (var output = Files.newOutputStream(root.resolve("s2-snow-fml-success.properties"),
                StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            receipt.store(output, "Pinned FML S2 detached native snow probe; not saved-world evidence");
        }
        LOGGER.info("GEOLAB_S2_SNOW_FML_OK run_id={} product_sha256={} qa_sha256={} scope={} seed={} chunk=25,25 reads={} snow_columns={} snow_block_columns={} layered_columns={} snow_blocks={} layer_states={}",
                runId, productSha, qaSha, SCOPE, SEED, reads, snowColumns, snowBlockColumns,
                layeredColumns, snowBlocks, layerStates);
    }

    private static BlockState oracleState(S2AlpineSnowHistory.Column column, int y) {
        if (y <= column.terrain().rockTop()) return Blocks.STONE.defaultBlockState();
        if (y <= column.terrain().surfaceTop()) return Blocks.GRAVEL.defaultBlockState();
        if (y <= column.terrain().surfaceTop() + column.snowBlocks())
            return Blocks.SNOW_BLOCK.defaultBlockState();
        if (column.snowLayers() > 0 && y == column.topY())
            return Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, column.snowLayers());
        return Blocks.AIR.defaultBlockState();
    }

    private static void requireOracleState(BlockState actual, BlockState expected, String surface,
                                           int x, int y, int z) {
        if (!actual.equals(expected))
            throw new AssertionError(surface + "/oracle mismatch at " + x + "," + y + "," + z
                    + ": expected " + expected + " but found " + actual);
    }

    private static void verifyCodecIdentities(S2SeededAlpineChunkGenerator generator, RegistryAccess access) {
        var ops = RegistryOps.create(JsonOps.INSTANCE, access);
        JsonObject v8 = S2SeededAlpineChunkGenerator.CODEC.codec().encodeStart(ops, generator)
                .getOrThrow().getAsJsonObject();
        requireCanonicalRoundTrip(v8, S2AlpineSnowHistory.VERSION, access);

        JsonObject v7 = v8.deepCopy();
        v7.addProperty("model", S2RunoffHistory.VERSION);
        requireCanonicalRoundTrip(v7, S2RunoffHistory.VERSION, access);

        JsonObject legacy = v8.deepCopy();
        legacy.remove("model");
        JsonObject explicitV1 = legacy.deepCopy();
        explicitV1.addProperty("model", S2SeededAlpineRegion.VERSION);
        JsonObject missingCanonical = requireCanonicalRoundTrip(legacy, S2SeededAlpineRegion.VERSION, access);
        JsonObject explicitCanonical = requireCanonicalRoundTrip(explicitV1, S2SeededAlpineRegion.VERSION, access);
        if (!missingCanonical.equals(explicitCanonical))
            throw new AssertionError("Missing model did not select canonical v1 identity");
    }

    private static JsonObject requireCanonicalRoundTrip(JsonObject input, String expected, RegistryAccess access) {
        var ops = RegistryOps.create(JsonOps.INSTANCE, access);
        var codec = S2SeededAlpineChunkGenerator.CODEC.codec();
        var decoded = codec.parse(ops, input).getOrThrow();
        JsonObject canonical = codec.encodeStart(ops, decoded).getOrThrow().getAsJsonObject();
        requireEffectiveModel(canonical, expected);
        var decodedAgain = codec.parse(ops, canonical).getOrThrow();
        JsonObject repeated = codec.encodeStart(ops, decodedAgain).getOrThrow().getAsJsonObject();
        if (!canonical.equals(repeated))
            throw new AssertionError("S2 codec did not reach a stable canonical form for " + expected);
        return canonical;
    }

    private static void requireEffectiveModel(JsonObject encoded, String expected) {
        String actual = encoded.has("model")
                ? encoded.get("model").getAsString()
                : S2SeededAlpineRegion.VERSION;
        if (!expected.equals(actual))
            throw new AssertionError("S2 codec model mismatch: expected " + expected + " in " + encoded);
    }

    private static void requireTrialIdentity(Path root, String runId, String productSha, String qaSha) throws Exception {
        if (!runId.matches("[A-Za-z0-9_-]{8,64}") || !root.getFileName().toString().equals(runId)
                || !root.equals(root.toRealPath()) || !productSha.matches("[a-f0-9]{64}")
                || !qaSha.matches("[a-f0-9]{64}"))
            throw new IllegalStateException("Probe run directory or SHA identity mismatch");
        Path trials = root.getParent();
        if (!trials.getFileName().toString().equals("trials")
                || !trials.getParent().getFileName().toString().equals("s2-snow-fml-runtime")
                || !trials.getParent().getParent().getFileName().toString().equals("build"))
            throw new IllegalStateException("Probe is outside the isolated build trial directory");
    }

    private static Path codeSource(Class<?> type) throws Exception {
        return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI()).toRealPath();
    }

    private static String sha256(Path path) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)));
    }

    private static void requireNoWorld(Path root) throws Exception {
        if (Files.exists(root.resolve("world")) || Files.exists(root.resolve("server.properties")))
            throw new IllegalStateException("Probe proceeded into server/world setup");
        try (var paths = Files.walk(root)) {
            if (paths.anyMatch(path -> path.getFileName().toString().equals("level.dat")
                    || path.getFileName().toString().equals("session.lock")))
                throw new IllegalStateException("World storage was created by detached S2 probe");
        }
    }
}
