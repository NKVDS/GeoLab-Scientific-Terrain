package com.geolab.worldgen.natural;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/**
 * Quasi-static, inventory-limited dry sediment relaxation on the supplied
 * primal graph, optionally resolving the gradient of supplied PL triangles.
 * This is not rock detachment, a runout law or a calibrated continuum friction
 * model. No gravity transport crosses the exterior.
 */
public final class SparseTalusRelaxation {
    public static final String VERSION = "sparse-dry-talus-relaxation-v1";
    public static final String FACET_VERSION = "sparse-dry-talus-pl-facet-v3";
    public static final String ALTERNATING_EDGE_VERSION = "sparse-dry-talus-alternating-edge-v1";
    public record Move(int donor, int receiver, double solidCubicMetres) {}
    record Link(int a, int b, double distance) {}
    private record Facet(int[] vertices, double[] gradientX, double[] gradientZ,
                         double minimumAltitude) {}
    private record FacetCandidate(List<Move> moves, double reduction, int directionCount) {}
    static final class Exhausted extends RuntimeException {
        Exhausted() { super("Talus relaxation sweep budget exhausted"); }
        Exhausted(String detail) { super("Talus relaxation sweep budget exhausted: " + detail); }
    }

    private final String meshFingerprint, evidence, fingerprint;
    private final double criticalSlope, excessDropToleranceMetres;
    private final int maximumSweeps;
    private final List<Link> links;
    private final List<Facet> facets;
    private final boolean alternating;

    public SparseTalusRelaxation(SparseLandscapeEvolution.Mesh mesh, double criticalSlope,
                                 double excessDropToleranceMetres, int maximumSweeps,
                                 String parameterAndClosedExteriorEvidence) {
        this(mesh, List.of(), criticalSlope, excessDropToleranceMetres, maximumSweeps,
                parameterAndClosedExteriorEvidence);
    }

    /**
     * Supplied triangles must be the same counter-clockwise PL support used by
     * the surface consumer. Their sides must already be gravity links; this
     * overload creates no new path or inventory. The legacy overload remains
     * edge-only for callers without an explicit two-dimensional support.
     * Experimental: coupled facets can exhaust the existing sweep budget;
     * this overload is not approved for the production scene generation chain.
     */
    public SparseTalusRelaxation(SparseLandscapeEvolution.Mesh mesh,
                                 List<SparseHistoryReconstruction.Triangle> triangles,
                                 double criticalSlope, double excessDropToleranceMetres,
                                 int maximumSweeps, String parameterAndClosedExteriorEvidence) {
        this(mesh, triangles, criticalSlope, excessDropToleranceMetres, maximumSweeps,
                parameterAndClosedExteriorEvidence, false);
    }

    public static SparseTalusRelaxation alternatingEdges(SparseLandscapeEvolution.Mesh mesh, double criticalSlope,
                                 double excessDropToleranceMetres, int maximumSweeps, String evidence) {
        return new SparseTalusRelaxation(mesh, List.of(), criticalSlope, excessDropToleranceMetres,
                maximumSweeps, evidence, true);
    }

    private SparseTalusRelaxation(SparseLandscapeEvolution.Mesh mesh,
                                 List<SparseHistoryReconstruction.Triangle> triangles,
                                 double criticalSlope, double excessDropToleranceMetres,
                                 int maximumSweeps, String parameterAndClosedExteriorEvidence, boolean alternating) {
        Objects.requireNonNull(mesh);
        this.alternating = alternating;
        if (!Double.isFinite(criticalSlope) || criticalSlope <= 0
                || !Double.isFinite(excessDropToleranceMetres) || excessDropToleranceMetres <= 0
                || maximumSweeps < 1 || maximumSweeps > 4096
                || parameterAndClosedExteriorEvidence == null || parameterAndClosedExteriorEvidence.isBlank())
            throw new IllegalArgumentException("Talus needs positive slope/tolerance, bounded sweeps and closed-exterior evidence");
        this.criticalSlope = criticalSlope; this.excessDropToleranceMetres = excessDropToleranceMetres;
        this.maximumSweeps = maximumSweeps; evidence = parameterAndClosedExteriorEvidence;
        meshFingerprint = mesh.fingerprint();
        var indices = new HashMap<String, Integer>();
        for (int i = 0; i < mesh.nodes().size(); i++) indices.put(mesh.nodes().get(i).id(), i);
        // Both lists are canonical in Mesh. Routing-only primal edges also
        // carry gravity transport; finite-volume diffusive face width is unused.
        var graph = new ArrayList<Link>();
        for (var e : mesh.edges()) graph.add(new Link(indices.get(e.a()), indices.get(e.b()), e.distanceMetres()));
        for (var e : mesh.routingOnlyEdges()) graph.add(new Link(indices.get(e.a()), indices.get(e.b()), e.distanceMetres()));
        links = List.copyOf(graph);
        var sides = new HashSet<List<Integer>>();
        for (var link : links) sides.add(List.of(Math.min(link.a(), link.b()), Math.max(link.a(), link.b())));
        var ordered = Objects.requireNonNull(triangles).stream()
                .sorted(Comparator.comparing(SparseHistoryReconstruction.Triangle::id)).toList();
        var ids = new HashSet<String>(); var supports = new HashSet<List<Integer>>();
        var resolved = new ArrayList<Facet>();
        for (var triangle : ordered) {
            Integer a = indices.get(triangle.a()), b = indices.get(triangle.b()), c = indices.get(triangle.c());
            if (a == null || b == null || c == null || !ids.add(triangle.id())
                    || !supports.add(java.util.stream.Stream.of(a, b, c).sorted().toList()))
                throw new IllegalArgumentException("Foreign or repeated talus triangle");
            int[] vertices = {a, b, c};
            for (int i = 0; i < 3; i++) {
                int u = vertices[i], v = vertices[(i + 1) % 3];
                if (!sides.contains(List.of(Math.min(u, v), Math.max(u, v))))
                    throw new IllegalArgumentException("Talus triangle side is not a supplied gravity link");
            }
            var na = mesh.nodes().get(a); var nb = mesh.nodes().get(b); var nc = mesh.nodes().get(c);
            double bx = nb.xMetres() - na.xMetres(), bz = nb.zMetres() - na.zMetres();
            double cx = nc.xMetres() - na.xMetres(), cz = nc.zMetres() - na.zMetres();
            double determinant = bx * cz - bz * cx;
            double longestSide = Math.max(Math.hypot(bx, bz),
                    Math.max(Math.hypot(cx, cz), Math.hypot(cx - bx, cz - bz)));
            double altitude = determinant / longestSide;
            if (!(Double.isFinite(determinant) && determinant > 0 && Double.isFinite(altitude) && altitude > 0))
                throw new IllegalArgumentException("Talus triangle must have finite positive counter-clockwise area");
            double[] gx = {(bz - cz) / determinant, cz / determinant, -bz / determinant};
            double[] gz = {(cx - bx) / determinant, -cx / determinant, bx / determinant};
            for (int i = 0; i < 3; i++) if (!Double.isFinite(gx[i]) || !Double.isFinite(gz[i]))
                throw new IllegalArgumentException("Talus triangle gradient is below geometric resolution");
            resolved.add(new Facet(vertices, gx, gz, altitude));
        }
        facets = List.copyOf(resolved);
        String edgeFingerprint = NaturalDigests.digest(VERSION, meshFingerprint, Double.toHexString(criticalSlope),
                Double.toHexString(excessDropToleranceMetres), Integer.toString(maximumSweeps), evidence);
        fingerprint = alternating ? NaturalDigests.digest(ALTERNATING_EDGE_VERSION, edgeFingerprint)
                : facets.isEmpty() ? edgeFingerprint : NaturalDigests.digest(FACET_VERSION, edgeFingerprint, ordered.toString());
    }

    public String fingerprint() { return fingerprint; }
    public String parameterEvidence() { return evidence; }
    public double criticalSlope() { return criticalSlope; }
    public double excessDropToleranceMetres() { return excessDropToleranceMetres; }
    public void requireMesh(SparseLandscapeEvolution.Mesh mesh) {
        if (!meshFingerprint.equals(mesh.fingerprint())) throw new IllegalArgumentException("Foreign talus mesh");
    }

    /** Mutates only a solver trial. Caller discards it on exhaustion/failure. */
    List<Move> relax(SparseLandscapeEvolution.Mesh mesh, double[] rock, double[] solid, Runnable work) {
        var moves = new ArrayList<Move>();
        for (int sweep = 0; sweep < maximumSweeps; sweep++) {
            boolean changed = false;
            for (int index = 0; index < links.size(); index++) {
                var link = links.get(alternating && (sweep & 1) != 0 ? links.size() - 1 - index : index);
                work.run();
                var a = mesh.nodes().get(link.a()); var b = mesh.nodes().get(link.b());
                double sa = a.areaSquareMetres() * (1 - a.porosity());
                double sb = b.areaSquareMetres() * (1 - b.porosity());
                double drop = rock[link.a()] + solid[link.a()] / sa - rock[link.b()] - solid[link.b()] / sb;
                int donor = drop >= 0 ? link.a() : link.b(), receiver = drop >= 0 ? link.b() : link.a();
                double excess = Math.abs(drop) - criticalSlope * link.distance();
                double donorArea = donor == link.a() ? sa : sb;
                // Keep sub-tolerance veneers in their original inventory. They
                // are not rounded away or spent on unrepresentable transfers.
                if (excess <= excessDropToleranceMetres
                        || solid[donor] / donorArea <= excessDropToleranceMetres) continue;
                // Moving V solid lowers the drop by V*(1/sa+1/sb). Never
                // strip rock or assume equal areas/porosities at the receiver.
                double volume = Math.min(solid[donor], excess / (1 / sa + 1 / sb));
                double remaining = solid[donor] - volume, received = solid[receiver] + volume;
                if (!(Double.isFinite(drop) && Double.isFinite(volume) && volume > 0
                        && Double.isFinite(received) && remaining < solid[donor] && received > solid[receiver]))
                    throw new ArithmeticException("Talus transfer is nonfinite or below representable inventory resolution: donor="
                            + donor + " stock=" + solid[donor] + " receiver=" + solid[receiver]
                            + " volume=" + volume + " excess=" + excess);
                solid[donor] = remaining; solid[receiver] = received;
                moves.add(new Move(donor, receiver, volume)); changed = true;
            }
            for (var facet : facets) {
                work.run();
                for (Move move : facetMoves(mesh, facet, rock, solid)) {
                    int donor = move.donor(), receiver = move.receiver();
                    // Division by a shared outgoing weight and multiplication
                    // back to pair volumes can overshoot a finite donor by an
                    // ULP. Apply the inventory limiter again at execution, as
                    // the edge operator does, and ledger the executed amount.
                    double volume = Math.min(move.solidCubicMetres(), solid[donor]);
                    double remaining = solid[donor] - volume, received = solid[receiver] + volume;
                    if (!(Double.isFinite(received) && remaining >= 0
                            && remaining < solid[donor] && received > solid[receiver]))
                        throw new ArithmeticException("Facet talus transfer is below representable inventory resolution: donor="
                                + donor + " stock=" + solid[donor] + " receiver=" + receiver
                                + " receiverStock=" + solid[receiver] + " volume=" + volume
                                + " remaining=" + remaining + " received=" + received);
                    solid[donor] = remaining; solid[receiver] = received;
                    moves.add(new Move(donor, receiver, volume)); changed = true;
                }
            }
            if (!changed) return List.copyOf(moves);
        }
        // A final independent stability pass allows the last permitted sweep
        // to finish, but never publishes an unresolved partial relaxation.
        for (var link : links) {
            work.run();
            var a = mesh.nodes().get(link.a()); var b = mesh.nodes().get(link.b());
            double drop = rock[link.a()] + solid[link.a()] / (a.areaSquareMetres() * (1 - a.porosity()))
                    - rock[link.b()] - solid[link.b()] / (b.areaSquareMetres() * (1 - b.porosity()));
            int donor = drop >= 0 ? link.a() : link.b();
            var donorNode = mesh.nodes().get(donor);
            if (solid[donor] / (donorNode.areaSquareMetres() * (1 - donorNode.porosity())) > excessDropToleranceMetres
                    && Math.abs(drop) - criticalSlope * link.distance() > excessDropToleranceMetres)
                throw new Exhausted("edge=" + link + " drop=" + drop + " donorStock=" + solid[donor]);
        }
        for (var facet : facets) {
            work.run();
            var pending = facetMoves(mesh, facet, rock, solid);
            if (!pending.isEmpty()) throw new Exhausted("facet=" + java.util.Arrays.toString(facet.vertices())
                    + " pending=" + pending + " stocks=" + java.util.Arrays.toString(java.util.Arrays.stream(facet.vertices())
                    .mapToDouble(i -> solid[i]).toArray()) + " heights=" + java.util.Arrays.toString(java.util.Arrays.stream(facet.vertices())
                    .mapToDouble(i -> rock[i] + solid[i] / (mesh.nodes().get(i).areaSquareMetres() * (1 - mesh.nodes().get(i).porosity()))).toArray()));
        }
        return List.copyOf(moves);
    }

    /** One conservative downhill step on the actual PL gradient. */
    private List<Move> facetMoves(SparseLandscapeEvolution.Mesh mesh, Facet facet, double[] rock, double[] solid) {
        double[] heights = new double[3], areas = new double[3];
        for (int i = 0; i < 3; i++) {
            int vertex = facet.vertices()[i]; var node = mesh.nodes().get(vertex);
            areas[i] = node.areaSquareMetres() * (1 - node.porosity());
            heights[i] = rock[vertex] + solid[vertex] / areas[i];
        }
        // Relative heights avoid cancelling a large common elevation datum.
        double gx = facet.gradientX()[1] * (heights[1] - heights[0])
                + facet.gradientX()[2] * (heights[2] - heights[0]);
        double gz = facet.gradientZ()[1] * (heights[1] - heights[0])
                + facet.gradientZ()[2] * (heights[2] - heights[0]);
        double slope = Math.hypot(gx, gz);
        if (!Double.isFinite(slope)) throw new ArithmeticException("Nonfinite talus facet gradient");
        if ((slope - criticalSlope) * facet.minimumAltitude() <= excessDropToleranceMetres) return List.of();
        double excessSquared = (slope - criticalSlope) * (slope + criticalSlope);
        var directions = new ArrayList<Move>();
        boolean fundedDownhill = false;
        for (int a = 0; a < 3; a++) for (int b = a + 1; b < 3; b++) {
            int donor = heights[a] >= heights[b] ? a : b, receiver = donor == a ? b : a;
            double drop = heights[donor] - heights[receiver];
            double stock = solid[facet.vertices()[donor]];
            if (drop <= 0 || stock / areas[donor] <= excessDropToleranceMetres) continue;
            fundedDownhill = true;
            // Moving V gives grad(z)' = grad(z) - V*q, including both
            // control areas and porosities. Keep the coupled direction as a
            // candidate, so a symmetric face can feed both receivers together.
            double qx = facet.gradientX()[donor] / areas[donor] - facet.gradientX()[receiver] / areas[receiver];
            double qz = facet.gradientZ()[donor] / areas[donor] - facet.gradientZ()[receiver] / areas[receiver];
            double dot = gx * qx + gz * qz, normSquared = qx * qx + qz * qz;
            if (!(dot > 0 && normSquared > 0 && Double.isFinite(dot) && Double.isFinite(normSquared))) continue;
            double weight = dot / normSquared;
            if (!Double.isFinite(weight)) throw new ArithmeticException("Nonfinite talus facet direction");
            directions.add(new Move(donor, receiver, weight));
        }
        // Bare faces have no mobile failure. A funded downhill pair without
        // an admissible facet descent is unresolved rather than stable.
        if (directions.isEmpty()) {
            if (fundedDownhill) throw new ArithmeticException("Funded downhill talus facet has no admissible gradient descent");
            return List.of();
        }
        FacetCandidate best = null;
        // At most three pairs give seven nonempty masks. A nearly level pair
        // must not throttle another feasible downhill gradient correction.
        double tieResolution = 32 * Math.ulp(slope * slope);
        for (int mask = 1; mask < (1 << directions.size()); mask++) {
            var selected = new ArrayList<Move>();
            for (int i = 0; i < directions.size(); i++)
                if ((mask & (1 << i)) != 0) selected.add(directions.get(i));
            var candidate = facetCandidate(facet, rock, solid, heights, areas, gx, gz,
                    slope, excessSquared, selected);
            if (candidate != null && (best == null || candidate.reduction() > best.reduction() + tieResolution
                    || Math.abs(candidate.reduction() - best.reduction()) <= tieResolution
                    && candidate.directionCount() > best.directionCount())) best = candidate;
        }
        if (best == null) throw new ArithmeticException("Eligible talus facet is unresolved at executable inventory resolution");
        return best.moves();
    }

    private FacetCandidate facetCandidate(Facet facet, double[] rock, double[] solid,
                                          double[] heights, double[] areas, double gx, double gz,
                                          double slope, double excessSquared, List<Move> directions) {
        double[] outgoing = new double[3], incoming = new double[3];
        double totalQx = 0, totalQz = 0;
        for (Move direction : directions) {
            int donor = direction.donor(), receiver = direction.receiver();
            double weight = direction.solidCubicMetres();
            outgoing[donor] += weight; incoming[receiver] += weight;
            totalQx += weight * (facet.gradientX()[donor] / areas[donor] - facet.gradientX()[receiver] / areas[receiver]);
            totalQz += weight * (facet.gradientZ()[donor] / areas[donor] - facet.gradientZ()[receiver] / areas[receiver]);
        }
        double dot = gx * totalQx + gz * totalQz;
        double normSquared = totalQx * totalQx + totalQz * totalQz;
        if (!(Double.isFinite(dot) && dot > 0 && Double.isFinite(normSquared) && normSquared > 0))
            return null;
        double discriminant = dot * dot - normSquared * excessSquared;
        double amplitude = discriminant >= 0
                ? excessSquared / (dot + Math.sqrt(discriminant)) : dot / normSquared;
        for (int i = 0; i < 3; i++) if (outgoing[i] > 0)
            amplitude = Math.min(amplitude, solid[facet.vertices()[i]] / outgoing[i]);
        for (Move direction : directions) {
            int donor = direction.donor(), receiver = direction.receiver();
            double dropRate = (outgoing[donor] - incoming[donor]) / areas[donor]
                    - (outgoing[receiver] - incoming[receiver]) / areas[receiver];
            if (dropRate > 0) amplitude = Math.min(amplitude,
                    (heights[donor] - heights[receiver]) / dropRate);
        }
        // The ledger is replayed in canonical pair order. Bound every prefix
        // as well as the combined endpoint, so each recorded move itself
        // remains downhill and cannot temporarily reverse its own edge.
        double[] prefix = new double[3];
        for (Move direction : directions) {
            int donor = direction.donor(), receiver = direction.receiver();
            double weight = direction.solidCubicMetres();
            prefix[donor] += weight; prefix[receiver] -= weight;
            double dropRate = prefix[donor] / areas[donor] - prefix[receiver] / areas[receiver];
            if (dropRate > 0) amplitude = Math.min(amplitude,
                    (heights[donor] - heights[receiver]) / dropRate);
        }
        if (!(Double.isFinite(amplitude) && amplitude > 0)) return null;
        double[] trial = new double[3], nextHeights = heights.clone();
        for (int i = 0; i < 3; i++) trial[i] = solid[facet.vertices()[i]];
        var result = new ArrayList<Move>();
        for (Move direction : directions) {
            int donor = direction.donor(), receiver = direction.receiver();
            double volume = Math.min(amplitude * direction.solidCubicMetres(), trial[donor]);
            double remaining = trial[donor] - volume, received = trial[receiver] + volume;
            if (!(Double.isFinite(volume) && volume > 0 && Double.isFinite(received)
                    && remaining >= 0 && remaining < trial[donor] && received > trial[receiver]
                    && nextHeights[donor] >= nextHeights[receiver])) return null;
            trial[donor] = remaining; trial[receiver] = received;
            nextHeights[donor] = rock[facet.vertices()[donor]] + remaining / areas[donor];
            nextHeights[receiver] = rock[facet.vertices()[receiver]] + received / areas[receiver];
            if (nextHeights[donor] < nextHeights[receiver]) return null;
            result.add(new Move(facet.vertices()[donor], facet.vertices()[receiver], volume));
        }
        for (Move direction : directions)
            if (nextHeights[direction.donor()] < nextHeights[direction.receiver()]) return null;
        double nextGx = facet.gradientX()[1] * (nextHeights[1] - nextHeights[0])
                + facet.gradientX()[2] * (nextHeights[2] - nextHeights[0]);
        double nextGz = facet.gradientZ()[1] * (nextHeights[1] - nextHeights[0])
                + facet.gradientZ()[2] * (nextHeights[2] - nextHeights[0]);
        double nextSlope = Math.hypot(nextGx, nextGz);
        double reduction = (slope - nextSlope) * (slope + nextSlope);
        if (!(Double.isFinite(reduction) && reduction > 0)) return null;
        return new FacetCandidate(List.copyOf(result), reduction, directions.size());
    }
}
