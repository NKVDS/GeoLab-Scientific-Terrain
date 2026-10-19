package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.causal.CausalDryCompiler;
import com.geolab.worldgen.causal.CausalDryNativeChunk;
import com.geolab.worldgen.causal.CausalDryNativeSection;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.lighting.ScientificBlockLightPipeline;
import com.geolab.worldgen.height.lighting.ScientificBlockLightProbeSource;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.ticks.ProtoChunkTicks;

/** New causal chunks -> transformed light engine, compared with a translated native control. */
final class CausalDryNativeLightProbe {
    private static final int OFFSET = 1536;
    private static int checks;

    static void verify(PalettedContainerFactory factory) {
        checks = 0;
        String old = System.getProperty("geolab.tallRegistryProbe");
        try {
            System.setProperty("geolab.tallRegistryProbe", "true");
            run(factory);
        } finally {
            if (old == null) System.clearProperty("geolab.tallRegistryProbe");
            else System.setProperty("geolab.tallRegistryProbe", old);
        }
    }

    private static void run(PalettedContainerFactory factory) {
        var program = CausalDryCompiler.compile(CausalDryNativeSectionProbe.fixture());
        for (var palette : CausalDryNativeSection.Palette.values()) {
            var tall = new Fixture(TallWorldSpec.MIN_Y, TallWorldSpec.HEIGHT);
            var ordinary = new Fixture(-64, 384);
            for (int z = -1; z <= 1; z++) for (int x = -1; x <= 1; x++) {
                var generated = CausalDryNativeChunk.realize(program.realize(x, z), palette, factory);
                check(!generated.publicationAuthorized(), "Detached source grants no publication authority");
                tall.add(generated.chunk());
                ordinary.add(translated(generated.chunk(), factory));
                for (int lz = 0; lz < 16; lz++) for (int lx = 0; lx < 16; lx++) {
                    int expected = program.solidTopY(x * 16 + lx, z * 16 + lz) + 1;
                    check(generated.chunk().getSkyLightSources().getLowestSourceY(lx, lz) == expected,
                            "Causal analytical roof vs native source height");
                    check(ordinary.chunks.get(ChunkPos.pack(x, z)).getSkyLightSources().getLowestSourceY(lx, lz)
                                    == expected - OFFSET, "Translated source height parity");
                }
            }
            check(ScientificBlockLightPipeline.scientific((LightChunkGetter) tall)
                            && !ScientificBlockLightPipeline.scientific((LightChunkGetter) ordinary), "Native/scientific branch separation");
            var tallEngine = new LevelLightEngine(tall, true, true);
            var ordinaryEngine = new LevelLightEngine(ordinary, true, true);
            prepare(tall, tallEngine);
            prepare(ordinary, ordinaryEngine);
            compare(tall, tallEngine, ordinaryEngine, true);

            int roof = program.solidTopY(8, 8);
            var plate = new BlockPos(8, roof + 40, 8);
            edit(tall, tallEngine, plate, Blocks.STONE.defaultBlockState());
            edit(ordinary, ordinaryEngine, plate.offset(0, -OFFSET, 0), Blocks.STONE.defaultBlockState());
            compare(tall, tallEngine, ordinaryEngine, false);
            check(tallEngine.getLayerListener(LightLayer.SKY).getLightValue(plate) == 0
                            && tallEngine.getLayerListener(LightLayer.SKY).getLightValue(plate.below()) == 14,
                    "Native causal chunk receives an actual edited roof and lateral sky ingress");
            edit(tall, tallEngine, plate, Blocks.AIR.defaultBlockState());
            edit(ordinary, ordinaryEngine, plate.offset(0, -OFFSET, 0), Blocks.AIR.defaultBlockState());
            compare(tall, tallEngine, ordinaryEngine, true);

            var torch = new BlockPos(8, roof + 1, 8);
            edit(tall, tallEngine, torch, Blocks.TORCH.defaultBlockState());
            edit(ordinary, ordinaryEngine, torch.offset(0, -OFFSET, 0), Blocks.TORCH.defaultBlockState());
            compare(tall, tallEngine, ordinaryEngine, false);
            check(tallEngine.getLayerListener(LightLayer.BLOCK).getLightValue(torch) == 14,
                    "Edited native causal chunk handles emitted block light");
            edit(tall, tallEngine, torch, Blocks.AIR.defaultBlockState());
            edit(ordinary, ordinaryEngine, torch.offset(0, -OFFSET, 0), Blocks.AIR.defaultBlockState());
            compare(tall, tallEngine, ordinaryEngine, true);

            for (var chunk : tall.chunks.values())
                check(chunk.getPersistedStatus() == ChunkStatus.EMPTY && !chunk.isLightCorrect(),
                        "Engine fixture must not grant production status or assert persisted light correctness");
            check(tallEngine.getLayerListener(LightLayer.SKY).getLightValue(new BlockPos(8, 6143, 8)) == 15
                            && tallEngine.getLayerListener(LightLayer.SKY).getLightValue(new BlockPos(8, -2048, 8)) == 0,
                    "Full-height visible sky bounds");
        }
        GeoLab.LOGGER.info("CAUSAL_DRY_NATIVE_LIGHT_OK checks={} palettes=2 causal_chunks=18 native_control_chunks=18 source_heights=true native_differential=true sky_roof_add_remove=true block_torch_add_remove=true synchronous_fixture=true threaded_lifecycle=false production=false full=false save_reopen=false client_rendered=false full_mc_chunks_per_second=UNMEASURED", checks);
    }

    static ProtoChunk translated(ProtoChunk source, PalettedContainerFactory factory) {
        var sections = new LevelChunkSection[24];
        var position = new BlockPos.MutableBlockPos();
        for (int sectionIndex = 0; sectionIndex < 24; sectionIndex++) {
            var section = new LevelChunkSection(factory);
            section.acquire();
            try {
                for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) {
                    int sourceY = -64 + sectionIndex * 16 + y + OFFSET;
                    position.set(source.getPos().getMinBlockX() + x, sourceY, source.getPos().getMinBlockZ() + z);
                    section.setBlockState(x, y, z, source.getBlockState(position), false);
                }
            } finally { section.release(); }
            sections[sectionIndex] = section;
        }
        var result = new ProtoChunk(source.getPos(), UpgradeData.EMPTY, sections, new ProtoChunkTicks<>(),
                new ProtoChunkTicks<>(), LevelHeightAccessor.create(-64, 384), factory, null);
        result.initializeLightSources();
        return result;
    }

    private static void prepare(Fixture fixture, LevelLightEngine engine) {
        for (var chunk : fixture.chunks.values())
            for (int i = 0; i < chunk.getSectionsCount(); i++)
                if (!chunk.getSection(i).hasOnlyAir())
                    engine.updateSectionStatus(SectionPos.of(chunk.getPos(), Math.floorDiv(chunk.getMinY(), 16) + i), false);
        engine.runLightUpdates();
        // Fixed order, independent of the fixture map's iteration order.
        for (int z = -1; z <= 1; z++) for (int x = -1; x <= 1; x++)
            engine.propagateLightSources(new ChunkPos(x, z));
        engine.runLightUpdates();
        check(!engine.hasLightWork(), "Native light queues must drain");
    }

    private static void edit(Fixture fixture, LevelLightEngine engine, BlockPos pos, BlockState state) {
        var chunk = fixture.chunks.get(ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4));
        var section = chunk.getSection(chunk.getSectionIndex(pos.getY()));
        boolean wasEmpty = section.hasOnlyAir();
        section.setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, state);
        if (wasEmpty != section.hasOnlyAir())
            engine.updateSectionStatus(SectionPos.of(pos), section.hasOnlyAir());
        chunk.getSkyLightSources().update(chunk, pos.getX() & 15, pos.getY(), pos.getZ() & 15);
        engine.checkBlock(pos);
        engine.runLightUpdates();
        check(!engine.hasLightWork(), "Native edited light queues must drain");
    }

    static void compare(Fixture tall, LevelLightEngine tallEngine, LevelLightEngine ordinaryEngine,
                                boolean unedited) {
        var tallPos = new BlockPos.MutableBlockPos();
        var nativePos = new BlockPos.MutableBlockPos();
        var center = tall.chunks.get(ChunkPos.pack(0, 0));
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            int sourceY = center.getSkyLightSources().getLowestSourceY(x, z);
            for (int y = -64; y < 320; y++) {
                nativePos.set(x, y, z); tallPos.set(x, y + OFFSET, z);
                for (var layer : LightLayer.values()) {
                    int actual = tallEngine.getLayerListener(layer).getLightValue(tallPos);
                    check(actual == ordinaryEngine.getLayerListener(layer).getLightValue(nativePos),
                            "Causal/native translated light parity");
                    if (unedited) check(actual == (layer == LightLayer.BLOCK ? 0 : tallPos.getY() >= sourceY ? 15 : 0),
                            "Independent continuous opaque-rock light oracle");
                }
            }
        }
    }

    static final class Fixture implements LightChunkGetter, BlockGetter, ScientificBlockLightProbeSource {
        final Map<Long, ProtoChunk> chunks = new HashMap<>();
        private final int minY, height;
        Fixture(int minY, int height) { this.minY = minY; this.height = height; }
        void add(ProtoChunk chunk) { chunks.put(ChunkPos.pack(chunk.getPos().x(), chunk.getPos().z()), chunk); }
        @Override public LightChunk getChunkForLighting(int x, int z) { return chunks.get(ChunkPos.pack(x, z)); }
        @Override public BlockGetter getLevel() { return this; }
        @Override public int getMinY() { return minY; }
        @Override public int getHeight() { return height; }
        @Override public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        @Override public BlockState getBlockState(BlockPos pos) {
            var chunk = getChunkForLighting(pos.getX() >> 4, pos.getZ() >> 4);
            return chunk == null ? Blocks.BEDROCK.defaultBlockState() : chunk.getBlockState(pos);
        }
        @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
    }

    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }
}
