package com.geolab.worldgen.v5.dag.ops;

import java.util.Arrays;

/** Independent source/sink checks; this fixture is deliberately not a horn witness. */
public final class CirqueWallHistoryTest {
    public static void main(String[] args) {
        CirqueIceTransportTest.verify();
        CirqueSnowRedistributionTest.verify();
        verifyWarmBedWork();
        verifyLocalTalusLayers();
        int side = 13, n = side*side, toe = 6*side + 6;
        double[] z = new double[n], floor = new double[n], skin = new double[n],
                ice = new double[n], frost = new double[n];
        Arrays.fill(z, 160); z[toe] = 80; z[toe+1] = 65; z[toe+2] = 40;
        Arrays.fill(skin, 2); Arrays.fill(frost, 1); ice[toe] = 24;
        for (int i = 0; i < n; i++) floor[i] = z[i] - .6;
        var in = new CirqueWallHistory.Input(side,z,floor,skin,ice,frost);
        var r = CirqueWallHistory.evolve(in, () -> {});
        double cut = 0, received = 0;
        for (int i = 0; i < n; i++) {
            double spent = r.wallCut()[i] + r.bedCut()[i];
            check(spent <= z[i]-floor[i]+1e-12 && spent >= 0, "finite local rock");
            cut += spent; received += r.depositedSolid()[i];
        }
        check(Math.abs(received-cut) < 1e-12 && received > 1, "solid closure");
        check(r.wallCut()[toe-1] > 0 && r.retreatX()[toe-1] < 0, "western wall moved west");
        check(r.wallFromToe(toe,-1,0) == r.wallCut()[toe-1] && r.wallFromToe(toe,1,0) == 0,
                "separate source and outlet directions");
        check(r.peakIce()[toe] == 24 && r.transportedIce()[toe] > 0, "occupied toe discharges ice");
        check(r.depositedSolid()[toe+1] == received && r.bedCut()[toe] > 0, "separate bed and outlet");
        Arrays.fill(in.meltSeason(), .4);
        var sliding = CirqueWallHistory.evolveSliding(in, () -> {});
        check(sum(sliding.bedCut())>0 && sliding.peakIce()[toe+1]>0, "flow extends onto the receiving bed");
        check(sum(sliding.depositedSolid())>0 && sliding.depositedSolid()[toe+2]>0, "downhill debris transport");
        check(Math.abs(sum(sliding.wallCut())+sum(sliding.bedCut())-sum(sliding.depositedSolid()))<1e-9,
                "sliding pulse lost mineral volume");
        for (int i = 0; i<n; i++)
            check(sliding.depositedSolid()[i]>=0 && sliding.wallCut()[i]+sliding.bedCut()[i]<=z[i]-floor[i]+1e-10,
                    "sliding pulse exceeded mineral inventory");
        Arrays.fill(in.meltSeason(), 0);
        var cold = CirqueWallHistory.evolveSliding(in, () -> {});
        check(sum(cold.transportedIce())>0 && sum(cold.bedCut())==0, "cold bed allows ice movement without sliding erosion");
        verifyBasalThermalGate(in, toe);
        Arrays.fill(ice, 0);
        var dry = CirqueWallHistory.evolve(in, () -> {});
        double[][] dryArrays = {dry.wallCut(), dry.bedCut(), dry.depositedSolid(), dry.peakIce(),
                dry.transportedIce(), dry.retreatX(), dry.retreatZ(), dry.wallByToeDirection()};
        for (int i = 0; i < dryArrays.length; i++) {
            check(dryArrays[i].length == (i == 7 ? n*8 : n), "ice-free result extent");
            check(sum(dryArrays[i]) == 0, "ice-free result is zero");
            for (int j = 0; j < i; j++) check(dryArrays[i] != dryArrays[j], "ice-free arrays are independent");
        }
        Arrays.fill(ice, 24);
        for (int i = 0; i < n; i++) { z[i] = 160 - 3*(i%side); floor[i] = z[i]-1; }
        var plane = CirqueWallHistory.evolve(in, () -> {});
        check(sum(plane.peakIce()) == 0 && sum(plane.wallCut()) == 0, "plane is not a hollow");
        System.out.printf("CIRQUE_WALL_HISTORY_OK solid_m3=%.6f west_wall_cut_m=%.6f%n",
                cut*CirqueWallHistory.SPACING*CirqueWallHistory.SPACING, r.wallCut()[toe-1]);
    }

    private static void verifyLocalTalusLayers() {
        double[] accepted = new double[3];
        double filled = CirqueTalusAdmission.fill(new double[]{1.6, .001, .7}, new double[]{2, .2, 0}, accepted);
        check(Math.abs(accepted[0]-1.6)<1e-12 && accepted[1]>0 && accepted[1]<.001 && accepted[2]==0,
                "a small low donor must not cap higher-wall debris");
        check(Math.abs(filled-sum(accepted))<1e-12, "layered toe receipt must equal source debits");
        double low = accepted[1];
        filled = CirqueTalusAdmission.fill(new double[]{.7, .001, 1.6}, new double[]{0, .2, 2}, accepted);
        check(Math.abs(accepted[2]-1.6)<1e-12 && Math.abs(accepted[1]-low)<1e-12
                && Math.abs(filled-sum(accepted))<1e-12, "donor order must not set priority");
        filled = CirqueTalusAdmission.fill(new double[]{1, 1, 1}, new double[]{.3, .3, .9}, accepted);
        check(Math.abs(filled-.9)<1e-12 && Math.abs(accepted[0]-.1)<1e-12
                && accepted[0]==accepted[1] && Math.abs(accepted[2]-.7)<1e-12, "equal ceilings share the same band");
        check(CirqueTalusAdmission.fill(new double[]{0,0,0}, new double[]{1,2,3}, accepted)==0
                && sum(accepted)==0, "scratch receipts cannot leak to the next toe");
    }

    private static void verifyWarmBedWork() {
        check(CirqueWallHistory.orthogonalWork(new double[]{3, 4, 0, 0}, 0) == 5,
                "split directions represent diagonal work, not two independent paths");
        check(CirqueWallHistory.orthogonalWork(new double[]{3, 0, 3, 0}, 0) == 6,
                "a direction reversal must not cancel work on the bed");
        double cover = CirqueWallHistory.SOLID_FRACTION;
        double exposed = CirqueWallHistory.meanExposedBed(cover, cover);
        check(Math.abs(exposed + Math.expm1(-1)) < 1e-12
                && CirqueWallHistory.meanExposedBed(cover, 0) == Math.exp(-1),
                "evacuated cover exposes only part of the pulse");

        int side = 13, n = side * side;
        double[] bed = new double[n], floor = new double[n], ice = new double[n], air = new double[n],
                alluvial = new double[n], zero = new double[n];
        for (int i = 0; i < n; i++) {
            bed[i] = 300 - 12 * (i % side + i / side);
            floor[i] = bed[i] - 4;
        }
        Arrays.fill(ice, 20);
        Arrays.fill(air, 1);
        Arrays.fill(alluvial, .001);
        var input = new CirqueWallHistory.Input(side, bed, floor, zero, ice, zero, zero,
                air, zero, alluvial, null, null, null);
        var previous = warmBedFixture(input, false);
        var updated = warmBedFixture(input, true);
        check(sum(updated.bedCut()) > sum(previous.bedCut()) && sum(updated.remainingAlluvialSolid()) < sum(alluvial),
                "accepted diagonal warm sliding affects actual bedrock and sediment");
        for (int i = 0; i < n; i++)
            check(updated.wallCut()[i] + updated.bedCut()[i] <= bed[i] - floor[i] + 1e-12,
                    "warm sliding cannot cut through the available rock");
        check(Math.abs(sum(updated.wallCut()) + sum(updated.bedCut()) + sum(alluvial)
                - sum(updated.remainingAlluvialSolid()) - sum(updated.depositedSolid())) < 1e-9,
                "warm sliding sediment and rock must close the solid budget");

        Arrays.fill(air, -25);
        var frozen = warmBedFixture(input, true);
        var frozenPrevious = warmBedFixture(input, false);
        check(sum(frozen.transportedIce()) > 0 && sum(frozen.bedCut()) == 0
                && Arrays.equals(frozen.remainingAlluvialSolid(), alluvial)
                && Arrays.equals(frozen.wallCut(), frozenPrevious.wallCut())
                && Arrays.equals(frozen.depositedSolid(), frozenPrevious.depositedSolid()),
                "deforming cold ice is not basal sliding or sediment transport");
        System.out.printf(java.util.Locale.ROOT,
                "CIRQUE_WARM_BED_WORK_OK legacy_cut_m=%.8f updated_cut_m=%.8f cold_cut_m=%.8f%n",
                sum(previous.bedCut()), sum(updated.bedCut()), sum(frozen.bedCut()));
    }

    private static CirqueWallHistory.Result warmBedFixture(CirqueWallHistory.Input input, boolean updated) {
        return CirqueWallHistory.evolveSynchronousIceRock(input, () -> {}, null, 0, 0, null,
                true, true, true, true, true, true, true, true, true, true, updated);
    }

    private static void verifyBasalThermalGate(CirqueWallHistory.Input in, int toe) {
        int n = in.bed().length;
        double[] coldMeanC = new double[n];
        var thermal = new CirqueWallHistory.Input(in.side(), in.bed(), in.floor(), in.fractureDepth(), in.coldIce(),
                in.frostActivity(), in.meltSeason(), coldMeanC);
        Arrays.fill(coldMeanC, -5);
        var frozen = CirqueWallHistory.evolveThermalSliding(thermal, () -> {});
        check(frozen.occupiedStages()[toe] > 0 && frozen.temperateStages()[toe] == 0
                && frozen.maxBasalMarginC()[toe] < 0 && sum(frozen.bedCut()) == 0, "frozen grounded bed");
        Arrays.fill(coldMeanC, -.05);
        var warm = CirqueWallHistory.evolveThermalSliding(thermal, () -> {});
        check(warm.temperateStages()[toe] > 0 && warm.maxBasalMarginC()[toe] > 0 && warm.bedCut()[toe] > 0,
                "occupied ice reaching pressure melt can slide even with no prescribed melt season");
        check(warm.occupiedStages()[0] == 0 && warm.temperateStages()[0] == 0
                && Double.isNaN(warm.maxBasalMarginC()[0]), "no basal temperature without ice");
        check(Math.abs(sum(warm.wallCut()) + sum(warm.bedCut()) - sum(warm.depositedSolid())) < 1e-9,
                "thermally gated history closes the solid budget");
        check(CirqueWallHistory.basalMarginC(-.42, 20, 20) > 0
                && CirqueWallHistory.basalMarginC(-.42, 20, 10) < 0, "actual ice thickness controls basal warming");
        check(CirqueWallHistory.basalMarginC(-.42, 40, 20) < 0, "surface uplift cools the thermal boundary");
        double[] deepFloor=in.bed().clone(), smallBlocks=new double[n];
        for (int i=0; i<n; i++) deepFloor[i]-=100;
        Arrays.fill(smallBlocks,.01);
        Arrays.fill(coldMeanC,-5);
        var repeated=new CirqueWallHistory.Input(in.side(),in.bed(),deepFloor,smallBlocks,in.coldIce(),
                in.frostActivity(),in.meltSeason(),coldMeanC);
        var accumulated=CirqueWallHistory.evolveThermalSliding(repeated,()->{});
        var oneBlockPerStage=CirqueWallHistory.evolveSliding(repeated,()->{});
        check(sum(accumulated.wallCut())>sum(oneBlockPerStage.wallCut())*2,
                "effective exposure must release successive fracture blocks");
        check(Math.abs(sum(accumulated.wallCut())+sum(accumulated.bedCut())-sum(accumulated.depositedSolid()))<1e-9,
                "successive fracture events close the mineral inventory");
    }

    private static double sum(double[] a) { return Arrays.stream(a).sum(); }
    private static void check(boolean ok, String why) { if (!ok) throw new AssertionError(why); }
}
