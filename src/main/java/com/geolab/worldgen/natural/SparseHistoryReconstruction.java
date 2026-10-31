package com.geolab.worldgen.natural;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.LongConsumer;
import com.geolab.worldgen.performance.PlanningCancellation;

/**
 * Conservative interpolation of an executed sparse history.
 *
 * <p>This class is deliberately a consumer of physical evidence.  It does
 * not construct a mesh from an observer rectangle, extrapolate outside the
 * supplied triangles, or turn an incomplete solver result into a field.  A
 * frozen field is C0 piecewise linear; no C1 or drainage-closure claim is
 * made.</p>
 */
public final class SparseHistoryReconstruction {
    public static final String VERSION = "sparse-history-reconstruction-v1";
    public static final String METERED_PREPARATION_VERSION = "sparse-reconstruction-structural-work-v1";
    private static final LongConsumer UNMETERED = count -> {};
    private static final double EPS = 1e-10;
    private SparseHistoryReconstruction() {}

    /** Stable triangle identity. Vertex order is geometric orientation, not a
     * list-order convenience: every triangle must be counter-clockwise. */
    public record Triangle(String id, String a, String b, String c) {
        public Triangle {
            text(id); text(a); text(b); text(c);
            if (a.equals(b) || a.equals(c) || b.equals(c))
                throw new IllegalArgumentException("Triangle has repeated vertex");
        }
        EdgeKey edgeAB() { return new EdgeKey(a, b); }
        EdgeKey edgeBC() { return new EdgeKey(b, c); }
        EdgeKey edgeCA() { return new EdgeKey(c, a); }
        List<String> vertices() { return List.of(a, b, c); }
    }

    /** A column sampled from the reconstructed continuous physical field. */
    public record Column(double xMetres, double zMetres, double bedrockYMetres,
                         double bulkSedimentThicknessMetres, double solidPerAreaMetres,
                         double porosity, double surfaceYMetres,
                         double mobileSolidPerAreaMetres, double retainedRunoffPerAreaMetres,
                         String triangleId) {
        public Column {
            finite(xMetres, zMetres, bedrockYMetres, bulkSedimentThicknessMetres,
                    solidPerAreaMetres, porosity, surfaceYMetres,
                    mobileSolidPerAreaMetres, retainedRunoffPerAreaMetres);
            if (bulkSedimentThicknessMetres < -EPS || solidPerAreaMetres < -EPS
                    || mobileSolidPerAreaMetres < -EPS || retainedRunoffPerAreaMetres < -EPS
                    || porosity < -EPS || porosity > 1 + EPS)
                throw new IllegalArgumentException("Negative or invalid reconstructed column");
            text(triangleId);
        }
        public double sedimentSolidCubicMetres(double areaSquareMetres) {
            if (!(areaSquareMetres >= 0) || !Double.isFinite(areaSquareMetres))
                throw new IllegalArgumentException("Invalid integration area");
            return solidPerAreaMetres * areaSquareMetres;
        }
    }

    /** An immutable native one-metre sample, including explicit support. */
    public record NativeSample(int x, int z, boolean supported, Column column) {
        public NativeSample {
            if (supported != (column != null))
                throw new IllegalArgumentException("Native support mask and column disagree");
        }
    }

    /** Native sampling result.  Unsupported entries have no fabricated value. */
    public static final class NativeSamples {
        private final int minX, minZ, width, depth;
        private final List<NativeSample> samples;
        private final Set<Long> supportMask;
        private final String fingerprint;
        private NativeSamples(int minX, int minZ, int width, int depth, List<NativeSample> samples) {
            if (width < 1 || depth < 1) throw new IllegalArgumentException("Empty native sample window");
            this.minX = minX; this.minZ = minZ; this.width = width; this.depth = depth;
            this.samples = List.copyOf(samples);
            var mask = new TreeSet<Long>();
            for (NativeSample sample : this.samples) if (sample.supported()) mask.add(key(sample.x(), sample.z()));
            supportMask = Collections.unmodifiableSet(mask);
            fingerprint = NaturalDigests.digest(VERSION, Integer.toString(minX), Integer.toString(minZ),
                    Integer.toString(width), Integer.toString(depth), this.samples.toString());
        }
        public int minX() { return minX; }
        public int minZ() { return minZ; }
        public int width() { return width; }
        public int depth() { return depth; }
        public List<NativeSample> samples() { return samples; }
        public Set<Long> supportMask() { return supportMask; }
        /** Explicit support query using the native coordinate pair. */
        public boolean isSupported(int x, int z) { return supported(x, z); }
        public List<Column> supportedColumns() {
            var out = new ArrayList<Column>();
            for (NativeSample sample : samples) if (sample.supported()) out.add(sample.column());
            return List.copyOf(out);
        }
        public List<NativeSample> columns() { return samples; }
        /** Unit-area sum for accounting after a caller has accepted the
         * exact integer support mask. This is a sampled quantity, so it does
         * not silently claim equality with the continuous integral. */
        public double sampledSolidVolumeCubicMetres() {
            double total = 0; for (NativeSample sample : samples) if (sample.supported()) total += sample.column().solidPerAreaMetres();
            return total;
        }
        public double sampledMobileSolidCubicMetres() {
            double total = 0; for (NativeSample sample : samples) if (sample.supported()) total += sample.column().mobileSolidPerAreaMetres();
            return total;
        }
        public double sampledRetainedRunoffCubicMetres() {
            double total = 0; for (NativeSample sample : samples) if (sample.supported()) total += sample.column().retainedRunoffPerAreaMetres();
            return total;
        }
        public String fingerprint() { return fingerprint; }
        public NativeSample at(int x, int z) {
            if ((long) x < minX || (long) z < minZ || (long) x >= (long) minX + width || (long) z >= (long) minZ + depth)
                throw new IllegalArgumentException("Native coordinate outside sampled window");
            return samples.get((z - minZ) * width + (x - minX));
        }
        public Optional<Column> sample(int x, int z) { return Optional.ofNullable(at(x, z).column()); }
        public boolean supported(int x, int z) { return at(x, z).supported(); }
        private static long key(int x, int z) { return ((long) x << 32) ^ (z & 0xffffffffL); }
    }

    /** A requested metre footprint extends beyond the frozen physical field. */
    public static final class UnsupportedFootprintException extends IllegalArgumentException {
        public UnsupportedFootprintException(int x, int z, double coveredArea) {
            super("One-metre footprint lacks complete physical support: " + x + "," + z + " area=" + coveredArea);
        }
    }

    /** Immutable field and both independently frozen epochs. */
    public static final class Frozen {
        private final String fingerprint;
        private final FrozenField initial, finalField;
        private final List<Triangle> triangles;
        private final double initialSolidVolume, finalSolidVolume;
        private final double initialBulkVolume, finalBulkVolume;
        private final MaterialLedger materialLedger;
        private final WaterLedger waterLedger;
        private Frozen(String fingerprint, FrozenField initial, FrozenField finalField,
                       List<Triangle> triangles, double initialSolidVolume, double finalSolidVolume,
                       double initialBulkVolume, double finalBulkVolume,
                       MaterialLedger materialLedger, WaterLedger waterLedger) {
            this.fingerprint = fingerprint; this.initial = initial; this.finalField = finalField;
            this.triangles = List.copyOf(triangles); this.initialSolidVolume = initialSolidVolume;
            this.finalSolidVolume = finalSolidVolume; this.initialBulkVolume = initialBulkVolume;
            this.finalBulkVolume = finalBulkVolume;
            this.materialLedger = materialLedger; this.waterLedger = waterLedger;
        }
        public String fingerprint() { return fingerprint; }
        public FrozenField initial() { return initial; }
        public FrozenField finalField() { return finalField; }
        public FrozenField before() { return initial; }
        public FrozenField after() { return finalField; }
        public List<Triangle> triangles() { return triangles; }
        public double initialSolidVolumeCubicMetres() { return initialSolidVolume; }
        public double finalSolidVolumeCubicMetres() { return finalSolidVolume; }
        public double initialBulkVolumeCubicMetres() { return initialBulkVolume; }
        public double finalBulkVolumeCubicMetres() { return finalBulkVolume; }
        public MaterialLedger materialLedger() { return materialLedger; }
        public WaterLedger waterLedger() { return waterLedger; }
        public NativeSamples sampleInitialNative(int minX, int minZ, int width, int depth) {
            return initial.sampleNative(minX, minZ, width, depth);
        }
        public NativeSamples sampleFinalNative(int minX, int minZ, int width, int depth) {
            return finalField.sampleNative(minX, minZ, width, depth);
        }
    }

    /** Solid account copied from, and bound to, the executed solver result. */
    public record MaterialLedger(double initialSedimentCubicMetres,
                                 double detachedBedrockCubicMetres,
                                 double entrainedSedimentCubicMetres,
                                 double suppliedSourceCubicMetres,
                                 double remainingSourceCubicMetres,
                                 double depositedCubicMetres,
                                 double hillslopeTransferredCubicMetres,
                                 double exportedCubicMetres,
                                 double finalSedimentCubicMetres,
                                 double mobileStorageCubicMetres,
                                 double residualCubicMetres) {
        public MaterialLedger {
            finite(initialSedimentCubicMetres, detachedBedrockCubicMetres, entrainedSedimentCubicMetres,
                    suppliedSourceCubicMetres, remainingSourceCubicMetres, depositedCubicMetres,
                    hillslopeTransferredCubicMetres, exportedCubicMetres, finalSedimentCubicMetres,
                    mobileStorageCubicMetres, residualCubicMetres);
            if (initialSedimentCubicMetres < 0 || detachedBedrockCubicMetres < 0
                    || entrainedSedimentCubicMetres < 0 || suppliedSourceCubicMetres < 0
                    || remainingSourceCubicMetres < 0 || depositedCubicMetres < 0
                    || hillslopeTransferredCubicMetres < 0 || exportedCubicMetres < 0
                    || finalSedimentCubicMetres < 0 || mobileStorageCubicMetres < 0)
                throw new IllegalArgumentException("Negative material ledger quantity");
        }
        public double accountedInputCubicMetres() { return initialSedimentCubicMetres + detachedBedrockCubicMetres + suppliedSourceCubicMetres; }
        public double accountedOutputCubicMetres() { return finalSedimentCubicMetres + mobileStorageCubicMetres + exportedCubicMetres; }
    }

    /** Water account remains a declared sparse proxy; it is not global closure. */
    public record WaterLedger(double rainfallCubicMetres, double nonRunoffCubicMetres,
                              double runoffCubicMetres, double boundaryInflowCubicMetres,
                              double outletExportCubicMetres, double retainedRunoffCubicMetres,
                              double residualCubicMetres) {
        public WaterLedger {
            finite(rainfallCubicMetres, nonRunoffCubicMetres, runoffCubicMetres,
                    boundaryInflowCubicMetres, outletExportCubicMetres,
                    retainedRunoffCubicMetres, residualCubicMetres);
            if (rainfallCubicMetres < 0 || nonRunoffCubicMetres < 0 || runoffCubicMetres < 0
                    || boundaryInflowCubicMetres < 0 || outletExportCubicMetres < 0
                    || retainedRunoffCubicMetres < 0)
                throw new IllegalArgumentException("Negative water ledger quantity");
        }
    }

    /** Piecewise-linear field over exactly the supplied triangulated support. */
    public static final class FrozenField {
        private final List<Triangle> triangles;
        private final Map<String, Vertex> vertices;
        private final String fingerprint;
        private final TriangleIndex index;
        private FrozenField(List<Triangle> triangles, Map<String, Vertex> vertices, String fingerprint) {
            this(triangles, vertices, fingerprint, UNMETERED);
        }
        private FrozenField(List<Triangle> triangles, Map<String, Vertex> vertices, String fingerprint, LongConsumer work) {
            work.accept((long) triangles.size() + vertices.size());
            this.triangles = List.copyOf(triangles); this.vertices = Collections.unmodifiableMap(new TreeMap<>(vertices));
            this.fingerprint = fingerprint;
            this.index = new TriangleIndex(this.triangles, this.vertices, work);
        }
        public String fingerprint() { return fingerprint; }
        public List<Triangle> triangles() { return triangles; }
        public Set<String> vertexIds() { return Collections.unmodifiableSet(new TreeSet<>(vertices.keySet())); }
        public Column sample(double xMetres, double zMetres) {
            finite(xMetres, zMetres);
            int ordinal = index.firstContaining(xMetres, zMetres);
            if (ordinal < triangles.size()) {
                var entry = index.entries[ordinal];
                return interpolate(entry.triangle().id(), barycentric(xMetres, zMetres, entry.a(), entry.b(), entry.c()),
                        entry.a(), entry.b(), entry.c(), xMetres, zMetres);
            }
            throw new IllegalArgumentException("Coordinate lies outside supplied physical support");
        }
        public Column at(double xMetres, double zMetres) { return sample(xMetres, zMetres); }
        /** Raw basis of the canonical source triangle. Consumers requiring a
         * convex mixture must reject negative roundoff weights, not clamp them. */
        public PointBasis pointBasis(double xMetres, double zMetres, LongConsumer consumer) {
            return pointBasis(xMetres, zMetres, consumer, count -> { });
        }
        public PointBasis pointBasis(double xMetres, double zMetres, LongConsumer consumer,
                                     java.util.function.IntConsumer admitCandidate) {
            Objects.requireNonNull(consumer); Objects.requireNonNull(admitCandidate); finite(xMetres, zMetres);
            LongConsumer work = count -> { PlanningCancellation.checkpoint(); consumer.accept(count); };
            int[] candidates = {0};
            int ordinal = index.root.firstContaining(xMetres, zMetres, index.entries.length, work,
                    () -> admitCandidate.accept(++candidates[0]));
            if (ordinal == index.entries.length) throw new IllegalArgumentException("Coordinate lacks supplied physical support");
            work.accept(8); var entry = index.entries[ordinal];
            var w = barycentric(xMetres, zMetres, entry.a(), entry.b(), entry.c());
            return new PointBasis(entry.triangle().id(), List.of(new BasisWeight(entry.a().id(), w[0]),
                    new BasisWeight(entry.b().id(), w[1]), new BasisWeight(entry.c().id(), w[2])),
                    interpolate(entry.triangle().id(), w, entry.a(), entry.b(), entry.c(), xMetres, zMetres));
        }
        public Column column(double xMetres, double zMetres) { return sample(xMetres, zMetres); }
        public Optional<Column> sampleIfSupported(double xMetres, double zMetres) {
            try { return Optional.of(sample(xMetres, zMetres)); }
            catch (IllegalArgumentException outside) { return Optional.empty(); }
        }
        public boolean supports(double xMetres, double zMetres) { return sampleIfSupported(xMetres, zMetres).isPresent(); }
        public NativeSamples sampleNative(int minX, int minZ, int width, int depth) {
            if (width < 1 || depth < 1) throw new IllegalArgumentException("Empty native sample window");
            var out = new ArrayList<NativeSample>(Math.multiplyExact(width, depth));
            for (long zz = minZ; zz < (long) minZ + depth; zz++) for (long xx = minX; xx < (long) minX + width; xx++) {
                int x = Math.toIntExact(xx), z = Math.toIntExact(zz);
                Optional<Column> value = sampleIfSupported(x, z);
                out.add(new NativeSample(x, z, value.isPresent(), value.orElse(null)));
            }
            return new NativeSamples(minX, minZ, width, depth, out);
        }
        public NativeSamples nativeSamples(int minX, int minZ, int width, int depth) {
            return sampleNative(minX, minZ, width, depth);
        }
        /** Area averages of complete one-square-metre footprints. Unlike point
         * samples these preserve the integral of the piecewise-linear field. */
        public NativeSamples sampleNativeFootprints(int minX, int minZ, int width, int depth) {
            if (width < 1 || depth < 1) throw new IllegalArgumentException("Empty native footprint window");
            var out = new ArrayList<NativeSample>(Math.multiplyExact(width, depth));
            for (long zz = minZ; zz < (long) minZ + depth; zz++) for (long xx = minX; xx < (long) minX + width; xx++) {
                int x = Math.toIntExact(xx), z = Math.toIntExact(zz);
                try {
                    out.add(new NativeSample(x, z, true, integrateFootprint(x, z)));
                } catch (UnsupportedFootprintException outsideSupport) {
                    // Keep the same explicit support-mask semantics as
                    // sampleNative: an exterior footprint is an omission,
                    // while a supported footprint must still integrate fully.
                    out.add(new NativeSample(x, z, false, null));
                }
            }
            return new NativeSamples(minX, minZ, width, depth, out);
        }
        public Column integrateFootprint(int x, int z) {
            Box footprint = new Box(x, z, (double) x + 1, (double) z + 1);
            var candidates = new ArrayList<Integer>();
            index.root.overlapping(footprint, -1, candidates::add);
            candidates.sort(Integer::compare);
            double area = 0, bed = 0, bulk = 0, solid = 0, mobile = 0, water = 0;
            var used = new ArrayList<String>();
            for (int ordinal : candidates) {
                var entry = index.entries[ordinal];
                List<ClipVertex> polygon = clipTriangle(entry, footprint);
                double[] weights = integratedWeights(polygon, x, z);
                double covered = weights[0] + weights[1] + weights[2];
                if (covered == 0) continue;
                area += covered; used.add(entry.triangle().id());
                Vertex a = entry.a(), b = entry.b(), c = entry.c();
                bed += weighted(weights, a.bedrock(), b.bedrock(), c.bedrock());
                bulk += weighted(weights, a.bulkThickness(), b.bulkThickness(), c.bulkThickness());
                solid += weighted(weights, a.solidPerArea(), b.solidPerArea(), c.solidPerArea());
                mobile += weighted(weights, a.mobilePerArea(), b.mobilePerArea(), c.mobilePerArea());
                water += weighted(weights, a.retainedPerArea(), b.retainedPerArea(), c.retainedPerArea());
            }
            if (Math.abs(area - 1) > 1e-9)
                throw new UnsupportedFootprintException(x, z, area);
            double porosity = bulk > 0 ? 1 - solid / bulk : 0;
            if (porosity < -EPS || porosity > 1 + EPS)
                throw new IllegalArgumentException("Integrated sediment has invalid solid/bulk ratio");
            return new Column(x + .5, z + .5, bed, bulk, solid, porosity, bed + bulk,
                    mobile, water, "footprint/" + String.join("|", used));
        }
        /** Exact triangle clipping of a complete metre footprint. The source
         * triangle maximum is a conservative surface bound without trusting
         * rounded clipping weights to prove a native voxel is above the bed. */
        public List<SurfacePatch> surfaceFootprint(int x, int z, LongConsumer consumer) {
            return surfaceFootprint(x, z, consumer, count -> { });
        }
        public List<SurfacePatch> surfaceFootprint(int x, int z, LongConsumer consumer, java.util.function.IntConsumer admitCandidate) {
            Objects.requireNonNull(consumer);
            LongConsumer work = count -> { PlanningCancellation.checkpoint(); consumer.accept(count); };
            Box footprint = new Box(x, z, (double) x + 1, (double) z + 1);
            var candidates = new ArrayList<Integer>();
            index.root.overlapping(footprint, -1, ordinal -> { work.accept(1); admitCandidate.accept(candidates.size() + 1); candidates.add(ordinal); }, work);
            work.accept((long) candidates.size() * (1 + (candidates.size() <= 1 ? 0 : 32 - Integer.numberOfLeadingZeros(candidates.size() - 1))));
            candidates.sort(Integer::compare);
            var patches = new ArrayList<SurfacePatch>(); double area = 0;
            for (int ordinal : candidates) {
                work.accept(32); var entry = index.entries[ordinal];
                var polygon = clipTriangle(entry, footprint);
                double[] weights = integratedWeights(polygon, x, z);
                double covered = weights[0] + weights[1] + weights[2];
                if (covered == 0) continue;
                var points = new ArrayList<SurfacePoint>();
                Vertex a = entry.a(), b = entry.b(), c = entry.c();
                for (var p : polygon) {
                    work.accept(3);
                    double bed = p.wa() * a.bedrock() + p.wb() * b.bedrock() + p.wc() * c.bedrock();
                    double y = p.wa() * (a.bedrock() + a.bulkThickness())
                            + p.wb() * (b.bedrock() + b.bulkThickness()) + p.wc() * (c.bedrock() + c.bulkThickness());
                    finite(bed, y); points.add(new SurfacePoint(p.x(), p.z(), bed, y));
                }
                double bound = Math.max(a.bedrock() + a.bulkThickness(),
                        Math.max(b.bedrock() + b.bulkThickness(), c.bedrock() + c.bulkThickness()));
                double lowSurface = Math.min(a.bedrock() + a.bulkThickness(),
                        Math.min(b.bedrock() + b.bulkThickness(), c.bedrock() + c.bulkThickness()));
                double minBed = Math.min(a.bedrock(), Math.min(b.bedrock(), c.bedrock()));
                double maxBed = Math.max(a.bedrock(), Math.max(b.bedrock(), c.bedrock()));
                double solid = weighted(weights, a.solidPerArea(), b.solidPerArea(), c.solidPerArea());
                area += covered; patches.add(new SurfacePatch(entry.triangle().id(), points, covered, bound,
                        lowSurface, minBed, maxBed, solid));
            }
            if (!Double.isFinite(area) || Math.abs(area - 1) > 1e-9)
                throw new IllegalArgumentException("Water footprint lacks complete physical support: " + x + "," + z + " area=" + area);
            work.accept(patches.size()); return List.copyOf(patches);
        }
        /** Integral of each linear nodal basis over a complete rectangle. */
        public Map<String, Double> integratedNodeAreas(double minX, double minZ, double maxX, double maxZ) {
            return integrateRectangle(minX, minZ, maxX, maxZ, UNMETERED, count -> { }).nodeAreas();
        }
        /** Complete supplied support, not a rectangle or a physical closure.
         * Admission precedes ownership; callers receive original binary nodes. */
        List<OriginalTriangle> originalSupportTriangles(LongConsumer consumer,java.util.function.IntConsumer admitCount) {
            Objects.requireNonNull(consumer);Objects.requireNonNull(admitCount);PlanningCancellation.checkpoint();
            admitCount.accept(index.entries.length);consumer.accept(1L+index.entries.length);
            var result=new ArrayList<OriginalTriangle>(index.entries.length);
            for(var e:index.entries) {
                PlanningCancellation.checkpoint();consumer.accept(4);
                result.add(new OriginalTriangle(e.triangle().id(),List.of(new OriginalNode(e.a().id(),e.a().x(),e.a().z()),
                        new OriginalNode(e.b().id(),e.b().x(),e.b().z()),new OriginalNode(e.c().id(),e.c().x(),e.c().z()))));
            }
            consumer.accept(1L+result.size());PlanningCancellation.checkpoint();return List.copyOf(result);
        }
        /** Original, unclipped geometry for observers doing their own certified
         * clipping. Bounding-box candidates are not proof of complete support. */
        public List<OriginalTriangle> originalRectangleTriangles(double minX, double minZ, double maxX, double maxZ,
                LongConsumer consumer, java.util.function.IntConsumer admitCandidate) {
            Objects.requireNonNull(consumer); Objects.requireNonNull(admitCandidate);
            finite(minX,minZ,maxX,maxZ);
            if (!(maxX > minX) || !(maxZ > minZ)) throw new IllegalArgumentException("Empty observation rectangle");
            LongConsumer work=count -> { PlanningCancellation.checkpoint(); consumer.accept(count); };
            var candidates=new ArrayList<Integer>();
            index.root.overlapping(new Box(minX,minZ,maxX,maxZ),-1,ordinal -> {
                work.accept(1);admitCandidate.accept(candidates.size()+1);candidates.add(ordinal);
            },work);
            work.accept((long)candidates.size()*(1+(candidates.size()<=1?0:32-Integer.numberOfLeadingZeros(candidates.size()-1))));
            candidates.sort(Integer::compare);
            var result=new ArrayList<OriginalTriangle>();
            for(int ordinal:candidates) {
                work.accept(4);var e=index.entries[ordinal];
                result.add(new OriginalTriangle(e.triangle().id(),List.of(new OriginalNode(e.a().id(),e.a().x(),e.a().z()),
                        new OriginalNode(e.b().id(),e.b().x(),e.b().z()),new OriginalNode(e.c().id(),e.c().x(),e.c().z()))));
            }
            return List.copyOf(result);
        }
        /** Original binary nodal contacts, BEFORE footprint interpolation.
         * surfaceY is the executed rounded contact used by final hydrology;
         * bulkThickness remains separate so that projection loss is observable. */
        List<OriginalSurfaceTriangle> originalSurfaceTriangles(int x, int z, LongConsumer consumer,
                java.util.function.IntConsumer admitCandidate) {
            Objects.requireNonNull(consumer); Objects.requireNonNull(admitCandidate);
            LongConsumer work = count -> { PlanningCancellation.checkpoint(); consumer.accept(count); };
            var candidates = new ArrayList<Integer>();
            index.root.overlapping(new Box(x,z,(double)x+1,(double)z+1),-1,ordinal -> {
                work.accept(1); admitCandidate.accept(candidates.size()+1); candidates.add(ordinal);
            },work);
            work.accept((long)candidates.size()*(1+(candidates.size()<=1?0:32-Integer.numberOfLeadingZeros(candidates.size()-1))));
            candidates.sort(Integer::compare);
            var result = new ArrayList<OriginalSurfaceTriangle>();
            for (int ordinal : candidates) {
                work.accept(4); var entry = index.entries[ordinal];
                var nodes = new ArrayList<OriginalSurfaceNode>(3);
                for (var v : List.of(entry.a(),entry.b(),entry.c())) {
                    work.accept(1);
                    nodes.add(new OriginalSurfaceNode(v.id(),v.x(),v.z(),v.bedrock(),v.bulkThickness(),v.bedrock()+v.bulkThickness()));
                }
                result.add(new OriginalSurfaceTriangle(entry.triangle().id(),nodes));
            }
            work.accept(result.size()); return List.copyOf(result);
        }
        /** One indexed traversal supplies exact PL basis areas and sediment
         * inventory. Candidate admission occurs before retention. */
        public IntegratedRectangle integrateRectangle(double minX, double minZ, double maxX, double maxZ,
                                                       LongConsumer consumer, java.util.function.IntConsumer admitCandidate) {
            Objects.requireNonNull(consumer); Objects.requireNonNull(admitCandidate);
            LongConsumer work = count -> { PlanningCancellation.checkpoint(); consumer.accept(count); };
            finite(minX, minZ, maxX, maxZ);
            if (!(maxX > minX) || !(maxZ > minZ)) throw new IllegalArgumentException("Empty observation rectangle");
            Box rectangle = new Box(minX, minZ, maxX, maxZ);
            var candidates = new ArrayList<Integer>();
            index.root.overlapping(rectangle, -1, ordinal -> {
                work.accept(1); admitCandidate.accept(candidates.size() + 1); candidates.add(ordinal);
            }, work);
            work.accept((long) candidates.size() * (1 + (candidates.size() <= 1 ? 0 : 32 - Integer.numberOfLeadingZeros(candidates.size() - 1))));
            candidates.sort(Integer::compare);
            var result = new TreeMap<String, Double>();
            double covered = 0, solid = 0, bulk = 0;
            for (int ordinal : candidates) {
                work.accept(35);
                var entry = index.entries[ordinal];
                double[] areas = integratedWeights(clipTriangle(entry, rectangle), minX, minZ);
                covered += areas[0] + areas[1] + areas[2];
                solid += weighted(areas, entry.a().solidPerArea(), entry.b().solidPerArea(), entry.c().solidPerArea());
                bulk += weighted(areas, entry.a().bulkThickness(), entry.b().bulkThickness(), entry.c().bulkThickness());
                if (areas[0] > 0) result.merge(entry.a().id(), areas[0], Double::sum);
                if (areas[1] > 0) result.merge(entry.b().id(), areas[1], Double::sum);
                if (areas[2] > 0) result.merge(entry.c().id(), areas[2], Double::sum);
            }
            double requested = (maxX - minX) * (maxZ - minZ);
            if (!Double.isFinite(requested) || Math.abs(covered - requested) > 1e-9 * Math.max(1, requested))
                throw new IllegalArgumentException("Rectangle lacks complete physical support: area=" + covered + "/" + requested);
            work.accept(result.size());
            return new IntegratedRectangle(covered, solid, bulk, result);
        }
        public double integratedSolidVolumeCubicMetres() { return integrate(Vertex::solidPerArea); }
        public double integratedBulkSedimentVolumeCubicMetres() { return integrate(Vertex::bulkThickness); }
        public double integratedBedrockVolumeCubicMetres() { return integrate(Vertex::bedrock); }
        public double solidVolumeCubicMetres() { return integratedSolidVolumeCubicMetres(); }
        public double integratedSedimentSolidCubicMetres() { return integratedSolidVolumeCubicMetres(); }
        private double integrate(java.util.function.ToDoubleFunction<Vertex> value) {
            double total = 0;
            for (Triangle triangle : triangles) {
                Vertex a = vertices.get(triangle.a()), b = vertices.get(triangle.b()), c = vertices.get(triangle.c());
                total += Math.abs(area2(a.x, a.z, b.x, b.z, c.x, c.z)) / 6.0
                        * (value.applyAsDouble(a) + value.applyAsDouble(b) + value.applyAsDouble(c));
            }
            return total;
        }
    }

    public record IntegratedRectangle(double coveredAreaSquareMetres, double sedimentSolidCubicMetres,
                                      double sedimentBulkCubicMetres, Map<String, Double> nodeAreas) {
        public IntegratedRectangle { nodeAreas = Collections.unmodifiableMap(new TreeMap<>(nodeAreas)); }
    }
    public record BasisWeight(String nodeId, double weight) { }
    public record OriginalNode(String id,double x,double z) { }
    record OriginalSurfaceNode(String id,double x,double z,double bedY,double bulkThickness,double surfaceY) { }
    record OriginalSurfaceTriangle(String id,List<OriginalSurfaceNode> nodes) {
        OriginalSurfaceTriangle { nodes=List.copyOf(nodes); }
    }
    public record OriginalTriangle(String id,List<OriginalNode> nodes) {
        public OriginalTriangle { nodes=List.copyOf(nodes); }
    }
    public record PointBasis(String triangleId, List<BasisWeight> weights, Column column) {
        public PointBasis { weights = List.copyOf(weights); }
    }

    public record SurfacePoint(double xMetres, double zMetres, double bedrockYMetres, double surfaceYMetres) {
        public SurfacePoint { finite(xMetres, zMetres, bedrockYMetres, surfaceYMetres); }
    }
    public record SurfacePatch(String triangleId, List<SurfacePoint> polygon, double areaSquareMetres,
                               double sourceTriangleMaximumSurfaceYMetres, double sourceTriangleMinimumSurfaceYMetres,
                               double sourceTriangleMinimumBedrockYMetres, double sourceTriangleMaximumBedrockYMetres,
                               double sedimentSolidCubicMetres) {
        public SurfacePatch { polygon = List.copyOf(polygon); }
    }

    private record Vertex(String id, double x, double z, double bedrock, double bulkThickness,
                          double solidPerArea, double mobilePerArea, double retainedPerArea) {}

    /** Trusted constructive full-dual subdivision, NOT an executed-history
     * reconstruction. The typed geometry producer proves its own complete
     * cells/manifold rings; no control-area/cotangent/history gate is relaxed.
     * This bed field carries zero invented sediment, mobile or water stock. */
    public static FrozenField fixedDualGeometryField(com.geolab.worldgen.causal.CausalFixedBedGeometry.Geometry geometry,
                                                     LongConsumer consumer) {
        Objects.requireNonNull(geometry); Objects.requireNonNull(consumer);
        LongConsumer work = count -> { PlanningCancellation.checkpoint(); consumer.accept(count); };
        var vertices = new TreeMap<String, Vertex>();
        for (var v : geometry.vertices().values()) {
            work.accept(1); vertices.put(v.key().id(), new Vertex(v.key().id(), v.xMetres(), v.zMetres(), v.bedYMetres(), 0, 0, 0, 0));
        }
        var triangles = new ArrayList<Triangle>();
        for (var t : geometry.pieces()) {
            work.accept(1); triangles.add(new Triangle(t.id(), t.a().id(), t.b().id(), t.c().id()));
        }
        return buildField(triangles, vertices, geometry.fingerprint(), "fixed-full-dual-bed/no-executed-stock", work);
    }
    private record ClipVertex(double x, double z, double wa, double wb, double wc) {}
    private record EdgeKey(String a, String b) {
        EdgeKey { if (a.compareTo(b) > 0) { String t = a; a = b; b = t; } }
    }
    private record TriangleGeom(Triangle triangle, double area2) {}

    private record Box(double minX, double minZ, double maxX, double maxZ) {
        static Box of(Vertex a, Vertex b, Vertex c) {
            double minX = Math.min(a.x(), Math.min(b.x(), c.x()));
            double minZ = Math.min(a.z(), Math.min(b.z(), c.z()));
            double maxX = Math.max(a.x(), Math.max(b.x(), c.x()));
            double maxZ = Math.max(a.z(), Math.max(b.z(), c.z()));
            // Barycentric membership accepts weights down to -EPS. A bare
            // vertex AABB would incorrectly drop those accepted edge samples.
            double padX = 4 * EPS * (maxX - minX) + 32 * Math.max(Math.ulp(minX), Math.ulp(maxX));
            double padZ = 4 * EPS * (maxZ - minZ) + 32 * Math.max(Math.ulp(minZ), Math.ulp(maxZ));
            return new Box(Math.nextDown(minX - padX), Math.nextDown(minZ - padZ),
                    Math.nextUp(maxX + padX), Math.nextUp(maxZ + padZ));
        }
        Box union(Box other) {
            return new Box(Math.min(minX, other.minX), Math.min(minZ, other.minZ),
                    Math.max(maxX, other.maxX), Math.max(maxZ, other.maxZ));
        }
        boolean contains(double x, double z) { return x >= minX && x <= maxX && z >= minZ && z <= maxZ; }
        boolean intersects(Box other) {
            return minX <= other.maxX && maxX >= other.minX && minZ <= other.maxZ && maxZ >= other.minZ;
        }
    }

    private record TriangleEntry(int ordinal, Triangle triangle, Vertex a, Vertex b, Vertex c, Box box) {}

    /** Immutable broad phase only: original barycentric/overlap checks still
     * decide membership, including canonical ownership on shared edges. */
    private static final class TriangleIndex {
        private static final int LEAF_SIZE = 6;
        private final TriangleEntry[] entries;
        private final Branch root;

        private static final class Branch {
            private final Box box;
            private final int minimumOrdinal, maximumOrdinal;
            private final Branch left, right;
            private final TriangleEntry[] leaf;
            private Branch(Box box, int minimumOrdinal, int maximumOrdinal,
                           Branch left, Branch right, TriangleEntry[] leaf) {
                this.box = box; this.minimumOrdinal = minimumOrdinal; this.maximumOrdinal = maximumOrdinal;
                this.left = left; this.right = right; this.leaf = leaf;
            }
            int firstContaining(double x, double z, int best) {
                return firstContaining(x, z, best, UNMETERED);
            }
            int firstContaining(double x, double z, int best, LongConsumer work) {
                return firstContaining(x, z, best, work, () -> { });
            }
            int firstContaining(double x, double z, int best, LongConsumer work, Runnable admitCandidate) {
                work.accept(1);
                if (minimumOrdinal >= best || !box.contains(x, z)) return best;
                if (leaf != null) {
                    for (TriangleEntry entry : leaf) {
                        work.accept(1);
                        if (entry.ordinal() >= best || !entry.box().contains(x, z)) continue;
                        admitCandidate.run();
                        if (inside(barycentric(x, z, entry.a(), entry.b(), entry.c()))) best = entry.ordinal();
                    }
                    return best;
                }
                Branch first = left.minimumOrdinal < right.minimumOrdinal ? left : right;
                Branch second = first == left ? right : left;
                return second.firstContaining(x, z, first.firstContaining(x, z, best, work, admitCandidate), work, admitCandidate);
            }
            void overlapping(Box query, int afterOrdinal, java.util.function.IntConsumer visitor) {
                overlapping(query, afterOrdinal, visitor, UNMETERED);
            }
            void overlapping(Box query, int afterOrdinal, java.util.function.IntConsumer visitor, LongConsumer work) {
                work.accept(1);
                if (maximumOrdinal <= afterOrdinal || !box.intersects(query)) return;
                if (leaf != null) {
                    for (TriangleEntry entry : leaf) {
                        work.accept(1);
                        if (entry.ordinal() > afterOrdinal && entry.box().intersects(query)) visitor.accept(entry.ordinal());
                    }
                } else {
                    left.overlapping(query, afterOrdinal, visitor, work); right.overlapping(query, afterOrdinal, visitor, work);
                }
            }
        }

        TriangleIndex(List<Triangle> triangles, Map<String, Vertex> vertices) {
            this(triangles, vertices, UNMETERED);
        }
        TriangleIndex(List<Triangle> triangles, Map<String, Vertex> vertices, LongConsumer work) {
            work.accept(triangles.size());
            entries = new TriangleEntry[triangles.size()];
            for (int i = 0; i < entries.length; i++) {
                work.accept(1);
                Triangle triangle = triangles.get(i);
                Vertex a = vertices.get(triangle.a()), b = vertices.get(triangle.b()), c = vertices.get(triangle.c());
                entries[i] = new TriangleEntry(i, triangle, a, b, c, Box.of(a, b, c));
            }
            work.accept(entries.length);
            root = build(new ArrayList<>(List.of(entries)), work);
        }
        int firstContaining(double x, double z) { return root.firstContaining(x, z, entries.length); }
        void overlappingAfter(int ordinal, java.util.function.IntConsumer visitor) {
            root.overlapping(entries[ordinal].box(), ordinal, visitor);
        }
        void overlappingAfter(int ordinal, java.util.function.IntConsumer visitor, LongConsumer work) {
            root.overlapping(entries[ordinal].box(), ordinal, visitor, work);
        }
        private static Branch build(List<TriangleEntry> input, LongConsumer work) {
            work.accept(1);
            Box box = input.get(0).box(); int min = Integer.MAX_VALUE, max = -1;
            for (var entry : input) {
                work.accept(1);
                box = box.union(entry.box()); min = Math.min(min, entry.ordinal()); max = Math.max(max, entry.ordinal());
            }
            if (input.size() <= LEAF_SIZE) {
                input.sort((a, b) -> { work.accept(1); return Integer.compare(a.ordinal(), b.ordinal()); });
                work.accept(input.size());
                return new Branch(box, min, max, null, null, input.toArray(TriangleEntry[]::new));
            }
            boolean splitX = box.maxX() - box.minX() >= box.maxZ() - box.minZ();
            var ordering = Comparator.<TriangleEntry>comparingDouble(entry -> splitX
                    ? entry.box().minX() / 2 + entry.box().maxX() / 2
                    : entry.box().minZ() / 2 + entry.box().maxZ() / 2).thenComparingInt(TriangleEntry::ordinal);
            input.sort((a, b) -> { work.accept(1); return ordering.compare(a, b); });
            int middle = input.size() / 2;
            work.accept(input.size());
            Branch left = build(new ArrayList<>(input.subList(0, middle)), work);
            Branch right = build(new ArrayList<>(input.subList(middle, input.size())), work);
            return new Branch(box, min, max, left, right, null);
        }
    }

    public static Frozen freeze(SparseLandscapeEvolution.Mesh mesh,
                                SparseLandscapeEvolution.Plan plan,
                                SparseLandscapeEvolution.Result result,
                                List<Triangle> suppliedTriangles) {
        return freeze(mesh, plan, result, suppliedTriangles, UNMETERED);
    }

    /**
     * Reconstructs a completed landscape prefix followed by a completed glacier
     * continuation. This is intentionally a separate entry point: a glacier
     * result cannot be published as though it were a landscape-only result.
     */
    public static Frozen freezeGlacial(SparseLandscapeEvolution.Mesh mesh,
                                       SparseLandscapeEvolution.Plan priorPlan,
                                       SparseLandscapeEvolution.Result prior,
                                       SparseGlacialHistory.Plan glacierPlan,
                                       SparseGlacialHistory.Result glacier,
                                       List<Triangle> suppliedTriangles) {
        Objects.requireNonNull(mesh); Objects.requireNonNull(priorPlan); Objects.requireNonNull(prior);
        Objects.requireNonNull(glacierPlan); Objects.requireNonNull(glacier); Objects.requireNonNull(suppliedTriangles);
        prior.requireComplete(); glacier.requireComplete();
        prior.requireContext(mesh.context()); glacier.requireContext(mesh.context());
        if (!mesh.fingerprint().equals(prior.meshFingerprint()) || !priorPlan.fingerprint().equals(prior.planFingerprint())
                || !mesh.fingerprint().equals(glacier.meshFingerprint())
                || !prior.fingerprint().equals(glacier.sourceFingerprint())
                || !glacierPlan.fingerprint().equals(glacier.planFingerprint()))
            throw new IllegalArgumentException("Glacier publication is not bound to its executed landscape prefix");
        verifyHistory(mesh, priorPlan, prior, UNMETERED);
        var triangles = canonicalTriangles(suppliedTriangles, UNMETERED);
        validateTriangulation(mesh, triangles, UNMETERED);
        var host = new TreeMap<String, SparseLandscapeEvolution.Node>();
        var initialStates = new TreeMap<String, SparseLandscapeEvolution.NodeState>();
        var finalStates = new TreeMap<String, SparseGlacialHistory.NodeState>();
        for (var node : mesh.nodes()) host.put(node.id(), node);
        for (var node : prior.initialNodes()) initialStates.put(node.id(), node);
        for (var node : glacier.nodes()) finalStates.put(node.id(), node);
        if (!host.keySet().equals(initialStates.keySet()) || !host.keySet().equals(finalStates.keySet()))
            throw new IllegalArgumentException("Glacier publication node identity differs from its host mesh");
        var initialVertices = new TreeMap<String, Vertex>();
        var finalVertices = new TreeMap<String, Vertex>();
        for (String id : host.keySet()) {
            var source = initialStates.get(id); var end = finalStates.get(id); var node = host.get(id);
            if (!same(node.xMetres(), source.xMetres()) || !same(node.zMetres(), source.zMetres())
                    || !same(node.areaSquareMetres(), source.areaSquareMetres()) || !same(node.porosity(), source.porosity())
                    || !same(node.xMetres(), end.xMetres()) || !same(node.zMetres(), end.zMetres())
                    || !same(node.areaSquareMetres(), end.areaSquareMetres()) || !same(node.porosity(), end.porosity()))
                throw new IllegalArgumentException("Glacier publication geometry/material differs from host mesh: " + id);
            initialVertices.put(id, new Vertex(id, source.xMetres(), source.zMetres(), source.bedrockYMetres(),
                    source.sedimentBulkThicknessMetres(), source.sedimentSolidCubicMetres() / source.areaSquareMetres(),
                    source.mobileSolidCubicMetres() / source.areaSquareMetres(),
                    source.retainedRunoffCubicMetres() / source.areaSquareMetres()));
            finalVertices.put(id, new Vertex(id, end.xMetres(), end.zMetres(), end.bedrockYMetres(),
                    end.sedimentBulkThicknessMetres(), end.sedimentSolidCubicMetres() / end.areaSquareMetres(),
                    end.inheritedMobileSolidCubicMetres() / end.areaSquareMetres(),
                    glacier.liquidWaterCubicMetres(id) / end.areaSquareMetres()));
        }
        var initial = buildField(triangles, initialVertices, mesh.context().fingerprint(), "landscape-prefix-initial");
        var end = buildField(triangles, finalVertices, mesh.context().fingerprint(), "glacier-continuation-final");
        double initialSolid = initial.integratedSolidVolumeCubicMetres();
        double finalSolid = end.integratedSolidVolumeCubicMetres();
        double mobile = glacier.nodes().stream().mapToDouble(SparseGlacialHistory.NodeState::inheritedMobileSolidCubicMetres).sum();
        var landscapeSolid = prior.solidBalance(); var glacierSolid = glacier.solidBalance();
        if (!close(initialSolid, landscapeSolid.initialSedimentCubicMetres())
                || !close(finalSolid + mobile, glacierSolid.finalSedimentAndMobileCubicMetres()))
            throw new IllegalArgumentException("Glacier publication inventories disagree with executed solvers");
        double detached = landscapeSolid.detachedBedrockCubicMetres() + glacierSolid.detachedRockCubicMetres();
        double exported = landscapeSolid.exportedCubicMetres() + glacierSolid.exportedCubicMetres();
        double residual = initialSolid + detached + landscapeSolid.suppliedSourceCubicMetres() - finalSolid - mobile - exported;
        if (!close(residual, 0)) throw new IllegalArgumentException("Combined landscape/glacier solid balance does not close");
        var material = new MaterialLedger(initialSolid, detached, landscapeSolid.entrainedSedimentCubicMetres(),
                landscapeSolid.suppliedSourceCubicMetres(), landscapeSolid.remainingSourceCubicMetres(),
                landscapeSolid.depositedCubicMetres() + glacierSolid.depositedCubicMetres(),
                landscapeSolid.hillslopeTransferredCubicMetres(), exported, finalSolid, mobile, residual);
        var landscapeWater = prior.waterBalance(); var glacierWater = glacier.waterEquivalentBalance();
        var water = new WaterLedger(landscapeWater.rainfallCubicMetres() + glacierWater.precipitationCubicMetres(),
                landscapeWater.nonRunoffCubicMetres(), landscapeWater.runoffCubicMetres(),
                landscapeWater.boundaryInflowCubicMetres(), landscapeWater.outletExportCubicMetres(),
                landscapeWater.retainedRunoffCubicMetres(), landscapeWater.residualCubicMetres());
        String fp = NaturalDigests.digest(VERSION, "glacier-continuation-v1", mesh.fingerprint(),
                priorPlan.fingerprint(), prior.fingerprint(), glacierPlan.fingerprint(), glacier.fingerprint(),
                triangles.toString(), initial.fingerprint(), end.fingerprint(), material.toString(), water.toString());
        return new Frozen(fp, initial, end, triangles, initialSolid, finalSolid,
                initial.integratedBulkSedimentVolumeCubicMetres(), end.integratedBulkSedimentVolumeCubicMetres(), material, water);
    }

    /** New-route structural work; no meter is retained by any frozen field.
     * The original predicates and FP accumulation/ownership order are unchanged.
     * Counts are visits/comparisons, not FLOPs, wall time or byte reservations. */
    static Frozen freezeBudgeted(SparseLandscapeEvolution.Mesh mesh, SparseLandscapeEvolution.Plan plan,
                                 SparseLandscapeEvolution.Result result, List<Triangle> suppliedTriangles, LongConsumer consumer) {
        Objects.requireNonNull(consumer);
        LongConsumer work = count -> { PlanningCancellation.checkpoint(); consumer.accept(count); };
        return freeze(mesh, plan, result, suppliedTriangles, work);
    }

    private static Frozen freeze(SparseLandscapeEvolution.Mesh mesh, SparseLandscapeEvolution.Plan plan,
                                  SparseLandscapeEvolution.Result result, List<Triangle> suppliedTriangles, LongConsumer work) {
        Objects.requireNonNull(mesh); Objects.requireNonNull(plan); Objects.requireNonNull(result);
        Objects.requireNonNull(suppliedTriangles);
        result.requireContext(mesh.context());
        if (!mesh.fingerprint().equals(result.meshFingerprint())) throw new IllegalArgumentException("Result mesh fingerprint mismatch");
        if (!plan.fingerprint().equals(result.planFingerprint())) throw new IllegalArgumentException("Result plan fingerprint mismatch");
        if (result.status() != SparseLandscapeEvolution.Status.COMPLETE)
            throw new IllegalStateException("UNKNOWN sparse result cannot become a field: " + result.unknownReason());
        verifyHistory(mesh, plan, result, work);
        var triangles = canonicalTriangles(suppliedTriangles, work);
        var vertices = new TreeMap<String, Vertex>();
        var nodes = new TreeMap<String, SparseLandscapeEvolution.Node>();
        for (var n : mesh.nodes()) { work.accept(1); nodes.put(n.id(), n); }
        var finals = new TreeMap<String, SparseLandscapeEvolution.NodeState>();
        for (var n : result.nodes()) { work.accept(1); finals.put(n.id(), n); }
        if (finals.size() != nodes.size() || result.initialNodes().size() != nodes.size())
            throw new IllegalArgumentException("Result node set does not exactly match supplied mesh");
        var initials = new TreeMap<String, SparseLandscapeEvolution.NodeState>();
        for (var n : result.initialNodes()) { work.accept(1); initials.put(n.id(), n); }
        for (String id : nodes.keySet()) {
            work.accept(1);
            var n = nodes.get(id); var f = finals.get(id);
            if (f == null || !same(n.xMetres(), f.xMetres()) || !same(n.zMetres(), f.zMetres())
                    || !same(n.areaSquareMetres(), f.areaSquareMetres()) || !same(n.porosity(), f.porosity()))
                throw new IllegalArgumentException("Result node geometry/material mismatch for " + id);
            var initial = initials.get(id);
            if (initial == null || !same(n.xMetres(), initial.xMetres()) || !same(n.zMetres(), initial.zMetres())
                    || !same(n.areaSquareMetres(), initial.areaSquareMetres()) || !same(n.porosity(), initial.porosity())
                    || !same(n.bedrockYMetres(), initial.bedrockYMetres())
                    || !same(n.sedimentBulkThicknessMetres(), initial.sedimentBulkThicknessMetres()))
                throw new IllegalArgumentException("Result initial state disagrees with supplied mesh for " + id);
        }
        validateTriangulation(mesh, triangles, work);
        for (var n : nodes.values()) { work.accept(1); vertices.put(n.id(), new Vertex(n.id(), n.xMetres(), n.zMetres(),
                n.bedrockYMetres(), n.sedimentBulkThicknessMetres(),
                n.sedimentSolidCubicMetres() / n.areaSquareMetres(), 0, 0)); }
        var initial = buildField(triangles, vertices, mesh.context().fingerprint(), "initial", work);
        vertices.clear();
        for (var n : finals.values()) { work.accept(1); vertices.put(n.id(), new Vertex(n.id(), n.xMetres(), n.zMetres(),
                n.bedrockYMetres(), n.sedimentBulkThicknessMetres(),
                n.sedimentSolidCubicMetres() / n.areaSquareMetres(),
                n.mobileSolidCubicMetres() / n.areaSquareMetres(),
                n.retainedRunoffCubicMetres() / n.areaSquareMetres())); }
        var end = buildField(triangles, vertices, mesh.context().fingerprint(), "final", work);
        work.accept(Math.multiplyExact(4L, triangles.size()));
        double iSolid = initial.integratedSolidVolumeCubicMetres(), fSolid = end.integratedSolidVolumeCubicMetres();
        double iBulk = initial.integratedBulkSedimentVolumeCubicMetres(), fBulk = end.integratedBulkSedimentVolumeCubicMetres();
        if (!close(iSolid, result.solidBalance().initialSedimentCubicMetres())
                || !close(fSolid, result.solidBalance().finalSedimentCubicMetres()))
            throw new IllegalArgumentException("Reconstructed sediment solid volume disagrees with solver balance");
        var sb = result.solidBalance();
        var wb = result.waterBalance();
        var material = new MaterialLedger(sb.initialSedimentCubicMetres(), sb.detachedBedrockCubicMetres(),
                sb.entrainedSedimentCubicMetres(), sb.suppliedSourceCubicMetres(), sb.remainingSourceCubicMetres(),
                sb.depositedCubicMetres(), sb.hillslopeTransferredCubicMetres(), sb.exportedCubicMetres(),
                sb.finalSedimentCubicMetres(), sb.mobileStorageCubicMetres(), sb.residualCubicMetres());
        var water = new WaterLedger(wb.rainfallCubicMetres(), wb.nonRunoffCubicMetres(), wb.runoffCubicMetres(),
                wb.boundaryInflowCubicMetres(), wb.outletExportCubicMetres(), wb.retainedRunoffCubicMetres(), wb.residualCubicMetres());
        work.accept(triangles.size());
        String fp = NaturalDigests.digest(VERSION, mesh.fingerprint(), plan.fingerprint(), result.fingerprint(),
                triangles.toString(), initial.fingerprint(), end.fingerprint());
        return new Frozen(fp, initial, end, triangles, iSolid, fSolid, iBulk, fBulk, material, water);
    }

    public static Frozen reconstruct(SparseLandscapeEvolution.Mesh mesh,
                                     SparseLandscapeEvolution.Plan plan,
                                     SparseLandscapeEvolution.Result result,
                                     List<Triangle> triangles) { return freeze(mesh, plan, result, triangles); }

    public static GlobalHistoryObservation freezeObservation(GlobalNaturalHistory.Result history,
            GlobalNaturalHistory.Recipe recipe, com.geolab.worldgen.metre.StagedMetrePatch.Bounds requested,
            GlobalHistoryObservation.Limits limits) {
        return GlobalHistoryObservation.freeze(history, recipe, requested, limits);
    }

    static FrozenField globalObservationField(GlobalNaturalHistory.Result history, GlobalNaturalHistory.Recipe recipe,
            List<Triangle> triangles, boolean finalState) {
        history.requireComplete();
        if (!history.recipeFingerprint().equals(recipe.fingerprint()))
            throw new IllegalArgumentException("Observation recipe differs from executed history");
        var vertices = new TreeMap<String, Vertex>();
        var states = finalState ? history.finalNodes() : history.initialNodes();
        var needed = new HashSet<String>();
        for (var triangle : triangles) needed.addAll(triangle.vertices());
        for (var state : states.values()) if (needed.contains(state.key().id())) vertices.put(state.key().id(), new Vertex(state.key().id(),
                state.xMetres(), state.zMetres(), state.bedrockYMetres(), state.sedimentBulkThicknessMetres(),
                state.sedimentSolidCubicMetres() / state.areaSquareMetres(), 0,
                state.storedWaterCubicMetres() / state.areaSquareMetres()));
        for (var triangle : triangles) for (String id : triangle.vertices())
            if (!vertices.containsKey(id)) throw new IllegalArgumentException("Observation has an unexecuted global vertex: " + id);
        return buildField(triangles, vertices, history.parentFingerprint() + "/" + history.recipeFingerprint(),
                finalState ? "global-final" : "global-initial");
    }

    private static List<ClipVertex> clipTriangle(TriangleEntry entry, Box box) {
        List<ClipVertex> polygon = List.of(new ClipVertex(entry.a().x(), entry.a().z(), 1, 0, 0),
                new ClipVertex(entry.b().x(), entry.b().z(), 0, 1, 0), new ClipVertex(entry.c().x(), entry.c().z(), 0, 0, 1));
        polygon = clip(polygon, true, box.minX(), true);
        polygon = clip(polygon, true, box.maxX(), false);
        polygon = clip(polygon, false, box.minZ(), true);
        return clip(polygon, false, box.maxZ(), false);
    }
    private static List<ClipVertex> clip(List<ClipVertex> input, boolean xAxis, double boundary, boolean keepGreater) {
        if (input.isEmpty()) return input;
        var out = new ArrayList<ClipVertex>();
        ClipVertex before = input.getLast();
        double previous = xAxis ? before.x() : before.z();
        boolean beforeInside = keepGreater ? previous >= boundary : previous <= boundary;
        for (ClipVertex now : input) {
            double current = xAxis ? now.x() : now.z();
            boolean nowInside = keepGreater ? current >= boundary : current <= boundary;
            if (beforeInside != nowInside) {
                double t = (boundary - previous) / (current - previous);
                out.add(new ClipVertex(xAxis ? boundary : before.x() + t * (now.x() - before.x()),
                        xAxis ? before.z() + t * (now.z() - before.z()) : boundary,
                        before.wa() + t * (now.wa() - before.wa()),
                        before.wb() + t * (now.wb() - before.wb()),
                        before.wc() + t * (now.wc() - before.wc())));
            }
            if (nowInside) out.add(now);
            before = now; previous = current; beforeInside = nowInside;
        }
        return out;
    }
    private static double[] integratedWeights(List<ClipVertex> polygon, double originX, double originZ) {
        double[] result = new double[3];
        if (polygon.size() < 3) return result;
        ClipVertex a = polygon.getFirst();
        for (int i = 1; i < polygon.size() - 1; i++) {
            ClipVertex b = polygon.get(i), c = polygon.get(i + 1);
            double area = area2(a.x() - originX, a.z() - originZ, b.x() - originX, b.z() - originZ,
                    c.x() - originX, c.z() - originZ) / 2;
            if (area < 0) throw new IllegalArgumentException("Reversed clipped observation triangle");
            result[0] += area * (a.wa() + b.wa() + c.wa()) / 3;
            result[1] += area * (a.wb() + b.wb() + c.wb()) / 3;
            result[2] += area * (a.wc() + b.wc() + c.wc()) / 3;
        }
        return result;
    }
    private static double weighted(double[] weights, double a, double b, double c) {
        return weights[0] * a + weights[1] * b + weights[2] * c;
    }

    private static FrozenField buildField(List<Triangle> triangles, Map<String, Vertex> vertices,
                                          String contextFingerprint, String phase) {
        return buildField(triangles, vertices, contextFingerprint, phase, UNMETERED);
    }
    private static FrozenField buildField(List<Triangle> triangles, Map<String, Vertex> vertices,
                                          String contextFingerprint, String phase, LongConsumer work) {
        work.accept((long) triangles.size() + vertices.size());
        String fp = NaturalDigests.digest(VERSION, contextFingerprint, phase, triangles.toString(), vertices.toString());
        return new FrozenField(triangles, vertices, fp, work);
    }

    private static void verifyHistory(SparseLandscapeEvolution.Mesh mesh,
                                      SparseLandscapeEvolution.Plan plan,
                                      SparseLandscapeEvolution.Result result, LongConsumer work) {
        var history = result.history();
        if (history.size() != plan.epochs().size()) throw new IllegalArgumentException("Incomplete epoch history");
        List<SparseLandscapeEvolution.NodeState> prior = result.initialNodes();
        for (int i = 0; i < history.size(); i++) {
            work.accept(1);
            var h = history.get(i);
            if (!h.complete() || !h.epochId().equals(plan.epochs().get(i).id()))
                throw new IllegalArgumentException("Incomplete or reordered sparse epoch history");
            work.accept((long) prior.size() + h.before().size() + h.after().size());
            if (!prior.equals(h.before())) throw new IllegalArgumentException("History before-state is not previous after-state");
            if (!h.beforeFingerprint().equals(geometryFingerprint(mesh.context(), h.before()))
                    || !h.afterFingerprint().equals(geometryFingerprint(mesh.context(), h.after())))
                throw new IllegalArgumentException("Sparse history geometry fingerprint mismatch");
            prior = h.after();
        }
        work.accept(prior.size());
        if (!prior.equals(result.nodes())) throw new IllegalArgumentException("History final state disagrees with Result");
    }
    private static String geometryFingerprint(SparseLandscapeEvolution.Context context,
                                              List<SparseLandscapeEvolution.NodeState> nodes) {
        return NaturalDigests.digest(SparseLandscapeEvolution.VERSION, context.fingerprint(), nodes.toString());
    }

    private static List<Triangle> canonicalTriangles(List<Triangle> input, LongConsumer work) {
        var byId = new TreeMap<String, Triangle>();
        for (Triangle t : input) {
            work.accept(1);
            if (byId.putIfAbsent(t.id(), t) != null) throw new IllegalArgumentException("Repeated triangle identity");
        }
        if (byId.isEmpty()) throw new IllegalArgumentException("Empty supplied triangulation");
        work.accept(byId.size());
        return List.copyOf(byId.values());
    }

    /** Package-level admission for bounded consumers that need the same exact
     * triangulation checks as reconstruction without minting a frozen field. */
    static List<Triangle> admitTriangulation(SparseLandscapeEvolution.Mesh mesh,
                                              List<Triangle> triangles, LongConsumer work) {
        Objects.requireNonNull(mesh);
        Objects.requireNonNull(triangles);
        Objects.requireNonNull(work);
        var canonical = canonicalTriangles(triangles, work);
        validateTriangulation(mesh, canonical, work);
        return canonical;
    }

    private static void validateTriangulation(SparseLandscapeEvolution.Mesh mesh, List<Triangle> triangles, LongConsumer work) {
        var node = new TreeMap<String, SparseLandscapeEvolution.Node>();
        for (var n : mesh.nodes()) { work.accept(1); node.put(n.id(), n); }
        var geom = new ArrayList<TriangleGeom>();
        var edgeTriangles = new HashMap<EdgeKey, List<Integer>>();
        var edgeDirections = new HashMap<EdgeKey, List<String>>();
        var incident = new HashMap<String, Integer>();
        double minX = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        for (var n : node.values()) {
            work.accept(1);
            minX = Math.min(minX, n.xMetres()); maxX = Math.max(maxX, n.xMetres());
            minZ = Math.min(minZ, n.zMetres()); maxZ = Math.max(maxZ, n.zMetres());
        }
        double scale = Math.max(1, Math.max(maxX - minX, maxZ - minZ));
        for (int i = 0; i < triangles.size(); i++) {
            work.accept(1);
            Triangle t = triangles.get(i);
            SparseLandscapeEvolution.Node a = requireNode(node, t.a());
            SparseLandscapeEvolution.Node b = requireNode(node, t.b());
            SparseLandscapeEvolution.Node c = requireNode(node, t.c());
            double area2 = area2(a.xMetres(), a.zMetres(), b.xMetres(), b.zMetres(), c.xMetres(), c.zMetres());
            if (!(area2 > EPS * scale * scale)) throw new IllegalArgumentException("Triangle is reversed, collinear, or too small: " + t.id());
            geom.add(new TriangleGeom(t, area2));
            edgeTriangles.computeIfAbsent(t.edgeAB(), k -> new ArrayList<>()).add(i);
            edgeTriangles.computeIfAbsent(t.edgeBC(), k -> new ArrayList<>()).add(i);
            edgeTriangles.computeIfAbsent(t.edgeCA(), k -> new ArrayList<>()).add(i);
            edgeDirections.computeIfAbsent(t.edgeAB(), k -> new ArrayList<>()).add(t.a() + "\u0000" + t.b());
            edgeDirections.computeIfAbsent(t.edgeBC(), k -> new ArrayList<>()).add(t.b() + "\u0000" + t.c());
            edgeDirections.computeIfAbsent(t.edgeCA(), k -> new ArrayList<>()).add(t.c() + "\u0000" + t.a());
            t.vertices().forEach(v -> incident.merge(v, 1, Integer::sum));
        }
        if (incident.size() != node.size()) throw new IllegalArgumentException("Triangulation does not cover every mesh node");
        for (var entry : edgeTriangles.entrySet()) {
            work.accept(1);
            if (entry.getValue().size() > 2) throw new IllegalArgumentException("Nonmanifold triangulation edge " + entry.getKey());
            if (entry.getValue().size() == 2) {
                var directions = edgeDirections.get(entry.getKey());
                String reverse = directions.get(0).substring(directions.get(0).indexOf('\u0000') + 1)
                        + "\u0000" + directions.get(0).substring(0, directions.get(0).indexOf('\u0000'));
                if (directions.get(1).equals(directions.get(0)) || directions.get(1).equals(reverse)) {
                    if (directions.get(1).equals(directions.get(0)))
                        throw new IllegalArgumentException("Inconsistent shared-edge orientation " + entry.getKey());
                } else throw new IllegalArgumentException("Shared edge orientation does not match its vertices " + entry.getKey());
            }
        }
        var positions = new TreeMap<String, Vertex>();
        node.forEach((id, n) -> { work.accept(1); positions.put(id, vertex(n)); });
        var index = new TriangleIndex(triangles, positions, work);
        for (int i = 0; i < geom.size(); i++) {
            work.accept(1);
            int first = i;
            index.overlappingAfter(i, second -> { work.accept(1); rejectOverlap(geom.get(first), geom.get(second), node); }, work);
        }
        // A connected disk is the only admitted support: this rejects holes and
        // disconnected patches without pretending an observer rectangle closes them.
        var adjacency = new ArrayList<Set<Integer>>();
        for (int i = 0; i < triangles.size(); i++) { work.accept(1); adjacency.add(new HashSet<>()); }
        var boundary = new HashMap<String, Set<String>>();
        for (var e : edgeTriangles.entrySet()) {
            work.accept(1);
            var ts = e.getValue();
            if (ts.size() == 2) { adjacency.get(ts.get(0)).add(ts.get(1)); adjacency.get(ts.get(1)).add(ts.get(0)); }
            else {
                boundary.computeIfAbsent(e.getKey().a(), k -> new HashSet<>()).add(e.getKey().b());
                boundary.computeIfAbsent(e.getKey().b(), k -> new HashSet<>()).add(e.getKey().a());
            }
        }
        var seen = new HashSet<Integer>(); var q = new ArrayDeque<Integer>(); seen.add(0); q.add(0);
        while (!q.isEmpty()) {
            work.accept(1);
            for (int n : adjacency.get(q.remove())) { work.accept(1); if (seen.add(n)) q.add(n); }
        }
        if (seen.size() != triangles.size()) throw new IllegalArgumentException("Disconnected triangulation");
        work.accept(boundary.size());
        if (boundary.isEmpty() || boundary.values().stream().anyMatch(s -> s.size() != 2))
            throw new IllegalArgumentException("Boundary is not one-manifold");
        if (!new TreeSet<>(boundary.keySet()).equals(new TreeSet<>(mesh.boundaryNodeIds())))
            throw new IllegalArgumentException("Triangulation exterior support disagrees with mesh boundary nodes");
        var bseen = new HashSet<String>(); var bq = new ArrayDeque<String>(); String first = boundary.keySet().iterator().next(); bseen.add(first); bq.add(first);
        while (!bq.isEmpty()) {
            work.accept(1);
            for (String n : boundary.get(bq.remove())) { work.accept(1); if (bseen.add(n)) bq.add(n); }
        }
        if (bseen.size() != boundary.size()) throw new IllegalArgumentException("Triangulation has holes or disconnected exterior rings");
        if (node.size() - edgeTriangles.size() + triangles.size() != 1)
            throw new IllegalArgumentException("Triangulation Euler characteristic is not a disk");
        validateAreas(mesh, triangles, edgeTriangles, node, work);
        validateConductances(mesh, triangles, edgeTriangles, node, work);
    }

    private static void validateAreas(SparseLandscapeEvolution.Mesh mesh, List<Triangle> triangles,
                                      Map<EdgeKey, List<Integer>> edgeTriangles,
                                      Map<String, SparseLandscapeEvolution.Node> node, LongConsumer work) {
        var area = new HashMap<String, Double>();
        for (Triangle t : triangles) {
            work.accept(1);
            double a = Math.abs(area2(node.get(t.a()).xMetres(), node.get(t.a()).zMetres(), node.get(t.b()).xMetres(), node.get(t.b()).zMetres(), node.get(t.c()).xMetres(), node.get(t.c()).zMetres())) / 2;
            area.merge(t.a(), a / 3, Double::sum); area.merge(t.b(), a / 3, Double::sum); area.merge(t.c(), a / 3, Double::sum);
        }
        for (var n : mesh.nodes()) { work.accept(1); if (!close(n.areaSquareMetres(), area.getOrDefault(n.id(), 0.0)))
            throw new IllegalArgumentException("Node control area disagrees with barycentric triangulation: " + n.id());
        }
    }

    private static void validateConductances(SparseLandscapeEvolution.Mesh mesh, List<Triangle> triangles,
                                              Map<EdgeKey, List<Integer>> edgeTriangles,
                                              Map<String, SparseLandscapeEvolution.Node> node, LongConsumer work) {
        var byEdge = new HashMap<EdgeKey, SparseLandscapeEvolution.Edge>();
        for (var e : mesh.edges()) {
            work.accept(1);
            EdgeKey key = new EdgeKey(e.a(), e.b());
            if (byEdge.putIfAbsent(key, e) != null) throw new IllegalArgumentException("Repeated mesh edge");
            if (!edgeTriangles.containsKey(key) || edgeTriangles.get(key).size() != 2)
                throw new IllegalArgumentException("Mesh edge is not a triangulation interior edge: " + key);
        }
        if (!mesh.routingOnlyEdges().isEmpty()) {
            var routing = new HashSet<>(byEdge.keySet());
            for (var e : mesh.routingOnlyEdges()) {
                work.accept(1); var key = new EdgeKey(e.a(), e.b());
                if (!edgeTriangles.containsKey(key) || !routing.add(key))
                    throw new IllegalArgumentException("Foreign/repeated primal routing edge: " + key);
            }
            for (var key : edgeTriangles.keySet()) {
                work.accept(1);
                if (!routing.contains(key)) throw new IllegalArgumentException("Primal routing omits a triangle edge: " + key);
            }
        }
        for (var entry : edgeTriangles.entrySet()) {
            work.accept(1);
            if (entry.getValue().size() != 2) continue;
            double cotSum = 0;
            for (int ti : entry.getValue()) {
                work.accept(1);
                Triangle t = triangles.get(ti); String opposite = opposite(t, entry.getKey());
                var p = node.get(opposite); var u = node.get(entry.getKey().a()); var v = node.get(entry.getKey().b());
                cotSum += cotangent(p, u, v);
            }
            double conductance = cotSum / 2;
            if (conductance < -1e-9) throw new IllegalArgumentException("Negative FE edge conductance: " + entry.getKey());
            var e = byEdge.get(entry.getKey());
            if (conductance > 1e-9 && e == null) throw new IllegalArgumentException("Positive FE edge omitted from solver graph: " + entry.getKey());
            if (e != null && Math.abs(e.faceWidthMetres() / e.distanceMetres() - conductance) > 1e-7 * Math.max(1, Math.abs(conductance)))
                throw new IllegalArgumentException("Solver face width disagrees with cotangent conductance: " + entry.getKey());
        }
    }

    private static String opposite(Triangle t, EdgeKey e) { return !e.a().equals(t.a()) && !e.b().equals(t.a()) ? t.a() : !e.a().equals(t.b()) && !e.b().equals(t.b()) ? t.b() : t.c(); }
    private static double cotangent(SparseLandscapeEvolution.Node p, SparseLandscapeEvolution.Node u, SparseLandscapeEvolution.Node v) {
        double ux = u.xMetres() - p.xMetres(), uz = u.zMetres() - p.zMetres();
        double vx = v.xMetres() - p.xMetres(), vz = v.zMetres() - p.zMetres();
        return (ux * vx + uz * vz) / Math.abs(ux * vz - uz * vx);
    }

    private static void rejectOverlap(TriangleGeom first, TriangleGeom second,
                                      Map<String, SparseLandscapeEvolution.Node> node) {
        Set<String> shared = new HashSet<>(first.triangle.vertices()); shared.retainAll(second.triangle.vertices());
        if (shared.size() == 3) throw new IllegalArgumentException("Duplicate triangle geometry");
        String[][] e1 = edges(first.triangle), e2 = edges(second.triangle);
        for (String[] x : e1) for (String[] y : e2) {
            if (shared.contains(x[0]) && shared.contains(x[1]) && shared.contains(y[0]) && shared.contains(y[1])) continue;
            if (properOrTouchingCross(node.get(x[0]), node.get(x[1]), node.get(y[0]), node.get(y[1])))
                throw new IllegalArgumentException("Overlapping or crossing triangles");
        }
        var pa = node.get(first.triangle.a()); var pb = node.get(first.triangle.b()); var pc = node.get(first.triangle.c());
        var qa = node.get(second.triangle.a()); var qb = node.get(second.triangle.b()); var qc = node.get(second.triangle.c());
        if ((insidePoint(qa, pa, pb, pc) || insidePoint(qb, pa, pb, pc) || insidePoint(qc, pa, pb, pc)
                || insidePoint(pa, qa, qb, qc) || insidePoint(pb, qa, qb, qc) || insidePoint(pc, qa, qb, qc)))
            throw new IllegalArgumentException("Overlapping triangles");
    }
    private static String[][] edges(Triangle t) { return new String[][]{{t.a(), t.b()}, {t.b(), t.c()}, {t.c(), t.a()}}; }
    private static boolean insidePoint(SparseLandscapeEvolution.Node p, SparseLandscapeEvolution.Node a, SparseLandscapeEvolution.Node b, SparseLandscapeEvolution.Node c) {
        double[] w = barycentric(p.xMetres(), p.zMetres(), vertex(a), vertex(b), vertex(c)); return w[0] > EPS && w[1] > EPS && w[2] > EPS;
    }
    private static boolean properOrTouchingCross(SparseLandscapeEvolution.Node a, SparseLandscapeEvolution.Node b,
                                                 SparseLandscapeEvolution.Node c, SparseLandscapeEvolution.Node d) {
        double o1 = cross(a,b,c), o2 = cross(a,b,d), o3 = cross(c,d,a), o4 = cross(c,d,b);
        return (o1 > EPS && o2 < -EPS || o1 < -EPS && o2 > EPS) && (o3 > EPS && o4 < -EPS || o3 < -EPS && o4 > EPS);
    }
    private static double cross(SparseLandscapeEvolution.Node a, SparseLandscapeEvolution.Node b, SparseLandscapeEvolution.Node c) {
        return (b.xMetres()-a.xMetres())*(c.zMetres()-a.zMetres())-(b.zMetres()-a.zMetres())*(c.xMetres()-a.xMetres());
    }

    private static Column interpolate(String id, double[] w, Vertex a, Vertex b, Vertex c, double x, double z) {
        double bed = w[0]*a.bedrock+w[1]*b.bedrock+w[2]*c.bedrock;
        double bulk = Math.max(0, w[0]*a.bulkThickness+w[1]*b.bulkThickness+w[2]*c.bulkThickness);
        double solid = Math.max(0, w[0]*a.solidPerArea+w[1]*b.solidPerArea+w[2]*c.solidPerArea);
        double mobile = Math.max(0, w[0]*a.mobilePerArea+w[1]*b.mobilePerArea+w[2]*c.mobilePerArea);
        double retained = Math.max(0, w[0]*a.retainedPerArea+w[1]*b.retainedPerArea+w[2]*c.retainedPerArea);
        double porosity = bulk > EPS ? Math.max(0, Math.min(1, 1 - solid / bulk)) : 0;
        return new Column(x, z, bed, bulk, solid, porosity, bed + bulk, mobile, retained, id);
    }
    private static double[] barycentric(double x, double z, Vertex a, Vertex b, Vertex c) {
        double den = area2(a.x,a.z,b.x,b.z,c.x,c.z);
        return new double[]{area2(x,z,b.x,b.z,c.x,c.z)/den, area2(x,z,c.x,c.z,a.x,a.z)/den, area2(x,z,a.x,a.z,b.x,b.z)/den};
    }
    private static Vertex vertex(SparseLandscapeEvolution.Node n) { return new Vertex(n.id(), n.xMetres(), n.zMetres(), 0, 0, 0, 0, 0); }
    private static boolean inside(double[] w) { return w[0] >= -EPS && w[1] >= -EPS && w[2] >= -EPS; }
    private static double area2(double ax,double az,double bx,double bz,double cx,double cz) { return (bx-ax)*(cz-az)-(bz-az)*(cx-ax); }
    private static SparseLandscapeEvolution.Node requireNode(Map<String, SparseLandscapeEvolution.Node> nodes, String id) { var n=nodes.get(id); if(n==null) throw new IllegalArgumentException("Triangle references unknown mesh node: "+id); return n; }
    private static boolean same(double a,double b) { return Double.doubleToLongBits(a)==Double.doubleToLongBits(b) || Math.abs(a-b)<=1e-9*Math.max(1,Math.max(Math.abs(a),Math.abs(b))); }
    private static boolean close(double a,double b) { return Math.abs(a-b)<=1e-7*Math.max(1,Math.max(Math.abs(a),Math.abs(b))); }
    private static void finite(double... values) { for(double v:values) if(!Double.isFinite(v)) throw new IllegalArgumentException("Nonfinite reconstruction coordinate/value"); }
    private static void text(String value) { if(value==null||value.isBlank()) throw new IllegalArgumentException("Missing reconstruction identity"); }
}
