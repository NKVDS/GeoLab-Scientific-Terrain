package com.geolab.mixin;

import com.geolab.worldgen.height.lighting.ScientificSkyLightSectionAccess;
import net.minecraft.world.level.lighting.SkyLightSectionStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Shadow only members declared on this exact pinned target. */
@Mixin(SkyLightSectionStorage.class)
abstract class ScientificSkyLightSectionMetadataMixin implements ScientificSkyLightSectionAccess {
    @Shadow protected abstract int getBottomSectionY();
    @Shadow protected abstract int getTopSectionY(long zeroNode);
    @Shadow protected abstract boolean hasLightDataAtOrBelow(int sectionY);
    @Shadow protected abstract boolean isAboveData(long sectionNode);
    @Override public int geolab$skyBottomSection() { return getBottomSectionY(); }
    @Override public int geolab$skyTopSection(long zeroNode) { return getTopSectionY(zeroNode); }
    @Override public boolean geolab$skyHasDataAtOrBelow(int sectionY) { return hasLightDataAtOrBelow(sectionY); }
    @Override public boolean geolab$skyAboveData(long sectionNode) { return isAboveData(sectionNode); }
}
