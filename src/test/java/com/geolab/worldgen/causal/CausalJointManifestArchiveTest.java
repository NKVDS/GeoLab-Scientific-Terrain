package com.geolab.worldgen.causal;

import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.management.ManagementFactory;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static com.geolab.worldgen.natural.SparseConservativeSedimentStratigraphy.*;

/** Intrinsic joint selection rebuild, not a complete saved world or natural enclosure. */
public final class CausalJointManifestArchiveTest {
    private static final long WORK = 8_000_000;
    private static long checks;
    private static volatile String consumed;
    private static final AtomicInteger CALLS = new AtomicInteger();
    private static final List<NaturalJointGeologicalSupport.Tile> SPLIT = List.of(
            new NaturalJointGeologicalSupport.Tile("left", -4, -4, 7, 6),
            new NaturalJointGeologicalSupport.Tile("right", 3, -4, 7, 6));
    private static final List<NaturalJointGeologicalSupport.Tile> WHOLE = List.of(
            new NaturalJointGeologicalSupport.Tile("whole", -4, -4, 14, 6));
    private static final CausalJointGeologicalCompiler.Exterior LAB = new CausalJointGeologicalCompiler.Exterior() {
        public String fingerprint() { return "joint-archive-finite-laboratory-v1"; }
        public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            CALLS.incrementAndGet();
            return NaturalSparseParentPlan.BoundaryWitness.divide(q, "Prescribed whole-history lab wall, not natural closure");
        }
        public NaturalSparseParentPlan.BoundaryWitness routingWitness(NaturalJointGeologicalSupport.RoutingBoundaryQuery q) {
            CALLS.incrementAndGet();
            return new NaturalSparseParentPlan.BoundaryWitness(NaturalSparseParentPlan.BoundaryKind.CERTIFIED_DIVIDE,
                    q.fingerprint(), "Prescribed whole-history primal wall, not natural closure", true, 0, false, false, 0, 0, 0);
        }
    };
    private static CausalJointGeologicalCompiler.Limits limits() {
        return new CausalJointGeologicalCompiler.Limits(new NaturalJointGeologicalSupport.Limits(100, 1000, 4000, 10000, WORK), 2,
                new SparseSedimentStratigraphy.Limits(1000, 100000, 4000, WORK),
                new SparseSpatialSedimentStratigraphy.Limits(1000, 10000, 200000, WORK),
                new CausalConservativeWaterCompiler.Limits(CausalSedimentStockProjectionTest.limits(WORK),
                        new SparseConservativeHydraulicDomain.Limits(4000, 10000, 8192, WORK),
                        new SparseExactHydraulicTopology.Limits(4000, WORK),
                        new SparseExactBasinStorage.Limits(4000, 10000, WORK),
                        new SparseConservativeBasinWater.Limits(4000, 4000, 16, WORK)));
    }
    private static CausalRockComponentCompiler.Manifest manifest() {
        return CausalRockComponentCompiler.Manifest.from(CausalSedimentStockTraceTest.declaration(), Optional.empty());
    }
    private static CausalRockManifestArchive.Inputs inputs() {
        return CausalRockManifestArchive.Inputs.jointGeological(manifest(), limits());
    }
    private static CausalRockManifestArchive.Inputs limits(CausalRockManifestArchive.Inputs i, CausalJointGeologicalCompiler.Limits l, long work) {
        return new CausalRockManifestArchive.Inputs(i.geology(), i.epoch(), i.approvalEpoch(), i.minimumSourcedY(), i.forcing(),
                i.evolution(), i.parentLimits(), i.maximumSegments(), i.particleLimits(), i.finalWater(), work,
                Optional.of(l.nodal()), Optional.of(l.spatial()), true, CausalRockManifestArchive.SurfaceRouting.PRIMAL_TRIANGLE_EDGES,
                Optional.of(l.water()), Optional.of(new CausalRockManifestArchive.JointSupport(l.support(), l.maximumExpansions())));
    }
    private static CausalRockManifestArchive.Inputs reload(CausalRockManifestArchive.Inputs i) {
        return CausalRockManifestArchive.read(CausalRockManifestArchive.write(i));
    }
    public static void main(String[] args) throws Exception {
        if (args.length == 2) {
            var file = Path.of(args[1]); var expected = Path.of(args[1] + ".expected"); var pid = Path.of(args[1] + ".pid");
            if (args[0].equals("write")) {
                var i = inputs(); Files.createDirectories(file.getParent()); Files.write(file, CausalRockManifestArchive.write(i));
                Files.writeString(expected, snapshot(i.compileJoint(SPLIT, LAB).requireComplete()), StandardCharsets.UTF_8);
                Files.writeString(pid, Long.toString(ProcessHandle.current().pid()), StandardCharsets.UTF_8);
            } else if (args[0].equals("read")) {
                check(Long.parseLong(Files.readString(pid)) != ProcessHandle.current().pid(), "actual separate reader JVM");
                int calls = CALLS.get(); var i = CausalRockManifestArchive.read(Files.readAllBytes(file));
                check(calls == CALLS.get(), "decode invokes no exterior");
                check(i.evolution().epochs().size() == 3 && i.jointSupport().isPresent(), "actual joint three-epoch selection survives restart");
                check(Files.readString(expected).equals(snapshot(i.compileJoint(SPLIT, LAB).requireComplete())),
                        "separate JVM rebuilds same history, roof, pools, partial sources and work");
            } else throw new IllegalArgumentException("Expected write/read");
            System.out.println("JOINT_MANIFEST_CROSS_JVM_OK mode=" + args[0] + " checks=" + checks
                    + " format8=true saved_joint_selection=true live_support_exterior_required=true actual_source_queries=true"
                    + " natural_closure=false native=false world_reopen=false publication=false");
            return;
        }
        var i = inputs(); int calls = CALLS.get(); var encoded = CausalRockManifestArchive.write(i); var restored = reload(i);
        check(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(encoded))
                .equals("4e55d5442362b52c947ae0892b7398741f7ec3e7611a7679c30cabe71d19762d"), "pre-capability FORMAT8 exact golden bytes");
        check(CALLS.get() == calls, "encode/decode inert with respect to all exterior callbacks");
        check(ByteBuffer.wrap(encoded).getInt(4) == 8 && restored.jointSupport().equals(i.jointSupport())
                && restored.stratigraphyLimits().equals(i.stratigraphyLimits()) && restored.spatialStratigraphyLimits().equals(i.spatialStratigraphyLimits())
                && restored.conservativeWater().equals(i.conservativeWater()) && restored.evolution().equals(i.evolution()), "format8 preserves selected limits and evolution");
        check(Arrays.equals(CausalDryDeclarationArchive.write(i.geology()), CausalDryDeclarationArchive.write(restored.geology()))
                && restored.geology().history().fingerprint().equals(i.geology().history().fingerprint()), "restored history has the same intrinsic content, not object identity");
        check(Arrays.equals(encoded, CausalRockManifestArchive.write(restored)), "canonical encoding after restore");
        var actual = restored.compileJoint(SPLIT, LAB); var p = actual.requireComplete(); var expected = snapshot(p);
        check(expected.equals(snapshot(CausalJointGeologicalCompiler.compile(manifest(), SPLIT, LAB, limits()).requireComplete())),
                "restored dispatch matches explicit actual compiler, not rectangular fallback");
        check(p.fingerprint().equals(restored.compileJoint(WHOLE, LAB).requireComplete().fingerprint()), "support request is live and partition-independent");
        var dir = Files.createTempDirectory(Path.of("build"), "joint-manifest-disk-"); var file = dir.resolve("manifest.gcrm"); Files.write(file, encoded);
        check(expected.equals(snapshot(CausalRockManifestArchive.read(Files.readAllBytes(file)).compileJoint(SPLIT, LAB).requireComplete())), "disk restore executes selected chain");
        noDowngrade(i);
        var legacy = CausalRockManifestArchive.Inputs.primalConservativeWater(manifest(), limits().nodal(), limits().spatial(), limits().water());
        var legacyBytes = CausalRockManifestArchive.write(legacy);
        check(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(legacyBytes))
                .equals("4de905689f675bd095590e389ac44a27ab42c6085a7a6cfe6dfa68b5952b527d"), "pre-edit FORMAT7 exact golden bytes");
        check(reload(legacy).jointSupport().isEmpty(), "old format never gains joint selection");
        rejects(IllegalStateException.class, () -> reload(legacy).compileJoint(SPLIT, LAB), "old format cannot silently promote to joint model");
        for (long work : new long[]{actual.workConsumed(), actual.workConsumed() - 1}) {
            var out = reload(limits(i, limits(), work)).compileJoint(SPLIT, LAB);
            check(out.program().isPresent() == (work == actual.workConsumed()) && out.workConsumed() <= work, "restored exact/one-short shared budget");
            if (out.program().isEmpty()) check(out.reason().equals("SNAPSHOT_WORK_EXHAUSTED"), "one-short refuses owner without fallback");
        }
        stageCaps(i);
        expansion(i);
        exteriorObligations(restored);
        malformed(encoded, legacyBytes);
        var checkpoints = new AtomicInteger(); PlanningCancellation.run(() -> { checkpoints.incrementAndGet(); return false; }, () -> restored.compileJoint(SPLIT, LAB));
        for (int percent : new int[]{1, 50, 95}) {
            var seen = new AtomicInteger(); int stop = checkpoints.get() * percent / 100;
            rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> seen.incrementAndGet() > stop,
                    () -> restored.compileJoint(SPLIT, LAB)), "cancel actual persisted route inside execution");
        }
        check(p.fingerprint().equals(restored.compileJoint(SPLIT, LAB).requireComplete().fingerprint()), "retry owns fresh scratch after cancellation");
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            for (var future : pool.invokeAll(List.<java.util.concurrent.Callable<String>>of(
                    () -> restored.compileJoint(SPLIT, LAB).requireComplete().fingerprint(),
                    () -> restored.compileJoint(SPLIT, LAB).requireComplete().fingerprint())))
                check(p.fingerprint().equals(future.get()), "concurrent restored routes are deterministic");
        }
        cost(restored);
        System.out.println("JOINT_MANIFEST_ARCHIVE_OK checks=" + checks + " format8=true actual_joint_rebuild=true canonical=true"
                + " old_format7_bytes_exact=true explicit_no_downgrade=true shared_stage_caps=true cancelled_retry=true"
                + " natural_closure=false native=false world_dispatch=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void noDowngrade(CausalRockManifestArchive.Inputs i) {
        int calls = CALLS.get();
        rejects(IllegalStateException.class, () -> i.prepare(new StagedMetrePatch.Bounds(-48, -48, 192, 64), LAB), "joint cannot enter rectangular executor");
        rejects(IllegalStateException.class, i::recompileGeology, "joint cannot be stripped into legacy manifest dispatch");
        check(calls == CALLS.get(), "wrong dispatch refused before exterior work");
        rejects(IllegalArgumentException.class, () -> new CausalRockManifestArchive.Inputs(i.geology(), i.epoch(), i.approvalEpoch(), i.minimumSourcedY(), i.forcing(),
                i.evolution(), i.parentLimits(), i.maximumSegments(), i.particleLimits(), i.finalWater(), i.maximumCombinedWork(), i.stratigraphyLimits(),
                i.spatialStratigraphyLimits(), i.stockTrace(), i.surfaceRouting(), Optional.empty(), i.jointSupport()), "joint selection requires water prerequisite");
        rejects(IllegalArgumentException.class, () -> CausalRockManifestArchive.Inputs.jointGeological(
                CausalRockComponentCompiler.Manifest.from(CausalSedimentStockTraceTest.declaration(), Optional.of(
                        new SparseFinalHydrology.Limits(1000, 4000, WORK, 96, 1e-10, 1800))), limits()), "joint forbids legacy water substitution");
    }
    private static void stageCaps(CausalRockManifestArchive.Inputs i) {
        var l = limits();
        for (String stage : List.of("SUPPORT", "NODAL", "SPATIAL", "SEDIMENT", "DOMAIN", "TOPOLOGY", "STORAGE", "ALLOCATION")) {
            var w = l.water(); var s = w.sediment(); var d = w.domain(); var t = w.topology(); var c = w.storage(); var a = w.allocation();
            var selectedWater = new CausalConservativeWaterCompiler.Limits(
                    new SparseSedimentStockProjection.Limits(s.maximumTriangles(), s.maximumNodes(), s.maximumLayers(), s.maximumEntries(), s.maximumRationalBits(), stage.equals("SEDIMENT") ? 1 : s.maximumWork()),
                    new SparseConservativeHydraulicDomain.Limits(d.maximumNodes(), d.maximumTriangles(), d.maximumRationalBits(), stage.equals("DOMAIN") ? 1 : d.maximumWork()),
                    new SparseExactHydraulicTopology.Limits(t.maximumBasins(), stage.equals("TOPOLOGY") ? 1 : t.maximumWork()),
                    new SparseExactBasinStorage.Limits(c.maximumBasins(), c.maximumTriangles(), stage.equals("STORAGE") ? 1 : c.maximumWork()),
                    new SparseConservativeBasinWater.Limits(a.maximumBasins(), a.maximumPools(), a.maximumRefinements(), stage.equals("ALLOCATION") ? 1 : a.maximumWork()));
            var bounded = new CausalJointGeologicalCompiler.Limits(
                    stage.equals("SUPPORT") ? new NaturalJointGeologicalSupport.Limits(100, 1000, 4000, 10000, 1) : l.support(), l.maximumExpansions(),
                    stage.equals("NODAL") ? new SparseSedimentStratigraphy.Limits(1000, 100000, 4000, 1) : l.nodal(),
                    stage.equals("SPATIAL") ? new SparseSpatialSedimentStratigraphy.Limits(1000, 10000, 200000, 1) : l.spatial(), selectedWater);
            var out = reload(limits(i, bounded, i.maximumCombinedWork())).compileJoint(SPLIT, LAB);
            String prefix = List.of("SUPPORT", "NODAL", "SPATIAL").contains(stage) ? stage : "WATER_" + stage;
            check(out.program().isEmpty() && out.reason().equals(prefix + "_WORK_EXHAUSTED"), "restored independent stage cap: " + stage + " " + out.reason());
        }
        var small = List.of(new NaturalJointGeologicalSupport.Limits(1, 1000, 4000, 10000, WORK),
                new NaturalJointGeologicalSupport.Limits(100, 1, 4000, 10000, WORK),
                new NaturalJointGeologicalSupport.Limits(100, 1000, 5, 10000, WORK));
        String[] reasons = {"SUPPORT_TILE_LIMIT", "SUPPORT_SQUARE_LIMIT", "SUPPORT_NODE_LIMIT"};
        for (int n = 0; n < small.size(); n++) {
            var out = reload(limits(i, new CausalJointGeologicalCompiler.Limits(small.get(n), l.maximumExpansions(), l.nodal(), l.spatial(), l.water()), WORK)).compileJoint(SPLIT, LAB);
            check(out.program().isEmpty() && out.reason().equals(reasons[n]), "restored support structural cap: " + out.reason());
        }
    }
    private static void exteriorObligations(CausalRockManifestArchive.Inputs i) {
        for (boolean routing : new boolean[]{false, true}) {
            var absent = new CausalJointGeologicalCompiler.Exterior() {
                public String fingerprint() { return "joint-archive-missing-" + routing; }
                public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
                    return routing ? LAB.witness(q) : NaturalSparseParentPlan.BoundaryWitness.unknown(q, "Not saved");
                }
                public NaturalSparseParentPlan.BoundaryWitness routingWitness(NaturalJointGeologicalSupport.RoutingBoundaryQuery q) {
                    return routing ? new NaturalSparseParentPlan.BoundaryWitness(NaturalSparseParentPlan.BoundaryKind.UNKNOWN,
                            q.fingerprint(), "Missing primal evidence", false, 0, false, false, 0, 0, 0) : LAB.routingWitness(q);
                }
            };
            var out = i.compileJoint(SPLIT, absent);
            check(out.program().isEmpty() && out.reason().equals("SUPPORT_BOUNDARY_UNKNOWN"), "restored archive requires both live boundary kinds");
        }
    }
    private static void expansion(CausalRockManifestArchive.Inputs i) {
        var exterior = new CausalJointGeologicalCompiler.Exterior() {
            public String fingerprint() { return "joint-archive-prescribed-missing-square-v1"; }
            public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
                return q.outside().x() == -5 && q.outside().z() == -2
                        ? NaturalSparseParentPlan.BoundaryWitness.expand(q, "Original exterior square explicitly required") : LAB.witness(q);
            }
            public NaturalSparseParentPlan.BoundaryWitness routingWitness(NaturalJointGeologicalSupport.RoutingBoundaryQuery q) {
                return LAB.routingWitness(q);
            }
        };
        var l = limits();
        var zero = reload(limits(i, new CausalJointGeologicalCompiler.Limits(l.support(), 0, l.nodal(), l.spatial(), l.water()), WORK));
        var refused = zero.compileJoint(SPLIT, exterior);
        check(refused.program().isEmpty() && refused.reason().equals("SUPPORT_EXPANSION_LIMIT"), "restored zero expansion allowance is enforced");
        var one = reload(limits(i, new CausalJointGeologicalCompiler.Limits(l.support(), 1, l.nodal(), l.spatial(), l.water()), WORK));
        var grown = one.compileJoint(SPLIT, exterior).requireComplete();
        var tiles = new ArrayList<>(SPLIT); tiles.add(new NaturalJointGeologicalSupport.Tile("required-exterior", -5, -2, 1, 1));
        var direct = one.compileJoint(tiles, exterior).requireComplete();
        check(grown.fingerprint().equals(direct.fingerprint()) && grown.conservativeWater().domain().nodes().equals(direct.conservativeWater().domain().nodes()),
                "restored expansion executes same whole support/history as explicit larger support");
        check(grown.workConsumed() > direct.workConsumed(), "failed preparation work stays charged across saved expansion");
    }
    private static String snapshot(CausalJointGeologicalCompiler.Program p) {
        var w = p.conservativeWater();
        check(p.recipe().algorithmVersion().equals(CausalJointGeologicalCompiler.MODEL), "actual joint executor identity");
        check(w.domain().nodes().size() == 189 && w.allocation().pools().size() >= 2, "actual joint support and finite pools");
        check(!p.publicationAuthorized() && !p.naturalPhysicalClosureProved() && !w.allocation().globalStockSpent(), "restore grants no natural closure/publication/global debit");
        var text = new StringBuilder("joint-manifest-results-v1/no-authority\n");
        text.append(p.fingerprint()).append('\n').append(p.recipe().fingerprint()).append('\n').append(p.historyFingerprint()).append('\n')
                .append(p.reconstructionFingerprint()).append('\n').append(p.workConsumed()).append('\n').append(p.stageWork()).append('\n')
                .append(w.source().columns()).append('\n').append(w.domain().nodes()).append('\n').append(w.forest().basins()).append('\n')
                .append(w.allocation().pools()).append('\n').append(w.allocation().retainedOwners()).append('\n').append(w.allocation().retainedM3()).append('\n');
        for (int x : new int[]{-34, 94}) {
            var footprint = w.source().prepareFootprint(x, -34, x + 1, -33,
                    new SparseSpatialSedimentStratigraphy.QueryLimits(4000, 10000, 200000, WORK), CausalSpatialJointColumnQueryTest.POLICY).requireComplete();
            var bound = w.bindFootprint(footprint, new SparseConservativeBasinPhaseFootprint.Limits(4000, 10000, 4000, WORK)).requireComplete();
            var batch = bound.measureSedimentSourcesSharedMoments(List.of(new Slab(1568, 1574), new Slab(1574, 1584)), 2, WORK).requireComplete();
            check(batch.slices().stream().anyMatch(s -> s.sedimentSources().orElseThrow().sources().solidM3().upper() > 0), "actual positive partial source observation");
            text.append(batch).append('\n');
        }
        return text.toString();
    }
    private static void malformed(byte[] encoded, byte[] legacy) {
        for (int n = 0; n < encoded.length; n++) {
            var changed = Arrays.copyOf(encoded, n);
            rejects(IllegalArgumentException.class, () -> CausalRockManifestArchive.read(changed), "every truncation refuses");
        }
        int end = 12; var header = ByteBuffer.wrap(encoded);
        for (int n = 0; n < header.getInt(8); n++) end += 4 + header.getInt(end);
        for (int n = 0; n < end; n++) {
            var changed = encoded.clone(); changed[n] ^= 1;
            rejects(IllegalArgumentException.class, () -> CausalRockManifestArchive.read(changed), "each header/module mutation refuses");
        }
        for (int format : new int[]{-1, 0, 1, 2, 3, 4, 5, 6, 7, 9}) {
            var changed = encoded.clone(); ByteBuffer.wrap(changed).putInt(4, format);
            rejects(IllegalArgumentException.class, () -> CausalRockManifestArchive.read(changed), "joint cannot be relabeled as old executor");
        }
        var promoted = legacy.clone(); ByteBuffer.wrap(promoted).putInt(4, 8);
        rejects(IllegalArgumentException.class, () -> CausalRockManifestArchive.read(promoted), "header-only promotion grants no joint authority");
        int offset = encoded.length - 28;
        for (int width : new int[]{4, 4, 4, 4, 8, 4}) {
            var changed = encoded.clone(); var buffer = ByteBuffer.wrap(changed);
            if (width == 4) buffer.putInt(offset, -1); else buffer.putLong(offset, -1);
            rejects(IllegalArgumentException.class, () -> CausalRockManifestArchive.read(changed), "each negative joint allowance refuses"); offset += width;
        }
        check(offset == encoded.length, "all six joint allowance fields mutated");
        var booleanMutation = encoded.clone(); booleanMutation[encoded.length - 28 - 96 - 8 - 1] = 2;
        rejects(IllegalArgumentException.class, () -> CausalRockManifestArchive.read(booleanMutation), "noncanonical final-water boolean refuses");
        rejects(IllegalArgumentException.class, () -> CausalRockManifestArchive.read(Arrays.copyOf(encoded, encoded.length + 1)), "trailing data refuses");
        rejects(IllegalArgumentException.class, () -> CausalRockManifestArchive.read(new byte[CausalRockManifestArchive.MAX_BYTES + 1]), "byte admission precedes copy/decoding");
    }
    private static void cost(CausalRockManifestArchive.Inputs i) {
        var bean = (com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean(); long thread = Thread.currentThread().threadId();
        long[] ns = new long[8], bytes = new long[8];
        for (int n = -4; n < 8; n++) {
            long before = bean.getThreadAllocatedBytes(thread), start = System.nanoTime(); var p = i.compileJoint(SPLIT, LAB).requireComplete(); consumed = p.fingerprint();
            long elapsed = System.nanoTime() - start, allocation = bean.getThreadAllocatedBytes(thread) - before;
            if (n >= 0) { ns[n] = elapsed; bytes[n] = allocation; }
        }
        System.out.println("JOINT_ARCHIVE_REBUILD_COST ns=" + Arrays.toString(ns) + " thread_bytes=" + Arrays.toString(bytes)
                + " warmups=4 samples=8 saved_inputs_predecoded=true geology_compile=true joint_support_history_stocks_water_snapshots=true"
                + " footprints_native_client=false retained_heap=UNMEASURED speedup=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void check(boolean ok, String why) { checks++; if (!ok) throw new AssertionError(why); }
    private static void rejects(Class<? extends Throwable> type, Runnable action, String why) {
        try { action.run(); throw new AssertionError(why); } catch (Throwable t) { if (!type.isInstance(t)) throw t; checks++; }
    }
}
