package com.geolab.worldgen.v5.dag.ops;

import java.util.Arrays;

/** Independent source/sink checks; this fixture is deliberately not a horn witness. */
public final class CirqueWallHistoryTest {
    public static void main(String[] args) {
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
    private static double sum(double[] a) { return Arrays.stream(a).sum(); }
    private static void check(boolean ok, String why) { if (!ok) throw new AssertionError(why); }
}
