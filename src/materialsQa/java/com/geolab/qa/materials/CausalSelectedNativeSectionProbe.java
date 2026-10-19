package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.DedicatedRockBlockStates;
import com.geolab.worldgen.NativeRockBlockStates;
import com.geolab.worldgen.causal.*;
import com.geolab.worldgen.contract.*;
import com.geolab.worldgen.geology.*;
import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.nbt.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.*;

/** The CURRENT dependency-selected stock roof reaches actual FML section
 * storage. No legacy rock-component owner is constructed by this fixture. */
final class CausalSelectedNativeSectionProbe {
    private static final long WORK = 64_000_000;
    private static long checks;
    private static final int[] SECTIONS = {68, 93, 110};
    private static volatile String consumed;
    private static final CausalJointGeologicalCompiler.Exterior LAB = new CausalJointGeologicalCompiler.Exterior() {
        public String fingerprint() { return "selected-native-prescribed-finite-bowl-v1"; }
        public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            return NaturalSparseParentPlan.BoundaryWitness.divide(q, "Explicit finite QA history boundary,not natural closure");
        }
        public NaturalSparseParentPlan.BoundaryWitness routingWitness(NaturalJointGeologicalSupport.RoutingBoundaryQuery q) {
            return new NaturalSparseParentPlan.BoundaryWitness(NaturalSparseParentPlan.BoundaryKind.CERTIFIED_DIVIDE,
                    q.fingerprint(), "Explicit finite QA routing boundary", true, 0, false, false, 0, 0, 0);
        }
    };
    private static CausalJointNativeSection.SelectedLimits limits(long work, int cells, int states) {
        var policy = new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-8, 1e-5, 16, 24, 8192);
        return new CausalJointNativeSection.SelectedLimits(new CausalConservativeJointColumnQuery.Limits(
                new CausalSpatialJointColumnQuery.Limits(cells, 10000, 10000, 10000, 200000, policy, WORK),
                new SparseConservativeBasinPhaseFootprint.Limits(4000, 10000, 4000, WORK)), states, work);
    }
    private static CausalJointCapabilityCompiler.Program fixture(boolean water, boolean rock, boolean evolve) {
        return fixture(water, rock, evolve, false);
    }
    private static CausalJointCapabilityCompiler.Program fixture(boolean water, boolean rock, boolean evolve, boolean flat) {
        return fixture(water, rock, evolve, flat, false);
    }
    private static CausalJointCapabilityCompiler.Program fixture(boolean water, boolean rock, boolean evolve, boolean flat, boolean thin) {
        var base = CausalDryNativeSectionProbe.fixture(); var h = base.history(); var s = base.stripping();
        var intrusions = h.intrusions();
        if (thin) {
            var old = intrusions.getFirst(); var b = old.body();
            var box = new GeologicalHistory.Box(-255.875, -255.75, b.minY(), b.maxY(), b.minZ(), b.maxZ());
            intrusions = List.of(new GeologicalHistory.Intrusion(old.id(), box, old.supply(),
                    new GeologicalHistory.Accommodation(-.0625, .0625, box.volume() / 2, box.volume() / 2, old.accommodation().mechanism()),
                    old.cooling(), old.emplacementOrder(), old.coolingOrder(), old.rock()));
        }
        var history = new GeologicalHistory(h.parent(), h.layers(), intrusions, h.paleoSurfaceY(),
                flat ? GeologicalFrame.unchanged() : new GeologicalFrame(List.of(new GeologicalFrame.Fold("bowl-x", 40, 64, 1024, 0),
                        new GeologicalFrame.Fold("bowl-z", 42, 64, 1024, Math.PI / 2))), List.of(), List.of());
        var geology = CausalDryCompiler.compile(new CausalDryCompiler.Declaration(base.seed(), base.epoch(), history,
                base.historicalSupport(), new CausalDryCompiler.Domain(-1024, 1024, -576, 512), new CausalDryCompiler.Stripping(s.id(), s.order(), .09975,
                        s.years(), s.receiverId(), s.receiverCapacityKg()), base.requiredCapabilities()));
        var plan = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("selected-native-rain", 1, 1,
                Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION))),
                new SparseLandscapeEvolution.Limits(4000, 20000, 128, WORK, 1, 1e-8, .2, 1e-8));
        var manifest = new CausalRockComponentCompiler.Manifest(geology, "selected-native", 1, 1000,
                new CausalRockEvolutionCompiler.Forcing(flat ? 0 : 12, 1, .35, new SparseLandscapeEvolution.Parameters(0,
                        evolve ? 1 : 0, evolve ? .1 : 0, 0)), plan, new NaturalSparseParentPlan.Limits(64, 4000, WORK, 0),
                4096, new SparseRockProvenance.Limits(10000, WORK), Optional.empty(), WORK);
        var declaration = new CausalJointCapabilityCompiler.Declaration(water
                ? CausalJointCapabilityCompiler.Products.EVOLVED_SURFACE_AND_FINITE_WATER
                : CausalJointCapabilityCompiler.Products.EVOLVED_SURFACE, ActivationProfile.forScope(WorldScope.REGIONAL_ALPINE));
        var scientific = new CausalJointGeologicalCompiler.Limits(new NaturalJointGeologicalSupport.Limits(100, 1000, 4000, 10000, WORK), 0,
                new SparseSedimentStratigraphy.Limits(4000, 100000, 10000, WORK),
                new SparseSpatialSedimentStratigraphy.Limits(4000, 10000, 200000, WORK),
                new CausalConservativeWaterCompiler.Limits(new SparseSedimentStockProjection.Limits(10000, 4000, 10000, 200000, 8192, WORK),
                        new SparseConservativeHydraulicDomain.Limits(4000, 10000, 8192, WORK), new SparseExactHydraulicTopology.Limits(4000, WORK),
                        new SparseExactBasinStorage.Limits(4000, 10000, WORK), new SparseConservativeBasinWater.Limits(4000, 4000, 32, WORK)));
        var limits = new CausalJointCapabilityCompiler.Limits(scientific, new PlanningWorkGraph.Limits(20, 20));
        var tiles = List.of(new NaturalJointGeologicalSupport.Tile("whole-bowl", -8, -8, 8, 8));
        return (rock ? CausalJointCapabilityCompiler.compileWithIntactRock(manifest, tiles, LAB, declaration, limits,
                new CausalJointCapabilityCompiler.IntactRockLimits(10000, 10000))
                : CausalJointCapabilityCompiler.compile(manifest, tiles, LAB, declaration, limits)).requireComplete();
    }
    static void verify(PalettedContainerFactory factory) throws Exception {
        checks = 0;
        rejects(IllegalArgumentException.class, () -> CausalDryCompiler.compile(CausalDryNativeSectionProbe.fixture()).surfaceY(-544, -544));
        var source = fixture(true, true, false);
        check(source.counts().executedNodes() == 11 && !source.requireWater().allocation().pools().isEmpty(),
                "actual eleven-provider selected owner and positive finite basin water");
        var palette = CausalDryNativeSection.Palette.DEDICATED_ROCKS;
        for (var p : CausalDryNativeSection.Palette.values()) {
            var observed = CausalJointNativeSection.realizeBatch(source, -16, SECTIONS, -16, p, factory, limits(WORK, 64, 64));
            var results = observed.requireComplete();
            var reference = CausalJointNativeSection.realizeSelectedPerCellReference(source, -16, SECTIONS, -16, p, factory, limits(WORK, 64, 64)).requireComplete();
            same(results, reference);
            var reversed = CausalJointNativeSection.realizeBatch(source, -16, new int[]{110, 93, 68}, -16, p, factory, limits(WORK, 64, 64)).requireComplete();
            same(results, List.of(reversed.get(2), reversed.get(1), reversed.get(0)));
            same(results, CausalJointNativeSection.realizeBatch(source, -16, SECTIONS, -16, p, factory, limits(WORK, 1, 64)).requireComplete());
            check(results.size() == SECTIONS.length, "whole selected batch complete");
            for (int i = 0; i < results.size(); i++) {
                var result = results.get(i); int section = SECTIONS[i];
                check(result.programFingerprint().equals(source.fingerprint()) && result.finalGeometryFingerprint().equals(source.surface().fingerprint())
                        && result.finalWaterFingerprint().equals(source.requireWater().fingerprint())
                        && result.executionRecipe().equals(CausalJointNativeSection.SELECTED_EXECUTOR), "actual current stock roof and finite water,not legacy alias");
                check(!result.publicationAuthorized() && !result.wholeHistoryRockMassClosureProved() && !result.fluidDynamicsVolumeConserved(),
                        "detached storage does not mint missing physical or world authority");
                var a = result.accounting();
                check(a.rockBlocks() == (section == 68 ? 4096 : 0) && a.waterBlocks() == (section == 93 ? 4096 : 0)
                        && a.airBlocks() == (section == 110 ? 4096 : 0), "positive substrate,positive water and air all realized");
                check(a.rockQuantizationResidualCubicMetres() == 0 && a.waterQuantizationResidualCubicMetres() == 0
                        && a.airQuantizationResidualCubicMetres() == 0, "whole exact phase proofs need no volume rounding");
                for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                    var heights = new ArrayList<Integer>(); for (int y = 0; y < 16; y++) heights.add(section * 16 + y);
                    var cells = source.conservativeJointCells(-256 + x, -256 + z, heights, limits(WORK, 64, 64).query()).requireComplete().cells();
                    for (int y = 0; y < 16; y++) {
                        var cell = cells.get(y); var expected = switch (cell.materialResolution()) {
                            case AIR -> Blocks.AIR.defaultBlockState();
                            case WATER -> Blocks.WATER.defaultBlockState();
                            case INTACT_ROCK -> p == CausalDryNativeSection.Palette.DEDICATED_ROCKS
                                    ? DedicatedRockBlockStates.state(cell.intactRock().orElseThrow().properties().referenceMaterial())
                                    : NativeRockBlockStates.state(cell.intactRock().orElseThrow().properties().referenceMaterial());
                            default -> throw new AssertionError("Expected whole-phase fixture");
                        };
                        check(cell.unresolvedObligations().isEmpty() && result.section().getBlockState(x, y, z) == expected,
                                "every actual registered block/axis equals independent per-section current source query");
                    }
                }
                binaryRoundtrip(result.section(), factory);
                check(result.section().hasOnlyAir() == (section == 110) && result.section().hasFluid() == (section == 93)
                        && !result.section().isRandomlyTicking(), "actual native occupancy and fluid counters");
            }
            var exact = CausalJointNativeSection.realizeBatch(source, -16, SECTIONS, -16, p, factory, limits(observed.workConsumed(), 64, 64));
            check(exact.realizations().isPresent(), "exact shared selected native allowance");
            var oneShort = CausalJointNativeSection.realizeBatch(source, -16, SECTIONS, -16, p, factory, limits(observed.workConsumed() - 1, 64, 64));
            check(oneShort.realizations().isEmpty() && oneShort.reason().contains("WORK_EXHAUSTED"), "one-short final write admission exposes no prefix");
            var split = CausalJointNativeSection.realizeBatch(source, -16, SECTIONS, -16, p, factory, limits(WORK, 17, 64)).requireComplete();
            for (int i = 0; i < results.size(); i++) {
                check(split.get(i).fingerprint().equals(results.get(i).fingerprint()) && split.get(i).accounting().equals(results.get(i).accounting()),
                        "query batching at non-section boundary does not alter scientific/result identity");
                check(split.get(i).section() != results.get(i).section(), "retry storage never aliases");
            }
            var before = split.getFirst().section().getBlockState(0, 0, 0);
            results.getFirst().section().setBlockState(0, 0, 0, Blocks.AIR.defaultBlockState());
            check(split.getFirst().section().getBlockState(0, 0, 0) == before, "mutable result cannot alter a separate selected realization");
        }
        var noWater = fixture(false, true, false); var noRock = fixture(true, false, false);
        check(CausalJointNativeSection.realizeBatch(noWater, -16, SECTIONS, -16, palette, factory, limits(WORK, 64, 64)).reason()
                .equals("WATER_CAPABILITY_UNAVAILABLE"), "unselected water not synthetic air approval");
        check(CausalJointNativeSection.realizeBatch(noRock, -16, SECTIONS, -16, palette, factory, limits(WORK, 64, 64)).reason()
                .equals("INTACT_ROCK_CAPABILITY_UNAVAILABLE"), "unselected material capability not borrowed from old owner");
        check(CausalJointNativeSection.realizeBatch(source, -16, new int[]{110, 92}, -16, palette, factory, limits(WORK, 64, 64)).realizations().isEmpty(),
                "late actual substrate/water cut cells withhold preceding resolved air section");
        var evolved = fixture(true, true, true);
        check(!evolved.surface().solidStockM3().isZero(), "actual erosion and deposit history,not only empty stock fixture");
        check(CausalJointNativeSection.realizeBatch(evolved, -16, new int[]{110, 92}, -16, palette, factory, limits(WORK, 64, 64)).realizations().isEmpty(),
                "evolved mixed/deposit obligations not bypassed by current native consumer");
        check(CausalJointNativeSection.realizeBatch(source, 1000, new int[]{110}, 1000, palette, factory, limits(WORK, 64, 64)).realizations().isEmpty(),
                "uncovered source support cannot be replaced by air");
        rejects(IllegalArgumentException.class, () -> CausalJointNativeSection.realizeBatch(source, -16, new int[]{110, 110}, -16, palette, factory, limits(WORK, 64, 64)));
        rejects(IllegalArgumentException.class, () -> CausalJointNativeSection.realizeBatch(source, -16, new int[]{Integer.MAX_VALUE}, -16, palette, factory, limits(WORK, 64, 64)));
        var sites = new AtomicInteger();
        PlanningCancellation.run(() -> { sites.incrementAndGet(); return false; }, () -> CausalJointNativeSection.realizeBatch(source, -16, SECTIONS, -16, palette, factory, limits(WORK, 64, 64)));
        for (int at : new int[]{1, sites.get() / 2, sites.get() - 2}) {
            var n = new AtomicInteger();
            rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> n.incrementAndGet() >= at,
                    () -> CausalJointNativeSection.realizeBatch(source, -16, SECTIONS, -16, palette, factory, limits(WORK, 64, 64))));
        }
        check(CausalJointNativeSection.realizeBatch(source, -16, SECTIONS, -16, palette, factory, limits(WORK, 64, 64)).requireComplete().size() == 3,
                "clean selected retry after cancellation");
        mixedStorage(factory); hiddenSource(factory); concurrent(source, factory); cost(source, factory);
        GeoLab.LOGGER.info("CAUSAL_SELECTED_NATIVE_SECTION_OK checks={} actual_selected_owner=true positive_rock_water_air=true native_sections=true binary_nbt=true shared_work=true late_refusal_atomic=true exact_range_per_cell_parity=true hidden_dike_refused=true reordered=true concurrent_isolated=true legacy_fallback=false mixed_native=false global_debit=false light=false full=false world_reopen=false visible_chunks_per_second=UNMEASURED", checks);
    }
    private static void hiddenSource(PalettedContainerFactory factory) {
        var source = fixture(true, true, false, true, true);
        var batch = source.conservativeJointCells(-256, -256, List.of(1088), limits(WORK, 64, 64).query()).requireComplete();
        check(batch.cells().getFirst().completePhase().orElseThrow() == SparseFinalPhaseColumnPlan.Phase.ROCK
                && batch.cells().getFirst().unresolvedObligations().contains(CausalJointColumnQuery.Obligation.INTACT_ROCK_UNRESOLVED),
                "hidden0.125m dike crosses genuine whole substrate cube,not a mixed surface");
        var rejected = CausalJointNativeSection.realizeBatch(source, -16, new int[]{110, 68}, -16,
                CausalDryNativeSection.Palette.DEDICATED_ROCKS, factory, limits(WORK, 64, 64));
        check(rejected.realizations().isEmpty() && rejected.reason().contains("SOURCE_BOUNDARY_UNRESOLVED"),
                "range phase approval cannot approve thin material missed by cube centre;preceding air withheld");
        var unsupported = CausalJointNativeSection.realizeBatch(source, -16, new int[]{110, 62}, -16,
                CausalDryNativeSection.Palette.DEDICATED_ROCKS, factory, limits(WORK, 64, 64));
        check(unsupported.realizations().isEmpty() && unsupported.reason().contains("UNSOURCED_DEPTH"),
                "pure geometric occupancy never invents deep rock material");
    }
    private static void concurrent(CausalJointCapabilityCompiler.Program source, PalettedContainerFactory factory) throws Exception {
        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var a = executor.submit(() -> CausalJointNativeSection.realizeBatch(source, -16, SECTIONS, -16,
                    CausalDryNativeSection.Palette.DEDICATED_ROCKS, factory, limits(WORK, 64, 64)).requireComplete());
            var b = executor.submit(() -> CausalJointNativeSection.realizeBatch(source, -16, SECTIONS, -16,
                    CausalDryNativeSection.Palette.DEDICATED_ROCKS, factory, limits(WORK, 64, 64)).requireComplete());
            var first = a.get(); var second = b.get(); same(first, second);
            first.getFirst().section().setBlockState(0, 0, 0, Blocks.AIR.defaultBlockState());
            check(!second.getFirst().section().getBlockState(0, 0, 0).isEmpty(), "concurrent selected owners never share mutable native storage");
        }
    }
    private static void mixedStorage(PalettedContainerFactory factory) throws Exception {
        var source = fixture(true, true, false, true);
        for (var palette : CausalDryNativeSection.Palette.values()) {
            var observed = CausalJointNativeSection.realizeBatch(source, -16, new int[]{100, 110}, -16, palette, factory, limits(WORK, 17, 64));
            var result = observed.requireComplete().getFirst(); var a = result.accounting();
            same(observed.requireComplete(), CausalJointNativeSection.realizeSelectedPerCellReference(source, -16, new int[]{100, 110}, -16,
                    palette, factory, limits(WORK, 17, 64)).requireComplete());
            check(a.rockBlocks() == 256 && a.airBlocks() == 3840 && a.waterBlocks() == 0 && a.distinctStates() == 2,
                    "nonuniform current-owner section uses full state array and actual per-cell native writes");
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++)
                check(result.section().getBlockState(x, y, z).isEmpty() == (y > 0), "independent integer flat-bed top1601 oracle");
            binaryRoundtrip(result.section(), factory);
            var refused = CausalJointNativeSection.realizeBatch(source, -16, new int[]{110, 100}, -16, palette, factory, limits(WORK, 17, 1));
            check(refused.realizations().isEmpty() && refused.reason().equals("STATE_LIMIT"), "late state cap never exposes preceding complete air");
            var shortResult = CausalJointNativeSection.realizeBatch(source, -16, new int[]{100, 110}, -16, palette, factory,
                    limits(observed.workConsumed() - 1, 17, 64));
            check(shortResult.realizations().isEmpty() && shortResult.reason().contains("WORK_EXHAUSTED"), "mixed storage final write admission remains atomic");
            var sites = new AtomicInteger();
            PlanningCancellation.run(() -> { sites.incrementAndGet(); return false; },
                    () -> CausalJointNativeSection.realizeBatch(source, -16, new int[]{100, 110}, -16, palette, factory, limits(WORK, 17, 64)));
            check(sites.get() > 4096, "full selected native write loop has cancellation checkpoints");
            var n = new AtomicInteger();
            rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> n.incrementAndGet() >= sites.get() - 2048,
                    () -> CausalJointNativeSection.realizeBatch(source, -16, new int[]{100, 110}, -16, palette, factory, limits(WORK, 17, 64))));
            check(CausalJointNativeSection.realizeBatch(source, -16, new int[]{100, 110}, -16, palette, factory, limits(WORK, 17, 64))
                    .requireComplete().getFirst().accounting().equals(a), "clean retry after mid-write cancellation");
        }
    }
    private static void cost(CausalJointCapabilityCompiler.Program source, PalettedContainerFactory factory) {
        var bean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long thread = Thread.currentThread().threadId(); var ns = new long[8]; var bytes = new long[8]; long work = 0;
        var referenceNs = new long[8]; var referenceBytes = new long[8]; long referenceWork = 0;
        for (int round = -4; round < 8; round++) {
            for (int step = 0; step < 2; step++) {
                boolean reference = (step + round & 1) == 0;
                long before = bean.getThreadAllocatedBytes(thread), start = System.nanoTime();
                var out = reference ? CausalJointNativeSection.realizeSelectedPerCellReference(source, -16, SECTIONS, -16,
                        CausalDryNativeSection.Palette.DEDICATED_ROCKS, factory, limits(WORK, 64, 64))
                        : CausalJointNativeSection.realizeBatch(source, -16, SECTIONS, -16,
                        CausalDryNativeSection.Palette.DEDICATED_ROCKS, factory, limits(WORK, 64, 64));
                consumed = out.requireComplete().getFirst().fingerprint();
                long elapsed = System.nanoTime() - start, allocated = bean.getThreadAllocatedBytes(thread) - before;
                if (reference) referenceWork = out.workConsumed(); else work = out.workConsumed();
                if (round >= 0) { (reference ? referenceNs : ns)[round] = elapsed; (reference ? referenceBytes : bytes)[round] = allocated; }
            }
        }
        GeoLab.LOGGER.info("CAUSAL_SELECTED_NATIVE_SECTION_COST ns={} thread_bytes={} work={} reference_ns={} reference_thread_bytes={} reference_work={} sections=3 cells=12288 warmups=4 measured_pairs=8 alternating=true history_precompiled=true current_source_queries=true native_writes=true no_sediment_fixture=true retained_heap=UNMEASURED light=false full=false client=false complete_visible_chunks_per_second=UNMEASURED",
                Arrays.toString(ns), Arrays.toString(bytes), work, Arrays.toString(referenceNs), Arrays.toString(referenceBytes), referenceWork);
    }
    private static void same(List<CausalJointNativeSection.Realization> actual, List<CausalJointNativeSection.Realization> reference) {
        check(actual.size() == reference.size(), "independent per-cell/reference batch length");
        for (int i = 0; i < actual.size(); i++) {
            var a = actual.get(i); var b = reference.get(i);
            check(a.fingerprint().equals(b.fingerprint()) && a.accounting().equals(b.accounting()), "exact selected per-cell/range identity and raw accounting");
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++)
                check(a.section().getBlockState(x, y, z) == b.section().getBlockState(x, y, z), "all native registered states/axes match independent per-cell path");
        }
    }
    private static void binaryRoundtrip(LevelChunkSection section, PalettedContainerFactory factory) throws Exception {
        var codec = factory.blockStatesContainerCodec(); var bytes = new ByteArrayOutputStream();
        NbtIo.write((CompoundTag) codec.encodeStart(NbtOps.INSTANCE, section.getStates()).getOrThrow(), new DataOutputStream(bytes));
        var restored = new LevelChunkSection(codec.parse(NbtOps.INSTANCE,
                NbtIo.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())))).getOrThrow(), section.getBiomes());
        for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++)
            check(restored.getBlockState(x, y, z) == section.getBlockState(x, y, z), "actual section binary NBT state/axis roundtrip");
    }
    private static void rejects(Class<? extends Throwable> type, Runnable action) {
        try { action.run(); } catch (Throwable e) { check(type.isInstance(e), "expected " + type + ",got " + e); return; }
        throw new AssertionError("Expected " + type);
    }
    private static void check(boolean condition, String message) { checks++; if (!condition) throw new AssertionError(message); }
}
