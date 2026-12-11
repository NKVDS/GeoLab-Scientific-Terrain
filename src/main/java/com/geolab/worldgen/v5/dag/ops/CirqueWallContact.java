package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.S2InheritedRelief;
import java.util.Arrays;

/** Finite transect screen for an intervening rock crest, not a resolved ice margin. */
final class CirqueWallContact implements CirqueWallHistory.WallVisibility {
    private static final int M = CirqueWallHistory.SPACING;
    private final double[] initialRock;
    private final double[] samples;
    private final int minX, minZ, side;
    private final S2InheritedRelief relief;
    private final AntecedentValleyOperator valleys;
    private final int floorY;
    private final Runnable checkpoint;

    CirqueWallContact(CirqueWallHistory.Input input, int minX, int minZ, S2InheritedRelief relief,
                      AntecedentValleyOperator valleys, int floorY, Runnable checkpoint) {
        initialRock = input.bed();
        side = input.side();
        this.minX = minX;
        this.minZ = minZ;
        this.relief = relief;
        this.valleys = valleys;
        this.floorY = floorY;
        this.checkpoint = checkpoint;
        // Cache each pair once. The evolving endpoint displacement is never cached.
        samples = new double[12 * initialRock.length];
        Arrays.fill(samples, Double.NaN);
    }

    @Override public double maxExposedHeight(int toe, int wall, int direction, double[] rock, double toeGround) {
        boolean forward = direction < 4;
        int a = forward ? toe : wall, b = forward ? wall : toe;
        int p = 12 * a + 3 * (direction & 3);
        if (Double.isNaN(samples[p])) {
            int ax = (minX + a % side) * M, az = (minZ + a / side) * M;
            int dx = (b % side - a % side) * (M / 6), dz = (b / side - a / side) * (M / 6);
            for (int k = 0; k < 3; k++)
                samples[p + k] = initialFineRock(ax + (k + 2) * dx, az + (k + 2) * dz);
        }
        double dt = rock[toe] - initialRock[toe], dw = rock[wall] - initialRock[wall];
        double first = samples[p + (forward ? 0 : 2)] + (2 * dt + dw) / 3;
        double middle = samples[p + 1] + (dt + dw) / 2;
        double last = samples[p + (forward ? 2 : 0)] + (dt + 2 * dw) / 3;
        return openHeight(rock[toe], toeGround, first, middle, last, rock[wall]);
    }

    static double openHeight(double toe, double toeGround, double first, double middle, double last, double wall) {
        double barrier = toeGround;
        if (toe > first) barrier = Math.max(barrier, toe);
        if (first > middle) barrier = Math.max(barrier, first);
        if (middle > last) barrier = Math.max(barrier, middle);
        if (last > wall) barrier = Math.max(barrier, last);
        return barrier > toeGround ? Math.max(0, wall - barrier) : Double.POSITIVE_INFINITY;
    }

    static void checkSolidBudget(CirqueWallHistory.Input in, CirqueWallHistory.Result result) {
        double supply = Arrays.stream(in.initialAlluvialSolid()).sum() + Arrays.stream(result.wallCut()).sum()
                + Arrays.stream(result.bedCut()).sum();
        double stored = Arrays.stream(result.remainingAlluvialSolid()).sum() + Arrays.stream(result.depositedSolid()).sum();
        if (Math.abs(supply - stored) > 1e-9 * Math.max(1, supply))
            throw new IllegalStateException("Contact trial lost solid volume: " + (supply - stored) * M * M);
    }

    private double initialFineRock(int x, int z) {
        int gx = Math.floorDiv(x, M), gz = Math.floorDiv(z, M);
        double fx = Math.floorMod(x, M) / (double) M, fz = Math.floorMod(z, M) / (double) M;
        double upper = (1-fx)*valleys.coarseCut(gx, gz, checkpoint)
                + (fx == 0 ? 0 : fx*valleys.coarseCut(gx + 1, gz, checkpoint));
        double lower = fz == 0 ? 0 : (1-fx)*valleys.coarseCut(gx, gz + 1, checkpoint)
                + (fx == 0 ? 0 : fx*valleys.coarseCut(gx + 1, gz + 1, checkpoint));
        double loss = (1-fz)*upper + fz*lower;
        double bed = relief.spectralSplitElevation1m(x,z);
        return bed - Math.min(loss, Math.max(0, bed - floorY));
    }
}
