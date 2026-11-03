package com.geolab.worldgen.v5;

import java.util.List;
import java.util.function.BooleanSupplier;

public final class S2GlacialLongitudinalBalanceTest {
    private static int checks;
    public static void main(String[] args) {
        var scenario = scenario(List.of(-100., 0., 100.), 3050.);
        var middle = scenario(List.of(-100., 0., 100.), 3049.99);
        var downstream = scenario(List.of(-100., 0., 100.), 3049.98);
        var sections = List.of(section(0, scenario, "a"), section(100, middle, "b"), section(200, downstream, "c"));
        double q = discharge(scenario);
        var boundary = new S2GlacialLongitudinalBalance.Boundary(q, q, "explicit end fluxes");
        var zero = new S2GlacialLongitudinalBalance.ControlVolume(100, 1000, 1000, 0, 0, 0, 0);
        var result = run(sections, List.of(zero, zero), boundary, 100, () -> false);
        check(result.status() == S2GlacialLongitudinalBalance.Status.COMPLETE, "zero source continuity");
        check(result.equals(run(sections, List.of(zero, zero), boundary, 100, () -> false)), "determinism");
        check(result.totalUniqueRockInventoryCubicMetres() == 60, "unique inventory total");
        check(result.sections().get(1).rockInventoryId().equals("b")
                && result.sections().get(1).rockInventoryCubicMetres() == 20, "caller inventory retained");
        check(result.sections().get(0).areaSquareMetres() == 2500, "independent V area");
        check(result.sections().get(0).dischargeCubicMetresPerSecond() == q, "triangle quadrature");
        for (var s : result.segments()) check(s.residualCubicMetres() == 0, "conservation");
        double seconds = S2GlacialLongitudinalBalance.SECONDS_PER_YEAR;
        var source = new S2GlacialLongitudinalBalance.ControlVolume(100, 1000, 1000 + 3*seconds, 4, 2, 3, 2);
        check(run(sections, List.of(source, source), boundary, 100, () -> false).status()
                == S2GlacialLongitudinalBalance.Status.COMPLETE, "explicit nonzero source volumes");
        failed(run(sections, List.of(zero, zero), new S2GlacialLongitudinalBalance.Boundary(q*2, q, "wrong"), 100, () -> false), S2GlacialLongitudinalBalance.Status.REJECTED);
        failed(run(List.of(section(0, scenario, "a"), section(100, middle, "a")), List.of(zero), boundary, 100, () -> false), S2GlacialLongitudinalBalance.Status.REJECTED);
        failed(run(List.of(section(0, scenario, "a"), section(101, middle, "b")), List.of(zero), boundary, 100, () -> false), S2GlacialLongitudinalBalance.Status.REJECTED);
        var other = scenario(List.of(-101., 0., 100.), 3049.99);
        failed(run(List.of(section(0, scenario, "a"), section(100, other, "b")), List.of(zero), boundary, 100, () -> false), S2GlacialLongitudinalBalance.Status.REJECTED);
        failed(run(sections, List.of(source, zero), boundary, 1, () -> false), S2GlacialLongitudinalBalance.Status.WORK_BUDGET);
        failed(run(sections, List.of(zero, zero), boundary, 100, () -> true), S2GlacialLongitudinalBalance.Status.CANCELLED);
        int[] polls = {0};
        failed(run(sections, List.of(zero, zero), boundary, 100, () -> ++polls[0] > 6), S2GlacialLongitudinalBalance.Status.CANCELLED);
        var wrong = new S2GlacialLongitudinalBalance.ControlVolume(100, 1000, 1001, 0, 0, 0, 0);
        failed(run(sections, List.of(zero, wrong), boundary, 100, () -> false), S2GlacialLongitudinalBalance.Status.REJECTED);
        failed(run(sections, List.of(zero), boundary, 100, () -> false), S2GlacialLongitudinalBalance.Status.REJECTED);
        failed(run(List.of(section(0, scenario, " "), section(100, middle, "b")), List.of(zero), boundary, 100, () -> false), S2GlacialLongitudinalBalance.Status.REJECTED);
        for (double bad : new double[] {-1, Double.NaN, Double.POSITIVE_INFINITY}) {
            var invalid = new S2GlacialLongitudinalBalance.ControlVolume(100, 1000, 1000, bad, 0, 0, 0);
            failed(run(sections, List.of(zero, invalid), boundary, 100, () -> false), S2GlacialLongitudinalBalance.Status.REJECTED);
        }
        var incomplete = new S2GlacialSectionScenario.Result(S2GlacialSectionScenario.Status.REJECTED,
                scenario.profile(), scenario.sourceEvidence(), scenario.flowEvidence(), null, null, null, null);
        failed(run(List.of(section(0, scenario, "a"), section(100, incomplete, "b")), List.of(zero), boundary, 100, () -> false), S2GlacialLongitudinalBalance.Status.REJECTED);
        Thread.currentThread().interrupt();
        try { failed(run(sections, List.of(zero, zero), boundary, 100, () -> false), S2GlacialLongitudinalBalance.Status.CANCELLED); }
        finally { Thread.interrupted(); }
        failed(run(List.of(section(0, middle, "a"), section(100, scenario, "b")), List.of(zero), boundary, 100, () -> false), S2GlacialLongitudinalBalance.Status.REJECTED);
        failed(run(List.of(section(0, scenario, "a"), section(100, downstream, "b"), section(200, middle, "c")), List.of(zero, zero), boundary, 100, () -> false), S2GlacialLongitudinalBalance.Status.REJECTED);
        var wrongForcing = S2GlacialSectionScenario.evaluate(middle.profile(), 1e-24, 1.8, 10000, 20_000_000,
                1e-5, new S2IceErosionLedger.Inputs(List.of(10., 10.), 1e12, 2, .25, .75, "explicit rock"), "explicit flow", () -> false);
        check(wrongForcing.status() == S2GlacialSectionScenario.Status.COMPLETE, "mismatched local flow complete");
        failed(run(List.of(section(0, scenario, "a"), section(100, wrongForcing, "b")), List.of(zero), boundary, 100, () -> false), S2GlacialLongitudinalBalance.Status.REJECTED);
        try { result.sections().clear(); throw new AssertionError("mutable sections"); }
        catch (UnsupportedOperationException expected) { checks++; }
        try { result.segments().clear(); throw new AssertionError("mutable segments"); }
        catch (UnsupportedOperationException expected) { checks++; }
        System.out.println("S2GlacialLongitudinalBalanceTest checks=" + checks);
    }
    private static S2GlacialSectionScenario.Result scenario(List<Double> lateral, double surface) {
        double shift = surface-3050;
        var p = new S2IceSectionMesh.Profile(lateral, List.of(3100.+shift, 3000.+shift, 3100.+shift), surface, false, 1e11, "explicit synthetic V", 1);
        var erosion = new S2IceErosionLedger.Inputs(List.of(10., 10.), 1e12, 2, .25, .75, "explicit rock");
        var r = S2GlacialSectionScenario.evaluate(p, 1e-24, .9, 10000, 20_000_000, 1e-5, erosion, "explicit flow", () -> false);
        check(r.status() == S2GlacialSectionScenario.Status.COMPLETE, "scenario complete"); return r;
    }
    private static double discharge(S2GlacialSectionScenario.Result scenario) {
        var mesh = S2IceSectionMesh.build(scenario.profile()); double q = 0;
        for (var t : mesh.triangles()) {
            var a = mesh.vertices().get(t.a()); var b = mesh.vertices().get(t.b()); var c = mesh.vertices().get(t.c());
            double area = ((b.yMetres()-a.yMetres())*(c.zMetres()-a.zMetres())-(c.yMetres()-a.yMetres())*(b.zMetres()-a.zMetres()))/2;
            var u = scenario.flow().speedMetresPerSecond();
            q += area*(u.get(t.a())/3+u.get(t.b())/3+u.get(t.c())/3);
        }
        return q;
    }
    private static S2GlacialLongitudinalBalance.Section section(double station, S2GlacialSectionScenario.Result scenario, String id) {
        return new S2GlacialLongitudinalBalance.Section(station, scenario, id, 20);
    }
    private static S2GlacialLongitudinalBalance.Result run(List<S2GlacialLongitudinalBalance.Section> sections,
            List<S2GlacialLongitudinalBalance.ControlVolume> segments, S2GlacialLongitudinalBalance.Boundary boundary,
            long budget, BooleanSupplier cancelled) {
        return S2GlacialLongitudinalBalance.evaluate(sections, segments, boundary, 900, 10, 1, 1e-6, "explicit finite straight valley", budget, cancelled);
    }
    private static void failed(S2GlacialLongitudinalBalance.Result result, S2GlacialLongitudinalBalance.Status expected) {
        check(result.status() == expected, "expected " + expected + " got " + result.status());
        check(result.sections().isEmpty() && result.segments().isEmpty() && result.fingerprint() == null
                && result.totalUniqueRockInventoryCubicMetres() == 0, "atomic failure");
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); checks++; }
}
