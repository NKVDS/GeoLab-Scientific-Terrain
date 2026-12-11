package com.geolab.worldgen.v5;

import com.geolab.worldgen.v5.climate.ElevationMappingMatrix;
import java.util.concurrent.atomic.AtomicReferenceArray;

/**
 * Continuous uncalibrated inherited bedrock relief in the 8192 container.
 * Multi-scale marked Poisson process convolved with compact radial Wendland C2 kernels across
 * 5 octave scales (8000m, 2400m, 720m, 270m, 90m). Host scenarios use distinct
 * weights and ridge transformations whose slope distributions require calibration.
 *
 * <p>V5 Wave-1 Architecture Upgrades:
 * <ul>
 *   <li><b>100% Lock-Free Set-Associative Poisson Event Cache</b>: Eliminates global {@code synchronized}
 *       monitor serialization across concurrent worldgen worker threads while preserving bit-for-bit
 *       identical point evaluations.</li>
 *   <li><b>Spectral-Split Batch Evaluators</b>: Evaluates macro bands {@code 0..2} (8000m, 2400m, 720m)
 *       on a world-aligned 16m lattice with local 4x4 Fritsch-Carlson monotone cubic Hermite interpolation
 *       (zero overshoot, 0.0 ULP window/chunk seam invariance) and meso bands {@code 3..4} (270m, 90m)
 *       on a world-aligned 4m lattice. Resolved-ridge scenarios also sample the
 *       folded 720m ridge band on the 4m lattice.</li>
 *   <li><b>Tectonic Landform Skeleton Shaping</b>: Supports {@code DEEPLY_INCISED_RANGE},
 *       {@code ELEVATED_ALPINE_PLATEAU}, and {@code FAULT_BLOCK_ESCARPMENT}.</li>
 * </ul>
 */
public final class S2InheritedRelief {
    public static final String VERSION = "s2-inherited-poisson-relief-v2";

    // Statistical correlation lengths of the inherited bedrock surface.
    private static final double[] SCALES = {8000.0, 2400.0, 720.0, 270.0, 90.0};
    private static final double[] WEIGHTS = {1.000, 0.480, 0.110, 0.030, 0.007};
    // Host sensitivity case: stronger tributary-scale relief with unchanged regional uplift bands.
    private static final double[] DISSECTED_HOST_WEIGHTS = {1.000, 0.480, 0.110, 0.090, 0.021};
    // Statistical inherited relief, before the simulated history. The two meso
    // bands describe intersecting rock ridges; their amplitudes require DEM checks.
    private static final double[] RIDGED_HOST_WEIGHTS = {1.000, 0.480, 0.110, 0.140, 0.060};
    // Sensitivity case moving inherited ridge relief to the 720/270 m bands.
    // These scenario weights require comparison at several distances from a summit.
    private static final double[] RANGE_RIDGE_WEIGHTS = {1.000, 0.480, 0.400, 0.055, 0.007};
    private static final int MACRO_BAND_LIMIT = 3; // Bands 0, 1, 2 (>= 720m)
    private static final double INTENSITY_PER_CELL = 2.0;
    private static final double RELIEF_SIGMA = 0.60;
    private static final double KERNEL_BACKGROUND_WEIGHT = .25;
    private static final double RIDGE_WEIGHT_SUM = java.util.Arrays.stream(RANGE_RIDGE_WEIGHTS).sum();

    // Lock-free 4-way set-associative cache: 2048 sets x 4 ways = 8192 slots
    private static final int EVENT_SETS = 2048;
    private static final int EVENT_WAYS = 4;
    private static final int EVENT_SET_MASK = EVENT_SETS - 1;

    private static final int TILE_SIDE = 32;
    private static final int TILE_SETS = 32;
    private static final int TILE_WAYS = 4;
    private static final int TILE_SET_MASK = TILE_SETS - 1;

    private enum SkeletonKind {
        DEEPLY_INCISED_RANGE,
        ELEVATED_ALPINE_PLATEAU,
        FAULT_BLOCK_ESCARPMENT
    }

    public enum HostRelief {
        BASELINE, DISSECTED, LOCAL_RIDGES, RANGE_RIDGES, RESOLVED_RIDGES, INTERSECTING_RIDGES,
        AFFINE_RIDGES
    }

    private record Event(double x, double z, double radius, double mark) {}
    private record EventSlot(int band, long x, long z, Event[] events) {}
    private record SupportTileSlot(int tx, int tz, double[] values) {}

    private final long seed;
    private final int regionalMinY;
    private final int regionalMaxY;
    private final SkeletonKind skeletonKind;
    private final double[] hostWeights;
    private final HostRelief hostRelief;
    private final int macroBandLimit;
    private final double structuralCos;
    private final double structuralSin;
    private final double faultCos;
    private final double faultSin;

    private final AtomicReferenceArray<EventSlot> eventCache =
            new AtomicReferenceArray<>(EVENT_SETS * EVENT_WAYS);
    private final AtomicReferenceArray<SupportTileSlot> elevationTileCache =
            new AtomicReferenceArray<>(TILE_SETS * TILE_WAYS);
    private final AtomicReferenceArray<SupportTileSlot> dimensionlessTileCache =
            new AtomicReferenceArray<>(TILE_SETS * TILE_WAYS);

    public S2InheritedRelief(long seed) {
        this(seed, 976, 3576, "DEEPLY_INCISED_RANGE");
    }

    public S2InheritedRelief(long seed, int regionalMinY, int regionalMaxY) {
        this(seed, regionalMinY, regionalMaxY, "DEEPLY_INCISED_RANGE");
    }

    public S2InheritedRelief(long seed, ElevationMappingMatrix.RegionalProfile profile) {
        this(seed, profile.regionalMinY(), profile.regionalMaxY(), profile.landformSkeleton());
    }

    public S2InheritedRelief(long seed, int regionalMinY, int regionalMaxY, String landformSkeleton) {
        this(seed, regionalMinY, regionalMaxY, landformSkeleton, false);
    }

    public S2InheritedRelief(long seed, int regionalMinY, int regionalMaxY, String landformSkeleton, boolean dissectedHost) {
        this(seed, regionalMinY, regionalMaxY, landformSkeleton, dissectedHost, false);
    }

    public S2InheritedRelief(long seed, int regionalMinY, int regionalMaxY, String landformSkeleton,
                             boolean dissectedHost, boolean inheritedRidges) {
        this(seed, regionalMinY, regionalMaxY, landformSkeleton,
                inheritedRidges ? HostRelief.LOCAL_RIDGES : dissectedHost ? HostRelief.DISSECTED : HostRelief.BASELINE);
    }

    public S2InheritedRelief(long seed, int regionalMinY, int regionalMaxY, String landformSkeleton,
                             HostRelief hostRelief) {
        this.seed = seed;
        this.regionalMinY = regionalMinY;
        this.regionalMaxY = regionalMaxY;
        this.skeletonKind = parseSkeleton(landformSkeleton);
        this.hostRelief = java.util.Objects.requireNonNull(hostRelief, "host relief");
        this.hostWeights = switch (hostRelief) {
            case BASELINE -> WEIGHTS;
            case DISSECTED -> DISSECTED_HOST_WEIGHTS;
            case LOCAL_RIDGES -> RIDGED_HOST_WEIGHTS;
            case RANGE_RIDGES, RESOLVED_RIDGES, INTERSECTING_RIDGES, AFFINE_RIDGES -> RANGE_RIDGE_WEIGHTS;
        };
        // Folding a signed field creates a crest with a slope discontinuity.
        // Sample that crest with the 4 m process lattice, including the 720 m band.
        this.macroBandLimit = hostRelief == HostRelief.RESOLVED_RIDGES || hostRelief == HostRelief.INTERSECTING_RIDGES
                || hostRelief == HostRelief.AFFINE_RIDGES
                ? 2 : MACRO_BAND_LIMIT;
        double structuralAngle = com.geolab.worldgen.v5.dag.S2BedrockLithologyField.structuralStrikeRadians(seed);
        this.structuralCos = StrictMath.cos(structuralAngle);
        this.structuralSin = StrictMath.sin(structuralAngle);
        double faultAngle = unit(mix(seed ^ 0x4641554c54534350L)) * StrictMath.PI;
        this.faultCos = StrictMath.cos(faultAngle);
        this.faultSin = StrictMath.sin(faultAngle);
    }

    private static SkeletonKind parseSkeleton(String code) {
        if (code == null || code.isBlank()) return SkeletonKind.DEEPLY_INCISED_RANGE;
        return switch (code.trim().toUpperCase()) {
            case "ELEVATED_ALPINE_PLATEAU" -> SkeletonKind.ELEVATED_ALPINE_PLATEAU;
            case "FAULT_BLOCK_ESCARPMENT" -> SkeletonKind.FAULT_BLOCK_ESCARPMENT;
            default -> SkeletonKind.DEEPLY_INCISED_RANGE;
        };
    }

    public long seed() { return seed; }
    public int regionalMinY() { return regionalMinY; }
    public int regionalMaxY() { return regionalMaxY; }

    /** Continuous inherited bedrock elevation in metres. */
    public double elevation(double x, double z) {
        if (!Double.isFinite(x) || !Double.isFinite(z) || Math.abs(x) > 30_000_000 || Math.abs(z) > 30_000_000)
            throw new IllegalArgumentException("S2 coordinates outside the Minecraft world envelope");
        return supportElevation(x, z);
    }

    /** Same mathematical field, with bounded support beyond the playable edge for local histories. */
    public double supportElevation(double x, double z) {
        if (!Double.isFinite(x) || !Double.isFinite(z) || Math.abs(x) > 30_001_024 || Math.abs(z) > 30_001_024)
            throw new IllegalArgumentException("S2 history support out of bounds");
        if (x == StrictMath.rint(x / 4) * 4 && z == StrictMath.rint(z / 4) * 4)
            return supportLattice((int) (x / 4), (int) (z / 4));
        return evaluateElevation(x, z);
    }

    private double supportLattice(int gx, int gz) {
        int tx = Math.floorDiv(gx, TILE_SIDE);
        int tz = Math.floorDiv(gz, TILE_SIDE);
        long h = mix(((long) tx * 0x9E3779B97F4A7C15L) ^ Long.rotateLeft((long) tz * 0xBF58476D1CE4E5B9L, 31));
        int base = ((int) h & TILE_SET_MASK) * TILE_WAYS;
        double[] tile = null;
        for (int w = 0; w < TILE_WAYS; w++) {
            SupportTileSlot slot = elevationTileCache.get(base + w);
            if (slot != null && slot.tx == tx && slot.tz == tz) {
                tile = slot.values;
                break;
            }
        }
        int index = Math.floorMod(gz, TILE_SIDE) * TILE_SIDE + Math.floorMod(gx, TILE_SIDE);
        if (tile != null) {
            double cached = tile[index];
            if (!Double.isNaN(cached)) {
                return cached;
            }
        } else {
            tile = new double[TILE_SIDE * TILE_SIDE];
            java.util.Arrays.fill(tile, Double.NaN);
            int way = (int) ((h >>> 16) & (TILE_WAYS - 1));
            elevationTileCache.set(base + way, new SupportTileSlot(tx, tz, tile));
        }
        double value = evaluateElevation(gx * 4.0, gz * 4.0);
        tile[index] = value;
        return value;
    }

    /**
     * Spectral-split batch evaluator filling a 4m-lattice window {@code [minGridX4 .. minGridX4 + side - 1]
     * x [minGridZ4 .. minGridZ4 + side - 1]} with exact world-aligned seam invariance (0.0 ULP drift across patches).
     */
    public void fillWindow4m(int minGridX4, int minGridZ4, int side, double[] outElevation) {
        if (side <= 0 || outElevation == null || outElevation.length < side * side) {
            throw new IllegalArgumentException("Invalid 4m window buffer");
        }
        int maxGridX4 = minGridX4 + side - 1;
        int maxGridZ4 = minGridZ4 + side - 1;

        // Global 16m stencil bounds: [minX16 - 1 .. maxX16 + 2] x [minZ16 - 1 .. maxZ16 + 2]
        int minX16 = Math.floorDiv(minGridX4, 4) - 1;
        int maxX16 = Math.floorDiv(maxGridX4, 4) + 2;
        int minZ16 = Math.floorDiv(minGridZ4, 4) - 1;
        int maxZ16 = Math.floorDiv(maxGridZ4, 4) + 2;
        int w16 = maxX16 - minX16 + 1;
        int h16 = maxZ16 - minZ16 + 1;

        // Smooth macro bands on the coarse 16m lattice.
        double[] macro16 = new double[w16 * h16];
        for (int iz = 0; iz < h16; iz++) {
            double wz = (minZ16 + iz) * 16.0;
            int row = iz * w16;
            for (int ix = 0; ix < w16; ix++) {
                double wx = (minX16 + ix) * 16.0;
                macro16[row + ix] = evaluateBandRange(wx, wz, 0, macroBandLimit);
            }
        }

        // Step 2: Separable Pass 1 - interpolate along X to target 4m columns for every 16m Z-row
        double[] macroX4Z16 = new double[side * h16];
        for (int iz = 0; iz < h16; iz++) {
            int row16 = iz * w16;
            int rowOut = iz * side;
            for (int lx = 0; lx < side; lx++) {
                int gx4 = minGridX4 + lx;
                int cellX16 = Math.floorDiv(gx4, 4);
                int subX = Math.floorMod(gx4, 4);
                int s = cellX16 - minX16; // s >= 1 and s + 2 < w16 guaranteed
                if (subX == 0) {
                    macroX4Z16[rowOut + lx] = macro16[row16 + s];
                } else {
                    macroX4Z16[rowOut + lx] = monotoneCubic4Point(
                            macro16[row16 + s - 1],
                            macro16[row16 + s],
                            macro16[row16 + s + 1],
                            macro16[row16 + s + 2],
                            subX * 0.25);
                }
            }
        }

        // Interpolate along Z, add the 4m bands, and map to regional elevation.
        for (int lz = 0; lz < side; lz++) {
            int gz4 = minGridZ4 + lz;
            int cellZ16 = Math.floorDiv(gz4, 4);
            int subZ = Math.floorMod(gz4, 4);
            int sz = cellZ16 - minZ16;
            double tz = subZ * 0.25;
            double wz = gz4 * 4.0;
            int outRow = lz * side;

            int r0 = (sz - 1) * side;
            int r1 = sz * side;
            int r2 = (sz + 1) * side;
            int r3 = (sz + 2) * side;

            for (int lx = 0; lx < side; lx++) {
                double macroVal = (subZ == 0)
                        ? macroX4Z16[r1 + lx]
                        : monotoneCubic4Point(
                                macroX4Z16[r0 + lx],
                                macroX4Z16[r1 + lx],
                                macroX4Z16[r2 + lx],
                                macroX4Z16[r3 + lx],
                                tz);
                double wx = (minGridX4 + lx) * 4.0;
                double mesoVal = evaluateBandRange(wx, wz, macroBandLimit, SCALES.length);
                outElevation[outRow + lx] = mapRawToElevation(macroVal + mesoVal, wx, wz);
            }
        }
    }

    /**
     * Spectral-split 1m chunk evaluator filling 256 initial bedrock heights for chunk {@code (chunkX, chunkZ)}
     * using only 16 macro evaluations (4x4 16m stencil) + 25 meso evaluations (5x5 4m stencil).
     * Guarantees 0.0 ULP continuity across all chunk borders.
     */
    public void fillChunkInitial1m(int chunkX, int chunkZ, double[] out256) {
        if (out256 == null || out256.length < 256) {
            throw new IllegalArgumentException("Expected 256-element chunk buffer");
        }
        // 1. 4x4 16m macro stencil covering [chunkX - 1 .. chunkX + 2] x [chunkZ - 1 .. chunkZ + 2]
        double[] macro4x4 = new double[16];
        for (int sz = 0; sz < 4; sz++) {
            double wz = (chunkZ - 1 + sz) * 16.0;
            for (int sx = 0; sx < 4; sx++) {
                double wx = (chunkX - 1 + sx) * 16.0;
                macro4x4[sz * 4 + sx] = evaluateBandRange(wx, wz, 0, macroBandLimit);
            }
        }

        // Interpolate macro along X to 16 1m positions for each of the 4 Z-stencil rows
        double[] macroX1mZ4 = new double[4 * 16];
        for (int sz = 0; sz < 4; sz++) {
            int r = sz * 4;
            for (int x = 0; x < 16; x++) {
                double tx = x * 0.0625;
                macroX1mZ4[sz * 16 + x] = (x == 0)
                        ? macro4x4[r + 1]
                        : monotoneCubic4Point(macro4x4[r], macro4x4[r + 1], macro4x4[r + 2], macro4x4[r + 3], tx);
            }
        }

        // 2. 5x5 4m meso lattice covering [chunkX*4 .. chunkX*4 + 4] x [chunkZ*4 .. chunkZ*4 + 4]
        int baseGx4 = chunkX * 4;
        int baseGz4 = chunkZ * 4;
        double[] meso5x5 = new double[25];
        for (int mz = 0; mz < 5; mz++) {
            double wz = (baseGz4 + mz) * 4.0;
            for (int mx = 0; mx < 5; mx++) {
                double wx = (baseGx4 + mx) * 4.0;
                meso5x5[mz * 5 + mx] = evaluateBandRange(wx, wz, macroBandLimit, SCALES.length);
            }
        }

        // 3. Reconstruct 16x16 1m columns
        int minWx = chunkX * 16;
        int minWz = chunkZ * 16;
        for (int z = 0; z < 16; z++) {
            double tz16 = z * 0.0625;
            int mz = z >> 2;
            double tz4 = (z & 3) * 0.25;
            double wz = minWz + z;
            for (int x = 0; x < 16; x++) {
                double macroVal = (z == 0)
                        ? macroX1mZ4[16 + x]
                        : monotoneCubic4Point(
                                macroX1mZ4[x],
                                macroX1mZ4[16 + x],
                                macroX1mZ4[32 + x],
                                macroX1mZ4[48 + x],
                                tz16);

                int mx = x >> 2;
                double tx4 = (x & 3) * 0.25;
                int m00 = mz * 5 + mx;
                double mesoVal = (1.0 - tx4) * (1.0 - tz4) * meso5x5[m00]
                        + tx4 * (1.0 - tz4) * meso5x5[m00 + 1]
                        + (1.0 - tx4) * tz4 * meso5x5[m00 + 5]
                        + tx4 * tz4 * meso5x5[m00 + 6];

                double wx = minWx + x;
                out256[z * 16 + x] = mapRawToElevation(macroVal + mesoVal, wx, wz);
            }
        }
    }

    /**
     * Single-column counterpart to {@link #fillChunkInitial1m(int, int, double[])}, guaranteeing
     * 0.0 ULP bit-for-bit identity between single-column queries ({@code getBaseHeight},
     * {@code getBaseColumn}, {@code explainCell}) and batch chunk generation ({@code fillFromNoise}).
     */
    public double spectralSplitElevation1m(int wx, int wz) {
        int chunkX = Math.floorDiv(wx, 16);
        int chunkZ = Math.floorDiv(wz, 16);
        int x = wx - chunkX * 16;
        int z = wz - chunkZ * 16;

        double macroVal;
        if (z == 0) {
            double zRow = chunkZ * 16.0;
            if (x == 0) {
                macroVal = evaluateBandRange(chunkX * 16.0, zRow, 0, macroBandLimit);
            } else {
                macroVal = monotoneCubic4Point(
                        evaluateBandRange((chunkX - 1) * 16.0, zRow, 0, macroBandLimit),
                        evaluateBandRange(chunkX * 16.0, zRow, 0, macroBandLimit),
                        evaluateBandRange((chunkX + 1) * 16.0, zRow, 0, macroBandLimit),
                        evaluateBandRange((chunkX + 2) * 16.0, zRow, 0, macroBandLimit),
                        x * 0.0625);
            }
        } else {
            double[] rowX = new double[4];
            double tx = x * 0.0625;
            for (int sz = 0; sz < 4; sz++) {
                double zRow = (chunkZ - 1 + sz) * 16.0;
                if (x == 0) {
                    rowX[sz] = evaluateBandRange(chunkX * 16.0, zRow, 0, macroBandLimit);
                } else {
                    rowX[sz] = monotoneCubic4Point(
                            evaluateBandRange((chunkX - 1) * 16.0, zRow, 0, macroBandLimit),
                            evaluateBandRange(chunkX * 16.0, zRow, 0, macroBandLimit),
                            evaluateBandRange((chunkX + 1) * 16.0, zRow, 0, macroBandLimit),
                            evaluateBandRange((chunkX + 2) * 16.0, zRow, 0, macroBandLimit),
                            tx);
                }
            }
            macroVal = monotoneCubic4Point(rowX[0], rowX[1], rowX[2], rowX[3], z * 0.0625);
        }

        int gx0 = chunkX * 4 + (x >> 2);
        int gz0 = chunkZ * 4 + (z >> 2);
        double tx4 = (x & 3) * 0.25;
        double tz4 = (z & 3) * 0.25;
        double m00 = evaluateBandRange(gx0 * 4.0, gz0 * 4.0, macroBandLimit, SCALES.length);
        double m10 = evaluateBandRange((gx0 + 1) * 4.0, gz0 * 4.0, macroBandLimit, SCALES.length);
        double m01 = evaluateBandRange(gx0 * 4.0, (gz0 + 1) * 4.0, macroBandLimit, SCALES.length);
        double m11 = evaluateBandRange((gx0 + 1) * 4.0, (gz0 + 1) * 4.0, macroBandLimit, SCALES.length);
        double mesoVal = (1.0 - tx4) * (1.0 - tz4) * m00
                + tx4 * (1.0 - tz4) * m10
                + (1.0 - tx4) * tz4 * m01
                + tx4 * tz4 * m11;

        return mapRawToElevation(macroVal + mesoVal, (double) wx, (double) wz);
    }

    /** Samples the same field at sparse, 4 m-aligned process nodes. */
    public void fillProcessWindow(int minX, int minZ, int spacing, int side, double[] elevation, Runnable check) {
        if (side < 1 || spacing < 4 || ((minX | minZ | spacing) & 3) != 0
                || elevation.length != Math.multiplyExact(side, side))
            throw new IllegalArgumentException("process elevation extent");
        int x16 = Math.floorDiv(minX, 16) - 1;
        int z16 = Math.floorDiv(minZ, 16) - 1;
        int span = Math.multiplyExact(side - 1, spacing);
        int width = Math.floorDiv(Math.addExact(minX, span), 16) - x16 + 3;
        int height = Math.floorDiv(Math.addExact(minZ, span), 16) - z16 + 3;
        double[] macro = new double[Math.multiplyExact(width, height)];
        for (int z = 0; z < height; z++) {
            check.run();
            for (int x = 0; x < width; x++)
                macro[z * width + x] = evaluateBandRange((x16 + x) * 16.0, (z16 + z) * 16.0, 0, macroBandLimit);
        }
        for (int z = 0; z < side; z++) {
            check.run();
            int wz = minZ + z * spacing;
            int mz = Math.floorDiv(wz, 16) - z16;
            int tz = Math.floorMod(wz, 16);
            for (int x = 0; x < side; x++) {
                int wx = minX + x * spacing;
                int mx = Math.floorDiv(wx, 16) - x16;
                int tx = Math.floorMod(wx, 16);
                int i = mz * width + mx;
                double value = macroRow(macro, i, tx);
                if (tz != 0) value = monotoneCubic4Point(macroRow(macro, i - width, tx), value,
                        macroRow(macro, i + width, tx), macroRow(macro, i + 2 * width, tx), tz * 0.0625);
                double meso = evaluateBandRange(wx, wz, macroBandLimit, SCALES.length);
                elevation[z * side + x] = mapRawToElevation(value + meso, wx, wz);
            }
        }
    }

    private static double macroRow(double[] macro, int i, int tx) {
        return tx == 0 ? macro[i] : monotoneCubic4Point(macro[i - 1], macro[i], macro[i + 1], macro[i + 2], tx * 0.0625);
    }

    /**
     * Local 4-point Fritsch-Carlson monotone cubic Hermite interpolation on {@code t in [0, 1]}
     * between {@code y1} and {@code y2} using neighbors {@code y0} and {@code y3}.
     * Guarantees C1 smoothness and strict monotonicity (zero overshoot/undershoot).
     */
    private static double monotoneCubic4Point(double y0, double y1, double y2, double y3, double t) {
        double delta = y2 - y1;
        if (delta == 0.0) {
            return y1;
        }
        double d0 = y1 - y0;
        double d2 = y3 - y2;

        double m1 = (d0 * delta <= 0.0) ? 0.0 : 0.5 * (d0 + delta);
        double m2 = (delta * d2 <= 0.0) ? 0.0 : 0.5 * (delta + d2);

        double alpha = m1 / delta;
        double beta = m2 / delta;
        double hypotSq = alpha * alpha + beta * beta;
        if (hypotSq > 9.0) {
            double tau = 3.0 / StrictMath.sqrt(hypotSq);
            m1 = tau * alpha * delta;
            m2 = tau * beta * delta;
        }

        double t2 = t * t;
        double t3 = t2 * t;
        double h00 = 2.0 * t3 - 3.0 * t2 + 1.0;
        double h10 = t3 - 2.0 * t2 + t;
        double h01 = -2.0 * t3 + 3.0 * t2;
        double h11 = t3 - t2;
        return h00 * y1 + h10 * m1 + h01 * y2 + h11 * m2;
    }

    private double evaluateRaw(double x, double z) {
        return evaluateBandRange(x, z, 0, SCALES.length, WEIGHTS);
    }

    private double evaluateBandRange(double x, double z, int startBand, int endBand) {
        return evaluateBandRange(x, z, startBand, endBand, hostWeights);
    }

    private double evaluateBandRange(double x, double z, int startBand, int endBand, double[] weights) {
        double value = 0.0;
        for (int band = startBand; band < endBand; band++) {
            double scale = SCALES[band];
            boolean ridgeBand = weights == hostWeights && switch (hostRelief) {
                case LOCAL_RIDGES -> band >= MACRO_BAND_LIMIT;
                case RANGE_RIDGES, RESOLVED_RIDGES, INTERSECTING_RIDGES, AFFINE_RIDGES -> band == 2 || band == 3;
                default -> false;
            };
            double sampleX = ridgeBand ? (x * structuralCos + z * structuralSin) * 1.4 : x;
            double sampleZ = ridgeBand ? (-x * structuralSin + z * structuralCos) * .75 : z;
            boolean bounded = weights == hostWeights && hostRelief == HostRelief.AFFINE_RIDGES;
            double sum = kernelSum(band, scale, sampleX, sampleZ, bounded);
            // Zero crossings retain finite-slope crests. No erosion is booked
            // here; the initial substrate and every later process read this field.
            double shaped = ridgeBand ? -Math.abs(sum) : sum;
            if (ridgeBand && bounded) shaped = 1 - 2 * Math.abs(sum);
            if (ridgeBand && band == 2 && (hostRelief == HostRelief.INTERSECTING_RIDGES || bounded)) {
                double across = x * structuralCos + z * structuralSin;
                double along = -x * structuralSin + z * structuralCos;
                double crossing = kernelSum(band + SCALES.length, scale, along * 1.4, -across * .75, bounded);
                // Split the same inherited band between two independent directions.
                // Variance scaling is a scenario assumption, pending DEM calibration.
                shaped = bounded ? .5 * (shaped + 1 - 2 * Math.abs(crossing))
                        : (shaped - Math.abs(crossing)) / StrictMath.sqrt(2);
            }
            value += weights[band] * shaped;
        }
        return value;
    }

    private double kernelSum(int band, double scale, double x, double z, boolean bounded) {
        long cx = (long) StrictMath.floor(x / scale), cz = (long) StrictMath.floor(z / scale);
        double sum = 0;
        double weight = KERNEL_BACKGROUND_WEIGHT;
        // A radius of at most 1.3 cells fits within these five-by-five event cells.
        for (long dz = -2; dz <= 2; dz++) for (long dx = -2; dx <= 2; dx++) {
            for (Event event : events(band, cx + dx, cz + dz)) {
                double ex = x - event.x(), ez = z - event.z(), radius = event.radius();
                if (Math.abs(ex) >= radius || Math.abs(ez) >= radius) continue;
                double r = StrictMath.hypot(ex, ez) / radius;
                if (r < 1) {
                    double t = 1 - r;
                    if (bounded) {
                        double kernel = t * t * t * t * (1 + 4 * r);
                        // Positive background keeps the convex combination
                        // continuous even across gaps in Poisson coverage.
                        sum += Math.copySign(kernel, event.mark());
                        weight += kernel;
                    } else {
                        sum += event.mark() * t * t * t * t * (1 + 4 * r);
                    }
                }
            }
        }
        return bounded ? sum / weight : sum;
    }

    /** Stationary dimensionless random field strictly in (-1, 1), independent of terrain elevation. */
    public double dimensionlessNoise(double x, double z) {
        if (!Double.isFinite(x) || !Double.isFinite(z) || Math.abs(x) > 30_000_000 || Math.abs(z) > 30_000_000)
            throw new IllegalArgumentException("S2 coordinates outside the Minecraft world envelope");
        return supportDimensionlessNoise(x, z);
    }

    double supportDimensionlessNoise(double x, double z) {
        if (!Double.isFinite(x) || !Double.isFinite(z) || Math.abs(x) > 30_001_024 || Math.abs(z) > 30_001_024)
            throw new IllegalArgumentException("S2 history support out of bounds");
        if (x == StrictMath.rint(x / 4) * 4 && z == StrictMath.rint(z / 4) * 4) {
            return supportDimensionlessLattice((int) (x / 4), (int) (z / 4));
        }
        return StrictMath.tanh(evaluateRaw(x, z) / 0.48);
    }

    private double supportDimensionlessLattice(int gx, int gz) {
        int tx = Math.floorDiv(gx, TILE_SIDE);
        int tz = Math.floorDiv(gz, TILE_SIDE);
        long h = mix(((long) tx * 0x94D049BB133111EBL) ^ Long.rotateLeft((long) tz * 0xBF58476D1CE4E5B9L, 29));
        int base = ((int) h & TILE_SET_MASK) * TILE_WAYS;
        double[] tile = null;
        for (int w = 0; w < TILE_WAYS; w++) {
            SupportTileSlot slot = dimensionlessTileCache.get(base + w);
            if (slot != null && slot.tx == tx && slot.tz == tz) {
                tile = slot.values;
                break;
            }
        }
        int index = Math.floorMod(gz, TILE_SIDE) * TILE_SIDE + Math.floorMod(gx, TILE_SIDE);
        if (tile != null) {
            double cached = tile[index];
            if (!Double.isNaN(cached)) {
                return cached;
            }
        } else {
            tile = new double[TILE_SIDE * TILE_SIDE];
            java.util.Arrays.fill(tile, Double.NaN);
            int way = (int) ((h >>> 16) & (TILE_WAYS - 1));
            dimensionlessTileCache.set(base + way, new SupportTileSlot(tx, tz, tile));
        }
        double value = StrictMath.tanh(evaluateRaw(gx * 4.0, gz * 4.0) / 0.48);
        tile[index] = value;
        return value;
    }

    private double evaluateElevation(double x, double z) {
        return mapRawToElevation(evaluateBandRange(x, z, 0, SCALES.length), x, z);
    }

    private double mapRawToElevation(double raw, double x, double z) {
        if (hostRelief == HostRelief.AFFINE_RIDGES) {
            // Every bounded band lies in [-1,1]. Constant gain preserves local
            // gradients at every regional altitude, with no elevation-tail limiter.
            double u = raw / RIDGE_WEIGHT_SUM;
            if (skeletonKind == SkeletonKind.FAULT_BLOCK_ESCARPMENT)
                u = .78 * u + .34 * faultScarpWave(x, z);
            return (regionalMinY + regionalMaxY) * .5 + (regionalMaxY - regionalMinY) * .5 * u;
        }
        double u = raw / (1.75 * RELIEF_SIGMA);

        if (skeletonKind == SkeletonKind.ELEVATED_ALPINE_PLATEAU) {
            // Broaden mid-to-upper flanks into periglacial planation plateaus while keeping deep marginal gorges
            if (u > 0.15 && u < 0.85) {
                double t = (u - 0.15) / 0.70;
                u = 0.15 + 0.70 * (0.65 * StrictMath.tanh(2.2 * (t - 0.35)) * 0.5 + 0.35 + 0.35 * t);
            }
        } else if (skeletonKind == SkeletonKind.FAULT_BLOCK_ESCARPMENT) {
            // Asymmetric tilted fault-block scarp (steep normal-fault front, gentle back-tilted dip slope)
            u = 0.78 * u + 0.34 * faultScarpWave(x, z);
        }

        double yMid = (regionalMinY + regionalMaxY) * 0.5;
        double yHalf = (regionalMaxY - regionalMinY) * 0.5;

        // Container headroom margins (natural envelope [-1500, 4000])
        double headRoomAbove = (4000.0 - regionalMaxY) / Math.max(1.0, yHalf);
        double headRoomBelow = (regionalMinY - (-1500.0)) / Math.max(1.0, yHalf);

        // Historical mapping is linear only in [-1,1]. Its tails compress relief.
        double g;
        if (u >= -1.0 && u <= 1.0) {
            g = u;
        } else if (u > 1.0) {
            if (headRoomAbove <= 0) {
                g = 1.0;
            } else {
                double excess = u - 1.0;
                g = 1.0 + excess / (1.0 + excess / headRoomAbove);
            }
        } else {
            if (headRoomBelow <= 0) {
                g = -1.0;
            } else {
                double excess = -1.0 - u;
                g = -1.0 - excess / (1.0 + excess / headRoomBelow);
            }
        }

        return yMid + yHalf * g;
    }

    private double faultScarpWave(double x, double z) {
        double across = (x * faultCos + z * faultSin) / 3400.0;
        double phase = across - StrictMath.floor(across);
        return phase < .18 ? -.5 + .5 * (1 - StrictMath.cos(StrictMath.PI * phase / .18))
                : .5 - (phase - .18) / .82;
    }

    public int surfaceY(int x, int z) {
        return (int) StrictMath.round(elevation(x, z));
    }

    private Event[] events(int band, long x, long z) {
        long h = mix(seed ^ mix(x) ^ Long.rotateLeft(mix(z), 29) ^ (0x9E3779B97F4A7C15L * (band + 1)));
        int base = ((int) h & EVENT_SET_MASK) * EVENT_WAYS;
        for (int w = 0; w < EVENT_WAYS; w++) {
            EventSlot slot = eventCache.get(base + w);
            if (slot != null && slot.band == band && slot.x == x && slot.z == z) {
                return slot.events;
            }
        }
        Event[] created = createEvents(band, x, z);
        int way = (int) ((h >>> 16) & (EVENT_WAYS - 1));
        eventCache.set(base + way, new EventSlot(band, x, z, created));
        return created;
    }

    private Event[] createEvents(int band, long cellX, long cellZ) {
        long state = mix(seed ^ mix(cellX) ^ Long.rotateLeft(mix(cellZ), 29)
                ^ mix(0x504f4953534f4eL + band));
        // Inverse Poisson CDF: empty and crowded cells both occur, unlike jittered one-point grids.
        double u = unit(state), probability = StrictMath.exp(-INTENSITY_PER_CELL), cdf = probability;
        int count = 0;
        while (u > cdf) {
            if (++count > 64) throw new IllegalStateException("Poisson inversion exceeded numeric support");
            probability *= INTENSITY_PER_CELL / count;
            cdf += probability;
        }
        Event[] result = new Event[count];
        double scale = SCALES[band % SCALES.length];
        for (int i = 0; i < count; i++) {
            long base = state + (i * 4L + 1) * 0x9e3779b97f4a7c15L;
            result[i] = new Event((cellX + unit(base)) * scale,
                    (cellZ + unit(base + 0x9e3779b97f4a7c15L)) * scale,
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
