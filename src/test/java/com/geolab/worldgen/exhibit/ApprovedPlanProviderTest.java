package com.geolab.worldgen.exhibit;

import com.geolab.worldgen.exhibit.ExhibitSelection.Candidate;
import com.geolab.worldgen.exhibit.ExhibitSelection.Contract;
import com.geolab.worldgen.exhibit.ExhibitSelection.Domain;
import com.geolab.worldgen.exhibit.ExhibitSelection.Outcome;
import com.geolab.worldgen.exhibit.ExhibitSelection.Resource;
import com.geolab.worldgen.exhibit.ExhibitSelection.Result;
import com.geolab.worldgen.exhibit.ExhibitSelection.Status;
import com.geolab.worldgen.exhibit.ExhibitSelection.Unit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;

/** Focused P0b contract test; it does not write terrain or exercise generators. */
public final class ApprovedPlanProviderTest {
    private static int assertions;
    private static final Resource ROCK = new Resource("source/ridge", Unit.SOLID_ROCK_VOLUME);

    public static void main(String[] args) throws Exception {
        immutableApprovalAndExactConsumption();
        missingAndChangedContextsFailClosed();
        explicitFailuresNeverBecomeApprovals();
        canonicalOrderAndUnselectedInputsAreBound();
        invalidInputsCannotInventWitnessesOrReplaceContext();
        concurrentLeasesAndQueuedRevocation();
        callbackUpgradesAndExceptionsReleaseAuthority();
        System.out.println("APPROVED_PLAN_PROVIDER_TEST_OK assertions=" + assertions);
    }

    private static void canonicalOrderAndUnselectedInputsAreBound() {
        WorldRecipe world = world(42L);
        Contract original = contract(world);
        Result selection = ExhibitSelection.solve(original);
        ApprovedPlan approved = ApprovedPlan.approve(world, original, selection, "deps/sha256", witnesses(selection));
        var provider = new ApprovedPlanProvider(approved);
        Map<String, List<Candidate>> reversed = new java.util.LinkedHashMap<>();
        original.candidates().entrySet().stream().sorted(Map.Entry.<String, List<Candidate>>comparingByKey().reversed())
                .forEach(entry -> reversed.put(entry.getKey(), entry.getValue().reversed()));
        Contract reordered = new Contract(original.recipe(),
                List.of(new Domain("A", original.domains().get(0).planIds().reversed())),
                reversed, original.supplies(), original.minSpecialFamilies());
        ApprovedPlan reorderedApproval = ApprovedPlan.approve(world, reordered, ExhibitSelection.solve(reordered),
                "deps/sha256", witnesses(selection));
        check(approved.approvalFingerprint().equals(reorderedApproval.approvalFingerprint()),
                "map, pool, and domain slot ordering cannot change approval fingerprint");
        check(provider.consume(world, reordered).status() == ApprovedPlanProvider.ReadStatus.APPROVED,
                "canonical equivalent contract remains usable");

        Map<String, List<Candidate>> changed = new HashMap<>(original.candidates());
        String id = original.domains().get(0).planIds().get(0);
        Candidate unselected = changed.get(id).stream().filter(c -> !c.equals(selection.selected().get(id))).findFirst().orElseThrow();
        var outcome = unselected.outcome();
        Candidate mutated = new Candidate(unselected.id(), id, new Outcome(outcome.contextFingerprint(),
                outcome.special(), outcome.primaryFamily(), outcome.witnessId(), outcome.demand(), Set.of("new-condition")),
                unselected.incompatibleIds());
        changed.put(id, changed.get(id).stream().map(c -> c == unselected ? mutated : c).toList());
        Contract drift = new Contract(original.recipe(), original.domains(), changed, original.supplies(), 0);
        check(provider.consume(world, drift).status() == ApprovedPlanProvider.ReadStatus.FINGERPRINT_MISMATCH,
                "even an unselected alternative is bound to the approved contract");
        Contract criterion = new Contract(original.recipe(), original.domains(), original.candidates(), original.supplies(), 1);
        check(provider.consume(criterion).status() == ApprovedPlanProvider.ReadStatus.FINGERPRINT_MISMATCH,
                "family coverage criteria are frozen too");
        System.out.println("APPROVED_PLAN_CANONICAL_FINGERPRINT=" + approved.approvalFingerprint());
    }

    private static void invalidInputsCannotInventWitnessesOrReplaceContext() {
        WorldRecipe world = world(42L);
        Contract contract = contract(world);
        Result result = ExhibitSelection.solve(contract);
        rejects(() -> ApprovedPlan.approve(null, contract, result, "deps", witnesses(result)));
        var extra = new HashMap<>(witnesses(result));
        extra.put("nonexistent-plan", "unearned-witness");
        rejects(() -> ApprovedPlan.approve(world, contract, result, "deps", extra));
        var provider = new ApprovedPlanProvider(ApprovedPlan.approve(world, contract, result, "deps", witnesses(result)));
        var failure = new Result(Status.SEARCH_EXHAUSTED_UNKNOWN, Map.of(), null, 1, "exhausted");
        WorldRecipe another = world(43L);
        rejects(() -> provider.publishFailure(another, contract(another), failure, "different world"));
        check(provider.consume(world, contract).status() == ApprovedPlanProvider.ReadStatus.APPROVED,
                "rejected foreign failure cannot invalidate the original approval");
        rejects(() -> provider.publishFailure(world, contract, result, "fake failure"));
        check(provider.consume((WorldRecipe) null).status() == ApprovedPlanProvider.ReadStatus.INVALID_INPUT,
                "null world is not an implicit default");
    }

    private static void immutableApprovalAndExactConsumption() {
        WorldRecipe world = world(42L);
        Contract contract = contract(world);
        Result result = ExhibitSelection.solve(contract);
        check(result.status() == Status.FEASIBLE_FOR_POOL, "fixture must produce a feasible finite result");
        Map<String, String> witnessSummaries = new HashMap<>();
        for (String planId : result.selected().keySet()) witnessSummaries.put(planId, "witness/" + planId);
        ApprovedPlan plan = ApprovedPlan.approve(world, contract, result, "deps/sha256", witnessSummaries);

        witnessSummaries.clear();
        check(plan.state() == ApprovedPlan.State.APPROVED, "approved plan has explicit approved state");
        check(plan.worldRecipeFingerprint().equals(world.fingerprint()), "approval binds world recipe fingerprint");
        check(plan.selectionFingerprint().equals(contract.recipe().fingerprint()), "approval binds selection fingerprint");
        check(plan.decisions().size() == 5 && plan.witnessSummaries().size() == 5,
                "approval freezes the complete denominator and witness summaries");
        check(plan.witnessRecords().entrySet().stream().allMatch(entry -> {
                    var candidate = plan.decision(entry.getKey());
                    var witness = entry.getValue();
                    return witness.planId().equals(entry.getKey())
                            && witness.candidateId().equals(candidate.id())
                            && witness.contextFingerprint().equals(candidate.outcome().contextFingerprint())
                            && java.util.Objects.equals(witness.witnessId(), candidate.outcome().witnessId());
                }), "frozen witness identities bind each selected candidate and context");
        rejects(() -> plan.decisions().clear());
        rejects(() -> plan.witnessSummaries().clear());
        rejects(() -> plan.witnessRecords().clear());

        ApprovedPlanProvider provider = new ApprovedPlanProvider(plan);
        check(provider.consume(world, contract).status() == ApprovedPlanProvider.ReadStatus.APPROVED,
                "exact world and selection context is consumable");
        check(provider.consume(world).status() == ApprovedPlanProvider.ReadStatus.APPROVED,
                "world entry point consumes the same approved plan");
        check(provider.consume(contract).status() == ApprovedPlanProvider.ReadStatus.APPROVED,
                "selection entry point consumes the same approved plan");
        check(provider.consume(world, contract).plan().orElseThrow().approvalFingerprint()
                        .equals(plan.approvalFingerprint()),
                "provider returns the immutable approval summary, not a regenerated choice");
        Result forged = new Result(Status.FEASIBLE_FOR_POOL, Map.of(), "forged", 0, "fabricated");
        rejects(() -> ApprovedPlan.approve(world, contract, forged, "deps/sha256", Map.of()));
        rejects(() -> ApprovedPlan.approve(world, contract, result, "deps/sha256", Map.of()));
        Map<String, ApprovedPlan.WitnessSummary> mismatched = new HashMap<>();
        for (Map.Entry<String, Candidate> entry : result.selected().entrySet()) {
            Candidate candidate = entry.getValue();
            mismatched.put(entry.getKey(), new ApprovedPlan.WitnessSummary(entry.getKey(),
                    candidate.id(), candidate.outcome().contextFingerprint(), candidate.outcome().witnessId(),
                    "summary/" + entry.getKey()));
        }
        ApprovedPlan structured = ApprovedPlan.approveWithWitnessRecords(world, contract, result,
                "deps/sha256", mismatched);
        check(structured.witnessRecords().equals(mismatched),
                "matching structured witness records are frozen without altering their identities");
        String firstPlan = mismatched.keySet().stream().sorted().findFirst().orElseThrow();
        ApprovedPlan.WitnessSummary original = mismatched.get(firstPlan);
        mismatched.put(firstPlan, new ApprovedPlan.WitnessSummary(firstPlan, "wrong-candidate",
                original.contextFingerprint(), original.witnessId(), original.summary()));
        rejects(() -> ApprovedPlan.approveWithWitnessRecords(world, contract, result,
                "deps/sha256", mismatched));
    }

    private static void missingAndChangedContextsFailClosed() {
        WorldRecipe world = world(42L);
        Contract contract = contract(world);
        ApprovedPlanProvider empty = new ApprovedPlanProvider();
        check(empty.consume(world, contract).status() == ApprovedPlanProvider.ReadStatus.NOT_READY,
                "missing approval is explicit not-ready");
        check(empty.consume(world, contract).plan().isEmpty(), "missing approval has no fallback plan");

        Result result = ExhibitSelection.solve(contract);
        ApprovedPlan plan = ApprovedPlan.approve(world, contract, result, "deps/sha256", witnesses(result));
        ApprovedPlanProvider provider = new ApprovedPlanProvider(plan);
        WorldRecipe changedWorld = world(43L);
        check(provider.consume(changedWorld).status() == ApprovedPlanProvider.ReadStatus.FINGERPRINT_MISMATCH,
                "changed world seed cannot consume the old approval");
        check(provider.consume(changedWorld, contract).status() == ApprovedPlanProvider.ReadStatus.FINGERPRINT_MISMATCH,
                "mixed world and selection contexts are rejected before consumption");
        check(provider.consume(world, contractWithDifferentBudget(world)).status()
                        == ApprovedPlanProvider.ReadStatus.FINGERPRINT_MISMATCH,
                "changed selection budget cannot consume the old approval");
        Contract changedSupplies = new Contract(contract.recipe(), contract.domains(),
                contract.candidates(), Map.of(ROCK, 3L), contract.minSpecialFamilies());
        check(provider.consume(changedSupplies).status() == ApprovedPlanProvider.ReadStatus.FINGERPRINT_MISMATCH,
                "changed resource allocation cannot consume old approval despite same recipe fingerprint");
        check(provider.consume(world, changedSupplies).status() == ApprovedPlanProvider.ReadStatus.FINGERPRINT_MISMATCH,
                "combined read rejects changed contract despite same recipe fingerprint");
        ApprovedPlan changedApproval = ApprovedPlan.approve(world, changedSupplies,
                ExhibitSelection.solve(changedSupplies), "deps/sha256", witnesses(result));
        check(!plan.approvalFingerprint().equals(changedApproval.approvalFingerprint()),
                "resource supply is bound to the approval fingerprint");
        Contract changedDenominator = new Contract(contract.recipe(),
                List.of(new Domain("other", contract.domains().get(0).planIds())),
                contract.candidates(), contract.supplies(), contract.minSpecialFamilies());
        rejects(() -> ApprovedPlan.approve(world, changedDenominator, result, "deps/sha256", witnesses(result)));
    }

    private static void explicitFailuresNeverBecomeApprovals() {
        WorldRecipe world = world(42L);
        Contract contract = contract(world);
        Result failed = new Result(Status.SEARCH_EXHAUSTED_UNKNOWN, Map.of(), null, 5, "budget exhausted");
        rejects(() -> ApprovedPlan.approve(world, contract, failed, "deps/sha256", Map.of()));

        ApprovedPlanProvider provider = new ApprovedPlanProvider();
        provider.publishFailure(world, contract, failed, "fixed work budget exhausted");
        check(provider.consume(world, contract).status() == ApprovedPlanProvider.ReadStatus.FAILED,
                "search exhaustion remains an explicit failed state");
        check(provider.consume(world, contract).plan().isEmpty(), "failed state cannot expose a plan");
        check(provider.consume(world(43L), contract).status() == ApprovedPlanProvider.ReadStatus.FINGERPRINT_MISMATCH,
                "failure records are also bound to the same context fingerprints");
        Contract changedSupplies = new Contract(contract.recipe(), contract.domains(),
                contract.candidates(), Map.of(ROCK, 3L), contract.minSpecialFamilies());
        check(provider.consume(world, changedSupplies).status() == ApprovedPlanProvider.ReadStatus.FINGERPRINT_MISMATCH,
                "failure state does not bleed into a changed contract");
    }

    private record LeaseFixture(WorldRecipe world, Contract contract, ApprovedPlanProvider provider,
                                ApprovedPlan plan, ApprovedPlanProvider.ApprovalHandle handle) {}

    private static LeaseFixture leaseFixture(long seed) {
        WorldRecipe world = world(seed);
        Contract contract = contract(world);
        Result result = ExhibitSelection.solve(contract);
        ApprovedPlan plan = ApprovedPlan.approve(world, contract, result, "lease-deps", witnesses(result));
        var provider = new ApprovedPlanProvider(plan);
        return new LeaseFixture(world, contract, provider, plan, provider.bindApproval(plan));
    }

    private static void concurrentLeasesAndQueuedRevocation() throws Exception {
        var fixture = leaseFixture(42L);
        var secondHandle = fixture.provider().bindApproval(fixture.plan());
        var sameWorldProvider = new ApprovedPlanProvider(fixture.plan());
        var sameWorldHandle = sameWorldProvider.bindApproval(fixture.plan());
        var otherWorld = leaseFixture(43L);
        var entered = new CountDownLatch(2);
        var nestedRead = new CountDownLatch(1);
        var nestedCompleted = new CountDownLatch(1);
        var releaseFirst = new CountDownLatch(1);
        var releaseSecond = new CountDownLatch(1);
        var acceptedWrites = new AtomicInteger();
        var freshWrites = new AtomicInteger();
        var isolatedWrites = new AtomicInteger();
        var failure = new AtomicReference<Throwable>();
        var workers = new ArrayList<Thread>();
        var first = worker("approval-first-callback", failure, () -> fixture.handle().withWriteLease(() -> {
            entered.countDown();
            await(nestedRead);
            fixture.provider().withApprovalRead(() -> {
                fixture.provider().bindApproval(fixture.plan()).withWriteLease(() -> {
                    fixture.handle().requireCurrent(); nestedCompleted.countDown();
                });
                return null;
            });
            await(releaseFirst); acceptedWrites.incrementAndGet();
        }));
        var second = worker("approval-second-callback", failure, () -> secondHandle.withWriteLease(() -> {
            entered.countDown(); await(releaseSecond); acceptedWrites.incrementAndGet();
        }));
        var revoker = worker("approval-queued-revoker", failure, () -> revoke(fixture));
        var fresh = worker("approval-fresh-callback", failure, () -> expectIllegalState("FAILED",
                () -> fixture.handle().withWriteLease(freshWrites::incrementAndGet)));
        var isolated = worker("approval-isolated-worlds", failure, () -> {
            sameWorldHandle.withWriteLease(isolatedWrites::incrementAndGet);
            sameWorldProvider.publishFailure(fixture.world(), fixture.contract(), failureResult(), "same-world provider revoked");
            expectIllegalState("FAILED", sameWorldHandle::requireCurrent);
            otherWorld.handle().withWriteLease(isolatedWrites::incrementAndGet);
            revoke(otherWorld);
            expectIllegalState("FAILED", otherWorld.handle()::requireCurrent);
            fixture.handle().requireCurrent();
        });
        workers.addAll(List.of(first, second, revoker, fresh, isolated));
        try {
            first.start(); second.start();
            await(entered);
            check(acceptedWrites.get() == 0, "two independent callbacks enter before either releases authority");
            revoker.start(); awaitQueued(fixture.provider(), revoker);
            fresh.start(); awaitQueued(fixture.provider(), fresh);
            check(freshWrites.get() == 0, "fresh callback queues behind a demonstrably waiting revoker");
            isolated.start(); join(isolated);
            requireNoWorkerFailure(failure);
            check(isolatedWrites.get() == 2, "same-identity and different-world providers have independent authority");
            nestedRead.countDown(); await(nestedCompleted);
            check(nestedCompleted.getCount() == 0,
                    "existing callback can reenter validation, bind, and write lease with a revoker queued");
            releaseFirst.countDown(); join(first);
            awaitQueued(fixture.provider(), revoker);
            check(acceptedWrites.get() == 1 && freshWrites.get() == 0,
                    "revocation and fresh callback still wait for the remaining active callback");
            releaseSecond.countDown();
            join(second); join(revoker); join(fresh);
            requireNoWorkerFailure(failure);
            check(acceptedWrites.get() == 2 && freshWrites.get() == 0,
                    "accepted callbacks finish before revoke and no later callback barges");
            check(fixture.handle().epoch() == 1 && fixture.provider().consume(fixture.world(), fixture.contract()).status()
                            == ApprovedPlanProvider.ReadStatus.FAILED,
                    "retained handle keeps its old epoch while publication fails closed");
            expectIllegalState("FAILED", () -> fixture.handle().withWriteLease(freshWrites::incrementAndGet));
            expectIllegalState("FAILED", () -> fixture.provider().bindApproval(fixture.plan()));
            check(freshWrites.get() == 0, "old-epoch lease and old-plan binding reject after revocation");
        } finally {
            nestedRead.countDown(); releaseFirst.countDown(); releaseSecond.countDown();
            for (var thread : workers) if (thread.getState() != Thread.State.NEW) join(thread);
        }
    }

    private static void callbackUpgradesAndExceptionsReleaseAuthority() throws Exception {
        var fixture = leaseFixture(44L);
        var rejectedUpgrades = new AtomicInteger();
        var gateCommitted = new AtomicReference<Boolean>();
        var failure = new AtomicReference<Throwable>();
        var callback = worker("approval-upgrade-rejection", failure, () -> {
            fixture.handle().withWriteLease(() -> {
                expectIllegalState("active write lease", () -> revoke(fixture));
                fixture.handle().requireCurrent(); rejectedUpgrades.incrementAndGet();
            });
            fixture.provider().withApprovalRead(() -> {
                expectIllegalState("approval read scope", () -> revoke(fixture));
                rejectedUpgrades.incrementAndGet(); return null;
            });
            gateCommitted.set(ApprovedPlanConsumptionGate.consume(fixture.world(), fixture.contract(), fixture.provider(), plan -> {
                expectIllegalState("active write lease", () -> revoke(fixture));
                rejectedUpgrades.incrementAndGet();
            }).committed());
            expectIllegalState("callback failure", () -> fixture.handle().withWriteLease(() -> {
                throw new IllegalStateException("callback failure");
            }));
            expectIllegalState("read failure", () -> fixture.provider().withApprovalRead(() -> {
                throw new IllegalStateException("read failure");
            }));
            var injected = new AssertionError("callback error");
            try {
                fixture.handle().withWriteLease(() -> { throw injected; });
                throw new AssertionError("Expected injected callback error");
            } catch (AssertionError expected) {
                if (expected != injected) throw expected;
            }
        });
        callback.start(); join(callback); requireNoWorkerFailure(failure);
        check(rejectedUpgrades.get() == 3 && Boolean.TRUE.equals(gateCommitted.get()),
                "write, validation, and commit callbacks reject upgrades without deadlock");
        check(fixture.provider().consume(fixture.world(), fixture.contract()).status() == ApprovedPlanProvider.ReadStatus.APPROVED,
                "rejected upgrades and callback exceptions preserve the live publication");
        var revoker = worker("approval-after-exceptions", failure, () -> revoke(fixture));
        revoker.start(); join(revoker); requireNoWorkerFailure(failure);
        expectIllegalState("FAILED", fixture.handle()::requireCurrent);
        check(fixture.provider().consume(fixture.world(), fixture.contract()).status() == ApprovedPlanProvider.ReadStatus.FAILED,
                "RuntimeException and Error release read authority for a different-thread revoker");
    }

    private static Result failureResult() {
        return new Result(Status.MODEL_INVALID, Map.of(), null, 0, "lease fixture revoked");
    }

    private static void revoke(LeaseFixture fixture) {
        fixture.provider().publishFailure(fixture.world(), fixture.contract(), failureResult(), "lease fixture revoked");
    }

    private static Thread worker(String name, AtomicReference<Throwable> failure, Runnable action) {
        var thread = new Thread(() -> {
            try { action.run(); }
            catch (Throwable thrown) { failure.compareAndSet(null, thrown); }
        }, name);
        thread.setDaemon(true);
        return thread;
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) throw new AssertionError("Timed out waiting for approval rendezvous");
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt(); throw new AssertionError(failure);
        }
    }

    private static void awaitQueued(ApprovedPlanProvider provider, Thread thread) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!provider.hasQueuedApprovalThread(thread)) {
            if (!thread.isAlive() || System.nanoTime() >= deadline)
                throw new AssertionError("Thread did not queue for approval authority: " + thread.getName());
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(1));
        }
    }

    private static void join(Thread thread) throws InterruptedException {
        thread.join(TimeUnit.SECONDS.toMillis(5));
        if (thread.isAlive()) throw new AssertionError("Approval worker did not finish: " + thread.getName());
    }

    private static void requireNoWorkerFailure(AtomicReference<Throwable> failure) {
        if (failure.get() != null) throw new AssertionError("Approval worker failed", failure.get());
    }

    private static void expectIllegalState(String detail, Runnable action) {
        try { action.run(); throw new AssertionError("Expected rejection: " + detail); }
        catch (IllegalStateException expected) {
            if (expected.getMessage() == null || !expected.getMessage().contains(detail)) throw new AssertionError(expected);
        }
    }

    private static WorldRecipe world(long seed) {
        return new WorldRecipe(1, seed, "p0a/1", "modules-sha256", "criteria/1",
                "partition-and-order/1", "parent-sha256", -2048, 6144, 1, 125000, 10000,
                List.of(new WorldRecipe.DomainSpec("A", 5)));
    }

    private static Contract contract(WorldRecipe world) {
        Map<String, List<Candidate>> pools = new HashMap<>();
        String context = world.selectionRecipe().fingerprint();
        for (String planId : world.accountingDomains().get(0).planIds()) {
            pools.put(planId, List.of(
                    new Candidate(planId + "/normal", planId,
                            new Outcome(context, false, "ridge", null, Map.of(), Set.of()), Set.of()),
                    new Candidate(planId + "/special", planId,
                            new Outcome(context, true, "ridge", "focus/" + planId,
                                    Map.of(ROCK, 1L), Set.of()), Set.of())));
        }
        return world.selectionContract(pools, Map.of(ROCK, 2L), 0);
    }

    private static Contract contractWithDifferentBudget(WorldRecipe world) {
        Map<String, List<Candidate>> pools = new HashMap<>();
        String context = world.selectionRecipe().fingerprint();
        for (String planId : world.accountingDomains().get(0).planIds()) {
            pools.put(planId, List.of(new Candidate(planId + "/normal", planId,
                    new Outcome(context, false, "ridge", null, Map.of(), Set.of()), Set.of())));
        }
        return new Contract(new ExhibitSelection.Recipe(1, world.selectionRecipe().seed(),
                world.fingerprint(), "criteria/1", "parent-sha256", -2048, 6144, 1, 10001),
                world.accountingDomains(), pools, Map.of(ROCK, 0L), 0);
    }

    private static Map<String, String> witnesses(Result result) {
        Map<String, String> summaries = new HashMap<>();
        for (String planId : result.selected().keySet()) summaries.put(planId, "witness/" + planId);
        return summaries;
    }

    private static void rejects(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException | UnsupportedOperationException expected) {
            assertions++;
            return;
        }
        throw new AssertionError("Expected P0b input or immutable view to be rejected");
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
}
