package com.geolab.worldgen.v5;

import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Explicit diagnostic composition only; no ice inference, calibration or world mutation. */
public final class S2GlacialSectionScenario {
    private S2GlacialSectionScenario() {}

    public enum Status { COMPLETE, REJECTED, WORK_BUDGET, SWEEP_BUDGET, CANCELLED, UNSUPPORTED_RANGE }

    public record Result(Status status, S2IceSectionMesh.Profile profile, String sourceEvidence,
                         String flowEvidence, String meshFingerprint,
                         S2IceSectionFlow.Result flow, S2IceErosionLedger.Result ledger,
                         S2IceSectionFlow.Plan flowPlan) {
        /** Apply exactly this diagnostic's erosion to finite-volume bed cells without solving flow again. */
        public S2IceBedEvolution.Result evolveBed(S2IceErosionLedger.Inputs erosion,
                                                  BooleanSupplier cancelled) {
            if (status != Status.COMPLETE)
                throw new IllegalArgumentException("Completed scenario required for bed evolution");
            var mesh = S2IceSectionMesh.build(profile);
            var evolved = S2IceBedEvolution.advance(new S2IceErosionLedger.LedgerInput(
                    mesh, flowPlan, flow, erosion, flowEvidence), cancelled);
            if (!ledger.equals(evolved.ledger()))
                throw new IllegalArgumentException("Bed evolution inputs differ from scenario erosion history");
            return evolved;
        }

        /** Complete one erosion interval and recompute ice geometry/flow with the same forcing.
         * This does not carry the old per-edge rock stock onto the new mesh. */
        public S2SectionErosionFeedback.Result evolveAndResolve(S2IceErosionLedger.Inputs erosion,
                S2SectionErosionFeedback.Limits limits, BooleanSupplier cancelled) {
            return S2SectionErosionFeedback.advance(this, erosion, limits, cancelled);
        }

        public Result {
            if (status == null) throw new IllegalArgumentException("Status required");
            if (status == Status.COMPLETE) {
                if (profile == null || sourceEvidence == null || sourceEvidence.isBlank()
                        || flowEvidence == null || flowEvidence.isBlank()
                        || meshFingerprint == null || meshFingerprint.isBlank()
                        || flowPlan == null || !flowEvidence.equals(flowPlan.supportEvidence())
                        || flow == null || flow.status() != S2IceSectionFlow.Status.COMPLETE || ledger == null
                        || !meshFingerprint.equals(ledger.geometryFingerprint()))
                    throw new IllegalArgumentException("Complete paired diagnostic required");
                var mesh = S2IceSectionMesh.build(profile);
                if (!mesh.geometryFingerprint().equals(meshFingerprint)
                        || !mesh.vertices().equals(flowPlan.vertices())
                        || !mesh.triangles().equals(flowPlan.triangles())
                        || !mesh.bedEdges().equals(flowPlan.bedEdges())
                        || flow.speedMetresPerSecond().size() != mesh.vertices().size())
                    throw new IllegalArgumentException("Flow plan must match supplied mesh");
            } else if (meshFingerprint != null || flow != null || ledger != null || flowPlan != null) {
                throw new IllegalArgumentException("Failure cannot publish intermediate diagnostics");
            }
        }
    }

    public static Result evaluate(S2IceSectionMesh.Profile profile, double glenA,
                                  double forcingNewtonsPerCubicMetre, int maxSweeps, long maxVisits,
                                  double tolerance, S2IceErosionLedger.Inputs erosion,
                                  String flowEvidence, BooleanSupplier cancelled) {
        try {
            if (cancelled == null) return failure(Status.REJECTED, profile, flowEvidence);
            checkCancelled(cancelled);
            if (profile == null || erosion == null || flowEvidence == null || flowEvidence.isBlank()
                    || !Double.isFinite(forcingNewtonsPerCubicMetre) || forcingNewtonsPerCubicMetre <= 0)
                return failure(Status.REJECTED, profile, flowEvidence);
            var mesh = S2IceSectionMesh.build(profile);
            checkCancelled(cancelled);
            var plan = new S2IceSectionFlow.Plan(mesh.vertices(), mesh.triangles(), mesh.bedEdges(),
                    glenA, forcingNewtonsPerCubicMetre, maxSweeps, maxVisits, tolerance, flowEvidence);
            if (erosion.erodibleRockCubicMetresByBedEdge().size() != mesh.bedEdges().size())
                return failure(Status.REJECTED, profile, flowEvidence);
            var flow = S2IceSectionFlow.solve(plan, cancelled);
            checkCancelled(cancelled);
            if (flow.status() != S2IceSectionFlow.Status.COMPLETE)
                return failure(Status.valueOf(flow.status().name()), profile, flowEvidence);
            var ledger = S2IceErosionLedger.evaluate(
                    new S2IceErosionLedger.LedgerInput(mesh, plan, flow, erosion, flowEvidence), cancelled);
            checkCancelled(cancelled);
            return new Result(Status.COMPLETE, profile, profile.evidence(), flowEvidence,
                    mesh.geometryFingerprint(), flow, ledger, plan);
        } catch (CancellationException cancelledFailure) {
            return failure(Status.CANCELLED, profile, flowEvidence);
        } catch (IllegalArgumentException rejected) {
            return failure(Status.REJECTED, profile, flowEvidence);
        }
    }

    private static Result failure(Status status, S2IceSectionMesh.Profile profile, String evidence) {
        return new Result(status, profile, profile == null ? null : profile.evidence(), evidence, null, null, null, null);
    }

    private static void checkCancelled(BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) throw new CancellationException();
    }
}
