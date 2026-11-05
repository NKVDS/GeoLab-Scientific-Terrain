package com.geolab.worldgen.v5;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Uncalibrated inherited bedrock input, not an erosion or mountain-formation model.
 * A marked homogeneous Poisson process convolved with compact radial kernels.
 * Cells enumerate random events only: there is no event quota or terrain seam per cell.
 * No Minecraft chunk, survey region, peak/valley template or origin enters this field.
 */
public final class S2InheritedRelief {
    public static final String VERSION = "s2-inherited-poisson-relief-v2";
    private static final double[] SCALES = {720, 270, 90}; // metres, not computation-region widths
    private static final double[] WEIGHTS = {1, .45, .16};
    private static final double INTENSITY_PER_CELL = 2;
    private static final int CACHE_LIMIT = 256;
    private final long seed;
    private static final int SUPPORT_TILE_SIDE = 32, SUPPORT_TILE_LIMIT = 64;
    private record SupportKey(int x, int z) {}
    // Local histories repeatedly request the same 4 m lattice through overlapping halos.
    // Cache only exact evaluated heights, never an interpolation or a replacement field.
    private final Map<SupportKey, double[]> supportTiles = new LinkedHashMap<>(64, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<SupportKey, double[]> entry) {
            return size() > SUPPORT_TILE_LIMIT;
        }
    };
    private record Key(int band, long x, long z) {}
    private record Event(double x, double z, double radius, double mark) {}
    private final Map<Key, Event[]> cells = new LinkedHashMap<>(CACHE_LIMIT, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Key, Event[]> entry) {
            return size() > CACHE_LIMIT;
        }
    };

    public S2InheritedRelief(long seed) { this.seed = seed; }

    /** Continuous metres; smooth bounded encoding fits the current ordinary-height prototype. */
    public double elevation(double x, double z) {
        if (!Double.isFinite(x) || !Double.isFinite(z) || Math.abs(x) > 30_000_000 || Math.abs(z) > 30_000_000)
            throw new IllegalArgumentException("S2 coordinates outside the Minecraft world envelope");
        return supportElevation(x,z);
    }

    /** Same mathematical field, with bounded support beyond the playable edge for local histories. */
    double supportElevation(double x, double z) {
        if (!Double.isFinite(x) || !Double.isFinite(z) || Math.abs(x)>30_001_024 || Math.abs(z)>30_001_024)
            throw new IllegalArgumentException("S2 history support out of bounds");
        if (x == StrictMath.rint(x / 4) * 4 && z == StrictMath.rint(z / 4) * 4)
            return supportLattice((int) (x / 4), (int) (z / 4));
        return evaluateElevation(x, z);
    }

    private synchronized double supportLattice(int gx, int gz) {
        var key = new SupportKey(Math.floorDiv(gx, SUPPORT_TILE_SIDE), Math.floorDiv(gz, SUPPORT_TILE_SIDE));
        double[] tile = supportTiles.get(key);
        if (tile == null) {
            tile = new double[SUPPORT_TILE_SIDE * SUPPORT_TILE_SIDE];
            java.util.Arrays.fill(tile, Double.NaN);
            supportTiles.put(key, tile);
        }
        int index = Math.floorMod(gz, SUPPORT_TILE_SIDE) * SUPPORT_TILE_SIDE
                + Math.floorMod(gx, SUPPORT_TILE_SIDE);
        double value = tile[index];
        if (Double.isNaN(value)) {
            value = evaluateElevation(gx * 4.0, gz * 4.0);
            tile[index] = value;
        }
        return value;
    }

    private double evaluateElevation(double x, double z) {
        double value = 0;
        for (int band = 0; band < SCALES.length; band++) {
            double scale = SCALES[band];
            long cx = (long) StrictMath.floor(x / scale), cz = (long) StrictMath.floor(z / scale);
            double sum = 0;
            // Maximum radius is 1.3 cells; this includes all contributing events even at cell edges.
            for (long dz = -2; dz <= 2; dz++) for (long dx = -2; dx <= 2; dx++) {
                for (Event event : events(new Key(band, cx + dx, cz + dz))) {
                    double r = StrictMath.hypot(x - event.x(), z - event.z()) / event.radius();
                    if (r < 1) {
                        double t = 1 - r;
                        sum += event.mark() * t * t * t * t * (1 + 4 * r);
                    }
                }
            }
            value += WEIGHTS[band] * sum;
        }
        // Smooth compression, not clipping peaks at the dimension ceiling. This is not uplift.
        return 128 + 176 * StrictMath.tanh(value / .48);
    }

    public int surfaceY(int x, int z) { return (int) StrictMath.round(elevation(x, z)); }

    private synchronized Event[] events(Key key) {
        return cells.computeIfAbsent(key, this::createEvents);
    }

    private Event[] createEvents(Key key) {
        long state = mix(seed ^ mix(key.x()) ^ Long.rotateLeft(mix(key.z()), 29)
                ^ mix(0x504f4953534f4eL + key.band()));
        // Inverse Poisson CDF: empty and crowded cells both occur, unlike jittered one-point grids.
        double u = unit(state), probability = StrictMath.exp(-INTENSITY_PER_CELL), cdf = probability;
        int count = 0;
        while (u > cdf) {
            if (++count > 64) throw new IllegalStateException("Poisson inversion exceeded numeric support");
            probability *= INTENSITY_PER_CELL / count;
            cdf += probability;
        }
        Event[] result = new Event[count];
        double scale = SCALES[key.band()];
        for (int i = 0; i < count; i++) {
            long base = state + (i * 4L + 1) * 0x9e3779b97f4a7c15L;
            result[i] = new Event((key.x() + unit(base)) * scale,
                    (key.z() + unit(base + 0x9e3779b97f4a7c15L)) * scale,
                    (.7 + .6 * unit(base + 2 * 0x9e3779b97f4a7c15L)) * scale,
                    2 * unit(base + 3 * 0x9e3779b97f4a7c15L) - 1);
        }
        return result;
    }

    private static double unit(long bits) { return (mix(bits) >>> 11) * 0x1.0p-53; }
    private static long mix(long h) {
        h ^= h >>> 30; h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 27; h *= 0x94D049BB133111EBL;
        return h ^ (h >>> 31);
    }
}
