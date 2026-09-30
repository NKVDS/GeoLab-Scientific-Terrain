package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ApprovedPlanConsumptionGate;
import com.geolab.worldgen.exhibit.ApprovedPlanProvider;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.exhibit.WorldRecipe;

/**
 * Small production write seam for the native-metre path.
 *
 * <p>The writer is deliberately supplied by the caller so the same guard can
 * be used by a real chunk column writer and by a bounded QA writer.  No
 * legacy height function is consulted here: the only source of a surface
 * value is the approved {@link StagedMetrePatch.Reader}.</p>
 */
public final class ApprovedMetreColumnGenerator {
    public enum Status {
        COMMITTED,
        BLOCKED_NOT_READY,
        BLOCKED_FAILED,
        BLOCKED_FINGERPRINT_MISMATCH,
        BLOCKED_GEOMETRY_MISMATCH,
        BLOCKED_INVALID_INPUT,
        FAILED
    }

    public record Result(Status status, int columns, String detail) {
        public Result {
            if (status == null || columns < 0 || detail == null || detail.isBlank())
                throw new IllegalArgumentException("Invalid metre generation result");
        }

        public boolean committed() { return status == Status.COMMITTED; }
    }

    @FunctionalInterface
    public interface ColumnWriter {
        void write(int x, int z, int surfaceY, String planId, String approvalFingerprint);
    }

    @FunctionalInterface
    public interface HydrologyColumnWriter {
        void write(int x, int z, StagedMetreHydrology.Column column, String planId, String approvalFingerprint);
    }

    private ApprovedMetreColumnGenerator() {}

    /**
     * Generate one bounded support from an approved plan.  Approval is checked
     * before the first write and the reader re-checks the approval fingerprint
     * for every column, so a changed publication cannot silently continue.
     */
    public static Result generate(WorldRecipe world, ExhibitSelection.Contract contract,
                                  ApprovedPlanProvider provider, StagedMetrePatch patch,
                                  String planId, StagedMetrePatch.Bounds bounds,
                                  int maximumColumns, ColumnWriter writer) {
        if (world == null || contract == null || provider == null || patch == null
                || planId == null || planId.isBlank() || bounds == null || writer == null || maximumColumns < 1)
            return new Result(Status.BLOCKED_INVALID_INPUT, 0,
                    "World, contract, provider, patch, plan, bounds and writer are required");
        long requested = (long) bounds.width() * bounds.depth();
        if (requested > maximumColumns || requested > Integer.MAX_VALUE)
            return new Result(Status.BLOCKED_INVALID_INPUT, 0,
                    "Metre support exceeds the bounded production write budget");
        if (!contains(patch.bounds(), bounds))
            return new Result(Status.BLOCKED_INVALID_INPUT, 0, "Write support is outside approved dry geometry");

        final StagedMetrePatch.Reader reader;
        try {
            reader = patch.approvedReader(world, contract, provider, planId);
        } catch (IllegalStateException | IllegalArgumentException blocked) {
            var read = provider.consume(world, contract);
            Status status = switch (read.status()) {
                case NOT_READY -> Status.BLOCKED_NOT_READY;
                case FAILED -> Status.BLOCKED_FAILED;
                case FINGERPRINT_MISMATCH -> Status.BLOCKED_FINGERPRINT_MISMATCH;
                case INVALID_INPUT -> Status.BLOCKED_INVALID_INPUT;
                case APPROVED -> Status.BLOCKED_GEOMETRY_MISMATCH;
            };
            return new Result(status, 0, blocked.getMessage() == null ? read.detail() : blocked.getMessage());
        }

        final int[] written = {0};
        try {
            ApprovedPlanConsumptionGate.Result gate = ApprovedPlanConsumptionGate.consume(
                    world, contract, provider, approved -> {
                        // Do not form an int exclusive endpoint: MAX_VALUE + 1 wraps.
                        for (int z = 0; z < bounds.depth(); z++) {
                            for (int x = 0; x < bounds.width(); x++) {
                                int wx = Math.toIntExact((long) bounds.minX() + x);
                                int wz = Math.toIntExact((long) bounds.minZ() + z);
                                int surface = Math.toIntExact((long) Math.floor(reader.height(wx, wz)));
                                writer.write(wx, wz, surface, reader.planId(), reader.approvalFingerprint());
                                written[0]++;
                            }
                        }
                    });
            if (gate.committed()) return new Result(Status.COMMITTED, written[0], gate.detail());
            Status status = switch (gate.status()) {
                case BLOCKED_NOT_READY -> Status.BLOCKED_NOT_READY;
                case BLOCKED_FAILED -> Status.BLOCKED_FAILED;
                case BLOCKED_FINGERPRINT_MISMATCH -> Status.BLOCKED_FINGERPRINT_MISMATCH;
                case BLOCKED_INVALID_INPUT -> Status.BLOCKED_INVALID_INPUT;
                case COMMITTED -> throw new IllegalStateException("Unexpected committed state");
            };
            return new Result(status, written[0], gate.detail());
        } catch (RuntimeException failure) {
            return new Result(Status.FAILED, written[0], failure.getMessage() == null
                    ? failure.getClass().getSimpleName() : failure.getMessage());
        }
    }

    /**
     * Combined dry/water handoff. A successful callback is not proof of world
     * blocks: the real chunk writer must still preserve player edits and record
     * resumable commits. Partial callback failure is returned with its count.
     */
    public static Result generateHydrology(WorldRecipe world, ExhibitSelection.Contract contract,
                                           ApprovedPlanProvider provider, StagedMetreHydrology hydrology,
                                           String planId, StagedMetrePatch.Bounds bounds,
                                           int maximumColumns, HydrologyColumnWriter writer) {
        if (world == null || contract == null || provider == null || hydrology == null
                || planId == null || planId.isBlank() || bounds == null || writer == null || maximumColumns < 1)
            return new Result(Status.BLOCKED_INVALID_INPUT, 0, "Missing final dry/water write context");
        if ((long) bounds.width() * bounds.depth() > maximumColumns || !contains(hydrology.dry().bounds(), bounds))
            return new Result(Status.BLOCKED_INVALID_INPUT, 0, "Write support exceeds approved dry/water support or budget");
        final StagedMetreHydrology.Reader reader;
        try {
            reader = hydrology.approvedReader(world, contract, provider, planId);
        } catch (IllegalStateException | IllegalArgumentException blocked) {
            var read = provider.consume(world, contract);
            Status status = switch (read.status()) {
                case NOT_READY -> Status.BLOCKED_NOT_READY;
                case FAILED -> Status.BLOCKED_FAILED;
                case FINGERPRINT_MISMATCH -> Status.BLOCKED_FINGERPRINT_MISMATCH;
                case INVALID_INPUT -> Status.BLOCKED_INVALID_INPUT;
                case APPROVED -> Status.BLOCKED_GEOMETRY_MISMATCH;
            };
            return new Result(status, 0, blocked.getMessage() == null ? read.detail() : blocked.getMessage());
        }
        int[] written = {0};
        try {
            var gate = ApprovedPlanConsumptionGate.consume(world, contract, provider, approved -> {
                // Offset iteration also avoids overflow near a coordinate endpoint.
                for (int z = 0; z < bounds.depth(); z++) for (int x = 0; x < bounds.width(); x++) {
                    int wx = Math.toIntExact((long) bounds.minX() + x);
                    int wz = Math.toIntExact((long) bounds.minZ() + z);
                    writer.write(wx, wz, reader.column(wx, wz), reader.planId(), reader.approvalFingerprint());
                    written[0]++;
                }
            });
            return new Result(Status.valueOf(gate.status().name()), written[0], gate.detail());
        } catch (RuntimeException failure) {
            return new Result(Status.FAILED, written[0], failure.getMessage() == null
                    ? failure.getClass().getSimpleName() : failure.getMessage());
        }
    }

    private static boolean contains(StagedMetrePatch.Bounds outer, StagedMetrePatch.Bounds inner) {
        return inner.minX() >= outer.minX() && inner.minZ() >= outer.minZ()
                && (long) inner.minX() + inner.width() <= (long) outer.minX() + outer.width()
                && (long) inner.minZ() + inner.depth() <= (long) outer.minZ() + outer.depth();
    }
}
