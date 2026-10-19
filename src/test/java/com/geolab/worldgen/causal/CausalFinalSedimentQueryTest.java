package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.NaturalSparseParentPlan;
import com.geolab.worldgen.natural.SparseFinalHydrology;
import com.geolab.worldgen.natural.SparseFinalSedimentQuery;
import com.geolab.worldgen.natural.SparseRockProvenance;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Executed source-particle inventories, independent PL density clipping,
 * complete footprint partitions and shared/cancelled query ownership. */
public final class CausalFinalSedimentQueryTest {
    private static long checks;
    private static final AtomicInteger BOUNDARIES = new AtomicInteger();
    private static final SparseFinalSedimentQuery.Limits LIMITS = new SparseFinalSedimentQuery.Limits(4000, 4000, 4_000_000);
    private static final CausalWetCompiler.Exterior LAB = new CausalWetCompiler.Exterior() {
        @Override public String fingerprint() { return "sediment-inventory-explicit-laboratory-history"; }
        @Override public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            BOUNDARIES.incrementAndGet(); return NaturalSparseParentPlan.BoundaryWitness.divide(q, "Prescribed test history, not a natural divide");
        }
    };
    public static void main(String[] args) throws Exception {
        var d = CausalRockEvolutionTest.fixture(10_000_000, 10_000_000, 4096);
        var prepared = CausalRockEvolutionCompiler.prepare(d, LAB);
        var program = CausalRockEvolutionCompiler.finish(prepared).requireComplete();
        var query = program.sedimentQuery(); var parent = prepared.parent();
        check(query.uniformSedimentPorosity().orElseThrow() == .35
                && query.executedRelativeTolerance() == d.evolution().limits().relativeBalanceTolerance(), "uniform packing capability is the executed constitutive input");
        check(query.finalGeometryFingerprint().equals(program.rockQuery().finalGeometryFingerprint())
                && query.particleFingerprint().equals(program.particles().fingerprint()), "same final field and audited sources");
        int boundaries = BOUNDARIES.get();
        double minX = parent.mesh().nodes().stream().mapToDouble(n -> n.xMetres()).min().orElseThrow();
        double minZ = parent.mesh().nodes().stream().mapToDouble(n -> n.zMetres()).min().orElseThrow();
        double maxX = parent.mesh().nodes().stream().mapToDouble(n -> n.xMetres()).max().orElseThrow();
        double maxZ = parent.mesh().nodes().stream().mapToDouble(n -> n.zMetres()).max().orElseThrow();
        var full = query.inventory(minX, minZ, maxX, maxZ, LIMITS).requireComplete();
        close(full.sourcedSolidCubicMetres(), program.particles().ledger().finalSedimentSolidM3(), "whole support source stock is spent exactly once");
        close(full.sourcedMassKg(), program.particles().ledger().finalSedimentMassKg(), "whole support actual source-density mass");
        check(full.sourcedSolidCubicMetres() > 0 && full.components().size() > 1, "positive physically transported mixture, not a uniform fallback");
        var target = program.sedimentInventory(-48, -48, 64, 64, LIMITS).requireComplete();
        var sums = new TreeMap<String, double[]>(); double solid = 0, bulk = 0, mass = 0;
        for (int z = -48; z < 16; z++) for (int x = -48; x < 16; x++) {
            var cell = program.sedimentInventory(x, z, 1, 1, LIMITS).requireComplete();
            var reference = parent.reconstruction().finalField().integrateFootprint(x, z);
            close(cell.bulkCubicMetres(), reference.bulkSedimentThicknessMetres(), "same-bed exact geometric bulk footprint");
            close(cell.geometricSolidCubicMetres(), reference.solidPerAreaMetres(), "same-bed exact solid footprint");
            close(cell.sourcedSolidCubicMetres(), reference.solidPerAreaMetres(), "raw spatial source inventory closes with final solid");
            check(!cell.publicationAuthorized() && !cell.verticalCompositionResolved(), "column inventory does not certify vertical sorting/native voxels");
            check(cell.finalGeometryFingerprint().equals(query.finalGeometryFingerprint()) && cell.programFingerprint().equals(query.fingerprint()), "cell binds same immutable geometry and sources");
            solid += cell.sourcedSolidCubicMetres(); bulk += cell.bulkCubicMetres(); mass += cell.sourcedMassKg();
            for (var component : cell.components()) {
                var sum = sums.computeIfAbsent(component.id(), id -> new double[2]);
                sum[0] += component.solidCubicMetres(); sum[1] += component.massKg();
                close(component.massKg(), component.solidCubicMetres() * component.sourceRock().properties().grainDensityKgM3(), "source mass preserves density without declaring intact sediment rock");
            }
        }
        close(solid, target.sourcedSolidCubicMetres(), "4096 disjoint metre columns preserve sourced solid");
        close(bulk, target.bulkCubicMetres(), "4096 disjoint metre columns preserve bulk");
        close(mass, target.sourcedMassKg(), "4096 disjoint metre columns preserve sourced mass");
        for (var component : target.components()) {
            close(sums.get(component.id())[0], component.solidCubicMetres(), "partition preserves every material solid identity");
            close(sums.get(component.id())[1], component.massKg(), "partition preserves every material mass identity");
        }
        for (double[] r : List.of(new double[]{-48,-48,16,16}, new double[]{-17.25,-29.75,7.875,3.625},
                new double[]{-6.1,-7.3,-4.9,-6.2}, new double[]{minX,minZ,maxX,maxZ})) {
            var inventory = query.inventory(r[0], r[1], r[2], r[3], LIMITS).requireComplete();
            for (var component : inventory.components()) {
                var expected = independent(parent, program.particles(), component.id(), r);
                close(component.solidCubicMetres(), expected[0], "independent clipped per-source PL density integral");
                close(component.massKg(), expected[1], "independent clipped per-source mass-density integral");
            }
        }
        int chunks = 0;
        var partition = new TreeMap<String, double[]>();
        for (int cz = -3; cz < 1; cz++) for (int cx = -3; cx < 1; cx++) {
            var value = program.sedimentInventory(cx * 16, cz * 16, 16, 16, LIMITS).requireComplete(); chunks++;
            for (var c : value.components()) {
                var sum = partition.computeIfAbsent(c.id(), id -> new double[2]); sum[0] += c.solidCubicMetres(); sum[1] += c.massKg();
            }
        }
        for (var c : target.components()) { close(partition.get(c.id())[0], c.solidCubicMetres(), "disjoint native chunk source partition"); close(partition.get(c.id())[1], c.massKg(), "disjoint native chunk mass partition"); }
        var compiled = SparseFinalSedimentQuery.compile(parent, program.particles(), 4_000_000);
        check(compiled.requireComplete().fingerprint().equals(query.fingerprint()), "immutable deterministic source compilation");
        check(SparseFinalSedimentQuery.compile(parent, program.particles(), compiled.workConsumed()).program().isPresent(), "exact compilation allowance");
        var shortCompile = SparseFinalSedimentQuery.compile(parent, program.particles(), compiled.workConsumed() - 1);
        check(shortCompile.program().isEmpty() && shortCompile.reason() == SparseFinalSedimentQuery.Reason.WORK_EXHAUSTED, "short compilation allowance returns no partial program");
        check(BOUNDARIES.get() == boundaries, "completed inventory and snapshot reads do not replan exterior");
        long materialWork = com.geolab.worldgen.geology.GeologicalMaterialQueryProgram.compile(d.geology().declaration().history(), 1000).workConsumed();
        long cubeWork = com.geolab.worldgen.geology.GeologicalCubeMaterialQuery.compile(
                com.geolab.worldgen.geology.GeologicalMaterialQueryProgram.compile(d.geology().declaration().history(), 1000).requireComplete(), 10000).workConsumed();
        long shortTotal = program.workConsumed() - materialWork - cubeWork - 1;
        var shortDeclaration = CausalRockEvolutionTest.fixture(shortTotal, 10_000_000, 4096);
        var combinedShort = CausalRockEvolutionCompiler.finish(CausalRockEvolutionCompiler.prepare(shortDeclaration, LAB));
        check(!combinedShort.complete() && combinedShort.reason().equals("SEDIMENT_WORK_EXHAUSTED") && combinedShort.workConsumed() <= shortTotal,
                "sediment ownership consumes actual shared evolution/audit allowance");
        boundaries = BOUNDARIES.get();
        var measured = query.inventory(-48, -48, 16, 16, LIMITS);
        check(query.inventory(-48, -48, 16, 16, new SparseFinalSedimentQuery.Limits(4000, 4000, measured.workConsumed())).inventory().isPresent(), "exact total indexed-query ownership allowance");
        var shortQuery = query.inventory(-48, -48, 16, 16, new SparseFinalSedimentQuery.Limits(4000, 4000, measured.workConsumed() - 1));
        check(shortQuery.inventory().isEmpty() && shortQuery.reason() == SparseFinalSedimentQuery.Reason.WORK_EXHAUSTED, "one short query refuses final ownership, no partial mixture");
        check(query.inventory(-48, -48, 16, 16, new SparseFinalSedimentQuery.Limits(1, 4000, 4_000_000)).reason() == SparseFinalSedimentQuery.Reason.STRUCTURE_LIMIT, "candidate admission before retention");
        check(query.inventory(minX, minZ, maxX, maxZ, new SparseFinalSedimentQuery.Limits(4000, 1, 4_000_000)).reason() == SparseFinalSedimentQuery.Reason.STRUCTURE_LIMIT, "source component admission before retention");
        check(query.inventory(minX - 1, minZ, maxX, maxZ, LIMITS).reason() == SparseFinalSedimentQuery.Reason.SUPPORT_UNKNOWN, "partial support cannot spend full column source stock");
        rejects(IllegalArgumentException.class, () -> program.sedimentInventory(15, 15, 2, 2, LIMITS));
        rejects(IllegalArgumentException.class, () -> query.inventory(Double.NaN, 0, 1, 1, LIMITS));
        rejects(UnsupportedOperationException.class, () -> target.components().clear());
        var evidence = program.particles();
        var foreign = new SparseRockProvenance.Evidence("foreign", evidence.rockModelFingerprint(), evidence.fingerprint(), evidence.sedimentByNode(), evidence.mobileByNode(), evidence.exportByPort(), evidence.ledger());
        check(SparseFinalSedimentQuery.compile(parent, foreign, 4_000_000).reason() == SparseFinalSedimentQuery.Reason.SOURCE_MISMATCH, "foreign executed history is not silently accepted");
        cancellation(() -> query.inventory(-48, -48, 16, 16, LIMITS));
        cancellation(() -> SparseFinalSedimentQuery.compile(parent, evidence, 4_000_000));
        check(query.inventory(-48, -48, 16, 16, LIMITS).requireComplete().components().equals(target.components()), "cancellation leaves no mutable stock withdrawal");
        query.inventory(-16, -16, 0, 0, LIMITS);
        check(query.inventory(-48, -48, 16, 16, LIMITS).requireComplete().components().equals(target.components()), "A-B-A does not spend inventory across observations");
        try (var pool = Executors.newFixedThreadPool(2)) {
            var jobs = List.<java.util.concurrent.Callable<List<SparseFinalSedimentQuery.Component>>>of(
                    () -> query.inventory(-48, -48, 16, 16, LIMITS).requireComplete().components(),
                    () -> query.inventory(-48, -48, 16, 16, LIMITS).requireComplete().components());
            for (var result : pool.invokeAll(jobs)) check(result.get().equals(target.components()), "immutable concurrent source observation");
        }
        check(BOUNDARIES.get() == boundaries, "inventory reads do not replan history or exterior");
        var waterLimits = new SparseFinalHydrology.Limits(1000, 4000, 4_000_000, 96, 1e-10, 1800);
        var wet = CausalRockWaterCompiler.finish(CausalRockWaterCompiler.prepare(new CausalRockWaterCompiler.Declaration(d, waterLimits), LAB), List.of(), List.of()).requireComplete();
        check(wet.sedimentInventory(-48, -48, 64, 64, LIMITS).requireComplete().components().equals(target.components()), "wet program consumes the same source mixture");
        var manifest = CausalRockComponentCompiler.Manifest.from(d, Optional.empty());
        var shared = CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepare(manifest, d.output(), LAB), List.of()).requireComplete();
        check(shared.sedimentQuery().inventory(-48, -48, 16, 16, LIMITS).requireComplete().components().equals(target.components()), "shared component retains actual spatial source inventory");
        var noRain = new CausalRockEvolutionCompiler.Declaration(d.geology(), d.epoch(), d.approvalEpoch(), d.output(), d.minimumSourcedY(),
                new CausalRockEvolutionCompiler.Forcing(0, d.forcing().runoffFraction(), d.forcing().sedimentPorosity(), d.forcing().parameters()),
                d.evolution(), d.parentLimits(), d.maximumSegments(), d.particleLimits(), d.maximumCombinedWork());
        var bare = CausalRockEvolutionCompiler.finish(CausalRockEvolutionCompiler.prepare(noRain, LAB)).requireComplete();
        var empty = bare.sedimentInventory(-48, -48, 64, 64, LIMITS).requireComplete();
        check(empty.components().isEmpty() && empty.sourcedSolidCubicMetres() == 0 && empty.sourcedMassKg() == 0 && empty.bulkCubicMetres() == 0,
                "no produced sediment remains genuinely empty, no default material/density/divide by zero");
        packingCapabilities(d);
        System.out.println("CAUSAL_FINAL_SEDIMENT_QUERY_OK checks=" + checks + " columns=4096 chunks=" + chunks
                + " sources=" + target.components().size() + " solid_m3=" + target.sourcedSolidCubicMetres() + " mass_kg=" + target.sourcedMassKg()
                + " independent_density_clip=true raw_residual=true same_field=true shared_budget=true vertical_sorting=false native=false full_visible_chunks_per_second=UNMEASURED");
    }
    private static void packingCapabilities(CausalRockEvolutionCompiler.Declaration d) {
        var history = d.geology().declaration().history(); int spacing = d.parentLimits().spacingMetres();
        var source = new NaturalSparseParentPlan.GeologicalSource() {
            @Override public String fingerprint() { return "explicit-qa-nonuniform-packing/" + d.geology().fingerprint(); }
            @Override public String hostFingerprint() { return d.geology().fingerprint(); }
            @Override public NaturalSparseParentPlan.NodeData node(NaturalSparseParentPlan.NodeKey key, java.util.function.LongConsumer work) {
                work.accept(1L + history.frame().changes().size());
                return new NaturalSparseParentPlan.NodeData(d.geology().surfaceY(key.xMetres(spacing), key.zMetres(spacing)),
                        0, key.kind() == NaturalSparseParentPlan.NodeKind.CENTRE ? .3 : .4,
                        d.forcing().rainfallMetresPerYear(), d.forcing().runoffFraction(), d.forcing().parameters());
            }
            @Override public com.geolab.worldgen.natural.SparseRockModel.Profile rockProfile(com.geolab.worldgen.natural.SparseLandscapeEvolution.Node node,
                    int maximumSegments, java.util.function.LongConsumer work) {
                var profile = com.geolab.worldgen.geology.GeologicalContinuousProfile.compile(history, node.xMetres(), node.zMetres(),
                        d.minimumSourcedY(), node.bedrockYMetres(), maximumSegments, work);
                work.accept(profile.intervals().size());
                return new com.geolab.worldgen.natural.SparseRockModel.Profile(node.id(), profile.intervals().stream()
                        .map(i -> new com.geolab.worldgen.natural.SparseRockModel.Segment(i.lowY(), i.highY(), i.rock())).toList());
            }
            @Override public NaturalSparseParentPlan.BoundaryWitness boundary(NaturalSparseParentPlan.BoundaryQuery q) { return LAB.witness(q); }
        };
        var parent = NaturalSparseParentPlan.compileGeological(new NaturalSparseParentPlan.Identity(d.geology().declaration().seed(),
                        "qa-nonuniform-packing", source.fingerprint(), d.geology().fingerprint(), d.approvalEpoch()),
                List.of(new NaturalSparseParentPlan.Window("physical-support", d.output())), source, d.evolution(), d.parentLimits(), d.maximumSegments());
        check(parent.status() == NaturalSparseParentPlan.Status.COMPLETE, "nonuniform-packing physical evolution completes: " + parent.reason());
        var particles = SparseRockProvenance.verify(parent.evolution(), parent.plan(), d.particleLimits()).requireComplete();
        var query = SparseFinalSedimentQuery.compile(parent, particles, 4_000_000).requireComplete();
        check(query.uniformSedimentPorosity().isEmpty(), "nonuniform nodal packing must not become a fabricated per-height uniform capability");
        var inventory = query.inventory(-48, -48, 16, 16, LIMITS).requireComplete();
        check(inventory.sourcedSolidCubicMetres() > 0 && !inventory.components().isEmpty(), "nonuniform packing retains positive actual source inventory");
        close(inventory.sourcedSolidCubicMetres(), inventory.geometricSolidCubicMetres(), "nonuniform packing retains full-column geometric/source closure");
        System.out.println("CAUSAL_SEDIMENT_PACKING_CAPABILITY_OK uniform=false actual_source_inventory=true per_height_packing_assumed=false");
    }
    private record P(double x, double z, double solid, double mass) { }
    private static double[] independent(NaturalSparseParentPlan.Result parent, SparseRockProvenance.Evidence particles, String id, double[] r) {
        var nodes = new TreeMap<String, P>();
        for (var node : parent.evolution().nodes()) {
            double solid = 0, mass = 0;
            for (var source : particles.sedimentByNode().get(node.id())) if (source.id().equals(id)) { solid += source.solidM3(); mass += source.massKg(); }
            nodes.put(node.id(), new P(node.xMetres(), node.zMetres(), solid / node.areaSquareMetres(), mass / node.areaSquareMetres()));
        }
        double solid = 0, mass = 0;
        for (var t : parent.triangles()) {
            List<P> polygon = List.of(nodes.get(t.a()), nodes.get(t.b()), nodes.get(t.c()));
            polygon = clip(polygon, true, r[0], true); polygon = clip(polygon, true, r[2], false);
            polygon = clip(polygon, false, r[1], true); polygon = clip(polygon, false, r[3], false);
            if (polygon.size() < 3) continue;
            var a = polygon.getFirst();
            for (int i = 1; i + 1 < polygon.size(); i++) {
                var b = polygon.get(i); var c = polygon.get(i + 1);
                double area = Math.abs((b.x - a.x) * (c.z - a.z) - (c.x - a.x) * (b.z - a.z)) / 2;
                solid += area * (a.solid + b.solid + c.solid) / 3; mass += area * (a.mass + b.mass + c.mass) / 3;
            }
        }
        return new double[]{solid, mass};
    }
    private static List<P> clip(List<P> in, boolean xAxis, double bound, boolean greater) {
        if (in.isEmpty()) return in;
        var out = new ArrayList<P>(); var a = in.getLast(); double da = (xAxis ? a.x : a.z) - bound;
        for (var b : in) {
            double db = (xAxis ? b.x : b.z) - bound; boolean ai = greater ? da >= 0 : da <= 0, bi = greater ? db >= 0 : db <= 0;
            if (ai != bi) { double f = da / (da - db); out.add(new P(a.x + f * (b.x - a.x), a.z + f * (b.z - a.z), a.solid + f * (b.solid - a.solid), a.mass + f * (b.mass - a.mass))); }
            if (bi) out.add(b); a = b; da = db;
        }
        return out;
    }
    private static void cancellation(java.util.function.Supplier<?> action) {
        var sites = new AtomicInteger(); PlanningCancellation.run(() -> { sites.incrementAndGet(); return false; }, action);
        check(sites.get() > 4, "actual cancellation sites exist");
        for (int limit : new int[]{1, sites.get() / 2, sites.get() - 1}) {
            var count = new AtomicInteger(); rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> count.incrementAndGet() >= limit, action));
        }
    }
    private static void check(boolean ok, String message) { checks++; if (!ok) throw new AssertionError(message); }
    private static void close(double a, double b, String message) { check(Double.isFinite(a) && Double.isFinite(b) && Math.abs(a - b) <= 1e-9 * Math.max(1, Math.max(Math.abs(a), Math.abs(b))), message + ": " + a + "/" + b); }
    private static void rejects(Class<? extends Throwable> type, Runnable action) {
        try { action.run(); } catch (Throwable e) { check(type.isInstance(e), "Expected " + type + ", got " + e); return; }
        throw new AssertionError("Expected " + type);
    }
}
