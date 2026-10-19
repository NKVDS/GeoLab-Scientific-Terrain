package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Analytic physical cut cells; prescribed fixtures do not establish natural
 * closure, lithological placement, granular identity or native authority. */
public final class SparseFinalPhaseColumnPlanTest {
    private static long checks;
    private static final SparseFinalPhaseColumnPlan.Limits LIMITS = new SparseFinalPhaseColumnPlan.Limits(100, 1_000_000);
    private static final SparseFinalHydrology.Limits WATER = new SparseFinalHydrology.Limits(2000, 4000, 2_000_000, 96, 1e-10, 6143);

    public static void main(String[] args) throws Exception {
        flatAndFullHeight();
        analyticBowl();
        mixedLakes();
        var f = reshape(SparseFinalHydrologyTest.square(-2, -2, 4, 0, 0, false), 0, 0, 0, .5, false);
        var water = solve(f, 4 * (6.5 - .5 - 8.0 / 3), 20);
        var baseline = SparseFinalPhaseColumnPlan.compile(water, -2, -2, LIMITS);
        refusalAndBudgets(water, baseline);
        cancellationAndOwnership(water, baseline);
        pureIntervalParityAndCost();
        System.out.println("SPARSE_FINAL_PHASE_COLUMN_PLAN_OK checks=" + checks
                + " same_bed_four_phase=true analytical_oracles=true native_envelope_partition=true"
                + " partial_cells_preserved=true material_identity=false native=false publication=false"
                + " full_visible_chunks_per_second=UNMEASURED");
    }

    private static void flatAndFullHeight() {
        for (int datum : new int[]{TallWorldSpec.NATURAL_MIN_Y, -32, 1600, TallWorldSpec.NATURAL_MAX_Y - 10}) {
            var f = reshape(SparseFinalHydrologyTest.square(-2, -2, 4, 0, 0, false), 0, 0, datum, 2.25, true);
            // One square is four square metres. Sediment solid fraction is0.75.
            var water = solve(f, 4 * 1.5, datum + 8);
            var plan = SparseFinalPhaseColumnPlan.compile(water, -2, -2, LIMITS).requireComplete();
            var a = plan.accounting();
            close(a.coveredAreaSquareMetres(), 1, "complete unit footprint");
            close(a.rockBulkInNativeEnvelopeCubicMetres(), datum - TallWorldSpec.MIN_Y, "rock integrated from actual native base");
            close(a.sedimentBulkCubicMetres(), 2.25, "physical sediment bulk");
            close(a.sedimentSolidCubicMetres(), 2.25 * .75, "solid is not confused with porous bulk");
            close(a.waterCubicMetres(), 1.5, "finite continuous water");
            close(a.airInNativeEnvelopeCubicMetres(), TallWorldSpec.MIN_Y + TallWorldSpec.HEIGHT - datum - 3.75, "air is the actual remaining envelope");
            expected(plan, datum - 1, 1, 0, 0, 0, SparseFinalPhaseColumnPlan.Phase.ROCK);
            expected(plan, datum, 0, 1, 0, 0, SparseFinalPhaseColumnPlan.Phase.SEDIMENT);
            expected(plan, datum + 1, 0, 1, 0, 0, SparseFinalPhaseColumnPlan.Phase.SEDIMENT);
            expected(plan, datum + 2, 0, .25, .75, 0, null);
            expected(plan, datum + 3, 0, 0, .75, .25, null);
            expected(plan, datum + 4, 0, 0, 0, 1, SparseFinalPhaseColumnPlan.Phase.AIR);
            double rock = 0, sediment = 0, liquid = 0, air = 0;
            for (int y = TallWorldSpec.MIN_Y; y < TallWorldSpec.MIN_Y + TallWorldSpec.HEIGHT; y++) {
                var cell = plan.measureCube(y, 100_000).requireComplete();
                close(cell.totalBulkCubicMetres(), 1, "every cube partitions independently without top-up");
                rock += cell.rockBulkCubicMetres(); sediment += cell.sedimentBulkCubicMetres();
                liquid += cell.waterCubicMetres(); air += cell.airCubicMetres();
            }
            close(rock, a.rockBulkInNativeEnvelopeCubicMetres(), "all cube rock sums to column");
            close(sediment, a.sedimentBulkCubicMetres(), "all cube sediment sums to column");
            close(liquid, a.waterCubicMetres(), "all cube water sums to physical finite column");
            close(air, a.airInNativeEnvelopeCubicMetres(), "all cube air sums to column");
            var dry = solve(f, 0, datum + 8);
            var dryPlan = SparseFinalPhaseColumnPlan.compile(dry, -2, -2, LIMITS).requireComplete();
            expected(dryPlan, datum + 2, 0, .25, 0, .75, null);
            expected(dryPlan, datum + 3, 0, 0, 0, 1, SparseFinalPhaseColumnPlan.Phase.AIR);
            var deep = solve(f, 4 * 2.75, datum + 8);
            expected(SparseFinalPhaseColumnPlan.compile(deep, -2, -2, LIMITS).requireComplete(),
                    datum + 3, 0, 0, 1, 0, SparseFinalPhaseColumnPlan.Phase.WATER);
        }
    }

    private static void analyticBowl() {
        // Each quarter bowl has bed4*max(u,v), u,v in[0,1]. Its positive
        // depth integral V(h)=h^3/48 below rim4, and h-8/3 above it.
        for (int datum : new int[]{-32, 0, 1600}) for (double sediment : new double[]{0, .125, 1.5}) {
            var f = reshape(SparseFinalHydrologyTest.square(-2, -2, 4, 0, 0, false), 0, 0, datum, sediment, false);
            for (double head : new double[]{sediment + .5, sediment + 2, sediment + 6.5}) {
                var water = solve(f, 4 * bowlVolume(head - sediment), datum + 20);
                for (int z = -2; z < 0; z++) for (int x = -2; x < 0; x++) {
                    var plan = SparseFinalPhaseColumnPlan.compile(water, x, z, LIMITS).requireComplete();
                    var integral = f.frozen().finalField().integrateFootprint(x, z);
                    close(plan.accounting().rockBulkInNativeEnvelopeCubicMetres(), datum + 8.0 / 3 - TallWorldSpec.MIN_Y, "analytical inclined bed integral");
                    close(plan.accounting().sedimentBulkCubicMetres(), sediment, "constant thickness survives inclined bed");
                    close(plan.accounting().sedimentSolidCubicMetres(), integral.sedimentSolidCubicMetres(1), "independent existing frozen-field solid integral");
                    close(plan.accounting().waterCubicMetres(), bowlVolume(head - sediment), "analytical shoreline-clipped water");
                    close(plan.accounting().waterCubicMetres(), water.footprint(x, z, n -> { }).waterCubicMetres(), "independent water footprint implementation");
                    double sum = 0;
                    for (int y = datum - 1; y <= datum + 9; y++) {
                        double q = y - datum;
                        double bedAir = bowlVolume(q + 1) - bowlVolume(q);
                        double topAir = bowlVolume(q + 1 - sediment) - bowlVolume(q - sediment);
                        double liquid = bowlVolume(Math.min(q + 1, head) - sediment) - bowlVolume(Math.min(q, head) - sediment);
                        var cell = plan.measureCube(y, 100_000).requireComplete();
                        close(cell.rockBulkCubicMetres(), 1 - bedAir, "independent analytical inclined rock cut");
                        close(cell.sedimentBulkCubicMetres(), bedAir - topAir, "independent analytical inclined sediment cut");
                        close(cell.waterCubicMetres(), liquid, "independent analytical finite-head cube cut");
                        close(cell.airCubicMetres(), topAir - liquid, "independent analytical residual air");
                        close(cell.totalBulkCubicMetres(), 1, "inclined phases exactly partition one footprint");
                        sum += cell.waterCubicMetres();
                        if (cell.completePhase().isPresent()) {
                            var p = cell.completePhase().orElseThrow();
                            close(p == SparseFinalPhaseColumnPlan.Phase.ROCK ? cell.rockBulkCubicMetres()
                                    : p == SparseFinalPhaseColumnPlan.Phase.SEDIMENT ? cell.sedimentBulkCubicMetres()
                                    : p == SparseFinalPhaseColumnPlan.Phase.WATER ? cell.waterCubicMetres() : cell.airCubicMetres(),
                                    1, "conservative full-phase label never hides a mixed cell");
                        }
                    }
                    close(sum, plan.accounting().waterCubicMetres(), "sliced analytical bowl water equals unsliced water");
                }
            }
        }
    }

    private static double bowlVolume(double head) {
        return head <= 0 ? 0 : head < 4 ? head * head * head / 48 : head - 8.0 / 3;
    }

    private static void mixedLakes() {
        var f = reshape(SparseFinalHydrologyTest.doubleBowl(), .5, .5, 0, 0, false);
        double head = 1.5, each = (1.0 / 60 + 1.0 / 12 + 1.0 / 60 + 1.0 / 300) * head * head * head;
        var water = SparseFinalHydrology.solveBound(f.id(), f.mesh(), f.plan(), f.execution(), f.frozen(),
                List.of(SparseFinalHydrologyTest.receipt(f, "lake-a", "c/0/0", each),
                        SparseFinalHydrologyTest.receipt(f, "lake-b", "c/1/0", each)), List.of(), WATER);
        water.requireComplete();
        check(water.lakes().size() == 2, "equal-head real pools are distinct");
        var plan = SparseFinalPhaseColumnPlan.compile(water, -2, -1, LIMITS).requireComplete();
        double sum = 0;
        for (int y = 0; y < 3; y++) {
            var cell = plan.measureCube(y, 100_000).requireComplete();
            if (cell.waterCubicMetres() > 0) {
                check(cell.waterByLakeCubicMetres().size() == 2, "two lakes retain separate per-cube physical inventories");
                check(!cell.completePhase().equals(java.util.Optional.of(SparseFinalPhaseColumnPlan.Phase.WATER)), "no fictitious full uniform water across two pools");
            }
            sum += cell.waterCubicMetres();
        }
        close(sum, water.footprint(-2, -1, n -> { }).waterCubicMetres(), "two actual pools agree with independent local footprint integration");
    }

    private static void refusalAndBudgets(SparseFinalHydrology.Result water, SparseFinalPhaseColumnPlan.Outcome baseline) {
        check(SparseFinalPhaseColumnPlan.compile(water, -3, -2, LIMITS).reason() == SparseFinalPhaseColumnPlan.Reason.SUPPORT_UNKNOWN, "no exterior extrapolation");
        var limited = SparseFinalPhaseColumnPlan.compile(water, -2, -2, new SparseFinalPhaseColumnPlan.Limits(1, 1_000_000));
        check(limited.plan().isEmpty() && limited.reason() == SparseFinalPhaseColumnPlan.Reason.STRUCTURE_LIMIT, "candidate limit before retention including tangent candidates");
        for (long limit : new long[]{1, baseline.workConsumed() / 2, baseline.workConsumed() - 1}) {
            var result = SparseFinalPhaseColumnPlan.compile(water, -2, -2, new SparseFinalPhaseColumnPlan.Limits(100, limit));
            check(result.plan().isEmpty() && result.reason() == SparseFinalPhaseColumnPlan.Reason.WORK_EXHAUSTED && result.workConsumed() <= limit, "single compile budget never returns partial ownership");
        }
        check(SparseFinalPhaseColumnPlan.compile(water, -2, -2, new SparseFinalPhaseColumnPlan.Limits(100, baseline.workConsumed())).requireComplete()
                .fingerprint().equals(baseline.requireComplete().fingerprint()), "exact measured compile budget");
        var plan = baseline.requireComplete(); var measured = plan.measureCube(3, 100_000);
        for (long limit : new long[]{1, measured.workConsumed() / 2, measured.workConsumed() - 1}) {
            var result = plan.measureCube(3, limit);
            check(result.cube().isEmpty() && result.reason() == SparseFinalPhaseColumnPlan.Reason.WORK_EXHAUSTED && result.workConsumed() <= limit, "one bounded mixed-cube measurement, no partial volume authority");
        }
        check(plan.measureCube(3, measured.workConsumed()).requireComplete().equals(measured.requireComplete()), "exact measured cube allowance");
        rejects(IllegalArgumentException.class, () -> plan.measureCube(TallWorldSpec.MIN_Y - 1, 100_000));
        rejects(IllegalArgumentException.class, () -> plan.measureCube(TallWorldSpec.MIN_Y + TallWorldSpec.HEIGHT, 100_000));
        rejects(IllegalArgumentException.class, () -> plan.measureCube(0, 0));
        var f = SparseFinalHydrologyTest.square(-2, -2, 4, 0, 0, false);
        var unknown = SparseFinalHydrology.solveBound(f.id(), f.mesh(), f.plan(), f.execution(), f.frozen(),
                List.of(SparseFinalHydrologyTest.receipt(f, "unclosed", "c/0/0", 100)), List.of(), WATER);
        check(SparseFinalPhaseColumnPlan.compile(unknown, -2, -2, LIMITS).reason() == SparseFinalPhaseColumnPlan.Reason.WATER_UNKNOWN, "unknown water does not imply dry geometry");
    }

    private static void cancellationAndOwnership(SparseFinalHydrology.Result water, SparseFinalPhaseColumnPlan.Outcome baseline) throws Exception {
        var plan = baseline.requireComplete(); var expected = plan.measureCube(3, 100_000).requireComplete();
        for (Runnable operation : List.<Runnable>of(() -> SparseFinalPhaseColumnPlan.compile(water, -2, -2, LIMITS), () -> plan.measureCube(3, 100_000))) {
            var count = new AtomicInteger();
            PlanningCancellation.run(() -> { count.incrementAndGet(); return false; }, () -> { operation.run(); return true; });
            check(count.get() > 8, "observed internal cancellation checkpoints");
            for (int at : new int[]{1, count.get() / 2, count.get() - 1}) {
                var sites = new AtomicInteger();
                rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> sites.incrementAndGet() >= at, () -> { operation.run(); return true; }));
            }
        }
        check(SparseFinalPhaseColumnPlan.compile(water, -2, -2, LIMITS).requireComplete().fingerprint().equals(plan.fingerprint()), "cancelled compile leaves no spending state");
        check(plan.measureCube(3, 100_000).requireComplete().equals(expected), "cancelled cut leaves immutable geometry untouched");
        rejects(UnsupportedOperationException.class, () -> expected.waterByLakeCubicMetres().clear());
        check(!plan.publicationAuthorized() && !plan.grainOrMaterialIdentityResolved() && !plan.nativeBlockQuantizationPerformed()
                && !expected.publicationAuthorized(), "phase geometry is not permission to publish a Minecraft block");
        try (var pool = Executors.newFixedThreadPool(2)) {
            var jobs = List.<java.util.concurrent.Callable<SparseFinalPhaseColumnPlan.Cube>>of(
                    () -> plan.measureCube(3, 100_000).requireComplete(), () -> plan.measureCube(3, 100_000).requireComplete());
            for (var future : pool.invokeAll(jobs)) check(future.get().equals(expected), "concurrent immutable phase cuts");
        }
        ownership(plan, Collections.newSetFromMap(new IdentityHashMap<>()));
    }

    private static volatile long costChecksum;
    private record Cost(double milliseconds, long allocatedBytes, long checksum) { }
    private static void pureIntervalParityAndCost() {
        var plans = new ArrayList<SparseFinalPhaseColumnPlan.Plan>();
        for (boolean flat : new boolean[]{false, true}) for (int datum : new int[]{-32, 1600}) {
            var f = reshape(SparseFinalHydrologyTest.square(-2, -2, 4, 0, 0, false), 0, 0, datum, 2.25, flat);
            var water = solve(f, flat ? 4 * 2.75 : 4 * bowlVolume(6.5), datum + 20);
            plans.add(SparseFinalPhaseColumnPlan.compile(water, -2, -2, LIMITS).requireComplete());
        }
        for (var plan : plans) {
            rejects(UnsupportedOperationException.class, () -> plan.pureIntervals().clear());
            check(plan.pureIntervals().size() <= 4, "bounded run representation, not8192 retained cube objects");
            int previous = TallWorldSpec.MIN_Y;
            for (var interval : plan.pureIntervals()) {
                check(interval.minY() >= previous, "pure intervals are ordered and disjoint"); previous = interval.maxYExclusive();
            }
            for (int y = TallWorldSpec.MIN_Y; y < TallWorldSpec.MIN_Y + TallWorldSpec.HEIGHT; y++) {
                check(plan.measureCube(y, 100_000).requireComplete().equals(plan.measureCubeClipped(y, 100_000).requireComplete()),
                        "compiled pure runs preserve every clipped-reference cube bit, mixed cells retain original integration");
            }
            int deep = TallWorldSpec.MIN_Y;
            var baseline = plan.measureCube(deep, 100_000);
            check(baseline.workConsumed() <= 6, "deep intact occupancy bypasses repeated geometric clipping");
            check(plan.measureCube(deep, baseline.workConsumed() - 1).cube().isEmpty(), "pure fast path still enforces work budget");
            check(plan.measureCube(deep, baseline.workConsumed()).requireComplete().equals(baseline.requireComplete()), "pure fast-path exact budget");
        }
        var bean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        if (!bean.isThreadAllocatedMemorySupported()) throw new IllegalStateException("Allocation counter unavailable");
        if (!bean.isThreadAllocatedMemoryEnabled()) bean.setThreadAllocatedMemoryEnabled(true);
        for (int warm = 0; warm < 3; warm++) { cost(plans, false, bean); cost(plans, true, bean); }
        var reference = new ArrayList<Cost>(); var compiled = new ArrayList<Cost>();
        for (int round = 0; round < 6; round++) {
            for (int offset = 0; offset < 2; offset++) {
                boolean fast = (round + offset) % 2 == 0;
                (fast ? compiled : reference).add(cost(plans, fast, bean));
            }
            check(reference.getLast().checksum() == compiled.getLast().checksum(), "timed pure/clipped outputs have exact raw-bit checksum parity");
        }
        System.out.println("JOINT_PHASE_COLUMN_COST columns=4 cubes_per_round=" + (4 * TallWorldSpec.HEIGHT)
                + " clipped_reference=" + reference + " compiled_intervals=" + compiled + " checksum=" + costChecksum
                + " includes_preparation=false retained_heap=false native=false live_world=false full_chunks_per_second=UNMEASURED");
    }
    private static Cost cost(List<SparseFinalPhaseColumnPlan.Plan> plans, boolean compiled, com.sun.management.ThreadMXBean bean) {
        long thread = Thread.currentThread().threadId(), allocation = bean.getThreadAllocatedBytes(thread), start = System.nanoTime(), checksum = 0;
        for (var plan : plans) for (int y = TallWorldSpec.MIN_Y; y < TallWorldSpec.MIN_Y + TallWorldSpec.HEIGHT; y++) {
            var cell = (compiled ? plan.measureCube(y, 100_000) : plan.measureCubeClipped(y, 100_000)).requireComplete();
            checksum = 31 * checksum + Double.doubleToRawLongBits(cell.rockBulkCubicMetres());
            checksum = 31 * checksum + Double.doubleToRawLongBits(cell.sedimentBulkCubicMetres());
            checksum = 31 * checksum + Double.doubleToRawLongBits(cell.waterCubicMetres());
            checksum = 31 * checksum + Double.doubleToRawLongBits(cell.airCubicMetres());
        }
        var result = new Cost((System.nanoTime() - start) / 1e6, bean.getThreadAllocatedBytes(thread) - allocation, checksum);
        costChecksum = checksum; return result;
    }

    static SparseFinalHydrologyTest.Fixture reshape(SparseFinalHydrologyTest.Fixture f, double dx, double dz, int datum, double sediment, boolean flat) {
        var nodes = f.mesh().nodes().stream().map(n -> new SparseLandscapeEvolution.Node(n.id(), n.xMetres() + dx, n.zMetres() + dz,
                n.areaSquareMetres(), datum + (flat ? 0 : n.bedrockYMetres()), sediment, .25, 0, 1, n.parameters())).toList();
        var ports = new ArrayList<SparseLandscapeEvolution.BoundaryPort>();
        for (var p : f.mesh().ports()) ports.add(SparseLandscapeEvolution.BoundaryPort.noFlux(p.id(), p.canonicalContractId(),
                new SparseLandscapeEvolution.Endpoint(p.inside().nodeId(), p.inside().xMetres() + dx, p.inside().zMetres() + dz),
                new SparseLandscapeEvolution.Endpoint(p.outside().nodeId(), p.outside().xMetres() + dx, p.outside().zMetres() + dz)));
        var mesh = new SparseLandscapeEvolution.Mesh(f.mesh().context(), nodes, f.mesh().edges(), f.mesh().boundaryNodeIds(), ports,
                f.mesh().disjointAreaEvidence(), true, f.mesh().completeBoundaryEvidence());
        var result = SparseLandscapeEvolution.evolve(mesh, f.plan()); result.requireComplete();
        var frozen = SparseHistoryReconstruction.freeze(mesh, f.plan(), result, f.frozen().triangles());
        return new SparseFinalHydrologyTest.Fixture(NaturalDigests.digest("phase-analytic-fixture", mesh.fingerprint(), result.fingerprint()), mesh, f.plan(), result, frozen);
    }

    static SparseFinalHydrology.Result solve(SparseFinalHydrologyTest.Fixture f, double amount, double maximumHead) {
        var result = SparseFinalHydrology.solveBound(f.id(), f.mesh(), f.plan(), f.execution(), f.frozen(),
                amount == 0 ? List.of() : List.of(SparseFinalHydrologyTest.receipt(f, "finite-phase-stock", "c/0/0", amount)),
                SparseFinalHydrologyTest.walls(f, maximumHead), WATER);
        result.requireComplete(); return result;
    }

    private static void expected(SparseFinalPhaseColumnPlan.Plan plan, int y, double rock, double sediment, double water, double air,
                                 SparseFinalPhaseColumnPlan.Phase phase) {
        var cell = plan.measureCube(y, 100_000).requireComplete();
        check(cell.x() == plan.x() && cell.z() == plan.z() && cell.y() == y && cell.planFingerprint().equals(plan.fingerprint()), "exact spatial and physical binding");
        close(cell.rockBulkCubicMetres(), rock, "analytical flat rock"); close(cell.sedimentBulkCubicMetres(), sediment, "analytical flat sediment");
        close(cell.waterCubicMetres(), water, "analytical flat water"); close(cell.airCubicMetres(), air, "analytical flat air");
        check(cell.completePhase().equals(java.util.Optional.ofNullable(phase)), "pure-phase classification must use entire footprint");
    }

    private static void ownership(Object value, Set<Object> seen) throws Exception {
        if (value == null || !seen.add(value)) return;
        if (value instanceof Map<?, ?> m) { for (var e : m.entrySet()) { ownership(e.getKey(), seen); ownership(e.getValue(), seen); } return; }
        if (value instanceof Iterable<?> it) { for (var e : it) ownership(e, seen); return; }
        if (value instanceof java.util.Optional<?> o) { if (o.isPresent()) ownership(o.orElseThrow(), seen); return; }
        var type = value.getClass();
        check(!(value instanceof SparseFinalHydrology.Result) && !(value instanceof SparseHistoryReconstruction.FrozenField)
                && !(value instanceof SparseLandscapeEvolution.Mesh) && !(value instanceof SparseLandscapeEvolution.Result)
                && !Set.of("Work", "Solver", "Builder", "Search").contains(type.getSimpleName()), "phase plan retains only local geometry, not parent solver or field");
        if (type.getName().startsWith("com.geolab")) for (var field : type.getDeclaredFields()) if (!Modifier.isStatic(field.getModifiers())) {
            field.setAccessible(true); ownership(field.get(value), seen);
        }
    }
    private static void check(boolean condition, String detail) { checks++; if (!condition) throw new AssertionError(detail); }
    private static void close(double actual, double expected, String detail) {
        check(Math.abs(actual - expected) <= 1e-8 * Math.max(1, Math.abs(expected)), detail + ": " + actual + " != " + expected);
    }
    private static void rejects(Class<? extends Throwable> type, Runnable action) {
        try { action.run(); } catch (Throwable failure) { check(type.isInstance(failure), "Expected " + type + ", got " + failure); return; }
        throw new AssertionError("Expected " + type);
    }
}
