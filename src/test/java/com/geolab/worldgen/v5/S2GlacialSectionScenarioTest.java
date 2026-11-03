package com.geolab.worldgen.v5;

import java.util.List;
import java.util.function.BooleanSupplier;

public final class S2GlacialSectionScenarioTest {
    private static int checks;
    private static final S2IceSectionMesh.Profile PROFILE = new S2IceSectionMesh.Profile(
            List.of(-100., 0., 100.), List.of(3100., 3000., 3100.), 3050., false, 1e11,
            "synthetic explicit V-shaped high alpine section; not inferred ice", 1);
    private static final S2IceErosionLedger.Inputs EROSION = new S2IceErosionLedger.Inputs(
            List.of(10., 10.), 1e12, 2., .25, .75, "explicit synthetic stock, duration and partition");

    public static void main(String[] args) {
        var complete = run(1e-24, 1, 10000, 20_000_000, 1e-5, EROSION, "explicit flow", () -> false);
        check(complete.status() == S2GlacialSectionScenario.Status.COMPLETE, "V section complete");
        check(complete.equals(run(1e-24, 1, 10000, 20_000_000, 1e-5, EROSION,
                "explicit flow", () -> false)), "deterministic composition");
        check(complete.profile().equals(PROFILE) && complete.sourceEvidence().equals(PROFILE.evidence()), "profile provenance");
        check(complete.meshFingerprint().equals(complete.ledger().geometryFingerprint()), "geometry paired");
        check(complete.flowPlan().forcingNewtonsPerCubicMetre() == 1, "flow plan retained");
        var balance = complete.ledger().solidBalance();
        check(balance.detachedCubicMetres() > 0, "positive detachment");
        near(balance.initialCubicMetres(), balance.remainingCubicMetres() + balance.detachedCubicMetres());
        near(balance.detachedCubicMetres(), balance.depositedCubicMetres() + balance.exportedCubicMetres());
        for (var edge : complete.ledger().edges()) {
            check(edge.detachedCubicMetres() <= edge.initialCubicMetres(), "inventory bounded");
            near(edge.initialCubicMetres(), edge.remainingCubicMetres() + edge.detachedCubicMetres());
        }
        failed(run(1e-24, 0, 10000, 20_000_000, 1e-5, EROSION, "flow", () -> false), S2GlacialSectionScenario.Status.REJECTED);
        failed(run(1e-24, 1, 10000, 1, 1e-5, EROSION, "flow", () -> false), S2GlacialSectionScenario.Status.WORK_BUDGET);
        failed(run(1e-24, 1, 1, 20_000_000, 1e-5, EROSION, "flow", () -> false), S2GlacialSectionScenario.Status.SWEEP_BUDGET);
        for (double bad : new double[] {0, -1, Double.NaN, Double.POSITIVE_INFINITY}) {
            failed(run(bad, 1, 10, 1000, 1e-5, EROSION, "flow", () -> false), S2GlacialSectionScenario.Status.REJECTED);
            failed(run(1e-24, 1, 10, 1000, bad, EROSION, "flow", () -> false), S2GlacialSectionScenario.Status.REJECTED);
        }
        failed(run(1e-24, 1, 0, 1000, 1e-5, EROSION, "flow", () -> false), S2GlacialSectionScenario.Status.REJECTED);
        failed(run(1e-24, 1, 10, 0, 1e-5, EROSION, "flow", () -> false), S2GlacialSectionScenario.Status.REJECTED);
        failed(run(1e-24, 1, 10, 1000, 1e-5, EROSION, " ", () -> false), S2GlacialSectionScenario.Status.REJECTED);
        failed(run(1e-24, 1, 10, 1000, 1e-5, null, "flow", () -> false), S2GlacialSectionScenario.Status.REJECTED);
        var missing = new S2IceErosionLedger.Inputs(List.of(), 1, 1, .5, .5, "missing inventory");
        failed(run(1e-24, 1, 10, 1000, 1e-5, missing, "flow", () -> false), S2GlacialSectionScenario.Status.REJECTED);
        failed(run(1e-24, 1, 10, 1000, 1e-5, EROSION, "flow", () -> true), S2GlacialSectionScenario.Status.CANCELLED);
        int[] polls = {0};
        failed(run(1e-24, 1, 10000, 20_000_000, 1e-5, EROSION, "flow", () -> ++polls[0] > 4), S2GlacialSectionScenario.Status.CANCELLED);
        Thread.currentThread().interrupt();
        try {
            failed(run(1e-24, 1, 10, 1000, 1e-5, EROSION, "flow", () -> false), S2GlacialSectionScenario.Status.CANCELLED);
        } finally { Thread.interrupted(); }
        try { complete.flow().speedMetresPerSecond().add(1.); throw new AssertionError("mutable flow"); }
        catch (UnsupportedOperationException expected) { checks++; }
        try { complete.ledger().edges().clear(); throw new AssertionError("mutable ledger"); }
        catch (UnsupportedOperationException expected) { checks++; }
        System.out.println("S2GlacialSectionScenarioTest checks=" + checks);
    }

    private static S2GlacialSectionScenario.Result run(double a, double f, int sweeps, long visits,
            double tolerance, S2IceErosionLedger.Inputs erosion, String evidence, BooleanSupplier cancel) {
        return S2GlacialSectionScenario.evaluate(PROFILE, a, f, sweeps, visits, tolerance, erosion, evidence, cancel);
    }
    private static void failed(S2GlacialSectionScenario.Result result, S2GlacialSectionScenario.Status status) {
        check(result.status() == status, "expected " + status + ", got " + result.status());
        check(result.meshFingerprint() == null && result.flow() == null && result.ledger() == null && result.flowPlan() == null, "atomic failure");
    }
    private static void near(double a, double b) { check(Math.abs(a-b) <= 1e-10 * Math.max(1, Math.abs(a)), "conservation"); }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }
}
