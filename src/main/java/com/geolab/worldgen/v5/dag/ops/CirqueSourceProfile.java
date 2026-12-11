package com.geolab.worldgen.v5.dag.ops;

import java.util.function.IntToDoubleFunction;
import java.util.function.Consumer;

/** A conservative cirque screen at the process scale, not a complete DEM delineation. */
final class CirqueSourceProfile {
    static final int OUTLET_REACH = 4;
    // Scenario thresholds for Oliva et al.'s wall/floor distinction, not measured universal cutoffs.
    private static final double WALL_GRADE = Math.tan(Math.toRadians(31));
    private static final double FLOOR_GRADE = Math.tan(Math.toRadians(15));
    private static final double FLANK_RELIEF = 1;
    private static final int[] DX = {1, 1, 0, -1, -1, -1, 0, 1};
    private static final int[] DZ = {0, 1, 1, 1, 0, -1, -1, -1};

    enum Gate { ICE_AT_TOE, STEEP_WALL, OCCUPIED_AXIS, LOW_FLOOR_GRADE, ENCLOSED_FLOOR, OPEN_OUTLET }

    record Profile(int toe, int middle, int end, int mouth, int downstream,
                   double wallGrade, double floorGrade, double outletDrop, double lipRise) {
        boolean sharesHollow(Profile other, int side, IntToDoubleFunction surface) {
            if (mouth == other.mouth) return true;
            // Adjacent transects can run parallel through one wide floor. A rib or
            // opposite-facing drainage prevents joining neighboring cirques.
            int ax = end % side - toe % side, az = end / side - toe / side;
            int bx = other.end % side - other.toe % side, bz = other.end / side - other.toe / side;
            if (ax * bx + az * bz <= 0) return false;
            return connectedFloor(toe, other.toe, side, surface)
                    || connectedFloor(middle, other.middle, side, surface)
                    || connectedFloor(end, other.end, side, surface);
        }
    }

    static Profile measure(int side, int summit, int toe, int wallDx, int wallDz,
                           IntToDoubleFunction surface, double[] iceThroughput) {
        return measure(side, summit, toe, wallDx, wallDz, surface, iceThroughput, null);
    }

    static Profile measure(int side, int summit, int toe, int wallDx, int wallDz,
                           IntToDoubleFunction surface, double[] iceThroughput, Consumer<Gate> progress) {
        return measure(side, summit, toe, wallDx, wallDz, surface, iceThroughput, progress, 1);
    }

    static Profile measure(int side, int summit, int toe, int wallDx, int wallDz,
                           IntToDoubleFunction surface, double[] iceThroughput, Consumer<Gate> progress,
                           int flankReach) {
        int wall = toe + wallDz * side + wallDx;
        if (iceThroughput[toe] <= 0) return null;
        if (progress != null) progress.accept(Gate.ICE_AT_TOE);
        double wallGrade = (surface.applyAsDouble(wall) - surface.applyAsDouble(toe))
                / (CirqueWallHistory.SPACING * Math.hypot(wallDx, wallDz));
        if (wallGrade < WALL_GRADE) return null;
        if (progress != null) progress.accept(Gate.STEEP_WALL);
        Profile best = null;
        double bestAlignment = 0;
        for (int d = 0; d < DX.length; d++) {
            int dx = DX[d], dz = DZ[d];
            double alignment = -(dx * wallDx + dz * wallDz)
                    / (Math.hypot(dx, dz) * Math.hypot(wallDx, wallDz));
            if (alignment < .7071 || alignment < bestAlignment) continue;
            int step = dx + dz * side;
            int middle = toe + step, end = middle + step, mouth = end + step, downstream = mouth + step;
            int outwardX = toe % side - summit % side, outwardZ = toe / side - summit / side;
            if (dx * outwardX + dz * outwardZ <= 0 || iceThroughput[middle] <= 0 || iceThroughput[end] <= 0) continue;
            if (progress != null) progress.accept(Gate.OCCUPIED_AXIS);
            double run = CirqueWallHistory.SPACING * Math.hypot(dx, dz);
            double floorGrade = Math.max(Math.abs(surface.applyAsDouble(middle) - surface.applyAsDouble(toe)),
                    Math.abs(surface.applyAsDouble(end) - surface.applyAsDouble(middle))) / run;
            if (floorGrade > FLOOR_GRADE) continue;
            if (progress != null) progress.accept(Gate.LOW_FLOOR_GRADE);
            if (!enclosed(toe, side, dx, dz, surface, flankReach)
                    || !enclosed(middle, side, dx, dz, surface, flankReach)
                    || !enclosed(end, side, dx, dz, surface, flankReach)) continue;
            if (progress != null) progress.accept(Gate.ENCLOSED_FLOOR);
            double mouthHeight = surface.applyAsDouble(mouth), endHeight = surface.applyAsDouble(end);
            double lipRise = Math.max(0, mouthHeight - endHeight);
            double downstreamHeight = surface.applyAsDouble(downstream);
            double outletDrop = Math.max(mouthHeight, endHeight) - downstreamHeight;
            // Accept a low threshold or an open break of slope. A pit without
            // lower terrain beyond the mouth is not a demonstrated opening.
            if (lipRise > run * FLOOR_GRADE || downstreamHeight >= endHeight
                    || outletDrop <= run * FLOOR_GRADE) continue;
            if (progress != null) progress.accept(Gate.OPEN_OUTLET);
            if (best == null || alignment > bestAlignment || outletDrop > best.outletDrop()) {
                best = new Profile(toe, middle, end, mouth, downstream, wallGrade, floorGrade, outletDrop, lipRise);
                bestAlignment = alignment;
            }
        }
        return best;
    }

    private static boolean enclosed(int node, int side, int dx, int dz, IntToDoubleFunction surface, int reach) {
        int across = dx * side - dz;
        double floor = surface.applyAsDouble(node);
        if (reach == 1)
            return surface.applyAsDouble(node - across) >= floor + FLANK_RELIEF
                    && surface.applyAsDouble(node + across) >= floor + FLANK_RELIEF;
        return flank(node, -across, floor, surface, reach) && flank(node, across, floor, surface, reach);
    }

    private static boolean flank(int node, int step, double floor, IntToDoubleFunction surface, int reach) {
        for (int d = 1; d <= reach; d++) {
            double rise = surface.applyAsDouble(node + d * step) - floor;
            if (rise >= d * FLANK_RELIEF) return true;
            // Do not use the opposite rim of a neighboring lower channel.
            if (rise < -FLANK_RELIEF) return false;
        }
        return false;
    }

    private static boolean connectedFloor(int a, int b, int side, IntToDoubleFunction surface) {
        int dx = Math.abs(a % side - b % side), dz = Math.abs(a / side - b / side);
        return dx <= 1 && dz <= 1
                && Math.abs(surface.applyAsDouble(a) - surface.applyAsDouble(b))
                        <= FLOOR_GRADE * CirqueWallHistory.SPACING * Math.hypot(dx, dz);
    }

    private CirqueSourceProfile() {}
}
