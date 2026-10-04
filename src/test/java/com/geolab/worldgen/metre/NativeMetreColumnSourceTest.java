package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ApprovedPlanProvider;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.exhibit.WorldRecipe;
import com.geolab.worldgen.height.ScientificPlanningLifecycle;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.TallWorldWorldMetadata;
import com.geolab.worldgen.v3.StaticBasinSolver;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Plain-main adapter regression; synthetic approvals are NOT spatial/3:2 evidence. */
public final class NativeMetreColumnSourceTest {
    private static int assertions;

    public static void main(String[] args) {
        var world = new WorldRecipe(1, 19L, "native-column-binding-test", "deps", "criteria",
                "fixture-only", "fixture-parents", -2048, 6144, 1, 1_000_000, 1000,
                List.of(new WorldRecipe.DomainSpec("synthetic-reader-fixture", 5)));
        var ids = world.accountingDomains().getFirst().planIds();
        var bindings = new ArrayList<NativeMetreColumnSource.Binding>();
        for (int i = 0; i < ids.size(); i++) {
            var dry = patch(i * 32);
            bindings.add(new NativeMetreColumnSource.Binding(ids.get(i), dry, i == 0 ? water(dry) : null));
        }
        var contract = contract(world, bindings);
        var provider = ApprovedPlanProvider.approve(world, contract, "fixture-only", witnesses(bindings));
        var source = NativeMetreColumnSource.bind(world, contract, provider, bindings);
        String approval = provider.consume(world, contract).plan().orElseThrow().approvalFingerprint();
        var identity = TallWorldWorldMetadata.from(TallWorldSpec.scientificBareRock());
        var lifecycle = ScientificPlanningLifecycle.approved(world.fingerprint(), approval);
        var publication = ScientificMetrePublication.bind(identity, lifecycle, world, contract, provider, bindings);
        publication.requireApproval(approval);
        blocked("another approval", () -> publication.requireApproval("wrong-approval"));
        check(publication.column(4, 4).equals(source.column(4, 4)),
                "saved identity and live approval expose exactly the selected column");
        blocked("saved identity", () -> ScientificMetrePublication.bind(null, lifecycle, world, contract, provider, bindings));
        blocked("approved active publication", () -> ScientificMetrePublication.bind(identity, lifecycle.revoke(),
                world, contract, provider, bindings));
        blocked("approved active publication", () -> ScientificMetrePublication.bind(identity,
                ScientificPlanningLifecycle.approved(world.fingerprint(), "wrong-approval"),
                world, contract, provider, bindings));
        blocked("approved active publication", () -> ScientificMetrePublication.bind(identity,
                ScientificPlanningLifecycle.approved("wrong-recipe", approval),
                world, contract, provider, bindings));
        var wetBinding = bindings.getFirst();
        var expected = wetBinding.hydrology().approvedReader(world, contract, provider, ids.getFirst()).column(4, 4);
        var densityColumn = source.column(4, 4);
        var surfaceColumn = source.column(4, 4);
        check(densityColumn.equals(surfaceColumn), "density and surface receive equal immutable selected columns without a whole-domain object cache");
        check(densityColumn.solidTopY() == expected.solidTopY()
                        && densityColumn.waterFirstAirY().equals(expected.waterFirstAirY())
                        && densityColumn.surfaceY() == wetBinding.dry().stagedHeight(4, 4),
                "water and exact dry height match the frozen approved pair");
        check(densityColumn.waterFirstAirY().isPresent(), "fixture exercises actual standing-water read");
        check(densityColumn.density(densityColumn.solidTopY()) > 0
                        && densityColumn.density(densityColumn.solidTopY() + 1) < 0,
                "native density includes the integral approved substrate top and excludes its water");
        for (int y = densityColumn.solidTopY(); y <= densityColumn.waterFirstAirY().getAsInt(); y++)
            check(densityColumn.waterAt(y) == (y > densityColumn.solidTopY()
                            && y < densityColumn.waterFirstAirY().getAsInt()),
                    "standing water uses exactly the frozen integer occupancy at " + y);
        var negativeY = new NativeMetreColumnSource.Column(-1000, -1000,
                java.util.OptionalInt.of(-996), "negative-y-fixture", "fixture");
        check(negativeY.density(-1000) > 0 && negativeY.density(-999) < 0
                        && negativeY.waterAt(-999) && !negativeY.waterAt(-996),
                "native negative-Y water does not inherit the old Y=-60 structural floor");
        var dryBinding = bindings.get(1);
        var dryColumn = source.column(36, 4);
        check(dryColumn.surfaceY() == dryBinding.dry().approvedReader(world, contract, provider, ids.get(1)).height(36, 4)
                        && dryColumn.waterFirstAirY().isEmpty() && dryColumn.planId().equals(ids.get(1)),
                "dry-only binding uses actual support and does not fabricate water");
        check(!dryColumn.waterAt(dryColumn.solidTopY() + 1), "dry-only read never fabricates a water voxel");

        blocked("identity set", () -> NativeMetreColumnSource.bind(world, contract, provider,
                bindings.subList(0, bindings.size() - 1)));
        var renamed = new ArrayList<>(bindings);
        renamed.set(1, new NativeMetreColumnSource.Binding("unselected", dryBinding.dry()));
        blocked("identity set", () -> NativeMetreColumnSource.bind(world, contract, provider, renamed));
        var duplicate = new ArrayList<>(bindings);
        duplicate.set(1, bindings.getFirst());
        blocked("Duplicate", () -> NativeMetreColumnSource.bind(world, contract, provider, duplicate));
        var overlapping = new ArrayList<>(bindings);
        overlapping.set(1, new NativeMetreColumnSource.Binding(ids.get(1), bindings.get(2).dry()));
        blocked("overlap", () -> NativeMetreColumnSource.bind(world, contract, provider, overlapping));
        var unrelated = new ArrayList<>(bindings);
        unrelated.set(1, new NativeMetreColumnSource.Binding(ids.get(1), patch(320)));
        blocked("another staging geometry", () -> NativeMetreColumnSource.bind(world, contract, provider, unrelated));
        blocked("exact dry support", () -> new NativeMetreColumnSource.Binding(ids.getFirst(),
                dryBinding.dry(), wetBinding.hydrology()));
        blocked("NOT_READY", () -> NativeMetreColumnSource.bind(world, contract, new ApprovedPlanProvider(), bindings));
        blocked("Outside", () -> source.column(16, 4));
        blocked("Outside", () -> source.column(Integer.MIN_VALUE, Integer.MAX_VALUE));

        provider.publishFailure(world, contract, new ExhibitSelection.Result(
                ExhibitSelection.Status.INFEASIBLE_FOR_POOL, Map.of(), null, 0, "fixture revoked"), "fixture revocation");
        blocked("FAILED", () -> source.column(4, 4));
        blocked("FAILED", () -> source.column(36, 4));
        blocked("FAILED", () -> publication.column(4, 4));
        blocked("FAILED", () -> publication.requireApproval(approval));
        System.out.println("NATIVE_METRE_COLUMN_SOURCE_OK assertions=" + assertions + " stage_only=true");
    }

    /** Artificial bed, outside-network valley and explicit recharge are test inputs only. */
    static StagedMetrePatch patch(int minX) {
        String hostId = "native-column-fixture/" + minX;
        var a = new MetreValleyNetwork.Node("head", new MetreValleyNetwork.Point(-50000, 0), 1500, 1_000_000, .6, .7, 0);
        var b = new MetreValleyNetwork.Node("out", new MetreValleyNetwork.Point(-49000, 0), 1100, 1_000_000, .6, .7, 0);
        var network = new MetreValleyNetwork(List.of(a, b), List.of(new MetreValleyNetwork.Reach("outside", "head", "out",
                List.of(a.position(), b.position()))), MetreValleyNetwork.Settings.prototype(), hostId);
        return StagedMetrePatch.sample(network, (wx, wz) -> {
            int x = (int) wx - minX, z = (int) wz;
            if (z == 4 && x == 7) return 3008.8;
            if (z == 4 && x == 8) return 3005;
            if (x >= 2 && x <= 6 && z >= 2 && z <= 6) return 3000 + ((x + 2 * z) % 4) * .2;
            return 3012;
        }, hostId, new StagedMetrePatch.Bounds(minX, 0, 9, 9), 81);
    }

    private static StagedMetreHydrology water(StagedMetrePatch dry) {
        int x = dry.bounds().minX();
        return StagedMetreHydrology.compile(dry, new StagedMetreHydrology.Parent("fixture-basin", "fixture-budget",
                dry.witness().patchFingerprint(), x + 4, 4,
                List.of(new StagedMetreHydrology.Outlet("fixture-outlet", x + 8, 4, dry.stagedHeight(x + 8, 4))),
                new StaticBasinSolver.WaterBudget(12, 0, 2990)), 81);
    }

    /** Existing finite solver requires a quota. These supplied labels ONLY bootstrap the reader fixture. */
    static ExhibitSelection.Contract contract(WorldRecipe world, List<NativeMetreColumnSource.Binding> bindings) {
        Map<String, List<ExhibitSelection.Candidate>> pools = new HashMap<>();
        for (int i = 0; i < bindings.size(); i++) {
            var binding = bindings.get(i);
            var relations = binding.hydrology() == null ? Set.of(binding.dry().geometryRelation())
                    : Set.of(binding.dry().geometryRelation(), binding.hydrology().geometryRelation());
            var outcome = new ExhibitSelection.Outcome(world.selectionRecipe().fingerprint(), i < 2,
                    "fixture", i < 2 ? "fixture-witness/" + binding.planId() : null, Map.of(), relations);
            pools.put(binding.planId(), List.of(new ExhibitSelection.Candidate(
                    "fixture-candidate/" + binding.planId(), binding.planId(), outcome, Set.of())));
        }
        return world.selectionContract(pools, Map.of(), 1);
    }
    static Map<String, String> witnesses(List<NativeMetreColumnSource.Binding> bindings) {
        Map<String, String> result = new HashMap<>();
        for (var binding : bindings) result.put(binding.planId(), binding.hydrology() == null
                ? binding.dry().witness().toString() : binding.hydrology().witness().toString());
        return result;
    }
    private static void blocked(String detail, Runnable action) {
        try { action.run(); throw new AssertionError("Expected rejection containing: " + detail); }
        catch (IllegalArgumentException | IllegalStateException expected) {
            check(expected.getMessage() != null && expected.getMessage().contains(detail), "rejection: " + expected);
        }
    }
    private static void check(boolean condition, String detail) {
        assertions++;
        if (!condition) throw new AssertionError(detail);
    }
}
