package com.geolab.mixin;

import com.geolab.worldgen.height.lighting.ScientificSkyDataLayerAccess;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Expose the pinned map's own metadata without mixing visible and updating epochs. */
@Mixin(targets = "net.minecraft.world.level.lighting.SkyLightSectionStorage$SkyDataLayerStorageMap")
abstract class ScientificSkyDataLayerMetadataMixin implements ScientificSkyDataLayerAccess {
    @Shadow @Final private Long2IntOpenHashMap topSections;
    @Shadow private int currentLowestY;

    @Override public int geolab$topSection(long zeroNode) { return topSections.get(zeroNode); }
    @Override public int geolab$lowestSection() { return currentLowestY; }
}
