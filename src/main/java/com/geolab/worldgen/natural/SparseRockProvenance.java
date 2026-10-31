package com.geolab.worldgen.natural;

import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/** Bounded accepted-transfer replay, not a second landscape simulation. Every
 * grain retains its withdrawn rock, density and source; mixing is a declared
 * homogeneous entrainment/transport proxy. Rounding mismatches are recorded,
 * bounded by the executed model tolerance and never turned into new stock. */
public final class SparseRockProvenance {
    public static final String VERSION = "sparse-layered-rock-particle-provenance-v1";
    private SparseRockProvenance() { }
    public record Limits(int maximumComponents, long maximumWork) {
        public Limits {
            if (maximumComponents < 1 || maximumWork < 1) throw new IllegalArgumentException("Invalid particle audit allowance");
        }
    }
    public record Endmember(String id, GeologicalMaterial rock, double solidM3, double massKg) { }
    public record Ledger(double detachedSolidM3, double detachedMassKg, double finalSedimentSolidM3,
                         double finalSedimentMassKg, double finalMobileSolidM3, double finalMobileMassKg,
                         double exportedSolidM3, double exportedMassKg, double solidResidualM3,
                         double massResidualKg, double transferRoundingBoundM3) { }
    public record Evidence(String executionFingerprint, String rockModelFingerprint, String fingerprint,
                           Map<String, List<Endmember>> sedimentByNode,
                           Map<String, List<Endmember>> mobileByNode,
                           Map<String, List<Endmember>> exportByPort, Ledger ledger) {
        public Evidence {
            sedimentByNode = immutable(sedimentByNode); mobileByNode = immutable(mobileByNode);
            exportByPort = immutable(exportByPort);
        }
        private static Map<String, List<Endmember>> immutable(Map<String, List<Endmember>> input) {
            var copy = new TreeMap<String, List<Endmember>>(); input.forEach((id, values) -> copy.put(id, List.copyOf(values)));
            return Collections.unmodifiableMap(copy);
        }
    }
    public record Result(Optional<Evidence> evidence, String reason, String detail, long workConsumed) {
        public Result { evidence = Objects.requireNonNull(evidence); }
        public Evidence requireComplete() {
            return evidence.orElseThrow(() -> new IllegalStateException("UNKNOWN rock provenance: " + reason + ": " + detail));
        }
    }
    private record CutKey(String epoch, int step, String nodeId) { }
    private static final class Halt extends RuntimeException {
        final String reason;
        Halt(String reason, String message) { super(message); this.reason = reason; }
    }
    private static final class Work {
        long used; final long limit;
        Work(long limit) { this.limit = limit; }
        void tick() {
            if ((used & 255) == 0) PlanningCancellation.checkpoint();
            if (used == limit) throw new Halt("WORK_EXHAUSTED", "Particle audit exhausted its single allowance");
            used++;
        }
    }
    private static final class Stock {
        final TreeMap<String, Double> values = new TreeMap<>();
        double sum() { double total = 0; for (double amount : values.values()) total += amount; return total; }
    }
    private static final class Audit {
        final SparseLandscapeEvolution.Result execution;
        final Limits limits;
        final Work work;
        final double tolerance;
        final TreeMap<String, GeologicalMaterial> catalog = new TreeMap<>();
        final TreeMap<String, Stock> sediment = new TreeMap<>(), mobile = new TreeMap<>(), exports = new TreeMap<>();
        final TreeMap<CutKey, SparseRockModel.Withdrawal> cuts = new TreeMap<>(
                java.util.Comparator.comparing(CutKey::epoch).thenComparingInt(CutKey::step).thenComparing(CutKey::nodeId));
        double detachedSolid, detachedMass, rounding;
        Audit(SparseLandscapeEvolution.Result execution, Limits limits, Work work, double tolerance) {
            this.execution = execution; this.limits = limits; this.work = work; this.tolerance = tolerance;
        }
        Evidence run() {
            var model = execution.geologicalRockModel().orElseThrow();
            for (var node : execution.initialNodes()) { work.tick(); sediment.put(node.id(), new Stock()); mobile.put(node.id(), new Stock()); }
            for (var cut : execution.geologicalWithdrawals()) {
                work.tick();
                if (cuts.putIfAbsent(new CutKey(cut.epoch(), cut.step(), cut.nodeId()), cut) != null)
                    throw new Halt("DUPLICATE_WITHDRAWAL", "One accepted step cannot detach the same node twice");
                for (var particle : cut.particles()) {
                    work.tick(); var previous = catalog.putIfAbsent(particle.componentId(), particle.rock());
                    if (previous != null && !previous.equals(particle.rock())) throw new Halt("FOREIGN_COMPONENT", "Component identity collision");
                    if (catalog.size() > limits.maximumComponents()) throw new Halt("WORK_EXHAUSTED", "Particle catalog exceeds fixed ownership allowance");
                }
            }
            var latestRock = new TreeMap<String, Double>();
            execution.initialNodes().forEach(node -> latestRock.put(node.id(), node.bedrockYMetres()));
            for (var transfer : execution.transfers()) {
                work.tick();
                switch (transfer.kind()) {
                    case BEDROCK_DETACHMENT -> {
                        var cut = cuts.remove(new CutKey(transfer.epochId(), transfer.step(), transfer.fromId()));
                        if (cut == null || cut.beforeY() != latestRock.get(cut.nodeId()))
                            throw new Halt("UNSOURCED_CUT", "Detached stock lacks its ordered geological withdrawal");
                        near(transfer.solidCubicMetres(), cut.solidM3(), "Transfer differs from geological solid withdrawal");
                        latestRock.put(cut.nodeId(), cut.afterY());
                        for (var particle : cut.particles()) {
                            work.tick(); credit(mobile.get(cut.nodeId()), particle.componentId(), particle.solidM3());
                            detachedSolid += particle.solidM3(); detachedMass += particle.massKg();
                        }
                    }
                    case BEDROCK_SLOPE_FAILURE -> throw new Halt("UNSOURCED_FAILURE",
                            "Dry failure requires a particle-resolved geological withdrawal model");
                    case SEDIMENT_ENTRAINMENT -> move(sediment.get(transfer.fromId()), mobile.get(transfer.fromId()), transfer.solidCubicMetres());
                    case HILLSLOPE -> move(sediment.get(transfer.fromId()), sediment.get(transfer.toId()), transfer.solidCubicMetres());
                    case STREAM_TRANSPORT -> move(mobile.get(transfer.fromId()), mobile.get(transfer.toId()), transfer.solidCubicMetres());
                    case DEPOSITION -> move(mobile.get(transfer.toId()), sediment.get(transfer.toId()), transfer.solidCubicMetres());
                    case BOUNDARY_EXPORT -> move(mobile.get(transfer.fromId()), exports.computeIfAbsent(transfer.toId(), key -> new Stock()), transfer.solidCubicMetres());
                    case BOUNDARY_IMPORT -> throw new Halt("UNSOURCED_IMPORT", "External stock needs its own particle provenance");
                }
            }
            if (!cuts.isEmpty()) throw new Halt("UNCONSUMED_WITHDRAWAL", "Geological cut has no accepted detachment transfer");
            for (var node : execution.nodes()) {
                work.tick(); near(latestRock.get(node.id()), node.bedrockYMetres(), "Final rock differs from withdrawal sequence");
                near(sediment.get(node.id()).sum(), node.sedimentSolidCubicMetres(), "Final sediment particle stock differs from geometry");
                near(mobile.get(node.id()).sum(), node.mobileSolidCubicMetres(), "Final mobile particle stock differs from solver");
            }
            var s = freeze(sediment); var m = freeze(mobile); var e = freeze(exports);
            double ss = solid(s), ms = solid(m), es = solid(e), sm = mass(s), mm = mass(m), em = mass(e);
            var ledger = new Ledger(detachedSolid, detachedMass, ss, sm, ms, mm, es, em,
                    detachedSolid - ss - ms - es, detachedMass - sm - mm - em, rounding);
            near(detachedSolid, execution.solidBalance().detachedBedrockCubicMetres(), "Particle detachment differs from kernel");
            near(es, execution.solidBalance().exportedCubicMetres(), "Particle exports differ from kernel");
            near(ledger.solidResidualM3(), 0, detachedSolid, "Particle solid ledger fails closure");
            near(ledger.massResidualKg(), 0, detachedMass, "Particle mass ledger fails closure");
            if (!Double.isFinite(rounding) || rounding > tolerance * Math.max(1, detachedSolid))
                throw new Halt("ROUNDING_UNRESOLVED", "Cumulative transfer-rounding bound exceeds model tolerance");
            String fingerprint = NaturalDigests.digest(VERSION, execution.fingerprint(), model.fingerprint(),
                    s.toString(), m.toString(), e.toString(), ledger.toString());
            return new Evidence(execution.fingerprint(), model.fingerprint(), fingerprint, s, m, e, ledger);
        }
        void credit(Stock target, String component, double amount) {
            if (target == null) throw new Halt("FOREIGN_NODE", "Unknown particle recipient");
            double before = target.values.getOrDefault(component, 0.0), after = before + amount;
            if (!Double.isFinite(after) || after < 0) throw new Halt("NONFINITE_OR_UNBALANCED", "Invalid particle credit");
            rounding += Math.abs((after - before) - amount); target.values.put(component, after);
        }
        void move(Stock source, Stock target, double requested) {
            if (source == null || target == null) throw new Halt("FOREIGN_NODE", "Unknown particle endpoint");
            double available = source.sum();
            if (!Double.isFinite(available) || requested > available + tolerance * Math.max(1, available))
                throw new Halt("SOURCE_OVERDRAW", "Scalar transfer is not funded by source particles");
            double amount = Math.min(requested, available); rounding += requested - amount;
            double remainder = amount; int count = source.values.size(), index = 0;
            var removed = new ArrayList<String>();
            for (var entry : source.values.entrySet()) {
                work.tick(); double before = entry.getValue();
                double part = ++index == count ? Math.min(before, remainder) : Math.min(before, amount * (before / available));
                part = Math.min(part, remainder);
                double after = before - part;
                rounding += Math.abs((before - after) - part);
                entry.setValue(after); if (after == 0) removed.add(entry.getKey());
                credit(target, entry.getKey(), part); remainder -= part;
            }
            removed.forEach(source.values::remove); rounding += Math.abs(remainder);
        }
        Map<String, List<Endmember>> freeze(Map<String, Stock> stocks) {
            var frozen = new TreeMap<String, List<Endmember>>();
            stocks.forEach((node, stock) -> {
                var values = new ArrayList<Endmember>();
                stock.values.forEach((component, amount) -> {
                    work.tick(); var rock = catalog.get(component); double mass = amount * rock.properties().grainDensityKgM3();
                    if (!Double.isFinite(mass)) throw new Halt("NONFINITE_OR_UNBALANCED", "Nonfinite component mass");
                    values.add(new Endmember(component, rock, amount, mass));
                }); frozen.put(node, List.copyOf(values));
            }); return Collections.unmodifiableMap(frozen);
        }
        void near(double a, double b, String message) { near(a, b, Math.max(Math.abs(a), Math.abs(b)), message); }
        void near(double a, double b, double scale, String message) {
            if (!Double.isFinite(a) || !Double.isFinite(b) || Math.abs(a - b) > tolerance * Math.max(1, Math.abs(scale)))
                throw new Halt("NONFINITE_OR_UNBALANCED", message + ": " + a + " != " + b);
        }
    }
    public static Result verify(SparseLandscapeEvolution.Result execution, SparseLandscapeEvolution.Plan plan, Limits limits) {
        Objects.requireNonNull(execution); Objects.requireNonNull(plan); Objects.requireNonNull(limits);
        var work = new Work(limits.maximumWork());
        if (execution.status() != SparseLandscapeEvolution.Status.COMPLETE || execution.geologicalRockModel().isEmpty()
                || !execution.planFingerprint().equals(plan.fingerprint()))
            return new Result(Optional.empty(), "INCOMPLETE_OR_FOREIGN", "Requires this complete geological execution and plan", 0);
        if ((long) execution.transfers().size() + execution.geologicalWithdrawals().size() > limits.maximumWork())
            return new Result(Optional.empty(), "WORK_EXHAUSTED", "Trace exceeds particle audit allowance before indexing", 0);
        try {
            return new Result(Optional.of(new Audit(execution, limits, work, plan.limits().relativeBalanceTolerance()).run()), "NONE",
                    "Accepted transfers close per-source solid/mass; no native/world publication", work.used);
        } catch (Halt failed) {
            return new Result(Optional.empty(), failed.reason, failed.getMessage(), work.used);
        }
    }
    private static double solid(Map<String, List<Endmember>> values) {
        double total = 0; for (var list : values.values()) for (var e : list) total += e.solidM3(); return total;
    }
    private static double mass(Map<String, List<Endmember>> values) {
        double total = 0; for (var list : values.values()) for (var e : list) total += e.massKg(); return total;
    }
}
