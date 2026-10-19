package com.geolab.mixin;

import com.geolab.worldgen.height.lighting.ScientificSkyLightStorage;
import com.geolab.worldgen.height.lighting.ScientificSkyLightSectionAccess;
import com.geolab.worldgen.height.lighting.ScientificSkyDataLayerAccess;
import com.geolab.worldgen.height.lighting.TallBlockLightNodes;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import net.minecraft.world.level.lighting.DataLayerStorageMap;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.level.lighting.SkyLightSectionStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Sky storage counterpart; it deliberately does not use BlockPos.asLong for block addressing. */
@Mixin(LayerLightSectionStorage.class)
public abstract class ScientificSkyLightStorageMixin implements ScientificSkyLightStorage {
    @Shadow @Final protected LongSet sectionsAffectedByLightUpdates;
    @Shadow protected volatile boolean hasInconsistencies;
    @Shadow protected volatile DataLayerStorageMap<?> visibleSectionData;
    @Shadow protected abstract DataLayer getDataLayer(long sectionNode, boolean updating);
    @Shadow protected abstract DataLayer getDataLayer(DataLayerStorageMap<?> sections, long sectionNode);
    @Shadow protected abstract DataLayer getDataLayerToWrite(long sectionNode);
    @Shadow protected abstract boolean lightOnInSection(long sectionNode);
    @Shadow protected abstract void setLightEnabled(long zeroNode, boolean enable);
    @Shadow protected abstract void markNewInconsistencies(LightEngine<?, ?> engine);
    @Shadow protected abstract void swapSectionMap();

    @Override public boolean geolab$storesSky(TallBlockLightNodes.Node node) {
        return getDataLayer(node.sectionLong(), true) != null;
    }

    @Override public boolean geolab$lightOnSky(TallBlockLightNodes.Node node) {
        return lightOnInSection(node.sectionLong());
    }

    @Override public int geolab$storedSky(TallBlockLightNodes.Node node) {
        DataLayer layer = getDataLayer(node.sectionLong(), true);
        return layer == null ? 0 : layer.get(node.localX(), node.localY(), node.localZ());
    }

    @Override public int geolab$visibleSky(TallBlockLightNodes.Node node, int maxY) {
        DataLayerStorageMap<?> visible = visibleSectionData;
        ScientificSkyDataLayerAccess metadata = (ScientificSkyDataLayerAccess) visible;
        int topSection = metadata.geolab$topSection(SectionPos.getZeroNode(node.sectionLong()));
        // Native visible reads return full sky above the column's stored data.
        // Scanning to the world ceiling here multiplies each air read by tall-world height.
        if (topSection == metadata.geolab$lowestSection() || (node.y() >> 4) >= topSection)
            return 15;
        DataLayer layer = getDataLayer(visible, node.sectionLong());
        if (layer != null) return layer.get(node.localX(), node.localY(), node.localZ());
        /* SkyLightSectionStorage.getLightValue uses BlockPos.getFlatIndex when
           the current layer is absent: the next materialized layer is sampled
           at the same X/Z with localY=0, not this node's local Y. */
        for (int sectionY = (node.y() >> 4) + 1; sectionY < topSection; sectionY++) {
            layer = getDataLayer(visible, SectionPos.asLong(node.x() >> 4, sectionY, node.z() >> 4));
            if (layer != null) return layer.get(node.localX(), 0, node.localZ());
        }
        // Visible (non-updating) native sky reads are full sky above the top,
        // irrespective of the light-enabled bit.
        return 15;
    }

    @Override public void geolab$setSky(TallBlockLightNodes.Node node, int level) {
        DataLayer existing = getDataLayer(node.sectionLong(), true);
        // Equal writes need neither copy-on-write nor an expanded nibble array.
        if (existing == null || existing.get(node.localX(), node.localY(), node.localZ()) == level) return;
        DataLayer layer = getDataLayerToWrite(node.sectionLong());
        if (layer == null) return;
        layer.set(node.localX(), node.localY(), node.localZ(), level);
        int sx = node.x() >> 4, sy = node.y() >> 4, sz = node.z() >> 4;
        int dx = node.localX() == 0 ? -1 : node.localX() == 15 ? 1 : 0;
        int dy = node.localY() == 0 ? -1 : node.localY() == 15 ? 1 : 0;
        int dz = node.localZ() == 0 ? -1 : node.localZ() == 15 ? 1 : 0;
        for (int x = 0; x <= (dx == 0 ? 0 : 1); x++)
            for (int y = 0; y <= (dy == 0 ? 0 : 1); y++)
                for (int z = 0; z <= (dz == 0 ? 0 : 1); z++)
                    sectionsAffectedByLightUpdates.add(SectionPos.asLong(sx + x * dx, sy + y * dy, sz + z * dz));
    }

    @Override public void geolab$enableSky(TallBlockLightNodes.Node node, boolean enable) {
        setLightEnabled(SectionPos.getZeroNode(node.x() >> 4, node.z() >> 4), enable);
    }

    @Override public int geolab$bottomSectionY() {
        return ((ScientificSkyLightSectionAccess) this).geolab$skyBottomSection();
    }
    @Override public int geolab$topSectionY(TallBlockLightNodes.Node node) {
        return ((ScientificSkyLightSectionAccess) this).geolab$skyTopSection(
                SectionPos.getZeroNode(node.x() >> 4, node.z() >> 4));
    }
    @Override public boolean geolab$hasLightDataAtOrBelow(int sectionY) {
        return ((ScientificSkyLightSectionAccess) this).geolab$skyHasDataAtOrBelow(sectionY);
    }
    @Override public boolean geolab$isAboveData(long sectionNode) {
        return ((ScientificSkyLightSectionAccess) this).geolab$skyAboveData(sectionNode);
    }
    @Override public void geolab$fillSkyIfEmpty(long sectionNode) {
        DataLayer existing = getDataLayer(sectionNode, true);
        if (existing != null && existing.isEmpty()) geolab$fillSkySourceSection(sectionNode);
    }

    @Override public boolean geolab$fillSkySourceSection(long sectionNode) {
        DataLayer existing = getDataLayer(sectionNode, true);
        if (existing == null) return false;
        if (existing.isDefinitelyFilledWith(15)) return true;
        DataLayer layer = getDataLayerToWrite(sectionNode);
        if (layer == null) return false;
        layer.fill(15);
        int sx = SectionPos.x(sectionNode), sy = SectionPos.y(sectionNode), sz = SectionPos.z(sectionNode);
        for (int dx = -1; dx <= 1; dx++)
            for (int dy = -1; dy <= 1; dy++)
                for (int dz = -1; dz <= 1; dz++)
                    sectionsAffectedByLightUpdates.add(SectionPos.asLong(sx + dx, sy + dy, sz + dz));
        return true;
    }
    @Override public void geolab$flushSky(LightEngine<?, ?> engine) {
        markNewInconsistencies(engine);
        swapSectionMap();
    }

    @Override public boolean geolab$inconsistentSky() { return hasInconsistencies; }
}
