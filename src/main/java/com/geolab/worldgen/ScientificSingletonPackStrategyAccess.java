package com.geolab.worldgen;

import net.minecraft.world.level.chunk.Configuration;

/** Read the requested strategy's real disk configuration without relaxing access. */
public interface ScientificSingletonPackStrategyAccess {
    Configuration geolab$singletonPackConfiguration(int paletteSize);
}
