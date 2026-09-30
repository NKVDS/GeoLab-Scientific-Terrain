package com.geolab.worldgen.height;

/** Section-coordinate arithmetic kept separate from Minecraft's packed block key. */
public final class TallWorldSectionBounds {
    private TallWorldSectionBounds() {
    }

    public static int sectionY(int blockY) {
        return Math.floorDiv(blockY, 16);
    }

    public static int firstSectionY(TallWorldSpec spec) {
        return sectionY(spec.minY());
    }

    public static int lastSectionY(TallWorldSpec spec) {
        return sectionY(spec.maxBlockY());
    }

    public static int sectionCount(TallWorldSpec spec) {
        return lastSectionY(spec) - firstSectionY(spec) + 1;
    }

    public static boolean containsSectionY(TallWorldSpec spec, int sectionY) {
        return sectionY >= firstSectionY(spec) && sectionY <= lastSectionY(spec);
    }

    /** Minecraft LevelLightEngine keeps one light-only section outside each build boundary. */
    public static int firstLightSectionY(TallWorldSpec spec) {
        return firstSectionY(spec) - 1;
    }

    public static int lastLightSectionY(TallWorldSpec spec) {
        return lastSectionY(spec) + 1;
    }

    public static int lightSectionCount(TallWorldSpec spec) {
        return sectionCount(spec) + 2;
    }

    public static boolean containsLightSectionY(TallWorldSpec spec, int sectionY) {
        return sectionY >= firstLightSectionY(spec) && sectionY <= lastLightSectionY(spec);
    }
}
