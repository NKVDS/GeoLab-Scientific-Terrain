package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.NaturalSparseParentPlan;
import com.geolab.worldgen.natural.SparseFinalSedimentQuery;
import com.geolab.worldgen.natural.SparseRockProvenance;
import com.geolab.worldgen.natural.SparseSedimentStratigraphy;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.lang.reflect.Modifier;

/** Actual geology -> accepted evolution -> versioned surface strata -> sourced
 * spatial inventory. Nodal vertical sources do NOT authorize lateral strata. */
public final class CausalStratifiedEvolutionTest {
    private static long checks;
    private static final SparseSedimentStratigraphy.Limits LIMITS = new SparseSedimentStratigraphy.Limits(1000, 100000, 4000, 4_000_000);
    private static final CausalWetCompiler.Exterior LAB = new CausalWetCompiler.Exterior() {
        @Override public String fingerprint() { return "surface-strata-finite-laboratory-boundary"; }
        @Override public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            return NaturalSparseParentPlan.BoundaryWitness.divide(q, "Prescribed finite QA exterior, not natural closure");
        }
    };
    public static void main(String[] args) throws Exception {
        var d = CausalRockEvolutionTest.fixture(10_000_000, 1, 4096);
        var prepared = CausalRockEvolutionCompiler.prepareSurfaceStratified(d, LAB, LIMITS);
        var observed = CausalRockEvolutionCompiler.finish(prepared); var p = observed.requireComplete(); var parent = prepared.parent();
        var strata = p.sedimentStratigraphy().orElseThrow();
        check(p.recipe().algorithmVersion().equals(CausalRockEvolutionCompiler.STRATIFIED_MODEL), "new law has distinct resolved recipe");
        check(p.recipe().modules().get("source-particles").equals(SparseSedimentStratigraphy.MODEL)
                && p.recipe().modules().get("nodal-sediment-stratigraphy").equals(SparseSedimentStratigraphy.EXECUTOR), "explicitly selected operators, not legacy homogeneous audit");
        check(!p.recipe().options().containsKey("particle-limits") && p.recipe().options().containsKey("stratigraphy-limits"), "unused legacy audit is not activated or made a recipe input");
        check(strata.executionFingerprint().equals(parent.evolution().fingerprint()) && p.particles().equals(strata.sourceInventoryEvidence()), "actual evolution and material queries use same stratified source inventory");
        check(p.sedimentQuery().particleFingerprint().equals(strata.sourceInventoryEvidence().fingerprint()), "spatial source query cannot keep old mixed-particle inventory");
        check(!p.publicationAuthorized() && !p.nativeBlockQuantizationPerformed() && !strata.lateralInterpolationResolved(), "nodal law is not spatial strata/native/world authority");
        int positive = 0; double solid = 0, mass = 0;
        for (var column : strata.columns().values()) {
            var totals = new TreeMap<String, double[]>();
            for (var layer : column.layers()) for (var c : layer.components()) {
                var amount = totals.computeIfAbsent(c.id(), id -> new double[2]); amount[0] += c.solidM3(); amount[1] += c.massKg();
                solid += c.solidM3(); mass += c.massKg();
            }
            for (var source : p.particles().sedimentByNode().get(column.nodeId())) {
                var amount = totals.remove(source.id()); check(amount != null, "aggregate sources originate in actual vertical layers");
                close(amount[0], source.solidM3(), "vertical/aggregate source solid"); close(amount[1], source.massKg(), "vertical/aggregate source mass");
            }
            check(totals.isEmpty(), "no layer source omitted by material program");
            if (!column.layers().isEmpty()) {
                positive++;
                var slice = strata.slice(column.nodeId(), column.bedrockY(), column.representedSurfaceY(),
                        new SparseSedimentStratigraphy.QueryLimits(100000, 4000, 100000)).requireComplete();
                close(slice.solidM3(), parent.evolution().sedimentSolidCubicMetres(column.nodeId()), "actual complete nodal vertical slice closes");
            }
        }
        check(positive > 0 && solid > 0 && mass > solid * 2000, "positive actual sediment, not empty tracer acceptance");
        close(solid, p.particles().ledger().finalSedimentSolidM3(), "vertical/aggregate ledger solid"); close(mass, p.particles().ledger().finalSedimentMassKg(), "vertical/aggregate ledger mass");
        var footprint = p.sedimentInventory(d.output().minX(), d.output().minZ(), d.output().width(), d.output().depth(), new SparseFinalSedimentQuery.Limits(4000, 4000, 1_000_000)).requireComplete();
        var geometric = parent.reconstruction().finalField().integrateRectangle(d.output().minX(), d.output().minZ(),
                (double) d.output().minX() + d.output().width(), (double) d.output().minZ() + d.output().depth(), n -> { }, n -> { });
        var byId = new TreeMap<String, Double>(); parent.evolution().nodes().forEach(n -> byId.put(n.id(), n.areaSquareMetres()));
        double expectedSolid = 0, expectedMass = 0;
        for (var basis : geometric.nodeAreas().entrySet()) for (var source : p.particles().sedimentByNode().get(basis.getKey())) {
            double factor = basis.getValue() / byId.get(basis.getKey()); expectedSolid += factor * source.solidM3(); expectedMass += factor * source.massKg();
        }
        close(footprint.sourcedSolidCubicMetres(), expectedSolid, "actual new inventory is used by full footprint PL integral");
        close(footprint.sourcedMassKg(), expectedMass, "source-density spatial mass follows selected stratified law");
        var unusedChanged = new CausalRockEvolutionCompiler.Declaration(d.geology(), d.epoch(), d.approvalEpoch(), d.output(), d.minimumSourcedY(), d.forcing(),
                d.evolution(), d.parentLimits(), d.maximumSegments(), new SparseRockProvenance.Limits(4000, 999999), d.maximumCombinedWork());
        check(CausalRockEvolutionCompiler.finish(CausalRockEvolutionCompiler.prepareSurfaceStratified(unusedChanged, LAB, LIMITS)).requireComplete().fingerprint().equals(p.fingerprint()), "inactive legacy allowance cannot change selected physical program");
        var legacyPrepared = CausalRockEvolutionCompiler.prepare(unusedChanged, LAB); var legacy = CausalRockEvolutionCompiler.finish(legacyPrepared).requireComplete();
        check(legacy.sedimentStratigraphy().isEmpty() && legacy.recipe().algorithmVersion().equals(CausalRockEvolutionCompiler.MODEL), "old entrypoint does not silently select new science");
        check(!legacy.recipe().fingerprint().equals(p.recipe().fingerprint()) && !legacy.fingerprint().equals(p.fingerprint()), "old and surface-stratified scientific identities never alias");
        var exhausted = CausalRockEvolutionCompiler.finish(CausalRockEvolutionCompiler.prepareSurfaceStratified(d, LAB,
                new SparseSedimentStratigraphy.Limits(1000, 100000, 4000, 1)));
        check(exhausted.program().isEmpty() && exhausted.reason().equals("STRATIGRAPHY_WORK_EXHAUSTED"), "selected stratigraphy budget never falls back to homogeneous stock");
        var tight = new CausalRockEvolutionCompiler.Declaration(d.geology(), d.epoch(), d.approvalEpoch(), d.output(), d.minimumSourcedY(), d.forcing(),
                d.evolution(), d.parentLimits(), d.maximumSegments(), d.particleLimits(), observed.workConsumed() - 1);
        var limited = CausalRockEvolutionCompiler.finish(CausalRockEvolutionCompiler.prepareSurfaceStratified(tight, LAB, LIMITS));
        check(limited.program().isEmpty() && limited.workConsumed() <= tight.maximumCombinedWork(), "one combined allowance across geology/evolution/strata/material queries");
        var count = new AtomicInteger(); PlanningCancellation.run(() -> { count.incrementAndGet(); return false; }, () -> CausalRockEvolutionCompiler.finish(prepared));
        var calls = new AtomicInteger(); rejects(PlanningCancellation.Cancelled.class,
                () -> PlanningCancellation.run(() -> calls.incrementAndGet() >= count.get() - 2, () -> CausalRockEvolutionCompiler.finish(prepared)), "late combined cancellation exposes no compiled program");
        check(CausalRockEvolutionCompiler.finish(prepared).requireComplete().fingerprint().equals(p.fingerprint()), "clean immutable retry");
        ownership(p, Collections.newSetFromMap(new IdentityHashMap<>()));
        cost(d, p.fingerprint());
        System.out.println("CAUSAL_STRATIFIED_EVOLUTION_OK checks=" + checks + " positive_nodes=" + positive + " actual_surface_law=true source_query_uses_selected_law=true"
                + " unused_legacy_audit=false combined_work=" + observed.workConsumed() + " lateral_strata=false grains=false native=false publication=false full_visible_chunks_per_second=UNMEASURED");
    }
    private static void ownership(Object value, Set<Object> seen) throws Exception {
        if (value == null || !seen.add(value)) return;
        check(!(value instanceof NaturalSparseParentPlan.Result) && !(value instanceof com.geolab.worldgen.natural.SparseLandscapeEvolution.Result)
                && !(value instanceof com.geolab.worldgen.natural.SparseLandscapeEvolution.Mesh) && !(value instanceof com.geolab.worldgen.natural.SparseLandscapeEvolution.NodeState)
                && !(value instanceof CausalRockEvolutionCompiler.Prepared) && !(value instanceof CausalRockEvolutionCompiler.Declaration)
                && !(value instanceof CausalDryProgram) && !(value instanceof com.geolab.worldgen.geology.GeologicalHistory)
                && !(value instanceof CausalWetCompiler.Exterior), "completed stratified owner retains no solver/history/source: " + value.getClass());
        if (value instanceof java.util.Optional<?> optional) ownership(optional.orElse(null), seen);
        else if (value instanceof Map<?, ?> map) for (var e : map.entrySet()) { ownership(e.getKey(), seen); ownership(e.getValue(), seen); }
        else if (value instanceof Iterable<?> iterable) for (var item : iterable) ownership(item, seen);
        else if (value.getClass().getName().startsWith("com.geolab.")) for (var field : value.getClass().getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers())) { field.setAccessible(true); ownership(field.get(value), seen); }
        }
    }
    private static void cost(CausalRockEvolutionCompiler.Declaration d, String expected) {
        for (int i = 0; i < 3; i++) CausalRockEvolutionCompiler.finish(CausalRockEvolutionCompiler.prepareSurfaceStratified(d, LAB, LIMITS)).requireComplete();
        var bean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean(); long thread = Thread.currentThread().threadId();
        long[] time = new long[8], bytes = new long[8];
        for (int i = 0; i < 8; i++) {
            long before = bean.getThreadAllocatedBytes(thread), start = System.nanoTime();
            var outcome = CausalRockEvolutionCompiler.finish(CausalRockEvolutionCompiler.prepareSurfaceStratified(d, LAB, LIMITS));
            time[i] = System.nanoTime() - start; bytes[i] = bean.getThreadAllocatedBytes(thread) - before;
            check(outcome.requireComplete().fingerprint().equals(expected), "absolute cost sample preserves selected science/source identity");
        }
        System.out.println("CAUSAL_STRATIFIED_COMPILE_COST samples=8 warmups=3 elapsed_ns=" + java.util.Arrays.toString(time)
                + " thread_bytes=" + java.util.Arrays.toString(bytes) + " geology_precompiled=true parent_and_profiles_and_evolution_and_strata_and_queries_included=true"
                + " physical_support_metres=96x96 nodes=85 native=false light=false full=false client=false retained_heap=UNMEASURED speedup=UNMEASURED full_visible_chunks_per_second=UNMEASURED");
    }
    private static void check(boolean condition, String message) { checks++; if (!condition) throw new AssertionError(message); }
    private static void close(double a, double b, String message) { check(Double.isFinite(a) && Double.isFinite(b) && Math.abs(a-b) <= 1e-8 * Math.max(1, Math.max(Math.abs(a), Math.abs(b))), message + ": " + a + "/" + b); }
    private static void rejects(Class<? extends Throwable> type, Runnable action, String message) {
        try { action.run(); throw new AssertionError(message); } catch (Throwable t) { if (!type.isInstance(t)) throw t; checks++; }
    }
}
