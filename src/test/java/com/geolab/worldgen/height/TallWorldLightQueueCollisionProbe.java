package com.geolab.worldgen.height;

import com.geolab.worldgen.height.lighting.TallBlockLightNodes;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.lang.reflect.Field;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.BlockLightEngine;

/**
 * Focused H1b probe for the pinned Minecraft 26.2 block-light queue.
 *
 * <p>This is deliberately a blocker diagnostic. It proves the collision at
 * the vanilla {@code BlockPos.asLong()} queue boundary and does not claim
 * that a tall-world light adapter exists.</p>
 */
public final class TallWorldLightQueueCollisionProbe {
    private static int assertions;
    private static int blockers;

    private TallWorldLightQueueCollisionProbe() {
    }

    public static void main(String[] args) throws ReflectiveOperationException {
        queueUsesBlockPosPackedLong();
        sectionLongIsNotTheSameAsBlockLong();
        scientificKeysStayDistinctAcrossQueuesAndSections();
        scientificBoundariesAndNegativeChunks();
        scientificSectionLayerAddressing();

        if (blockers == 0) {
            throw new AssertionError("Expected the vanilla light queue blocker");
        }
        System.out.println("H1B_ENGINE_ADAPTER_PENDING blockers=" + blockers + " assertions=" + assertions);
    }

    private static void queueUsesBlockPosPackedLong() throws ReflectiveOperationException {
        BlockLightEngine collision = new BlockLightEngine(null);
        collision.checkBlock(new BlockPos(12, 0, -7));
        collision.checkBlock(new BlockPos(12, 4096, -7));
        check(queue(collision).size() == 1, "Y=0 and Y=4096 collide in LightEngine block queue");
        blocker("LightEngine.checkBlock stores BlockPos.asLong(); Y=0 and Y=4096 share one queue key");

        BlockLightEngine distinct = new BlockLightEngine(null);
        distinct.checkBlock(new BlockPos(12, 0, -7));
        distinct.checkBlock(new BlockPos(12, 1, -7));
        check(queue(distinct).size() == 2, "ordinary adjacent Y values remain distinct");
    }

    private static void sectionLongIsNotTheSameAsBlockLong() {
        long section0 = SectionPos.asLong(12, 0, -7);
        long section256 = SectionPos.asLong(12, 256, -7);
        check(section0 != section256, "section coordinates retain distinct section Y values");

        long block0 = BlockPos.asLong(12, 0, -7);
        long block4096 = BlockPos.asLong(12, 4096, -7);
        long decodedSection0 = SectionPos.blockToSection(block0);
        long decodedSection4096 = SectionPos.blockToSection(block4096);
        check(decodedSection0 == decodedSection4096,
                "SectionPos.blockToSection cannot recover a block Y already lost by BlockPos.asLong");

        System.out.println("REQUIREMENT: SectionPos Y is wide, but LightEngine receives a packed BlockPos key first");
    }

    private static void scientificKeysStayDistinctAcrossQueuesAndSections() {
        TallBlockLightNodes light = new TallBlockLightNodes(TallWorldSpec.scientificBareRock());
        BlockPos low = new BlockPos(-31, 0, -17);
        BlockPos high = new BlockPos(-31, 4096, -17);
        light.check(low);
        light.check(high);
        light.check(low);
        TallBlockLightNodes.Node first = light.pollCheck();
        TallBlockLightNodes.Node second = light.pollCheck();
        check(first.equals(light.node(low)) && second.equals(light.node(high)) && light.pollCheck() == null,
                "scientific queue deduplicates full XYZ but does not merge Y=0/4096");
        check(first.sectionLong() != second.sectionLong(),
                "direct section coordinates preserve Y=0/4096 instead of decoding a packed block long");
        check(SectionPos.x(first.sectionLong()) == -2 && SectionPos.z(first.sectionLong()) == -2,
                "negative X/Z block coordinates use floor section division");
        light.increase(first, 7L);
        light.increase(second, 8L);
        light.decrease(first, 9L);
        check(light.pollIncrease().equals(new TallBlockLightNodes.Propagation(first, 7L))
                        && light.pollIncrease().equals(new TallBlockLightNodes.Propagation(second, 8L))
                        && light.pollDecrease().equals(new TallBlockLightNodes.Propagation(first, 9L))
                        && !light.hasWork(), "both propagation queues keep full XYZ and metadata separate");
    }

    private static void scientificBoundariesAndNegativeChunks() {
        TallBlockLightNodes light = new TallBlockLightNodes(TallWorldSpec.scientificBareRock());
        TallBlockLightNodes.Node below = light.node(new BlockPos(-29_999_984, 2047, 29_999_984));
        TallBlockLightNodes.Node above = light.offset(below, Direction.UP);
        check(above.y() == 2048 && below.sectionLong() != above.sectionLong(),
                "Y=2047/2048 propagation crosses the section boundary without alias");
        check(SectionPos.x(below.sectionLong()) == (-29_999_984 >> 4)
                        && SectionPos.z(below.sectionLong()) == (29_999_984 >> 4),
                "existing +/-30M horizontal world remains representable as section coordinates");
        check(light.node(new BlockPos(0, -2064, 0)).localY() == 0
                        && light.node(new BlockPos(0, 6159, 0)).localY() == 15,
                "light halo remains available outside build bounds");
        rejects(() -> light.node(new BlockPos(0, -2065, 0)));
        rejects(() -> light.node(new BlockPos(0, 6160, 0)));
    }

    private static void scientificSectionLayerAddressing() {
        TallBlockLightNodes light = new TallBlockLightNodes(TallWorldSpec.scientificBareRock());
        TallBlockLightNodes.Node low = light.node(new BlockPos(-17, 0, -31));
        TallBlockLightNodes.Node high = light.node(new BlockPos(-17, 4096, -31));
        Long2ObjectOpenHashMap<DataLayer> layers = new Long2ObjectOpenHashMap<>();
        DataLayer lower = new DataLayer();
        DataLayer upper = new DataLayer();
        layers.put(low.sectionLong(), lower);
        layers.put(high.sectionLong(), upper);
        lower.set(low.localX(), low.localY(), low.localZ(), 3);
        upper.set(high.localX(), high.localY(), high.localZ(), 12);
        check(layers.size() == 2 && layers.get(low.sectionLong()) != layers.get(high.sectionLong()),
                "SectionPos longs address different lower/upper DataLayers at the same X/Z");
        check(layers.get(low.sectionLong()).get(low.localX(), low.localY(), low.localZ()) == 3
                        && layers.get(high.sectionLong()).get(high.localX(), high.localY(), high.localZ()) == 12,
                "section and local block indices recover separate light nibbles");
        check(low.localX() == 15 && low.localZ() == 1,
                "negative block coordinates preserve section-relative indices");
    }

    private static void rejects(Runnable action) {
        boolean threw = false;
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            threw = true;
        }
        check(threw, "invalid light-halo coordinate rejected");
    }

    private static LongOpenHashSet queue(BlockLightEngine engine) throws ReflectiveOperationException {
        Field field = engine.getClass().getSuperclass().getDeclaredField("blockNodesToCheck");
        field.setAccessible(true);
        return (LongOpenHashSet) field.get(engine);
    }

    private static void blocker(String message) {
        blockers++;
        System.out.println("BLOCKER: " + message);
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
