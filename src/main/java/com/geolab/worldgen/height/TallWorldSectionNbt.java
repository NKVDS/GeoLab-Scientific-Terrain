package com.geolab.worldgen.height;

import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;

/** The pinned 26.2 chunk serializer narrows section Y to an NBT byte. */
public final class TallWorldSectionNbt {
    private TallWorldSectionNbt() {}

    public static boolean isCandidate(LevelHeightAccessor height) {
        TallWorldSpec spec = TallWorldSpec.scientificBareRock();
        return height.getMinY() == spec.minY() && height.getHeight() == spec.height();
    }

    public static int readY(LevelHeightAccessor height, CompoundTag section, int vanillaY) {
        if (!isCandidate(height)) return vanillaY;
        // Legacy byte sections keep their original interpretation. Newly
        // encoded out-of-byte sections must use an explicit 32-bit integer.
        if (section.getInt("Y").isEmpty()) return vanillaY;
        int sectionY = section.getIntOr("Y", vanillaY);
        TallWorldSpec spec = TallWorldSpec.scientificBareRock();
        if (!TallWorldSectionBounds.containsLightSectionY(spec, sectionY)) {
            throw new IllegalStateException("Tall-world section Y outside light halo: " + sectionY);
        }
        return sectionY;
    }

    public static void widen(SerializableChunkData data, CompoundTag tag) {
        TallWorldSpec spec = TallWorldSpec.scientificBareRock();
        if (data.minSectionY() != TallWorldSectionBounds.firstSectionY(spec)) return;
        List<SerializableChunkData.SectionData> source = data.sectionData();
        ListTag sections = tag.getListOrEmpty("sections");
        int persisted = 0;
        for (SerializableChunkData.SectionData section : source) {
            if (section.chunkSection() == null && section.blockLight() == null && section.skyLight() == null) continue;
            if (persisted >= sections.size()) throw new IllegalStateException("Missing serialized section at " + section.y());
            CompoundTag entry = sections.getCompound(persisted).orElseThrow();
            if (entry.getByteOr("Y", (byte) 0) != (byte) section.y()) {
                throw new IllegalStateException("Section serialization order changed at " + section.y());
            }
            if (!TallWorldSectionBounds.containsLightSectionY(spec, section.y())) {
                throw new IllegalStateException("Tall-world section Y outside light halo: " + section.y());
            }
            if (section.y() < Byte.MIN_VALUE || section.y() > Byte.MAX_VALUE) entry.putInt("Y", section.y());
            persisted++;
        }
        if (persisted != sections.size()) throw new IllegalStateException("Unexpected serialized sections: " + sections.size());
    }
}
