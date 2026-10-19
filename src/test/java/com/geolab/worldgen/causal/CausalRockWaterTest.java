package com.geolab.worldgen.causal;

import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.natural.NaturalSparseParentPlan;
import com.geolab.worldgen.natural.SparseFinalHydrology;
import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.natural.SparseFinalWaterVoxelPlan;
import com.geolab.worldgen.natural.SparseFinalPhaseColumnPlan;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.metre.StagedMetrePatch;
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

/** Independent storage integral on the changed bed, not the original dry roof. */
public final class CausalRockWaterTest {
    private static long checks;
    private static final CausalWetCompiler.Exterior LAB = new CausalWetCompiler.Exterior() {
        @Override public String fingerprint() { return "prescribed-rock-water-laboratory-wall-v1"; }
        @Override public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            return NaturalSparseParentPlan.BoundaryWitness.divide(q, "Prescribed laboratory wall, not natural closure evidence");
        }
    };
    public static void main(String[] args) throws Exception {
        var d = fixture(10_000_000);
        long start = System.nanoTime();
        var p = CausalRockWaterCompiler.prepare(d, LAB);
        var parent = p.parent(); parent.requireComplete();
        var boundary = containment(parent);
        var outcome = CausalRockWaterCompiler.finish(p, List.of(), boundary);
        check(outcome.complete(), outcome.reason() + ": " + outcome.detail());
        var program = outcome.requireComplete();
        double compileMs = (System.nanoTime() - start) / 1e6;
        var unwalled = CausalRockWaterCompiler.finish(p, List.of(), List.of());
        check(unwalled.complete(), "unwalled changed final bed: " + unwalled.reason() + ": " + unwalled.detail());
        var naturalFinal = unwalled.requireComplete();
        var ledger = naturalFinal.finalWater(); var baseline = program.finalWater();
        double tolerance = d.waterLimits().relativeVolumeTolerance() * Math.max(1, ledger.retainedFiniteVolumeInputCubicMetres());
        check(Double.doubleToRawLongBits(ledger.retainedFiniteVolumeInputCubicMetres()) == Double.doubleToRawLongBits(baseline.retainedFiniteVolumeInputCubicMetres())
                && Double.doubleToRawLongBits(ledger.newReceiptInputCubicMetres()) == Double.doubleToRawLongBits(baseline.newReceiptInputCubicMetres())
                && Double.doubleToRawLongBits(ledger.finalExportCubicMetres()) == Double.doubleToRawLongBits(baseline.finalExportCubicMetres()),
                "unwalled exact changed-bed inputs/exports");
        check(Math.abs(ledger.continuousTriangleStorageCubicMetres() - baseline.continuousTriangleStorageCubicMetres()) <= 2 * tolerance
                && Math.abs(ledger.residualCubicMetres()) <= tolerance, "unwalled changed-bed original solver tolerance");
        check(!naturalFinal.fingerprint().equals(program.fingerprint()), "unwalled evidence has distinct identity");
        check(naturalFinal.fingerprint().equals(CausalRockWaterCompiler.finish(p, List.of(), List.of()).requireComplete().fingerprint()),
                "unchanged unwalled changed-bed evidence remains bit deterministic");
        check(naturalFinal.lakes().size() == program.lakes().size(), "unwalled changed-bed lake count");
        for (var lake : naturalFinal.lakes()) {
            var before = program.lakes().stream().filter(value -> value.focus().nodeId().equals(lake.focus().nodeId())).findFirst().orElseThrow();
            check(Math.abs(lake.surfaceYMetres() - before.surfaceYMetres()) <= 1e-8
                    && Math.abs(lake.waterCubicMetres() - before.waterCubicMetres()) <= 2 * tolerance
                    && lake.triangleIds().equals(before.triangleIds()), "unwalled changed-bed lake physical/topological parity");
        }
        check(program.solids().detachedBedrockCubicMetres() > 0 && program.solids().depositedCubicMetres() > 0,
                "final water really follows positive incision/deposition");
        check(!program.lakes().isEmpty() && program.finalWater().continuousTriangleStorageCubicMetres() > 0,
                "positive final water, not dry acceptance");
        var nodes = new TreeMap<String, SparseLandscapeEvolution.Node>();
        parent.mesh().nodes().forEach(node -> nodes.put(node.id(), node));
        var lakeByTriangle = new TreeMap<String, SparseFinalHydrology.Lake>();
        for (var lake : program.lakes()) for (String id : lake.triangleIds()) check(lakeByTriangle.put(id, lake) == null, "one lake per triangle");
        double integrated = 0, unwalledIntegrated = 0, area = 0; boolean changed = false;
        for (var triangle : parent.triangles()) {
            var a = nodes.get(triangle.a()); var b = nodes.get(triangle.b()); var c = nodes.get(triangle.c());
            double triangleArea = Math.abs((b.xMetres() - a.xMetres()) * (c.zMetres() - a.zMetres())
                    - (c.xMetres() - a.xMetres()) * (b.zMetres() - a.zMetres())) / 2;
            area += triangleArea;
            double ha = finalHeight(parent, a), hb = finalHeight(parent, b), hc = finalHeight(parent, c);
            changed |= Double.doubleToRawLongBits(ha) != Double.doubleToRawLongBits(a.surfaceYMetres());
            var lake = lakeByTriangle.get(triangle.id());
            if (lake != null) integrated += positivePlane(triangleArea, ha, hb, hc, lake.surfaceYMetres());
            var unwalledLake = naturalFinal.lakes().stream().filter(value -> value.triangleIds().contains(triangle.id())).findFirst();
            if (unwalledLake.isPresent()) {
                double head = unwalledLake.get().surfaceYMetres();
                unwalledIntegrated += positivePlane(triangleArea, ha, hb, hc, head);
                for (var edge : boundary) {
                    var ids = List.of(triangle.a(), triangle.b(), triangle.c());
                    if (ids.contains(edge.a()) && ids.contains(edge.b()))
                        check(head < Math.min(finalHeight(parent, nodes.get(edge.a())), finalHeight(parent, nodes.get(edge.b()))),
                                "unwalled changed-bed wet triangle stays below actual exterior edge");
                }
            }
            double x = (a.xMetres() + b.xMetres() + c.xMetres()) / 3;
            double z = (a.zMetres() + b.zMetres() + c.zMetres()) / 3;
            if (x >= -48 && z >= -48 && x < 16 && z < 16) {
                var sample = program.sample(x, z);
                close(sample.terrain().surfaceYMetres(), (ha + hb + hc) / 3, 1e-12, "independent final nodal solids/packing -> PL bed");
                check(Double.doubleToRawLongBits(sample.terrain().surfaceYMetres()) == Double.doubleToRawLongBits(sample.water().bedYMetres()),
                        "terrain and water query one exact final field");
            }
        }
        check(changed, "final water never silently reuses initial geometry");
        close(area, 96 * 96, 1e-12, "full physical support");
        close(program.historicalWater().rainfallCubicMetres(), area, 1e-12, "rain counted once across full support");
        close(program.finalWater().retainedFiniteVolumeInputCubicMetres(), area * .8, 1e-12, "historical retained inventory once");
        close(integrated, area * .8, 1e-8, "independent sorted-height cubic storage integral");
        close(integrated, program.finalWater().continuousTriangleStorageCubicMetres(), 1e-8, "changed-bed water storage closes");
        close(unwalledIntegrated, ledger.continuousTriangleStorageCubicMetres(), 1e-8, "independent unwalled changed-bed storage integral");
        check(Math.abs(unwalledIntegrated - ledger.retainedFiniteVolumeInputCubicMetres()) <= tolerance,
                "independent unwalled integral closes within original solver tolerance");
        System.out.println("CAUSAL_ROCK_WATER_UNWALLED_FINAL_BED_OK lakes=" + naturalFinal.lakes().size()
                + " storage_delta_m3=" + (ledger.continuousTriangleStorageCubicMetres() - baseline.continuousTriangleStorageCubicMetres())
                + " declared_volume_tolerance_m3=" + tolerance
                + " final_hydraulic_walls=false historical_exterior=laboratory natural_history_closure=false");
        close(program.particles().ledger().solidResidualM3(), 0, 1e-8, "water step preserves particle solid closure");
        close(program.particles().ledger().massResidualKg(), 0, 1e-6, "water step preserves particle mass closure");
        check(program.finalWater().newReceiptInputCubicMetres() == 0 && program.exports().isEmpty(), "no fabricated external water/export");
        check(!program.publicationAuthorized() && !program.nativeBlockQuantizationPerformed(), "no native or world authority");
        var reversed = new ArrayList<>(boundary); Collections.reverse(reversed);
        check(program.fingerprint().equals(CausalRockWaterCompiler.finish(p, List.of(), reversed).requireComplete().fingerprint()), "canonical boundary order");
        var again = CausalRockWaterCompiler.prepare(d, LAB);
        check(program.fingerprint().equals(CausalRockWaterCompiler.finish(again, List.of(), containment(again.parent())).requireComplete().fingerprint()),
                "deterministic source/particle/final-water identity");
        var view = program.realize(-1, -1); program.realize(0, 0);
        waterIntentPartition(parent, program, boundary);
        jointPhasePartition(parent, program);
        check(view.equals(program.realize(-1, -1)), "A-B-A cannot spend physical inventory twice");
        for (int i = 0; i < 256; i++) check(view.columns().get(i).equals(program.sample(-16 + i % 16 + .5, -16 + i / 16 + .5)), "chunk observations only");
        try (var executor = Executors.newFixedThreadPool(4)) {
            var jobs = new ArrayList<java.util.concurrent.Callable<CausalRockWaterCompiler.ChunkView>>();
            for (int i = 0; i < 8; i++) jobs.add(() -> program.realize(-1, -1));
            for (var future : executor.invokeAll(jobs)) check(view.equals(future.get()), "concurrent immutable observations");
        }
        var stale = new ArrayList<>(boundary); var first = stale.getFirst();
        stale.set(0, new SparseFinalHydrology.BoundarySupport(first.a(), first.b(), first.parentFingerprint(),
                parent.reconstruction().initial().fingerprint(), first.kind(), first.containedThroughHeadMetres(), first.portId(), first.evidence()));
        check(CausalRockWaterCompiler.finish(p, List.of(), stale).reason().equals("WATER_FOREIGN_EVIDENCE"), "initial-bed evidence cannot authorize changed final bed");
        var extra = receipt(parent, "extra", "independent-finite-source", program.lakes().getFirst().focus().nodeId(), 1);
        var supplied = CausalRockWaterCompiler.finish(p, List.of(extra), boundary).requireComplete();
        close(supplied.finalWater().continuousTriangleStorageCubicMetres(), integrated + 1, 1e-8, "finite new water source consumed once");
        var duplicate = receipt(parent, "duplicate", extra.sourceAccountId(), extra.receivingNodeId(), 1);
        check(CausalRockWaterCompiler.finish(p, List.of(extra, duplicate), boundary).reason().equals("WATER_REPLAYED_STOCK"), "renaming receipt cannot duplicate stock");
        var huge = receipt(parent, "huge", "finite-large-lab", extra.receivingNodeId(), 1e12);
        check(CausalRockWaterCompiler.finish(p, List.of(huge), List.of()).reason().equals("WATER_BOUNDARY_UNKNOWN"), "historical wall is not infinite final containment");
        long rockWork = CausalRockEvolutionCompiler.finish(CausalRockEvolutionCompiler.prepare(d.rock(), LAB)).workConsumed();
        for (long budget : new long[]{1, rockWork, outcome.workConsumed() - 1}) {
            var limited = CausalRockWaterCompiler.prepare(fixture(budget), LAB);
            var result = CausalRockWaterCompiler.finish(limited, List.of(), limited.parent().status() == NaturalSparseParentPlan.Status.COMPLETE
                    ? containment(limited.parent()) : List.of());
            check(!result.complete() && result.workConsumed() <= budget, "single source/erosion/audit/final-water allowance");
        }
        var hugeList = new java.util.AbstractList<SparseFinalHydrology.WaterReceipt>() {
            @Override public int size() { return Integer.MAX_VALUE; }
            @Override public SparseFinalHydrology.WaterReceipt get(int index) { throw new AssertionError("Do not copy oversized input"); }
        };
        check(CausalRockWaterCompiler.finish(p, hugeList, boundary).reason().equals("WATER_WORK_EXHAUSTED"), "input preflight before copy");
        int inventorySize = Math.toIntExact(Math.min(d.rock().maximumCombinedWork() - rockWork,
                d.waterLimits().maximumWork()) - boundary.size());
        var individuallyAffordable = new java.util.AbstractList<SparseFinalHydrology.WaterReceipt>() {
            @Override public int size() { return inventorySize; }
            @Override public SparseFinalHydrology.WaterReceipt get(int index) { throw new AssertionError("Do not traverse combined oversize input"); }
            @Override public Object[] toArray() { throw new AssertionError("Compiler must defer ownership to bounded solve"); }
        };
        var refusedOwnership = CausalRockWaterCompiler.finish(p, individuallyAffordable, boundary);
        check(refusedOwnership.reason().equals("WATER_WORK_EXHAUSTED") && refusedOwnership.workConsumed() == rockWork + 1,
                "combined geometry/inventory refusal before compiler ownership; one water entry charge");
        rejects(IllegalArgumentException.class, () -> program.sample(16, 0));
        rejects(ArithmeticException.class, () -> program.realize(Integer.MAX_VALUE, 0));
        rejects(UnsupportedOperationException.class, () -> view.columns().clear());
        var polls = new AtomicInteger();
        rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> polls.incrementAndGet() > 8,
                () -> CausalRockWaterCompiler.finish(p, List.of(), boundary)));
        rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> true, () -> program.realize(0, 0)));
        check(program.fingerprint().equals(CausalRockWaterCompiler.finish(p, List.of(), boundary).requireComplete().fingerprint()), "cancelled scratch cannot mutate completed evidence");
        var seen = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
        checkOwnership(program, seen);
        check(seen.stream().filter(value -> value instanceof SparseHistoryReconstruction.FrozenField).count() == 1, "one shared final field, no retained initial duplicate");
        System.out.println("CAUSAL_ROCK_WATER_OK checks=" + checks + " work=" + outcome.workConsumed() + " compile_ms=" + compileMs
                + " final_storage_m3=" + integrated + " changed_bed=true particles=true laboratory_boundary=true natural_closure=false"
                + " transient_feedback=false native=false gameplay=false full_mc_chunks_per_second=UNMEASURED");
    }
    private static CausalRockWaterCompiler.Declaration fixture(long budget) {
        return new CausalRockWaterCompiler.Declaration(CausalRockEvolutionTest.fixture(budget, 10_000_000, 4096),
                new SparseFinalHydrology.Limits(1000, 4000, 4_000_000, 96, 1e-10, 1800));
    }
    private static void waterIntentPartition(NaturalSparseParentPlan.Result parent, CausalRockWaterCompiler.Program program,
                                             List<SparseFinalHydrology.BoundarySupport> boundary) throws Exception {
        var limits = new SparseFinalWaterVoxelPlan.Limits(4096, 1_000_000, 10_000_000);
        var water = SparseFinalHydrology.solve(parent, List.of(), boundary, fixture(10_000_000).waterLimits());
        var bounds = new StagedMetrePatch.Bounds(-48, -48, 64, 64);
        var whole = SparseFinalWaterVoxelPlan.compile(water, bounds, limits).requireComplete();
        double amount = 0, residual = 0; long cubes = 0;
        for (int cz = -3; cz < 1; cz++) for (int cx = -3; cx < 1; cx++) {
            var result = program.waterIntents(cx, cz, limits); var plan = result.requireComplete();
            check(plan.finalGeometryFingerprint().equals(program.finalGeometryFingerprint())
                    && !plan.finalGeometryFingerprint().equals(parent.reconstruction().initial().fingerprint()),
                    "native water intents bind actual incised/deposited bed, never initial roof");
            for (int i = 0; i < 256; i++) {
                var column = plan.columns().get(i); int x = cx * 16 + i % 16, z = cz * 16 + i / 16;
                check(column.equals(whole.columns().get((z + 48) * 64 + x + 48)), "whole output or separate chunks have identical spatial water accounts");
                if (column.range().isPresent()) {
                    var range = column.range().orElseThrow();
                    for (double dx : new double[]{.125, .5, .875}) for (double dz : new double[]{.125, .5, .875}) {
                        var actual = program.sample(x + dx, z + dz);
                        check(range.minY() >= actual.terrain().surfaceYMetres()
                                && actual.water().surfaceYMetres().isPresent()
                                && range.maxYExclusive() <= actual.water().surfaceYMetres().orElseThrow(),
                                "entire admitted water prism is supported by the changed final bed/head at independent subcell samples");
                    }
                }
            }
            amount += plan.accounting().observedContinuousWaterCubicMetres();
            residual += plan.accounting().unrepresentedContinuousWaterCubicMetres(); cubes += plan.accounting().fullUnitVoxelCubes();
        }
        close(amount, whole.accounting().observedContinuousWaterCubicMetres(), 1e-11, "16 disjoint chunk views never credit whole lake16 times");
        check(cubes == whole.accounting().fullUnitVoxelCubes() && amount > 0 && cubes > 0, "positive changed-bed water quantization and exact discrete partition");
        close(residual + cubes, amount, 1e-11, "changed-bed discrete water plus explicit unrepresented remainder");
        close(amount, independentOutputWater(parent, program, bounds), 1e-9, "independent clipped final-node geometry integrates the entire requested output");
        check(amount <= program.finalWater().continuousTriangleStorageCubicMetres() + 1e-8, "output observation is not an additional physical water source");
        var reference = program.waterIntents(-1, -1, limits).requireComplete();
        program.waterIntents(0, 0, limits).requireComplete();
        check(reference.fingerprint().equals(program.waterIntents(-1, -1, limits).requireComplete().fingerprint()), "water intents A-B-A are immutable observations");
        try (var pool = Executors.newFixedThreadPool(2)) {
            var jobs = List.<java.util.concurrent.Callable<String>>of(
                    () -> program.waterIntents(-1, -1, limits).requireComplete().fingerprint(),
                    () -> program.waterIntents(-1, -1, limits).requireComplete().fingerprint());
            for (var future : pool.invokeAll(jobs)) check(future.get().equals(reference.fingerprint()), "concurrent chunk water observations cannot spend shared stock");
        }
        rejects(IllegalArgumentException.class, () -> program.waterIntents(1, 0, limits));
        rejects(ArithmeticException.class, () -> program.waterIntents(Integer.MAX_VALUE, 0, limits));
        check(program.waterIntents(-1, -1, new SparseFinalWaterVoxelPlan.Limits(1, 1_000_000, 10_000_000)).plan().isEmpty(),
                "chunk API preserves structural admission with no partial result");
        rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> true, () -> program.waterIntents(-1, -1, limits)));
        check(program.waterIntents(-1, -1, limits).requireComplete().fingerprint().equals(reference.fingerprint()), "cancelled observation leaves final water untouched");
        System.out.println("CAUSAL_ROCK_WATER_VOXEL_PARTITION_OK chunks=16 observed_m3=" + amount + " full_cubes=" + cubes
                + " unrepresented_m3=" + residual + " independent_output_clip=true changed_bed=true solid_compatibility=false native=false");
    }
    private record P(double x, double z, double y) { }
    private static void jointPhasePartition(NaturalSparseParentPlan.Result parent, CausalRockWaterCompiler.Program program) throws Exception {
        var limits = new SparseFinalPhaseColumnPlan.Limits(1000, 1_000_000);
        var field = parent.reconstruction().finalField();
        double water = 0, sediment = 0; int sliced = 0, mixed = 0;
        for (int z = -48; z < 16; z++) for (int x = -48; x < 16; x++) {
            var plan = program.phaseColumn(x, z, limits).requireComplete();
            var integral = field.integrateFootprint(x, z); var a = plan.accounting();
            check(plan.finalGeometryFingerprint().equals(program.finalGeometryFingerprint())
                    && !plan.finalGeometryFingerprint().equals(parent.reconstruction().initial().fingerprint()), "joint phase geometry is executed changed bed, not initial geology");
            close(a.rockBulkInNativeEnvelopeCubicMetres(), integral.bedrockYMetres() - TallWorldSpec.MIN_Y, 1e-10, "independent integrated rock inventory in native envelope");
            close(a.sedimentBulkCubicMetres(), integral.bulkSedimentThicknessMetres(), 1e-9, "independent integrated evolved sediment bulk");
            close(a.sedimentSolidCubicMetres(), integral.sedimentSolidCubicMetres(1), 1e-9, "independent integrated evolved sediment solid");
            close(a.rockBulkInNativeEnvelopeCubicMetres() + a.sedimentBulkCubicMetres() + a.waterCubicMetres() + a.airInNativeEnvelopeCubicMetres(),
                    TallWorldSpec.HEIGHT, 1e-12, "entire physical column occupancy closes without terrain/water overlay");
            water += a.waterCubicMetres(); sediment += a.sedimentBulkCubicMetres();
            if (x % 8 != 0 || z % 8 != 0) continue;
            double low = Double.POSITIVE_INFINITY, high = Double.NEGATIVE_INFINITY;
            for (var patch : field.surfaceFootprint(x, z, n -> { })) {
                low = Math.min(low, patch.sourceTriangleMinimumBedrockYMetres());
                high = Math.max(high, patch.sourceTriangleMaximumSurfaceYMetres());
            }
            for (var lake : program.lakes()) high = Math.max(high, lake.surfaceYMetres());
            int from = (int) Math.floor(low), to = (int) Math.ceil(high);
            double rb = from - TallWorldSpec.MIN_Y, sb = 0, wb = 0, ab = TallWorldSpec.MIN_Y + TallWorldSpec.HEIGHT - to;
            for (int y = from; y < to; y++) {
                var cell = plan.measureCube(y, 100_000).requireComplete();
                close(cell.totalBulkCubicMetres(), 1, 1e-9, "every changed-bed cube has one physical capacity");
                rb += cell.rockBulkCubicMetres(); sb += cell.sedimentBulkCubicMetres(); wb += cell.waterCubicMetres(); ab += cell.airCubicMetres();
                if (cell.completePhase().isEmpty()) mixed++;
            }
            close(rb, a.rockBulkInNativeEnvelopeCubicMetres(), 1e-10, "sliced changed-bed rock closes to full-column integral");
            close(sb, a.sedimentBulkCubicMetres(), 1e-9, "sliced changed-bed sediment closes to full-column integral");
            close(wb, a.waterCubicMetres(), 1e-9, "sliced changed-bed finite water closes to full-column integral");
            close(ab, a.airInNativeEnvelopeCubicMetres(), 1e-10, "sliced changed-bed air closes to full-column integral");
            sliced++;
        }
        close(water, independentOutputWater(parent, program, new StagedMetrePatch.Bounds(-48, -48, 64, 64)), 1e-9,
                "4096 joint columns equal independent same-bed finite-water output integral");
        check(sediment > 0 && mixed > 0 && sliced == 64, "positive evolved deposits and mixed cells, not a dry flat-only fixture");
        var chunkLimits = new SparseFinalPhaseColumnPlan.Limits(100_000, 10_000_000);
        double chunkWater = 0, chunkSediment = 0;
        for (int cz = -3; cz < 1; cz++) for (int cx = -3; cx < 1; cx++) {
            var chunk = program.phaseChunk(cx, cz, chunkLimits).requireComplete();
            check(chunk.columns().size() == 256 && chunk.chunkX() == cx && chunk.chunkZ() == cz
                    && chunk.finalGeometryFingerprint().equals(program.finalGeometryFingerprint()) && !chunk.publicationAuthorized(),
                    "complete request-local joint chunk shares physical geometry without native authority");
            int candidates = 0;
            for (int i = 0; i < 256; i++) {
                var column = chunk.columns().get(i); int x = cx * 16 + i % 16, z = cz * 16 + i / 16;
                check(column.x() == x && column.z() == z && column.fingerprint().equals(program.phaseColumn(x, z, limits).requireComplete().fingerprint()),
                        "single-column or256-column request cannot change local physical identity");
                chunkWater += column.accounting().waterCubicMetres(); chunkSediment += column.accounting().sedimentBulkCubicMetres();
                candidates += column.admittedCandidates();
            }
            check(candidates == chunk.admittedCandidates() && candidates <= chunkLimits.maximumCandidates(), "one aggregated candidate ownership allowance");
        }
        close(chunkWater, water, 1e-11, "16 disjoint joint chunk requests do not multiply physical water");
        close(chunkSediment, sediment, 1e-11, "16 disjoint joint chunk requests do not multiply physical deposits");
        var chunkBaseline = program.phaseChunk(-1, -1, chunkLimits);
        var chunkPlan = chunkBaseline.requireComplete();
        check(program.phaseChunk(-1, -1, new SparseFinalPhaseColumnPlan.Limits(chunkPlan.admittedCandidates(), chunkBaseline.workConsumed()))
                .requireComplete().fingerprint().equals(chunkPlan.fingerprint()), "exact aggregate candidate and work admission");
        var lowStructure = program.phaseChunk(-1, -1, new SparseFinalPhaseColumnPlan.Limits(chunkPlan.admittedCandidates() - 1, chunkLimits.maximumWork()));
        check(lowStructure.plan().isEmpty() && lowStructure.reason() == SparseFinalPhaseColumnPlan.Reason.STRUCTURE_LIMIT, "last-column structure shortfall exposes no partial chunk");
        for (long allowance : new long[]{1, chunkBaseline.workConsumed() / 2, chunkBaseline.workConsumed() - 1}) {
            var refused = program.phaseChunk(-1, -1, new SparseFinalPhaseColumnPlan.Limits(100_000, allowance));
            check(refused.plan().isEmpty() && refused.reason() == SparseFinalPhaseColumnPlan.Reason.WORK_EXHAUSTED && refused.workConsumed() <= allowance,
                    "chunk cannot reset the remaining work allowance for each column");
        }
        var polls = new AtomicInteger();
        PlanningCancellation.run(() -> { polls.incrementAndGet(); return false; }, () -> program.phaseChunk(-1, -1, chunkLimits));
        for (int at : new int[]{1, polls.get() / 2, polls.get() - 1}) {
            var sites = new AtomicInteger();
            rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> sites.incrementAndGet() >= at,
                    () -> program.phaseChunk(-1, -1, chunkLimits)));
        }
        check(program.phaseChunk(-1, -1, chunkLimits).requireComplete().fingerprint().equals(chunkPlan.fingerprint()), "cancelled joint chunk cannot mutate shared physical state");
        rejects(UnsupportedOperationException.class, () -> chunkPlan.columns().clear());
        rejects(IllegalArgumentException.class, () -> program.phaseChunk(1, 0, chunkLimits));
        rejects(ArithmeticException.class, () -> program.phaseChunk(Integer.MAX_VALUE, 0, chunkLimits));
        var reference = program.phaseColumn(-1, -1, limits).requireComplete();
        program.phaseColumn(0, 0, limits).requireComplete();
        check(reference.fingerprint().equals(program.phaseColumn(-1, -1, limits).requireComplete().fingerprint()), "joint column A-B-A does not spend physical stock");
        try (var pool = Executors.newFixedThreadPool(2)) {
            var jobs = List.<java.util.concurrent.Callable<String>>of(
                    () -> program.phaseColumn(-1, -1, limits).requireComplete().fingerprint(),
                    () -> program.phaseColumn(-1, -1, limits).requireComplete().fingerprint());
            for (var future : pool.invokeAll(jobs)) check(future.get().equals(reference.fingerprint()), "concurrent same-bed joint observations");
        }
        rejects(IllegalArgumentException.class, () -> program.phaseColumn(16, 0, limits));
        rejects(IllegalArgumentException.class, () -> program.phaseColumn(-49, 0, limits));
        rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> true, () -> program.phaseColumn(-1, -1, limits)));
        System.out.println("CAUSAL_ROCK_WATER_JOINT_PHASE_OK columns=4096 sliced_columns=" + sliced + " mixed_cells=" + mixed
                + " water_m3=" + water + " sediment_bulk_m3=" + sediment
                + " changed_bed=true independent_footprint_oracle=true chunk_single_budget=true native=false material_identity=false publication=false");
    }
    private static double independentOutputWater(NaturalSparseParentPlan.Result parent, CausalRockWaterCompiler.Program program,
                                                 StagedMetrePatch.Bounds bounds) {
        var nodes = new TreeMap<String, SparseLandscapeEvolution.Node>(); parent.mesh().nodes().forEach(n -> nodes.put(n.id(), n));
        var lakes = new TreeMap<String, SparseFinalHydrology.Lake>();
        for (var lake : program.lakes()) for (var id : lake.triangleIds()) lakes.put(id, lake);
        double amount = 0;
        for (var triangle : parent.triangles()) {
            var lake = lakes.get(triangle.id()); if (lake == null) continue;
            List<P> polygon = List.of(triangle.a(), triangle.b(), triangle.c()).stream().map(nodes::get)
                    .map(n -> new P(n.xMetres(), n.zMetres(), finalHeight(parent, n))).toList();
            for (int axis = 0; axis < 3; axis++) {
                double low = axis == 0 ? bounds.minX() : axis == 1 ? bounds.minZ() : Double.NEGATIVE_INFINITY;
                double high = axis == 0 ? (long) bounds.minX() + bounds.width() : axis == 1 ? (long) bounds.minZ() + bounds.depth() : lake.surfaceYMetres();
                if (axis < 2) polygon = clipOutput(polygon, axis, low, true);
                polygon = clipOutput(polygon, axis, high, false);
            }
            for (int i = 1; i + 1 < polygon.size(); i++) {
                var a = polygon.getFirst(); var b = polygon.get(i); var c = polygon.get(i + 1);
                double area = Math.abs((b.x - a.x) * (c.z - a.z) - (c.x - a.x) * (b.z - a.z)) / 2;
                amount += area * ((lake.surfaceYMetres() - a.y) + (lake.surfaceYMetres() - b.y) + (lake.surfaceYMetres() - c.y)) / 3;
            }
        }
        return amount;
    }
    private static List<P> clipOutput(List<P> input, int axis, double plane, boolean greater) {
        var out = new ArrayList<P>();
        for (int i = 0; i < input.size(); i++) {
            var a = input.get(i); var b = input.get((i + 1) % input.size());
            double av = axis == 0 ? a.x : axis == 1 ? a.z : a.y, bv = axis == 0 ? b.x : axis == 1 ? b.z : b.y;
            boolean ai = greater ? av >= plane : av <= plane, bi = greater ? bv >= plane : bv <= plane;
            if (ai) out.add(a);
            if (ai != bi) { double f = (plane - av) / (bv - av); out.add(new P(a.x + f * (b.x - a.x), a.z + f * (b.z - a.z), a.y + f * (b.y - a.y))); }
        }
        return out;
    }
    private static double finalHeight(NaturalSparseParentPlan.Result parent, SparseLandscapeEvolution.Node node) {
        var end = parent.evolution().node(node.id());
        return end.bedrockYMetres() + end.sedimentSolidCubicMetres() / (node.areaSquareMetres() * .65);
    }
    private static double positivePlane(double area, double a, double b, double c, double head) {
        double[] h = {a, b, c}; java.util.Arrays.sort(h);
        if (head <= h[0]) return 0;
        if (head >= h[2]) return area * (head - (h[0] + h[1] + h[2]) / 3);
        double low = head - h[0], span = h[2] - h[0];
        if (h[0] == h[1]) return area * (low * low / span - low * low * low / (3 * span * span));
        if (h[1] == h[2]) return area * low * low * low / (3 * span * span);
        double integral = low * low * low / ((h[1] - h[0]) * span);
        if (head > h[1]) { double middle = head - h[1]; integral -= middle * middle * middle / ((h[1] - h[0]) * (h[2] - h[1])); }
        return area * integral / 3;
    }
    private static List<SparseFinalHydrology.BoundarySupport> containment(NaturalSparseParentPlan.Result p) {
        var counts = new TreeMap<String, Integer>(); var pairs = new TreeMap<String, List<String>>();
        for (var t : p.triangles()) for (var pair : List.of(List.of(t.a(), t.b()), List.of(t.b(), t.c()), List.of(t.c(), t.a()))) {
            var ordered = pair.stream().sorted().toList(); String id = ordered.toString(); counts.merge(id, 1, Integer::sum); pairs.put(id, ordered);
        }
        var result = new ArrayList<SparseFinalHydrology.BoundarySupport>();
        counts.forEach((id, count) -> {
            if (count == 1) result.add(new SparseFinalHydrology.BoundarySupport(pairs.get(id).get(0), pairs.get(id).get(1),
                    p.fingerprint(), p.reconstruction().finalField().fingerprint(), SparseFinalHydrology.BoundaryKind.CONTAINED_THROUGH_HEAD,
                    1750, "", "Prescribed finite laboratory containment, NOT natural exterior proof"));
        });
        return List.copyOf(result);
    }
    private static SparseFinalHydrology.WaterReceipt receipt(NaturalSparseParentPlan.Result p, String id, String account, String node, double amount) {
        return new SparseFinalHydrology.WaterReceipt(id, account, p.fingerprint(), p.reconstruction().finalField().fingerprint(),
                "external-qa-source/" + id, node, amount, amount, "Independent supplied finite laboratory inventory");
    }
    private static void checkOwnership(Object value, Set<Object> seen) throws Exception {
        if (value == null || !seen.add(value)) return;
        check(!(value instanceof NaturalSparseParentPlan.Result) && !(value instanceof SparseLandscapeEvolution.Mesh)
                && !(value instanceof SparseLandscapeEvolution.Result) && !(value instanceof NaturalSparseParentPlan.Source)
                && !(value instanceof CausalWetCompiler.Exterior) && !(value instanceof CausalRockEvolutionCompiler.Prepared)
                && !(value instanceof CausalRockWaterCompiler.Prepared) && !(value instanceof CausalRockWaterCompiler.Declaration)
                && !(value instanceof CausalRockEvolutionCompiler.Declaration) && !(value instanceof CausalDryProgram)
                && !(value instanceof GeologicalHistory) && !(value instanceof SparseLandscapeEvolution.NodeState)
                && !(value instanceof SparseLandscapeEvolution.Transfer), "completed graph owns no preparation/history scratch");
        if (value instanceof Map<?, ?> map) for (var e : map.entrySet()) { checkOwnership(e.getKey(), seen); checkOwnership(e.getValue(), seen); }
        else if (value instanceof Iterable<?> iterable) for (Object item : iterable) checkOwnership(item, seen);
        else if (value instanceof Object[] array) for (Object item : array) checkOwnership(item, seen);
        else if (value instanceof java.util.Optional<?> optional) { if (optional.isPresent()) checkOwnership(optional.get(), seen); }
        else if (value.getClass().getName().startsWith("com.geolab.")) for (var field : value.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers())) continue; field.setAccessible(true); checkOwnership(field.get(value), seen);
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
