package com.geolab.worldgen.v5;

import java.util.*;
import java.util.function.BooleanSupplier;
import static com.geolab.worldgen.v5.S2GlacialSectionScenario.Status.*;

public final class S2InheritedAxisGlacialScenarioTest {
    private static int checks;
    private record Fixture(S2InheritedAxisSections.Result source, double level, int bedEdges) {}
    public static void main(String[] args) {
        var f = fixture(); var actual = f.source(); var observed = actual.sections().getFirst();
        var actualConfig = config(f.level(), 10000, 20_000_000, f.bedEdges(), "TEST-ONLY explicit hypothetical flow");
        var unsupported = run(actual, observed.stationIndex(), actualConfig, () -> false);
        check(unsupported.status() != COMPLETE, "unsupported real geometry was promoted to a complete scenario");
        check(unsupported.scenario() == null && unsupported.fingerprint() == null, "real unsupported geometry leaked partial result");

        var source = syntheticSectionResult(actual, observed);
        var section = source.sections().getFirst();
        double syntheticLevel = section.centre().y() + 50;
        var c = config(syntheticLevel, 10000, 20_000_000, 2, "TEST-ONLY synthetic flow and ice hypothesis");
        var r = run(source, section.stationIndex(), c, () -> false);
        check(r.status() == COMPLETE, "synthetic adapter fixture: " + r.status());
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
        failed(run(source, section.stationIndex(), config(syntheticLevel, 10000, 20_000_000, 2, " "), () -> false), REJECTED);
        failed(run(source, section.stationIndex(), config(-1e6, 10000, 20_000_000, 2, "TEST-ONLY hypothetical flow"), () -> false), REJECTED);
        failed(run(source, section.stationIndex(), config(syntheticLevel, 10000, 20_000_000, 1, "TEST-ONLY hypothetical flow"), () -> false), REJECTED);
        failed(run(source, section.stationIndex(), config(syntheticLevel, 10000, 1, 2, "TEST-ONLY hypothetical flow"), () -> false), WORK_BUDGET);
        failed(run(source, section.stationIndex(), config(syntheticLevel, 1, 20_000_000, 2, "TEST-ONLY hypothetical flow"), () -> false), SWEEP_BUDGET);
        failed(run(source, section.stationIndex(), c, () -> true), CANCELLED);
        int[] polls = {0}; run(source, section.stationIndex(), c, () -> { polls[0]++; return false; });
        int[] late = {0}; failed(run(source, section.stationIndex(), c, () -> ++late[0] == polls[0]), CANCELLED);
        Thread.currentThread().interrupt();
        try { failed(run(source, section.stationIndex(), c, () -> false), CANCELLED); check(Thread.currentThread().isInterrupted(), "interrupt retained"); }
        finally { Thread.interrupted(); }
        System.out.println("S2InheritedAxisGlacialScenarioTest checks=" + checks
                + "; real inherited geometry rejected atomically as " + unsupported.status()
                + "; success path uses TEST-ONLY synthetic section/forcing");
    }
    /** Bounded test-only fixture search; never used by the production adapter. */
    private static Fixture fixture() {
        int attempts = 0;
        for (int z=100; z<=180; z+=20) for (int x=100; x<=180; x+=20) try {
            var n = S2DrainageSurvey.seededInherited(73).upstreamOf(new S2DrainageSurvey.Point(x,z), new S2DrainageSurvey.Limits(8192,2048), () -> false);
            var axes = S2InheritedValleyAxis.compile(n, 2_000_000, () -> false);
            if (axes.status() != S2InheritedValleyAxis.Status.COMPLETE) continue;
            for (var a : axes.axes()) {
                if (a.headToTerminal().size() < 2) continue;
                for (int i=0; i<a.headToTerminal().size(); i++) {
                    if (++attempts > 128) throw new AssertionError("Test-only real-section search reached 128-section cap");
                    var r = S2InheritedAxisSections.sample(n,73,a.id(),List.of(i),512,16,2,2_000_000,()->false);
                    if (r.status() != S2InheritedAxisSections.Status.COMPLETE) continue;
                    var sampled = r.sections().getFirst().profile();
                    var bed = sampled.bedMetres();
                    double minimum = Collections.min(bed);
                    double lowerBank = Math.min(bed.getFirst(), bed.getLast());
                    // TEST-ONLY hypothetical ice levels, never a production ice-inference policy.
                    for (double fraction : new double[] {.5, .75, .25}) {
                        double level = minimum + fraction * (lowerBank-minimum);
                        if (!(bed.getFirst() > level && bed.getLast() > level)) continue;
                        int first = -1, last = -1, wet = 0;
                        for (int j=0; j<bed.size(); j++) if (bed.get(j) < level) {
                            if (first < 0) first = j;
                            last = j; wet++;
                        }
                        if (wet < 2 || wet != last-first+1) continue;
                        var profile = sampled.toMeshProfile(level,false,1e11,
                                "TEST-ONLY hypothetical uncalibrated real inherited section",1);
                        int edges = S2IceSectionMesh.build(profile).bedEdges().size();
                        return new Fixture(r,level,edges);
                    }
                }
            }
        } catch (S2DrainageSurvey.Incomplete expected) { /* Next bounded real observation. */ }
        throw new AssertionError("No eligible real inherited fixture; production checks unchanged");
    }
    private static S2InheritedAxisGlacialScenario.Config config(double level,int sweeps,long visits,int count,String evidence) {
        var stock = new S2IceErosionLedger.Inputs(Collections.nCopies(count,10.),1e12,2,.25,.75,"TEST-ONLY hypothetical stock and partition");
        return new S2InheritedAxisGlacialScenario.Config(level,false,1e11,1,1e-24,1,sweeps,visits,1e-5,stock,evidence);
    }
    /** A synthetic V section exercises the adapter only; its inherited-looking identifiers do not authenticate geology. */
    private static S2InheritedAxisSections.Result syntheticSectionResult(S2InheritedAxisSections.Result source,
            S2InheritedAxisSections.Section original) {
        var request = new S2IceSectionProfile.Request(original.centre().x(), original.centre().z(),
                original.tangentGridX(), original.tangentGridZ(), 100, 100);
        var lateral = List.of(-100., 0., 100.);
        var bed = List.of(original.centre().y() + 100, original.centre().y(), original.centre().y() + 100);
        var profile = new S2IceSectionProfile.SampledSection(request, source.sourceIdentity(), lateral, bed,
                profileFingerprint(request, source.sourceIdentity(), lateral, bed));
        var section = new S2InheritedAxisSections.Section(original.axisId(), original.stationIndex(),
                original.centre(), original.tangentGridX(), original.tangentGridZ(), profile);
        var sections = List.of(section);
        return new S2InheritedAxisSections.Result(source.status(), source.sourceIdentity(), source.networkFingerprint(),
                source.axisFingerprint(), source.axisId(), source.tangentRadiusNodes(), sections,
                sectionsFingerprint(source, sections));
    }
    private static String profileFingerprint(S2IceSectionProfile.Request request, String identity,
            List<Double> lateral, List<Double> bed) {
        try {
            var digest = java.security.MessageDigest.getInstance("SHA-256");
            digest.update((S2IceSectionProfile.VERSION + "\n" + identity + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            digest.update(java.nio.ByteBuffer.allocate(40).putDouble(request.centreX()).putDouble(request.centreZ())
                    .putInt(request.flowX()).putInt(request.flowZ()).putDouble(request.halfWidthMetres())
                    .putDouble(request.spacingMetres()).array());
            for (int i = 0; i < lateral.size(); i++) digest.update(java.nio.ByteBuffer.allocate(16)
                    .putDouble(lateral.get(i)).putDouble(bed.get(i)).array());
            return java.util.HexFormat.of().formatHex(digest.digest());
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    private static String sectionsFingerprint(S2InheritedAxisSections.Result source,
            List<S2InheritedAxisSections.Section> sections) {
        try {
            var digest = java.security.MessageDigest.getInstance("SHA-256");
            for (String value : List.of(S2InheritedAxisSections.VERSION, source.sourceIdentity(),
                    source.networkFingerprint(), source.axisFingerprint(), source.axisId(),
                    "radius=" + source.tangentRadiusNodes())) hash(digest, value);
            for (var section : sections) {
                hash(digest, section.axisId()); hash(digest, Integer.toString(section.stationIndex()));
                hash(digest, section.centre().toString()); hash(digest, section.profile().coordinates().toString());
                hash(digest, section.profile().fingerprint());
            }
            return java.util.HexFormat.of().formatHex(digest.digest());
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    private static void hash(java.security.MessageDigest digest, String value) {
        byte[] bytes = value.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        digest.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.length).array()); digest.update(bytes);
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
