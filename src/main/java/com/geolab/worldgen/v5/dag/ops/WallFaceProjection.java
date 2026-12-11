package com.geolab.worldgen.v5.dag.ops;

import java.util.function.IntToDoubleFunction;

/** Redistributes a donor's existing wall loss over the same, world-aligned triangular support. */
final class WallFaceProjection {
    static final int FINE = 4;
    static final int REACH = CirqueWallHistory.SPACING / FINE;
    private static final int WIDTH = 2 * REACH - 1;
    private static final int TOE_HALF_WIDTH = REACH / 2;
    private static final double DIAGONAL = Math.sqrt(2);
    enum Mode { GRADED, BOUNDED, TOE_CONNECTED }

    static final class Scratch {
        final double[] exposure = new double[WIDTH * WIDTH];
        final byte[] drainage = new byte[WIDTH * WIDTH];
    }

    static Scratch scratch() { return new Scratch(); }

    /** Compute a zero-volume adjustment to one directed hat, not an additional weathering rate. */
    static void adjust(int centre, int side, int east, int south, double loss,
                       IntToDoubleFunction bed, Scratch scratch, double[] adjustment, Mode mode) {
        if (mode == Mode.TOE_CONNECTED) {
            adjustByDrainage(centre, side, east, south, loss, bed, scratch.drainage, adjustment);
            return;
        }
        double[] exposure = scratch.exposure;
        double normal = 1.0 / Math.hypot(east, south);
        double l1 = Math.abs(east) + Math.abs(south);
        double mean = 0, sum = 0;
        for (int z = 1 - REACH; z < REACH; z++) for (int x = 1 - REACH; x < REACH; x++) {
            int i = centre + z * side + x;
            double gx = (bed.applyAsDouble(i - 1) - bed.applyAsDouble(i + 1)) / (2 * FINE);
            double gz = (bed.applyAsDouble(i - side) - bed.applyAsDouble(i + side)) / (2 * FINE);
            double facing = Math.clamp((east * gx + south * gz) * normal, 0, 1);
            exposure[(z + REACH - 1) * WIDTH + x + REACH - 1] = facing;
            double weight = weight(x, z, east, south, l1);
            mean += weight * facing;
            sum += weight;
        }
        mean /= sum;
        // Subtract the donor's weighted mean. Every weight stays nonnegative and
        // at most doubles: the trials cannot concentrate a receipt in one cell.
        double scale = mode == Mode.BOUNDED ? 1 / Math.max(mean, 1 - mean) : 1;
        for (int z = 1 - REACH; z < REACH; z++) for (int x = 1 - REACH; x < REACH; x++) {
            int k = (z + REACH - 1) * WIDTH + x + REACH - 1;
            adjustment[centre + z * side + x] += loss * weight(x, z, east, south, l1)
                    * (exposure[k] - mean) * scale;
        }
    }

    private static void adjustByDrainage(int centre, int side, int east, int south, double loss,
                                         IntToDoubleFunction bed, byte[] drainage, double[] adjustment) {
        java.util.Arrays.fill(drainage, (byte) 0);
        double l1 = Math.abs(east) + Math.abs(south), attached = 0, detached = 0;
        for (int z = 1 - REACH; z < REACH; z++) for (int x = 1 - REACH; x < REACH; x++) {
            double weight = weight(x, z, east, south, l1);
            if (drainsToToe(x, z, centre, side, east * REACH, south * REACH, bed, drainage)) attached += weight;
            else detached += weight;
        }
        if (attached == 0 || detached == 0) return;
        // Keep the debit and support unchanged, even when the connected face
        // cannot hold it all within the original twofold concentration bound.
        double transferred = Math.min(attached, detached);
        for (int z = 1 - REACH; z < REACH; z++) for (int x = 1 - REACH; x < REACH; x++) {
            double change = drainage[index(x, z)] == 1 ? transferred / attached : -transferred / detached;
            adjustment[centre + z * side + x] += loss * weight(x, z, east, south, l1) * change;
        }
    }

    private static boolean drainsToToe(int x, int z, int centre, int side, int toeX, int toeZ,
                                       IntToDoubleFunction bed, byte[] drainage) {
        // The process toe represents a coarse cell, not a point sink. Stop at
        // its footprint or at a different exit of this finite donor stencil.
        boolean atToe = Math.abs(x - toeX) <= TOE_HALF_WIDTH && Math.abs(z - toeZ) <= TOE_HALF_WIDTH;
        if (Math.abs(x) >= REACH || Math.abs(z) >= REACH) return atToe;
        int k = index(x, z);
        if (drainage[k] != 0) return drainage[k] == 1;
        int i = centre + z * side + x, nextX = x, nextZ = z;
        double highest = 0, elevation = bed.applyAsDouble(i);
        boolean tied = false;
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            if (dx == 0 && dz == 0) continue;
            double fall = elevation - bed.applyAsDouble(i + dz * side + dx);
            double grade = dx != 0 && dz != 0 ? fall / DIAGONAL : fall;
            if (grade > highest) {
                highest = grade;
                nextX = x + dx;
                nextZ = z + dz;
                tied = false;
            } else if (grade > 0 && grade == highest) tied = true;
        }
        boolean attached = highest > 0 && !tied && (atToe
                ? toeX * (nextX - x) + toeZ * (nextZ - z) > 0
                : drainsToToe(nextX, nextZ, centre, side, toeX, toeZ, bed, drainage));
        drainage[k] = attached ? (byte) 1 : (byte) -1;
        return attached;
    }

    private static int index(int x, int z) { return (z + REACH - 1) * WIDTH + x + REACH - 1; }

    private static double weight(int x, int z, int east, int south, double l1) {
        return (1 - Math.abs(x) / (double) REACH) * (1 - Math.abs(z) / (double) REACH)
                * (1 + (x * east + z * south) / (REACH * l1));
    }

    private WallFaceProjection() {}
}
