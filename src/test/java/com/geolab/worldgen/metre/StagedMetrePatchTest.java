package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.exhibit.WorldRecipe;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.geolab.worldgen.metre.MetreValleyNetwork.*;

/** Small admission test for the immutable metre staging surface. */
public final class StagedMetrePatchTest {
    private static final String HOST_ID = "staged-host-v1";
    private static int assertions;
    private static final Host HOST = (x, z) -> 2200 + 80 * Math.sin(x / 500.0) + 50 * Math.cos(z / 700.0);

    public static void main(String[] args) {
        var network = network(HOST_ID);
        var patch = StagedMetrePatch.sample(network, HOST, HOST_ID,
                new StagedMetrePatch.Bounds(-8, -8, 16, 16), 256);
        check(patch.witness().columns() == 256, "staging samples the declared columns exactly");
        check(patch.stagedHeight(0, 0) <= HOST.height(0, 0), "staging cannot add material");
        rejects(() -> patch.stagedHeight(8, 0), "out-of-support reads are rejected");
        rejects(() -> StagedMetrePatch.sample(network, HOST, HOST_ID,
                new StagedMetrePatch.Bounds(-8, -8, 17, 16), 256), "budget exhaustion is blocking");
        rejects(() -> StagedMetrePatch.sample(network, HOST, "wrong-host",
                new StagedMetrePatch.Bounds(-8, -8, 1, 1), 1), "host fingerprint changes are blocking");

        finalDrySeam();
        cirqueAdapter();

        WorldRecipe world = new WorldRecipe(1, 7L, "metre-test", "deps", "criteria", "partition",
                "parents", -2048, 6144, 1, 125000, 10000, List.of(new WorldRecipe.DomainSpec("bare-rock", 5)));
        ExhibitSelection.Contract contract = contract(world, patch.geometryRelation(), patch.witness().toString());
        var provider = com.geolab.worldgen.exhibit.ApprovedPlanProvider.approve(world, contract, "geometry-deps",
                witnesses(contract, patch.witness().toString()));
        var reader = patch.approvedReader(world, contract, provider,
                world.accountingDomains().get(0).planIds().get(0));
        check(reader.height(0, 0) == patch.stagedHeight(0, 0), "approved reader returns the bound geometry");

        var other = StagedMetrePatch.sample(network(HOST_ID + "-changed"), HOST, HOST_ID + "-changed",
                new StagedMetrePatch.Bounds(-8, -8, 16, 16), 256);
        rejects(() -> other.approvedReader(world, contract, provider,
                world.accountingDomains().get(0).planIds().get(0)), "another geometry cannot consume approval");
        System.out.println("STAGED_METRE_PATCH_TEST_OK assertions=" + assertions);
    }

    private static void finalDrySeam() {
        var bounds = new StagedMetrePatch.Bounds(-2, 3, 2, 2);
        int[] calls = {0};
        var dry = StagedMetrePatch.sampleFinalDry((x, z) -> {
            calls[0]++;
            return new StagedMetrePatch.DryColumn(2000, 1900 + x + z);
        }, "native-parents/cirque-collapse-v1", bounds, 4);
        check(calls[0] == 4 && dry.witness().columns() == 4, "final dry seam samples exact bounded columns");
        check(dry.stagedHeight(-2, 3) == 1901, "composed final dry geometry survives staging without a valley rewrite");
        check(dry.witness().removedCubicMetres() == 392, "final dry seam records exact integer erosion demand");
        dry.stagedHeight(-2, 3);
        check(calls[0] == 4, "staged reads do not call the mutable source again");
        var otherIdentity = StagedMetrePatch.sampleFinalDry((x, z) -> new StagedMetrePatch.DryColumn(2000, 1900 + x + z),
                "native-parents/cirque-collapse-v2", bounds, 4);
        check(!dry.witness().patchFingerprint().equals(otherIdentity.witness().patchFingerprint()),
                "native parent/process identity enters the fingerprint");
        rejects(() -> StagedMetrePatch.sampleFinalDry((x, z) -> new StagedMetrePatch.DryColumn(2000, 2001),
                "unfunded-deposit", bounds, 4), "dry seam does not invent deposited material");
        rejects(() -> StagedMetrePatch.sampleFinalDry((x, z) -> new StagedMetrePatch.DryColumn(2000, Double.NaN),
                "invalid", bounds, 4), "nonfinite geometry is blocking");
        rejects(() -> StagedMetrePatch.sampleFinalDry((x, z) -> new StagedMetrePatch.DryColumn(2000, 1900),
                "", bounds, 4), "source identity is mandatory");
        rejects(() -> StagedMetrePatch.sampleFinalDry((x, z) -> new StagedMetrePatch.DryColumn(2000, 1900),
                "budget", bounds, 3), "final dry seam never coarsens an exhausted support");
    }

    private static void cirqueAdapter() {
        var bounds = new StagedMetrePatch.Bounds(-4, -4, 9, 9);
        var shape = com.geolab.worldgen.v3.CirqueMorphology.neutral();
        var cut = new MetreCirqueDryAdapter.Cut("native-cirque", 0, 0, 2100, 4, 0, 1, 4, shape);
        double[] hostHeight = {2200};
        var adapter = new MetreCirqueDryAdapter((x, z) -> hostHeight[0], "native-host-v1",
                "test:native-parent-geometry", bounds, List.of(cut));
        var dry = adapter.stage(81);
        check(dry.stagedHeight(0, 0) == 2100 + shape.height(0, 0, 4, 1, 4),
                "native adapter delegates to the existing V3 cirque morphology exactly");
        check(dry.witness().columns() == 81 && dry.witness().removedCubicMetres() > 0,
                "native cirque freezes metre-resolution dry geometry and erosion quantity");
        hostHeight[0] = 2300;
        check(dry.stagedHeight(0, 0) == 2100 + shape.height(0, 0, 4, 1, 4),
                "native cirque staging is immutable after source changes");
        check(!adapter.stage(81).witness().patchFingerprint().equals(dry.witness().patchFingerprint()),
                "changed host samples change the dry fingerprint even under the same parent identity");
        rejects(() -> adapter.column(5, 0), "native cirque does not read outside real support");
        rejects(() -> adapter.stage(80), "native cirque cannot shrink/coarsen an exhausted support");
        rejects(() -> new MetreCirqueDryAdapter((x, z) -> 2200, "host", "parent", bounds, List.of(cut, cut)),
                "native cirque process identities must be unique");

        // Synthetic parent evidence tests dataflow only: no publication is approved here.
        var outlets = new java.util.ArrayList<StagedMetreHydrology.Outlet>();
        for (int z = -4; z <= 4; z++) for (int x = -4; x <= 4; x++)
            if (x == -4 || x == 4 || z == -4 || z == 4)
                outlets.add(new StagedMetreHydrology.Outlet("edge/" + x + "/" + z, x, z, dry.stagedHeight(x, z)));
        var parent = new StagedMetreHydrology.Parent("test:cirque-basin", "test:recharge-contract",
                dry.witness().patchFingerprint(), 0, 0, outlets,
                new com.geolab.worldgen.v3.StaticBasinSolver.WaterBudget(10, 0, 2000));
        var water = StagedMetreHydrology.compile(dry, parent, 81);
        check(water.witness().quantizedWaterBlocks() > 0, "existing basin solver consumes the final native cirque bed");
        check(water.stagedColumn(0, 0).waterFirstAirY().isPresent(), "native cirque water remains a separately compiled outcome");
        var materials = SpatialMetreMaterialLedger.forPatch(dry, List.of(new SpatialMetreMaterialLedger.Entry(
                "geolab:host-bedrock", "test:observed-one-cell-surface-layer", 81, 81)));
        check(materials.binds(dry), "explicit surface material observation binds the exact cirque dry geometry");
    }

    private static ExhibitSelection.Contract contract(WorldRecipe world, String relation, String witness) {
        String context = world.selectionRecipe().fingerprint();
        Map<String, List<ExhibitSelection.Candidate>> pools = new HashMap<>();
        for (String planId : world.accountingDomains().get(0).planIds()) {
            var normal = new ExhibitSelection.Candidate(planId + "/normal", planId,
                    new ExhibitSelection.Outcome(context, false, "ridge", null, Map.of(), Set.of(relation)), Set.of());
            var special = new ExhibitSelection.Candidate(planId + "/special", planId,
                    new ExhibitSelection.Outcome(context, true, "ridge", "witness/" + planId,
                            Map.of(), Set.of(relation)), Set.of());
            pools.put(planId, List.of(normal, special));
        }
        return world.selectionContract(pools, Map.of(), 0);
    }

    private static Map<String, String> witnesses(ExhibitSelection.Contract contract, String witness) {
        Map<String, String> result = new HashMap<>();
        for (String planId : contract.domains().get(0).planIds()) result.put(planId, witness);
        return result;
    }

    private static MetreValleyNetwork network(String hostId) {
        var nodes = List.of(new Node("head", new Point(-500, 0), 1500, 1_000_000, .6, .7, 0),
                new Node("outlet", new Point(500, 0), 1100, 1_000_000, .6, .7, 0));
        var reaches = List.of(new Reach("main", "head", "outlet",
                List.of(new Point(-500, 0), new Point(0, 0), new Point(500, 0))));
        return new MetreValleyNetwork(nodes, reaches, new Settings(600, 3000, .1, 100, 64, 10_000), hostId);
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }

    private static void rejects(Runnable action, String message) {
        assertions++;
        try {
            action.run();
        } catch (IllegalArgumentException | IllegalStateException expected) {
            return;
        }
        throw new AssertionError(message);
    }
}
