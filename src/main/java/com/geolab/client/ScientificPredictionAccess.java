package com.geolab.client;

import net.minecraft.world.level.BlockGetter;

/** Binds a newly constructed prediction handler to exactly one client level. */
public interface ScientificPredictionAccess {
    void geolab$bindScientificLevel(BlockGetter level);
}
