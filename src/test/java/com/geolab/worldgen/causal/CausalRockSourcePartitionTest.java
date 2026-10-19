package com.geolab.worldgen.causal;

import com.geolab.worldgen.contract.*;
import com.geolab.worldgen.geology.*;
import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.management.ManagementFactory;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** CURRENT selected history, not a detached alternative geological owner. */
public final class CausalRockSourcePartitionTest {
    private static final long WORK = 16_000_000;
    private static long checks;
    private static final CausalJointGeologicalCompiler.Exterior LAB = new CausalJointGeologicalCompiler.Exterior() {
        public String fingerprint() { return "source-partition-prescribed-laboratory-v1"; }
        public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            return NaturalSparseParentPlan.BoundaryWitness.divide(q, "Prescribed finite lab, not a natural divide");
        }
        public NaturalSparseParentPlan.BoundaryWitness routingWitness(NaturalJointGeologicalSupport.RoutingBoundaryQuery q) {
            return new NaturalSparseParentPlan.BoundaryWitness(NaturalSparseParentPlan.BoundaryKind.CERTIFIED_DIVIDE,
                    q.fingerprint(), "Prescribed finite lab primal boundary", true, 0, false, false, 0, 0, 0);
        }
    };
    public static void main(String[] args) {
        var m = CausalRockComponentCompiler.Manifest.from(CausalSedimentStockTraceTest.declaration(), Optional.empty());
        var d = m.geology().declaration(); var h = d.history(); var b = h.intrusions().getFirst().body();
        var oldIntrusion = h.intrusions().getFirst();
        var thin = new GeologicalHistory.Box(-34.875, -34.75, b.minY(), b.maxY(), b.minZ(), b.maxZ());
        var intrusion = new GeologicalHistory.Intrusion(oldIntrusion.id(), thin, oldIntrusion.supply(),
                new GeologicalHistory.Accommodation(-.0625, .0625, thin.volume() / 2, thin.volume() / 2, oldIntrusion.accommodation().mechanism()),
                oldIntrusion.cooling(), oldIntrusion.emplacementOrder(), oldIntrusion.coolingOrder(), oldIntrusion.rock());
        var history = new GeologicalHistory(h.parent(), h.layers(), List.of(intrusion), h.paleoSurfaceY(), h.frame(), List.of(), List.of());
        var geology = CausalDryCompiler.compile(new CausalDryCompiler.Declaration(d.seed(), d.epoch(), history, d.historicalSupport(),
                d.outputDomain(), d.stripping(), d.requiredCapabilities()));
        var manifest = new CausalRockComponentCompiler.Manifest(geology, m.epoch(), m.approvalEpoch(), m.minimumSourcedY(), m.forcing(), m.evolution(),
                m.parentLimits(), m.maximumSegments(), m.particleLimits(), m.finalWater(), WORK);
        var l = new CausalJointCapabilityCompiler.Limits(new CausalJointGeologicalCompiler.Limits(
                new NaturalJointGeologicalSupport.Limits(100, 1000, 4000, 10000, WORK), 2,
                new SparseSedimentStratigraphy.Limits(1000, 100000, 4000, WORK), new SparseSpatialSedimentStratigraphy.Limits(1000, 10000, 200000, WORK),
                new CausalConservativeWaterCompiler.Limits(CausalSedimentStockProjectionTest.limits(WORK),
                        new SparseConservativeHydraulicDomain.Limits(4000, 10000, 8192, WORK), new SparseExactHydraulicTopology.Limits(4000, WORK),
                        new SparseExactBasinStorage.Limits(4000, 10000, WORK), new SparseConservativeBasinWater.Limits(4000, 4000, 16, WORK))),
                new PlanningWorkGraph.Limits(20, 20));
        var selected = CausalJointCapabilityCompiler.compileWithIntactRock(manifest,
                List.of(new NaturalJointGeologicalSupport.Tile("whole", -3, -3, 2, 2)), LAB,
                new CausalJointCapabilityCompiler.Declaration(CausalJointCapabilityCompiler.Products.EVOLVED_SURFACE_AND_FINITE_WATER,
                        ActivationProfile.forScope(WorldScope.REGIONAL_ALPINE)), l, new CausalJointCapabilityCompiler.IntactRockLimits(10000, 10000)).requireComplete();
        var column = selected.requireIntactRock().column(-35, -34, new CausalRockEvolutionCompiler.CubeLimits(4000, WORK)).requireComplete();
        check(column.cube(1100, WORK).reason().equals("MATERIAL_SOURCE_BOUNDARY_UNRESOLVED"), "same selected whole-cell path still refuses the real thin intrusion");
        var limits = new GeologicalSourcePartition.Limits(20, 4096, WORK);
        var out = column.sourcePartition(1100, limits); var result = out.requireComplete();
        check(result.wholeCubeRockOccupancyProved() && result.finalGeometryFingerprint().equals(column.finalGeometryFingerprint())
                && result.queryFingerprint().equals(selected.requireIntactRock().fingerprint()), "source partition bound to actual selected final-rock geometry proof");
        var sources = result.sources();
        System.out.println("SELECTED_SOURCE_PARTITION_IDENTITIES history=" + sources.historyFingerprint().equals(history.fingerprint())
                + " materials=" + sources.portions().stream().map(p -> p.properties().referenceMaterial().lithology() + ":" + p.properties().referenceMaterial().unitId()).distinct().toList());
        var actualTypes = new HashSet<>(sources.portions().stream().map(p -> p.properties().referenceMaterial().lithology()).toList());
        check(sources.historyFingerprint().equals(history.fingerprint()) && actualTypes.equals(Set.of(GeologicalMaterial.Lithology.MUDSTONE,
                GeologicalMaterial.Lithology.HORNFELS_PROXY, GeologicalMaterial.Lithology.GRANITIC_INTRUSIVE)),
                "actual selected host, contact and intrusive body all retained, no alternate source program");
        check(!sources.unresolvedBulkM3().isZero() && !sources.allSourcePropertiesResolved(), "interface error retained even at exact dyadic contact");
        for (var part : sources.portions()) {
            var box = part.properties().box(); var actual = history.sample((box.minX() + box.maxX()) / 2, (box.minY() + box.maxY()) / 2, (box.minZ() + box.maxZ()) / 2);
            check(actual.equals(part.properties().referenceMaterial()), "independent original full-history reference for every source part");
        }
        var measured = SparsePartitionedRockMeasure.measure(sources, 8192, WORK).requireComplete();
        check(measured.unresolvedBulkM3().equals(sources.unresolvedBulkM3()) && !measured.wholeCubeMassKnown()
                && !result.wholeHistoryMassClosureProved() && !result.nativeQuantizationPerformed() && !result.publicationAuthorized(), "no unresolved mass, global closure or native authority manufactured");
        check(column.sourcePartition(999, limits).reason().equals("UNSOURCED_DEPTH"), "no rock below sourced support");
        int surface = (int) Math.floor(column.conservativeMinimumBedrockY());
        check(column.sourcePartition(surface, limits).reason().equals("ROCK_ENVELOPE_UNRESOLVED"), "partial surface cube not promoted to whole-rock partition");
        check(column.sourcePartition(1100, new GeologicalSourcePartition.Limits(20, 4096, out.workConsumed())).requireComplete().sources().fingerprint().equals(sources.fingerprint()), "shared exact column/partition allowance");
        check(column.sourcePartition(1100, new GeologicalSourcePartition.Limits(20, 4096, out.workConsumed() - 1)).partition().isEmpty(), "late one-short result withheld");
        var checkpoints = new AtomicInteger(); PlanningCancellation.run(() -> { checkpoints.incrementAndGet(); return false; }, () -> column.sourcePartition(1100, limits));
        for (int at : new int[]{1, checkpoints.get() / 2, checkpoints.get() - 1}) {
            var count = new AtomicInteger();
            try { PlanningCancellation.run(() -> count.incrementAndGet() >= at, () -> column.sourcePartition(1100, limits)); throw new AssertionError("uncancelled"); }
            catch (PlanningCancellation.Cancelled expected) { checks++; }
        }
        check(column.sourcePartition(1100, limits).requireComplete().sources().fingerprint().equals(sources.fingerprint()), "cancelled selected query retries cleanly");
        var contactLimits = new GeologicalSourcePartition.ContactLimits(limits, 8192);
        var contactOut = column.contactSourcePartition(1100, contactLimits); var contact = contactOut.requireComplete();
        GeologicalContactSourcePartitionTest.audit(history, contact.sources());
        check(contact.wholeCubeRockOccupancyProved() && contact.queryFingerprint().equals(result.queryFingerprint())
                && contact.finalGeometryFingerprint().equals(result.finalGeometryFingerprint()), "new exact contact observer binds same selected source/geometry");
        var bodyVolume = ExactRational.sum(contact.sources().portions().stream()
                .filter(v -> v.properties().referenceMaterial().origin().equals(intrusion.rock().origin())).map(GeologicalSourcePartition.Portion::bulkM3).toList(), 4096, 8192, WORK).requireComplete();
        check(bodyVolume.equals(new ExactRational(java.math.BigInteger.ONE, java.math.BigInteger.valueOf(8))), "current selected folded source preserves FULL exact 0.125m intrusion volume");
        check(!contact.sources().unresolvedBulkM3().isZero() && !contact.sources().allSourcePropertiesResolved(), "actual thermal numerical strip not hidden by exact body clipping");
        check(column.contactSourcePartition(1100, new GeologicalSourcePartition.ContactLimits(
                new GeologicalSourcePartition.Limits(20, 4096, contactOut.workConsumed()), 8192)).requireComplete().sources().fingerprint().equals(contact.sources().fingerprint()), "exact selected contact allowance");
        check(column.contactSourcePartition(1100, new GeologicalSourcePartition.ContactLimits(
                new GeologicalSourcePartition.Limits(20, 4096, contactOut.workConsumed() - 1), 8192)).partition().isEmpty(), "one-short selected contact owns no prefix");
        check(column.contactSourcePartition(999, contactLimits).reason().equals("UNSOURCED_DEPTH")
                && column.contactSourcePartition(surface, contactLimits).reason().equals("ROCK_ENVELOPE_UNRESOLVED"), "contact clipping cannot bypass actual whole-rock occupancy support");
        var bean = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean(); long id = Thread.currentThread().threadId();
        long[] ns = new long[8], bytes = new long[8];
        for (int i = -4; i < 8; i++) {
            long startBytes = bean.getThreadAllocatedBytes(id), start = System.nanoTime();
            var value = column.sourcePartition(1100, limits).requireComplete();
            var mass = SparsePartitionedRockMeasure.measure(value.sources(), 8192, WORK).requireComplete();
            long elapsed = System.nanoTime() - start, allocated = bean.getThreadAllocatedBytes(id) - startBytes;
            check(mass.resolved().equals(measured.resolved()), "cost samples retain all source quantities");
            if (i >= 0) { ns[i] = elapsed; bytes[i] = allocated; }
        }
        System.out.println("CAUSAL_ROCK_SOURCE_PARTITION_COST ns=" + Arrays.toString(ns) + " thread_bytes=" + Arrays.toString(bytes)
                + " partition_work=" + out.workConsumed() + " pure_rock_cubes=1 upstream_planning=false native=false client=false retained_heap=UNMEASURED full_chunks_per_second=UNMEASURED");
        for (int i = -4; i < 8; i++) {
            long startBytes = bean.getThreadAllocatedBytes(id), start = System.nanoTime();
            var value = column.contactSourcePartition(1100, contactLimits).requireComplete();
            var mass = SparsePartitionedRockMeasure.measure(value.sources(), 8192, WORK).requireComplete();
            long elapsed = System.nanoTime() - start, allocated = bean.getThreadAllocatedBytes(id) - startBytes;
            check(mass.partition().fingerprint().equals(contact.sources().fingerprint()), "exact-contact cost retains full source observations");
            if (i >= 0) { ns[i] = elapsed; bytes[i] = allocated; }
        }
        System.out.println("CAUSAL_ROCK_CONTACT_PARTITION_COST ns=" + Arrays.toString(ns) + " thread_bytes=" + Arrays.toString(bytes)
                + " partition_work=" + contactOut.workConsumed() + " pure_rock_cubes=1 upstream_planning=false native=false client=false retained_heap=UNMEASURED"
                + " different_admission=true equivalent_speedup_claim=false full_chunks_per_second=UNMEASURED");
        System.out.println("CAUSAL_ROCK_SOURCE_PARTITION_OK checks=" + checks + " current_selected_owner=true thin_intrusion=true"
                + " unresolved_volume_retained=true exact_constitutive_totals=true world_dispatch=false native=false");
    }
    private static void check(boolean ok, String message) { checks++; if (!ok) throw new AssertionError(message); }
}
