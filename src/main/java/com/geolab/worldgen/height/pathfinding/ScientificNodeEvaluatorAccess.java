package com.geolab.worldgen.height.pathfinding;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.pathfinder.PathfindingContext;

/** Safely exposes the two base-class fields to Walk/Swim/Fly mixins. */
public interface ScientificNodeEvaluatorAccess {
    PathfindingContext geolab$pathfindingContext();
    Mob geolab$pathfindingMob();
    void geolab$setPathfindingContext(PathfindingContext context);
    void geolab$setPathfindingMob(Mob mob);
}
