package com.geolab.worldgen.v5;

import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/** Analytic field contract checks, not calibration or evidence of natural fractures. */
public final class V5S1InheritedWeakBandTest {
    private static int checks;

    public static void main(String[] args) {
        var request = V5S1SceneRequest.defaultScene(73);
        var band = V5S1InheritedWeakBand.create(request);
        var repeat = V5S1InheritedWeakBand.create(request);
        check(band.support().equals(repeat.support()) && band.fingerprint().equals(repeat.fingerprint()),
                "same request has stable support and identity");
        check(band.request().equals(request), "full request retained immutably");
        check(band.fingerprint().matches("[0-9a-f]{64}"), "SHA-256 identity");
        var s = band.support();
        near(band.streamMultiplierAt(s.centerXMetres(), s.centerZMetres()), 2, 1e-14, "fixed peak");
        near(normalSample(band, .5), 1.5625, 1e-12, "independent half-radius quartic taper");
        check(normalSample(band, .25) > normalSample(band, .5)
                && normalSample(band, .5) > normalSample(band, .75), "smoothly declining interior");
        check(normalSample(band, .999) > 1, "interior remains positive near support edge");
        exact(normalSample(band, 1.01), 1, "outside side wall exactly neutral");
        double capDistance = s.halfLengthMetres() + s.radiusMetres() * 1.01;
        exact(band.streamMultiplierAt(s.centerXMetres() + s.axisX() * capDistance,
                s.centerZMetres() + s.axisZ() * capDistance), 1, "finite rounded cap");
        near(band.streamMultiplierAt(s.centerXMetres() + s.axisX() * (s.halfLengthMetres() + .5 * s.radiusMetres()),
                s.centerZMetres() + s.axisZ() * (s.halfLengthMetres() + .5 * s.radiusMetres())),
                1.5625, 1e-12, "rounded cap shares taper");
        double h = .0001;
        check((normalSample(band, 1 - h) - 1) / h < .001, "zero boundary slope in normalized distance");
        check((2 - normalSample(band, h)) / h < .001, "zero axis slope in normalized distance");
        exact(band.streamMultiplierAt(-1, 128), 1, "outside bounds");
        exact(band.streamMultiplierAt(0, 128), 1, "domain boundary");
        exact(band.streamMultiplierAt(Double.MAX_VALUE, -Double.MAX_VALUE), 1, "finite extreme query is neutral");

        for (long seed : new long[]{Long.MIN_VALUE, -1, 0, 1, 2, 73, Long.MAX_VALUE}) {
            var seeded = V5S1InheritedWeakBand.create(V5S1SceneRequest.defaultScene(seed));
            var seededRepeat = V5S1InheritedWeakBand.create(seeded.request());
            insideBounds(seeded);
            int max = V5S1BlockMapper.extentBlocks(seeded.request().width(), seeded.request().cellSizeMetres());
            for (int z = 0; z <= max; z += 4) for (int x = 0; x <= max; x += 4) {
                double value = seeded.streamMultiplierAt(x, z);
                check(Double.isFinite(value) && value >= 1 && value <= 2, "bounded finite multiplier");
                exact(value, seededRepeat.streamMultiplierAt(x, z),
                        "query has no traversal or random state");
            }
        }
        var otherSeed = V5S1InheritedWeakBand.create(V5S1SceneRequest.defaultScene(74));
        check(!band.support().equals(otherSeed.support()) && !band.fingerprint().equals(otherSeed.fingerprint()),
                "seed changes support and identity");
        var otherRain = new V5S1SceneRequest(request.seed(), request.width(), request.depth(),
                request.cellSizeMetres(), request.baseElevationMetres(), .7, request.durationYears(),
                request.outletX(), request.outletZ());
        var rebound = V5S1InheritedWeakBand.create(otherRain);
        check(band.support().equals(rebound.support()) && !band.fingerprint().equals(rebound.fingerprint()),
                "nongeometric request change remains identity-bound");
        var shifted = V5S1InheritedWeakBand.create(request, new V5S1InheritedWeakBand.Bounds(-80, 20, 176, 276));
        insideBounds(shifted);
        check(!shifted.fingerprint().equals(band.fingerprint()), "bounds bound into identity");
        var narrow = V5S1InheritedWeakBand.create(request,
                new V5S1InheritedWeakBand.Bounds(999_999_999, -1_000_000_000, 1_000_000_000, -999_999_999));
        insideBounds(narrow);
        exact(narrow.streamMultiplierAt(narrow.support().centerXMetres(), narrow.support().centerZMetres()),
                2, "smallest domain at maximum admitted coordinate");
        rejects(() -> new V5S1InheritedWeakBand.Bounds(0, 0, Double.MAX_VALUE, 1), "overflow scale");
        rejects(() -> new V5S1InheritedWeakBand.Bounds(Double.NaN, 0, 1, 1), "NaN bound");
        rejects(() -> new V5S1InheritedWeakBand.Bounds(0, 0, Double.POSITIVE_INFINITY, 1), "infinite bound");
        rejects(() -> new V5S1InheritedWeakBand.Bounds(1, 0, 0, 1), "reversed bound");
        rejects(() -> new V5S1InheritedWeakBand.Bounds(0, 0, .5, 1), "submetre bound");
        rejects(() -> V5S1InheritedWeakBand.create(null), "missing request");
        rejects(() -> V5S1InheritedWeakBand.create(request, null), "missing bounds");
        rejects(() -> band.streamMultiplierAt(Double.NaN, 0), "NaN query");
        rejects(() -> band.streamMultiplierAt(0, Double.NEGATIVE_INFINITY), "infinite query");
        var instanceMethods = Arrays.stream(V5S1InheritedWeakBand.class.getDeclaredMethods())
                .filter(m -> Modifier.isPublic(m.getModifiers()) && !Modifier.isStatic(m.getModifiers()))
                .map(m -> m.getName()).collect(Collectors.toSet());
        check(instanceMethods.equals(Set.of("request", "bounds", "support", "fingerprint", "streamMultiplierAt")),
                "public API exposes stream proxy and immutable identity; cohesion query remains package-private");
        check(Modifier.isFinal(V5S1InheritedWeakBand.class.getModifiers())
                && Arrays.stream(V5S1InheritedWeakBand.class.getDeclaredFields())
                .allMatch(f -> Modifier.isFinal(f.getModifiers())), "immutable field implementation");
        check(V5S1InheritedWeakBand.EVIDENCE.contains("engineering-only")
                && V5S1InheritedWeakBand.EVIDENCE.contains("no-actual-fracture-proof")
                && V5S1InheritedWeakBand.EVIDENCE.contains("K-sensitivity-not-calibrated")
                && V5S1InheritedWeakBand.EVIDENCE.contains("cohesion-sensitivity-not-calibrated"), "explicit evidence limits");
        System.out.println("V5_S1_INHERITED_WEAK_BAND_OK checks=" + checks + " fingerprint=" + band.fingerprint()
                + " calibrated=false actual_fractures_proven=false");
    }

    private static double normalSample(V5S1InheritedWeakBand band, double radiusFraction) {
        var s = band.support();
        double distance = s.radiusMetres() * radiusFraction;
        return band.streamMultiplierAt(s.centerXMetres() - s.axisZ() * distance,
                s.centerZMetres() + s.axisX() * distance);
    }

    private static void insideBounds(V5S1InheritedWeakBand band) {
        var s = band.support(); var b = band.bounds();
        double extentX = Math.abs(s.axisX()) * s.halfLengthMetres() + s.radiusMetres();
        double extentZ = Math.abs(s.axisZ()) * s.halfLengthMetres() + s.radiusMetres();
        check(s.centerXMetres() - extentX > b.minXMetres() && s.centerXMetres() + extentX < b.maxXMetres()
                && s.centerZMetres() - extentZ > b.minZMetres() && s.centerZMetres() + extentZ < b.maxZMetres(),
                "entire closed capsule lies strictly inside bounds");
    }

    private static void exact(double actual, double expected, String label) {
        check(Double.doubleToLongBits(actual) == Double.doubleToLongBits(expected), label);
    }
    private static void near(double actual, double expected, double tolerance, String label) {
        check(Math.abs(actual - expected) <= tolerance, label + ": " + actual + " != " + expected);
    }
    private static void check(boolean value, String label) { checks++; if (!value) throw new AssertionError(label); }
    private static void rejects(Runnable action, String label) {
        checks++;
        try { action.run(); } catch (IllegalArgumentException | NullPointerException expected) { return; }
        throw new AssertionError("Expected rejection: " + label);
    }
}
