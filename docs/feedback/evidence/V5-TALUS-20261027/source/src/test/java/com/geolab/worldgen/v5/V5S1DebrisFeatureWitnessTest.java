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
