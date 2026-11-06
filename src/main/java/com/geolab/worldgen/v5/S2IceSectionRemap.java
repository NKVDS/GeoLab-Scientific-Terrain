package com.geolab.worldgen.v5;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Fixed ice-volume closure after a bed change in a unit-along-flow-width section.
 * The transverse free surface is horizontal. This is geometric remapping, not
 * climate, longitudinal ice transport, or evidence that the supplied ice existed. */
public final class S2IceSectionRemap {
    public static final String VERSION = "s2-section-fixed-ice-remap-v1";
    private S2IceSectionRemap() {}
    public enum Status { COMPLETE, REJECTED, UNSUPPORTED_RANGE, ITERATION_BUDGET, CANCELLED }
    public record Completed(S2IceSectionMesh.Profile profile, String originalGeometryFingerprint,
                            String storageFingerprint, double initialIceCubicMetres,
                            double finalIceCubicMetres, double residualCubicMetres) {}
    public record Result(Status status, Completed completed) {
        public Result {
            Objects.requireNonNull(status);
            require((status == Status.COMPLETE) == (completed != null));
        }
    }

    /** New sampling can insert erosion contacts but must preserve the full lateral support. */
    public static Result remap(S2IceSectionMesh.Profile before, List<Double> lateral,
                               List<Double> bed, int axisIndex, int maximumIterations,
                               BooleanSupplier cancelled) {
        try {
            Objects.requireNonNull(cancelled); poll(cancelled);
            Objects.requireNonNull(before);
            lateral = List.copyOf(lateral); bed = List.copyOf(bed);
            require(lateral.size() >= 3 && lateral.size() <= 255 && lateral.size() == bed.size());
            require(lateral.getFirst().equals(before.lateralMetres().getFirst())
                    && lateral.getLast().equals(before.lateralMetres().getLast()));
            var initial = S2IceSectionMesh.build(before);
            var input = new S2IceSectionStorage.Input(before.evidence(),
                    VERSION + "/" + initial.geometryFingerprint(), lateral, bed, axisIndex,
                    1, initial.estimatedIceArea(), "fixed ice; bed-only geometric remap");
            var storage = S2IceSectionStorage.solve(input, maximumIterations, cancelled);
            poll(cancelled);
            if (storage.status() != S2IceSectionStorage.Status.COMPLETE)
                return failure(switch (storage.status()) {
                    case CANCELLED -> Status.CANCELLED;
                    case ITERATION_BUDGET -> Status.ITERATION_BUDGET;
                    case REJECTED -> Status.REJECTED;
                    default -> Status.UNSUPPORTED_RANGE;
                });
            var profile = new S2IceSectionMesh.Profile(lateral, bed,
                    storage.geometry().surfaceMetres(), before.lockSideWalls(), before.beta(),
                    before.evidence(), before.verticalLayers());
            // Check the actual triangles consumed by the next flow solve, not just storage's integral.
            var mesh = S2IceSectionMesh.build(profile);
            double residual = mesh.estimatedIceArea() - initial.estimatedIceArea();
            require(Double.isFinite(residual)
                    && Math.abs(residual) <= initial.estimatedIceArea() * 2e-10);
            poll(cancelled);
            return new Result(Status.COMPLETE, new Completed(profile, initial.geometryFingerprint(),
                    storage.fingerprint(), initial.estimatedIceArea(), mesh.estimatedIceArea(), residual));
        } catch (CancellationException stopped) { return failure(Status.CANCELLED); }
        catch (IllegalArgumentException | NullPointerException invalid) { return failure(Status.REJECTED); }
    }
    private static Result failure(Status status) { return new Result(status, null); }
    private static void require(boolean valid) {
        if (!valid) throw new IllegalArgumentException("Unsupported fixed-volume section remap");
    }
    private static void poll(BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) throw new CancellationException();
    }
}
