package com.geolab.worldgen.natural;

import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/** Separate, conditional tracer closure on an accepted scalar execution:
 * surface-first erosion, homogeneous mobile pools, coeval receiver arrivals mixed.
 * Equal mobility is explicit; grain sorting/armoring and lateral interpolation
 * are NOT supplied. The historical homogeneous-stock provenance is unchanged. */
public final class SparseSedimentStratigraphy {
    public static final String MODEL = "surface-first-equal-mobility-coeval-stratigraphy-v2";
    public static final String EXECUTOR = "accepted-transfers-snapshot-diffusion-coeval-layer-stack-v2";
    public static final String STOCK_EXECUTOR = "accepted-transfers-snapshot-diffusion-coeval-stock-trace-v1";
    private SparseSedimentStratigraphy() { }
    public record Limits(int maximumNodes, int maximumLayers, int maximumComponents, long maximumWork) {
        public Limits {
            if (maximumNodes < 1 || maximumLayers < 1 || maximumComponents < 1 || maximumWork < 1)
                throw new IllegalArgumentException("Positive stratigraphy allowances required");
        }
    }
    public record Component(String id, GeologicalMaterial sourceRock, double solidM3, double massKg) { }
    public record Arrival(String epoch, int step, int transferIndex, SparseLandscapeEvolution.TransferKind kind,
                          List<Integer> transferIndices) {
        public Arrival { transferIndices = List.copyOf(transferIndices); }
        public Arrival(String epoch, int step, int transferIndex, SparseLandscapeEvolution.TransferKind kind) {
            this(epoch, step, transferIndex, kind, List.of(transferIndex));
        }
    }
    public record Layer(Arrival arrival, double minY, double maxY, List<Component> components) {
        public Layer { components = List.copyOf(components); }
        public double solidM3() { double total = 0; for (var c : components) total += c.solidM3(); return total; }
        public double massKg() { double total = 0; for (var c : components) total += c.massKg(); return total; }
    }
    /** Stock and chronology only; no absolute-double contact or vertical-slice authority. */
    public record StockLayer(Arrival arrival, List<Component> components) {
        public StockLayer { components = List.copyOf(components); }
    }
    public record StockColumn(String nodeId, double areaSquareMetres, double porosity, double bedrockY,
                              double executedSurfaceY, List<StockLayer> layers) {
        public StockColumn { layers = List.copyOf(layers); }
    }
    public static final class StockProgram {
        private final String execution, rockModel, fingerprint;
        private final Map<String, StockColumn> columns;
        private final Map<String, List<Component>> mobile, exports;
        private final Ledger ledger;
        private final SparseRockProvenance.Evidence inventory;
        private StockProgram(SparseLandscapeEvolution.Result source, Map<String, StockColumn> columns,
                             Map<String, List<Component>> mobile, Map<String, List<Component>> exports,
                             Ledger ledger, SparseRockProvenance.Evidence inventory) {
            execution = source.fingerprint(); rockModel = source.geologicalRockModel().orElseThrow().fingerprint();
            this.columns = Collections.unmodifiableMap(new TreeMap<>(columns)); this.mobile = immutable(mobile); this.exports = immutable(exports);
            this.ledger = ledger; this.inventory = inventory;
            fingerprint = NaturalDigests.digest(MODEL, STOCK_EXECUTOR, execution, rockModel, this.columns.toString(), inventory.fingerprint());
        }
        public String fingerprint() { return fingerprint; }
        public String executionFingerprint() { return execution; }
        public String rockModelFingerprint() { return rockModel; }
        public Map<String, StockColumn> columns() { return columns; }
        public Map<String, List<Component>> mobileByNode() { return mobile; }
        public Map<String, List<Component>> exportsByPort() { return exports; }
        public Ledger ledger() { return ledger; }
        public SparseRockProvenance.Evidence sourceInventoryEvidence() { return inventory; }
        public boolean absoluteHeightProjectionResolved() { return false; }
        public boolean grainSortingResolved() { return false; }
        public boolean lateralInterpolationResolved() { return false; }
        public boolean hydrodynamicFeedbackResolved() { return false; }
        public boolean publicationAuthorized() { return false; }
    }
    public record StockOutcome(Optional<StockProgram> program, String reason, String detail, long workConsumed) {
        public StockProgram requireComplete() { return program.orElseThrow(() -> new IllegalStateException("UNKNOWN sediment stock trace: " + reason + ": " + detail)); }
    }
    public record Ledger(double detachedSolidM3, double detachedMassKg, double sedimentSolidM3,
                         double sedimentMassKg, double mobileSolidM3, double mobileMassKg,
                         double exportedSolidM3, double exportedMassKg, double solidResidualM3,
                         double massResidualKg, double transferRoundingBoundM3) { }
    public record QueryLimits(int maximumLayers, int maximumComponents, long maximumWork) {
        public QueryLimits {
            if (maximumLayers < 1 || maximumComponents < 1 || maximumWork < 1) throw new IllegalArgumentException("Positive vertical-query allowances required");
        }
    }
    public record LayerSlice(Arrival arrival, double minY, double maxY, List<Component> components) {
        public LayerSlice { components = List.copyOf(components); }
    }
    public record Slice(String programFingerprint, String nodeId, double minY, double maxY,
                        double bulkM3, double solidM3, double massKg, double packingResidualM3,
                        List<LayerSlice> layers, List<Component> components) {
        public Slice { layers = List.copyOf(layers); components = List.copyOf(components); }
        public boolean grainSortingResolved() { return false; }
        public boolean nativeRepresentationResolved() { return false; }
        public boolean publicationAuthorized() { return false; }
    }
    public record SliceOutcome(Optional<Slice> slice, String reason, long workConsumed) {
        public Slice requireComplete() { return slice.orElseThrow(() -> new IllegalStateException("UNKNOWN stratigraphy slice: " + reason)); }
    }
    public static final class Column {
        private final String node;
        private final double area, porosity, bed, executedSurface, representedSurface;
        private final List<Layer> layers;
        private Column(SparseLandscapeEvolution.NodeState state, List<Layer> layers, double representedSurface) {
            node = state.id(); area = state.areaSquareMetres(); porosity = state.porosity(); bed = state.bedrockYMetres();
            executedSurface = state.surfaceYMetres(); this.representedSurface = representedSurface; this.layers = List.copyOf(layers);
        }
        public String nodeId() { return node; }
        public double areaSquareMetres() { return area; }
        public double porosity() { return porosity; }
        public double bedrockY() { return bed; }
        public double executedSurfaceY() { return executedSurface; }
        public double representedSurfaceY() { return representedSurface; }
        public double surfaceResidualMetres() { return representedSurface - executedSurface; }
        public List<Layer> layers() { return layers; }
    }
    public static final class Program {
        private final String execution, rockModel, fingerprint;
        private final Map<String, Column> columns;
        private final Map<String, List<Component>> mobile, exports;
        private final Ledger ledger;
        private final SparseRockProvenance.Evidence inventory;
        private Program(SparseLandscapeEvolution.Result source, Map<String, Column> columns,
                        Map<String, List<Component>> mobile, Map<String, List<Component>> exports, Ledger ledger,
                        SparseRockProvenance.Evidence inventory) {
            execution = source.fingerprint(); rockModel = source.geologicalRockModel().orElseThrow().fingerprint();
            this.columns = Collections.unmodifiableMap(new TreeMap<>(columns)); this.mobile = immutable(mobile); this.exports = immutable(exports);
            this.ledger = ledger; this.inventory = inventory;
            var identity = new StringBuilder();
            this.columns.forEach((id, c) -> identity.append(id).append('/').append(Double.toHexString(c.area))
                    .append('/').append(Double.toHexString(c.porosity)).append('/').append(Double.toHexString(c.bed))
                    .append('/').append(Double.toHexString(c.executedSurface)).append('/').append(c.layers).append(';'));
            fingerprint = NaturalDigests.digest(MODEL, EXECUTOR, execution, rockModel, identity.toString(), inventory.fingerprint());
        }
        public String fingerprint() { return fingerprint; }
        public String executionFingerprint() { return execution; }
        public String rockModelFingerprint() { return rockModel; }
        public Map<String, Column> columns() { return columns; }
        public Map<String, List<Component>> mobileByNode() { return mobile; }
        public Map<String, List<Component>> exportsByPort() { return exports; }
        public Ledger ledger() { return ledger; }
        /** Common aggregate carrier, NOT a claim that legacy verify() ran or
         * that whole-bed homogeneous mixing was used. Identity binds THIS law. */
        public SparseRockProvenance.Evidence sourceInventoryEvidence() { return inventory; }
        public boolean grainSortingResolved() { return false; }
        public boolean lateralInterpolationResolved() { return false; }
        public boolean hydrodynamicFeedbackResolved() { return false; }
        public boolean publicationAuthorized() { return false; }
        /** Entire requested slab must be inside this executed NODAL column.
         * No projection onto an arbitrary x/z, rock, air or adjacent cell. */
        public SliceOutcome slice(String nodeId, double minY, double maxY, QueryLimits limits) {
            Objects.requireNonNull(nodeId); Objects.requireNonNull(limits); PlanningCancellation.checkpoint();
            if (!Double.isFinite(minY) || !Double.isFinite(maxY) || minY >= maxY) throw new IllegalArgumentException("Finite positive vertical slab required");
            var column = columns.get(nodeId);
            if (column == null || minY < column.bed || maxY > column.representedSurface)
                return new SliceOutcome(Optional.empty(), "OUTSIDE_SOURCED_COLUMN", 0);
            var work = new Work(limits.maximumWork());
            try {
                int low = 0, high = column.layers.size();
                while (low < high) {
                    work.add(1); int mid = (low + high) >>> 1;
                    if (column.layers.get(mid).maxY() <= minY) low = mid + 1; else high = mid;
                }
                var parts = new ArrayList<LayerSlice>(); var totals = new TreeMap<String, Component>();
                double solid = 0, mass = 0;
                for (int i = low; i < column.layers.size(); i++) {
                    work.add(1); var layer = column.layers.get(i); if (layer.minY() >= maxY) break;
                    if (parts.size() == limits.maximumLayers()) throw new Halt("STRUCTURE_LIMIT", "Slice layer ownership exceeds allowance");
                    double bottom = Math.max(minY, layer.minY()), top = Math.min(maxY, layer.maxY());
                    double factor = bottom == layer.minY() && top == layer.maxY() ? 1 : (top - bottom) / (layer.maxY() - layer.minY());
                    var components = new ArrayList<Component>(); work.add(layer.components().size());
                    for (var c : layer.components()) {
                        work.add(1); double s = c.solidM3() * factor, m = c.massKg() * factor;
                        if (!Double.isFinite(s) || !Double.isFinite(m) || factor <= 0 || factor > 1 || s <= 0 || m <= 0)
                            throw new Halt("NUMERICAL_UNRESOLVED", "Positive sliced component cannot be represented");
                        var part = new Component(c.id(), c.sourceRock(), s, m); components.add(part); solid += s; mass += m;
                        var previous = totals.get(c.id());
                        if (previous == null) {
                            if (totals.size() == limits.maximumComponents()) throw new Halt("STRUCTURE_LIMIT", "Slice mixture ownership exceeds allowance");
                            totals.put(c.id(), part);
                        } else totals.put(c.id(), new Component(c.id(), c.sourceRock(), previous.solidM3() + s, previous.massKg() + m));
                    }
                    parts.add(new LayerSlice(layer.arrival(), bottom, top, components));
                }
                double bulk = (maxY - minY) * column.area;
                if (parts.isEmpty() || !Double.isFinite(bulk) || !Double.isFinite(solid) || !Double.isFinite(mass))
                    throw new Halt("NUMERICAL_UNRESOLVED", "Empty/nonfinite sourced slice");
                work.add(1L + parts.size() + totals.size());
                var result = new Slice(fingerprint, nodeId, minY, maxY, bulk, solid, mass, bulk * (1 - column.porosity) - solid, parts, new ArrayList<>(totals.values()));
                PlanningCancellation.checkpoint(); return new SliceOutcome(Optional.of(result), "NONE", work.used);
            } catch (Halt halted) { return new SliceOutcome(Optional.empty(), halted.reason, work.used); }
        }
    }
    public record Outcome(Optional<Program> program, String reason, String detail, long workConsumed) {
        public Program requireComplete() { return program.orElseThrow(() -> new IllegalStateException("UNKNOWN sediment stratigraphy: " + reason + ": " + detail)); }
    }
    private static Map<String, List<Component>> immutable(Map<String, List<Component>> input) {
        var result = new TreeMap<String, List<Component>>(); input.forEach((id, values) -> result.put(id, List.copyOf(values)));
        return Collections.unmodifiableMap(result);
    }
    private static final class Halt extends RuntimeException {
        final String reason;
        Halt(String reason, String detail) { super(detail); this.reason = reason; }
    }
    private static final class Work {
        final long maximum; long used;
        Work(long maximum) { this.maximum = maximum; }
        void add(long amount) {
            PlanningCancellation.checkpoint();
            if (amount < 0 || amount > maximum - used) throw new Halt("WORK_EXHAUSTED", "One stratigraphy allowance exhausted");
            used += amount;
        }
    }
    private static final class Pool {
        final TreeMap<String, Double> amounts = new TreeMap<>();
    }
    private record Deposit(Arrival arrival, Pool pool) { }
    private record CutKey(String epoch, int step, String node) { }
    private static final class Replay {
        final SparseLandscapeEvolution.Result source;
        final Limits limits; final Work work; final double tolerance;
        final TreeMap<String, GeologicalMaterial> catalog = new TreeMap<>();
        final TreeMap<String, ArrayList<Deposit>> beds = new TreeMap<>();
        final TreeMap<String, Pool> mobile = new TreeMap<>(), exports = new TreeMap<>();
        final TreeMap<String, Double> latestRock = new TreeMap<>();
        final TreeMap<CutKey, SparseRockModel.Withdrawal> cuts = new TreeMap<>(Comparator.comparing(CutKey::epoch).thenComparingInt(CutKey::step).thenComparing(CutKey::node));
        int retainedLayers;
        double detachedSolid, detachedMass, rounding;
        Replay(SparseLandscapeEvolution.Result source, Limits limits, Work work, double tolerance) {
            this.source = source; this.limits = limits; this.work = work; this.tolerance = tolerance;
        }
        void replay() {
            work.add(source.initialNodes().size());
            if (source.initialNodes().size() > limits.maximumNodes()) throw new Halt("STRUCTURE_LIMIT", "Node ownership exceeds allowance");
            for (var node : source.initialNodes()) {
                work.add(1);
                if (node.sedimentSolidCubicMetres() != 0 || node.mobileSolidCubicMetres() != 0)
                    throw new Halt("UNSOURCED_INITIAL_STOCK", "Initial sediment/mobile stock needs declared strata");
                beds.put(node.id(), new ArrayList<>()); mobile.put(node.id(), new Pool()); latestRock.put(node.id(), node.bedrockYMetres());
            }
            for (var cut : source.geologicalWithdrawals()) {
                work.add(1);
                if (cuts.putIfAbsent(new CutKey(cut.epoch(), cut.step(), cut.nodeId()), cut) != null)
                    throw new Halt("DUPLICATE_WITHDRAWAL", "One withdrawal per node/accepted step required");
                for (var particle : cut.particles()) {
                    work.add(1); var previous = catalog.get(particle.componentId());
                    if (previous == null) {
                        if (catalog.size() == limits.maximumComponents()) throw new Halt("STRUCTURE_LIMIT", "Source catalog exceeds allowance");
                        catalog.put(particle.componentId(), particle.rock());
                    } else if (!previous.equals(particle.rock())) throw new Halt("FOREIGN_COMPONENT", "Source identity collision");
                }
            }
            var transfers = source.transfers();
            for (int i = 0; i < transfers.size();) {
                work.add(1); var transfer = transfers.get(i);
                if (transfer.kind() == SparseLandscapeEvolution.TransferKind.HILLSLOPE) {
                    int end = i + 1;
                    while (end < transfers.size()) {
                        work.add(1); var next = transfers.get(end);
                        if (next.kind() != transfer.kind() || next.step() != transfer.step() || !next.epochId().equals(transfer.epochId())) break;
                        end++;
                    }
                    // The scalar diffusion operator computes every donor flux
                    // from the pre-step bed, then applies all changes together.
                    // Remove each donor's TOTAL surface stock before splitting
                    // that mixture over faces; face order must not select layers.
                    var outgoing = new TreeMap<String, Double>(); var faces = new TreeMap<String, Integer>();
                    for (int j = i; j < end; j++) {
                        work.add(1); var t = transfers.get(j);
                        outgoing.merge(t.fromId(), t.solidCubicMetres(), Double::sum);
                        faces.merge(t.fromId(), 1, Integer::sum);
                    }
                    var donorPools = new TreeMap<String, Pool>(); work.add(outgoing.size());
                    outgoing.forEach((node, amount) -> donorPools.put(node, removeBed(node, amount)));
                    var arrivals = new TreeMap<String, Pool>(); var arrivalIndices = new TreeMap<String, ArrayList<Integer>>(); work.add(end - i);
                    for (int j = i; j < end; j++) {
                        var t = transfers.get(j); work.add(1);
                        var donor = donorPools.get(t.fromId()); int remainingFaces = faces.merge(t.fromId(), -1, Integer::sum);
                        double amount = t.solidCubicMetres();
                        if (remainingFaces == 0) {
                            amount = sum(donor); near(amount, t.solidCubicMetres(), "Last diffusion face differs from accepted scalar transfer");
                            rounding += Math.abs(amount - t.solidCubicMetres());
                        }
                        var destination = arrivals.computeIfAbsent(t.toId(), key -> new Pool());
                        merge(destination, take(donor, amount));
                        arrivalIndices.computeIfAbsent(t.toId(), key -> new ArrayList<>()).add(j);
                    }
                    // Simultaneous faces have no resolved vertical chronology.
                    // One receiver/step is one mixed layer, never face-order strata.
                    for (var entry : arrivals.entrySet()) {
                        var indices = arrivalIndices.get(entry.getKey()); work.add(1L + indices.size());
                        deposit(entry.getKey(), new Arrival(transfer.epochId(), transfer.step(), indices.getFirst(), transfer.kind(), indices), entry.getValue());
                    }
                    i = end; continue;
                }
                switch (transfer.kind()) {
                    case BEDROCK_DETACHMENT -> {
                        var cut = cuts.remove(new CutKey(transfer.epochId(), transfer.step(), transfer.fromId()));
                        if (cut == null || !Objects.equals(latestRock.get(cut.nodeId()), cut.beforeY())) throw new Halt("UNSOURCED_CUT", "Missing ordered geological withdrawal");
                        near(transfer.solidCubicMetres(), cut.solidM3(), "Withdrawal/transfer mismatch"); latestRock.put(cut.nodeId(), cut.afterY());
                        for (var p : cut.particles()) {
                            work.add(1); credit(pool(mobile, cut.nodeId()), p.componentId(), p.solidM3());
                            detachedSolid += p.solidM3(); detachedMass += p.massKg();
                        }
                    }
                    case BEDROCK_SLOPE_FAILURE -> {
                        throw new Halt("UNSOURCED_FAILURE",
                                "Dry failure requires a particle-resolved geological withdrawal model");
                    }
                    case SEDIMENT_ENTRAINMENT -> merge(pool(mobile, transfer.fromId()), removeBed(transfer.fromId(), transfer.solidCubicMetres()));
                    case STREAM_TRANSPORT -> merge(pool(mobile, transfer.toId()), take(pool(mobile, transfer.fromId()), transfer.solidCubicMetres()));
                    case DEPOSITION -> deposit(transfer.toId(), arrival(transfer, i), take(pool(mobile, transfer.toId()), transfer.solidCubicMetres()));
                    case BOUNDARY_EXPORT -> {
                        if (!exports.containsKey(transfer.toId())) { work.add(1); exports.put(transfer.toId(), new Pool()); }
                        merge(exports.get(transfer.toId()), take(pool(mobile, transfer.fromId()), transfer.solidCubicMetres()));
                    }
                    case BOUNDARY_IMPORT -> throw new Halt("UNSOURCED_IMPORT", "Imported particles need their own source/grain history");
                    default -> throw new IllegalStateException("Unexpected transfer kind");
                }
                i++;
            }
            if (!cuts.isEmpty()) throw new Halt("UNCONSUMED_WITHDRAWAL", "Geological cut has no matching accepted transfer");
        }
        Program run() {
            replay();
            var columns = new TreeMap<String, Column>(); double solid = 0, mass = 0;
            for (var node : source.nodes()) {
                work.add(1); near(latestRock.get(node.id()), node.bedrockYMetres(), "Final bedrock differs from source history");
                var layers = new ArrayList<Layer>(); double height = node.bedrockYMetres(), nodeSolid = 0;
                for (var deposit : bed(node.id())) {
                    work.add(1); var components = freeze(deposit.pool()); double amount = sum(deposit.pool());
                    double thickness = amount / (node.areaSquareMetres() * (1 - node.porosity()));
                    double high = height + thickness;
                    if (!Double.isFinite(high) || high <= height) throw new Halt("HEIGHT_UNRESOLVED",
                            "Positive layer has no representable thickness: node=" + node.id() + " transfer=" + deposit.arrival().transferIndex()
                                    + " solid_m3=" + Double.toHexString(amount) + " thickness_m=" + Double.toHexString(thickness)
                                    + " low_y=" + Double.toHexString(height) + " ulp_y=" + Double.toHexString(Math.ulp(height)));
                    layers.add(new Layer(deposit.arrival(), height, high, components)); height = high; nodeSolid += amount;
                    solid += amount; mass += mass(components);
                }
                near(nodeSolid, source.sedimentSolidCubicMetres(node.id()), "Layer stock differs from executed sediment");
                near(nodeSolid, node.sedimentSolidCubicMetres(), "Layer stock differs from executed geometry");
                near(height - node.bedrockYMetres(), node.sedimentBulkThicknessMetres(), "Layer thickness differs from executed packing");
                near(sum(pool(mobile, node.id())), node.mobileSolidCubicMetres(), "Final mobile differs from execution");
                columns.put(node.id(), new Column(node, layers, height));
            }
            var mobileFrozen = freeze(mobile); var exportFrozen = freeze(exports);
            double mobileSolid = solid(mobileFrozen), mobileMass = mass(mobileFrozen), exportSolid = solid(exportFrozen), exportMass = mass(exportFrozen);
            var ledger = new Ledger(detachedSolid, detachedMass, solid, mass, mobileSolid, mobileMass, exportSolid, exportMass,
                    detachedSolid - solid - mobileSolid - exportSolid, detachedMass - mass - mobileMass - exportMass, rounding);
            near(detachedSolid, source.solidBalance().detachedBedrockCubicMetres(), "Detached ledger differs");
            near(exportSolid, source.solidBalance().exportedCubicMetres(), "Export ledger differs");
            near(ledger.solidResidualM3(), 0, detachedSolid, "Solid residual"); near(ledger.massResidualKg(), 0, detachedMass, "Mass residual");
            if (!Double.isFinite(rounding) || rounding > tolerance * Math.max(1, detachedSolid)) throw new Halt("ROUNDING_UNRESOLVED", "Transfer rounding exceeds executed tolerance");
            var inventory = inventory(columns, Column::layers, Layer::components, mobileFrozen, exportFrozen, ledger, EXECUTOR);
            work.add(1L + columns.size() + retainedLayers);
            PlanningCancellation.checkpoint(); return new Program(source, columns, mobileFrozen, exportFrozen, ledger, inventory);
        }
        StockProgram runStocks() {
            replay();
            var columns = new TreeMap<String, StockColumn>(); double solid = 0, mass = 0;
            for (var node : source.nodes()) {
                work.add(1); near(latestRock.get(node.id()), node.bedrockYMetres(), "Final bedrock differs from source history");
                var layers = new ArrayList<StockLayer>(); double nodeSolid = 0, relativeBulk = 0;
                for (var deposit : bed(node.id())) {
                    work.add(1); var components = freeze(deposit.pool()); double amount = sum(deposit.pool());
                    double thickness = amount / (node.areaSquareMetres() * (1 - node.porosity()));
                    if (!Double.isFinite(thickness) || thickness <= 0)
                        throw new Halt("RELATIVE_THICKNESS_UNRESOLVED", "Positive retained stock has no finite positive relative thickness");
                    layers.add(new StockLayer(deposit.arrival(), components)); nodeSolid += amount; relativeBulk += thickness;
                    solid += amount; mass += mass(components);
                }
                near(nodeSolid, source.sedimentSolidCubicMetres(node.id()), "Layer stock differs from executed sediment");
                near(nodeSolid, node.sedimentSolidCubicMetres(), "Layer stock differs from executed geometry");
                near(relativeBulk, node.sedimentBulkThicknessMetres(), "Relative layer thickness differs from executed packing");
                near(sum(pool(mobile, node.id())), node.mobileSolidCubicMetres(), "Final mobile differs from execution");
                columns.put(node.id(), new StockColumn(node.id(), node.areaSquareMetres(), node.porosity(), node.bedrockYMetres(), node.surfaceYMetres(), layers));
            }
            var mobileFrozen = freeze(mobile); var exportFrozen = freeze(exports);
            double mobileSolid = solid(mobileFrozen), mobileMass = mass(mobileFrozen), exportSolid = solid(exportFrozen), exportMass = mass(exportFrozen);
            var ledger = new Ledger(detachedSolid, detachedMass, solid, mass, mobileSolid, mobileMass, exportSolid, exportMass,
                    detachedSolid - solid - mobileSolid - exportSolid, detachedMass - mass - mobileMass - exportMass, rounding);
            near(detachedSolid, source.solidBalance().detachedBedrockCubicMetres(), "Detached ledger differs");
            near(exportSolid, source.solidBalance().exportedCubicMetres(), "Export ledger differs");
            near(ledger.solidResidualM3(), 0, detachedSolid, "Solid residual"); near(ledger.massResidualKg(), 0, detachedMass, "Mass residual");
            if (!Double.isFinite(rounding) || rounding > tolerance * Math.max(1, detachedSolid)) throw new Halt("ROUNDING_UNRESOLVED", "Transfer rounding exceeds executed tolerance");
            var inventory = inventory(columns, StockColumn::layers, StockLayer::components, mobileFrozen, exportFrozen, ledger, STOCK_EXECUTOR);
            work.add(1L + columns.size() + retainedLayers);
            PlanningCancellation.checkpoint(); return new StockProgram(source, columns, mobileFrozen, exportFrozen, ledger, inventory);
        }
        <C, L> SparseRockProvenance.Evidence inventory(Map<String, C> columns, java.util.function.Function<C, List<L>> layers,
                                               java.util.function.Function<L, List<Component>> components, Map<String, List<Component>> mobile,
                                               Map<String, List<Component>> exports, Ledger ledger, String executor) {
            var sediment = new TreeMap<String, List<SparseRockProvenance.Endmember>>(); work.add(columns.size());
            for (var entry : columns.entrySet()) {
                var totals = new TreeMap<String, Double>();
                for (var layer : layers.apply(entry.getValue())) for (var c : components.apply(layer)) { work.add(1); totals.merge(c.id(), c.solidM3(), Double::sum); }
                var values = new ArrayList<SparseRockProvenance.Endmember>(); work.add(totals.size());
                for (var t : totals.entrySet()) {
                    work.add(1); var rock = catalog.get(t.getKey());
                    values.add(new SparseRockProvenance.Endmember(t.getKey(), rock, t.getValue(), t.getValue() * rock.properties().grainDensityKgM3()));
                }
                sediment.put(entry.getKey(), List.copyOf(values));
            }
            var mobileInventory = inventory(mobile); var exportInventory = inventory(exports);
            var l = new SparseRockProvenance.Ledger(ledger.detachedSolidM3(), ledger.detachedMassKg(), ledger.sedimentSolidM3(),
                    ledger.sedimentMassKg(), ledger.mobileSolidM3(), ledger.mobileMassKg(), ledger.exportedSolidM3(), ledger.exportedMassKg(),
                    ledger.solidResidualM3(), ledger.massResidualKg(), ledger.transferRoundingBoundM3());
            String fingerprint = NaturalDigests.digest(MODEL, executor, source.fingerprint(), source.geologicalRockModel().orElseThrow().fingerprint(),
                    sediment.toString(), mobileInventory.toString(), exportInventory.toString(), l.toString());
            work.add(1L + sediment.size() + mobileInventory.size() + exportInventory.size());
            return new SparseRockProvenance.Evidence(source.fingerprint(), source.geologicalRockModel().orElseThrow().fingerprint(),
                    fingerprint, sediment, mobileInventory, exportInventory, l);
        }
        Map<String, List<SparseRockProvenance.Endmember>> inventory(Map<String, List<Component>> stocks) {
            var result = new TreeMap<String, List<SparseRockProvenance.Endmember>>(); work.add(stocks.size());
            stocks.forEach((id, sources) -> {
                var values = new ArrayList<SparseRockProvenance.Endmember>(); work.add(sources.size());
                for (var c : sources) { work.add(1); values.add(new SparseRockProvenance.Endmember(c.id(), c.sourceRock(), c.solidM3(), c.massKg())); }
                result.put(id, List.copyOf(values));
            }); return result;
        }
        Arrival arrival(SparseLandscapeEvolution.Transfer t, int index) { return new Arrival(t.epochId(), t.step(), index, t.kind()); }
        Pool pool(Map<String, Pool> map, String node) { var p = map.get(node); if (p == null) throw new Halt("FOREIGN_NODE", "Unknown pool " + node); return p; }
        ArrayList<Deposit> bed(String node) { var b = beds.get(node); if (b == null) throw new Halt("FOREIGN_NODE", "Unknown bed " + node); return b; }
        void deposit(String node, Arrival arrival, Pool value) {
            if (sum(value) == 0) return;
            var target = bed(node); work.add(1);
            if (retainedLayers == limits.maximumLayers()) throw new Halt("STRUCTURE_LIMIT", "Retained layer allowance exhausted");
            target.add(new Deposit(arrival, value)); retainedLayers++;
        }
        Pool removeBed(String node, double requested) {
            var target = new Pool(); var bed = bed(node); double remaining = requested;
            while (remaining > 0 && !bed.isEmpty()) {
                work.add(1); var top = bed.getLast(); double available = sum(top.pool()), amount = Math.min(remaining, available);
                merge(target, take(top.pool(), amount)); remaining -= amount;
                if (top.pool().amounts.isEmpty()) { bed.removeLast(); retainedLayers--; }
            }
            if (remaining > tolerance * Math.max(1, requested)) throw new Halt("SOURCE_OVERDRAW", "Surface erosion exceeds available layers");
            rounding += remaining; return target;
        }
        double sum(Pool p) { double amount = 0; for (double n : p.amounts.values()) { work.add(1); amount += n; } return amount; }
        void credit(Pool target, String id, double amount) {
            work.add(1);
            if (!Double.isFinite(amount) || amount < 0 || !catalog.containsKey(id)) throw new Halt("NONFINITE_OR_UNBALANCED", "Invalid sourced credit");
            if (amount == 0) return;
            double before = target.amounts.getOrDefault(id, 0d), after = before + amount;
            if (!Double.isFinite(after)) throw new Halt("NONFINITE_OR_UNBALANCED", "Nonfinite source stock");
            rounding += Math.abs((after - before) - amount); target.amounts.put(id, after);
        }
        void merge(Pool target, Pool values) { for (var e : values.amounts.entrySet()) credit(target, e.getKey(), e.getValue()); }
        Pool take(Pool source, double requested) {
            work.add(1); var result = new Pool(); double available = sum(source);
            if (!Double.isFinite(requested) || requested < 0 || requested > available + tolerance * Math.max(1, available)) throw new Halt("SOURCE_OVERDRAW", "Transfer exceeds available particles");
            double amount = Math.min(requested, available); rounding += requested - amount;
            if (amount == available) {
                work.add(source.amounts.size()); result.amounts.putAll(source.amounts); source.amounts.clear(); return result;
            }
            double remaining = amount; int index = 0, size = source.amounts.size(); var remove = new ArrayList<String>();
            for (var e : source.amounts.entrySet()) {
                work.add(1); double before = e.getValue();
                double part = Math.min(remaining, ++index == size ? Math.min(before, remaining) : Math.min(before, amount * (before / available)));
                double after = before - part; rounding += Math.abs((before - after) - part);
                e.setValue(after); if (after == 0) remove.add(e.getKey()); credit(result, e.getKey(), part); remaining -= part;
            }
            work.add(remove.size()); remove.forEach(source.amounts::remove); rounding += Math.abs(remaining); return result;
        }
        List<Component> freeze(Pool pool) {
            var list = new ArrayList<Component>(); work.add(pool.amounts.size());
            for (var e : pool.amounts.entrySet()) {
                work.add(1); var rock = catalog.get(e.getKey()); double mass = e.getValue() * rock.properties().grainDensityKgM3();
                if (!Double.isFinite(mass) || e.getValue() <= 0) throw new Halt("NONFINITE_OR_UNBALANCED", "Invalid frozen component");
                list.add(new Component(e.getKey(), rock, e.getValue(), mass));
            }
            return List.copyOf(list);
        }
        Map<String, List<Component>> freeze(Map<String, Pool> pools) {
            var values = new TreeMap<String, List<Component>>(); work.add(pools.size());
            pools.forEach((id, pool) -> values.put(id, freeze(pool))); return values;
        }
        void near(double a, double b, String detail) { near(a, b, Math.max(Math.abs(a), Math.abs(b)), detail); }
        void near(double a, double b, double scale, String detail) {
            if (!Double.isFinite(a) || !Double.isFinite(b) || Math.abs(a - b) > tolerance * Math.max(1, Math.abs(scale)))
                throw new Halt("NONFINITE_OR_UNBALANCED", detail + ": " + a + " != " + b);
        }
    }
    public static Outcome compile(SparseLandscapeEvolution.Result source, SparseLandscapeEvolution.Plan plan, Limits limits) {
        Objects.requireNonNull(source); Objects.requireNonNull(plan); Objects.requireNonNull(limits); PlanningCancellation.checkpoint();
        if (source.status() != SparseLandscapeEvolution.Status.COMPLETE || source.geologicalRockModel().isEmpty() || !source.planFingerprint().equals(plan.fingerprint()))
            return new Outcome(Optional.empty(), "INCOMPLETE_OR_FOREIGN", "Requires matching completed sourced evolution", 0);
        if ((long) source.transfers().size() + source.geologicalWithdrawals().size() > limits.maximumWork())
            return new Outcome(Optional.empty(), "WORK_EXHAUSTED", "Trace exceeds allowance before indexing", 0);
        var work = new Work(limits.maximumWork());
        try {
            var program = new Replay(source, limits, work, plan.limits().relativeBalanceTolerance()).run(); PlanningCancellation.checkpoint();
            return new Outcome(Optional.of(program), "NONE", "Separate surface-first equal-mobility tracer law; no grains/lateral/native authority", work.used);
        } catch (Halt failed) { return new Outcome(Optional.empty(), failed.reason, failed.getMessage(), work.used); }
    }
    /** Explicit opt-in stock executor; never a fallback for a failed legacy height projection. */
    public static StockOutcome compileStocks(SparseLandscapeEvolution.Result source, SparseLandscapeEvolution.Plan plan, Limits limits) {
        Objects.requireNonNull(source); Objects.requireNonNull(plan); Objects.requireNonNull(limits); PlanningCancellation.checkpoint();
        if (source.status() != SparseLandscapeEvolution.Status.COMPLETE || source.geologicalRockModel().isEmpty() || !source.planFingerprint().equals(plan.fingerprint()))
            return new StockOutcome(Optional.empty(), "INCOMPLETE_OR_FOREIGN", "Requires matching completed sourced evolution", 0);
        if ((long) source.transfers().size() + source.geologicalWithdrawals().size() > limits.maximumWork())
            return new StockOutcome(Optional.empty(), "WORK_EXHAUSTED", "Trace exceeds allowance before indexing", 0);
        var work = new Work(limits.maximumWork());
        try {
            var program = new Replay(source, limits, work, plan.limits().relativeBalanceTolerance()).runStocks(); PlanningCancellation.checkpoint();
            return new StockOutcome(Optional.of(program), "NONE", "Stock/arrival trace only; no absolute heights, grains/lateral/native authority", work.used);
        } catch (Halt failed) { return new StockOutcome(Optional.empty(), failed.reason, failed.getMessage(), work.used); }
    }
    private static double mass(List<Component> values) { double total = 0; for (var v : values) total += v.massKg(); return total; }
    private static double solid(Map<String, List<Component>> values) { double total = 0; for (var list : values.values()) for (var v : list) total += v.solidM3(); return total; }
    private static double mass(Map<String, List<Component>> values) { double total = 0; for (var list : values.values()) total += mass(list); return total; }
}
