package com.geolab.worldgen.natural;

import com.geolab.worldgen.metre.StagedMetrePatch;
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

/** Local exact volume partitions and conservative full-cube native intents.
 * Laboratory containment is declared, not claimed as natural world closure. */
public final class SparseFinalWaterVoxelPlanTest {
    private static long checks;
    private static final SparseFinalHydrology.Limits WATER = new SparseFinalHydrology.Limits(2000, 4000, 2_000_000, 96, 1e-10, 100);
    private static final SparseFinalWaterVoxelPlan.Limits LIMITS = new SparseFinalWaterVoxelPlan.Limits(100, 100_000, 1_000_000);
    private static final StagedMetrePatch.Bounds BOUNDS = new StagedMetrePatch.Bounds(-2, -2, 2, 2);
    public static void main(String[] args) throws Exception {
        var f = SparseFinalHydrologyTest.square(-2, -2, 4, 0, 0, false);
        var water = solve(f, 6.5);
        var outcome = SparseFinalWaterVoxelPlan.compile(water, BOUNDS, LIMITS);
        var plan = outcome.requireComplete();
        check(plan.columns().size() == 4 && plan.accounting().fullUnitVoxelCubes() == 8, "actual full cube intents, not a whole-lake credit per column");
        close(plan.accounting().observedContinuousWaterCubicMetres(), 4 * (6.5 - 8.0 / 3), "independent analytical complete bowl volume");
        close(plan.accounting().observedContinuousWaterCubicMetres(), water.ledger().continuousTriangleStorageCubicMetres(), "all disjoint metre footprints partition one actual lake");
        double partitioned = 0; long cubes = 0;
        for (var column : plan.columns()) {
            var p = column.physical(); var range = column.range().orElseThrow();
            check(p.resultFingerprint().equals(water.fingerprint()) && p.finalGeometryFingerprint().equals(water.finalGeometryFingerprint()), "exact water/final bed bindings");
            check(range.minY() == 4 && range.maxYExclusive() == 6, "whole source-triangle bed bound and real head, no centre-depth inference");
            check(p.waterByLakeCubicMetres().size() == 1 && p.uniformLakeId().orElseThrow().equals(range.lakeId()), "only actual uniform physical lake can authorize a full prism");
            close(p.waterCubicMetres(), 6.5 - 8.0 / 3, "independent quarter-bowl footprint volume");
            close(column.unrepresentedWaterCubicMetres(), p.waterCubicMetres() - range.voxels(), "unrepresented water is explicit, not a hidden source or loss");
            for (int y = range.minY(); y < range.maxYExclusive(); y++) {
                check(y >= 4 && y + 1 <= 6.5, "whole cube above every true triangle bed and below real lake head");
            }
            var single = SparseFinalWaterVoxelPlan.compile(water, new StagedMetrePatch.Bounds(p.x(), p.z(), 1, 1), LIMITS).requireComplete();
            check(single.columns().getFirst().equals(column), "request tiling cannot alter local inventory or quantization");
            partitioned += single.accounting().observedContinuousWaterCubicMetres(); cubes += single.accounting().fullUnitVoxelCubes();
        }
        close(partitioned, plan.accounting().observedContinuousWaterCubicMetres(), "one request or four requests partitions the same physical volume");
        check(cubes == plan.accounting().fullUnitVoxelCubes(), "coordinate-disjoint requests never multiply the whole lake stock");
        close(plan.accounting().unrepresentedContinuousWaterCubicMetres() + cubes, partitioned, "local quantization accounting closes without correction");
        check(!plan.publicationAuthorized() && !plan.nativeSolidCompatibilityProved() && !plan.fluidDynamicsVolumeConserved(), "occupancy cubes do not imply native solid compatibility or fluid dynamics mass law");
        shallowDryAndMissingSupport(f);
        mixedLakesAndVerticalDatum();
        boundsBudgetsAndCancellation(water, outcome);
        orderOwnershipAndConcurrency(water, plan);
        System.out.println("SPARSE_FINAL_WATER_VOXEL_PLAN_OK checks=" + checks + " physical_m3=" + plan.accounting().observedContinuousWaterCubicMetres()
                + " full_cubes=" + cubes + " unrepresented_m3=" + plan.accounting().unrepresentedContinuousWaterCubicMetres()
                + " exact_footprint_partition=true conservative_source_triangle_bounds=true laboratory_fixture=true native_sections=false"
                + " publication=false fluid_mass_conservation=false full_visible_chunks_per_second=UNMEASURED");
    }
    private static void shallowDryAndMissingSupport(SparseFinalHydrologyTest.Fixture f) {
        var shallow = solve(f, 2); var p = SparseFinalWaterVoxelPlan.compile(shallow, BOUNDS, LIMITS).requireComplete();
        close(p.accounting().observedContinuousWaterCubicMetres(), 2.0 / 3, "shoreline-clipped water volume is not centre-sampled depth");
        check(shallow.sample(-1.5, -1.5).depthMetres() < 1e-8 && p.columns().getFirst().physical().waterCubicMetres() > .1,
                "actual positive partial-footprint water despite dry centre sample");
        check(p.accounting().fullUnitVoxelCubes() == 0, "sub-voxel water is not topped up into a source block");
        close(p.accounting().unrepresentedContinuousWaterCubicMetres(), 2.0 / 3, "all unrepresented subcell water stays accounted");
        var dry = SparseFinalHydrology.solveBound(f.id(), f.mesh(), f.plan(), f.execution(), f.frozen(), List.of(), List.of(), WATER);
        var d = SparseFinalWaterVoxelPlan.compile(dry, BOUNDS, LIMITS).requireComplete();
        check(d.accounting().fullUnitVoxelCubes() == 0 && d.accounting().observedContinuousWaterCubicMetres() == 0, "dry physical bed produces no water");
        var missing = SparseFinalWaterVoxelPlan.compile(shallow, new StagedMetrePatch.Bounds(-3, -2, 2, 2), LIMITS);
        check(missing.reason() == SparseFinalWaterVoxelPlan.Reason.SUPPORT_UNKNOWN && missing.plan().isEmpty(), "partial exterior footprint refuses the entire requested plan");
        var unknown = SparseFinalHydrology.solveBound(f.id(), f.mesh(), f.plan(), f.execution(), f.frozen(),
                List.of(SparseFinalHydrologyTest.receipt(f, "unclosed", "c/0/0", 100)), List.of(), WATER);
        check(SparseFinalWaterVoxelPlan.compile(unknown, BOUNDS, LIMITS).reason() == SparseFinalWaterVoxelPlan.Reason.WATER_UNKNOWN,
                "unclosed finite hydrology cannot mint native intents");
    }
    private static void boundsBudgetsAndCancellation(SparseFinalHydrology.Result water, SparseFinalWaterVoxelPlan.Outcome baseline) {
        for (var limit : List.of(new SparseFinalWaterVoxelPlan.Limits(1, 100_000, 1_000_000),
                new SparseFinalWaterVoxelPlan.Limits(100, 1, 1_000_000))) {
            var result = SparseFinalWaterVoxelPlan.compile(water, BOUNDS, limit);
            check(result.plan().isEmpty() && result.reason() == SparseFinalWaterVoxelPlan.Reason.STRUCTURE_LIMIT, "column/cube admission no partial plan");
        }
        for (long n : List.of(1L, baseline.workConsumed() / 2, baseline.workConsumed() - 1)) {
            var result = SparseFinalWaterVoxelPlan.compile(water, BOUNDS, new SparseFinalWaterVoxelPlan.Limits(100, 100_000, n));
            check(result.plan().isEmpty() && result.workConsumed() <= n, "one budget includes index traversal, actual clipping, volume and final ownership");
        }
        var exact = SparseFinalWaterVoxelPlan.compile(water, BOUNDS, new SparseFinalWaterVoxelPlan.Limits(100, 100_000, baseline.workConsumed()));
        check(exact.requireComplete().fingerprint().equals(baseline.requireComplete().fingerprint()), "exact measured work boundary, not arbitrary oversized allowance");
        rejects(IllegalArgumentException.class, () -> new StagedMetrePatch.Bounds(Integer.MAX_VALUE, 0, 2, 1),
                "existing bounds contract rejects coordinate overflow before compiler entry");
        var count = new AtomicInteger();
        PlanningCancellation.run(() -> { count.incrementAndGet(); return false; }, () -> SparseFinalWaterVoxelPlan.compile(water, BOUNDS, LIMITS));
        int checkpoints = count.get(); check(checkpoints > 6, "observed separate early/middle/late footprint checkpoints");
        for (int at : List.of(1, checkpoints / 2, checkpoints - 2)) {
            var sites = new AtomicInteger();
            rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> sites.incrementAndGet() >= at,
                    () -> SparseFinalWaterVoxelPlan.compile(water, BOUNDS, LIMITS)), "cancellation propagates, no partial approval");
        }
    }
    private static void mixedLakesAndVerticalDatum() {
        var f = translated(SparseFinalHydrologyTest.doubleBowl(), .5, .5, 0);
        // Four unit-area triangles with the centre at0 and rim pairs10/2,2/2,2/10,10/10.
        double head = 1.5, eachStock = (1.0 / 60 + 1.0 / 12 + 1.0 / 60 + 1.0 / 300) * head * head * head;
        var water = SparseFinalHydrology.solveBound(f.id(), f.mesh(), f.plan(), f.execution(), f.frozen(), List.of(
                SparseFinalHydrologyTest.receipt(f, "first-real-lake", "c/0/0", eachStock),
                SparseFinalHydrologyTest.receipt(f, "second-real-lake", "c/1/0", eachStock)), List.of(), WATER);
        water.requireComplete(); check(water.lakes().size() == 2, "independent below-saddle pools remain distinct physical lakes");
        for (var lake : water.lakes()) close(lake.surfaceYMetres(), head, "independent exact cubic two-bowl storage");
        var bounds = new StagedMetrePatch.Bounds(-2, -1, 1, 1);
        var column = SparseFinalWaterVoxelPlan.compile(water, bounds, LIMITS).requireComplete().columns().getFirst();
        check(column.physical().waterByLakeCubicMetres().size() == 2, "one real metre footprint intersects two distinct lake inventories");
        check(column.physical().waterByLakeCubicMetres().values().stream().allMatch(v -> v > 0), "both spatially separated shoreline slivers have positive measured water");
        check(column.physical().uniformLakeId().isEmpty() && column.physical().uniformHeadMetres().isEmpty()
                && column.range().isEmpty(), "equal heads in two different pools cannot authorize one fictitious uniform water prism");
        close(column.unrepresentedWaterCubicMetres(), column.physical().waterCubicMetres(), "mixed-footprint finite water stays explicit, never merged/topped-up");
        rejects(IllegalArgumentException.class, () -> translated(SparseFinalHydrologyTest.square(-2, -2, 4, 0, 0, false), 0, 0, TallWorldSpec.MIN_Y),
                "native construction reserve is not permission to introduce below-natural geological inputs");
        rejects(IllegalArgumentException.class, () -> translated(SparseFinalHydrologyTest.square(-2, -2, 4, 0, 0, false), 0, 0, TallWorldSpec.NATURAL_MAX_Y - 3),
                "geological rim must remain inside declared natural envelope");
        for (int datum : new int[]{TallWorldSpec.NATURAL_MIN_Y, -32, 1600, TallWorldSpec.NATURAL_MAX_Y - 10}) {
            var shifted = translated(SparseFinalHydrologyTest.square(-2, -2, 4, 0, 0, false), 0, 0, datum);
            var limits = new SparseFinalHydrology.Limits(2000, 4000, 2_000_000, 96, 1e-10, 6143);
            var w = SparseFinalHydrology.solveBound(shifted.id(), shifted.mesh(), shifted.plan(), shifted.execution(), shifted.frozen(),
                    List.of(SparseFinalHydrologyTest.receipt(shifted, "same-physical-stock", "c/0/0", 4 * (6.5 - 8.0 / 3))),
                    SparseFinalHydrologyTest.walls(shifted, datum + 8), limits);
            w.requireComplete(); var p = SparseFinalWaterVoxelPlan.compile(w, BOUNDS, LIMITS).requireComplete();
            check(p.accounting().fullUnitVoxelCubes() == 8, "integer vertical datum does not change discrete physical inventory");
            close(p.accounting().observedContinuousWaterCubicMetres(), 4 * (6.5 - 8.0 / 3), "natural-envelope edge and high-Y water retain actual volume");
            for (var c : p.columns()) {
                var r = c.range().orElseThrow();
                check(r.minY() == datum + 4 && r.maxYExclusive() == datum + 6, "absolute Y uses floor/ceil, not truncation toward zero or clipping");
                check(r.minY() >= TallWorldSpec.MIN_Y && r.maxYExclusive() <= TallWorldSpec.MIN_Y + TallWorldSpec.HEIGHT,
                        "entire real water interval stays in source-approved tall envelope");
            }
        }
    }
    private static SparseFinalHydrologyTest.Fixture translated(SparseFinalHydrologyTest.Fixture f, double dx, double dz, double dy) {
        var nodes = f.mesh().nodes().stream().map(n -> new SparseLandscapeEvolution.Node(n.id(), n.xMetres() + dx, n.zMetres() + dz,
                n.areaSquareMetres(), n.bedrockYMetres() + dy, n.sedimentBulkThicknessMetres(), n.porosity(), n.rainfallMetresPerYear(),
                n.runoffFraction(), n.parameters())).toList();
        var ports = new ArrayList<SparseLandscapeEvolution.BoundaryPort>();
        for (var p : f.mesh().ports()) {
            check(p.mode() == SparseLandscapeEvolution.BoundaryMode.NO_FLUX, "translation helper never reinterprets supported hydraulic datums");
            ports.add(SparseLandscapeEvolution.BoundaryPort.noFlux(p.id(), p.canonicalContractId(),
                    new SparseLandscapeEvolution.Endpoint(p.inside().nodeId(), p.inside().xMetres() + dx, p.inside().zMetres() + dz),
                    new SparseLandscapeEvolution.Endpoint(p.outside().nodeId(), p.outside().xMetres() + dx, p.outside().zMetres() + dz)));
        }
        var mesh = new SparseLandscapeEvolution.Mesh(f.mesh().context(), nodes, f.mesh().edges(), f.mesh().boundaryNodeIds(), ports,
                f.mesh().disjointAreaEvidence(), true, f.mesh().completeBoundaryEvidence());
        var executed = SparseLandscapeEvolution.evolve(mesh, f.plan()); executed.requireComplete();
        var frozen = SparseHistoryReconstruction.freeze(mesh, f.plan(), executed, f.frozen().triangles());
        String id = NaturalDigests.digest("translated-executed-physical-water", mesh.fingerprint(), executed.fingerprint(), frozen.fingerprint());
        return new SparseFinalHydrologyTest.Fixture(id, mesh, f.plan(), executed, frozen);
    }
    private static void orderOwnershipAndConcurrency(SparseFinalHydrology.Result water, SparseFinalWaterVoxelPlan.Plan plan) throws Exception {
        check(SparseFinalWaterVoxelPlan.compile(water, BOUNDS, LIMITS).requireComplete().fingerprint().equals(plan.fingerprint()), "repeat observation creates no new physical source account");
        rejects(UnsupportedOperationException.class, () -> plan.columns().clear(), "native intent list immutable");
        rejects(UnsupportedOperationException.class, () -> plan.columns().getFirst().physical().waterByLakeCubicMetres().clear(), "local source partition deeply immutable");
        try (var pool = Executors.newFixedThreadPool(2)) {
            var jobs = List.<java.util.concurrent.Callable<String>>of(
                    () -> SparseFinalWaterVoxelPlan.compile(water, BOUNDS, LIMITS).requireComplete().fingerprint(),
                    () -> SparseFinalWaterVoxelPlan.compile(water, BOUNDS, LIMITS).requireComplete().fingerprint());
            for (var future : pool.invokeAll(jobs)) check(future.get().equals(plan.fingerprint()), "no shared mutable spending, query ordering or cancellation state");
        }
        ownership(plan, Collections.newSetFromMap(new IdentityHashMap<>()));
    }
    private static SparseFinalHydrology.Result solve(SparseFinalHydrologyTest.Fixture f, double head) {
        double amount = head >= 4 ? 4 * (head - 8.0 / 3) : head * head * head / 12;
        var result = SparseFinalHydrology.solveBound(f.id(), f.mesh(), f.plan(), f.execution(), f.frozen(),
                List.of(SparseFinalHydrologyTest.receipt(f, "finite/" + head, "c/0/0", amount)), SparseFinalHydrologyTest.walls(f, 20), WATER);
        result.requireComplete(); close(result.lakes().getFirst().surfaceYMetres(), head, "independently chosen finite analytical fixture head");
        return result;
    }
    private static void ownership(Object value, Set<Object> seen) throws Exception {
        if (value == null || !seen.add(value)) return;
        if (value instanceof Map<?, ?> m) { for (var e : m.entrySet()) { ownership(e.getKey(), seen); ownership(e.getValue(), seen); } return; }
        if (value instanceof Iterable<?> it) { for (Object e : it) ownership(e, seen); return; }
        if (value instanceof java.util.Optional<?> o) { if (o.isPresent()) ownership(o.orElseThrow(), seen); return; }
        var type = value.getClass();
        check(!(value instanceof SparseFinalHydrology.Result) && !(value instanceof SparseHistoryReconstruction.FrozenField)
                && !(value instanceof SparseLandscapeEvolution.Mesh) && !(value instanceof SparseLandscapeEvolution.Result)
                && !Set.of("Solver", "Work", "Builder", "Search").contains(type.getSimpleName()), "completed native intent retains no physical solver/field/scratch");
        if (type.getName().startsWith("com.geolab")) for (var field : type.getDeclaredFields()) if (!Modifier.isStatic(field.getModifiers())) {
            field.setAccessible(true); ownership(field.get(value), seen);
        }
    }
    private static void check(boolean c, String message) { checks++; if (!c) throw new AssertionError(message); }
    private static void close(double a, double b, String message) { check(Math.abs(a - b) <= 1e-9 * Math.max(1, Math.abs(b)), message + ": " + a + " != " + b); }
    private static void rejects(Class<? extends Throwable> type, Runnable action, String message) {
        try { action.run(); } catch (Throwable failure) { check(type.isInstance(failure), message + ": " + failure); return; }
        throw new AssertionError(message);
    }
}
