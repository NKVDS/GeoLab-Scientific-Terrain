package com.geolab.worldgen.height.lighting;

import net.minecraft.world.level.ChunkPos;

/** Implemented only on the scientific BlockLightEngine instance by its base-engine mixin. */
public interface ScientificBlockLightRuntime {
    boolean geolab$propagateScientificSources(ChunkPos pos);
}
