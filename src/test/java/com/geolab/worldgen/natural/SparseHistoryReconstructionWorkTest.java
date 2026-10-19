package com.geolab.worldgen.natural;

import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.LongConsumer;

/** Structural work bounds and exact physical parity; not a throughput benchmark. */
public final class SparseHistoryReconstructionWorkTest {
    private static long checks;
    private static final class Exhausted extends RuntimeException {}
    private static final class Meter implements LongConsumer {
        private final long limit;
        private long used;
        Meter(long limit) { this.limit = limit; }
        @Override public void accept(long amount) {
            check(amount >= 0, "nonnegative structural charge");
            if (amount > limit - used) throw new Exhausted();
            used += amount;
        }
    }

    public static void main(String[] args) throws Exception {
        for (int cells : new int[]{4, 18, 32}) {
            var fixture = SparseHistorySpatialIndexTest.fixture(cells, -256, -256, 16);
            var meter = new Meter(Long.MAX_VALUE);
            var frozen = freeze(fixture, fixture.triangles(), meter);
            same(fixture.frozen(), frozen);
            var shuffled = new ArrayList<>(fixture.triangles());
            Collections.shuffle(shuffled, new Random(29));
            var repeat = new Meter(Long.MAX_VALUE);
            same(frozen, freeze(fixture, shuffled, repeat));
            check(meter.used == repeat.used, "triangle permutation cannot change structural charge");
            var exact = new Meter(meter.used);
            same(frozen, freeze(fixture, fixture.triangles(), exact));
            check(exact.used == meter.used, "exact allowance completes");
            for (long allowance : new long[]{0, 1, meter.used / 2, meter.used - 1}) {
                var tight = new Meter(allowance);
                rejects(Exhausted.class, () -> freeze(fixture, fixture.triangles(), tight));
                check(tight.used <= allowance, "no overdraw or partial frozen return");
            }
            for (long cancelAt : new long[]{1, meter.used / 2, meter.used - 1}) {
                var interrupted = new Meter(Long.MAX_VALUE);
                rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(
                        () -> interrupted.used >= cancelAt, () -> freeze(fixture, fixture.triangles(), interrupted)));
                check(interrupted.used <= meter.used, "cancelled preparation cannot overdraw");
                if (cancelAt <= meter.used / 2) check(interrupted.used < meter.used, "early cancellation interrupts preparation");
            }
            same(frozen, freeze(fixture, fixture.triangles(), new Meter(Long.MAX_VALUE)));
            noCallbacks(frozen, Collections.newSetFromMap(new IdentityHashMap<>()));
            long triangles = fixture.triangles().size();
            long previous = triangles * (triangles - 1) / 2 + triangles * 32 + fixture.mesh().nodes().size() * 16L;
            if (cells == 32) check(meter.used < previous, "large sparse support avoids all-pair reservation");
            System.out.println("RECONSTRUCTION_WORK cells=" + cells + " triangles=" + triangles
                    + " actual_structural=" + meter.used + " previous_reservation=" + previous);
            invalidGeometry(fixture);
        }
        geologicalParent();
        System.out.println("SPARSE_HISTORY_RECONSTRUCTION_WORK_OK checks=" + checks + " gameplay=false");
    }

    private static SparseHistoryReconstruction.Frozen freeze(SparseHistorySpatialIndexTest.Fixture f,
            List<SparseHistoryReconstruction.Triangle> triangles, LongConsumer meter) {
        return SparseHistoryReconstruction.freezeBudgeted(f.mesh(), f.plan(), f.result(), triangles, meter);
    }
    private static void same(SparseHistoryReconstruction.Frozen a, SparseHistoryReconstruction.Frozen b) {
        check(a.fingerprint().equals(b.fingerprint()), "exact frozen identity");
        check(a.initial().fingerprint().equals(b.initial().fingerprint()), "exact initial identity");
        check(a.finalField().fingerprint().equals(b.finalField().fingerprint()), "exact final identity");
        check(a.materialLedger().equals(b.materialLedger()) && a.waterLedger().equals(b.waterLedger()), "identical physical ledgers");
        for (int z = -260; z < 260; z += 7) for (int x = -260; x < 260; x += 11) {
            check(a.initial().sampleIfSupported(x + .125, z + .25).equals(b.initial().sampleIfSupported(x + .125, z + .25)), "initial raw-value parity");
            check(a.finalField().sampleIfSupported(x + .125, z + .25).equals(b.finalField().sampleIfSupported(x + .125, z + .25)), "final raw-value parity");
        }
        check(a.finalField().sampleNative(-258, -258, 24, 24).fingerprint().equals(
                b.finalField().sampleNative(-258, -258, 24, 24).fingerprint()), "identical native mask and samples");
    }
    private static void invalidGeometry(SparseHistorySpatialIndexTest.Fixture f) {
        var triangles = new ArrayList<>(f.triangles());
        var t = triangles.getFirst();
        triangles.set(0, new SparseHistoryReconstruction.Triangle(t.id(), t.a(), t.c(), t.b()));
        rejects(IllegalArgumentException.class, () -> freeze(f, triangles, new Meter(Long.MAX_VALUE)));
        triangles.set(0, t);
        triangles.add(new SparseHistoryReconstruction.Triangle("extra-overlap", t.a(), t.b(), t.c()));
        rejects(IllegalArgumentException.class, () -> freeze(f, triangles, new Meter(Long.MAX_VALUE)));
        var hole = f.triangles().stream().filter(value -> !value.id().startsWith("t/1/1/")).toList();
        rejects(IllegalArgumentException.class, () -> freeze(f, hole, new Meter(Long.MAX_VALUE)));
        var disconnected = f.triangles().stream().filter(value -> !value.id().startsWith("t/1/")).toList();
        rejects(IllegalArgumentException.class, () -> freeze(f, disconnected, new Meter(Long.MAX_VALUE)));
        var nodes = new ArrayList<>(f.mesh().nodes());
        var n = nodes.getFirst();
        nodes.set(0, new SparseLandscapeEvolution.Node(n.id(), n.xMetres(), n.zMetres(), n.areaSquareMetres() * 1.1,
                n.bedrockYMetres(), n.sedimentBulkThicknessMetres(), n.porosity(), n.rainfallMetresPerYear(), n.runoffFraction(), n.parameters()));
        invalidMesh(f, nodes, f.mesh().edges());
        var edges = new ArrayList<>(f.mesh().edges());
        var e = edges.getFirst();
        edges.set(0, new SparseLandscapeEvolution.Edge(e.id(), e.a(), e.b(), e.distanceMetres(), e.faceWidthMetres() * 1.1));
        invalidMesh(f, f.mesh().nodes(), edges);
    }
    private static void invalidMesh(SparseHistorySpatialIndexTest.Fixture f, List<SparseLandscapeEvolution.Node> nodes,
            List<SparseLandscapeEvolution.Edge> edges) {
        var original = f.mesh();
        var mesh = new SparseLandscapeEvolution.Mesh(original.context(), nodes, edges, original.boundaryNodeIds(), original.ports(),
                original.disjointAreaEvidence(), original.completeExteriorSupport(), original.completeBoundaryEvidence());
        var result = SparseLandscapeEvolution.evolve(mesh, f.plan());
        check(result.status() == SparseLandscapeEvolution.Status.COMPLETE, "invalid reconstruction fixture has executed history");
        rejects(IllegalArgumentException.class, () -> SparseHistoryReconstruction.freezeBudgeted(
                mesh, f.plan(), result, f.triangles(), new Meter(Long.MAX_VALUE)));
    }

    private static void geologicalParent() {
        var rock = new GeologicalMaterial("lab-granite", GeologicalMaterial.Lithology.GRANITIC_INTRUSIVE,
                "prescribed laboratory prism", new GeologicalMaterial.Properties(2650, .02, 1e-9, .9, .1, "fixture"),
                new GeologicalMaterial.Structure(0, 1, 0, false, 0, "fixture"), "fresh");
        var source = new NaturalSparseParentPlan.GeologicalSource() {
            public String fingerprint() { return "metered-prism-fixture-v1"; }
            public String hostFingerprint() { return "metered-prism-host"; }
            public NaturalSparseParentPlan.NodeData node(NaturalSparseParentPlan.NodeKey key, LongConsumer work) {
                work.accept(1);
                return new NaturalSparseParentPlan.NodeData(100 + .01 * key.xMetres(16), 0, .3, 1, .5,
                        new SparseLandscapeEvolution.Parameters(0, 0, 0, 0));
            }
            public SparseRockModel.Profile rockProfile(SparseLandscapeEvolution.Node node, int maximum, LongConsumer work) {
                work.accept(1);
                return new SparseRockModel.Profile(node.id(), List.of(new SparseRockModel.Segment(-100, 500, rock)));
            }
            public NaturalSparseParentPlan.BoundaryWitness boundary(NaturalSparseParentPlan.BoundaryQuery q) {
                return NaturalSparseParentPlan.BoundaryWitness.divide(q, "Prescribed closed laboratory walls, not natural divide evidence");
            }
        };
        var identity = new NaturalSparseParentPlan.Identity(41, NaturalMetrePlanSource.MODEL_ID,
                "metered-prism-recipe", source.hostFingerprint(), 1);
        var windows = List.of(new NaturalSparseParentPlan.Window("observation", new StagedMetrePatch.Bounds(0, 0, 480, 480)));
        var plan = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("rain", .01, 1,
                Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION))),
                new SparseLandscapeEvolution.Limits(10000, 20000, 16, 20_000_000, 1, 1e-8, .2, 1e-8));
        var ample = NaturalSparseParentPlan.compileGeological(identity, windows, source, plan,
                new NaturalSparseParentPlan.Limits(16, 10000, 20_000_000, 0), 10000);
        check(ample.status() == NaturalSparseParentPlan.Status.COMPLETE, "large geological parent: " + ample.detail());
        long t = ample.triangles().size();
        long oldReserve = t * (t - 1) / 2 + t * 32 + ample.mesh().nodes().size() * 16L;
        check(ample.workConsumed() < oldReserve, "whole actual compilation fits below old freeze reservation alone");
        // A budget change may salt execution identity, but cannot alter accepted physical values.
        long budget = Math.min(oldReserve - 1, 2 * ample.workConsumed());
        var tight = NaturalSparseParentPlan.compileGeological(identity, windows, source, plan,
                new NaturalSparseParentPlan.Limits(16, 10000, budget, 0), 10000);
        check(tight.status() == NaturalSparseParentPlan.Status.COMPLETE, "bounded larger parent completes: " + tight.detail());
        check(tight.evolution().nodes().equals(ample.evolution().nodes()), "same physical evolution under sufficient budget");
        check(tight.reconstruction().materialLedger().equals(ample.reconstruction().materialLedger()), "same material ledger");
        for (int z = 0; z < 480; z += 13) for (int x = 0; x < 480; x += 17)
            check(tight.column(x, z).equals(ample.column(x, z)), "budget does not change physical columns");
        var shortByOne = NaturalSparseParentPlan.compileGeological(identity, windows, source, plan,
                new NaturalSparseParentPlan.Limits(16, 10000, ample.workConsumed() - 1, 0), 10000);
        check(shortByOne.status() == NaturalSparseParentPlan.Status.UNKNOWN
                && shortByOne.reason() == NaturalSparseParentPlan.UnknownReason.WORK_EXHAUSTED
                && shortByOne.reconstruction() == null, "late reconstruction exhaustion has no publication");
        System.out.println("GEOLOGICAL_PARENT_WORK nodes=" + ample.mesh().nodes().size() + " triangles=" + t
                + " combined_actual=" + ample.workConsumed() + " bounded_allowance=" + budget + " old_freeze_reservation=" + oldReserve);
    }
    private static void noCallbacks(Object value, Set<Object> seen) throws Exception {
        if (value == null || !seen.add(value)) return;
        check(!(value instanceof LongConsumer) && !(value instanceof java.util.function.BooleanSupplier), "no retained meter/cancellation callback");
        if (value instanceof Map<?, ?> map) for (var e : map.entrySet()) { noCallbacks(e.getKey(), seen); noCallbacks(e.getValue(), seen); }
        else if (value instanceof Iterable<?> values) for (Object item : values) noCallbacks(item, seen);
        else if (value instanceof Object[] values) for (Object item : values) noCallbacks(item, seen);
        else if (value.getClass().getName().startsWith("com.geolab.")) for (var field : value.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers())) continue;
            field.setAccessible(true); noCallbacks(field.get(value), seen);
        }
    }
    private static void rejects(Class<? extends RuntimeException> type, Runnable action) {
        try { action.run(); } catch (RuntimeException failure) { check(type.isInstance(failure), "wrong failure: " + failure); return; }
        throw new AssertionError("Expected " + type.getSimpleName());
    }
    private static void check(boolean ok, String message) { checks++; if (!ok) throw new AssertionError(message); }
}
