package com.geolab.worldgen.v5;

import java.util.HexFormat;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Pure, seed-addressed S2 regional state aligned with regional climate elevation bands. */
public final class S2SeededAlpineRegion {
    public static final String VERSION = "s2-seeded-alpine-region-v1";
    public static final int REGION_SIZE = 256;
    public static final int DEFAULT_REGIONAL_MIN_Y = 976;
    public static final int DEFAULT_REGIONAL_MAX_Y = 3576;
    private static final int EDGE_SAMPLES = 5;

    public record RegionKey(int x, int z) {}
    public record Bounds(int minX, int minZ, int width, int depth) {}
    public record Boundary(long[] north, long[] south, long[] west, long[] east,
                           long watershed, long outlet, long material) {
        public Boundary { north = north.clone(); south = south.clone(); west = west.clone(); east = east.clone(); }
        @Override public long[] north() { return north.clone(); }
        @Override public long[] south() { return south.clone(); }
        @Override public long[] west() { return west.clone(); }
        @Override public long[] east() { return east.clone(); }
    }
    /** Eight-metre surface survey; ridge fields are a midpoint witness, not a ridge classification. */
    public record Skeleton(int peakX, int peakZ, int ridgeX, int ridgeZ,
                           int valleyX, int valleyZ, long peakElevation, long ridgeElevation,
                           long valleyElevation, long peakRelief, long ridgeRelief, long digest) {}
    public record Snapshot(long seed, RegionKey region, Bounds bounds, Boundary boundary,
                           Skeleton skeleton, String fingerprint) {}

    public static RegionKey regionAt(int x, int z) {
        return new RegionKey(Math.floorDiv(x, REGION_SIZE), Math.floorDiv(z, REGION_SIZE));
    }

    public static Bounds support(RegionKey key) {
        return new Bounds(Math.multiplyExact(key.x(), REGION_SIZE), Math.multiplyExact(key.z(), REGION_SIZE), REGION_SIZE, REGION_SIZE);
    }

    public static Snapshot prepare(long seed, RegionKey key) {
        return prepare(seed, key, () -> false);
    }

    public static Snapshot prepare(long seed, RegionKey key, BooleanSupplier cancelled) {
        return prepare(seed, key, DEFAULT_REGIONAL_MIN_Y, DEFAULT_REGIONAL_MAX_Y, cancelled);
    }

    public static Snapshot prepare(long seed, RegionKey key, int regionalMinY, int regionalMaxY, BooleanSupplier cancelled) {
        if (cancelled == null) throw new IllegalArgumentException("Missing cancellation supplier");
        Bounds b = support(key);
        Math.addExact(b.minX(), REGION_SIZE);
        Math.addExact(b.minZ(), REGION_SIZE);
        long[] n = new long[EDGE_SAMPLES], s = new long[EDGE_SAMPLES], w = new long[EDGE_SAMPLES], e = new long[EDGE_SAMPLES];
        for (int i = 0; i < EDGE_SAMPLES; i++) {
            if (cancelled.getAsBoolean()) throw new CancellationException("S2 region preparation cancelled");
            int x = b.minX() + i * (REGION_SIZE / (EDGE_SAMPLES - 1));
            int z = b.minZ() + i * (REGION_SIZE / (EDGE_SAMPLES - 1));
            n[i] = sampleHeight(seed, x, b.minZ(), regionalMinY, regionalMaxY);
            s[i] = sampleHeight(seed, x, b.minZ() + REGION_SIZE, regionalMinY, regionalMaxY);
            w[i] = sampleHeight(seed, b.minX(), z, regionalMinY, regionalMaxY);
            e[i] = sampleHeight(seed, b.minX() + REGION_SIZE, z, regionalMinY, regionalMaxY);
        }
        long watershed = hash(seed, b.minX() + 127, b.minZ() + 127, 0x5753484544L);
        long outlet = hash(seed, b.minX() + 128, b.minZ() + REGION_SIZE - 1, 0x4f55544c4554L);
        long material = hash(seed, b.minX() + 64, b.minZ() + 192, 0x4d41544cL) & 3L;
        // Summarize the actual published surface, never independently invented elevations.
        int peakX = b.minX(), peakZ = b.minZ(), valleyX = peakX, valleyZ = peakZ;
        long peakElevation = Long.MIN_VALUE, valleyElevation = Long.MAX_VALUE;
        long digest = hash(seed, key.x(), key.z(), 0x534b454cL);
        for (int dz = 0; dz < REGION_SIZE; dz += 8) {
            if (cancelled.getAsBoolean()) throw new CancellationException("S2 surface survey cancelled");
            for (int dx = 0; dx < REGION_SIZE; dx += 8) {
                int x = Math.addExact(b.minX(), dx), z = Math.addExact(b.minZ(), dz);
                int height = sampleHeight(seed, x, z, regionalMinY, regionalMaxY);
                digest = mix(digest ^ hash(height, x, z, 0x535552564559L));
                if (height > peakElevation) { peakElevation = height; peakX = x; peakZ = z; }
                if (height < valleyElevation) { valleyElevation = height; valleyX = x; valleyZ = z; }
            }
        }
        int ridgeX = Math.toIntExact(((long) peakX + valleyX) / 2);
        int ridgeZ = Math.toIntExact(((long) peakZ + valleyZ) / 2);
        long ridgeElevation = sampleHeight(seed, ridgeX, ridgeZ, regionalMinY, regionalMaxY);
        Boundary boundary = new Boundary(n, s, w, e, watershed, outlet, material);
        Skeleton skeleton = new Skeleton(peakX, peakZ, ridgeX, ridgeZ, valleyX, valleyZ,
                peakElevation, ridgeElevation, valleyElevation, peakElevation - valleyElevation,
                ridgeElevation - valleyElevation, digest);
        return new Snapshot(seed, key, b, boundary, skeleton, fingerprint(seed, key, boundary, skeleton));
    }

    public static String fingerprint(Snapshot snapshot) { return snapshot.fingerprint(); }

    /** Continuous, seed-addressed prototype relief shared by region edges and MC columns. */
    public static int sampleHeight(long seed, int x, int z) {
        return sampleHeight(seed, x, z, DEFAULT_REGIONAL_MIN_Y, DEFAULT_REGIONAL_MAX_Y);
    }

    public static int sampleHeight(long seed, int x, int z, int regionalMinY, int regionalMaxY) {
        int gx = Math.floorDiv(x, 32), gz = Math.floorDiv(z, 32);
        double tx = smooth(Math.floorMod(x, 32) / 32.0), tz = smooth(Math.floorMod(z, 32) / 32.0);
        double a = lattice(seed, gx, gz), b = lattice(seed, gx + 1, gz);
        double c = lattice(seed, gx, gz + 1), d = lattice(seed, gx + 1, gz + 1);
        double norm = ((a * (1.0 - tx) + b * tx) * (1.0 - tz)
                + (c * (1.0 - tx) + d * tx) * tz);
        double mid = (regionalMinY + regionalMaxY) * 0.5;
        double halfSpan = (regionalMaxY - regionalMinY) * 0.5;
        return (int) Math.round(mid + halfSpan * norm);
    }

    private static String fingerprint(long seed, RegionKey key, Boundary b, Skeleton s) {
        long h = hash(seed, key.x(), key.z(), 0x534e4150L);
        for (long[] edge : new long[][] {b.north(), b.south(), b.west(), b.east()}) for (long v : edge) h = mix(h ^ v);
        h = mix(h ^ b.watershed() ^ b.outlet() ^ b.material() ^ s.digest());
        return VERSION + "/surface-survey-v2:" + HexFormat.of().toHexDigits(h);
    }

    private static double lattice(long seed, int x, int z) {
        return Long.remainderUnsigned(hash(seed, x, z, 0x534d4f4f5448L), 2001) / 1000.0 - 1.0;
    }

    private static double smooth(double t) { return t * t * (3.0 - 2.0 * t); }
    private static long hash(long seed, long x, long z, long salt) { return mix(seed ^ (x * 0x9E3779B97F4A7C15L) ^ (z * 0xC2B2AE3D27D4EB4FL) ^ salt); }
    private static long mix(long h) { h ^= h >>> 30; h *= 0xBF58476D1CE4E5B9L; h ^= h >>> 27; h *= 0x94D049BB133111EBL; return h ^ (h >>> 31); }
}
