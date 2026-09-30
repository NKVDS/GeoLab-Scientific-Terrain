package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ApprovedPlanProvider;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.exhibit.WorldRecipe;
import com.geolab.worldgen.v3.NearestLandformSearch;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Synthetic approvals validate observation plumbing, not production landforms or quota evidence. */
public final class ApprovedMetreCatalogueTest {
    private static int assertions;
    public static void main(String[] args) {
        var world = new WorldRecipe(1, 9L, "catalogue-fixture-only", "deps", "criteria", "fixtures", "parent",
                -2048, 6144, 1, 1_000_000, 1000, List.of(new WorldRecipe.DomainSpec("fixture", 5)));
        List<NativeMetreColumnSource.Binding> bindings = new ArrayList<>();
        Map<String, List<ExhibitSelection.Candidate>> pools = new HashMap<>();
        Map<String, String> summaries = new HashMap<>();
        int[] line = {0, 12, 7, 4, 7, 10, 0};
        var plans = world.accountingDomains().getFirst().planIds();
        for (int i = 0; i < 5; i++) {
            var b = new StagedMetrePatch.Bounds(i * 7, 0, 7, 3);
            var dry = StagedMetrePatch.sampleFinalDry((x, z) -> new StagedMetrePatch.DryColumn(2000,
                    1900 + (z == 1 ? line[x - b.minX()] : 0)), "native-directory-fixture", b, 21);
            String plan = plans.get(i);
            bindings.add(new NativeMetreColumnSource.Binding(plan, dry));
            var outcome = new ExhibitSelection.Outcome(world.selectionRecipe().fingerprint(), i < 2,
                    "fixture-only", i < 2 ? "fixture-witness/" + plan : null, Map.of(), Set.of(dry.geometryRelation()));
            pools.put(plan, List.of(new ExhibitSelection.Candidate("fixture/" + plan, plan, outcome, Set.of())));
            summaries.put(plan, dry.witness().toString());
        }
        var contract = world.selectionContract(pools, Map.of(), 1);
        var provider = ApprovedPlanProvider.approve(world, contract, "fixture-only", summaries);
        var settings = new ApprovedMetreCatalogue.Settings(2, 105, 16);
        var catalogue = ApprovedMetreCatalogue.bind(world, contract, provider, bindings, settings);
        check(catalogue.observations().size() == 15, "two actual summits and one actual col per observed fixture");
        check(catalogue.observations().stream().noneMatch(o -> o.target().labels().contains("geolab:horn")), "generic maxima not relabelled as horns");
        var query = new NearestLandformSearch.Query(3.5, 1.5, 1, "geolab:col", 100);
        var found = catalogue.search(query, () -> false);
        check(found.status() == NearestLandformSearch.Status.FOUND && found.distance() == 0,
                "nearest uses actual observed saddle anchor");
        check(found.target().orElseThrow().groundY() == 1904, "actual native solid top rather than legacy event height");
        check(catalogue.search(new NearestLandformSearch.Query(1.5, 1.5, 1, "geolab:horn", 100), () -> false)
                .status() == NearestLandformSearch.Status.NOT_FOUND_IN_RADIUS, "absence only within surveyed support");
        rejects(() -> catalogue.search(new NearestLandformSearch.Query(3.5, 1.5, 10, "geolab:col", 100), () -> false),
                "partial support cannot claim global nearest or absence");
        check(catalogue.search(query, () -> true).status() == NearestLandformSearch.Status.CANCELLED, "search cancellation retained");
        var reversed = new ArrayList<>(bindings); java.util.Collections.reverse(reversed);
        check(catalogue.observations().equals(ApprovedMetreCatalogue.bind(world, contract, provider, reversed, settings).observations()),
                "binding order does not change actual catalogue");
        rejects(() -> ApprovedMetreCatalogue.bind(world, contract, provider, bindings,
                new ApprovedMetreCatalogue.Settings(2, 104, 16)), "observation budget failure does not invent targets");
        var notReady = new ApprovedPlanProvider();
        rejects(() -> ApprovedMetreCatalogue.bind(world, contract, notReady, bindings, settings), "no saved flag or unchecked approval bypass");
        provider.publishFailure(world, contract,
                new ExhibitSelection.Result(ExhibitSelection.Status.INFEASIBLE_FOR_POOL, Map.of(), null, 0, "fixture revocation"),
                "fixture revocation");
        rejects(catalogue::observations, "revoked catalogue does not serve stale targets");
        System.out.println("APPROVED_METRE_CATALOGUE_OK assertions=" + assertions + " synthetic_approval=true block_writes=false");
    }
    private static void check(boolean ok, String label) { assertions++; if (!ok) throw new AssertionError(label); }
    private static void rejects(Runnable action, String label) {
        assertions++;
        try { action.run(); } catch (IllegalArgumentException | IllegalStateException expected) { return; }
        throw new AssertionError(label);
    }
}
