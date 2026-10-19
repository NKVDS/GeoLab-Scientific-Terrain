package com.geolab.worldgen.causal;

import com.geolab.worldgen.geology.GeologicalFrame;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.natural.NaturalSparseParentPlan;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.natural.SparseRockProvenance;
import com.geolab.worldgen.natural.SparseRockModel;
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

/** Independent geometry/porosity/density oracle for the new end-to-end QA route. */
public final class CausalRockEvolutionTest {
    private static long checks;
    private static final CausalWetCompiler.Exterior LAB = new CausalWetCompiler.Exterior() {
        @Override public String fingerprint() { return "prescribed-laboratory-rock-wall-v1"; }
        @Override public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            return NaturalSparseParentPlan.BoundaryWitness.divide(q, "Prescribed closed laboratory wall, NOT natural divide evidence");
        }
    };
    public static void main(String[] args) throws Exception {
        long start = System.nanoTime();
        var d = fixture(10_000_000, 10_000_000, 4096);
        var prepared = CausalRockEvolutionCompiler.prepare(d, LAB);
        var result = CausalRockEvolutionCompiler.finish(prepared);
        check(result.complete(), result.reason() + ": " + result.detail());
        var program = result.requireComplete();
        double compilationMs = (System.nanoTime() - start) / 1e6;
        var parent = prepared.parent();
        var ledger = program.particles().ledger();
        double bulk = 0, solids = 0, mass = 0;
        for (var node : parent.mesh().nodes()) {
            double x = node.xMetres(), z = node.zMetres();
            double oracleBed = 1601 + 16 * Math.sin(2 * Math.PI * x / 128)
                    + 16 * Math.sin(2 * Math.PI * (x * Math.cos(Math.PI / 2) + z * Math.sin(Math.PI / 2)) / 128);
            close(node.bedrockYMetres(), oracleBed, 1e-13, "initial elevation really comes from ordered causal history");
            check(node.sedimentSolidCubicMetres() == 0 && node.porosity() == .35, "no initial sediment; receiver pores declared independently");
            var end = parent.evolution().node(node.id());
            double cut = node.bedrockYMetres() - end.bedrockYMetres();
            if (cut > 0) {
                var rock = d.geology().declaration().history().sample(x, node.bedrockYMetres() - cut / 2, z);
                double b = node.areaSquareMetres() * cut;
                bulk += b; solids += b * (1 - rock.properties().porosity());
                mass += b * (1 - rock.properties().porosity()) * rock.properties().grainDensityKgM3();
            }
        }
        check(bulk > 0 && solids < bulk && solids > 0, "positive erosion retains geological bedrock pore distinction");
        check(program.solids().depositedCubicMetres() > 0, "positive deposition, not inert acceptance");
        close(ledger.detachedSolidM3(), solids, 1e-8, "independently integrated cut solid");
        close(ledger.detachedMassKg(), mass, 1e-8, "independently integrated cut mass");
        close(ledger.finalSedimentSolidM3() + ledger.finalMobileSolidM3() + ledger.exportedSolidM3(), solids, 1e-8, "solid closure");
        close(ledger.finalSedimentMassKg() + ledger.finalMobileMassKg() + ledger.exportedMassKg(), mass, 1e-8, "mass closure");
        check(ledger.exportedSolidM3() == 0 && ledger.exportedMassKg() == 0, "closed lab has no invented export");
        close(program.historicalWater().rainfallCubicMetres(), 96 * 96, 1e-12, "full support rain once, no output-only account");
        check(program.maximumSourceBoundaryGuardMetres() > 0 && !program.publicationAuthorized()
                && !program.nativeBlockQuantizationPerformed(), "numerical diagnostic exposed, not native/science authority");
        check(!program.recipe().modules().containsKey("standing-water"), "no final water-level capability borrowed");
        var repeated = CausalRockEvolutionCompiler.finish(CausalRockEvolutionCompiler.prepare(d, LAB)).requireComplete();
        check(repeated.fingerprint().equals(program.fingerprint()), "deterministic causal/source/evolution/particle identity");
        var sample = program.sample(-16.5, -16.5);
        program.sample(0, 0);
        check(sample.equals(program.sample(-16.5, -16.5)), "A-B-A cannot mutate completed physical account");
        try (var executor = Executors.newFixedThreadPool(4)) {
            var jobs = new ArrayList<java.util.concurrent.Callable<Object>>();
            for (int i = 0; i < 16; i++) jobs.add(() -> program.sample(-16.5, -16.5));
            for (var future : executor.invokeAll(jobs)) check(sample.equals(future.get()), "immutable concurrent queries");
        }
        rejects(IllegalArgumentException.class, () -> program.sample(16, 0));
        rejects(IllegalArgumentException.class, () -> program.sample(Double.NaN, 0));
        rejects(UnsupportedOperationException.class, () -> program.particles().sedimentByNode().clear());
        for (var stock : program.particles().sedimentByNode().values()) rejects(UnsupportedOperationException.class, stock::clear);
        var unknown = new CausalWetCompiler.Exterior() {
            @Override public String fingerprint() { return "unclosed-natural-exterior-v1"; }
            @Override public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
                return NaturalSparseParentPlan.BoundaryWitness.unknown(q, "No whole-history exterior support");
            }
        };
        var unsupported = CausalRockEvolutionCompiler.finish(CausalRockEvolutionCompiler.prepare(d, unknown));
        check(!unsupported.complete() && unsupported.reason().equals("PARENT_BOUNDARY_UNKNOWN"), "unknown never means no-flux");
        rejects(IllegalStateException.class, unsupported::requireComplete);
        for (long allowance : new long[]{1, parent.workConsumed() - 1, result.workConsumed() - 1}) {
            var limited = CausalRockEvolutionCompiler.finish(CausalRockEvolutionCompiler.prepare(fixture(allowance, 10_000_000, 4096), LAB));
            check(!limited.complete() && limited.workConsumed() <= allowance, "one allowance across initial history/profile/evolution/freeze/audit");
        }
        var auditLimited = CausalRockEvolutionCompiler.finish(CausalRockEvolutionCompiler.prepare(fixture(10_000_000, 1, 4096), LAB));
        check(!auditLimited.complete() && auditLimited.reason().equals("PARTICLE_WORK_EXHAUSTED"), "audit cannot silently lose provenance");
        var noSegments = CausalRockEvolutionCompiler.finish(CausalRockEvolutionCompiler.prepare(fixture(10_000_000, 10_000_000, 1), LAB));
        check(!noSegments.complete() && noSegments.reason().equals("PARENT_WORK_EXHAUSTED"), "interval allowance exhaustion is not invalid geology");
        var contact = CausalRockEvolutionCompiler.finish(CausalRockEvolutionCompiler.prepare(fixture(10_000_000, 10_000_000, 4096, false), LAB));
        check(!contact.complete() && contact.detail().contains("sub-roundoff"), "coincident roof/contact roundoff remains explicitly unresolved");
        var foreign = new SparseLandscapeEvolution.Plan(d.evolution().epochs(), new SparseLandscapeEvolution.Limits(1000, 4000, 128, 1, 1, 1e-8, .2, 1e-8));
        check(SparseRockProvenance.verify(parent.evolution(), foreign, d.particleLimits()).evidence().isEmpty(), "foreign executed plan rejected");
        var model = parent.evolution().geologicalRockModel().orElseThrow();
        var first = parent.mesh().nodes().getFirst();
        rejects(IllegalArgumentException.class, () -> model.withdraw("unfunded", 0, first.id(), first.bedrockYMetres(), 999));
        shallowSupport(d);
        layeredIncision(d);
        rejects(IllegalArgumentException.class, () -> parent.evolution().checkpoint());
        rejects(IllegalArgumentException.class, () -> new CausalWetCompiler.Forcing(1, 1, d.forcing().parameters()));
        rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> true, () -> CausalRockEvolutionCompiler.prepare(d, LAB)));
        var polls = new AtomicInteger();
        rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> polls.incrementAndGet() > 40,
                () -> CausalRockEvolutionCompiler.prepare(d, LAB)));
        rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> true, () -> CausalRockEvolutionCompiler.finish(prepared)));
        check(program.fingerprint().equals(CausalRockEvolutionCompiler.finish(prepared).requireComplete().fingerprint()), "cancelled audit is isolated");
        checkOwnership(program, Collections.newSetFromMap(new IdentityHashMap<>()));
        long[] warm = new long[9];
        for (int i = 0; i < warm.length; i++) {
            long tick = System.nanoTime();
            var next = CausalRockEvolutionCompiler.finish(CausalRockEvolutionCompiler.prepare(d, LAB)).requireComplete();
            warm[i] = System.nanoTime() - tick;
            check(next.fingerprint().equals(program.fingerprint()), "repeated preparation never changes stock or identity");
        }
        java.util.Arrays.sort(warm);
        System.out.println("CAUSAL_ROCK_EVOLUTION_OK checks=" + checks + " nodes=" + parent.mesh().nodes().size()
                + " triangles=" + parent.triangles().size() + " work=" + result.workConsumed() + " compile_ms=" + compilationMs
                + " warm_p50_ms=" + warm[4] / 1e6 + " warm_max_ms=" + warm[8] / 1e6
                + " detached_solid_m3=" + solids + " detached_mass_kg=" + mass + " bulk_m3=" + bulk
                + " laboratory_boundary=true natural_closure=false final_water=false native=false gameplay=false full_mc_chunks_per_second=UNMEASURED");
    }
    static CausalRockEvolutionCompiler.Declaration fixture(long work, long auditWork, int segments) {
        return fixture(work, auditWork, segments, true);
    }
    private static CausalRockEvolutionCompiler.Declaration fixture(long work, long auditWork, int segments, boolean offsetContact) {
        var base = CausalDryProgramTest.fixture(73, true, false); var h = base.history();
        var frame = new GeologicalFrame(List.of(new GeologicalFrame.Fold("fold-x", 40, 16, 128, 0),
                new GeologicalFrame.Fold("fold-z", 42, 16, 128, Math.PI / 2)));
        var history = new GeologicalHistory(h.parent(), h.layers(), h.intrusions(), h.paleoSurfaceY(), frame, List.of(), List.of());
        var strip = base.stripping();
        var geology = CausalDryCompiler.compile(new CausalDryCompiler.Declaration(base.seed(), base.epoch(), history,
                base.historicalSupport(), base.outputDomain(), new CausalDryCompiler.Stripping(strip.id(), strip.order(),
                        offsetContact ? .09975 : .1, strip.years(), strip.receiverId(), strip.receiverCapacityKg()), base.requiredCapabilities()));
        var plan = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("finite-rock-rain", 1, 1,
                Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION))),
                new SparseLandscapeEvolution.Limits(1000, 4000, 128, 2_000_000, 1, 1e-8, .2, 1e-8));
        return new CausalRockEvolutionCompiler.Declaration(geology, "modern-rock-erosion", 1,
                new StagedMetrePatch.Bounds(-48, -48, 64, 64), 1000,
                new CausalRockEvolutionCompiler.Forcing(1, .8, .35, new SparseLandscapeEvolution.Parameters(0, 1, .1, 0)),
                plan, new NaturalSparseParentPlan.Limits(16, 1000, 10_000_000, 0), segments,
                new SparseRockProvenance.Limits(128, auditWork), work);
    }
    private static void layeredIncision(CausalRockEvolutionCompiler.Declaration d) {
        var base = d.geology().declaration(); var strip = base.stripping();
        var halfMetreRoof = CausalDryCompiler.compile(new CausalDryCompiler.Declaration(base.seed(), base.epoch(), base.history(),
                base.historicalSupport(), base.outputDomain(), new CausalDryCompiler.Stripping(strip.id(), strip.order(), .099875,
                        strip.years(), strip.receiverId(), strip.receiverCapacityKg()), base.requiredCapabilities()));
        var strong = new CausalRockEvolutionCompiler.Declaration(halfMetreRoof, d.epoch(), d.approvalEpoch(), d.output(),
                d.minimumSourcedY(), new CausalRockEvolutionCompiler.Forcing(1, .8, .35,
                        new SparseLandscapeEvolution.Parameters(0, 1000, .1, 0)), d.evolution(), d.parentLimits(),
                d.maximumSegments(), d.particleLimits(), d.maximumCombinedWork());
        var prepared = CausalRockEvolutionCompiler.prepare(strong, LAB);
        var outcome = CausalRockEvolutionCompiler.finish(prepared);
        check(outcome.complete(), "positive layered incision: " + outcome.reason() + ": " + outcome.detail());
        double bulk = 0, solid = 0, mass = 0, maximumDikeCut = 0; boolean crossed = false;
        for (var node : prepared.parent().mesh().nodes()) {
            double after = prepared.parent().evolution().node(node.id()).bedrockYMetres();
            double depth = node.bedrockYMetres() - after;
            if (node.xMetres() == 0) maximumDikeCut = Math.max(maximumDikeCut, depth);
            // Only X=0 is inside the 12m-wide dike at this 16m/8m mesh.
            double graniteDepth = node.xMetres() == 0 ? Math.max(0, depth - .5) : 0;
            double b = depth * node.areaSquareMetres();
            double s = ((depth - graniteDepth) * .96 + graniteDepth) * node.areaSquareMetres();
            bulk += b; solid += s; mass += s * 2650;
            if (graniteDepth > 0) crossed = true;
        }
        check(crossed, "strong history actually cuts through roof mudstone into nonporous granite; maximum_dike_cut=" + maximumDikeCut);
        var ledger = outcome.requireComplete().particles().ledger();
        close(ledger.detachedSolidM3(), solid, 1e-8, "piecewise independent mudstone/granite solid integration");
        close(ledger.detachedMassKg(), mass, 1e-8, "piecewise independent mudstone/granite mass integration");
        check(solid > bulk * .96 && solid < bulk, "crossed profile cannot use one surface pore fraction");
        System.out.println("CAUSAL_LAYERED_INCISION_OK maximum_dike_cut_m=" + maximumDikeCut
                + " detached_solid_m3=" + solid + " detached_mass_kg=" + mass + " laboratory_forcing=true");
    }
    private static void shallowSupport(CausalRockEvolutionCompiler.Declaration d) {
        var source = new NaturalSparseParentPlan.GeologicalSource() {
            @Override public String fingerprint() { return "synthetic-shallow-negative-source"; }
            @Override public String hostFingerprint() { return d.geology().fingerprint(); }
            @Override public NaturalSparseParentPlan.NodeData node(NaturalSparseParentPlan.NodeKey key,
                                                                   java.util.function.LongConsumer work) {
                work.accept(1);
                return new NaturalSparseParentPlan.NodeData(d.geology().surfaceY(key.xMetres(16), key.zMetres(16)),
                        0, .35, 1, .8, d.forcing().parameters());
            }
            @Override public SparseRockModel.Profile rockProfile(SparseLandscapeEvolution.Node node, int maximum,
                                                                  java.util.function.LongConsumer work) {
                work.accept(1);
                var rock = d.geology().declaration().history().sample(node.xMetres(), node.bedrockYMetres() - .1, node.zMetres());
                return new SparseRockModel.Profile(node.id(), List.of(new SparseRockModel.Segment(
                        node.bedrockYMetres() - 1e-8, node.bedrockYMetres(), rock)));
            }
            @Override public NaturalSparseParentPlan.BoundaryWitness boundary(NaturalSparseParentPlan.BoundaryQuery q) {
                return LAB.witness(q);
            }
        };
        var result = NaturalSparseParentPlan.compileGeological(new NaturalSparseParentPlan.Identity(d.geology().declaration().seed(),
                "shallow-negative-model", "shallow-negative-recipe", d.geology().fingerprint(), 1),
                List.of(new NaturalSparseParentPlan.Window("negative", d.output())), source, d.evolution(), d.parentLimits(), d.maximumSegments());
        check(result.status() == NaturalSparseParentPlan.Status.UNKNOWN && result.detail().contains("MATERIAL_SUPPORT_UNKNOWN"),
                "unfunded depth remains UNKNOWN and exposes no reconstructed final field");
        check(result.reconstruction() == null, "no partially eroded shallow-support artifact");
    }
    private static void checkOwnership(Object value, Set<Object> seen) throws Exception {
        if (value == null || !seen.add(value)) return;
        check(!(value instanceof NaturalSparseParentPlan.Result) && !(value instanceof SparseLandscapeEvolution.Mesh)
                && !(value instanceof SparseLandscapeEvolution.Result) && !(value instanceof NaturalSparseParentPlan.Source)
                && !(value instanceof CausalWetCompiler.Exterior) && !(value instanceof CausalRockEvolutionCompiler.Prepared)
                && !(value instanceof CausalRockEvolutionCompiler.Declaration) && !(value instanceof CausalDryProgram)
                && !(value instanceof GeologicalHistory) && !(value instanceof SparseLandscapeEvolution.NodeState)
                && !(value instanceof SparseLandscapeEvolution.Transfer), "completed query graph owns no solver/source scratch: " + value.getClass());
        if (value instanceof Map<?, ?> map) for (var e : map.entrySet()) { checkOwnership(e.getKey(), seen); checkOwnership(e.getValue(), seen); }
        else if (value instanceof Iterable<?> iterable) for (Object item : iterable) checkOwnership(item, seen);
        else if (value instanceof Object[] array) for (Object item : array) checkOwnership(item, seen);
        else if (value.getClass().getName().startsWith("com.geolab.")) for (var field : value.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers())) continue;
            field.setAccessible(true); checkOwnership(field.get(value), seen);
        }
    }
    private static void close(double a, double b, double tolerance, String message) {
        check(Math.abs(a - b) <= tolerance * Math.max(1, Math.max(Math.abs(a), Math.abs(b))), message + ": " + a + " != " + b);
    }
    private static void rejects(Class<? extends Throwable> type, Runnable operation) {
        try { operation.run(); } catch (Throwable failure) { if (type.isInstance(failure)) { checks++; return; } throw failure; }
        throw new AssertionError("Expected " + type.getSimpleName());
    }
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
}
