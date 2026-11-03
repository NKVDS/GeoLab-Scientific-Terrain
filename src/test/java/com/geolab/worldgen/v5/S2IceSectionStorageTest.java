package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public final class S2IceSectionStorageTest {
    private static int checks;
    private static final List<Double> X = List.of(-10., 0., 10.);
    private static final List<Double> BED = List.of(10., 0., 10.);

    public static void main(String[] args) {
        analyticalSections();
        topologyAndCapacity();
        identityAndCancellation();
        contracts();
        declaredHistoryPrism();
        sampledUnclosedBed();
        System.out.println("S2IceSectionStorageTest checks=" + checks);
    }

    private static void analyticalSections() {
        var v = input(X, BED, 1, 20, 500);
        var result = solve(v);
        geometry(result, 5, 25, -5, 5, 500);
        meshArea(v, result);
        var trapezoid = input(List.of(-10., -5., 5., 10.), List.of(5., 0., 0., 5.), 1, 10, 240);
        var t = solve(trapezoid);
        geometry(t, 2, 24, -7, 7, 240);
        meshArea(trapezoid, t);
        var translated = input(List.of(90., 100., 110.), List.of(110., 100., 110.), 1, 20, 500);
        var moved = solve(translated);
        geometry(moved, 105, 25, 95, 105, 500);
        check(!result.fingerprint().equals(moved.fingerprint()), "fingerprint retains absolute coordinates");
    }

    private static void topologyAndCapacity() {
        geometry(solve(input(X, BED, 1, 20, 2000)), 10, 100, -10, 10, 2000);
        failure(solve(input(X, BED, 1, 20, Math.nextUp(2000.))),
                S2IceSectionStorage.Status.UNSUPPORTED_RANGE, "stock above bank capacity");
        failure(solve(input(X, BED, 1, 20, 0)), S2IceSectionStorage.Status.EMPTY, "zero stock");
        var pockets = List.of(2., 0., 2., 0., 2.);
        var x = List.of(-2., -1., 0., 1., 2.);
        failure(solve(input(x, pockets, 1, 1, 1)), S2IceSectionStorage.Status.UNSUPPORTED_RANGE,
                "disconnected pockets cannot claim a single section");
        failure(solve(input(x, pockets, 2, 1, 1)), S2IceSectionStorage.Status.UNSUPPORTED_RANGE,
                "selected axis remains dry");
    }

    private static void identityAndCancellation() {
        var in = input(X, BED, 1, 20, 500);
        var expected = solve(in);
        check(expected.fingerprint().matches("[a-f0-9]{64}"), "SHA-256 fingerprint");
        check(expected.equals(S2IceSectionStorage.solve(in, 128, () -> false)),
                "sufficient iteration budgets do not change geometry or identity");
        var polls = new AtomicInteger();
        failure(S2IceSectionStorage.solve(in, 64, () -> polls.incrementAndGet() == 10),
                S2IceSectionStorage.Status.CANCELLED, "mid-iteration cancellation is atomic");
        check(polls.get() == 10 && expected.equals(solve(in)), "cancelled call leaves clean deterministic retry");
        failure(S2IceSectionStorage.solve(in, 1, () -> false),
                S2IceSectionStorage.Status.ITERATION_BUDGET, "insufficient iterations");
        Thread.currentThread().interrupt();
        try {
            failure(solve(in), S2IceSectionStorage.Status.CANCELLED, "thread interruption");
        } finally {
            Thread.interrupted();
        }
    }

    private static void contracts() {
        var malformed = List.of(
                input(List.of(-10., 0.), List.of(10., 0.), 1, 20, 500),
                input(X, List.of(10., 0.), 1, 20, 500),
                input(List.of(-10., -10., 10.), BED, 1, 20, 500),
                input(List.of(10., 0., -10.), BED, 1, 20, 500),
                input(List.of(-10., Double.NaN, 10.), BED, 1, 20, 500),
                input(X, List.of(10., Double.POSITIVE_INFINITY, 10.), 1, 20, 500),
                input(X, BED, 0, 20, 500), input(X, BED, 3, 20, 500),
                input(X, BED, 1, 0, 500), input(X, BED, 1, Double.NaN, 500),
                input(X, BED, 1, 20, -1), input(X, BED, 1, 20, Double.POSITIVE_INFINITY),
                new S2IceSectionStorage.Input(" ", "prism", X, BED, 1, 20, 500, "evidence"),
                new S2IceSectionStorage.Input("source", null, X, BED, 1, 20, 500, "evidence"),
                new S2IceSectionStorage.Input("source", "prism", X, BED, 1, 20, 500, ""));
        for (var in : malformed) failure(solve(in), S2IceSectionStorage.Status.REJECTED, "malformed input");
        failure(solve(null), S2IceSectionStorage.Status.REJECTED, "null input");
        for (int budget : new int[] {0, -1, 257})
            failure(S2IceSectionStorage.solve(input(X, BED, 1, 20, 500), budget, () -> false),
                    S2IceSectionStorage.Status.REJECTED, "invalid iteration budget");
        failure(S2IceSectionStorage.solve(input(X, BED, 1, 20, 500), 64, null),
                S2IceSectionStorage.Status.REJECTED, "null cancellation supplier");
        failure(solve(input(X, List.of(0., 0., 0.), 1, 20, 1)),
                S2IceSectionStorage.Status.UNSUPPORTED_RANGE, "no bank enclosure");
        failure(solve(input(X, BED, 1, Double.MIN_VALUE, Double.MAX_VALUE)),
                S2IceSectionStorage.Status.REJECTED, "target area overflow");
        var tooMany = new ArrayList<Double>();
        for (int i = 0; i < 256; i++) tooMany.add((double) i);
        failure(solve(input(tooMany, tooMany, 1, 20, 1)),
                S2IceSectionStorage.Status.REJECTED, "sample budget overflow");
        var mutableX = new ArrayList<>(X);
        var mutableBed = new ArrayList<>(BED);
        var copied = input(mutableX, mutableBed, 1, 20, 500);
        mutableX.set(1, 9.); mutableBed.set(1, 9.);
        geometry(solve(copied), 5, 25, -5, 5, 500);
        try { copied.bedMetres().set(1, 1.); throw new AssertionError("mutable bed accessor"); }
        catch (UnsupportedOperationException expected) { checks++; }
        try { copied.lateralMetres().set(1, 1.); throw new AssertionError("mutable lateral accessor"); }
        catch (UnsupportedOperationException expected) { checks++; }
    }

    private static void declaredHistoryPrism() {
        String evidence = "Artificial 100 m2 support and 20 m prismatic reach; caller declares full stock allocation; no spatial ownership inferred";
        var site = new S2SurfaceIceHistory.Site("synthetic-source", "declared-prism", 100, 100, evidence);
        var epoch = new S2SurfaceIceHistory.Epoch("cold", 1, 0, -5, 0, 0, 4, -1, 1, 0, 0, evidence);
        var history = S2SurfaceIceHistory.evaluate(new S2SurfaceIceHistory.Plan(site, 1000, 1000,
                List.of(epoch), 1), () -> false);
        check(history.status() == S2SurfaceIceHistory.Status.COMPLETE, "explicit artificial surface ledger completes");
        double stock = history.steps().getLast().finalIce();
        near(stock, 500, "surface ledger final stock");
        var declared = new S2IceSectionStorage.Input(site.sourceIdentity(), site.supportId(), X, BED,
                1, 20, stock, evidence + "; ledger=" + history.fingerprint());
        geometry(solve(declared), 5, 25, -5, 5, stock);
    }

    private static void sampledUnclosedBed() {
        var sampled = new S2IceSectionProfile(71).sample(new S2IceSectionProfile.Request(10, -10, 1, 0, 2, 1));
        var in = new S2IceSectionStorage.Input(sampled.sourceIdentity(), sampled.fingerprint(),
                sampled.lateralMetres(), sampled.bedMetres(), 2, 20, 1,
                "Existing seed-71 monotonic sample; a declared stock cannot create missing banks");
        failure(solve(in), S2IceSectionStorage.Status.UNSUPPORTED_RANGE, "genuine sampled unclosed bed retains refusal");
    }

    private static S2IceSectionStorage.Input input(List<Double> x, List<Double> bed, int axis,
                                                  double length, double volume) {
        return new S2IceSectionStorage.Input("synthetic-source", "declared-prism", x, bed, axis,
                length, volume, "Artificial piecewise-linear bed extruded over an explicitly declared length");
    }
    private static S2IceSectionStorage.Result solve(S2IceSectionStorage.Input in) {
        return S2IceSectionStorage.solve(in, 64, () -> false);
    }
    private static void geometry(S2IceSectionStorage.Result result, double surface, double area,
                                 double left, double right, double volume) {
        check(result.status() == S2IceSectionStorage.Status.COMPLETE, "complete geometry: " + result.status());
        var g = result.geometry();
        near(g.surfaceMetres(), surface, "surface"); near(g.areaSquareMetres(), area, "area");
        near(g.leftMetres(), left, "left margin"); near(g.rightMetres(), right, "right margin");
        near(g.representedIceCubicMetres(), volume, "represented volume");
        near(g.volumeResidualCubicMetres(), 0, "volume residual");
    }
    private static void meshArea(S2IceSectionStorage.Input in, S2IceSectionStorage.Result result) {
        var mesh = S2IceSectionMesh.build(new S2IceSectionMesh.Profile(in.lateralMetres(), in.bedMetres(),
                result.geometry().surfaceMetres(), true, 1e11, in.evidence(), 3));
        double total = 0;
        for (var t : mesh.triangles()) {
            var a = mesh.vertices().get(t.a()); var b = mesh.vertices().get(t.b()); var c = mesh.vertices().get(t.c());
            double determinant = (b.yMetres() - a.yMetres()) * (c.zMetres() - a.zMetres())
                    - (c.yMetres() - a.yMetres()) * (b.zMetres() - a.zMetres());
            check(determinant > 0 && Double.isFinite(determinant), "positive independent triangle area");
            total += determinant / 2;
        }
        near(total, result.geometry().areaSquareMetres(), "recovered surface mesh area");
    }
    private static void failure(S2IceSectionStorage.Result result, S2IceSectionStorage.Status status, String message) {
        check(result.status() == status && result.geometry() == null && result.fingerprint() == null,
                message + ": " + result.status());
    }
    private static void near(double actual, double expected, String message) {
        check(Double.isFinite(actual) && Math.abs(actual - expected) <= 1e-7 * Math.max(1, Math.abs(expected)),
                message + ": " + actual + " expected " + expected);
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }
}
