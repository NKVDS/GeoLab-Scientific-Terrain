package com.geolab.worldgen.natural;

import com.geolab.worldgen.performance.PlanningCancellation;
import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.util.AbstractList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/** Bitwise reference parity and isolated kernel costs, not game throughput. */
public final class SparseFinalHydrologyScalarTest {
    private static long checks;
    private static volatile double sink;
    private static final SparseFinalHydrology.Limits LIMITS =
            new SparseFinalHydrology.Limits(2_000, 4_000, 2_000_000, 96, 1e-10, 100);
    private record Probe(SparseFinalHydrology.Point a, SparseFinalHydrology.Point b,
                         SparseFinalHydrology.Point c, double head) {}
    private record Cost(long nanos, long bytes, double sum) {}

    public static void main(String[] args) {
        clipMasksAndContacts();
        randomizedParity();
        finiteFailures();
        solveParity();
        boundedOwnership();
        measureKernel();
        measureCompleteSolve();
        System.out.println("SPARSE_FINAL_HYDROLOGY_SCALAR_OK checks=" + checks
                + " raw_bits=true complete_solve=true game_throughput=UNMEASURED retained_heap=UNMEASURED");
    }

    private static void clipMasksAndContacts() {
        double[] heights = {-2048, -Double.MIN_NORMAL, -Double.MIN_VALUE, -0.0, 0.0,
                Double.MIN_VALUE, Double.MIN_NORMAL, 1, Math.nextUp(1.0), 6143};
        for (double a : heights) for (double b : heights) for (double c : heights) {
            double[] heads = {a, b, c, Math.nextDown(a), Math.nextUp(a), (a + b + c) / 3};
            for (double head : heads) {
                var p = probe(-16, -32, 16, 32, a, b, c, head);
                same(p); same(new Probe(p.b, p.c, p.a, head)); same(new Probe(p.c, p.a, p.b, head));
            }
        }
        for (int mask = 0; mask < 8; mask++) {
            same(probe(29_999_999, -29_999_999, .125, .0625,
                    (mask & 1) != 0 ? -1 : 1, (mask & 2) != 0 ? -2 : 2,
                    (mask & 4) != 0 ? -3 : 3, 0));
        }
    }

    private static void randomizedParity() {
        var random = new Random(20261016);
        for (int i = 0; i < 100_000; i++) {
            double x = (random.nextDouble() - .5) * 60_000_000;
            double z = (random.nextDouble() - .5) * 60_000_000;
            double width = Math.scalb(.5 + random.nextDouble(), random.nextInt(30) - 15);
            double depth = Math.scalb(.5 + random.nextDouble(), random.nextInt(30) - 15);
            double a = random.nextDouble() * 8191 - 2048;
            double b = random.nextDouble() * 8191 - 2048;
            double c = random.nextDouble() * 8191 - 2048;
            double head = switch (i % 6) {
                case 0 -> a;
                case 1 -> Math.nextUp(b);
                case 2 -> Math.nextDown(c);
                default -> random.nextDouble() * 9500 - 2500;
            };
            same(probe(x, z, width, depth, a, b, c, head));
        }
    }

    private static Probe probe(double x, double z, double width, double depth,
                               double a, double b, double c, double head) {
        return new Probe(new SparseFinalHydrology.Point(x, z, a),
                new SparseFinalHydrology.Point(x + width, z, b),
                new SparseFinalHydrology.Point(x, z + depth, c), head);
    }
    private static double scalar(Probe p) {
        return SparseFinalHydrology.triangleWaterVolumeScalar(p.a.xMetres(), p.a.zMetres(), p.a.bedYMetres(),
                p.b.xMetres(), p.b.zMetres(), p.b.bedYMetres(), p.c.xMetres(), p.c.zMetres(), p.c.bedYMetres(), p.head);
    }
    private static double reference(Probe p) {
        return SparseFinalHydrology.triangleWaterVolume(p.a, p.b, p.c, p.head);
    }
    private static void same(Probe p) { bits(reference(p), scalar(p), "clipped triangle volume"); }

    private static void finiteFailures() {
        for (double head : new double[]{Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY}) {
            var p = probe(0, 0, 1, 1, 0, 1, 2, head);
            rejects(() -> reference(p)); rejects(() -> scalar(p));
        }
        // Both clip implementations must reject an overflowing edge intersection.
        var edgeOverflow = new Probe(new SparseFinalHydrology.Point(-Double.MAX_VALUE, 0, -1),
                new SparseFinalHydrology.Point(Double.MAX_VALUE, 0, 1),
                new SparseFinalHydrology.Point(0, 1, 1), 0);
        rejects(() -> reference(edgeOverflow)); rejects(() -> scalar(edgeOverflow));
        var volumeOverflow = probe(0, 0, 1e150, 1e150, -1e150, -1e150, -1e150, 1e150);
        rejects(() -> reference(volumeOverflow)); rejects(() -> scalar(volumeOverflow));
    }

    private static void solveParity() {
        for (int x : new int[]{-16, 0, 16}) for (double rim : new double[]{0, 1, 4}) {
            var f = SparseFinalHydrologyTest.square(x, -16, rim, 0, 0, false);
            for (double amount : new double[]{0, 1e-8, .1, 1, 4, 20, 200}) {
                var receipts = List.of(SparseFinalHydrologyTest.receipt(f, "input", "c/0/0", amount));
                compareSolve(f, receipts, List.of(), LIMITS);
                compareSolve(f, receipts, SparseFinalHydrologyTest.walls(f, 20), LIMITS);
            }
        }
        var wet = SparseFinalHydrologyTest.square(0, 0, 4, 2.0 / 3, 0, false);
        var solved = compareSolve(wet, List.of(), List.of(), LIMITS);
        check(solved.status() == SparseFinalHydrology.Status.COMPLETE, "positive retained-inventory fixture");
        for (long budget : new long[]{1, solved.workConsumed() / 2, solved.workConsumed() - 1, solved.workConsumed()}) {
            var limits = new SparseFinalHydrology.Limits(2_000, 4_000, budget, 96, 1e-10, 100);
            var result = compareSolve(wet, List.of(), List.of(), limits);
            check((budget == solved.workConsumed()) == (result.status() == SparseFinalHydrology.Status.COMPLETE),
                    "same exact completion budget");
        }
        var bowl = SparseFinalHydrologyTest.doubleBowl();
        for (String node : new String[]{"c/0/0", "c/1/0", "v/1/0"}) {
            for (double amount : new double[]{0, 1, 4, 10, 40, 200}) {
                compareSolve(bowl, List.of(SparseFinalHydrologyTest.receipt(bowl, "input", node, amount)),
                        SparseFinalHydrologyTest.walls(bowl, 20), LIMITS);
            }
        }
        var port = SparseFinalHydrologyTest.square(0, 0, 0, 0, 0, true);
        var exits = List.of(SparseFinalHydrologyTest.outlet(port, "v/0/0", "v/1/0", "port/v/0/0"));
        var exported = compareSolve(port, List.of(SparseFinalHydrologyTest.receipt(port, "export", "c/0/0", 200)),
                SparseFinalHydrologyTest.supportedBoundary(port, exits, 20), LIMITS);
        check(exported.status() == SparseFinalHydrology.Status.COMPLETE && !exported.exports().isEmpty(), "positive supported export");
        var duplicate = SparseFinalHydrologyTest.receipt(wet, "duplicate", "c/0/0", 1);
        compareSolve(wet, List.of(duplicate, duplicate), List.of(), LIMITS);
        for (int allowed : new int[]{0, 8, 32}) for (boolean candidate : new boolean[]{false, true}) {
            int[] checkpoints = {0};
            try {
                PlanningCancellation.run(() -> ++checkpoints[0] > allowed,
                        () -> solve(wet, List.of(), List.of(), LIMITS, candidate));
                throw new AssertionError("Cancellation did not propagate");
            } catch (PlanningCancellation.Cancelled expected) { checks++; }
        }
        compareSolve(wet, List.of(), List.of(), LIMITS);
    }
    private static SparseFinalHydrology.Result solve(SparseFinalHydrologyTest.Fixture f,
            List<SparseFinalHydrology.WaterReceipt> receipts, List<SparseFinalHydrology.BoundarySupport> boundary,
            SparseFinalHydrology.Limits limits, boolean scalar) {
        return scalar ? SparseFinalHydrology.solveBound(f.id(), f.mesh(), f.plan(), f.execution(), f.frozen(), receipts, boundary, limits)
                : SparseFinalHydrology.solveBoundPolygonReference(f.id(), f.mesh(), f.plan(), f.execution(), f.frozen(), receipts, boundary, limits);
    }
    private static void boundedOwnership() {
        var f = SparseFinalHydrologyTest.square(0, 0, 4, 2.0 / 3, 0, false);
        var hugeReceipts = SparseFinalHydrologyScalarTest.<SparseFinalHydrology.WaterReceipt>unreadable(Integer.MAX_VALUE);
        var hugeBoundary = SparseFinalHydrologyScalarTest.<SparseFinalHydrology.BoundarySupport>unreadable(Integer.MAX_VALUE);
        for (boolean scalar : new boolean[]{false, true}) {
            for (int mask = 1; mask < 4; mask++) {
                var result = solve(f, (mask & 1) != 0 ? hugeReceipts : List.of(),
                        (mask & 2) != 0 ? hugeBoundary : List.of(), LIMITS, scalar);
                exhaustedBeforeOwnership(result);
            }
            long geometry = (long) f.mesh().nodes().size() + f.mesh().ports().size() + f.frozen().triangles().size();
            var tight = new SparseFinalHydrology.Limits(2_000, 4_000, geometry + 8, 96, 1e-10, 100);
            // Each list individually fits; their combined ownership plus geometry does not.
            exhaustedBeforeOwnership(solve(f, unreadable(4), unreadable(4), tight, scalar));
            var nodeCap = new SparseFinalHydrology.Limits(1, 4_000, 2_000_000, 96, 1e-10, 100);
            exhaustedBeforeOwnership(solve(f, unreadable(1), unreadable(1), nodeCap, scalar));
            var triangleCap = new SparseFinalHydrology.Limits(2_000, 1, 2_000_000, 96, 1e-10, 100);
            exhaustedBeforeOwnership(solve(f, unreadable(1), unreadable(1), triangleCap, scalar));
            try {
                PlanningCancellation.run(() -> true, () -> solve(f, hugeReceipts, hugeBoundary, LIMITS, scalar));
                throw new AssertionError("Oversized inventory bypassed cancellation");
            } catch (PlanningCancellation.Cancelled expected) { checks++; }
            for (var receipts : List.of(List.<SparseFinalHydrology.WaterReceipt>of(),
                    Arrays.<SparseFinalHydrology.WaterReceipt>asList((SparseFinalHydrology.WaterReceipt) null))) {
                try {
                    if (receipts.isEmpty()) solve(f, null, List.of(), LIMITS, scalar);
                    else solve(f, receipts, List.of(), LIMITS, scalar);
                    throw new AssertionError("Null inventory accepted");
                } catch (NullPointerException expected) { checks++; }
            }
        }
        var retried = compareSolve(f, List.of(), List.of(), LIMITS);
        check(retried.status() == SparseFinalHydrology.Status.COMPLETE, "clean retry after preflight refusal");
        System.out.println("FINAL_WATER_OWNERSHIP_OK huge_list_elements_read=0 combined_long_size=true geometry_caps=true");
    }
    private static <T> List<T> unreadable(int size) {
        return new AbstractList<>() {
            @Override public int size() { return size; }
            @Override public T get(int index) { throw new AssertionError("Ownership traversed a rejected inventory"); }
            @Override public Object[] toArray() { throw new AssertionError("Ownership copied a rejected inventory"); }
        };
    }
    private static void exhaustedBeforeOwnership(SparseFinalHydrology.Result result) {
        check(result.status() == SparseFinalHydrology.Status.UNKNOWN
                && result.reason() == SparseFinalHydrology.UnknownReason.WORK_EXHAUSTED,
                "preflight refuses oversize as work exhaustion");
        check(result.workConsumed() == 1 && !result.publicationAuthorized(), "preflight charges entry only and authorizes nothing");
    }
    private static SparseFinalHydrology.Result compareSolve(SparseFinalHydrologyTest.Fixture f,
            List<SparseFinalHydrology.WaterReceipt> receipts, List<SparseFinalHydrology.BoundarySupport> boundary,
            SparseFinalHydrology.Limits limits) {
        var a = solve(f, receipts, boundary, limits, false); var b = solve(f, receipts, boundary, limits, true);
        check(a.fingerprint().equals(b.fingerprint()), "complete solve identity including work/status/detail/polygon/ledger");
        check(a.status() == b.status() && a.reason() == b.reason() && a.detail().equals(b.detail()), "refusal semantics");
        check(a.workConsumed() == b.workConsumed(), "unchanged structural work and cancellation sites");
        if (a.status() == SparseFinalHydrology.Status.COMPLETE) {
            check(a.ledger().equals(b.ledger()) && a.lakes().equals(b.lakes())
                    && a.exports().equals(b.exports()) && a.wetTriangles().equals(b.wetTriangles()), "exact physical results");
            for (var n : f.execution().nodes()) check(a.sample(n.xMetres(), n.zMetres()).equals(b.sample(n.xMetres(), n.zMetres())), "water query parity");
        }
        return b;
    }

    private static void measureKernel() {
        var probes = new Probe[512]; var random = new Random(73);
        for (int i = 0; i < probes.length; i++) probes[i] = probe(-32, 16, 8, 8,
                random.nextDouble() * 20, random.nextDouble() * 20, random.nextDouble() * 20, random.nextDouble() * 24);
        var bean = ManagementFactory.getThreadMXBean() instanceof ThreadMXBean b && b.isThreadAllocatedMemorySupported() ? b : null;
        if (bean != null && !bean.isThreadAllocatedMemoryEnabled()) bean.setThreadAllocatedMemoryEnabled(true);
        int count = 200_000;
        for (int i = 0; i < 4; i++) { measure(probes, count, false, bean); measure(probes, count, true, bean); }
        var ref = new Cost[8]; var direct = new Cost[8];
        for (int i = 0; i < ref.length; i++) {
            if ((i & 1) == 0) { ref[i] = measure(probes, count, false, bean); direct[i] = measure(probes, count, true, bean); }
            else { direct[i] = measure(probes, count, true, bean); ref[i] = measure(probes, count, false, bean); }
            bits(ref[i].sum, direct[i].sum, "measured sum parity");
        }
        System.out.println("FINAL_WATER_VOLUME_COST queries=" + count + " warmup_pairs=4 measured_pairs=8 alternating=true"
                + " reference_ns=" + Arrays.toString(Arrays.stream(ref).mapToLong(Cost::nanos).toArray())
                + " scalar_ns=" + Arrays.toString(Arrays.stream(direct).mapToLong(Cost::nanos).toArray())
                + " reference_thread_bytes=" + Arrays.toString(Arrays.stream(ref).mapToLong(Cost::bytes).toArray())
                + " scalar_thread_bytes=" + Arrays.toString(Arrays.stream(direct).mapToLong(Cost::bytes).toArray())
                + " full_planner=false native=false client=false retained_heap=UNMEASURED");
    }
    private static Cost measure(Probe[] probes, int count, boolean scalar, ThreadMXBean bean) {
        long thread = Thread.currentThread().threadId();
        long beforeBytes = bean == null ? -1 : bean.getThreadAllocatedBytes(thread);
        long before = System.nanoTime(); double sum = 0;
        for (int i = 0; i < count; i++) { var p = probes[i & (probes.length - 1)]; sum += scalar ? scalar(p) : reference(p); }
        long elapsed = System.nanoTime() - before;
        long bytes = bean == null ? -1 : bean.getThreadAllocatedBytes(thread) - beforeBytes;
        sink = sum; return new Cost(elapsed, bytes, sum);
    }
    private static void measureCompleteSolve() {
        var f = SparseFinalHydrologyTest.doubleBowl();
        var boundary = SparseFinalHydrologyTest.walls(f, 20);
        var receipts = List.of(SparseFinalHydrologyTest.receipt(f, "measured-left", "c/0/0", 1),
                SparseFinalHydrologyTest.receipt(f, "measured-right", "c/1/0", .3));
        var result = compareSolve(f, receipts, boundary, LIMITS);
        check(result.status() == SparseFinalHydrology.Status.COMPLETE && !result.lakes().isEmpty(),
                "measured complete solve has positive stored water: " + result.reason() + ": " + result.detail());
        var bean = ManagementFactory.getThreadMXBean() instanceof ThreadMXBean b && b.isThreadAllocatedMemorySupported() ? b : null;
        if (bean != null && !bean.isThreadAllocatedMemoryEnabled()) bean.setThreadAllocatedMemoryEnabled(true);
        int count = 64;
        for (int i = 0; i < 6; i++) {
            measureSolve(f, receipts, boundary, count, false, bean);
            measureSolve(f, receipts, boundary, count, true, bean);
        }
        var ref = new Cost[8]; var direct = new Cost[8];
        for (int i = 0; i < ref.length; i++) {
            if ((i & 1) == 0) {
                ref[i] = measureSolve(f, receipts, boundary, count, false, bean);
                direct[i] = measureSolve(f, receipts, boundary, count, true, bean);
            } else {
                direct[i] = measureSolve(f, receipts, boundary, count, true, bean);
                ref[i] = measureSolve(f, receipts, boundary, count, false, bean);
            }
            bits(ref[i].sum, direct[i].sum, "measured complete-solve sum parity");
        }
        System.out.println("FINAL_WATER_SOLVE_COST solves=" + count + " triangles=" + f.frozen().triangles().size()
                + " work_per_solve=" + result.workConsumed() + " warmup_pairs=6 measured_pairs=8 alternating=true"
                + " reference_ns=" + Arrays.toString(Arrays.stream(ref).mapToLong(Cost::nanos).toArray())
                + " scalar_ns=" + Arrays.toString(Arrays.stream(direct).mapToLong(Cost::nanos).toArray())
                + " reference_thread_bytes=" + Arrays.toString(Arrays.stream(ref).mapToLong(Cost::bytes).toArray())
                + " scalar_thread_bytes=" + Arrays.toString(Arrays.stream(direct).mapToLong(Cost::bytes).toArray())
                + " upstream_planning=false native=false client=false retained_heap=UNMEASURED");
    }
    private static Cost measureSolve(SparseFinalHydrologyTest.Fixture f,
            List<SparseFinalHydrology.WaterReceipt> receipts, List<SparseFinalHydrology.BoundarySupport> boundary,
            int count, boolean scalar, ThreadMXBean bean) {
        long thread = Thread.currentThread().threadId();
        long beforeBytes = bean == null ? -1 : bean.getThreadAllocatedBytes(thread);
        long before = System.nanoTime(); double sum = 0;
        for (int i = 0; i < count; i++) {
            var result = solve(f, receipts, boundary, LIMITS, scalar);
            if (result.status() != SparseFinalHydrology.Status.COMPLETE) throw new AssertionError(result.detail());
            sum += result.ledger().continuousTriangleStorageCubicMetres();
        }
        long elapsed = System.nanoTime() - before;
        long bytes = bean == null ? -1 : bean.getThreadAllocatedBytes(thread) - beforeBytes;
        sink = sum; return new Cost(elapsed, bytes, sum);
    }
    private static void bits(double a, double b, String context) {
        check(Double.doubleToRawLongBits(a) == Double.doubleToRawLongBits(b), context + ": " + a + " != " + b);
    }
    private static void rejects(Runnable action) {
        checks++; try { action.run(); throw new AssertionError("Nonfinite quantity accepted"); }
        catch (IllegalArgumentException expected) { }
    }
    private static void check(boolean condition, String context) { checks++; if (!condition) throw new AssertionError(context); }
}
