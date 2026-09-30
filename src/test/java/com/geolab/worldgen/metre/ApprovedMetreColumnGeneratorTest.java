package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ApprovedPlanProvider;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.exhibit.WorldRecipe;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Minimal P0b proof: approval gates actual metre-column writes. */
public final class ApprovedMetreColumnGeneratorTest {
    private static int assertions;

    public static void main(String[] args) {
        WorldRecipe world = new WorldRecipe(1, 19L, "metre-production-v1", "deps", "criteria",
                "partition", "parents", -2048, 6144, 1, 1000, 20000,
                List.of(new WorldRecipe.DomainSpec("bare-rock", 5)));
        MetreValleyNetwork network = network("production-host-v1");
        StagedMetrePatch patch = StagedMetrePatch.sample(network, HOST, "production-host-v1",
                new StagedMetrePatch.Bounds(-8, -8, 16, 16), 256);
        ExhibitSelection.Contract contract = contract(world, patch);
        ApprovedPlanProvider provider = ApprovedPlanProvider.approve(world, contract, "production-deps",
                witnesses(contract, patch));
        String planId = world.accountingDomains().get(0).planIds().get(0);
        Map<String, Integer> written = new LinkedHashMap<>();
        var result = ApprovedMetreColumnGenerator.generate(world, contract, provider, patch, planId,
                new StagedMetrePatch.Bounds(-2, -2, 4, 4), 16,
                (x, z, y, id, fingerprint) -> written.put(x + "," + z, y));
        check(result.committed() && result.columns() == 16, "approved geometry reaches the writer");
        check(written.get("-2,-2") == (int) Math.floor(patch.stagedHeight(-2, -2)),
                "writer receives the approved metre height");

        var blocked = ApprovedMetreColumnGenerator.generate(world, contract, new ApprovedPlanProvider(),
                patch, planId, new StagedMetrePatch.Bounds(-2, -2, 1, 1), 1,
                (x, z, y, id, fingerprint) -> { throw new AssertionError("blocked write"); });
        check(blocked.status() == ApprovedMetreColumnGenerator.Status.BLOCKED_NOT_READY
                        && blocked.columns() == 0, "unapproved generation is blocked before writing");

        StagedMetrePatch changed = StagedMetrePatch.sample(network("changed-host"), HOST, "changed-host",
                new StagedMetrePatch.Bounds(-8, -8, 16, 16), 256);
        var mismatched = ApprovedMetreColumnGenerator.generate(world, contract, provider, changed, planId,
                new StagedMetrePatch.Bounds(-1, -1, 1, 1), 1,
                (x, z, y, id, fingerprint) -> { throw new AssertionError("mismatched write"); });
        check(mismatched.status() == ApprovedMetreColumnGenerator.Status.BLOCKED_GEOMETRY_MISMATCH,
                "changed geometry cannot consume the old approval");
        System.out.println("APPROVED_METRE_COLUMN_GENERATOR_OK assertions=" + assertions
                + " committed_columns=" + result.columns());
    }

    private static final MetreValleyNetwork.Host HOST =
            (x, z) -> 2200 + 80 * Math.sin(x / 500.0) + 50 * Math.cos(z / 700.0);

    private static ExhibitSelection.Contract contract(WorldRecipe world, StagedMetrePatch patch) {
        String context = world.selectionRecipe().fingerprint();
        Map<String, List<ExhibitSelection.Candidate>> pools = new HashMap<>();
        var rock = new ExhibitSelection.Resource("bare-rock", ExhibitSelection.Unit.SOLID_ROCK_VOLUME);
        for (String planId : world.accountingDomains().get(0).planIds()) {
            var normal = new ExhibitSelection.Candidate(planId + "/normal", planId,
                    new ExhibitSelection.Outcome(context, false, "ridge", null,
                            Map.of(rock, 1L), Set.of(patch.geometryRelation())), Set.of());
            var special = new ExhibitSelection.Candidate(planId + "/special", planId,
                    new ExhibitSelection.Outcome(context, true, "cirque", "witness/" + planId,
                            Map.of(rock, 1L), Set.of(patch.geometryRelation())), Set.of());
            pools.put(planId, List.of(normal, special));
        }
        return world.selectionContract(pools, Map.of(rock, 5L), 1);
    }

    private static Map<String, String> witnesses(ExhibitSelection.Contract contract, StagedMetrePatch patch) {
        Map<String, String> result = new HashMap<>();
        for (String planId : contract.domains().get(0).planIds()) result.put(planId, patch.witness().toString());
        return result;
    }

    private static MetreValleyNetwork network(String hostId) {
        var nodes = List.of(new MetreValleyNetwork.Node("head", new MetreValleyNetwork.Point(-500, 0),
                        1500, 1_000_000, .6, .7, 0),
                new MetreValleyNetwork.Node("outlet", new MetreValleyNetwork.Point(500, 0),
                        1100, 1_000_000, .6, .7, 0));
        var reaches = List.of(new MetreValleyNetwork.Reach("main", "head", "outlet",
                List.of(new MetreValleyNetwork.Point(-500, 0), new MetreValleyNetwork.Point(0, 0),
                        new MetreValleyNetwork.Point(500, 0))));
        return new MetreValleyNetwork(nodes, reaches,
                new MetreValleyNetwork.Settings(600, 3000, .1, 100, 64, 10_000), hostId);
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
}
