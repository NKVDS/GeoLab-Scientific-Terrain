package com.geolab.worldgen.v5.dag.ops;

import java.util.Arrays;

final class CirqueSourceProfileTest {
    private static final int SIDE = 2 * (CirqueWallHistory.CATCHMENT_HALO + CirqueSummitSources.RADIUS
            + CirqueSourceProfile.OUTLET_REACH) + 5;
    private static final int CENTRE = (SIDE / 2) * (SIDE + 1);

    static void verify() {
        int n = SIDE * SIDE, toe = CENTRE + 2;
        double[] bed = new double[n], flow = new double[n];
        Arrays.fill(bed, 105);
        bed[CENTRE] = 145;
        for (int step : new int[]{1, SIDE, -1, -SIDE}) {
            bed[CENTRE + step] = 107;
            for (int i = 2; i <= 4; i++) {
                bed[CENTRE + i * step] = 94 - 2 * i;
                flow[CENTRE + i * step] = 10;
            }
            bed[CENTRE + 5 * step] = 89;
            bed[CENTRE + 6 * step] = 69;
        }
        var lipped = CirqueSourceProfile.measure(SIDE, CENTRE, toe, -1, 0, i -> bed[i], flow);
        require(lipped != null && lipped.lipRise() == 3 && lipped.outletDrop() == 20
                && lipped.mouth() == CENTRE + 5, "gentle floor and low lip");
        var gates = java.util.EnumSet.noneOf(CirqueSourceProfile.Gate.class);
        require(lipped.equals(CirqueSourceProfile.measure(SIDE, CENTRE, toe, -1, 0, i -> bed[i], flow, gates::add))
                && gates.equals(java.util.EnumSet.allOf(CirqueSourceProfile.Gate.class)),
                "trace must expose every gate without altering the accepted profile");
        bed[toe + 3] = 84;
        var open = CirqueSourceProfile.measure(SIDE, CENTRE, toe, -1, 0, i -> bed[i], flow);
        require(open != null && open.lipRise() == 0, "open outlet without a sill");
        require(lipped.sharesHollow(open, SIDE, i -> bed[i]), "same hollow must not count twice");
        var other = CirqueSourceProfile.measure(SIDE, CENTRE, CENTRE + 2 * SIDE, 0, -1, i -> bed[i], flow);
        require(other != null && !open.sharesHollow(other, SIDE, i -> bed[i]), "separate cirque");
        int northEast = 1 - SIDE, farToe = CENTRE + 5 * northEast;
        for (int i = 0; i < 3; i++) {
            bed[farToe + i * northEast] = 80 - i;
            flow[farToe + i * northEast] = 10;
        }
        bed[farToe + 3 * northEast] = 77;
        bed[farToe + 4 * northEast] = 60;
        require(CirqueSourceProfile.measure(SIDE, CENTRE, farToe, -1, 1, i -> bed[i], flow) != null,
                "the mouth may lie outside the summit search ring, including on diagonal profiles");

        rejectWithChange(bed, flow, toe, toe - 1, 104, "gentle back slope");
        rejectWithChange(bed, flow, toe, toe + 1, 78, "single niche followed by a steep chute");
        rejectWithChange(bed, flow, toe, toe + 1 + SIDE, 86, "one-sided terrace");
        rejectWithChange(bed, flow, toe, toe + 4, 91, "closed hollow");
        double downstream = bed[toe + 4];
        bed[toe + 4] = 91;
        gates.clear();
        require(CirqueSourceProfile.measure(SIDE, CENTRE, toe, -1, 0, i -> bed[i], flow, gates::add) == null
                && gates.contains(CirqueSourceProfile.Gate.ENCLOSED_FLOOR)
                && !gates.contains(CirqueSourceProfile.Gate.OPEN_OUTLET), "trace must isolate a missing outlet");
        bed[toe + 4] = downstream;
        flow[toe + 2] = 0;
        require(CirqueSourceProfile.measure(SIDE, CENTRE, toe, -1, 0, i -> bed[i], flow) == null,
                "one ice contact is not an occupied floor");
        flow[toe + 2] = 10;

        double[] zero = new double[n], cut = new double[n], receipts = new double[8 * n];
        int[] steps = {1, SIDE, -1, -SIDE}, wallDirections = {4, 6, 0, 2};
        for (int j = 0; j < steps.length; j++) {
            cut[CENTRE + steps[j]] = 2;
            receipts[8 * (CENTRE + 2 * steps[j]) + wallDirections[j]] = 2;
        }
        var in = new CirqueWallHistory.Input(SIDE, bed, zero, zero, zero, zero, zero, null);
        var result = new CirqueWallHistory.Result(cut, zero, zero, zero, flow, zero, zero,
                receipts, new int[n], new int[n], zero, zero);
        var window = new SeededCirqueHistory.Window(0, 0, in, result);
        var candidates = CirqueSummitSources.find(window, SIDE / 2, SIDE / 2, 1, 1,
                CirqueSummitSources.SourceMode.CIRQUE_PROFILES);
        require(candidates.size() == 1 && candidates.getFirst().walls().size() == 4, "four distinct cirques");
        for (int j : new int[]{0, 2}) receipts[8 * (CENTRE + 2 * steps[j]) + wallDirections[j]] = 0;
        require(CirqueSummitSources.find(window, SIDE / 2, SIDE / 2, 1, 1,
                CirqueSummitSources.SourceMode.CIRQUE_PROFILES).isEmpty(),
                "uncredited hollows cannot produce a horn candidate");
        System.out.println("CIRQUE_PROFILE_OK four_faces=1 open_and_lipped=2 negative_controls=6");
    }

    private static void rejectWithChange(double[] bed, double[] flow, int toe, int node, double next, String message) {
        double before = bed[node];
        bed[node] = next;
        require(CirqueSourceProfile.measure(SIDE, CENTRE, toe, -1, 0, i -> bed[i], flow) == null, message);
        bed[node] = before;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
