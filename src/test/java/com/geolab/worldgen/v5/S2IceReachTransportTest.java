package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** Artificial constant V beds and explicit stocks, not geographic glacier acceptance. */
public final class S2IceReachTransportTest {
    private static int checks;
    public static void main(String[] args) {
        var p = plan(List.of(cell("a", 100, 2500), cell("b", 200, 3200)), 1e6);
        var r = complete(p);
        check(r.faces().get(0).signedTransferCubicMetres() > 0, "higher surface donates");
        check(r.cells().get(0).after().surfaceMetres() < 5 && r.cells().get(1).after().surfaceMetres() > 4,
                "surfaces respond to transport");
        var reverse = complete(plan(List.of(cell("b", 200, 3200), cell("a", 100, 2500)), 1e6));
        near(reverse.faces().get(0).signedTransferCubicMetres(), -r.faces().get(0).signedTransferCubicMetres(),
                1e-12, "orientation reverses signed transfer");
        check(reverse.faces().get(0).donorIndex() == 1, "right donor identified");
        var three = plan(List.of(cell("left", 100, 1600), cell("middle", 100, 2500),
                cell("right", 100, 1600)), 1e6);
        var split = complete(three);
        check(split.faces().get(0).signedTransferCubicMetres() < 0
                && split.faces().get(1).signedTransferCubicMetres() > 0, "middle feeds both faces");
        double combinedRate = split.faces().stream().mapToDouble(f ->
                Math.abs(f.signedDischargeCubicMetresPerSecond())).sum();
        failure(with(three, .26 * 2500 / combinedRate, 200_000_000L),
                S2IceReachTransport.Status.FRACTIONAL_TRANSFER_LIMIT);
        dryAndEqual();
        refusals(p, r);
        var polls = new AtomicInteger();
        atomic(S2IceReachTransport.advance(p, () -> true), S2IceReachTransport.Status.CANCELLED);
        atomic(S2IceReachTransport.advance(p, () -> polls.incrementAndGet() > 100),
                S2IceReachTransport.Status.CANCELLED);
        check(polls.get() > 100, "cancel during active computation");
        check(complete(p).fingerprint().equals(r.fingerprint()), "retry receipt after cancellation");
        immutable(p, r);
        System.out.println("S2IceReachTransportTest checks=" + checks + " receipt=" + r.fingerprint()
                + " transfer=" + r.faces().get(0).signedTransferCubicMetres());
    }
    private static void dryAndEqual() {
        var wetDry = complete(plan(List.of(cell("wet", 100, 2500), cell("dry", 100, 0)), 1e6));
        check(wetDry.cells().get(1).before() == null && wetDry.cells().get(1).after() != null
                && wetDry.faces().get(0).donorIndex() == 0, "dry receiver accepts only wet donor");
        var chain = complete(plan(List.of(cell("wet", 100, 2500), cell("dry", 100, 0),
                cell("also-dry", 100, 0)), 1e6));
        check(chain.faces().get(1).signedTransferCubicMetres() == 0
                && chain.cells().get(2).finalIce() == 0, "empty cell cannot source ice in explicit step");
        var equal = complete(plan(List.of(cell("a", 100, 2500), cell("b", 200, 5000)), 1));
        check(equal.faces().get(0).donorIndex() == -1 && equal.faces().get(0).mesh() == null
                && equal.faces().get(0).flow() == null, "equal heads skip flow despite unequal stocks");
        var empty = complete(plan(List.of(cell("a", 100, 0), cell("b", 100, 0)), 1));
        check(empty.finalTotal() == 0 && empty.faces().get(0).signedTransferCubicMetres() == 0,
                "empty reach creates no source");
    }
    private static void refusals(S2IceReachTransport.Plan p, S2IceReachTransport.Result r) {
        failure(with(p, .26 * 2500 / r.faces().get(0).signedDischargeCubicMetresPerSecond(), 200_000_000L),
                S2IceReachTransport.Status.FRACTIONAL_TRANSFER_LIMIT);
        var close = plan(List.of(cell("a", 100, 2500), cell("b", 100, 2499)), 1e6);
        var pilot = complete(close);
        check(.75 < .25 * 2500, "reversal transfer below fractional stock cap");
        failure(with(close, .75 / pilot.faces().get(0).signedDischargeCubicMetresPerSecond(), 200_000_000L),
                S2IceReachTransport.Status.FRACTIONAL_TRANSFER_LIMIT);
        failure(with(p, p.durationSeconds(), 1), S2IceReachTransport.Status.WORK_BUDGET);
        failure(plan(List.of(cell("same", 100, 2500), cell("same", 100, 1600)), 1),
                S2IceReachTransport.Status.REJECTED);
        failure(plan(List.of(cell("a", -1, 2500), cell("b", 100, 1600)), 1),
                S2IceReachTransport.Status.REJECTED);
        failure(new S2IceReachTransport.Plan("synthetic", "invalid", List.of(0.0, 0.0, 10.0),
                p.bedMetres(), 1, p.cells(), 1, 917, 9.81, 1e-24, 1e11, false, 1, 10000,
                200_000_000L, 1e-5, "closed artificial channel"), S2IceReachTransport.Status.REJECTED);
        failure(plan(List.of(cell("a", 100, Double.NaN), cell("b", 100, 0)), 1),
                S2IceReachTransport.Status.REJECTED);
        var x = new ArrayList<Double>(); var bed = new ArrayList<Double>();
        for (int i = -127; i <= 127; i++) { x.add(i * 10.0 / 127); bed.add(Math.abs(i) * 10.0 / 127); }
        failure(new S2IceReachTransport.Plan(p.sourceIdentity(), p.supportId(), x, bed, 127,
                p.cells(), 1, p.iceDensity(), p.gravity(), p.glenA(), p.beta(), false, 32,
                p.maximumSweeps(), p.maximumElementVisits(), p.forceTolerance(), p.closedBoundaryEvidence()),
                S2IceReachTransport.Status.UNSUPPORTED_RANGE);
    }
    private static void immutable(S2IceReachTransport.Plan p, S2IceReachTransport.Result r) {
        expectImmutable(() -> r.cells().clear()); expectImmutable(() -> r.faces().clear());
        expectImmutable(() -> r.faces().get(0).flow().speedMetresPerSecond().clear());
        expectImmutable(() -> r.faces().get(0).mesh().vertices().clear());
        var cells = new ArrayList<>(p.cells()); var copy = plan(cells, p.durationSeconds()); cells.clear();
        check(copy.cells().size() == 2, "plan snapshots stock list");
        expectImmutable(() -> copy.cells().clear()); expectImmutable(() -> copy.bedMetres().clear());
        check(r.fingerprint().matches("[0-9a-f]{64}"), "SHA-256 receipt");
        check(complete(copy).fingerprint().equals(r.fingerprint()), "identical receipt on repeat");
        check(!complete(with(p, p.durationSeconds() * 2, p.maximumElementVisits())).fingerprint()
                .equals(r.fingerprint()), "duration changes receipt");
    }
    private static S2IceReachTransport.Result complete(S2IceReachTransport.Plan p) {
        var r = S2IceReachTransport.advance(p, () -> false);
        check(r.status() == S2IceReachTransport.Status.COMPLETE, "complete: " + r.status());
        check(r.cells().size() == p.cells().size() && r.faces().size() == p.cells().size() - 1,
                "internal faces only, no edge outflux");
        near(r.initialTotal(), r.finalTotal(), 1e-12, "closed volume conservation");
        double sum = 0;
        for (int i = 0; i < r.cells().size(); i++) {
            var s = r.cells().get(i);
            double left = i == 0 ? 0 : r.faces().get(i - 1).signedTransferCubicMetres();
            double right = i == r.faces().size() ? 0 : r.faces().get(i).signedTransferCubicMetres();
            near(s.finalIce(), p.cells().get(i).iceCubicMetres() + left - right, 1e-12,
                    "shared signed flux debits and credits");
            check(s.finalIce() >= 0 && s.id().equals(p.cells().get(i).id()), "nonnegative named stock");
            if (s.finalIce() > 0) {
                double h = Math.sqrt(s.finalIce() / p.cells().get(i).lengthMetres());
                near(s.after().surfaceMetres(), h, 1e-9, "independent V area h squared closure");
                near(s.after().areaSquareMetres(), h * h, 1e-9, "post-step area");
                near(s.after().leftMetres(), -h, 1e-9, "post-step left shoreline");
                near(s.after().rightMetres(), h, 1e-9, "post-step right shoreline");
                near(s.after().representedIceCubicMetres(), s.finalIce(), 1e-9, "represented stock");
            } else check(s.after() == null, "empty section has no fabricated geometry");
            sum += s.finalIce();
        }
        near(sum, r.finalTotal(), 1e-12, "total matches stocks");
        for (var f : r.faces()) {
            near(f.signedTransferCubicMetres(), f.signedDischargeCubicMetresPerSecond() * p.durationSeconds(),
                    1e-12, "discharge integrates duration");
            if (f.flow() == null) continue;
            double integrated = 0;
            for (var t : f.mesh().triangles()) {
                var a = f.mesh().vertices().get(t.a()); var b = f.mesh().vertices().get(t.b());
                var c = f.mesh().vertices().get(t.c());
                double area = ((b.yMetres() - a.yMetres()) * (c.zMetres() - a.zMetres())
                        - (c.yMetres() - a.yMetres()) * (b.zMetres() - a.zMetres())) / 2;
                integrated += area * (f.flow().speedMetresPerSecond().get(t.a())
                        + f.flow().speedMetresPerSecond().get(t.b())
                        + f.flow().speedMetresPerSecond().get(t.c())) / 3;
            }
            near(Math.abs(f.signedDischargeCubicMetresPerSecond()), integrated, 1e-12,
                    "independent mesh discharge integral");
        }
        return r;
    }
    private static S2IceReachTransport.Cell cell(String id, double length, double stock) {
        return new S2IceReachTransport.Cell(id, length, stock);
    }
    private static S2IceReachTransport.Plan plan(List<S2IceReachTransport.Cell> cells, double duration) {
        return new S2IceReachTransport.Plan("synthetic", "constant-V", List.of(-10.0, 0.0, 10.0),
                List.of(10.0, 0.0, 10.0), 1, cells, duration, 917, 9.81, 1e-24, 1e11, false,
                1, 10000, 200_000_000L, 1e-5, "Explicit artificial straight V reach; both ends closed");
    }
    private static S2IceReachTransport.Plan with(S2IceReachTransport.Plan p, double duration, long budget) {
        return new S2IceReachTransport.Plan(p.sourceIdentity(), p.supportId(), p.lateralMetres(), p.bedMetres(),
                p.axisIndex(), p.cells(), duration, p.iceDensity(), p.gravity(), p.glenA(), p.beta(),
                p.lockSideWalls(), p.verticalLayers(), p.maximumSweeps(), budget, p.forceTolerance(),
                p.closedBoundaryEvidence());
    }
    private static void failure(S2IceReachTransport.Plan p, S2IceReachTransport.Status status) {
        atomic(S2IceReachTransport.advance(p, () -> false), status);
    }
    private static void atomic(S2IceReachTransport.Result r, S2IceReachTransport.Status status) {
        check(r.status() == status, "refusal " + status + ": " + r.status());
        check(r.cells().isEmpty() && r.faces().isEmpty() && r.initialTotal() == 0 && r.finalTotal() == 0
                && r.fingerprint() == null, "atomic refusal has no partial receipt");
    }
    private static void expectImmutable(Runnable mutation) {
        try { mutation.run(); } catch (UnsupportedOperationException expected) { checks++; return; }
        throw new AssertionError("mutable receipt or plan");
    }
    private static void near(double actual, double expected, double tolerance, String message) {
        check(Math.abs(actual - expected) <= tolerance * Math.max(1e-15, Math.abs(expected)),
                message + ": " + actual + " expected " + expected);
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }
}
