package com.geolab.worldgen.causal;

import com.geolab.worldgen.geology.GeologicalFrame;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.natural.NaturalSparseParentPlan;
import com.geolab.worldgen.natural.SparseFinalHydrology;
import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Fixed-bed P2 QA only. Prescribed laboratory containment is NOT a natural
 * divide certificate, a flowing river, native water or production approval. */
public final class CausalWetProgramTest {
    private static long checks;
    private static final SparseLandscapeEvolution.Parameters INERT = new SparseLandscapeEvolution.Parameters(0, 0, 0, 0);
    private static final CausalWetCompiler.Exterior LAB = new CausalWetCompiler.Exterior() {
        @Override public String fingerprint() { return "prescribed-finite-laboratory-no-flux-v1"; }
        @Override public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery query) {
            return NaturalSparseParentPlan.BoundaryWitness.divide(query,
                    "Prescribed impermeable laboratory faces for this entire history, not inferred natural divides");
        }
    };

    public static void main(String[] args) throws Exception {
        var d = fixture(.5, 10_000_000);
        var prepared = CausalWetCompiler.prepare(d, LAB);
        completeParent(prepared);
        var boundary = containment(prepared, 1750);
        var result = CausalWetCompiler.finish(prepared, List.of(), boundary);
        var program = result.requireComplete();
        positiveOracle(d, prepared, program);
        unwalledFinalBed(d, prepared, program);
        identitiesAndQueries(d, prepared, program, boundary);
        negativeMatrix(d, prepared, boundary);
        cancellation(d, prepared, program, boundary);
        checkOwnership(program, Collections.newSetFromMap(new IdentityHashMap<>()));
        checkOwnership(program.realize(-1, -1), Collections.newSetFromMap(new IdentityHashMap<>()));
        System.out.println("CAUSAL_WET_PROGRAM_OK checks=" + checks + " lakes=" + program.lakes().size()
                + " parent_nodes=" + prepared.parent().mesh().nodes().size()
                + " triangles=" + prepared.parent().triangles().size() + " logical_work=" + result.workConsumed()
                + " qa_only=true fixed_bed=true laboratory_boundary=true natural_closure=false"
                + " native_quantization=false live_world=false full_mc_chunks_per_second=UNMEASURED");
    }

    private static void unwalledFinalBed(CausalWetCompiler.Declaration d, CausalWetCompiler.Prepared prepared,
                                         CausalWetCompiler.Program reference) {
        var outcome = CausalWetCompiler.finish(prepared, List.of(), List.of());
        check(outcome.complete(), "unwalled final bed: " + outcome.reason() + ": " + outcome.detail());
        var water = outcome.requireComplete();
        positiveOracle(d, prepared, water);
        var ledger = water.finalWater(); var baseline = reference.finalWater();
        double tolerance = d.waterLimits().relativeVolumeTolerance() * Math.max(1, ledger.retainedFiniteVolumeInputCubicMetres());
        check(bits(ledger.retainedFiniteVolumeInputCubicMetres()) == bits(baseline.retainedFiniteVolumeInputCubicMetres())
                && bits(ledger.newReceiptInputCubicMetres()) == bits(baseline.newReceiptInputCubicMetres())
                && bits(ledger.finalExportCubicMetres()) == bits(baseline.finalExportCubicMetres()), "unwalled exact physical inputs/exports");
        check(Math.abs(ledger.continuousTriangleStorageCubicMetres() - baseline.continuousTriangleStorageCubicMetres()) <= 2 * tolerance
                && Math.abs(ledger.residualCubicMetres()) <= tolerance, "unwalled storage respects original solver tolerance");
        check(!water.fingerprint().equals(reference.fingerprint()), "different exterior evidence must retain distinct identity");
        check(water.fingerprint().equals(CausalWetCompiler.finish(prepared, List.of(), List.of()).requireComplete().fingerprint()),
                "unchanged unwalled evidence remains bit deterministic");
        check(water.lakes().size() == reference.lakes().size(), "unwalled lake count");
        for (var lake : water.lakes()) {
            var before = reference.lakes().stream().filter(value -> value.focus().nodeId().equals(lake.focus().nodeId()))
                    .findFirst().orElseThrow();
            check(Math.abs(lake.surfaceYMetres() - before.surfaceYMetres()) <= 1e-8
                    && Math.abs(lake.waterCubicMetres() - before.waterCubicMetres()) <= 2 * tolerance
                    && lake.triangleIds().equals(before.triangleIds()), "unwalled lake physical/topological parity within solver tolerance");
            for (var edge : containment(prepared, 1750)) for (var triangle : prepared.parent().triangles()) {
                var ids = List.of(triangle.a(), triangle.b(), triangle.c());
                if (!lake.triangleIds().contains(triangle.id()) || !ids.contains(edge.a()) || !ids.contains(edge.b())) continue;
                var a = prepared.parent().mesh().nodes().stream().filter(node -> node.id().equals(edge.a())).findFirst().orElseThrow();
                var b = prepared.parent().mesh().nodes().stream().filter(node -> node.id().equals(edge.b())).findFirst().orElseThrow();
                check(lake.surfaceYMetres() < Math.min(a.surfaceYMetres(), b.surfaceYMetres()),
                        "unwalled wet triangle cannot cross its actual PL exterior edge");
            }
        }
        var extra = receipt(prepared, "unwalled-flood", "finite-unwalled-flood", water.lakes().getFirst().focus().nodeId(), 1e12);
        check(CausalWetCompiler.finish(prepared, List.of(extra), List.of()).reason().equals("WATER_BOUNDARY_UNKNOWN"),
                "water crossing actual exterior must remain unknown without a real receiving port");
        System.out.println("CAUSAL_WET_UNWALLED_FINAL_BED_OK lakes=" + water.lakes().size()
                + " storage_delta_m3=" + (ledger.continuousTriangleStorageCubicMetres() - baseline.continuousTriangleStorageCubicMetres())
                + " declared_volume_tolerance_m3=" + tolerance
                + " final_hydraulic_walls=false historical_exterior=laboratory natural_history_closure=false");
    }

    private static void positiveOracle(CausalWetCompiler.Declaration d, CausalWetCompiler.Prepared prepared,
                                       CausalWetCompiler.Program program) {
        check(!program.lakes().isEmpty() && program.finalWater().continuousTriangleStorageCubicMetres() > 0,
                "actual positive finite water, not a label or empty acceptance");
        double independentlyIntegratedRain = 0;
        var nodes = new TreeMap<String, SparseLandscapeEvolution.Node>();
        for (var node : prepared.parent().mesh().nodes()) {
            nodes.put(node.id(), node);
            double x = node.xMetres(), z = node.zMetres();
            // Independent causal forcing: roof cut plus the two prescribed shears.
            double bed = 1600 + 16 * Math.sin(2 * Math.PI * x / 128)
                    + 16 * Math.sin(2 * Math.PI * (x * Math.cos(Math.PI / 2) + z * Math.sin(Math.PI / 2)) / 128);
            close(node.bedrockYMetres(), bed, 1e-13, "history really supplies every sparse rock node");
            check(node.sedimentBulkThicknessMetres() == 0, "no fabricated initial sediment stock");
            var executed = prepared.parent().evolution().node(node.id());
            check(bits(node.bedrockYMetres()) == bits(executed.bedrockYMetres()), "fixed-bed evolution preserves nodal rock bits");
        }
        double independentWaterVolume = 0, area = 0;
        var byTriangle = new TreeMap<String, SparseFinalHydrology.Lake>();
        for (var lake : program.lakes()) for (String id : lake.triangleIds())
            check(byTriangle.put(id, lake) == null, "one lake per final triangle");
        for (var t : prepared.parent().triangles()) {
            var a = nodes.get(t.a()); var b = nodes.get(t.b()); var c = nodes.get(t.c());
            double triangleArea = Math.abs((b.xMetres() - a.xMetres()) * (c.zMetres() - a.zMetres())
                    - (c.xMetres() - a.xMetres()) * (b.zMetres() - a.zMetres())) / 2;
            area += triangleArea;
            independentlyIntegratedRain += triangleArea * d.forcing().rainfallMetresPerYear();
            var lake = byTriangle.get(t.id());
            if (lake != null) independentWaterVolume += integratedPositivePlane(triangleArea,
                    a.bedrockYMetres(), b.bedrockYMetres(), c.bedrockYMetres(), lake.surfaceYMetres());
            double x = (a.xMetres() + b.xMetres() + c.xMetres()) / 3;
            double z = (a.zMetres() + b.zMetres() + c.zMetres()) / 3;
            if (inside(d.supportRequest(), x, z)) {
                var sample = program.sample(x, z);
                close(sample.terrain().surfaceYMetres(), (a.surfaceYMetres() + b.surfaceYMetres() + c.surfaceYMetres()) / 3,
                        1e-13, "new PL model matches independent barycentric bed, not analytic interpolation claim");
                check(bits(sample.terrain().surfaceYMetres()) == bits(sample.water().bedYMetres()), "water queries exact final bed");
            }
        }
        close(area, 96 * 96, 1e-12, "complete supported mesh area, not requested-window rainfall only");
        close(program.historicalWater().rainfallCubicMetres(), independentlyIntegratedRain, 1e-12, "rain integrated from actual full support");
        close(program.historicalWater().runoffCubicMetres(), independentlyIntegratedRain * .6, 1e-12, "runoff fraction once");
        close(program.finalWater().retainedFiniteVolumeInputCubicMetres(), independentlyIntegratedRain * .6, 1e-12,
                "only executed retained water feeds final standing water");
        close(independentWaterVolume, program.finalWater().continuousTriangleStorageCubicMetres(), 1e-8,
                "independent sorted-height cubic integral agrees with clipped-polygon lake storage");
        close(independentWaterVolume, independentlyIntegratedRain * .6, 1e-8, "water closes without replaying rainfall");
        check(program.finalWater().newReceiptInputCubicMetres() == 0 && program.exports().isEmpty(), "no invented external receipt or drain");
        check(program.solids().detachedBedrockCubicMetres() == 0 && program.solids().depositedCubicMetres() == 0,
                "inert solid processes make no coupling claim");
        var wet = program.sample(-32, -32);
        check(wet.water().depthMetres() > 1, "positive interior lake has actual depth, not shallow top-only water");
        check(!program.publicationAuthorized() && !program.nativeBlockQuantizationPerformed(), "continuous QA cannot publish native water");
    }

    /** Integral of max(head-linear-height,0), derived from the sorted-height
     * triangular area distribution; independent of the solver's polygon clip. */
    private static double integratedPositivePlane(double area, double a, double b, double c, double head) {
        double[] h = {a, b, c}; java.util.Arrays.sort(h);
        if (head <= h[0]) return 0;
        if (head >= h[2]) return area * (head - (h[0] + h[1] + h[2]) / 3);
        double low = head - h[0], span = h[2] - h[0];
        if (h[0] == h[1]) return area * (low * low / span - low * low * low / (3 * span * span));
        if (h[1] == h[2]) return area * low * low * low / (3 * span * span);
        double integral = low * low * low / ((h[1] - h[0]) * span);
        if (head > h[1]) {
            double middle = head - h[1];
            integral -= middle * middle * middle / ((h[1] - h[0]) * (h[2] - h[1]));
        }
        return area * integral / 3;
    }

    private static void identitiesAndQueries(CausalWetCompiler.Declaration d, CausalWetCompiler.Prepared prepared,
                                             CausalWetCompiler.Program program,
                                             List<SparseFinalHydrology.BoundarySupport> boundary) throws Exception {
        var reverse = new ArrayList<>(boundary); Collections.reverse(reverse);
        check(program.fingerprint().equals(CausalWetCompiler.finish(prepared, List.of(), reverse).requireComplete().fingerprint()),
                "boundary input order does not change canonical result");
        var repeated = CausalWetCompiler.prepare(d, LAB);
        var again = CausalWetCompiler.finish(repeated, List.of(), containment(repeated, 1750)).requireComplete();
        check(program.fingerprint().equals(again.fingerprint()), "reconstruction has deterministic recipe/source/execution/evidence identity");
        var a = program.realize(-1, -1); var b = program.realize(0, 0);
        check(a.equals(program.realize(-1, -1)), "A-B-A request order cannot debit/credit stock");
        check(a.programFingerprint().equals(b.programFingerprint()), "adjacent demand windows share one physical water account");
        for (int i = 0; i < 256; i++) {
            var direct = program.sample(-16 + i % 16 + .5, -16 + i / 16 + .5);
            check(a.columns().get(i).equals(direct), "requested 256 columns are direct final queries");
        }
        try (var executor = Executors.newFixedThreadPool(4)) {
            var jobs = new ArrayList<java.util.concurrent.Callable<CausalWetCompiler.ChunkView>>();
            for (int i = 0; i < 8; i++) jobs.add(() -> program.realize(-1, -1));
            for (var future : executor.invokeAll(jobs)) check(a.equals(future.get()), "immutable concurrent demand");
        }
        rejects(UnsupportedOperationException.class, () -> a.columns().clear(), "chunk query result owns immutable columns");
        rejects(IllegalArgumentException.class, () -> program.sample(16, 0), "half-open output support");
        rejects(IllegalArgumentException.class, () -> program.sample(Double.NaN, 0), "no nonfinite query");
        rejects(IllegalArgumentException.class, () -> program.realize(1, 0), "no unapproved adjacent output");
        rejects(ArithmeticException.class, () -> program.realize(Integer.MAX_VALUE, 0), "no integer wraparound");
        check(program.workConsumed() == again.workConsumed(), "queries never mutate compile-time ledger/work");
        check(program.recipe().modules().containsKey("standing-water")
                && !program.recipe().modules().containsKey("STREAM_EROSION"), "inactive erosion is not advertised as a scientific capability");
        check(!program.recipe().fingerprint().equals(d.geology().approval().recipe().fingerprint()), "new PL model cannot borrow old dry identity");
        var dry = CausalWetCompiler.prepare(fixture(0, 10_000_000), LAB);
        var noRain = CausalWetCompiler.finish(dry, List.of(), containment(dry, 1750)).requireComplete();
        check(noRain.lakes().isEmpty() && noRain.finalWater().continuousTriangleStorageCubicMetres() == 0, "no water when no finite source");
        check(!noRain.fingerprint().equals(program.fingerprint()), "climate is scientific identity");
    }

    private static void negativeMatrix(CausalWetCompiler.Declaration d, CausalWetCompiler.Prepared prepared,
                                       List<SparseFinalHydrology.BoundarySupport> boundary) {
        var unknown = new CausalWetCompiler.Exterior() {
            @Override public String fingerprint() { return "unproved-exterior-v1"; }
            @Override public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
                return NaturalSparseParentPlan.BoundaryWitness.unknown(q, "No natural whole-history divide/receiver proof");
            }
        };
        var unsupported = CausalWetCompiler.prepare(d, unknown);
        var noParent = CausalWetCompiler.finish(unsupported, List.of(), List.of());
        check(!noParent.complete() && noParent.reason().equals("PARENT_BOUNDARY_UNKNOWN"), "unknown exterior is never silently a wall");
        rejects(IllegalStateException.class, noParent::requireComplete, "unknown offers no partial program");
        var wrong = new ArrayList<>(boundary); var first = wrong.getFirst();
        wrong.set(0, new SparseFinalHydrology.BoundarySupport(first.a(), first.b(), first.parentFingerprint(),
                "foreign-bed", first.kind(), first.containedThroughHeadMetres(), first.portId(), first.evidence()));
        check(CausalWetCompiler.finish(prepared, List.of(), wrong).reason().equals("WATER_FOREIGN_EVIDENCE"),
                "old boundary cannot authorize another final bed");
        String node = prepared.parent().mesh().nodes().getFirst().id();
        var receipt = receipt(prepared, "extra", "finite-external-water", node, 1);
        var twice = CausalWetCompiler.finish(prepared, List.of(receipt,
                receipt(prepared, "second-id", "finite-external-water", node, 1)), boundary);
        check(twice.reason().equals("WATER_REPLAYED_STOCK"), "two receipt IDs do not duplicate a finite source account");
        var replay = CausalWetCompiler.finish(prepared, List.of(receipt(prepared, "replay", "retained/old", node, 1)), boundary);
        check(replay.reason().equals("WATER_REPLAYED_STOCK"), "historical retained stock cannot be supplied twice");
        var extra = CausalWetCompiler.finish(prepared, List.of(receipt), boundary).requireComplete();
        close(extra.finalWater().continuousTriangleStorageCubicMetres(),
                prepared.parent().evolution().waterBalance().retainedRunoffCubicMetres() + 1, 1e-8, "independent finite source credited once");
        var exhausted = CausalWetCompiler.finish(CausalWetCompiler.prepare(fixture(.5, 1), LAB), List.of(), List.of());
        check(!exhausted.complete() && exhausted.workConsumed() <= 1, "whole-chain budget exhaustion stays UNKNOWN");
        long total = CausalWetCompiler.finish(prepared, List.of(), boundary).workConsumed();
        var oneLess = CausalWetCompiler.prepare(fixture(.5, total - 1), LAB);
        completeParent(oneLess);
        var lateExhaustion = CausalWetCompiler.finish(oneLess, List.of(), containment(oneLess, 1750));
        check(!lateExhaustion.complete() && lateExhaustion.workConsumed() <= total - 1,
                "water solve consumes the same allowance; stage transition cannot reset the budget");
        var hugeList = new java.util.AbstractList<SparseFinalHydrology.WaterReceipt>() {
            @Override public int size() { return Integer.MAX_VALUE; }
            @Override public SparseFinalHydrology.WaterReceipt get(int index) {
                throw new AssertionError("Budget must be checked before copying/reading oversized input");
            }
        };
        check(CausalWetCompiler.finish(prepared, hugeList, boundary).reason().equals("WATER_WORK_EXHAUSTED"),
                "oversized input is rejected before allocating its owned copy");
        int inventorySize = Math.toIntExact(Math.min(d.waterLimits().maximumWork(),
                d.maximumCombinedWork() - prepared.parent().workConsumed()) - boundary.size());
        var individuallyAffordable = new java.util.AbstractList<SparseFinalHydrology.WaterReceipt>() {
            @Override public int size() { return inventorySize; }
            @Override public SparseFinalHydrology.WaterReceipt get(int index) { throw new AssertionError("Do not traverse combined oversize input"); }
            @Override public Object[] toArray() { throw new AssertionError("Compiler must defer ownership to bounded solve"); }
        };
        var refusedOwnership = CausalWetCompiler.finish(prepared, individuallyAffordable, boundary);
        check(refusedOwnership.reason().equals("WATER_WORK_EXHAUSTED")
                && refusedOwnership.workConsumed() == prepared.parent().workConsumed() + 1,
                "combined geometry/inventory refusal before compiler ownership; one water entry charge");
        var multi = new CausalWetCompiler.Declaration(d.geology(), d.epoch(), d.approvalEpoch(),
                new StagedMetrePatch.Bounds(-48, -48, 80, 80), d.forcing(), d.evolution(), d.parentLimits(),
                d.waterLimits(), d.maximumCombinedWork());
        var ambiguous = CausalWetCompiler.prepare(multi, LAB); completeParent(ambiguous);
        check(CausalWetCompiler.finish(ambiguous, List.of(), containment(ambiguous, 1750)).reason().equals("WATER_ROUTING_AMBIGUOUS"),
                "retained first failing support: ambiguous source is not forcibly assigned to a basin");
        rejects(IllegalArgumentException.class, () -> new CausalWetCompiler.Forcing(1, .5,
                new SparseLandscapeEvolution.Parameters(0, .1, .1, 0)), "porous rock erosion is not silently accepted by fixed-bed v1");
        // Unbounded final fill must not be certified from historical NO_FLUX faces.
        var huge = receipt(prepared, "too-much", "finite-large-external", node, 1e12);
        var open = CausalWetCompiler.finish(prepared, List.of(huge), List.of());
        check(!open.complete() && open.reason().equals("WATER_BOUNDARY_UNKNOWN"), "missing final containment/receiver cannot export infinite stock");
    }

    private static void cancellation(CausalWetCompiler.Declaration d, CausalWetCompiler.Prepared prepared,
                                      CausalWetCompiler.Program program, List<SparseFinalHydrology.BoundarySupport> boundary) {
        rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> true,
                () -> CausalWetCompiler.prepare(d, LAB)), "cancel before source work");
        var reads = new AtomicInteger();
        rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> reads.incrementAndGet() > 20,
                () -> CausalWetCompiler.prepare(d, LAB)), "cancel mid source without converting it to physical rejection");
        var evolutionChecks = new AtomicInteger();
        rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> evolutionChecks.incrementAndGet() > 2,
                () -> SparseLandscapeEvolution.evolve(prepared.parent().mesh(), prepared.parent().plan())), "cancel inside existing numerical evolution");
        var waterChecks = new AtomicInteger();
        rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> waterChecks.incrementAndGet() > 8,
                () -> CausalWetCompiler.finish(prepared, List.of(), boundary)), "cancel inside topology/water work");
        var realizationChecks = new AtomicInteger();
        rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> realizationChecks.incrementAndGet() > 20,
                () -> program.realize(-1, -1)), "no partial demand artifact escapes cancellation");
        check(program.realize(-1, -1).columns().size() == 256, "cancelled scratch does not poison later demand");
        check(CausalWetCompiler.finish(prepared, List.of(), boundary).requireComplete().fingerprint().equals(program.fingerprint()),
                "no stock mutation after cancelled water solve");
    }

    private static void checkOwnership(Object value, Set<Object> seen) throws Exception {
        if (value == null || !seen.add(value)) return;
        check(!(value instanceof NaturalSparseParentPlan.Result) && !(value instanceof SparseLandscapeEvolution.Mesh)
                && !(value instanceof SparseLandscapeEvolution.Result) && !(value instanceof NaturalSparseParentPlan.Source)
                && !(value instanceof CausalWetCompiler.Exterior) && !(value instanceof CausalWetCompiler.Prepared)
                && !(value instanceof CausalWetCompiler.Declaration) && !(value instanceof CausalDryProgram)
                && !(value instanceof SparseLandscapeEvolution.NodeState) && !(value instanceof SparseLandscapeEvolution.Transfer),
                "completed query graph owns no solver/source/epoch scratch: " + value.getClass());
        if (value instanceof Map<?, ?> map) { for (var e : map.entrySet()) { checkOwnership(e.getKey(), seen); checkOwnership(e.getValue(), seen); } }
        else if (value instanceof Iterable<?> iterable) { for (Object item : iterable) checkOwnership(item, seen); }
        else if (value instanceof java.util.Optional<?> optional) { if (optional.isPresent()) checkOwnership(optional.get(), seen); }
        else if (value instanceof Object[] array) { for (Object item : array) checkOwnership(item, seen); }
        else if (value.getClass().getName().startsWith("com.geolab.")) for (var field : value.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers())) continue;
            field.setAccessible(true); checkOwnership(field.get(value), seen);
        }
    }

    private static CausalWetCompiler.Declaration fixture(double rain, long work) {
        var base = CausalDryProgramTest.fixture(73, true, false); var h = base.history();
        var frame = new GeologicalFrame(List.of(new GeologicalFrame.Fold("fold-x", 40, 16, 128, 0),
                new GeologicalFrame.Fold("fold-z", 42, 16, 128, Math.PI / 2)));
        var history = new GeologicalHistory(h.parent(), h.layers(), h.intrusions(), h.paleoSurfaceY(), frame, List.of(), List.of());
        var geology = CausalDryCompiler.compile(new CausalDryCompiler.Declaration(base.seed(), base.epoch(), history,
                base.historicalSupport(), base.outputDomain(), base.stripping(), base.requiredCapabilities()));
        var plan = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("finite-rainfall", 1, 1,
                Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION))),
                new SparseLandscapeEvolution.Limits(1000, 4000, 128, 2_000_000, 1, 1e-8, .2, 1e-8));
        return new CausalWetCompiler.Declaration(geology, "modern-finite-water", 1,
                new StagedMetrePatch.Bounds(-48, -48, 64, 64), new CausalWetCompiler.Forcing(rain, .6, INERT), plan,
                new NaturalSparseParentPlan.Limits(16, 1000, 4_000_000, 0),
                new SparseFinalHydrology.Limits(1000, 4000, 4_000_000, 96, 1e-10, 1800), work);
    }

    private static List<SparseFinalHydrology.BoundarySupport> containment(CausalWetCompiler.Prepared p, double head) {
        completeParent(p);
        var counts = new TreeMap<String, Integer>(); var pairs = new TreeMap<String, List<String>>();
        for (var t : p.parent().triangles()) for (var pair : List.of(List.of(t.a(), t.b()), List.of(t.b(), t.c()), List.of(t.c(), t.a()))) {
            var ordered = pair.stream().sorted().toList(); String id = ordered.toString();
            counts.merge(id, 1, Integer::sum); pairs.put(id, ordered);
        }
        var boundary = new ArrayList<SparseFinalHydrology.BoundarySupport>();
        counts.forEach((id, count) -> {
            if (count == 1) boundary.add(new SparseFinalHydrology.BoundarySupport(pairs.get(id).get(0), pairs.get(id).get(1),
                    p.parent().fingerprint(), p.parent().reconstruction().finalField().fingerprint(),
                    SparseFinalHydrology.BoundaryKind.CONTAINED_THROUGH_HEAD, head, "",
                    "Prescribed laboratory impermeable containment through finite head; no natural closure claim"));
        });
        return List.copyOf(boundary);
    }
    private static SparseFinalHydrology.WaterReceipt receipt(CausalWetCompiler.Prepared p, String id, String account, String node, double amount) {
        return new SparseFinalHydrology.WaterReceipt(id, account, p.parent().fingerprint(),
                p.parent().reconstruction().finalField().fingerprint(), "independent-finite-laboratory-supply/" + id,
                node, amount, amount, "Finite supplied QA inventory; not historical rainfall/runoff");
    }
    private static void completeParent(CausalWetCompiler.Prepared p) {
        check(p.parent().status() == NaturalSparseParentPlan.Status.COMPLETE, "complete fixed-bed parent: " + p.parent().reason() + ": " + p.parent().detail());
    }
    private static boolean inside(StagedMetrePatch.Bounds b, double x, double z) {
        return x >= b.minX() && z >= b.minZ() && x < (long) b.minX() + b.width() && z < (long) b.minZ() + b.depth();
    }
    private static long bits(double value) { return Double.doubleToRawLongBits(value); }
    private static void close(double a, double b, double tolerance, String message) {
        check(Math.abs(a - b) <= tolerance * Math.max(1, Math.max(Math.abs(a), Math.abs(b))), message + ": " + a + " != " + b);
    }
    private static void check(boolean condition, String message) { checks++; if (!condition) throw new AssertionError(message); }
    private static void rejects(Class<? extends Throwable> type, Runnable work, String message) {
        checks++;
        try { work.run(); } catch (Throwable error) {
            if (type.isInstance(error)) return;
            throw new AssertionError(message + ": wrong exception", error);
        }
        throw new AssertionError(message + ": unexpectedly accepted");
    }
}
