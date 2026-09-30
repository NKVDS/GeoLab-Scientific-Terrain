package com.geolab.mixin;

import com.geolab.worldgen.height.pathfinding.ScientificPathfindingLevelAccess;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.PathNavigationRegion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;

/** Carries exact dimension identity through the temporary pathfinding view. */
@Mixin(PathNavigationRegion.class)
abstract class ScientificPathNavigationRegionMixin implements ScientificPathfindingLevelAccess {
    @Shadow @Final protected Level level;

    @Override
    public Level geolab$pathfindingLevel() {
        return level;
    }
}
