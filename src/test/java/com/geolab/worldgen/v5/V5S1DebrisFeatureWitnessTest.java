package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import java.util.Set;

/** Bounded C1/C2 witness for the existing dry TALUS inventory path. */
public final class V5S1DebrisFeatureWitnessTest {
    private static int checks;

    public static void main(String[] args) {
        var request = V5S1SceneRequest.defaultScene(73);
        var scene = V5S1SceneGenerator.generate(request);
        var witness = V5S1DebrisFeatureWitness.compile(scene);
        check(!witness.corridors().isEmpty(), "TALUS transfers form a bounded corridor component");
        check(!witness.candidateApronOrWallFootIds().isEmpty(), "positive receiver stock yields candidates");
        check(witness.ledgerReceiverCandidateIds().containsAll(witness.candidateApronOrWallFootIds())
                && java.util.Collections.disjoint(witness.candidateApronOrWallFootIds(), witness.projectionOmissionIds())
                && witness.projectionOmissionIds().stream().allMatch(witness.ledgerReceiverCandidateIds()::contains),
                "ledger receivers and native candidates are explicitly separated; omissions are reported when present");
        check(witness.ledger().values().stream().allMatch(n -> Math.abs(n.netInputSolidCubicMetres()
                - n.incomingSolidCubicMetres() + n.outgoingSolidCubicMetres()) < 1e-12), "node ledger closes");
        check(witness.corridors().stream().flatMap(c -> c.nodeIds().stream()).distinct().count()
                == witness.ledger().values().stream().filter(n -> n.incomingSolidCubicMetres() > 0
                || n.outgoingSolidCubicMetres() > 0).count(), "components cover exactly TALUS nodes");

        check(witness.projectionSites().stream().map(V5S1DebrisFeatureWitness.ProjectionSite::nodeId).toList()
                .equals(witness.candidateApronOrWallFootIds()), "one site for every projected receiver in canonical order");
        check(witness.projectionSites().stream().map(s -> s.localX() + ":" + s.localZ()).distinct().count()
                == witness.projectionSites().size(), "two receivers cannot claim the same observation point");
        check(witness.candidateApronOrWallFootIds().size() + witness.projectionOmissionIds().size()
                == witness.ledgerReceiverCandidateIds().size(), "every ledger receiver has a site or explicit omission");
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
        }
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
                && witness.fingerprint().equals(repeated.fingerprint()), "site choice and fingerprint are repeat-stable");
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
                + " projection_sites=" + witness.projectionSites().size()
                + " omissions=" + witness.projectionOmissionIds().size()
                + " excluded_neighbor_sediment=" + rejectedNeighborSediment
                + " talus_transfers=" + scene.history().transfers().stream()
                .filter(t -> t.kind() == SparseLandscapeEvolution.TransferKind.TALUS).count()
                + " fingerprint=" + witness.fingerprint());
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
