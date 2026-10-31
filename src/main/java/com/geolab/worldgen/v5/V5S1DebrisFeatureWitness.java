package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Edge;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Mesh;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.NodeState;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.RoutingEdge;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Transfer;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind;
import com.geolab.worldgen.natural.SparseHistoryReconstruction.BasisWeight;
import com.geolab.worldgen.natural.SparseHistoryReconstruction.PointBasis;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Bounded observation of existing dry-failure/TALUS inventory transfers. This identifies
 * transport/apron candidates; it does not claim a cone, rockfall or runout
 * process. The interval starts before the actual failure epoch and ends at the
 * final history state, including any subsequent fluvial reworking.
 */
public final class V5S1DebrisFeatureWitness {
    public static final String VERSION = "v5-s1-debris-feature-witness-v5";
    private static final String TRANSFER_RECEIPT_VERSION = "v5-s1-talus-transfer-receipt-v1";

    /** Exact directed history event; this is evidence, not authority to replay the transfer. */
    public static final class TalusTransferReceipt {
        private final String sceneFingerprint, historyFingerprint, meshFingerprint, talusFingerprint;
        private final int transferIndex, step;
        private final String epochId, fromNodeId, toNodeId, fingerprint;
        private final double solidCubicMetres;

        private TalusTransferReceipt(String sceneFingerprint, String historyFingerprint,
                                     String meshFingerprint, String talusFingerprint, int transferIndex,
                                     String epochId, int step, String fromNodeId, String toNodeId,
                                     double solidCubicMetres) {
            this.sceneFingerprint = Objects.requireNonNull(sceneFingerprint);
            this.historyFingerprint = Objects.requireNonNull(historyFingerprint);
            this.meshFingerprint = Objects.requireNonNull(meshFingerprint);
            this.talusFingerprint = Objects.requireNonNull(talusFingerprint);
            if (transferIndex < 0 || step < 0 || epochId == null || epochId.isBlank()
                    || fromNodeId == null || fromNodeId.isBlank() || toNodeId == null || toNodeId.isBlank()
                    || fromNodeId.equals(toNodeId) || !finite(solidCubicMetres) || solidCubicMetres <= 0)
                throw new IllegalArgumentException("Invalid directed TALUS history receipt");
            this.transferIndex = transferIndex;
            this.epochId = epochId;
            this.step = step;
            this.fromNodeId = fromNodeId;
            this.toNodeId = toNodeId;
            this.solidCubicMetres = solidCubicMetres;
            this.fingerprint = com.geolab.worldgen.geology.GeologicalHistory.digest(
                    TRANSFER_RECEIPT_VERSION, sceneFingerprint, historyFingerprint, meshFingerprint,
                    talusFingerprint, Integer.toString(transferIndex), epochId, Integer.toString(step),
                    fromNodeId, toNodeId, Double.toHexString(solidCubicMetres));
        }

        public String sceneFingerprint() { return sceneFingerprint; }
        public String historyFingerprint() { return historyFingerprint; }
        public String meshFingerprint() { return meshFingerprint; }
        public String talusFingerprint() { return talusFingerprint; }
        /** Zero-based position in the immutable history transfer list. */
        public int transferIndex() { return transferIndex; }
        public String epochId() { return epochId; }
        public int step() { return step; }
        public String fromNodeId() { return fromNodeId; }
        public String toNodeId() { return toNodeId; }
        public double solidCubicMetres() { return solidCubicMetres; }
        public String fingerprint() { return fingerprint; }
    }

    public record NodeLedger(String nodeId, double outgoingSolidCubicMetres,
                             double incomingSolidCubicMetres, double netInputSolidCubicMetres,
                             double retainedFailureSolidCubicMetres,
                             boolean ledgerReceiverCandidate, boolean nativeSedimentProjected,
                             boolean candidateApronOrWallFoot) {
        public NodeLedger {
            Objects.requireNonNull(nodeId);
            if (!finite(outgoingSolidCubicMetres) || !finite(incomingSolidCubicMetres)
                    || !finite(netInputSolidCubicMetres) || !finite(retainedFailureSolidCubicMetres)
                    || outgoingSolidCubicMetres < 0 || incomingSolidCubicMetres < 0
                    || retainedFailureSolidCubicMetres < 0)
                throw new IllegalArgumentException("Invalid debris witness node ledger");
        }
    }

    public record Corridor(int componentId, List<String> nodeIds,
                           double transferredSolidCubicMetres,
                           List<String> candidateReceiverIds) {
        public Corridor {
            nodeIds = List.copyOf(nodeIds);
            candidateReceiverIds = List.copyOf(candidateReceiverIds);
            if (componentId < 0 || nodeIds.isEmpty() || !finite(transferredSolidCubicMetres)
                    || transferredSolidCubicMetres <= 0)
                throw new IllegalArgumentException("Invalid debris witness component");
        }
    }

    /** Point interpolation from pre-failure to final history, not a voxel material allocation. */
    public record SurfaceProfile(String triangleId, List<BasisWeight> weights,
                                 double beforeSurfaceYMetres, double afterSurfaceYMetres) {
        public SurfaceProfile {
            Objects.requireNonNull(triangleId);
            weights = List.copyOf(weights);
            if (triangleId.isBlank() || weights.size() != 3
                    || weights.stream().anyMatch(w -> w.nodeId() == null || !finite(w.weight()))
                    || Math.abs(weights.stream().mapToDouble(BasisWeight::weight).sum() - 1) > 1e-9
                    || !finite(beforeSurfaceYMetres) || !finite(afterSurfaceYMetres)
                    || Math.floor(beforeSurfaceYMetres) < Integer.MIN_VALUE
                    || Math.floor(beforeSurfaceYMetres) > Integer.MAX_VALUE
                    || Math.floor(afterSurfaceYMetres) < Integer.MIN_VALUE
                    || Math.floor(afterSurfaceYMetres) > Integer.MAX_VALUE)
                throw new IllegalArgumentException("Invalid debris point surface profile");
        }
        public double surfaceChangeMetres() { return afterSurfaceYMetres - beforeSurfaceYMetres; }
        public int beforeSurfaceY() { return (int) Math.floor(beforeSurfaceYMetres); }
        public int afterSurfaceY() { return (int) Math.floor(afterSurfaceYMetres); }
        public long integerSurfaceChange() { return (long) afterSurfaceY() - beforeSurfaceY(); }
    }

    /**
     * A G2 column point in the receiver's barycentric dual, with its centred
     * world coordinate. This is an observation site, not a claim that a whole
     * gravel voxel consists exclusively of that node's TALUS contribution.
     */
    public record ProjectionSite(String nodeId, int componentId, int localX, int localZ,
                                 int worldX, int worldZ, int surfaceY, int snowLayers,
                                 SurfaceProfile profile) {
        public ProjectionSite {
            Objects.requireNonNull(nodeId);
            Objects.requireNonNull(profile);
            if (componentId < 0 || localX < 0 || localZ < 0 || snowLayers < 0 || snowLayers > 8
                    || profile.afterSurfaceY() != surfaceY)
                throw new IllegalArgumentException("Invalid debris projection site");
        }
    }

    private final String sceneFingerprint, historyFingerprint, meshFingerprint, talusFingerprint, fingerprint;
    private final double toleranceMetres;
    private final Map<String, NodeLedger> ledger;
    private final List<Corridor> corridors;
    private final List<TalusTransferReceipt> talusTransferReceipts;
    private final List<String> projectionOmissionIds;
    private final List<ProjectionSite> projectionSites;

    private V5S1DebrisFeatureWitness(String sceneFingerprint, String historyFingerprint,
                                     String meshFingerprint, String talusFingerprint,
                                     double toleranceMetres, Map<String, NodeLedger> ledger,
                                     List<Corridor> corridors, List<TalusTransferReceipt> talusTransferReceipts,
                                     List<String> projectionOmissionIds,
                                     List<ProjectionSite> projectionSites) {
        this.sceneFingerprint = Objects.requireNonNull(sceneFingerprint);
        this.historyFingerprint = Objects.requireNonNull(historyFingerprint);
        this.meshFingerprint = Objects.requireNonNull(meshFingerprint);
        this.talusFingerprint = Objects.requireNonNull(talusFingerprint);
        this.toleranceMetres = toleranceMetres;
        this.ledger = Collections.unmodifiableMap(new TreeMap<>(ledger));
        this.corridors = List.copyOf(corridors);
        this.talusTransferReceipts = List.copyOf(talusTransferReceipts);
        int previousTransferIndex = -1;
        for (TalusTransferReceipt receipt : this.talusTransferReceipts) {
            if (!receipt.sceneFingerprint().equals(sceneFingerprint)
                    || !receipt.historyFingerprint().equals(historyFingerprint)
                    || !receipt.meshFingerprint().equals(meshFingerprint)
                    || !receipt.talusFingerprint().equals(talusFingerprint)
                    || receipt.transferIndex() <= previousTransferIndex)
                throw new IllegalArgumentException("Foreign, repeated, or unordered TALUS transfer receipt");
            previousTransferIndex = receipt.transferIndex();
        }
        this.projectionOmissionIds = List.copyOf(projectionOmissionIds);
        this.projectionSites = List.copyOf(projectionSites);
        this.fingerprint = com.geolab.worldgen.geology.GeologicalHistory.digest(VERSION,
                sceneFingerprint, historyFingerprint, meshFingerprint, talusFingerprint,
                Double.toHexString(toleranceMetres), this.ledger.toString(), this.corridors.toString(),
                this.talusTransferReceipts.stream().map(TalusTransferReceipt::fingerprint).toList().toString(),
                this.projectionOmissionIds.toString(), this.projectionSites.toString());
    }

    public static V5S1DebrisFeatureWitness compile(V5S1Scene scene) {
        Objects.requireNonNull(scene);
        SparseLandscapeEvolution.Result history = scene.history();
        history.requireComplete();
        Mesh mesh = V5S1SceneGenerator.initialMeshForModel(history.context().parentId(), scene.request());
        String expectedTalus = V5S1SceneGenerator.talus(mesh).fingerprint();
        if (history.talusModel().isEmpty() || !expectedTalus.equals(history.talusModel().orElseThrow().fingerprint()))
            throw new IllegalArgumentException("Debris witness requires the scene talus constitutive model");
        if (!history.meshFingerprint().equals(mesh.fingerprint()))
            throw new IllegalArgumentException("Debris witness requires the scene mesh fingerprint");
        V5S1DebrisFeatureWitness witness = compile(scene.fingerprint(), history, mesh, expectedTalus, 1e-7);
        return witness.withNativeProjection(scene);
    }

    public static V5S1DebrisFeatureWitness compile(String sceneFingerprint,
                                                     SparseLandscapeEvolution.Result history,
                                                     Mesh mesh, String expectedTalusFingerprint,
                                                     double toleranceMetres) {
        Objects.requireNonNull(sceneFingerprint);
        Objects.requireNonNull(history);
        Objects.requireNonNull(mesh);
        Objects.requireNonNull(expectedTalusFingerprint);
        if (!finite(toleranceMetres) || toleranceMetres <= 0 || toleranceMetres > 1)
            throw new IllegalArgumentException("Invalid debris witness tolerance");
        history.requireComplete();
        if (!history.meshFingerprint().equals(mesh.fingerprint()))
            throw new IllegalArgumentException("Foreign debris witness mesh");
        if (history.talusModel().isEmpty()
                || !expectedTalusFingerprint.equals(history.talusModel().orElseThrow().fingerprint()))
            throw new IllegalArgumentException("Foreign or missing debris constitutive model");
        if (history.transfers().size() > 1_000_000)
            throw new IllegalArgumentException("Debris witness transfer work bound exceeded");

        Map<String, NodeState> finalNodes = new TreeMap<>();
        history.nodes().forEach(node -> finalNodes.put(node.id(), node));
        ObservationInterval interval = observationInterval(history);
        Map<String, NodeState> beforeNodes = interval.before();
        Map<String, Double> outgoing = new HashMap<>(), incoming = new HashMap<>();
        Map<String, Double> rockCuts = new HashMap<>(), mobileNet = new HashMap<>();
        Map<String, Double> sediment = new HashMap<>(), retained = new HashMap<>();
        beforeNodes.values().forEach(node -> sediment.put(node.id(), node.sedimentSolidCubicMetres()));
        Map<String, SparseLandscapeEvolution.BoundaryPort> ports = new HashMap<>();
        mesh.ports().forEach(port -> ports.put(port.id(), port));
        Map<String, Set<String>> graph = new HashMap<>();
        List<Transfer> talus = new ArrayList<>();
        List<TalusTransferReceipt> talusReceipts = new ArrayList<>();
        for (int transferIndex = 0; transferIndex < history.transfers().size(); transferIndex++) {
            Transfer transfer = history.transfers().get(transferIndex);
            if (transfer.kind() == TransferKind.BOUNDARY_IMPORT)
                throw new IllegalArgumentException("Debris witness rejects external solid import");
            if (!interval.epochIds().contains(transfer.epochId())) continue;
            String from = transfer.fromId(), to = transfer.toId();
            double volume = transfer.solidCubicMetres();
            if (!(volume > 0) || !finite(volume) || transfer.kind() == null)
                throw new IllegalArgumentException("Invalid debris interval transfer");
            switch (transfer.kind()) {
                case TALUS, HILLSLOPE, BEDROCK_SLOPE_FAILURE -> {
                    requireNode(finalNodes, from); requireNode(finalNodes, to);
                    if (from.equals(to)) throw new IllegalArgumentException("Self debris transfer");
                    if (transfer.kind() == TransferKind.BEDROCK_SLOPE_FAILURE) {
                        rockCuts.merge(from, volume, Double::sum);
                        retained.merge(to, volume, Double::sum);
                    } else {
                        outgoing.merge(from, volume, Double::sum);
                        moveRetained(sediment, retained, from, to, volume,
                                transfer.kind() == TransferKind.TALUS);
                        sediment.merge(from, -volume, Double::sum);
                    }
                    incoming.merge(to, volume, Double::sum);
                    sediment.merge(to, volume, Double::sum);
                }
                case SEDIMENT_ENTRAINMENT, BEDROCK_DETACHMENT -> {
                    requireNode(finalNodes, from);
                    if (!to.equals(from + "/mobile")) throw new IllegalArgumentException("Foreign mobile receiver");
                    mobileNet.merge(from, volume, Double::sum);
                    if (transfer.kind() == TransferKind.BEDROCK_DETACHMENT)
                        rockCuts.merge(from, volume, Double::sum);
                    else {
                        outgoing.merge(from, volume, Double::sum);
                        moveRetained(sediment, retained, from, from, volume, false);
                        sediment.merge(from, -volume, Double::sum);
                    }
                }
                case STREAM_TRANSPORT -> {
                    requireNode(finalNodes, from); requireNode(finalNodes, to);
                    if (from.equals(to)) throw new IllegalArgumentException("Self mobile transfer");
                    mobileNet.merge(from, -volume, Double::sum);
                    mobileNet.merge(to, volume, Double::sum);
                }
                case DEPOSITION -> {
                    requireNode(finalNodes, to);
                    if (!from.equals(to + "/mobile")) throw new IllegalArgumentException("Foreign mobile donor");
                    mobileNet.merge(to, -volume, Double::sum);
                    incoming.merge(to, volume, Double::sum);
                    sediment.merge(to, volume, Double::sum);
                }
                case BOUNDARY_EXPORT -> {
                    requireNode(finalNodes, from);
                    var port = ports.get(to);
                    if (port == null || !port.allowSolidExport() || !port.inside().nodeId().equals(from))
                        throw new IllegalArgumentException("Foreign debris interval export");
                    mobileNet.merge(from, -volume, Double::sum);
                }
                case REGOLITH_PRODUCTION -> {
                    requireNode(finalNodes, to);
                    if (!from.equals(to + "/bedrock")) throw new IllegalArgumentException("Foreign regolith donor");
                    rockCuts.merge(to, volume, Double::sum);
                    incoming.merge(to, volume, Double::sum);
                    sediment.merge(to, volume, Double::sum);
                }
                case BOUNDARY_IMPORT -> throw new IllegalArgumentException("External solid import");
            }
            if (transfer.kind() == TransferKind.TALUS || transfer.kind() == TransferKind.BEDROCK_SLOPE_FAILURE) {
                talus.add(transfer);
                graph.computeIfAbsent(transfer.fromId(), ignored -> new TreeSet<>()).add(transfer.toId());
                graph.computeIfAbsent(transfer.toId(), ignored -> new TreeSet<>()).add(transfer.fromId());
            }
            if (transfer.kind() == TransferKind.TALUS)
                talusReceipts.add(new TalusTransferReceipt(sceneFingerprint, history.fingerprint(),
                        mesh.fingerprint(), expectedTalusFingerprint, transferIndex, transfer.epochId(),
                        transfer.step(), transfer.fromId(), transfer.toId(), transfer.solidCubicMetres()));
        }
        if (talus.isEmpty()) throw new IllegalArgumentException("Debris witness requires TALUS transfers");
        validateIntervalClosure(beforeNodes, finalNodes, outgoing, incoming, rockCuts, mobileNet, toleranceMetres);
        validateStable(mesh, finalNodes, history.talusModel().orElseThrow(), toleranceMetres);

        Map<String, NodeLedger> ledgers = new TreeMap<>();
        for (NodeState node : finalNodes.values()) {
            double out = outgoing.getOrDefault(node.id(), 0.0);
            double in = incoming.getOrDefault(node.id(), 0.0);
            double net = in - out;
            double retainedStock = retained.getOrDefault(node.id(), 0.0);
            if (retainedStock > node.sedimentSolidCubicMetres() + toleranceMetres)
                throw new IllegalArgumentException("Retained debris exceeds final sediment at " + node.id());
            retainedStock = Math.min(retainedStock, node.sedimentSolidCubicMetres());
            boolean ledgerCandidate = graph.containsKey(node.id()) && net > toleranceMetres
                    && retainedStock > toleranceMetres;
            ledgers.put(node.id(), new NodeLedger(node.id(), out, in, net, retainedStock, ledgerCandidate, false, false));
        }
        List<Corridor> corridors = components(graph, ledgers, talus, toleranceMetres);
        return new V5S1DebrisFeatureWitness(sceneFingerprint, history.fingerprint(),
                mesh.fingerprint(), expectedTalusFingerprint, toleranceMetres, ledgers, corridors,
                talusReceipts, List.of(), List.of());
    }

    public String sceneFingerprint() { return sceneFingerprint; }
    public String historyFingerprint() { return historyFingerprint; }
    public String meshFingerprint() { return meshFingerprint; }
    public String talusFingerprint() { return talusFingerprint; }
    public String fingerprint() { return fingerprint; }
    public double toleranceMetres() { return toleranceMetres; }
    public Map<String, NodeLedger> ledger() { return ledger; }
    public List<Corridor> corridors() { return corridors; }
    /** Directed TALUS events copied from the bound history without path or lineage inference. */
    public List<TalusTransferReceipt> talusTransferReceipts() { return talusTransferReceipts; }
    public List<String> projectionOmissionIds() { return projectionOmissionIds; }
    /** Positive-net corridor stocks excluded because their conservative failure-debris balance was depleted. */
    public List<String> retentionOmissionIds() {
        return corridors.stream().flatMap(c -> c.nodeIds().stream()).distinct().sorted()
                .filter(id -> ledger.get(id).netInputSolidCubicMetres() > toleranceMetres
                        && ledger.get(id).retainedFailureSolidCubicMetres() <= toleranceMetres).toList();
    }
    public List<ProjectionSite> projectionSites() { return projectionSites; }
    public List<String> candidateApronOrWallFootIds() {
        return ledger.values().stream().filter(NodeLedger::candidateApronOrWallFoot)
                .map(NodeLedger::nodeId).toList();
    }
    public List<String> ledgerReceiverCandidateIds() {
        return ledger.values().stream().filter(NodeLedger::ledgerReceiverCandidate)
                .map(NodeLedger::nodeId).toList();
    }

    /** G2 projection evidence; actual native blocks require a separate world read. */
    private V5S1DebrisFeatureWitness withNativeProjection(V5S1Scene scene) {
        if (!scene.fingerprint().equals(sceneFingerprint)) throw new IllegalArgumentException("Foreign debris scene");
        Map<String, NodeLedger> projectedLedger = new TreeMap<>();
        List<String> omissions = new ArrayList<>();
        List<ProjectionSite> sites = new ArrayList<>();
        Map<String, NodeState> before = observationInterval(scene.history()).before();
        Map<String, NodeState> after = new HashMap<>();
        scene.history().nodes().forEach(node -> after.put(node.id(), node));
        Map<String, Integer> componentIds = new HashMap<>();
        for (Corridor corridor : corridors)
            for (String nodeId : corridor.nodeIds()) componentIds.put(nodeId, corridor.componentId());
        int maxX = V5S1BlockMapper.extentBlocks(scene.request().width(), scene.request().cellSizeMetres());
        int maxZ = V5S1BlockMapper.extentBlocks(scene.request().depth(), scene.request().cellSizeMetres());
        for (NodeLedger current : ledger.values()) {
            String id = current.nodeId();
            boolean nativeProjected = false;
            if (current.ledgerReceiverCandidate()) {
                SparseLandscapeEvolution.NodeState node = scene.history().node(id);
                int centreX = (int) Math.round(node.xMetres());
                int centreZ = (int) Math.round(node.zMetres());
                // This rectangle is only a broad phase. The largest original
                // triangle basis weight selects its actual barycentric dual.
                // A neighbour's gravel column cannot certify this receiver.
                int radius = Math.max(1, (int) Math.ceil(scene.request().cellSizeMetres() / 2));
                for (int z = Math.max(0, centreZ - radius); z <= Math.min(maxZ, centreZ + radius) && !nativeProjected; z++) {
                    for (int x = Math.max(0, centreX - radius); x <= Math.min(maxX, centreX + radius); x++) {
                        var basis = scene.reconstruction().finalField().pointBasis(x, z, count -> { });
                        if (!receiverOwnsPoint(basis, id)) continue;
                        var column = V5S1BlockMapper.column(scene, x, z);
                        if (column.surfaceMaterial() != V5S1Scene.Material.SEDIMENT) continue;
                        var profile = new SurfaceProfile(basis.triangleId(), basis.weights(),
                                surfaceAt(basis, before), surfaceAt(basis, after));
                        sites.add(new ProjectionSite(id, componentIds.get(id), x, z,
                                x - maxX / 2, z - maxZ / 2, column.surfaceY(), column.snowLayers(), profile));
                        nativeProjected = true;
                        break;
                    }
                }
                if (!nativeProjected) omissions.add(id);
            }
            projectedLedger.put(id, new NodeLedger(current.nodeId(), current.outgoingSolidCubicMetres(),
                    current.incomingSolidCubicMetres(), current.netInputSolidCubicMetres(),
                    current.retainedFailureSolidCubicMetres(),
                    current.ledgerReceiverCandidate(), nativeProjected,
                    current.ledgerReceiverCandidate() && nativeProjected));
        }
        List<Corridor> projectedCorridors = corridors.stream().map(c -> new Corridor(c.componentId(), c.nodeIds(),
                c.transferredSolidCubicMetres(), c.nodeIds().stream()
                        .filter(id -> projectedLedger.get(id).candidateApronOrWallFoot()).toList())).toList();
        return new V5S1DebrisFeatureWitness(sceneFingerprint, historyFingerprint, meshFingerprint,
                talusFingerprint, toleranceMetres, projectedLedger, projectedCorridors,
                talusTransferReceipts, omissions, sites);
    }

    /** Canonical point attribution, not whole-metre material allocation. */
    static boolean receiverOwnsPoint(V5S1Scene scene, String receiverId, int localX, int localZ) {
        var basis = scene.reconstruction().finalField().pointBasis(localX, localZ, count -> { });
        return receiverOwnsPoint(basis, receiverId);
    }

    private static boolean receiverOwnsPoint(PointBasis basis, String receiverId) {
        com.geolab.worldgen.performance.PlanningCancellation.checkpoint();
        var owner = basis.weights().stream().max(java.util.Comparator
                .comparingDouble(com.geolab.worldgen.natural.SparseHistoryReconstruction.BasisWeight::weight)
                .thenComparing(com.geolab.worldgen.natural.SparseHistoryReconstruction.BasisWeight::nodeId,
                        java.util.Comparator.reverseOrder())).orElseThrow();
        return owner.nodeId().equals(receiverId);
    }

    private static double surfaceAt(PointBasis basis, Map<String, NodeState> nodes) {
        double bedrock = 0, bulk = 0;
        for (BasisWeight weight : basis.weights()) {
            NodeState node = Objects.requireNonNull(nodes.get(weight.nodeId()));
            bedrock += weight.weight() * node.bedrockYMetres();
            bulk += weight.weight() * node.sedimentBulkThicknessMetres();
        }
        // Match FrozenField's separate interpolation and nonnegative veneer.
        return bedrock + Math.max(0, bulk);
    }

    private record ObservationInterval(Map<String, NodeState> before, Set<String> epochIds) {}

    private static ObservationInterval observationInterval(SparseLandscapeEvolution.Result history) {
        var failureEpochIds = history.transfers().stream()
                .filter(t -> t.kind() == TransferKind.BEDROCK_SLOPE_FAILURE).map(Transfer::epochId)
                .collect(java.util.stream.Collectors.toSet());
        if (failureEpochIds.size() != 1)
            throw new IllegalArgumentException("Missing unique executed failure epoch");
        String failureEpochId = failureEpochIds.iterator().next();
        var epochs = history.history();
        int first = -1;
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < epochs.size(); i++) {
            if (!ids.add(epochs.get(i).epochId())) throw new IllegalArgumentException("Duplicate history epoch");
            if (failureEpochId.equals(epochs.get(i).epochId())) first = i;
        }
        if (first < 0) throw new IllegalArgumentException("Failure transfers have no history epoch");
        Set<String> intervalIds = new HashSet<>();
        for (int i = first; i < epochs.size(); i++) {
            var epoch = epochs.get(i);
            if (!epoch.complete() || i > first && !epoch.before().equals(epochs.get(i - 1).after()))
                throw new IllegalArgumentException("Incomplete or discontinuous debris observation interval");
            intervalIds.add(epoch.epochId());
        }
        if (!epochs.getLast().after().equals(history.nodes()))
            throw new IllegalArgumentException("Debris observation does not reach the final history state");
        Map<String, NodeState> result = new TreeMap<>();
        epochs.get(first).before().forEach(node -> result.put(node.id(), node));
        return new ObservationInterval(result, Set.copyOf(intervalIds));
    }

    /**
     * A deliberately conservative retained-failure balance, not per-source lineage.
     * TALUS only credits material that must have come from the tracked donor stock;
     * all sediment withdrawals debit it first. Entrainment/diffusion losses are
     * omitted permanently, even if some later fluvial deposition contains them.
     */
    static void moveRetained(Map<String, Double> sediment, Map<String, Double> retained,
                                     String from, String to, double volume, boolean creditReceiver) {
        double stock = retained.getOrDefault(from, 0.0);
        double available = sediment.get(from);
        double guaranteed = Math.min(stock, Math.max(0, volume - Math.max(0, available - stock)));
        retained.put(from, Math.max(0, stock - volume));
        if (creditReceiver) retained.merge(to, guaranteed, Double::sum);
    }

    private static void requireNode(Map<String, NodeState> nodes, String id) {
        if (!nodes.containsKey(id)) throw new IllegalArgumentException("Unknown debris interval node: " + id);
    }

    private static void validateIntervalClosure(Map<String, NodeState> before,
                                                Map<String, NodeState> after,
                                                Map<String, Double> outgoing,
                                                Map<String, Double> incoming,
                                                Map<String, Double> rockCuts,
                                                Map<String, Double> mobileNet,
                                                double tolerance) {
        if (!before.keySet().equals(after.keySet())) throw new IllegalArgumentException("Changed debris interval node identity");
        for (NodeState node : after.values()) {
            NodeState prior = before.get(node.id());
            if (prior == null || !Double.isFinite(prior.bedrockYMetres())
                    || !Double.isFinite(node.bedrockYMetres())
                    || node.bedrockYMetres() > prior.bedrockYMetres()
                    || node.areaSquareMetres() != prior.areaSquareMetres()
                    || node.porosity() != prior.porosity()
                    || node.xMetres() != prior.xMetres() || node.zMetres() != prior.zMetres())
                throw new IllegalArgumentException("Debris observation interval changed bedrock upward or node geometry");
            double expected = incoming.getOrDefault(node.id(), 0.0) - outgoing.getOrDefault(node.id(), 0.0);
            double actual = node.sedimentSolidCubicMetres() - prior.sedimentSolidCubicMetres();
            double rockLoss = (prior.bedrockYMetres() - node.bedrockYMetres()) * node.areaSquareMetres();
            double rockOut = rockCuts.getOrDefault(node.id(), 0.0);
            if (Math.abs(rockLoss - rockOut) > Math.max(tolerance, Math.abs(rockOut) * 1e-8))
                throw new IllegalArgumentException("Debris interval bedrock cuts do not close at " + node.id());
            double bound = Math.max(tolerance, Math.abs(expected) * 1e-8);
            if (Math.abs(actual - expected) > bound)
                throw new IllegalArgumentException("Debris interval sediment inventory does not close at " + node.id());
            double mobile = mobileNet.getOrDefault(node.id(), 0.0);
            if (Math.abs(node.mobileSolidCubicMetres() - prior.mobileSolidCubicMetres() - mobile)
                    > Math.max(tolerance, Math.abs(mobile) * 1e-8))
                throw new IllegalArgumentException("Debris interval mobile inventory/export does not close at " + node.id());
        }
    }

    private static void validateStable(Mesh mesh, Map<String, NodeState> nodes,
                                       com.geolab.worldgen.natural.SparseTalusRelaxation talus,
                                       double tolerance) {
        for (Edge edge : mesh.edges()) stable(edge.a(), edge.b(), edge.distanceMetres(), nodes, talus, tolerance);
        for (RoutingEdge edge : mesh.routingOnlyEdges()) stable(edge.a(), edge.b(), edge.distanceMetres(), nodes, talus, tolerance);
    }

    private static void stable(String a, String b, double distance, Map<String, NodeState> nodes,
                               com.geolab.worldgen.natural.SparseTalusRelaxation talus, double tolerance) {
        NodeState left = Objects.requireNonNull(nodes.get(a)), right = Objects.requireNonNull(nodes.get(b));
        double drop = left.surfaceYMetres() - right.surfaceYMetres();
        NodeState donor = drop >= 0 ? left : right;
        // Bare-rock relief is not loose debris. Match the production C1:
        // only an unstable edge with available sediment is a talus failure.
        if (donor.sedimentBulkThicknessMetres() > tolerance
                && Math.abs(drop) - talus.criticalSlope() * distance > tolerance + 1e-10)
            throw new IllegalArgumentException("Unstable final TALUS edge: " + a + "-" + b);
    }

    private static List<Corridor> components(Map<String, Set<String>> graph,
                                              Map<String, NodeLedger> ledger,
                                              List<Transfer> transfers, double tolerance) {
        Map<String, Double> volumeByEdge = new HashMap<>();
        for (Transfer transfer : transfers) {
            String a = transfer.fromId(), b = transfer.toId();
            if (a.compareTo(b) > 0) { String swap = a; a = b; b = swap; }
            volumeByEdge.merge(a + "\u0000" + b, transfer.solidCubicMetres(), Double::sum);
        }
        Set<String> seen = new HashSet<>();
        List<Corridor> result = new ArrayList<>();
        int component = 0;
        for (String start : new TreeSet<>(graph.keySet())) {
            if (!seen.add(start)) continue;
            ArrayDeque<String> queue = new ArrayDeque<>();
            queue.add(start);
            List<String> nodes = new ArrayList<>();
            while (!queue.isEmpty()) {
                String id = queue.remove(); nodes.add(id);
                for (String next : graph.getOrDefault(id, Set.of())) if (seen.add(next)) queue.add(next);
            }
            nodes.sort(String::compareTo);
            double volume = 0;
            for (Transfer transfer : transfers)
                if (nodes.contains(transfer.fromId()) || nodes.contains(transfer.toId())) volume += transfer.solidCubicMetres();
            List<String> candidates = nodes.stream().filter(id -> ledger.get(id).netInputSolidCubicMetres() > tolerance
                    && ledger.get(id).candidateApronOrWallFoot()).toList();
            result.add(new Corridor(component++, nodes, volume, candidates));
        }
        return List.copyOf(result);
    }

    private static boolean finite(double value) { return Double.isFinite(value); }
}
