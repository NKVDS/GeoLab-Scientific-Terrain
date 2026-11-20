package com.geolab.worldgen.v5;

import com.geolab.GeoLabRockBlocks;
import com.geolab.worldgen.geology.ScientificDepositType;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.Objects;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;

/** Detached S31/F37 material layer for one fully supported 16 by 16 metre footprint. */
public final class S2RetreatCoverChunk {
    private final int[] bed = new int[256], regolith = new int[256], till = new int[256];

    public S2RetreatCoverChunk(S2DeglaciatedGround ground, double weatheringYears, int chunkX, int chunkZ) {
        var domain = Objects.requireNonNull(ground).domain();
        int size = domain.cellSizeMetres();
        long minX = (long) chunkX * 16, minZ = (long) chunkZ * 16;
        if (minX < domain.minGridX() * size || minX + 16 > (domain.minGridX() + domain.width()) * size
                || minZ < domain.minGridZ() * size || minZ + 16 > (domain.minGridZ() + domain.depth()) * size)
            throw new IllegalArgumentException("Whole native footprint must belong to the completed glacier domain");
        for (int z = 0; z < 16; z++) {
            PlanningCancellation.checkpoint();
            for (int x = 0; x < 16; x++) {
                int i = z * 16 + x;
                var column = ground.weatheredMetreColumn((int) minX + x, (int) minZ + z, weatheringYears);
                bed[i] = (int) Math.round(column.bedrockY());
                regolith[i] = (int) Math.round(column.regolithTopY());
                till[i] = (int) Math.round(column.groundY());
            }
        }
    }

    /** Air denotes space outside this cover layer, including underlying bedrock owned by the host. */
    public LevelChunkSection realizeSection(int sectionY, PalettedContainerFactory factory) {
        long low = (long) sectionY * 16;
        if (low < TallWorldSpec.MIN_Y || low + 15 > TallWorldSpec.MAX_BLOCK_Y)
            throw new IllegalArgumentException("Native section outside the scientific world height");
        int baseY = (int) low;
        PlanningCancellation.checkpoint();
        var section = new LevelChunkSection(Objects.requireNonNull(factory));
        var weathered = GeoLabRockBlocks.depositBlock(ScientificDepositType.WEATHERED_REGOLITH).defaultBlockState();
        var diamicton = GeoLabRockBlocks.depositBlock(ScientificDepositType.GLACIAL_TILL).defaultBlockState();
        section.acquire();
        try {
            for (int i = 0; i < 256; i++) {
                if (i % 16 == 0) PlanningCancellation.checkpoint();
                int first = Math.max(0, bed[i] + 1 - baseY);
                int last = Math.min(15, till[i] - baseY);
                for (int y = first; y <= last; y++)
                    section.setBlockState(i % 16, y, i / 16, baseY + y <= regolith[i] ? weathered : diamicton, false);
            }
        } finally {
            section.release();
        }
        return section;
    }
}
