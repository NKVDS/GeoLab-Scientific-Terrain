package com.geolab.worldgen.v5.dag.ops;

import java.util.Arrays;

/** Finite solid stocks acted on during accepted warm-bed ice transfers. */
final class CirqueBasalWork {
    // Scenario coefficient in m of rock per m of sliding at the numerical load cap.
    // This dilute-load approximation is uncalibrated, not Hallet's contact-force model.
    private static final double ABRASION_PER_SLIDING_METRE = 1e-4;
    private final double[] alluvial, deposit, talus, basal, floor;
    private final double[] stageCut;
    private final double[] slideX, slideZ, slidingIce;
    private final double maxStageCut;
    private final int side;

    CirqueBasalWork(int side, double[] floor, double[] alluvial, double[] deposit, double[] talus,
                   double[] basal, double maxStageCut) {
        this.side = side;
        this.floor = floor;
        this.alluvial = alluvial;
        this.deposit = deposit;
        this.talus = talus;
        this.basal = basal;
        this.maxStageCut = maxStageCut;
        stageCut = new double[basal.length];
        slideX = new double[basal.length];
        slideZ = new double[basal.length];
        slidingIce = new double[basal.length];
    }

    void beginStage() {
        Arrays.fill(stageCut, 0);
    }

    double cut(int node) {
        return stageCut[node];
    }

    void rebuildGeometry(double[] stageStartRock, double[] rock, double[] ground) {
        for (int i = 0; i < stageCut.length; i++) {
            rock[i] = stageStartRock[i] - stageCut[i];
            ground[i] = rock[i] + (alluvial[i] + deposit[i]) / CirqueWallHistory.SOLID_FRACTION;
        }
    }

    void beginIceStep() {
        Arrays.fill(slideX, 0);
        Arrays.fill(slideZ, 0);
        Arrays.fill(slidingIce, 0);
    }

    void slide(int node, int axis, double acceptedSlidingIce, double slidingMetres) {
        int x = node % side, z = node / side;
        if (x == 0 || z == 0 || x == side - 1 || z == side - 1
                || slidingMetres <= 0 || acceptedSlidingIce <= 0) return;
        // Nonnegative face throughput preserves work on both sides of a divide.
        // Its component norm is a cell-scale proxy, not a resolved basal path.
        if (axis == 0) slideX[node] += slidingMetres;
        else slideZ[node] += slidingMetres;
        slidingIce[node] += acceptedSlidingIce;
    }

    void settleIceStep(double[] bed, double[] startIce, CirqueIceDebris debris) {
        // First-order splitting: all work reads step-start cargo, then that cargo
        // and newly entrained solids follow the accepted transfers in order.
        for (int z = 1; z < side - 1; z++) for (int x = 1; x < side - 1; x++) {
            int node = z * side + x;
            double capacity = Math.min(debris.freeCapacity(node, startIce[node]),
                    CirqueIceDebris.SOLID_LOAD_FRACTION * slidingIce[node]);
            if (capacity > 0) erode(node, bed[node], startIce[node], capacity, debris);
        }
        beginIceStep();
    }

    private void erode(int node, double bed, double ice, double capacity, CirqueIceDebris debris) {
        if (capacity <= 0) return;
        double workDistance = Math.hypot(slideX[node], slideZ[node]);
        double toolFraction = Math.min(1, debris.basalTools(node) / (CirqueIceDebris.SOLID_LOAD_FRACTION * ice));
        double cover = alluvial[node] + deposit[node];
        double riverLoad = Math.min(alluvial[node], capacity);
        double groundLoad = Math.min(deposit[node], capacity - riverLoad);
        double entrained = riverLoad + groundLoad;
        alluvial[node] -= riverLoad;
        deposit[node] -= groundLoad;
        if (talus != null) talus[node] = Math.min(talus[node], deposit[node]);
        debris.entrainBasal(node, entrained);

        double stock = Math.max(0, Math.min(bed - floor[node], maxStageCut) - stageCut[node]);
        double demand = ABRASION_PER_SLIDING_METRE * workDistance * toolFraction
                * CirqueWallHistory.meanExposedBed(cover, entrained);
        double cut = Math.min(stock, Math.min(capacity - entrained, demand));
        stageCut[node] += cut;
        basal[node] += cut;
        // Abrasion fines are cargo. Their immediate reuse as abrasive clasts is unresolved.
        debris.load(node, cut);
    }

    void settleMeltout(CirqueIceDebris debris) {
        debris.settle(deposit, false);
    }
}
