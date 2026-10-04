package com.geolab.worldgen.exhibit;

import com.geolab.worldgen.exhibit.ExhibitSelection.Contract;

/**
 * P0b server-side pre-write seam for the new scientific recipe path.
 *
 * <p>This class deliberately does not generate terrain and has no legacy
 * fallback.  A caller must provide the already-approved plan and an explicit
 * commit seam; the seam is invoked only after the provider confirms the exact
 * recipe/contract context.</p>
 */
public final class ApprovedPlanConsumptionGate {
    public enum Status {
        COMMITTED,
        BLOCKED_NOT_READY,
        BLOCKED_FAILED,
        BLOCKED_FINGERPRINT_MISMATCH,
        BLOCKED_INVALID_INPUT
    }

    public record Result(Status status, String detail) {
        public Result {
            if (status == null || detail == null || detail.isBlank())
                throw new IllegalArgumentException("Invalid approved-plan consumption result");
        }

        public boolean committed() { return status == Status.COMMITTED; }
    }

    /** The only write seam allowed after approval; it is not a terrain builder. */
    @FunctionalInterface
    public interface Committer {
        void commit(ApprovedPlan plan);
    }

    private ApprovedPlanConsumptionGate() {}

    /**
     * Consume an approved decision for a scientific recipe without falling
     * back to the legacy site/occupancy path.
     */
    public static Result consume(WorldRecipe worldRecipe, Contract contract,
                                 ApprovedPlanProvider provider, Committer committer) {
        if (worldRecipe == null || contract == null || provider == null || committer == null)
            return new Result(Status.BLOCKED_INVALID_INPUT,
                    "World recipe, selection contract, provider, and commit seam are required");

        // Failure publication uses the exclusive side, so it cannot revoke the
        // approval between validation and entry into the bounded commit seam.
        return provider.withApprovalRead(() -> {
            ApprovedPlanProvider.Read read = provider.consume(worldRecipe, contract);
            return switch (read.status()) {
                case APPROVED -> {
                    ApprovedPlan plan = read.plan().orElseThrow(() ->
                            new IllegalStateException("Approved provider response omitted its plan"));
                    committer.commit(plan);
                    yield new Result(Status.COMMITTED, "Approved plan reached the scientific commit seam");
                }
                case NOT_READY -> new Result(Status.BLOCKED_NOT_READY, read.detail());
                case FAILED -> new Result(Status.BLOCKED_FAILED, read.detail());
                case FINGERPRINT_MISMATCH -> new Result(Status.BLOCKED_FINGERPRINT_MISMATCH, read.detail());
                case INVALID_INPUT -> new Result(Status.BLOCKED_INVALID_INPUT, read.detail());
            };
        });
    }
}
