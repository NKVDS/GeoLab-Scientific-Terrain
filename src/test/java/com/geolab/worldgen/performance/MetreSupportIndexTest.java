package com.geolab.worldgen.performance;

import com.geolab.worldgen.metre.StagedMetrePatch;
import java.util.List;

/** Plain-main regression for exact finite-support lookup, including negative coordinates. */
public final class MetreSupportIndexTest {
    private static int assertions;

    public static void main(String[] args) {
        var supports = List.of(
                new StagedMetrePatch.Bounds(-2_000_000_000, -7, 32, 4),
                new StagedMetrePatch.Bounds(-31, 10, 8, 8),
                new StagedMetrePatch.Bounds(100, -200, 4, 6));
        var index = new MetreSupportIndex(supports);
        check(index.size() == supports.size(), "all finite supports are indexed");
        check(index.find(-2_000_000_000, -7) == 0, "large negative lower bound hit");
        check(index.find(-1_999_999_969, -4) == 0, "large negative upper edge is inclusive inside");
        check(index.find(-1_999_999_968, -4) == -1, "large negative right edge is exclusive");
        check(index.find(-31, 10) == 1, "negative support hit");
        check(index.find(-23, 17) == -1, "negative support right and bottom edges are exclusive");
        check(index.find(100, -200) == 2, "positive support hit");
        check(index.find(104, -200) == -1, "positive support right edge is exclusive");
        check(index.find(0, 0) == -1, "outside all supports returns no ordinal");

        var reordered = new MetreSupportIndex(List.of(supports.get(2), supports.get(0), supports.get(1)));
        check(reordered.find(100, -200) == 0, "ordinal follows input binding order after sorting");
        check(reordered.find(-2_000_000_000, -7) == 1, "reordered large support remains exact");
        System.out.println("METRE_SUPPORT_INDEX_OK assertions=" + assertions);
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
}
