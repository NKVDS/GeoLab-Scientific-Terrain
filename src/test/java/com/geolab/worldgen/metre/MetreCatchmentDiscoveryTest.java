package com.geolab.worldgen.metre;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import static com.geolab.worldgen.metre.MetreCatchmentDiscovery.*;

/** Standalone algorithm evidence, not a Phase-1 or production wiring receipt. */
public final class MetreCatchmentDiscoveryTest {
    private static int assertions;
    private static final Search SEARCH = new Search(-7, -7, 15, 15);
    private static final Settings SETTINGS = new Settings(289, 100_000, 3, .001);
    public static void main(String[] args) {
        AtomicInteger reads = new AtomicInteger();
        Discovered a = discover(SEARCH, (x,z) -> { reads.incrementAndGet(); return terrain(x,z); }, SETTINGS);
        Discovered replay = discover(SEARCH, MetreCatchmentDiscoveryTest::terrain, SETTINGS);
        check(reads.get() == 289 && a.evidence().sampledCells() == 289, "one actual read per native cell including halo");
        check(a.evidence().fingerprint().equals(replay.evidence().fingerprint()), "frozen samples replay exactly");
        check(a.outlet().cell().equals(new Point(0, -4)) && a.outlet().downstream().equals(new Point(0, -5)),
                "outlet discovered from numerical downhill wet evidence, not supplied outlet index");
        check(a.outlet().hostY() > a.outlet().downstreamHostY()
                && a.outlet().waterSurfaceY() > a.outlet().downstreamWaterSurfaceY(), "actual outlet bed and water grade");
        check(a.cells().size() < SEARCH.width() * SEARCH.depth() && !a.contains(-7,-7)
                && !a.contains(5,5) && !a.contains(0,-5), "observation rectangle is NOT catchment support");
        check(a.contains(0,0) && a.contains(2,2), "actual upland contributes to discovered outlet");
        check(a.boundary().stream().filter(b -> b.kind() == EdgeKind.OUTLET).count() == 1,
                "all crossings have exactly one downstream outlet");
        check(a.evidence().areaSquareMetres() == a.cells().size(), "unique one-metre cells credited once");
        double recharge = 0;
        Set<Point> unique = new HashSet<>(a.cells());
        for (Point p : a.cells()) {
            recharge += a.sample(p.x(),p.z()).rechargeMetresPerSecond();
            check(a.sample(p.x(),p.z()).hostY() == terrain(p.x(),p.z()).hostY(), "no height fill or interpolation");
            Point cursor = p; Set<Point> seen = new HashSet<>();
            while (!cursor.equals(a.outlet().cell())) {
                check(seen.add(cursor) && seen.size() <= unique.size(), "routing acyclic");
                Point next = a.downstream(cursor.x(), cursor.z());
                check(unique.contains(next), "every interior route stays in discovered mask");
                check(a.sample(cursor.x(),cursor.z()).hostY() >= a.sample(next.x(),next.z()).hostY(),
                        "routing strictly downhill or explicitly resolved flat");
                cursor = next;
            }
        }
        check(Math.abs(recharge - a.evidence().integratedRechargeCubicMetresPerSecond()) < 1e-12,
                "recharge integrated from numeric contributing samples, no strings");
        Discovered changed = discover(SEARCH, (x,z) -> x == 2 && z == 2 ? Sample.dry(50,.0001) : terrain(x,z), SETTINGS);
        check(!changed.contains(2,2) && changed.cells().size() < a.cells().size(),
                "an actual competing sink changes divide and upstream support; no filling");
        check(!changed.evidence().fingerprint().equals(a.evidence().fingerprint()), "actual relief changes evidence");
        int minX = changed.cells().stream().mapToInt(Point::x).min().orElseThrow();
        int maxX = changed.cells().stream().mapToInt(Point::x).max().orElseThrow();
        int minZ = changed.cells().stream().mapToInt(Point::z).min().orElseThrow();
        int maxZ = changed.cells().stream().mapToInt(Point::z).max().orElseThrow();
        check(changed.cells().size() < (maxX-minX+1)*(maxZ-minZ+1), "irregular mask is not its enclosing rectangular support");
        Discovered flat = discover(SEARCH, (x,z) -> Math.max(Math.abs(x),Math.abs(z)) <= 2
                ? Sample.dry(140,.0001) : terrain(x,z), SETTINGS);
        check(flat.evidence().resolvedFlatCells() > 0, "fully observed flat routes to actual lower exit");
        for (Point p : flat.cells()) {
            Point cursor = p; Set<Point> seen = new HashSet<>();
            while (!cursor.equals(flat.outlet().cell())) {
                check(seen.add(cursor), "flat routing remains acyclic");
                Point next = flat.downstream(cursor.x(),cursor.z());
                check(flat.sample(cursor.x(),cursor.z()).hostY() >= flat.sample(next.x(),next.z()).hostY(),
                        "flat routing never creates an uphill host grade");
                cursor = next;
            }
        }
        check(flat.sample(0,0).hostY() == 140, "flat resolution does not fill or perturb host elevation");
        rejects(Failure.NO_OBSERVED_OUTLET, () -> discover(SEARCH, (x,z) -> Sample.dry(terrain(x,z).hostY(), .0001), SETTINGS));
        rejects(Failure.NO_OBSERVED_OUTLET, () -> discover(SEARCH, (x,z) -> {
            Sample s = terrain(x,z); return new Sample(s.hostY(), s.rechargeMetresPerSecond(), s.waterSurfaceY(), 0);
        }, SETTINGS));
        rejects(Failure.NO_OBSERVED_OUTLET, () -> discover(SEARCH, (x,z) -> {
            Sample s = terrain(x,z);
            return new Sample(s.hostY(), s.rechargeMetresPerSecond(), s.flowingWater() ? 200 : Double.NaN,
                    s.observedDischargeCubicMetresPerSecond());
        }, SETTINGS));
        rejects(Failure.NO_OBSERVED_OUTLET, () -> discover(SEARCH, (x,z) -> {
            Sample s = terrain(x,z);
            return new Sample(s.hostY(), s.rechargeMetresPerSecond(), s.flowingWater() ? s.hostY() : Double.NaN,
                    s.observedDischargeCubicMetresPerSecond());
        }, SETTINGS));
        rejects(Failure.NO_SUPPORTED_CATCHMENT, () -> discover(SEARCH, (x,z) -> {
            Sample s = terrain(x,z); return new Sample(s.hostY(), 0, s.waterSurfaceY(), s.observedDischargeCubicMetresPerSecond());
        }, SETTINGS));
        rejects(Failure.OPEN_BOUNDARY_UNKNOWN, () -> discover(new Search(-3,-5,7,9), MetreCatchmentDiscoveryTest::terrain,
                new Settings(1000,100_000,3,.001)));
        rejects(Failure.OPEN_BOUNDARY_UNKNOWN, () -> discover(SEARCH, (x,z) -> {
            Sample s = terrain(x,z);
            return Math.max(Math.abs(x),Math.abs(z)) >= 4 && !s.flowingWater()
                    ? Sample.dry(420,.0001) : s;
        }, SETTINGS));
        rejects(Failure.SEARCH_EXHAUSTED_UNKNOWN, () -> discover(SEARCH, MetreCatchmentDiscoveryTest::terrain,
                new Settings(288,100_000,3,.001)));
        AtomicInteger rejectedReads = new AtomicInteger();
        rejects(Failure.SEARCH_EXHAUSTED_UNKNOWN, () -> discover(SEARCH, (x,z) -> {
            rejectedReads.incrementAndGet(); return terrain(x,z);
        }, new Settings(288,100_000,3,.001)));
        check(rejectedReads.get() == 0,"insufficient sampling budget fails before any host reads");
        rejects(Failure.SEARCH_EXHAUSTED_UNKNOWN, () -> discover(SEARCH, MetreCatchmentDiscoveryTest::terrain,
                new Settings(289,290,3,.001)));
        rejects(Failure.INVALID_SAMPLE, () -> discover(SEARCH, (x,z) -> null, SETTINGS));
        rejects(Failure.NO_OBSERVED_OUTLET, () -> discover(SEARCH, (x,z) -> Sample.dry(100,.0001), SETTINGS));
        rejectsAny(() -> a.sample(0,-5));
        rejectsAny(() -> new Search(Integer.MIN_VALUE,0,3,3));
        rejectsAny(() -> new Search(Integer.MAX_VALUE-1,0,3,3));
        System.out.println("MetreCatchmentDiscoveryTest PASS assertions=" + assertions + " evidence=" + a.evidence());
    }
    private static Sample terrain(int x, int z) {
        int r = Math.max(Math.abs(x), Math.abs(z));
        double y = r <= 3 ? 100 + 8*x*x + 4*(z+3) : 500 - 10*(Math.abs(x)+Math.abs(z)) + x*.001 + z*.002;
        if (x == 0 && z >= -6 && z <= -3) {
            y = 100 + 5*(z+3);
            return z == -6 ? Sample.dry(y,.0001) : new Sample(y,.0001,y+2,.02);
        }
        return Sample.dry(y,.0001);
    }
    private static void check(boolean ok, String message) {
        assertions++; if (!ok) throw new AssertionError(message);
    }
    private static void rejects(Failure reason, Runnable run) {
        try { run.run(); throw new AssertionError("expected " + reason); }
        catch (DiscoveryFailure e) { check(e.reason() == reason,"expected " + reason + ", got " + e); }
    }
    private static void rejectsAny(Runnable run) {
        try { run.run(); throw new AssertionError("expected rejection"); }
        catch (IllegalArgumentException expected) { assertions++; }
    }
}
