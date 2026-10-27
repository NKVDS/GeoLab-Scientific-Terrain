package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Edge;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Mesh;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.NodeState;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.RoutingEdge;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Transfer;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind;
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
 * Bounded observation of existing TALUS inventory transfers. This identifies
 * transport/apron candidates; it does not claim a cone, rockfall or runout
 * process.
 */
public final class V5S1DebrisFeatureWitness {
    public static final String VERSION = "v5-s1-debris-feature-witness-v1";
    public static final String TERMINAL_EPOCH = "terminal-dry-debris-adjustment";

    public record NodeLedger(String nodeId, double outgoingSolidCubicMetres,
                             double incomingSolidCubicMetres, double netInputSolidCubicMetres,
                             boolean ledgerReceiverCandidate, boolean nativeSedimentProjected,
                             boolean candidateApronOrWallFoot) {
        public NodeLedger {
            Objects.requireNonNull(nodeId);
            if (!finite(outgoingSolidCubicMetres) || !finite(incomingSolidCubicMetres)
                    || !finite(netInputSolidCubicMetres) || outgoingSolidCubicMetres < 0
                    || incomingSolidCubicMetres < 0)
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

    private final String sceneFingerprint, historyFingerprint, meshFingerprint, talusFingerprint, fingerprint;
    private final double toleranceMetres;
    private final Map<String, NodeLedger> ledger;
    private final List<Corridor> corridors;
    private final List<String> projectionOmissionIds;

    private V5S1DebrisFeatureWitness(String sceneFingerprint, String historyFingerprint,
                                     String meshFingerprint, String talusFingerprint,
                                     double toleranceMetres, Map<String, NodeLedger> ledger,
                                     List<Corridor> corridors, List<String> projectionOmissionIds) {
        this.sceneFingerprint = Objects.requireNonNull(sceneFingerprint);
        this.historyFingerprint = Objects.requireNonNull(historyFingerprint);
        this.meshFingerprint = Objects.requireNonNull(meshFingerprint);
        this.talusFingerprint = Objects.requireNonNull(talusFingerprint);
        this.toleranceMetres = toleranceMetres;
        this.ledger = Collections.unmodifiableMap(new TreeMap<>(ledger));
        this.corridors = List.copyOf(corridors);
        this.projectionOmissionIds = List.copyOf(projectionOmissionIds);
        this.fingerprint = com.geolab.worldgen.geology.GeologicalHistory.digest(VERSION,
                sceneFingerprint, historyFingerprint, meshFingerprint, talusFingerprint,
                Double.toHexString(toleranceMetres), this.ledger.toString(), this.corridors.toString(),
                this.projectionOmissionIds.toString());
    }

    public static V5S1DebrisFeatureWitness compile(V5S1Scene scene) {
        Objects.requireNonNull(scene);
        Mesh mesh = V5S1SceneGenerator.initialMesh(scene.request());
        SparseLandscapeEvolution.Result history = scene.history();
        history.requireComplete();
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
        Map<String, NodeState> beforeNodes = terminalBefore(history);
        Map<String, Double> outgoing = new HashMap<>(), incoming = new HashMap<>();
        Map<String, Set<String>> graph = new HashMap<>();
        List<Transfer> talus = new ArrayList<>();
        for (Transfer transfer : history.transfers()) {
            if (transfer.kind() == TransferKind.BOUNDARY_IMPORT)
                throw new IllegalArgumentException("Debris witness rejects external solid import");
            if (transfer.kind() != TransferKind.TALUS) continue;
            if (!TERMINAL_EPOCH.equals(transfer.epochId()))
                throw new IllegalArgumentException("TALUS transfer outside terminal dry epoch");
            NodeState from = finalNodes.get(transfer.fromId());
            NodeState to = finalNodes.get(transfer.toId());
            if (from == null || to == null || transfer.fromId().equals(transfer.toId())
                    || !(transfer.solidCubicMetres() > 0) || !finite(transfer.solidCubicMetres()))
                throw new IllegalArgumentException("Invalid TALUS source/receiver");
            talus.add(transfer);
            outgoing.merge(transfer.fromId(), transfer.solidCubicMetres(), Double::sum);
            incoming.merge(transfer.toId(), transfer.solidCubicMetres(), Double::sum);
            graph.computeIfAbsent(transfer.fromId(), ignored -> new TreeSet<>()).add(transfer.toId());
            graph.computeIfAbsent(transfer.toId(), ignored -> new TreeSet<>()).add(transfer.fromId());
        }
        if (talus.isEmpty()) throw new IllegalArgumentException("Debris witness requires TALUS transfers");
        validateTerminalClosure(history, beforeNodes, finalNodes, outgoing, incoming, toleranceMetres);
        validateStable(mesh, finalNodes, history.talusModel().orElseThrow(), toleranceMetres);

        Map<String, NodeLedger> ledgers = new TreeMap<>();
        for (NodeState node : finalNodes.values()) {
            double out = outgoing.getOrDefault(node.id(), 0.0);
            double in = incoming.getOrDefault(node.id(), 0.0);
            double net = in - out;
            boolean ledgerCandidate = net > toleranceMetres && node.sedimentSolidCubicMetres() > toleranceMetres;
            ledgers.put(node.id(), new NodeLedger(node.id(), out, in, net, ledgerCandidate, false, false));
        }
        List<Corridor> corridors = components(graph, ledgers, talus, toleranceMetres);
        return new V5S1DebrisFeatureWitness(sceneFingerprint, history.fingerprint(),
                mesh.fingerprint(), expectedTalusFingerprint, toleranceMetres, ledgers, corridors, List.of());
    }

    public String sceneFingerprint() { return sceneFingerprint; }
    public String historyFingerprint() { return historyFingerprint; }
    public String meshFingerprint() { return meshFingerprint; }
    public String talusFingerprint() { return talusFingerprint; }
    public String fingerprint() { return fingerprint; }
    public double toleranceMetres() { return toleranceMetres; }
    public Map<String, NodeLedger> ledger() { return ledger; }
    public List<Corridor> corridors() { return corridors; }
    public List<String> projectionOmissionIds() { return projectionOmissionIds; }
    public List<String> candidateApronOrWallFootIds() {
        return ledger.values().stream().filter(NodeLedger::candidateApronOrWallFoot)
                .map(NodeLedger::nodeId).toList();
    }
    public List<String> ledgerReceiverCandidateIds() {
        return ledger.values().stream().filter(NodeLedger::ledgerReceiverCandidate)
                .map(NodeLedger::nodeId).toList();
    }

    /** C2: candidates must project to the already supported sediment/GRAVEL surface. */
    private V5S1DebrisFeatureWitness withNativeProjection(V5S1Scene scene) {
        if (!scene.fingerprint().equals(sceneFingerprint)) throw new IllegalArgumentException("Foreign debris scene");
        Map<String, NodeLedger> projectedLedger = new TreeMap<>();
        List<String> omissions = new ArrayList<>();
        for (NodeLedger current : ledger.values()) {
            String id = current.nodeId();
            boolean nativeProjected = false;
            if (current.ledgerReceiverCandidate()) {
            SparseLandscapeEvolution.NodeState node = scene.history().node(id);
            int centreX = (int) Math.round(node.xMetres());
            int centreZ = (int) Math.round(node.zMetres());
            // A sparse node is a control volume, not necessarily a one-metre
            // column. Search its local dual footprint so sub-metre sediment is
            // matched against the actual discrete GRAVEL projection without
            // accepting an unrelated distant column.
            int radius = Math.max(1, (int) Math.ceil(scene.request().cellSizeMetres() / 2));
            boolean hasProjection = false;
            for (int z = centreZ - radius; z <= centreZ + radius && !hasProjection; z++) {
                for (int x = centreX - radius; x <= centreX + radius; x++) {
                    if (x < 0 || z < 0
                            || x > V5S1BlockMapper.extentBlocks(scene.request().width(), scene.request().cellSizeMetres())
                            || z > V5S1BlockMapper.extentBlocks(scene.request().depth(), scene.request().cellSizeMetres())) continue;
                    if (V5S1BlockMapper.column(scene, x, z).surfaceMaterial() == V5S1Scene.Material.SEDIMENT) {
                        hasProjection = true;
                        break;
                    }
                }
            }
                nativeProjected = hasProjection;
                if (!hasProjection) omissions.add(id);
            }
            projectedLedger.put(id, new NodeLedger(current.nodeId(), current.outgoingSolidCubicMetres(),
                    current.incomingSolidCubicMetres(), current.netInputSolidCubicMetres(),
                    current.ledgerReceiverCandidate(), nativeProjected,
                    current.ledgerReceiverCandidate() && nativeProjected));
        }
        List<Corridor> projectedCorridors = corridors.stream().map(c -> new Corridor(c.componentId(), c.nodeIds(),
                c.transferredSolidCubicMetres(), c.nodeIds().stream()
                        .filter(id -> projectedLedger.get(id).candidateApronOrWallFoot()).toList())).toList();
        return new V5S1DebrisFeatureWitness(sceneFingerprint, historyFingerprint, meshFingerprint,
                talusFingerprint, toleranceMetres, projectedLedger, projectedCorridors, omissions);
    }

    private static Map<String, NodeState> terminalBefore(SparseLandscapeEvolution.Result history) {
        var epochs = history.history().stream().filter(e -> TERMINAL_EPOCH.equals(e.epochId())).toList();
        if (epochs.size() != 1 || !epochs.getFirst().complete())
            throw new IllegalArgumentException("Missing unique complete terminal debris epoch");
        Map<String, NodeState> result = new TreeMap<>();
        epochs.getFirst().before().forEach(node -> result.put(node.id(), node));
        return result;
    }

    private static void validateTerminalClosure(SparseLandscapeEvolution.Result history,
                                                Map<String, NodeState> before,
                                                Map<String, NodeState> after,
                                                Map<String, Double> outgoing,
                                                Map<String, Double> incoming,
                                                double tolerance) {
        for (NodeState node : after.values()) {
            NodeState prior = before.get(node.id());
            if (prior == null || prior.bedrockYMetres() != node.bedrockYMetres())
                throw new IllegalArgumentException("Terminal debris epoch changed bedrock or node identity");
            double expected = incoming.getOrDefault(node.id(), 0.0) - outgoing.getOrDefault(node.id(), 0.0);
            double actual = node.sedimentSolidCubicMetres() - prior.sedimentSolidCubicMetres();
            double bound = Math.max(tolerance, Math.abs(expected) * 1e-8);
            if (Math.abs(actual - expected) > bound)
                throw new IllegalArgumentException("Terminal TALUS inventory does not close at " + node.id());
        }
        if (history.transfers().stream().anyMatch(t -> t.kind() == TransferKind.BOUNDARY_EXPORT
                && TERMINAL_EPOCH.equals(t.epochId())))
            throw new IllegalArgumentException("Terminal debris witness rejects exterior solid export");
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
