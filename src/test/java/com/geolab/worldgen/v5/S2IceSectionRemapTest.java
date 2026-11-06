package com.geolab.worldgen.v5;

import java.util.List;

public final class S2IceSectionRemapTest {
    private static int checks;
    public static void main(String[] args) {
        var x = List.of(-10., 0., 10.);
        var bed = List.of(10., 0., 10.);
        var initial = new S2IceSectionMesh.Profile(x, bed, 5, false, 1e8, "synthetic V", 2);
        var same = S2IceSectionRemap.remap(initial, x, bed, 1, 128, () -> false);
        check(same.status() == S2IceSectionRemap.Status.COMPLETE, "identity closure");
        near(same.completed().profile().iceSurfaceMetres(), 5);
        var deeper = S2IceSectionRemap.remap(initial, x, List.of(10., -2., 10.), 1, 128, () -> false);
        check(deeper.status() == S2IceSectionRemap.Status.COMPLETE, "lowered bed closure");
        // Independent triangular area: A = (surface + 2)^2 / 1.2 = 25.
        near(deeper.completed().profile().iceSurfaceMetres(), Math.sqrt(30) - 2);
        near(deeper.completed().initialIceCubicMetres(), 25);
        near(deeper.completed().finalIceCubicMetres(), 25);
        check(deeper.completed().profile().evidence().equals(initial.evidence()), "source retained");
        check(deeper.equals(S2IceSectionRemap.remap(initial, x, List.of(10., -2., 10.), 1, 128, () -> false)), "repeatable");
        var inserted = S2IceSectionRemap.remap(initial, List.of(-10., -5., 0., 5., 10.),
                List.of(10., 5., -2., 5., 10.), 2, 128, () -> false);
        check(inserted.status() == S2IceSectionRemap.Status.COMPLETE, "contact insertion supported");
        near(inserted.completed().finalIceCubicMetres(), 25);
        failed(S2IceSectionRemap.remap(initial, x, bed, 1, 1, () -> false), S2IceSectionRemap.Status.ITERATION_BUDGET);
        failed(S2IceSectionRemap.remap(initial, x, List.of(1., 0., 1.), 1, 128, () -> false), S2IceSectionRemap.Status.UNSUPPORTED_RANGE);
        failed(S2IceSectionRemap.remap(initial, List.of(-10., -5., 0., 5., 10.),
                List.of(10., 0., 10., 0., 10.), 1, 128, () -> false), S2IceSectionRemap.Status.UNSUPPORTED_RANGE);
        failed(S2IceSectionRemap.remap(initial, List.of(-11., 0., 10.), bed, 1, 128, () -> false), S2IceSectionRemap.Status.REJECTED);
        failed(S2IceSectionRemap.remap(initial, x, bed, 0, 128, () -> false), S2IceSectionRemap.Status.REJECTED);
        failed(S2IceSectionRemap.remap(initial, x, bed, 1, 128, () -> true), S2IceSectionRemap.Status.CANCELLED);
        int[] polls = {0};
        failed(S2IceSectionRemap.remap(initial, x, bed, 1, 128, () -> ++polls[0] == 9), S2IceSectionRemap.Status.CANCELLED);
        check(same.equals(S2IceSectionRemap.remap(initial, x, bed, 1, 128, () -> false)), "clean retry");
        System.out.println("S2IceSectionRemapTest checks=" + checks);
    }
    private static void failed(S2IceSectionRemap.Result result, S2IceSectionRemap.Status status) {
        check(result.status() == status && result.completed() == null, "atomic " + status + ": " + result.status());
    }
    private static void near(double a, double b) { check(Math.abs(a-b) <= 2e-9 * Math.abs(b), "analytic volume/level " + a + " vs " + b); }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); checks++; }
}
