package com.geolab.worldgen.height.lighting;

import net.minecraft.world.level.ChunkPos;

public interface ScientificSkyLightRuntime {
    boolean geolab$propagateScientificSkySources(ChunkPos pos);
    boolean geolab$setScientificSkyEnabled(ChunkPos pos, boolean enable);
}
