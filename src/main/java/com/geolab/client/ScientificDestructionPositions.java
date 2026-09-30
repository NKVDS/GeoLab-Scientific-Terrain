package com.geolab.client;

import net.minecraft.core.BlockPos;

/** The only decoder for scientific destruction-map handles; not a wire format. */
public interface ScientificDestructionPositions {
    long geolab$destructionKey(BlockPos position);
    BlockPos geolab$destructionPosition(long key);
}
