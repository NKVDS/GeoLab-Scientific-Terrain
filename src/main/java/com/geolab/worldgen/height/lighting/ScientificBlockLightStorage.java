package com.geolab.worldgen.height.lighting;

import net.minecraft.world.level.lighting.LightEngine;

/** Lossless section/local block addressing supplied by the section-storage mixin. */
public interface ScientificBlockLightStorage {
    boolean geolab$stores(TallBlockLightNodes.Node node);
    boolean geolab$lightOn(TallBlockLightNodes.Node node);
    int geolab$stored(TallBlockLightNodes.Node node);
    int geolab$visible(TallBlockLightNodes.Node node);
    void geolab$set(TallBlockLightNodes.Node node, int level);
    boolean geolab$inconsistent();
    void geolab$flush(LightEngine<?, ?> engine);
}
