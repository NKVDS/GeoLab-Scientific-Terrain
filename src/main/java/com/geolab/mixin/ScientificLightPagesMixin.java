package com.geolab.mixin;

import com.geolab.worldgen.height.lighting.ScientificLightPages;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.DataLayerStorageMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Keep the native two-entry cache, invalidation and nibble-array copy semantics. */
@Mixin(DataLayerStorageMap.class)
abstract class ScientificLightPagesMixin implements ScientificLightPages.Access {
    @Unique private ScientificLightPages geolab$pages;

    @Override public ScientificLightPages geolab$lightPages() { return geolab$pages; }

    @Override public void geolab$attachLightPages(ScientificLightPages pages) {
        if (geolab$pages != null) throw new IllegalStateException("Light index already attached");
        geolab$pages = pages;
    }

    @Redirect(method = {"getLayer", "copyDataLayer"}, at = @At(value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/longs/Long2ObjectOpenHashMap;get(J)Ljava/lang/Object;", remap = false),
            require = 2, allow = 2)
    private Object geolab$get(Long2ObjectOpenHashMap<DataLayer> map, long node) {
        return geolab$pages == null ? map.get(node) : geolab$pages.get(node);
    }

    @Redirect(method = {"setLayer", "copyDataLayer"}, at = @At(value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/longs/Long2ObjectOpenHashMap;put(JLjava/lang/Object;)Ljava/lang/Object;", remap = false),
            require = 2, allow = 2)
    private Object geolab$put(Long2ObjectOpenHashMap<DataLayer> map, long node, Object value) {
        return geolab$pages == null ? map.put(node, (DataLayer) value) : geolab$pages.put(node, (DataLayer) value);
    }

    @Redirect(method = "removeLayer", at = @At(value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/longs/Long2ObjectOpenHashMap;remove(J)Ljava/lang/Object;", remap = false))
    private Object geolab$remove(Long2ObjectOpenHashMap<DataLayer> map, long node) {
        return geolab$pages == null ? map.remove(node) : geolab$pages.put(node, null);
    }

    @Redirect(method = "hasLayer", at = @At(value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/longs/Long2ObjectOpenHashMap;containsKey(J)Z", remap = false))
    private boolean geolab$contains(Long2ObjectOpenHashMap<DataLayer> map, long node) {
        return geolab$pages == null ? map.containsKey(node) : geolab$pages.get(node) != null;
    }
}
