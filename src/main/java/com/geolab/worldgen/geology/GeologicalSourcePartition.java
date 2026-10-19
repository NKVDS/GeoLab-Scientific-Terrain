package com.geolab.worldgen.geology;

import com.geolab.worldgen.natural.ExactRational;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Demand-local source subdivision, not a sampled classifier. Historical
 * dyadic leaves require closed-box proofs; explicit direct-contact leaves use
 * half-open input proofs and exact endpoint volumes. Every unproved positive
 * transformed/thermal volume stays explicit. */
public final class GeologicalSourcePartition {
    public static final String VERSION = "closed-source-box-dyadic-partition-v1";
    public static final String CONTACT_VERSION = "half-open-source-direct-contact-exact-volume-partition-v2";
    private GeologicalSourcePartition() { }
    public record Limits(int maximumDepth, int maximumLeaves, long maximumWork) {
        public Limits {
            // All dyadic endpoints remain exactly representable at the source
            // coordinate limit. This also bounds integer accounting/scratch.
            if (maximumDepth < 0 || maximumDepth > 24 || maximumLeaves < 1 || maximumLeaves > 1_000_000 || maximumWork < 1)
                throw new IllegalArgumentException("Bounded source partition required");
        }
    }
    public record ContactLimits(Limits refinement, int maximumRationalBits) {
        public ContactLimits {
            Objects.requireNonNull(refinement);
            if (maximumRationalBits < 64 || maximumRationalBits > 65536) throw new IllegalArgumentException("Bounded contact arithmetic required");
        }
    }
    public record Portion(GeologicalCubeMaterialQuery.RegionProperties properties, ExactRational bulkM3) { }
    public record Unresolved(GeologicalHistory.Box box, ExactRational bulkM3, GeologicalCubeMaterialQuery.Reason reason) { }
    public record Outcome(Optional<Partition> partition, String reason, long workConsumed) {
        public Partition requireComplete() {
            return partition.orElseThrow(() -> new IllegalStateException("UNKNOWN source partition: " + reason));
        }
    }
    public static final class Partition {
        private final int x, y, z;
        private final List<Portion> portions;
        private final List<Unresolved> unresolved;
        private final ExactRational resolvedBulk, unresolvedBulk;
        private final String sourceFingerprint, historyFingerprint, fingerprint;
        private final boolean halfOpenContacts;
        private Partition(GeologicalCubeMaterialQuery.Program source, int x, int y, int z, Builder b) {
            this.x = x; this.y = y; this.z = z;
            portions = List.copyOf(b.portions); unresolved = List.copyOf(b.unresolved);
            halfOpenContacts = b.contact;
            resolvedBulk = b.contact ? b.resolvedVolume : volume(b.resolvedUnits, b.limits.maximumDepth());
            unresolvedBulk = b.contact ? b.unresolvedVolume : volume((1L << b.limits.maximumDepth()) - b.resolvedUnits, b.limits.maximumDepth());
            sourceFingerprint = source.fingerprint(); historyFingerprint = source.historyFingerprint();
            var identity = new StringBuilder();
            for (var p : portions) identity.append(p.properties.box()).append('/').append(p.bulkM3).append(';');
            for (var u : unresolved) identity.append(u).append(';');
            fingerprint = GeologicalHistory.digest(b.contact ? CONTACT_VERSION : VERSION, sourceFingerprint, Integer.toString(x), Integer.toString(y),
                    Integer.toString(z), identity.toString());
        }
        public int x() { return x; }
        public int y() { return y; }
        public int z() { return z; }
        public List<Portion> portions() { return portions; }
        public List<Unresolved> unresolved() { return unresolved; }
        public ExactRational resolvedBulkM3() { return resolvedBulk; }
        public ExactRational unresolvedBulkM3() { return unresolvedBulk; }
        public String sourceFingerprint() { return sourceFingerprint; }
        public String historyFingerprint() { return historyFingerprint; }
        public String fingerprint() { return fingerprint; }
        public String executionVersion() { return halfOpenContacts ? CONTACT_VERSION : VERSION; }
        public boolean halfOpenContactDomains() { return halfOpenContacts; }
        public boolean allSourcePropertiesResolved() { return unresolved.isEmpty(); }
        public boolean occupancyProved() { return false; }
        public boolean globalStockSpent() { return false; }
        public boolean nativeQuantizationPerformed() { return false; }
        public boolean publicationAuthorized() { return false; }
    }
    private static final class Halt extends RuntimeException {
        final String reason;
        Halt(String reason) { this.reason = reason; }
    }
    private static final class Builder {
        final GeologicalCubeMaterialQuery.Program source;
        final Limits limits;
        final boolean contact;
        final int rationalBits;
        final List<Portion> portions = new ArrayList<>();
        final List<Unresolved> unresolved = new ArrayList<>();
        long used, resolvedUnits;
        int leafCount = 1;
        ExactRational resolvedVolume, unresolvedVolume;
        Builder(GeologicalCubeMaterialQuery.Program source, Limits limits) { this(source, limits, false, 0); }
        Builder(GeologicalCubeMaterialQuery.Program source, Limits limits, boolean contact, int rationalBits) {
            this.source = source; this.limits = limits; this.contact = contact; this.rationalBits = rationalBits;
        }
        void add(long n) {
            PlanningCancellation.checkpoint();
            if (n < 0 || n > limits.maximumWork() - used) throw new Halt("WORK_EXHAUSTED");
            used += n;
        }
        void visit(GeologicalHistory.Box box, int depth) {
            add(1);
            if (limits.maximumWork() - used < 1) throw new Halt("WORK_EXHAUSTED");
            var result = contact ? source.halfOpenRegion(box, limits.maximumWork() - used) : source.region(box, limits.maximumWork() - used);
            add(result.workConsumed());
            if (result.reason() == GeologicalCubeMaterialQuery.Reason.WORK_EXHAUSTED) throw new Halt("WORK_EXHAUSTED");
            if (result.properties().isPresent()) {
                var bulk = leafVolume(box, depth);
                add(2); portions.add(new Portion(result.properties().orElseThrow(), bulk));
                if (!contact) resolvedUnits += 1L << (limits.maximumDepth() - depth);
            } else if (depth == limits.maximumDepth() || result.reason() != GeologicalCubeMaterialQuery.Reason.SOURCE_BOUNDARY_UNRESOLVED) {
                var bulk = leafVolume(box, depth);
                add(2); unresolved.add(new Unresolved(box, bulk, result.reason()));
            } else {
                add(1);
                if (leafCount >= limits.maximumLeaves()) throw new Halt("LEAF_LIMIT");
                leafCount++;
                double dx = box.maxX() - box.minX(), dy = box.maxY() - box.minY(), dz = box.maxZ() - box.minZ();
                int axis = result.suggestedSplitAxis();
                if (axis < 0) axis = dx >= dy && dx >= dz ? 0 : dy >= dz ? 1 : 2;
                double a = axis == 0 ? box.minX() : axis == 1 ? box.minY() : box.minZ();
                double b = axis == 0 ? box.maxX() : axis == 1 ? box.maxY() : box.maxZ();
                double middle = a + (b - a) / 2;
                if (contact && Double.isFinite(result.suggestedDirectCut())) middle = result.suggestedDirectCut();
                if (!(middle > a && middle < b) || !contact && middle - a != b - middle) throw new Halt("NUMERIC_UNRESOLVED");
                visit(new GeologicalHistory.Box(box.minX(), axis == 0 ? middle : box.maxX(), box.minY(),
                        axis == 1 ? middle : box.maxY(), box.minZ(), axis == 2 ? middle : box.maxZ()), depth + 1);
                visit(new GeologicalHistory.Box(axis == 0 ? middle : box.minX(), box.maxX(), axis == 1 ? middle : box.minY(),
                        box.maxY(), axis == 2 ? middle : box.minZ(), box.maxZ()), depth + 1);
            }
        }
        private long remaining() { if (used == limits.maximumWork()) throw new Halt("WORK_EXHAUSTED"); return limits.maximumWork() - used; }
        private ExactRational leafVolume(GeologicalHistory.Box box, int depth) {
            if (!contact) return volume(1, depth);
            var result = ExactRational.boxVolume(box.minX(), box.maxX(), box.minY(), box.maxY(), box.minZ(), box.maxZ(), rationalBits, remaining());
            add(result.workConsumed());
            if (result.value().isEmpty()) throw new Halt(result.reason());
            return result.requireComplete();
        }
        private ExactRational sum(List<ExactRational> values) {
            var result = ExactRational.sum(values, limits.maximumLeaves(), rationalBits, remaining());
            add(result.workConsumed());
            if (result.value().isEmpty()) throw new Halt(result.reason());
            return result.requireComplete();
        }
        void reconcileContacts() {
            add(1L + portions.size() + unresolved.size());
            resolvedVolume = sum(portions.stream().map(Portion::bulkM3).toList());
            unresolvedVolume = sum(unresolved.stream().map(Unresolved::bulkM3).toList());
            // Two totals need two entries even for a one-leaf request.
            var total = ExactRational.sum(List.of(resolvedVolume, unresolvedVolume), 2, rationalBits, remaining());
            add(total.workConsumed());
            if (total.value().isEmpty()) throw new Halt(total.reason());
            var value = total.requireComplete();
            if (!value.numerator().equals(BigInteger.ONE) || !value.denominator().equals(BigInteger.ONE)) throw new Halt("PARTITION_BALANCE_UNRESOLVED");
        }
    }
    public static Outcome partition(GeologicalCubeMaterialQuery.Program source, int x, int y, int z, Limits limits) {
        return partition(source, x, y, z, limits, false, 0);
    }
    /** New explicit observer: direct raw geological planes may split at exact
     * binary coordinates. Transformed/thermal strips still retain residuals. */
    public static Outcome partitionContacts(GeologicalCubeMaterialQuery.Program source, int x, int y, int z, ContactLimits limits) {
        Objects.requireNonNull(limits);
        return partition(source, x, y, z, limits.refinement(), true, limits.maximumRationalBits());
    }
    private static Outcome partition(GeologicalCubeMaterialQuery.Program source, int x, int y, int z, Limits limits, boolean contact, int bits) {
        Objects.requireNonNull(source); Objects.requireNonNull(limits); PlanningCancellation.checkpoint();
        if (x < -30_000_000 || (long) x + 1 > 30_000_000 || z < -30_000_000 || (long) z + 1 > 30_000_000
                || y < -1_000_000 || (long) y + 1 > 1_000_000)
            throw new IllegalArgumentException("Source partition outside finite support");
        var b = new Builder(source, limits, contact, bits);
        try {
            b.add(1); b.visit(new GeologicalHistory.Box(x, x + 1d, y, y + 1d, z, z + 1d), 0);
            if (contact) b.reconcileContacts();
            b.add(4L + 2L * (b.portions.size() + b.unresolved.size()));
            var result = new Partition(source, x, y, z, b); PlanningCancellation.checkpoint();
            return new Outcome(Optional.of(result), "NONE", b.used);
        } catch (Halt halt) { return new Outcome(Optional.empty(), halt.reason, b.used); }
    }
    private static ExactRational volume(long units, int exponent) {
        if (units == 0) return new ExactRational(BigInteger.ZERO, BigInteger.ONE);
        int common = Math.min(Long.numberOfTrailingZeros(units), exponent);
        return new ExactRational(BigInteger.valueOf(units >> common), BigInteger.ONE.shiftLeft(exponent - common));
    }
}
