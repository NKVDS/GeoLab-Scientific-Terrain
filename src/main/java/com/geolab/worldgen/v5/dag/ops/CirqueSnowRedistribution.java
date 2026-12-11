package com.geolab.worldgen.v5.dag.ops;

import java.util.Arrays;

/** Conservative, bounded fresh-snow routing on an equal-area process grid. */
final class CirqueSnowRedistribution {
    static final int HOPS = 3;
    // Routing reads HOPS neighbours plus one ring to determine their gradients.
    static final int HALO = HOPS + 1;
    private static final int[] DX = {1, 1, 0, -1, -1, -1, 0, 1};
    private static final int[] DZ = {0, 1, 1, 1, 0, -1, -1, -1};

    record Result(double[] retainedWater, double[] exportedWater, double truncatedWater,
                  double snowfallWater, double residualWater) {}

    static Result redistribute(int side, double[] surface, double[] annualSnowWater, Runnable checkpoint) {
        return redistribute(side, CirqueWallHistory.SPACING, surface, annualSnowWater, checkpoint);
    }

    static Result redistribute(int side, double spacing, double[] surface, double[] annualSnowWater,
                               Runnable checkpoint) {
        return new Routing(side, spacing, surface, checkpoint).redistribute(annualSnowWater, checkpoint);
    }

    /** Reusable routing geometry. Result arrays remain valid until the next redistribution. */
    static final class Routing {
        private final int side, n;
        private final double[] distance = new double[8];
        private final double[] weights, release, retained, mobile, arrivals, exported;
        private final double[] previousSurface;
        private final boolean[] dirty;
        private boolean geometryValid;

        Routing(int side, double spacing, double[] surface, Runnable checkpoint) {
            if (side < 5 || side > CirqueWallHistory.MAX_SIDE || !Double.isFinite(spacing) || spacing <= 0
                    || surface.length != side * side)
                throw new IllegalArgumentException("cirque snow extent");
            this.side = side;
            for (int d = 0; d < 8; d++) distance[d] = spacing * Math.hypot(DX[d], DZ[d]);
            n = side * side;
            weights = new double[8 * n];
            release = new double[n];
            retained = new double[n];
            mobile = new double[n];
            arrivals = new double[n];
            exported = new double[n];
            previousSurface = new double[n];
            dirty = new boolean[n];
            refreshGeometry(surface, checkpoint);
        }

        void refreshGeometry(double[] surface, Runnable checkpoint) {
            if (surface.length != n) throw new IllegalArgumentException("cirque snow extent");
            boolean full = !geometryValid;
            // A cancelled refresh invalidates the partially updated weights.
            geometryValid = false;
            if (!full) Arrays.fill(dirty, false);
            int changed = 0;
            for (int z = 0; z < side; z++) {
                checkpoint.run();
                for (int x = 0; x < side; x++) {
                    int i = z * side + x;
                    double elevation = surface[i];
                    if (!Double.isFinite(elevation)) throw new IllegalArgumentException("invalid cirque snow at " + i);
                    if (!full && elevation != previousSurface[i]) {
                        changed++;
                        for (int v = Math.max(0, z-1); v <= Math.min(side-1, z+1); v++)
                            Arrays.fill(dirty, v*side + Math.max(0,x-1), v*side + Math.min(side,x+2), true);
                    }
                    previousSurface[i] = elevation;
                }
            }
            if (!full && changed == 0) {
                geometryValid = true;
                return;
            }
            for (int z = 0; z < side; z++) {
                checkpoint.run();
                for (int x = 0; x < side; x++) {
                    int i = z * side + x;
                    if (!full && !dirty[i]) continue;
                    double sum = 0, steepest = 0;
                    for (int d = 0; d < 8; d++) {
                        int nx = x + DX[d], nz = z + DZ[d];
                        if (nx < 0 || nx >= side || nz < 0 || nz >= side) {
                            weights[8 * i + d] = 0;
                            continue;
                        }
                        double gradient = Math.max(0, (surface[i] - surface[nz * side + nx]) / distance[d]);
                        weights[8 * i + d] = gradient;
                        sum += gradient;
                        steepest = Math.max(steepest, gradient);
                    }
                    // Machguth et al. (2006), doi:10.3189/172756406781812285.
                    // Apply its 30--60 degree release fraction to annual fresh snow.
                    // This short-reach approximation omits daily triggering and dynamic runout.
                    release[i] = Math.clamp((Math.toDegrees(Math.atan(steepest)) - 30) / 30, 0, 1);
                    // No snow can depart from a node with zero release.
                    if (release[i] > 0) for (int d = 0; d < 8; d++) weights[8 * i + d] /= sum;
                }
            }
            geometryValid = true;
        }

        Result redistribute(double[] annualSnowWater, Runnable checkpoint) {
            if (!geometryValid) throw new IllegalStateException("cirque snow routing geometry is incomplete");
            if (annualSnowWater.length != n) throw new IllegalArgumentException("cirque snow extent");
            double snowfall = 0;
            Arrays.fill(exported, 0);
            for (int i = 0; i < n; i++) {
                if (!Double.isFinite(annualSnowWater[i]) || annualSnowWater[i] < 0)
                    throw new IllegalArgumentException("invalid cirque snow at " + i);
                mobile[i] = annualSnowWater[i] * release[i];
                retained[i] = annualSnowWater[i] - mobile[i];
                snowfall += annualSnowWater[i];
            }
            for (int hop = 0; hop < HOPS; hop++) {
                checkpoint.run();
                Arrays.fill(arrivals, 0);
                for (int z = 0; z < side; z++) for (int x = 0; x < side; x++) {
                    int i = z * side + x;
                    if (mobile[i] == 0) continue;
                    for (int d = 0; d < 8; d++) {
                        double moved = mobile[i] * weights[8 * i + d];
                        if (moved == 0) continue;
                        arrivals[(z + DZ[d]) * side + x + DX[d]] += moved;
                        exported[i] += moved;
                    }
                }
                for (int i = 0; i < n; i++) {
                    mobile[i] = arrivals[i] * release[i];
                    retained[i] += arrivals[i] - mobile[i];
                }
            }
            // Unresolved runout stays at its last support and is reported separately.
            double truncated = Arrays.stream(mobile).sum();
            for (int i = 0; i < n; i++) retained[i] += mobile[i];
            double residual = Arrays.stream(retained).sum() - snowfall;
            if (Math.abs(residual) > 1e-9 * Math.max(1, snowfall))
                throw new IllegalStateException("cirque snow budget residual " + residual);
            return new Result(retained, exported, truncated, snowfall, residual);
        }
    }

    private CirqueSnowRedistribution() {}
}
