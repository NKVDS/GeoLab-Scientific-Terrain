package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.NaturalSparseParentPlan;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Original per-cube clipped geometry remains the independent batching oracle. */
public final class CausalFinalRockColumnTest {
    private static long checks;
    private static final CausalRockEvolutionCompiler.CubeLimits LIMITS = new CausalRockEvolutionCompiler.CubeLimits(1000, 10000);
    private static final CausalWetCompiler.Exterior LAB = new CausalWetCompiler.Exterior() {
        @Override public String fingerprint() { return "rock-column-explicit-laboratory-history"; }
        @Override public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            return NaturalSparseParentPlan.BoundaryWitness.divide(q, "Prescribed test boundary, not a natural divide");
        }
    };
    public static void main(String[] args) throws Exception {
        var d = CausalRockEvolutionTest.fixture(10_000_000, 10_000_000, 4096);
        var program = CausalRockEvolutionCompiler.finish(CausalRockEvolutionCompiler.prepare(d, LAB)).requireComplete();
        int positive = 0, negative = 0;
        for (int z = -48; z < 16; z++) for (int x = -48; x < 16; x++) {
            var prepared = program.rockColumn(x, z, LIMITS); var column = prepared.requireComplete();
            check(column.x() == x && column.z() == z && column.queryFingerprint().equals(program.rockQuery().fingerprint())
                    && column.finalGeometryFingerprint().equals(program.rockQuery().finalGeometryFingerprint()), "same geometry/source identity");
            check(!column.publicationAuthorized(), "preparation has no publication authority");
            int surface = (int) Math.floor(program.sample(x + .5, z + .5).bedrockYMetres());
            for (int y : new int[]{999, 1000, 1001, 1100, surface - 2, surface, 10000}) {
                var original = program.rockCube(x, y, z, LIMITS);
                var actual = column.cube(y, 10000);
                same(original, actual);
                if (actual.cube().isPresent()) positive++; else negative++;
            }
        }
        check(positive > 10000 && negative > 5000, "admitted and geometric/source refusal matrix");
        var prepared = program.rockColumn(-20, -20, LIMITS); var column = prepared.requireComplete();
        check(program.rockColumn(-20, -20, new CausalRockEvolutionCompiler.CubeLimits(1000, prepared.workConsumed())).column().isPresent(), "exact preparation allowance");
        var shortPreparation = program.rockColumn(-20, -20, new CausalRockEvolutionCompiler.CubeLimits(1000, prepared.workConsumed() - 1));
        check(shortPreparation.column().isEmpty() && shortPreparation.reason().equals("WORK_EXHAUSTED"), "one-short preparation returns no partial column");
        check(program.rockColumn(-20, -20, new CausalRockEvolutionCompiler.CubeLimits(1, 10000)).reason().equals("STRUCTURE_LIMIT"), "candidate cap precedes footprint retention");
        var cube = column.cube(1100, 10000);
        same(cube, column.cube(1100, cube.workConsumed()));
        check(column.cube(1100, cube.workConsumed() - 1).cube().isEmpty(), "one-short cube allowance preserves result ownership");
        for (long n : new long[]{1, 2}) check(column.cube(1100, n).cube().isEmpty(), "tiny query allowance");
        cancel(() -> program.rockColumn(-20, -20, LIMITS));
        cancel(() -> column.cube(1100, 10000));
        same(cube, column.cube(1100, 10000));
        for (var field : CausalRockEvolutionCompiler.RockColumn.class.getDeclaredFields())
            check(field.getType().isPrimitive() || field.getType() == String.class
                    || field.getType() == com.geolab.worldgen.geology.GeologicalCubeMaterialQuery.Program.class,
                    "column owns only scalars/identity/immutable source, no field, solver, callback or clipping scratch");
        try (var pool = Executors.newFixedThreadPool(2)) {
            for (var result : pool.invokeAll(List.<java.util.concurrent.Callable<CausalRockEvolutionCompiler.RockCubeOutcome>>of(
                    () -> column.cube(1100, 10000), () -> column.cube(1100, 10000)))) same(cube, result.get());
        }
        var wet = CausalRockWaterCompiler.finish(CausalRockWaterCompiler.prepare(new CausalRockWaterCompiler.Declaration(d,
                new com.geolab.worldgen.natural.SparseFinalHydrology.Limits(1000, 4000, 4_000_000, 96, 1e-10, 1800)), LAB), List.of(), List.of()).requireComplete();
        same(wet.rockCube(-20, 1100, -20, LIMITS), wet.rockColumn(-20, -20, LIMITS).requireComplete().cube(1100, 10000));
        var manifest = CausalRockComponentCompiler.Manifest.from(d, Optional.empty());
        var component = CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepare(manifest, d.output(), LAB), List.of()).requireComplete();
        same(component.rockCube(-20, 1100, -20, LIMITS), component.rockColumn(-20, -20, LIMITS).requireComplete().cube(1100, 10000));
        rejects(IllegalArgumentException.class, () -> program.rockQuery().column(Integer.MAX_VALUE, 0, LIMITS));
        rejects(IllegalArgumentException.class, () -> column.cube(Integer.MAX_VALUE, 10000));
        check(program.rockQuery().column(1000000, 1000000, LIMITS).column().isEmpty(), "unsupported footprint not extrapolated");
        benchmark(program);
        System.out.println("CAUSAL_FINAL_ROCK_COLUMN_OK checks=" + checks + " footprints=4096 cube_queries=28672 admitted=" + positive
                + " unresolved=" + negative + " original_cube_facts=true per_height_source_test=true field_retained=false"
                + " native=false publication=false full_visible_chunks_per_second=UNMEASURED");
    }
    private record Cost(long nanoseconds, long allocatedBytes, long logicalWork, long checksum) { }
    private static void benchmark(CausalRockEvolutionCompiler.Program program) {
        for (int i = 0; i < 4; i++) { cost(program, false); cost(program, true); }
        var reference = new ArrayList<Cost>(); var prepared = new ArrayList<Cost>();
        for (int i = 0; i < 8; i++) {
            Cost a, b;
            if (i % 2 == 0) { a = cost(program, false); b = cost(program, true); }
            else { b = cost(program, true); a = cost(program, false); }
            check(a.checksum() == b.checksum() && b.logicalWork() < a.logicalWork(), "same local source results with fewer accounted footprint traversals");
            reference.add(a); prepared.add(b);
        }
        System.out.println("CAUSAL_FINAL_ROCK_COLUMN_COST columns=16 heights_per_column=64 measured_pairs=8 alternating=true"
                + " reference=" + reference + " compiled=" + prepared + " column_preparation_included=true"
                + " source_planning_included=false native=false client=false retained_heap=UNMEASURED complete_chunks_per_second=UNMEASURED");
    }
    private static Cost cost(CausalRockEvolutionCompiler.Program program, boolean prepared) {
        var bean = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        long id = Thread.currentThread().threadId();
        long bytes = bean.getThreadAllocatedBytes(id), start = System.nanoTime(), work = 0, checksum = 0;
        for (int z = -40; z < 16; z += 16) for (int x = -40; x < 16; x += 16) {
            CausalRockEvolutionCompiler.RockColumn column = null;
            if (prepared) { var p = program.rockColumn(x, z, LIMITS); work += p.workConsumed(); column = p.requireComplete(); }
            for (int y = 1001; y < 1065; y++) {
                var result = prepared ? column.cube(y, 10000) : program.rockCube(x, y, z, LIMITS);
                work += result.workConsumed();
                checksum = 31 * checksum + result.reason().hashCode();
                if (result.cube().isPresent()) checksum = 31 * checksum + Double.doubleToLongBits(result.requireComplete().massKg());
            }
        }
        long elapsed = System.nanoTime() - start, allocated = bean.getThreadAllocatedBytes(id) - bytes;
        return new Cost(elapsed, allocated, work, checksum);
    }
    private static void same(CausalRockEvolutionCompiler.RockCubeOutcome a, CausalRockEvolutionCompiler.RockCubeOutcome b) {
        check(a.reason().equals(b.reason()) && a.cube().isPresent() == b.cube().isPresent(), "original cube admission/refusal parity");
        if (a.cube().isEmpty()) return;
        var x = a.requireComplete(); var y = b.requireComplete(); var p = x.properties(); var q = y.properties();
        check(x.finalGeometryFingerprint().equals(y.finalGeometryFingerprint()) && x.queryFingerprint().equals(y.queryFingerprint())
                && p.programFingerprint().equals(q.programFingerprint()) && p.historyFingerprint().equals(q.historyFingerprint())
                && p.x() == q.x() && p.y() == q.y() && p.z() == q.z() && p.referenceMaterial().equals(q.referenceMaterial())
                && p.normalEnvelope().equals(q.normalEnvelope()), "full local source properties and conservative normal envelope unchanged");
        check(Double.doubleToLongBits(x.massKg()) == Double.doubleToLongBits(y.massKg())
                && Double.doubleToLongBits(x.solidCubicMetres()) == Double.doubleToLongBits(y.solidCubicMetres())
                && x.rockBulkCubicMetres() == y.rockBulkCubicMetres()
                && !x.publicationAuthorized() && !y.publicationAuthorized()
                && !x.wholeHistoryMassClosureProved() && !y.wholeHistoryMassClosureProved(), "bitwise local mass/solid parity, no new authority");
    }
    private static void cancel(java.util.function.Supplier<?> action) {
        var sites = new AtomicInteger(); PlanningCancellation.run(() -> { sites.incrementAndGet(); return false; }, action);
        for (int at : new int[]{1, Math.max(1, sites.get() / 2), sites.get() - 1}) {
            var count = new AtomicInteger();
            rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> count.incrementAndGet() >= at, action));
        }
    }
    private static void check(boolean ok, String message) { checks++; if (!ok) throw new AssertionError(message); }
    private static void rejects(Class<? extends Throwable> type, Runnable action) {
        try { action.run(); } catch (Throwable e) { check(type.isInstance(e), "Expected " + type + ", got " + e); return; }
        throw new AssertionError("Expected " + type);
    }
}
