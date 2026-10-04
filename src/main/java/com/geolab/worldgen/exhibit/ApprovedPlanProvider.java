package com.geolab.worldgen.exhibit;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Supplier;

/** Only P0b hand-off to consumers; deliberately has no fallback path. */
public final class ApprovedPlanProvider {
    public enum BlockCode { INFEASIBLE_FOR_POOL, SEARCH_EXHAUSTED_UNKNOWN, MODEL_INVALID,
        RECIPE_MISMATCH, CANDIDATE_MISMATCH, CONTRACT_MISMATCH, PLAN_NOT_APPROVED }
    public enum ReadStatus { APPROVED, NOT_READY, FAILED, FINGERPRINT_MISMATCH, INVALID_INPUT }
    public record Read(ReadStatus status, Optional<ApprovedPlan> plan, String detail) {
        public Read {
            if (status == null || plan == null || detail == null || detail.isBlank()
                    || (status == ReadStatus.APPROVED) != plan.isPresent())
                throw new IllegalArgumentException("Inconsistent provider read");
        }
    }
    private record Publication(ApprovedPlan plan, String world, String selection, String contract,
                               BlockCode failure, String detail, long epoch) {}

    /** Bound once after full-contract validation; reads allocate nothing and never hash inputs. */
    public static final class ApprovalHandle {
        private final ApprovedPlanProvider owner;
        private final Publication expected;
        private ApprovalHandle(ApprovedPlanProvider owner, Publication expected) {
            this.owner = owner; this.expected = expected;
        }
        public long epoch() { return expected.epoch(); }
        public String worldFingerprint() { return expected.world(); }
        public String selectionFingerprint() { return expected.selection(); }
        public String contractFingerprint() { return expected.contract(); }
        public void requireCurrent() {
            if (owner.publication != expected) owner.requireExpected(expected);
        }
        /** Independent writes share approval authority; revocation waits for their bounded callbacks. */
        public void withWriteLease(Runnable writes) {
            if (writes == null) throw new IllegalArgumentException("Missing approved writes");
            owner.approvalLock.readLock().lock();
            try {
                requireCurrent();
                writes.run();
            } finally { owner.approvalLock.readLock().unlock(); }
        }
    }
    public static final class PlanningBlockedException extends IllegalStateException {
        private final BlockCode code;
        PlanningBlockedException(BlockCode code, String message) { super(message); this.code = code; }
        public BlockCode code() { return code; }
    }
    private volatile Publication publication;
    private final ReentrantReadWriteLock approvalLock = new ReentrantReadWriteLock(true);

    public ApprovedPlanProvider() {}

    public ApprovedPlanProvider(ApprovedPlan plan) {
        if (plan == null || plan.state() != ApprovedPlan.State.APPROVED)
            throw new PlanningBlockedException(BlockCode.PLAN_NOT_APPROVED, "No approved plan");
        publication = new Publication(plan, plan.worldRecipeFingerprint(), plan.selectionFingerprint(),
                plan.contractFingerprint(), null, "Approved immutable planning contract; realization not certified", 1);
    }
    public static ApprovedPlanProvider approve(WorldRecipe world, ExhibitSelection.Contract contract,
                                               String dependencyDigest, Map<String, String> witnesses) {
        if (!matchesWorld(world, contract))
            throw new PlanningBlockedException(BlockCode.MODEL_INVALID, "World and planning contract differ");
        ExhibitSelection.Result result = ExhibitSelection.solve(contract);
        if (result.status() != ExhibitSelection.Status.FEASIBLE_FOR_POOL) throw blocked(result);
        return new ApprovedPlanProvider(ApprovedPlan.approve(world, contract, result, dependencyDigest, witnesses));
    }

    /** A failure invalidates this provider atomically; no stale approved result is returned afterwards. */
    public void publishFailure(WorldRecipe world, ExhibitSelection.Contract contract,
                                             ExhibitSelection.Result result, String detail) {
        // A read-to-write upgrade cannot succeed; reject before attempting acquisition.
        if (approvalLock.getReadHoldCount() != 0)
            throw new IllegalStateException("Cannot revoke approval from inside an active write lease or approval read scope");
        approvalLock.writeLock().lock();
        try {
            if (!matchesWorld(world, contract) || result == null || result.status() == null
                    || result.status() == ExhibitSelection.Status.FEASIBLE_FOR_POOL
                    || !result.selected().isEmpty() || result.selectionDigest() != null
                    || detail == null || detail.isBlank())
                throw new IllegalArgumentException("Expected a context-bound non-approved failure");
            String fingerprint = contractFingerprint(contract);
            Publication prior = publication;
            if (prior != null && (!prior.world().equals(world.fingerprint()) || !prior.contract().equals(fingerprint)))
                throw new IllegalArgumentException("Cannot replace another planning context");
            publication = new Publication(null, world.fingerprint(), contract.recipe().fingerprint(),
                    fingerprint, blocked(result).code(), detail, prior == null ? 1 : Math.addExact(prior.epoch(), 1));
        } finally { approvalLock.writeLock().unlock(); }
    }

    /** Atomic validation/read scope only; do not plan, wait for futures, or revoke inside it. */
    public <T> T withApprovalRead(Supplier<T> operation) {
        if (operation == null) throw new IllegalArgumentException("Missing approval read operation");
        approvalLock.readLock().lock();
        try { return operation.get(); }
        finally { approvalLock.readLock().unlock(); }
    }

    public ApprovalHandle bindApproval(ApprovedPlan expected) {
        return withApprovalRead(() -> {
            Publication current = publication;
            if (expected == null || current == null || current.plan() != expected) {
                var read = checkCurrentApproval(expected);
                throw new IllegalStateException("Native metre source blocked: " + read.status() + " " + read.detail());
            }
            return new ApprovalHandle(this, current);
        });
    }

    /** Package-local observation for deterministic queue tests, never an admission check. */
    boolean hasQueuedApprovalThread(Thread thread) { return approvalLock.hasQueuedThread(thread); }

    private void requireExpected(Publication expected) {
        Publication current = publication;
        String detail = current == null ? "NOT_READY No approved plan; no legacy fallback"
                : current.plan() == null ? "FAILED " + current.failure() + ": " + current.detail()
                : "FINGERPRINT_MISMATCH Approval changed after binding";
        throw new IllegalStateException("Native metre source blocked: " + detail);
    }

    public Read consume(WorldRecipe world, ExhibitSelection.Contract contract) {
        if (world == null || contract == null) return read(ReadStatus.INVALID_INPUT, "Missing world or contract");
        if (!matchesWorld(world, contract)) return read(ReadStatus.FINGERPRINT_MISMATCH, "World/contract mismatch");
        return consume(publication, world.fingerprint(), contract);
    }
    /** Recipe-only lookup: diagnostics only; all writes must use the full-contract consumption gate. */
    public Read consume(WorldRecipe world) {
        if (world == null) return read(ReadStatus.INVALID_INPUT, "Missing world");
        return consume(publication, world.fingerprint(), null);
    }
    public Read consume(ExhibitSelection.Contract contract) {
        if (contract == null) return read(ReadStatus.INVALID_INPUT, "Missing contract");
        return consume(publication, null, contract);
    }
    /** Fast identity check for readers that validated the full contract when they were bound. */
    public Read checkCurrentApproval(ApprovedPlan expected) {
        Publication current = publication;
        if (expected == null || current == null)
            return read(ReadStatus.NOT_READY, "No approved plan; no legacy fallback");
        if (current.plan() == expected)
            return new Read(ReadStatus.APPROVED, Optional.of(expected), current.detail());
        if (current.plan() == null)
            return read(ReadStatus.FAILED, current.failure() + ": " + current.detail());
        return read(ReadStatus.FINGERPRINT_MISMATCH, "Approval changed after binding");
    }
    private static Read consume(Publication current, String world, ExhibitSelection.Contract contract) {
        if (current == null) return read(ReadStatus.NOT_READY, "No approved plan; no legacy fallback");
        if ((world != null && !world.equals(current.world())) || (contract != null
                && (!contract.recipe().fingerprint().equals(current.selection())
                || !contractFingerprint(contract).equals(current.contract()))))
            return read(ReadStatus.FINGERPRINT_MISMATCH, "Planning inputs changed after publication");
        if (current.plan() == null) return read(ReadStatus.FAILED, current.failure() + ": " + current.detail());
        return new Read(ReadStatus.APPROVED, Optional.of(current.plan()), current.detail());
    }
    private static Read read(ReadStatus status, String detail) { return new Read(status, Optional.empty(), detail); }

    public ApprovedPlan plan() {
        Publication current = publication;
        if (current == null || current.plan() == null)
            throw new PlanningBlockedException(current == null ? BlockCode.PLAN_NOT_APPROVED : current.failure(),
                    current == null ? "No approval" : current.detail());
        return current.plan();
    }
    public ApprovedPlan require(ExhibitSelection.Contract contract) {
        ApprovedPlan approved = plan();
        verifyContract(approved, contract);
        return approved;
    }
    public ExhibitSelection.Candidate requireCandidate(ExhibitSelection.Contract contract, String planId) {
        ApprovedPlan approved = require(contract);
        if (planId == null || !approved.selected().containsKey(planId))
            throw new PlanningBlockedException(BlockCode.PLAN_NOT_APPROVED, "No approved plan identity: " + planId);
        return approved.candidateFor(planId);
    }
    private static void verifyContract(ApprovedPlan plan, ExhibitSelection.Contract contract) {
        if (contract == null) throw new PlanningBlockedException(BlockCode.MODEL_INVALID, "Null planning contract");
        if (!plan.recipeFingerprint().equals(contract.recipe().fingerprint()))
            throw new PlanningBlockedException(BlockCode.RECIPE_MISMATCH, "Approved plan belongs to another recipe");
        for (Map.Entry<String, ExhibitSelection.Candidate> entry : plan.selected().entrySet()) {
            var pool = contract.candidates().get(entry.getKey());
            if (pool == null || pool.stream().noneMatch(candidate -> candidate.equals(entry.getValue())))
                throw new PlanningBlockedException(BlockCode.CANDIDATE_MISMATCH, "Approved candidate is absent or changed: " + entry.getKey());
        }
        if (!plan.contractFingerprint().equals(contractFingerprint(contract)))
            throw new PlanningBlockedException(BlockCode.CONTRACT_MISMATCH, "Contract inputs changed after approval");
    }

    static boolean matchesWorld(WorldRecipe world, ExhibitSelection.Contract contract) {
        if (world == null || contract == null || world.selectionMode() != contract.mode()
                || !world.selectionRecipe().equals(contract.recipe())) return false;
        Comparator<ExhibitSelection.Domain> order = Comparator.comparing(ExhibitSelection.Domain::id);
        var actual = contract.domains().stream().map(d -> new ExhibitSelection.Domain(d.id(),
                d.planIds().stream().sorted().toList(), contract.mode())).sorted(order).toList();
        var expected = world.accountingDomains().stream().map(d -> new ExhibitSelection.Domain(d.id(),
                d.planIds().stream().sorted().toList(), world.selectionMode())).sorted(order).toList();
        return actual.equals(expected);
    }

    /** Canonical identity includes all alternatives and budgets, not just the selected candidates. */
    static String contractFingerprint(ExhibitSelection.Contract contract) {
        if (contract == null) throw new IllegalArgumentException("Missing contract");
        Digest digest = new Digest().add("geolab/exhibit-contract/v1").add(contract.recipe().fingerprint())
                .add(contract.mode().name()).add(contract.minSpecialFamilies()).add(contract.domains().size());
        contract.domains().stream().sorted(Comparator.comparing(ExhibitSelection.Domain::id)).forEach(domain -> {
            digest.add(domain.id()).add(domain.planIds().size());
            domain.planIds().stream().sorted().forEach(digest::add);
        });
        Comparator<ExhibitSelection.Resource> resources = Comparator.comparing(ExhibitSelection.Resource::sourceId)
                .thenComparing(resource -> resource.unit().name());
        digest.add(contract.supplies().size());
        contract.supplies().entrySet().stream().sorted(Map.Entry.comparingByKey(resources)).forEach(entry ->
                digest.add(entry.getKey().sourceId()).add(entry.getKey().unit().name()).add(entry.getValue()));
        digest.add(contract.candidates().size());
        contract.candidates().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            digest.add(entry.getKey()).add(entry.getValue().size());
            entry.getValue().stream().sorted(Comparator.comparing(ExhibitSelection.Candidate::id)).forEach(candidate -> {
                var outcome = candidate.outcome();
                digest.add(candidate.id()).add(candidate.planId()).add(outcome.contextFingerprint())
                        .add(outcome.special() ? 1 : 0).add(outcome.primaryFamily());
                digest.add(outcome.witnessId() == null ? 0 : 1);
                if (outcome.witnessId() != null) digest.add(outcome.witnessId());
                digest.add(outcome.demand().size());
                outcome.demand().entrySet().stream().sorted(Map.Entry.comparingByKey(resources)).forEach(demand ->
                        digest.add(demand.getKey().sourceId()).add(demand.getKey().unit().name()).add(demand.getValue()));
                digest.add(outcome.relations().size()); outcome.relations().stream().sorted().forEach(digest::add);
                digest.add(candidate.incompatibleIds().size()); candidate.incompatibleIds().stream().sorted().forEach(digest::add);
            });
        });
        return digest.finish();
    }

    private static final class Digest {
        private final MessageDigest hash;
        private Digest() {
            try { hash = MessageDigest.getInstance("SHA-256"); }
            catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
        }
        private Digest add(String value) {
            byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
            hash.update(ByteBuffer.allocate(4).putInt(bytes.length).array()); hash.update(bytes); return this;
        }
        private Digest add(long value) { return add(Long.toString(value)); }
        private String finish() { return java.util.HexFormat.of().formatHex(hash.digest()); }
    }
    private static PlanningBlockedException blocked(ExhibitSelection.Result result) {
        BlockCode code = switch (result.status()) {
            case INFEASIBLE_FOR_POOL -> BlockCode.INFEASIBLE_FOR_POOL;
            case SEARCH_EXHAUSTED_UNKNOWN -> BlockCode.SEARCH_EXHAUSTED_UNKNOWN;
            case MODEL_INVALID -> BlockCode.MODEL_INVALID;
            case FEASIBLE_FOR_POOL -> throw new IllegalArgumentException("Feasible result cannot be blocked");
        };
        return new PlanningBlockedException(code, result.detail());
    }
}
