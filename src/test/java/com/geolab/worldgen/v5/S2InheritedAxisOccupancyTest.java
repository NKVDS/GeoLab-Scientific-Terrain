package com.geolab.worldgen.v5;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import static com.geolab.worldgen.v5.S2GlacialSectionScenario.Status.*;

/** Position-gate tests; synthetic consistency records are not geological authentication. */
public final class S2InheritedAxisOccupancyTest {
    private static int checks;
    public static void main(String[] args) {
        var source = synthetic();
        var section = source.sections().getFirst();
        var config = config(5);
        var result = S2InheritedAxisGlacialScenario.evaluate(source, source.axisId(), 0, config, () -> false);
        check(result.status() == COMPLETE, "TEST-only synthetic centred V: " + result.status());
        var scenario = result.scenario();
        check(scenario.profile().bedMetres().equals(section.profile().bedMetres())
                && scenario.profile().lateralMetres().equals(section.profile().lateralMetres())
                && scenario.profile().iceSurfaceMetres() == config.iceSurfaceMetres()
                && scenario.profile().beta() == config.beta()
                && scenario.profile().verticalLayers() == config.verticalLayers()
                && scenario.profile().lockSideWalls() == config.lockSideWalls()
                && scenario.flowPlan().glenA() == config.glenA()
                && scenario.flowPlan().forcingNewtonsPerCubicMetre() == config.forcingNewtonsPerCubicMetre(),
                "unchanged explicit synthetic geometry and flow inputs");
        var offAxis = new S2IceSectionProfile((x,z) -> Math.abs(z + 10),source.sourceIdentity())
                .sample(new S2IceSectionProfile.Request(0,0,1,0,20,10));
        var outside = new S2InheritedAxisSections.Section(section.axisId(),0,
                new S2InheritedValleyAxis.Point3(0,10,0),1,0,offAxis);
        // This shifted synthetic V has valid ice elsewhere, with the selected centre above it.
        rejected(withSections(source,List.of(outside)),config);
        rejected(source, config(section.centre().y()));
        var centre = section.centre();
        var mismatch = new S2InheritedAxisSections.Section(section.axisId(), section.stationIndex(),
                new S2InheritedValleyAxis.Point3(centre.x(), centre.y() + 1, centre.z()),
                section.tangentGridX(), section.tangentGridZ(), section.profile());
        var changed = withSections(source, List.of(mismatch));
        check(!changed.fingerprint().equals(source.fingerprint()), "centre mismatch has recomputed sections hash");
        rejected(changed, config);
        var real = pinnedSeeded();
        var realSection = real.sections().getFirst();
        check(realSection.centre().y() == 199.33968567428587
                && realSection.profile().bedMetres().get(32) == realSection.centre().y(), "pinned seeded axis height");
        check(77.78010446459373 < realSection.centre().y(), "pinned ice is off axis");
        // No numerical solve of this off-axis seeded section belongs in this gate suite.
        rejected(real, config(77.78010446459373,16));
        System.out.println("S2InheritedAxisOccupancyTest checks=" + checks
                + "; TEST-only synthetic positive; seed=73 observation=(100,100) axis=root:400,400 station=4 negative only");
    }
    static S2InheritedAxisSections.Result synthetic() {
        String identity = "TEST-only synthetic V; consistency-only, not geological authentication";
        var profile = new S2IceSectionProfile((x,z) -> Math.abs(z), identity)
                .sample(new S2IceSectionProfile.Request(0,0,1,0,10,10));
        var section = new S2InheritedAxisSections.Section("TEST-only-synthetic-axis",0,
                new S2InheritedValleyAxis.Point3(0,0,0),1,0,profile);
        var source = new S2InheritedAxisSections.Result(S2InheritedAxisSections.Status.COMPLETE, identity,
                "TEST-only-network", "TEST-only-axis", section.axisId(),2,List.of(section),"pending");
        return withSections(source, source.sections());
    }
    static S2InheritedAxisSections.Result pinnedSeeded() {
        var network = S2DrainageSurvey.seededInherited(73).upstreamOf(new S2DrainageSurvey.Point(100,100),
                new S2DrainageSurvey.Limits(8192,2048), () -> false);
        var source = S2InheritedAxisSections.sample(network,73,"root:400,400",List.of(4),512,16,2,2_000_000,()->false);
        if (source.status() != S2InheritedAxisSections.Status.COMPLETE)
            throw new AssertionError("Pinned seeded section unavailable: " + source.status());
        return source;
    }
    static S2InheritedAxisSections.Result withSections(S2InheritedAxisSections.Result source,
                                                       List<S2InheritedAxisSections.Section> sections) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            for (String value : List.of(S2InheritedAxisSections.VERSION,source.sourceIdentity(),
                    source.networkFingerprint(),source.axisFingerprint(),source.axisId(),
                    "radius=" + source.tangentRadiusNodes())) hash(digest,value);
            for (var section : sections) {
                hash(digest,section.axisId()); hash(digest,Integer.toString(section.stationIndex()));
                hash(digest,section.centre().toString()); hash(digest,section.profile().coordinates().toString());
                hash(digest,section.profile().fingerprint());
            }
            return new S2InheritedAxisSections.Result(source.status(),source.sourceIdentity(),source.networkFingerprint(),
                    source.axisFingerprint(),source.axisId(),source.tangentRadiusNodes(),sections,
                    HexFormat.of().formatHex(digest.digest()));
        } catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    private static void hash(MessageDigest digest,String value) {
        byte[] bytes=value.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(4).putInt(bytes.length).array()); digest.update(bytes);
    }
    private static S2InheritedAxisGlacialScenario.Config config(double level) {
        return config(level,2);
    }
    private static S2InheritedAxisGlacialScenario.Config config(double level,int edges) {
        var stock = new S2IceErosionLedger.Inputs(Collections.nCopies(edges,10.),1e12,2,.25,.75,
                "TEST-only hypothetical stock and partition");
        return new S2InheritedAxisGlacialScenario.Config(level,false,1e11,1,1e-24,1,10000,20_000_000,1e-5,
                stock,"TEST-only explicit hypothetical flow");
    }
    private static void rejected(S2InheritedAxisSections.Result source,S2InheritedAxisGlacialScenario.Config config) {
        var result=S2InheritedAxisGlacialScenario.evaluate(source,source.axisId(),source.sections().getFirst().stationIndex(),config,()->false);
        check(result.status()==REJECTED,"expected REJECTED, got " + result.status());
        check(result.scenario()==null && result.fingerprint()==null,"atomic rejection");
    }
    private static void check(boolean value,String message) { checks++; if(!value)throw new AssertionError(message); }
}
