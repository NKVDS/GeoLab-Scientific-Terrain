package com.geolab.worldgen.natural;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * A bounded, dry graph-edge screen followed by a discrete local release. The
 * vertex-to-vertex relief is only a height proxy in the Culmann-inspired
 * threshold; it is not a resolved wedge or a rockfall trajectory/runout model.
 */
public final class SparseDryBedrockSlopeFailure {
    public static final String VERSION = "sparse-dry-bedrock-slope-failure-v3";

    public enum ReleasePolicy { BOUNDED_SCENARIO, ALL_ELIGIBLE_SOURCES }

    public record Strength(double cohesionPa, double densityKgPerM3, double frictionAngleRadians) {
        public Strength {
            finite(cohesionPa, densityKgPerM3, frictionAngleRadians);
            if (cohesionPa < 0 || densityKgPerM3 <= 0
                    || frictionAngleRadians < 0 || frictionAngleRadians >= Math.PI / 2)
                throw new IllegalArgumentException("Invalid dry failure strength");
        }
    }

    public static final class Exhausted extends RuntimeException {
        Exhausted() { super("Dry failure eligible-source sweep event budget exhausted"); }
    }

    public record Parameters(double cohesionPa, double densityKgPerM3, double frictionAngleRadians,
                             double gravityMetresPerSecondSquared, double releaseFraction,
                             int maximumEventsPerSweep) {
        public Parameters {
            finite(cohesionPa, densityKgPerM3, frictionAngleRadians,
                    gravityMetresPerSecondSquared, releaseFraction);
            if (cohesionPa < 0 || densityKgPerM3 <= 0 || gravityMetresPerSecondSquared <= 0
                    || frictionAngleRadians < 0 || frictionAngleRadians >= Math.PI / 2
                    || releaseFraction <= 0 || releaseFraction > 1
                    || maximumEventsPerSweep < 1 || maximumEventsPerSweep > 256)
                throw new IllegalArgumentException("Invalid dry wedge parameters");
        }
        public static Parameters engineeringScenario() {
            return new Parameters(10_000, 2_700, Math.toRadians(35), 9.81, .20, 1);
        }
        public static Parameters highStrengthControl() {
            return new Parameters(1_000_000_000, 2_700, Math.toRadians(35), 9.81, .20, 1);
        }
        public String fingerprint() {
            return NaturalDigests.digest(VERSION, Double.toHexString(cohesionPa),
                    Double.toHexString(densityKgPerM3), Double.toHexString(frictionAngleRadians),
                    Double.toHexString(gravityMetresPerSecondSquared), Double.toHexString(releaseFraction),
                    Integer.toString(maximumEventsPerSweep));
        }
    }

    public record Event(int source, int receiver, double betaRadians, double failurePlaneRadians,
                        double criticalHeightMetres,
                        double releaseDepthMetres, double bedrockSolidCubicMetres,
                        double strippedCoverSolidCubicMetres) {}

    private record Link(int a, int b, double distance) {}

    private final String meshFingerprint;
    private final Parameters parameters;
    private final Map<String, Strength> strengthsByNodeId;
    private final List<Strength> strengths;
    private final Map<String, Double> basalYByNodeId;
    private final boolean finiteBedrockLayer;
    private final ReleasePolicy releasePolicy;
    private final String evidence;
    private final List<Link> links;
    private final String fingerprint;

    public SparseDryBedrockSlopeFailure(SparseLandscapeEvolution.Mesh mesh, Parameters parameters,
                                        String parameterAndClosedExteriorEvidence) {
        this(mesh, parameters, homogeneousStrengths(mesh, parameters), ReleasePolicy.BOUNDED_SCENARIO,
                parameterAndClosedExteriorEvidence);
    }

    public SparseDryBedrockSlopeFailure(SparseLandscapeEvolution.Mesh mesh, Parameters parameters,
                                        Map<String, Strength> strengthsByNodeId,
                                        String parameterAndClosedExteriorEvidence) {
        this(mesh, parameters, strengthsByNodeId, ReleasePolicy.BOUNDED_SCENARIO,
                parameterAndClosedExteriorEvidence);
    }

    /** Nodewise strengths replace the legacy strength fields in parameters; its gravity, fraction and budget remain global. */
    public SparseDryBedrockSlopeFailure(SparseLandscapeEvolution.Mesh mesh, Parameters parameters,
                                        Map<String, Strength> strengthsByNodeId, ReleasePolicy releasePolicy,
                                        String parameterAndClosedExteriorEvidence) {
        this(mesh, parameters, strengthsByNodeId, releasePolicy, null, parameterAndClosedExteriorEvidence, false);
    }

    /** Finite layer bases are absolute elevations bound to the initial mesh. */
    public SparseDryBedrockSlopeFailure(SparseLandscapeEvolution.Mesh mesh, Parameters parameters,
                                        Map<String, Strength> strengthsByNodeId, ReleasePolicy releasePolicy,
                                        Map<String, Double> basalYByNodeId,
                                        String parameterAndClosedExteriorEvidence) {
        this(mesh, parameters, strengthsByNodeId, releasePolicy, Objects.requireNonNull(basalYByNodeId),
                parameterAndClosedExteriorEvidence, true);
    }

    private SparseDryBedrockSlopeFailure(SparseLandscapeEvolution.Mesh mesh, Parameters parameters,
                                        Map<String, Strength> strengthsByNodeId, ReleasePolicy releasePolicy,
                                        Map<String, Double> basalYByNodeId,
                                        String parameterAndClosedExteriorEvidence, boolean finiteBedrockLayer) {
        Objects.requireNonNull(mesh);
        this.parameters = Objects.requireNonNull(parameters);
        this.releasePolicy = Objects.requireNonNull(releasePolicy);
        var canonical = new TreeMap<String, Strength>();
        Objects.requireNonNull(strengthsByNodeId).forEach((id, strength) ->
                canonical.put(Objects.requireNonNull(id), Objects.requireNonNull(strength)));
        var nodeIds = new java.util.TreeSet<String>();
        mesh.nodes().forEach(node -> nodeIds.add(node.id()));
        if (!canonical.keySet().equals(nodeIds))
            throw new IllegalArgumentException("Dry failure strength map must cover exactly the canonical mesh nodes");
        this.strengthsByNodeId = java.util.Collections.unmodifiableMap(canonical);
        strengths = mesh.nodes().stream().map(node -> canonical.get(node.id())).toList();
        this.finiteBedrockLayer = finiteBedrockLayer;
        if (finiteBedrockLayer) {
            var basal = new TreeMap<String, Double>();
            basalYByNodeId.forEach((id, y) -> basal.put(Objects.requireNonNull(id), Objects.requireNonNull(y)));
            if (!basal.keySet().equals(nodeIds))
                throw new IllegalArgumentException("Dry failure basal map must cover exactly the canonical mesh nodes");
            for (var node : mesh.nodes()) {
                double y = basal.get(node.id());
                if (!Double.isFinite(y) || y < mesh.context().world().naturalMinY()
                        || y > node.bedrockYMetres())
                    throw new IllegalArgumentException("Invalid finite dry failure basal elevation at " + node.id());
            }
            this.basalYByNodeId = java.util.Collections.unmodifiableMap(basal);
        } else {
            this.basalYByNodeId = Map.of();
        }
        if (parameterAndClosedExteriorEvidence == null || parameterAndClosedExteriorEvidence.isBlank())
            throw new IllegalArgumentException("Dry wedge failure needs explicit engineering evidence");
        this.evidence = parameterAndClosedExteriorEvidence;
        meshFingerprint = mesh.fingerprint();
        var indices = new HashMap<String, Integer>();
        for (int i = 0; i < mesh.nodes().size(); i++) indices.put(mesh.nodes().get(i).id(), i);
        var result = new ArrayList<Link>();
        for (var edge : mesh.edges())
            result.add(new Link(indices.get(edge.a()), indices.get(edge.b()), edge.distanceMetres()));
        for (var edge : mesh.routingOnlyEdges())
            result.add(new Link(indices.get(edge.a()), indices.get(edge.b()), edge.distanceMetres()));
        result.sort(Comparator.comparingInt(Link::a).thenComparingInt(Link::b));
        links = List.copyOf(result);
        var identity = new ArrayList<String>();
        identity.add(VERSION); identity.add(meshFingerprint); identity.add(evidence);
        identity.add(releasePolicy.name());
        identity.add(Double.toHexString(parameters.gravityMetresPerSecondSquared()));
        identity.add(Double.toHexString(parameters.releaseFraction()));
        identity.add(Integer.toString(parameters.maximumEventsPerSweep()));
        canonical.forEach((id, strength) -> {
            identity.add(id); identity.add(Double.toHexString(strength.cohesionPa()));
            identity.add(Double.toHexString(strength.densityKgPerM3()));
            identity.add(Double.toHexString(strength.frictionAngleRadians()));
        });
        if (finiteBedrockLayer) {
            identity.add("finite-bedrock-layer-v1");
            this.basalYByNodeId.forEach((id, y) -> {
                identity.add(id); identity.add(Double.toHexString(y));
            });
        }
        fingerprint = NaturalDigests.digest(identity.toArray(String[]::new));
    }

    private static Map<String, Strength> homogeneousStrengths(SparseLandscapeEvolution.Mesh mesh, Parameters parameters) {
        Objects.requireNonNull(parameters);
        var result = new TreeMap<String, Strength>();
        var strength = new Strength(parameters.cohesionPa(), parameters.densityKgPerM3(), parameters.frictionAngleRadians());
        Objects.requireNonNull(mesh).nodes().forEach(node -> result.put(node.id(), strength));
        return result;
    }

    public String fingerprint() { return fingerprint; }
    public String parameterEvidence() { return evidence; }
    public Parameters parameters() { return parameters; }
    public Map<String, Strength> strengthsByNodeId() { return strengthsByNodeId; }
    public Map<String, Double> basalYByNodeId() { return basalYByNodeId; }
    public ReleasePolicy releasePolicy() { return releasePolicy; }
    public void requireMesh(SparseLandscapeEvolution.Mesh mesh) {
        if (!meshFingerprint.equals(mesh.fingerprint())) throw new IllegalArgumentException("Foreign dry failure mesh");
    }

    /**
     * Applies at most the declared number of deterministic local releases to a
     * solver trial.  The caller must discard the trial when the surrounding
     * split-step fails.
     */
    List<Event> apply(SparseLandscapeEvolution.Mesh mesh, double[] rock, double[] sediment,
                      Runnable work) {
        requireMesh(mesh);
        if (rock.length != mesh.nodes().size() || sediment.length != mesh.nodes().size())
            throw new IllegalArgumentException("Dry failure stock arrays must cover the mesh");
        var events = new ArrayList<Event>();
        var releasedSources = new java.util.HashSet<Integer>();
        do {
            var candidates = candidates(mesh, rock, sediment, releasedSources, work);
            if (candidates.isEmpty()) break;
            if (events.size() == parameters.maximumEventsPerSweep()) {
                if (releasePolicy == ReleasePolicy.ALL_ELIGIBLE_SOURCES) throw new Exhausted();
                break;
            }
            int previousEvents = events.size();
            for (Candidate candidate : candidates) {
                if (events.size() == parameters.maximumEventsPerSweep()) break;
                // Re-score against all geometry and stock changes caused by earlier
                // releases in this same atomic sweep.
                work.run();
                Candidate current = admissible(mesh, rock, sediment, candidate.linkIndex());
                if (current == null || releasedSources.contains(current.source())) continue;
                var source = mesh.nodes().get(current.source());
                var receiver = mesh.nodes().get(current.receiver());
                // Release amount is an explicit bounded scenario fraction, not a
                // volume implied by the screening equation.
                double requestedDepth = Math.min(current.height() * parameters.releaseFraction(),
                        Math.max(0, rock[current.source()] - basalY(current.source(), mesh)));
                if (!(requestedDepth > 0) || !Double.isFinite(requestedDepth)) continue;
                double capacity = storageDepth(current.height(), sediment[current.source()], source, receiver);
                if (!(capacity > 0)) continue;
                requestedDepth = Math.min(requestedDepth, capacity);
                // Subtraction and porous storage can round across the equality cap.
                // Keep a non-reversing representable lower bound before mutating stock.
                if (!orderedAfter(rock, sediment, current, source, receiver, requestedDepth)) {
                    double low = 0, high = requestedDepth;
                    for (int iteration = 0; iteration < 64; iteration++) {
                        work.run();
                        double middle = low + (high - low) / 2;
                        if (middle == low || middle == high) break;
                        if (orderedAfter(rock, sediment, current, source, receiver, middle)) low = middle;
                        else high = middle;
                    }
                    requestedDepth = low;
                    if (!(requestedDepth > 0))
                        throw new ArithmeticException("Dry failure has no representable non-reversing release");
                }
                double newRock = rock[current.source()] - requestedDepth;
                double maxDepth = rock[current.source()] - newRock;
                if (!representableDebit(rock[current.source()], newRock, requestedDepth))
                    throw new ArithmeticException("Dry failure rock debit is below inventory resolution");
                double bedrock = maxDepth * source.areaSquareMetres();
                if (!(bedrock > 0) || !Double.isFinite(bedrock)) continue;
                double receiverBefore = sediment[current.receiver()];
                double receiverAfterRock = receiverBefore + bedrock;
                double cover = transferableCover(sediment[current.source()], maxDepth, source, receiverAfterRock);
                double newSourceSediment = sediment[current.source()] - cover;
                if (cover > 0 && !representableDebit(sediment[current.source()], newSourceSediment, cover))
                    throw new ArithmeticException("Dry failure cover debit is below inventory resolution");
                if (!representableCredit(receiverBefore, receiverAfterRock, bedrock))
                    throw new ArithmeticException("Dry failure rock deposit is below receiver inventory resolution");
                double receiverSediment = receiverAfterRock + cover;
                if (!(newRock >= basalY(current.source(), mesh)
                        && newSourceSediment >= 0 && Double.isFinite(receiverSediment)
                        && receiverSediment >= receiverAfterRock
                        && (cover == 0 || representableCredit(receiverAfterRock, receiverSediment, cover))))
                    throw new ArithmeticException("Dry wedge release exceeded finite or representable support: source="
                            + source.id() + " receiver=" + receiver.id() + " sourceCover=" + sediment[current.source()]
                            + " cover=" + cover + " sourceAfter=" + newSourceSediment
                            + " receiverBefore=" + receiverBefore + " bedrock=" + bedrock
                            + " receiverAfterRock=" + receiverAfterRock + " receiverAfterCover=" + receiverSediment
                            + " newRock=" + newRock);
                rock[current.source()] = newRock;
                sediment[current.source()] = newSourceSediment;
                sediment[current.receiver()] = receiverSediment;
                releasedSources.add(current.source());
                events.add(new Event(current.source(), current.receiver(), current.beta(),
                        current.failurePlane(), current.critical(), maxDepth, bedrock, cover));
                // Rebuild the entire ranking after every mutation in exhaustive mode.
                if (releasePolicy == ReleasePolicy.ALL_ELIGIBLE_SOURCES) break;
            }
            if (events.size() == previousEvents && releasePolicy == ReleasePolicy.ALL_ELIGIBLE_SOURCES)
                throw new ArithmeticException("Eligible dry failure sources have no representable release");
        } while (releasePolicy == ReleasePolicy.ALL_ELIGIBLE_SOURCES);
        return List.copyOf(events);
    }

    private List<Candidate> candidates(SparseLandscapeEvolution.Mesh mesh, double[] rock, double[] sediment,
                                       java.util.Set<Integer> releasedSources, Runnable work) {
        var candidates = new ArrayList<Candidate>();
        for (int i = 0; i < links.size(); i++) {
            work.run();
            Candidate candidate = admissible(mesh, rock, sediment, i);
            if (candidate != null && !releasedSources.contains(candidate.source())) candidates.add(candidate);
        }
        candidates.sort(Comparator.comparingDouble(Candidate::height).reversed()
                .thenComparingInt(Candidate::linkIndex));
        return candidates;
    }

    private Candidate admissible(SparseLandscapeEvolution.Mesh mesh, double[] rock, double[] sediment, int linkIndex) {
        Link link = links.get(linkIndex);
        var a = mesh.nodes().get(link.a());
        var b = mesh.nodes().get(link.b());
        double sa = rock[link.a()] + sediment[link.a()] / solidArea(a);
        double sb = rock[link.b()] + sediment[link.b()] / solidArea(b);
        int source = sa > sb ? link.a() : link.b();
        int receiver = source == link.a() ? link.b() : link.a();
        double height = source == link.a() ? sa - sb : sb - sa;
        if (!(height > 0) || !(rock[source] > basalY(source, mesh))) return null;
        Strength strength = strengths.get(source);
        double beta = Math.atan2(height, link.distance());
        if (!(beta > strength.frictionAngleRadians())) return null;
        double denominator = 1 - Math.cos(beta - strength.frictionAngleRadians());
        if (!(denominator > 0)) return null;
        double critical = (4 * strength.cohesionPa() / (strength.densityKgPerM3()
                * parameters.gravityMetresPerSecondSquared))
                * Math.sin(beta) * Math.cos(strength.frictionAngleRadians()) / denominator;
        if (!(Double.isFinite(critical) && height >= critical)) return null;
        return new Candidate(linkIndex, source, receiver, beta,
                (beta + strength.frictionAngleRadians()) / 2, critical, height);
    }

    private record Candidate(int linkIndex, int source, int receiver, double beta, double failurePlane,
                             double critical, double height) {}

    private double basalY(int nodeIndex, SparseLandscapeEvolution.Mesh mesh) {
        return finiteBedrockLayer ? basalYByNodeId.get(mesh.nodes().get(nodeIndex).id())
                : mesh.context().world().naturalMinY();
    }

    private static double storageDepth(double height, double sediment, SparseLandscapeEvolution.Node source,
                                       SparseLandscapeEvolution.Node receiver) {
        double sourceSolidArea = solidArea(source), receiverSolidArea = solidArea(receiver);
        double coverDepth = sediment / sourceSolidArea;
        double rockRatio = source.areaSquareMetres() / receiverSolidArea;
        double coverRatio = sourceSolidArea / receiverSolidArea;
        // After-surface gap is H - d*(1 + A_source/As_receiver)
        // - min(S, d*As_source)*(1/As_source + 1/As_receiver).
        // Solve its two linear branches on either side of cover exhaustion.
        double coveredCapacity = height / (2 + rockRatio + coverRatio);
        double capacity = coveredCapacity <= coverDepth ? coveredCapacity
                : (height - coverDepth - sediment / receiverSolidArea) / (1 + rockRatio);
        if (!Double.isFinite(capacity) || !Double.isFinite(rockRatio) || !Double.isFinite(coverRatio)
                || (capacity == 0 && height > 0))
            throw new ArithmeticException("Dry failure storage capacity is not representable");
        return capacity;
    }

    private static boolean orderedAfter(double[] rock, double[] sediment, Candidate candidate,
                                         SparseLandscapeEvolution.Node source,
                                         SparseLandscapeEvolution.Node receiver, double depth) {
        double newRock = rock[candidate.source()] - depth;
        double actualDepth = rock[candidate.source()] - newRock;
        double receiverStock = sediment[candidate.receiver()] + actualDepth * source.areaSquareMetres();
        double cover = transferableCover(sediment[candidate.source()], actualDepth, source, receiverStock);
        receiverStock += cover;
        double sourceSurface = newRock + (sediment[candidate.source()] - cover) / solidArea(source);
        double receiverSurface = rock[candidate.receiver()] + receiverStock / solidArea(receiver);
        if (!Double.isFinite(sourceSurface) || !Double.isFinite(receiverSurface))
            throw new ArithmeticException("Dry failure post-release surface is nonfinite");
        return sourceSurface >= receiverSurface;
    }

    private static double transferableCover(double stock, double depth, SparseLandscapeEvolution.Node source,
                                             double receiverAfterRock) {
        double cover = Math.min(stock, depth * solidArea(source));
        // Retain unresolved veneer at its source instead of debiting it for a zero receiver credit.
        // The stripping-derived storage cap is conservative when this cover remains upslope.
        return Double.isFinite(receiverAfterRock) && receiverAfterRock + cover == receiverAfterRock ? 0 : cover;
    }

    private static double solidArea(SparseLandscapeEvolution.Node node) {
        return node.areaSquareMetres() * (1 - node.porosity());
    }
    private static boolean representableDebit(double before, double after, double requested) {
        double actual = before - after;
        return Double.isFinite(actual) && actual > 0 && closeByRounding(actual, requested, before, after);
    }
    private static boolean representableCredit(double before, double after, double requested) {
        double actual = after - before;
        return Double.isFinite(after) && Double.isFinite(actual) && actual > 0
                && closeByRounding(actual, requested, before, after);
    }
    private static boolean closeByRounding(double actual, double requested, double before, double after) {
        double scale = Math.max(Math.abs(requested), Math.max(Math.abs(before), Math.abs(after)));
        double tolerance = 8 * Math.ulp(scale);
        return Math.abs(actual - requested) <= tolerance;
    }
    private static void finite(double... values) {
        for (double value : values) if (!Double.isFinite(value))
            throw new IllegalArgumentException("Nonfinite dry wedge parameter");
    }
}
