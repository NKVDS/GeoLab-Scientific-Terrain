package com.geolab.worldgen.performance;

import com.geolab.worldgen.metre.StagedMetrePatch;

/**
 * Immutable spatial index for the finite metre supports selected by one
 * publication.  Supports are disjoint, so a lookup returns at most one
 * ordinal.  The index keeps only one small sorted array and performs no
 * allocation on the hot column lookup path.
 *
 * <p>This is intentionally an interval index rather than a cell map: a
 * selected support can be very large and expanding it into one entry per
 * chunk would turn a bounded publication into an unbounded cache.  Sorting by
 * X lets the common case reject the whole index with one binary search while
 * retaining exact negative-coordinate and long-endpoint arithmetic.</p>
 */
public final class MetreSupportIndex {
    private record Entry(int ordinal, int minX, int minZ, long maxXExclusive, long maxZExclusive) {
        boolean contains(int x, int z) {
            return (long) x >= minX && (long) x < maxXExclusive
                    && (long) z >= minZ && (long) z < maxZExclusive;
        }
    }

    private final Entry[] entries;
    private final int[] minXs;

    public MetreSupportIndex(Iterable<StagedMetrePatch.Bounds> supports) {
        if (supports == null) throw new IllegalArgumentException("Missing metre supports");
        var copy = new java.util.ArrayList<Entry>();
        int ordinal = 0;
        for (var support : supports) {
            if (support == null) throw new IllegalArgumentException("Null metre support");
            copy.add(new Entry(ordinal++, support.minX(), support.minZ(),
                    (long) support.minX() + support.width(),
                    (long) support.minZ() + support.depth()));
        }
        if (copy.isEmpty()) throw new IllegalArgumentException("Missing metre supports");
        copy.sort(java.util.Comparator.comparingInt(Entry::minX).thenComparingInt(Entry::minZ)
                .thenComparingInt(Entry::ordinal));
        entries = copy.toArray(Entry[]::new);
        minXs = new int[entries.length];
        for (int i = 0; i < entries.length; i++) minXs[i] = entries[i].minX();
    }

    /** Returns the original support ordinal, or {@code -1} outside support. */
    public int find(int x, int z) {
        int upper = upperBound(minXs, x);
        for (int i = upper - 1; i >= 0; i--) {
            Entry entry = entries[i];
            if (entry.contains(x, z)) return entry.ordinal();
        }
        return -1;
    }

    public int size() { return entries.length; }

    private static int upperBound(int[] values, int needle) {
        int low = 0, high = values.length;
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (values[mid] <= needle) low = mid + 1;
            else high = mid;
        }
        return low;
    }
}
