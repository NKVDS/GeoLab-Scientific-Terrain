package com.geolab.worldgen.metre;

import com.geolab.worldgen.geology.GeologicalEnvironment;
import com.geolab.worldgen.geology.MaterialRunoff;
import com.geolab.worldgen.geology.SedimentMaterial;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** Raw-bit projection, source/height isolation and shared byte admission, not scientific calibration. */
public final class PlanningPermeabilityMemoTest {
    private static int checks;
    private static final StagedMetrePatch.Bounds BOUNDS = new StagedMetrePatch.Bounds(-8, -8, 17, 17);
    private static void check(boolean value, String why) {
        checks++;
        if (!value) throw new AssertionError(why);
    }
    private static void equal(double expected, double actual, String why) {
        check(Double.doubleToRawLongBits(expected) == Double.doubleToRawLongBits(actual), why);
    }
    private static void rejects(Runnable query) {
        checks++;
        try { query.run(); throw new AssertionError("Missing support rejection"); }
        catch (IllegalArgumentException expected) {}
    }
    private static MetreRegionalEnvironment environment(long seed) {
        return new GeologicalEnvironment(seed, null, true).freeze(seed, BOUNDS, "permeability-regression");
    }
    public static void main(String[] args) {
        System.setProperty("geolab.experimentalPlanningIntegerMemo", "true");
        System.setProperty("geolab.planningPermeabilityMemo", "true");
        for (long seed : new long[]{72, 73, 74, 75}) exact(seed);
        boundariesAndBudgets();
        unknownSource();
        check(PlanningIntegerFieldMemo.globalRetainedBytes() == 0
                && PlanningIntegerFieldMemo.globalActiveScopes() == 0, "Global scopes released");
        System.out.println("PLANNING_PERMEABILITY_MEMO_OK checks=" + checks);
    }
    private static void exact(long seed) {
        var env = environment(seed);
        var dry = env.hostPatch(BOUNDS, 289);
        var ledger = SpatialMetreMaterialLedger.forPatch(dry,
                List.of(new SpatialMetreMaterialLedger.Entry("geolab:geological-substrate", "test", 289, 289)));
        double[] expectedK = new double[289], expectedQ = new double[289];
        for (int z = -8; z <= 8; z++) for (int x = -8; x <= 8; x++) {
            int i = (z + 8) * 17 + x + 8;
            expectedK[i] = MaterialRunoff.permeability(dry, ledger, x, z);
            expectedQ[i] = MaterialRunoff.discharge(dry, ledger, x, z);
        }
        try (var scope = PlanningIntegerFieldMemo.open(env, BOUNDS)) {
            var rebuilt = env.hostPatch(BOUNDS, 289);
            var equivalent = SpatialMetreMaterialLedger.forPatch(rebuilt, ledger.entries());
            for (int repeat = 0; repeat < 2; repeat++)
                for (int z = -8; z <= 8; z++) for (int x = -8; x <= 8; x++) {
                    int i = (z + 8) * 17 + x + 8;
                    equal(expectedK[i], MaterialRunoff.permeability(rebuilt, equivalent, x, z), "Rebuilt exact mineral K");
                    equal(expectedQ[i], MaterialRunoff.discharge(rebuilt, equivalent, x, z), "Unchanged final forcing/order");
                }
            check(scope.statistics().permeabilityHits() >= 289, "Repeated bare-rock scan reuses projection");
            sedimentBypassesWarmRock(env, rebuilt, equivalent, scope);
            var cut = StagedMetrePatch.sampleFinalDry((x,z) -> new StagedMetrePatch.DryColumn(
                    dry.stagedHostHeight(x,z), dry.stagedHeight(x,z) - 1), "permeability-cut", BOUNDS, 289)
                    .withLineage(env.lineage());
            var cutLedger = SpatialMetreMaterialLedger.forPatch(cut, ledger.entries());
            double cutY = cutLedger.mineralSurfaceY(cut, 0, 0);
            long misses = scope.statistics().permeabilityMisses();
            equal(env.sampleAtHeight(0, cutY, 0).permeability(), MaterialRunoff.permeability(cut, cutLedger, 0, 0), "Cut uses reached rock");
            check(scope.statistics().permeabilityMisses() == misses + 1, "Changed mineral height invalidates cell");
            rejects(() -> MaterialRunoff.permeability(cut, ledger, 0, 0));
            for (double y : new double[]{cutY, Math.nextUp(cutY), -0d, 0d, 1100.5}) {
                equal(env.sampleAtHeight(0,y,0).permeability(), PlanningIntegerFieldMemo.exposedPermeability(env,0,y,0), "Exact height key");
                equal(env.sampleAtHeight(0,y,0).permeability(), PlanningIntegerFieldMemo.exposedPermeability(env,0,y,0), "Repeated height key");
            }
            var cancelled = new AtomicBoolean();
            PlanningCancellation.run(cancelled::get, () -> {
                cancelled.set(true);
                try { PlanningIntegerFieldMemo.exposedPermeability(env,0,1100.5,0); throw new AssertionError("Hit bypassed cancellation"); }
                catch (PlanningCancellation.Cancelled expected) { checks++; cancelled.set(false); }
                return null;
            });
        }
    }
    private static void sedimentBypassesWarmRock(MetreRegionalEnvironment env, StagedMetrePatch dry,
            SpatialMetreMaterialLedger bare, PlanningIntegerFieldMemo.Scope scope) {
        var sourceBounds = new StagedMetrePatch.Bounds(-8, -8, 4, 4);
        var erosion = env.stageContinuousProcess((x,z) -> {
            double height = env.height(x,z);
            return new StagedMetrePatch.DryColumn(height, height - 4);
        }, "permeability-sediment-source", sourceBounds, 16, MetreGenerationEvents.Stage.DETACHMENT);
        var source = new MetreErosionInventory.Source("permeability-sediment", erosion);
        var deposit = SpatialMetreMaterialLedger.sampleDeposit(dry, "permeability-cover", source.resource(),
                SpatialMetreMaterialLedger.DepositMaterial.CLAY, .25,
                (x,z) -> dry.stagedHeight(x,z) + (x == 0 && z == 0 ? 1 : 0), 289)
                .withSediment(source, SedimentMaterial.Process.COLLUVIAL, -1);
        SedimentMaterial.verify(List.of(deposit));
        var covered = SpatialMetreMaterialLedger.forPatch(dry, bare.entries(), List.of(deposit));
        MaterialRunoff.permeability(dry, bare, 0, 0);
        var before = scope.statistics();
        var sediment = covered.layersAt(0,0).getLast().sediment();
        check(sediment != null && sediment.sourceFingerprint().equals(
                source.geologicalParticles().orElseThrow().fingerprint()), "Actual source-backed sediment");
        double expectedK = Math.min(1, sediment.conductivityMPerS() / 1e-7);
        var climate = env.climateAtHeight(0, covered.finalSurfaceY(dry,0,0), 0);
        double expectedQ = climate.temperatureC() + com.geolab.worldgen.natural.RegionalParentDrainage.WARM_SEASON_OFFSET_C <= 0
                ? 0 : climate.precipitationMetresPerSecond() * .7 * (1 - .5 * expectedK);
        for (int repeat = 0; repeat < 2; repeat++) {
            equal(expectedK, MaterialRunoff.permeability(dry,covered,0,0), "Sediment conductivity overrides warm rock");
            equal(expectedQ, MaterialRunoff.discharge(dry,covered,0,0), "Actual sediment and final-surface forcing");
        }
        var after = scope.statistics();
        check(before.permeabilityHits() == after.permeabilityHits()
                && before.permeabilityMisses() == after.permeabilityMisses(), "Sediment never enters rock projection memo");
    }
    private static void boundariesAndBudgets() {
        var env = environment(73); var foreign = environment(74);
        var small = new StagedMetrePatch.Bounds(0,0,2,2);
        double y = env.height(0,0), expected = env.sampleAtHeight(0,y,0).permeability();
        try (var outer = PlanningIntegerFieldMemo.open(env, small)) {
            equal(expected, PlanningIntegerFieldMemo.exposedPermeability(env,0,y,0), "Outer first");
            equal(foreign.sampleAtHeight(0,y,0).permeability(), PlanningIntegerFieldMemo.exposedPermeability(foreign,0,y,0), "Foreign source never borrows");
            equal(env.sampleAtHeight(-1,y,-1).permeability(), PlanningIntegerFieldMemo.exposedPermeability(env,-1,y,-1), "Outside scope stays exact");
            try (var inner = PlanningIntegerFieldMemo.open(foreign, small)) {
                equal(expected, PlanningIntegerFieldMemo.exposedPermeability(env,0,y,0), "Nested foreign fallback");
                check(inner.statistics().permeabilityHits() == 0, "No foreign projection cached");
            }
            equal(expected, PlanningIntegerFieldMemo.exposedPermeability(env,0,y,0), "Outer restored");
            check(outer.statistics().permeabilityHits() == 1, "Only lawful outer hit");
            rejects(() -> PlanningIntegerFieldMemo.exposedPermeability(env,env.grid().maxX()+1,y,0));
        }
        for (long maximum : new long[]{0, PlanningIntegerFieldMemo.SCOPE_BYTES + PlanningIntegerFieldMemo.TILE_BYTES}) {
            var budget = new PlanningIntegerFieldMemo.Budget(maximum);
            try (var scope = PlanningIntegerFieldMemo.open(env, small, maximum, budget)) {
                for (int i = 0; i < 2; i++) equal(expected, PlanningIntegerFieldMemo.exposedPermeability(env,0,y,0), "Cap fallback exact");
                check(scope.statistics().permeabilityHits() == 0 && scope.statistics().permeabilityFallbacks() == 2, "Denied projection admission");
                check(budget.peak() <= maximum, "Combined fields never exceed scope/global cap");
            }
            check(budget.retained() == 0, "Denied scope releases all bytes");
        }
        System.setProperty("geolab.planningPermeabilityMemo", "false");
        try (var scope = PlanningIntegerFieldMemo.open(env, small)) {
            for (int i = 0; i < 2; i++) equal(expected, PlanningIntegerFieldMemo.exposedPermeability(env,0,y,0), "Disabled fallback");
            check(scope.statistics().permeabilityHits() == 0, "Disabled scope has no projection storage");
        } finally { System.setProperty("geolab.planningPermeabilityMemo", "true"); }
    }
    private static void unknownSource() {
        var control = new MetreRegionalEnvironment.Control(3024,.9,.2,0,.9,0,0,6,.006,1e-8,.7,0);
        var grid = new MetreRegionalEnvironment.Grid(-16,-16,4,4,16);
        var controls = new ArrayList<MetreRegionalEnvironment.Control>();
        for (int i=0;i<16;i++) controls.add(control);
        int[] reads = {0};
        var custom = MetreRegionalEnvironment.freezeContinuous(84,"permeability-unknown","test",
                MetreRegionalEnvironment.Reference.scientific(),grid,controls,100,
                (x,z) -> { reads[0]++; return control; });
        try (var scope = PlanningIntegerFieldMemo.open(environment(73),BOUNDS)) {
            int before = reads[0];
            for (int i=0;i<2;i++) equal(.9,PlanningIntegerFieldMemo.exposedPermeability(custom,0,1000,0),"Unknown mutable provider fallback");
            check(reads[0] == before+2 && scope.statistics().permeabilityHits() == 0,"Unknown provider re-read");
        }
    }
}
