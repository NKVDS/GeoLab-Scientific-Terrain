// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.mainbatch.CirqueErosion.Site;
import com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor;
import com.geolab.worldgen.v6.modules.alpine.AlpineCirqueBasin.Forcing;
import com.geolab.worldgen.v6.modules.alpine.AlpineCirqueBasin.State;
import com.geolab.worldgen.v6.prebatch.V6GeophysicalFieldSampler;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.util.EnumMap;
import java.util.function.IntBinaryOperator;

public final class V6CirqueBasinTest {
    private static final Site SITE = new Site(0, 0, 1, 0, 10, 8, 5, 5, 65, 0, 0);
    private static final Forcing WET = new Forcing(12, 60, -16.0, false, 1.2, 5, 8, 20, 45);

    private V6CirqueBasinTest() {}

    public static void main(String[] args) {
        referenceBasin();
        dryControls();
        topologyControls();
        iceCoverControls();
        drainageDivides();
        naturalBasins();
    }

    private static int reference(int x, int z) {
        int r = Math.max(Math.abs(x), Math.abs(z));
        if (r <= 2) return 5 + r;
        if (z == 0 && x > 2) return Math.min(10, 14 - x);
        if (x == -3 && z == -3) return 3; // only a diagonal touches the lake
        return 14;
    }

    private static AlpineCirqueBasin solve(IntBinaryOperator bed, Forcing forcing) {
        return solve(SITE, bed, forcing);
    }

    private static AlpineCirqueBasin solve(Site site, IntBinaryOperator bed, Forcing forcing) {
        return AlpineCirqueBasin.solve(site, new AlpineCirqueBasin.Terrain() {
            @Override public int bedrockY(int x, int z) {
                return bed.applyAsInt(x, z);
            }

            @Override public Forcing at(int x, int z, int y) {
                return forcing;
            }
        });
    }

    private static void referenceBasin() {
        var b = solve(V6CirqueBasinTest::reference, WET);
        var r = b.report();
        check(r.wet() && r.spillY() == 10 && r.footprintM2() == 25, "Spill on a two-block plateau");
        check(r.capacityM3() == 85 && r.waterM3() == 75 && r.maxDepthM() == 3, "Hypsometry");
        check(r.excavatedM3() == 300 && r.fineSupplyM3() == 19 && r.retainedSiltM3() == 10, "Bounded fine supply");
        check(b.siltAt(0, 0) == 2 && b.siltAt(1, 0) == 1 && b.siltAt(2, 0) == 0, "Silt horizon on variable rock");
        check(!b.wetAt(-3, -3) && !b.wetAt(5, 0), "Diagonal pit or downstream reach flooded");
        check(b.spillwayAt(3, 0) && r.outlet().size() == 7 && r.outlet().getLast().bedrockY() == 5, "Outlet");
        var budget = r.budget();
        check(Math.abs(budget.precipitation() - 30.0) < 1e-9 && Math.abs(budget.evaporation() - 7.5) < 1e-9,
                "P and E use the footprint, in cubic metres");
        check(Math.abs(budget.bankRunoff() - 0.90 * budget.contributingBankM2()) < 1e-9
                && budget.contributingBankM2() > 0 && budget.contributingBankM2() < 20, "Bank collection");
        check(budget.seepage() > 0 && budget.seepage() < 0.2 && r.annualOverflowM3() > 0, "Leakage and surplus");
        var bare = solve(V6CirqueBasinTest::reference, new Forcing(0, 60, -16, false, 1.2, 5, 8, 20, 45));
        check(bare.report().waterM3() == 85 && bare.siltAt(0, 0) == 0, "No erosion, no free silt");
        var full = solve(V6CirqueBasinTest::reference, new Forcing(60, 60, -16, false, 1.2, 5, 8, 20, 45));
        check(full.report().state() == State.INFILLED && full.report().retainedSiltM3() == 85 && full.siltAt(0, 0) == 5
                && !full.wetAt(0, 0) && full.report().waterM3() == 0, "No forced residual sheet of water");
    }

    private static void dryControls() {
        dry(State.PERMEABLE, new Forcing(12, 60, -11.1, false, 1.2, 5, 8, 20, 45));
        dry(State.PERMEABLE, new Forcing(12, 60, -16, true, 1.2, 5, 8, 20, 45));
        dry(State.ARID, new Forcing(12, 60, -16, false, 1.2, 5, 8, -26, 45));
        dry(State.ICE_BOUND, new Forcing(12, 60, -16, false, 1.2, 5, 8, 20, 10));
        dry(State.ICE_BOUND, new Forcing(12, 60, -16, false, 1.2, -10, 8, 20, 45));
        dry(State.WATER_DEFICIT, new Forcing(60, 60, -16, false, 0.15, 20, 8, 20, 45));
        dry(State.WATER_DEFICIT, new Forcing(60, 60, -12.4, false, 1.2, 5, 8, 20, 45));
    }

    private static void dry(State expected, Forcing forcing) {
        var b = solve(V6CirqueBasinTest::reference, forcing);
        var r = b.report();
        check(r.state() == expected && r.capacityM3() == 85 && r.retainedSiltM3() == 0 && r.waterM3() == 0
                && r.annualOverflowM3() == 0 && !b.wetAt(0, 0) && !b.spillwayAt(3, 0),
                "Unexpected water or dam under " + expected);
    }

    private static void iceCoverControls() {
        for (int t:new int[]{-40,-10,5}) {
            var b=AlpineCirqueBasin.solve(SITE,new AlpineCirqueBasin.Terrain() {
                @Override public int bedrockY(int x,int z) { return reference(x,z); }
                @Override public Forcing at(int x,int z,int y) {
                    return new Forcing(12,60,-16,false,1.2,t,8,125,45);
                }
            },true,true,true);
            check(b.report().iceCovered()==(t==-10),"lake ice requires both water and cold");
            check(b.wetAt(0,0)==(t!=-40),"snow with no thaw became lake water");
            if (t==-10) {
                check(!b.surfaceOutlet() && b.report().waterM3()>0,"open flow through lake ice");
                check(b.report().stage().flux().precipitation()<b.report().footprintM2()*1.2,
                        "all snowfall counted as liquid");
            }
        }
    }

    private static void topologyControls() {
        check(solve((x, z) -> 5 - x, WET).report().state() == State.OPEN_BED, "Open flank");
        var fork = solve((x, z) -> x == 4 && z > 0 ? 9 - z : reference(x, z), WET);
        check(fork.spillwayAt(4, 1) && !fork.spillwayAt(5, 0),
                "The steeper outlet should win even when it is longer");
        var belowSeaLevel = solve((x, z) -> reference(x, z) - 1500, WET).report();
        check(belowSeaLevel.wet() && belowSeaLevel.spillY() == -1490 && belowSeaLevel.waterM3() == 75,
                "Signed elevations must not change hydraulic connectivity");
        check(solve((x, z) -> x == 6 && z == 0 ? 10 : reference(x, z), WET).report().state() == State.UNRESOLVED,
                "Uphill secondary sill should not qualify");
        check(solve((x, z) -> x * x + z * z < 81 ? 5 : 12, WET).report().state() == State.UNRESOLVED,
                "Artificial boundary sill");
        check(solve((x, z) -> x == 0 && z == 0 ? 5 : 10, WET).report().state() == State.SMALL_POCKET,
                "Pocket at the resolution limit");
        var plateau = solve(new Site(0, 0, 1, 0, 82, 45, 5, 5, 60, 0, 0),
                (x, z) -> x * x + z * z < 80 * 80 ? 0 : 1, WET).report();
        check(plateau.state() == State.UNRESOLVED && plateau.samples() == AlpineCirqueBasin.MAX_SAMPLES,
                "Budget exhaustion must leave the site dry");
    }

    private static void drainageDivides() {
        // Two equally steep exits. One feeds the lake and the second ends in an external hollow.
        IntBinaryOperator divide = (x, z) -> {
            if (x == -3 && z == 0) return 12;
            if (x == -4 && z == 0) return 13;
            if (x == -4 && z == 1) return 12;
            return reference(x, z);
        };
        var blocked = solve(divide, WET);
        check(blocked.drainsToBasin(-3, 0) && !blocked.drainsToBasin(-4, 0), "Unresolved divide credited");
        // A lower step completes both branches. Credit the shared donor once.
        var joining = solve((x, z) -> x == -3 && z == 1 ? 11 : divide.applyAsInt(x, z), WET);
        var b = joining.report().budget();
        check(joining.drainsToBasin(-4, 0) && joining.drainsToBasin(-4, 1), "Converging ties rejected");
        check(!joining.drainsToBasin(0, 0) && !joining.drainsToBasin(-8, -8), "Rain or external flow counted twice");
        check(Math.abs(b.runoff() - 0.9 * b.runoffAreaM2()) < 1e-9, "Donor double-counted");
    }

    private static void naturalBasins() {
        var module = new GlaciatedAlpineModule();
        var registry = new V6ModuleRegistry().register(module);
        var draft = new V6ClimateDraftSpec("DESIGNATED_SYSTEM", module.moduleId(), "Dc", 42.5, "Im-B", "w",
                "DEEPLY_INCISED_RANGE");
        naturalBasins(module, draft.resolveIdentity(73L,registry,14));
        naturalBasins(module, draft.resolveIdentity(73L,registry,16));
        naturalBasins(module, draft.resolveIdentity(73L,registry));
    }

    private static void naturalBasins(GlaciatedAlpineModule module, com.geolab.worldgen.v6.core.V6WorldIdentity id) {
        var fields = new V6GeophysicalFieldSampler(id, module.designatedEnvelopeFor(
                id.climateThermalCode(), id.moistureClass(), id.mountainSkeleton()), 0);
        var counts = new EnumMap<State, Integer>(State.class);
        int water = 0, sediment = 0;
        int radius=id.usesRangeNetwork() ? 5 : 2;
        for (int cz = -radius; cz < radius; cz++) for (int cx = -radius; cx < radius; cx++) {
            for (Site site : TectonicSkeletonExtractor.cirquesInCell(fields, cx, cz)) {
                var b = AlpineCirqueBasin.resolve(fields, site);
                var r = b.report();
                counts.merge(r.state(), 1, Integer::sum);
                int limit = id.usesAlpineWatersheds() ? (2*(int)site.lengthM()+1) : 0;
                check(r.samples() <= (limit>0 ? limit*limit : AlpineCirqueBasin.MAX_SAMPLES), "Unbounded flood");
                if (!r.wet()) continue;
                if (id.usesAlpineWatersheds()) {
                    check(r.stage()!=null && r.waterY()<=r.spillY(), "Invalid operating stage");
                    if (id.usesRangeNetwork()) check(r.stage().control()!=null && r.stage().supply()!=null
                            && (!r.belowSill() || !r.stage().spills()), "Ungrounded lake stage");
                    else check(r.stage().flux().net()>=0,"Deficit at selected stage");
                    check(r.capacityM3() >= r.waterM3()+r.retainedSiltM3() && r.wetAreaM2()<=r.footprintM2(),
                            "Water exceeds available capacity");
                    check(!r.belowSill() || r.annualOverflowM3()==0, "Sub-sill discharge");
                } else {
                    check(r.budget().net() > 0 && r.capacityM3() == r.waterM3() + r.retainedSiltM3(), "Stage closure");
                    check(!r.outlet().isEmpty(), "Archived receiver missing");
                }
                check(r.excavatedM3() >= r.fineSupplyM3() && r.fineSupplyM3() >= r.retainedSiltM3(), "Silt creation");
                if (!r.outlet().isEmpty())
                    check(r.outlet().getFirst().bedrockY() == r.spillY() && r.outlet().getLast().bedrockY() < r.spillY(),
                            "Missing downstream receiver");
                water += r.waterM3();
                sediment += r.retainedSiltM3();
            }
        }
        check(counts.getOrDefault(State.TARN, 0) >= 2 && counts.containsKey(State.PERMEABLE)
                && water > 3000 && sediment > 100, "Missing natural controls " + counts);
        System.out.println("V6_CIRQUE_BASIN_OK seed=73 sites=" + counts + " water_m3=" + water + " silt_m3=" + sediment);
    }

    private static void check(boolean result, String message) {
        if (!result) throw new AssertionError(message);
    }
}
