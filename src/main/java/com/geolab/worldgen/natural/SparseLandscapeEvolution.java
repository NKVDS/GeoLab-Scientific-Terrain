package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Executed finite-volume history on a supplied connected irregular mesh. All
 * coordinates, elevations, face widths and distances are metres; mesh spacing
 * is independent of the one-block/one-metre publication scale. Control-volume
 * disjointness and complete exterior support are caller evidence, not inferred
 * from an observer rectangle. This solver grants no world/family approval.
 *
 * <p>Soil diffusion has bulk flux D W (z_i-z_j)/L [m3/year], converted to
 * solid volume with the donor's (1-porosity). Only existing sediment diffuses.
 * Streams use E=K sqrt(Q) S [m/year], Q in m3/second, S dimensionless. K has
 * units (m/year)/(m3/second)^0.5. This is a calibrated stream-power proxy, not a
 * glacier, relict, sediment-tools or complete hydraulic model. Capacity is
 * C Q S [solid m3/second], with dimensionless C (solid/water volume ratio).
 * Available mobile solid exceeding this capacity settles locally. Bedrock cuts
 * and sediment entrainment fund that stock; there is no unlimited supply.
 *
 * <p>First-order operator splitting recomputes steepest strictly descending
 * routing after diffusion and again after incision; settlement is observed by
 * the next step. Sinks retain accounted runoff, without an invented drain,
 * lake level or subsequent release of water lacking a hydraulic model. There
 * is no uplift, infiltration return flow or exterior extrapolation. Cover-limited
 * regolith production requires an explicitly bound constitutive model and process.
 * CFL-limited trial steps and visit limits are deterministic, not wall-clock
 * limits. An incomplete run is UNKNOWN, never proven infeasible.
 */
public final class SparseLandscapeEvolution {
    public static final String VERSION = "sparse-landscape-evolution-v1";
    public static final String PRIMAL_ROUTING = "primal-triangle-edge-stream-routing-v1";
    public static final double SECONDS_PER_YEAR = 365.25 * 24 * 60 * 60;
    private SparseLandscapeEvolution() {}

    public record Context(String parentId, String hostFingerprint, String stageId,
                          String boundaryContractId, TallWorldSpec world) {
        public Context {
            text(parentId); text(hostFingerprint); text(stageId); text(boundaryContractId);
            if (!TallWorldSpec.scientificBareRock().equals(world))
                throw new IllegalArgumentException("Sparse history requires the fixed scientific tall envelope");
        }
        public String fingerprint() { return NaturalDigests.digest(VERSION, toString()); }
    }

    public record Parameters(double diffusivitySquareMetresPerYear,
                             double streamErodibility, double transportConcentration,
                             double minimumChannelDischargeCubicMetresPerSecond) {
        public Parameters {
            nonnegative(diffusivitySquareMetresPerYear, streamErodibility,
                    transportConcentration, minimumChannelDischargeCubicMetresPerSecond);
        }
    }

    public record Node(String id, double xMetres, double zMetres, double areaSquareMetres,
                       double bedrockYMetres, double sedimentBulkThicknessMetres,
                       double porosity, double rainfallMetresPerYear, double runoffFraction,
                       Parameters parameters) {
        public Node {
            text(id); Objects.requireNonNull(parameters);
            finite(xMetres, zMetres, areaSquareMetres, bedrockYMetres, porosity, runoffFraction);
            nonnegative(sedimentBulkThicknessMetres, rainfallMetresPerYear);
            if (areaSquareMetres <= 0 || porosity < 0 || porosity >= 1
                    || runoffFraction < 0 || runoffFraction > 1)
                throw new IllegalArgumentException("Invalid sparse control volume");
            finite(bedrockYMetres + sedimentBulkThicknessMetres,
                    areaSquareMetres * sedimentBulkThicknessMetres * (1 - porosity),
                    areaSquareMetres * rainfallMetresPerYear);
            if (areaSquareMetres * (1 - porosity) == 0)
                throw new IllegalArgumentException("Control-volume solid area is below floating-point resolution");
        }
        public double surfaceYMetres() { return bedrockYMetres + sedimentBulkThicknessMetres; }
        public double sedimentSolidCubicMetres() {
            return areaSquareMetres * sedimentBulkThicknessMetres * (1 - porosity);
        }
        public Endpoint endpoint() { return new Endpoint(id, xMetres, zMetres); }
    }

    /** An undirected internal face. Distance must equal endpoint separation. */
    public record Edge(String id, String a, String b, double distanceMetres, double faceWidthMetres) {
        public Edge {
            text(id); text(a); text(b); finite(distanceMetres, faceWidthMetres);
            if (a.equals(b) || distanceMetres <= 0 || faceWidthMetres <= 0)
                throw new IllegalArgumentException("Invalid sparse face");
            if (a.compareTo(b) > 0) { String swap = a; a = b; b = swap; }
        }
    }

    /** A geometric descent opportunity, not a diffusive finite-volume face. */
    public record RoutingEdge(String id, String a, String b, double distanceMetres) {
        public RoutingEdge {
            text(id); text(a); text(b); finite(distanceMetres);
            if (a.equals(b) || distanceMetres <= 0) throw new IllegalArgumentException("Invalid routing edge");
            if (a.compareTo(b) > 0) { String swap = a; a = b; b = swap; }
        }
    }

    public record Endpoint(String nodeId, double xMetres, double zMetres) {
        public Endpoint { text(nodeId); finite(xMetres, zMetres); }
    }

    public enum BoundaryMode { SUPPORTED, NO_FLUX, UNKNOWN }

    /**
     * A canonical exterior face, not an automatic outlet. externalSurfaceY is
     * a supported frozen downstream datum; only a real downhill face can export.
     * Inflow is independently prescribed, not calculated from an invented area.
     * sourceSolid is one consumable inventory for the entire history, not per
     * epoch. Its delivery rate is solid m3/year. NO_FLUX/UNKNOWN permit no supply.
     */
    public record BoundaryPort(String id, String canonicalContractId, String supportEvidence,
                               Endpoint inside, Endpoint outside, BoundaryMode mode,
                               double externalSurfaceYMetres,
                               double inflowWaterCubicMetresPerSecond,
                               boolean allowWaterExport, boolean allowSolidExport,
                               double sourceSolidCubicMetres, double sourceDeliveryCubicMetresPerYear,
                               double exportTransportConcentration) {
        public BoundaryPort {
            text(id); text(canonicalContractId); Objects.requireNonNull(inside);
            Objects.requireNonNull(outside); Objects.requireNonNull(mode);
            finite(externalSurfaceYMetres);
            nonnegative(inflowWaterCubicMetresPerSecond, sourceSolidCubicMetres,
                    sourceDeliveryCubicMetresPerYear, exportTransportConcentration);
            finite(distance(inside, outside));
            if (inside.nodeId().equals(outside.nodeId()) || distance(inside, outside) <= 0)
                throw new IllegalArgumentException("Boundary endpoints are not distinct");
            if (mode == BoundaryMode.SUPPORTED) text(supportEvidence);
            else if (inflowWaterCubicMetresPerSecond != 0 || allowWaterExport || allowSolidExport
                    || sourceSolidCubicMetres != 0 || sourceDeliveryCubicMetresPerYear != 0
                    || exportTransportConcentration != 0)
                throw new IllegalArgumentException("Unclosed/no-flux port cannot supply/export inventories");
            if (allowSolidExport && !allowWaterExport)
                throw new IllegalArgumentException("Solid export requires a supported water export face");
            if ((sourceSolidCubicMetres == 0) != (sourceDeliveryCubicMetresPerYear == 0))
                throw new IllegalArgumentException("Boundary source requires inventory and delivery rate");
            supportEvidence = supportEvidence == null ? "" : supportEvidence;
        }
        public static BoundaryPort noFlux(String id, String contract, Endpoint inside, Endpoint outside) {
            return new BoundaryPort(id, contract, "", inside, outside, BoundaryMode.NO_FLUX,
                    0, 0, false, false, 0, 0, 0);
        }
    }

    /** No callbacks or mutable maps survive freezing; ordering is canonical. */
    public record Mesh(Context context, List<Node> nodes, List<Edge> edges,
                       Set<String> boundaryNodeIds, List<BoundaryPort> ports,
                       String disjointAreaEvidence, boolean completeExteriorSupport,
                       String completeBoundaryEvidence, List<RoutingEdge> routingOnlyEdges) {
        public Mesh(Context context, List<Node> nodes, List<Edge> edges, Set<String> boundaryNodeIds,
                    List<BoundaryPort> ports, String areaEvidence, boolean complete, String boundaryEvidence) {
            this(context, nodes, edges, boundaryNodeIds, ports, areaEvidence, complete, boundaryEvidence, List.of());
        }
        public Mesh {
            Objects.requireNonNull(context); text(disjointAreaEvidence);
            nodes = sortedUnique(nodes, Node::id);
            edges = sortedUnique(edges, Edge::id);
            routingOnlyEdges = sortedUnique(routingOnlyEdges, RoutingEdge::id);
            ports = sortedUnique(ports, BoundaryPort::id);
            boundaryNodeIds = Collections.unmodifiableSet(new TreeSet<>(boundaryNodeIds));
            completeBoundaryEvidence = completeBoundaryEvidence == null ? "" : completeBoundaryEvidence;
            if (completeExteriorSupport) text(completeBoundaryEvidence);
            if (nodes.isEmpty()) throw new IllegalArgumentException("Empty physical support");
            var byId = new TreeMap<String, Node>();
            var positions = new HashSet<String>(); double initialStock = 0;
            for (Node n : nodes) {
                byId.put(n.id(), n); requireEnvelope(context, n.bedrockYMetres(), n.surfaceYMetres());
                if (!positions.add((n.xMetres() == 0 ? 0 : n.xMetres()) + "/" + (n.zMetres() == 0 ? 0 : n.zMetres())))
                    throw new IllegalArgumentException("Duplicate control-volume centre");
                initialStock += n.sedimentSolidCubicMetres();
            }
            finite(initialStock);
            if (!byId.keySet().containsAll(boundaryNodeIds))
                throw new IllegalArgumentException("Unknown boundary node");
            var neighbours = new HashMap<String, List<String>>();
            byId.keySet().forEach(id -> neighbours.put(id, new ArrayList<>()));
            var pairs = new HashSet<List<String>>();
            for (Edge e : edges) {
                Node a = byId.get(e.a()), b = byId.get(e.b());
                if (a == null || b == null || !pairs.add(List.of(e.a(), e.b())))
                    throw new IllegalArgumentException("Unknown/repeated internal face");
                double actual = distance(a.endpoint(), b.endpoint());
                finite(actual);
                if (Math.abs(actual - e.distanceMetres()) > 1e-9 * Math.max(1, actual))
                    throw new IllegalArgumentException("Face distance disagrees with physical endpoints");
                neighbours.get(e.a()).add(e.b()); neighbours.get(e.b()).add(e.a());
            }
            for (RoutingEdge e : routingOnlyEdges) {
                Node a = byId.get(e.a()), b = byId.get(e.b());
                if (a == null || b == null || !pairs.add(List.of(e.a(), e.b())))
                    throw new IllegalArgumentException("Unknown/repeated routing edge");
                double actual = distance(a.endpoint(), b.endpoint()); finite(actual);
                if (Math.abs(actual - e.distanceMetres()) > 1e-9 * Math.max(1, actual))
                    throw new IllegalArgumentException("Routing distance disagrees with physical endpoints");
            }
            var seen = new HashSet<String>(); var queue = new ArrayDeque<String>();
            queue.add(nodes.get(0).id()); seen.add(nodes.get(0).id());
            while (!queue.isEmpty()) for (String id : neighbours.get(queue.remove()))
                if (seen.add(id)) queue.add(id);
            if (seen.size() != nodes.size()) throw new IllegalArgumentException("Disconnected physical mesh");
            var portPairs = new HashSet<List<String>>(); double sourceStock = 0;
            for (BoundaryPort p : ports) {
                sourceStock += p.sourceSolidCubicMetres(); finite(sourceStock);
                Node local = byId.get(p.inside().nodeId());
                if (local == null || !local.endpoint().equals(p.inside())
                        || !boundaryNodeIds.contains(local.id()) || byId.containsKey(p.outside().nodeId())
                        || !context.boundaryContractId().equals(p.canonicalContractId()))
                    throw new IllegalArgumentException("Boundary identity/endpoints/context mismatch");
                var pair = new ArrayList<>(List.of(p.inside().nodeId(), p.outside().nodeId()));
                pair.sort(String::compareTo);
                if (!portPairs.add(List.copyOf(pair)))
                    throw new IllegalArgumentException("One physical boundary face was credited twice");
                if (p.mode() == BoundaryMode.SUPPORTED)
                    requireEnvelope(context, p.externalSurfaceYMetres());
            }
        }
        public String fingerprint() {
            String original = NaturalDigests.digest(VERSION, context.fingerprint(), nodes.toString(), edges.toString(),
                    boundaryNodeIds.toString(), ports.toString(), disjointAreaEvidence,
                    Boolean.toString(completeExteriorSupport), completeBoundaryEvidence);
            return routingOnlyEdges.isEmpty() ? original : NaturalDigests.digest(PRIMAL_ROUTING, original, routingOnlyEdges.toString());
        }
    }

    public enum Process { HILLSLOPE_DIFFUSION, STREAM_EROSION, GLACIER, RELICT, REGOLITH_PRODUCTION,
        TALUS_RELAXATION, BEDROCK_SLOPE_FAILURE, STREAM_SEDIMENT_REWORKING }
    public record Epoch(String id, double durationYears, double rainfallMultiplier, Set<Process> processes) {
        public Epoch {
            text(id); finite(durationYears); nonnegative(rainfallMultiplier);
            if (durationYears <= 0) throw new IllegalArgumentException("Empty physical epoch");
            processes = Set.copyOf(processes);
            if (processes.isEmpty() || processes.contains(Process.GLACIER) || processes.contains(Process.RELICT))
                throw new IllegalArgumentException("No executable sparse operator for requested process");
            if (processes.contains(Process.STREAM_EROSION) && processes.contains(Process.STREAM_SEDIMENT_REWORKING))
                throw new IllegalArgumentException("Select one stream incision law per epoch");
        }
        private boolean routesStreamSediment() {
            return processes.contains(Process.STREAM_EROSION) || processes.contains(Process.STREAM_SEDIMENT_REWORKING);
        }
    }
    /** Work counts node/face visits; allocation, validation and hashing are not visits. */
    public record Limits(int maximumNodes, int maximumEdges, int maximumSteps, long maximumWork,
                         double maximumStepYears, double minimumStepYears, double cflFraction,
                         double relativeBalanceTolerance) {
        public Limits {
            finite(maximumStepYears, minimumStepYears, cflFraction, relativeBalanceTolerance);
            if (maximumNodes < 1 || maximumEdges < 0 || maximumSteps < 1 || maximumWork < 1
                    || maximumStepYears <= 0 || minimumStepYears <= 0 || minimumStepYears > maximumStepYears
                    || cflFraction <= 0 || cflFraction > .25
                    || relativeBalanceTolerance <= 0 || relativeBalanceTolerance > 1e-6)
                throw new IllegalArgumentException("Invalid deterministic solver limits");
        }
    }
    public record Plan(List<Epoch> epochs, Limits limits) {
        public Plan {
            Objects.requireNonNull(limits); epochs = List.copyOf(epochs);
            if (epochs.isEmpty() || epochs.size() > 4096
                    || epochs.stream().map(Epoch::id).distinct().count() != epochs.size())
                throw new IllegalArgumentException("Missing/duplicate bounded epoch identities");
        }
        public String fingerprint() {
            StringBuilder value = new StringBuilder();
            for (Epoch e : epochs) value.append(NaturalDigests.digest(e.id(), Double.toHexString(e.durationYears()),
                    Double.toHexString(e.rainfallMultiplier()), e.processes().stream().map(Enum::name).sorted().toList().toString()));
            return NaturalDigests.digest(VERSION, value.toString(), limits.toString());
        }
    }

    /** Explicit, observed finite stored-water withdrawal, not historical runoff resurrection. */
    public record ContinuationWaterRelease(Map<String, Double> cubicMetresPerYearByNode, String supportEvidence) {
        public ContinuationWaterRelease {
            var rates = new TreeMap<String, Double>();
            for (var e : cubicMetresPerYearByNode.entrySet()) { text(e.getKey()); nonnegative(e.getValue()); rates.put(e.getKey(), e.getValue()); }
            cubicMetresPerYearByNode = Collections.unmodifiableMap(rates);
            supportEvidence = supportEvidence == null ? "" : supportEvidence;
            if (!rates.isEmpty()) text(supportEvidence);
        }
        public static ContinuationWaterRelease parked() { return new ContinuationWaterRelease(Map.of(), ""); }
        public String fingerprint() { return NaturalDigests.digest("finite-stored-water-release-v1", cubicMetresPerYearByNode.toString(), supportEvidence); }
    }
    public enum WaterTransferKind { STORED_RELEASE, ROUTED_STORAGE, BOUNDARY_EXPORT, RESERVOIR_CAPTURE, RESERVOIR_SPILL }
    public record WaterTransfer(String epochId, int step, WaterTransferKind kind, String fromId, String toId, double waterCubicMetres) {}
    public record ReservoirStep(String epochId, int step, double intervalYears, double inputCubicMetres,
                                double priorStoredCubicMetres, double storedCubicMetres, double spillCubicMetres,
                                double headYMetres, double fillYears, double spillingYears,
                                List<String> wetNodeIds, String receivingNodeId, String geometryFingerprint) {
        public ReservoirStep { wetNodeIds = List.copyOf(wetNodeIds); }
    }
    public record ContinuationWaterBalance(double initialStoredCubicMetres, double releasedStoredCubicMetres,
                                           double rainfallCubicMetres, double nonRunoffCubicMetres,
                                           double boundaryInflowCubicMetres, double exportedCubicMetres,
                                           double finalStoredCubicMetres, double residualCubicMetres) {}

    public enum Status { COMPLETE, UNKNOWN }
    public enum UnknownReason {
        NONE, EXTERIOR_SUPPORT_UNKNOWN, WORK_EXHAUSTED, STEP_EXHAUSTED,
        TIME_STEP_UNRESOLVED, ENVELOPE_EXCEEDED, NONFINITE_OR_UNBALANCED, MATERIAL_SUPPORT_UNKNOWN
    }
    public enum TransferKind {
        HILLSLOPE, BEDROCK_DETACHMENT, BEDROCK_SLOPE_FAILURE, SEDIMENT_ENTRAINMENT, STREAM_TRANSPORT,
        DEPOSITION, BOUNDARY_IMPORT, BOUNDARY_EXPORT, REGOLITH_PRODUCTION, TALUS
    }
    public record Transfer(String epochId, int step, TransferKind kind, String fromId,
                           String toId, double solidCubicMetres) {
        public Transfer { nonnegative(solidCubicMetres); }
    }
    /** Read-only final-bed facts shared with the finite-inventory solver. */
    interface FinalBedVertex {
        String id(); double xMetres(); double zMetres(); double surfaceYMetres(); double retainedRunoffCubicMetres();
    }
    public record NodeState(String id, double xMetres, double zMetres, double areaSquareMetres,
                            double bedrockYMetres, double sedimentBulkThicknessMetres,
                            double porosity, double mobileSolidCubicMetres, double retainedRunoffCubicMetres) implements FinalBedVertex {
        public double surfaceYMetres() { return bedrockYMetres + sedimentBulkThicknessMetres; }
        public double sedimentSolidCubicMetres() {
            return areaSquareMetres * sedimentBulkThicknessMetres * (1 - porosity);
        }
    }
    public record SolidBalance(double initialSedimentCubicMetres, double detachedBedrockCubicMetres,
                               double entrainedSedimentCubicMetres, double suppliedSourceCubicMetres,
                               double remainingSourceCubicMetres, double depositedCubicMetres,
                               double hillslopeTransferredCubicMetres, double exportedCubicMetres,
                               double finalSedimentCubicMetres, double mobileStorageCubicMetres,
                               double residualCubicMetres) {}
    public record WaterBalance(double rainfallCubicMetres, double nonRunoffCubicMetres,
                               double runoffCubicMetres, double boundaryInflowCubicMetres,
                               double outletExportCubicMetres, double retainedRunoffCubicMetres,
                               double residualCubicMetres) {}
    public record EpochHistory(String epochId, String beforeFingerprint, String afterFingerprint,
                               List<NodeState> before, List<NodeState> after,
                               double executedYears, int acceptedSteps, long cumulativeWork,
                               boolean complete) {
        public EpochHistory { before = List.copyOf(before); after = List.copyOf(after); }
    }

    /** Immutable physical evidence, not publication permission. UNKNOWN may contain a partial history. */
    public static final class Result {
        private final Mesh mesh;
        private final Plan plan;
        private final SparseProcessChronology.Checkpoint previousCheckpoint;
        private final String sourceFingerprint;
        private final Context context;
        private final String meshFingerprint, planFingerprint, fingerprint, detail;
        private final Status status;
        private final UnknownReason unknownReason;
        private final List<NodeState> initialNodes, nodes;
        private final Map<String, NodeState> byId;
        private final List<Transfer> transfers;
        private final List<EpochHistory> history;
        private final SolidBalance solidBalance;
        private final WaterBalance waterBalance;
        private final long workConsumed;
        private final int acceptedSteps;
        private final Map<String, Double> remainingSolidSources;
        private final Map<String, Double> sedimentSolidByNode;
        private final List<WaterTransfer> waterTransfers;
        private final ContinuationWaterBalance continuationWaterBalance;
        private final SparseRockModel geologicalRock;
        private final SparseRegolithProduction regolith;
        private final SparseTalusRelaxation talus;
        private final SparseDryBedrockSlopeFailure dryFailure;
        private final SparseSingleBasinReservoir.Configuration reservoir;
        private final List<ReservoirStep> reservoirSteps;
        private final List<SparseRockModel.Withdrawal> geologicalWithdrawals;
        private Result(Mesh mesh, Plan plan, State state, List<Transfer> transfers,
                       List<EpochHistory> history, Work work, int steps, Status status,
                       UnknownReason reason, String detail) {
            this.mesh = mesh; this.plan = plan; previousCheckpoint = state.previousCheckpoint;
            geologicalRock = state.geologicalRock;
            regolith = state.regolith;
            talus = state.talus;
            dryFailure = state.dryFailure;
            reservoir = state.reservoir; reservoirSteps = List.copyOf(state.reservoirSteps);
            geologicalWithdrawals = geologicalRock == null ? List.of() : SparseRockModel.freeze(state.geologicalWithdrawals);
            sourceFingerprint = previousCheckpoint == null ? mesh.fingerprint() : previousCheckpoint.fingerprint();
            context = mesh.context(); meshFingerprint = mesh.fingerprint(); planFingerprint = plan.fingerprint();
            this.status = status; unknownReason = reason; this.detail = detail;
            initialNodes = initialSnapshot(mesh, state); nodes = snapshot(mesh, state);
            var map = new TreeMap<String, NodeState>(); nodes.forEach(n -> map.put(n.id(), n));
            byId = Collections.unmodifiableMap(map); this.transfers = List.copyOf(transfers);
            this.history = List.copyOf(history); workConsumed = work.used; acceptedSteps = steps;
            solidBalance = SparseLandscapeEvolution.solidBalance(mesh, state);
            waterBalance = SparseLandscapeEvolution.waterBalance(state);
            var sources = new TreeMap<String, Double>();
            for (int i = 0; i < mesh.ports().size(); i++) sources.put(mesh.ports().get(i).id(), state.remainingSources[i]);
            remainingSolidSources = Collections.unmodifiableMap(sources); waterTransfers = List.copyOf(state.waterTransfers);
            var sediment = new TreeMap<String, Double>();
            for (int i = 0; i < mesh.nodes().size(); i++) sediment.put(mesh.nodes().get(i).id(), state.sediment[i]);
            sedimentSolidByNode = Collections.unmodifiableMap(sediment);
            continuationWaterBalance = new ContinuationWaterBalance(sum(state.initialWater), state.releasedWater, state.rain,
                    state.nonRunoff, state.boundaryInflow, state.waterExport, sum(state.retainedWater), waterBalance.residualCubicMetres());
            String independentFingerprint = NaturalDigests.digest(VERSION, meshFingerprint, planFingerprint, status.name(),
                    reason.name(), nodes.toString(), this.transfers.toString(), this.history.toString(),
                    solidBalance.toString(), waterBalance.toString(), Long.toString(workConsumed), Integer.toString(steps));
            String executedFingerprint = previousCheckpoint == null ? independentFingerprint : NaturalDigests.digest(
                    "sparse-landscape-continuation-v1", independentFingerprint, sourceFingerprint, initialNodes.toString(),
                    remainingSolidSources.toString(), state.release.fingerprint(), waterTransfers.toString(), continuationWaterBalance.toString());
            String materialFingerprint = geologicalRock == null ? executedFingerprint : NaturalDigests.digest(SparseRockModel.VERSION,
                    executedFingerprint, geologicalRock.fingerprint(), geologicalWithdrawals.toString());
            String regolithFingerprint = regolith == null ? materialFingerprint : NaturalDigests.digest(SparseRegolithProduction.VERSION,
                    materialFingerprint, regolith.fingerprint());
            String constitutive = talus == null ? regolithFingerprint : NaturalDigests.digest(SparseTalusRelaxation.VERSION,
                    regolithFingerprint, talus.fingerprint());
            String failureFingerprint = dryFailure == null ? constitutive : NaturalDigests.digest(
                    SparseDryBedrockSlopeFailure.VERSION, constitutive, dryFailure.fingerprint());
            fingerprint = reservoir == null ? failureFingerprint : NaturalDigests.digest("single-basin-wet-landscape-v1",
                    failureFingerprint, reservoir.fingerprint(), reservoirSteps.toString(), waterTransfers.toString());
        }
        public Context context() { return context; }
        public String meshFingerprint() { return meshFingerprint; }
        public String planFingerprint() { return planFingerprint; }
        public String fingerprint() { return fingerprint; }
        public Status status() { return status; }
        public UnknownReason unknownReason() { return unknownReason; }
        public String detail() { return detail; }
        public List<NodeState> initialNodes() { return initialNodes; }
        public List<NodeState> nodes() { return nodes; }
        public NodeState node(String id) { return Objects.requireNonNull(byId.get(id), "Unknown result node"); }
        public List<Transfer> transfers() { return transfers; }
        public List<EpochHistory> history() { return history; }
        public SolidBalance solidBalance() { return solidBalance; }
        public WaterBalance waterBalance() { return waterBalance; }
        public long workConsumed() { return workConsumed; }
        public int acceptedSteps() { return acceptedSteps; }
        public String sourceFingerprint() { return sourceFingerprint; }
        public Map<String, Double> remainingSolidSources() { return remainingSolidSources; }
        public double sedimentSolidCubicMetres(String id) { return Objects.requireNonNull(sedimentSolidByNode.get(id), "Unknown solid node"); }
        public List<WaterTransfer> waterTransfers() { return waterTransfers; }
        public ContinuationWaterBalance continuationWaterBalance() { return continuationWaterBalance; }
        public java.util.Optional<SparseRockModel> geologicalRockModel() { return java.util.Optional.ofNullable(geologicalRock); }
        public java.util.Optional<SparseRegolithProduction> regolithModel() { return java.util.Optional.ofNullable(regolith); }
        public java.util.Optional<SparseTalusRelaxation> talusModel() { return java.util.Optional.ofNullable(talus); }
        public java.util.Optional<SparseDryBedrockSlopeFailure> dryBedrockFailureModel() {
            return java.util.Optional.ofNullable(dryFailure);
        }
        public List<SparseRockModel.Withdrawal> geologicalWithdrawals() { return geologicalWithdrawals; }
        public java.util.Optional<SparseSingleBasinReservoir.Configuration> reservoirModel() { return java.util.Optional.ofNullable(reservoir); }
        public List<ReservoirStep> reservoirSteps() { return reservoirSteps; }
        public SparseProcessChronology.Checkpoint checkpoint() {
            if (reservoir != null) throw new IllegalArgumentException("Reservoir identity is not supported by the legacy continuation checkpoint");
            return SparseProcessChronology.afterLandscape(mesh, plan, this);
        }
        SparseProcessChronology.Checkpoint previousCheckpoint() { return previousCheckpoint; }
        public void requireContext(Context expected) {
            if (!context.equals(expected)) throw new IllegalArgumentException("Foreign sparse parent/host/stage/boundary context");
        }
        public void requireComplete() {
            if (status != Status.COMPLETE) throw new IllegalStateException("UNKNOWN: " + unknownReason + ": " + detail);
        }
    }

    /** Identity/seam validation only; it does not couple two separately executed flow solutions. */
    public static void requireSharedPortIdentity(BoundaryPort a, BoundaryPort b) {
        if (!a.id().equals(b.id()) || !a.canonicalContractId().equals(b.canonicalContractId())
                || !a.supportEvidence().equals(b.supportEvidence()) || a.mode() != b.mode()
                || !a.inside().equals(b.outside()) || !a.outside().equals(b.inside()))
            throw new IllegalArgumentException("Canonical shared port identity/endpoints disagree");
    }

    public static Result evolve(Mesh mesh, Plan plan) {
        return execute(mesh, plan, new State(mesh));
    }
    /**
     * Fresh, opt-in single-basin history with finite rainfall storage and timed spill.
     * End-step wet duals suppress stream incision/transport conservatively; bed
     * operators remain first-order split. Fixed-capacity mode refuses geometry
     * displacement; explicit linear-capacity mode uses experimental endpoint
     * correction. Neither mode authorizes lake hydraulics publication or supports
     * backwater or a second sink.
     */
    public static Result evolveWithReservoir(Mesh mesh, Plan plan, SparseSingleBasinReservoir.Configuration reservoir) {
        Objects.requireNonNull(reservoir); reservoir.requireMesh(mesh);
        State state = new State(mesh); state.reservoir = reservoir;
        return execute(mesh, plan, state);
    }
    /** Same reservoir limits, retaining all three explicitly bound material models. */
    public static Result evolveWithRegolithTalusDryFailureAndReservoir(Mesh mesh, Plan plan,
            SparseRegolithProduction regolith, SparseTalusRelaxation talus,
            SparseDryBedrockSlopeFailure dryFailure, SparseSingleBasinReservoir.Configuration reservoir) {
        Objects.requireNonNull(regolith); regolith.requireMesh(mesh);
        Objects.requireNonNull(talus); talus.requireMesh(mesh);
        Objects.requireNonNull(dryFailure); dryFailure.requireMesh(mesh);
        Objects.requireNonNull(reservoir); reservoir.requireMesh(mesh);
        State state = new State(mesh); state.regolith = regolith; state.talus = talus;
        state.dryFailure = dryFailure; state.reservoir = reservoir;
        return execute(mesh, plan, state);
    }
    /** Independent constitutive identity; legacy runs never acquire a new material source. */
    public static Result evolveWithRegolith(Mesh mesh, Plan plan, SparseRegolithProduction regolith) {
        Objects.requireNonNull(regolith); regolith.requireMesh(mesh);
        State state = new State(mesh); state.regolith = regolith;
        return execute(mesh, plan, state);
    }
    public static Result evolveWithTalus(Mesh mesh, Plan plan, SparseTalusRelaxation talus) {
        Objects.requireNonNull(talus); talus.requireMesh(mesh);
        State state = new State(mesh); state.talus = talus;
        return execute(mesh, plan, state);
    }
    public static Result evolveWithRegolithAndTalus(Mesh mesh, Plan plan, SparseRegolithProduction regolith,
                                                   SparseTalusRelaxation talus) {
        Objects.requireNonNull(regolith); regolith.requireMesh(mesh);
        Objects.requireNonNull(talus); talus.requireMesh(mesh);
        State state = new State(mesh); state.regolith = regolith; state.talus = talus;
        return execute(mesh, plan, state);
    }
    public static Result evolveWithRegolithTalusAndDryFailure(Mesh mesh, Plan plan,
                                                               SparseRegolithProduction regolith,
                                                               SparseTalusRelaxation talus,
                                                               SparseDryBedrockSlopeFailure dryFailure) {
        Objects.requireNonNull(regolith); regolith.requireMesh(mesh);
        Objects.requireNonNull(talus); talus.requireMesh(mesh);
        Objects.requireNonNull(dryFailure); dryFailure.requireMesh(mesh);
        State state = new State(mesh); state.regolith = regolith; state.talus = talus;
        state.dryFailure = dryFailure;
        return execute(mesh, plan, state);
    }
    /** Separate constitutive identity; never selected by the legacy overload. */
    public static Result evolveGeological(Mesh mesh, Plan plan, SparseRockModel rock) {
        return evolveGeological(mesh,plan,rock,false);
    }
    /** Numerical reference switch only; not a saved model or world selector. */
    static Result evolveGeological(Mesh mesh, Plan plan, SparseRockModel rock, boolean reuseComponentIdentity) {
        Objects.requireNonNull(rock); rock.requireMesh(mesh);
        State state = new State(mesh); state.geologicalRock = rock;
        if (reuseComponentIdentity) state.rockIdentities = new SparseRockModel.IdentitySession(rock);
        return execute(mesh, plan, state);
    }
    public static Result evolve(Mesh mesh, SparseProcessChronology.Checkpoint previous,
                                String expectedCheckpointFingerprint, Plan plan) {
        return evolve(mesh, previous, expectedCheckpointFingerprint, plan, ContinuationWaterRelease.parked());
    }
    public static Result evolve(Mesh mesh, SparseProcessChronology.Checkpoint previous,
                                String expectedCheckpointFingerprint, Plan plan, ContinuationWaterRelease release) {
        Objects.requireNonNull(previous); Objects.requireNonNull(release);
        previous.requireMesh(mesh, expectedCheckpointFingerprint);
        for (var n : previous.nodes()) if (n.iceCubicMetres() != 0 || n.iceDebrisSolidCubicMetres() != 0)
            throw new IllegalArgumentException("Ice-free landscape cannot erase residual ice/carried debris");
        for (String id : release.cubicMetresPerYearByNode().keySet()) previous.node(id);
        return execute(mesh, plan, new State(mesh, previous, release));
    }
    private static Result execute(Mesh mesh, Plan plan, State initial) {
        Objects.requireNonNull(mesh); Objects.requireNonNull(plan);
        if (plan.epochs().stream().anyMatch(e -> e.processes().contains(Process.TALUS_RELAXATION))
                && initial.talus == null)
            throw new IllegalArgumentException("Talus relaxation requires an explicitly bound constitutive model");
        if (plan.epochs().stream().anyMatch(e -> e.processes().contains(Process.REGOLITH_PRODUCTION))
                && initial.regolith == null)
            throw new IllegalArgumentException("Regolith production requires an explicitly bound material model");
        if (plan.epochs().stream().anyMatch(e -> e.processes().contains(Process.BEDROCK_SLOPE_FAILURE))
                && initial.dryFailure == null)
            throw new IllegalArgumentException("Dry bedrock slope failure requires an explicitly bound constitutive model");
        State state = initial; Work work = new Work(plan.limits().maximumWork());
        var transfers = new ArrayList<Transfer>(); var history = new ArrayList<EpochHistory>();
        int steps = 0;
        if (!closed(mesh)) return result(mesh, plan, state, transfers, history, work, steps,
                UnknownReason.EXTERIOR_SUPPORT_UNKNOWN, "Exterior support is not closed by supplied canonical conditions");
        if (mesh.nodes().size() > plan.limits().maximumNodes()
                || (long) mesh.edges().size() + mesh.routingOnlyEdges().size() > plan.limits().maximumEdges())
            return result(mesh, plan, state, transfers, history, work, steps,
                    UnknownReason.WORK_EXHAUSTED, "Sparse support exceeds the declared node/face bound");
        Topology topology = new Topology(mesh);
        for (Epoch epoch : plan.epochs()) {
            var before = snapshot(mesh, state); int startSteps = steps; double time = 0;
            try {
                while (time < epoch.durationYears()) {
                    if (steps == plan.limits().maximumSteps())
                        throw new Halt(UnknownReason.STEP_EXHAUSTED, "Deterministic step budget exhausted");
                    double remaining = epoch.durationYears() - time;
                    double dt = Math.min(remaining, diffusionStep(mesh, topology, epoch, plan.limits(), work));
                    Trial accepted = null;
                    for (int attempt = 0; attempt < 24; attempt++) {
                        if (dt < plan.limits().minimumStepYears() && dt < remaining)
                            throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED, "CFL step is below the declared time resolution");
                        if (!(dt > 0) || time + dt == time || (state.previousCheckpoint != null && dt < remaining && time + dt >= epoch.durationYears()))
                            throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED, "No representable physical time progress");
                        if (state.reservoir != null)
                            work.consume((long) state.reservoirSteps.size() + state.waterTransfers.size());
                        SparseSingleBasinReservoir.Survey acceptedBed = null;
                        boolean movingCapacity = state.reservoir != null && state.reservoir.linearCapacityEvolution();
                        if (movingCapacity) {
                            try {
                                work.consume(mesh.nodes().size());
                                acceptedBed = state.reservoir.survey(snapshot(mesh, state), work::consume);
                            } catch (IllegalArgumentException | IllegalStateException unsupported) {
                                throw new Halt(UnknownReason.MATERIAL_SUPPORT_UNKNOWN,
                                        "Accepted reservoir bed refused: " + unsupported.getMessage());
                            }
                        }
                        SparseSingleBasinReservoir.Preview forcing = null;
                        boolean retrySmallerStep = false;
                        // Rebuild every corrected trial from the accepted inventories. A
                        // provisional water preview never funds the next correction.
                        for (int correction = 0; correction < (movingCapacity ? 8 : 1); correction++) {
                            if (correction > 0) {
                                long copiedState = Math.addExact(Math.multiplyExact(4L, mesh.nodes().size()),
                                        mesh.ports().size());
                                copiedState = Math.addExact(copiedState,
                                        Math.addExact((long) state.reservoirSteps.size(), state.waterTransfers.size()));
                                work.consume(copiedState);
                            }
                            State next = new State(state); var additions = new ArrayList<Transfer>();
                            next.reservoirAcceptedBed = acceptedBed;
                            next.reservoirForcedPreview = forcing;
                            if (epoch.processes().contains(Process.REGOLITH_PRODUCTION))
                                produceRegolith(mesh, next, dt, epoch.id(), steps, additions, work);
                            if (epoch.processes().contains(Process.HILLSLOPE_DIFFUSION))
                                diffuse(mesh, topology, next, dt, epoch.id(), steps, additions, work);
                            if (epoch.processes().contains(Process.TALUS_RELAXATION))
                                relaxTalus(mesh, next, epoch.id(), steps, additions, work);
                            if (epoch.processes().contains(Process.BEDROCK_SLOPE_FAILURE))
                                releaseDryFailure(mesh, next, epoch.id(), steps, additions, work);
                            Flow flow = flow(mesh, topology, next, epoch, dt, work);
                            double stable = channelStep(mesh, next, flow, epoch, plan.limits(), work);
                            if (dt > stable * (state.previousCheckpoint == null ? 1 + 1e-12 : 1)) {
                                dt = stable; retrySmallerStep = true; break;
                            }
                            Flow incisionFlow = flow;
                            if (epoch.routesStreamSediment())
                                incise(mesh, next, flow, dt, epoch, steps, additions, work);
                            flow = flow(mesh, topology, next, epoch, dt, work);
                            requireSameReservoirRouting(mesh, incisionFlow, flow, "after incision", work);
                            supply(mesh, next, dt, epoch.id(), steps, additions, work);
                            routeSediment(mesh, next, flow, epoch, dt, epoch.id(), steps, additions, work);
                            if (epoch.processes().contains(Process.TALUS_RELAXATION))
                                relaxTalus(mesh, next, epoch.id(), steps, additions, work);
                            // Deposits alter the contemporary surface. Recompute
                            // routing and endpoint forcing before recording water
                            // evidence, without reusing the pre-deposition route or
                            // the forcing that drove incision and sediment transport.
                            next.reservoirForcedPreview = null;
                            Flow settledFlow = flow(mesh, topology, next, epoch, dt, work);
                            // First-order operator splitting: incision used the pre-cut
                            // bed, while final accounting uses the settled bed. This is
                            // not a simultaneous hydraulic solve; convergence in dt is
                            // required, and changed routing/support is never accepted.
                            requireSameReservoirRouting(mesh, incisionFlow, settledFlow, "after settlement", work);
                            if (movingCapacity) work.consume(mesh.nodes().size());
                            if (movingCapacity && (forcing == null || !forcing.sameForcing(settledFlow.reservoirPreview()))) {
                                forcing = settledFlow.reservoirPreview();
                                continue;
                            }
                            accountWater(mesh, next, settledFlow, epoch, dt, steps, work);
                            validateState(mesh, next, plan.limits(), work);
                            next.reservoirAcceptedBed = null;
                            next.reservoirForcedPreview = null;
                            accepted = new Trial(next, additions); break;
                        }
                        if (accepted != null) break;
                        if (!retrySmallerStep && movingCapacity
                                && dt <= plan.limits().minimumStepYears())
                            throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED,
                                    "Moving-capacity endpoint forcing did not converge at the declared minimum step");
                        if (!retrySmallerStep) dt *= .5;
                    }
                    if (accepted == null)
                        throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED, "Split-step CFL iteration did not converge in 24 trials");
                    state = accepted.state(); transfers.addAll(accepted.transfers()); steps++;
                    time = dt >= remaining ? epoch.durationYears() : time + dt;
                }
                history.add(history(mesh, epoch, before, state, time, steps - startSteps, work.used, true));
            } catch (Halt halt) {
                history.add(history(mesh, epoch, before, state, time, steps - startSteps, work.used, false));
                return result(mesh, plan, state, transfers, history, work, steps, halt.reason, halt.getMessage());
            }
        }
        return new Result(mesh, plan, state, transfers, history, work, steps, Status.COMPLETE, UnknownReason.NONE,
                "Executed explicitly requested supported operators only; no family or publication approval");
    }

    private static boolean closed(Mesh mesh) {
        if (!mesh.completeExteriorSupport() || mesh.ports().stream().anyMatch(p -> p.mode() == BoundaryMode.UNKNOWN)) return false;
        var supported = new HashSet<String>(); mesh.ports().forEach(p -> supported.add(p.inside().nodeId()));
        return supported.containsAll(mesh.boundaryNodeIds());
    }
    private static Result result(Mesh mesh, Plan plan, State state, List<Transfer> transfers,
                                 List<EpochHistory> history, Work work, int steps,
                                 UnknownReason reason, String detail) {
        return new Result(mesh, plan, state, transfers, history, work, steps, Status.UNKNOWN, reason, detail);
    }
    private static EpochHistory history(Mesh mesh, Epoch epoch, List<NodeState> before, State state,
                                        double time, int steps, long work, boolean complete) {
        var after = snapshot(mesh, state);
        return new EpochHistory(epoch.id(), geometryFingerprint(mesh.context(), before),
                geometryFingerprint(mesh.context(), after), before, after, time, steps, work, complete);
    }
    private static String geometryFingerprint(Context context, List<NodeState> nodes) {
        return NaturalDigests.digest(VERSION, context.fingerprint(), nodes.toString());
    }

    private static final class Topology {
        final int[] a, b, localPort, routeA, routeB;
        final double[] routeDistance;
        final List<List<Integer>> faces, ports, routes;
        Topology(Mesh mesh) {
            var index = new HashMap<String, Integer>();
            faces = new ArrayList<>(); ports = new ArrayList<>();
            for (int i = 0; i < mesh.nodes().size(); i++) {
                index.put(mesh.nodes().get(i).id(), i); faces.add(new ArrayList<>()); ports.add(new ArrayList<>());
            }
            a = new int[mesh.edges().size()]; b = new int[a.length];
            for (int k = 0; k < a.length; k++) {
                Edge e = mesh.edges().get(k); a[k] = index.get(e.a()); b[k] = index.get(e.b());
                faces.get(a[k]).add(k); faces.get(b[k]).add(k);
            }
            int count = Math.addExact(a.length, mesh.routingOnlyEdges().size());
            if (mesh.routingOnlyEdges().isEmpty()) { routeA = a; routeB = b; routes = faces; routeDistance = null; }
            else {
                routeDistance = new double[count];
                for (int k = 0; k < a.length; k++) routeDistance[k] = mesh.edges().get(k).distanceMetres();
                routeA = Arrays.copyOf(a, count); routeB = Arrays.copyOf(b, count); routes = new ArrayList<>();
                for (var adjacent : faces) routes.add(new ArrayList<>(adjacent));
                for (int i = 0; i < mesh.routingOnlyEdges().size(); i++) {
                    int k = a.length + i; var e = mesh.routingOnlyEdges().get(i);
                    routeA[k] = index.get(e.a()); routeB[k] = index.get(e.b()); routeDistance[k] = e.distanceMetres();
                    routes.get(routeA[k]).add(k); routes.get(routeB[k]).add(k);
                }
            }
            localPort = new int[mesh.ports().size()];
            for (int k = 0; k < localPort.length; k++) {
                localPort[k] = index.get(mesh.ports().get(k).inside().nodeId()); ports.get(localPort[k]).add(k);
            }
        }
    }
    private static final class State {
        SparseRockModel geologicalRock;
        SparseRegolithProduction regolith;
        SparseTalusRelaxation talus;
        SparseDryBedrockSlopeFailure dryFailure;
        SparseSingleBasinReservoir.Configuration reservoir;
        SparseSingleBasinReservoir.Survey reservoirAcceptedBed;
        SparseSingleBasinReservoir.Preview reservoirForcedPreview;
        String reservoirTopologySignature;
        final List<ReservoirStep> reservoirSteps = new ArrayList<>();
        SparseRockModel.IdentitySession rockIdentities;
        SparseRockModel.Link geologicalWithdrawals;
        final double[] rock, sediment, mobile, retainedWater, remainingSources;
        final double[] initialRock, initialSediment, initialMobile, initialWater;
        final SparseProcessChronology.Checkpoint previousCheckpoint;
        final ContinuationWaterRelease release;
        final List<WaterTransfer> waterTransfers;
        double releasedWater;
        double detached, entrained, supplied, deposited, diffused, exported;
        java.math.BigDecimal exactEntrained = java.math.BigDecimal.ZERO;
        java.math.BigDecimal exactDeposited = java.math.BigDecimal.ZERO;
        java.math.BigDecimal exactDiffused = java.math.BigDecimal.ZERO;
        double rain, nonRunoff, runoff, boundaryInflow, waterExport;
        State(Mesh mesh) {
            this(mesh, null, ContinuationWaterRelease.parked());
        }
        State(Mesh mesh, SparseProcessChronology.Checkpoint previous, ContinuationWaterRelease release) {
            previousCheckpoint = previous; this.release = release; waterTransfers = new ArrayList<>();
            int n = mesh.nodes().size(); rock = new double[n]; sediment = new double[n];
            mobile = new double[n]; retainedWater = new double[n]; remainingSources = new double[mesh.ports().size()];
            for (int i = 0; i < n; i++) {
                Node node = mesh.nodes().get(i);
                if (previous == null) { rock[i] = node.bedrockYMetres(); sediment[i] = node.sedimentSolidCubicMetres(); }
                else {
                    var q = previous.node(node.id()); rock[i] = q.bedrockYMetres(); sediment[i] = q.sedimentSolidCubicMetres();
                    mobile[i] = q.mobileSolidCubicMetres(); retainedWater[i] = q.liquidWaterCubicMetres();
                }
            }
            for (int i = 0; i < remainingSources.length; i++) remainingSources[i] = previous == null ? mesh.ports().get(i).sourceSolidCubicMetres()
                    : previous.remainingSolidSources().get(mesh.ports().get(i).id());
            initialRock = rock.clone(); initialSediment = sediment.clone(); initialMobile = mobile.clone(); initialWater = retainedWater.clone();
        }
        State(State s) {
            geologicalRock = s.geologicalRock; geologicalWithdrawals = s.geologicalWithdrawals;
            regolith = s.regolith;
            talus = s.talus;
            dryFailure = s.dryFailure;
            reservoir = s.reservoir; reservoirSteps.addAll(s.reservoirSteps);
            reservoirTopologySignature = s.reservoirTopologySignature;
            rockIdentities = s.rockIdentities;
            previousCheckpoint = s.previousCheckpoint; release = s.release; waterTransfers = new ArrayList<>(s.waterTransfers);
            releasedWater = s.releasedWater;
            initialRock = s.initialRock; initialSediment = s.initialSediment; initialMobile = s.initialMobile; initialWater = s.initialWater;
            rock = s.rock.clone(); sediment = s.sediment.clone(); mobile = s.mobile.clone();
            retainedWater = s.retainedWater.clone(); remainingSources = s.remainingSources.clone();
            detached = s.detached; entrained = s.entrained; supplied = s.supplied; deposited = s.deposited;
            diffused = s.diffused; exported = s.exported; rain = s.rain; nonRunoff = s.nonRunoff;
            exactEntrained = s.exactEntrained; exactDeposited = s.exactDeposited; exactDiffused = s.exactDiffused;
            runoff = s.runoff; boundaryInflow = s.boundaryInflow; waterExport = s.waterExport;
        }
        double surface(Mesh mesh, int i) { return rock[i] + sediment[i] / solidArea(mesh.nodes().get(i)); }
    }
    private record Trial(State state, List<Transfer> transfers) {}
    private static final class Work {
        final long maximum; long used;
        Work(long maximum) { this.maximum = maximum; }
        void tick() {
            if ((used & 1023) == 0) PlanningCancellation.checkpoint();
            if (used == maximum) throw new Halt(UnknownReason.WORK_EXHAUSTED, "Deterministic node/face visit budget exhausted");
            used++;
        }
        void consume(long count) {
            PlanningCancellation.checkpoint();
            if (count < 0 || count > maximum - used)
                throw new Halt(UnknownReason.WORK_EXHAUSTED, "Deterministic reservoir visit budget exhausted");
            used += count;
        }
    }
    private static final class Halt extends RuntimeException {
        final UnknownReason reason;
        Halt(UnknownReason reason, String detail) { super(detail); this.reason = reason; }
    }

    private static double diffusionStep(Mesh mesh, Topology topology, Epoch epoch, Limits limits, Work work) {
        double dt = limits.maximumStepYears();
        if (!epoch.processes().contains(Process.HILLSLOPE_DIFFUSION)) return dt;
        double[] coupling = new double[mesh.nodes().size()];
        for (int k = 0; k < topology.a.length; k++) {
            work.tick(); int a = topology.a[k], b = topology.b[k];
            Node na = mesh.nodes().get(a), nb = mesh.nodes().get(b); Edge edge = mesh.edges().get(k);
            double coefficient = diffusivity(na, nb) * edge.faceWidthMetres() / edge.distanceMetres();
            coupling[a] += coefficient * Math.max(1, (1 - nb.porosity()) / (1 - na.porosity())) / na.areaSquareMetres();
            coupling[b] += coefficient * Math.max(1, (1 - na.porosity()) / (1 - nb.porosity())) / nb.areaSquareMetres();
        }
        for (double c : coupling) { work.tick(); computedFinite(c); if (c > 0) dt = Math.min(dt, limits.cflFraction() / c); }
        return dt;
    }
    private static double diffusivity(Node a, Node b) {
        double da = a.parameters().diffusivitySquareMetresPerYear(), db = b.parameters().diffusivitySquareMetresPerYear();
        if (da == 0 || db == 0) return 0;
        return 2 * Math.min(da, db) / (1 + Math.min(da, db) / Math.max(da, db));
    }
    private static void produceRegolith(Mesh mesh, State state, double dt,
                                        String epoch, int step, List<Transfer> transfers, Work work) {
        for (int i = 0; i < state.rock.length; i++) {
            work.tick(); Node node = mesh.nodes().get(i);
            var parameters = state.regolith.parameters(node.id());
            if (state.regolith.isProductionTruncated(node.id(), state.sediment[i] / solidArea(node))) continue;
            double depth = parameters.bedrockLoss(state.sediment[i] / solidArea(node), node.porosity(), dt);
            double oldRock = state.rock[i], newRock = oldRock - depth;
            computedFinite(depth, newRock);
            if (parameters.bareRockRateMetresPerYear() > 0 && (depth == 0 || newRock == oldRock))
                throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED, "Positive regolith production is below representable resolution: node="
                        + node.id() + " cover=" + state.sediment[i] / solidArea(node) + " dt=" + dt + " depth=" + depth
                        + " rock=" + oldRock);
            double solid = (oldRock - newRock) * node.areaSquareMetres();
            computedFinite(solid);
            if (solid > 0 && state.sediment[i] + solid == state.sediment[i])
                throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED, "Regolith increment cannot be represented in sediment storage");
            state.rock[i] = newRock; state.sediment[i] += solid; state.detached += solid;
            transfer(transfers, epoch, step, TransferKind.REGOLITH_PRODUCTION,
                    node.id() + "/bedrock", node.id(), solid);
        }
    }
    private static void relaxTalus(Mesh mesh, State state, String epoch, int step,
                                   List<Transfer> transfers, Work work) {
        try {
            for (var move : state.talus.relax(mesh, state.rock, state.sediment, work::tick))
                transfer(transfers, epoch, step, TransferKind.TALUS, mesh.nodes().get(move.donor()).id(),
                        mesh.nodes().get(move.receiver()).id(), move.solidCubicMetres());
        } catch (ArithmeticException unresolved) {
            throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED, unresolved.getMessage());
        } catch (SparseTalusRelaxation.Exhausted exhausted) {
            throw new Halt(UnknownReason.STEP_EXHAUSTED, exhausted.getMessage());
        }
    }
    private static void releaseDryFailure(Mesh mesh, State state, String epoch, int step,
                                          List<Transfer> transfers, Work work) {
        try {
            for (var event : state.dryFailure.apply(mesh, state.rock, state.sediment, work::tick)) {
                var source = mesh.nodes().get(event.source());
                var receiver = mesh.nodes().get(event.receiver());
                state.detached = physicalAdd(state, state.detached, event.bedrockSolidCubicMetres(), "dry failure detached bedrock total");
                transfer(transfers, epoch, step, TransferKind.BEDROCK_SLOPE_FAILURE,
                        source.id(), receiver.id(), event.bedrockSolidCubicMetres());
                if (event.strippedCoverSolidCubicMetres() > 0) {
                    addDiagnostic(state, TransferKind.HILLSLOPE, event.strippedCoverSolidCubicMetres(), work);
                    transfer(transfers, epoch, step, TransferKind.HILLSLOPE,
                            source.id(), receiver.id(), event.strippedCoverSolidCubicMetres());
                }
            }
        } catch (SparseDryBedrockSlopeFailure.Exhausted exhausted) {
            throw new Halt(UnknownReason.STEP_EXHAUSTED, exhausted.getMessage());
        } catch (ArithmeticException unresolved) {
            throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED, unresolved.getMessage());
        }
    }
    private static void diffuse(Mesh mesh, Topology topology, State state, double dt,
                                String epoch, int step, List<Transfer> transfers, Work work) {
        double[] flux = new double[topology.a.length], outgoing = new double[state.rock.length];
        for (int k = 0; k < flux.length; k++) {
            work.tick(); int a = topology.a[k], b = topology.b[k]; Edge e = mesh.edges().get(k);
            double drop = state.surface(mesh, a) - state.surface(mesh, b);
            int donor = drop >= 0 ? a : b;
            flux[k] = SedimentDiffusionFlux.requestedSolid(diffusivity(mesh.nodes().get(a), mesh.nodes().get(b)),
                    e.faceWidthMetres(), drop, e.distanceMetres(), dt, mesh.nodes().get(donor).porosity());
            computedFinite(flux[k]);
            if ((state.previousCheckpoint != null || state.reservoir != null) && drop != 0 && state.sediment[donor] > 0
                    && diffusivity(mesh.nodes().get(a), mesh.nodes().get(b)) > 0 && flux[k] == 0)
                throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED, "Positive continuation diffusion is below representable resolution");
            outgoing[donor] = physicalAdd(state, outgoing[donor], Math.abs(flux[k]), "diffusion raw outgoing"); computedFinite(outgoing[donor]);
        }
        double[] scale = new double[state.rock.length], change = new double[state.rock.length];
        for (int i = 0; i < scale.length; i++) {
            work.tick(); scale[i] = outgoing[i] > 0 ? Math.min(1, state.sediment[i] / outgoing[i]) : 1;
            if ((state.previousCheckpoint != null || state.reservoir != null)
                    && state.sediment[i] > 0 && outgoing[i] > 0 && scale[i] == 0)
                throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED,
                        "Positive continuation diffusion scale underflowed: node=" + mesh.nodes().get(i).id()
                                + " stock=" + state.sediment[i] + " outgoing=" + outgoing[i]);
        }
        if (state.previousCheckpoint != null || state.reservoir != null) {
            diffuseFunded(mesh, topology, state, flux, scale, epoch, step, transfers, work);
            return;
        }
        for (int k = 0; k < flux.length; k++) {
            work.tick(); int donor = flux[k] >= 0 ? topology.a[k] : topology.b[k];
            int receiver = flux[k] >= 0 ? topology.b[k] : topology.a[k]; double volume = Math.abs(flux[k]) * scale[donor];
            if ((state.previousCheckpoint != null || state.reservoir != null) && flux[k] != 0 && scale[donor] > 0 && volume == 0)
                throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED, "Positive continuation diffusion transfer underflowed");
            change[donor] = physicalAdd(state, change[donor], -volume); change[receiver] = physicalAdd(state, change[receiver], volume);
            state.diffused = physicalAdd(state, state.diffused, volume);
            transfer(transfers, epoch, step, TransferKind.HILLSLOPE, mesh.nodes().get(donor).id(), mesh.nodes().get(receiver).id(), volume);
        }
        for (int i = 0; i < change.length; i++) {
            work.tick(); double updated = physicalAdd(state, state.sediment[i], change[i]);
            if ((state.previousCheckpoint != null || state.reservoir != null) && updated < 0)
                throw new Halt(UnknownReason.NONFINITE_OR_UNBALANCED,
                        "Diffusion donor overdraw: node=" + mesh.nodes().get(i).id()
                                + " stock=" + state.sediment[i] + " change=" + change[i] + " updated=" + updated);
            state.sediment[i] = state.previousCheckpoint == null && state.reservoir == null ? nonnegativeRoundoff(updated) : updated;
        }
    }

    /** Exact binary-value funding, not decimal rounding or a final-stock clamp.
     * Outgoing stock is reserved from the simultaneous snapshot; arrivals cannot
     * finance another face in this step. Only an over-budget face is rounded down.
     */
    private static void diffuseFunded(Mesh mesh, Topology topology, State state, double[] flux, double[] scale,
            String epoch, int step, List<Transfer> transfers, Work work) {
        var remaining = new java.math.BigDecimal[state.sediment.length];
        var incoming = new java.math.BigDecimal[state.sediment.length];
        double[] funded = new double[flux.length], updated = new double[state.sediment.length];
        for (int i = 0; i < remaining.length; i++) {
            work.tick(); remaining[i] = new java.math.BigDecimal(state.sediment[i]);
            incoming[i] = java.math.BigDecimal.ZERO;
        }
        for (int k = 0; k < flux.length; k++) {
            work.tick();
            int donor = flux[k] >= 0 ? topology.a[k] : topology.b[k];
            int receiver = flux[k] >= 0 ? topology.b[k] : topology.a[k];
            double volume = Math.abs(flux[k]) * scale[donor];
            if (flux[k] != 0 && scale[donor] > 0 && volume == 0)
                throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED, "Positive funded diffusion transfer underflowed");
            computedFinite(volume);
            var exactVolume = new java.math.BigDecimal(volume);
            if (exactVolume.compareTo(remaining[donor]) > 0) {
                work.tick();
                double available = remaining[donor].doubleValue();
                exactVolume = new java.math.BigDecimal(available);
                if (exactVolume.compareTo(remaining[donor]) > 0) {
                    available = Math.nextDown(available);
                    exactVolume = new java.math.BigDecimal(available);
                }
                if (!(available > 0) || available > volume || exactVolume.compareTo(remaining[donor]) > 0)
                    throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED,
                            "Diffusion allocation cannot represent a funded positive face: node=" + mesh.nodes().get(donor).id()
                                    + " requested=" + volume + " available=" + remaining[donor]);
                volume = available;
            }
            remaining[donor] = remaining[donor].subtract(exactVolume);
            incoming[receiver] = incoming[receiver].add(exactVolume);
            funded[k] = volume;
        }
        // Separate exact reductions prevent a valid simultaneous arrival/departure
        // from becoming a negative net change through mixed-sign accumulation.
        for (int i = 0; i < updated.length; i++) {
            work.tick(); var exactFinal = remaining[i].add(incoming[i]);
            updated[i] = exactFinal.doubleValue(); computedFinite(updated[i]);
            if (exactFinal.signum() < 0 || (exactFinal.signum() > 0 && updated[i] == 0)
                    || (exactFinal.compareTo(new java.math.BigDecimal(state.sediment[i])) != 0
                            && updated[i] == state.sediment[i]))
                throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED,
                        "Funded diffusion stock change is not representable: node=" + mesh.nodes().get(i).id()
                                + " stock=" + state.sediment[i] + " exact_final=" + exactFinal);
        }
        for (int k = 0; k < funded.length; k++) {
            work.tick(); int donor = flux[k] >= 0 ? topology.a[k] : topology.b[k];
            int receiver = flux[k] >= 0 ? topology.b[k] : topology.a[k];
            addDiagnostic(state, TransferKind.HILLSLOPE, funded[k], work);
            transfer(transfers, epoch, step, TransferKind.HILLSLOPE,
                    mesh.nodes().get(donor).id(), mesh.nodes().get(receiver).id(), funded[k]);
        }
        for (int i = 0; i < updated.length; i++) { work.tick(); state.sediment[i] = updated[i]; }
    }

    private record Flow(int[] next, int[] port, double[] slope, double[] drop, double[] discharge,
                        List<Integer> descending, double rainfallRate, double runoffRate, double boundaryInflowRate,
                        double[] releasedWaterVolumes, double[] routedWaterVolumes,
                        double[] erosionDischargeFactor, boolean[] submerged,
                        SparseSingleBasinReservoir.Preview reservoirPreview, String reservoirTopologySignature) {}
    private static Flow flow(Mesh mesh, Topology topology, State state, Epoch epoch, double dt, Work work) {
        int n = mesh.nodes().size(); int[] next = new int[n], port = new int[n];
        Arrays.fill(next, -1); Arrays.fill(port, -1);
        double[] slope = new double[n], drop = new double[n], q = new double[n], releases = new double[n], volumes = new double[n];
        double seconds = dt * SECONDS_PER_YEAR;
        var order = new ArrayList<Integer>(); double rainfall = 0, runoff = 0, inflow = 0;
        for (int i = 0; i < n; i++) {
            work.tick(); Node node = mesh.nodes().get(i); double surface = state.surface(mesh, i);
            double rain = node.rainfallMetresPerYear() * epoch.rainfallMultiplier() * node.areaSquareMetres() / SECONDS_PER_YEAR;
            q[i] = rain * node.runoffFraction(); rainfall = physicalAdd(state, rainfall, rain); runoff = physicalAdd(state, runoff, q[i]); order.add(i);
            volumes[i] = q[i] * seconds;
            double releaseRate = state.release.cubicMetresPerYearByNode().getOrDefault(node.id(), 0.0);
            double requestedRelease = releaseRate * dt;
            computedFinite(requestedRelease);
            if (releaseRate > 0 && requestedRelease == 0)
                throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED, "Positive finite-water release is below representable resolution");
            double releaseVolume = Math.min(state.retainedWater[i], requestedRelease);
            double releasedRate = releaseVolume / (dt * SECONDS_PER_YEAR);
            if (releaseVolume > 0 && releasedRate == 0)
                throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED, "Finite stored-water discharge is below representable resolution");
            releases[i] = releaseVolume; q[i] = physicalAdd(state, q[i], releasedRate);
            volumes[i] = physicalAdd(state, volumes[i], releaseVolume);
            String key = null;
            for (int k : topology.routes.get(i)) {
                work.tick(); int other = topology.routeA[k] == i ? topology.routeB[k] : topology.routeA[k];
                double d = surface - state.surface(mesh, other);
                double distance = topology.routeDistance == null ? mesh.edges().get(k).distanceMetres() : topology.routeDistance[k];
                double s = d / distance;
                String candidate = "node/" + mesh.nodes().get(other).id();
                if (s > 0 && (s > slope[i] || (s == slope[i] && candidate.compareTo(key) < 0))) {
                    slope[i] = s; drop[i] = d; next[i] = other; port[i] = -1; key = candidate;
                }
            }
            for (int k : topology.ports.get(i)) {
                work.tick(); BoundaryPort p = mesh.ports().get(k);
                if (p.mode() != BoundaryMode.SUPPORTED) continue;
                q[i] = physicalAdd(state, q[i], p.inflowWaterCubicMetresPerSecond());
                inflow = physicalAdd(state, inflow, p.inflowWaterCubicMetresPerSecond());
                volumes[i] = physicalAdd(state, volumes[i], p.inflowWaterCubicMetresPerSecond() * seconds);
                double d = surface - p.externalSurfaceYMetres(), s = d / distance(p.inside(), p.outside());
                String candidate = "port/" + p.id();
                if (p.allowWaterExport() && s > 0 && (s > slope[i] || (s == slope[i] && candidate.compareTo(key) < 0))) {
                    slope[i] = s; drop[i] = d; next[i] = -1; port[i] = k; key = candidate;
                }
            }
            computedFinite(surface, rain, q[i], slope[i], rainfall, runoff, inflow);
        }
        order.sort(Comparator.<Integer>comparingDouble(i -> state.surface(mesh, i)).reversed().thenComparing(i -> mesh.nodes().get(i).id()));
        for (int i : order) {
            work.tick();
            if (next[i] >= 0) {
                q[next[i]] = physicalAdd(state, q[next[i]], q[i]); computedFinite(q[next[i]]);
                volumes[next[i]] = physicalAdd(state, volumes[next[i]], volumes[i]);
            }
        }
        if (state.reservoir == null)
            return new Flow(next, port, slope, drop, q, order, rainfall, runoff, inflow, releases, volumes, null, null, null, null);
        return reservoirFlow(mesh, state, next, port, slope, drop, q, order, rainfall, runoff, inflow, releases, volumes, dt, work);
    }
    /** Pure trial preview: only accountWater commits inventory or accepted evidence. */
    private static Flow reservoirFlow(Mesh mesh, State state, int[] next, int[] port, double[] slope,
            double[] drop, double[] q, List<Integer> order, double rainfall, double runoff, double inflow,
            double[] releases, double[] volumes, double dt, Work work) {
        var model = state.reservoir;
        int focus = model.focusIndex(), sill = model.spillIndex(), receiver = model.receiverIndex();
        if (state.previousCheckpoint != null || !state.release.cubicMetresPerYearByNode().isEmpty())
            throw new Halt(UnknownReason.MATERIAL_SUPPORT_UNKNOWN, "Reservoir execution requires a fresh physical history");
        for (int i = 0; i < q.length; i++) {
            work.tick();
            if (i != focus && state.retainedWater[i] != 0)
                throw new Halt(UnknownReason.MATERIAL_SUPPORT_UNKNOWN, "Only the declared reservoir may retain physical water");
            if (next[i] < 0 && port[i] < 0 && i != focus && q[i] > 0)
                throw new Halt(UnknownReason.MATERIAL_SUPPORT_UNKNOWN, "Positive runoff reaches an unsupported second sink");
        }
        if (next[focus] >= 0 || port[focus] >= 0)
            throw new Halt(UnknownReason.MATERIAL_SUPPORT_UNKNOWN, "Declared reservoir focus is no longer an internal sink");
        int sillDrain = sill, visits = 0; var sillRoute = new ArrayList<String>();
        while (sillDrain != focus && next[sillDrain] >= 0 && visits++ < q.length) {
            work.tick();
            sillRoute.add(mesh.nodes().get(sillDrain).id());
            sillDrain = next[sillDrain];
        }
        if (sillDrain != focus)
            throw new Halt(UnknownReason.MATERIAL_SUPPORT_UNKNOWN,
                    "Sill control runoff is not uniquely captured by the declared focus"
                            + " sill=" + mesh.nodes().get(sill).id()
                            + " path=" + sillRoute
                            + " stopped_at=" + mesh.nodes().get(sillDrain).id()
                            + " next=" + (next[sillDrain] < 0 ? "none" : mesh.nodes().get(next[sillDrain]).id())
                            + " focus=" + mesh.nodes().get(focus).id());
        SparseSingleBasinReservoir.Survey survey;
        SparseSingleBasinReservoir.Preview preview;
        try {
            work.consume(mesh.nodes().size());
            survey = model.survey(snapshot(mesh, state), work::consume);
            for (int i = 0; i < next.length; i++) {
                work.tick(); String expected = survey.naturalRouteTargetKey(i);
                if (expected == null) continue;
                String actual = next[i] >= 0 ? "node/" + mesh.nodes().get(next[i]).id()
                        : port[i] >= 0 ? "port/" + mesh.ports().get(port[i]).id() : "none";
                if (!expected.equals(actual))
                    throw new IllegalArgumentException("Actual natural route differs from surveyed protected route: node="
                            + mesh.nodes().get(i).id() + " expected=" + expected + " actual=" + actual);
            }
            if (model.linearCapacityEvolution()) {
                if (state.reservoirAcceptedBed == null)
                    throw new IllegalArgumentException("Moving capacity requires the actual accepted-bed survey");
                preview = model.advanceLinearCapacity(state.reservoirAcceptedBed, survey,
                        state.retainedWater[focus], q[focus], dt, work::consume);
                if (state.reservoirForcedPreview != null) preview = state.reservoirForcedPreview;
            } else {
                preview = SparseSingleBasinReservoir.advance(survey, state.retainedWater[focus], q[focus], dt, work::consume);
            }
        } catch (IllegalArgumentException | IllegalStateException unsupported) {
            throw new Halt(UnknownReason.MATERIAL_SUPPORT_UNKNOWN, "Reservoir preview refused: " + unsupported.getMessage());
        }
        boolean[] wet = preview.submergedNodes();
        if (wet.length != q.length)
            throw new Halt(UnknownReason.MATERIAL_SUPPORT_UNKNOWN, "Reservoir wet mask differs from exact trial node set");
        computedFinite(preview.fillYears(), preview.spillingYears());
        if (preview.fillYears() < 0 || preview.spillingYears() < 0
                || Math.abs(preview.fillYears() + preview.spillingYears() - dt) > 4 * Math.ulp(dt))
            throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED, "Reservoir fill/spill phases do not span the actual trial interval");
        String routingIdentity = reservoirRoutingIdentity(mesh, survey, next, port, sill, work);
        String signature = NaturalDigests.digest("single-reservoir-routing-support-v2", model.fingerprint(), routingIdentity);
        if (state.reservoirTopologySignature != null && !state.reservoirTopologySignature.equals(signature))
            throw new Halt(UnknownReason.MATERIAL_SUPPORT_UNKNOWN, "Reservoir support or drainage changed from the previous accepted bed");
        double[] factors = new double[q.length];
        for (int i = 0; i < q.length; i++) {
            work.tick(); factors[i] = thresholdSqrt(mesh.nodes().get(i), q[i]);
        }
        q[focus] = 0; volumes[focus] = 0; factors[focus] = 0;
        // Sill rainfall has already followed its natural route into captured inflow.
        // Its only outgoing flow is the finite reservoir overflow.
        double spill = preview.spillCubicMetres(), rate = preview.spillRateCubicMetresPerSecond();
        q[sill] = spill / (dt * SECONDS_PER_YEAR); volumes[sill] = spill;
        factors[sill] = thresholdSqrt(mesh.nodes().get(sill), rate) * preview.spillingYears() / dt;
        next[sill] = receiver; port[sill] = -1;
        double distance = Math.hypot(mesh.nodes().get(sill).xMetres() - mesh.nodes().get(receiver).xMetres(),
                mesh.nodes().get(sill).zMetres() - mesh.nodes().get(receiver).zMetres());
        drop[sill] = state.surface(mesh, sill) - state.surface(mesh, receiver);
        slope[sill] = drop[sill] / distance;
        if (!(slope[sill] > 0))
            throw new Halt(UnknownReason.MATERIAL_SUPPORT_UNKNOWN, "Reservoir spill edge is not strictly descending to its receiver");
        var seen = new boolean[q.length]; int at = receiver;
        while (true) {
            work.tick();
            if (at == focus || at == sill || seen[at])
                throw new Halt(UnknownReason.MATERIAL_SUPPORT_UNKNOWN, "Reservoir spill route re-enters its source or cycles");
            seen[at] = true; double baseline = q[at];
            factors[at] = (thresholdSqrt(mesh.nodes().get(at), baseline) * preview.fillYears()
                    + thresholdSqrt(mesh.nodes().get(at), baseline + rate) * preview.spillingYears()) / dt;
            q[at] = physicalAdd(state, baseline, spill / (dt * SECONDS_PER_YEAR));
            volumes[at] = physicalAdd(state, volumes[at], spill);
            if (port[at] >= 0) break;
            if (next[at] < 0 || !(state.surface(mesh, at) > state.surface(mesh, next[at])))
                throw new Halt(UnknownReason.MATERIAL_SUPPORT_UNKNOWN, "Reservoir spill lacks a supported downhill path to an actual port");
            at = next[at];
        }
        return new Flow(next, port, slope, drop, q, order, rainfall, runoff, inflow, releases, volumes, factors, wet, preview, signature);
    }
    /**
     * Freeze only the surveyed basin, its protected outlet route, and sources
     * partitioned by their exact first basin-entry or overflow-route node.
     * Distinct basin entries remain protected because intermediate baseline
     * discharge and erosion factors can differ even with unchanged focus capture.
     * This preserves reservoir support, not equivalence of upstream dry erosion
     * or sediment histories under the first-order split material operators.
     */
    private static String reservoirRoutingIdentity(Mesh mesh, SparseSingleBasinReservoir.Survey survey,
                                                   int[] next, int[] port, int sill, Work work) {
        boolean[] basin = survey.basinNodes(), receiverRoute = survey.receiverRouteNodes();
        int n = next.length, unclassified = Integer.MIN_VALUE;
        int[] firstContact = new int[n], path = new int[n];
        Arrays.fill(firstContact, unclassified);
        for (int start = 0; start < n; start++) {
            work.tick();
            if (firstContact[start] != unclassified) continue;
            int depth = 0, at = start, contact;
            while (true) {
                work.tick();
                if (firstContact[at] != unclassified) {
                    contact = firstContact[at]; break;
                }
                if (basin[at]) { contact = at + 1; break; }
                if (receiverRoute[at]) { contact = -(at + 1); break; }
                path[depth++] = at;
                if (port[at] >= 0 || next[at] < 0) { contact = 0; break; }
                at = next[at];
                if (depth == n)
                    throw new Halt(UnknownReason.MATERIAL_SUPPORT_UNKNOWN,
                            "Reservoir source partition encountered a cycle in natural routing");
            }
            while (depth > 0) { work.tick(); firstContact[path[--depth]] = contact; }
            if (firstContact[start] == unclassified) firstContact[start] = contact;
        }
        var identity = new StringBuilder();
        for (int i = 0; i < n; i++) {
            work.tick(); identity.append(basin[i]).append('/').append(receiverRoute[i])
                    .append('/').append(firstContact[i]).append(',');
            if (basin[i] || receiverRoute[i] || i == sill) {
                identity.append(i).append('>')
                        .append(next[i] < 0 ? "none" : next[i]).append('/')
                        .append(port[i] < 0 ? "none" : port[i]).append(';');
            }
        }
        return identity.toString();
    }
    private static void requireSameReservoirRouting(Mesh mesh, Flow before, Flow after, String phase, Work work) {
        if (before.reservoirPreview() != null
                && !Objects.equals(before.reservoirTopologySignature(), after.reservoirTopologySignature())) {
            int changes = 0, first = -1;
            for (int i = 0; i < before.next().length; i++) {
                work.tick();
                if (before.next()[i] != after.next()[i] || before.port()[i] != after.port()[i]) {
                    changes++; if (first < 0) first = i;
                }
            }
            String detail = "Reservoir support or receiver changed during the uncommitted material trial: phase=" + phase
                    + " global_route_changes=" + changes;
            if (first >= 0) {
                String beforeReceiver = before.next()[first] < 0 ? "none" : mesh.nodes().get(before.next()[first]).id();
                String afterReceiver = after.next()[first] < 0 ? "none" : mesh.nodes().get(after.next()[first]).id();
                String beforePort = before.port()[first] < 0 ? "none" : mesh.ports().get(before.port()[first]).id();
                String afterPort = after.port()[first] < 0 ? "none" : mesh.ports().get(after.port()[first]).id();
                detail += " first_exposed_changed_node=" + mesh.nodes().get(first).id() + " before_receiver=" + beforeReceiver
                        + " after_receiver=" + afterReceiver + " before_port=" + beforePort + " after_port=" + afterPort;
                detail += "; exposed route change is not necessarily the signature mismatch cause";
            } else {
                detail += " no changed route in exposed final arrays; signature change not fully localized"
                        + "; identity protects surveyed basin/receiver membership, natural targets, and source partitions";
            }
            throw new Halt(UnknownReason.MATERIAL_SUPPORT_UNKNOWN, detail);
        }
    }
    private static double thresholdSqrt(Node node, double discharge) {
        return discharge <= node.parameters().minimumChannelDischargeCubicMetresPerSecond() ? 0 : Math.sqrt(discharge);
    }
    private static double erosionRate(Node node, Flow flow, int i) {
        if (flow.reservoirPreview() != null) {
            if (flow.submerged()[i]) return 0;
            double rate = node.parameters().streamErodibility() * flow.erosionDischargeFactor()[i] * flow.slope()[i];
            computedFinite(rate); return rate;
        }
        if (flow.discharge()[i] <= node.parameters().minimumChannelDischargeCubicMetresPerSecond()) return 0;
        double rate = node.parameters().streamErodibility() * Math.sqrt(flow.discharge()[i]) * flow.slope()[i];
        computedFinite(rate); return rate;
    }
    private static double channelStep(Mesh mesh, State state, Flow flow, Epoch epoch, Limits limits, Work work) {
        double dt = limits.maximumStepYears();
        if (!epoch.routesStreamSediment()) return dt;
        for (int i = 0; i < state.rock.length; i++) {
            work.tick(); double rate = erosionRate(mesh.nodes().get(i), flow, i);
            double allowedDepth = limits.cflFraction() * flow.drop()[i];
            if (epoch.processes().contains(Process.STREAM_SEDIMENT_REWORKING)
                    && state.sediment[i] / solidArea(mesh.nodes().get(i)) <= allowedDepth) continue;
            if (rate > 0) dt = Math.min(dt, allowedDepth / rate);
        }
        return dt;
    }
    private static void incise(Mesh mesh, State state, Flow flow, double dt, Epoch epoch,
                               int step, List<Transfer> transfers, Work work) {
        for (int i = 0; i < state.rock.length; i++) {
            work.tick(); Node node = mesh.nodes().get(i); double depth = erosionRate(node, flow, i) * dt;
            double sedimentDepth = Math.min(depth, state.sediment[i] / solidArea(node));
            // In a cover-only event unmet entrainment demand cannot cut the underlying rock.
            if (epoch.processes().contains(Process.STREAM_SEDIMENT_REWORKING)) depth = sedimentDepth;
            double oldSediment = state.sediment[i];
            double newSediment = oldSediment - Math.min(oldSediment, sedimentDepth * solidArea(node));
            double entrained = oldSediment - newSediment;
            double oldRock = state.rock[i], newRock = oldRock - (depth - sedimentDepth);
            double cut = (oldRock - newRock) * node.areaSquareMetres();
            if (state.geologicalRock != null && oldRock > newRock) {
                try {
                    var withdrawal = state.geologicalRock.withdraw(epoch.id(), step, node.id(), oldRock, newRock, work::tick, state.rockIdentities);
                    cut = withdrawal.solidM3();
                    state.geologicalWithdrawals = new SparseRockModel.Link(state.geologicalWithdrawals, withdrawal);
                } catch (IllegalArgumentException unsupported) {
                    throw new Halt(UnknownReason.MATERIAL_SUPPORT_UNKNOWN, unsupported.getMessage());
                }
            }
            computedFinite(depth, entrained, cut);
            if ((state.previousCheckpoint != null || state.reservoir != null)
                    && ((sedimentDepth > 0 && entrained == 0) || (depth > sedimentDepth && cut == 0)))
                throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED, "Positive incision is below representable inventory/geometry resolution");
            state.sediment[i] = newSediment;
            state.rock[i] = newRock;
            state.mobile[i] = physicalAdd(state, state.mobile[i], entrained + cut, "incision mobile storage");
            addDiagnostic(state, TransferKind.SEDIMENT_ENTRAINMENT, entrained, work);
            state.detached = physicalAdd(state, state.detached, cut, "incision detached bedrock total");
            transfer(transfers, epoch.id(), step, TransferKind.SEDIMENT_ENTRAINMENT, node.id(), node.id() + "/mobile", entrained);
            transfer(transfers, epoch.id(), step, TransferKind.BEDROCK_DETACHMENT, node.id(), node.id() + "/mobile", cut);
        }
    }
    private static void supply(Mesh mesh, State state, double dt, String epoch, int step,
                               List<Transfer> transfers, Work work) {
        var index = new HashMap<String, Integer>();
        for (int i = 0; i < mesh.nodes().size(); i++) { work.tick(); index.put(mesh.nodes().get(i).id(), i); }
        for (int k = 0; k < mesh.ports().size(); k++) {
            work.tick(); BoundaryPort port = mesh.ports().get(k);
            double oldInventory = state.remainingSources[k];
            double demand = port.sourceDeliveryCubicMetresPerYear() * dt;
            if ((state.previousCheckpoint != null || state.reservoir != null)
                    && oldInventory > 0 && port.sourceDeliveryCubicMetresPerYear() > 0 && demand == 0)
                throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED, "Positive finite solid-source delivery underflowed");
            double remaining = physicalAdd(state, oldInventory, -Math.min(oldInventory, demand));
            double volume = oldInventory - remaining;
            computedFinite(volume); int i = index.get(port.inside().nodeId());
            state.remainingSources[k] = remaining; state.mobile[i] = physicalAdd(state, state.mobile[i], volume);
            state.supplied = physicalAdd(state, state.supplied, volume);
            transfer(transfers, epoch, step, TransferKind.BOUNDARY_IMPORT, port.id(), port.inside().nodeId() + "/mobile", volume);
        }
    }
    private static void routeSediment(Mesh mesh, State state, Flow flow, Epoch epoch, double dt,
                                      String epochId, int step, List<Transfer> transfers, Work work) {
        for (int i : flow.descending()) {
            work.tick(); Node node = mesh.nodes().get(i); int next = flow.next()[i], portIndex = flow.port()[i];
            double capacity = 0;
            if (epoch.routesStreamSediment()
                    && (flow.submerged() == null || !flow.submerged()[i])) {
                double concentration = node.parameters().transportConcentration();
                if (portIndex >= 0) {
                    BoundaryPort p = mesh.ports().get(portIndex);
                    concentration = p.allowSolidExport() ? Math.min(concentration, p.exportTransportConcentration()) : 0;
                }
                capacity = concentration * flow.discharge()[i] * flow.slope()[i] * dt * SECONDS_PER_YEAR;
            }
            computedFinite(capacity); double moved = Math.min(state.mobile[i], capacity);
            if (next >= 0) {
                state.mobile[next] = physicalAdd(state, state.mobile[next], moved); state.mobile[i] = physicalAdd(state, state.mobile[i], -moved);
                transfer(transfers, epochId, step, TransferKind.STREAM_TRANSPORT, node.id(), mesh.nodes().get(next).id(), moved);
            } else if (portIndex >= 0) {
                state.mobile[i] = physicalAdd(state, state.mobile[i], -moved); state.exported = physicalAdd(state, state.exported, moved);
                transfer(transfers, epochId, step, TransferKind.BOUNDARY_EXPORT, node.id(), mesh.ports().get(portIndex).id(), moved);
            }
            double deposited = state.mobile[i]; state.sediment[i] = physicalAdd(state, state.sediment[i], deposited); state.mobile[i] = 0;
            addDiagnostic(state, TransferKind.DEPOSITION, deposited, work);
            transfer(transfers, epochId, step, TransferKind.DEPOSITION, node.id() + "/mobile", node.id(), deposited);
        }
    }
    private static void accountWater(Mesh mesh, State state, Flow flow, Epoch epoch, double dt, int step, Work work) {
        double seconds = dt * SECONDS_PER_YEAR; computedFinite(seconds);
        state.rain = physicalAdd(state, state.rain, flow.rainfallRate() * seconds); state.runoff = physicalAdd(state, state.runoff, flow.runoffRate() * seconds);
        state.nonRunoff = physicalAdd(state, state.nonRunoff, (flow.rainfallRate() - flow.runoffRate()) * seconds);
        state.boundaryInflow = physicalAdd(state, state.boundaryInflow, flow.boundaryInflowRate() * seconds);
        if (flow.reservoirPreview() != null) {
            accountReservoirWater(mesh, state, flow, epoch, dt, step, work);
            return;
        }
        for (int i = 0; i < mesh.nodes().size(); i++) {
            double released = flow.releasedWaterVolumes()[i];
            if (released > 0) {
                double before = state.retainedWater[i], after = before - released;
                if (after < 0 || after == before) throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED, "Finite stored-water debit is not representable");
                state.retainedWater[i] = after; state.releasedWater = physicalAdd(state, state.releasedWater, released);
                state.waterTransfers.add(new WaterTransfer(epoch.id(), step, WaterTransferKind.STORED_RELEASE,
                        mesh.nodes().get(i).id(), mesh.nodes().get(i).id() + "/flow", released));
            }
        }
        for (int i = 0; i < mesh.nodes().size(); i++) {
            work.tick(); double volume = state.previousCheckpoint == null ? flow.discharge()[i] * seconds : flow.routedWaterVolumes()[i];
            if (flow.port()[i] >= 0) {
                state.waterExport = physicalAdd(state, state.waterExport, volume);
                if (state.previousCheckpoint != null && volume > 0) state.waterTransfers.add(new WaterTransfer(epoch.id(), step,
                        WaterTransferKind.BOUNDARY_EXPORT, mesh.nodes().get(i).id() + "/flow", mesh.ports().get(flow.port()[i]).id(), volume));
            } else if (flow.next()[i] < 0) {
                state.retainedWater[i] = physicalAdd(state, state.retainedWater[i], volume);
                if (state.previousCheckpoint != null && volume > 0) state.waterTransfers.add(new WaterTransfer(epoch.id(), step,
                        WaterTransferKind.ROUTED_STORAGE, mesh.nodes().get(i).id() + "/flow", mesh.nodes().get(i).id(), volume));
            }
        }
    }
    private static void accountReservoirWater(Mesh mesh, State state, Flow flow, Epoch epoch,
                                               double dt, int step, Work work) {
        var preview = flow.reservoirPreview(); int focus = state.reservoir.focusIndex();
        int sill = state.reservoir.spillIndex(), receiver = state.reservoir.receiverIndex();
        var wetIds = new ArrayList<String>();
        for (int i = 0; i < mesh.nodes().size(); i++) {
            work.tick();
            if (flow.submerged()[i]) wetIds.add(mesh.nodes().get(i).id());
            if (flow.port()[i] >= 0) {
                double volume = flow.routedWaterVolumes()[i];
                state.waterExport = physicalAdd(state, state.waterExport, volume);
                if (volume > 0) state.waterTransfers.add(new WaterTransfer(epoch.id(), step,
                        WaterTransferKind.BOUNDARY_EXPORT, mesh.nodes().get(i).id() + "/flow",
                        mesh.ports().get(flow.port()[i]).id(), volume));
            } else if (flow.next()[i] < 0 && i != focus && flow.routedWaterVolumes()[i] != 0)
                throw new Halt(UnknownReason.MATERIAL_SUPPORT_UNKNOWN, "Unaccounted water reaches a second internal sink");
        }
        state.retainedWater[focus] = preview.storedCubicMetres();
        state.reservoirTopologySignature = flow.reservoirTopologySignature();
        if (preview.inputCubicMetres() > 0) state.waterTransfers.add(new WaterTransfer(epoch.id(), step,
                WaterTransferKind.RESERVOIR_CAPTURE, mesh.nodes().get(focus).id() + "/flow",
                mesh.nodes().get(focus).id(), preview.inputCubicMetres()));
        if (preview.spillCubicMetres() > 0) state.waterTransfers.add(new WaterTransfer(epoch.id(), step,
                WaterTransferKind.RESERVOIR_SPILL, mesh.nodes().get(sill).id(), mesh.nodes().get(receiver).id(), preview.spillCubicMetres()));
        work.consume(1L + wetIds.size());
        state.reservoirSteps.add(new ReservoirStep(epoch.id(), step, dt, preview.inputCubicMetres(), preview.priorStoredCubicMetres(),
                preview.storedCubicMetres(), preview.spillCubicMetres(), preview.headYMetres(), preview.fillYears(), preview.spillingYears(),
                wetIds, mesh.nodes().get(receiver).id(), preview.geometryFingerprint()));
    }
    private static void validateState(Mesh mesh, State state, Limits limits, Work work) {
        for (int i = 0; i < state.rock.length; i++) {
            work.tick(); computedFinite(state.rock[i], state.sediment[i], state.mobile[i], state.retainedWater[i], state.surface(mesh, i));
            if (state.sediment[i] < 0 || state.mobile[i] < 0 || state.retainedWater[i] < 0)
                throw new Halt(UnknownReason.NONFINITE_OR_UNBALANCED, "Negative physical inventory");
            if (state.rock[i] < mesh.context().world().naturalMinY() || state.surface(mesh, i) > mesh.context().world().naturalMaxY())
                throw new Halt(UnknownReason.ENVELOPE_EXCEEDED, "Executed geometry exceeded fixed envelope; not clipped");
        }
        for (double source : state.remainingSources) { work.tick(); computedFinite(source); if (source < 0) throw new Halt(UnknownReason.NONFINITE_OR_UNBALANCED, "Overdrawn source"); }
        SolidBalance solid = solidBalance(mesh, state); WaterBalance water = waterBalance(state);
        computedFinite(solid.initialSedimentCubicMetres(), solid.detachedBedrockCubicMetres(), solid.entrainedSedimentCubicMetres(),
                solid.suppliedSourceCubicMetres(), solid.remainingSourceCubicMetres(), solid.depositedCubicMetres(),
                solid.hillslopeTransferredCubicMetres(), solid.exportedCubicMetres(), solid.finalSedimentCubicMetres(),
                solid.mobileStorageCubicMetres(), solid.residualCubicMetres(), water.rainfallCubicMetres(),
                water.nonRunoffCubicMetres(), water.runoffCubicMetres(), water.boundaryInflowCubicMetres(),
                water.outletExportCubicMetres(), water.retainedRunoffCubicMetres(), water.residualCubicMetres());
        double solidScale = Math.max(solid.initialSedimentCubicMetres() + solid.detachedBedrockCubicMetres() + solid.suppliedSourceCubicMetres(),
                solid.finalSedimentCubicMetres() + solid.mobileStorageCubicMetres() + solid.exportedCubicMetres());
        double waterScale = water.rainfallCubicMetres() + water.boundaryInflowCubicMetres();
        if (!close(solid.residualCubicMetres(), solidScale, limits.relativeBalanceTolerance())
                || !close(water.residualCubicMetres(), waterScale, limits.relativeBalanceTolerance()))
            throw new Halt(UnknownReason.NONFINITE_OR_UNBALANCED, "Finite solid/water inventories failed balance closure");
    }
    private static SolidBalance solidBalance(Mesh mesh, State state) {
        double initial = 0, sediment = 0, mobile = 0, remaining = 0;
        for (int i = 0; i < mesh.nodes().size(); i++) {
            initial += state.initialSediment[i] + state.initialMobile[i]; sediment += state.sediment[i]; mobile += state.mobile[i];
        }
        for (double source : state.remainingSources) remaining += source;
        double residual = initial + state.detached + state.supplied - sediment - mobile - state.exported;
        return new SolidBalance(initial, state.detached, state.entrained, state.supplied, remaining,
                state.deposited, state.diffused, state.exported, sediment, mobile, residual);
    }
    private static WaterBalance waterBalance(State state) {
        double retained = 0; for (double volume : state.retainedWater) retained += volume;
        return new WaterBalance(state.rain, state.nonRunoff, state.runoff, state.boundaryInflow, state.waterExport,
                retained, sum(state.initialWater) + state.rain + state.boundaryInflow - state.nonRunoff - state.waterExport - retained);
    }
    private static double sum(double[] values) { double sum = 0; for (double value : values) sum += value; return sum; }
    /** Derived transfer totals do not fund inventory or participate in balance closure. */
    private static void addDiagnostic(State state, TransferKind kind, double delta, Work work) {
        if (state.previousCheckpoint == null && state.reservoir == null) {
            switch (kind) {
                case SEDIMENT_ENTRAINMENT -> state.entrained = physicalAdd(state, state.entrained, delta);
                case DEPOSITION -> state.deposited = physicalAdd(state, state.deposited, delta);
                case HILLSLOPE -> state.diffused = physicalAdd(state, state.diffused, delta);
                default -> throw new IllegalArgumentException("Not a derived diagnostic transfer kind");
            }
            return;
        }
        work.tick(); computedFinite(delta);
        var previous = switch (kind) {
            case SEDIMENT_ENTRAINMENT -> state.exactEntrained;
            case DEPOSITION -> state.exactDeposited;
            case HILLSLOPE -> state.exactDiffused;
            default -> throw new IllegalArgumentException("Not a derived diagnostic transfer kind");
        };
        // Retain every represented transfer across accepted trials, including
        // increments smaller than the current diagnostic double's ULP.
        var exact = previous.add(new java.math.BigDecimal(delta));
        double reported = exact.doubleValue();
        if (!Double.isFinite(reported))
            throw new Halt(UnknownReason.NONFINITE_OR_UNBALANCED, "Nonfinite cumulative diagnostic total: kind=" + kind);
        switch (kind) {
            case SEDIMENT_ENTRAINMENT -> { state.exactEntrained = exact; state.entrained = reported; }
            case DEPOSITION -> { state.exactDeposited = exact; state.deposited = reported; }
            case HILLSLOPE -> { state.exactDiffused = exact; state.diffused = reported; }
            default -> throw new IllegalArgumentException("Not a derived diagnostic transfer kind");
        }
    }
    private static double physicalAdd(State state, double base, double delta) {
        return physicalAdd(state, base, delta, "inventory");
    }
    private static double physicalAdd(State state, double base, double delta, String operation) {
        double value = base + delta;
        if (state.previousCheckpoint != null || state.reservoir != null) {
            computedFinite(value);
            if (delta != 0 && value == base) {
                String caller = StackWalker.getInstance().walk(frames -> frames
                        .filter(frame -> !frame.getMethodName().equals("physicalAdd"))
                        .findFirst().map(frame -> frame.getMethodName() + ":" + frame.getLineNumber()).orElse("unknown"));
                throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED,
                        "Continuation inventory change is below representable resolution: operation=" + operation
                                + " caller=" + caller + " base=" + base + " delta=" + delta);
            }
        }
        return value;
    }
    private static List<NodeState> initialSnapshot(Mesh mesh, State state) {
        var nodes = new ArrayList<NodeState>();
        for (int i = 0; i < mesh.nodes().size(); i++) {
            Node n = mesh.nodes().get(i);
            nodes.add(new NodeState(n.id(), n.xMetres(), n.zMetres(), n.areaSquareMetres(), state.initialRock[i],
                    state.initialSediment[i] / solidArea(n), n.porosity(), state.initialMobile[i], state.initialWater[i]));
        }
        return List.copyOf(nodes);
    }
    private static List<NodeState> snapshot(Mesh mesh, State state) {
        var nodes = new ArrayList<NodeState>();
        for (int i = 0; i < mesh.nodes().size(); i++) {
            Node n = mesh.nodes().get(i);
            nodes.add(new NodeState(n.id(), n.xMetres(), n.zMetres(), n.areaSquareMetres(), state.rock[i],
                    state.sediment[i] / solidArea(n), n.porosity(), state.mobile[i], state.retainedWater[i]));
        }
        return List.copyOf(nodes);
    }
    private static void transfer(List<Transfer> transfers, String epoch, int step, TransferKind kind,
                                 String from, String to, double solid) {
        if (solid > 0) transfers.add(new Transfer(epoch, step, kind, from, to, solid));
    }
    private static double solidArea(Node n) { return n.areaSquareMetres() * (1 - n.porosity()); }
    private static double distance(Endpoint a, Endpoint b) { return Math.hypot(a.xMetres() - b.xMetres(), a.zMetres() - b.zMetres()); }
    private static double nonnegativeRoundoff(double value) {
        if (value >= 0) return value;
        if (value >= -1e-10) return 0;
        throw new Halt(UnknownReason.NONFINITE_OR_UNBALANCED, "Negative stock beyond roundoff");
    }
    private static boolean close(double residual, double scale, double tolerance) {
        return Math.abs(residual) <= 1e-9 + tolerance * Math.max(1, scale);
    }
    private static void requireEnvelope(Context context, double... heights) {
        finite(heights);
        for (double y : heights) if (y < context.world().naturalMinY() || y > context.world().naturalMaxY())
            throw new IllegalArgumentException("Input elevation outside fixed scientific envelope");
    }
    private static void computedFinite(double... values) {
        for (double value : values) if (!Double.isFinite(value))
            throw new Halt(UnknownReason.NONFINITE_OR_UNBALANCED, "Nonfinite calculated physical quantity");
    }
    private static void finite(double... values) {
        for (double value : values) if (!Double.isFinite(value)) throw new IllegalArgumentException("Nonfinite physical input");
    }
    private static void nonnegative(double... values) {
        finite(values); for (double value : values) if (value < 0) throw new IllegalArgumentException("Negative physical input");
    }
    private static void text(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing stable physical identity/evidence");
    }
    private static <T> List<T> sortedUnique(List<T> input, java.util.function.Function<T, String> key) {
        var map = new TreeMap<String, T>();
        for (T value : input) if (map.putIfAbsent(key.apply(Objects.requireNonNull(value)), value) != null)
            throw new IllegalArgumentException("Repeated physical identity");
        return List.copyOf(map.values());
    }
}
