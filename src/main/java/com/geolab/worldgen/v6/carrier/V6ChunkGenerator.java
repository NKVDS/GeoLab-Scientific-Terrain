package com.geolab.worldgen.v6.carrier;

import com.geolab.GeoLabRockBlocks;
import com.geolab.worldgen.ScientificPackedStorage;
import com.geolab.worldgen.ScientificUniformPaletteAccess;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.Util;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.StructureSet;

/**
 * Admitted MC 26.2 8192-block ({@code Y = -2048..6143}, sea level {@code -1024}) chunk generator
 * backed strictly by the V6 Scientific Materialism Dual-Batch ({@code PG -> PC -> MG -> MC}) pipeline.
 *
 * <p>Skips high-altitude terrain writes and reuses packed basal rock patterns below the dipping strata.</p>
 */
public final class V6ChunkGenerator extends ChunkGenerator implements V6WorldLifecycle.Handle {
    public static final int MIN_Y = TallWorldSpec.MIN_Y;
    public static final int HEIGHT = TallWorldSpec.HEIGHT;
    public static final int SEA_LEVEL = V6WorldIdentity.SEA_LEVEL_Y;
    private static final String ALPINE_BARE_ROCK_BIOME = "geolab:alpine_bare_rock";

    private static final Codec<V6ClimateDraftSpec> CLIMATE_DRAFT_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.optionalFieldOf("scope_mode", V6WorldIdentity.ScopeMode.DESIGNATED_SYSTEM.code())
                    .forGetter(V6ClimateDraftSpec::scopeMode),
            Codec.STRING.optionalFieldOf("designated_system_id", V6WorldIdentity.GLACIATED_ALPINE_ID)
                    .forGetter(V6ClimateDraftSpec::designatedSystemId),
            Codec.STRING.fieldOf("thermal_zone").forGetter(V6ClimateDraftSpec::thermalZone),
            Codec.DOUBLE.fieldOf("spawn_latitude_deg").forGetter(V6ClimateDraftSpec::spawnLatitudeDeg),
            Codec.STRING.fieldOf("moisture_class").forGetter(V6ClimateDraftSpec::moistureClass),
            Codec.STRING.fieldOf("season_code").forGetter(V6ClimateDraftSpec::seasonCode),
            Codec.STRING.fieldOf("mountain_skeleton").forGetter(V6ClimateDraftSpec::mountainSkeleton)
    ).apply(instance, V6ClimateDraftSpec::new));

    public static final MapCodec<V6ChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(V6ChunkGenerator::getBiomeSource),
            CLIMATE_DRAFT_CODEC.optionalFieldOf("climate_draft").forGetter(V6ChunkGenerator::climateDraft)
    ).apply(i, V6ChunkGenerator::new));

    private final V6WorldLifecycle.Binding binding;

    public V6ChunkGenerator(BiomeSource biomes) {
        this(biomes, Optional.empty());
    }

    public V6ChunkGenerator(BiomeSource biomes, Optional<V6ClimateDraftSpec> climateDraft) {
        super(biomes);
        this.binding = new V6WorldLifecycle.Binding(climateDraft, this::hasAdmittedAlpineBiome);
    }

    public Optional<V6PipelineEngine> pipelineEngine() {
        return binding.pipelineEngine();
    }

    @Override
    public Optional<V6ClimateDraftSpec> climateDraft() {
        return binding.climateDraft();
    }

    @Override
    public OptionalLong boundSeed() {
        return binding.boundSeed();
    }

    @Override
    public Optional<V6WorldIdentity> boundIdentity() {
        return binding.boundIdentity();
    }

    @Override
    public boolean hasBoundIdentity() {
        return binding.hasBoundIdentity();
    }

    @Override
    public boolean hasAdmittedAlpineBiome() {
        var biomes = getBiomeSource().possibleBiomes();
        return getBiomeSource() instanceof FixedBiomeSource
                && biomes.size() == 1
                && biomes.iterator().next().unwrapKey()
                        .map(key -> ALPINE_BARE_ROCK_BIOME.equals(key.identifier().toString()))
                        .orElse(false);
    }

    @Override
    public V6WorldIdentity resolveWorldIdentity(long seed) {
        return binding.resolveWorldIdentity(seed);
    }

    @Override
    public V6PipelineEngine prepareDetachedEngine(V6WorldIdentity identity) {
        return binding.prepareDetachedEngine(identity);
    }

    @Override
    public void acceptFreshIdentity(V6WorldIdentity identity, V6PipelineEngine prepared, Runnable commitMetadata) {
        binding.acceptFreshIdentity(identity, prepared, commitMetadata);
    }

    @Override
    public void restoreWorldIdentity(V6WorldIdentity identity) {
        binding.restoreWorldIdentity(identity);
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    @Override
    public synchronized ChunkGeneratorStructureState createState(
            HolderLookup<StructureSet> structures, RandomState random, long seed) {
        binding.bindForStructureState(seed);
        return ChunkGeneratorStructureState.createForFlat(random, seed, biomeSource, Stream.empty());
    }

    @Override
    public CompletableFuture<ChunkAccess> createBiomes(
            RandomState random, Blender blender, StructureManager structures, ChunkAccess chunk) {
        if (biomeSource.getClass() != FixedBiomeSource.class || chunk.getHeightAccessorForGeneration() != chunk) {
            return super.createBiomes(random, blender, structures, chunk);
        }
        var fixed = (FixedBiomeSource) biomeSource;
        Holder<Biome> biome = fixed.getNoiseBiome(0, 0, 0);
        return CompletableFuture.supplyAsync(() -> {
            // A fixed source needs one palette entry per section, including in high-altitude air.
            for (LevelChunkSection section : chunk.getSections()) {
                if (section.getBiomes() instanceof PalettedContainer<Holder<Biome>> palette) {
                    palette.acquire();
                    try {
                        uniformPalette(palette).geolab$fillUniformUnchecked(biome);
                    } finally {
                        palette.release();
                    }
                } else {
                    chunk.fillBiomesFromNoise(fixed, random.sampler());
                    break;
                }
            }
            return chunk;
        }, Util.backgroundExecutor().forName("init_biomes"));
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(
            Blender blender, RandomState random, StructureManager structures, ChunkAccess chunk) {
        if (!blender.isEmpty()) {
            throw new IllegalStateException("V6 scientific terrain cannot blend external generation identities");
        }
        if (chunk.getMinY() != MIN_Y || chunk.getHeight() != HEIGHT) {
            throw new IllegalStateException("V6 requires admitted 8192 scientific chunk bounds");
        }

        V6PipelineEngine engine = binding.requireEngine();
        int chunkX = chunk.getPos().x();
        int chunkZ = chunk.getPos().z();
        V6ColumnProfile[] columns = engine.projectChunkColumns(chunkX, chunkZ);
        FoundationFieldBus fieldBus = engine.fieldBusForBlock(chunk.getPos().getMinBlockX(), chunk.getPos().getMinBlockZ());

        int lowestBasalCeiling = MIN_Y + HEIGHT - 1;
        int highestTopY = MIN_Y;
        BlockState[] basalStates = new BlockState[256];
        FoundationFieldBus.LithologyColumn[] strata = new FoundationFieldBus.LithologyColumn[256];
        int[] columnTops = new int[256];
        BlockState uniformBasal = null;
        boolean allSameBasal = true;

        for (int i = 0; i < 256; i++) {
            V6ColumnProfile col = columns[i];
            int topY = col.topY();
            if (col.bedrockTopY() < MIN_Y || topY >= MIN_Y + HEIGHT) {
                throw new IllegalStateException("V6 column exceeds 8192 carrier envelope at ("
                        + col.worldX() + "," + col.worldZ() + "): topY=" + topY);
            }
            lowestBasalCeiling = Math.min(lowestBasalCeiling, col.bedrockTopY() - V6ColumnProfile.STRATA_DEPTH_M - 1);
            highestTopY = Math.max(highestTopY, topY);
            columnTops[i] = topY;
            strata[i] = fieldBus.lithologyColumnAt(col.worldX(), col.worldZ());
            BlockState bState = GeoLabRockBlocks.block(col.basalBedrock()).defaultBlockState();
            basalStates[i] = bState;
            if (i == 0) {
                uniformBasal = bState;
            } else if (allSameBasal && bState != uniformBasal) {
                allSameBasal = false;
            }
        }

        int minSectionY = Math.floorDiv(MIN_Y, 16);
        int maxSectionY = Math.floorDiv(highestTopY, 16);
        LevelChunkSection[] sections = chunk.getSections();
        var packed = new ScientificPackedStorage.Pool();
        Predicate<Holder<Biome>> otherBiome = null;
        if (!allSameBasal && biomeSource.getClass() == FixedBiomeSource.class) {
            Holder<Biome> fixedBiome = ((FixedBiomeSource) biomeSource).getNoiseBiome(0, 0, 0);
            otherBiome = candidate -> !fixedBiome.equals(candidate);
        }
        LevelChunkSection mixedBasalTemplate = null;
        for (int sy = minSectionY; sy <= maxSectionY; sy++) {
            int index = sy - minSectionY;
            LevelChunkSection section = sections[index];
            int secBaseY = sy * 16;
            int secTopY = secBaseY + 15;
            boolean deepBasal = secTopY <= lowestBasalCeiling;
            boolean canCopyBasal = deepBasal && otherBiome != null
                    && section.getClass() == LevelChunkSection.class
                    && !section.getBiomes().maybeHas(otherBiome);
            if (canCopyBasal && mixedBasalTemplate != null) {
                // The noise stage owns this section. Each copy owns its palette, counts and detector.
                sections[index] = mixedBasalTemplate.copy();
                continue;
            }
            section.acquire();
            try {
                if (deepBasal) {
                    if (allSameBasal) {
                        uniformPalette(section.getStates()).geolab$fillUniformUnchecked(uniformBasal);
                        section.recalcBlockCounts();
                    } else {
                        fillMixedBasal(section, basalStates);
                        uniformPalette(section.getStates()).geolab$shareStorageUnchecked(packed);
                        if (canCopyBasal) mixedBasalTemplate = section;
                    }
                } else {
                    for (int z = 0; z < 16; z++) {
                        int row = z << 4;
                        for (int x = 0; x < 16; x++) {
                            int i = row + x;
                            V6ColumnProfile col = columns[i];
                            int yMax = Math.min(secTopY, columnTops[i]);
                            int basalEnd = Math.min(yMax, col.bedrockTopY() - V6ColumnProfile.STRATA_DEPTH_M - 1);
                            for (int y = secBaseY; y <= basalEnd; y++) {
                                section.setBlockState(x, y & 15, z, basalStates[i], false);
                            }
                            for (int y = Math.max(secBaseY, basalEnd + 1); y <= yMax; y++) {
                                BlockState state = col.materialWithStrata(y, strata[i], V6BlockPalette.INSTANCE);
                                if (!state.isAir()) {
                                    section.setBlockState(x, y & 15, z, state, false);
                                }
                            }
                        }
                    }
                    uniformPalette(section.getStates()).geolab$shareStorageUnchecked(packed);
                }
            } finally {
                section.release();
            }
        }

        Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG));
        // The native INITIALIZE_LIGHT step computes skylight sources after terrain writes.
        return CompletableFuture.completedFuture(chunk);
    }

    private static void fillMixedBasal(LevelChunkSection section, BlockState[] basalStates) {
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                BlockState state = basalStates[(z << 4) + x];
                for (int y = 0; y < 16; y++) {
                    section.setBlockState(x, y, z, state, false);
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> ScientificUniformPaletteAccess<T> uniformPalette(PalettedContainer<T> palette) {
        return (ScientificUniformPaletteAccess<T>) (Object) palette;
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        V6PipelineEngine engine = binding.requireEngine();
        V6ColumnProfile col = engine.projectColumn(x, z);
        FoundationFieldBus fieldBus = engine.fieldBusForBlock(x, z);
        var strata = fieldBus.lithologyColumnAt(x, z);
        int top = Math.min(col.topY(), level.getMaxY());
        for (int y = top; y >= level.getMinY(); y--) {
            if (type.isOpaque().test(col.materialWithStrata(y, strata, V6BlockPalette.INSTANCE))) {
                return y + 1;
            }
        }
        return level.getMinY();
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
        V6PipelineEngine engine = binding.requireEngine();
        V6ColumnProfile col = engine.projectColumn(x, z);
        FoundationFieldBus fieldBus = engine.fieldBusForBlock(x, z);
        BlockState[] states = new BlockState[level.getHeight()];
        int minY = level.getMinY();
        BlockState basal = GeoLabRockBlocks.block(col.basalBedrock()).defaultBlockState();
        int basalEnd = Math.clamp(col.bedrockTopY() - V6ColumnProfile.STRATA_DEPTH_M - minY, 0, states.length);
        if (basalEnd > 0) {
            Arrays.fill(states, 0, basalEnd, basal);
        }
        int topIdx = Math.clamp(col.topY() - minY, -1, states.length - 1);
        if (basalEnd <= topIdx) {
            var strata = fieldBus.lithologyColumnAt(x, z);
            for (int i = basalEnd; i <= topIdx; i++) {
                states[i] = col.materialWithStrata(minY + i, strata, V6BlockPalette.INSTANCE);
            }
        }
        int airStart = Math.max(basalEnd, topIdx + 1);
        if (airStart < states.length) {
            Arrays.fill(states, airStart, states.length, Blocks.AIR.defaultBlockState());
        }
        return new NoiseColumn(minY, states);
    }

    @Override
    public int getGenDepth() {
        return HEIGHT;
    }

    @Override
    public int getMinY() {
        return MIN_Y;
    }

    @Override
    public int getSeaLevel() {
        return SEA_LEVEL;
    }

    @Override
    public void buildSurface(WorldGenRegion level, StructureManager structures, RandomState random, ChunkAccess chunk) {}

    @Override
    public void applyCarvers(WorldGenRegion level, long seed, RandomState random, BiomeManager biomes,
                             StructureManager structures, ChunkAccess chunk) {}

    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {}

    @Override
    public void spawnOriginalMobs(WorldGenRegion level) {}

    @Override
    public void addDebugScreenInfo(List<String> lines, RandomState random, BlockPos pos) {
        lines.add("GeoLab V6 Scientific Materialism (8192): "
                + binding.boundIdentity().map(V6WorldIdentity::generationIdentity).orElse("unbound"));
    }
}
