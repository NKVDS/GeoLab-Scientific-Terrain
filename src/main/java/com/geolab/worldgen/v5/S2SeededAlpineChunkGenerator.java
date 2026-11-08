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
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.StructureSet;

/** Small, ordinary-height S2 visual prototype; it has no V5 save lifecycle. */
public final class S2SeededAlpineChunkGenerator extends ChunkGenerator {
    public static final String MODEL = S2MaterialAwareRunoffHistory.VERSION;
    private final String model;
    private volatile S2InheritedRelief inheritedRelief;
    private volatile S2HillslopeHistory hillslope;
    private volatile S2RockfallHistory rockfall;
    private volatile S2RunoffHistory runoff;
    private volatile S2AlpineSnowHistory snow;
    public static final MapCodec<S2SeededAlpineChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(S2SeededAlpineChunkGenerator::getBiomeSource),
            com.mojang.serialization.Codec.STRING.optionalFieldOf("model", S2SeededAlpineRegion.VERSION).forGetter(g -> g.model)
    ).apply(i, (biomes, model) -> {
        if (!MODEL.equals(model) && !S2PostRunoffSlabHistory.VERSION.equals(model) && !S2RunoffTalusRedistribution.VERSION.equals(model) && !S2DistributedRunoff.VERSION.equals(model) && !S2BedrockRunoffHistory.VERSION.equals(model) && !S2InheritedRockMass.VERSION.equals(model) && !S2TalusRedistribution.VERSION.equals(model) && !S2DrySlabHistory.VERSION.equals(model) && !S2AlpineSnowHistory.VERSION.equals(model) && !S2RunoffHistory.VERSION.equals(model) && !S2RockfallHistory.VERSION.equals(model) && !S2HillslopeHistory.REFINED_VERSION.equals(model) && !S2HillslopeHistory.VERSION.equals(model) && !S2WeatheringHistory.VERSION.equals(model) && !S2InheritedRelief.VERSION.equals(model) && !S2SeededAlpineRegion.VERSION.equals(model)) throw new IllegalArgumentException("Unsupported S2 model: " + model);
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
    private record Projection(int rockTop, int groundTop, int snowBlocks, int snowLayers) {
        int top() { return groundTop + snowBlocks + (snowLayers == 0 ? 0 : 1); }
    }
    private Projection project(int x, int z) {
        long seed = requireSeed();
        if (MODEL.equals(model) || S2PostRunoffSlabHistory.VERSION.equals(model) || S2RunoffTalusRedistribution.VERSION.equals(model) || S2DistributedRunoff.VERSION.equals(model) || S2BedrockRunoffHistory.VERSION.equals(model) || S2InheritedRockMass.VERSION.equals(model) || S2TalusRedistribution.VERSION.equals(model) || S2DrySlabHistory.VERSION.equals(model) || S2AlpineSnowHistory.VERSION.equals(model)) {
            var column = snow.sample(x,z);
            return new Projection(column.terrain().rockTop(), column.terrain().surfaceTop(),
                    column.snowBlocks(), column.snowLayers());
        }
        if (S2RunoffHistory.VERSION.equals(model)) {
            var column = runoff.sample(x,z);
            return new Projection(column.rockTop(), column.surfaceTop(), 0, 0);
        }
        if (S2RockfallHistory.VERSION.equals(model)) {
            var column = rockfall.sample(x,z);
            return new Projection(column.rockTop(), column.surfaceTop(), 0, 0);
        }
        if (S2HillslopeHistory.REFINED_VERSION.equals(model) || S2HillslopeHistory.VERSION.equals(model)) {
            var column = hillslope.sample(x,z);
            return new Projection(column.rockTop(), column.surfaceTop(), 0, 0);
        }
        if (S2WeatheringHistory.VERSION.equals(model)) {
            var column = S2WeatheringHistory.sample(inheritedRelief,x,z);
            return new Projection(column.rockTop(), column.surfaceTop(), 0, 0);
        }
        int top = S2InheritedRelief.VERSION.equals(model) ? inheritedRelief.surfaceY(x,z)
                : S2SeededAlpineRegion.sampleHeight(seed,x,z);
        return new Projection(top,top,0,0);
    }
    private static BlockState stateAt(Projection column, int y) {
        if (y <= column.rockTop()) return ROCK;
        if (y <= column.groundTop()) return Blocks.GRAVEL.defaultBlockState();
        if (y <= column.groundTop() + column.snowBlocks()) return Blocks.SNOW_BLOCK.defaultBlockState();
        if (column.snowLayers() > 0 && y == column.top())
            return Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, column.snowLayers());
        return Blocks.AIR.defaultBlockState();
    }
    @Override protected MapCodec<? extends ChunkGenerator> codec() { return CODEC; }
    @Override public synchronized ChunkGeneratorStructureState createState(HolderLookup<StructureSet> structures, RandomState random, long seed) {
        if (worldSeed != null && worldSeed.longValue() != seed)
            throw new IllegalStateException("S2 generator cannot change world seed");
        if (worldSeed == null) {
            inheritedRelief = new S2InheritedRelief(seed);
            hillslope = S2HillslopeHistory.REFINED_VERSION.equals(model) ? S2HillslopeHistory.refined(inheritedRelief)
                    : new S2HillslopeHistory(inheritedRelief);
            rockfall = MODEL.equals(model) || S2PostRunoffSlabHistory.VERSION.equals(model) || S2RunoffTalusRedistribution.VERSION.equals(model) || S2DistributedRunoff.VERSION.equals(model) || S2BedrockRunoffHistory.VERSION.equals(model) || S2InheritedRockMass.VERSION.equals(model) || S2TalusRedistribution.VERSION.equals(model) || S2DrySlabHistory.VERSION.equals(model) || S2AlpineSnowHistory.VERSION.equals(model) || S2RunoffHistory.VERSION.equals(model) || S2RockfallHistory.VERSION.equals(model)
                    ? new S2RockfallHistory(inheritedRelief) : null;
            runoff = MODEL.equals(model) || S2PostRunoffSlabHistory.VERSION.equals(model) || S2RunoffTalusRedistribution.VERSION.equals(model) || S2DistributedRunoff.VERSION.equals(model) || S2BedrockRunoffHistory.VERSION.equals(model) || S2InheritedRockMass.VERSION.equals(model) || S2TalusRedistribution.VERSION.equals(model) || S2DrySlabHistory.VERSION.equals(model) || S2AlpineSnowHistory.VERSION.equals(model) || S2RunoffHistory.VERSION.equals(model)
                    ? new S2RunoffHistory(rockfall) : null;
            if (MODEL.equals(model) || S2PostRunoffSlabHistory.VERSION.equals(model) || S2RunoffTalusRedistribution.VERSION.equals(model) || S2DistributedRunoff.VERSION.equals(model) || S2BedrockRunoffHistory.VERSION.equals(model) || S2InheritedRockMass.VERSION.equals(model) || S2TalusRedistribution.VERSION.equals(model) || S2DrySlabHistory.VERSION.equals(model)) {
                var materials = (MODEL.equals(model) || S2PostRunoffSlabHistory.VERSION.equals(model) || S2RunoffTalusRedistribution.VERSION.equals(model) || S2DistributedRunoff.VERSION.equals(model) || S2BedrockRunoffHistory.VERSION.equals(model) || S2InheritedRockMass.VERSION.equals(model))
                        ? new S2InheritedRockMass(seed) : null;
                var slab = new S2DrySlabHistory(inheritedRelief, runoff, materials);
                if (MODEL.equals(model) || S2PostRunoffSlabHistory.VERSION.equals(model) || S2RunoffTalusRedistribution.VERSION.equals(model) || S2DistributedRunoff.VERSION.equals(model) || S2BedrockRunoffHistory.VERSION.equals(model) || S2InheritedRockMass.VERSION.equals(model) || S2TalusRedistribution.VERSION.equals(model)) {
                    var talus = new S2TalusRedistribution(slab);
                    if (MODEL.equals(model)) {
                        var incision = new S2MaterialAwareRunoffHistory(talus, inheritedRelief, materials);
                        snow = new S2AlpineSnowHistory(seed, incision::sampleSupport);
                    } else if (S2PostRunoffSlabHistory.VERSION.equals(model)) {
                        var candidate = new S2PostRunoffSlabHistory(talus, inheritedRelief, materials);
                        snow = new S2AlpineSnowHistory(seed, candidate::sampleSupport);
                    } else if (S2RunoffTalusRedistribution.VERSION.equals(model) || S2DistributedRunoff.VERSION.equals(model) || S2BedrockRunoffHistory.VERSION.equals(model)) {
                        var incision = new S2BedrockRunoffHistory(talus, inheritedRelief, materials,
                                S2RunoffTalusRedistribution.VERSION.equals(model) || S2DistributedRunoff.VERSION.equals(model), S2RunoffTalusRedistribution.VERSION.equals(model));
                        snow = new S2AlpineSnowHistory(seed, incision::sampleSupport);
                    } else {
                        snow = new S2AlpineSnowHistory(seed, talus::sampleSupport);
                    }
                } else {
                    snow = new S2AlpineSnowHistory(seed, slab::sampleSupport);
                }
            } else {
                snow = S2AlpineSnowHistory.VERSION.equals(model) ? new S2AlpineSnowHistory(seed, runoff) : null;
            }
            worldSeed = seed; // publish the complete sampler before exposing the bound seed
        }
        return ChunkGeneratorStructureState.createForFlat(random, seed, biomeSource, java.util.stream.Stream.empty());
    }
    @Override public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random,
            StructureManager structures, ChunkAccess chunk) {
        requireSeed();
        if (!blender.isEmpty()) throw new IllegalStateException("S2 cannot blend generation identities");
        var columns = new Projection[256];
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            var column = project(chunk.getPos().getMinBlockX()+x, chunk.getPos().getMinBlockZ()+z);
            if (column.rockTop() < getMinY() || column.groundTop() < column.rockTop()
                    || column.top() >= getMinY()+getGenDepth())
                throw new IllegalStateException("S2 history exceeds native height envelope");
            columns[z*16+x] = column;
        }
        // Finish all history work before beginning native mutation.
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            int wx = chunk.getPos().getMinBlockX()+x, wz = chunk.getPos().getMinBlockZ()+z;
            var column = columns[z*16+x];
            for (int y = getMinY(); y <= column.top(); y++)
                chunk.setBlockState(new BlockPos(wx,y,wz), stateAt(column, y), 0);
        }
        Heightmap.primeHeightmaps(chunk, java.util.EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG));
        return CompletableFuture.completedFuture(chunk);
    }
    @Override public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        var column = project(x,z);
        int top = Math.min(column.top(), level.getMaxY());
        for (int y = top; y >= level.getMinY(); y--)
            if (type.isOpaque().test(stateAt(column, y))) return y + 1;
        return level.getMinY();
    }
    @Override public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
        var column = project(x,z);
        BlockState[] states = new BlockState[level.getHeight()];
        for (int i=0;i<states.length;i++) {
            int y=level.getMinY()+i;
            states[i]=stateAt(column, y);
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
