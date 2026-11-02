package com.geolab.worldgen.v5;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.StructureSet;

/** Small, ordinary-height S2 visual prototype; it has no V5 save lifecycle. */
public final class S2SeededAlpineChunkGenerator extends ChunkGenerator {
    public static final String MODEL = S2WeatheringHistory.VERSION;
    private final String model;
    private volatile S2InheritedRelief inheritedRelief;
    public static final MapCodec<S2SeededAlpineChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(S2SeededAlpineChunkGenerator::getBiomeSource),
            com.mojang.serialization.Codec.STRING.optionalFieldOf("model", S2SeededAlpineRegion.VERSION).forGetter(g -> g.model)
    ).apply(i, (biomes, model) -> {
        if (!MODEL.equals(model) && !S2InheritedRelief.VERSION.equals(model) && !S2SeededAlpineRegion.VERSION.equals(model)) throw new IllegalArgumentException("Unsupported S2 model: " + model);
        return new S2SeededAlpineChunkGenerator(biomes, model);
    }));

    private static final BlockState ROCK = Blocks.STONE.defaultBlockState();
    private volatile Long worldSeed;
    public S2SeededAlpineChunkGenerator(BiomeSource biomes) { this(biomes, MODEL); }
    private S2SeededAlpineChunkGenerator(BiomeSource biomes, String model) {
        super(biomes); this.model = model;
    }

    private long requireSeed() {
        Long seed = worldSeed;
        if (seed == null) throw new IllegalStateException("S2 world seed has not been bound");
        return seed;
    }
    private int height(int x, int z) {
        long seed = requireSeed();
        if (MODEL.equals(model)) return S2WeatheringHistory.sample(inheritedRelief,x,z).surfaceTop();
        return S2InheritedRelief.VERSION.equals(model) ? inheritedRelief.surfaceY(x,z)
                : S2SeededAlpineRegion.sampleHeight(seed,x,z);
    }
    @Override protected MapCodec<? extends ChunkGenerator> codec() { return CODEC; }
    @Override public synchronized ChunkGeneratorStructureState createState(HolderLookup<StructureSet> structures, RandomState random, long seed) {
        if (worldSeed != null && worldSeed.longValue() != seed)
            throw new IllegalStateException("S2 generator cannot change world seed");
        if (worldSeed == null) {
            inheritedRelief = new S2InheritedRelief(seed);
            worldSeed = seed; // publish the complete sampler before exposing the bound seed
        }
        return ChunkGeneratorStructureState.createForFlat(random, seed, biomeSource, java.util.stream.Stream.empty());
    }
    @Override public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random,
            StructureManager structures, ChunkAccess chunk) {
        requireSeed();
        if (!blender.isEmpty()) throw new IllegalStateException("S2 cannot blend generation identities");
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            int wx = chunk.getPos().getMinBlockX() + x, wz = chunk.getPos().getMinBlockZ() + z;
            var history = MODEL.equals(model) ? S2WeatheringHistory.sample(inheritedRelief,wx,wz) : null;
            int top = history == null ? height(wx,wz) : history.surfaceTop();
            int rockTop = history == null ? top : history.rockTop();
            for (int y = getMinY(); y <= top; y++) chunk.setBlockState(new BlockPos(wx, y, wz),
                    y <= rockTop ? ROCK : Blocks.GRAVEL.defaultBlockState(), 0);
        }
        Heightmap.primeHeightmaps(chunk, java.util.EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG));
        return CompletableFuture.completedFuture(chunk);
    }
    @Override public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        return Math.min(height(x, z) + 1, level.getMaxY() + 1);
    }
    @Override public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
        requireSeed();
        var history = MODEL.equals(model) ? S2WeatheringHistory.sample(inheritedRelief,x,z) : null;
        BlockState[] states = new BlockState[level.getHeight()];
        int top = history == null ? height(x,z) : history.surfaceTop();
        int rockTop = history == null ? top : history.rockTop();
        for (int i=0;i<states.length;i++) {
            int y=level.getMinY()+i;
            states[i]=y>top ? Blocks.AIR.defaultBlockState() : y<=rockTop ? ROCK : Blocks.GRAVEL.defaultBlockState();
        }
        return new NoiseColumn(level.getMinY(), states);
    }
    @Override public int getGenDepth() { return 384; }
    @Override public int getMinY() { return -64; }
    @Override public int getSeaLevel() { return 63; }
    @Override public void buildSurface(WorldGenRegion level, StructureManager structures, RandomState random, ChunkAccess chunk) {}
    @Override public void applyCarvers(WorldGenRegion level, long seed, RandomState random, BiomeManager biomes, StructureManager structures, ChunkAccess chunk) {}
    @Override public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {}
    @Override public void spawnOriginalMobs(WorldGenRegion level) {}
    @Override public void addDebugScreenInfo(List<String> lines, RandomState random, BlockPos pos) { lines.add("S2 inherited terrain (uncalibrated): " + model); }
}
