package com.geolab.worldgen.height;

/** Arithmetic only. The Minecraft probe independently checks the engine's halo policy. */
public final class TallWorldSectionBoundsTest {
    public static void main(String[] args) {
        TallWorldSpec spec = TallWorldSpec.scientificBareRock();
        check(TallWorldSectionBounds.firstSectionY(spec) == -128, "first block section");
        check(TallWorldSectionBounds.lastSectionY(spec) == 383, "last block section");
        check(TallWorldSectionBounds.sectionCount(spec) == 512, "block section count");
        check(TallWorldSectionBounds.firstLightSectionY(spec) == -129, "lower light halo");
        check(TallWorldSectionBounds.lastLightSectionY(spec) == 384, "upper light halo");
        check(TallWorldSectionBounds.lightSectionCount(spec) == 514, "light section count");
        for (int y : new int[] {-129, 384}) {
            check(!TallWorldSectionBounds.containsSectionY(spec, y), "halo must not allow building");
            check(TallWorldSectionBounds.containsLightSectionY(spec, y), "halo must retain light");
        }
        check(!TallWorldSectionBounds.containsLightSectionY(spec, -130), "below light halo");
        check(!TallWorldSectionBounds.containsLightSectionY(spec, 385), "above light halo");
        check(TallWorldSectionBounds.sectionY(-1) == -1, "negative block must floor rather than truncate");
        check(TallWorldSectionBounds.sectionY(-2048) == -128, "minimum block section");
        check(TallWorldSectionBounds.sectionY(6143) == 383, "maximum block section");
        System.out.println("TALL_WORLD_SECTION_BOUNDS_OK assertions=15 blocks=512 lightRows=514");
    }

    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
}
