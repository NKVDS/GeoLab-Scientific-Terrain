package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.metre.StagedMetrePatch;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.TreeSet;

/** Shared sparse physical support, independent of accounting slots. Global
 * square-centre triangles supply disjoint barycentric control volumes and
 * matching cotangent faces. A rectangle is only a work envelope, never divide
 * evidence. COMPLETE is not continuous drainage proof, lake-level authority,
 * native block-stock evidence, or landform approval. */
public final class NaturalSparseParentPlan {
    public static final String VERSION = "natural-sparse-parent-v1";
    private NaturalSparseParentPlan() {}

    public record Identity(long seed, String modelId, String recipeSignature, String hostFingerprint, long approvalEpoch) {
        public Identity {
            text(modelId); text(recipeSignature); text(hostFingerprint);
            if (approvalEpoch < 0) throw new IllegalArgumentException("Negative approval epoch");
        }
        public String fingerprint() { return NaturalDigests.digest(VERSION, toString()); }
    }
    public record Window(String id, StagedMetrePatch.Bounds bounds) {
        public Window { text(id); Objects.requireNonNull(bounds); }
    }
    /** One allowance across expansion, evolution and freezing; spacing is
     * independent of the one-metre publication scale. */
    public record Limits(int spacingMetres, int maximumNodes, long maximumWork, int maximumExpansions) {
        public Limits {
            if (spacingMetres < 2 || spacingMetres > 65_536 || maximumNodes < 5 || maximumWork < 1 || maximumExpansions < 0)
                throw new IllegalArgumentException("Invalid sparse parent budget");
        }
    }
    public enum NodeKind { CORNER, CENTRE }
    public record NodeKey(long x, long z, NodeKind kind) implements Comparable<NodeKey> {
        public NodeKey { Objects.requireNonNull(kind); }
        public String id() { return "global/" + kind.name().toLowerCase(java.util.Locale.ROOT) + "/" + x + "/" + z; }
        public double xMetres(int spacing) { return (x + (kind == NodeKind.CENTRE ? .5 : 0)) * spacing; }
        public double zMetres(int spacing) { return (z + (kind == NodeKind.CENTRE ? .5 : 0)) * spacing; }
        @Override public int compareTo(NodeKey other) {
            int c = Long.compare(x, other.x); if (c == 0) c = Long.compare(z, other.z);
            return c == 0 ? kind.compareTo(other.kind) : c;
        }
    }
    /** Missing physical facts are not represented by fabricated zeroes. */
    public record NodeData(double bedrockYMetres, double sedimentBulkThicknessMetres, double porosity,
                           double rainfallMetresPerYear, double runoffFraction, SparseLandscapeEvolution.Parameters parameters) {
        public NodeData {
            finite(bedrockYMetres, sedimentBulkThicknessMetres, porosity, rainfallMetresPerYear, runoffFraction);
            Objects.requireNonNull(parameters);
            if (sedimentBulkThicknessMetres < 0 || rainfallMetresPerYear < 0 || porosity < 0 || porosity >= 1
                    || runoffFraction < 0 || runoffFraction > 1) throw new IllegalArgumentException("Invalid sparse physical input");
        }
        public double surfaceYMetres() { return bedrockYMetres + sedimentBulkThicknessMetres; }
    }
    /** Source owns exterior evidence throughout the entire named history.
     * EXPAND includes a required parent square; UNKNOWN never becomes NO_FLUX.
     * Prescribed ports must actually provide their fixed exterior datum and
     * inventories; an initial favourable slope is not divide certification. */
    public interface Source {
        String fingerprint();
        String hostFingerprint();
        NodeData node(NodeKey key);
        BoundaryWitness boundary(BoundaryQuery query);
    }
    /** Separate constitutive route; legacy Source never silently acquires rock provenance. */
    public interface GeologicalSource extends Source {
        NodeData node(NodeKey key, java.util.function.LongConsumer consumeWork);
        @Override default NodeData node(NodeKey key) { return node(key, ignored -> {}); }
        SparseRockModel.Profile rockProfile(SparseLandscapeEvolution.Node node, int maximumSegments,
                                            java.util.function.LongConsumer consumeWork);
    }
    /** A producer hit its declared structural ownership/work allowance. */
    public static final class SourceAllowanceExhausted extends RuntimeException {
        public SourceAllowanceExhausted(String detail) { super(detail); }
    }
    public record BoundaryQuery(Identity identity, String sourceFingerprint, String planFingerprint,
                                NodeKey inside, NodeKey outside, NodeData insideData, NodeData outsideData, int spacingMetres) {
        public BoundaryQuery {
            Objects.requireNonNull(identity); text(sourceFingerprint); text(planFingerprint);
            Objects.requireNonNull(inside); Objects.requireNonNull(outside); Objects.requireNonNull(insideData); Objects.requireNonNull(outsideData);
            if (inside.kind() != NodeKind.CORNER || outside.kind() != NodeKind.CENTRE || spacingMetres < 2)
                throw new IllegalArgumentException("Invalid global exterior face");
        }
        public String fingerprint() { return NaturalDigests.digest(VERSION, identity.fingerprint(), toString()); }
        public String faceId() {
            String a = inside.id(), b = outside.id();
            return "face/" + (a.compareTo(b) < 0 ? a + "|" + b : b + "|" + a);
        }
    }
    public enum BoundaryKind { CERTIFIED_DIVIDE, SUPPORTED_PORT, EXPAND, UNKNOWN }
    public record BoundaryWitness(BoundaryKind kind, String queryFingerprint, String evidence,
                                  boolean zeroDiffusiveFluxForWholeHistory, double inflowWaterCubicMetresPerSecond,
                                  boolean allowWaterExport, boolean allowSolidExport, double sourceSolidCubicMetres,
                                  double sourceDeliveryCubicMetresPerYear, double exportTransportConcentration) {
        public BoundaryWitness {
            Objects.requireNonNull(kind); text(queryFingerprint); text(evidence);
            finite(inflowWaterCubicMetresPerSecond, sourceSolidCubicMetres, sourceDeliveryCubicMetresPerYear, exportTransportConcentration);
            if (inflowWaterCubicMetresPerSecond < 0 || sourceSolidCubicMetres < 0 || sourceDeliveryCubicMetresPerYear < 0
                    || exportTransportConcentration < 0 || allowSolidExport && !allowWaterExport
                    || (sourceSolidCubicMetres == 0) != (sourceDeliveryCubicMetresPerYear == 0))
                throw new IllegalArgumentException("Invalid certified boundary account");
            if (kind != BoundaryKind.SUPPORTED_PORT && (inflowWaterCubicMetresPerSecond != 0 || allowWaterExport || allowSolidExport
                    || sourceSolidCubicMetres != 0 || sourceDeliveryCubicMetresPerYear != 0 || exportTransportConcentration != 0))
                throw new IllegalArgumentException("Uncertified/divide boundary cannot supply or export stock");
            if (kind == BoundaryKind.CERTIFIED_DIVIDE && !zeroDiffusiveFluxForWholeHistory)
                throw new IllegalArgumentException("Divide lacks whole-history zero-flux evidence");
        }
        public static BoundaryWitness unknown(BoundaryQuery query, String reason) { return empty(BoundaryKind.UNKNOWN, query, reason, false); }
        public static BoundaryWitness expand(BoundaryQuery query, String reason) { return empty(BoundaryKind.EXPAND, query, reason, false); }
        public static BoundaryWitness divide(BoundaryQuery query, String evidence) { return empty(BoundaryKind.CERTIFIED_DIVIDE, query, evidence, true); }
        private static BoundaryWitness empty(BoundaryKind kind, BoundaryQuery query, String evidence, boolean diffusion) {
            return new BoundaryWitness(kind, query.fingerprint(), evidence, diffusion, 0, false, false, 0, 0, 0);
        }
    }
    public enum Status { COMPLETE, UNKNOWN }
    public enum UnknownReason { NONE, BOUNDARY_UNKNOWN, WORK_EXHAUSTED, EXPANSION_EXHAUSTED, INVALID_SOURCE, EVOLUTION_INCOMPLETE, RECONSTRUCTION_INVALID }

    /** UNKNOWN retains diagnostics but never offers a partial-history field. */
    public static final class Result {
        private final Status status;
        private final UnknownReason reason;
        private final String detail, fingerprint;
        private final Identity identity;
        private final String sourceFingerprint;
        private final long workConsumed;
        private final int expansions, spacing;
        private final Domain domain;
        private final SparseLandscapeEvolution.Mesh mesh;
        private final SparseLandscapeEvolution.Plan plan;
        private final List<SparseHistoryReconstruction.Triangle> triangles;
        private final Map<String, BoundaryWitness> boundaryWitnesses;
        private final SparseLandscapeEvolution.Result evolution;
        private final SparseHistoryReconstruction.Frozen reconstruction;
        private Result(Status status, UnknownReason reason, String detail, Identity identity, long work, int expansions,
                       int spacing, Domain domain, MeshData data, SparseLandscapeEvolution.Plan plan,
                       SparseLandscapeEvolution.Result evolution, SparseHistoryReconstruction.Frozen reconstruction) {
            this.status = status; this.reason = reason; this.detail = detail;
            this.identity = identity; sourceFingerprint = data == null ? "" : data.sourceFingerprint();
            workConsumed = work; this.expansions = expansions; this.spacing = spacing; this.domain = domain;
            mesh = data == null ? null : data.mesh(); this.plan = plan;
            triangles = data == null ? List.of() : data.triangles();
            boundaryWitnesses = data == null ? Map.of() : data.witnesses();
            this.evolution = evolution; this.reconstruction = reconstruction;
            fingerprint = NaturalDigests.digest(VERSION, identity.fingerprint(), status.name(), reason.name(), domain.toString(),
                    mesh == null ? "" : mesh.fingerprint(), plan.fingerprint(), evolution == null ? "" : evolution.fingerprint(),
                    reconstruction == null ? "" : reconstruction.fingerprint(), Long.toString(workConsumed), Integer.toString(expansions));
        }
        public Status status() { return status; }
        public UnknownReason reason() { return reason; }
        public String detail() { return detail; }
        public String fingerprint() { return fingerprint; }
        public Identity identity() { return identity; }
        public String sourceFingerprint() { return sourceFingerprint; }
        public long workConsumed() { return workConsumed; }
        public int expansions() { return expansions; }
        public SparseLandscapeEvolution.Mesh mesh() { return mesh; }
        public SparseLandscapeEvolution.Plan plan() { return plan; }
        public List<SparseHistoryReconstruction.Triangle> triangles() { return triangles; }
        public Map<String, BoundaryWitness> boundaryWitnesses() { return boundaryWitnesses; }
        public SparseLandscapeEvolution.Result evolution() { return evolution; }
        public SparseHistoryReconstruction.Frozen reconstruction() { return reconstruction; }
        public WindowView sample(Window window) { requireComplete(); return new WindowView(this, window); }
        public void requireComplete() {
            if (status != Status.COMPLETE) throw new IllegalStateException("UNKNOWN physical parent: " + reason + ": " + detail);
        }
        public SparseHistoryReconstruction.Column column(double x, double z) {
            requireComplete(); return reconstruction.finalField().sample(x, z);
        }
        public SparseHistoryReconstruction.Column initialColumn(double x, double z) {
            requireComplete(); return reconstruction.initial().sample(x, z);
        }
    }
    /** Observation only; never invents a water surface or independent history. */
    public static final class WindowView {
        private final Result parent;
        private final Window window;
        private WindowView(Result parent, Window window) {
            this.parent = parent; this.window = Objects.requireNonNull(window);
            var b = window.bounds();
            if (b.minX() < parent.domain.minX() * parent.spacing || b.minZ() < parent.domain.minZ() * parent.spacing
                    || (long) b.minX() + b.width() - 1 > parent.domain.maxX() * parent.spacing
                    || (long) b.minZ() + b.depth() - 1 > parent.domain.maxZ() * parent.spacing)
                throw new IllegalArgumentException("Observation window outside certified physical parent");
        }
        public Window window() { return window; }
        public String parentFingerprint() { return parent.fingerprint(); }
        public SparseHistoryReconstruction.Column at(int x, int z) { check(x, z); return parent.column(x, z); }
        public SparseHistoryReconstruction.Column beforeAt(int x, int z) { check(x, z); return parent.initialColumn(x, z); }
        private void check(int x, int z) {
            var b = window.bounds();
            if ((long) x < b.minX() || (long) z < b.minZ() || (long) x >= (long) b.minX() + b.width() || (long) z >= (long) b.minZ() + b.depth())
                throw new IllegalArgumentException("Coordinate outside observation window");
        }
    }
    private record Domain(long minX, long minZ, long maxX, long maxZ) {
        long width() { return Math.subtractExact(maxX, minX); }
        long depth() { return Math.subtractExact(maxZ, minZ); }
        long nodes() { return Math.addExact(Math.multiplyExact(width() + 1, depth() + 1), Math.multiplyExact(width(), depth())); }
        boolean containsSquare(long x, long z) { return x >= minX && z >= minZ && x < maxX && z < maxZ; }
        Domain include(NodeKey centre) {
            return new Domain(Math.min(minX, centre.x()), Math.min(minZ, centre.z()), Math.max(maxX, Math.addExact(centre.x(), 1)), Math.max(maxZ, Math.addExact(centre.z(), 1)));
        }
    }
    private record MeshData(SparseLandscapeEvolution.Mesh mesh, List<SparseHistoryReconstruction.Triangle> triangles,
                            Map<String, BoundaryWitness> witnesses, Domain requestedExpansion, List<String> unknown,
                            String sourceFingerprint) {}
    private static final class Work {
        final long limit; long used;
        Work(long limit) { this.limit = limit; }
        void consume(long count) { if (count < 0 || count > limit - used) throw new BudgetHalt(); used += count; }
    }
    private static final class BudgetHalt extends RuntimeException { private static final long serialVersionUID = 1L; }

    public static Result compile(Identity identity, List<Window> windows, Source source, SparseLandscapeEvolution.Plan plan, Limits limits) {
        return compile(identity, windows, source, plan, limits, 0);
    }
    public static Result compileGeological(Identity identity, List<Window> windows, GeologicalSource source,
                                           SparseLandscapeEvolution.Plan plan, Limits limits, int maximumSegments) {
        if (maximumSegments < 1) throw new IllegalArgumentException("Missing geological segment allowance");
        return compile(identity, windows, source, plan, limits, maximumSegments);
    }
    public static Result compileGeologicalPrimalRouting(Identity identity, List<Window> windows, GeologicalSource source,
                                           SparseLandscapeEvolution.Plan plan, Limits limits, int maximumSegments) {
        if (maximumSegments < 1) throw new IllegalArgumentException("Missing geological segment allowance");
        return compile(identity, windows, source, plan, limits, maximumSegments, true);
    }
    private static Result compile(Identity identity, List<Window> windows, Source source,
                                   SparseLandscapeEvolution.Plan plan, Limits limits, int maximumSegments) {
        return compile(identity, windows, source, plan, limits, maximumSegments, false);
    }
    private static Result compile(Identity identity, List<Window> windows, Source source,
                                   SparseLandscapeEvolution.Plan plan, Limits limits, int maximumSegments, boolean primalRouting) {
        Objects.requireNonNull(identity); Objects.requireNonNull(source); Objects.requireNonNull(plan); Objects.requireNonNull(limits);
        text(source.fingerprint()); text(source.hostFingerprint());
        if (!identity.hostFingerprint().equals(source.hostFingerprint())) throw new IllegalArgumentException("Source differs from the recipe's frozen host");
        Domain domain = initialDomain(windows, limits.spacingMetres());
        var work = new Work(limits.maximumWork()); var cache = new TreeMap<NodeKey, NodeData>();
        MeshData data = null; int expansions = 0;
        try {
            while (true) {
                if (domain.nodes() > limits.maximumNodes() || domain.nodes() > plan.limits().maximumNodes())
                    return failed(identity, plan, limits, domain, data, work, expansions, UnknownReason.WORK_EXHAUSTED, "Sparse support exceeded its fixed node bound");
                if (primalRouting) {
                    work.consume(1); long nx = domain.maxX() - domain.minX(), nz = domain.maxZ() - domain.minZ();
                    long edges = Math.addExact(Math.multiplyExact(6, Math.multiplyExact(nx, nz)), Math.addExact(nx, nz));
                    if (edges > plan.limits().maximumEdges())
                        return failed(identity, plan, limits, domain, data, work, expansions, UnknownReason.WORK_EXHAUSTED, "Primal routing exceeds combined edge admission before source/mesh allocation");
                }
                data = build(identity, source, plan, limits.spacingMetres(), domain, cache, work, primalRouting);
                if (!data.requestedExpansion().equals(domain)) {
                    if (expansions == limits.maximumExpansions())
                        return failed(identity, plan, limits, domain, data, work, expansions, UnknownReason.EXPANSION_EXHAUSTED, "Unclosed upstream/support requests exceed the fixed expansion allowance");
                    domain = data.requestedExpansion(); expansions++; continue;
                }
                if (!data.unknown().isEmpty()) return failed(identity, plan, limits, domain, data, work, expansions, UnknownReason.BOUNDARY_UNKNOWN, String.join("; ", data.unknown()));
                break;
            }
            // Keep legacy accounting/plan identities intact. The distinct
            // geological route meters actual preparation after evolution;
            // budget exhaustion never exposes a partially reconstructed field.
            long t = data.triangles().size();
            long freezeWork = maximumSegments > 0 ? 0 : Math.addExact(Math.multiplyExact(t, t - 1) / 2,
                    Math.addExact(Math.multiplyExact(t, 32), Math.multiplyExact(domain.nodes(), 16)));
            SparseRockModel rock = null;
            if (maximumSegments > 0) {
                var profiles = new ArrayList<SparseRockModel.Profile>(); int segments = 0;
                for (var node : data.mesh().nodes()) {
                    com.geolab.worldgen.performance.PlanningCancellation.checkpoint();
                    if (segments == maximumSegments || work.limit - work.used <= freezeWork) throw new BudgetHalt();
                    work.consume(1);
                    int allowance = (int) Math.min(maximumSegments - segments, work.limit - work.used - freezeWork);
                    if (allowance < 1) throw new BudgetHalt();
                    var profile = ((GeologicalSource) source).rockProfile(node, allowance, count -> {
                        if (count < 0 || count > work.limit - work.used - freezeWork) throw new BudgetHalt();
                        work.consume(count);
                    });
                    if (profile == null || !profile.nodeId().equals(node.id()))
                        throw new IllegalArgumentException("Missing/foreign sourced geological node profile");
                    if (profile.segments().size() > allowance) throw new BudgetHalt();
                    segments = Math.addExact(segments, profile.segments().size()); work.consume(profile.segments().size());
                    profiles.add(profile);
                }
                work.consume(Math.addExact(segments, profiles.size()));
                rock = new SparseRockModel(data.mesh(), identity.hostFingerprint(), profiles, maximumSegments);
            }
            if (freezeWork >= work.limit - work.used) throw new BudgetHalt();
            long available = Math.min(plan.limits().maximumWork(), work.limit - work.used - freezeWork);
            var l = plan.limits();
            var executedPlan = new SparseLandscapeEvolution.Plan(plan.epochs(), new SparseLandscapeEvolution.Limits(l.maximumNodes(),
                    l.maximumEdges(), l.maximumSteps(), available, l.maximumStepYears(), l.minimumStepYears(), l.cflFraction(), l.relativeBalanceTolerance()));
            var evolution = rock == null ? SparseLandscapeEvolution.evolve(data.mesh(), executedPlan)
                    : SparseLandscapeEvolution.evolveGeological(data.mesh(), executedPlan, rock);
            work.consume(evolution.workConsumed());
            if (evolution.status() != SparseLandscapeEvolution.Status.COMPLETE)
                return new Result(Status.UNKNOWN, UnknownReason.EVOLUTION_INCOMPLETE, evolution.unknownReason() + ": " + evolution.detail(),
                        identity, work.used, expansions, limits.spacingMetres(), domain, data, executedPlan, evolution, null);
            work.consume(freezeWork);
            try {
                var reconstructed = maximumSegments > 0
                        ? SparseHistoryReconstruction.freezeBudgeted(data.mesh(), executedPlan, evolution, data.triangles(), work::consume)
                        : SparseHistoryReconstruction.freeze(data.mesh(), executedPlan, evolution, data.triangles());
                return new Result(Status.COMPLETE, UnknownReason.NONE, "One certified finite sparse support executed; no continuous drainage, lake or native publication authority",
                        identity, work.used, expansions, limits.spacingMetres(), domain, data, executedPlan, evolution, reconstructed);
            } catch (IllegalArgumentException | IllegalStateException invalid) {
                return new Result(Status.UNKNOWN, UnknownReason.RECONSTRUCTION_INVALID, invalid.getMessage(), identity, work.used,
                        expansions, limits.spacingMetres(), domain, data, executedPlan, evolution, null);
            }
        } catch (BudgetHalt | SourceAllowanceExhausted exhausted) {
            return failed(identity, plan, limits, domain, data, work, expansions, UnknownReason.WORK_EXHAUSTED, "Fixed source/face/evolution/reconstruction budget exhausted; expansion did not reset it");
        } catch (IllegalArgumentException | IllegalStateException invalid) {
            return failed(identity, plan, limits, domain, data, work, expansions, UnknownReason.INVALID_SOURCE, invalid.getMessage());
        }
    }
    private static Result failed(Identity identity, SparseLandscapeEvolution.Plan plan, Limits limits, Domain domain,
                                 MeshData data, Work work, int expansions, UnknownReason reason, String detail) {
        return new Result(Status.UNKNOWN, reason, detail, identity, work.used, expansions, limits.spacingMetres(), domain, data, plan, null, null);
    }
    private static MeshData build(Identity identity, Source source, SparseLandscapeEvolution.Plan plan, int spacing,
                                  Domain domain, Map<NodeKey, NodeData> cache, Work work, boolean primalRouting) {
        var areas = new TreeMap<NodeKey, Double>(); var triangles = new ArrayList<SparseHistoryReconstruction.Triangle>();
        var edges = new ArrayList<SparseLandscapeEvolution.Edge>();
        var routing = primalRouting ? new TreeMap<String, SparseLandscapeEvolution.RoutingEdge>() : null;
        double areaShare = (double) spacing * spacing / 12, distance = spacing / Math.sqrt(2);
        for (long z = domain.minZ(); z < domain.maxZ(); z++) for (long x = domain.minX(); x < domain.maxX(); x++) {
            NodeKey[] keys = square(x, z);
            for (int side = 0; side < 4; side++) {
                work.consume(1); NodeKey a = keys[side], b = keys[(side + 1) % 4], c = keys[4];
                triangles.add(new SparseHistoryReconstruction.Triangle(triangleId(x, z, side), a.id(), b.id(), c.id()));
                areas.merge(a, areaShare, Double::sum); areas.merge(b, areaShare, Double::sum); areas.merge(c, areaShare, Double::sum);
                // Opposite cotangents are both one, so the interior W/L is one.
                edges.add(new SparseLandscapeEvolution.Edge("internal/" + a.id() + "|" + c.id(), a.id(), c.id(), distance, distance));
                if (primalRouting) {
                    work.consume(1); String left = a.id().compareTo(b.id()) < 0 ? a.id() : b.id();
                    String right = left.equals(a.id()) ? b.id() : a.id(); String id = "primal/" + left + "|" + right;
                    routing.putIfAbsent(id, new SparseLandscapeEvolution.RoutingEdge(id, left, right, spacing));
                }
            }
        }
        var nodes = new ArrayList<SparseLandscapeEvolution.Node>(); var boundary = new TreeSet<String>();
        var ports = new ArrayList<SparseLandscapeEvolution.BoundaryPort>();
        var witnesses = new TreeMap<String, BoundaryWitness>(); var unknown = new ArrayList<String>(); Domain requested = domain;
        String contract = NaturalDigests.digest(VERSION, identity.fingerprint(), source.fingerprint(), plan.fingerprint(), "canonical-exterior-history");
        for (var entry : areas.entrySet()) {
            work.consume(1); NodeKey key = entry.getKey(); NodeData physical = read(source, key, cache, work);
            var node = new SparseLandscapeEvolution.Node(key.id(), key.xMetres(spacing), key.zMetres(spacing), entry.getValue(),
                    physical.bedrockYMetres(), physical.sedimentBulkThicknessMetres(), physical.porosity(), physical.rainfallMetresPerYear(), physical.runoffFraction(), physical.parameters());
            nodes.add(node);
            if (key.kind() != NodeKind.CORNER || key.x() > domain.minX() && key.x() < domain.maxX() && key.z() > domain.minZ() && key.z() < domain.maxZ()) continue;
            boundary.add(key.id());
            for (long z = key.z() - 1; z <= key.z(); z++) for (long x = key.x() - 1; x <= key.x(); x++) {
                if (domain.containsSquare(x, z)) continue;
                work.consume(1); var outside = new NodeKey(x, z, NodeKind.CENTRE); var external = read(source, outside, cache, work);
                var query = new BoundaryQuery(identity, source.fingerprint(), plan.fingerprint(), key, outside, physical, external, spacing);
                work.consume(1); BoundaryWitness witness = source.boundary(query);
                if (witness == null) throw new IllegalStateException("Missing producer for exterior history: " + query.faceId());
                if (!witness.queryFingerprint().equals(query.fingerprint())) throw new IllegalArgumentException("Stale/mismatched boundary history receipt: " + query.faceId());
                witnesses.put(query.faceId(), witness);
                if (witness.kind() == BoundaryKind.EXPAND) requested = requested.include(outside);
                if (witness.kind() == BoundaryKind.UNKNOWN) unknown.add(query.faceId() + ": " + witness.evidence());
                boolean supported = witness.kind() == BoundaryKind.CERTIFIED_DIVIDE || witness.kind() == BoundaryKind.SUPPORTED_PORT;
                if (supported && !witness.zeroDiffusiveFluxForWholeHistory()
                        && plan.epochs().stream().anyMatch(epoch -> epoch.processes().contains(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION)))
                    unknown.add(query.faceId() + ": exterior hillslope exchange lacks whole-history closure");
                var mode = witness.kind() == BoundaryKind.CERTIFIED_DIVIDE ? SparseLandscapeEvolution.BoundaryMode.NO_FLUX
                        : supported ? SparseLandscapeEvolution.BoundaryMode.SUPPORTED : SparseLandscapeEvolution.BoundaryMode.UNKNOWN;
                ports.add(new SparseLandscapeEvolution.BoundaryPort(query.faceId(), contract, witness.evidence(), node.endpoint(),
                        new SparseLandscapeEvolution.Endpoint(outside.id(), outside.xMetres(spacing), outside.zMetres(spacing)), mode,
                        external.surfaceYMetres(), witness.inflowWaterCubicMetresPerSecond(), witness.allowWaterExport(), witness.allowSolidExport(),
                        witness.sourceSolidCubicMetres(), witness.sourceDeliveryCubicMetresPerYear(), witness.exportTransportConcentration()));
            }
        }
        String parent = "sparse-parent/" + NaturalDigests.digest(identity.fingerprint(), source.fingerprint(), domain.toString(), Integer.toString(spacing));
        var context = new SparseLandscapeEvolution.Context(parent, identity.hostFingerprint(), plan.fingerprint(), contract, TallWorldSpec.scientificBareRock());
        boolean complete = unknown.isEmpty() && requested.equals(domain);
        String exterior = complete ? NaturalDigests.digest(VERSION, contract, witnesses.toString()) : "";
        var mesh = primalRouting
                ? new SparseLandscapeEvolution.Mesh(context, nodes, edges, boundary, ports,
                    "Global square-centre barycentric triangles; disjoint area shares; no slot-conditioned nodes", complete, exterior, List.copyOf(routing.values()))
                : new SparseLandscapeEvolution.Mesh(context, nodes, edges, boundary, ports,
                    "Global square-centre barycentric triangles; disjoint area shares; no slot-conditioned nodes", complete, exterior);
        return new MeshData(mesh, List.copyOf(triangles), Collections.unmodifiableMap(witnesses), requested, List.copyOf(unknown), source.fingerprint());
    }
    private static NodeData read(Source source, NodeKey key, Map<NodeKey, NodeData> cache, Work work) {
        var existing = cache.get(key); if (existing != null) return existing;
        work.consume(1);
        var value = source instanceof GeologicalSource geological ? geological.node(key, work::consume) : source.node(key);
        if (value == null) throw new IllegalStateException("Missing producer for global physical node " + key.id());
        cache.put(key, value); return value;
    }
    private static Domain initialDomain(List<Window> windows, int spacing) {
        if (windows == null || windows.isEmpty()) throw new IllegalArgumentException("No observation windows");
        var ids = new TreeSet<String>(); long minX = Long.MAX_VALUE, minZ = Long.MAX_VALUE, maxX = Long.MIN_VALUE, maxZ = Long.MIN_VALUE;
        for (Window window : windows) {
            if (!ids.add(window.id())) throw new IllegalArgumentException("Duplicate observation identity");
            var b = window.bounds(); minX = Math.min(minX, b.minX()); minZ = Math.min(minZ, b.minZ());
            maxX = Math.max(maxX, (long) b.minX() + b.width() - 1); maxZ = Math.max(maxZ, (long) b.minZ() + b.depth() - 1);
        }
        return new Domain(Math.floorDiv(minX, spacing) - 1, Math.floorDiv(minZ, spacing) - 1, Math.floorDiv(maxX, spacing) + 2, Math.floorDiv(maxZ, spacing) + 2);
    }
    private static NodeKey[] square(long x, long z) {
        return new NodeKey[] {new NodeKey(x, z, NodeKind.CORNER), new NodeKey(x + 1, z, NodeKind.CORNER),
                new NodeKey(x + 1, z + 1, NodeKind.CORNER), new NodeKey(x, z + 1, NodeKind.CORNER), new NodeKey(x, z, NodeKind.CENTRE)};
    }
    private static String triangleId(long x, long z, int side) { return "triangle/" + x + "/" + z + "/" + side; }

    /** The host is known; exterior stock/history is not. Coefficients and
     * runoff are explicit caller recipe inputs, not fabricated missing facts. */
    public static Source naturalSource(NaturalTerrainField field, int spacing, SparseLandscapeEvolution.Parameters parameters, double runoffFraction) {
        Objects.requireNonNull(field); Objects.requireNonNull(parameters);
        if (spacing < 2 || !Double.isFinite(runoffFraction) || runoffFraction < 0 || runoffFraction > 1)
            throw new IllegalArgumentException("Invalid natural sparse source recipe");
        return new Source() {
            private final String signature = NaturalDigests.digest(VERSION, field.fingerprint(), Integer.toString(spacing),
                    parameters.toString(), Double.toHexString(runoffFraction), "bare-rock; unknown-exterior");
            @Override public String fingerprint() { return signature; }
            @Override public String hostFingerprint() { return field.fingerprint(); }
            @Override public NodeData node(NodeKey key) {
                double x = key.xMetres(spacing), z = key.zMetres(spacing); var control = field.at(x, z);
                return new NodeData(field.height(x, z), 0, 0, control.precipitationMetresPerSecond() * SparseLandscapeEvolution.SECONDS_PER_YEAR, runoffFraction, parameters);
            }
            @Override public BoundaryWitness boundary(BoundaryQuery query) {
                if (query.spacingMetres() != spacing) throw new IllegalArgumentException("Global source spacing mismatch");
                return BoundaryWitness.unknown(query, "Host samples do not certify divides, complete upstream inputs or exterior material/history closure");
            }
        };
    }
    private static void text(String value) { if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing stable sparse parent identity/evidence"); }
    private static void finite(double... values) { for (double value : values) if (!Double.isFinite(value)) throw new IllegalArgumentException("Nonfinite sparse parent input"); }
}
