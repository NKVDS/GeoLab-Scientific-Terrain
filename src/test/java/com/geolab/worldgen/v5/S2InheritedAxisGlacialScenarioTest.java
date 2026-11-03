package com.geolab.worldgen.v5;

import java.util.*;
import java.util.function.BooleanSupplier;
import static com.geolab.worldgen.v5.S2GlacialSectionScenario.Status.*;

public final class S2InheritedAxisGlacialScenarioTest {
    private static int checks;
    private record Fixture(S2InheritedAxisSections.Result source, double level, int bedEdges) {}
    public static void main(String[] args) {
        var f = new Fixture(S2InheritedAxisOccupancyTest.synthetic(),5,2); var source = f.source();
        var section = source.sections().getFirst();
        var c = config(f.level(), 10000, 20_000_000, f.bedEdges(), "TEST-ONLY explicit hypothetical flow");
        var r = run(source, section.stationIndex(), c, () -> false);
        check(r.status() == COMPLETE, "TEST-only synthetic centred adapter fixture: " + r.status());
        check(r.equals(run(source, section.stationIndex(), c, () -> false)), "deterministic");
        var p = r.selection(); var s = r.scenario();
        check(p.sourceIdentity().equals(source.sourceIdentity()) && p.networkFingerprint().equals(source.networkFingerprint())
                && p.axisFingerprint().equals(source.axisFingerprint()) && p.sectionsFingerprint().equals(source.fingerprint())
                && p.axisId().equals(section.axisId()) && p.stationIndex() == section.stationIndex()
                && p.centre().equals(section.centre()) && p.tangentGridX() == section.tangentGridX()
                && p.tangentGridZ() == section.tangentGridZ() && p.profileFingerprint().equals(section.profile().fingerprint()), "provenance");
        check(s.profile().bedMetres().equals(section.profile().bedMetres())
                && s.profile().lateralMetres().equals(section.profile().lateralMetres()), "exact profile");
        check(s.sourceEvidence().contains("hypothetical/uncalibrated") && s.sourceEvidence().contains(p.profileFingerprint())
                && s.sourceEvidence().contains(p.sourceIdentity()), "bound evidence");
        check(s.profile().iceSurfaceMetres() == c.iceSurfaceMetres() && s.profile().beta() == c.beta()
                && s.profile().verticalLayers() == c.verticalLayers() && s.profile().lockSideWalls() == c.lockSideWalls()
                && s.flowPlan().glenA() == c.glenA() && s.flowPlan().forcingNewtonsPerCubicMetre() == c.forcingNewtonsPerCubicMetre(), "no inference");
        var realSource = S2InheritedAxisOccupancyTest.pinnedSeeded();
        var realSection = realSource.sections().getFirst();
        double realLevel = 77.78010446459373;
        var realConfig = config(realLevel,10000,20_000_000,16,"TEST-ONLY explicit hypothetical off-axis flow");
        check(realSection.centre().y() == 199.33968567428587 && realLevel < realSection.centre().y(),
                "pinned seeded ice does not cover selected axis");
        failed(run(realSource,realSection.stationIndex(),realConfig,()->false),REJECTED);
        // Retain the seeded diagonal-solver regression through the generic section diagnostic only.
        s = S2GlacialSectionScenario.evaluate(realSection.profile().toMeshProfile(realLevel,false,1e11,
                "TEST-ONLY hypothetical uncalibrated off-axis seeded section",1),realConfig.glenA(),
                realConfig.forcingNewtonsPerCubicMetre(),realConfig.maxSweeps(),realConfig.maxVisits(),
                realConfig.tolerance(),realConfig.erosion(),realConfig.flowEvidence(),()->false);
        check(s.status() == COMPLETE,"pinned off-axis lower-level diagnostic: " + s.status());
        check(s.profile().bedMetres().equals(realSection.profile().bedMetres())
                && s.profile().lateralMetres().equals(realSection.profile().lateralMetres()), "exact off-axis seeded profile");
        check(s.flow().relativeLocalResidual() <= realConfig.tolerance()
                && s.flow().relativeForceImbalance() <= realConfig.tolerance(), "real-section solver residuals");
        check(s.flow().speedMetresPerSecond().stream().allMatch(v -> Double.isFinite(v) && v >= 0), "finite real-section speeds");
        var plan = s.flowPlan();
        double area = 0;
        for (var triangle : plan.triangles()) {
            var va = plan.vertices().get(triangle.a());
            var vb = plan.vertices().get(triangle.b());
            var vc = plan.vertices().get(triangle.c());
            area += Math.abs((vb.yMetres() - va.yMetres()) * (vc.zMetres() - va.zMetres())
                    - (vc.yMetres() - va.yMetres()) * (vb.zMetres() - va.zMetres())) / 2;
        }
        double driving = realConfig.forcingNewtonsPerCubicMetre() * area;
        double sliding = 0;
        for (var edge : plan.bedEdges()) {
            var va = plan.vertices().get(edge.a());
            var vb = plan.vertices().get(edge.b());
            double length = Math.hypot(vb.yMetres() - va.yMetres(), vb.zMetres() - va.zMetres());
            sliding += edge.betaPascalSecondsPerMetre() * length
                    * (s.flow().speedMetresPerSecond().get(edge.a())
                    + s.flow().speedMetresPerSecond().get(edge.b())) / 2;
        }
        check(Double.isFinite(driving) && driving > 0, "independent positive driving force");
        check(Math.abs(s.flow().drivingNewtonsPerMetre() - driving) <= realConfig.tolerance() * driving,
                "independent triangle-area driving force");
        check(Math.abs(s.flow().slidingResistanceNewtonsPerMetre() - sliding) <= realConfig.tolerance() * driving,
                "independent actual-edge sliding resistance");
        check(plan.vertices().stream().noneMatch(S2IceSectionFlow.Vertex::locked), "real fixture has no locked resistance");
        check(s.flow().lockedResistanceNewtonsPerMetre() == 0, "unlocked fixture reports zero locked resistance");
        check(Math.abs(driving - sliding - s.flow().lockedResistanceNewtonsPerMetre()) <= realConfig.tolerance() * driving,
                "independent real-section total force balance");
        var b = s.ledger().solidBalance();
        near(b.initialCubicMetres(), b.remainingCubicMetres() + b.detachedCubicMetres());
        near(b.detachedCubicMetres(), b.depositedCubicMetres() + b.exportedCubicMetres());
        check(b.detachedCubicMetres() > 0, "positive erosion");
        for (var e : s.ledger().edges()) check(e.detachedCubicMetres() <= e.initialCubicMetres(), "stock cap");
        failed(run(source, Integer.MAX_VALUE, c, () -> false), REJECTED);
        failed(run(null, 0, c, () -> false), REJECTED);
        failed(run(source, section.stationIndex(), null, () -> false), REJECTED);
        var duplicate = new S2InheritedAxisSections.Result(source.status(), source.sourceIdentity(), source.networkFingerprint(),
                source.axisFingerprint(), source.axisId(), 2, List.of(section, section), source.fingerprint());
        failed(run(duplicate, section.stationIndex(), c, () -> false), REJECTED);
        var incomplete = new S2InheritedAxisSections.Result(S2InheritedAxisSections.Status.WORK_BUDGET, source.sourceIdentity(),
                source.networkFingerprint(), source.axisFingerprint(), source.axisId(), 2, source.sections(), source.fingerprint());
        failed(run(incomplete, section.stationIndex(), c, () -> false), REJECTED);
        failed(S2InheritedAxisGlacialScenario.evaluate(source, "wrong", section.stationIndex(), c, () -> false), REJECTED);
        failed(run(source, section.stationIndex(), config(f.level(), 10000, 20_000_000, f.bedEdges(), " "), () -> false), REJECTED);
        failed(run(source, section.stationIndex(), config(-1e6, 10000, 20_000_000, f.bedEdges(), "TEST-ONLY hypothetical flow"), () -> false), REJECTED);
        failed(run(source, section.stationIndex(), config(f.level(), 10000, 20_000_000, f.bedEdges()-1, "TEST-ONLY hypothetical flow"), () -> false), REJECTED);
        failed(run(source, section.stationIndex(), config(f.level(), 10000, 1, f.bedEdges(), "TEST-ONLY hypothetical flow"), () -> false), WORK_BUDGET);
        failed(run(source, section.stationIndex(), config(f.level(), 1, 20_000_000, f.bedEdges(), "TEST-ONLY hypothetical flow"), () -> false), SWEEP_BUDGET);
        failed(run(source, section.stationIndex(), c, () -> true), CANCELLED);
        int[] polls = {0}; run(source, section.stationIndex(), c, () -> { polls[0]++; return false; });
        int[] late = {0}; failed(run(source, section.stationIndex(), c, () -> ++late[0] == polls[0]), CANCELLED);
        Thread.currentThread().interrupt();
        try { failed(run(source, section.stationIndex(), c, () -> false), CANCELLED); check(Thread.currentThread().isInterrupted(), "interrupt retained"); }
        finally { Thread.interrupted(); }
        System.out.println("S2InheritedAxisGlacialScenarioTest checks=" + checks
                + "; TEST-only synthetic adapter positive; lower-level off-axis seed=73 observation=(100,100) axis="
                + realSection.axisId() + " station=" + realSection.stationIndex()
                + " centre=" + realSection.centre() + " iceLevel=" + realLevel
                + " nodes=" + plan.vertices().size() + " triangles=" + plan.triangles().size()
                + " sweeps=" + s.flow().sweeps() + " localResidual=" + s.flow().relativeLocalResidual()
                + " totalResidual=" + s.flow().relativeForceImbalance()
                + " maxSpeed=" + s.flow().speedMetresPerSecond().stream().mapToDouble(Double::doubleValue).max().orElseThrow()
                + " ledgerTotals=" + b
                + "; TEST-ONLY hypothetical ice/forcing");
    }
    private static S2InheritedAxisGlacialScenario.Config config(double level,int sweeps,long visits,int count,String evidence) {
        var stock = new S2IceErosionLedger.Inputs(Collections.nCopies(count,10.),1e12,2,.25,.75,"TEST-ONLY hypothetical stock and partition");
        return new S2InheritedAxisGlacialScenario.Config(level,false,1e11,1,1e-24,1,sweeps,visits,1e-5,stock,evidence);
    }
    private static S2InheritedAxisGlacialScenario.Result run(S2InheritedAxisSections.Result r,int station,
            S2InheritedAxisGlacialScenario.Config c,BooleanSupplier stop) {
        return S2InheritedAxisGlacialScenario.evaluate(r,r==null?"missing":r.axisId(),station,c,stop);
    }
    private static void failed(S2InheritedAxisGlacialScenario.Result r,S2GlacialSectionScenario.Status status) {
        check(r.status()==status,"expected "+status+", got "+r.status()); check(r.scenario()==null&&r.fingerprint()==null,"atomic failure");
    }
    private static void near(double a,double b) { check(Math.abs(a-b)<=1e-10*Math.max(1,Math.abs(a)),"closure"); }
    private static void check(boolean value,String message) { checks++; if(!value)throw new AssertionError(message); }
}
