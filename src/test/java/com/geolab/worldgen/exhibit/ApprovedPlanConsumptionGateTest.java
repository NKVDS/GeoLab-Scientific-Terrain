package com.geolab.worldgen.exhibit;

import com.geolab.worldgen.exhibit.ApprovedPlanConsumptionGate.Status;
import com.geolab.worldgen.exhibit.ExhibitSelection.Candidate;
import com.geolab.worldgen.exhibit.ExhibitSelection.Contract;
import com.geolab.worldgen.exhibit.ExhibitSelection.Outcome;
import com.geolab.worldgen.exhibit.ExhibitSelection.Resource;
import com.geolab.worldgen.exhibit.ExhibitSelection.Result;
import com.geolab.worldgen.exhibit.ExhibitSelection.Unit;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Focused P0b pre-write seam test; no terrain or client code is exercised. */
public final class ApprovedPlanConsumptionGateTest {
    private static int assertions;
    private static final Resource ROCK = new Resource("source/ridge", Unit.SOLID_ROCK_VOLUME);

    public static void main(String[] args) {
        unavailableAndMismatchPerformNoWrites();
        invalidInputAndCommitFailureDoNotReportSuccess();
        approvedMatchingPlanReachesOnlyTheScientificSeam();
        System.out.println("APPROVED_PLAN_CONSUMPTION_GATE_TEST_OK assertions=" + assertions);
    }

    private static void unavailableAndMismatchPerformNoWrites() {
        WorldRecipe world = world(42L);
        Contract contract = contract(world);
        ApprovedPlanProvider empty = new ApprovedPlanProvider();
        int[] writes = {0};
        ApprovedPlanConsumptionGate.Result notReady = ApprovedPlanConsumptionGate.consume(
                world, contract, empty, plan -> writes[0]++);
        check(notReady.status() == Status.BLOCKED_NOT_READY, "missing approval blocks the new path");
        check(writes[0] == 0, "not-ready approval performs zero writes");

        ApprovedPlan plan = approved(world, contract);
        ApprovedPlanProvider provider = new ApprovedPlanProvider(plan);
        ApprovedPlanConsumptionGate.Result mismatch = ApprovedPlanConsumptionGate.consume(
                world(43L), contract, provider, ignored -> writes[0]++);
        check(mismatch.status() == Status.BLOCKED_FINGERPRINT_MISMATCH,
                "changed recipe cannot consume the old approval");
        check(writes[0] == 0, "fingerprint mismatch performs zero writes");

        provider.publishFailure(world, contract,
                new Result(com.geolab.worldgen.exhibit.ExhibitSelection.Status.SEARCH_EXHAUSTED_UNKNOWN,
                        Map.of(), null, 1, "budget exhausted"), "budget exhausted");
        ApprovedPlanConsumptionGate.Result failed = ApprovedPlanConsumptionGate.consume(
                world, contract, provider, ignored -> writes[0]++);
        check(failed.status() == Status.BLOCKED_FAILED, "failed planning blocks the new path");
        check(writes[0] == 0, "failed planning performs zero writes");
    }

    private static void invalidInputAndCommitFailureDoNotReportSuccess() {
        WorldRecipe world = world(42L);
        Contract contract = contract(world);
        int[] writes = {0};
        ApprovedPlanConsumptionGate.Result invalid = ApprovedPlanConsumptionGate.consume(
                world, contract, null, ignored -> writes[0]++);
        check(invalid.status() == Status.BLOCKED_INVALID_INPUT, "missing provider blocks consumption");
        check(writes[0] == 0, "invalid input performs zero writes");

        ApprovedPlanProvider provider = new ApprovedPlanProvider(approved(world, contract));
        boolean propagated = false;
        try {
            ApprovedPlanConsumptionGate.consume(world, contract, provider, ignored -> {
                throw new IllegalStateException("commit failed");
            });
        } catch (IllegalStateException exception) {
            propagated = "commit failed".equals(exception.getMessage());
        }
        check(propagated, "a failed commit must propagate, never return COMMITTED");
    }

    private static void approvedMatchingPlanReachesOnlyTheScientificSeam() {
        WorldRecipe world = world(42L);
        Contract contract = contract(world);
        ApprovedPlanProvider provider = new ApprovedPlanProvider(approved(world, contract));
        int[] writes = {0};
        ApprovedPlanConsumptionGate.Result result = ApprovedPlanConsumptionGate.consume(
                world, contract, provider, plan -> {
                    check(plan.state() == ApprovedPlan.State.APPROVED,
                            "only the immutable approved plan reaches the seam");
                    writes[0]++;
                });
        check(result.status() == Status.COMMITTED, "matching approval reaches the scientific seam");
        check(writes[0] == 1, "matching approval invokes exactly one write seam");
    }

    private static ApprovedPlan approved(WorldRecipe world, Contract contract) {
        Result result = ExhibitSelection.solve(contract);
        check(result.status() == ExhibitSelection.Status.FEASIBLE_FOR_POOL, "fixture must be feasible");
        Map<String, String> witnesses = new HashMap<>();
        for (String planId : result.selected().keySet()) witnesses.put(planId, "witness/" + planId);
        return ApprovedPlan.approve(world, contract, result, "deps/sha256", witnesses);
    }

    private static WorldRecipe world(long seed) {
        return new WorldRecipe(1, seed, "p0a/1", "modules-sha256", "criteria/1",
                "partition-and-order/1", "parent-sha256", -2048, 6144, 1, 125000, 10000,
                java.util.List.of(new WorldRecipe.DomainSpec("A", 5)));
    }

    private static Contract contract(WorldRecipe world) {
        Map<String, java.util.List<Candidate>> pools = new HashMap<>();
        String context = world.selectionRecipe().fingerprint();
        for (String planId : world.accountingDomains().get(0).planIds()) {
            pools.put(planId, java.util.List.of(
                    new Candidate(planId + "/normal", planId,
                            new Outcome(context, false, "ridge", null, Map.of(), Set.of()), Set.of()),
                    new Candidate(planId + "/special", planId,
                            new Outcome(context, true, "ridge", "focus/" + planId,
                                    Map.of(ROCK, 1L), Set.of()), Set.of())));
        }
        return world.selectionContract(pools, Map.of(ROCK, 2L), 0);
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
}
