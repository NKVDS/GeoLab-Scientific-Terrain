package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Bounded explicit erosion intervals on one prismatic, fixed-ice-volume section.
 * Fresh spatial rock allocation and a new flow solution follow each bed update.
 * No climate, firn, longitudinal mass exchange, headwall retreat or sediment placement.
 * A local rock-floor violation rejects the whole history; it is not clipped or repaired. */
public final class S2SectionErosionHistory {
    public static final String VERSION = "s2-spatial-section-erosion-history-v1";
    public static final int MAX_EPOCHS = 8;
    private S2SectionErosionHistory() {}
    public record Epoch(double durationYears, double erosionMetresPerSpeedPerYear,
                        double depositionFraction, String evidence) {
        public Epoch {
            require(Double.isFinite(durationYears) && durationYears >= 0
                    && Double.isFinite(erosionMetresPerSpeedPerYear) && erosionMetresPerSpeedPerYear >= 0
                    && Double.isFinite(depositionFraction) && depositionFraction >= 0 && depositionFraction <= 1
                    && evidence != null && !evidence.isBlank(), "Invalid explicit erosion epoch");
        }
    }
    public record Flow(double glenA, double forcingNewtonsPerCubicMetre,
                       double relativeForceTolerance, String evidence) {}
    public record Limits(int maximumSweepsPerSolve, int storageIterations, long totalFlowVisits) {
        public Limits {
            require(maximumSweepsPerSolve >= 1 && maximumSweepsPerSolve <= 10000
                    && storageIterations >= 1 && storageIterations <= 256
                    && totalFlowVisits >= 1 && totalFlowVisits <= 20_000_000, "History work limit exceeded");
        }
    }
    public record Step(double startYear, double endYear, Epoch epoch,
                       S2SectionRockInventory.Allocation before,
                       S2SectionRockInventory.Allocation after,
                       S2SectionErosionFeedback.Completed feedback) {}
    public record Completed(S2SectionRockInventory initial, S2SectionRockInventory last,
                            List<Step> steps, double detachedCubicMetres,
                            double geometryRemovedCubicMetres, double initialIceCubicMetres,
                            double finalIceCubicMetres) {
        public Completed { steps = List.copyOf(steps); }
    }
    /** Counters describe completed flow solves only; failures expose no partial terrain. */
    public record Result(S2SectionErosionFeedback.Status status, String detail,
                         int completedEpochs, long completedFlowVisits, Completed completed) {
        public Result {
            Objects.requireNonNull(status); Objects.requireNonNull(detail);
            require((status == S2SectionErosionFeedback.Status.COMPLETE) == (completed != null), "Atomic history required");
        }
    }

    public static Result evolve(S2IceSectionMesh.Profile initialProfile, List<Double> rockThickness,
                                List<Epoch> epochs, Flow physics, Limits limits,
                                BooleanSupplier cancelled) {
        long visits = 0; int accepted = 0;
        try {
            Objects.requireNonNull(cancelled); poll(cancelled);
            Objects.requireNonNull(physics); Objects.requireNonNull(limits);
            epochs = List.copyOf(epochs);
            require(!epochs.isEmpty() && epochs.size() <= MAX_EPOCHS, "History requires 1..8 explicit epochs");
            var initial = S2SectionRockInventory.create(initialProfile, rockThickness, cancelled);
            var inventory = initial;
            var mesh = S2IceSectionMesh.build(initialProfile);
            double initialIce = mesh.estimatedIceArea();
            var plan = new S2IceSectionFlow.Plan(mesh.vertices(), mesh.triangles(), mesh.bedEdges(),
                    physics.glenA(), physics.forcingNewtonsPerCubicMetre(), limits.maximumSweepsPerSolve(),
                    limits.totalFlowVisits(), physics.relativeForceTolerance(), physics.evidence());
            var flow = S2IceSectionFlow.solve(plan, cancelled);
            poll(cancelled);
            if (flow.status() != S2IceSectionFlow.Status.COMPLETE)
                return failure(S2SectionErosionFeedback.Status.valueOf(flow.status().name()), "Initial flow: " + flow.status(), accepted, visits);
            visits += flow.elementVisits();
            var steps = new ArrayList<Step>();
            double time = 0, detached = 0, removed = 0;
            for (Epoch epoch : epochs) {
                poll(cancelled);
                double end = time + epoch.durationYears();
                require(Double.isFinite(end) && (epoch.durationYears() == 0 || end > time), "Unrepresentable epoch time");
                if (visits >= limits.totalFlowVisits())
                    return failure(S2SectionErosionFeedback.Status.WORK_BUDGET, "No remaining flow budget", accepted, visits);
                var allocation = inventory.allocate(cancelled);
                var erosion = new S2IceErosionLedger.Inputs(allocation.wetEdgeCubicMetres(),
                        epoch.erosionMetresPerSpeedPerYear(), epoch.durationYears(), epoch.depositionFraction(),
                        1 - epoch.depositionFraction(), epoch.evidence());
                mesh = S2IceSectionMesh.build(inventory.profile());
                var ledger = S2IceErosionLedger.evaluate(new S2IceErosionLedger.LedgerInput(
                        mesh, plan, flow, erosion, physics.evidence()), cancelled);
                var scenario = new S2GlacialSectionScenario.Result(S2GlacialSectionScenario.Status.COMPLETE,
                        inventory.profile(), inventory.profile().evidence(), physics.evidence(),
                        mesh.geometryFingerprint(), flow, ledger, plan);
                var update = scenario.evolveAndResolve(erosion, new S2SectionErosionFeedback.Limits(
                        limits.storageIterations(), limits.maximumSweepsPerSolve(), limits.totalFlowVisits() - visits), cancelled);
                if (update.status() != S2SectionErosionFeedback.Status.COMPLETE)
                    return failure(update.status(), "Epoch " + accepted + ": " + update.detail(), accepted, visits);
                var completed = update.completed();
                visits += completed.finalFlow().elementVisits();
                var next = inventory.remap(completed.remap().profile(), cancelled);
                double closure = next.remainingCubicMetres() + completed.geometryRemovedCubicMetres();
                require(Math.abs(closure - inventory.remainingCubicMetres()) <= 1e-12
                        * Math.max(closure, inventory.remainingCubicMetres()), "Spatial inventory balance failed");
                detached += completed.ledger().solidBalance().detachedCubicMetres();
                removed += completed.geometryRemovedCubicMetres();
                require(Double.isFinite(detached) && Double.isFinite(removed), "Nonfinite history totals");
                steps.add(new Step(time, end, epoch, allocation, next.allocate(cancelled), completed));
                inventory = next; plan = completed.finalFlowPlan(); flow = completed.finalFlow();
                time = end; accepted++;
            }
            double finalIce = S2IceSectionMesh.build(inventory.profile()).estimatedIceArea();
            require(Math.abs(finalIce - initialIce) <= epochs.size() * 2.1e-10 * initialIce,
                    "Accumulated remapping ice residual exceeded per-epoch bound");
            poll(cancelled);
            return new Result(S2SectionErosionFeedback.Status.COMPLETE, "Complete bounded conditional section history",
                    accepted, visits, new Completed(initial, inventory, steps, detached, removed, initialIce, finalIce));
        } catch (CancellationException stopped) {
            return failure(S2SectionErosionFeedback.Status.CANCELLED, "Cancelled; no history published", accepted, visits);
        } catch (IllegalArgumentException | NullPointerException invalid) {
            return failure(S2SectionErosionFeedback.Status.REJECTED, String.valueOf(invalid.getMessage()), accepted, visits);
        }
    }
    private static Result failure(S2SectionErosionFeedback.Status status, String detail, int accepted, long visits) {
        return new Result(status, detail, accepted, visits, null);
    }
    private static void require(boolean value, String message) { if (!value) throw new IllegalArgumentException(message); }
    private static void poll(BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) throw new CancellationException();
    }
}
