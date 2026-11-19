package com.geolab.worldgen.v5;

import com.geolab.worldgen.ScientificPackedStorage;
import com.geolab.worldgen.ScientificUniformPaletteAccess;
import com.geolab.worldgen.v5.dag.ColumnHorizons;
import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import com.geolab.worldgen.v5.dag.S2PlannedMicroformFeature;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.StructureSet;

/** Admitted 8192-block S2 seeded alpine generator with V5 Wave-1 MacroPatch DAG and legacy v1..v15 support. */
public final class S2SeededAlpineChunkGenerator extends ChunkGenerator implements S2SeededPipeline.Handle {
    public static final String MODEL = S2SeededPipeline.MODEL;
    private static final String ALPINE_BARE_ROCK_BIOME = "geolab:alpine_bare_rock";

    private final S2SeededPipeline.Binding binding;
    public static final MapCodec<S2SeededAlpineChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(S2SeededAlpineChunkGenerator::getBiomeSource),
            Codec.STRING.optionalFieldOf("model", S2SeededAlpineRegion.VERSION)
                    .forGetter(g -> g.binding.modelVersion()),
            S2ClimateDraftSpec.CODEC.optionalFieldOf("climate_draft")
                    .forGetter(g -> g.binding.climateDraft())
    ).apply(i, (biomes, model, climateDraft) -> {
        if (!S2SeededPipeline.isSupportedModel(model))
            throw new IllegalArgumentException("Unsupported S2 model: " + model);
        return new S2SeededAlpineChunkGenerator(biomes, model, climateDraft);
    }));

    public S2SeededAlpineChunkGenerator(BiomeSource biomes) {
        this(biomes, MODEL, Optional.empty());
    }

    public S2SeededAlpineChunkGenerator(BiomeSource biomes, String model, Optional<S2ClimateDraftSpec> climateDraft) {
        super(biomes);
        this.binding = new S2SeededPipeline.Binding(model, climateDraft, this::hasAdmittedAlpineBiome);
    }

    public static boolean isSupportedModel(String model) {
        return S2SeededPipeline.isSupportedModel(model);
    }

    public Optional<S2MacroPatchEngine> macroPatchEngine() {
        return binding.macroPatchEngine();
    }

    @Override public String modelVersion() { return binding.modelVersion(); }

    @Override public OptionalLong boundSeed() { return binding.boundSeed(); }

    @Override public boolean hasBoundIdentity() { return binding.hasBoundIdentity(); }

    @Override public boolean hasAdmittedAlpineBiome() {
        var biomes = getBiomeSource().possibleBiomes();
        return getBiomeSource() instanceof FixedBiomeSource
                && biomes.size() == 1
                && biomes.iterator().next().unwrapKey()
                        .map(key -> ALPINE_BARE_ROCK_BIOME.equals(key.identifier().toString()))
                        .orElse(false);
    }

    @Override public S2WorldNbt.Identity resolveWorldIdentity(long seed) {
        return binding.resolveWorldIdentity(seed);
    }

    @Override public S2SeededPipeline.Pipeline prepareDetachedSampler(long seed) {
        return binding.prepareDetachedSampler(seed);
    }

    @Override public S2SeededPipeline.Pipeline prepareDetachedSampler(S2WorldNbt.Identity identity) {
        return binding.prepareDetachedSampler(identity);
    }

    @Override public void acceptFreshIdentity(long seed, S2SeededPipeline.Pipeline prepared, Runnable commitMetadata) {
        binding.acceptFreshIdentity(seed, prepared, commitMetadata);
    }

    @Override public void restoreWorldIdentity(long seed) {
        binding.restoreWorldIdentity(seed);
    }

    @Override public void restoreWorldIdentity(S2WorldNbt.Identity identity) {
        binding.restoreWorldIdentity(identity);
    }

    static BlockState stateAt(S2SeededPipeline.Projection column, int y) {
        if (y <= column.rockTop()) return Blocks.STONE.defaultBlockState();
        if (y <= column.groundTop()) return Blocks.GRAVEL.defaultBlockState();
        if (y <= column.groundTop() + column.snowBlocks()) return Blocks.SNOW_BLOCK.defaultBlockState();
        if (column.snowLayers() > 0 && y == column.top())
            return Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, column.snowLayers());
        return Blocks.AIR.defaultBlockState();
    }

    @Override protected MapCodec<? extends ChunkGenerator> codec() { return CODEC; }

    @Override public synchronized ChunkGeneratorStructureState createState(
            HolderLookup<StructureSet> structures, RandomState random, long seed) {
        binding.bindForStructureState(seed);
        return ChunkGeneratorStructureState.createForFlat(random, seed, biomeSource, Stream.empty());
    }

    @Override public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random,
            StructureManager structures, ChunkAccess chunk) {
        if (!blender.isEmpty()) throw new IllegalStateException("S2 cannot blend generation identities");
        if (chunk.getMinY() != S2SeededPipeline.MIN_Y || chunk.getHeight() != S2SeededPipeline.HEIGHT)
            throw new IllegalStateException("S2 requires admitted 8192 scientific chunk bounds");
        if (binding.isMacroPatchDag()) {
            return fillFromMacroPatchDag(chunk);
        }
        return fillFromLegacyProjection(chunk);
    }

    private CompletableFuture<ChunkAccess> fillFromMacroPatchDag(ChunkAccess chunk) {
        ColumnHorizons[] columns = binding.projectChunkHorizonColumns(chunk.getPos().x(), chunk.getPos().z());
        int lowestBedrock = S2SeededPipeline.MIN_Y + S2SeededPipeline.HEIGHT - 1;
        int highest = S2SeededPipeline.MIN_Y;
        int minSectionY = Math.floorDiv(S2SeededPipeline.MIN_Y, 16);
        BlockState[] bedrockStates = new BlockState[256];
        BlockState uniformBedrock = null;
        boolean allSameBedrock = true;

        for (int i = 0; i < 256; i++) {
            ColumnHorizons col = columns[i];
            if (col.bedrockTop() < getMinY() || col.groundTop() < col.bedrockTop()
                    || col.top() >= getMinY() + getGenDepth()) {
                throw new IllegalStateException("S2 V5 horizon column exceeds native height envelope");
            }
            lowestBedrock = Math.min(lowestBedrock, col.bedrockTop());
            highest = Math.max(highest, col.top());
            BlockState bState = col.stateAt(S2SeededPipeline.MIN_Y);
            bedrockStates[i] = bState;
            if (i == 0) {
                uniformBedrock = bState;
            } else if (allSameBedrock && bState != uniformBedrock) {
                allSameBedrock = false;
            }
        }

        // Finish all DAG history and C1 checks before beginning native section mutation.
        int maxSectionY = Math.floorDiv(highest, 16);
        for (int sy = minSectionY; sy <= maxSectionY; sy++) {
            var section = chunk.getSection(sy - minSectionY);
            section.acquire();
            try {
                if (sy * 16 + 15 <= lowestBedrock) {
                    if (allSameBedrock && uniformBedrock != null) {
                        @SuppressWarnings("unchecked")
                        var palette = (ScientificUniformPaletteAccess<BlockState>) (Object) section.getStates();
                        palette.geolab$fillUniformUnchecked(uniformBedrock);
                        section.recalcBlockCounts();
                    } else {
                        for (int z = 0; z < 16; z++) {
                            int row = z * 16;
                            for (int x = 0; x < 16; x++) {
                                BlockState bState = bedrockStates[row + x];
                                for (int ly = 0; ly < 16; ly++) {
                                    section.setBlockState(x, ly, z, bState, false);
                                }
                            }
                        }
                    }
                } else {
                    int secBaseY = sy * 16;
                    int secTopY = secBaseY + 15;
                    for (int z = 0; z < 16; z++) {
                        int row = z * 16;
                        for (int x = 0; x < 16; x++) {
                            ColumnHorizons col = columns[row + x];
                            int yMax = Math.min(secTopY, col.top());
                            for (int y = secBaseY; y <= yMax; y++) {
                                section.setBlockState(x, y & 15, z, col.stateAt(y), false);
                            }
                        }
                    }
                }
            } finally {
                section.release();
            }
        }
        Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG));
        chunk.initializeLightSources();
        ScientificPackedStorage.compact(chunk);
        S2Checks.requireC2HorizonsChunk(chunk, columns);
        return CompletableFuture.completedFuture(chunk);
    }

    private CompletableFuture<ChunkAccess> fillFromLegacyProjection(ChunkAccess chunk) {
        var columns = new S2SeededPipeline.Projection[256];
        int lowestRock = S2SeededPipeline.MIN_Y + S2SeededPipeline.HEIGHT - 1;
        int highest = S2SeededPipeline.MIN_Y;
        int minSectionY = Math.floorDiv(S2SeededPipeline.MIN_Y, 16);
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            var column = binding.projectColumn(chunk.getPos().getMinBlockX() + x, chunk.getPos().getMinBlockZ() + z);
            if (column.rockTop() < getMinY() || column.groundTop() < column.rockTop()
                    || column.top() >= getMinY() + getGenDepth())
                throw new IllegalStateException("S2 history exceeds native height envelope");
            columns[z * 16 + x] = column;
            lowestRock = Math.min(lowestRock, column.rockTop());
            highest = Math.max(highest, column.top());
        }
        // Finish all history and C1 checks before beginning native section mutation.
        for (int sy = minSectionY; sy <= Math.floorDiv(highest, 16); sy++) {
            var section = chunk.getSection(sy - minSectionY);
            section.acquire();
            try {
                if (sy * 16 + 15 <= lowestRock) {
                    @SuppressWarnings("unchecked")
                    var palette = (ScientificUniformPaletteAccess<BlockState>) (Object) section.getStates();
                    palette.geolab$fillUniformUnchecked(Blocks.STONE.defaultBlockState());
                    section.recalcBlockCounts();
                } else {
                    for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                        var column = columns[z * 16 + x];
                        for (int y = sy * 16; y <= Math.min(sy * 16 + 15, column.top()); y++) {
                            section.setBlockState(x, y & 15, z, stateAt(column, y), false);
                        }
                    }
                }
            } finally {
                section.release();
            }
        }
        Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG));
        chunk.initializeLightSources();
        ScientificPackedStorage.compact(chunk);
        S2Checks.requireC2Chunk(chunk, columns);
        return CompletableFuture.completedFuture(chunk);
    }

    @Override public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        if (binding.isMacroPatchDag()) {
            ColumnHorizons col = binding.projectHorizonColumn(x, z);
            int top = Math.min(col.top(), level.getMaxY());
            for (int y = top; y >= level.getMinY(); y--) {
                if (type.isOpaque().test(col.stateAt(y))) return y + 1;
            }
            return level.getMinY();
        }
        var column = binding.projectColumn(x, z);
        int top = Math.min(column.top(), level.getMaxY());
        for (int y = top; y >= level.getMinY(); y--)
            if (type.isOpaque().test(stateAt(column, y))) return y + 1;
        return level.getMinY();
    }

    @Override public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
        if (binding.isMacroPatchDag()) {
            ColumnHorizons col = binding.projectHorizonColumn(x, z);
            BlockState[] states = new BlockState[level.getHeight()];
            int minY = level.getMinY();
            BlockState bedrock = col.stateAt(minY);
            int bedrockEnd = Math.clamp(col.bedrockTop() - minY + 1, 0, states.length);
            if (bedrockEnd > 0) {
                Arrays.fill(states, 0, bedrockEnd, bedrock);
            }
            int topIdx = Math.clamp(col.top() - minY, -1, states.length - 1);
            for (int i = bedrockEnd; i <= topIdx; i++) {
                states[i] = col.stateAt(minY + i);
            }
            int airStart = Math.max(bedrockEnd, topIdx + 1);
            if (airStart < states.length) {
                Arrays.fill(states, airStart, states.length, Blocks.AIR.defaultBlockState());
            }
            return new NoiseColumn(minY, states);
        }
        var column = binding.projectColumn(x, z);
        BlockState[] states = new BlockState[level.getHeight()];
        for (int i = 0; i < states.length; i++) {
            int y = level.getMinY() + i;
            states[i] = stateAt(column, y);
        }
        return new NoiseColumn(level.getMinY(), states);
    }

    @Override public int getGenDepth() { return S2SeededPipeline.HEIGHT; }
    @Override public int getMinY() { return S2SeededPipeline.MIN_Y; }
    @Override public int getSeaLevel() { return S2SeededPipeline.SEA_LEVEL; }
    @Override public void buildSurface(WorldGenRegion level, StructureManager structures, RandomState random, ChunkAccess chunk) {}
    @Override public void applyCarvers(WorldGenRegion level, long seed, RandomState random, BiomeManager biomes, StructureManager structures, ChunkAccess chunk) {}

    @Override public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
        if (binding.isMacroPatchDag()) {
            S2MacroPatchEngine engine = binding.macroPatchEngine().orElse(null);
            if (engine != null && S2PlannedMicroformFeature.placeInChunk(chunk, engine) > 0) {
                ScientificPackedStorage.compact(chunk);
            }
        }
    }

    @Override public void spawnOriginalMobs(WorldGenRegion level) {}
    @Override public void addDebugScreenInfo(List<String> lines, RandomState random, BlockPos pos) {
        lines.add("S2 seeded alpine terrain (8192): " + modelVersion());
    }
}
