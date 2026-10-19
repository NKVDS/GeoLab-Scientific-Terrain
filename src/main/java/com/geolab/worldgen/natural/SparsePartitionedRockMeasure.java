package com.geolab.worldgen.natural;

import com.geolab.worldgen.geology.GeologicalSourcePartition;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Exact constitutive totals on proved source subboxes only. Unresolved bulk
 * has NO invented source, pore, solid or mass credit. Not native allocation. */
public final class SparsePartitionedRockMeasure {
    public static final String VERSION = "partitioned-source-exact-constitutive-measure-v1";
    private SparsePartitionedRockMeasure() { }
    public record Portion(GeologicalSourcePartition.Portion source, SparseHomogeneousRockMeasure.Measure measure) { }
    public static final class Measure {
        private final GeologicalSourcePartition.Partition partition;
        private final List<Portion> portions;
        private final SparseHomogeneousRockMeasure.Measure resolved;
        private Measure(GeologicalSourcePartition.Partition partition, List<Portion> portions, SparseHomogeneousRockMeasure.Measure resolved) {
            this.partition = partition; this.portions = List.copyOf(portions); this.resolved = resolved;
        }
        public GeologicalSourcePartition.Partition partition() { return partition; }
        public List<Portion> portions() { return portions; }
        public SparseHomogeneousRockMeasure.Measure resolved() { return resolved; }
        public ExactRational unresolvedBulkM3() { return partition.unresolvedBulkM3(); }
        public boolean wholeCubeMassKnown() { return partition.allSourcePropertiesResolved(); }
        public boolean occupancyProved() { return false; }
        public boolean globalStockSpent() { return false; }
        public boolean nativeQuantizationPerformed() { return false; }
        public boolean publicationAuthorized() { return false; }
    }
    public record Outcome(Optional<Measure> measure, String reason, long workConsumed) {
        public Measure requireComplete() { return measure.orElseThrow(() -> new IllegalStateException("UNKNOWN partitioned rock measure: " + reason)); }
    }
    public static Outcome measure(GeologicalSourcePartition.Partition partition, int maximumBits, long maximumWork) {
        Objects.requireNonNull(partition); PlanningCancellation.checkpoint();
        if (maximumBits < 64 || maximumBits > 65536 || maximumWork < 1) throw new IllegalArgumentException("Bounded partition constitutive arithmetic required");
        long[] used = {0};
        java.util.function.LongConsumer work = n -> {
            PlanningCancellation.checkpoint();
            if (n < 0 || n > maximumWork - used[0]) throw new Refusal("WORK_EXHAUSTED"); used[0] += n;
        };
        try {
            work.accept(1);
            var a = new Arithmetic(maximumBits, work, true, false, true);
            var parts = new ArrayList<Portion>();
            Q bulk = ZERO, solid = ZERO, pore = ZERO, mass = ZERO;
            for (var part : partition.portions()) {
                work.accept(1);
                if (part.bulkM3().numerator().bitLength() > maximumBits || part.bulkM3().denominator().bitLength() > maximumBits)
                    throw new Refusal("RATIONAL_BITS_EXHAUSTED");
                work.accept(1L + (part.bulkM3().numerator().bitLength() + (long) part.bulkM3().denominator().bitLength()) / 64);
                var b = new Q(part.bulkM3().numerator(), part.bulkM3().denominator());
                var properties = part.properties().referenceMaterial().properties();
                Q porosity = a.of(properties.porosity()), density = a.of(properties.grainDensityKgM3());
                Q s = a.mul(b, a.sub(ONE, porosity)), p = a.mul(b, porosity), m = a.mul(s, density);
                if (!a.add(s, p).equals(b)) throw new Refusal("CONSTITUTIVE_BALANCE_UNRESOLVED");
                bulk = a.add(bulk, b); solid = a.add(solid, s); pore = a.add(pore, p); mass = a.add(mass, m);
                work.accept(5);
                parts.add(new Portion(part, new SparseHomogeneousRockMeasure.Measure(part.bulkM3(), exact(s), exact(p), exact(m))));
            }
            var remaining = new Q(partition.unresolvedBulkM3().numerator(), partition.unresolvedBulkM3().denominator());
            if (!a.add(bulk, remaining).equals(ONE) || !exact(bulk).equals(partition.resolvedBulkM3()) || !a.add(solid, pore).equals(bulk))
                throw new Refusal("PARTITION_BALANCE_UNRESOLVED");
            work.accept(5L + parts.size());
            var result = new Measure(partition, parts, new SparseHomogeneousRockMeasure.Measure(exact(bulk), exact(solid), exact(pore), exact(mass)));
            PlanningCancellation.checkpoint(); return new Outcome(Optional.of(result), "NONE", used[0]);
        } catch (Refusal failure) { return new Outcome(Optional.empty(), failure.reason, used[0]); }
    }
    private static ExactRational exact(Q value) { return new ExactRational(value.n(), value.d()); }
}
