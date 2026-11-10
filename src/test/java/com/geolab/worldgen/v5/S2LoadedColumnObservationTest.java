package com.geolab.worldgen.v5;

import java.util.HashSet;

public final class S2LoadedColumnObservationTest {
    public static void main(String[] args) {
        var visited = new HashSet<Integer>();
        var result = S2LoadedColumnObservation.read(-64, 319, y -> {
            check(visited.add(y), "duplicate read");
            check(y >= -64 && y <= 319, "read outside loaded support");
            if (y <= 97) return block(S2LoadedColumnObservation.Material.STONE, 0);
            if (y == 98) return block(S2LoadedColumnObservation.Material.GRAVEL, 0);
            if (y == 99) return block(S2LoadedColumnObservation.Material.SNOW_BLOCK, 0);
            if (y == 100) return block(S2LoadedColumnObservation.Material.SNOW_LAYER, 3);
            return block(S2LoadedColumnObservation.Material.AIR, 0);
        });
        check(visited.size() == 384 && result.sampledBlocks() == 384, "bounded native reads");
        check(result.topY().orElseThrow() == 100, "actual snow top");
        check(result.stoneBlocks() == 162 && result.gravelBlocks() == 1, "actual materials");
        check(result.snowBlocks() == 1 && result.snowLayerEighths() == 3 && result.snowMetres() == 1.375, "snow units");
        var modified = S2LoadedColumnObservation.read(0, 4, y -> y == 4
                ? block(S2LoadedColumnObservation.Material.OTHER, 0)
                : block(S2LoadedColumnObservation.Material.AIR, 0));
        check(modified.topY().orElseThrow() == 4 && modified.otherBlocks() == 1, "player edits remain observations");
        var empty = S2LoadedColumnObservation.read(-1, 1, y -> block(S2LoadedColumnObservation.Material.AIR, 0));
        check(empty.topY().isEmpty() && empty.snowMetres() == 0, "empty column");
        try {
            S2LoadedColumnObservation.read(0, 8192, y -> { throw new AssertionError("invalid bounds read"); });
            throw new AssertionError("oversized observation accepted");
        } catch (IllegalArgumentException expected) { }
        try {
            block(S2LoadedColumnObservation.Material.SNOW_LAYER, 0);
            throw new AssertionError("invalid snow layer accepted");
        } catch (IllegalArgumentException expected) { }
        System.out.println("S2LoadedColumnObservationTest passed: bounded reads, material inventory, snow units, edits and rejection");
    }
    private static S2LoadedColumnObservation.Block block(S2LoadedColumnObservation.Material material, int layers) {
        return new S2LoadedColumnObservation.Block(material, layers, material.name());
    }
    private static void check(boolean condition, String detail) {
        if (!condition) throw new AssertionError(detail);
    }
}
