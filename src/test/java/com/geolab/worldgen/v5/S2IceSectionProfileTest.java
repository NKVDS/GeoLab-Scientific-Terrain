package com.geolab.worldgen.v5;

import java.util.List;

public final class S2IceSectionProfileTest {
    private static int checks;
    public static void main(String[] args) {
        var relief = new S2InheritedRelief(71);
        var adapter = new S2IceSectionProfile(relief::elevation, "explicit-test-seed-71");
        var request = new S2IceSectionProfile.Request(10, -10, 1, 0, 2, 1);
        var section = adapter.sample(request);
        check(section.lateralMetres().equals(List.of(-2., -1., 0., 1., 2.)), "ordered transverse offsets");
        for (int i = 0; i < 5; i++)
            check(section.bedMetres().get(i) == relief.elevation(10, -12 + i), "exact unrounded inherited bed");
        check(section.bedMetres().stream().anyMatch(v -> v != StrictMath.rint(v)), "fractional bedrock retained");
        check(section.equals(adapter.sample(request)), "cache-independent deterministic repeat");
        check(section.fingerprint().matches("[a-f0-9]{64}"), "SHA256 fingerprint");
        check(section.coordinates().equals(request) && section.sourceIdentity().equals("explicit-test-seed-71"), "provenance retained");
        var diagonal = adapter.sample(new S2IceSectionProfile.Request(10.25, -10.5, 3, 4, 2, 1));
        for (int i = 0; i < 5; i++) {
            double offset = i - 2, x = 10.25 - .8 * offset, z = -10.5 + .6 * offset;
            check(diagonal.bedMetres().get(i) == relief.elevation(x, z), "continuous bed on normalized perpendicular");
        }
        check(!diagonal.fingerprint().equals(section.fingerprint()), "coordinate fingerprint changes");
        var seeded = new S2IceSectionProfile(Long.MIN_VALUE).sample(request);
        check(seeded.equals(new S2IceSectionProfile(Long.MIN_VALUE).sample(request)), "full seed deterministic identity");
        check(seeded.sourceIdentity().contains(Long.toString(Long.MIN_VALUE))
                && seeded.sourceIdentity().contains(S2InheritedRelief.VERSION)
                && seeded.sourceIdentity().contains("uncalibrated-pre-ice-hypothesis")
                && !seeded.sourceIdentity().contains(S2RockfallHistory.VERSION), "pre-ice and full seed identity");
        var seedRelief = new S2InheritedRelief(Long.MIN_VALUE);
        for (int i = 0; i < 5; i++)
            check(seeded.bedMetres().get(i) == seedRelief.elevation(10, -12 + i), "seed constructor uses inherited relief directly");
        var calls = new java.util.ArrayList<List<Double>>();
        var continuous = new S2IceSectionProfile((x, z) -> {
            calls.add(List.of(x, z)); return x * x + z * z;
        }, "quadratic-continuous-source").sample(diagonal.coordinates());
        check(calls.size() == 5, "one continuous source call per sample");
        for (int i = 0; i < 5; i++) {
            double x = 10.25 - .8 * (i - 2), z = -10.5 + .6 * (i - 2);
            check(calls.get(i).equals(List.of(x, z)) && continuous.bedMetres().get(i) == x*x + z*z,
                    "fractional coordinates passed without interpolation");
        }
        check(!seeded.fingerprint().equals(new S2IceSectionProfile(Long.MAX_VALUE).sample(request).fingerprint()), "seed changes fingerprint");
        check(!section.fingerprint().equals(new S2IceSectionProfile(relief::elevation, "other-source").sample(request).fingerprint()), "identity changes fingerprint");
        var meshInput = section.toMeshProfile(123.25, false, 456.5, "explicit evidence", 3);
        check(meshInput.lateralMetres().equals(section.lateralMetres())
                && meshInput.bedMetres().equals(section.bedMetres()) && meshInput.iceSurfaceMetres() == 123.25
                && !meshInput.lockSideWalls() && meshInput.beta() == 456.5
                && meshInput.evidence().equals("explicit evidence") && meshInput.verticalLayers() == 3,
                "mesh parameters pass through explicitly");
        // A monotonic sampled real bed cannot form a closed section: the mesh must retain its refusal.
        reject(() -> S2IceSectionMesh.build(section.toMeshProfile(1000, true, 1, "supplied surface", 1)));
        reject(() -> section.toMeshProfile(1, true, -1, "evidence", 1));
        reject(() -> new S2IceSectionProfile(relief::elevation, " "));
        reject(() -> new S2IceSectionProfile(relief::elevation, null));
        reject(() -> new S2IceSectionProfile((x, z) -> Double.NaN, "invalid").sample(request));
        reject(() -> new S2IceSectionProfile((x, z) -> Double.POSITIVE_INFINITY, "invalid").sample(request));
        reject(() -> request(0, 0, 0, 0, 2, 1));
        reject(() -> request(Double.NaN, 0, 1, 0, 2, 1));
        reject(() -> request(0, Double.POSITIVE_INFINITY, 1, 0, 2, 1));
        reject(() -> request(30_000_001, 0, 1, 0, 2, 1));
        reject(() -> request(30_000_000, 0, 0, 1, 2, 1));
        reject(() -> request(0, 0, 1, 0, 0, 1));
        reject(() -> request(0, 0, 1, 0, 2, 0));
        reject(() -> request(0, 0, 1, 0, Double.POSITIVE_INFINITY, 1));
        reject(() -> request(0, 0, 1, 0, 2, Double.NaN));
        reject(() -> request(0, 0, 1, 0, 1, 2));
        reject(() -> request(0, 0, 1, 0, 3, 2));
        reject(() -> request(0, 0, 1, 0, 2, 3));
        reject(() -> request(0, 0, 1, 0, 128, 1));
        reject(() -> request(0, 0, 1, 0, Double.MAX_VALUE, Double.MIN_VALUE));
        reject(() -> request(1, 1, 1, 0, Double.MIN_VALUE, Double.MIN_VALUE));
        check(request(0, 0, Integer.MIN_VALUE, Integer.MAX_VALUE, 127, 1).sampleCount() == 255, "max budget and extreme integer direction");
        check(request(30_000_000, 0, 1, 0, 1, 1).sampleCount() == 3, "valid world edge");
        System.out.println("S2IceSectionProfileTest checks=" + checks);
    }
    private static S2IceSectionProfile.Request request(double x, double z, int fx, int fz, double half, double spacing) {
        return new S2IceSectionProfile.Request(x, z, fx, fz, half, spacing);
    }
    private static void reject(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException expected) { checks++; return; }
        throw new AssertionError("Expected rejection");
    }
    private static void check(boolean condition, String message) {
        checks++; if (!condition) throw new AssertionError(message);
    }
}
