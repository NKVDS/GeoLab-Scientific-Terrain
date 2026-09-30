package com.geolab.worldgen.height;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.entity.EntitySectionStorage;
import net.minecraft.world.level.entity.Visibility;

/** Real native section-index fixture; entities are never spawned into the QA level. */
public final class TallEntitySectionRuntimeProbe {
    private int assertions;

    private TallEntitySectionRuntimeProbe() {}

    public static int run(ServerLevel level) {
        var probe = new TallEntitySectionRuntimeProbe();
        // SectionPos (not BlockPos) has sufficient Y bits. Test its real
        // ordered index and queries before considering any unnecessary patch.
        probe.verify(level, -33, -65);
        probe.verify(level, 1874999, -1874999);
        return probe.assertions;
    }

    private void verify(ServerLevel level, int sectionX, int sectionZ) {
        var storage = new EntitySectionStorage<Entity>(Entity.class, ignored -> Visibility.TICKING);
        List<Entity> entities = new ArrayList<>();
        var keys = new HashSet<Long>();
        int[] heights = {TallWorldSpec.MIN_Y, -1, 0, 255, 256, 4095, 4096, TallWorldSpec.MAX_BLOCK_Y};
        for (int y : heights) {
            Entity entity = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
            check(entity != null, "real entity factory");
            entity.setPos((sectionX << 4) + 7.5, y + 0.125, (sectionZ << 4) + 7.5);
            entities.add(entity);
            long key = SectionPos.asLong(entity.blockPosition());
            check(SectionPos.x(key) == sectionX && SectionPos.y(key) == (y >> 4)
                    && SectionPos.z(key) == sectionZ, "full section coordinates round trip " + y);
            keys.add(key);
            storage.getOrCreateSection(key).add(entity);
        }
        check(storage.count() == keys.size(), "independent tall section count");
        long chunkKey = ChunkPos.pack(sectionX, sectionZ);
        check(storage.getExistingSectionPositionsInChunk(chunkKey).boxed().collect(
                java.util.stream.Collectors.toSet()).equals(keys), "all high and negative sections indexed");
        check(storage.getExistingSectionPositionsInChunk(ChunkPos.pack(sectionX + 1, sectionZ)).count() == 0,
                "neighbor chunk isolation");

        for (Entity expected : entities) {
            List<Entity> found = new ArrayList<>();
            storage.getEntities(expected.getBoundingBox(), entity -> {
                found.add(entity);
                return AbortableIterationConsumer.Continuation.CONTINUE;
            });
            // Neighboring y=-1/0 and 255/256 may physically overlap. Compare
            // bounding boxes, not an incorrect expectation of one entity.
            List<Entity> physical = entities.stream().filter(e ->
                    e.getBoundingBox().intersects(expected.getBoundingBox())).toList();
            check(new HashSet<>(found).equals(new HashSet<>(physical)),
                    "AABB query matches true geometry at " + expected.getY());
        }

        Entity high = entities.get(6);
        long highKey = SectionPos.asLong(high.blockPosition());
        var highSection = storage.getSection(highKey);
        check(highSection != null && highSection.size() == 1, "high alias section contains only high entity");
        highSection.updateChunkStatus(Visibility.HIDDEN);
        List<Entity> hidden = new ArrayList<>();
        storage.getEntities(high.getBoundingBox(), entity -> {
            hidden.add(entity);
            return AbortableIterationConsumer.Continuation.CONTINUE;
        });
        check(!hidden.contains(high), "hidden section excluded from queries");
        highSection.updateChunkStatus(Visibility.TICKING);
        check(highSection.remove(high), "remove from high section");
        storage.remove(highKey);
        Entity low = entities.get(2);
        check(storage.getSection(SectionPos.asLong(low.blockPosition())).getEntities().anyMatch(e -> e == low),
                "high removal leaves y=0 entity intact");
        high.setPos(high.getX(), 1.125, high.getZ());
        storage.getOrCreateSection(SectionPos.asLong(high.blockPosition())).add(high);
        check(storage.getSection(SectionPos.asLong(low.blockPosition())).getEntities().anyMatch(e -> e == high),
                "manual section migration retains real entity");
        check(storage.getSection(highKey) == null, "old high section stays absent");
        check(storage.getAllChunksWithExistingSections().size() == 1
                && storage.getAllChunksWithExistingSections().contains(chunkKey), "single chunk key preserved");
    }

    private void check(boolean condition, String label) {
        assertions++;
        if (!condition) throw new IllegalStateException("Tall entity-section probe: " + label);
    }
}
