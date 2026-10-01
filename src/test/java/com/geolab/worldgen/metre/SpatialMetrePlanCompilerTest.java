package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ExhibitSelection;
import java.util.ArrayList;
import java.util.List;

/** Direct contract test: stable 5k identities and no denominator shrink on missing candidates. */
public final class SpatialMetrePlanCompilerTest {
    public static void main(String[] args) {
        var slots = slots();
        var parent = new SpatialMetrePlanCompiler.Parent("parent-a",
                new StagedMetrePatch.Bounds(0, 0, 100, 50), "catchment-a", "recharge-a", slots);
        var frozen = SpatialMetrePlanCompiler.freeze(7L, -2048, 6144, 10_000,
                "deps", new SpatialMetrePlanCompiler.Criteria(8, 1), List.of(parent));
        var frozenAgain = SpatialMetrePlanCompiler.freeze(7L, -2048, 6144, 10_000,
                "deps", new SpatialMetrePlanCompiler.Criteria(8, 1), List.of(parent));
        check(frozen.planIds().size() == 5_000, "large closed domain remains supported");
        check(frozen.planIds().equals(frozenAgain.planIds()), "same frozen support yields stable plan identities");
        rejects(() -> frozen.compile(List.of()), "missing candidates preserve the full denominator and block");
        var overlap = new ArrayList<>(slots);
        overlap.set(4_999, new SpatialMetrePlanCompiler.Slot("different-id",
                new StagedMetrePatch.Bounds(0, 0, 1, 1)));
        rejects(() -> new SpatialMetrePlanCompiler.Parent("overlap",
                new StagedMetrePatch.Bounds(0, 0, 100, 50), "catchment", "recharge", overlap),
                "overlapping supports are rejected");
        rejects(() -> new SpatialMetrePlanCompiler.Parent("incomplete",
                new StagedMetrePatch.Bounds(0, 0, 100, 50), "catchment", "recharge", slots.subList(0, 4_999)),
                "incomplete 5k denominator is rejected");

        // A candidate cannot enter the finite pool without explicit material
        // evidence bound to the exact frozen metre patch.
        var dry = StagedMetrePatch.sample(materialNetwork(), (x, z) -> 2200,
                "spatial-material-test", new StagedMetrePatch.Bounds(0, 0, 1, 1), 1);
        var missing = new SpatialMetrePlanCompiler.Geometry("cell-0-0", "alternative-a", dry, null);
        rejects(() -> frozen.compile(List.of(missing)), "missing material witness blocks candidate validation");
        var mismatched = new SpatialMetreMaterialLedger(new StagedMetrePatch.Bounds(1, 0, 1, 1),
                dry.witness().patchFingerprint(),
                List.of(new SpatialMetreMaterialLedger.Entry("rock", "measured-rock", 1, 1)));
        rejects(() -> frozen.compile(List.of(new SpatialMetrePlanCompiler.Geometry(
                "cell-0-0", "alternative-a", dry, null, mismatched))),
                "material witness from another support blocks candidate validation");
        var bound = SpatialMetreMaterialLedger.forPatch(dry,
                List.of(new SpatialMetreMaterialLedger.Entry("rock", "measured-rock", 1, 1)));
        check(bound.binds(dry), "material witness binds the exact sampled patch");
        check(!bound.fingerprint().isBlank(), "material witness has a stable identity");
        verifyFiveMultiples();
        verifyMeasuredDepositResources();
        System.out.println("SPATIAL_METRE_PLAN_COMPILER_TEST_OK");
    }

    private static void verifyFiveMultiples() {
        for (int count : new int[]{5, 15, 20}) {
            var spatial = new ArrayList<SpatialMetrePlanCompiler.Slot>();
            for (int i = 0; i < count; i++) spatial.add(new SpatialMetrePlanCompiler.Slot("slot-" + i,
                    new StagedMetrePatch.Bounds(i * 2, 0, 2, 1)));
            var parent = new SpatialMetrePlanCompiler.Parent("closed-" + count,
                    new StagedMetrePatch.Bounds(0, 0, count * 2, 1),
                    "synthetic-catchment", "synthetic-recharge", spatial);
            var frozen = SpatialMetrePlanCompiler.freeze(9L, -2048, 6144, 10_000,
                    "synthetic-deps", new SpatialMetrePlanCompiler.Criteria(8, 1), List.of(parent));
            var geometries = new ArrayList<SpatialMetrePlanCompiler.Geometry>();
            for (var slot : spatial) for (int variant = 0; variant < 2; variant++) {
                final double relief = variant == 0 ? 1 : 10;
                var patch = StagedMetrePatch.sampleFinalDry((x, z) ->
                        new StagedMetrePatch.DryColumn(2300, 2200 + (x - slot.support().minX()) * relief),
                        "synthetic-geometry/" + slot.id() + "/" + variant, slot.support(), 2);
                var ledger = SpatialMetreMaterialLedger.forPatch(patch, List.of(
                        new SpatialMetreMaterialLedger.Entry("substrate", "synthetic-column-observation", 2, 2)));
                geometries.add(new SpatialMetrePlanCompiler.Geometry(slot.id(), "variant-" + variant, patch, null, ledger));
            }
            var compiled = frozen.compile(geometries);
            check(compiled.result().status() == com.geolab.worldgen.exhibit.ExhibitSelection.Status.FEASIBLE_FOR_POOL,
                    "positive five-multiple is solvable: " + count);
            check(compiled.result().selected().size() == count, "denominator is exact");
            check(compiled.result().selected().values().stream().filter(c -> c.outcome().special()).count() == count * 2 / 5,
                    "observed final geometry settles exact 3:2, not a random role");
            var reversed = new ArrayList<>(geometries);
            java.util.Collections.reverse(reversed);
            check(compiled.result().selectionDigest().equals(frozen.compile(reversed).result().selectionDigest()),
                    "candidate enumeration order cannot change settlement");
            var incomplete = geometries.stream().filter(g -> !g.slotId().equals(spatial.get(0).id())).toList();
            rejects(() -> frozen.compile(incomplete), "missing plan cannot shrink denominator");
        }
        for (int count : new int[]{0, 4, 6}) {
            var slots = new ArrayList<SpatialMetrePlanCompiler.Slot>();
            for (int i = 0; i < count; i++) slots.add(new SpatialMetrePlanCompiler.Slot("invalid-" + i,
                    new StagedMetrePatch.Bounds(i, 0, 1, 1)));
            rejects(() -> new SpatialMetrePlanCompiler.Parent("invalid", new StagedMetrePatch.Bounds(0, 0, Math.max(1, count), 1),
                    "synthetic-catchment", "synthetic-recharge", slots), "empty/non-five domain rejected");
        }
    }

    private static void verifyMeasuredDepositResources() {
        var spatial = new ArrayList<SpatialMetrePlanCompiler.Slot>();
        for (int i = 0; i < 5; i++) spatial.add(new SpatialMetrePlanCompiler.Slot("resource-slot-" + i,
                new StagedMetrePatch.Bounds(i * 2, 0, 2, 1)));
        var parent = new SpatialMetrePlanCompiler.Parent("resource-domain", new StagedMetrePatch.Bounds(0, 0, 10, 1),
                "measured-catchment", "measured-recharge", spatial);
        var sourcePatch = StagedMetrePatch.sampleFinalDry((x, z) -> new StagedMetrePatch.DryColumn(2205, 2200),
                "independently-measured-source", spatial.get(0).support(), 2);
        var source = new MetreErosionInventory.Source("transport-source", sourcePatch);
        var inventory = new MetreErosionInventory(List.of(source));
        var frozen = SpatialMetrePlanCompiler.freeze(9L, -2048, 6144, 10_000, "resource-deps",
                new SpatialMetrePlanCompiler.Criteria(8, 1), List.of(parent), inventory);
        check(frozen.supplies().get(source.resource()) == 10, "stock is measured removal, not deposit demand");
        var feasible = resourceCandidates(spatial, sourcePatch, source.resource(), 1);
        var compiled = frozen.compile(feasible);
        check(compiled.result().status() == com.geolab.worldgen.exhibit.ExhibitSelection.Status.FEASIBLE_FOR_POOL,
                "real measured stock exactly funds selected measured deposits");
        long selectedDebit = compiled.result().selected().values().stream()
                .mapToLong(c -> c.outcome().demand().get(source.resource())).sum();
        check(selectedDebit == 10, "each candidate debits ceiling of measured bulk times solid fraction");
        check(compiled.contract().supplies().equals(inventory.supplies()), "contract carries the independent inventory unchanged");
        var bindings = compiled.bindings();
        var nativeSource = NativeMetreColumnSource.bind(compiled.world(), compiled.contract(), compiled.provider(), bindings);
        var finalColumn = nativeSource.column(0, 0);
        check(finalColumn.solidTopY() == 2201 && finalColumn.substrateTopY() == 2200
                        && finalColumn.surfaceY() == 2201 && finalColumn.deposits().size() == 1,
                "funded frozen deposit produces the exact final top and native interval");
        check(finalColumn.deposits().get(0).minY() == 2201 && finalColumn.deposits().get(0).maxY() == 2201
                        && finalColumn.deposits().get(0).material() == SpatialMetreMaterialLedger.DepositMaterial.CLAY,
                "native deposit preserves explicit material and inclusive block interval");
        check(finalColumn.density(2201) > 0 && finalColumn.density(2202) < 0
                        && compiled.column(0, 0).solidTopY() == finalColumn.solidTopY(),
                "density and final compiled surface use the same deposit top");
        var stripped = new ArrayList<>(bindings);
        var original = stripped.get(0);
        stripped.set(0, new NativeMetreColumnSource.Binding(original.planId(), original.dry(), original.hydrology()));
        rejects(() -> NativeMetreColumnSource.bind(compiled.world(), compiled.contract(), compiled.provider(), stripped),
                "native binding cannot omit approved funded material intervals");
        var unfrozenStock = new ArrayList<>(bindings);
        unfrozenStock.set(0, new NativeMetreColumnSource.Binding(original.planId(), original.dry(), original.hydrology(), original.materials()));
        rejects(() -> NativeMetreColumnSource.bind(compiled.world(), compiled.contract(), compiled.provider(), unfrozenStock),
                "native deposit binding needs measured source geometry, not a fabricated supply number");
        check(compiled.result().selected().values().stream().allMatch(c -> c.outcome().relations().contains(source.geometryRelation())),
                "approval binds measured source geometry");
        check(feasible.get(0).materials().ledger().snapshot().credited() == 0,
                "a million in-place substrate units cannot become transport stock");
        var oversized = resourceCandidates(spatial, sourcePatch, source.resource(), 2);
        var denied = frozen.compile(oversized);
        check(denied.result().status() == com.geolab.worldgen.exhibit.ExhibitSelection.Status.INFEASIBLE_FOR_POOL,
                "shortage fails the full pool rather than granting demand-sized top-ups");
        check(denied.result().selected().isEmpty(), "shortage exposes no partly selected subset");
        check(denied.contract().supplies().equals(inventory.supplies()), "larger candidate demand cannot change source stock");
        var unfunded = SpatialMetrePlanCompiler.freeze(9L, -2048, 6144, 10_000, "resource-deps",
                new SpatialMetrePlanCompiler.Criteria(8, 1), List.of(parent));
        rejects(() -> unfunded.compile(feasible), "explicit debit without measured source cannot bypass accounting");
        var first = feasible.get(0).materials().deposits().get(0);
        var overlap = SpatialMetreMaterialLedger.sampleDeposit(sourcePatch, "overlapping-body", source.resource(),
                SpatialMetreMaterialLedger.DepositMaterial.CLAY, .25,
                (x, z) -> sourcePatch.stagedHeight(x, z) + 1, 2);
        rejects(() -> SpatialMetreMaterialLedger.forPatch(sourcePatch, feasible.get(0).materials().entries(), List.of(first, overlap)),
                "overlapping deposited columns cannot be double charged as distinct bodies");
        var changed = StagedMetrePatch.sampleFinalDry((x, z) -> new StagedMetrePatch.DryColumn(2205, 2199),
                "changed-source", spatial.get(0).support(), 2);
        rejects(() -> SpatialMetreMaterialLedger.forPatch(changed, feasible.get(0).materials().entries(), List.of(first)),
                "deposit cannot move onto another dry geometry");
        var replaced = new ArrayList<>(feasible);
        replaced.set(0, new SpatialMetrePlanCompiler.Geometry(spatial.get(0).id(), "replaced-source", changed, null,
                SpatialMetreMaterialLedger.forPatch(changed, feasible.get(0).materials().entries())));
        rejects(() -> frozen.compile(replaced), "frozen stock cannot survive replacing its source substrate");
        var reversed = new ArrayList<>(feasible); java.util.Collections.reverse(reversed);
        check(compiled.result().selectionDigest().equals(frozen.compile(reversed).result().selectionDigest()),
                "resource-constrained settlement remains enumeration-order independent");
        double[] mutableTop = {2201.9, 2203.4};
        var frozenDeposit = SpatialMetreMaterialLedger.sampleDeposit(sourcePatch, "mutable-measurement", source.resource(),
                SpatialMetreMaterialLedger.DepositMaterial.ANDESITE, 0, (x, z) -> mutableTop[x], 2);
        var frozenMaterials = SpatialMetreMaterialLedger.forPatch(sourcePatch, feasible.get(0).materials().entries(), List.of(frozenDeposit));
        mutableTop[0] = 5000; mutableTop[1] = 2200;
        check(frozenMaterials.finalSurfaceY(sourcePatch, 0, 0) == 2201.9
                        && frozenMaterials.layersAt(1, 0).get(0).maxY() == 2203
                        && frozenMaterials.demand().get(source.resource()) == 4,
                "sampled per-column tops, materials and debit stay frozen after sampler mutation");
        verifyPostDepositWaterRecompute();
    }

    private static void verifyPostDepositWaterRecompute() {
        var slots = new ArrayList<SpatialMetrePlanCompiler.Slot>();
        for (int i = 0; i < 5; i++) slots.add(new SpatialMetrePlanCompiler.Slot("wet-slot-" + i,
                new StagedMetrePatch.Bounds(i * 9, 0, 9, 9)));
        var parent = new SpatialMetrePlanCompiler.Parent("wet-domain", new StagedMetrePatch.Bounds(0, 0, 45, 9),
                "synthetic-catchment", "synthetic-recharge", slots);
        var dry = StagedMetrePatch.sampleFinalDry((x, z) -> {
            double h = z == 4 && x == 7 ? 3008.8 : z == 4 && x == 8 ? 3005
                    : x >= 2 && x <= 6 && z >= 2 && z <= 6 ? 3000 + ((x + 2 * z) % 4) * .2 : 3012;
            return new StagedMetrePatch.DryColumn(3200, h);
        }, "wet-deposit-base", slots.get(0).support(), 81);
        var water = StagedMetreHydrology.compile(dry, new StagedMetreHydrology.Parent("wet-basin", "wet-budget",
                dry.witness().patchFingerprint(), 4, 4,
                List.of(new StagedMetreHydrology.Outlet("out", 8, 4, dry.stagedHeight(8, 4))),
                new com.geolab.worldgen.v3.StaticBasinSolver.WaterBudget(12, 0, 2990)), 81);
        check(water.stagedColumn(4, 4).waterFirstAirY().isPresent(), "collision fixture has a real solved wet column");
        var source = new MetreErosionInventory.Source("wet-domain-stock", dry);
        var frozen = SpatialMetrePlanCompiler.freeze(19L, -2048, 6144, 10_000, "wet-deps",
                new SpatialMetrePlanCompiler.Criteria(8, 1), List.of(parent), new MetreErosionInventory(List.of(source)));
        var body = SpatialMetreMaterialLedger.sampleDeposit(dry, "wet-intersection", source.resource(),
                SpatialMetreMaterialLedger.DepositMaterial.CLAY, 0,
                (x, z) -> dry.stagedHeight(x, z) + (x == 4 && z == 4 ? 1 : 0), 81);
        var materials = SpatialMetreMaterialLedger.forPatch(dry, List.of(new SpatialMetreMaterialLedger.Entry(
                "substrate", "measured-columns", 81, 81)), List.of(body));
        try {
            frozen.compile(List.of(new SpatialMetrePlanCompiler.Geometry(slots.get(0).id(), "colliding", dry, water, materials)));
            throw new AssertionError("bare-bed water must fail after sediment changes the bed");
        } catch (IllegalArgumentException expected) {
            check(expected.getMessage().contains("recomputed"), "old bare-bed water fails before approval");
        }
        var recomputed=StagedMetreHydrology.compile(dry,materials,water.parent(),81);
        check(recomputed.stagedColumn(4,4).solidTopY()==(int)Math.floor(materials.finalSurfaceY(dry,4,4))
                &&recomputed.stagedColumn(4,4).waterFirstAirY().isPresent(),"new water sits above funded sediment on the actual final bed");
        var complete=new ArrayList<SpatialMetrePlanCompiler.Geometry>();complete.add(new SpatialMetrePlanCompiler.Geometry(slots.get(0).id(),"recomputed",dry,recomputed,materials));
        for(int i=1;i<5;i++){
            final int index=i;var support=slots.get(i).support();var background=StagedMetrePatch.sampleFinalDry((x,z)->{
                double y=index==4?3012-1.5*(x-support.minX()):3012;return new StagedMetrePatch.DryColumn(y,y);
            },"wet-final-bed-background/"+i,support,81);
            complete.add(new SpatialMetrePlanCompiler.Geometry(slots.get(i).id(),"background",background,null,SpatialMetreMaterialLedger.forPatch(background,List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone","background/"+i,81,81)))));
        }
        var accepted=frozen.compile(complete);
        check(accepted.result().status()==ExhibitSelection.Status.FEASIBLE_FOR_POOL,"valid wet deposit and complete 3:2 domain can be approved after bed recomputation");
    }

    private static ArrayList<SpatialMetrePlanCompiler.Geometry> resourceCandidates(List<SpatialMetrePlanCompiler.Slot> spatial,
            StagedMetrePatch sourcePatch, com.geolab.worldgen.exhibit.ExhibitSelection.Resource source, int thickness) {
        var geometries = new ArrayList<SpatialMetrePlanCompiler.Geometry>();
        for (int i = 0; i < spatial.size(); i++) for (int variant = 0; variant < (i == 0 ? 1 : 2); variant++) {
            var slot = spatial.get(i); final double relief = variant == 0 ? 1 : 10;
            var patch = i == 0 ? sourcePatch : StagedMetrePatch.sampleFinalDry((x, z) ->
                    new StagedMetrePatch.DryColumn(2300, 2200 + (x - slot.support().minX()) * relief),
                    "resource-geometry/" + slot.id() + "/" + variant, slot.support(), 2);
            var deposit = SpatialMetreMaterialLedger.sampleDeposit(patch, "sampled-deposit", source,
                    SpatialMetreMaterialLedger.DepositMaterial.CLAY, .25,
                    (x, z) -> patch.stagedHeight(x, z) + thickness, 2);
            var materials = SpatialMetreMaterialLedger.forPatch(patch, List.of(new SpatialMetreMaterialLedger.Entry(
                    "in-place-substrate", "column-observation", 2, 1_000_000)), List.of(deposit));
            geometries.add(new SpatialMetrePlanCompiler.Geometry(slot.id(), "variant-" + variant, patch, null, materials));
        }
        return geometries;
    }

    private static ArrayList<SpatialMetrePlanCompiler.Slot> slots() {
        var result = new ArrayList<SpatialMetrePlanCompiler.Slot>(5_000);
        for (int z = 0; z < 50; z++) for (int x = 0; x < 100; x++)
            result.add(new SpatialMetrePlanCompiler.Slot("cell-" + z + "-" + x,
                    new StagedMetrePatch.Bounds(x, z, 1, 1)));
        return result;
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
    private static void rejects(Runnable action, String message) {
        try { action.run(); throw new AssertionError(message); }
        catch (IllegalArgumentException expected) { }
    }

    private static MetreValleyNetwork materialNetwork() {
        var nodes = List.of(new MetreValleyNetwork.Node("head", new MetreValleyNetwork.Point(-1, 0),
                        2300, 1000, .6, .7, 0),
                new MetreValleyNetwork.Node("outlet", new MetreValleyNetwork.Point(1, 0),
                        2100, 1000, .6, .7, 0));
        var reaches = List.of(new MetreValleyNetwork.Reach("main", "head", "outlet",
                List.of(new MetreValleyNetwork.Point(-1, 0), new MetreValleyNetwork.Point(0, 0),
                        new MetreValleyNetwork.Point(1, 0))));
        return new MetreValleyNetwork(nodes, reaches,
                new MetreValleyNetwork.Settings(10, 3000, .1, 100, 64, 10_000),
                "spatial-material-test");
    }
}
