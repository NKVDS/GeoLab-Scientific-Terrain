package com.geolab.worldgen.geology;

import com.geolab.worldgen.natural.SparsePartitionedRockMeasure;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public final class GeologicalSourcePartitionTest {
    private static long checks;
    private static final long WORK = 4_000_000;
    public static void main(String[] args) throws Exception {
        var base = GeologicalHistory.crossSection(17, 0, 0);
        var hidden = thinHistory(base, .2, .3, -1000, 1000, -100, 100, false);
        var p = compile(hidden);
        check(p.cube(0, 0, 0, WORK).reason() == GeologicalCubeMaterialQuery.Reason.SOURCE_BOUNDARY_UNRESOLVED, "old cube still refuses hidden dike");
        var shallow = split(p, 0, 0, 0, 8);
        var result = GeologicalSourcePartition.partition(p, 0, 0, 0, limits(20));
        var deep = result.requireComplete();
        audit(hidden, deep);
        check(value(deep.unresolvedBulkM3()) > 0 && value(deep.unresolvedBulkM3()) < value(shallow.unresolvedBulkM3()), "boundary remainder is positive, explicit and shrinks");
        double dike = deep.portions().stream().filter(v -> v.properties().referenceMaterial().origin().equals(hidden.intrusions().getFirst().rock().origin()))
                .mapToDouble(v -> value(v.bulkM3())).sum();
        check(dike > .099 && dike < .1 && dike + value(deep.unresolvedBulkM3()) >= .1, "positive unsampled thin source enclosed, not centre fallback");
        check(deep.portions().stream().map(v -> v.properties().referenceMaterial().lithology()).distinct().count() == 2, "both body and country sources retained");
        check(GeologicalSourcePartition.partition(p, 0, 0, 0, new GeologicalSourcePartition.Limits(20, 4096, result.workConsumed())).requireComplete().fingerprint().equals(deep.fingerprint()), "exact partition allowance");
        check(GeologicalSourcePartition.partition(p, 0, 0, 0, new GeologicalSourcePartition.Limits(20, 4096, result.workConsumed() - 1)).partition().isEmpty(), "late exhausted budget exposes no prefix");
        check(GeologicalSourcePartition.partition(p, 0, 0, 0, new GeologicalSourcePartition.Limits(20, 1, WORK)).reason().equals("LEAF_LIMIT"), "leaf cap refuses complete result");
        check(split(p, 0, 0, 0, 0).portions().isEmpty(), "zero refinement keeps all unresolved");
        var uniform = split(p, 4, 0, 0, 20); audit(hidden, uniform);
        check(uniform.allSourcePropertiesResolved() && uniform.portions().size() == 1, "homogeneous whole box needs no subdivision");
        var exact = SparsePartitionedRockMeasure.measure(uniform, 8192, WORK).requireComplete();
        var old = com.geolab.worldgen.natural.SparseHomogeneousRockMeasure.measure(p.cube(4, 0, 0, WORK).requireComplete(),
                uniform.resolvedBulkM3(), 8192, WORK).requireComplete();
        check(exact.resolved().equals(old) && exact.wholeCubeMassKnown(), "old exact homogeneous constitutive result parity");
        check(SparsePartitionedRockMeasure.measure(deep, 64, WORK).reason().equals("RATIONAL_BITS_EXHAUSTED"), "limited rational precision cannot drop a small source mass");
        var subdepth = thinHistory(base, .2, .2 + Math.scalb(1d, -30), -1000, 1000, -100, 100, false);
        var subdepthPartition = split(compile(subdepth), 0, 0, 0, 20); audit(subdepth, subdepthPartition);
        check(!subdepthPartition.allSourcePropertiesResolved() && value(subdepthPartition.unresolvedBulkM3()) >= Math.scalb(1d, -30),
                "body below subdivision resolution remains in positive unresolved volume, never disappears");
        var unknown = split(p, 0, -999999, 0, 20);
        check(unknown.portions().isEmpty() && !unknown.allSourcePropertiesResolved() && value(unknown.unresolvedBulkM3()) == 1, "unknown deep source never replaced by rock");
        boundaryFixtures(base);
        cancellation(() -> GeologicalSourcePartition.partition(p, 0, 0, 0, limits(20)));
        cancellation(() -> SparsePartitionedRockMeasure.measure(deep, 8192, WORK));
        check(GeologicalSourcePartition.partition(p, 0, 0, 0, limits(20)).requireComplete().fingerprint().equals(deep.fingerprint()), "clean cancelled retry");
        try (var pool = Executors.newFixedThreadPool(2)) {
            for (var future : pool.invokeAll(List.<java.util.concurrent.Callable<String>>of(
                    () -> split(p, 0, 0, 0, 20).fingerprint(), () -> split(p, 0, 0, 0, 20).fingerprint())))
                check(future.get().equals(deep.fingerprint()), "concurrent isolated deterministic partitions");
        }
        rejects(UnsupportedOperationException.class, () -> deep.portions().clear());
        rejects(UnsupportedOperationException.class, () -> deep.unresolved().clear());
        rejects(IllegalArgumentException.class, () -> new GeologicalSourcePartition.Limits(25, 10, WORK));
        rejects(IllegalArgumentException.class, () -> GeologicalSourcePartition.partition(p, Integer.MAX_VALUE, 0, 0, limits(20)));
        System.out.println("GEOLOGICAL_SOURCE_PARTITION_OK checks=" + checks + " thin_source_bulk=" + dike
                + " unresolved_bulk=" + value(deep.unresolvedBulkM3()) + " exact_balance=true sampled_admission=false native=false full_chunks_per_second=UNMEASURED");
    }
    private static void boundaryFixtures(GeologicalHistory base) {
        for (boolean folded : new boolean[]{false, true}) {
            var h = thinHistory(base, .125, .25, -1000, 1000, -100, 100, folded);
            audit(h, split(compile(h), 0, 0, 0, 14));
        }
        var old = base.intrusions().getFirst();
        var thermal = new GeologicalHistory(base.parent(), base.layers(), List.of(old), base.paleoSurfaceY());
        int front = (int) Math.floor(old.body().maxX() + old.contactReach());
        var tp = compile(thermal);
        int centreZ = (int) ((old.body().minZ() + old.body().maxZ()) / 2);
        check(!thermal.sample(front, -8999.5, centreZ + .5).alteration().equals(thermal.sample(front + 1d, -8999.5, centreZ + .5).alteration()),
                "thermal fixture actually crosses a surviving interior contact");
        var contact = split(tp, front, -9000, centreZ, 16); audit(thermal, contact);
        check(contact.portions().stream().map(v -> v.properties().referenceMaterial().alteration()).distinct().count() > 1, "metamorphic contact identities not merged by origin");
        // Original layer contacts are integer aligned: a closed box touches
        // the next layer, so its strictly positive boundary leaf remains.
        var layers = new GeologicalHistory(base.parent(), base.layers(), List.of(), base.paleoSurfaceY());
        int boundary = (int) base.layers().getFirst().topY();
        var lp = split(compile(layers), 0, boundary - 1, 0, 14); audit(layers, lp);
        check(value(lp.resolvedBulkM3()) > .99 && !lp.allSourcePropertiesResolved(), "shared geological face is not sampled away");
        var frame = new GeologicalFrame(List.of(new GeologicalFrame.Fold("local-source-fold", 20, 2, 64, .7)));
        var fold = new GeologicalHistory(base.parent(), base.layers(), List.of(), base.paleoSurfaceY(), frame, List.of(), List.of());
        var fp = compile(fold);
        var deep = split(fp, 0, boundary, 0, 14); audit(fold, deep);
        var shallow = split(fp, 0, boundary, 0, 5);
        check(value(deep.resolvedBulkM3()) > value(shallow.resolvedBulkM3()), "local fold envelopes converge instead of global-amplitude rejection");
        // Extreme supported coordinates retain exact dyadic endpoints.
        audit(layers, split(compile(layers), 29999999, boundary - 1, -30000000, 24));
    }
    public static GeologicalHistory thinHistory(GeologicalHistory base, double minX, double maxX, double minY, double maxY,
                                                double minZ, double maxZ, boolean folded) {
        var old = base.intrusions().getFirst(); var body = new GeologicalHistory.Box(minX, maxX, minY, maxY, minZ, maxZ);
        double h = (maxX - minX) / 2, face = (maxY - minY) * (maxZ - minZ);
        var thin = new GeologicalHistory.Intrusion(old.id(), body,
                new GeologicalHistory.MagmaSupply(old.supply().id(), body.volume() * 2650 * 1.1, 2400, .71),
                new GeologicalHistory.Accommodation(-h, h, h * face, h * face, "partition-thin-opening"),
                new GeologicalHistory.Cooling(950, 150, 1e-6, 3.15576e13, 2000, "finite-sensible-heat-equal-diffusivity-slab-v1"),
                old.emplacementOrder(), old.coolingOrder(), old.rock());
        return new GeologicalHistory(base.parent(), base.layers(), List.of(thin), base.paleoSurfaceY(),
                folded ? new GeologicalFrame(List.of(new GeologicalFrame.Fold("partition-fold", 20, 2, 64, .7))) : GeologicalFrame.unchanged(), List.of(), List.of());
    }
    private static GeologicalCubeMaterialQuery.Program compile(GeologicalHistory history) {
        return GeologicalCubeMaterialQuery.compile(GeologicalMaterialQueryProgram.compile(history, WORK).requireComplete(), WORK).requireComplete();
    }
    private static GeologicalSourcePartition.Limits limits(int depth) { return new GeologicalSourcePartition.Limits(depth, 10000, WORK); }
    private static GeologicalSourcePartition.Partition split(GeologicalCubeMaterialQuery.Program p, int x, int y, int z, int depth) {
        return GeologicalSourcePartition.partition(p, x, y, z, limits(depth)).requireComplete();
    }
    private static void audit(GeologicalHistory h, GeologicalSourcePartition.Partition p) {
        BigDecimal bulk = BigDecimal.ZERO;
        for (var part : p.portions()) {
            var b = part.properties().box(); bulk = bulk.add(decimal(part.bulkM3()));
            var volume = new BigDecimal(b.maxX() - b.minX()).multiply(new BigDecimal(b.maxY() - b.minY())).multiply(new BigDecimal(b.maxZ() - b.minZ()));
            check(decimal(part.bulkM3()).compareTo(volume) == 0, "independent exact binary box-volume oracle");
            for (double fx : new double[]{0, .5, 1}) for (double fy : new double[]{0, .5, 1}) for (double fz : new double[]{0, .5, 1}) {
                var sample = h.sample(b.minX() + fx * (b.maxX() - b.minX()), b.minY() + fy * (b.maxY() - b.minY()), b.minZ() + fz * (b.maxZ() - b.minZ()));
                var reference = part.properties().referenceMaterial();
                check(reference.unitId().equals(sample.unitId()) && reference.origin().equals(sample.origin()) && reference.lithology() == sample.lithology()
                        && reference.properties().equals(sample.properties()) && reference.alteration().equals(sample.alteration()), "independent full-history closed-box oracle");
            }
        }
        check(bulk.compareTo(decimal(p.resolvedBulkM3())) == 0, "resolved leaves sum exactly");
        for (var u : p.unresolved()) {
            bulk = bulk.add(decimal(u.bulkM3())); var b = u.box();
            var v = new BigDecimal(b.maxX() - b.minX()).multiply(new BigDecimal(b.maxY() - b.minY())).multiply(new BigDecimal(b.maxZ() - b.minZ()));
            check(v.compareTo(decimal(u.bulkM3())) == 0, "unresolved volume has independent exact box geometry");
        }
        var boxes = new java.util.ArrayList<GeologicalHistory.Box>();
        for (var v : p.portions()) boxes.add(v.properties().box());
        for (var v : p.unresolved()) boxes.add(v.box());
        for (int i = 0; i < boxes.size(); i++) {
            var a = boxes.get(i);
            check(a.minX() >= p.x() && a.maxX() <= p.x() + 1d && a.minY() >= p.y() && a.maxY() <= p.y() + 1d
                    && a.minZ() >= p.z() && a.maxZ() <= p.z() + 1d, "every leaf lies in the exact requested cube");
            for (int j = 0; j < i; j++) {
                var b = boxes.get(j);
                check(!(Math.max(a.minX(), b.minX()) < Math.min(a.maxX(), b.maxX())
                        && Math.max(a.minY(), b.minY()) < Math.min(a.maxY(), b.maxY())
                        && Math.max(a.minZ(), b.minZ()) < Math.min(a.maxZ(), b.maxZ())), "no positive-volume leaf overlap");
            }
        }
        check(bulk.compareTo(BigDecimal.ONE) == 0 && decimal(p.resolvedBulkM3()).add(decimal(p.unresolvedBulkM3())).compareTo(BigDecimal.ONE) == 0, "all unproved volume explicitly conserves one cubic metre");
        var out = SparsePartitionedRockMeasure.measure(p, 8192, WORK); var m = out.requireComplete();
        BigDecimal solid = BigDecimal.ZERO, pore = BigDecimal.ZERO, mass = BigDecimal.ZERO;
        for (var v : m.portions()) {
            var props = v.source().properties().referenceMaterial().properties();
            var b = decimal(v.source().bulkM3()); var s = b.multiply(BigDecimal.ONE.subtract(new BigDecimal(props.porosity())));
            var pr = b.multiply(new BigDecimal(props.porosity())); var kg = s.multiply(new BigDecimal(props.grainDensityKgM3()));
            check(decimal(v.measure().solidM3()).compareTo(s) == 0 && decimal(v.measure().poreM3()).compareTo(pr) == 0 && decimal(v.measure().massKg()).compareTo(kg) == 0, "independent exact per-source density/porosity oracle");
            solid = solid.add(s); pore = pore.add(pr); mass = mass.add(kg);
        }
        check(decimal(m.resolved().solidM3()).compareTo(solid) == 0 && decimal(m.resolved().poreM3()).compareTo(pore) == 0
                && decimal(m.resolved().massKg()).compareTo(mass) == 0, "exact resolved constitutive totals, no unresolved source credit");
        check(SparsePartitionedRockMeasure.measure(p, 8192, out.workConsumed()).requireComplete().resolved().equals(m.resolved()), "exact constitutive allowance");
        check(SparsePartitionedRockMeasure.measure(p, 8192, out.workConsumed() - 1).measure().isEmpty(), "late constitutive exhaustion withholds all totals");
        check(!p.occupancyProved() && !p.globalStockSpent() && !p.nativeQuantizationPerformed() && !p.publicationAuthorized()
                && !m.occupancyProved() && !m.globalStockSpent() && !m.nativeQuantizationPerformed() && !m.publicationAuthorized(), "no imported source/global/native authority");
    }
    private static BigDecimal decimal(com.geolab.worldgen.natural.ExactRational q) { return new BigDecimal(q.numerator()).divide(new BigDecimal(q.denominator())); }
    private static double value(com.geolab.worldgen.natural.ExactRational q) { return q.numerator().doubleValue() / q.denominator().doubleValue(); }
    private static void cancellation(java.util.function.Supplier<?> action) {
        var sites = new AtomicInteger(); PlanningCancellation.run(() -> { sites.incrementAndGet(); return false; }, action);
        for (int at : new int[]{1, Math.max(2, sites.get() / 2), sites.get() - 1}) {
            var count = new AtomicInteger(); rejects(PlanningCancellation.Cancelled.class,
                    () -> PlanningCancellation.run(() -> count.incrementAndGet() >= at, action));
        }
    }
    private static void check(boolean ok, String message) { checks++; if (!ok) throw new AssertionError(message); }
    private static void rejects(Class<? extends Throwable> type, Runnable action) {
        try { action.run(); } catch (Throwable error) { check(type.isInstance(error), "expected " + type + ", got " + error); return; }
        throw new AssertionError("Expected " + type);
    }
}
