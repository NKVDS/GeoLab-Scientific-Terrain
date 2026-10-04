package com.geolab.worldgen.exhibit;

import com.geolab.worldgen.exhibit.ExhibitSelection.Candidate;
import com.geolab.worldgen.exhibit.ExhibitSelection.Domain;
import com.geolab.worldgen.exhibit.ExhibitSelection.Outcome;
import com.geolab.worldgen.exhibit.ExhibitSelection.Resource;
import com.geolab.worldgen.exhibit.ExhibitSelection.Status;
import com.geolab.worldgen.exhibit.ExhibitSelection.Unit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Standalone contract test, not a terrain realization or high-world engine test. */
public final class WorldRecipeTest {
    private static int assertions;

    public static void main(String[] args) {
        frozenIdentityAndDenominator();
        versioningInvalidatesOldContext();
        selectionModeIsRecipeIdentity();
        naturalNonFiveAccounting();
        exactAccountingThroughFiniteSolver();
        invalidInputs();
        System.out.println("WorldRecipeTest assertions=" + assertions);
    }

    private static WorldRecipe recipe(List<WorldRecipe.DomainSpec> domains) {
        return new WorldRecipe(1, 9812345L, "p0a/1", "modules-sha256", "criteria/1",
                "partition-and-order/1", "parent-sha256", -2048, 6144, 1, 125000, 10000, domains);
    }

    private static void frozenIdentityAndDenominator() {
        var input = new ArrayList<>(List.of(new WorldRecipe.DomainSpec("B", 10),
                new WorldRecipe.DomainSpec("A", 5)));
        WorldRecipe first = recipe(input);
        String fingerprint = first.fingerprint();
        var domains = first.accountingDomains();
        input.clear();
        check(first.fingerprint().equals(fingerprint) && first.domains().size() == 2,
                "external list mutation cannot change fingerprint or frozen denominator");
        check(domains.get(0).id().equals("A") && domains.get(1).id().equals("B"),
                "domain declaration order canonicalized");
        check(domains.get(0).planIds().size() == 5 && domains.get(0).specialQuota() == 2
                        && domains.get(1).planIds().size() == 10 && domains.get(1).specialQuota() == 4,
                "each closed domain has an exact 3:2 accounting quota");
        Set<String> ids = new HashSet<>();
        for (Domain d : domains) ids.addAll(d.planIds());
        check(ids.size() == 15, "no duplicate plan identity across domains");
        check(first.fingerprint().equals(recipe(List.of(new WorldRecipe.DomainSpec("A", 5),
                        new WorldRecipe.DomainSpec("B", 10))).fingerprint()),
                "ordering alone does not change recipe identity");
        rejects(() -> first.domains().clear());
        rejects(() -> domains.get(0).planIds().clear());
    }

    private static void versioningInvalidatesOldContext() {
        WorldRecipe base = recipe(List.of(new WorldRecipe.DomainSpec("A", 5)));
        var changed = List.of(
                new WorldRecipe(2, 9812345L, "p0a/1", "modules-sha256", "criteria/1", "partition-and-order/1", "parent-sha256", -2048, 6144, 1, 125000, 10000, base.domains()),
                new WorldRecipe(1, 9812346L, "p0a/1", "modules-sha256", "criteria/1", "partition-and-order/1", "parent-sha256", -2048, 6144, 1, 125000, 10000, base.domains()),
                new WorldRecipe(1, 9812345L, "p0a/2", "modules-sha256", "criteria/1", "partition-and-order/1", "parent-sha256", -2048, 6144, 1, 125000, 10000, base.domains()),
                new WorldRecipe(1, 9812345L, "p0a/1", "modules-sha256-new", "criteria/1", "partition-and-order/1", "parent-sha256", -2048, 6144, 1, 125000, 10000, base.domains()),
                new WorldRecipe(1, 9812345L, "p0a/1", "modules-sha256", "criteria/2", "partition-and-order/1", "parent-sha256", -2048, 6144, 1, 125000, 10000, base.domains()),
                new WorldRecipe(1, 9812345L, "p0a/1", "modules-sha256", "criteria/1", "partition-and-order/2", "parent-sha256", -2048, 6144, 1, 125000, 10000, base.domains()),
                new WorldRecipe(1, 9812345L, "p0a/1", "modules-sha256", "criteria/1", "partition-and-order/1", "parent-sha256-new", -2048, 6144, 1, 125000, 10000, base.domains()),
                new WorldRecipe(1, 9812345L, "p0a/1", "modules-sha256", "criteria/1", "partition-and-order/1", "parent-sha256", -1536, 4608, 1, 125000, 10000, base.domains()),
                new WorldRecipe(1, 9812345L, "p0a/1", "modules-sha256", "criteria/1", "partition-and-order/1", "parent-sha256", -2048, 6144, 2, 125000, 10000, base.domains()),
                new WorldRecipe(1, 9812345L, "p0a/1", "modules-sha256", "criteria/1", "partition-and-order/1", "parent-sha256", -2048, 6144, 1, 125001, 10000, base.domains()),
                new WorldRecipe(1, 9812345L, "p0a/1", "modules-sha256", "criteria/1", "partition-and-order/1", "parent-sha256", -2048, 6144, 1, 125000, 10001, base.domains()),
                recipe(List.of(new WorldRecipe.DomainSpec("A", 10))),
                recipe(List.of(new WorldRecipe.DomainSpec("B", 5)))
        );
        for (WorldRecipe newer : changed) {
            check(!base.fingerprint().equals(newer.fingerprint()), "changed input must invalidate recipe");
            check(!base.selectionRecipe().fingerprint().equals(newer.selectionRecipe().fingerprint()),
                    "changed input must invalidate old observed candidate context");
        }
    }

    private static void exactAccountingThroughFiniteSolver() {
        WorldRecipe recipe = recipe(List.of(new WorldRecipe.DomainSpec("A", 5),
                new WorldRecipe.DomainSpec("B", 5)));
        Resource rock = new Resource("parent/ridge-1", Unit.SOLID_ROCK_VOLUME);
        Map<String, List<Candidate>> pools = new HashMap<>();
        for (Domain domain : recipe.accountingDomains()) for (String id : domain.planIds()) {
            String context = recipe.selectionRecipe().fingerprint();
            pools.put(id, List.of(new Candidate(id + "/normal", id,
                            new Outcome(context, false, "ordinary-ridge", "ordinary/" + id, Map.of(), Set.of()), Set.of()),
                    new Candidate(id + "/special", id,
                            new Outcome(context, true, "joint-ridge", "focus/" + id, Map.of(rock, 1L), Set.of()), Set.of())));
        }
        var result = ExhibitSelection.solve(recipe.selectionContract(pools, Map.of(rock, 4L), 1));
        check(result.status() == Status.FEASIBLE_FOR_POOL && result.selected().size() == 10,
                "finite candidates produce a full selection, not a sampled denominator");
        for (Domain domain : recipe.accountingDomains())
            check(domain.planIds().stream().filter(id -> result.selected().get(id).outcome().special()).count() == 2,
                    "each domain exactly 2 special / 3 normal, not a probability draw");
        pools.remove(recipe.accountingDomains().get(0).planIds().get(0));
        check(ExhibitSelection.solve(recipe.selectionContract(pools, Map.of(rock, 4L), 1)).status() == Status.MODEL_INVALID,
                "missing planned site cannot silently leave the denominator");
    }

    private static void selectionModeIsRecipeIdentity() {
        WorldRecipe exhibit = recipe(List.of(new WorldRecipe.DomainSpec("A", 5)));
        WorldRecipe natural = new WorldRecipe(1, 9812345L, "p0a/1", "modules-sha256", "criteria/1",
                "partition-and-order/1", "parent-sha256", -2048, 6144, 1, 125000, 10000,
                exhibit.domains(), ExhibitSelection.Mode.PRODUCTION_NATURAL);
        check(exhibit.selectionMode() == ExhibitSelection.Mode.EXHIBIT_40_PERCENT,
                "legacy recipe constructor retains exhibit mode");
        check(!exhibit.fingerprint().equals(natural.fingerprint())
                        && !exhibit.selectionRecipe().fingerprint().equals(natural.selectionRecipe().fingerprint()),
                "selection mode is bound to world and candidate context fingerprints");
        ExhibitSelection.Contract exhibitContract = exhibit.selectionContract(Map.of(), Map.of(), 0);
        ExhibitSelection.Contract naturalContract = natural.selectionContract(Map.of(), Map.of(), 0);
        check(exhibitContract.mode() == ExhibitSelection.Mode.EXHIBIT_40_PERCENT
                        && naturalContract.mode() == ExhibitSelection.Mode.PRODUCTION_NATURAL,
                "recipe mode is carried into the selection contract");
        check(!ApprovedPlanProvider.matchesWorld(exhibit, naturalContract),
                "a contract cannot substitute selection mode after recipe freeze");
        check(!ApprovedPlanProvider.contractFingerprint(exhibitContract)
                        .equals(ApprovedPlanProvider.contractFingerprint(naturalContract)),
                "contract fingerprint independently binds selection mode");
    }

    private static void invalidInputs() {
        rejects(() -> new WorldRecipe.DomainSpec("", 5));
        rejects(() -> new WorldRecipe.DomainSpec("A", 6));
        rejects(() -> recipe(List.of(new WorldRecipe.DomainSpec("A", 5), new WorldRecipe.DomainSpec("A", 10))));
        rejects(() -> recipe(List.of()));
        rejects(() -> new WorldRecipe(1, 0, "a", "m", "c", "p", "parent", -2048, 6144, 1, 0, 10,
                List.of(new WorldRecipe.DomainSpec("A", 5))));
    }

    private static void naturalNonFiveAccounting() {
        var odd = new WorldRecipe.DomainSpec("A", 7, ExhibitSelection.Mode.PRODUCTION_NATURAL);
        WorldRecipe natural = new WorldRecipe(1, 9812345L, "p0a/1", "modules-sha256", "criteria/1",
                "partition-and-order/1", "parent-sha256", -2048, 6144, 1, 125000, 10000,
                List.of(odd), ExhibitSelection.Mode.PRODUCTION_NATURAL);
        check(natural.accountingDomains().get(0).planIds().size() == 7,
                "natural accounting retains its actual non-5 denominator");
        check(natural.accountingDomains().get(0).mode() == ExhibitSelection.Mode.PRODUCTION_NATURAL,
                "domain conversion retains natural mode");
        rejects(() -> recipe(List.of(odd)));
    }

    private static void rejects(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException | UnsupportedOperationException expected) { assertions++; return; }
        throw new AssertionError("Expected invalid or immutable input to be rejected");
    }
    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
}
