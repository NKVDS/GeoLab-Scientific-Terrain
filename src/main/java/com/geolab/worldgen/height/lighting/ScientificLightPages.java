package com.geolab.worldgen.height.lighting;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.world.level.chunk.DataLayer;

/**
 * Single-writer section index. SectionPos packs Y into the low bits, so a column
 * of 512 sections normally uses eight pages. DataLayer itself keeps native COW.
 */
public final class ScientificLightPages {
    private static final int SHIFT = 6;
    private static final int SIZE = 1 << SHIFT;
    private static final int MASK = SIZE - 1;

    private final Long2ObjectOpenHashMap<Page> pages;
    private Object owner = new Object();

    public ScientificLightPages() {
        this(new Long2ObjectOpenHashMap<>());
    }

    private ScientificLightPages(Long2ObjectOpenHashMap<Page> pages) {
        this.pages = pages;
    }

    public ScientificLightPages copy() {
        // Neither the writer nor the new snapshot may mutate the shared pages.
        owner = new Object();
        return new ScientificLightPages(pages.clone());
    }

    public DataLayer get(long section) {
        Page page = pages.get(section >> SHIFT);
        return page == null ? null : page.layers[(int) section & MASK];
    }

    public DataLayer put(long section, DataLayer layer) {
        long key = section >> SHIFT;
        int offset = (int) section & MASK;
        Page page = pages.get(key);
        DataLayer old = page == null ? null : page.layers[offset];
        if (layer == old) return old;
        if (layer == null && page.count == 1) {
            pages.remove(key);
            return old;
        }
        if (page == null || page.owner != owner) {
            page = new Page(owner, page);
            pages.put(key, page);
        }
        page.layers[offset] = layer;
        if (old == null) page.count++;
        if (layer == null) page.count--;
        return old;
    }

    int pageCount() {
        return pages.size();
    }

    private static final class Page {
        final Object owner;
        final DataLayer[] layers;
        int count;

        Page(Object owner, Page source) {
            this.owner = owner;
            layers = source == null ? new DataLayer[SIZE] : source.layers.clone();
            count = source == null ? 0 : source.count;
        }
    }

    public interface Access {
        ScientificLightPages geolab$lightPages();
        void geolab$attachLightPages(ScientificLightPages pages);
    }
}
