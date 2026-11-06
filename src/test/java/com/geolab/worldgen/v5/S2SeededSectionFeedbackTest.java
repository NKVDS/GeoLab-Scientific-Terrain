package com.geolab.worldgen.v5;

import java.math.BigDecimal;
import java.math.MathContext;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Locale;

/** Actual seeded geometry, explicitly hypothetical OFF-AXIS ice; never a natural glacier positive. */
public final class S2SeededSectionFeedbackTest {
    private static int checks;
    public static void main(String[] args) throws Exception {
        var inherited = S2InheritedAxisOccupancyTest.pinnedSeeded();
        var sampled = inherited.sections().getFirst().profile();
        var request = sampled.coordinates();
        var fresh = new S2IceSectionProfile(73).sample(request);
        // The drainage adapter has a distinct provenance identity; compare sampled geometry.
        check(sampled.bedMetres().equals(fresh.bedMetres())
                && sampled.lateralMetres().equals(fresh.lateralMetres()), "fresh same-seed source reconstruction");
        check(!sampled.bedMetres().equals(new S2IceSectionProfile(74).sample(request).bedMetres()), "seed changes actual bed, no selected template");
        var source = sampled.toMeshProfile(77.78010446459373, false, 1e11,
                fresh.sourceIdentity() + "; profile=" + sampled.fingerprint()
                        + "; explicit hypothetical off-axis ice, no palaeoclimate proof", 1);
        check(source.iceSurfaceMetres() < inherited.sections().getFirst().centre().y(), "retain off-axis limitation");
        var mesh = S2IceSectionMesh.build(source);
        var erosion = new S2IceErosionLedger.Inputs(Collections.nCopies(mesh.bedEdges().size(), 10.),
                100, 1, .25, .75, "uncalibrated coefficient; explicit one-year erosion and finite test stock");
        var scenario = S2GlacialSectionScenario.evaluate(source,1e-24,1,10000,20_000_000,1e-5,
                erosion,"explicit hypothetical flow on seed 73, no inferred axis direction",()->false);
        check(scenario.status() == S2GlacialSectionScenario.Status.COMPLETE,"seeded source flow: " + scenario.status());
        var limits = new S2SectionErosionFeedback.Limits(128,10000,20_000_000);
        var result = scenario.evolveAndResolve(erosion,limits,()->false);
        check(result.status() == S2SectionErosionFeedback.Status.COMPLETE,"seeded feedback: " + result.status() + " " + result.detail());
        var completed = result.completed();
        check(completed.remap().profile().evidence().equals(source.evidence()),"qualified seed provenance remains intact");
        check(completed.geometryRemovedCubicMetres() > 0,"actual geometry lowered");
        // Decimal128 integrates the ORIGINAL profile across the inserted contact coordinates.
        // This independently checks both dry-side changes and cancellation in absolute heights.
        BigDecimal exactRemoved = BigDecimal.ZERO;
        for (int i = 1; i < completed.bed().size(); i++) {
            var a = completed.bed().get(i-1); var b = completed.bed().get(i);
            var da = originalHeight(source,a.lateralMetres()).subtract(new BigDecimal(a.finalBedMetres()));
            var db = originalHeight(source,b.lateralMetres()).subtract(new BigDecimal(b.finalBedMetres()));
            exactRemoved = exactRemoved.add(new BigDecimal(b.lateralMetres()).subtract(new BigDecimal(a.lateralMetres()))
                    .multiply(da.add(db)).divide(BigDecimal.valueOf(2)));
        }
        check(Math.abs(exactRemoved.doubleValue()-completed.ledger().solidBalance().detachedCubicMetres())
                <= completed.geometryRoundoffBoundCubicMetres() + completed.ledger().solidBalance().detachedCubicMetres()*1e-8,
                "independent high-precision integral of original and final whole profiles");
        check(Math.abs(completed.geometryRemovedCubicMetres()-scenario.ledger().solidBalance().detachedCubicMetres())
                <= scenario.ledger().solidBalance().detachedCubicMetres()*1e-8 + completed.geometryRoundoffBoundCubicMetres(),
                "whole-profile closure within explicit vertex rounding bound");
        near(completed.remap().initialIceCubicMetres(),completed.remap().finalIceCubicMetres(),2e-10);
        check(completed.finalFlow().relativeForceImbalance() <= 1e-5
                && completed.finalFlow().relativeLocalResidual() <= 1e-5,"recomputed flow satisfies both residuals");
        check(!completed.finalFlowPlan().vertices().equals(scenario.flowPlan().vertices()),"new seeded geometry used by solver");
        check(result.equals(scenario.evolveAndResolve(erosion,limits,()->false)),"deterministic seed replay");
        double maxLowering = 0;
        for (var point : completed.bed()) {
            check(point.finalBedMetres() <= point.initialBedMetres(),"no uplift");
            maxLowering = Math.max(maxLowering,point.initialBedMetres()-point.finalBedMetres());
        }
        if (args.length > 0) {
            var csv = new StringBuilder("world_x_m,world_z_m,lateral_m,initial_bed_m,final_bed_m,initial_ice_surface_m,final_ice_surface_m\n");
            double length = Math.hypot(request.flowX(),request.flowZ());
            for (var point : completed.bed()) {
                double x = request.centreX()-request.flowZ()/length*point.lateralMetres();
                double z = request.centreZ()+request.flowX()/length*point.lateralMetres();
                csv.append(String.format(Locale.ROOT,"%.17g,%.17g,%.17g,%.17g,%.17g,%.17g,%.17g%n",
                        x,z,point.lateralMetres(),point.initialBedMetres(),point.finalBedMetres(),
                        source.iceSurfaceMetres(),completed.remap().profile().iceSurfaceMetres()));
            }
            Files.writeString(Path.of(args[0]),csv);
        }
        System.out.println("S2SeededSectionFeedbackTest checks=" + checks + " seed=73 request=" + request
                + " removed_m3=" + completed.geometryRemovedCubicMetres() + " max_lowering_m=" + maxLowering
                + " rock_roundoff_bound_m3=" + completed.geometryRoundoffBoundCubicMetres()
                + " rock_residual_m3=" + completed.geometryResidualCubicMetres()
                + " initial_ice_m3=" + completed.remap().initialIceCubicMetres()
                + " ice_residual_m3=" + completed.remap().residualCubicMetres()
                + " final_flow_visits=" + completed.finalFlow().elementVisits()
                + "; hypothetical off-axis ice, NOT natural glacier or horn");
    }
    private static BigDecimal originalHeight(S2IceSectionMesh.Profile source,double x) {
        for(int i=1;i<source.lateralMetres().size();i++) if(x<=source.lateralMetres().get(i)) {
            var left = new BigDecimal(source.lateralMetres().get(i-1));
            var right = new BigDecimal(source.lateralMetres().get(i));
            var fraction = new BigDecimal(x).subtract(left).divide(right.subtract(left),MathContext.DECIMAL128);
            var a = new BigDecimal(source.bedMetres().get(i-1)); var b = new BigDecimal(source.bedMetres().get(i));
            return a.add(b.subtract(a).multiply(fraction));
        }
        throw new AssertionError("Outside original profile");
    }
    private static void near(double a,double b,double tolerance) {
        check(Math.abs(a-b) <= tolerance*Math.max(Math.abs(a),Math.abs(b)),"independent closure " + a + " vs " + b);
    }
    private static void check(boolean value,String message) { if(!value)throw new AssertionError(message); checks++; }
}
