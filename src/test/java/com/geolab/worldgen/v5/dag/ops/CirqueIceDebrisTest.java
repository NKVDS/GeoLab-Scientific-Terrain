package com.geolab.worldgen.v5.dag.ops;

import java.util.Arrays;

final class CirqueIceDebrisTest {
    static void verify() {
        // The sill rises 24 m, but the loaded ice is initially 80 m thick.
        double crossed = overSill(80, 2, true);
        require(crossed > 0 && crossed < 2, "cargo must cross the bed sill only with accepted ice");
        require(overSill(24, 1, true) == 0, "equal ice surface elevations cannot exchange cargo");
        require(overSill(80, 2, false) == 0, "crossing without melt must not settle cargo");
        verifyRetreatingToe();
        System.out.printf(java.util.Locale.ROOT, "CIRQUE_ICE_CARGO_OK over_sill_solid_m=%.6f%n", crossed);
    }

    private static void verifyRetreatingToe() {
        int side = 7, n = side * side, toe = 3 * side + 3, wall = toe - 1;
        double[] bed = new double[n], floor = new double[n], skin = new double[n], frost = new double[n],
                supply = new double[n], melt = new double[n],
                zero = new double[n], air = new double[n], cohesion = new double[n];
        double[] section = {140, 140, 140, 0, -25, -50, -75};
        for (int i = 0; i < n; i++) {
            bed[i] = section[i % side];
            floor[i] = bed[i] - 10;
        }
        skin[wall] = 1;
        frost[wall] = .5;
        supply[toe] = 80;
        Arrays.fill(melt, 640);
        Arrays.fill(air, -25);
        Arrays.fill(cohesion, 1e6);
        var accumulation = new CirqueWallHistory.Input(side, bed, floor, skin, supply, zero, zero, air, cohesion);
        var retreat = new CirqueWallHistory.Input(side, bed, floor, skin, zero, frost, zero, air, cohesion,
                null, melt);
        var stable = new CirqueWallHistory.Input(side, bed, floor, skin, supply, frost, zero, air, cohesion);
        var dry = new CirqueWallHistory.Input(side, bed, floor, skin, zero, frost, zero, air, cohesion);
        var initial = CirqueIceTransport.evolveSplitMobility(accumulation, bed, zero, CirqueIceTransport.STEP_YEARS,
                0, 0, bed, true, true, () -> {});
        var pulse = CirqueIceTransport.evolveSplitMobility(retreat, bed, initial.ice(), CirqueIceTransport.STEP_YEARS,
                0, 0, bed, true, true, () -> {});
        require(pulse.ice()[toe] == 0 && pulse.outgoing()[4 * toe] > 0 && pulse.exposedFaceMetreYears()[8 * toe + 4] > 0,
                "retreat control must have within-stage flow and exposure, but no final toe ice");
        var legacy = CirqueWallHistory.evolveSynchronousIceRock(accumulation, () -> {}, null, 0, 0,
                epoch -> epoch == 0 ? accumulation : retreat, true, true, false, true, true, true, true, true, true);
        var flowing = CirqueWallHistory.evolveSynchronousIceRock(stable, () -> {}, null, 0, 0,
                null, true, true, false, true, true, true, true, true, true);
        var noIce = CirqueWallHistory.evolveSynchronousIceRock(dry, () -> {}, null, 0, 0,
                null, true, true, false, true, true, true, true, true, true);
        require(legacy.transportedIce()[toe] > 0 && legacy.wallFromToe(toe, -1, 0) == 0,
                "legacy end-of-stage cargo cap suppresses the exposed wall after retreat");
        require(flowing.wallFromToe(toe, -1, 0) > 0 && noIce.wallCut()[wall] == 0,
                "controls must distinguish a flowing toe from a dry rock wall");
        var talus = CirqueWallHistory.evolveSynchronousIceRock(accumulation, () -> {}, null, 0, 0,
                epoch -> epoch == 0 ? accumulation : retreat, true, true, false, true, true, true, true, true, true, true);
        var stableTalus = CirqueWallHistory.evolveSynchronousIceRock(stable, () -> {}, null, 0, 0,
                null, true, true, false, true, true, true, true, true, true, true);
        var dryTalus = CirqueWallHistory.evolveSynchronousIceRock(dry, () -> {}, null, 0, 0,
                null, true, true, false, true, true, true, true, true, true, true);
        double wallCut = talus.wallFromToe(toe, -1, 0);
        require(wallCut > 0 && talus.flowEvidence().wallStages(toe, -1, 0) == 2,
                "record the actual wall debit in the retreat phase");
        require(Math.abs(talus.depositedSolid()[toe] - wallCut) < 1e-12
                        && talus.retreatTalusSolid()[toe] == talus.depositedSolid()[toe],
                "fall must stay at the bare toe, not cross an ice edge retroactively");
        require(Arrays.stream(talus.bedCut()).sum() == 0, "cold retreat is not basal abrasion");
        require(Math.abs(Arrays.stream(talus.wallCut()).sum() - Arrays.stream(talus.depositedSolid()).sum()) < 1e-12,
                "rockfall must conserve solid volume");
        require(bed[toe] + talus.depositedSolid()[toe] / CirqueWallHistory.SOLID_FRACTION
                < bed[wall] - talus.wallCut()[wall], "talus must not fill above its source wall");
        require(Arrays.equals(flowing.wallCut(), stableTalus.wallCut())
                        && Arrays.equals(flowing.depositedSolid(), stableTalus.depositedSolid())
                        && Arrays.stream(stableTalus.retreatTalusSolid()).sum() == 0,
                "preserve stable-ice wall and cargo behavior");
        require(Arrays.stream(dryTalus.wallCut()).sum() == 0 && Arrays.stream(dryTalus.depositedSolid()).sum() == 0,
                "a dry wall without a glacial history cannot create glacial talus");
        System.out.printf(java.util.Locale.ROOT,
                "CIRQUE_RETREAT_TALUS toe_out_m=%.6f exposed_face_m_years=%.6f old_wall_cut_m=%.6f "
                        + "stable_cut_m=%.6f new_wall_cut_m=%.6f local_solid_m=%.6f%n",
                pulse.outgoing()[4 * toe], pulse.exposedFaceMetreYears()[8 * toe + 4],
                legacy.wallFromToe(toe, -1, 0), flowing.wallFromToe(toe, -1, 0), wallCut, talus.depositedSolid()[toe]);
    }

    private static double overSill(double sourceIce, double sourceSolid, boolean ablate) {
        double[] bed = {0, 24, 0, 24}, initial = {sourceIce, 0, sourceIce, 0};
        double[] zero = new double[4], ablation = {0, sourceIce, 0, sourceIce};
        double[] air = {-10, -10, -10, -10};
        var input = new CirqueWallHistory.Input(2, bed, bed, zero, zero, zero, zero, air, null, null,
                ablate ? ablation : zero);
        var heat = new CirqueIceHeat(4);
        heat.initialize(0, -10);
        heat.initialize(2, -10);
        var debris = new CirqueIceDebris(4);
        debris.load(0, sourceSolid);
        debris.load(2, sourceSolid);
        var result = CirqueIceTransport.evolveSplitMobility(input, bed, initial, RetreatGroundOperator.COLD_PULSE_YEARS,
                0, 0, null, true, false, heat, debris, () -> {});
        double[] till = new double[4];
        debris.settle(till, false);
        double exported = till[1];
        double expected = sourceSolid * result.outgoing()[0] / sourceIce;
        require(till[0] == 0 && till[2] == 0, "cargo in unablated source ice cannot settle");
        require(Math.abs(exported - (ablate ? expected : 0)) < 1e-12, "meltout must debit accepted cargo");
        require(Arrays.stream(result.warmSlideMetres()).sum() == 0, "cold ice can carry debris without basal slip");
        debris.settle(till, true);
        require(Math.abs(Arrays.stream(till).sum() - 2 * sourceSolid) < 1e-12, "postglacial solid mass closure");
        require(Math.abs(till[1] - expected) < 1e-12, "remaining ancient material must melt out where it ended");
        double[] drained = till.clone();
        debris.settle(till, true);
        require(Arrays.equals(till, drained), "repeated projection cannot duplicate meltout");
        return exported;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
