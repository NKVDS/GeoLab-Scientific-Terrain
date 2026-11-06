package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** One explicit erosion interval followed by fixed-volume remapping and a NEW flow solve.
 * Pins the old wet/dry contacts: no headwall retreat or dry-slope erosion is inferred.
 * Lumped nodal redistribution conserves section-total removal, not each edge's spatial stock.
 * Consequently this result must not be fed a recycled per-edge inventory for another epoch.
 * Deposits/exports remain ledger destinations; no sediment placement is invented here. */
public final class S2SectionErosionFeedback {
    public static final String VERSION = "s2-section-erosion-feedback-v1";
    private S2SectionErosionFeedback() {}
    public enum Status { COMPLETE, REJECTED, UNSUPPORTED_RANGE, ITERATION_BUDGET,
                         WORK_BUDGET, SWEEP_BUDGET, CANCELLED }
    public record Limits(int storageIterations, int flowSweeps, long flowVisits) {
        public Limits {
            require(storageIterations > 0 && storageIterations <= 256
                    && flowSweeps > 0 && flowSweeps <= 10000
                    && flowVisits > 0 && flowVisits <= 200_000_000L);
        }
    }
    public record BedPoint(double lateralMetres, double initialBedMetres, double finalBedMetres) {}
    public record Completed(List<BedPoint> bed, double geometryRemovedCubicMetres,
                            double geometryResidualCubicMetres, double geometryRoundoffBoundCubicMetres,
                            S2IceErosionLedger.Result ledger, S2IceSectionRemap.Completed remap,
                            S2IceSectionFlow.Plan finalFlowPlan, S2IceSectionFlow.Result finalFlow) {
        public Completed { bed = List.copyOf(bed); }
    }
    public record Result(Status status, String detail, Completed completed) {
        public Result {
            Objects.requireNonNull(status); Objects.requireNonNull(detail);
            require((status == Status.COMPLETE) == (completed != null));
        }
    }

    public static Result advance(S2GlacialSectionScenario.Result source,
                                 S2IceErosionLedger.Inputs erosion, Limits limits,
                                 BooleanSupplier cancelled) {
        try {
            Objects.requireNonNull(cancelled); poll(cancelled);
            Objects.requireNonNull(source); Objects.requireNonNull(limits);
            require(source.status() == S2GlacialSectionScenario.Status.COMPLETE);
            var profile = source.profile();
            var mesh = S2IceSectionMesh.build(profile);
            var ledger = S2IceErosionLedger.evaluate(new S2IceErosionLedger.LedgerInput(
                    mesh, source.flowPlan(), source.flow(), erosion, source.flowEvidence()), cancelled);
            require(ledger.equals(source.ledger()));
            int edges = mesh.bedEdges().size();
            require(edges >= 2);
            double[] x = new double[edges + 1];
            double[] assigned = new double[edges + 1], dual = new double[edges + 1];
            for (int i = 0; i < edges; i++) {
                poll(cancelled);
                var edge = mesh.bedEdges().get(i);
                var a = mesh.vertices().get(edge.a()); var b = mesh.vertices().get(edge.b());
                require(a.yMetres() < b.yMetres());
                x[i] = a.yMetres(); x[i + 1] = b.yMetres();
                double width = b.yMetres() - a.yMetres();
                dual[i] += width / 2; dual[i + 1] += width / 2;
                double amount = ledger.edges().get(i).detachedCubicMetres();
                // Boundary edge volume goes to its only interior basis function.
                if (i == 0) assigned[1] += amount;
                else if (i == edges - 1) assigned[edges - 1] += amount;
                else { assigned[i] += amount / 2; assigned[i + 1] += amount / 2; }
            }
            var samples = new TreeMap<Double, BedPoint>();
            for (int i = 0; i < profile.lateralMetres().size(); i++) {
                double px = profile.lateralMetres().get(i), py = profile.bedMetres().get(i);
                samples.put(px, new BedPoint(px, py, py));
            }
            // A zero erosion interval preserves original samples and geometry exactly.
            if (ledger.solidBalance().detachedCubicMetres() > 0) {
                for (int i = 0; i <= edges; i++) {
                    poll(cancelled);
                    double before = interpolate(profile, x[i]);
                    double lowering = assigned[i] / dual[i];
                    double after = before - lowering;
                    require(Double.isFinite(after) && (assigned[i] == 0 || after < before),
                            "Unrepresentable nodal bed lowering");
                    samples.put(x[i], new BedPoint(x[i], before, after));
                }
            }
            require(samples.size() <= 255);
            var points = List.copyOf(samples.values());
            var lateral = new ArrayList<Double>(); var bed = new ArrayList<Double>();
            double removed = 0, roundoffBound = 0;
            int axis = 0;
            for (int i = 0; i < points.size(); i++) {
                poll(cancelled);
                var p = points.get(i); lateral.add(p.lateralMetres()); bed.add(p.finalBedMetres());
                if (p.finalBedMetres() < points.get(axis).finalBedMetres()) axis = i;
                if (i > 0) {
                    var previous = points.get(i - 1);
                    double halfWidth = (p.lateralMetres() - previous.lateralMetres()) * .5;
                    double piece = halfWidth * ((previous.initialBedMetres() - previous.finalBedMetres())
                            + (p.initialBedMetres() - p.finalBedMetres()));
                    removed += piece;
                    // Absolute elevations round the stored lowered vertices. Account for their
                    // ULPs separately from the relative conservation tolerance; never silently
                    // compare tiny removal against a fixed metre/cubic-metre epsilon.
                    roundoffBound += halfWidth * (heightRoundoff(previous) + heightRoundoff(p))
                            + Math.ulp(piece) + Math.ulp(removed);
                }
            }
            double detached = ledger.solidBalance().detachedCubicMetres();
            require(Double.isFinite(removed) && Double.isFinite(roundoffBound)
                    && (detached == 0 ? removed == 0
                    : roundoffBound < detached && Math.abs(removed - detached) <= detached * 1e-8 + roundoffBound),
                    "Whole-profile rock volume mismatch: geometry=" + removed + ", ledger=" + detached);
            var remap = S2IceSectionRemap.remap(profile, lateral, bed, axis,
                    limits.storageIterations(), cancelled);
            poll(cancelled);
            if (remap.status() != S2IceSectionRemap.Status.COMPLETE)
                return failure(Status.valueOf(remap.status().name()));
            var nextMesh = S2IceSectionMesh.build(remap.completed().profile());
            var old = source.flowPlan();
            var nextPlan = new S2IceSectionFlow.Plan(nextMesh.vertices(), nextMesh.triangles(),
                    nextMesh.bedEdges(), old.glenA(), old.forcingNewtonsPerCubicMetre(),
                    limits.flowSweeps(), limits.flowVisits(), old.relativeForceTolerance(),
                    old.supportEvidence());
            var flow = S2IceSectionFlow.solve(nextPlan, cancelled);
            poll(cancelled);
            if (flow.status() != S2IceSectionFlow.Status.COMPLETE)
                return failure(Status.valueOf(flow.status().name()));
            return new Result(Status.COMPLETE, "Complete single-interval feedback", new Completed(points, removed, removed - detached, roundoffBound, ledger,
                    remap.completed(), nextPlan, flow));
        } catch (CancellationException stopped) { return failure(Status.CANCELLED); }
        catch (IllegalArgumentException | NullPointerException invalid) {
            return new Result(Status.REJECTED, String.valueOf(invalid.getMessage()), null);
        }
    }

    private static double heightRoundoff(BedPoint p) {
        return p.initialBedMetres() == p.finalBedMetres() ? 0
                : Math.ulp(p.initialBedMetres()) + Math.ulp(p.finalBedMetres());
    }
    private static double interpolate(S2IceSectionMesh.Profile profile, double x) {
        for (int i = 1; i < profile.lateralMetres().size(); i++) {
            double left = profile.lateralMetres().get(i - 1), right = profile.lateralMetres().get(i);
            if (x <= right) {
                require(x >= left);
                double fraction = (x - left) / (right - left);
                return fraction == 0 ? profile.bedMetres().get(i - 1)
                        : fraction == 1 ? profile.bedMetres().get(i)
                        : profile.bedMetres().get(i - 1) * (1 - fraction) + profile.bedMetres().get(i) * fraction;
            }
        }
        throw new IllegalArgumentException("Bed contact outside profile");
    }
    private static Result failure(Status status) { return new Result(status, status.name(), null); }
    private static void require(boolean valid) {
        if (!valid) throw new IllegalArgumentException("Unsupported conservative section feedback");
    }
    private static void require(boolean valid, String detail) {
        if (!valid) throw new IllegalArgumentException(detail);
    }
    private static void poll(BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) throw new CancellationException();
    }
}
