package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.DedicatedRockBlockStates;
import com.geolab.worldgen.NativeRockBlockStates;
import com.geolab.worldgen.causal.*;
import com.geolab.worldgen.geology.GeologicalFrame;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.io.*;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;

/** Actual same-source rock/water/air section storage, never independently
 * approved layers or a live world. Unresolved cut cells refuse whole sections. */
final class CausalJointNativeSectionProbe {
    private static long checks;
    private static final CausalJointNativeSection.Limits LIMITS = new CausalJointNativeSection.Limits(4000, 4000, 64, 10_000_000);
    private static final CausalWetCompiler.Exterior LAB = new CausalWetCompiler.Exterior() {
        @Override public String fingerprint() { return "native-joint-explicit-laboratory-enclosure"; }
        @Override public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            return NaturalSparseParentPlan.BoundaryWitness.divide(q, "Prescribed QA enclosure for this entire history, not a natural divide");
        }
    };
    static void verify(PalettedContainerFactory factory) throws Exception {
        checks = 0;
        var source = fixture(false, true); int mixed = 0;
        var original = CausalDryNativeSectionProbe.fixture().history();
        var history = new GeologicalHistory(original.parent(), original.layers(), original.intrusions(), original.paleoSurfaceY(),
                new GeologicalFrame(List.of()), List.of(), List.of());
        for (var palette : CausalDryNativeSection.Palette.values()) for (int sectionY : new int[]{68, 100, 101, 110}) {
            var observed = realize(source, sectionY, palette, factory, LIMITS); var result = observed.requireComplete();
            check(result.programFingerprint().equals(source.fingerprint()) && result.finalGeometryFingerprint().equals(source.finalGeometryFingerprint())
                    && result.finalWaterFingerprint().equals(source.finalWater().orElseThrow().fingerprint()), "single source/changed bed/water ownership");
            check(result.chunkX() == -3 && result.chunkZ() == -3 && result.sectionY() == sectionY, "absolute negative native coordinates");
            check(result.sameBedSolidWaterCompatibilityProved() && !result.publicationAuthorized() && !result.continuousOrientationPreserved()
                    && !result.wholeHistoryRockMassClosureProved() && !result.fluidDynamicsVolumeConserved(), "local native facts do not authorize world/whole-history/fluid/continuous-axis claims");
            int rock = 0, water = 0, air = 0;
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                int worldY = sectionY * 16 + y; BlockState expected;
                if (worldY < 1601) {
                    rock++;
                    var material = history.sample(-48 + x + .5, worldY + .5, -48 + z + .5);
                    expected = palette == CausalDryNativeSection.Palette.DEDICATED_ROCKS ? DedicatedRockBlockStates.state(material) : NativeRockBlockStates.state(material);
                } else if (worldY < 1649) { water++; expected = Blocks.WATER.defaultBlockState(); }
                else { air++; expected = Blocks.AIR.defaultBlockState(); }
                check(result.section().getBlockState(x, y, z) == expected, "actual native state versus independent flat-bed48m-rain oracle");
            }
            var a = result.accounting();
            check(a.rockBlocks() == rock && a.waterBlocks() == water && a.airBlocks() == air && rock + water + air == 4096, "4096 native cells counted once");
            close(a.rawRockBulkCubicMetres(), rock, "whole-cube rock measures"); close(a.rawWaterCubicMetres(), water, "whole-cube water measures"); close(a.rawAirCubicMetres(), air, "whole-cube air measures");
            close(a.nominalLocalRockSolidCubicMetres(), rock * .96, "actual sourced rock pore fraction");
            close(a.nominalLocalRockMassKg(), rock * .96 * 2650, "actual source-density local rock mass");
            counts(result.section(), rock, water); binaryRoundtrip(result.section(), factory, rock, water);
            if (rock > 0 && water > 0) mixed++;
            var repeat = realize(source, sectionY, palette, factory, LIMITS).requireComplete();
            check(repeat.fingerprint().equals(result.fingerprint()) && repeat.section() != result.section(), "repeat has same binding, fresh exclusive storage");
            var before = repeat.section().getBlockState(0, 0, 0);
            result.section().setBlockState(0, 0, 0, before.isEmpty() ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState());
            check(repeat.section().getBlockState(0, 0, 0) == before, "no mutable native storage alias");
            var exact = new CausalJointNativeSection.Limits(4000, 4000, 64, observed.workConsumed());
            check(realize(source, sectionY, palette, factory, exact).realization().isPresent(), "one shared exact allowance across preflight/native writes");
            var shortBudget = realize(source, sectionY, palette, factory, new CausalJointNativeSection.Limits(4000, 4000, 64, observed.workConsumed() - 1));
            check(shortBudget.realization().isEmpty() && shortBudget.reason().contains("WORK_EXHAUSTED"), "one-short never exposes partially written storage");
        }
        check(mixed == 2, "both palettes combine rock and finite standing water in one coherent native section");
        var palette = CausalDryNativeSection.Palette.DEDICATED_ROCKS;
        check(realize(source, 100, palette, factory, new CausalJointNativeSection.Limits(4000, 4000, 1, 10_000_000)).reason().equals("STATE_LIMIT"), "state cap refuses before retention");
        check(realize(source, 100, palette, factory, new CausalJointNativeSection.Limits(1, 4000, 64, 10_000_000)).realization().isEmpty(), "per-stage candidate cap is enforced");
        check(realize(source, -128, palette, factory, LIMITS).realization().isEmpty(), "native reserve below minimum sourced geology is not fabricated rock");
        check(CausalJointNativeSection.realize(source, 1000, 100, 1000, palette, factory, LIMITS).realization().isEmpty(), "foreign footprint refuses before native allocation");
        var inactive = fixture(false, false);
        check(realize(inactive, 100, palette, factory, LIMITS).reason().equals("WATER_CAPABILITY_UNAVAILABLE"), "inactive water is not synthetic dry-water approval");
        var evolved = fixture(true, true);
        int section = (int) Math.floor(evolved.sample(-47.5, -47.5).terrain().bedrockYMetres() / 16);
        var unresolved = realize(evolved, section, palette, factory, LIMITS);
        check(unresolved.realization().isEmpty() && (unresolved.reason().contains("UNRESOLVED") || unresolved.reason().contains("NEGATIVE_RAW_PHASE")), "actual evolved cut cells/loose sources cannot be silently filled or trimmed");
        var sites = new AtomicInteger(); PlanningCancellation.run(() -> { sites.incrementAndGet(); return false; }, () -> realize(source, 100, palette, factory, LIMITS));
        int count = sites.get(); check(count > 4096, "actual native write cancellation sites observed");
        for (int at : new int[]{1, count / 2, count - 2}) {
            var polls = new AtomicInteger(); rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> polls.incrementAndGet() >= at,
                    () -> realize(source, 100, palette, factory, LIMITS)), "cancelled preparation/write exposes no partial storage");
        }
        var retry = realize(source, 100, palette, factory, LIMITS).requireComplete(); retry.section().acquire(); retry.section().release();
        check(retry.accounting().rockBlocks() == 256 && retry.accounting().waterBlocks() == 3840, "clean retry after cancelled actual writes");
        rejects(IllegalArgumentException.class, () -> realize(source, 384, palette, factory, LIMITS), "above envelope");
        rejects(IllegalArgumentException.class, () -> realize(source, Integer.MAX_VALUE, palette, factory, LIMITS), "section overflow");
        batch(source, evolved, factory);
        cost(source, factory);
        GeoLab.LOGGER.info("CAUSAL_JOINT_NATIVE_SECTION_OK checks={} sections=8 palettes=2 rock_water_sections={} same_source=true preflight_before_allocation=true shared_work=true binary_nbt=true cancellation=true mixed_cut_cells_refused=true sediment_refused=true orientation=visual_centre_axis continuous_orientation=false detached_only=true light=false full=false world_reopen=false fluid_mass_conservation=false visible_chunks_per_second=UNMEASURED", checks, mixed);
    }
    private static final int[] SECTIONS = {68, 100, 101, 110};
    private static void batch(CausalRockComponentCompiler.Program source, CausalRockComponentCompiler.Program evolved, PalettedContainerFactory factory) throws Exception {
        for (var palette : CausalDryNativeSection.Palette.values()) {
            var observed = CausalJointNativeSection.realizeBatch(source, -3, SECTIONS, -3, palette, factory, LIMITS);
            var results = observed.requireComplete(); check(results.size() == SECTIONS.length, "complete batch in requested order");
            long referenceWork = 0;
            for (int i = 0; i < SECTIONS.length; i++) {
                var reference = CausalJointNativeSection.realizePerCellReference(source, -3, SECTIONS[i], -3, palette, factory, LIMITS);
                referenceWork += reference.workConsumed();
                var a = results.get(i); var b = reference.requireComplete();
                check(a.executionRecipe().equals(CausalJointNativeSection.BATCH_EXECUTOR) && b.executionRecipe().equals(CausalJointNativeSection.EXECUTOR), "implementation recipe remains distinct from equivalent scientific result identity");
                check(a.fingerprint().equals(b.fingerprint()) && a.accounting().equals(b.accounting()), "batch preserves original per-section identity and raw FP addition order");
                for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++)
                    check(a.section().getBlockState(x, y, z) == b.section().getBlockState(x, y, z), "every native state equals independent per-cell/preparation reference");
            }
            check(observed.workConsumed() < referenceWork, "column-once/range batch consumes fewer actual logical work units");
            check(CausalJointNativeSection.realizeBatch(source, -3, SECTIONS, -3, palette, factory,
                    new CausalJointNativeSection.Limits(4000, 4000, 64, observed.workConsumed())).realizations().isPresent(), "exact whole-batch allowance");
            var shortBudget = CausalJointNativeSection.realizeBatch(source, -3, SECTIONS, -3, palette, factory,
                    new CausalJointNativeSection.Limits(4000, 4000, 64, observed.workConsumed() - 1));
            check(shortBudget.realizations().isEmpty() && shortBudget.reason().contains("WORK_EXHAUSTED"), "late whole-batch ownership exhaustion exposes no section prefix");
            rejects(UnsupportedOperationException.class, results::clear, "immutable native result list");
            var reversed = CausalJointNativeSection.realizeBatch(source, -3, new int[]{110, 101, 100, 68}, -3, palette, factory, LIMITS).requireComplete();
            for (int i = 0; i < SECTIONS.length; i++) check(results.get(i).fingerprint().equals(reversed.get(3-i).fingerprint()), "request order does not alter scientific section identity");
            var sourceRefusal = CausalJointNativeSection.realizePerCellReference(evolved, -3, 68, -3, palette, factory, LIMITS);
            var batchRefusal = CausalJointNativeSection.realizeBatch(evolved, -3, new int[]{110, 68}, -3, palette, factory, LIMITS);
            check(sourceRefusal.realization().isEmpty() && batchRefusal.realizations().isEmpty() && sourceRefusal.reason().equals(batchRefusal.reason()),
                    "evolved contact/source refusal equals independent per-cell oracle and withholds air prefix");
            var changedBed = CausalJointNativeSection.realizeBatch(evolved, -3, new int[]{110, 111}, -3, palette, factory, LIMITS).requireComplete();
            for (var actual : changedBed) {
                var reference = CausalJointNativeSection.realizePerCellReference(evolved, -3, actual.sectionY(), -3, palette, factory, LIMITS).requireComplete();
                sameSection(actual, reference, "evolved source batch versus per-cell reference");
                binaryRoundtrip(actual.section(), factory, actual.accounting().rockBlocks(), actual.accounting().waterBlocks());
            }
        }
        var palette = CausalDryNativeSection.Palette.DEDICATED_ROCKS;
        check(CausalJointNativeSection.realizeBatch(source, -3, new int[]{110, -128}, -3, palette, factory, LIMITS).realizations().isEmpty(), "late unsourced section withholds earlier approved air too");
        int mixed = (int) Math.floor(evolved.sample(-47.5, -47.5).terrain().bedrockYMetres() / 16);
        check(CausalJointNativeSection.realizeBatch(evolved, -3, new int[]{110, mixed}, -3, palette, factory, LIMITS).realizations().isEmpty(), "late mixed/source-unknown section never publishes an earlier prefix");
        rejects(IllegalArgumentException.class, () -> CausalJointNativeSection.realizeBatch(source, -3, new int[513], -3, palette, factory, LIMITS), "oversized batch refuses before copy/preparation");
        rejects(IllegalArgumentException.class, () -> CausalJointNativeSection.realizeBatch(source, -3, new int[]{100, 100}, -3, palette, factory, LIMITS), "overlapping section stocks cannot be duplicated in one batch");
        rejects(IllegalArgumentException.class, () -> CausalJointNativeSection.realizeBatch(source, -3, new int[0], -3, palette, factory, LIMITS), "empty batch is not complete chunk evidence");
        var entireEnvelope = java.util.stream.IntStream.range(-128, 384).toArray();
        var bounded = CausalJointNativeSection.realizeBatch(source, -3, entireEnvelope, -3, palette, factory, new CausalJointNativeSection.Limits(4000, 4000, 64, 512));
        check(bounded.realizations().isEmpty() && bounded.reason().equals("WORK_EXHAUSTED") && bounded.workConsumed() == 0, "512-section request cannot copy/preallocate under insufficient ownership allowance");
        int[] mutableRequest = SECTIONS.clone(); var mutations = new AtomicInteger();
        var isolated = PlanningCancellation.run(() -> { if (mutations.incrementAndGet() == 10) mutableRequest[2] = -128; return false; },
                () -> CausalJointNativeSection.realizeBatch(source, -3, mutableRequest, -3, palette, factory, LIMITS)).requireComplete();
        check(mutableRequest[2] == -128 && isolated.get(2).sectionY() == SECTIONS[2], "request mutation after admission cannot change owned batch coordinates");
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(3)) {
            var jobs = new java.util.ArrayList<java.util.concurrent.Callable<List<CausalJointNativeSection.Realization>>>();
            for (int i = 0; i < 3; i++) jobs.add(() -> CausalJointNativeSection.realizeBatch(source, -3, SECTIONS, -3, palette, factory, LIMITS).requireComplete());
            for (var future : pool.invokeAll(jobs)) {
                var concurrent = future.get();
                for (int i = 0; i < SECTIONS.length; i++) {
                    sameSection(concurrent.get(i), isolated.get(i), "concurrent source shares no mutable native storage");
                    check(concurrent.get(i).section() != isolated.get(i).section(), "fresh concurrent storage ownership");
                }
            }
        }
        var sites = new AtomicInteger(); PlanningCancellation.run(() -> { sites.incrementAndGet(); return false; },
                () -> CausalJointNativeSection.realizeBatch(source, -3, SECTIONS, -3, palette, factory, LIMITS));
        int count = sites.get();
        for (int at : new int[]{1, count / 2, count - 4097, count - 2}) {
            var polls = new AtomicInteger(); rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> polls.incrementAndGet() >= at,
                    () -> CausalJointNativeSection.realizeBatch(source, -3, SECTIONS, -3, palette, factory, LIMITS)), "cancelled multi-section native writes expose no prefix");
        }
        check(CausalJointNativeSection.realizeBatch(source, -3, SECTIONS, -3, palette, factory, LIMITS).requireComplete().size() == 4, "whole-batch clean retry");
        batchCost(source, factory);
        GeoLab.LOGGER.info("CAUSAL_JOINT_NATIVE_BATCH_OK sections=4 palettes=2 bitwise_per_cell_reference=true same_raw_accounting=true column_preparation_once=true pure_fluid_air_ranges=true uniform_native_storage=true deferred_state_arrays=true evolved_reference=true concurrent_isolated=true owned_request=true rock_per_height_source_checks=true one_allowance=true no_partial_prefix=true full=false client=false");
    }
    private static void sameSection(CausalJointNativeSection.Realization actual, CausalJointNativeSection.Realization reference, String message) {
        check(actual.fingerprint().equals(reference.fingerprint()) && actual.accounting().equals(reference.accounting()), message + " identity/accounting");
        for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++)
            check(actual.section().getBlockState(x, y, z) == reference.section().getBlockState(x, y, z), message);
        counts(actual.section(), actual.accounting().rockBlocks(), actual.accounting().waterBlocks());
    }
    private record BatchCost(long nanoseconds, long threadBytes, long work, String identity) { }
    private static BatchCost measureBatch(CausalRockComponentCompiler.Program source, PalettedContainerFactory factory, boolean batch) {
        var bean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long thread = Thread.currentThread().threadId(), bytes = bean.getThreadAllocatedBytes(thread), start = System.nanoTime(), work = 0;
        List<CausalJointNativeSection.Realization> results;
        if (batch) {
            var observed = CausalJointNativeSection.realizeBatch(source, -3, SECTIONS, -3, CausalDryNativeSection.Palette.DEDICATED_ROCKS, factory, LIMITS);
            results = observed.requireComplete(); work = observed.workConsumed();
        } else {
            var output = new java.util.ArrayList<CausalJointNativeSection.Realization>();
            for (int section : SECTIONS) {
                var observed = CausalJointNativeSection.realizePerCellReference(source, -3, section, -3, CausalDryNativeSection.Palette.DEDICATED_ROCKS, factory, LIMITS);
                output.add(observed.requireComplete()); work += observed.workConsumed();
            }
            results = output;
        }
        long elapsed = System.nanoTime() - start, allocation = bean.getThreadAllocatedBytes(thread) - bytes;
        String identity = results.stream().map(CausalJointNativeSection.Realization::fingerprint).reduce("", String::concat);
        return new BatchCost(elapsed, allocation, work, identity);
    }
    private static void batchCost(CausalRockComponentCompiler.Program source, PalettedContainerFactory factory) {
        for (int i = 0; i < 3; i++) { measureBatch(source, factory, false); measureBatch(source, factory, true); }
        long[] referenceNs = new long[8], batchNs = new long[8], referenceBytes = new long[8], batchBytes = new long[8];
        for (int i = 0; i < 8; i++) {
            BatchCost a, b;
            if (i % 2 == 0) { a = measureBatch(source, factory, false); b = measureBatch(source, factory, true); }
            else { b = measureBatch(source, factory, true); a = measureBatch(source, factory, false); }
            check(a.identity().equals(b.identity()) && b.work() < a.work(), "paired native batch cost has identical complete section bindings");
            referenceNs[i] = a.nanoseconds(); batchNs[i] = b.nanoseconds(); referenceBytes[i] = a.threadBytes(); batchBytes[i] = b.threadBytes();
            GeoLab.LOGGER.info("CAUSAL_JOINT_NATIVE_BATCH_COST_SAMPLE pair={} reference_ns={} batch_ns={} reference_thread_bytes={} batch_thread_bytes={} reference_work={} batch_work={}",
                    i, a.nanoseconds(), b.nanoseconds(), a.threadBytes(), b.threadBytes(), a.work(), b.work());
        }
        GeoLab.LOGGER.info("CAUSAL_JOINT_NATIVE_BATCH_COST sections=4 measured_pairs=8 alternating=true reference_ns={} batch_ns={} reference_thread_bytes={} batch_thread_bytes={} preparation_and_native_writes_included=true history_planning=false light=false full=false client=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED",
                referenceNs, batchNs, referenceBytes, batchBytes);
    }
    private static void cost(CausalRockComponentCompiler.Program source, PalettedContainerFactory factory) {
        var bean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long thread = Thread.currentThread().threadId();
        for (int sectionY : new int[]{68, 100, 101, 110}) {
            for (int i = 0; i < 2; i++) realize(source, sectionY, CausalDryNativeSection.Palette.DEDICATED_ROCKS, factory, LIMITS).requireComplete();
            var times = new long[5]; var allocations = new long[5];
            for (int i = 0; i < 5; i++) {
                long bytes = bean.getThreadAllocatedBytes(thread), start = System.nanoTime();
                var result = realize(source, sectionY, CausalDryNativeSection.Palette.DEDICATED_ROCKS, factory, LIMITS);
                times[i] = System.nanoTime() - start; allocations[i] = bean.getThreadAllocatedBytes(thread) - bytes;
                check(result.requireComplete().accounting().rockBlocks() + result.requireComplete().accounting().waterBlocks() + result.requireComplete().accounting().airBlocks() == 4096, "cost fixture remains complete");
                GeoLab.LOGGER.info("CAUSAL_JOINT_NATIVE_SECTION_COST_SAMPLE section_y={} sample={} elapsed_ns={} thread_allocated_bytes={} work={}", sectionY, i, times[i], allocations[i], result.workConsumed());
            }
            java.util.Arrays.sort(times); java.util.Arrays.sort(allocations);
            GeoLab.LOGGER.info("CAUSAL_JOINT_NATIVE_SECTION_COST section_y={} samples=5 median_ms={} median_thread_bytes={} scope=one_detached16cubed_section joint_preparation_included=true native_writes_included=true history_planning_included=false light=false full=false client=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED",
                    sectionY, times[2] / 1e6, allocations[2]);
        }
    }
    private static CausalJointNativeSection.Outcome realize(CausalRockComponentCompiler.Program source, int sectionY,
            CausalDryNativeSection.Palette palette, PalettedContainerFactory factory, CausalJointNativeSection.Limits limits) {
        return CausalJointNativeSection.realize(source, -3, sectionY, -3, palette, factory, limits);
    }
    private static CausalRockComponentCompiler.Program fixture(boolean evolve, boolean water) {
        var base = CausalDryNativeSectionProbe.fixture(); var h = base.history(); var s = base.stripping();
        var history = new GeologicalHistory(h.parent(), h.layers(), h.intrusions(), h.paleoSurfaceY(),
                evolve ? h.frame() : new GeologicalFrame(List.of()), List.of(), List.of());
        var geology = CausalDryCompiler.compile(new CausalDryCompiler.Declaration(base.seed(), base.epoch(), history, base.historicalSupport(), base.outputDomain(),
                new CausalDryCompiler.Stripping(s.id(), s.order(), .09975, s.years(), s.receiverId(), s.receiverCapacityKg()), base.requiredCapabilities()));
        var evolution = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("joint-native-rain", 1, 1,
                Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION))), new SparseLandscapeEvolution.Limits(1000, 4000, 128, 2_000_000, 1, 1e-8, .2, 1e-8));
        var manifest = new CausalRockComponentCompiler.Manifest(geology, "joint-native", 1, 1000,
                new CausalRockEvolutionCompiler.Forcing(evolve ? 1 : 48, evolve ? .8 : 1, .35,
                        new SparseLandscapeEvolution.Parameters(0, evolve ? 1 : 0, evolve ? .1 : 0, 0)), evolution,
                new NaturalSparseParentPlan.Limits(16, 1000, 10_000_000, 0), 4096, new SparseRockProvenance.Limits(128, 10_000_000),
                water ? Optional.of(new SparseFinalHydrology.Limits(1000, 4000, 4_000_000, 96, 1e-10, 1800)) : Optional.empty(), 10_000_000);
        var prepared = CausalRockComponentCompiler.prepare(manifest, new StagedMetrePatch.Bounds(-48, -48, 64, 64), LAB);
        if (water && !evolve) check(CausalRockComponentCompiler.finish(prepared, List.of()).reason().equals("WATER_BOUNDARY_UNKNOWN"), "historical enclosure cannot provide an infinite final wall");
        return CausalRockComponentCompiler.finish(prepared, water ? containment(prepared.parent()) : List.of()).requireComplete();
    }
    private static List<SparseFinalHydrology.BoundarySupport> containment(NaturalSparseParentPlan.Result parent) {
        var counts = new java.util.TreeMap<List<String>, Integer>(java.util.Comparator.comparing(p -> p.get(0) + "|" + p.get(1)));
        for (var t : parent.triangles()) for (var pair : List.of(List.of(t.a(), t.b()), List.of(t.b(), t.c()), List.of(t.c(), t.a()))) {
            var key = pair.stream().sorted().toList(); counts.merge(key, 1, Integer::sum);
        }
        var result = new java.util.ArrayList<SparseFinalHydrology.BoundarySupport>();
        counts.forEach((edge, count) -> {
            if (count == 1) result.add(new SparseFinalHydrology.BoundarySupport(edge.get(0), edge.get(1), parent.fingerprint(),
                    parent.reconstruction().finalField().fingerprint(), SparseFinalHydrology.BoundaryKind.CONTAINED_THROUGH_HEAD,
                    1800, "", "Explicit finite QA wall through1800m, not a natural mountain boundary"));
        });
        return List.copyOf(result);
    }
    private static void counts(LevelChunkSection section, int rock, int water) {
        check(section.hasOnlyAir() == (rock + water == 0) && section.hasFluid() == (water > 0) && !section.isRandomlyTicking(), "native occupancy/fluid counters");
        section.recalcBlockCounts();
        check(section.hasOnlyAir() == (rock + water == 0) && section.hasFluid() == (water > 0) && !section.isRandomlyTicking(), "native recount parity");
    }
    private static void binaryRoundtrip(LevelChunkSection section, PalettedContainerFactory factory, int rock, int water) throws Exception {
        var codec = factory.blockStatesContainerCodec(); var bytes = new ByteArrayOutputStream();
        NbtIo.write((CompoundTag) codec.encodeStart(NbtOps.INSTANCE, section.getStates()).getOrThrow(), new DataOutputStream(bytes));
        var read = NbtIo.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        var restored = new LevelChunkSection(codec.parse(NbtOps.INSTANCE, read).getOrThrow(), section.getBiomes()); counts(restored, rock, water);
        for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++)
            check(restored.getBlockState(x, y, z) == section.getBlockState(x, y, z), "binary native palette roundtrip");
    }
    private static void close(double a, double b, String message) { check(Math.abs(a - b) < 1e-7 * Math.max(1, Math.abs(b)), message + ": " + a + "/" + b); }
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    private static void rejects(Class<? extends Throwable> type, Runnable action, String message) {
        try { action.run(); } catch (Throwable e) { check(type.isInstance(e), message + ": " + e); return; } throw new AssertionError(message);
    }
}
