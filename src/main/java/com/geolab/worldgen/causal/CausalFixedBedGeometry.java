package com.geolab.worldgen.causal;

import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKey;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKind;
import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.AbstractList;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;

/** Constructive, conservative geometry for complete barycentric dual cells.
 * Subdivision preserves the declared primal PL bed, not the analytic bed
 * between its original nodes. Holes remain holes. No runoff stock, hydraulic
 * boundary or publication authority is inferred from a geometric cell set. */
public final class CausalFixedBedGeometry {
    public static final String MODEL = "causal-fixed-bed-barycentric-dual-geometry-v1";
    public static final String EXECUTOR = "integer-twelfths-full-dual-subdivision-v1";
    private CausalFixedBedGeometry() { }

    public record Limits(int maximumCells, int maximumVertices, int maximumTriangles,
                         int maximumSourceNodes, long maximumWork) {
        public Limits {
            if (maximumCells < 1 || maximumCells > 1_000_000 || maximumVertices < 1 || maximumVertices > 16_000_000
                    || maximumTriangles < 1 || maximumTriangles > 16_000_000
                    || maximumSourceNodes < 1 || maximumSourceNodes > 5_000_000 || maximumWork < 1)
                throw new IllegalArgumentException("Invalid full-dual geometry admission");
        }
    }
    public enum Reason { NONE, FOREIGN_COMPONENT, STRUCTURE_LIMIT, WORK_EXHAUSTED,
        SOURCE_SUPPORT_UNKNOWN, INVALID_CELLS, INVALID_GEOMETRY }
    public record VertexKey(long xTwelfths, long zTwelfths) implements Comparable<VertexKey> {
        public String id() { return "dual-vertex/" + xTwelfths + "/" + zTwelfths; }
        public double xMetres(int spacing) { return xTwelfths * (double) spacing / 12; }
        public double zMetres(int spacing) { return zTwelfths * (double) spacing / 12; }
        @Override public int compareTo(VertexKey b) {
            int c = Long.compare(xTwelfths, b.xTwelfths); return c == 0 ? Long.compare(zTwelfths, b.zTwelfths) : c;
        }
    }
    /** One, two or three equally weighted REAL primal source vertices. */
    public record Vertex(VertexKey key, double xMetres, double zMetres, double bedYMetres, List<NodeKey> basis) {
        public Vertex { basis = List.copyOf(basis); }
    }
    public record SourceNode(NodeKey key, double bedYMetres) { }
    public record Primal(long squareX, long squareZ, int side) { }
    public record Piece(String id, NodeKey owner, Primal primal, VertexKey a, VertexKey b, VertexKey c) { }
    /** Real dual face ownership, including hole boundaries. */
    public record ExteriorEdge(VertexKey a, VertexKey b, NodeKey inside, NodeKey outside) { }
    /** CCW outer ring, CW holes, no repeated closing vertex. */
    public record BoundaryCycle(List<VertexKey> vertices, double signedAreaSquareMetres) {
        public BoundaryCycle { vertices = List.copyOf(vertices); }
    }
    public static final class Geometry {
        private final String fingerprint, geologyFingerprint;
        private final Optional<String> componentTopologyFingerprint;
        private final int spacing;
        private final List<NodeKey> cells;
        private final Map<VertexKey, Vertex> vertices;
        private final List<SourceNode> sourceNodes;
        private final List<Piece> pieces;
        private final List<BoundaryCycle> boundary;
        private final List<ExteriorEdge> exteriorEdges;
        private final Map<NodeKey, Double> ownerAreas;
        private final double area;
        private final SparseHistoryReconstruction.FrozenField field;
        private Geometry(Builder b, List<BoundaryCycle> boundary, List<ExteriorEdge> exteriorEdges, Map<NodeKey, Double> areas, long area2,
                         Optional<String> componentTopology) {
            geologyFingerprint = b.geology.fingerprint(); componentTopologyFingerprint = componentTopology;
            spacing = b.spacing; cells = List.copyOf(b.cells);
            vertices = Collections.unmodifiableMap(new TreeMap<>(b.vertices));
            sourceNodes = b.source.entrySet().stream().map(e -> new SourceNode(e.getKey(), e.getValue())).toList();
            pieces = List.copyOf(b.pieces.values()); this.boundary = List.copyOf(boundary);
            this.exteriorEdges = List.copyOf(exteriorEdges);
            ownerAreas = Collections.unmodifiableMap(new TreeMap<>(areas)); area = area2 * (double) spacing * spacing / 288;
            fingerprint = GeologicalHistory.digest(MODEL, EXECUTOR, geologyFingerprint, Integer.toString(spacing),
                    componentTopology.toString(), cells.toString(), sourceNodes.toString(), vertices.toString(),
                    pieces.toString(), this.boundary.toString(), this.exteriorEdges.toString(), ownerAreas.toString(), Long.toString(area2));
            // The bridge reads only the initialized immutable geometric facts;
            // no constructor callback/source escapes into its frozen index.
            field = SparseHistoryReconstruction.fixedDualGeometryField(this, b::work);
        }
        public String fingerprint() { return fingerprint; }
        public String geologyFingerprint() { return geologyFingerprint; }
        public Optional<String> componentTopologyFingerprint() { return componentTopologyFingerprint; }
        public int spacingMetres() { return spacing; }
        public List<NodeKey> cells() { return cells; }
        public Map<VertexKey, Vertex> vertices() { return vertices; }
        public List<SourceNode> sourceNodes() { return sourceNodes; }
        public List<Piece> pieces() { return pieces; }
        public List<BoundaryCycle> boundary() { return boundary; }
        public List<ExteriorEdge> exteriorEdges() { return exteriorEdges; }
        public Map<NodeKey, Double> ownerAreasSquareMetres() { return ownerAreas; }
        public double areaSquareMetres() { return area; }
        public SparseHistoryReconstruction.FrozenField field() { return field; }
        public boolean publicationAuthorized() { return false; }
    }
    public record Outcome(Optional<Geometry> geometry, Reason reason, String detail, long workConsumed) {
        public Outcome { geometry = Objects.requireNonNull(geometry); }
        public Geometry requireComplete() {
            return geometry.orElseThrow(() -> new IllegalStateException("UNKNOWN full-dual geometry: " + reason + ": " + detail));
        }
    }

    /** Preserves the actual closure binding but does not turn it into hydraulic proof. */
    public static Outcome fromComponent(CausalDryProgram geology, SparseLandscapeEvolution.Plan history, int spacing,
                                        CausalFixedBedCatchments.Component component, Limits limits) {
        Objects.requireNonNull(geology); Objects.requireNonNull(history); Objects.requireNonNull(component);
        Objects.requireNonNull(limits); PlanningCancellation.checkpoint();
        if (!component.bindsGeometry(geology, history, spacing))
            return new Outcome(Optional.empty(), Reason.FOREIGN_COMPONENT, "Actual geology/history/lattice does not bind this routed component", 0);
        List<NodeKey> keys = new AbstractList<>() {
            @Override public int size() { return component.nodes().size(); }
            @Override public NodeKey get(int i) { return component.nodes().get(i).key(); }
        };
        return compile(geology, keys, spacing, Optional.of(component.topologyFingerprint()), limits);
    }
    /** General geometric fact only. A connected cell set may contain holes;
     * neither these cells nor their enclosing rectangle certify water closure. */
    public static Outcome forCells(CausalDryProgram geology, List<NodeKey> cells, int spacing, Limits limits) {
        return compile(geology, cells, spacing, Optional.empty(), limits);
    }
    /** A checked union owns each original cell once; internal cuts disappear
     * through real edge incidence, not a declared hydraulic wall/outlet. */
    public static Outcome fromSupport(CausalDryProgram geology, SparseLandscapeEvolution.Plan history, int spacing,
                                      CausalFixedBedSupport.Support support, Limits limits) {
        Objects.requireNonNull(geology); Objects.requireNonNull(history); Objects.requireNonNull(support);
        Objects.requireNonNull(limits); PlanningCancellation.checkpoint();
        if (!support.bindsGeometry(geology, history, spacing))
            return new Outcome(Optional.empty(), Reason.FOREIGN_COMPONENT, "Joint support belongs to another geology/history/lattice", 0);
        return compile(geology, support.cells(), spacing, Optional.of(support.topologyFingerprint()), limits);
    }
    private static Outcome compile(CausalDryProgram geology, List<NodeKey> cells, int spacing,
                                    Optional<String> componentTopology, Limits limits) {
        Objects.requireNonNull(geology); Objects.requireNonNull(cells); Objects.requireNonNull(limits);
        PlanningCancellation.checkpoint();
        if (spacing < 2 || spacing > 65_536) throw new IllegalArgumentException("Invalid dual lattice spacing");
        if (cells.isEmpty()) return new Outcome(Optional.empty(), Reason.INVALID_CELLS, "No physical cells", 0);
        if (cells.size() > limits.maximumCells() || 8L * cells.size() > limits.maximumTriangles()
                || cells.size() > limits.maximumWork())
            return new Outcome(Optional.empty(), Reason.STRUCTURE_LIMIT, "Cell/minimum-piece admission before input iteration", 0);
        var b = new Builder(geology, spacing, limits);
        try {
            for (NodeKey key : cells) {
                b.work(1);
                if (key == null || !b.cells.add(key)) throw new Halt(Reason.INVALID_CELLS, "Null/duplicate full control volume");
            }
            for (NodeKey key : b.cells) b.cell(key);
            var geometry = b.freeze(componentTopology);
            PlanningCancellation.checkpoint();
            return new Outcome(Optional.of(geometry), Reason.NONE, "Complete full-dual geometric support; no hydraulic/native authority", b.used);
        } catch (Halt failure) {
            return new Outcome(Optional.empty(), failure.reason, failure.getMessage(), b.used);
        } catch (IllegalArgumentException | IllegalStateException | ArithmeticException invalid) {
            return new Outcome(Optional.empty(), Reason.INVALID_GEOMETRY, invalid.getMessage(), b.used);
        }
    }
    private record Edge(VertexKey a, VertexKey b) implements Comparable<Edge> {
        private Edge { if (a.compareTo(b) > 0) { VertexKey t = a; a = b; b = t; } }
        @Override public int compareTo(Edge e) { int c = a.compareTo(e.a); return c == 0 ? b.compareTo(e.b) : c; }
    }
    private record HalfEdge(VertexKey from, VertexKey to, int triangle) { }
    private static final class Halt extends RuntimeException {
        private final Reason reason;
        private Halt(Reason reason, String message) { super(message); this.reason = reason; }
    }
    private static final class Builder {
        private final CausalDryProgram geology;
        private final int spacing;
        private final Limits limits;
        private final TreeSet<NodeKey> cells = new TreeSet<>();
        private final Map<NodeKey, Double> source = new TreeMap<>();
        private final Map<VertexKey, Vertex> vertices = new TreeMap<>();
        private final Map<String, Piece> pieces = new TreeMap<>();
        private long used;
        private Builder(CausalDryProgram geology, int spacing, Limits limits) { this.geology = geology; this.spacing = spacing; this.limits = limits; }
        private void work(long count) {
            PlanningCancellation.checkpoint();
            if (count < 0 || count > limits.maximumWork() - used) throw new Halt(Reason.WORK_EXHAUSTED, "Single geometry/source/index allowance exhausted");
            used += count;
        }
        private double read(NodeKey key) {
            work(1); Double old = source.get(key); if (old != null) return old;
            if (source.size() == limits.maximumSourceNodes()) throw new Halt(Reason.STRUCTURE_LIMIT, "Source sample admission exhausted");
            double x = key.xMetres(spacing), z = key.zMetres(spacing);
            if (!geology.declaration().outputDomain().contains(x, z)) throw new Halt(Reason.SOURCE_SUPPORT_UNKNOWN, "Missing actual primal node: " + key.id());
            work(1L + geology.declaration().history().frame().changes().size());
            double y = geology.surfaceY(x, z); source.put(key, y); return y;
        }
        private void cell(NodeKey owner) {
            work(1); read(owner); // Refuse unsupported/extreme coordinates before integer transforms.
            if (owner.kind() == NodeKind.CENTRE) {
                for (int side = 0; side < 4; side++) primal(owner, owner.x(), owner.z(), side);
            } else {
                for (long z = owner.z() - 1; z <= owner.z(); z++) for (long x = owner.x() - 1; x <= owner.x(); x++)
                    for (int side = 0; side < 4; side++) {
                        var keys = primalKeys(x, z, side);
                        if (keys.contains(owner)) primal(owner, x, z, side);
                    }
            }
        }
        private void primal(NodeKey owner, long x, long z, int side) {
            work(1); var basis = primalKeys(x, z, side); int i = basis.indexOf(owner);
            if (i < 0) throw new IllegalStateException("Dual owner is not a primal vertex");
            NodeKey next = basis.get((i + 1) % 3), previous = basis.get((i + 2) % 3);
            VertexKey a = vertex(List.of(owner)), ab = vertex(List.of(owner, next));
            VertexKey centre = vertex(basis), ca = vertex(List.of(previous, owner));
            var primal = new Primal(x, z, side); String id = "dual-piece/" + owner.id() + "/" + x + "/" + z + "/" + side;
            piece(new Piece(id + "/0", owner, primal, a, ab, centre));
            piece(new Piece(id + "/1", owner, primal, a, centre, ca));
        }
        private VertexKey vertex(List<NodeKey> supplied) {
            work(1); var basis = supplied.stream().sorted().toList(); long x = 0, z = 0; double bed = 0;
            for (NodeKey key : basis) {
                work(1); var p = point(key); x = Math.addExact(x, p.xTwelfths()); z = Math.addExact(z, p.zTwelfths());
                bed += read(key);
            }
            if (x % basis.size() != 0 || z % basis.size() != 0) throw new IllegalStateException("Nonintegral twelfths subdivision");
            var key = new VertexKey(x / basis.size(), z / basis.size());
            var candidate = new Vertex(key, key.xMetres(spacing), key.zMetres(spacing), bed / basis.size(), basis);
            var old = vertices.get(key);
            if (old != null) {
                if (!old.equals(candidate)) throw new IllegalStateException("Shared primal interpolation vertex disagrees");
            } else {
                if (vertices.size() == limits.maximumVertices()) throw new Halt(Reason.STRUCTURE_LIMIT, "Dual vertex admission exhausted");
                vertices.put(key, candidate);
            }
            return key;
        }
        private void piece(Piece piece) {
            work(1);
            if (pieces.size() == limits.maximumTriangles()) throw new Halt(Reason.STRUCTURE_LIMIT, "Dual triangle admission exhausted");
            if (cross(piece.a(), piece.b(), piece.c()) != 12 || pieces.putIfAbsent(piece.id(), piece) != null)
                throw new IllegalStateException("Invalid/repeated barycentric subtriangle");
        }
        private Geometry freeze(Optional<String> componentTopology) {
            var edges = new TreeMap<Edge, List<HalfEdge>>(); var counts = new TreeMap<NodeKey, Integer>();
            var ordered = List.copyOf(pieces.values()); long area2 = 0;
            for (int i = 0; i < ordered.size(); i++) {
                work(1); var t = ordered.get(i); area2 = Math.addExact(area2, cross(t.a(), t.b(), t.c())); counts.merge(t.owner(), 1, Math::addExact);
                for (var pair : List.of(List.of(t.a(), t.b()), List.of(t.b(), t.c()), List.of(t.c(), t.a()))) {
                    work(1); var edge = new Edge(pair.get(0), pair.get(1));
                    var incident = edges.computeIfAbsent(edge, ignored -> new ArrayList<>());
                    if (incident.size() == 2) throw new IllegalStateException("Nonmanifold dual edge");
                    incident.add(new HalfEdge(pair.get(0), pair.get(1), i));
                }
            }
            var areas = new TreeMap<NodeKey, Double>();
            for (NodeKey key : cells) {
                work(1); int expected = key.kind() == NodeKind.CORNER ? 16 : 8;
                if (counts.getOrDefault(key, 0) != expected) throw new IllegalStateException("Dual control area is incomplete");
                areas.put(key, expected * (double) spacing * spacing / 24);
            }
            var adjacency = new ArrayList<List<Integer>>();
            for (int i = 0; i < ordered.size(); i++) { work(1); adjacency.add(new ArrayList<>()); }
            var exterior = new TreeMap<VertexKey, VertexKey>(); var incoming = new TreeSet<VertexKey>();
            var exteriorEdges = new ArrayList<ExteriorEdge>();
            for (var incident : edges.values()) {
                work(1); HalfEdge a = incident.getFirst();
                if (incident.size() == 2) {
                    var b = incident.getLast();
                    if (!a.from().equals(b.to()) || !a.to().equals(b.from())) throw new IllegalStateException("Inconsistent dual edge orientation");
                    adjacency.get(a.triangle()).add(b.triangle()); adjacency.get(b.triangle()).add(a.triangle());
                } else {
                    if (exterior.putIfAbsent(a.from(), a.to()) != null || !incoming.add(a.to()))
                        throw new IllegalStateException("Nonmanifold/pinched dual boundary");
                    work(3); var inside = ordered.get(a.triangle()).owner();
                    var common = new TreeSet<>(vertices.get(a.from()).basis());
                    common.retainAll(vertices.get(a.to()).basis());
                    if (common.size() != 2 || !common.remove(inside) || cells.contains(common.first()))
                        throw new IllegalStateException("Exterior dual face has no unique absent original owner");
                    exteriorEdges.add(new ExteriorEdge(a.from(), a.to(), inside, common.first()));
                }
            }
            if (!incoming.equals(exterior.navigableKeySet())) throw new IllegalStateException("Open dual boundary");
            var seen = new TreeSet<Integer>(); var pending = new ArrayDeque<Integer>(); seen.add(0); pending.add(0);
            while (!pending.isEmpty()) {
                work(1); for (int n : adjacency.get(pending.removeFirst())) { work(1); if (seen.add(n)) pending.add(n); }
            }
            if (seen.size() != ordered.size()) throw new IllegalStateException("Disconnected dual support");
            var boundary = new ArrayList<BoundaryCycle>(); long boundaryArea2 = 0; int outers = 0;
            while (!exterior.isEmpty()) {
                var ring = new ArrayList<VertexKey>(); VertexKey first = exterior.firstKey(), at = first;
                long signed = 0;
                do {
                    work(1); ring.add(at); VertexKey next = exterior.remove(at);
                    if (next == null) throw new IllegalStateException("Broken dual boundary cycle");
                    signed = Math.addExact(signed, cross(first, at, next)); at = next;
                } while (!at.equals(first));
                if (signed == 0) throw new IllegalStateException("Zero-area dual boundary cycle");
                if (signed > 0) outers++;
                boundaryArea2 = Math.addExact(boundaryArea2, signed);
                boundary.add(new BoundaryCycle(ring, signed * (double) spacing * spacing / 288));
            }
            if (outers != 1 || boundaryArea2 != area2 || vertices.size() - edges.size() + ordered.size() != 2 - boundary.size())
                throw new IllegalStateException("Dual boundary/area/Euler closure failed; holes cannot be filled");
            work((long) vertices.size() + pieces.size() + source.size() + cells.size());
            return new Geometry(this, boundary, exteriorEdges, areas, area2, componentTopology);
        }
    }
    private static List<NodeKey> primalKeys(long x, long z, int side) {
        NodeKey[] c = {new NodeKey(x, z, NodeKind.CORNER), new NodeKey(x + 1, z, NodeKind.CORNER),
                new NodeKey(x + 1, z + 1, NodeKind.CORNER), new NodeKey(x, z + 1, NodeKind.CORNER)};
        return List.of(c[side], c[(side + 1) % 4], new NodeKey(x, z, NodeKind.CENTRE));
    }
    private static VertexKey point(NodeKey key) {
        long offset = key.kind() == NodeKind.CENTRE ? 6 : 0;
        return new VertexKey(Math.addExact(Math.multiplyExact(key.x(), 12), offset), Math.addExact(Math.multiplyExact(key.z(), 12), offset));
    }
    private static long cross(VertexKey a, VertexKey b, VertexKey c) {
        long bx = Math.subtractExact(b.xTwelfths(), a.xTwelfths()), bz = Math.subtractExact(b.zTwelfths(), a.zTwelfths());
        long cx = Math.subtractExact(c.xTwelfths(), a.xTwelfths()), cz = Math.subtractExact(c.zTwelfths(), a.zTwelfths());
        return Math.subtractExact(Math.multiplyExact(bx, cz), Math.multiplyExact(bz, cx));
    }
}
