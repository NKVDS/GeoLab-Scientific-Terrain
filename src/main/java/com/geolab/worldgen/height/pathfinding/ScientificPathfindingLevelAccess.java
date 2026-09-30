package com.geolab.worldgen.height.pathfinding;

import net.minecraft.world.level.Level;

/** Exposes PathNavigationRegion's owning level to the scoped cache adapter. */
public interface ScientificPathfindingLevelAccess {
    Level geolab$pathfindingLevel();
}
