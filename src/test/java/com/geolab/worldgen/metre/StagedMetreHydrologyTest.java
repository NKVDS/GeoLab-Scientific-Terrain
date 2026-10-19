package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ApprovedPlanProvider;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.exhibit.WorldRecipe;
import com.geolab.worldgen.v3.StaticBasinSolver;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** One bounded regression for final dry -> water -> approved column handoff. */
public final class StagedMetreHydrologyTest {
    private static final int X = -2052, Z = 2044;
    private static final StagedMetrePatch.Bounds BOUNDS = new StagedMetrePatch.Bounds(X, Z, 9, 9);
    private static int assertions;

    public static void main(String[] args) throws Exception {
        var dry = patch(false);
        var parent = parent(dry, 12, 0, 2990);
        var wet = StagedMetreHydrology.compile(dry, parent, 81);
        var repeat = StagedMetreHydrology.compile(dry, parent, 81);
        check(wet.witness().equals(repeat.witness()), "frozen inputs replay exactly");
        budgetSeries(dry, parent);
        check(wet.solution().state() == StaticBasinSolver.State.OVERFLOW_LAKE, "final bed supports overflow lake");
        near(wet.solution().waterLevel(), 3008.8, "lake head follows the final natural sill, not old low-Y water");
        near(wet.witness().surfaceOutflow() + wet.witness().groundwaterOutflow(), 12, "parent recharge conserved");
        long counted = 0;
        boolean unchanged = true, horizontal = true;
        for (int z = 0; z < 9; z++) for (int x = 0; x < 9; x++) {
            var c = wet.stagedColumn(X + x, Z + z);
            unchanged &= c.solidTopY() == (int) Math.floor(dry.stagedHeight(X + x, Z + z));
            if (c.waterFirstAirY().isPresent()) {
                horizontal &= c.waterFirstAirY().getAsInt() == 3008;
                counted += c.waterFirstAirY().getAsInt() - 1L - c.solidTopY();
            }
        }
        check(unchanged && dry.witness().removedCubicMetres() == 0, "water does not excavate, move or credit substrate");
        check(horizontal && counted == 175 && counted == wet.witness().quantizedWaterBlocks(),
                "uneven floor keeps a single water level and exact block occupancy");
        check(wet.stagedColumn(X + 7, Z + 4).waterFirstAirY().isEmpty(), "sill is not raised to a fabricated water wall");
        check(wet.solution().outletPath().getLast().equals(new StaticBasinSolver.Cell(X + 8, Z + 4)),
                "computed outlet reaches the parent boundary port");

        var noRecharge = StagedMetreHydrology.compile(dry, parent(dry, 0, 0, 2990), 81);
        check(noRecharge.solution().state() == StaticBasinSolver.State.DRY_BASIN
                        && noRecharge.witness().quantizedWaterBlocks() == 0,
                "without water supply a legal basin remains dry");
        var leak = StagedMetreHydrology.compile(dry, parent(dry, 12, 2, 3000), 81);
        check(leak.solution().state() == StaticBasinSolver.State.LEAKING_LAKE, "leakage yields a lower lake without moving the bed");
        near(leak.solution().waterLevel(), 3006, "head reflects the supplied leakage budget");
        check(!wet.geometryRelation().equals(leak.geometryRelation()), "changed budget invalidates water approval");

        var opened = patch(true);
        fails(StagedMetreHydrology.Failure.SUBSTRATE_MISMATCH,
                () -> StagedMetreHydrology.compile(opened, parent, 81), "cannot inherit water across changed dry geometry");
        var open = StagedMetreHydrology.compile(opened, parent(opened, 12, 0, 2990), 81);
        check(open.solution().state() == StaticBasinSolver.State.OPEN_DRAINAGE
                && open.witness().quantizedWaterBlocks() == 0, "cutting a real outlet removes lake instead of tilting old water");
        fails(StagedMetreHydrology.Failure.SEARCH_EXHAUSTED_UNKNOWN,
                () -> StagedMetreHydrology.compile(dry, parent, 80), "budget exhaustion is not a dry/incompatible basin");
        var incomplete = new StagedMetreHydrology.Parent(parent.id(), parent.conditionsFingerprint(), parent.dryFingerprint(),
                parent.seedX(), parent.seedZ(), List.of(), parent.budget());
        fails(StagedMetreHydrology.Failure.UNRESOLVED_BOUNDARY,
                () -> StagedMetreHydrology.compile(dry, incomplete, 81), "missing escape never becomes an artificial basin wall");
        var wrongPort = new StagedMetreHydrology.Parent(parent.id(), parent.conditionsFingerprint(), parent.dryFingerprint(),
                parent.seedX(), parent.seedZ(), List.of(new StagedMetreHydrology.Outlet("out", X + 8, Z + 4, 3006)), parent.budget());
        fails(StagedMetreHydrology.Failure.SUBSTRATE_MISMATCH,
                () -> StagedMetreHydrology.compile(dry, wrongPort, 81), "boundary bed must match the frozen neighbour contract");

        var world = new WorldRecipe(1, 19L, "metre-hydrology-binding-test", "deps", "criteria", "fixture-only",
                "parent", -2048, 6144, 1, 1000, 20000, List.of(new WorldRecipe.DomainSpec("binding-fixture-not-real-3-to-2", 5)));
        var contract = bindingFixture(world, wet, true);
        var provider = ApprovedPlanProvider.approve(world, contract, "test-only", witnesses(contract, wet));
        String planId = contract.domains().getFirst().planIds().getFirst();
        Map<String, StagedMetreHydrology.Column> written = new HashMap<>();
        var result = ApprovedMetreColumnGenerator.generateHydrology(world, contract, provider, wet, planId, BOUNDS, 81,
                (x, z, column, id, fingerprint) -> written.put(x + "," + z, column));
        check(result.committed() && result.columns() == 81, "approved joint dry/water reaches bounded writer");
        check(written.get((X + 4) + "," + (Z + 4)).equals(wet.stagedColumn(X + 4, Z + 4)), "writer consumes exact frozen pair");
        blocked(world, contract, new ApprovedPlanProvider(), wet, planId, BOUNDS,
                ApprovedMetreColumnGenerator.Status.BLOCKED_NOT_READY, "no approval means no writes");
        blocked(world, contract, provider, leak, planId, BOUNDS,
                ApprovedMetreColumnGenerator.Status.BLOCKED_GEOMETRY_MISMATCH, "old approval cannot write a changed water budget");
        blocked(world, contract, provider, open, planId, BOUNDS,
                ApprovedMetreColumnGenerator.Status.BLOCKED_GEOMETRY_MISMATCH, "old approval cannot write changed bed/water pair");
        blocked(world, contract, provider, wet, planId, new StagedMetrePatch.Bounds(X + 8, Z, 2, 1),
                ApprovedMetreColumnGenerator.Status.BLOCKED_INVALID_INPUT, "reject entire out-of-support write before first column");
        var dryOnly = bindingFixture(world, wet, false);
        var dryProvider = ApprovedPlanProvider.approve(world, dryOnly, "test-only", witnesses(dryOnly, wet));
        blocked(world, dryOnly, dryProvider, wet, planId, BOUNDS,
                ApprovedMetreColumnGenerator.Status.BLOCKED_GEOMETRY_MISMATCH, "dry approval alone does not authorize water");
        var wrongWitnesses = witnesses(contract, wet);
        wrongWitnesses.put(planId, "not-the-final-dry-water-witness");
        blocked(world, contract, ApprovedPlanProvider.approve(world, contract, "test-only", wrongWitnesses),
                wet, planId, BOUNDS, ApprovedMetreColumnGenerator.Status.BLOCKED_GEOMETRY_MISMATCH,
                "matching relations without the joint witness do not authorize water");
        blocked(world, contract, provider, wet, " ", BOUNDS,
                ApprovedMetreColumnGenerator.Status.BLOCKED_INVALID_INPUT, "blank plan cannot authorize water");

        var reader = wet.approvedReader(world, contract, provider, planId);
        provider.publishFailure(world, contract,
                new ExhibitSelection.Result(ExhibitSelection.Status.MODEL_INVALID, Map.of(), null, 0, "test invalidation"),
                "later final geometry invalidated approval");
        try { reader.column(X + 4, Z + 4); throw new AssertionError("revoked reader still supplied water"); }
        catch (IllegalStateException expected) { check(true, "reader rechecks revoked approval"); }
        blocked(world, contract, provider, wet, planId, BOUNDS,
                ApprovedMetreColumnGenerator.Status.BLOCKED_FAILED, "revoked approval blocks further writes");
        var live = ApprovedPlanProvider.approve(world, contract, "test-only", witnesses(contract, wet));
        int[] completed = {0};
        var interrupted = ApprovedMetreColumnGenerator.generateHydrology(world, contract, live, wet, planId, BOUNDS, 81,
                (x, z, column, id, fingerprint) -> { if (completed[0] == 2) throw new IllegalStateException("writer interrupted"); completed[0]++; });
        check(interrupted.status() == ApprovedMetreColumnGenerator.Status.FAILED && interrupted.columns() == 2,
                "partial write does not claim success or rollback");
        var revocable = ApprovedPlanProvider.approve(world, contract, "test-only", witnesses(contract, wet));
        int[] beforeRevocation = {0};
        var revokedDuringWrite = ApprovedMetreColumnGenerator.generateHydrology(world, contract, revocable, wet,
                planId, BOUNDS, 81, (x, z, column, id, fingerprint) -> {
                    if (++beforeRevocation[0] == 2) revocable.publishFailure(world, contract,
                            new ExhibitSelection.Result(ExhibitSelection.Status.MODEL_INVALID, Map.of(), null, 0,
                                    "test invalidation during callback"), "approval revoked during callback");
                });
        check(revokedDuringWrite.status() == ApprovedMetreColumnGenerator.Status.FAILED
                        && revokedDuringWrite.columns() == 1 && beforeRevocation[0] == 2
                        && revokedDuringWrite.detail().contains("active write lease"),
                "callback revocation is rejected before the second callback completes");
        check(revocable.consume(world, contract).status() == ApprovedPlanProvider.ReadStatus.APPROVED,
                "rejected callback revocation leaves the original approval live");
        revocable.publishFailure(world, contract, new ExhibitSelection.Result(ExhibitSelection.Status.MODEL_INVALID,
                Map.of(), null, 0, "outside callback invalidation"), "outside callback invalidation");
        check(revocable.consume(world, contract).status() == ApprovedPlanProvider.ReadStatus.FAILED,
                "revocation succeeds after the failed callback releases authority");

        // Bounds are half-open and reserve Integer.MAX_VALUE as the exclusive endpoint;
        // the highest admitted coordinate is therefore Integer.MAX_VALUE - 1.
        var edgeBounds = new StagedMetrePatch.Bounds(Integer.MAX_VALUE - 9, Integer.MAX_VALUE - 9, 9, 9);
        var edgeDry = patch(false, edgeBounds);
        var edgeWet = StagedMetreHydrology.compile(edgeDry, parent(edgeDry, 12, 0, 2990), 81);
        var edgeContract = bindingFixture(world, edgeWet, true);
        var edgeProvider = ApprovedPlanProvider.approve(world, edgeContract, "test-only", witnesses(edgeContract, edgeWet));
        Set<String> edgeCoordinates = new java.util.HashSet<>();
        var edgeResult = ApprovedMetreColumnGenerator.generateHydrology(world, edgeContract, edgeProvider, edgeWet,
                planId, edgeBounds, 81, (x, z, c, id, fp) -> edgeCoordinates.add(x + "," + z));
        check(edgeResult.committed() && edgeResult.columns() == 81 && edgeCoordinates.size() == 81
                        && edgeCoordinates.contains((Integer.MAX_VALUE - 1) + "," + (Integer.MAX_VALUE - 1)),
                "water writes the highest admitted coordinates without wrapping or skipping");
        Map<String, String> dryWitnesses = new HashMap<>();
        for (String id : edgeContract.domains().getFirst().planIds()) dryWitnesses.put(id, edgeDry.witness().toString());
        var edgeDryProvider = ApprovedPlanProvider.approve(world, edgeContract, "test-only", dryWitnesses);
        edgeCoordinates.clear();
        var edgeDryResult = ApprovedMetreColumnGenerator.generate(world, edgeContract, edgeDryProvider, edgeDry,
                planId, edgeBounds, 81, (x, z, y, id, fp) -> edgeCoordinates.add(x + "," + z));
        check(edgeDryResult.committed() && edgeDryResult.columns() == 81 && edgeCoordinates.size() == 81
                        && edgeCoordinates.contains((Integer.MAX_VALUE - 1) + "," + (Integer.MAX_VALUE - 1)),
                "dry writes the highest admitted coordinates without wrapping or skipping");

        Path report = Path.of("build/metre-hydrology/witness.txt");
        Files.createDirectories(report.getParent());
        Files.writeString(report, "status=staged_final_dry_hydrology_and_guarded_writer\n" + wet.witness()
                + "\ncallback_columns=" + result.columns() + "\nassertions=" + assertions
                + "\nnot_proven=production_replacement,actual_chunks,fluid_ticks,regional_3:2,large_basins,player_walk,release\n");
        System.out.println("METRE_HYDROLOGY_OK assertions=" + assertions + " staged_water_blocks=" + counted
                + " callback_columns=" + result.columns() + " fingerprint=" + wet.witness().fingerprint());
    }

    private static void budgetSeries(StagedMetrePatch dry, StagedMetreHydrology.Parent original) {
        var series = StagedMetreHydrology.budgetSeries(dry, null, 81);
        for (int i = 0; i < 8; i++) {
            var p = parent(dry, i == 0 ? 0 : 12, i % 3, 2990 + i * 2);
            var fresh = StagedMetreHydrology.compile(dry, p, 81);
            var reused = series.compile(p);
            check(fresh.witness().equals(reused.witness()) && fresh.geometryRelation().equals(reused.geometryRelation()), "Budget reuse keeps exact witness identity");
            check(fresh.solution().outletPath().equals(reused.solution().outletPath())
                    && fresh.solution().waterCells().equals(reused.solution().waterCells()), "Budget reuse keeps canonical topology");
            for (int z = 0; z < 9; z++) for (int x = 0; x < 9; x++)
                check(fresh.stagedColumn(X + x, Z + z).equals(reused.stagedColumn(X + x, Z + z)), "Budget reuse keeps every column");
        }
        check(series.geometryPreparations() == 1 && series.retainedArrayBytes() == 81L * 20, "Only one exact grid/search retained");
        var source = new MetreErosionInventory.Source("budget-series-source", dry);
        var deposit = SpatialMetreMaterialLedger.sampleDeposit(dry, "budget-series-clay", source.resource(),
                SpatialMetreMaterialLedger.DepositMaterial.CLAY, 0,
                (x, z) -> dry.stagedHeight(x, z) + (x == X + 4 && z == Z + 4 ? 1 : 0), 81);
        var materials = SpatialMetreMaterialLedger.forPatch(dry,
                List.of(new SpatialMetreMaterialLedger.Entry("substrate", "fixture", 81, 81)), List.of(deposit));
        var deposited = StagedMetreHydrology.budgetSeries(dry, materials, 81);
        for (int i = 0; i < 3; i++) {
            var p = parent(dry, 12, i, 3000);
            var fresh = StagedMetreHydrology.compile(dry, materials, p, 81);
            var reused = deposited.compile(p);
            check(fresh.witness().equals(reused.witness()) && fresh.geometryRelation().equals(reused.geometryRelation()),
                    "Deposited final-bed identity differs on reuse");
            for (int z = 0; z < 9; z++) for (int x = 0; x < 9; x++)
                check(fresh.stagedColumn(X + x, Z + z).equals(reused.stagedColumn(X + x, Z + z)), "Deposited water column differs");
        }
        check(deposited.geometryPreparations() == 1, "Deposited bed searched once");
        check(deposited.compile(original).stagedColumn(X + 4, Z + 4).solidTopY()
                == (int)Math.floor(materials.finalSurfaceY(dry, X + 4, Z + 4)), "Reuse used old bare-bed top");
        var exhausted = StagedMetreHydrology.budgetSeries(dry, materials, 80);
        fails(StagedMetreHydrology.Failure.SEARCH_EXHAUSTED_UNKNOWN, () -> exhausted.compile(original), "Reuse cannot expand work budget");
        var missing = new StagedMetreHydrology.Parent(original.id(), original.conditionsFingerprint(), original.dryFingerprint(),
                original.seedX(), original.seedZ(), List.of(), original.budget());
        fails(StagedMetreHydrology.Failure.UNRESOLVED_BOUNDARY, () -> series.compile(missing), "Reuse rechecks changed outlet approval");
        var changed = new StagedMetreHydrology.Parent(original.id(), original.conditionsFingerprint(), original.dryFingerprint(),
                original.seedX() - 1, original.seedZ(), original.outlets(), original.budget());
        fails(StagedMetreHydrology.Failure.INVALID_PARENT, () -> series.compile(changed), "Changed seed cannot reuse geometry");
        var other = parent(patch(true), 12, 0, 2990);
        fails(StagedMetreHydrology.Failure.SUBSTRATE_MISMATCH, () -> series.compile(other), "Changed bed cannot reuse geometry");
        try {
            com.geolab.worldgen.performance.PlanningCancellation.run(() -> true, () -> series.compile(original));
            throw new AssertionError("Cancelled series reused geometry");
        } catch (com.geolab.worldgen.performance.PlanningCancellation.Cancelled expected) {
            check(true, "Cancellation also blocks cache hit");
        }
    }

    private static StagedMetreHydrology.Parent parent(StagedMetrePatch dry, double recharge, double leakage, double head) {
        int x = dry.bounds().minX(), z = dry.bounds().minZ();
        return new StagedMetreHydrology.Parent("local-basin", "shared-boundary-and-water-budget-v1", dry.witness().patchFingerprint(),
                x + 4, z + 4, List.of(new StagedMetreHydrology.Outlet("out", x + 8, z + 4, dry.stagedHeight(x + 8, z + 4))),
                new StaticBasinSolver.WaterBudget(recharge, leakage, head));
    }

    /** Artificial basin fixture, not a production landform template. */
    private static StagedMetrePatch patch(boolean open) {
        return patch(open, BOUNDS);
    }

    private static StagedMetrePatch patch(boolean open, StagedMetrePatch.Bounds bounds) {
        String hostId = "frozen-test-bed/" + open;
        var nodes = List.of(new MetreValleyNetwork.Node("head", new MetreValleyNetwork.Point(-50000, 0), 1500, 1000000, .6, .7, 0),
                new MetreValleyNetwork.Node("out", new MetreValleyNetwork.Point(-49000, 0), 1100, 1000000, .6, .7, 0));
        var network = new MetreValleyNetwork(nodes, List.of(new MetreValleyNetwork.Reach("outside-support", "head", "out",
                List.of(nodes.get(0).position(), nodes.get(1).position()))), MetreValleyNetwork.Settings.prototype(), hostId);
        return StagedMetrePatch.sample(network, (wx, wz) -> {
            int x = (int) ((long) wx - bounds.minX()), z = (int) ((long) wz - bounds.minZ());
            if (open && z == 4 && x >= 4) return 3004 - x;
            if (z == 4 && x == 7) return 3008.8;
            if (z == 4 && x == 8) return 3005;
            if (x >= 2 && x <= 6 && z >= 2 && z <= 6) return 3000 + ((x + 2 * z) % 4) * .2;
            return 3012;
        }, hostId, bounds, 81);
    }

    /** Synthetic provider setup exercises binding only, NOT role classification or spatial accounting. */
    private static ExhibitSelection.Contract bindingFixture(WorldRecipe world, StagedMetreHydrology hydro, boolean includeWater) {
        Map<String, List<ExhibitSelection.Candidate>> pools = new HashMap<>();
        Set<String> relations = includeWater ? Set.of(hydro.dry().geometryRelation(), hydro.geometryRelation()) : Set.of(hydro.dry().geometryRelation());
        for (String planId : world.accountingDomains().getFirst().planIds()) {
            var normal = new ExhibitSelection.Candidate(planId + "/n", planId,
                    new ExhibitSelection.Outcome(world.selectionRecipe().fingerprint(), false, "fixture", null, Map.of(), relations), Set.of());
            var special = new ExhibitSelection.Candidate(planId + "/s", planId,
                    new ExhibitSelection.Outcome(world.selectionRecipe().fingerprint(), true, "fixture", "fixture/" + planId, Map.of(), relations), Set.of());
            pools.put(planId, List.of(normal, special));
        }
        return world.selectionContract(pools, Map.of(), 1);
    }
    private static Map<String, String> witnesses(ExhibitSelection.Contract contract, StagedMetreHydrology hydro) {
        Map<String, String> result = new HashMap<>();
        for (String id : contract.domains().getFirst().planIds()) result.put(id, hydro.witness().toString());
        return result;
    }
    private static void blocked(WorldRecipe world, ExhibitSelection.Contract contract, ApprovedPlanProvider provider,
                                StagedMetreHydrology hydro, String id, StagedMetrePatch.Bounds bounds,
                                ApprovedMetreColumnGenerator.Status status, String message) {
        var result = ApprovedMetreColumnGenerator.generateHydrology(world, contract, provider, hydro, id, bounds, 81,
                (x, z, c, plan, fingerprint) -> { throw new AssertionError("blocked callback invoked: " + message); });
        check(result.status() == status && result.columns() == 0, message + ": " + result);
    }
    private static void fails(StagedMetreHydrology.Failure reason, Runnable action, String message) {
        try { action.run(); throw new AssertionError("Expected rejection: " + message); }
        catch (StagedMetreHydrology.CompilationFailure expected) { check(expected.reason() == reason, message); }
    }
    private static void near(double a, double b, String message) { check(Math.abs(a - b) < 1e-8, message); }
    private static void check(boolean condition, String message) {
        assertions++; if (!condition) throw new AssertionError(message);
    }
}
