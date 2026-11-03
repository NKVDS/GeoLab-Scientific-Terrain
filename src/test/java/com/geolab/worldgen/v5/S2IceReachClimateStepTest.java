package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** Artificial two-reach ledger; verifies one climate-then-transport split, not simultaneous evolution. */
public final class S2IceReachClimateStepTest {
    private static final double YEARS = .01;
    private static final double SECONDS = YEARS * (365.25 * 86400);
    private static int checks;

    public static void main(String[] args) {
        var p = plan();
        var r = complete(p);
        double ratio = 1000.0 / 917;
        double snow = 3000 * .2 * YEARS;
        double rain = 5000 * .3 * YEARS;
        double meltWater = 5000 * .1 * (4 - .1 * 4) * YEARS;
        double[] post = {2500 + snow * ratio, 3200 - meltWater * ratio};
        near(r.initialIce(), 5700, "initial reach inventory");
        near(r.climateAccumulation(), snow * ratio, "snow density conversion");
        near(r.climateMelt(), meltWater * ratio, "finite warm melt");
        near(r.precipitationWater(), snow + rain, "explicit planimetric precipitation");
        near(r.rainWater(), rain, "warm precipitation is rain");
        near(r.meltWater(), meltWater, "melt water conversion");
        near(r.meltWater() * 1000, r.climateMelt() * 917, "aggregate melt mass closure");
        near(r.postClimateIce(), post[0] + post[1], "aggregate climate stock");
        near(r.finalIce(), r.postClimateIce(), "closed transport conserves post-climate stock");
        double snowTotal = 0;
        for (int i = 0; i < 2; i++) {
            var report = r.reaches().get(i);
            var step = report.climateHistory().steps().get(0);
            double surface = i == 0 ? 5 : 4;
            near(report.preStepSurfaceMetres(), surface, "pre-step V geometry surface");
            near(step.temperatureCelsius(), (i == 0 ? -4 : 4) - .1 * surface,
                    "climate samples pre-step surface");
            near(report.precipitationAreaSquareMetres(), i == 0 ? 3000 : 5000,
                    "declared planimetric area survives receipt");
            check(report.precipitationAreaSquareMetres() != surface * surface,
                    "precipitation support is distinct from cross-section area");
            check(report.supportId().equals(i == 0 ? "snow-footprint" : "rain-footprint")
                    && !report.supportEvidence().isBlank(), "explicit support provenance");
            check(step.epochId().equals("epoch-1"), "same climate epoch");
            near(step.finalIce(), post[i], "independent climate inventory");
            near(step.finalIce(), step.initialIce() + step.accumulatedIce() - step.meltedIce(),
                    "per-cell climate balance");
            near(report.postClimateIceCubicMetres(), post[i], "transport starts after climate");
            double transfer = r.transport().faces().get(0).signedTransferCubicMetres();
            near(report.finalState().finalIce(), post[i] + (i == 0 ? -transfer : transfer),
                    "shared face debit and credit after climate");
            snowTotal += step.snowWater();
        }
        near(r.precipitationWater(), r.rainWater() + snowTotal, "aggregate water partition");
        var face = r.transport().faces().get(0);
        check(face.signedTransferCubicMetres() > 0, "post-climate higher head donates");
        near(face.signedTransferCubicMetres(), face.signedDischargeCubicMetresPerSecond() * SECONDS,
                "years converted to transport seconds");
        var independent = S2IceReachTransport.advance(transport(List.of(
                cell("a", 100, r.reaches().get(0).postClimateIceCubicMetres()),
                cell("b", 200, r.reaches().get(1).postClimateIceCubicMetres())),
                SECONDS, 1, 200_000_000L, 1e-24), () -> false);
        check(independent.status() == S2IceReachTransport.Status.COMPLETE
                && independent.fingerprint().equals(r.transport().fingerprint()),
                "one ordered climate-then-transport split matches standalone transport");
        dryAndFiniteMelt(p);
        refusals(p);
        cancellation(p, r);
        immutable(p, r);
        System.out.println("S2IceReachClimateStepTest checks=" + checks + " receipt=" + r.fingerprint()
                + " transfer=" + face.signedTransferCubicMetres());
    }

    private static void dryAndFiniteMelt(S2IceReachClimateStep.Plan p) {
        var dry = new S2IceReachClimateStep.Plan(transport(List.of(cell("a", 100, 0),
                cell("b", 200, 3200)), SECONDS, 1, 200_000_000L, 1e-24), p.climates(), 1000, 2);
        var r = complete(dry);
        var a = r.reaches().get(0);
        near(a.preStepSurfaceMetres(), 0, "empty cell climate samples bare bed");
        near(a.climateHistory().steps().get(0).temperatureCelsius(), -4, "bare-bed lapse temperature");
        check(a.postClimateIceCubicMetres() > 0 && a.finalState().before() != null,
                "cold zero-ice cell accumulates supported new geometry before transport");
        var warm = p.climates().get(1);
        var highMelt = climate("b", warm.supportId(), warm.precipitationAreaSquareMetres(),
                warm.epochId(), YEARS, 4, 100000);
        var exhausted = complete(new S2IceReachClimateStep.Plan(p.transport(),
                List.of(p.climates().get(0), highMelt), 1000, 2));
        var step = exhausted.reaches().get(1).climateHistory().steps().get(0);
        check(step.requestedMeltIce() > step.meltedIce(), "melt request is inventory limited");
        near(step.meltedIce(), 3200, "finite available stock caps melt");
        near(step.finalIce(), 0, "climate exhaustion leaves zero stock");
        near(step.meltWater(), 3200 * 917.0 / 1000, "exhausted melt mass to water");
    }

    private static void refusals(S2IceReachClimateStep.Plan p) {
        var a = p.climates().get(0); var b = p.climates().get(1);
        reject(p, List.of(a, a), S2IceReachClimateStep.Status.REJECTED);
        reject(p, List.of(a), S2IceReachClimateStep.Status.REJECTED);
        reject(p, List.of(a, climate("absent", b.supportId(), 5000, "epoch-1", YEARS, 4, .1)),
                S2IceReachClimateStep.Status.REJECTED);
        reject(p, List.of(a, climate("b", a.supportId(), 5000, "epoch-1", YEARS, 4, .1)),
                S2IceReachClimateStep.Status.REJECTED);
        reject(p, List.of(a, climate("b", "", 5000, "epoch-1", YEARS, 4, .1)),
                S2IceReachClimateStep.Status.REJECTED);
        reject(p, List.of(a, climate("b", b.supportId(), 0, "epoch-1", YEARS, 4, .1)),
                S2IceReachClimateStep.Status.REJECTED);
        reject(p, List.of(a, climate("b", b.supportId(), 5000, "other-epoch", YEARS, 4, .1)),
                S2IceReachClimateStep.Status.REJECTED);
        reject(p, List.of(a, climate("b", b.supportId(), 5000, "epoch-1", YEARS * 2, 4, .1)),
                S2IceReachClimateStep.Status.REJECTED);
        atomic(S2IceReachClimateStep.advance(new S2IceReachClimateStep.Plan(transport(p.transport().cells(),
                SECONDS + 1, 1, 200_000_000L, 1e-24), p.climates(), 1000, 2), () -> false),
                S2IceReachClimateStep.Status.REJECTED);
        atomic(S2IceReachClimateStep.advance(new S2IceReachClimateStep.Plan(p.transport(), p.climates(),
                1000, 1), () -> false), S2IceReachClimateStep.Status.WORK_BUDGET);
        atomic(S2IceReachClimateStep.advance(new S2IceReachClimateStep.Plan(transport(p.transport().cells(),
                SECONDS, 1, 1, 1e-24), p.climates(), 1000, 2), () -> false),
                S2IceReachClimateStep.Status.WORK_BUDGET);
        atomic(S2IceReachClimateStep.advance(new S2IceReachClimateStep.Plan(transport(p.transport().cells(),
                SECONDS, 1, 200_000_000L, 1e-10), p.climates(), 1000, 2), () -> false),
                S2IceReachClimateStep.Status.FRACTIONAL_TRANSFER_LIMIT);
        var x = new ArrayList<Double>(); var bed = new ArrayList<Double>();
        for (int i = -127; i <= 127; i++) { x.add(i * 10.0 / 127); bed.add(Math.abs(i) * 10.0 / 127); }
        var t = p.transport();
        var largeMesh = new S2IceReachTransport.Plan(t.sourceIdentity(), t.supportId(), x, bed, 127,
                t.cells(), SECONDS, 917, 9.81, 1e-24, 1e11, false, 32, 10000, 200_000_000L,
                1e-5, t.closedBoundaryEvidence());
        atomic(S2IceReachClimateStep.advance(new S2IceReachClimateStep.Plan(largeMesh, p.climates(),
                1000, 2), () -> false), S2IceReachClimateStep.Status.UNSUPPORTED_RANGE);
    }

    private static void cancellation(S2IceReachClimateStep.Plan p, S2IceReachClimateStep.Result receipt) {
        atomic(S2IceReachClimateStep.advance(p, () -> true), S2IceReachClimateStep.Status.CANCELLED);
        for (String phase : List.of("S2SurfaceIceHistory", "S2IceSectionFlow")) {
            var seen = new AtomicInteger();
            atomic(S2IceReachClimateStep.advance(p, () -> {
                for (var frame : Thread.currentThread().getStackTrace())
                    if (frame.getClassName().equals("com.geolab.worldgen.v5." + phase)) {
                        seen.incrementAndGet(); return true;
                    }
                return false;
            }), S2IceReachClimateStep.Status.CANCELLED);
            check(seen.get() > 0, "cancellation reached " + phase);
            check(complete(p).fingerprint().equals(receipt.fingerprint()), "clean deterministic retry after " + phase);
        }
    }

    private static void immutable(S2IceReachClimateStep.Plan p, S2IceReachClimateStep.Result r) {
        var mutable = new ArrayList<>(p.climates());
        var copy = new S2IceReachClimateStep.Plan(p.transport(), mutable, 1000, 2); mutable.clear();
        check(copy.climates().size() == 2, "plan snapshots caller climate list");
        immutable(() -> copy.climates().clear()); immutable(() -> r.reaches().clear());
        immutable(() -> r.reaches().get(0).climateHistory().steps().clear());
        immutable(() -> r.transport().cells().clear());
        check(r.fingerprint().matches("[0-9a-f]{64}"), "SHA-256 deterministic receipt");
        check(complete(copy).fingerprint().equals(r.fingerprint()), "repeated input receipt");
        var changed = new S2IceReachClimateStep.Plan(p.transport(), List.of(
                climate("a", "changed-support", 3000, "epoch-1", YEARS, -4, .1), p.climates().get(1)), 1000, 2);
        check(!complete(changed).fingerprint().equals(r.fingerprint()), "support identity changes receipt");
    }

    private static S2IceReachClimateStep.Plan plan() {
        return new S2IceReachClimateStep.Plan(transport(List.of(cell("a", 100, 2500), cell("b", 200, 3200)),
                SECONDS, 1, 200_000_000L, 1e-24), List.of(
                climate("a", "snow-footprint", 3000, "epoch-1", YEARS, -4, .1),
                climate("b", "rain-footprint", 5000, "epoch-1", YEARS, 4, .1)), 1000, 2);
    }
    private static S2IceReachClimateStep.Climate climate(String cell, String support, double area,
            String epoch, double years, double temperature, double melt) {
        return new S2IceReachClimateStep.Climate(cell, support, "Declared artificial planimetric footprint",
                area, "Explicit artificial stock", epoch, years, temperature, 0, -.1,
                cell.equals("a") ? .2 : .3, -1, 1, 0, melt, "Constant interval forcing, artificial");
    }
    private static S2IceReachTransport.Cell cell(String id, double length, double stock) {
        return new S2IceReachTransport.Cell(id, length, stock);
    }
    private static S2IceReachTransport.Plan transport(List<S2IceReachTransport.Cell> cells,
            double seconds, int layers, long budget, double glenA) {
        return new S2IceReachTransport.Plan("synthetic", "constant-V", List.of(-10.0, 0.0, 10.0),
                List.of(10.0, 0.0, 10.0), 1, cells, seconds, 917, 9.81, glenA, 1e11, false,
                layers, 10000, budget, 1e-5, "Artificial straight V reach, closed at both ends");
    }
    private static S2IceReachClimateStep.Result complete(S2IceReachClimateStep.Plan p) {
        var r = S2IceReachClimateStep.advance(p, () -> false);
        check(r.status() == S2IceReachClimateStep.Status.COMPLETE, "complete: " + r.status());
        check(r.reaches().size() == 2 && r.transport() != null, "complete coupled receipt");
        return r;
    }
    private static void reject(S2IceReachClimateStep.Plan p, List<S2IceReachClimateStep.Climate> climates,
            S2IceReachClimateStep.Status status) {
        atomic(S2IceReachClimateStep.advance(new S2IceReachClimateStep.Plan(p.transport(), climates, 1000, 2),
                () -> false), status);
    }
    private static void atomic(S2IceReachClimateStep.Result r, S2IceReachClimateStep.Status status) {
        check(r.status() == status, "expected " + status + ": " + r.status());
        check(r.reaches().isEmpty() && r.transport() == null && r.fingerprint() == null
                && r.initialIce() == 0 && r.climateAccumulation() == 0 && r.climateMelt() == 0
                && r.postClimateIce() == 0 && r.finalIce() == 0 && r.precipitationWater() == 0
                && r.rainWater() == 0 && r.meltWater() == 0, "atomic failure exposes no partial stock or receipt");
    }
    private static void immutable(Runnable mutation) {
        try { mutation.run(); } catch (UnsupportedOperationException expected) { checks++; return; }
        throw new AssertionError("mutable result or plan");
    }
    private static void near(double actual, double expected, String message) {
        check(Math.abs(actual - expected) <= 1e-9 * Math.max(1, Math.abs(expected)),
                message + ": " + actual + " expected " + expected);
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }
}
