package com.geolab.worldgen.causal;

import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.natural.NaturalSparseParentPlan;
import com.geolab.worldgen.natural.SparseFinalHydrology;
import com.geolab.worldgen.natural.SparseFinalSedimentQuery;
import com.geolab.worldgen.natural.SparseRockProvenance;
import com.geolab.worldgen.natural.SparseSedimentStratigraphy;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Actual shared evolution, selected vertical source law, optional final water.
 * This finite laboratory has no natural exterior or publication authority. */
public final class CausalStratifiedComponentTest {
    private static long checks;
    private static final SparseSedimentStratigraphy.Limits STRATA = new SparseSedimentStratigraphy.Limits(1000, 100000, 4000, 4_000_000);
    private static final SparseFinalHydrology.Limits WATER = new SparseFinalHydrology.Limits(1000, 4000, 4_000_000, 96, 1e-10, 1800);
    private static final AtomicInteger WITNESSES = new AtomicInteger();
    private static final CausalWetCompiler.Exterior LAB = new CausalWetCompiler.Exterior() {
        @Override public String fingerprint() { return "stratified-component-prescribed-laboratory-exterior-v1"; }
        @Override public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            WITNESSES.incrementAndGet();
            return NaturalSparseParentPlan.BoundaryWitness.divide(q, "Prescribed finite history wall, NOT natural closure");
        }
    };

    public static void main(String[] args) throws Exception {
        var d = CausalRockEvolutionTest.fixture(10_000_000, 1, 4096);
        var manifest = CausalRockComponentCompiler.Manifest.from(d, Optional.of(WATER));
        var prepared = CausalRockComponentCompiler.prepareSurfaceStratified(manifest, d.output(), LAB, STRATA);
        var outcome = CausalRockComponentCompiler.finish(prepared, List.of()); var p = outcome.requireComplete();
        var strata = p.sedimentStratigraphy().orElseThrow();
        check(p.recipe().algorithmVersion().equals(CausalRockComponentCompiler.STRATIFIED_MODEL), "explicit shared scientific version");
        check(p.recipe().modules().get("source-particles").equals(SparseSedimentStratigraphy.MODEL)
                && p.recipe().modules().get("nodal-sediment-stratigraphy").equals(SparseSedimentStratigraphy.EXECUTOR), "actual selected source operator");
        check(!p.recipe().options().containsKey("particle-limits") && p.recipe().options().get("stratigraphy-limits").equals(STRATA.toString()), "inactive legacy audit is not a recipe dependency");
        check(!p.recipe().options().containsKey("output") && !p.recipe().options().containsKey("support-request"), "shared identity excludes observer/support rectangle");
        check(strata.executionFingerprint().equals(prepared.parent().evolution().fingerprint())
                && p.particles().equals(strata.sourceInventoryEvidence()), "component owns executed stratified inventory");
        check(p.sedimentQuery().particleFingerprint().equals(p.particles().fingerprint()), "spatial aggregates use selected law");
        check(p.particles().ledger().finalSedimentSolidM3() > 0 && !p.finalWater().orElseThrow().lakes().isEmpty(), "positive actual sediment and final water");
        close(p.finalWater().orElseThrow().ledger().retainedFiniteVolumeInputCubicMetres(), 7372.8, "finite full-support water inventory");
        check(!p.publicationAuthorized() && !p.nativeBlockQuantizationPerformed() && !strata.lateralInterpolationResolved(), "nodal strata are not spatial/native authority");
        var control = SparseSedimentStratigraphy.compile(prepared.parent().evolution(), d.evolution(), STRATA).requireComplete();
        check(control.fingerprint().equals(strata.fingerprint()), "shared compiler consumes its own accepted trace without a second scientific execution");
        var totals = new TreeMap<String, double[]>();
        for (var column : strata.columns().values()) for (var layer : column.layers()) for (var c : layer.components()) {
            var amount = totals.computeIfAbsent(c.id(), id -> new double[2]); amount[0] += c.solidM3(); amount[1] += c.massKg();
        }
        var aggregate = new TreeMap<String, double[]>();
        for (var sources : p.particles().sedimentByNode().values()) for (var c : sources) {
            var amount = aggregate.computeIfAbsent(c.id(), id -> new double[2]); amount[0] += c.solidM3(); amount[1] += c.massKg();
        }
        check(totals.keySet().equals(aggregate.keySet()), "no invented or lost source identity");
        totals.forEach((id, amount) -> { close(amount[0], aggregate.get(id)[0], "layer/aggregate solid"); close(amount[1], aggregate.get(id)[1], "layer/aggregate mass"); });
        check(p.sedimentQuery().inventory(d.output().minX(), d.output().minZ(), (double) d.output().minX() + d.output().width(), (double) d.output().minZ() + d.output().depth(),
                new SparseFinalSedimentQuery.Limits(4000, 4000, 1_000_000)).requireComplete().sourcedSolidCubicMetres() > 0, "actual shared source footprint");
        observers(prepared, p);
        activationAndLegacy(manifest, d, prepared, p);
        limitsAndCancellation(manifest, d, prepared, p, outcome.workConsumed());
        ownership(p, Collections.newSetFromMap(new IdentityHashMap<>()));
        System.out.println("CAUSAL_STRATIFIED_COMPONENT_OK checks=" + checks + " selected_surface_law=true shared_views=true positive_sediment=true positive_final_water=true"
                + " combined_work=" + outcome.workConsumed() + " natural_closure=false lateral_strata=false grains=false native=false publication=false saved_dispatch=false full_visible_chunks_per_second=UNMEASURED");
    }

    private static void observers(CausalRockComponentCompiler.Prepared prepared, CausalRockComponentCompiler.Program p) throws Exception {
        int witnesses = WITNESSES.get(); long work = p.workConsumed();
        var a = p.observe(new NaturalSparseParentPlan.Window("A", new StagedMetrePatch.Bounds(-16, -16, 16, 16)));
        var whole = p.observe(new NaturalSparseParentPlan.Window("whole", new StagedMetrePatch.Bounds(-64, -64, 96, 96)));
        var chunk = a.realize(-1, -1); whole.realize(0, 0);
        check(chunk.equals(a.realize(-1, -1)) && chunk.equals(whole.realize(-1, -1)), "A-B-A/broad observation does not replan");
        for (int z = -64; z < 32; z += 3) for (int x = -64; x < 32; x += 3)
            check(whole.sample(x + .5, z + .5).terrain().equals(prepared.parent().column(x + .5, z + .5)), "shared frozen geometry equals actual accepted history");
        try (var executor = Executors.newFixedThreadPool(2)) {
            var tasks = new ArrayList<java.util.concurrent.Callable<CausalRockComponentCompiler.ChunkView>>();
            for (int i = 0; i < 8; i++) tasks.add(() -> a.realize(-1, -1));
            for (var future : executor.invokeAll(tasks)) check(chunk.equals(future.get()), "concurrent immutable observations");
        }
        check(witnesses == WITNESSES.get() && work == p.workConsumed(), "observations trigger no source/planning work");
    }

    private static void activationAndLegacy(CausalRockComponentCompiler.Manifest m, CausalRockEvolutionCompiler.Declaration d,
                                             CausalRockComponentCompiler.Prepared prepared, CausalRockComponentCompiler.Program p) {
        var same = CausalRockComponentCompiler.prepareSurfaceStratified(m, new StagedMetrePatch.Bounds(-47, -47, 63, 63), LAB, STRATA);
        check(same.parent().fingerprint().equals(prepared.parent().fingerprint()) && CausalRockComponentCompiler.finish(same, List.of()).requireComplete().fingerprint().equals(p.fingerprint()), "same resolved physical support is request-independent");
        var other = CausalRockComponentCompiler.prepareSurfaceStratified(m, new StagedMetrePatch.Bounds(48, -48, 64, 64), LAB, STRATA);
        check(other.recipe().fingerprint().equals(prepared.recipe().fingerprint()) && other.parent().identity().equals(prepared.parent().identity()), "different physical support has same scientific recipe");
        check(!other.parent().fingerprint().equals(prepared.parent().fingerprint()), "distinct executed support is not aliased");
        var changed = new CausalRockComponentCompiler.Manifest(m.geology(), m.epoch(), m.approvalEpoch(), m.minimumSourcedY(), m.forcing(), m.evolution(), m.parentLimits(), m.maximumSegments(), new SparseRockProvenance.Limits(4000, 999999), m.finalWater(), m.maximumCombinedWork());
        check(CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepareSurfaceStratified(changed, d.output(), LAB, STRATA), List.of()).requireComplete().fingerprint().equals(p.fingerprint()), "inactive legacy allowance changes neither recipe nor execution");
        var legacy = CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepare(changed, d.output(), LAB), List.of()).requireComplete();
        check(legacy.sedimentStratigraphy().isEmpty() && legacy.recipe().algorithmVersion().equals(CausalRockComponentCompiler.MODEL), "legacy shared entrypoint unchanged");
        check(!legacy.fingerprint().equals(p.fingerprint()) && legacy.solids().equals(p.solids()) && legacy.historicalWater().equals(p.historicalWater()), "source law differs, scalar quantities stay unchanged");
        check(legacy.finalWater().orElseThrow().ledger().equals(p.finalWater().orElseThrow().ledger()), "source tracer selection does not alter finite final-water physics");
        var dry = CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepareSurfaceStratified(CausalRockComponentCompiler.Manifest.from(d, Optional.empty()), d.output(), LAB, STRATA), List.of()).requireComplete();
        check(dry.finalWater().isEmpty() && dry.sedimentStratigraphy().isPresent() && !dry.recipe().modules().containsKey("standing-water"), "inactive final-water stage omitted, required sediment remains active");
        check(dry.solids().equals(p.solids()) && dry.historicalWater().equals(p.historicalWater()) && dry.workConsumed() < p.workConsumed(), "selective activation retains historical obligations");
        rejects(IllegalArgumentException.class, () -> CausalRockEvolutionCompiler.prepareShared(d, LAB, m.recipe(LAB.fingerprint()), Optional.of(STRATA)), "old recipe cannot be paired with new executor");
        rejects(IllegalArgumentException.class, () -> CausalRockEvolutionCompiler.prepareShared(d, LAB, p.recipe()), "new recipe cannot be paired with legacy executor");
    }

    private static void limitsAndCancellation(CausalRockComponentCompiler.Manifest m, CausalRockEvolutionCompiler.Declaration d,
                                              CausalRockComponentCompiler.Prepared prepared, CausalRockComponentCompiler.Program p, long work) {
        var exhausted = CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepareSurfaceStratified(m, d.output(), LAB,
                new SparseSedimentStratigraphy.Limits(1000, 100000, 4000, 1)), List.of());
        check(exhausted.program().isEmpty() && exhausted.reason().equals("ROCK_STRATIGRAPHY_WORK_EXHAUSTED"), "no homogeneous fallback on selected-source exhaustion");
        var tight = new CausalRockComponentCompiler.Manifest(m.geology(), m.epoch(), m.approvalEpoch(), m.minimumSourcedY(), m.forcing(), m.evolution(), m.parentLimits(), m.maximumSegments(), m.particleLimits(), m.finalWater(), work - 1);
        var refused = CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepareSurfaceStratified(tight, d.output(), LAB, STRATA), List.of());
        check(refused.program().isEmpty() && refused.workConsumed() <= tight.maximumCombinedWork(), "one allowance includes strata and final water");
        var calls = new AtomicInteger(); PlanningCancellation.run(() -> { calls.incrementAndGet(); return false; }, () -> CausalRockComponentCompiler.finish(prepared, List.of()));
        var sites = new AtomicInteger();
        rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> sites.incrementAndGet() >= calls.get() - 1,
                () -> CausalRockComponentCompiler.finish(prepared, List.of())), "late final-water cancellation exposes no partial component");
        check(CausalRockComponentCompiler.finish(prepared, List.of()).requireComplete().fingerprint().equals(p.fingerprint()), "cancel/retry leaves selected source and water immutable");
    }

    private static void ownership(Object value, Set<Object> seen) throws Exception {
        if (value == null || !seen.add(value)) return;
        check(!(value instanceof NaturalSparseParentPlan.Result) && !(value instanceof com.geolab.worldgen.natural.SparseLandscapeEvolution.Result)
                && !(value instanceof com.geolab.worldgen.natural.SparseLandscapeEvolution.Mesh) && !(value instanceof com.geolab.worldgen.natural.SparseLandscapeEvolution.NodeState)
                && !(value instanceof CausalRockComponentCompiler.Prepared) && !(value instanceof CausalRockComponentCompiler.Manifest)
                && !(value instanceof CausalRockEvolutionCompiler.Prepared) && !(value instanceof CausalRockEvolutionCompiler.Declaration)
                && !(value instanceof CausalDryProgram) && !(value instanceof com.geolab.worldgen.geology.GeologicalHistory)
                && !(value instanceof CausalWetCompiler.Exterior), "completed component owns no source/solver/history: " + value.getClass());
        if (value instanceof Optional<?> optional) ownership(optional.orElse(null), seen);
        else if (value instanceof Map<?, ?> map) for (var e : map.entrySet()) { ownership(e.getKey(), seen); ownership(e.getValue(), seen); }
        else if (value instanceof Iterable<?> iterable) for (var item : iterable) ownership(item, seen);
        else if (value.getClass().getName().startsWith("com.geolab.")) for (var field : value.getClass().getDeclaredFields())
            if (!Modifier.isStatic(field.getModifiers())) { field.setAccessible(true); ownership(field.get(value), seen); }
    }
    private static void check(boolean condition, String message) { checks++; if (!condition) throw new AssertionError(message); }
    private static void close(double a, double b, String message) { check(Double.isFinite(a) && Double.isFinite(b) && Math.abs(a-b) <= 1e-8 * Math.max(1, Math.max(Math.abs(a), Math.abs(b))), message + ": " + a + "/" + b); }
    private static void rejects(Class<? extends Throwable> type, Runnable action, String message) {
        try { action.run(); throw new AssertionError(message); } catch (Throwable t) { if (!type.isInstance(t)) throw t; checks++; }
    }
}
