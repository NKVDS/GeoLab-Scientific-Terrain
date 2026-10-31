package com.geolab.worldgen.v5;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.natural.SparseFinalWaterVoxelPlan;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.StructureSet;

/** Pinned MC 26.2 ChunkGenerator/FlatLevelSource lifecycle; finite development scene only. */
public class V5S1ChunkGenerator extends ChunkGenerator {
    public static final String GENERATION_IDENTITY = "finite/" + V5S1SceneGenerator.MODEL_VERSION;
    public static final String VARIABLE_TRIBUTARY_WIDTH_GENERATION_IDENTITY = "finite/"
            + V5S1SceneGenerator.VARIABLE_TRIBUTARY_WIDTH_MODEL_VERSION;
    public static final String SECOND_ORDER_TRIBUTARY_GENERATION_IDENTITY = "finite/"
            + V5S1SceneGenerator.SECOND_ORDER_TRIBUTARY_MODEL_VERSION;
    public static final String CURVED_CENTRAL_TRUNK_GENERATION_IDENTITY = "finite/"
            + V5S1SceneGenerator.CURVED_CENTRAL_TRUNK_MODEL_VERSION;
    public static final String MAIN_TRUNK_PROFILE_GENERATION_IDENTITY = "finite/"
            + V5S1SceneGenerator.MAIN_TRUNK_PROFILE_MODEL_VERSION;
    public static final String HANGING_VALLEY_GENERATION_IDENTITY = "finite/"
            + V5S1SceneGenerator.HANGING_VALLEY_MODEL_VERSION;
    public static final String VALLEY_FILL_GENERATION_IDENTITY = "finite/"
            + V5S1SceneGenerator.VALLEY_FILL_MODEL_VERSION;
    public static final String FINITE_SOURCE_FILL_GENERATION_IDENTITY = "finite/"
            + V5S1SceneGenerator.EXPERIMENTAL_FINITE_SOURCE_FILL_MODEL_VERSION;
    public static final String SHELTERED_SNOW_GENERATION_IDENTITY = "finite/"
            + V5S1SceneGenerator.SHELTERED_SNOW_MODEL_VERSION;
    public static final MapCodec<V5S1ChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(V5S1ChunkGenerator::getBiomeSource),
            Codec.STRING.fieldOf("model").forGetter(V5S1ChunkGenerator::modelVersion),
            Codec.LONG.optionalFieldOf("seed").forGetter(V5S1ChunkGenerator::savedSeed),
            Codec.STRING.optionalFieldOf("history").forGetter(V5S1ChunkGenerator::savedHistory)
    ).apply(i, V5S1ChunkGenerator::new));

    private final Optional<Long> encodedSeed;
    private final Optional<String> encodedHistory;
    private final String modelVersion;
    private volatile V5S1Scene scene;
    private volatile Optional<V5S1NativeChunk.WaterSource> water = Optional.empty();

    public V5S1ChunkGenerator(BiomeSource biomes, String model, Optional<Long> seed, Optional<String> history) {
        super(biomes);
        if (!V5S1SceneGenerator.isSupportedModel(model))
            throw new IllegalArgumentException("Unsupported V5 scene model; no automatic migration");
        if (seed.isPresent() != history.isPresent() || history.filter(h -> !h.matches("[0-9a-f]{64}")).isPresent())
            throw new IllegalArgumentException("V5 saved generator requires a seed and exact history together");
        encodedSeed = seed;
        encodedHistory = history;
        modelVersion = model;
    }

    public synchronized V5S1Scene prepare(long worldSeed) {
        if (encodedSeed.isPresent() && encodedSeed.orElseThrow() != worldSeed)
            throw new IllegalStateException("V5 generator seed differs from the world seed");
        if (scene == null) {
            var frozen = V5S1SceneGenerator.generateModel(modelVersion, V5S1SceneRequest.defaultScene(worldSeed));
            if (encodedHistory.isPresent() && !encodedHistory.orElseThrow().equals(frozen.fingerprint()))
                throw new IllegalStateException("V5 saved generator history cannot be reproduced");
            scene = frozen; water = bindWater(frozen);
        }
        if (scene.request().seed() != worldSeed) throw new IllegalStateException("V5 scene cannot change seed");
        return scene;
    }

    synchronized void acceptFresh(V5S1Scene frozen) {
        V5S1Checks.requireC1(frozen, modelVersion);
        if (hasEncodedIdentity() || scene != null
                || !frozen.request().equals(V5S1SceneRequest.defaultScene(frozen.request().seed())))
            throw new IllegalStateException("V5 prepared scene requires an unbound fresh generator");
        scene = frozen; water = bindWater(frozen);
    }

    public boolean isPrepared() { return scene != null; }

    public synchronized void restore(V5S1Scene frozen, long worldSeed) {
        V5S1Checks.requireC1(frozen, modelVersion);
        if (frozen.request().seed() != worldSeed || !frozen.request().equals(V5S1SceneRequest.defaultScene(worldSeed))
                || encodedSeed.isEmpty() || encodedSeed.orElseThrow() != worldSeed
                || !encodedHistory.orElseThrow().equals(frozen.fingerprint())
                || scene != null && !scene.fingerprint().equals(frozen.fingerprint()))
            throw new IllegalStateException("V5 saved generator and level identity disagree");
        scene = frozen; water = bindWater(frozen);
    }

    public V5S1Scene requireScene() {
        var frozen = scene;
        if (frozen == null) throw new IllegalStateException("V5 world has not passed creation/restore admission");
        return frozen;
    }

    protected Optional<Long> savedSeed() { return scene == null ? encodedSeed : Optional.of(scene.request().seed()); }
    protected Optional<String> savedHistory() { return scene == null ? encodedHistory : Optional.of(scene.fingerprint()); }
    public boolean hasEncodedIdentity() { return encodedSeed.isPresent(); }
    /** Finite S1 is the default; the playable adapter overrides this explicitly. */
    public boolean isPlayable() { return false; }
    public String modelVersion() { return modelVersion; }
    public boolean isFiniteBedrockLayer() {
        return V5S1SceneGenerator.FINITE_BEDROCK_MODEL_VERSION.equals(modelVersion);
    }
    public String generationIdentity() {
        if (V5S1SceneGenerator.SECOND_ORDER_TRIBUTARY_MODEL_VERSION.equals(modelVersion))
            return SECOND_ORDER_TRIBUTARY_GENERATION_IDENTITY;
        if (V5S1SceneGenerator.CURVED_CENTRAL_TRUNK_MODEL_VERSION.equals(modelVersion))
            return CURVED_CENTRAL_TRUNK_GENERATION_IDENTITY;
        if (V5S1SceneGenerator.MAIN_TRUNK_PROFILE_MODEL_VERSION.equals(modelVersion))
            return MAIN_TRUNK_PROFILE_GENERATION_IDENTITY;
        if (V5S1SceneGenerator.HANGING_VALLEY_MODEL_VERSION.equals(modelVersion))
            return HANGING_VALLEY_GENERATION_IDENTITY;
        if (V5S1SceneGenerator.VALLEY_FILL_MODEL_VERSION.equals(modelVersion))
            return VALLEY_FILL_GENERATION_IDENTITY;
        if (V5S1SceneGenerator.EXPERIMENTAL_FINITE_SOURCE_FILL_MODEL_VERSION.equals(modelVersion))
            return FINITE_SOURCE_FILL_GENERATION_IDENTITY;
        if (V5S1SceneGenerator.SHELTERED_SNOW_MODEL_VERSION.equals(modelVersion))
            return SHELTERED_SNOW_GENERATION_IDENTITY;
        return V5S1SceneGenerator.VARIABLE_TRIBUTARY_WIDTH_MODEL_VERSION.equals(modelVersion)
                ? VARIABLE_TRIBUTARY_WIDTH_GENERATION_IDENTITY : "finite/" + modelVersion;
    }

    /** Outside the finite science domain is explicitly void, never extrapolated relief. */
    public Optional<V5S1BlockColumn> column(int x, int z) {
        var frozen = requireScene();
        return V5S1BlockMapper.worldColumn(frozen, x, z);
    }

    /** C2 and the isolated world probe share the bound water observation. */
    public BlockState expectedState(int x, int y, int z) {
        var column = column(x, z);
        if (column.isEmpty()) return Blocks.AIR.defaultBlockState();
        return water.map(source -> source.stateAt(x, y, z))
                .orElseGet(() -> V5S1NativeChunk.state(column.orElseThrow(), y));
    }

    @Override protected MapCodec<? extends ChunkGenerator> codec() { return CODEC; }
    @Override public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> structures, RandomState random, long seed) {
        if (requireScene().request().seed() != seed) throw new IllegalStateException("V5 structure context seed mismatch");
        return ChunkGeneratorStructureState.createForFlat(random, seed, biomeSource, java.util.stream.Stream.empty());
    }
    @Override public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random,
            StructureManager structures, ChunkAccess chunk) {
        if (!blender.isEmpty()) throw new IllegalStateException("V5 cannot blend with another generation version");
        V5S1NativeChunk.fill(chunk, this::column, water);
        return CompletableFuture.completedFuture(chunk);
    }
    @Override public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor height, RandomState random) {
        var column = column(x, z);
        if (column.isEmpty()) return height.getMinY();
        int highest = water.map(source -> source.highestOccupiedY(x, z)).orElse(column.orElseThrow().highestOccupiedY());
        // Mirror the Heightmap type predicate: a water top can be the world
        // surface while an opaque-floor query must continue to the solid bed.
        BlockState highestState = expectedState(x, highest, z);
        int selected = type.isOpaque().test(highestState) ? highest : column.orElseThrow().surfaceY();
        return Math.min(selected + 1, height.getMaxY() + 1);
    }
    @Override public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor height, RandomState random) {
        var column = column(x, z);
        var blocks = new BlockState[height.getHeight()];
        for (int i = 0; i < blocks.length; i++) blocks[i] = column.isPresent()
                ? expectedState(x, height.getMinY() + i, z) : Blocks.AIR.defaultBlockState();
        return new NoiseColumn(height.getMinY(), blocks);
    }
    public BlockPos spawnPosition() {
        for (int radius = 0; radius <= 32; radius++) for (int z = -radius; z <= radius; z++)
            for (int x = -radius; x <= radius; x++) {
                if (Math.max(Math.abs(x), Math.abs(z)) != radius) continue;
                var ground = column(x, z).orElseThrow();
                if (ground.snowLayers() == 0) return new BlockPos(x, ground.surfaceY() + 1, z);
            }
        throw new IllegalStateException("V5 finite scene has no admitted bare-rock spawn within 32m");
    }
    @Override public int getSpawnHeight(LevelHeightAccessor height) { return spawnPosition().getY(); }
    @Override public int getGenDepth() { return TallWorldSpec.HEIGHT; }
    @Override public int getMinY() { return TallWorldSpec.MIN_Y; }
    @Override public int getSeaLevel() { return -1024; }
    @Override public void buildSurface(WorldGenRegion level, StructureManager structures, RandomState random, ChunkAccess chunk) {}
    @Override public void applyCarvers(WorldGenRegion level, long seed, RandomState random, BiomeManager biomes,
            StructureManager structures, ChunkAccess chunk) {}
    @Override public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {}
    @Override public void spawnOriginalMobs(WorldGenRegion level) {}
    @Override public void addDebugScreenInfo(List<String> lines, RandomState random, BlockPos pos) {
        lines.add("V5 S1 finite development scene; full Part 1 is not complete");
    }

    private static Optional<V5S1NativeChunk.WaterSource> bindWater(V5S1Scene scene) {
        int width = V5S1BlockMapper.extentBlocks(scene.request().width(), scene.request().cellSizeMetres());
        int depth = V5S1BlockMapper.extentBlocks(scene.request().depth(), scene.request().cellSizeMetres());
        var plan = V5S1FinalWater.compile(scene, List.of(), new StagedMetrePatch.Bounds(0, 0, width, depth),
                new SparseFinalWaterVoxelPlan.Limits(100_000, 2_000_000, 12_000_000)).requireComplete();
        var bound = V5S1NativeChunk.WaterSource.bind(scene, plan);
        return plan.accounting().fullUnitVoxelCubes() == 0 ? Optional.empty() : Optional.of(bound);
    }
}
