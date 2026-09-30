package com.geolab.worldgen.height.lighting;

import com.geolab.worldgen.height.TallWorldSpec;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import org.jspecify.annotations.Nullable;

/** Real transformed LevelLightEngine fixture for scientific SKY-light queue/storage behavior. */
public final class TallSkyLightRuntimeProbe {
    private static int assertionCount;

    private TallSkyLightRuntimeProbe() {}

    public static int run() {
        if (!Boolean.getBoolean("geolab.tallRegistryProbe"))
            throw new IllegalStateException("Sky-light runtime probe requires the disposable registry QA process");
        assertionCount = 0;
        /*
         * Keep a vanilla-height control world beside the tall world.  The two
         * fixtures deliberately use the same x/z chunk neighbourhood and the
         * same block pattern; the scientific pattern is translated by 4096
         * blocks, rather than merely sampling a second column in the tall
         * world.  This catches accidental BlockPos/section-Y packing aliases
         * and source propagation that only works when a chunk starts empty.
         */
        Fixture ordinary = new Fixture(-64, 384, 0);
        require(!ScientificBlockLightPipeline.scientific((LightChunkGetter) ordinary),
                "ordinary-height source keeps vanilla sky-light path");
        Fixture source = new Fixture(TallWorldSpec.MIN_Y, TallWorldSpec.HEIGHT, 4096);
        require(ScientificBlockLightPipeline.scientific((LightChunkGetter) source),
                "artificial source must be explicitly scoped to scientific bounds");
        LevelLightEngine ordinaryEngine = new LevelLightEngine(ordinary, false, true);
        LevelLightEngine scientificEngine = new LevelLightEngine(source, false, true);

        BlockPos initialRoof = new BlockPos(-17, 128, -31);
        BlockPos slab = new BlockPos(-16, 80, -31);
        BlockPos water = new BlockPos(-17, 112, -30);
        ordinary.setCanonical(initialRoof, Blocks.STONE.defaultBlockState());
        source.setCanonical(initialRoof, Blocks.STONE.defaultBlockState());
        ordinary.setCanonical(slab, Blocks.STONE_SLAB.defaultBlockState());
        source.setCanonical(slab, Blocks.STONE_SLAB.defaultBlockState());
        ordinary.setCanonical(water, Blocks.WATER.defaultBlockState());
        source.setCanonical(water, Blocks.WATER.defaultBlockState());

        prepare(ordinaryEngine, ordinary);
        prepare(scientificEngine, source);
        compareColumns(ordinaryEngine, ordinary, scientificEngine, source,
                "initial roof/slab/water source propagation");
        require(ordinaryEngine.getLayerListener(LightLayer.SKY).getLightValue(initialRoof.below()) == 14,
                "pre-existing isolated roof receives the native lateral sky ingress level");
        require(scientificEngine.getLayerListener(LightLayer.SKY)
                        .getLightValue(source.translated(initialRoof).below()) == 14,
                "scientific pre-existing roof matches the native lateral sky ingress level");
        require(ordinaryEngine.getLayerListener(LightLayer.SKY).getLightValue(initialRoof) == 0,
                "opaque pre-existing roof itself receives no sky light");
        require(scientificEngine.getLayerListener(LightLayer.SKY)
                        .getLightValue(source.translated(initialRoof)) == 0,
                "scientific opaque pre-existing roof itself receives no sky light");
        require(!ordinaryEngine.hasLightWork() && !scientificEngine.hasLightWork(),
                "vanilla and scientific sky queues flush completely after initial sources");

        BlockPos addedRoof = new BlockPos(-17, 160, -31);
        ordinary.setCanonical(addedRoof, Blocks.STONE.defaultBlockState());
        source.setCanonical(addedRoof, Blocks.STONE.defaultBlockState());
        ordinaryEngine.checkBlock(addedRoof);
        scientificEngine.checkBlock(source.translated(addedRoof));
        ordinaryEngine.runLightUpdates();
        scientificEngine.runLightUpdates();
        compareColumns(ordinaryEngine, ordinary, scientificEngine, source,
                "roof addition across a second section boundary");

        ordinary.setCanonical(addedRoof, Blocks.AIR.defaultBlockState());
        source.setCanonical(addedRoof, Blocks.AIR.defaultBlockState());
        ordinaryEngine.checkBlock(addedRoof);
        scientificEngine.checkBlock(source.translated(addedRoof));
        ordinaryEngine.runLightUpdates();
        scientificEngine.runLightUpdates();
        compareColumns(ordinaryEngine, ordinary, scientificEngine, source,
                "roof removal relights the shaft");
        require(ordinaryEngine.getLayerListener(LightLayer.SKY).getLightValue(initialRoof.below()) == 14,
                "the lower pre-existing roof remains an intentional occluder after upper-roof removal");

        // A wide plate closes a shaft through an entire local neighborhood;
        // opening one cell later must restore the direct vertical source.
        // This exercises edge ingress, section-local queue fan-out and source
        // heightmap updates without making the fixture unbounded.
        final int plateY = 192;
        final int plateMinX = -18, plateMaxX = -15;
        final int plateMinZ = -32, plateMaxZ = -29;
        BlockPos opening = new BlockPos(-16, plateY, -30);
        for (int x = plateMinX; x <= plateMaxX; x++) {
            for (int z = plateMinZ; z <= plateMaxZ; z++) {
                BlockPos plate = new BlockPos(x, plateY, z);
                ordinary.setCanonical(plate, Blocks.STONE.defaultBlockState());
                source.setCanonical(plate, Blocks.STONE.defaultBlockState());
                ordinaryEngine.checkBlock(plate);
                scientificEngine.checkBlock(source.translated(plate));
            }
        }
        ordinaryEngine.runLightUpdates();
        scientificEngine.runLightUpdates();
        compareColumns(ordinaryEngine, ordinary, scientificEngine, source,
                "wide closed roof / shaft");
        int ordinaryClosed = ordinaryEngine.getLayerListener(LightLayer.SKY)
                .getLightValue(opening.below());
        int scientificClosed = scientificEngine.getLayerListener(LightLayer.SKY)
                .getLightValue(source.translated(opening).below());
        require(ordinaryClosed < 15,
                "wide opaque roof closes the center shaft against direct sky");
        require(scientificClosed == ordinaryClosed,
                "scientific closed-shaft level matches vanilla");

        ordinary.setCanonical(opening, Blocks.AIR.defaultBlockState());
        source.setCanonical(opening, Blocks.AIR.defaultBlockState());
        ordinaryEngine.checkBlock(opening);
        scientificEngine.checkBlock(source.translated(opening));
        ordinaryEngine.runLightUpdates();
        scientificEngine.runLightUpdates();
        compareColumns(ordinaryEngine, ordinary, scientificEngine, source,
                "wide roof center opening");
        require(ordinaryEngine.getLayerListener(LightLayer.SKY).getLightValue(opening.below()) == 15,
                "opening the wide roof restores direct sky down the shaft");
        require(scientificEngine.getLayerListener(LightLayer.SKY)
                        .getLightValue(source.translated(opening).below()) == 15,
                "scientific wide-roof opening restores direct sky down the shaft");

        // A disabled chunk must preserve native visible sky reads above its
        // tracked data.  Keep this as a separate ordinary/scientific parity
        // check because the control world's top is intentionally much lower.
        ChunkPos disabled = new ChunkPos(-2, -2);
        ordinaryEngine.setLightEnabled(disabled, false);
        scientificEngine.setLightEnabled(disabled, false);
        BlockPos aboveTrackedTop = new BlockPos(-17, 300, -31);
        require(ordinaryEngine.getLayerListener(LightLayer.SKY).getLightValue(aboveTrackedTop) == 15,
                "vanilla visible sky remains full above the tracked top after disabling updates");
        require(scientificEngine.getLayerListener(LightLayer.SKY)
                        .getLightValue(source.translated(aboveTrackedTop)) == 15,
                "scientific visible sky remains full above the tracked top after disabling updates");
        return assertionCount;
    }

    private static void prepare(LevelLightEngine engine, Fixture fixture) {
        // Leave one completely air section absent.  Native sky propagation
        // crosses absent sections through its empty-section fast path; this is
        // the differential case that used to be missing from the probe.
        for (int x = -3; x <= -1; x++) {
            for (int z = -3; z <= -1; z++) {
                for (int sectionY = -4; sectionY < 20; sectionY++) {
                    if (sectionY == 4) continue;
                    engine.updateSectionStatus(
                            SectionPos.of(x, sectionY + fixture.sectionOffset(), z), false);
                }
            }
        }
        engine.runLightUpdates();
        for (int x = -3; x <= -1; x++)
            for (int z = -3; z <= -1; z++)
                engine.propagateLightSources(new ChunkPos(x, z));
        engine.runLightUpdates();
    }

    private static void compareColumns(LevelLightEngine ordinaryEngine, Fixture ordinary,
            LevelLightEngine scientificEngine, Fixture scientific, String phase) {
        var ordinarySky = ordinaryEngine.getLayerListener(LightLayer.SKY);
        var scientificSky = scientificEngine.getLayerListener(LightLayer.SKY);
        int[] ys = {-64, -1, 0, 1, 63, 64, 79, 80, 81, 95, 96, 111, 112, 113,
                127, 128, 129, 143, 144, 159, 160, 161, 175, 176, 255, 300};
        int checked = 0;
        for (int x = -18; x <= -15; x++) {
            for (int z = -32; z <= -30; z++) {
                for (int y : ys) {
                    int vanilla = ordinarySky.getLightValue(new BlockPos(x, y, z));
                    int scientificValue = scientificSky.getLightValue(
                            new BlockPos(x, y + scientific.offsetY, z));
                    require(vanilla == scientificValue,
                            phase + " mismatch at " + x + "," + y + "," + z
                                    + ": vanilla=" + vanilla + ", scientific=" + scientificValue);
                    checked++;
                }
            }
        }
        require(checked > 0, phase + " did not compare any light values");
    }

    private static void require(boolean condition, String message) {
        assertionCount++;
        if (!condition) throw new IllegalStateException("Scientific sky-light probe: " + message);
    }

    private static final class Fixture implements LightChunkGetter, BlockGetter,
            ScientificBlockLightProbeSource {
        private final Map<Long, ChunkFixture> chunks = new HashMap<>();
        private final int minY, height, offsetY;

        private Fixture(int minY, int height, int offsetY) {
            this.minY = minY;
            this.height = height;
            this.offsetY = offsetY;
        }

        private int sectionOffset() { return offsetY >> 4; }

        private BlockPos translated(BlockPos canonical) {
            return canonical.offset(0, offsetY, 0);
        }

        @Override public @Nullable LightChunk getChunkForLighting(int x, int z) {
            return x >= -3 && x <= -1 && z >= -3 && z <= -1
                    ? chunks.computeIfAbsent(net.minecraft.world.level.ChunkPos.pack(x, z), key -> new ChunkFixture(this, x, z)) : null;
        }
        @Override public BlockGetter getLevel() { return this; }
        @Override public int getHeight() { return height; }
        @Override public int getMinY() { return minY; }
        @Override public @Nullable BlockEntity getBlockEntity(BlockPos pos) { return null; }
        @Override public BlockState getBlockState(BlockPos pos) {
            LightChunk chunk = getChunkForLighting(pos.getX() >> 4, pos.getZ() >> 4);
            return chunk == null ? Blocks.BEDROCK.defaultBlockState() : chunk.getBlockState(
                    new BlockPos(pos.getX() & 15, pos.getY(), pos.getZ() & 15));
        }
        @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        private void setCanonical(BlockPos pos, BlockState state) {
            int chunkX = pos.getX() >> 4, chunkZ = pos.getZ() >> 4;
            ChunkFixture chunk = (ChunkFixture) getChunkForLighting(chunkX, chunkZ);
            chunk.setBlock(pos.getX() & 15, pos.getY() + offsetY, pos.getZ() & 15, state);
        }
    }

    private static final class ChunkFixture implements LightChunk {
        private final Fixture world;
        private final int chunkX, chunkZ;
        private final Map<BlockPos, BlockState> states = new HashMap<>();
        private final ChunkSkyLightSources skySources;

        private ChunkFixture(Fixture world, int chunkX, int chunkZ) {
            this.world = world;
            this.chunkX = chunkX;
            this.chunkZ = chunkZ;
            this.skySources = new ChunkSkyLightSources(world);
        }

        @Override public @Nullable BlockEntity getBlockEntity(BlockPos pos) { return null; }
        @Override public int getHeight() { return world.height; }
        @Override public int getMinY() { return world.minY; }
        @Override public BlockState getBlockState(BlockPos pos) {
            return states.getOrDefault(new BlockPos(pos.getX() & 15, pos.getY(), pos.getZ() & 15),
                    Blocks.AIR.defaultBlockState());
        }
        @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        @Override public ChunkSkyLightSources getSkyLightSources() { return skySources; }
        @Override public void findBlockLightSources(BiConsumer<BlockPos, BlockState> consumer) {}
        private void setBlock(int x, int y, int z, BlockState state) {
            BlockPos local = new BlockPos(x, y, z);
            if (state.isAir()) states.remove(local);
            else states.put(local, state);
            skySources.update(this, x, y, z);
        }
    }
}
