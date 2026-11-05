package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** Artificial sloping two-section V reach; no natural-valley or glacier acceptance claim. */
public final class S2VariableIceReachTransportTest {
    private static int checks;
    private static final long BUDGET = 200_000_000L;
    private static final S2VariableIceReachTransport.Section UPPER = section("upper-V", 0, 100, 10, 10);
    private static final S2VariableIceReachTransport.Section LOWER = section("lower-V", 20, 98, 20, 10);

    public static void main(String[] args) {
        var p = plan(List.of(cell("upper", 0, 0, 100, 2500, UPPER),
                cell("lower", 30, 40, 200, 6400, LOWER)), 1e6, BUDGET, 10000);
        var r = complete(p);
        var f = r.faces().get(0);
        check(f.donorIndex() == 0 && f.signedTransferCubicMetres() > 0, "higher upstream surface donates");
        near(r.cells().get(0).before().surfaceMetres(), 105, "upper absolute surface");
        near(r.cells().get(1).before().surfaceMetres(), 102, "lower absolute surface");
        near(f.centreDistanceMetres(), 50, "horizontal 3-4-5 centre distance");
        near(f.forcingNewtonsPerCubicMetre(), 917 * 9.81 * 3 / 50, "forcing uses surface slope and centre distance");
        check(r.cells().get(0).after().surfaceMetres() < 105
                && r.cells().get(1).after().surfaceMetres() > 102, "both independent surfaces respond");
        near(f.mesh().estimatedIceArea(), 25, "flow mesh uses upper donor geometry");
        dryAndEmpty();
        refusals(p, r);
        cancellation(p, r);
        immutable(p, r);
        check(checks < 180, "bounded assertion count");
        System.out.println("S2VariableIceReachTransportTest checks=" + checks + " receipt=" + r.fingerprint()
                + " transfer=" + f.signedTransferCubicMetres());
    }

    private static void dryAndEmpty() {
        var dry = complete(plan(List.of(cell("dry-high", 0, 0, 100, 0, UPPER),
                cell("wet-low", 30, 40, 200, 200, LOWER)), 1e6, BUDGET, 10000));
        check(dry.cells().get(0).before() == null && dry.cells().get(0).after() == null,
                "dry high bed cannot fabricate donor ice");
        check(dry.faces().get(0).donorIndex() == -1 && dry.faces().get(0).flow() == null
                && dry.faces().get(0).mesh() == null, "dry head has no flow solve");
        near(dry.cells().get(1).finalIce(), 200, "wet lower stock unchanged");
        var empty = complete(plan(List.of(cell("a", 0, 0, 100, 0, UPPER),
                cell("b", 30, 40, 200, 0, LOWER)), 1, BUDGET, 10000));
        check(empty.initialTotal() == 0 && empty.finalTotal() == 0
                && empty.faces().get(0).signedTransferCubicMetres() == 0,
                "empty sloping reach with closed ends creates no ice");
    }

    private static void refusals(S2VariableIceReachTransport.Plan p, S2VariableIceReachTransport.Result r) {
        double rate = r.faces().get(0).signedDischargeCubicMetresPerSecond();
        failure(with(p, .26 * 2500 / rate, BUDGET, 10000),
                S2VariableIceReachTransport.Status.FRACTIONAL_TRANSFER_LIMIT);
        failure(with(p, p.durationSeconds(), 1, 10000), S2VariableIceReachTransport.Status.WORK_BUDGET);
        failure(with(p, p.durationSeconds(), BUDGET, 1), S2VariableIceReachTransport.Status.SWEEP_BUDGET);
        failure(plan(List.of(cell("a", 0, 0, 100, Math.nextUp(10000.), UPPER), p.cells().get(1)),
                1, BUDGET, 10000), S2VariableIceReachTransport.Status.UNSUPPORTED_RANGE);
        failure(plan(List.of(p.cells().get(0), cell("b", 30, 40, 200, Math.nextUp(40000.), LOWER)),
                1, BUDGET, 10000), S2VariableIceReachTransport.Status.UNSUPPORTED_RANGE);
        failure(plan(List.of(p.cells().get(0), cell("b", 0, 0, 200, 6400, LOWER)),
                1, BUDGET, 10000), S2VariableIceReachTransport.Status.REJECTED);
        failure(plan(List.of(p.cells().get(0), cell("b", 30, 40, 200, 6400, UPPER)),
                1, BUDGET, 10000), S2VariableIceReachTransport.Status.REJECTED);
        failure(plan(List.of(p.cells().get(1), p.cells().get(0)), 1, BUDGET, 10000),
                S2VariableIceReachTransport.Status.REJECTED);
        failure(plan(List.of(p.cells().get(0), cell("b", Double.NaN, 40, 200, 6400, LOWER)),
                1, BUDGET, 10000), S2VariableIceReachTransport.Status.REJECTED);
    }

    private static void cancellation(S2VariableIceReachTransport.Plan p, S2VariableIceReachTransport.Result r) {
        atomic(S2VariableIceReachTransport.advance(p, () -> true), S2VariableIceReachTransport.Status.CANCELLED);
        var polls = new AtomicInteger();
        atomic(S2VariableIceReachTransport.advance(p, () -> polls.incrementAndGet() == 100),
                S2VariableIceReachTransport.Status.CANCELLED);
        check(polls.get() == 100, "mid-computation cancellation polled");
        Thread.currentThread().interrupt();
        try {
            atomic(S2VariableIceReachTransport.advance(p, () -> false), S2VariableIceReachTransport.Status.CANCELLED);
        } finally { Thread.interrupted(); }
        check(S2VariableIceReachTransport.advance(p, () -> false).equals(r), "clean deterministic retry");
    }

    private static void immutable(S2VariableIceReachTransport.Plan p, S2VariableIceReachTransport.Result r) {
        var x = new ArrayList<>(UPPER.lateralMetres());
        var bed = new ArrayList<>(UPPER.bedMetres());
        var s = new S2VariableIceReachTransport.Section("upper-V", x, bed, 1);
        x.clear(); bed.clear();
        check(s.equals(UPPER), "section snapshots geometry lists");
        var cells = new ArrayList<>(p.cells());
        var copy = plan(cells, p.durationSeconds(), BUDGET, 10000); cells.clear();
        check(copy.equals(p), "plan snapshots cell list");
        expectImmutable(() -> s.lateralMetres().clear()); expectImmutable(() -> s.bedMetres().clear());
        expectImmutable(() -> copy.cells().clear()); expectImmutable(() -> r.cells().clear());
        expectImmutable(() -> r.faces().clear());
        expectImmutable(() -> r.faces().get(0).mesh().vertices().clear());
        expectImmutable(() -> r.faces().get(0).flow().speedMetresPerSecond().clear());
        check(r.fingerprint().matches("[a-f0-9]{64}"), "SHA-256 receipt");
        check(S2VariableIceReachTransport.advance(copy, () -> false).equals(r), "identical complete result on repeat");
        var changed = S2VariableIceReachTransport.advance(with(p, p.durationSeconds() * 2, BUDGET, 10000), () -> false);
        check(changed.status() == S2VariableIceReachTransport.Status.COMPLETE
                && !changed.fingerprint().equals(r.fingerprint()), "duration changes receipt");
    }

    private static S2VariableIceReachTransport.Result complete(S2VariableIceReachTransport.Plan p) {
        var r = S2VariableIceReachTransport.advance(p, () -> false);
        check(r.status() == S2VariableIceReachTransport.Status.COMPLETE, "complete: " + r.status());
        check(r.cells().size() == 2 && r.faces().size() == 1, "one shared internal face and closed endpoints");
        near(r.initialTotal(), r.finalTotal(), "closed stock conservation");
        double transfer = r.faces().get(0).signedTransferCubicMetres();
        near(transfer, r.faces().get(0).signedDischargeCubicMetresPerSecond() * p.durationSeconds(),
                "discharge integrated once");
        for (int i = 0; i < 2; i++) {
            var state = r.cells().get(i); var cell = p.cells().get(i);
            near(state.finalIce(), state.initialIce() + (i == 0 ? -transfer : transfer), "shared debit and credit");
            check(state.id().equals(cell.id()) && state.finalIce() >= 0, "named nonnegative cell");
            geometry(cell, state.initialIce(), state.before());
            geometry(cell, state.finalIce(), state.after());
        }
        return r;
    }

    private static void geometry(S2VariableIceReachTransport.Cell cell, double stock,
                                 S2IceSectionStorage.Geometry geometry) {
        if (stock == 0) { check(geometry == null, "empty geometry"); return; }
        var s = cell.section();
        double width = s.lateralMetres().get(2) - s.lateralMetres().get(1);
        double rise = s.bedMetres().get(2) - s.bedMetres().get(1);
        double area = stock / cell.lengthMetres();
        double depth = Math.sqrt(area * rise / width);
        near(geometry.surfaceMetres(), s.bedMetres().get(1) + depth, "independent absolute V storage inversion");
        near(geometry.areaSquareMetres(), area, "independent area");
        near(geometry.leftMetres(), s.lateralMetres().get(1) - depth * width / rise, "left shoreline");
        near(geometry.rightMetres(), s.lateralMetres().get(1) + depth * width / rise, "right shoreline");
        near(geometry.representedIceCubicMetres(), stock, "represented stock");
    }

    private static S2VariableIceReachTransport.Section section(String id, double axis, double base,
                                                              double width, double rise) {
        return new S2VariableIceReachTransport.Section(id, List.of(axis - width, axis, axis + width),
                List.of(base + rise, base, base + rise), 1);
    }
    private static S2VariableIceReachTransport.Cell cell(String id, double x, double z, double length,
                                                        double stock, S2VariableIceReachTransport.Section section) {
        return new S2VariableIceReachTransport.Cell(id, x, z, length, stock, section);
    }
    private static S2VariableIceReachTransport.Plan plan(List<S2VariableIceReachTransport.Cell> cells,
                                                        double duration, long budget, int sweeps) {
        return new S2VariableIceReachTransport.Plan("synthetic", "two-sloping-V-sections", cells,
                duration, 917, 9.81, 1e-24, 1e11, false, 1, sweeps, budget, 1e-5,
                "Artificial independently declared V sections and stocks; both endpoints closed");
    }
    private static S2VariableIceReachTransport.Plan with(S2VariableIceReachTransport.Plan p,
                                                       double duration, long budget, int sweeps) {
        return plan(p.cells(), duration, budget, sweeps);
    }
    private static void failure(S2VariableIceReachTransport.Plan p, S2VariableIceReachTransport.Status status) {
        atomic(S2VariableIceReachTransport.advance(p, () -> false), status);
    }
    private static void atomic(S2VariableIceReachTransport.Result r, S2VariableIceReachTransport.Status status) {
        check(r.status() == status, "refusal " + status + ": " + r.status());
        check(r.cells().isEmpty() && r.faces().isEmpty() && r.initialTotal() == 0 && r.finalTotal() == 0
                && r.fingerprint() == null, "atomic refusal without partial receipt");
    }
    private static void expectImmutable(Runnable mutation) {
        try { mutation.run(); } catch (UnsupportedOperationException expected) { checks++; return; }
        throw new AssertionError("mutable result or plan");
    }
    private static void near(double actual, double expected, String message) {
        check(Double.isFinite(actual) && Math.abs(actual - expected) <= 1e-9 * Math.max(1, Math.abs(expected)),
                message + ": " + actual + " expected " + expected);
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }
}
