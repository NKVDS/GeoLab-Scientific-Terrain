package com.geolab.worldgen.v5;

import com.geolab.worldgen.ScientificUniformPaletteAccess;
import com.geolab.worldgen.ScientificPackedStorage;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.performance.PlanningCancellation;
import com.geolab.worldgen.natural.SparseFinalWaterVoxelPlan;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.ticks.ProtoChunkTicks;

/** Detached G2 storage; not permission to publish into a live world. */
public final class V5S1NativeChunk {
    public static final String EXECUTOR = "v5-s1-solid-lithology-snow-native-v4-water-bound";
    private V5S1NativeChunk() {}

    /** G2's visual mapping; the physical lithology model does not load Minecraft registries. */
    public static BlockState rockState(V5S1Lithology lithology) {
        return switch (Objects.requireNonNull(lithology)) {
            case RESISTANT_GRANITE -> Blocks.GRANITE.defaultBlockState();
            case WEAKER_SANDSTONE -> Blocks.SANDSTONE.defaultBlockState();
        };
    }

    @FunctionalInterface public interface ColumnSource {
        java.util.Optional<V5S1BlockColumn> column(int x, int z);
    }

    /** A final-water observation is accepted only with the same frozen V5 geometry. */
    public static final class WaterSource {
        private final V5S1Scene scene;
        private final SparseFinalWaterVoxelPlan.Plan plan;
        private WaterSource(V5S1Scene scene, SparseFinalWaterVoxelPlan.Plan plan) {
            this.scene = scene; this.plan = plan;
        }
        public static WaterSource bind(V5S1Scene scene, SparseFinalWaterVoxelPlan.Plan plan) {
            Objects.requireNonNull(scene); Objects.requireNonNull(plan);
            if (!plan.parentFingerprint().equals(scene.fingerprint())
                    || !plan.finalGeometryFingerprint().equals(scene.reconstruction().finalField().fingerprint()))
                throw new IllegalArgumentException("V5 water plan belongs to another final geometry");
            int maxX = V5S1BlockMapper.extentBlocks(scene.request().width(), scene.request().cellSizeMetres());
            int maxZ = V5S1BlockMapper.extentBlocks(scene.request().depth(), scene.request().cellSizeMetres());
            var bounds = plan.bounds();
            if (bounds.minX() < 0 || bounds.minZ() < 0 || (long) bounds.minX() + bounds.width() > maxX
                    || (long) bounds.minZ() + bounds.depth() > maxZ
                    || plan.columns().size() != Math.multiplyExact(bounds.width(), bounds.depth()))
                throw new IllegalArgumentException("V5 water plan exceeds the finite unit-footprint support");
            for (var column : plan.columns())
                if (!column.physical().resultFingerprint().equals(plan.waterFingerprint())
                        || !column.physical().finalGeometryFingerprint().equals(plan.finalGeometryFingerprint()))
                    throw new IllegalArgumentException("V5 water column has foreign hydrology identity");
            return new WaterSource(scene, plan);
        }
        /** The plan owns unit footprints, not the entire finite hull or playable exterior. */
        boolean coversColumn(int worldX, int worldZ) {
            long localX = (long) worldX + V5S1BlockMapper.extentBlocks(scene.request().width(), scene.request().cellSizeMetres()) / 2;
            long localZ = (long) worldZ + V5S1BlockMapper.extentBlocks(scene.request().depth(), scene.request().cellSizeMetres()) / 2;
            var b = plan.bounds();
            return localX >= b.minX() && localZ >= b.minZ()
                    && localX < (long) b.minX() + b.width() && localZ < (long) b.minZ() + b.depth();
        }
        private Optional<SparseFinalWaterVoxelPlan.Range> range(int worldX, int worldZ) {
            if (!coversColumn(worldX, worldZ)) return Optional.empty();
            int localX = (int) ((long) worldX + V5S1BlockMapper.extentBlocks(scene.request().width(), scene.request().cellSizeMetres()) / 2);
            int localZ = (int) ((long) worldZ + V5S1BlockMapper.extentBlocks(scene.request().depth(), scene.request().cellSizeMetres()) / 2);
            var b = plan.bounds();
            return plan.columns().get((localZ - b.minZ()) * b.width() + localX - b.minX()).range();
        }
        /** Actual frozen water/solid state for an admitted V5 world coordinate. */
        public BlockState stateAt(int worldX, int y, int worldZ) {
            var column = V5S1BlockMapper.worldColumn(scene, worldX, worldZ);
            if (column.isEmpty()) return Blocks.AIR.defaultBlockState();
            return state(column.orElseThrow(), range(worldX, worldZ), y);
        }
        /** Includes water above the solid/snow column for base-height callers. */
        public int highestOccupiedY(int worldX, int worldZ) {
            var column = V5S1BlockMapper.worldColumn(scene, worldX, worldZ);
            if (column.isEmpty()) return TallWorldSpec.MIN_Y - 1;
            int solid = column.orElseThrow().highestOccupiedY();
            return Math.max(solid, range(worldX, worldZ).map(r -> r.maxYExclusive() - 1).orElse(solid));
        }
    }

    /** Fill the real NOISE-stage target in place, retaining its biome palettes and locks. */
    public static void fill(ChunkAccess chunk, ColumnSource source) {
        fill(chunk, source, Optional.empty());
    }

    /** Fill solid terrain and a prevalidated, whole-cube final-water observation in one native chunk. */
    public static void fill(ChunkAccess chunk, ColumnSource source, Optional<WaterSource> water) {
        Objects.requireNonNull(water);
        if (chunk.getMinY() != TallWorldSpec.MIN_Y || chunk.getHeight() != TallWorldSpec.HEIGHT)
            throw new IllegalStateException("V5 requires admitted scientific chunk bounds");
        var columns = new V5S1BlockColumn[256];
        int lowest = Integer.MAX_VALUE, highest = TallWorldSpec.MIN_Y - 1;
        boolean fullSupport = true;
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            PlanningCancellation.checkpoint();
            var column = source.column(chunk.getPos().getMinBlockX() + x, chunk.getPos().getMinBlockZ() + z);
            if (column.isEmpty()) { fullSupport = false; continue; }
            var c = column.orElseThrow(); columns[z * 16 + x] = c;
            if (water.isPresent()) {
                var range = water.orElseThrow().range(chunk.getPos().getMinBlockX() + x,
                        chunk.getPos().getMinBlockZ() + z);
                // Reject conflicting solid/snow and water before the first native write.
                if (range.isPresent()) state(c, range, range.orElseThrow().minY());
            }
            lowest = Math.min(lowest, c.bedrockTopY()); highest = Math.max(highest, c.highestOccupiedY());
        }
        var uniform = uniformLithology(columns);
        int waterTop = water.map(w -> maximumWaterY(chunk, w)).orElse(TallWorldSpec.MIN_Y - 1);
        for (int sy = -128; sy <= Math.floorDiv(Math.max(highest, waterTop), 16); sy++) {
            PlanningCancellation.checkpoint();
            var section = chunk.getSection(sy + 128);
            section.acquire();
            try {
                if (fullSupport && water.isEmpty() && uniform != null
                        && sy * 16 + 15 <= lowest) {
                    @SuppressWarnings("unchecked")
                    var palette = (ScientificUniformPaletteAccess<BlockState>) (Object) section.getStates();
                    palette.geolab$fillUniformUnchecked(rockState(uniform));
                    section.recalcBlockCounts();
                } else {
                    for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                        var c = columns[z * 16 + x];
                        if (c == null) continue;
                        Optional<SparseFinalWaterVoxelPlan.Range> waterRange = Optional.empty();
                        if (water.isPresent()) waterRange = water.orElseThrow().range(chunk.getPos().getMinBlockX() + x,
                                chunk.getPos().getMinBlockZ() + z);
                        for (int y = sy * 16; y <= Math.min(sy * 16 + 15, c.highestOccupiedY()); y++)
                            section.setBlockState(x, y & 15, z, state(c, waterRange, y), false);
                        if (waterRange.isPresent()) for (int y = Math.max(sy * 16, waterRange.orElseThrow().minY());
                                y < Math.min(sy * 16 + 16, waterRange.orElseThrow().maxYExclusive()); y++)
                            section.setBlockState(x, y & 15, z, state(c, waterRange, y), false);
                    }
                }
            } finally { section.release(); }
        }
        Heightmap.primeHeightmaps(chunk, java.util.EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG));
        chunk.initializeLightSources();
        ScientificPackedStorage.compact(chunk);
    }

    // Pinned 26.2.0.76 ProtoChunk/LevelChunkSection/Heightmap sources.
    public static ProtoChunk realize(V5S1Scene scene, ChunkPos position, PalettedContainerFactory factory) {
        V5S1BlockColumn[] columns = new V5S1BlockColumn[256];
        int lowestRock = Integer.MAX_VALUE, highest = TallWorldSpec.MIN_Y;
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            var column = V5S1BlockMapper.column(scene, position.getMinBlockX() + x, position.getMinBlockZ() + z);
            columns[z * 16 + x] = column;
            lowestRock = Math.min(lowestRock, column.bedrockTopY());
            highest = Math.max(highest, column.highestOccupiedY());
        }
        var uniform = uniformLithology(columns);
        // All requested columns are known before mutable storage is allocated.
        var sections = new LevelChunkSection[TallWorldSpec.HEIGHT / 16];
        for (int sy = Math.floorDiv(TallWorldSpec.MIN_Y, 16); sy <= Math.floorDiv(highest, 16); sy++) {
            PlanningCancellation.checkpoint();
            var section = new LevelChunkSection(factory);
            sections[sy + 128] = section;
            section.acquire();
            try {
                if (uniform != null && sy * 16 + 15 <= lowestRock) {
                    @SuppressWarnings("unchecked")
                    var palette = (ScientificUniformPaletteAccess<BlockState>) (Object) section.getStates();
                    palette.geolab$fillUniformUnchecked(rockState(uniform));
                    section.recalcBlockCounts();
                } else {
                    for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                        var column = columns[z * 16 + x];
                        for (int y = sy * 16; y <= Math.min(sy * 16 + 15, column.highestOccupiedY()); y++)
                            section.setBlockState(x, y & 15, z, state(column, y), false);
                    }
                }
            } finally { section.release(); }
        }
        var chunk = new ProtoChunk(position, UpgradeData.EMPTY, sections, new ProtoChunkTicks<>(), new ProtoChunkTicks<>(),
                LevelHeightAccessor.create(TallWorldSpec.MIN_Y, TallWorldSpec.HEIGHT), factory, null);
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            var column = columns[z * 16 + x];
            for (var type : new Heightmap.Types[]{Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG}) {
                chunk.getOrCreateHeightmapUnprimed(type).update(x, column.surfaceY(), z, state(column, column.surfaceY()));
                if (column.snowLayers() > 0) chunk.getOrCreateHeightmapUnprimed(type)
                        .update(x, column.highestOccupiedY(), z, state(column, column.highestOccupiedY()));
            }
        }
        chunk.initializeLightSources();
        PlanningCancellation.checkpoint();
        return chunk;
    }

    public static BlockState state(V5S1BlockColumn column, int y) { return state(column, Optional.empty(), y); }

    private static BlockState state(V5S1BlockColumn column, Optional<SparseFinalWaterVoxelPlan.Range> water, int y) {
        if (water.isPresent() && y >= water.orElseThrow().minY() && y < water.orElseThrow().maxYExclusive()) {
            if (y <= column.highestOccupiedY())
                throw new IllegalStateException("V5 contained water overlaps solid or static snow");
            return Blocks.WATER.defaultBlockState();
        }
        if (column.snowLayers() > 0 && y == column.surfaceY() + 1)
            return Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, column.snowLayers());
        if (y > column.surfaceY()) return Blocks.AIR.defaultBlockState();
        return y > column.bedrockTopY() ? Blocks.GRAVEL.defaultBlockState() : rockState(column.lithology());
    }

    private static int maximumWaterY(ChunkAccess chunk, WaterSource water) {
        int maximum = TallWorldSpec.MIN_Y - 1;
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            var range = water.range(chunk.getPos().getMinBlockX() + x, chunk.getPos().getMinBlockZ() + z);
            if (range.isPresent()) maximum = Math.max(maximum, range.orElseThrow().maxYExclusive() - 1);
        }
        return maximum;
    }

    private static V5S1Lithology uniformLithology(V5S1BlockColumn[] columns) {
        V5S1Lithology uniform = null;
        for (var column : columns) {
            if (column == null) return null;
            if (uniform == null) uniform = column.lithology();
            else if (uniform != column.lithology()) return null;
        }
        return uniform;
    }

    /** C2 observes actual native blocks, not a source label or a stored pass flag. */
    public static long requireC2(V5S1Scene scene, ProtoChunk chunk) {
        if (chunk.getMinY() != TallWorldSpec.MIN_Y || chunk.getHeight() != TallWorldSpec.HEIGHT)
            throw new IllegalStateException("C2: incorrect native storage height");
        long reads = 0;
        var pos = new BlockPos.MutableBlockPos();
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            int absoluteX = chunk.getPos().getMinBlockX() + x, absoluteZ = chunk.getPos().getMinBlockZ() + z;
            var column = V5S1BlockMapper.column(scene, absoluteX, absoluteZ);
            for (int y = TallWorldSpec.MIN_Y; y <= TallWorldSpec.MAX_BLOCK_Y; y++) {
                // Deliberately separate from G2's palette/state dispatch.
                var expected = y == column.surfaceY() + 1 && column.snowLayers() > 0 ? Blocks.SNOW
                        : y > column.surfaceY() ? Blocks.AIR
                        : y > column.bedrockTopY() ? Blocks.GRAVEL : rockState(column.lithology()).getBlock();
                if (!chunk.getBlockState(pos.set(absoluteX, y, absoluteZ)).is(expected))
                    throw new IllegalStateException("C2: actual native solid/material mismatch at " + pos);
                if (expected == Blocks.SNOW && chunk.getBlockState(pos).getValue(SnowLayerBlock.LAYERS) != column.snowLayers())
                    throw new IllegalStateException("C2: actual native snow depth mismatch at " + pos);
                reads++;
            }
            for (var type : new Heightmap.Types[]{Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG})
                if (chunk.getOrCreateHeightmapUnprimed(type).getFirstAvailable(x, z)
                        != (type == Heightmap.Types.WORLD_SURFACE_WG ? column.highestOccupiedY() : column.surfaceY()) + 1)
                    throw new IllegalStateException("C2: native heightmap drift");
        }
        return reads;
    }
}
