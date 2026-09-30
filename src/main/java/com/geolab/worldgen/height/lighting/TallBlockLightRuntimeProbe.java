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

/** Transformed Minecraft block-engine fixture; never opens a ServerLevel or saves a world. */
public final class TallBlockLightRuntimeProbe {
    private static int assertions;
    private TallBlockLightRuntimeProbe() {}

    public static int run() {
        if (!Boolean.getBoolean("geolab.tallRegistryProbe"))
            throw new IllegalStateException("Block-light runtime probe requires the disposable registry QA process");
        assertions = 0;
        ordinaryControl();
        require(!ScientificBlockLightPipeline.scientific((LightChunkGetter) new Fixture(-64, 384)),
                "ordinary-height sources must keep the vanilla block-light path");
        Fixture source = new Fixture();
        require(ScientificBlockLightPipeline.scientific((LightChunkGetter) source),
                "artificial QA source must be explicitly scoped");
        LevelLightEngine engine = new LevelLightEngine(source, true, false);
        // Status updates exercise real BlockLightSectionStorage and its real copy-on-write
        // DataLayers. Adjacent sections must exist for the full 15-block wave.
        for (int x = -3; x <= -1; x++)
            for (int z = -3; z <= -1; z++)
                for (int y : new int[] {-128, -127, -1, 0, 1, 126, 127, 128, 129, 255, 256, 257, 382, 383})
                    engine.updateSectionStatus(SectionPos.of(x, y, z), false);
        engine.runLightUpdates();

        BlockPos low = new BlockPos(-17, 0, -31);
        BlockPos high = new BlockPos(-17, 4096, -31);
        source.states.put(low, Blocks.GLOWSTONE.defaultBlockState());
        source.states.put(high, Blocks.REDSTONE_TORCH.defaultBlockState());
        engine.propagateLightSources(new ChunkPos(-2, -2));
        require(engine.hasLightWork(), "real source scan queues scientific block nodes");
        engine.runLightUpdates();
        var block = engine.getLayerListener(LightLayer.BLOCK);
        require(block.getLightValue(low) == 15 && block.getLightValue(high) == 7,
                "distinct Y=0 and Y=4096 emissions survive real block engine and storage");
        require(block.getLightValue(low.above()) == 14 && block.getLightValue(high.above()) == 6,
                "both independent increase waves reach neighbors");
        require(block.getDataLayerData(SectionPos.of(low)) !=
                        block.getDataLayerData(SectionPos.of(high)),
                "real storage separates upper and lower section DataLayers");

        source.states.put(high.above(), Blocks.STONE.defaultBlockState());
        engine.checkBlock(high.above());
        engine.runLightUpdates();
        require(block.getLightValue(high.above()) == 0 && block.getLightValue(high) == 7
                        && block.getLightValue(low) == 15,
                "opaque block update removes its light without disturbing either source");

        source.states.remove(high);
        engine.checkBlock(high);
        engine.runLightUpdates();
        require(block.getLightValue(high) == 0 && block.getLightValue(high.above()) == 0,
                "real decrease wave removes only upper source");
        require(block.getLightValue(low) == 15 && block.getLightValue(low.above()) == 14,
                "lower source stays unaffected by upper decrease");

        BlockPos cross = new BlockPos(-17, 2047, -31);
        source.states.put(cross, Blocks.REDSTONE_TORCH.defaultBlockState());
        engine.checkBlock(cross);
        engine.runLightUpdates();
        require(block.getLightValue(cross) == 7 && block.getLightValue(cross.above()) == 6,
                "real increase wave crosses section boundary Y=2047/2048");
        source.states.remove(cross);
        engine.checkBlock(cross);
        engine.runLightUpdates();
        require(block.getLightValue(cross) == 0 && block.getLightValue(cross.above()) == 0,
                "real decrease wave crosses section boundary Y=2047/2048");

        BlockPos bottom = new BlockPos(-17, TallWorldSpec.MIN_Y, -31);
        BlockPos top = new BlockPos(-17, TallWorldSpec.MAX_BLOCK_Y, -31);
        source.states.put(bottom, Blocks.REDSTONE_TORCH.defaultBlockState());
        source.states.put(top, Blocks.REDSTONE_TORCH.defaultBlockState());
        engine.checkBlock(bottom);
        engine.checkBlock(top);
        engine.runLightUpdates();
        require(block.getLightValue(bottom) == 7 && block.getLightValue(bottom.above()) == 6
                        && block.getLightValue(bottom.below()) == 6
                        && block.getLightValue(top) == 7 && block.getLightValue(top.below()) == 6
                        && block.getLightValue(top.above()) == 6,
                "build endpoints and light-only halos remain separately addressed");
        source.states.remove(bottom);
        source.states.remove(top);
        engine.checkBlock(bottom);
        engine.checkBlock(top);
        engine.runLightUpdates();
        require(block.getLightValue(bottom) == 0 && block.getLightValue(bottom.below()) == 0
                        && block.getLightValue(top) == 0 && block.getLightValue(top.above()) == 0,
                "endpoint sources and their light-only halos extinguish independently");
        require(!engine.hasLightWork(), "scientific real queues and storage flush completely");
        return assertions;
    }

    private static void require(boolean condition, String message) {
        assertions++;
        if (!condition) throw new IllegalStateException("Scientific block-light probe: " + message);
    }

    private static void ordinaryControl() {
        Fixture source = new Fixture(-64, 384);
        LevelLightEngine engine = new LevelLightEngine(source, true, false);
        for (int x = -3; x <= -1; x++)
            for (int z = -3; z <= -1; z++)
                for (int y = 3; y <= 5; y++) engine.updateSectionStatus(SectionPos.of(x, y, z), false);
        engine.runLightUpdates();
        BlockPos lamp = new BlockPos(-17, 64, -31);
        source.states.put(lamp, Blocks.GLOWSTONE.defaultBlockState());
        engine.propagateLightSources(new ChunkPos(-2, -2));
        engine.runLightUpdates();
        var block = engine.getLayerListener(LightLayer.BLOCK);
        require(block.getLightValue(lamp) == 15 && block.getLightValue(lamp.above()) == 14,
                "ordinary-height original engine still propagates light");
        source.states.remove(lamp);
        engine.checkBlock(lamp);
        engine.runLightUpdates();
        require(block.getLightValue(lamp) == 0 && block.getLightValue(lamp.above()) == 0 && !engine.hasLightWork(),
                "ordinary-height original engine still extinguishes light");
    }

    private static final class Fixture implements LightChunkGetter, LightChunk,
            ScientificBlockLightProbeSource {
        private final Map<BlockPos, BlockState> states = new HashMap<>();
        private final ChunkSkyLightSources skySources;
        private final int minY, height;

        private Fixture() { this(TallWorldSpec.MIN_Y, TallWorldSpec.HEIGHT); }
        private Fixture(int minY, int height) {
            this.minY = minY;
            this.height = height;
            this.skySources = new ChunkSkyLightSources(this);
        }

        @Override public @Nullable LightChunk getChunkForLighting(int x, int z) {
            return x >= -3 && x <= -1 && z >= -3 && z <= -1 ? this : null;
        }
        @Override public BlockGetter getLevel() { return this; }
        @Override public int getHeight() { return height; }
        @Override public int getMinY() { return minY; }
        @Override public @Nullable BlockEntity getBlockEntity(BlockPos pos) { return null; }
        @Override public BlockState getBlockState(BlockPos pos) {
            return states.getOrDefault(pos, Blocks.AIR.defaultBlockState());
        }
        @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        @Override public ChunkSkyLightSources getSkyLightSources() { return skySources; }
        @Override public void findBlockLightSources(BiConsumer<BlockPos, BlockState> consumer) {
            states.forEach((pos, state) -> {
                if (pos.getX() >> 4 == -2 && pos.getZ() >> 4 == -2)
                    consumer.accept(pos, state);
            });
        }
    }
}
