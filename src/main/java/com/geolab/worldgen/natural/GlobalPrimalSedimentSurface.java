package com.geolab.worldgen.natural;

import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKey;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKind;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Source-owned, well-mixed sediment reconstruction on the original primal
 * triangles. Each source's nodal areal inventory is its exact transported
 * stock divided by the EXACT full triangle-third area. Thus integrating a
 * complete node star recovers that source stock, including corner/centre
 * differences. Receiver packing determines the nodal bulk height; source
 * solid/mass densities and layer geometry are interpolated separately.
 *
 * The stock roof generally differs from the executed floating-point routing
 * roof. Both that residual and the scalar/source stock residual survive.
 * This versioned reconstruction requires new hydraulic closure before it can
 * support water, native allocation or world publication. It does not invent
 * chronological grain layers from a well-mixed transport law. */
public final class GlobalPrimalSedimentSurface {
    public static final String VERSION = "primal-exact-full-star-source-density-stock-roof-v1";
    private GlobalPrimalSedimentSurface() { }
    public record Square(long x, long z) implements Comparable<Square> {
        @Override public int compareTo(Square other) {
            int c = Long.compare(x, other.x); return c != 0 ? c : Long.compare(z, other.z);
        }
    }
    public record Limits(int maximumTriangles, int maximumSourceEntries, int maximumRationalBits, long maximumWork) {
        public Limits {
            if (maximumTriangles < 1 || maximumTriangles > 4_000_000 || maximumSourceEntries < 1
                    || maximumSourceEntries > 4_000_000 || maximumRationalBits < 128 || maximumRationalBits > 16384
                    || maximumWork < 1) throw new IllegalArgumentException("Bounded spatial reconstruction required");
        }
    }
    public record QueryLimits(int maximumSourceEntries, int maximumRationalBits, long maximumWork,
            double absoluteSolidErrorM3, double absoluteMassErrorKg, int maximumDepth, int maximumTerms) {
        public QueryLimits {
            if (maximumSourceEntries < 1 || maximumSourceEntries > 4_000_000 || maximumRationalBits < 128
                    || maximumRationalBits > 16384 || maximumWork < 1 || !Double.isFinite(absoluteSolidErrorM3)
                    || absoluteSolidErrorM3 <= 0 || !Double.isFinite(absoluteMassErrorKg) || absoluteMassErrorKg <= 0
                    || maximumDepth < 0 || maximumDepth > 24 || maximumTerms < 1 || maximumTerms > 4096)
                throw new IllegalArgumentException("Bounded certified spatial query required");
        }
    }
    public record Policy(Limits reconstruction, QueryLimits observation) {
        public Policy { Objects.requireNonNull(reconstruction); Objects.requireNonNull(observation); }
    }
    public record Window(double minX, double minZ, double maxX, double maxZ, double minY, double maxY) {
        public Window {
            for (double value : new double[]{minX, minZ, maxX, maxZ, minY, maxY})
                if (!Double.isFinite(value)) throw new IllegalArgumentException("Finite window required");
            if (minX >= maxX || minZ >= maxZ || minY >= maxY || minX < -30_000_000 || maxX > 30_000_000
                    || minZ < -30_000_000 || maxZ > 30_000_000) throw new IllegalArgumentException("Invalid spatial window");
        }
    }
    public record Interval(ExactRational lower, ExactRational upper) { }
    public record SourceAmount(GlobalPrimalSourceTrace.Origin origin, Interval solidM3, Optional<Interval> massKg) { }
    public record NodeGeometry(NodeKey node, ExactRational fullControlAreaM2, ExactRational ownedThicknessMetres,
            ExactRational scalarMinusOwnedSolidM3, ExactRational stockRoofMinusExecutedRoofMetres) { }
    public record Observation(String programFingerprint, Window window, ExactRational bulkM3, List<SourceAmount> sources) {
        public Observation { sources = List.copyOf(sources); }
        public boolean publicationAuthorized() { return false; }
        public boolean waterSurfaceAuthorized() { return false; }
    }
    public record Outcome<T>(Optional<T> value, String reason, long workConsumed) {
        public T requireComplete() { return value.orElseThrow(() -> new IllegalStateException(reason)); }
    }
    private static final class Stop extends RuntimeException { Stop(String reason) { super(reason); } }
    private static final class Work {
        final long maximum; long used;
        Work(long maximum) { this.maximum = maximum; }
        void add(long count) {
            PlanningCancellation.checkpoint();
            if (count < 0 || count > maximum - used) throw new Stop("WORK_EXHAUSTED");
            used += count;
        }
    }
    private record Job(GlobalPrimalSourceTrace.Origin origin, List<Vertex> vertices, boolean massKnown) { }
    private record Triangle(Square square, int side, List<Job> jobs) { }
    private record Node(Q x, Q z, Q bed, Q height, Map<GlobalPrimalSourceTrace.Origin, GlobalPrimalSourceTrace.Share> shares, Q area) { }

    public static Outcome<Program> compile(GlobalPrimalNaturalHistory.Result history,
            GlobalPrimalNaturalHistory.Recipe recipe, Collection<Square> requested, Limits limits) {
        Objects.requireNonNull(history); Objects.requireNonNull(recipe); Objects.requireNonNull(requested); Objects.requireNonNull(limits);
        var work = new Work(limits.maximumWork());
        try {
            work.add(1);
            if (history.status() != GlobalPrimalNaturalHistory.Status.COMPLETE || history.sourceTrace().isEmpty())
                throw new Stop("COMPLETE_NATURAL_SOURCE_HISTORY_REQUIRED");
            if (!recipe.fingerprint().equals(history.recipeFingerprint())) throw new Stop("FOREIGN_HISTORY_RECIPE");
            var squares = new TreeSet<Square>();
            for (var square : requested) {
                work.add(1); Objects.requireNonNull(square);
                if (!squares.contains(square) && squares.size() >= limits.maximumTriangles() / 4)
                    throw new Stop("TRIANGLE_ALLOWANCE");
                squares.add(square);
            }
            if (squares.isEmpty()) throw new Stop("EMPTY_SPATIAL_SUPPORT");
            var a = new Arithmetic(limits.maximumRationalBits(), work::add, true, false, true);
            int spacing = recipe.spacingMetres();
            var nodes = new TreeMap<NodeKey, Node>(); var geometry = new TreeMap<NodeKey, NodeGeometry>();
            var triangles = new ArrayList<Triangle>(); long entries = 0;
            for (var square : squares) {
                work.add(1); var keys = keys(square); var vertices = new ArrayList<Node>(5);
                for (var key : keys) {
                    work.add(1); var node = nodes.get(key);
                    if (node == null) {
                        var physical = history.finalNodes().get(key);
                        var stock = history.sourceTrace().orElseThrow().finalStocks().get(key);
                        if (physical == null || stock == null) throw new Stop("MISSING_ORIGINAL_TRIANGLE_SUPPORT");
                        if (physical.xMetres() != key.xMetres(spacing) || physical.zMetres() != key.zMetres(spacing))
                            throw new Stop("FOREIGN_NODE_GEOMETRY");
                        // Exact geometric area differs slightly from the
                        // executed repeated-double triangle-third sum.
                        Q area = a.div(a.mul(a.of(spacing), a.of(spacing)), a.of(3));
                        if (key.kind() == NodeKind.CORNER) area = a.mul(area, a.of(2));
                        Q height = a.div(q(stock.solidM3(), a, limits.maximumRationalBits()), a.mul(area, a.sub(ONE, a.of(physical.porosity()))));
                        var shares = new TreeMap<GlobalPrimalSourceTrace.Origin, GlobalPrimalSourceTrace.Share>();
                        for (var share : stock.shares()) {
                            work.add(1);
                            if (++entries > limits.maximumSourceEntries()) throw new Stop("SOURCE_ENTRY_LIMIT");
                            shares.put(share.origin(), share);
                        }
                        node = new Node(a.of(physical.xMetres()), a.of(physical.zMetres()), a.of(physical.bedrockYMetres()),
                                height, Collections.unmodifiableMap(shares), area);
                        nodes.put(key, node);
                        geometry.put(key, new NodeGeometry(key, exact(area), exact(height), stock.scalarResidualM3(),
                                exact(a.sub(a.add(node.bed(), height), a.of(physical.surfaceYMetres())))));
                    }
                    vertices.add(node);
                }
                for (int side = 0; side < 4; side++) {
                    work.add(1); var original = List.of(vertices.get(side), vertices.get((side + 1) % 4), vertices.get(4));
                    var origins = new TreeSet<GlobalPrimalSourceTrace.Origin>();
                    for (var node : original) for (var origin : node.shares().keySet()) {
                        work.add(1);
                        if (origins.add(origin) && ++entries > limits.maximumSourceEntries()) throw new Stop("SOURCE_ENTRY_LIMIT");
                    }
                    var jobs = new ArrayList<Job>();
                    for (var origin : origins) {
                        var values = new ArrayList<Vertex>(3); boolean massKnown = true;
                        for (var node : original) {
                            work.add(1); var share = node.shares().get(origin); Q solid = ZERO, mass = ZERO;
                            if (share != null) {
                                solid = a.div(q(share.solidM3(), a, limits.maximumRationalBits()), node.area());
                                if (share.massKg().isPresent()) mass = a.div(q(share.massKg().orElseThrow(), a, limits.maximumRationalBits()), node.area());
                                else massKnown = false;
                            }
                            values.add(new Vertex(node.x(), node.z(), node.bed(), node.height(), solid, mass));
                        }
                        jobs.add(new Job(origin, List.copyOf(values), massKnown));
                    }
                    triangles.add(new Triangle(square, side, List.copyOf(jobs)));
                }
            }
            work.add(1L + triangles.size() + nodes.size());
            return new Outcome<>(Optional.of(new Program(history.parentFingerprint(), history.recipeFingerprint(), spacing,
                    squares, triangles, geometry)), "NONE", work.used);
        } catch (Stop failure) { return new Outcome<>(Optional.empty(), failure.getMessage(), work.used); }
        catch (Refusal failure) { return new Outcome<>(Optional.empty(), failure.reason, work.used); }
    }
    public static final class Program {
        private final int spacing;
        private final Set<Square> squares;
        private final List<Triangle> triangles;
        private final Map<NodeKey, NodeGeometry> nodes;
        private final String fingerprint;
        private Program(String parent, String recipe, int spacing, Set<Square> squares, List<Triangle> triangles,
                Map<NodeKey, NodeGeometry> nodes) {
            this.spacing = spacing; this.squares = Collections.unmodifiableSet(new TreeSet<>(squares));
            this.triangles = List.copyOf(triangles); this.nodes = Collections.unmodifiableMap(new TreeMap<>(nodes));
            fingerprint = NaturalDigests.digest(VERSION, parent, recipe, this.triangles.toString(), this.nodes.toString());
        }
        public String fingerprint() { return fingerprint; }
        public Set<Square> squares() { return squares; }
        public Map<NodeKey, NodeGeometry> nodeGeometry() { return nodes; }
        public boolean publicationAuthorized() { return false; }
        public boolean waterSurfaceAuthorized() { return false; }
        public Outcome<Observation> observe(Window window, QueryLimits limits) {
            Objects.requireNonNull(window); Objects.requireNonNull(limits); var work = new Work(limits.maximumWork());
            try {
                work.add(1);
                // Spacing is integral. Round the original binary endpoint
                // first, then use integer division: floating x/spacing can
                // round a positive outside sliver back onto the boundary.
                long x0 = Math.floorDiv((long) Math.floor(window.minX()), spacing);
                long x1 = Math.floorDiv((long) Math.ceil(window.maxX()) - 1, spacing);
                long z0 = Math.floorDiv((long) Math.floor(window.minZ()), spacing);
                long z1 = Math.floorDiv((long) Math.ceil(window.maxZ()) - 1, spacing);
                long count = Math.multiplyExact(x1 - x0 + 1, z1 - z0 + 1);
                if (count > squares.size()) throw new Stop("OUTSIDE_SPATIAL_SUPPORT");
                for (long x = x0; x <= x1; x++) for (long z = z0; z <= z1; z++) {
                    work.add(1); if (!squares.contains(new Square(x,z))) throw new Stop("OUTSIDE_SPATIAL_SUPPORT");
                }
                var a = new Arithmetic(limits.maximumRationalBits(), work::add, true, false, true);
                var w = new SparseSedimentSlabIntegrator.Window(a.of(window.minX()), a.of(window.minZ()), a.of(window.maxX()),
                        a.of(window.maxZ()), a.of(window.minY()), a.of(window.maxY()));
                // Each source/triangle gets an apportioned absolute error;
                // summing all endpoints preserves the request's total bound.
                long jobs = 0;
                for (var triangle : triangles) { work.add(1); jobs = Math.addExact(jobs, triangle.jobs().size()); }
                if (jobs > limits.maximumSourceEntries()) throw new Stop("SOURCE_ENTRY_LIMIT");
                Q denominator = a.of(Math.max(1, jobs));
                Q solidError = a.div(a.of(limits.absoluteSolidErrorM3()), denominator);
                Q massError = a.div(a.of(limits.absoluteMassErrorKg()), denominator);
                Q bulk = ZERO; var amounts = new TreeMap<GlobalPrimalSourceTrace.Origin, Amount>();
                for (var triangle : triangles) {
                    work.add(1);
                    if (triangle.square().x() < x0 || triangle.square().x() > x1 || triangle.square().z() < z0 || triangle.square().z() > z1) continue;
                    var sourceVertices = new ArrayList<List<Vertex>>();
                    for (var job : triangle.jobs()) {
                        work.add(1);
                        for (var vertex : job.vertices()) for (var value : List.of(vertex.x(), vertex.z(), vertex.low(), vertex.height(), vertex.solid(), vertex.mass()))
                            checkBits(value, a, limits.maximumRationalBits());
                        sourceVertices.add(job.vertices());
                    }
                    if (sourceVertices.isEmpty()) continue;
                    var original = sourceVertices.getFirst();
                    var horizontal = prepareHorizontal(original, w, a);
                    var column = compileColumnGeometry(horizontal, original, a);
                    var group = compileSourceGroup(column, sourceVertices, a.div(solidError, a.of(2)), a.div(massError, a.of(2)), a);
                    var prepared = prepareOnFootprint(horizontal, original, w, a);
                    var values = integrateSharedCompiledGroup(prepared, group, limits.maximumDepth(), limits.maximumTerms(), a);
                    bulk = a.add(bulk, values.getFirst().bulk());
                    for (int j = 0; j < values.size(); j++) {
                        work.add(1); var job = triangle.jobs().get(j); var raw = values.get(j);
                        // Reserve the other half of the same absolute error
                        // for directed dyadic endpoint storage. Exact integrals
                        // stay exact; approximate bounds never become credits.
                        var value = new SparseSedimentSlabIntegrator.Result(raw.bulk(), bounded(raw.solid(), solidError, a), bounded(raw.mass(), massError, a));
                        if (value.solid().upper().signum() == 0) continue;
                        var previous = amounts.get(job.origin());
                        var next = new Amount(value.solid(), job.massKnown() ? Optional.of(value.mass()) : Optional.empty());
                        if (previous != null) next = new Amount(previous.solid().plus(next.solid(), a),
                                previous.mass().isPresent() && next.mass().isPresent()
                                        ? Optional.of(previous.mass().orElseThrow().plus(next.mass().orElseThrow(), a)) : Optional.empty());
                        amounts.put(job.origin(), next);
                    }
                }
                var result = new ArrayList<SourceAmount>();
                for (var entry : amounts.entrySet()) {
                    work.add(1); result.add(new SourceAmount(entry.getKey(), interval(entry.getValue().solid()), entry.getValue().mass().map(GlobalPrimalSedimentSurface::interval)));
                }
                work.add(1); return new Outcome<>(Optional.of(new Observation(fingerprint, window, exact(bulk), result)), "NONE", work.used);
            } catch (Stop failure) { return new Outcome<>(Optional.empty(), failure.getMessage(), work.used); }
            catch (Refusal failure) { return new Outcome<>(Optional.empty(), failure.reason, work.used); }
        }
    }
    private record Amount(Bound solid, Optional<Bound> mass) { }
    private static Bound bounded(Bound value, Q error, Arithmetic a) {
        return value.lower().equals(value.upper()) ? value : a.dyadicEnclosure(value, a.div(error, a.of(4)));
    }
    private static Interval interval(Bound value) { return new Interval(exact(value.lower()), exact(value.upper())); }
    private static ExactRational exact(Q value) { return new ExactRational(value.n(), value.d()); }
    private static Q q(ExactRational value, Arithmetic a, int maximumBits) {
        var result = new Q(value.numerator(), value.denominator()); checkBits(result, a, maximumBits); return result;
    }
    private static void checkBits(Q value, Arithmetic a, int maximumBits) {
        a.charge(1L + (value.n().bitLength() + (long) value.d().bitLength()) / 64);
        if (value.n().bitLength() > maximumBits || value.d().bitLength() > maximumBits) throw new Refusal("RATIONAL_BITS_EXHAUSTED");
    }
    private static List<NodeKey> keys(Square square) {
        long x = square.x(), z = square.z(), highX = Math.addExact(x, 1), highZ = Math.addExact(z, 1);
        return List.of(new NodeKey(x,z,NodeKind.CORNER), new NodeKey(highX,z,NodeKind.CORNER),
                new NodeKey(highX,highZ,NodeKind.CORNER), new NodeKey(x,highZ,NodeKind.CORNER), new NodeKey(x,z,NodeKind.CENTRE));
    }
}
