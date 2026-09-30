package com.geolab.worldgen.exhibit;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.geolab.worldgen.exhibit.ExhibitSelection.Candidate;
import com.geolab.worldgen.exhibit.ExhibitSelection.Resource;
import com.geolab.worldgen.exhibit.ExhibitSelection.Unit;

/** P0b publication and no-fallback contract checks. */
public final class ApprovedPlanTest {
    private static int assertions;
    public static void main(String[] args) {
        approveAndConsumeOnlyMatchingCandidates(); blockEveryNonApprovedOutcome(); rejectRecipeAndCandidateDrift();
        System.out.println("ApprovedPlanTest assertions=" + assertions);
    }
    private static WorldRecipe recipe() {
        return new WorldRecipe(1, 42L, "p0a/1", "modules", "criteria/1", "partition/1", "parent",
                -2048, 6144, 1, 1000, 1000, List.of(new WorldRecipe.DomainSpec("bare-rock", 5)));
    }
    private static Map<String, List<Candidate>> candidates(WorldRecipe recipe, boolean feasible) {
        Map<String, List<Candidate>> pools = new HashMap<>();
        for (String planId : recipe.accountingDomains().get(0).planIds()) {
            String context = recipe.selectionRecipe().fingerprint();
            Candidate normal = new Candidate(planId + "/normal", planId,
                    new ExhibitSelection.Outcome(context, false, "ordinary", "ordinary/" + planId, Map.of(), Set.of()), Set.of());
            Candidate special = new Candidate(planId + "/special", planId,
                    new ExhibitSelection.Outcome(context, true, "cirque", "focus/" + planId,
                            feasible ? Map.of() : Map.of(new Resource("missing", Unit.SOLID_ROCK_VOLUME), 1L), Set.of()), Set.of());
            pools.put(planId, List.of(normal, special));
        }
        return pools;
    }
    private static ApprovedPlanProvider approve(WorldRecipe world, ExhibitSelection.Contract contract) {
        var result = ExhibitSelection.solve(contract);
        Map<String, String> witnesses = new HashMap<>();
        result.selected().forEach((id, candidate) -> witnesses.put(id, "abstract-test-witness/" + candidate.id()));
        return ApprovedPlanProvider.approve(world, contract, "test-dependencies", witnesses);
    }
    private static void approveAndConsumeOnlyMatchingCandidates() {
        WorldRecipe recipe = recipe();
        var contract = recipe.selectionContract(candidates(recipe, true), Map.of(), 1);
        ApprovedPlanProvider provider = approve(recipe, contract);
        check(provider.plan().state() == ApprovedPlan.State.APPROVED, "feasible result is explicitly approved");
        check(provider.plan().selected().size() == 5, "approved plan includes the complete denominator");
        for (String id : recipe.accountingDomains().get(0).planIds())
            check(provider.requireCandidate(contract, id).planId().equals(id), "consumer receives selected candidate only");
        try { provider.plan().selected().clear(); throw new AssertionError("approved map is mutable"); }
        catch (UnsupportedOperationException expected) { assertions++; }
    }
    private static void blockEveryNonApprovedOutcome() {
        WorldRecipe recipe = recipe();
        var infeasible = recipe.selectionContract(candidates(recipe, false), Map.of(), 1);
        try { approve(recipe, infeasible); throw new AssertionError("infeasible pool published"); }
        catch (ApprovedPlanProvider.PlanningBlockedException expected) { check(expected.code() == ApprovedPlanProvider.BlockCode.MODEL_INVALID, "undeclared demand is model-invalid"); }
        var empty = new HashMap<>(candidates(recipe, true)); empty.remove(recipe.accountingDomains().get(0).planIds().get(0));
        try { approve(recipe, recipe.selectionContract(empty, Map.of(), 1)); throw new AssertionError("missing denominator published"); }
        catch (ApprovedPlanProvider.PlanningBlockedException expected) { check(expected.code() == ApprovedPlanProvider.BlockCode.MODEL_INVALID, "missing denominator blocks publication"); }
    }
    private static void rejectRecipeAndCandidateDrift() {
        WorldRecipe recipe = recipe();
        var contract = recipe.selectionContract(candidates(recipe, true), Map.of(), 1);
        ApprovedPlanProvider provider = approve(recipe, contract);
        WorldRecipe changed = new WorldRecipe(2, 42L, "p0a/1", "modules", "criteria/1", "partition/1", "parent",
                -2048, 6144, 1, 1000, 1000, List.of(new WorldRecipe.DomainSpec("bare-rock", 5)));
        try { provider.require(changed.selectionContract(candidates(changed, true), Map.of(), 1)); throw new AssertionError("recipe drift accepted"); }
        catch (ApprovedPlanProvider.PlanningBlockedException expected) { check(expected.code() == ApprovedPlanProvider.BlockCode.RECIPE_MISMATCH, "recipe drift blocks"); }
        Map<String, List<Candidate>> drifted = new HashMap<>(candidates(recipe, true));
        String id = recipe.accountingDomains().get(0).planIds().get(0);
        drifted.put(id, List.of(new Candidate(id + "/changed", id,
                new ExhibitSelection.Outcome(recipe.selectionRecipe().fingerprint(), false, "ordinary", "ordinary/changed", Map.of(), Set.of()), Set.of())));
        try { provider.requireCandidate(recipe.selectionContract(drifted, Map.of(), 1), id); throw new AssertionError("candidate drift accepted"); }
        catch (ApprovedPlanProvider.PlanningBlockedException expected) { check(expected.code() == ApprovedPlanProvider.BlockCode.CANDIDATE_MISMATCH, "candidate drift blocks"); }
    }
    private static void check(boolean condition, String message) { assertions++; if (!condition) throw new AssertionError(message); }
}
