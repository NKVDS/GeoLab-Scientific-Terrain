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

/** Explicit chronological PL wedge reconstruction, not an inferred natural
 * depositional geometry or a grain model. Full-layer footprint integration is
 * linear; a partial-height footprint is NOT a point-column query. */
public final class SparseSpatialSedimentStratigraphy {
    public static final String MODEL = "chronological-pl-source-areal-sediment-wedges-v1";
    public static final String EXECUTOR = "original-basis-sparse-event-layer-query-v1";
    public static final String STOCK_EXECUTOR = "original-basis-stock-trace-sparse-event-layer-query-v1";
    public static final String FOOTPRINT_SLAB_QUERY = "conservative-full-or-horizontal-contact-sediment-slab-v1";
    public static final String CERTIFIED_SLAB_QUERY = "exact-clipped-pl-bernstein-source-slab-enclosure-v1";
    public static final String CERTIFIED_MOMENT_QUERY = "exact-clipped-pl-positive-basis-moment-source-slab-enclosure-v1";
    public static final String EXACT_GEOMETRY_QUERY = "exact-bulk-positive-moment-source-slab-receipts-v1";
    public static final String SOURCE_PHASE_ALIGNMENT_QUERY = "exact-common-bed-ordered-contact-symmetric-difference-v1";
    private SparseSpatialSedimentStratigraphy() { }
    public record Limits(int maximumNodes, int maximumLayers, int maximumEntries, long maximumWork) {
        public Limits {
            if (maximumNodes < 1 || maximumLayers < 1 || maximumEntries < 1 || maximumWork < 1)
                throw new IllegalArgumentException("Positive spatial-strata allowances required");
        }
    }
    public record QueryLimits(int maximumCandidates, int maximumLayers, int maximumEntries, long maximumWork) {
        public QueryLimits {
            if (maximumCandidates < 1 || maximumLayers < 1 || maximumEntries < 1 || maximumWork < 1)
                throw new IllegalArgumentException("Positive spatial-strata query allowances required");
        }
    }
    public record Event(String epoch, int step, SparseLandscapeEvolution.TransferKind kind, int firstAcceptedTransfer) { }
    /** Per square metre of horizontal footprint, NOT a whole-volume stock.
     * Source rock structure is provenance, not aligned loose-sediment fabric. */
    public record ArealSource(String id, GeologicalMaterial sourceRock, double solidMetres, double massKgPerSquareMetre) { }
    record NodeLayer(Event event, double bulkMetres, List<ArealSource> sources) {
        NodeLayer { sources = List.copyOf(sources); }
    }
    record NodeColumn(double area, double bedrockY, List<NodeLayer> layers) {
        NodeColumn { layers = List.copyOf(layers); }
    }
    private record EventKey(String epoch, int step, SparseLandscapeEvolution.TransferKind kind) { }
    public record PointLayer(Event event, double minY, double maxY, double bulkMetres,
                             List<ArealSource> sources) {
        public PointLayer { sources = List.copyOf(sources); }
    }
    public record Column(String programFingerprint, double x, double z, String triangleId,
                         double bedrockY, double representedSurfaceY, double geometricSurfaceY,
                         double sourcedSolidMetres, double geometricSolidMetres, List<PointLayer> layers) {
        public Column { layers = List.copyOf(layers); }
        public double surfaceResidualMetres() { return representedSurfaceY - geometricSurfaceY; }
        public double solidResidualMetres() { return sourcedSolidMetres - geometricSolidMetres; }
        public boolean nativeRepresentationResolved() { return false; }
        public boolean publicationAuthorized() { return false; }
    }
    public record InventorySource(String id, GeologicalMaterial sourceRock, double solidM3, double massKg) { }
    public record LayerInventory(Event event, double bulkM3, List<InventorySource> sources) {
        public LayerInventory { sources = List.copyOf(sources); }
    }
    /** Complete vertical extent only. Partial-height source integration has a
     * rational spatial concentration and must not reuse these linear weights. */
    public record Inventory(String programFingerprint, double areaM2, double bulkM3, double geometricBulkM3,
                            double solidM3, double geometricSolidM3, double massKg, List<LayerInventory> layers) {
        public Inventory { layers = List.copyOf(layers); }
        public double bulkResidualM3() { return bulkM3 - geometricBulkM3; }
        public double solidResidualM3() { return solidM3 - geometricSolidM3; }
        public boolean partialHeightFootprintResolved() { return false; }
        public boolean publicationAuthorized() { return false; }
    }
    public record Slice(String programFingerprint, double x, double z, double minY, double maxY,
                        double bulkMetres, double solidMetres, double massKgPerSquareMetre,
                        List<PointLayer> layers) {
        public Slice { layers = List.copyOf(layers); }
        public boolean wholeFootprintResolved() { return false; }
        public boolean publicationAuthorized() { return false; }
    }
    /** Sediment intersection only, not rock/air/water ownership of a whole cube.
     * Partial layers require exactly horizontal lower AND upper PL contacts. */
    public record FootprintSlice(String programFingerprint, String queryModel,
                                 double minX, double minZ, double maxX, double maxZ, double minY, double maxY,
                                 double areaM2, double bulkM3, double solidM3, double massKg, List<LayerInventory> layers) {
        public FootprintSlice { layers = List.copyOf(layers); }
        public boolean partialHeightFootprintResolved() { return true; }
        public boolean nativeRepresentationResolved() { return false; }
        public boolean publicationAuthorized() { return false; }
    }
    /** Explicit query accuracy, not a relaxed geological approval tolerance.
     * Hard ceilings bound polynomial degree, recursive depth and integer size. */
    public record IntegrationPolicy(double maximumSolidWidthM3,double maximumMassWidthKg,
                                    int maximumDepth,int maximumTerms,int maximumRationalBits) {
        public IntegrationPolicy {
            if(!Double.isFinite(maximumSolidWidthM3)||maximumSolidWidthM3<=0
                    ||!Double.isFinite(maximumMassWidthKg)||maximumMassWidthKg<=0
                    ||maximumDepth<0||maximumDepth>16||maximumTerms<1||maximumTerms>24
                    ||maximumRationalBits<128||maximumRationalBits>16384)
                throw new IllegalArgumentException("Finite positive error widths and bounded integration policy required");
        }
    }
    public record Enclosure(double lower,double upper) {
        public Enclosure {
            if(!Double.isFinite(lower)||!Double.isFinite(upper)||lower<0||upper<lower)
                throw new IllegalArgumentException("Finite nonnegative enclosure required");
        }
    }
    public record CertifiedSource(String id,GeologicalMaterial sourceRock,Enclosure solidM3,Enclosure massKg) { }
    public record CertifiedLayer(Event event,Enclosure bulkM3,List<CertifiedSource> sources) {
        public CertifiedLayer { sources=List.copyOf(sources); }
    }
    public record CertifiedFootprintSlice(String programFingerprint,String queryModel,String observerFingerprint,
            IntegrationPolicy policy,double minX,double minZ,double maxX,double maxZ,double minY,double maxY,
            Enclosure areaM2,Enclosure bulkM3,Enclosure solidM3,Enclosure massKg,List<CertifiedLayer> layers) {
        public CertifiedFootprintSlice { layers=List.copyOf(layers); }
        public boolean partialHeightFootprintResolved() { return true; }
        public boolean nativeRepresentationResolved() { return false; }
        public boolean publicationAuthorized() { return false; }
    }
    public record VerticalSlab(double minY,double maxY) {
        public VerticalSlab {
            if(!Double.isFinite(minY)||!Double.isFinite(maxY)||minY>=maxY)throw new IllegalArgumentException("Finite positive slab required");
        }
    }
    public record SliceBatchLimits(int maximumSlices,QueryLimits query) {
        public SliceBatchLimits {
            Objects.requireNonNull(query);
            if(maximumSlices<1||maximumSlices>1024)throw new IllegalArgumentException("One to 1024 requested slices per atomic batch");
        }
    }
    public record CertifiedFootprintBatch(String programFingerprint,IntegrationPolicy policy,List<CertifiedFootprintSlice> slices) {
        public CertifiedFootprintBatch {slices=List.copyOf(slices);}
        public boolean nativeRepresentationResolved() {return false;}
        public boolean publicationAuthorized() {return false;}
    }
    public record ExactLayerGeometry(Event event,ExactRational bulkM3) { }
    /** Exact geometric volume receipts accompany unchanged independent source
     * enclosures. They do not turn source-interval endpoints into exact stocks. */
    public record CertifiedGeometrySlice(CertifiedFootprintSlice sources,ExactRational bulkM3,List<ExactLayerGeometry> layers) {
        public CertifiedGeometrySlice {layers=List.copyOf(layers);}
        public boolean nativeRepresentationResolved(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    public record CertifiedGeometryBatch(String programFingerprint,String execution,IntegrationPolicy policy,List<CertifiedGeometrySlice> slices) {
        public CertifiedGeometryBatch {slices=List.copyOf(slices);}
        public boolean publicationAuthorized(){return false;}
    }
    public static final class GeometryAlignment {
        private final ExactRational phaseOnlyM3,sourceOnlyM3;
        private GeometryAlignment(SparseSedimentSlabIntegrator.ContactDisplacement value) {
            var left=value.phaseOnly();var right=value.sourceOnly();
            phaseOnlyM3=new ExactRational(left.n(),left.d());sourceOnlyM3=new ExactRational(right.n(),right.d());
        }
        public ExactRational phaseOnlyM3(){return phaseOnlyM3;}
        public ExactRational sourceOnlyM3(){return sourceOnlyM3;}
        public String model(){return SOURCE_PHASE_ALIGNMENT_QUERY;}
        /** Same original bed and continuous clipped top on positive-area support.
         * This concerns occupancy, not physical closure, grains or source debits. */
        public boolean pointwiseSedimentOccupancyAligned(){return phaseOnlyM3.isZero()&&sourceOnlyM3.isZero();}
        public boolean publicationAuthorized(){return false;}
    }
    public record AlignedGeometryBatch(CertifiedGeometryBatch geometry,List<GeometryAlignment> alignment) {
        public AlignedGeometryBatch {alignment=List.copyOf(alignment);}
        public String alignmentModel(){return SOURCE_PHASE_ALIGNMENT_QUERY;}
        public boolean publicationAuthorized(){return false;}
    }
    public record Outcome<T>(Optional<T> value, String reason, long workConsumed) {
        public T requireComplete() { return value.orElseThrow(() -> new IllegalStateException("UNKNOWN spatial strata: " + reason)); }
    }
    private static final class Halt extends RuntimeException {
        final String reason;
        Halt(String reason) { super(reason); this.reason = reason; }
    }
    private static final class Work {
        final long maximum; long used;
        Work(long maximum) { this.maximum = maximum; }
        void add(long amount) {
            PlanningCancellation.checkpoint();
            if (amount < 0 || amount > maximum - used) throw new Halt("WORK_EXHAUSTED");
            used += amount;
        }
    }
    private static void near(double a, double b, double tolerance) {
        if (!Double.isFinite(a) || !Double.isFinite(b) || Math.abs(a-b) > tolerance * Math.max(1, Math.max(Math.abs(a), Math.abs(b))))
            throw new Halt("GEOMETRY_OR_STOCK_MISMATCH");
    }
    public static Outcome<Program> compile(NaturalSparseParentPlan.Result parent, SparseSedimentStratigraphy.Program nodal, Limits limits) {
        Objects.requireNonNull(parent); Objects.requireNonNull(nodal); Objects.requireNonNull(limits); PlanningCancellation.checkpoint();
        return compile(parent, nodal.executionFingerprint(), nodal.fingerprint(), nodal.columns(), SparseSedimentStratigraphy.Column::layers,
                SparseSedimentStratigraphy.Layer::arrival, SparseSedimentStratigraphy.Layer::components, EXECUTOR, limits);
    }
    /** Selected independently of the legacy absolute nodal-height executor. */
    public static Outcome<Program> compileStocks(NaturalSparseParentPlan.Result parent, SparseSedimentStratigraphy.StockProgram stocks, Limits limits) {
        Objects.requireNonNull(parent); Objects.requireNonNull(stocks); Objects.requireNonNull(limits); PlanningCancellation.checkpoint();
        return compile(parent, stocks.executionFingerprint(), stocks.fingerprint(), stocks.columns(), SparseSedimentStratigraphy.StockColumn::layers,
                SparseSedimentStratigraphy.StockLayer::arrival, SparseSedimentStratigraphy.StockLayer::components, STOCK_EXECUTOR, limits);
    }
    /** Original joint support, not an enclosing rectangle or independently
     * concatenated patch history. Executed is owned by the joint solver. */
    public static Outcome<Program> compileJointStocks(NaturalJointGeologicalSupport.Executed joint,
            SparseSedimentStratigraphy.StockProgram stocks,Limits limits) {
        Objects.requireNonNull(joint);Objects.requireNonNull(stocks);Objects.requireNonNull(limits);PlanningCancellation.checkpoint();
        return compile(joint.history(),joint.executedPlan(),joint.reconstruction(),stocks.executionFingerprint(),stocks.fingerprint(),stocks.columns(),
                SparseSedimentStratigraphy.StockColumn::layers,SparseSedimentStratigraphy.StockLayer::arrival,
                SparseSedimentStratigraphy.StockLayer::components,STOCK_EXECUTOR,limits);
    }
    private static <C, L> Outcome<Program> compile(NaturalSparseParentPlan.Result parent, String execution, String sourceFingerprint,
            Map<String, C> sourceColumns, java.util.function.Function<C, List<L>> sourceLayers,
            java.util.function.Function<L, SparseSedimentStratigraphy.Arrival> arrival,
            java.util.function.Function<L, List<SparseSedimentStratigraphy.Component>> components, String executor, Limits limits) {
        if (parent.status() != NaturalSparseParentPlan.Status.COMPLETE || !execution.equals(parent.evolution().fingerprint()))
            return new Outcome<>(Optional.empty(), "FOREIGN_OR_INCOMPLETE", 0);
        return compile(parent.evolution(),parent.plan(),parent.reconstruction(),execution,sourceFingerprint,sourceColumns,sourceLayers,arrival,components,executor,limits);
    }
    private static <C,L> Outcome<Program> compile(SparseLandscapeEvolution.Result history,SparseLandscapeEvolution.Plan plan,
            SparseHistoryReconstruction.Frozen reconstruction,String execution,String sourceFingerprint,
            Map<String,C> sourceColumns,java.util.function.Function<C,List<L>> sourceLayers,
            java.util.function.Function<L,SparseSedimentStratigraphy.Arrival> arrival,
            java.util.function.Function<L,List<SparseSedimentStratigraphy.Component>> components,String executor,Limits limits) {
        if(history.status()!=SparseLandscapeEvolution.Status.COMPLETE||!execution.equals(history.fingerprint()))
            return new Outcome<>(Optional.empty(),"FOREIGN_OR_INCOMPLETE",0);
        var work = new Work(limits.maximumWork());
        try {
            work.add(history.nodes().size());
            if (history.nodes().size() > limits.maximumNodes() || sourceColumns.size() != history.nodes().size())
                throw new Halt("STRUCTURE_LIMIT");
            // The accepted scalar step executes diffusion before stream routing.
            // Its first transfer fixes group chronology, independent of node id.
            var events = new TreeMap<Integer, Event>(); var keys = new java.util.HashMap<EventKey, Event>();
            var trace = history.transfers();
            for (int i = 0; i < trace.size(); i++) {
                work.add(1); var t = trace.get(i);
                if (t.kind() != SparseLandscapeEvolution.TransferKind.DEPOSITION && t.kind() != SparseLandscapeEvolution.TransferKind.HILLSLOPE) continue;
                var key = new EventKey(t.epochId(), t.step(), t.kind());
                if (!keys.containsKey(key)) {
                    if (events.size() == limits.maximumLayers()) throw new Halt("STRUCTURE_LIMIT");
                    var event = new Event(t.epochId(), t.step(), t.kind(), i); keys.put(key, event); events.put(i, event);
                }
            }
            var columns = new TreeMap<String, NodeColumn>(); int entries = 0;
            double tolerance = plan.limits().relativeBalanceTolerance();
            for (var state : history.nodes()) {
                work.add(1); var c = sourceColumns.get(state.id());
                if (c == null) throw new Halt("SOURCE_MISMATCH");
                var layers = new ArrayList<NodeLayer>(); int previous = -1; double solid = 0, bulk = 0;
                for (var layer : sourceLayers.apply(c)) {
                    work.add(1); var a = arrival.apply(layer); var event = keys.get(new EventKey(a.epoch(), a.step(), a.kind()));
                    if (event == null || event.firstAcceptedTransfer() <= previous) throw new Halt("REPEATED_OR_REORDERED_EVENT");
                    previous = event.firstAcceptedTransfer();
                    if (++entries > limits.maximumEntries()) throw new Halt("STRUCTURE_LIMIT");
                    var sources = new ArrayList<ArealSource>(); double amount = 0;
                    for (var s : components.apply(layer)) {
                        work.add(1); if (++entries > limits.maximumEntries()) throw new Halt("STRUCTURE_LIMIT");
                        double value = s.solidM3() / state.areaSquareMetres(), mass = s.massKg() / state.areaSquareMetres();
                        if (!Double.isFinite(value) || !Double.isFinite(mass) || value <= 0 || mass <= 0) throw new Halt("NUMERICAL_UNRESOLVED");
                        sources.add(new ArealSource(s.id(), s.sourceRock(), value, mass)); amount += value;
                    }
                    double thickness = amount / (1 - state.porosity());
                    if (!Double.isFinite(thickness) || thickness <= 0) throw new Halt("NUMERICAL_UNRESOLVED");
                    layers.add(new NodeLayer(event, thickness, sources)); solid += amount; bulk += thickness;
                }
                near(solid * state.areaSquareMetres(), state.sedimentSolidCubicMetres(), tolerance);
                near(bulk, state.sedimentBulkThicknessMetres(), tolerance);
                columns.put(state.id(), new NodeColumn(state.areaSquareMetres(), state.bedrockYMetres(), layers));
            }
            work.add(1L + columns.size() + entries + events.size());
            var program = new Program(reconstruction.finalField(), sourceFingerprint, columns, tolerance, executor);
            PlanningCancellation.checkpoint(); return new Outcome<>(Optional.of(program), "NONE", work.used);
        } catch (Halt halted) { return new Outcome<>(Optional.empty(), halted.reason, work.used); }
    }
    private static final class LayerSum {
        final Event event; double bulk;
        final TreeMap<String, ArealSource> sources = new TreeMap<>();
        LayerSum(Event event) { this.event = event; }
    }
    private static final class ContactRange {
        double minLow = Double.POSITIVE_INFINITY, maxLow = Double.NEGATIVE_INFINITY;
        double minHigh = Double.POSITIVE_INFINITY, maxHigh = Double.NEGATIVE_INFINITY;
        void add(double low, double high) {
            if (!Double.isFinite(low) || !Double.isFinite(high) || high < low) throw new Halt("HEIGHT_UNRESOLVED");
            minLow = Math.min(minLow, low); maxLow = Math.max(maxLow, low);
            minHigh = Math.min(minHigh, high); maxHigh = Math.max(maxHigh, high);
        }
        double fraction(double minY, double maxY) {
            if (maxY <= minLow || minY >= maxHigh) return 0;
            if (minY <= minLow && maxY >= maxHigh) return 1;
            // Strict equality is a sufficient affine proof, not a tolerance-based
            // claim that a shallow wedge is flat. Absent nodal events are zero.
            if (minLow != maxLow || minHigh != maxHigh || maxHigh <= minLow)
                throw new Halt("PARTIAL_HEIGHT_UNRESOLVED");
            double fraction = (Math.min(maxY, maxHigh) - Math.max(minY, minLow)) / (maxHigh - minLow);
            if (!Double.isFinite(fraction) || fraction <= 0 || fraction > 1) throw new Halt("NUMERICAL_UNRESOLVED");
            return fraction;
        }
    }
    public static final class Program {
        private final SparseHistoryReconstruction.FrozenField field;
        private final Map<String, NodeColumn> columns;
        private final String fingerprint, nodalFingerprint, executor;
        private final double tolerance;
        private Program(SparseHistoryReconstruction.FrozenField field, String nodal, Map<String, NodeColumn> columns, double tolerance) {
            this(field, nodal, columns, tolerance, EXECUTOR);
        }
        private Program(SparseHistoryReconstruction.FrozenField field, String nodal, Map<String, NodeColumn> columns, double tolerance, String executor) {
            this.field = field; this.columns = Collections.unmodifiableMap(new TreeMap<>(columns)); this.tolerance = tolerance;
            nodalFingerprint = nodal; this.executor = executor;
            fingerprint = NaturalDigests.digest(MODEL, executor, field.fingerprint(), nodal, columns.toString(), Double.toHexString(tolerance));
        }
        public String fingerprint() { return fingerprint; }
        /** Compatibility name: stock executor binds a stock trace, not projected contacts. */
        public String nodalFingerprint() { return nodalFingerprint; }
        public String sourceTraceFingerprint() { return nodalFingerprint; }
        public String executor() { return executor; }
        public String finalGeometryFingerprint() { return field.fingerprint(); }
        public boolean grainSortingResolved() { return false; }
        public boolean publicationAuthorized() { return false; }
        public SparseSedimentStockProjection.Outcome auditStockProjection(SparseSedimentStratigraphy.StockProgram stock,
                SparseSedimentStockProjection.Limits limits) {
            return SparseSedimentStockProjection.compile(this,field,columns,stock,limits);
        }
        public SparseSedimentStockProjection.ConservationOutcome conserveStockProjection(SparseSedimentStratigraphy.StockProgram stock,SparseSedimentStockProjection.Limits limits) {
            return SparseSedimentStockProjection.conserve(auditStockProjection(stock,limits),limits);
        }
        public SparseConservativeSedimentStratigraphy.Outcome reconstructConservativeStocks(SparseSedimentStratigraphy.StockProgram stock,SparseSedimentStockProjection.Limits limits) {
            return SparseConservativeSedimentStratigraphy.compile(this,field,columns,stock,limits);
        }
        private TreeMap<Integer, LayerSum> collect(Map<String, Double> weights, QueryLimits limits, Work work) {
            var sums = new TreeMap<Integer, LayerSum>(); int entries = 0;
            for (var weight : weights.entrySet()) {
                work.add(1);
                if (!Double.isFinite(weight.getValue()) || weight.getValue() < 0) throw new Halt("NONCONVEX_BASIS");
                if (weight.getValue() == 0) continue;
                var column = columns.get(weight.getKey()); if (column == null) throw new Halt("SOURCE_MISMATCH");
                for (var layer : column.layers()) {
                    work.add(1); int index = layer.event().firstAcceptedTransfer(); var sum = sums.get(index);
                    if (sum == null) {
                        if (sums.size() == limits.maximumLayers()) throw new Halt("STRUCTURE_LIMIT");
                        sum = new LayerSum(layer.event()); sums.put(index, sum);
                    }
                    sum.bulk += weight.getValue() * layer.bulkMetres();
                    for (var source : layer.sources()) {
                        work.add(1); double solid = weight.getValue() * source.solidMetres(), mass = weight.getValue() * source.massKgPerSquareMetre();
                        if (!Double.isFinite(solid) || !Double.isFinite(mass) || solid <= 0 || mass <= 0) throw new Halt("NUMERICAL_UNRESOLVED");
                        var previous = sum.sources.get(source.id());
                        if (previous == null) { if (++entries > limits.maximumEntries()) throw new Halt("STRUCTURE_LIMIT"); }
                        else if (!previous.sourceRock().equals(source.sourceRock())) throw new Halt("SOURCE_MISMATCH");
                        sum.sources.put(source.id(), new ArealSource(source.id(), source.sourceRock(), solid + (previous == null ? 0 : previous.solidMetres()),
                                mass + (previous == null ? 0 : previous.massKgPerSquareMetre())));
                    }
                }
            }
            work.add(entries + (long) sums.size()); return sums;
        }
        private Column column(double x, double z, QueryLimits limits, Work work) {
            SparseHistoryReconstruction.PointBasis basis;
            try { basis = field.pointBasis(x, z, work::add, count -> { if (count > limits.maximumCandidates()) throw new Halt("STRUCTURE_LIMIT"); }); }
            catch (IllegalArgumentException unsupported) { throw new Halt("SUPPORT_UNKNOWN"); }
            var weights = new TreeMap<String, Double>();
            for (var w : basis.weights()) { work.add(1); weights.put(w.nodeId(), w.weight()); }
            var sums = collect(weights, limits, work); var result = new ArrayList<PointLayer>();
            double height = basis.column().bedrockYMetres(), solid = 0, bulk = 0;
            for (var sum : sums.values()) {
                work.add(1); double high = height + sum.bulk;
                if (!Double.isFinite(high) || high <= height) throw new Halt("HEIGHT_UNRESOLVED");
                for (var s : sum.sources.values()) { work.add(1); solid += s.solidMetres(); }
                result.add(new PointLayer(sum.event, height, high, sum.bulk, new ArrayList<>(sum.sources.values()))); height = high; bulk += sum.bulk;
            }
            near(bulk, basis.column().bulkSedimentThicknessMetres(), tolerance);
            near(solid, basis.column().solidPerAreaMetres(), tolerance);
            work.add(1L + result.size());
            return new Column(fingerprint, x, z, basis.triangleId(), basis.column().bedrockYMetres(), height,
                    basis.column().surfaceYMetres(), solid, basis.column().solidPerAreaMetres(), result);
        }
        public Outcome<Column> column(double x, double z, QueryLimits limits) {
            Objects.requireNonNull(limits); finitePoint(x, z); var work = new Work(limits.maximumWork());
            try { var result = column(x, z, limits, work); PlanningCancellation.checkpoint(); return new Outcome<>(Optional.of(result), "NONE", work.used); }
            catch (Halt halted) { return new Outcome<>(Optional.empty(), halted.reason, work.used); }
        }
        public Outcome<Slice> slice(double x, double z, double minY, double maxY, QueryLimits limits) {
            Objects.requireNonNull(limits); finitePoint(x, z);
            if (!Double.isFinite(minY) || !Double.isFinite(maxY) || minY >= maxY) throw new IllegalArgumentException("Finite positive slab required");
            var work = new Work(limits.maximumWork());
            try {
                var column = column(x, z, limits, work);
                if (minY < column.bedrockY() || maxY > column.representedSurfaceY()) throw new Halt("OUTSIDE_SOURCED_COLUMN");
                var layers = new ArrayList<PointLayer>(); double solid = 0, mass = 0;
                for (var layer : column.layers()) {
                    work.add(1); double low = Math.max(minY, layer.minY()), high = Math.min(maxY, layer.maxY());
                    if (low >= high) continue;
                    double factor = low == layer.minY() && high == layer.maxY() ? 1 : (high - low) / (layer.maxY() - layer.minY());
                    if (!Double.isFinite(factor) || factor <= 0 || factor > 1) throw new Halt("NUMERICAL_UNRESOLVED");
                    var sources = new ArrayList<ArealSource>();
                    for (var s : layer.sources()) {
                        work.add(1); double amount = s.solidMetres() * factor, weight = s.massKgPerSquareMetre() * factor;
                        if (amount <= 0 || weight <= 0 || !Double.isFinite(amount) || !Double.isFinite(weight)) throw new Halt("NUMERICAL_UNRESOLVED");
                        sources.add(new ArealSource(s.id(), s.sourceRock(), amount, weight)); solid += amount; mass += weight;
                    }
                    layers.add(new PointLayer(layer.event(), low, high, layer.bulkMetres() * factor, sources));
                }
                work.add(1L + layers.size()); PlanningCancellation.checkpoint();
                return new Outcome<>(Optional.of(new Slice(fingerprint, x, z, minY, maxY, maxY-minY, solid, mass, layers)), "NONE", work.used);
            } catch (Halt halted) { return new Outcome<>(Optional.empty(), halted.reason, work.used); }
        }
        public Outcome<Inventory> inventory(double minX, double minZ, double maxX, double maxZ, QueryLimits limits) {
            Objects.requireNonNull(limits); finitePoint(minX, minZ); finitePoint(maxX, maxZ);
            if (maxX <= minX || maxZ <= minZ) throw new IllegalArgumentException("Positive footprint required");
            var work = new Work(limits.maximumWork());
            try {
                SparseHistoryReconstruction.IntegratedRectangle integrated;
                try { integrated = field.integrateRectangle(minX, minZ, maxX, maxZ, work::add, count -> { if (count > limits.maximumCandidates()) throw new Halt("STRUCTURE_LIMIT"); }); }
                catch (IllegalArgumentException unsupported) { throw new Halt("SUPPORT_UNKNOWN"); }
                var sums = collect(integrated.nodeAreas(), limits, work); var result = new ArrayList<LayerInventory>();
                double bulk = 0, solid = 0, mass = 0;
                for (var layer : sums.values()) {
                    work.add(1); var sources = new ArrayList<InventorySource>(); bulk += layer.bulk;
                    for (var s : layer.sources.values()) {
                        work.add(1); sources.add(new InventorySource(s.id(), s.sourceRock(), s.solidMetres(), s.massKgPerSquareMetre()));
                        solid += s.solidMetres(); mass += s.massKgPerSquareMetre();
                    }
                    result.add(new LayerInventory(layer.event, layer.bulk, sources));
                }
                near(bulk, integrated.sedimentBulkCubicMetres(), tolerance); near(solid, integrated.sedimentSolidCubicMetres(), tolerance);
                work.add(1L + result.size()); PlanningCancellation.checkpoint();
                return new Outcome<>(Optional.of(new Inventory(fingerprint, integrated.coveredAreaSquareMetres(), bulk, integrated.sedimentBulkCubicMetres(),
                        solid, integrated.sedimentSolidCubicMetres(), mass, result)), "NONE", work.used);
            } catch (Halt halted) { return new Outcome<>(Optional.empty(), halted.reason, work.used); }
        }
        /** Conservative analytic subset. Full events use their affine source
         * integrals; clipped horizontal events use a spatially constant height
         * fraction. General S/H integrals deliberately remain unresolved. */
        public Outcome<FootprintSlice> footprintSlice(double minX, double minZ, double maxX, double maxZ,
                                                     double minY, double maxY, QueryLimits limits) {
            Objects.requireNonNull(limits); finitePoint(minX, minZ); finitePoint(maxX, maxZ);
            if (maxX <= minX || maxZ <= minZ || !Double.isFinite(minY) || !Double.isFinite(maxY) || minY >= maxY)
                throw new IllegalArgumentException("Finite positive footprint and slab required");
            var work = new Work(limits.maximumWork());
            try {
                SparseHistoryReconstruction.IntegratedRectangle integrated;
                try { integrated = field.integrateRectangle(minX, minZ, maxX, maxZ, work::add,
                        count -> { if (count > limits.maximumCandidates()) throw new Halt("STRUCTURE_LIMIT"); }); }
                catch (IllegalArgumentException unsupported) { throw new Halt("SUPPORT_UNKNOWN"); }
                var sums = collect(integrated.nodeAreas(), limits, work);
                var ranges = new TreeMap<Integer, ContactRange>();
                for (int event : sums.keySet()) { work.add(1); ranges.put(event, new ContactRange()); }
                double wholeBulk = 0, wholeSolid = 0;
                for (var weight : integrated.nodeAreas().entrySet()) {
                    work.add(1); if (weight.getValue() == 0) continue;
                    var column = columns.get(weight.getKey());
                    if (column == null) throw new Halt("SOURCE_MISMATCH");
                    double height = column.bedrockY(); int next = 0;
                    for (var entry : ranges.entrySet()) {
                        work.add(1); double thickness = 0;
                        if (next < column.layers().size()) {
                            var layer = column.layers().get(next);
                            if (layer.event().firstAcceptedTransfer() == entry.getKey()) { thickness = layer.bulkMetres(); next++; }
                        }
                        double high = height + thickness;
                        if (thickness > 0 && high <= height) throw new Halt("HEIGHT_UNRESOLVED");
                        entry.getValue().add(height, high); height = high;
                    }
                    if (next != column.layers().size()) throw new Halt("SOURCE_MISMATCH");
                }
                var result = new ArrayList<LayerInventory>(); double bulk = 0, solid = 0, mass = 0;
                for (var entry : sums.entrySet()) {
                    work.add(1); var layer = entry.getValue(); wholeBulk += layer.bulk;
                    double fraction = ranges.get(entry.getKey()).fraction(minY, maxY);
                    var sources = new ArrayList<InventorySource>();
                    for (var s : layer.sources.values()) {
                        work.add(1); wholeSolid += s.solidMetres();
                        if (fraction == 0) continue;
                        double amount = s.solidMetres() * fraction, weight = s.massKgPerSquareMetre() * fraction;
                        if (!Double.isFinite(amount) || !Double.isFinite(weight) || amount <= 0 || weight <= 0)
                            throw new Halt("NUMERICAL_UNRESOLVED");
                        sources.add(new InventorySource(s.id(), s.sourceRock(), amount, weight)); solid += amount; mass += weight;
                    }
                    if (fraction == 0) continue;
                    double volume = layer.bulk * fraction;
                    if (!Double.isFinite(volume) || volume <= 0) throw new Halt("NUMERICAL_UNRESOLVED");
                    bulk += volume; result.add(new LayerInventory(layer.event, volume, sources));
                }
                near(wholeBulk, integrated.sedimentBulkCubicMetres(), tolerance);
                near(wholeSolid, integrated.sedimentSolidCubicMetres(), tolerance);
                if (!Double.isFinite(bulk) || !Double.isFinite(solid) || !Double.isFinite(mass)) throw new Halt("NUMERICAL_UNRESOLVED");
                work.add(1L + result.size()); PlanningCancellation.checkpoint();
                return new Outcome<>(Optional.of(new FootprintSlice(fingerprint, FOOTPRINT_SLAB_QUERY,
                        minX, minZ, maxX, maxZ, minY, maxY, integrated.coveredAreaSquareMetres(), bulk, solid, mass, result)), "NONE", work.used);
            } catch (Halt halted) { return new Outcome<>(Optional.empty(), halted.reason, work.used); }
        }
        /** General original-PL slopes, varying thickness and pinch-out. Exact
         * binary inputs/clipping plus rational positive-series tail bounds;
         * exhausting any allowance withholds the entire observation. */
        public Outcome<CertifiedFootprintSlice> certifiedFootprintSlice(double minX,double minZ,double maxX,double maxZ,
                double minY,double maxY,QueryLimits limits,IntegrationPolicy policy) {
            return certifiedSlab(minX,minZ,maxX,maxZ,minY,maxY,limits,policy,true);
        }
        /** Unshared clip/reference arithmetic retained for same-JAR parity and
         * paired cost controls, never a fallback for an exhausted candidate. */
        public Outcome<CertifiedFootprintSlice> certifiedFootprintSliceReference(double minX,double minZ,double maxX,double maxZ,
                double minY,double maxY,QueryLimits limits,IntegrationPolicy policy) {
            return certifiedSlab(minX,minZ,maxX,maxZ,minY,maxY,limits,policy,false);
        }
        public Outcome<CertifiedFootprintSlice> certifiedFootprintSliceMoments(double minX,double minZ,double maxX,double maxZ,
                double minY,double maxY,QueryLimits limits,IntegrationPolicy policy) {
            return certifiedSlab(minX,minZ,maxX,maxZ,minY,maxY,limits,policy,true,true);
        }
        private Outcome<CertifiedFootprintSlice> certifiedSlab(double minX,double minZ,double maxX,double maxZ,
                double minY,double maxY,QueryLimits limits,IntegrationPolicy policy,boolean sharedGeometry) {
            return certifiedSlab(minX,minZ,maxX,maxZ,minY,maxY,limits,policy,sharedGeometry,false);
        }
        private Outcome<CertifiedFootprintSlice> certifiedSlab(double minX,double minZ,double maxX,double maxZ,
                double minY,double maxY,QueryLimits limits,IntegrationPolicy policy,boolean sharedGeometry,boolean moments) {
            Objects.requireNonNull(limits);Objects.requireNonNull(policy);finitePoint(minX,minZ);finitePoint(maxX,maxZ);
            if(maxX<=minX||maxZ<=minZ||!Double.isFinite(minY)||!Double.isFinite(maxY)||minY>=maxY)
                throw new IllegalArgumentException("Finite positive footprint and slab required");
            var work=new Work(limits.maximumWork());
            try {
                var a=new SparseSedimentSlabIntegrator.Arithmetic(policy.maximumRationalBits(),work::add,sharedGeometry);
                var w=new SparseSedimentSlabIntegrator.Window(a.of(minX),a.of(minZ),a.of(maxX),a.of(maxZ),a.of(minY),a.of(maxY));
                var data=prepareFootprint(minX,minZ,maxX,maxZ,w,limits,work,a);
                var result=observeFootprint(data,minX,minZ,maxX,maxZ,minY,maxY,w,policy,sharedGeometry,moments,null,null,work,a);
                return new Outcome<>(Optional.of(result),"NONE",work.used);
            } catch(Halt halted) {return new Outcome<>(Optional.empty(),halted.reason,work.used);}
            catch(SparseSedimentSlabIntegrator.Refusal halted) {return new Outcome<>(Optional.empty(),halted.reason,work.used);}
        }
        /** One indexed footprint/source preparation for an ordered batch of
         * vertical observations. One total work allowance; late failure withholds
         * all results. Width limits apply separately to each requested slab. */
        public Outcome<CertifiedFootprintBatch> certifiedFootprintSlices(double minX,double minZ,double maxX,double maxZ,
                List<VerticalSlab> requested,SliceBatchLimits limits,IntegrationPolicy policy) {
            return certifiedFootprintSlices(minX,minZ,maxX,maxZ,requested,limits,policy,false);
        }
        public Outcome<CertifiedFootprintBatch> certifiedFootprintSlicesMoments(double minX,double minZ,double maxX,double maxZ,
                List<VerticalSlab> requested,SliceBatchLimits limits,IntegrationPolicy policy) {
            return certifiedFootprintSlices(minX,minZ,maxX,maxZ,requested,limits,policy,true);
        }
        public Outcome<CertifiedFootprintBatch> certifiedFootprintSlicesPreparedMoments(double minX,double minZ,double maxX,double maxZ,
                List<VerticalSlab> requested,SliceBatchLimits limits,IntegrationPolicy policy) {
            return certifiedFootprintSlices(minX,minZ,maxX,maxZ,requested,limits,policy,true,true);
        }
        public Outcome<CertifiedFootprintBatch> certifiedFootprintSlicesCompiledMoments(double minX,double minZ,double maxX,double maxZ,
                List<VerticalSlab> requested,SliceBatchLimits limits,IntegrationPolicy policy) {
            return certifiedFootprintSlices(minX,minZ,maxX,maxZ,requested,limits,policy,true,true,null,true);
        }
        public Outcome<CertifiedGeometryBatch> certifiedFootprintSlicesPreparedGeometry(double minX,double minZ,double maxX,double maxZ,
                List<VerticalSlab> requested,SliceBatchLimits limits,IntegrationPolicy policy) {
            return certifiedFootprintSlicesGeometry(minX,minZ,maxX,maxZ,requested,limits,policy,false);
        }
        public Outcome<CertifiedGeometryBatch> certifiedFootprintSlicesCompiledGeometry(double minX,double minZ,double maxX,double maxZ,
                List<VerticalSlab> requested,SliceBatchLimits limits,IntegrationPolicy policy) {
            return certifiedFootprintSlicesGeometry(minX,minZ,maxX,maxZ,requested,limits,policy,true);
        }
        public Outcome<CertifiedGeometryBatch> certifiedFootprintSlicesReusedSeriesGeometry(double minX,double minZ,double maxX,double maxZ,
                List<VerticalSlab> requested,SliceBatchLimits limits,IntegrationPolicy policy) {
            return certifiedFootprintSlicesGeometry(minX,minZ,maxX,maxZ,requested,limits,policy,true,true,false);
        }
        public Outcome<CertifiedGeometryBatch> certifiedFootprintSlicesReducedArithmeticGeometry(double minX,double minZ,double maxX,double maxZ,
                List<VerticalSlab> requested,SliceBatchLimits limits,IntegrationPolicy policy) {
            return certifiedFootprintSlicesGeometry(minX,minZ,maxX,maxZ,requested,limits,policy,true,false,true);
        }
        public Outcome<AlignedGeometryBatch> certifiedFootprintSlicesAlignedGeometry(double minX,double minZ,double maxX,double maxZ,
                List<VerticalSlab> requested,SliceBatchLimits limits,IntegrationPolicy policy) {
            return certifiedFootprintSlicesAlignedGeometry(minX,minZ,maxX,maxZ,requested,limits,policy,false);
        }
        public Outcome<AlignedGeometryBatch> certifiedFootprintSlicesReducedAlignedGeometry(double minX,double minZ,double maxX,double maxZ,
                List<VerticalSlab> requested,SliceBatchLimits limits,IntegrationPolicy policy) {
            return certifiedFootprintSlicesAlignedGeometry(minX,minZ,maxX,maxZ,requested,limits,policy,true);
        }
        private Outcome<AlignedGeometryBatch> certifiedFootprintSlicesAlignedGeometry(double minX,double minZ,double maxX,double maxZ,
                List<VerticalSlab> requested,SliceBatchLimits limits,IntegrationPolicy policy,boolean directReduction) {
            Objects.requireNonNull(requested);Objects.requireNonNull(limits);Objects.requireNonNull(policy);
            PlanningCancellation.checkpoint();var work=new Work(limits.query().maximumWork());
            try {
                int count=requested.size();if(count<1||count>limits.maximumSlices())throw new Halt("SLICE_LIMIT");
                work.add(2);var captured=new ArrayList<CertifiedGeometrySlice>(count);var alignment=new ArrayList<GeometryAlignment>(count);
                if(work.used==work.maximum)throw new Halt("WORK_EXHAUSTED");
                var q=limits.query();var inner=new SliceBatchLimits(limits.maximumSlices(),new QueryLimits(q.maximumCandidates(),q.maximumLayers(),q.maximumEntries(),work.maximum-work.used));
                var observed=certifiedFootprintSlices(minX,minZ,maxX,maxZ,requested,inner,policy,true,true,captured,true,alignment,false,directReduction);
                work.add(observed.workConsumed());if(observed.value().isEmpty())throw new Halt(observed.reason());
                if(captured.size()!=count||alignment.size()!=count)throw new Halt("SOURCE_MISMATCH");
                work.add(2L*count+2);PlanningCancellation.checkpoint();
                return new Outcome<>(Optional.of(new AlignedGeometryBatch(new CertifiedGeometryBatch(fingerprint,EXACT_GEOMETRY_QUERY,policy,captured),alignment)),"NONE",work.used);
            }catch(Halt failure){return new Outcome<>(Optional.empty(),failure.reason,work.used);}
        }
        private Outcome<CertifiedGeometryBatch> certifiedFootprintSlicesGeometry(double minX,double minZ,double maxX,double maxZ,
                List<VerticalSlab> requested,SliceBatchLimits limits,IntegrationPolicy policy,boolean compiledColumns) {
            return certifiedFootprintSlicesGeometry(minX,minZ,maxX,maxZ,requested,limits,policy,compiledColumns,false,false);
        }
        private Outcome<CertifiedGeometryBatch> certifiedFootprintSlicesGeometry(double minX,double minZ,double maxX,double maxZ,
                List<VerticalSlab> requested,SliceBatchLimits limits,IntegrationPolicy policy,boolean compiledColumns,boolean reusedSeries,boolean directReduction) {
            Objects.requireNonNull(requested);Objects.requireNonNull(limits);Objects.requireNonNull(policy);
            PlanningCancellation.checkpoint();var work=new Work(limits.query().maximumWork());
            try {
                int count=requested.size();if(count<1||count>limits.maximumSlices())throw new Halt("SLICE_LIMIT");
                work.add(1);var captured=new ArrayList<CertifiedGeometrySlice>(count);
                if(work.used==work.maximum)throw new Halt("WORK_EXHAUSTED");
                var q=limits.query();var inner=new SliceBatchLimits(limits.maximumSlices(),new QueryLimits(q.maximumCandidates(),q.maximumLayers(),q.maximumEntries(),work.maximum-work.used));
                var observed=certifiedFootprintSlices(minX,minZ,maxX,maxZ,requested,inner,policy,true,true,captured,compiledColumns,null,reusedSeries,directReduction);
                work.add(observed.workConsumed());if(observed.value().isEmpty())throw new Halt(observed.reason());
                if(captured.size()!=count)throw new Halt("SOURCE_MISMATCH");
                work.add(captured.size()+1L);PlanningCancellation.checkpoint();
                return new Outcome<>(Optional.of(new CertifiedGeometryBatch(fingerprint,EXACT_GEOMETRY_QUERY,policy,captured)),"NONE",work.used);
            }catch(Halt failure){return new Outcome<>(Optional.empty(),failure.reason,work.used);}
        }
        private Outcome<CertifiedFootprintBatch> certifiedFootprintSlices(double minX,double minZ,double maxX,double maxZ,
                List<VerticalSlab> requested,SliceBatchLimits limits,IntegrationPolicy policy,boolean moments) {
            return certifiedFootprintSlices(minX,minZ,maxX,maxZ,requested,limits,policy,moments,false);
        }
        private Outcome<CertifiedFootprintBatch> certifiedFootprintSlices(double minX,double minZ,double maxX,double maxZ,
                List<VerticalSlab> requested,SliceBatchLimits limits,IntegrationPolicy policy,boolean moments,boolean prepareMoments) {
            return certifiedFootprintSlices(minX,minZ,maxX,maxZ,requested,limits,policy,moments,prepareMoments,null);
        }
        private Outcome<CertifiedFootprintBatch> certifiedFootprintSlices(double minX,double minZ,double maxX,double maxZ,
                List<VerticalSlab> requested,SliceBatchLimits limits,IntegrationPolicy policy,boolean moments,boolean prepareMoments,
                List<CertifiedGeometrySlice> captured) {
            return certifiedFootprintSlices(minX,minZ,maxX,maxZ,requested,limits,policy,moments,prepareMoments,captured,false);
        }
        private Outcome<CertifiedFootprintBatch> certifiedFootprintSlices(double minX,double minZ,double maxX,double maxZ,
                List<VerticalSlab> requested,SliceBatchLimits limits,IntegrationPolicy policy,boolean moments,boolean prepareMoments,
                List<CertifiedGeometrySlice> captured,boolean compiledColumns) {
            return certifiedFootprintSlices(minX,minZ,maxX,maxZ,requested,limits,policy,moments,prepareMoments,captured,compiledColumns,null);
        }
        private Outcome<CertifiedFootprintBatch> certifiedFootprintSlices(double minX,double minZ,double maxX,double maxZ,
                List<VerticalSlab> requested,SliceBatchLimits limits,IntegrationPolicy policy,boolean moments,boolean prepareMoments,
                List<CertifiedGeometrySlice> captured,boolean compiledColumns,List<GeometryAlignment> alignmentCapture) {
            return certifiedFootprintSlices(minX,minZ,maxX,maxZ,requested,limits,policy,moments,prepareMoments,captured,compiledColumns,alignmentCapture,false,false);
        }
        private Outcome<CertifiedFootprintBatch> certifiedFootprintSlices(double minX,double minZ,double maxX,double maxZ,
                List<VerticalSlab> requested,SliceBatchLimits limits,IntegrationPolicy policy,boolean moments,boolean prepareMoments,
                List<CertifiedGeometrySlice> captured,boolean compiledColumns,List<GeometryAlignment> alignmentCapture,boolean reusedSeries,boolean directReduction) {
            Objects.requireNonNull(requested);Objects.requireNonNull(limits);Objects.requireNonNull(policy);
            finitePoint(minX,minZ);finitePoint(maxX,maxZ);
            if(maxX<=minX||maxZ<=minZ)throw new IllegalArgumentException("Finite positive footprint required");
            var work=new Work(limits.query().maximumWork());
            try {
                int size=requested.size();
                if(size<1||size>limits.maximumSlices())throw new Halt("SLICE_LIMIT");
                var slabs=new ArrayList<VerticalSlab>(size);
                for(int i=0;i<size;i++) {work.add(1);slabs.add(Objects.requireNonNull(requested.get(i)));}
                var a=new SparseSedimentSlabIntegrator.Arithmetic(policy.maximumRationalBits(),work::add,true,reusedSeries,directReduction);
                var first=slabs.getFirst();
                var w=new SparseSedimentSlabIntegrator.Window(a.of(minX),a.of(minZ),a.of(maxX),a.of(maxZ),a.of(first.minY()),a.of(first.maxY()));
                var data=prepareFootprint(minX,minZ,maxX,maxZ,w,limits.query(),work,a);
                boolean reuseColumns=compiledColumns&&size>1;
                var prepared=prepareMoments?prepareMomentFootprint(data,work,reuseColumns):null;
                if(prepared!=null)for(var group:prepared.groups) {work.add(1);SparseSedimentSlabIntegrator.validateSourceGroup(group.sources,a);}
                var alignment=alignmentCapture==null?null:prepareAlignment(minX,minZ,maxX,maxZ,w,limits.query(),work,a);
                if(reuseColumns)for(var group:prepared.groups) {
                    work.add(1);var firstJob=group.jobs.getFirst();
                    var horizontal=prepared.horizontal.get(firstJob.triangle);
                    if(horizontal==null) {
                        horizontal=SparseSedimentSlabIntegrator.prepareHorizontal(firstJob.vertices,w,a);
                        work.add(1);prepared.horizontal.put(firstJob.triangle,horizontal);
                    }
                    var column=SparseSedimentSlabIntegrator.compileColumnGeometry(horizontal,firstJob.vertices,a);
                    work.add(1);prepared.columns.put(new SlabKey(firstJob.triangle,firstJob.event.firstAcceptedTransfer()),column);
                }
                var observedSlabs=reuseColumns?new java.util.HashMap<VerticalSlab,ObservedSlab>():null;
                var results=new ArrayList<CertifiedFootprintSlice>(size);
                for(var slab:slabs) {
                    work.add(1);
                    if(observedSlabs!=null) {
                        work.add(1);var prior=observedSlabs.get(slab);
                        if(prior!=null) {
                            work.add(1);results.add(prior.sources);
                            if(captured!=null) {work.add(1);captured.add(prior.geometry);}
                            if(alignmentCapture!=null) {work.add(1);alignmentCapture.add(prior.alignment);}
                            continue;
                        }
                    }
                    var window=new SparseSedimentSlabIntegrator.Window(w.minX(),w.minZ(),w.maxX(),w.maxZ(),a.of(slab.minY()),a.of(slab.maxY()));
                    var result=observeFootprint(data,minX,minZ,maxX,maxZ,slab.minY(),slab.maxY(),window,policy,true,moments,prepared,captured,work,a);
                    GeometryAlignment matched=null;
                    if(alignmentCapture!=null) {
                        var phaseOnly=SparseSedimentSlabIntegrator.ZERO;var sourceOnly=SparseSedimentSlabIntegrator.ZERO;
                        for(var patch:alignment) {
                            work.add(1);var displacement=SparseSedimentSlabIntegrator.contactDisplacement(patch,window.minY(),window.maxY(),a);
                            phaseOnly=a.add(phaseOnly,displacement.phaseOnly());sourceOnly=a.add(sourceOnly,displacement.sourceOnly());
                        }
                        work.add(3);matched=new GeometryAlignment(new SparseSedimentSlabIntegrator.ContactDisplacement(phaseOnly,sourceOnly));alignmentCapture.add(matched);
                    }
                    if(observedSlabs!=null) {
                        work.add(1);observedSlabs.put(slab,new ObservedSlab(result,captured==null?null:captured.getLast(),matched));
                    }
                    work.add(1);results.add(result);
                }
                work.add(1L+results.size());PlanningCancellation.checkpoint();
                return new Outcome<>(Optional.of(new CertifiedFootprintBatch(fingerprint,policy,results)),"NONE",work.used);
            } catch(Halt halted) {return new Outcome<>(Optional.empty(),halted.reason,work.used);}
            catch(SparseSedimentSlabIntegrator.Refusal halted) {return new Outcome<>(Optional.empty(),halted.reason,work.used);}
        }
        private List<SparseSedimentSlabIntegrator.ContactDifference> prepareAlignment(double minX,double minZ,double maxX,double maxZ,
                SparseSedimentSlabIntegrator.Window window,QueryLimits limits,Work work,SparseSedimentSlabIntegrator.Arithmetic a) {
            if(minX!=Math.rint(minX)||minZ!=Math.rint(minZ)||maxX!=minX+1||maxZ!=minZ+1
                    ||minX<Integer.MIN_VALUE||minX>Integer.MAX_VALUE||minZ<Integer.MIN_VALUE||minZ>Integer.MAX_VALUE)
                throw new IllegalArgumentException("Alignment requires one integer unit footprint");
            var triangles=field.originalSurfaceTriangles((int)minX,(int)minZ,work::add,count->{if(count>limits.maximumCandidates())throw new Halt("STRUCTURE_LIMIT");});
            var result=new ArrayList<SparseSedimentSlabIntegrator.ContactDifference>();var covered=SparseSedimentSlabIntegrator.ZERO;int entries=0;
            for(var triangle:triangles) {
                work.add(1);var vertices=new ArrayList<SparseSedimentSlabIntegrator.Vertex>();
                var phase=new ArrayList<SparseSedimentSlabIntegrator.Q>();var source=new ArrayList<SparseSedimentSlabIntegrator.Q>();
                for(var n:triangle.nodes()) {
                    work.add(1);var column=columns.get(n.id());if(column==null)throw new Halt("SOURCE_MISMATCH");
                    var bed=a.of(n.bedY());if(!bed.equals(a.of(column.bedrockY())))throw new Halt("SOURCE_BED_GEOMETRY_MISMATCH");
                    var top=bed;int layers=0;
                    for(var layer:column.layers()) {
                        work.add(1);if(++layers>limits.maximumLayers()||++entries>limits.maximumEntries())throw new Halt("STRUCTURE_LIMIT");
                        var height=a.of(layer.bulkMetres());if(height.signum()<=0)throw new Halt("SOURCE_MISMATCH");top=a.add(top,height);
                    }
                    var surface=a.of(n.surfaceY());if(surface.compareTo(bed)<0)throw new Halt("SOURCE_MISMATCH");
                    vertices.add(new SparseSedimentSlabIntegrator.Vertex(a.of(n.x()),a.of(n.z()),bed,SparseSedimentSlabIntegrator.ZERO,SparseSedimentSlabIntegrator.ZERO,SparseSedimentSlabIntegrator.ZERO));
                    phase.add(surface);source.add(top);
                }
                var horizontal=SparseSedimentSlabIntegrator.prepareHorizontal(vertices,window,a);
                var area=SparseSedimentSlabIntegrator.horizontalIntegral(horizontal,List.of(SparseSedimentSlabIntegrator.ONE,SparseSedimentSlabIntegrator.ONE,SparseSedimentSlabIntegrator.ONE),a);
                covered=a.add(covered,area);if(area.signum()==0)continue;
                work.add(1);result.add(SparseSedimentSlabIntegrator.prepareContactDifference(horizontal,phase,source,a));
            }
            if(!covered.equals(SparseSedimentSlabIntegrator.ONE))throw new Halt("SUPPORT_UNKNOWN");
            work.add(result.size()+1L);return List.copyOf(result);
        }
        private FootprintData prepareFootprint(double minX,double minZ,double maxX,double maxZ,SparseSedimentSlabIntegrator.Window w,
                QueryLimits limits,Work work,SparseSedimentSlabIntegrator.Arithmetic a) {
                var candidates=field.originalRectangleTriangles(minX,minZ,maxX,maxZ,work::add,
                        count -> {if(count>limits.maximumCandidates())throw new Halt("STRUCTURE_LIMIT");});
                var jobs=new ArrayList<SlabJob>();var footprintEvents=new TreeMap<Integer,Event>();
                var covered=SparseSedimentSlabIntegrator.ZERO;
                for(var triangle:candidates) {
                    work.add(1);var vertices=new ArrayList<SparseSedimentSlabIntegrator.Vertex>();
                    var nodeColumns=new ArrayList<NodeColumn>();var events=new TreeMap<Integer,Event>();
                    for(var n:triangle.nodes()) {
                        work.add(1);var column=columns.get(n.id());if(column==null)throw new Halt("SOURCE_MISMATCH");
                        nodeColumns.add(column);
                        vertices.add(new SparseSedimentSlabIntegrator.Vertex(a.of(n.x()),a.of(n.z()),a.of(column.bedrockY()),
                                SparseSedimentSlabIntegrator.ZERO,SparseSedimentSlabIntegrator.ZERO,SparseSedimentSlabIntegrator.ZERO));
                    }
                    var area=SparseSedimentSlabIntegrator.footprintArea(vertices,w,a);
                    if(area.signum()==0)continue;
                    covered=a.add(covered,area);
                    for(var column:nodeColumns)for(var layer:column.layers()) {
                        work.add(1);int key=layer.event().firstAcceptedTransfer();
                        Event previous=events.putIfAbsent(key,layer.event());
                        if(previous!=null&&!previous.equals(layer.event()))throw new Halt("SOURCE_MISMATCH");
                        if(events.size()>limits.maximumLayers())throw new Halt("STRUCTURE_LIMIT");
                    }
                    var low=new SparseSedimentSlabIntegrator.Q[]{vertices.get(0).low(),vertices.get(1).low(),vertices.get(2).low()};
                    int[] next={0,0,0};
                    for(var event:events.values()) {
                        work.add(1);int key=event.firstAcceptedTransfer();
                        if(!footprintEvents.containsKey(key)) {
                            if(footprintEvents.size()==limits.maximumLayers())throw new Halt("STRUCTURE_LIMIT");
                            footprintEvents.put(key,event);
                        } else if(!footprintEvents.get(key).equals(event))throw new Halt("SOURCE_MISMATCH");
                        var sources=new TreeMap<String,ArealSource[]>();
                        var height=new SparseSedimentSlabIntegrator.Q[3];
                        for(int i=0;i<3;i++) {
                            work.add(1);height[i]=SparseSedimentSlabIntegrator.ZERO;var column=nodeColumns.get(i);
                            if(next[i]<column.layers().size()&&column.layers().get(next[i]).event().firstAcceptedTransfer()==key) {
                                var layer=column.layers().get(next[i]++);height[i]=a.of(layer.bulkMetres());
                                for(var source:layer.sources()) {
                                    work.add(1);var entries=sources.get(source.id());
                                    if(entries==null) {
                                        if(sources.size()>=limits.maximumEntries())throw new Halt("STRUCTURE_LIMIT");
                                        entries=new ArealSource[3];sources.put(source.id(),entries);
                                    }
                                    if(entries[i]!=null)throw new Halt("SOURCE_MISMATCH");entries[i]=source;
                                }
                            }
                        }
                        for(var source:sources.entrySet()) {
                            work.add(1);if(jobs.size()==limits.maximumEntries())throw new Halt("STRUCTURE_LIMIT");
                            GeologicalMaterial rock=null;var input=new ArrayList<SparseSedimentSlabIntegrator.Vertex>();
                            for(int i=0;i<3;i++) {
                                var s=source.getValue()[i];
                                if(s!=null) {if(rock!=null&&!rock.equals(s.sourceRock()))throw new Halt("SOURCE_MISMATCH");rock=s.sourceRock();}
                                var v=vertices.get(i);
                                input.add(new SparseSedimentSlabIntegrator.Vertex(v.x(),v.z(),low[i],height[i],
                                        s==null?SparseSedimentSlabIntegrator.ZERO:a.of(s.solidMetres()),
                                        s==null?SparseSedimentSlabIntegrator.ZERO:a.of(s.massKgPerSquareMetre())));
                            }
                            jobs.add(new SlabJob(triangle.id(),event,source.getKey(),Objects.requireNonNull(rock),List.copyOf(input)));
                        }
                        for(int i=0;i<3;i++)low[i]=a.add(low[i],height[i]);
                    }
                }
                var expectedArea=a.mul(a.sub(w.maxX(),w.minX()),a.sub(w.maxZ(),w.minZ()));
                if(!covered.equals(expectedArea))throw new Halt("SUPPORT_UNKNOWN");
                work.add(1L+jobs.size()+footprintEvents.size());
                return new FootprintData(covered,jobs,new ArrayList<>(footprintEvents.values()));
        }
        private CertifiedFootprintSlice observeFootprint(FootprintData data,double minX,double minZ,double maxX,double maxZ,
                double minY,double maxY,SparseSedimentSlabIntegrator.Window w,IntegrationPolicy policy,boolean sharedGeometry,boolean moments,
                PreparedMomentFootprint preparedMoments,List<CertifiedGeometrySlice> captured,Work work,SparseSedimentSlabIntegrator.Arithmetic a) {
                var jobs=data.jobs;var covered=data.area;var totals=new TreeMap<Integer,CertifiedLayerSum>();
                if(preparedMoments==null)for(var event:data.events) {work.add(1);totals.put(event.firstAcceptedTransfer(),new CertifiedLayerSum(event));}
                var divisor=a.of(2L*Math.max(1,jobs.size()));
                var solidError=a.div(a.of(policy.maximumSolidWidthM3()),divisor);
                var massError=a.div(a.of(policy.maximumMassWidthKg()),divisor);
                var geometry=new java.util.HashMap<SlabKey,SparseSedimentSlabIntegrator.Prepared>();
                if(moments) {
                    var integrationSolidError=a.div(solidError,a.of(2));var integrationMassError=a.div(massError,a.of(2));
                    var groups=preparedMoments==null?prepareMomentGroups(data,work):preparedMoments.groups;
                    for(var grouped:groups) {
                        var group=grouped.jobs;
                        work.add(1L+group.size());var first=group.getFirst();SparseSedimentSlabIntegrator.Prepared prepared;
                        if(preparedMoments==null)prepared=SparseSedimentSlabIntegrator.prepare(first.vertices,w,a);
                        else if(preparedMoments.columns!=null) {
                            work.add(1);var key=new SlabKey(first.triangle,first.event.firstAcceptedTransfer());var column=preparedMoments.columns.get(key);
                            if(column==null)throw new Halt("SOURCE_MISMATCH");
                            if(SparseSedimentSlabIntegrator.columnDisjoint(column,w,a))continue;
                            work.add(1);var expanded=preparedMoments.expanded.get(key);
                            if(expanded==null) {
                                expanded=SparseSedimentSlabIntegrator.expandColumn(column,a);
                                work.add(1);preparedMoments.expanded.put(key,expanded);
                            }
                            prepared=SparseSedimentSlabIntegrator.prepareColumnSlab(expanded,w,a);
                        } else {
                            work.add(1);var horizontal=preparedMoments.horizontal.get(first.triangle);
                            if(horizontal==null) {
                                horizontal=SparseSedimentSlabIntegrator.prepareHorizontal(first.vertices,w,a);
                                work.add(1);preparedMoments.horizontal.put(first.triangle,horizontal);
                            }
                            prepared=SparseSedimentSlabIntegrator.prepareOnFootprint(horizontal,first.vertices,w,a);
                        }
                        if(preparedMoments!=null) {
                            work.add(1);if(prepared.empty())continue;
                            if(!totals.containsKey(first.event.firstAcceptedTransfer())) {
                                var eventSources=preparedMoments.eventSources.get(first.event.firstAcceptedTransfer());
                                var sum=new CertifiedLayerSum(eventSources.event);
                                for(var source:eventSources.sources) {work.add(1);sum.sources.put(source.id,new CertifiedSourceSum(source.id,source.rock));}
                                work.add(1);totals.put(first.event.firstAcceptedTransfer(),sum);
                            }
                        }
                        var values=group.size()<3?null:SparseSedimentSlabIntegrator.integratePreparedGroup(prepared,
                                grouped.sources,integrationSolidError,integrationMassError,policy.maximumDepth(),policy.maximumTerms(),a);
                        for(int i=0;i<group.size();i++) {
                            work.add(1);var job=group.get(i);
                            var value=values==null?SparseSedimentSlabIntegrator.integratePrepared(prepared,job.vertices,integrationSolidError,integrationMassError,
                                    policy.maximumDepth(),policy.maximumTerms(),a):values.get(i);
                            // Reserve half of each source allowance for directed dyadic
                            // enclosure before cross-triangle sums. Exact stocks stay exact.
                            value=new SparseSedimentSlabIntegrator.Result(value.bulk(),momentBound(value.solid(),solidError,a),momentBound(value.mass(),massError,a));
                            totals.get(job.event.firstAcceptedTransfer()).add(job,value,a);
                        }
                    }
                } else for(var job:jobs) {
                    work.add(1);SparseSedimentSlabIntegrator.Result value;
                    if(sharedGeometry) {
                        work.add(1);var key=new SlabKey(job.triangle,job.event.firstAcceptedTransfer());var prepared=geometry.get(key);
                        if(prepared==null) {prepared=SparseSedimentSlabIntegrator.prepare(job.vertices,w,a);work.add(1);geometry.put(key,prepared);}
                        value=SparseSedimentSlabIntegrator.integratePrepared(prepared,job.vertices,solidError,massError,
                                policy.maximumDepth(),policy.maximumTerms(),a);
                    } else value=SparseSedimentSlabIntegrator.integrate(job.vertices,w,solidError,massError,
                            policy.maximumDepth(),policy.maximumTerms(),a);
                    totals.get(job.event.firstAcceptedTransfer()).add(job,value,a);
                }
                var result=new ArrayList<CertifiedLayer>();var bulk=SparseSedimentSlabIntegrator.ZERO;
                var exactLayers=captured==null?null:new ArrayList<ExactLayerGeometry>();
                var solid=SparseSedimentSlabIntegrator.Bound.zero();var mass=SparseSedimentSlabIntegrator.Bound.zero();
                for(var layer:totals.values()) {
                    work.add(1);if(layer.bulk.signum()==0)continue;
                    var sources=new ArrayList<CertifiedSource>();
                    for(var s:layer.sources.values()) {
                        work.add(1);sources.add(new CertifiedSource(s.id,s.rock,enclose(s.solid,a),enclose(s.mass,a)));
                        solid=solid.plus(s.solid,a);mass=mass.plus(s.mass,a);
                    }
                    bulk=a.add(bulk,layer.bulk);result.add(new CertifiedLayer(layer.event,enclose(new SparseSedimentSlabIntegrator.Bound(layer.bulk,layer.bulk),a),sources));
                    if(exactLayers!=null) {work.add(1L+(layer.bulk.n().bitLength()+(long)layer.bulk.d().bitLength())/64);
                        exactLayers.add(new ExactLayerGeometry(layer.event,new ExactRational(layer.bulk.n(),layer.bulk.d())));}
                }
                var solidBound=enclose(solid,a);var massBound=enclose(mass,a);
                if(a.sub(a.of(solidBound.upper()),a.of(solidBound.lower())).compareTo(a.of(policy.maximumSolidWidthM3()))>0
                        ||a.sub(a.of(massBound.upper()),a.of(massBound.lower())).compareTo(a.of(policy.maximumMassWidthKg()))>0)
                    throw new Halt("OUTPUT_PRECISION_UNRESOLVED");
                String queryModel=moments?CERTIFIED_MOMENT_QUERY:CERTIFIED_SLAB_QUERY;
                String observer=NaturalDigests.digest(queryModel,fingerprint,policy.toString(),Double.toHexString(minX),Double.toHexString(minZ),
                        Double.toHexString(maxX),Double.toHexString(maxZ),Double.toHexString(minY),Double.toHexString(maxY));
                work.add(1L+result.size());PlanningCancellation.checkpoint();
                var output=new CertifiedFootprintSlice(fingerprint,queryModel,observer,policy,
                        minX,minZ,maxX,maxZ,minY,maxY,enclose(new SparseSedimentSlabIntegrator.Bound(covered,covered),a),
                        enclose(new SparseSedimentSlabIntegrator.Bound(bulk,bulk),a),solidBound,massBound,result);
                if(captured!=null) {
                    work.add(2L+exactLayers.size()+(bulk.n().bitLength()+(long)bulk.d().bitLength())/64);
                    captured.add(new CertifiedGeometrySlice(output,new ExactRational(bulk.n(),bulk.d()),exactLayers));
                }
                return output;
        }
        private static Enclosure enclose(SparseSedimentSlabIntegrator.Bound b,SparseSedimentSlabIntegrator.Arithmetic a) {
            return new Enclosure(a.rounded(b.lower(),false),a.rounded(b.upper(),true));
        }
        private static SparseSedimentSlabIntegrator.Bound momentBound(SparseSedimentSlabIntegrator.Bound b,
                SparseSedimentSlabIntegrator.Q error,SparseSedimentSlabIntegrator.Arithmetic a) {
            var result=b.lower().equals(b.upper())?b:a.dyadicEnclosure(b,a.div(error,a.of(2)));
            if(a.sub(result.upper(),result.lower()).compareTo(error)>0)throw new Halt("OUTPUT_PRECISION_UNRESOLVED");
            return result;
        }
        private record SlabJob(String triangle,Event event,String id,GeologicalMaterial rock,List<SparseSedimentSlabIntegrator.Vertex> vertices) { }
        private record SlabKey(String triangle,int event) { }
        private record ObservedSlab(CertifiedFootprintSlice sources,CertifiedGeometrySlice geometry,GeometryAlignment alignment) { }
        private record MomentGroup(List<SlabJob> jobs,List<List<SparseSedimentSlabIntegrator.Vertex>> sources) {
            private MomentGroup {jobs=List.copyOf(jobs);sources=List.copyOf(sources);}
        }
        private record SourceIdentity(String id,GeologicalMaterial rock) { }
        private record EventSources(Event event,List<SourceIdentity> sources) {
            private EventSources {sources=List.copyOf(sources);}
        }
        private static final class PreparedMomentFootprint {
            final List<MomentGroup> groups;
            final Map<Integer,EventSources> eventSources;
            final java.util.HashMap<String,SparseSedimentSlabIntegrator.HorizontalFootprint> horizontal=new java.util.HashMap<>();
            final java.util.HashMap<SlabKey,SparseSedimentSlabIntegrator.ColumnGeometry> columns;
            final java.util.HashMap<SlabKey,SparseSedimentSlabIntegrator.ColumnExpansion> expanded;
            PreparedMomentFootprint(List<MomentGroup> groups,Map<Integer,EventSources> eventSources,boolean compiledColumns) {
                this.groups=List.copyOf(groups);this.eventSources=Map.copyOf(eventSources);
                columns=compiledColumns?new java.util.HashMap<>():null;expanded=compiledColumns?new java.util.HashMap<>():null;
            }
        }
        private static List<MomentGroup> prepareMomentGroups(FootprintData data,Work work) {
            var groups=new java.util.LinkedHashMap<SlabKey,ArrayList<SlabJob>>();
            for(var job:data.jobs) {
                work.add(1);groups.computeIfAbsent(new SlabKey(job.triangle,job.event.firstAcceptedTransfer()),key->new ArrayList<>()).add(job);
            }
            var result=new ArrayList<MomentGroup>();
            for(var group:groups.values()) {
                work.add(1L+group.size());var sources=new ArrayList<List<SparseSedimentSlabIntegrator.Vertex>>();
                for(var job:group)sources.add(job.vertices);
                result.add(new MomentGroup(group,sources));
            }
            work.add(1L+result.size());return List.copyOf(result);
        }
        private static PreparedMomentFootprint prepareMomentFootprint(FootprintData data,Work work,boolean compiledColumns) {
            var groups=prepareMomentGroups(data,work);var identities=new TreeMap<Integer,TreeMap<String,GeologicalMaterial>>();
            for(var job:data.jobs) {
                work.add(1);var sources=identities.computeIfAbsent(job.event.firstAcceptedTransfer(),key->new TreeMap<>());
                var previous=sources.putIfAbsent(job.id,job.rock);if(previous!=null&&!previous.equals(job.rock))throw new Halt("SOURCE_MISMATCH");
            }
            var eventSources=new TreeMap<Integer,EventSources>();
            for(var event:data.events) {
                work.add(1);var sources=new ArrayList<SourceIdentity>();
                var entries=identities.get(event.firstAcceptedTransfer());
                if(entries!=null)for(var entry:entries.entrySet()) {work.add(1);sources.add(new SourceIdentity(entry.getKey(),entry.getValue()));}
                eventSources.put(event.firstAcceptedTransfer(),new EventSources(event,sources));
            }
            work.add(1L+eventSources.size());return new PreparedMomentFootprint(groups,eventSources,compiledColumns);
        }
        private record FootprintData(SparseSedimentSlabIntegrator.Q area,List<SlabJob> jobs,List<Event> events) {
            private FootprintData {jobs=List.copyOf(jobs);events=List.copyOf(events);}
        }
        private static final class CertifiedSourceSum {
            final String id;final GeologicalMaterial rock;
            SparseSedimentSlabIntegrator.Bound solid=SparseSedimentSlabIntegrator.Bound.zero(),mass=SparseSedimentSlabIntegrator.Bound.zero();
            CertifiedSourceSum(String id,GeologicalMaterial rock) {this.id=id;this.rock=rock;}
        }
        private static final class CertifiedLayerSum {
            final Event event;SparseSedimentSlabIntegrator.Q bulk=SparseSedimentSlabIntegrator.ZERO;
            final TreeMap<String,SparseSedimentSlabIntegrator.Q> triangleBulk=new TreeMap<>();
            final TreeMap<String,CertifiedSourceSum> sources=new TreeMap<>();
            CertifiedLayerSum(Event event) {this.event=event;}
            void add(SlabJob job,SparseSedimentSlabIntegrator.Result value,SparseSedimentSlabIntegrator.Arithmetic a) {
                // Each source repeats the same layer volume on this triangle.
                var previous=triangleBulk.putIfAbsent(job.triangle,value.bulk());
                if(previous==null)bulk=a.add(bulk,value.bulk());else if(!previous.equals(value.bulk()))throw new Halt("SOURCE_MISMATCH");
                var s=sources.get(job.id);
                if(s==null) {s=new CertifiedSourceSum(job.id,job.rock);sources.put(job.id,s);}
                else if(!s.rock.equals(job.rock))throw new Halt("SOURCE_MISMATCH");
                s.solid=s.solid.plus(value.solid(),a);s.mass=s.mass.plus(value.mass(),a);
            }
        }
    }
    private static void finitePoint(double x, double z) {
        PlanningCancellation.checkpoint();
        if (!Double.isFinite(x) || !Double.isFinite(z)) throw new IllegalArgumentException("Finite coordinates required");
    }
}
