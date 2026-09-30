package com.geolab.worldgen.height.lighting;

/** Metadata declared by SkyLightSectionStorage, rather than its base storage. */
public interface ScientificSkyLightSectionAccess {
    int geolab$skyBottomSection();
    int geolab$skyTopSection(long zeroNode);
    boolean geolab$skyHasDataAtOrBelow(int sectionY);
    boolean geolab$skyAboveData(long sectionNode);
}
