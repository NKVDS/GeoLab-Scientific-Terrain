package com.geolab.worldgen.v6.carrier;

/** Bounds integrated-server tickets where the client and the 8192-block world share a heap. */
public final class V6RuntimeChunkBudget {
    public static final int DEFAULT_INTEGRATED_DISTANCE = 16;

    private V6RuntimeChunkBudget() {}

    public static int defaultMaximum(long maximumHeapBytes) {
        long gib = 1024L * 1024L * 1024L;
        if (maximumHeapBytes <= 4L * gib) return 8;
        if (maximumHeapBytes <= 6L * gib) return 10;
        if (maximumHeapBytes <= 10L * gib) return 12;
        return DEFAULT_INTEGRATED_DISTANCE;
    }

    public static int configuredMaximum(int configuredDistance) {
        return Math.clamp(configuredDistance, 2, 32);
    }

    public static int effectiveDistance(int requestedDistance, int configuredDistance) {
        return Math.min(requestedDistance, configuredMaximum(configuredDistance));
    }
}
