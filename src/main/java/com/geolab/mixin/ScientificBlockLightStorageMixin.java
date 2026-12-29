package com.geolab.mixin;

import com.geolab.worldgen.height.lighting.ScientificBlockLightPipeline;
import com.geolab.worldgen.height.lighting.ScientificBlockLightStorage;
import com.geolab.worldgen.height.lighting.ScientificLightPages;
import com.geolab.worldgen.height.lighting.TallBlockLightNodes;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.BlockLightSectionStorage;
import net.minecraft.world.level.lighting.DataLayerStorageMap;
import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.level.lighting.SkyLightSectionStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Mirrors LayerLightSectionStorage's copy-on-write semantics, but never packs a block position. */
@Mixin(LayerLightSectionStorage.class)
public abstract class ScientificBlockLightStorageMixin implements ScientificBlockLightStorage {
    @Shadow @Final protected LongSet sectionsAffectedByLightUpdates;
    @Shadow protected volatile boolean hasInconsistencies;
    @Shadow protected abstract DataLayer getDataLayer(long sectionNode, boolean updating);
    @Shadow protected abstract DataLayer getDataLayerToWrite(long sectionNode);
    @Shadow protected abstract boolean lightOnInSection(long sectionNode);
    @Shadow protected abstract void markNewInconsistencies(LightEngine<?, ?> engine);
    @Shadow protected abstract void swapSectionMap();

    @Inject(method = "<init>", at = @At("RETURN"))
    private void geolab$pageTallLight(LightLayer layer, LightChunkGetter source, DataLayerStorageMap<?> initial,
                                      CallbackInfo ci) {
        Class<?> storage = ((Object) this).getClass();
        if ((storage == BlockLightSectionStorage.class || storage == SkyLightSectionStorage.class)
                && ScientificBlockLightPipeline.scientific(source)) {
            ((ScientificLightPages.Access) initial).geolab$attachLightPages(new ScientificLightPages());
        }
    }

    @Override public boolean geolab$stores(TallBlockLightNodes.Node node) {
        return getDataLayer(node.sectionLong(), true) != null;
    }

    @Override public boolean geolab$lightOn(TallBlockLightNodes.Node node) {
        return lightOnInSection(node.sectionLong());
    }

    @Override public int geolab$stored(TallBlockLightNodes.Node node) {
        DataLayer layer = getDataLayer(node.sectionLong(), true);
        if (layer == null) throw new IllegalStateException("Scientific block light section disappeared: " + node);
        return layer.get(node.localX(), node.localY(), node.localZ());
    }

    @Override public int geolab$visible(TallBlockLightNodes.Node node) {
        DataLayer layer = getDataLayer(node.sectionLong(), false);
        return layer == null ? 0 : layer.get(node.localX(), node.localY(), node.localZ());
    }

    @Override public void geolab$set(TallBlockLightNodes.Node node, int level) {
        DataLayer layer = getDataLayerToWrite(node.sectionLong());
        if (layer == null) throw new IllegalStateException("Scientific block light section disappeared: " + node);
        layer.set(node.localX(), node.localY(), node.localZ(), level);
        // Equivalent to SectionPos.aroundAndAtBlockPos, using full X/Y/Z before packing sections.
        int sx = node.x() >> 4, sy = node.y() >> 4, sz = node.z() >> 4;
        int dx = (node.localX() == 0 ? -1 : node.localX() == 15 ? 1 : 0);
        int dy = (node.localY() == 0 ? -1 : node.localY() == 15 ? 1 : 0);
        int dz = (node.localZ() == 0 ? -1 : node.localZ() == 15 ? 1 : 0);
        for (int x = 0; x <= (dx == 0 ? 0 : 1); x++)
            for (int y = 0; y <= (dy == 0 ? 0 : 1); y++)
                for (int z = 0; z <= (dz == 0 ? 0 : 1); z++)
                    sectionsAffectedByLightUpdates.add(SectionPos.asLong(sx + x * dx, sy + y * dy, sz + z * dz));
    }

    @Override public boolean geolab$inconsistent() { return hasInconsistencies; }

    @Override public void geolab$flush(LightEngine<?, ?> engine) {
        markNewInconsistencies(engine);
        swapSectionMap();
    }
}
