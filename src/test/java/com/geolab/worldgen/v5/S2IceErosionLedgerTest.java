package com.geolab.worldgen.v5;

import java.util.List;
import java.util.concurrent.CancellationException;

public final class S2IceErosionLedgerTest {
    private static int checks;
    public static void main(String[] args) {
        var mesh = S2IceSectionMesh.build(new S2IceSectionMesh.Profile(List.of(-100., 0., 100.),
                List.of(100., 0., 100.), 50, false, 1e11, "synthetic explicit ice", 1));
        var zeroPlan = plan(mesh, 0);
        var zero = S2IceSectionFlow.solve(zeroPlan, () -> false);
        var inputs = inputs(mesh, 10, 1e12, 2, .25, .75);
        var still = evaluate(mesh, zeroPlan, zero, inputs, () -> false);
        check(still.solidBalance().detachedCubicMetres() == 0, "zero sliding detaches nothing");
        var plan = plan(mesh, 1);
        var flow = S2IceSectionFlow.solve(plan, () -> false);
        check(flow.status() == S2IceSectionFlow.Status.COMPLETE, "synthetic solve complete");
        var result = evaluate(mesh, plan, flow, inputs, () -> false);
        check(result.equals(evaluate(mesh, plan, flow, inputs, () -> false)), "determinism");
        check(result.fingerprint().matches("[0-9a-f]{64}"), "fingerprint");
        check(result.geometryFingerprint().equals(mesh.geometryFingerprint())
                && result.speedDigest().matches("[0-9a-f]{64}"), "explicit geometry and speed identities");
        var balance = result.solidBalance();
        check(balance.detachedCubicMetres() > 0, "sliding detaches finite stock");
        near(balance.initialCubicMetres(), balance.remainingCubicMetres() + balance.detachedCubicMetres());
        near(balance.detachedCubicMetres(), balance.depositedCubicMetres() + balance.exportedCubicMetres());
        for (var edge : result.edges()) {
            near(edge.detachedCubicMetres(), Math.min(edge.initialCubicMetres(), edge.requestedDetachedCubicMetres()));
            check(edge.detachedCubicMetres() <= 10, "per-edge inventory cap");
            var bed = mesh.bedEdges().get(edge.bedEdgeIndex());
            var a = mesh.vertices().get(bed.a()); var b = mesh.vertices().get(bed.b());
            near(edge.bedLengthMetres(), Math.hypot(a.yMetres()-b.yMetres(), a.zMetres()-b.zMetres()));
            near(edge.requestedDetachedCubicMetres(), 1e12 * edge.meanSpeedMetresPerSecond() * 2 * edge.bedLengthMetres());
            near(edge.depositedCubicMetres(), edge.detachedCubicMetres() * .25);
        }
        var small = evaluate(mesh, plan, flow, inputs(mesh, 10, 1, 1, 1, 0), () -> false);
        check(small.solidBalance().remainingCubicMetres() > 0, "uncapped request retains inventory");
        check(!small.fingerprint().equals(result.fingerprint()), "fingerprint binds parameters");
        for (var status : S2IceSectionFlow.Status.values()) {
            if (status == S2IceSectionFlow.Status.COMPLETE) continue;
            rejects(() -> evaluate(mesh, plan,
                    new S2IceSectionFlow.Result(status, flow.speedMetresPerSecond(), flow.sweeps(), flow.elementVisits(),
                            flow.drivingNewtonsPerMetre(), flow.slidingResistanceNewtonsPerMetre(),
                            flow.lockedResistanceNewtonsPerMetre(), flow.relativeLocalResidual(), flow.relativeForceImbalance()),
                    inputs, () -> false));
        }
        rejects(() -> evaluate(mesh, plan, new S2IceSectionFlow.Result(S2IceSectionFlow.Status.COMPLETE,
                List.of(), 0, 0, 0, 0, 0, 0, 0), inputs, () -> false));
        rejects(() -> evaluate(mesh, plan, flow,
                new S2IceErosionLedger.Inputs(List.of(), 1, 1, .5, .5, "missing inventory"), () -> false));
        var otherMesh = new S2IceSectionMesh.MeshPlan(mesh.vertices(), mesh.triangles(), List.of(), 1, "other");
        rejects(() -> evaluate(otherMesh, plan, flow, inputs, () -> false));
        var badSpeeds = new java.util.ArrayList<>(flow.speedMetresPerSecond());
        badSpeeds.set(0, Double.NaN);
        rejects(() -> evaluate(mesh, plan, new S2IceSectionFlow.Result(S2IceSectionFlow.Status.COMPLETE,
                badSpeeds, 0, 0, 0, 0, 0, 0, 0), inputs, () -> false));
        rejects(() -> new S2IceErosionLedger.LedgerInput(mesh, plan, flow, inputs, " "));
        for (double bad : new double[]{-1, Double.NaN, Double.POSITIVE_INFINITY}) {
            rejects(() -> inputs(mesh, bad, 1, 1, .5, .5));
            rejects(() -> inputs(mesh, 1, bad, 1, .5, .5));
            rejects(() -> inputs(mesh, 1, 1, bad, .5, .5));
            rejects(() -> inputs(mesh, 1, 1, 1, bad, .5));
            rejects(() -> inputs(mesh, 1, 1, 1, .5, bad));
        }
        rejects(() -> inputs(mesh, 1, 1, 1, .2, .2));
        rejects(() -> inputs(mesh, 1, 1, 1, 2, 0));
        rejects(() -> new S2IceErosionLedger.Inputs(List.of(1.), 1, 1, .5, .5, " "));
        try {
            evaluate(mesh, plan, flow, inputs, () -> true);
            throw new AssertionError("cancelled ledger returned");
        } catch (CancellationException expected) { checks++; }
        int[] polls = {0};
        try {
            evaluate(mesh, plan, flow, inputs, () -> ++polls[0] > mesh.triangles().size() + 1);
            throw new AssertionError("mid-ledger cancellation returned");
        } catch (CancellationException expected) { checks++; }
        System.out.println("S2IceErosionLedgerTest checks=" + checks);
    }

    private static S2IceSectionFlow.Plan plan(S2IceSectionMesh.MeshPlan mesh, double forcing) {
        return new S2IceSectionFlow.Plan(mesh.vertices(), mesh.triangles(), mesh.bedEdges(),
                1e-24, forcing, 10000, 20_000_000, 1e-5, "synthetic test");
    }
    private static S2IceErosionLedger.Result evaluate(S2IceSectionMesh.MeshPlan mesh, S2IceSectionFlow.Plan plan,
            S2IceSectionFlow.Result flow, S2IceErosionLedger.Inputs inputs, java.util.function.BooleanSupplier cancelled) {
        return S2IceErosionLedger.evaluate(new S2IceErosionLedger.LedgerInput(mesh, plan, flow, inputs,
                "paired synthetic flow result; caller retains provenance"), cancelled);
    }
    private static S2IceErosionLedger.Inputs inputs(S2IceSectionMesh.MeshPlan mesh, double stock,
                                                    double coefficient, double years, double deposit, double export) {
        return new S2IceErosionLedger.Inputs(java.util.Collections.nCopies(mesh.bedEdges().size(), stock),
                coefficient, years, deposit, export, "uncalibrated synthetic coefficient and stock");
    }
    private static void rejects(Runnable action) {
        try { action.run(); throw new AssertionError("invalid input accepted"); }
        catch (IllegalArgumentException expected) { checks++; }
    }
    private static void near(double a, double b) { check(Math.abs(a-b) <= 1e-10 * Math.max(1, Math.abs(a)), "balance/formula"); }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }
}
