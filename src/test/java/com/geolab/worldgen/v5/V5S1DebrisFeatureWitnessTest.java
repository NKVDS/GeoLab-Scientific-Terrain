package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.natural.SparseHistoryReconstruction.BasisWeight;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Bounded C1/C2 witness from actual dry failure through final fluvial reworking and settlement. */
public final class V5S1DebrisFeatureWitnessTest {
    private static int checks;

    public static void main(String[] args) {
        var request = V5S1SceneRequest.defaultScene(73);
        var scene = V5S1SceneGenerator.generate(request);
        String sceneFingerprint = scene.fingerprint(), historyFingerprint = scene.history().fingerprint();
        var witness = V5S1DebrisFeatureWitness.compile(scene);
        var failureEpochIds = scene.history().transfers().stream()
                .filter(t -> t.kind() == SparseLandscapeEvolution.TransferKind.BEDROCK_SLOPE_FAILURE)
                .map(SparseLandscapeEvolution.Transfer::epochId).collect(Collectors.toSet());
        check(failureEpochIds.size() == 1, "the executed failure event has a unique actual history epoch");
        var failure = scene.history().history().stream()
                .filter(e -> failureEpochIds.contains(e.epochId())).findFirst().orElseThrow();
        int failureIndex = scene.history().history().indexOf(failure);
        var intervalIds = scene.history().history().subList(failureIndex, scene.history().history().size()).stream()
                .map(SparseLandscapeEvolution.EpochHistory::epochId).collect(Collectors.toSet());
        check(intervalIds.size() == 3 && !failure.after().equals(scene.history().nodes()),
                "the dry failure state precedes fluvial reworking and final settlement");
        check(scene.history().history().getLast().after().equals(scene.history().nodes()),
                "the final settlement state is the reconstruction state");
        var before = failure.before().stream().collect(Collectors.toMap(SparseLandscapeEvolution.NodeState::id, Function.identity()));
        var after = scene.history().nodes().stream().collect(Collectors.toMap(SparseLandscapeEvolution.NodeState::id, Function.identity()));
        var intervalTransfers = scene.history().transfers().stream()
                .filter(t -> intervalIds.contains(t.epochId())).toList();
        var talusTransfers = intervalTransfers.stream()
                .filter(t -> t.kind() == SparseLandscapeEvolution.TransferKind.TALUS).toList();
        var failureTransfers = intervalTransfers.stream()
                .filter(t -> t.kind() == SparseLandscapeEvolution.TransferKind.BEDROCK_SLOPE_FAILURE).toList();
        check(!witness.corridors().isEmpty() && !talusTransfers.isEmpty() && !failureTransfers.isEmpty(),
                "executed TALUS and bedrock-failure transfers form bounded evidence corridors");
        var receipts = witness.talusTransferReceipts();
        var expectedTalusIndices = java.util.stream.IntStream.range(0, scene.history().transfers().size())
                .filter(i -> intervalIds.contains(scene.history().transfers().get(i).epochId())
                        && scene.history().transfers().get(i).kind() == SparseLandscapeEvolution.TransferKind.TALUS)
                .boxed().toList();
        check(receipts.size() == expectedTalusIndices.size() && !receipts.isEmpty(),
                "witness exposes one directed receipt per in-interval TALUS history transfer");
        for (int i = 0; i < receipts.size(); i++) {
            var receipt = receipts.get(i);
            int historyIndex = expectedTalusIndices.get(i);
            var transfer = scene.history().transfers().get(historyIndex);
            check(receipt.transferIndex() == historyIndex && receipt.epochId().equals(transfer.epochId())
                            && receipt.step() == transfer.step() && receipt.fromNodeId().equals(transfer.fromId())
                            && receipt.toNodeId().equals(transfer.toId())
                            && receipt.solidCubicMetres() == transfer.solidCubicMetres(),
                    "receipt preserves exact original history index, direction, order, step and volume");
            check(receipt.sceneFingerprint().equals(scene.fingerprint())
                            && receipt.historyFingerprint().equals(scene.history().fingerprint())
                            && receipt.meshFingerprint().equals(scene.history().meshFingerprint())
                            && receipt.talusFingerprint().equals(scene.history().talusModel().orElseThrow().fingerprint())
                            && receipt.fingerprint().matches("[0-9a-f]{64}"),
                    "receipt binds all four source identities and has a stable digest");
            checks += 2;
        }
        rejects(() -> receipts.clear(), "directed transfer receipts are immutable");
        checks++;
        check(intervalTransfers.stream().anyMatch(t -> t.kind() == SparseLandscapeEvolution.TransferKind.BEDROCK_DETACHMENT)
                        && intervalTransfers.stream().anyMatch(t -> t.kind() == SparseLandscapeEvolution.TransferKind.SEDIMENT_ENTRAINMENT)
                        && intervalTransfers.stream().anyMatch(t -> t.kind() == SparseLandscapeEvolution.TransferKind.STREAM_TRANSPORT)
                        && intervalTransfers.stream().anyMatch(t -> t.kind() == SparseLandscapeEvolution.TransferKind.DEPOSITION)
                        && intervalTransfers.stream().anyMatch(t -> t.kind() == SparseLandscapeEvolution.TransferKind.BOUNDARY_EXPORT),
                "the interval actually exercises new rock cuts, entrainment, routing, deposition and export");
        var sedimentIn = new java.util.HashMap<String, Double>();
        var sedimentOut = new java.util.HashMap<String, Double>();
        var rockCut = new java.util.HashMap<String, Double>();
        var mobileNet = new java.util.HashMap<String, Double>();
        for (var transfer : intervalTransfers) {
            double volume = transfer.solidCubicMetres();
            switch (transfer.kind()) {
                case TALUS, HILLSLOPE -> {
                    sedimentOut.merge(transfer.fromId(), volume, Double::sum);
                    sedimentIn.merge(transfer.toId(), volume, Double::sum);
                }
                case BEDROCK_SLOPE_FAILURE -> {
                    rockCut.merge(transfer.fromId(), volume, Double::sum);
                    sedimentIn.merge(transfer.toId(), volume, Double::sum);
                }
                case BEDROCK_DETACHMENT -> {
                    rockCut.merge(transfer.fromId(), volume, Double::sum);
                    mobileNet.merge(transfer.fromId(), volume, Double::sum);
                }
                case SEDIMENT_ENTRAINMENT -> {
                    sedimentOut.merge(transfer.fromId(), volume, Double::sum);
                    mobileNet.merge(transfer.fromId(), volume, Double::sum);
                }
                case STREAM_TRANSPORT -> {
                    mobileNet.merge(transfer.fromId(), -volume, Double::sum);
                    mobileNet.merge(transfer.toId(), volume, Double::sum);
                }
                case DEPOSITION -> {
                    sedimentIn.merge(transfer.toId(), volume, Double::sum);
                    mobileNet.merge(transfer.toId(), -volume, Double::sum);
                }
                case BOUNDARY_EXPORT -> mobileNet.merge(transfer.fromId(), -volume, Double::sum);
                default -> throw new AssertionError("Unexpected post-failure source: " + transfer.kind());
            }
        }
        for (var node : after.values()) {
            var prior = before.get(node.id());
            double measuredRockCut = (prior.bedrockYMetres() - node.bedrockYMetres()) * node.areaSquareMetres();
            double measuredSedimentDelta = node.sedimentSolidCubicMetres() - prior.sedimentSolidCubicMetres();
            check(Math.abs(measuredRockCut - rockCut.getOrDefault(node.id(), 0.0)) < 1e-7
                            && Math.abs(measuredSedimentDelta - sedimentIn.getOrDefault(node.id(), 0.0)
                                    + sedimentOut.getOrDefault(node.id(), 0.0)) < 1e-7
                            && Math.abs(node.mobileSolidCubicMetres() - prior.mobileSolidCubicMetres()
                                    - mobileNet.getOrDefault(node.id(), 0.0)) < 1e-7,
                    "the complete interval closes rock, sediment and mobile/export as separate inventories");
            var ledger = witness.ledger().get(node.id());
            check(Math.abs(ledger.outgoingSolidCubicMetres()
                            - sedimentOut.getOrDefault(node.id(), 0.0)) < 1e-7
                            && Math.abs(ledger.incomingSolidCubicMetres()
                            - sedimentIn.getOrDefault(node.id(), 0.0)) < 1e-7,
                    "witness sediment ledger includes entrainment/deposition but keeps new rock cuts separate");
            check(ledger.retainedFailureSolidCubicMetres() <= node.sedimentSolidCubicMetres() + 1e-7
                            && (!ledger.ledgerReceiverCandidate() || ledger.retainedFailureSolidCubicMetres() > 1e-7),
                    "retained debris is bounded by real final stock and required for candidates");
        }
        check(witness.ledger().values().stream().mapToDouble(V5S1DebrisFeatureWitness.NodeLedger::retainedFailureSolidCubicMetres)
                        .sum() <= failureTransfers.stream().mapToDouble(SparseLandscapeEvolution.Transfer::solidCubicMetres).sum() + 1e-7,
                "TALUS redistribution never multiplies the failure-debris retention budget");
        check(witness.retentionOmissionIds().stream().allMatch(id ->
                        !witness.ledgerReceiverCandidateIds().contains(id)
                                && witness.ledger().get(id).retainedFailureSolidCubicMetres() <= 1e-7),
                "depleted retention balances are explicitly omitted even when net sediment is positive");
        check(!witness.candidateApronOrWallFootIds().isEmpty(), "positive receiver stock yields candidates");
        check(witness.ledgerReceiverCandidateIds().containsAll(witness.candidateApronOrWallFootIds())
                && java.util.Collections.disjoint(witness.candidateApronOrWallFootIds(), witness.projectionOmissionIds())
                && witness.projectionOmissionIds().stream().allMatch(witness.ledgerReceiverCandidateIds()::contains),
                "ledger receivers and native candidates are explicitly separated; omissions are reported when present");
        check(witness.ledger().values().stream().allMatch(n -> Math.abs(n.netInputSolidCubicMetres()
                - n.incomingSolidCubicMetres() + n.outgoingSolidCubicMetres()) < 1e-12), "node ledger closes");
        var transferEndpoints = java.util.stream.Stream.concat(talusTransfers.stream(), failureTransfers.stream())
                .flatMap(t -> java.util.stream.Stream.of(t.fromId(), t.toId())).collect(Collectors.toSet());
        var corridorNodes = witness.corridors().stream().flatMap(c -> c.nodeIds().stream()).collect(Collectors.toSet());
        check(corridorNodes.equals(transferEndpoints),
                "components cover exactly endpoints of TALUS and failure transfers, not only sediment-ledger movers");
        check(witness.corridors().stream().flatMap(c -> c.candidateReceiverIds().stream()).allMatch(id ->
                        witness.ledger().get(id).incomingSolidCubicMetres() > 0
                                && witness.ledger().get(id).netInputSolidCubicMetres() > witness.toleranceMetres()
                                && witness.ledger().get(id).retainedFailureSolidCubicMetres() > witness.toleranceMetres()),
                "corridor receiver candidates have positive net sediment inventory after typed inflows and outflows");

        check(witness.projectionSites().stream().map(V5S1DebrisFeatureWitness.ProjectionSite::nodeId).toList()
                .equals(witness.candidateApronOrWallFootIds()), "one site for every projected receiver in canonical order");
        check(witness.projectionSites().stream().map(s -> s.localX() + ":" + s.localZ()).distinct().count()
                == witness.projectionSites().size(), "two receivers cannot claim the same observation point");
        check(witness.candidateApronOrWallFootIds().size() + witness.projectionOmissionIds().size()
                == witness.ledgerReceiverCandidateIds().size(), "every ledger receiver has a site or explicit omission");
        int positiveIntegerChange = 0, zeroIntegerChange = 0, negativeIntegerChange = 0, mixedBasisSites = 0;
        for (var site : witness.projectionSites()) {
            check(V5S1DebrisFeatureWitness.receiverOwnsPoint(scene, site.nodeId(), site.localX(), site.localZ()),
                    "site belongs to the receiver barycentric dual");
            var local = V5S1BlockMapper.column(scene, site.localX(), site.localZ());
            var world = V5S1BlockMapper.worldColumn(scene, site.worldX(), site.worldZ()).orElseThrow();
            check(local.surfaceMaterial() == V5S1Scene.Material.SEDIMENT && site.surfaceY() == local.surfaceY()
                    && site.snowLayers() == local.snowLayers(), "site records actual G2 sediment height and snow");
            check(site.localX() - site.worldX() == 128 && site.localZ() - site.worldZ() == 128
                    && world.surfaceY() == local.surfaceY() && world.surfaceMaterial() == local.surfaceMaterial(),
                    "local site maps onto the centred finite world column");
            check(witness.corridors().stream().anyMatch(c -> c.componentId() == site.componentId()
                    && c.candidateReceiverIds().contains(site.nodeId())), "site retains its actual TALUS corridor");
            var basis = scene.reconstruction().finalField().pointBasis(site.localX(), site.localZ(), count -> { });
            var profile = site.profile();
            check(profile.triangleId().equals(basis.triangleId()) && profile.weights().equals(basis.weights()),
                    "before and after use the same canonical triangle and ordered point basis");
            check(profile.beforeSurfaceYMetres() == interpolatedSurface(basis.weights(), before)
                    && profile.afterSurfaceYMetres() == interpolatedSurface(basis.weights(), after),
                    "point heights interpolate all three pre-failure and final node states");
            check(profile.afterSurfaceYMetres() == scene.reconstruction().finalField()
                    .sample(site.localX(), site.localZ()).surfaceYMetres()
                    && profile.afterSurfaceY() == site.surfaceY()
                    && profile.integerSurfaceChange() == (long) site.surfaceY() - profile.beforeSurfaceY(),
                    "continuous after height and integer change preserve actual G2 surface semantics");
            check(witness.ledger().get(site.nodeId()).netInputSolidCubicMetres() > witness.toleranceMetres(),
                    "surface observations never promote a zero or net-negative receiver");
            check(Double.isFinite(profile.surfaceChangeMetres()), "continuous point change is finite");
            if (profile.integerSurfaceChange() > 0) positiveIntegerChange++;
            else if (profile.integerSurfaceChange() < 0) negativeIntegerChange++;
            else zeroIntegerChange++;
            if (basis.weights().stream().filter(w -> w.weight() > 0).count() > 1) mixedBasisSites++;
        }
        check(positiveIntegerChange > 0, "default scene contains a positive visible integer surface change");
        check(mixedBasisSites > 0, "observations include mixed triangles, not only receiver-node samples");
        check(sceneFingerprint.equals(scene.fingerprint()) && historyFingerprint.equals(scene.history().fingerprint())
                && witness.sceneFingerprint().equals(sceneFingerprint) && witness.historyFingerprint().equals(historyFingerprint),
                "observation compilation leaves physical scene and history identity unchanged");
        profileContract();
        retentionContract();
        check(!V5S1DebrisFeatureWitness.receiverOwnsPoint(scene, "0:0", 8, 8)
                && V5S1DebrisFeatureWitness.receiverOwnsPoint(scene, "0:0:centre", 8, 8),
                "old square includes the adjacent centre control volume but cannot attribute it to the corner");
        check(V5S1DebrisFeatureWitness.receiverOwnsPoint(scene, "0:0", 8, 0)
                && !V5S1DebrisFeatureWitness.receiverOwnsPoint(scene, "1:0", 8, 0),
                "shared dual boundary uses lexicographically first node as deterministic point owner");
        int rejectedNeighborSediment = 0;
        for (String id : witness.ledgerReceiverCandidateIds()) {
            var node = scene.history().node(id);
            int cx = (int) Math.round(node.xMetres()), cz = (int) Math.round(node.zMetres());
            int radius = (int) Math.ceil(request.cellSizeMetres() / 2);
            boolean ownProjection = false;
            for (int z = Math.max(0, cz - radius); z <= Math.min(256, cz + radius); z++) {
                for (int x = Math.max(0, cx - radius); x <= Math.min(256, cx + radius); x++) {
                    if (V5S1BlockMapper.column(scene, x, z).surfaceMaterial() != V5S1Scene.Material.SEDIMENT) continue;
                    if (V5S1DebrisFeatureWitness.receiverOwnsPoint(scene, id, x, z)) ownProjection = true;
                    else rejectedNeighborSediment++;
                }
            }
            check(ownProjection == witness.candidateApronOrWallFootIds().contains(id),
                    "candidate status uses owned sediment points and reports all owned-projection omissions");
        }
        check(rejectedNeighborSediment > 0, "real neighboring sediment columns are excluded from receiver attribution");
        var repeated = V5S1DebrisFeatureWitness.compile(scene);
        check(witness.projectionSites().equals(repeated.projectionSites())
                && witness.talusTransferReceipts().stream().map(V5S1DebrisFeatureWitness.TalusTransferReceipt::fingerprint).toList()
                        .equals(repeated.talusTransferReceipts().stream()
                                .map(V5S1DebrisFeatureWitness.TalusTransferReceipt::fingerprint).toList())
                && witness.fingerprint().equals(repeated.fingerprint()),
                "site choice, transfer receipts and fingerprint are repeat-stable");
        rejects(() -> witness.projectionSites().clear(), "projection sites are immutable");

        var mesh = V5S1SceneGenerator.initialMesh(request);
        var noTalusPlan = new SparseLandscapeEvolution.Plan(
                java.util.List.of(new SparseLandscapeEvolution.Epoch("dry-only", 1, 0,
                        Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION))),
                V5S1SceneGenerator.plan(request).limits());
        var noTalus = SparseLandscapeEvolution.evolve(mesh, noTalusPlan);
        rejects(() -> V5S1DebrisFeatureWitness.compile("no-talus", noTalus, mesh,
                V5S1SceneGenerator.talus(mesh).fingerprint(), 1e-7), "reject no-TALUS result");
        rejects(() -> V5S1DebrisFeatureWitness.compile(scene.fingerprint(), scene.history(), mesh,
                "foreign-talus", 1e-7), "reject foreign talus identity");
        System.out.println("V5_S1_DEBRIS_WITNESS_OK checks=" + checks
                + " candidates=" + witness.candidateApronOrWallFootIds().size()
                + " corridors=" + witness.corridors().size()
                + " directed_talus_receipts=" + receipts.size()
                + " projection_sites=" + witness.projectionSites().size()
                + " positive_integer_change=" + positiveIntegerChange
                + " zero_integer_change=" + zeroIntegerChange
                + " negative_integer_change=" + negativeIntegerChange
                + " mixed_basis_sites=" + mixedBasisSites
                + " omissions=" + witness.projectionOmissionIds().size()
                + " retention_omissions=" + witness.retentionOmissionIds().size()
                + " excluded_neighbor_sediment=" + rejectedNeighborSediment
                + " talus_transfers=" + scene.history().transfers().stream()
                .filter(t -> t.kind() == SparseLandscapeEvolution.TransferKind.TALUS).count()
                + " fingerprint=" + witness.fingerprint());
    }

    private static double interpolatedSurface(List<BasisWeight> weights,
                                              Map<String, SparseLandscapeEvolution.NodeState> nodes) {
        var a = nodes.get(weights.get(0).nodeId());
        var b = nodes.get(weights.get(1).nodeId());
        var c = nodes.get(weights.get(2).nodeId());
        double bedrock = weights.get(0).weight() * a.bedrockYMetres()
                + weights.get(1).weight() * b.bedrockYMetres() + weights.get(2).weight() * c.bedrockYMetres();
        double bulk = weights.get(0).weight() * a.sedimentBulkThicknessMetres()
                + weights.get(1).weight() * b.sedimentBulkThicknessMetres()
                + weights.get(2).weight() * c.sedimentBulkThicknessMetres();
        return bedrock + Math.max(0, bulk);
    }

    private static void profileContract() {
        var weights = new java.util.ArrayList<>(List.of(new BasisWeight("a", 0.5),
                new BasisWeight("b", 0.25), new BasisWeight("c", 0.25)));
        var subBlock = new V5S1DebrisFeatureWitness.SurfaceProfile("triangle", weights, 100.1, 100.9);
        check(subBlock.surfaceChangeMetres() > 0 && subBlock.integerSurfaceChange() == 0,
                "positive continuous change need not change an integer block height");
        weights.clear();
        check(subBlock.weights().size() == 3, "surface profile defensively copies its basis");
        rejects(() -> subBlock.weights().clear(), "surface profile basis is immutable");
        var decline = new V5S1DebrisFeatureWitness.SurfaceProfile("triangle", subBlock.weights(), 100.1, 99.9);
        check(decline.surfaceChangeMetres() < 0 && decline.integerSurfaceChange() == -1,
                "point mixture may decline despite a positive receiver ledger");
        var negative = new V5S1DebrisFeatureWitness.SurfaceProfile("triangle", subBlock.weights(), -0.1, 0.1);
        check(negative.beforeSurfaceY() == -1 && negative.integerSurfaceChange() == 1,
                "integer surface uses floor across zero");
        rejects(() -> new V5S1DebrisFeatureWitness.SurfaceProfile("triangle", subBlock.weights(), Double.NaN, 1),
                "reject non-finite before height");
        rejects(() -> new V5S1DebrisFeatureWitness.SurfaceProfile("triangle", subBlock.weights(), 1, Double.POSITIVE_INFINITY),
                "reject non-finite after height");
        rejects(() -> new V5S1DebrisFeatureWitness.SurfaceProfile("triangle", List.of(new BasisWeight("a", 1)), 1, 2),
                "reject non-triangle basis");
        rejects(() -> new V5S1DebrisFeatureWitness.SurfaceProfile("triangle", List.of(new BasisWeight("a", 1),
                new BasisWeight("b", 1), new BasisWeight("c", 1)), 1, 2), "reject non-unit basis");
        rejects(() -> new V5S1DebrisFeatureWitness.ProjectionSite("a", 0, 0, 0, 0, 0, 101, 0, subBlock),
                "reject site whose after profile does not match actual surfaceY");
    }

    private static void retentionContract() {
        var sediment = new java.util.HashMap<String, Double>(Map.of("source", 10.0, "receiver", 0.0));
        var retained = new java.util.HashMap<String, Double>(Map.of("source", 6.0));
        V5S1DebrisFeatureWitness.moveRetained(sediment, retained, "source", "receiver", 5, true);
        check(retained.get("source") == 1 && retained.get("receiver") == 1,
                "mixed TALUS credits only guaranteed debris and debits the donor without duplicating it");
        sediment.put("receiver", 1.0);
        V5S1DebrisFeatureWitness.moveRetained(sediment, retained, "receiver", "receiver", 1, false);
        check(retained.get("receiver") == 0, "entrainment exhausts the retained balance before any later deposition");
        sediment.put("receiver", 100.0);
        check(retained.get("receiver") == 0, "unattributed sediment replenishment cannot restore washed-out failure debris");
        sediment.put("source", 1.0);
        V5S1DebrisFeatureWitness.moveRetained(sediment, retained, "source", "receiver", 1, true);
        check(retained.get("source") == 0 && retained.get("receiver") == 1,
                "a whole remaining debris stock transfers once and leaves no donor copy");
    }

    private static void check(boolean value, String label) {
        checks++;
        if (!value) throw new AssertionError(label);
    }

    private static void rejects(Runnable action, String label) {
        try { action.run(); } catch (RuntimeException expected) { checks++; return; }
        throw new AssertionError(label);
    }
}
