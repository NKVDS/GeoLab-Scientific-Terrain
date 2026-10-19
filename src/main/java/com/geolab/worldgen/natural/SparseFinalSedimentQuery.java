package com.geolab.worldgen.natural;

import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.TreeMap;

/** Spatial inventory of the executed model's PL nodal sediment mixture.
 * This is a complete vertical column integral, not a vertical sorting law,
 * grain-size prediction, intact rock, pore water or a native block proxy. */
public final class SparseFinalSedimentQuery {
    public static final String VERSION = "final-pl-source-sediment-column-inventory-v1";
    public static final String PACKING_VERSION = "executed-uniform-sediment-packing-capability-v1";
    private SparseFinalSedimentQuery() { }
    public record Limits(int maximumCandidates, int maximumComponents, long maximumWork) {
        public Limits {
            if (maximumCandidates < 1 || maximumCandidates > 1_000_000
                    || maximumComponents < 1 || maximumComponents > 1_000_000 || maximumWork < 1)
                throw new IllegalArgumentException("Invalid sediment inventory allowance");
        }
    }
    public enum Reason { NONE, WORK_EXHAUSTED, STRUCTURE_LIMIT, SUPPORT_UNKNOWN, SOURCE_MISMATCH, INVENTORY_UNRESOLVED }
    public record CompileOutcome(Optional<Program> program, Reason reason, String detail, long workConsumed) {
        public Program requireComplete() {
            return program.orElseThrow(() -> new IllegalStateException("UNKNOWN sediment program: " + reason + ": " + detail));
        }
    }
    public record Outcome(Optional<Inventory> inventory, Reason reason, String detail, long workConsumed) {
        public Inventory requireComplete() {
            return inventory.orElseThrow(() -> new IllegalStateException("UNKNOWN sediment inventory: " + reason + ": " + detail));
        }
    }
    /** Source structure is the withdrawn rock's orientation, NOT an assertion
     * that loose transported particles retain an aligned bedding fabric. */
    public record Component(String id, GeologicalMaterial sourceRock, double solidCubicMetres, double massKg) { }
    private record NodeStock(double area, List<SparseRockProvenance.Endmember> sources) {
        private NodeStock { sources = List.copyOf(sources); }
    }
    public static final class Inventory {
        private final double minX, minZ, maxX, maxZ, area, bulk, geometricSolid, solid, mass;
        private final String programFingerprint, finalGeometryFingerprint;
        private final List<Component> components;
        private Inventory(Program p, double minX, double minZ, double maxX, double maxZ,
                          SparseHistoryReconstruction.IntegratedRectangle geometry, List<Component> components,
                          double solid, double mass) {
            this.minX = minX; this.minZ = minZ; this.maxX = maxX; this.maxZ = maxZ;
            programFingerprint = p.fingerprint; finalGeometryFingerprint = p.field.fingerprint();
            area = geometry.coveredAreaSquareMetres(); bulk = geometry.sedimentBulkCubicMetres();
            geometricSolid = geometry.sedimentSolidCubicMetres(); this.components = List.copyOf(components);
            this.solid = solid; this.mass = mass;
        }
        public double minX() { return minX; }
        public double minZ() { return minZ; }
        public double maxX() { return maxX; }
        public double maxZ() { return maxZ; }
        public double coveredAreaSquareMetres() { return area; }
        public double bulkCubicMetres() { return bulk; }
        public double geometricSolidCubicMetres() { return geometricSolid; }
        public double sourcedSolidCubicMetres() { return solid; }
        public double sourcedMassKg() { return mass; }
        public double sourceMinusGeometrySolidCubicMetres() { return solid - geometricSolid; }
        public String programFingerprint() { return programFingerprint; }
        public String finalGeometryFingerprint() { return finalGeometryFingerprint; }
        public List<Component> components() { return components; }
        public boolean publicationAuthorized() { return false; }
        public boolean verticalCompositionResolved() { return false; }
    }
    private static final class Halt extends RuntimeException {
        final Reason reason;
        Halt(Reason reason, String message) { super(message); this.reason = reason; }
    }
    private static final class Work {
        final long maximum; long used;
        Work(long maximum) { this.maximum = maximum; }
        void add(long n) {
            PlanningCancellation.checkpoint();
            if (n < 0 || n > maximum - used) throw new Halt(Reason.WORK_EXHAUSTED, "Single sediment allowance exhausted");
            used += n;
        }
    }
    public static CompileOutcome compile(NaturalSparseParentPlan.Result parent, SparseRockProvenance.Evidence particles,
                                         long maximumWork) {
        Objects.requireNonNull(parent); Objects.requireNonNull(particles); PlanningCancellation.checkpoint();
        if (maximumWork < 1) throw new IllegalArgumentException("Positive sediment compilation allowance required");
        var work = new Work(maximumWork);
        if (parent.status() != NaturalSparseParentPlan.Status.COMPLETE
                || parent.evolution().geologicalRockModel().isEmpty()
                || !particles.executionFingerprint().equals(parent.evolution().fingerprint())
                || !particles.rockModelFingerprint().equals(parent.evolution().geologicalRockModel().orElseThrow().fingerprint()))
            return new CompileOutcome(Optional.empty(), Reason.SOURCE_MISMATCH, "Requires matching completed sourced evolution", 0);
        try {
            var nodes = parent.evolution().nodes();
            work.add(1L + nodes.size());
            if (particles.sedimentByNode().size() != nodes.size())
                throw new Halt(Reason.SOURCE_MISMATCH, "Particle support differs from final field");
            double tolerance = parent.plan().limits().relativeBalanceTolerance();
            double uniformPorosity = nodes.getFirst().porosity();
            var stocks = new TreeMap<String, NodeStock>();
            for (var node : nodes) {
                work.add(1);
                if (Double.doubleToLongBits(uniformPorosity) != Double.doubleToLongBits(node.porosity())) uniformPorosity = Double.NaN;
                var sources = particles.sedimentByNode().get(node.id());
                if (sources == null) throw new Halt(Reason.SOURCE_MISMATCH, "Missing sediment node");
                work.add(sources.size()); double solid = 0;
                for (var source : sources) {
                    work.add(1);
                    if (!valid(source.solidM3()) || !valid(source.massKg()) || source.rock() == null
                            || source.id() == null || source.id().isBlank())
                        throw new Halt(Reason.INVENTORY_UNRESOLVED, "Invalid sourced sediment inventory");
                    near(source.massKg(), source.solidM3() * source.rock().properties().grainDensityKgM3(), tolerance);
                    solid += source.solidM3();
                }
                near(solid, node.sedimentSolidCubicMetres(), tolerance);
                if (!Double.isFinite(node.areaSquareMetres()) || node.areaSquareMetres() <= 0)
                    throw new Halt(Reason.INVENTORY_UNRESOLVED, "Invalid nodal control area");
                stocks.put(node.id(), new NodeStock(node.areaSquareMetres(), sources));
            }
            work.add(stocks.size());
            var program = new Program(parent.reconstruction().finalField(), particles.fingerprint(), stocks, tolerance, uniformPorosity);
            PlanningCancellation.checkpoint();
            return new CompileOutcome(Optional.of(program), Reason.NONE, "PL column source inventory; no vertical mixture/native authority", work.used);
        } catch (Halt failed) {
            return new CompileOutcome(Optional.empty(), failed.reason, failed.getMessage(), work.used);
        }
    }
    public static final class Program {
        private final SparseHistoryReconstruction.FrozenField field;
        private final Map<String, NodeStock> stocks;
        private final String fingerprint, particleFingerprint;
        private final double tolerance;
        private final double uniformPorosity;
        private Program(SparseHistoryReconstruction.FrozenField field, String particles, Map<String, NodeStock> stocks, double tolerance, double uniformPorosity) {
            this.field = field; this.stocks = Collections.unmodifiableMap(new TreeMap<>(stocks));
            particleFingerprint = particles; this.tolerance = tolerance;
            this.uniformPorosity = uniformPorosity;
            fingerprint = NaturalDigests.digest(VERSION, PACKING_VERSION, field.fingerprint(), particles, Double.toString(tolerance), Double.toHexString(uniformPorosity));
        }
        public String fingerprint() { return fingerprint; }
        public String finalGeometryFingerprint() { return field.fingerprint(); }
        public String particleFingerprint() { return particleFingerprint; }
        /** Uniform constitutive packing, not a vertical source mixture or grain law. */
        public OptionalDouble uniformSedimentPorosity() { return Double.isNaN(uniformPorosity) ? OptionalDouble.empty() : OptionalDouble.of(uniformPorosity); }
        public double executedRelativeTolerance() { return tolerance; }
        public boolean publicationAuthorized() { return false; }
        public Outcome inventory(double minX, double minZ, double maxX, double maxZ, Limits limits) {
            Objects.requireNonNull(limits); PlanningCancellation.checkpoint();
            if (!Double.isFinite(minX) || !Double.isFinite(minZ) || !Double.isFinite(maxX) || !Double.isFinite(maxZ)
                    || !(maxX > minX) || !(maxZ > minZ)) throw new IllegalArgumentException("Finite positive sediment footprint required");
            var work = new Work(limits.maximumWork());
            try {
                var geometry = field.integrateRectangle(minX, minZ, maxX, maxZ, work::add, count -> {
                    if (count > limits.maximumCandidates()) throw new Halt(Reason.STRUCTURE_LIMIT, "Sediment triangle ownership exceeds allowance");
                });
                var amounts = new TreeMap<String, double[]>();
                var catalog = new TreeMap<String, GeologicalMaterial>();
                for (var entry : geometry.nodeAreas().entrySet()) {
                    work.add(1); var stock = stocks.get(entry.getKey());
                    if (stock == null) throw new Halt(Reason.SOURCE_MISMATCH, "Final geometry references foreign sediment node");
                    double factor = entry.getValue() / stock.area();
                    if (!valid(factor)) throw new Halt(Reason.INVENTORY_UNRESOLVED, "Invalid integrated basis weight");
                    for (var source : stock.sources()) {
                        work.add(1);
                        if (source.solidM3() == 0) continue;
                        var prior = catalog.get(source.id());
                        if (prior != null && !prior.equals(source.rock())) throw new Halt(Reason.SOURCE_MISMATCH, "Source identity collision");
                        if (prior == null) {
                            if (catalog.size() == limits.maximumComponents()) throw new Halt(Reason.STRUCTURE_LIMIT, "Sediment mixture ownership exceeds allowance");
                            catalog.put(source.id(), source.rock()); amounts.put(source.id(), new double[2]);
                        }
                        var amount = amounts.get(source.id());
                        amount[0] += factor * source.solidM3(); amount[1] += factor * source.massKg();
                    }
                }
                work.add(amounts.size());
                double solid = 0, mass = 0; var components = new ArrayList<Component>();
                for (var entry : amounts.entrySet()) {
                    work.add(1); var v = entry.getValue();
                    if (!valid(v[0]) || !valid(v[1])) throw new Halt(Reason.INVENTORY_UNRESOLVED, "Nonfinite mixture inventory");
                    solid += v[0]; mass += v[1];
                    components.add(new Component(entry.getKey(), catalog.get(entry.getKey()), v[0], v[1]));
                }
                near(solid, geometry.sedimentSolidCubicMetres(), tolerance);
                if (!valid(mass) || !valid(geometry.sedimentBulkCubicMetres()) || geometry.sedimentBulkCubicMetres() + tolerance < solid)
                    throw new Halt(Reason.INVENTORY_UNRESOLVED, "Sediment geometry/source inventory is not physically admissible");
                work.add(components.size());
                var inventory = new Inventory(this, minX, minZ, maxX, maxZ, geometry, components, solid, mass);
                PlanningCancellation.checkpoint();
                return new Outcome(Optional.of(inventory), Reason.NONE, "Complete-column source volumes/mass; no vertical sorting/native authority", work.used);
            } catch (Halt failed) {
                return new Outcome(Optional.empty(), failed.reason, failed.getMessage(), work.used);
            } catch (IllegalArgumentException outside) {
                return new Outcome(Optional.empty(), Reason.SUPPORT_UNKNOWN, outside.getMessage(), work.used);
            }
        }
    }
    private static boolean valid(double n) { return Double.isFinite(n) && n >= 0; }
    private static void near(double a, double b, double tolerance) {
        if (!valid(a) || !valid(b) || Math.abs(a - b) > tolerance * Math.max(1, Math.max(a, b)))
            throw new Halt(Reason.INVENTORY_UNRESOLVED, "Raw particle/geometry residual exceeds executed-model tolerance: " + a + "/" + b);
    }
}
