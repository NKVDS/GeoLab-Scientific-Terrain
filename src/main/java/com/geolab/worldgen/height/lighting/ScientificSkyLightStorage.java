package com.geolab.worldgen.height.lighting;

import net.minecraft.world.level.lighting.LightEngine;

/** Lossless section/local addressing for the scientific sky-light engine. */
public interface ScientificSkyLightStorage {
    boolean geolab$storesSky(TallBlockLightNodes.Node node);
    boolean geolab$lightOnSky(TallBlockLightNodes.Node node);
    int geolab$storedSky(TallBlockLightNodes.Node node);
    int geolab$visibleSky(TallBlockLightNodes.Node node, int maxY);
    void geolab$setSky(TallBlockLightNodes.Node node, int level);
    void geolab$enableSky(TallBlockLightNodes.Node node, boolean enable);
    int geolab$bottomSectionY();
    int geolab$topSectionY(TallBlockLightNodes.Node node);
    boolean geolab$hasLightDataAtOrBelow(int sectionY);
    boolean geolab$isAboveData(long sectionNode);
    void geolab$fillSkyIfEmpty(long sectionNode);
    boolean geolab$fillSkySourceSection(long sectionNode);
    void geolab$flushSky(LightEngine<?, ?> engine);
    boolean geolab$inconsistentSky();
}
