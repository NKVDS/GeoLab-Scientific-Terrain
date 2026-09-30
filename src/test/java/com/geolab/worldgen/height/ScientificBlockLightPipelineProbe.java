package com.geolab.worldgen.height;

import com.geolab.worldgen.height.lighting.ScientificBlockLightPipeline;
import com.geolab.worldgen.height.lighting.ScientificBlockLightStorage;
import com.geolab.worldgen.height.lighting.TallBlockLightNodes;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.LightEngine;

/** Complete producer/check/decrease/increase/storage probe, without opening a world. */
public final class ScientificBlockLightPipelineProbe {
    private static int assertions;

    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        FakeStorage storage = new FakeStorage();
        // Cover horizontal and vertical neighbors of all three relevant Y boundaries.
        for (int x = -2; x <= 1; x++)
            for (int z = -2; z <= 1; z++)
                for (int y : new int[] {-1, 0, 1, 126, 127, 128, 129, 255, 256, 257})
                    storage.layers.put(net.minecraft.core.SectionPos.asLong(x, y, z), new DataLayer());

        Map<BlockPos, Integer> emitters = new HashMap<>();
        ScientificBlockLightPipeline pipeline = new ScientificBlockLightPipeline(storage,
                pos -> Blocks.AIR.defaultBlockState(),
                (pos, state) -> emitters.getOrDefault(pos, 0));
        BlockPos low = new BlockPos(-17, 0, -31);
        BlockPos high = new BlockPos(-17, 4096, -31);
        emitters.put(low, 15);
        emitters.put(high, 12);
        pipeline.check(low);
        pipeline.check(high);
        check(pipeline.hasWork(), "checks report work");
        check(pipeline.run(null) > 0, "checks propagate through actual storage interface");
        check(pipeline.visible(low) == 15 && pipeline.visible(high) == 12,
                "Y=0 and Y=4096 independently address different section DataLayers");
        check(pipeline.visible(high.above()) == 11 && pipeline.visible(low.above()) == 14,
                "both independent increase waves propagate");
        check(storage.layers.get(net.minecraft.core.SectionPos.asLong(-2, 0, -2)) !=
                        storage.layers.get(net.minecraft.core.SectionPos.asLong(-2, 256, -2)),
                "full X/Z range uses original section packing, without block-Y alias");

        emitters.remove(high);
        pipeline.check(high);
        pipeline.run(null);
        check(pipeline.visible(high) == 0 && pipeline.visible(high.above()) == 0,
                "decrease removes upper source but preserves lower source");
        check(pipeline.visible(low) == 15 && pipeline.visible(low.above()) == 14,
                "lower section remains unchanged after upper decrease");

        BlockPos cross = new BlockPos(-17, 2047, -31);
        emitters.put(cross, 8);
        pipeline.check(cross);
        pipeline.run(null);
        check(pipeline.visible(cross.above()) == 7 && pipeline.visible(cross) == 8,
                "increase crosses Y=2047/2048 section boundary");
        emitters.remove(cross);
        pipeline.check(cross);
        pipeline.run(null);
        check(pipeline.visible(cross) == 0 && pipeline.visible(cross.above()) == 0,
                "decrease crosses Y=2047/2048 section boundary");
        check(!pipeline.hasWork(), "queues and storage are drained");
        System.out.println("SCIENTIFIC_BLOCK_LIGHT_PIPELINE_OK assertions=" + assertions);
    }

    private static void check(boolean valid, String message) {
        assertions++;
        if (!valid) throw new AssertionError(message);
    }

    private static final class FakeStorage implements ScientificBlockLightStorage {
        final Map<Long, DataLayer> layers = new HashMap<>();
        @Override public boolean geolab$stores(TallBlockLightNodes.Node node) {
            return layers.containsKey(node.sectionLong());
        }
        @Override public boolean geolab$lightOn(TallBlockLightNodes.Node node) { return true; }
        @Override public int geolab$stored(TallBlockLightNodes.Node node) {
            return layers.get(node.sectionLong()).get(node.localX(), node.localY(), node.localZ());
        }
        @Override public int geolab$visible(TallBlockLightNodes.Node node) {
            DataLayer layer = layers.get(node.sectionLong());
            return layer == null ? 0 : layer.get(node.localX(), node.localY(), node.localZ());
        }
        @Override public void geolab$set(TallBlockLightNodes.Node node, int level) {
            layers.get(node.sectionLong()).set(node.localX(), node.localY(), node.localZ(), level);
        }
        @Override public boolean geolab$inconsistent() { return false; }
        @Override public void geolab$flush(LightEngine<?, ?> engine) { }
    }
}
