package com.geolab.worldgen.causal;

import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.natural.NaturalSparseParentPlan;
import com.geolab.worldgen.natural.SparseFinalHydrology;
import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.Modifier;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Real geological evolution, particle audit, optional final water, then only
 * observation queries. Explicit laboratory boundaries are not natural proof. */
public final class CausalRockComponentTest {
    private static long checks;
    private static final SparseFinalHydrology.Limits WATER = new SparseFinalHydrology.Limits(1000, 4000, 4_000_000, 96, 1e-10, 1800);
    private static final AtomicInteger WITNESSES = new AtomicInteger();
    private static final CausalWetCompiler.Exterior LAB = new CausalWetCompiler.Exterior() {
        @Override public String fingerprint() { return "explicit-component-laboratory-history-wall-v1"; }
        @Override public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            WITNESSES.incrementAndGet();
            return NaturalSparseParentPlan.BoundaryWitness.divide(q, "Prescribed laboratory history boundary, not a discovered natural divide");
        }
    };
    private CausalRockComponentTest() { }

    public static void main(String[] args) throws Exception {
        var d = CausalRockEvolutionTest.fixture(10_000_000, 10_000_000, 4096);
        var manifest = CausalRockComponentCompiler.Manifest.from(d, Optional.of(WATER));
        var prepared = CausalRockComponentCompiler.prepare(manifest, d.output(), LAB);
        prepared.parent().requireComplete();
        var program = CausalRockComponentCompiler.finish(prepared, List.of()).requireComplete();
        check(program.particles().ledger().detachedSolidM3() > 0, "actual positive sourced incision, not inert placeholder");
        check(program.particles().ledger().detachedMassKg() > 0, "actual particle mass closure");
        check(!program.finalWater().orElseThrow().lakes().isEmpty(), "actual positive final lake on changed bed");
        close(program.finalWater().orElseThrow().ledger().retainedFiniteVolumeInputCubicMetres(), 7372.8, "full physical support retained rain inventory");
        check(!program.publicationAuthorized() && !program.nativeBlockQuantizationPerformed(), "new query model grants no world authority");
        verifyLegacyPhysicalOracle(d, prepared, program);
        observersAndOrder(prepared, program);
        sharedManifestAndDistinctSupport(d, manifest, prepared);
        selectiveWater(d, program);
        failureBudgetsAndCancellation(d, manifest, prepared, program);
        checkOwnership(program, Collections.newSetFromMap(new IdentityHashMap<>()));
        checkOwnership(program.observe(window("owned-view", -16, -16, 16, 16)), Collections.newSetFromMap(new IdentityHashMap<>()));
        System.out.println("CAUSAL_ROCK_COMPONENT_OK checks=" + checks + " nodes=" + prepared.parent().mesh().nodes().size()
                + " work=" + program.workConsumed() + " observer_replanning=false shared_manifest=true positive_erosion=true"
                + " natural_closure=false native=false full_visible_chunks_per_second=UNMEASURED");
    }

    private static void verifyLegacyPhysicalOracle(CausalRockEvolutionCompiler.Declaration d,
                                                   CausalRockComponentCompiler.Prepared prepared, CausalRockComponentCompiler.Program program) {
        var oldPrepared = CausalRockWaterCompiler.prepare(new CausalRockWaterCompiler.Declaration(d, WATER), LAB);
        var old = CausalRockWaterCompiler.finish(oldPrepared, List.of(), List.of()).requireComplete();
        check(!old.recipe().fingerprint().equals(program.recipe().fingerprint()), "new model has independent declared identity");
        check(!oldPrepared.parent().identity().equals(prepared.parent().identity()), "legacy per-output scientific identity remains distinct");
        check(old.solids().equals(program.solids()) && old.historicalWater().equals(program.historicalWater()), "legacy physical ledgers unchanged by identity extraction");
        check(old.particles().ledger().equals(program.particles().ledger()), "exact source-particle solid/mass ledger across old/new identities");
        check(old.finalWater().equals(program.finalWater().orElseThrow().ledger()), "same positive final water quantities");
        for (int z = d.output().minZ(); z < (long) d.output().minZ() + d.output().depth(); z++)
            for (int x = d.output().minX(); x < (long) d.output().minX() + d.output().width(); x++) {
                var a = old.sample(x + .5, z + .5); var b = program.sample(x + .5, z + .5);
                check(a.terrain().equals(b.terrain()), "exact same final terrain column across old/new identities");
                check(a.water().bedYMetres() == b.water().orElseThrow().bedYMetres()
                        && a.water().surfaceYMetres().equals(b.water().orElseThrow().surfaceYMetres()), "exact finite water bed/head across old/new identities");
            }
        double volume = 0; var parent = prepared.parent(); var water = program.finalWater().orElseThrow();
        for (var lake : water.lakes()) for (var t : parent.triangles()) if (lake.triangleIds().contains(t.id())) {
            var a = parent.evolution().node(t.a()); var b = parent.evolution().node(t.b()); var c = parent.evolution().node(t.c());
            volume += SparseFinalHydrology.triangleWaterVolume(point(a), point(b), point(c), lake.surfaceYMetres());
        }
        close(volume, water.ledger().continuousTriangleStorageCubicMetres(), "independent full-triangle reference volume sum");
        close(volume + water.ledger().finalExportCubicMetres(), 7372.8, "full finite input closes independently");
    }
    private static SparseFinalHydrology.Point point(SparseLandscapeEvolution.NodeState n) {
        return new SparseFinalHydrology.Point(n.xMetres(), n.zMetres(), n.surfaceYMetres());
    }
    private static void observersAndOrder(CausalRockComponentCompiler.Prepared p, CausalRockComponentCompiler.Program program) throws Exception {
        int before = WITNESSES.get(); long work = program.workConsumed(); String fingerprint = program.fingerprint();
        var a = program.observe(window("A", -16, -16, 16, 16));
        var b = program.observe(window("B", 0, 0, 16, 16));
        var full = program.observe(window("full", -64, -64, 96, 96));
        var first = a.realize(-1, -1); b.realize(0, 0);
        check(first.equals(a.realize(-1, -1)), "A-B-A realizes the same frozen program");
        check(first.equals(full.realize(-1, -1)), "narrow and broad views produce identical chunk queries");
        check(first.equals(program.observe(window("different observer id", -16, -16, 16, 16)).realize(-1, -1)), "observer name is not physical identity");
        check(full.realize(-4, -4).columns().size() == 256, "physically verified reconstruction halo can be observed without re-planning");
        for (int z = -64; z < 32; z += 3) for (int x = -64; x < 32; x += 3)
            check(full.sample(x + .5, z + .5).terrain().equals(p.parent().column(x + .5, z + .5)), "view equals actual final parent oracle");
        try (var executor = Executors.newFixedThreadPool(2)) {
            var jobs = new ArrayList<java.util.concurrent.Callable<CausalRockComponentCompiler.ChunkView>>();
            for (int i = 0; i < 12; i++) jobs.add(() -> a.realize(-1, -1));
            for (var future : executor.invokeAll(jobs)) check(first.equals(future.get()), "concurrent read-only observers share identical result");
        }
        rejects(() -> a.realize(0, 0), "view does not silently widen on chunk request");
        rejects(() -> a.sample(0, -1), "half-open view boundary");
        rejects(() -> a.sample(Double.NaN, -1), "nonfinite view request");
        rejects(() -> program.observe(window("outside", 32, 0, 16, 16)), "view outside supported component refuses");
        rejects(() -> first.columns().clear(), "chunk observation immutable");
        check(before == WITNESSES.get() && work == program.workConsumed() && fingerprint.equals(program.fingerprint()), "observer order/concurrency spends no new planning/source allowance");
    }
    private static void sharedManifestAndDistinctSupport(CausalRockEvolutionCompiler.Declaration d,
            CausalRockComponentCompiler.Manifest manifest, CausalRockComponentCompiler.Prepared first) {
        var other = CausalRockComponentCompiler.prepare(manifest, new StagedMetrePatch.Bounds(48, -48, 64, 64), LAB);
        other.parent().requireComplete();
        check(first.recipe().fingerprint().equals(other.recipe().fingerprint()), "physical manifest excludes support/observation windows");
        check(first.parent().identity().equals(other.parent().identity()), "actual geological parents share world/seed/model/recipe/epoch identity");
        check(first.parent().sourceFingerprint().equals(other.parent().sourceFingerprint()), "source binding is actually shared, not merely model name");
        check(!first.recipe().options().containsKey("output") && !first.recipe().options().containsKey("support-request"), "no demand/support rectangle hidden in shared physical recipe");
        check(!first.parent().fingerprint().equals(other.parent().fingerprint())
                && !first.parent().mesh().context().parentId().equals(other.parent().mesh().context().parentId()), "different support retains independent executed parent identity");
        var rebuilt = CausalRockComponentCompiler.prepare(manifest, d.output(), LAB);
        var retry = CausalRockComponentCompiler.finish(rebuilt, List.of()).requireComplete();
        check(retry.fingerprint().equals(CausalRockComponentCompiler.finish(first, List.of()).requireComplete().fingerprint()), "evicted/rebuilt component is deterministic after another support");
        var sameClosure = CausalRockComponentCompiler.prepare(manifest, new StagedMetrePatch.Bounds(-47, -47, 63, 63), LAB);
        check(sameClosure.parent().fingerprint().equals(first.parent().fingerprint()), "different seed requests resolving to the same physical support have one parent identity");
        check(CausalRockComponentCompiler.finish(sameClosure, List.of()).requireComplete().fingerprint().equals(retry.fingerprint()), "same resolved closure freezes one scientific program, independent of seed request");
        var foreignEpoch = new CausalRockComponentCompiler.Manifest(manifest.geology(), manifest.epoch(), manifest.approvalEpoch() + 1,
                manifest.minimumSourcedY(), manifest.forcing(), manifest.evolution(), manifest.parentLimits(), manifest.maximumSegments(),
                manifest.particleLimits(), manifest.finalWater(), manifest.maximumCombinedWork());
        check(!foreignEpoch.recipe(LAB.fingerprint()).fingerprint().equals(first.recipe().fingerprint()), "approval epoch remains physical identity");
        check(!manifest.recipe("foreign-exterior").fingerprint().equals(first.recipe().fingerprint()), "exterior producer remains physical identity");
    }
    private static void selectiveWater(CausalRockEvolutionCompiler.Declaration d, CausalRockComponentCompiler.Program wet) {
        var m = CausalRockComponentCompiler.Manifest.from(d, Optional.empty());
        var p = CausalRockComponentCompiler.prepare(m, d.output(), LAB);
        var dry = CausalRockComponentCompiler.finish(p, List.of()).requireComplete();
        check(dry.finalWater().isEmpty() && dry.sample(-16, -16).water().isEmpty(), "undeclared final water is unavailable, not fabricated dry water");
        check(!dry.recipe().modules().containsKey("standing-water") && wet.recipe().modules().containsKey("standing-water"), "capability declaration selects actual solver module");
        check(dry.historicalWater().equals(wet.historicalWater()) && dry.solids().equals(wet.solids()), "skipping final water retains necessary historical runoff/erosion/particle work");
        check(dry.workConsumed() < wet.workConsumed(), "inactive final stage does not consume its solver allowance");
        var bogus = new SparseFinalHydrology.BoundarySupport("a", "b", "p", "g", SparseFinalHydrology.BoundaryKind.CONTAINED_THROUGH_HEAD, 1750, "", "negative control");
        rejects(() -> CausalRockComponentCompiler.finish(p, List.of(bogus)), "inactive stage cannot ignore supplied final-water obligations");
    }
    private static void failureBudgetsAndCancellation(CausalRockEvolutionCompiler.Declaration d, CausalRockComponentCompiler.Manifest manifest,
            CausalRockComponentCompiler.Prepared prepared, CausalRockComponentCompiler.Program program) {
        var unknown = new CausalWetCompiler.Exterior() {
            @Override public String fingerprint() { return "unproved-component-exterior"; }
            @Override public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
                return NaturalSparseParentPlan.BoundaryWitness.unknown(q, "Missing whole-history physical support");
            }
        };
        check(!CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepare(manifest, d.output(), unknown), List.of()).complete(), "unknown exterior remains unresolved");
        var huge = new AbstractList<SparseFinalHydrology.BoundarySupport>() {
            @Override public int size() { return Integer.MAX_VALUE; }
            @Override public SparseFinalHydrology.BoundarySupport get(int i) { throw new AssertionError("Oversized final-boundary inventory read"); }
        };
        var refused = CausalRockComponentCompiler.finish(prepared, huge);
        check(!refused.complete() && refused.reason().equals("WATER_WORK_EXHAUSTED"), "boundary ownership admitted before copy/element scan");
        for (long budget : new long[] {1, 100, 10_000, program.workConsumed() - 1}) {
            var limited = CausalRockComponentCompiler.Manifest.from(CausalRockEvolutionTest.fixture(budget, 10_000_000, 4096), Optional.of(WATER));
            var result = CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepare(limited, d.output(), LAB), List.of());
            check(!result.complete() && result.workConsumed() <= budget, "combined preparation/audit/water allowance cannot reset");
        }
        for (int allowance : new int[] {0, 20, 200}) {
            int[] visited = {0};
            try {
                PlanningCancellation.run(() -> ++visited[0] > allowance, () -> CausalRockComponentCompiler.finish(
                        CausalRockComponentCompiler.prepare(manifest, d.output(), LAB), List.of()));
                throw new AssertionError("Preparation cancellation not observed");
            } catch (PlanningCancellation.Cancelled expected) { checks++; }
        }
        int[] finalSites = {0};
        PlanningCancellation.run(() -> { finalSites[0]++; return false; }, () -> CausalRockComponentCompiler.finish(prepared, List.of()));
        int[] visited = {0};
        try {
            PlanningCancellation.run(() -> ++visited[0] >= finalSites[0] - 1, () -> CausalRockComponentCompiler.finish(prepared, List.of()));
            throw new AssertionError("Late publication cancellation not observed");
        } catch (PlanningCancellation.Cancelled expected) { checks++; }
        check(program.fingerprint().equals(CausalRockComponentCompiler.finish(prepared, List.of()).requireComplete().fingerprint()), "cancel/retry does not mutate prepared physical stock");
    }
    private static NaturalSparseParentPlan.Window window(String id, int x, int z, int width, int depth) {
        return new NaturalSparseParentPlan.Window(id, new StagedMetrePatch.Bounds(x, z, width, depth));
    }
    private static void checkOwnership(Object value, Set<Object> seen) throws Exception {
        if (value == null || !seen.add(value)) return;
        check(!(value instanceof NaturalSparseParentPlan.Result) && !(value instanceof SparseLandscapeEvolution.Mesh)
                && !(value instanceof SparseLandscapeEvolution.Result) && !(value instanceof NaturalSparseParentPlan.Source)
                && !(value instanceof CausalWetCompiler.Exterior) && !(value instanceof CausalRockEvolutionCompiler.Prepared)
                && !(value instanceof CausalRockEvolutionCompiler.Declaration) && !(value instanceof CausalDryProgram)
                && !(value instanceof GeologicalHistory) && !(value instanceof SparseLandscapeEvolution.NodeState)
                && !(value instanceof SparseLandscapeEvolution.Transfer) && !(value instanceof CausalRockComponentCompiler.Prepared)
                && !(value instanceof CausalRockComponentCompiler.Manifest), "completed observer graph owns no source/solver state: " + value.getClass());
        if (value instanceof Optional<?> optional) checkOwnership(optional.orElse(null), seen);
        else if (value instanceof Map<?, ?> map) for (var entry : map.entrySet()) { checkOwnership(entry.getKey(), seen); checkOwnership(entry.getValue(), seen); }
        else if (value instanceof Iterable<?> iterable) for (Object item : iterable) checkOwnership(item, seen);
        else if (value instanceof Object[] array) for (Object item : array) checkOwnership(item, seen);
        else if (value.getClass().getName().startsWith("com.geolab.")) for (var field : value.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers())) continue;
            field.setAccessible(true); checkOwnership(field.get(value), seen);
        }
    }
    private static void close(double a, double b, String message) { check(Math.abs(a - b) <= 2e-8 * Math.max(1, Math.abs(b)), message + ": " + a + " != " + b); }
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    private static void rejects(Runnable action, String message) {
        checks++; try { action.run(); throw new AssertionError(message); } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException expected) { }
    }
}
