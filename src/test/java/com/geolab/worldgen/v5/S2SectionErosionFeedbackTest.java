package com.geolab.worldgen.v5;

import java.util.List;

public final class S2SectionErosionFeedbackTest {
    private static int checks;
    private static final S2SectionErosionFeedback.Limits LIMITS = new S2SectionErosionFeedback.Limits(128, 1000, 2_000_000);
    public static void main(String[] args) {
        var inputs = inputs(1);
        var source = source(false, inputs);
        var result = advance(source, inputs);
        check(result.status() == S2SectionErosionFeedback.Status.COMPLETE, "feedback completes: " + result.status());
        var c = result.completed();
        near(c.geometryRemovedCubicMetres(), 6e-5, 1e-8);
        near(c.remap().initialIceCubicMetres(), c.remap().finalIceCubicMetres(), 2e-10);
        check(!c.finalFlowPlan().vertices().equals(source.flowPlan().vertices()), "new actual flow geometry");
        check(!c.finalFlow().equals(source.flow()), "flow is recalculated after erosion");
        check(c.finalFlowPlan().glenA() == source.flowPlan().glenA()
                && c.finalFlowPlan().forcingNewtonsPerCubicMetre() == source.flowPlan().forcingNewtonsPerCubicMetre(), "unchanged physical forcing");
        check(c.ledger().equals(source.ledger()), "single debit, same ledger");
        double integral = 0;
        var mesh = S2IceSectionMesh.build(source.profile());
        double left = mesh.vertices().get(mesh.bedEdges().getFirst().a()).yMetres();
        double right = mesh.vertices().get(mesh.bedEdges().getLast().b()).yMetres();
        for (int i = 0; i < c.bed().size(); i++) {
            var point = c.bed().get(i);
            check(point.finalBedMetres() <= point.initialBedMetres(), "no invented uplift");
            if (point.lateralMetres() <= left || point.lateralMetres() >= right)
                check(point.initialBedMetres() == point.finalBedMetres(), "dry bank and old contact unaltered");
            if (i > 0) {
                var previous = c.bed().get(i-1);
                integral += (point.lateralMetres()-previous.lateralMetres())
                        * ((point.initialBedMetres()-point.finalBedMetres())
                        + (previous.initialBedMetres()-previous.finalBedMetres())) / 2;
            }
        }
        near(integral, source.ledger().solidBalance().detachedCubicMetres(), 1e-8);
        // Independently solve the returned plan; feedback must not reuse the original flow.
        check(c.finalFlow().equals(S2IceSectionFlow.solve(c.finalFlowPlan(), () -> false)), "new plan replay");
        check(result.equals(advance(source, inputs)), "deterministic retry");
        var mirrorInputs = new S2IceErosionLedger.Inputs(List.of(3e-5, 2e-5, 1e-5), 100, 1, .4, .6, "synthetic finite stock");
        var mirror = advance(source(true, mirrorInputs), mirrorInputs);
        check(mirror.status() == S2SectionErosionFeedback.Status.COMPLETE, "mirror completes");
        for (int i = 0; i < c.bed().size(); i++) {
            var a = c.bed().get(i); var b = mirror.completed().bed().get(c.bed().size()-1-i);
            near(a.finalBedMetres(), b.finalBedMetres(), 1e-10);
            near(a.lateralMetres(), -b.lateralMetres(), 1e-10);
        }
        var zero = inputs(0);
        var zeroSource = source(false, zero);
        var unchanged = advance(zeroSource, zero);
        check(unchanged.status() == S2SectionErosionFeedback.Status.COMPLETE, "zero duration");
        check(unchanged.completed().geometryRemovedCubicMetres() == 0, "no erosion without time");
        check(unchanged.completed().bed().size() == zeroSource.profile().bedMetres().size(), "no contacts inserted for identity");
        for (var point : unchanged.completed().bed()) check(point.initialBedMetres() == point.finalBedMetres(), "exact unchanged bed");
        failed(S2SectionErosionFeedback.advance(source, zero, LIMITS, () -> false), S2SectionErosionFeedback.Status.REJECTED);
        failed(S2SectionErosionFeedback.advance(source, inputs, new S2SectionErosionFeedback.Limits(1,1000,2_000_000), () -> false), S2SectionErosionFeedback.Status.ITERATION_BUDGET);
        failed(S2SectionErosionFeedback.advance(source, inputs, new S2SectionErosionFeedback.Limits(128,1000,1), () -> false), S2SectionErosionFeedback.Status.WORK_BUDGET);
        failed(S2SectionErosionFeedback.advance(source, inputs, LIMITS, () -> true), S2SectionErosionFeedback.Status.CANCELLED);
        int[] polls = {0};
        failed(S2SectionErosionFeedback.advance(source, inputs, LIMITS, () -> ++polls[0] == 80), S2SectionErosionFeedback.Status.CANCELLED);
        check(result.equals(advance(source, inputs)), "cancel leaves source and result unchanged");
        System.out.println("S2SectionErosionFeedbackTest checks=" + checks + " removed_m3=" + c.geometryRemovedCubicMetres()
                + " ice_residual_m3=" + c.remap().residualCubicMetres());
    }
    private static S2IceErosionLedger.Inputs inputs(double duration) {
        return new S2IceErosionLedger.Inputs(List.of(1e-5,2e-5,3e-5),100,duration,.4,.6,"synthetic finite stock");
    }
    private static S2GlacialSectionScenario.Result source(boolean mirror, S2IceErosionLedger.Inputs inputs) {
        var p = new S2IceSectionMesh.Profile(mirror ? List.of(-5.,-1.,2.,6.) : List.of(-6.,-2.,1.,5.),
                mirror ? List.of(6.,-2.,1.,6.) : List.of(6.,1.,-2.,6.),4,false,1e8,"synthetic asymmetric section",1);
        var s = S2GlacialSectionScenario.evaluate(p,1e-24,25,1000,2_000_000,1e-5,inputs,"explicit diagnostic flow",()->false);
        check(s.status() == S2GlacialSectionScenario.Status.COMPLETE,"source flow completes");
        return s;
    }
    private static S2SectionErosionFeedback.Result advance(S2GlacialSectionScenario.Result source, S2IceErosionLedger.Inputs inputs) {
        return S2SectionErosionFeedback.advance(source, inputs, LIMITS, () -> false);
    }
    private static void failed(S2SectionErosionFeedback.Result result, S2SectionErosionFeedback.Status status) {
        check(result.status() == status && result.completed() == null, "atomic " + status + ": " + result.status());
    }
    private static void near(double a, double b, double tolerance) { check(Math.abs(a-b) <= tolerance*Math.max(Math.abs(a),Math.abs(b)), "conservation/mirror: " + a + " vs " + b); }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); checks++; }
}
