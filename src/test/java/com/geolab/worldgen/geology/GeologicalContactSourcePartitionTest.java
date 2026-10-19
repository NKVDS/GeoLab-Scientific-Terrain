package com.geolab.worldgen.geology;

import com.geolab.worldgen.natural.ExactRational;
import com.geolab.worldgen.natural.SparsePartitionedRockMeasure;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Independent exact endpoint-volume and original full-history material oracle.
 * Half-open source facts are never asserted on excluded high faces. */
public final class GeologicalContactSourcePartitionTest {
    private static final long WORK = 8_000_000;
    private static long checks;
    public static void main(String[] args) throws Exception {
        var base = GeologicalHistory.crossSection(17, 0, 0);
        for (boolean folded : new boolean[]{false, true}) for (double high : new double[]{.3, .2 + Math.scalb(1d, -30), Math.nextUp(.2)}) {
            var history = GeologicalSourcePartitionTest.thinHistory(base, .2, high, -1000, 1000, -100, 100, folded);
            var p = compile(history); var limits = limits(2, 3, WORK);
            var out = GeologicalSourcePartition.partitionContacts(p, 0, 0, 0, limits); var result = out.requireComplete();
            audit(history, result);
            check(result.allSourcePropertiesResolved() && result.portions().size() == 3 && result.unresolvedBulkM3().isZero(), "two exact declared planes close every source volume in three leaves");
            var body = result.portions().stream().filter(v -> v.properties().referenceMaterial().origin().equals(history.intrusions().getFirst().rock().origin())).findFirst().orElseThrow();
            var expected = new BigDecimal(high).subtract(new BigDecimal(.2));
            check(decimal(body.bulkM3()).compareTo(expected) == 0, "exact non-dyadic and adjacent-double thin body retained in full, not rounded length");
            var closed = GeologicalSourcePartition.partition(p, 0, 0, 0, new GeologicalSourcePartition.Limits(20, 4096, WORK)).requireComplete();
            check(!closed.allSourcePropertiesResolved() && !closed.fingerprint().equals(result.fingerprint()), "old closed observer remains conservative with distinct query identity");
            check(GeologicalSourcePartition.partitionContacts(p, 0, 0, 0, limits(2, 3, out.workConsumed())).requireComplete().fingerprint().equals(result.fingerprint()), "exact total work includes rational volume, reconciliation and ownership");
            check(GeologicalSourcePartition.partitionContacts(p, 0, 0, 0, limits(2, 3, out.workConsumed() - 1)).partition().isEmpty(), "late exhausted exact contact result exposes no prefix");
            check(GeologicalSourcePartition.partitionContacts(p, 0, 0, 0, limits(2, 2, WORK)).reason().equals("LEAF_LIMIT"), "actual three-leaf budget enforced");
            check(!GeologicalSourcePartition.partitionContacts(p, 0, 0, 0, limits(1, 3, WORK)).requireComplete().allSourcePropertiesResolved(), "insufficient depth retains positive unresolved body, no forced approval");
            var geometry = body.properties().box();
            check(p.region(geometry, WORK).properties().isEmpty() && p.halfOpenRegion(geometry, WORK).properties().isPresent(), "half-open result cannot masquerade as closed face proof");
            check(!history.sample(geometry.maxX(), .5, .5).origin().equals(body.properties().referenceMaterial().origin()), "excluded body high face really has different material");
        }
        var layers = new GeologicalHistory(base.parent(), base.layers(), List.of(), base.paleoSurfaceY());
        int top = (int) base.layers().getFirst().topY();
        var flat = GeologicalSourcePartition.partitionContacts(compile(layers), 0, top - 1, 0, limits(0, 1, WORK)).requireComplete();
        audit(layers, flat);
        check(flat.allSourcePropertiesResolved() && flat.portions().size() == 1, "integer top belongs to next half-open cube, no artificial positive-volume boundary strip");
        audit(layers, GeologicalSourcePartition.partitionContacts(compile(layers), 29999999, top - 1, -30000000, limits(0, 1, WORK)).requireComplete());
        var unknown = GeologicalSourcePartition.partitionContacts(compile(layers), 0, -999999, 0, limits(2, 3, WORK)).requireComplete();
        check(unknown.portions().isEmpty() && !unknown.allSourcePropertiesResolved()
                && unknown.unresolvedBulkM3().equals(new ExactRational(BigInteger.ONE, BigInteger.ONE)), "no generic source below inherited support");
        var folded = new GeologicalHistory(base.parent(), base.layers(), List.of(), base.paleoSurfaceY(),
                new GeologicalFrame(List.of(new GeologicalFrame.Fold("contact-partition-fold", 20, 2, 64, .7))), List.of(), List.of());
        var fp = compile(folded);
        var curve = GeologicalSourcePartition.partitionContacts(fp, 0, top, 0, limits(12, 10000, WORK)).requireComplete(); audit(folded, curve);
        check(!curve.unresolvedBulkM3().isZero(), "curved/transformed numerical boundary NOT erased by half-open proof");
        thermalAndOrdered(base);
        arithmetic();
        var h = GeologicalSourcePartitionTest.thinHistory(base, .2, .3, -1000, 1000, -100, 100, true); var p = compile(h);
        var expected = GeologicalSourcePartition.partitionContacts(p, 0, 0, 0, limits(2, 3, WORK)).requireComplete();
        cancel(() -> GeologicalSourcePartition.partitionContacts(p, 0, 0, 0, limits(2, 3, WORK)));
        cancel(() -> SparsePartitionedRockMeasure.measure(expected, 8192, WORK));
        check(GeologicalSourcePartition.partitionContacts(p, 0, 0, 0, limits(2, 3, WORK)).requireComplete().fingerprint().equals(expected.fingerprint()), "cancel/retry deterministic");
        try (var pool = Executors.newFixedThreadPool(2)) {
            for (var value : pool.invokeAll(List.<java.util.concurrent.Callable<String>>of(
                    () -> GeologicalSourcePartition.partitionContacts(p, 0, 0, 0, limits(2, 3, WORK)).requireComplete().fingerprint(),
                    () -> GeologicalSourcePartition.partitionContacts(p, 0, 0, 0, limits(2, 3, WORK)).requireComplete().fingerprint())))
                check(value.get().equals(expected.fingerprint()), "concurrent exact source partitions isolated");
        }
        rejects(UnsupportedOperationException.class, () -> expected.portions().clear());
        System.out.println("GEOLOGICAL_CONTACT_SOURCE_PARTITION_OK checks=" + checks
                + " direct_declared_planes_exact=true adjacent_double_body_retained=true rational_endpoint_volumes=true curved_thermal_remainder_retained=true"
                + " closed_observer_unchanged=true native=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void thermalAndOrdered(GeologicalHistory base) {
        var template = base.intrusions().getFirst();
        var first = dike(template, "contact-source-older", .1, .7, 10);
        var second = dike(template, "contact-source-younger", .4, .6, 12);
        var history = new GeologicalHistory(base.parent(), base.layers(), List.of(first, second), base.paleoSurfaceY());
        var result = GeologicalSourcePartition.partitionContacts(compile(history), 0, -10000, 0, limits(18, 10000, WORK)).requireComplete();
        audit(history, result);
        check(result.portions().stream().anyMatch(v -> v.properties().referenceMaterial().origin().equals(first.rock().origin()))
                && result.portions().stream().anyMatch(v -> v.properties().referenceMaterial().origin().equals(second.rock().origin())), "surviving old body and younger overprint retained with ordered accommodation");
        var thermal = new GeologicalHistory(base.parent(), base.layers(), List.of(first), base.paleoSurfaceY());
        int front = (int) Math.floor(first.body().maxX() + first.contactReach());
        var contact = GeologicalSourcePartition.partitionContacts(compile(thermal), front, -10000, 0, limits(18, 10000, WORK)).requireComplete();
        audit(thermal, contact);
        check(!contact.allSourcePropertiesResolved() && contact.portions().stream().map(v -> v.properties().referenceMaterial().alteration()).distinct().count() > 1,
                "finite thermal front has both material identities AND positive numerical remainder");
    }
    private static GeologicalHistory.Intrusion dike(GeologicalHistory.Intrusion t, String id, double min, double max, int order) {
        var b = new GeologicalHistory.Box(min, max, -11000, -9000, -100, 100); double half = (max - min) / 2, face = 2000 * 200;
        var r = t.rock(); var rock = new GeologicalMaterial(id, r.lithology(), id + "/emplaced-and-cooled", r.properties(), r.structure(), r.alteration());
        return new GeologicalHistory.Intrusion(id, b, new GeologicalHistory.MagmaSupply(id + "/supply", b.volume() * 2650 * 1.1, 2400, .71),
                new GeologicalHistory.Accommodation(-half, half, half * face, half * face, "contact-test-opening"), t.cooling(), order, order + 1, rock);
    }
    private static void arithmetic() {
        double min = .2, max = Math.nextUp(.2);
        var exact = ExactRational.boxVolume(min, max, -.1, .3, .2, .7, 8192, WORK);
        var oracle = new BigDecimal(max).subtract(new BigDecimal(min)).multiply(new BigDecimal(.3).subtract(new BigDecimal(-.1)))
                .multiply(new BigDecimal(.7).subtract(new BigDecimal(.2)));
        check(decimal(exact.requireComplete()).compareTo(oracle) == 0, "arbitrary exact binary box volume oracle");
        check(ExactRational.boxVolume(min, max, -.1, .3, .2, .7, 8192, exact.workConsumed()).requireComplete().equals(exact.requireComplete()), "exact box work");
        check(ExactRational.boxVolume(min, max, -.1, .3, .2, .7, 8192, exact.workConsumed() - 1).value().isEmpty(), "late box work refusal");
        var tiny = ExactRational.boxVolume(0, Double.MIN_VALUE, 0, 1, 0, 1, 8192, WORK).requireComplete();
        check(tiny.numerator().equals(BigInteger.ONE) && tiny.denominator().equals(BigInteger.ONE.shiftLeft(1074)), "positive subnormal exact geometry retained");
        check(ExactRational.boxVolume(0, Double.MIN_VALUE, 0, 1, 0, 1, 64, WORK).reason().equals("RATIONAL_BITS_EXHAUSTED"), "no underflow-to-zero on bit refusal");
        var sum = ExactRational.sum(List.of(tiny, tiny), 2, 8192, WORK);
        check(sum.requireComplete().numerator().equals(BigInteger.ONE) && sum.requireComplete().denominator().equals(BigInteger.ONE.shiftLeft(1073)), "exact tiny sum");
        check(ExactRational.sum(List.of(tiny, tiny), 2, 8192, sum.workConsumed()).requireComplete().equals(sum.requireComplete()), "exact sum work");
        check(ExactRational.sum(List.of(tiny, tiny), 2, 8192, sum.workConsumed() - 1).value().isEmpty(), "late sum output ownership refusal");
        var tooMany = new AbstractList<ExactRational>() { public int size() { return 2; } public ExactRational get(int i) { throw new AssertionError("element accessed before cap"); } };
        check(ExactRational.sum(tooMany, 1, 8192, WORK).reason().equals("ENTRY_LIMIT"), "sum size admission before values");
        check(ExactRational.sum(List.of(), 0, 8192, WORK).requireComplete().isZero(), "empty sum has exact zero volume, not missing source approval");
        cancel(() -> ExactRational.boxVolume(min, max, -.1, .3, .2, .7, 8192, WORK));
    }
    public static void audit(GeologicalHistory history, GeologicalSourcePartition.Partition p) {
        check(p.halfOpenContactDomains() && p.executionVersion().equals(GeologicalSourcePartition.CONTACT_VERSION), "explicit new observer identity");
        var boxes = new ArrayList<GeologicalHistory.Box>(); BigDecimal total = BigDecimal.ZERO;
        for (var v : p.portions()) {
            var b = v.properties().box(); boxes.add(b); total = total.add(decimal(v.bulkM3()));
            check(v.properties().halfOpenDomain() && v.properties().historyFingerprint().equals(history.fingerprint()), "private half-open source receipt from actual history");
            check(volume(b).compareTo(decimal(v.bulkM3())) == 0, "independent exact endpoint-volume source oracle");
            for (double fx : new double[]{0, .25, .5, .75, 1}) for (double fy : new double[]{0, .5, 1}) for (double fz : new double[]{0, .5, 1}) {
                var actual = history.sample(coordinate(b.minX(), b.maxX(), fx), coordinate(b.minY(), b.maxY(), fy), coordinate(b.minZ(), b.maxZ(), fz));
                var r = v.properties().referenceMaterial();
                check(actual.unitId().equals(r.unitId()) && actual.origin().equals(r.origin()) && actual.lithology() == r.lithology()
                        && actual.properties().equals(r.properties()) && actual.alteration().equals(r.alteration()), "independent full-history half-open source oracle");
            }
        }
        check(total.compareTo(decimal(p.resolvedBulkM3())) == 0, "all resolved exact source volumes sum");
        for (var u : p.unresolved()) { boxes.add(u.box()); total = total.add(decimal(u.bulkM3())); check(volume(u.box()).compareTo(decimal(u.bulkM3())) == 0, "unresolved numerical strip exact volume retained"); }
        check(total.compareTo(BigDecimal.ONE) == 0 && decimal(p.resolvedBulkM3()).add(decimal(p.unresolvedBulkM3())).compareTo(BigDecimal.ONE) == 0, "exact complete cube volume closure");
        for (int i = 0; i < boxes.size(); i++) {
            var a = boxes.get(i);
            check(a.minX() >= p.x() && a.maxX() <= p.x() + 1d && a.minY() >= p.y() && a.maxY() <= p.y() + 1d && a.minZ() >= p.z() && a.maxZ() <= p.z() + 1d, "all leaf geometry inside request");
            for (int j = 0; j < i; j++) {
                var b = boxes.get(j);
                check(!(Math.max(a.minX(), b.minX()) < Math.min(a.maxX(), b.maxX()) && Math.max(a.minY(), b.minY()) < Math.min(a.maxY(), b.maxY())
                        && Math.max(a.minZ(), b.minZ()) < Math.min(a.maxZ(), b.maxZ())), "pairwise disjoint positive volumes");
            }
        }
        var measured = SparsePartitionedRockMeasure.measure(p, 8192, WORK).requireComplete(); BigDecimal mass = BigDecimal.ZERO, solid = BigDecimal.ZERO, pore = BigDecimal.ZERO;
        for (var v : measured.portions()) {
            var props = v.source().properties().referenceMaterial().properties(); var bulk = decimal(v.source().bulkM3());
            var s = bulk.multiply(BigDecimal.ONE.subtract(new BigDecimal(props.porosity()))); var pr = bulk.multiply(new BigDecimal(props.porosity()));
            var m = s.multiply(new BigDecimal(props.grainDensityKgM3()));
            check(s.compareTo(decimal(v.measure().solidM3())) == 0 && pr.compareTo(decimal(v.measure().poreM3())) == 0 && m.compareTo(decimal(v.measure().massKg())) == 0, "independent exact constitutive source oracle");
            solid = solid.add(s); pore = pore.add(pr); mass = mass.add(m);
        }
        check(solid.compareTo(decimal(measured.resolved().solidM3())) == 0 && pore.compareTo(decimal(measured.resolved().poreM3())) == 0
                && mass.compareTo(decimal(measured.resolved().massKg())) == 0, "per-source exact totals and mass closure");
        check(measured.wholeCubeMassKnown() == p.allSourcePropertiesResolved() && !measured.publicationAuthorized() && !p.publicationAuthorized(), "mass known only for complete source partition, no world authority");
    }
    private static double coordinate(double low, double high, double f) { return Math.max(low, Math.min(Math.nextDown(high), low + f * (high - low))); }
    private static BigDecimal volume(GeologicalHistory.Box b) {
        return new BigDecimal(b.maxX()).subtract(new BigDecimal(b.minX())).multiply(new BigDecimal(b.maxY()).subtract(new BigDecimal(b.minY())))
                .multiply(new BigDecimal(b.maxZ()).subtract(new BigDecimal(b.minZ())));
    }
    private static BigDecimal decimal(ExactRational q) { return new BigDecimal(q.numerator()).divide(new BigDecimal(q.denominator())); }
    private static GeologicalCubeMaterialQuery.Program compile(GeologicalHistory history) {
        return GeologicalCubeMaterialQuery.compile(GeologicalMaterialQueryProgram.compile(history, WORK).requireComplete(), WORK).requireComplete();
    }
    private static GeologicalSourcePartition.ContactLimits limits(int depth, int leaves, long work) { return new GeologicalSourcePartition.ContactLimits(new GeologicalSourcePartition.Limits(depth, leaves, work), 8192); }
    private static void cancel(java.util.function.Supplier<?> action) {
        var sites = new AtomicInteger(); PlanningCancellation.run(() -> { sites.incrementAndGet(); return false; }, action);
        for (int at : new int[]{1, Math.max(2, sites.get() / 2), sites.get() - 1}) {
            var n = new AtomicInteger(); rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> n.incrementAndGet() >= at, action));
        }
    }
    private static void check(boolean ok, String message) { checks++; if (!ok) throw new AssertionError(message); }
    private static void rejects(Class<? extends Throwable> type, Runnable action) {
        try { action.run(); } catch (Throwable error) { check(type.isInstance(error), "expected " + type + ", got " + error); return; }
        throw new AssertionError("Expected " + type);
    }
}
