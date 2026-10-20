package com.geolab.worldgen.natural;

import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKey;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;
import java.util.function.LongConsumer;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Explicit well-mixed source law for the executed primal transport stages.
 * Exact rational source shares follow the same physical transfers. Scalar
 * geometry roundoff is exposed separately and never creates source credit.
 * This law does not infer grain sorting or native/world ownership. */
public final class GlobalPrimalSourceTrace {
    public static final String VERSION = "primal-stage-well-mixed-exact-source-transport-v1";
    private GlobalPrimalSourceTrace() { }

    public record Limits(int maximumEntries, int maximumRationalBits) {
        public Limits {
            if (maximumEntries < 1 || maximumEntries > 4_000_000
                    || maximumRationalBits < 128 || maximumRationalBits > 16384)
                throw new IllegalArgumentException("Bounded source transport required");
        }
    }
    /** The original node and event, independent of any observation region. */
    public record Origin(NodeKey node, int step, String sourceId, String materialIdentity)
            implements Comparable<Origin> {
        public Origin {
            Objects.requireNonNull(node); Objects.requireNonNull(sourceId); Objects.requireNonNull(materialIdentity);
            if (step < -1 || sourceId.isBlank() || materialIdentity.isBlank())
                throw new IllegalArgumentException("Missing executed source identity");
        }
        @Override public int compareTo(Origin other) {
            int c = node.compareTo(other.node); if (c == 0) c = Integer.compare(step, other.step);
            if (c == 0) c = sourceId.compareTo(other.sourceId);
            return c == 0 ? materialIdentity.compareTo(other.materialIdentity) : c;
        }
    }
    public record Share(Origin origin, ExactRational solidM3, Optional<ExactRational> massKg) {
        public Share {
            Objects.requireNonNull(origin); Objects.requireNonNull(solidM3); Objects.requireNonNull(massKg);
            if (solidM3.numerator().signum() <= 0
                    || massKg.isPresent() && massKg.orElseThrow().numerator().signum() < 0)
                throw new IllegalArgumentException("Invalid positive source share");
        }
    }
    public static final class Stock {
        private final List<Share> shares;
        private final ExactRational solid, scalarResidual;
        private final Optional<ExactRational> mass;
        private Stock(Mixture mixture, double scalar, Session session) {
            shares = mixture.shares; solid = exact(mixture.solid); mass = mixture.mass.map(GlobalPrimalSourceTrace::exact);
            scalarResidual = exact(session.a.sub(session.a.of(scalar), mixture.solid));
        }
        public List<Share> shares() { return shares; }
        public ExactRational solidM3() { return solid; }
        public Optional<ExactRational> massKg() { return mass; }
        /** Executed scalar stock minus source-owned solid, not a new supply. */
        public ExactRational scalarResidualM3() { return scalarResidual; }
        public boolean residualSpendable() { return false; }
        public boolean publicationAuthorized() { return false; }
        @Override public String toString() { return shares + "/residual=" + scalarResidual; }
    }
    public record Transfer(String physicalReceiptId, Stock stock) {
        public Transfer { Objects.requireNonNull(physicalReceiptId); Objects.requireNonNull(stock); }
        public List<Share> shares() { return stock.shares(); }
    }
    public record Deposition(NodeKey node, int step, Stock stock) { }
    public static final class Trace {
        private final Map<NodeKey, Stock> initial, finalStocks;
        private final List<Transfer> transfers;
        private final List<Deposition> deposition;
        private final String fingerprint;
        Trace(Map<NodeKey, Stock> initial, Map<NodeKey, Stock> finalStocks,
                List<Transfer> transfers, List<Deposition> deposition, String parent, String recipe) {
            this.initial = Collections.unmodifiableMap(new TreeMap<>(initial));
            this.finalStocks = Collections.unmodifiableMap(new TreeMap<>(finalStocks));
            this.transfers = List.copyOf(transfers); this.deposition = List.copyOf(deposition);
            fingerprint = NaturalDigests.digest(VERSION, parent, recipe, this.initial.toString(),
                    this.finalStocks.toString(), this.transfers.toString(), this.deposition.toString());
        }
        public Map<NodeKey, Stock> initialStocks() { return initial; }
        public Map<NodeKey, Stock> finalStocks() { return finalStocks; }
        public List<Transfer> transfers() { return transfers; }
        public List<Deposition> deposition() { return deposition; }
        public String fingerprint() { return fingerprint; }
        public boolean publicationAuthorized() { return false; }
    }

    static final class Mixture {
        final List<Share> shares; final Q solid; final Optional<Q> mass;
        Mixture(List<Share> shares, Q solid, Optional<Q> mass) {
            this.shares = List.copyOf(shares); this.solid = solid; this.mass = mass;
        }
    }
    static final Mixture EMPTY = new Mixture(List.of(), ZERO, Optional.of(ZERO));
    static final class Session {
        final Arithmetic a;
        final Limits limits;
        final LongConsumer work;
        long entries;
        Session(Limits limits, LongConsumer work) {
            this.limits = Objects.requireNonNull(limits); this.work = Objects.requireNonNull(work);
            a = new Arithmetic(limits.maximumRationalBits(), work, true, false, true);
        }
        void reserve(long count) {
            PlanningCancellation.checkpoint(); work.accept(1);
            if (count < 0 || count > limits.maximumEntries() - entries)
                throw new Refusal("SOURCE_ENTRY_LIMIT");
            entries += count; work.accept(count);
        }
        Mixture packets(NodeKey node, int step, List<GlobalPrimalNaturalHistory.SourcePacket> packets) {
            reserve(packets.size()); var values = new TreeMap<Origin, Share>();
            for (var packet : packets) {
                work.accept(1); if (packet.solidCubicMetres() == 0) continue;
                var origin = new Origin(node, step, packet.sourceId(), packet.materialIdentity());
                Q solid = a.of(packet.solidCubicMetres());
                Optional<Q> mass = packet.massKg().isPresent() ? Optional.of(a.of(packet.massKg().getAsDouble())) : Optional.empty();
                var old = values.get(origin);
                if (old != null) {
                    solid = a.add(q(old.solidM3()), solid);
                    mass = old.massKg().isPresent() && mass.isPresent()
                            ? Optional.of(a.add(q(old.massKg().orElseThrow()), mass.orElseThrow())) : Optional.empty();
                }
                values.put(origin, new Share(origin, exact(solid), mass.map(GlobalPrimalSourceTrace::exact)));
            }
            return finish(values.values());
        }
        Mixture combine(Mixture first, Mixture second, boolean subtract) {
            work.accept(1);
            if (second.shares.isEmpty()) return first;
            if (!subtract && first.shares.isEmpty()) return second;
            reserve((long) first.shares.size() + second.shares.size());
            var values = new TreeMap<Origin, Share>();
            for (var share : first.shares) { work.accept(1); values.put(share.origin(), share); }
            for (var share : second.shares) {
                work.accept(1); var old = values.get(share.origin());
                if (old == null) {
                    if (subtract) throw new Refusal("UNSOURCED_TRANSPORT_SUBTRACTION");
                    values.put(share.origin(), share); continue;
                }
                Q solid = subtract ? a.sub(q(old.solidM3()), q(share.solidM3())) : a.add(q(old.solidM3()), q(share.solidM3()));
                if (solid.signum() < 0) throw new Refusal("NEGATIVE_SOURCE_STOCK");
                Optional<Q> mass = Optional.empty();
                if (old.massKg().isPresent() && share.massKg().isPresent()) {
                    Q value = subtract ? a.sub(q(old.massKg().orElseThrow()), q(share.massKg().orElseThrow()))
                            : a.add(q(old.massKg().orElseThrow()), q(share.massKg().orElseThrow()));
                    if (value.signum() < 0 || solid.signum() == 0 && value.signum() != 0)
                        throw new Refusal("SOURCE_MASS_STOCK_MISMATCH");
                    mass = Optional.of(value);
                }
                if (solid.signum() == 0) values.remove(share.origin());
                else values.put(share.origin(), new Share(share.origin(), exact(solid), mass.map(GlobalPrimalSourceTrace::exact)));
            }
            return finish(values.values());
        }
        Mixture fraction(Mixture mixture, double moved, double available) {
            work.accept(1);
            if (!Double.isFinite(moved) || !Double.isFinite(available) || moved < 0 || available < moved)
                throw new Refusal("INVALID_EXECUTED_TRANSPORT_FRACTION");
            if (moved == 0 || mixture.shares.isEmpty()) return EMPTY;
            if (moved == available) return mixture;
            Q ratio = a.div(a.of(moved), a.of(available));
            reserve(mixture.shares.size()); var result = new ArrayList<Share>(mixture.shares.size());
            for (var share : mixture.shares) {
                work.accept(1); Q solid = a.mul(q(share.solidM3()), ratio);
                var mass = share.massKg().map(value -> exact(a.mul(q(value), ratio)));
                result.add(new Share(share.origin(), exact(solid), mass));
            }
            return finish(result);
        }
        Stock stock(Mixture mixture, double scalar) { reserve(mixture.shares.size()); return new Stock(mixture, scalar, this); }
        Mixture finish(Collection<Share> input) {
            Q solid = ZERO, mass = ZERO; boolean known = true;
            for (var share : input) {
                work.accept(1); solid = a.add(solid, q(share.solidM3()));
                if (share.massKg().isEmpty()) known = false; else mass = a.add(mass, q(share.massKg().orElseThrow()));
            }
            return input.isEmpty() ? EMPTY : new Mixture(List.copyOf(input), solid, known ? Optional.of(mass) : Optional.empty());
        }
        Q q(ExactRational value) {
            work.accept(1);
            if (value.numerator().bitLength() > limits.maximumRationalBits()
                    || value.denominator().bitLength() > limits.maximumRationalBits()) throw new Refusal("RATIONAL_BITS_EXHAUSTED");
            return new Q(value.numerator(), value.denominator());
        }
    }
    private static ExactRational exact(Q value) { return new ExactRational(value.n(), value.d()); }
}
