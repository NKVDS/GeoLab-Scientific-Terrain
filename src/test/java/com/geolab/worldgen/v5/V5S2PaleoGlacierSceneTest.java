package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseGlacialHistory;

/** Scenario-level regression: V5 S2 is a causal continuation, not a V3 landform template. */
public final class V5S2PaleoGlacierSceneTest {
    private static int checks;
    public static void main(String[] args) {
        var first = V5S2PaleoGlacierScene.generate(73);
        var second = V5S2PaleoGlacierScene.generate(73);
        V5S2PaleoGlacierChecks.requireC1(first);
        check(first.fingerprint().equals(second.fingerprint()), "same V5 S2 input freezes the same full continuation");
        check(!first.landscape().fingerprint().equals(first.glacier().fingerprint()),
                "glacier continuation receives its own executed identity");
        check(first.glacier().transfers().stream().anyMatch(t -> t.kind() == SparseGlacialHistory.TransferKind.BEDROCK_DETACHMENT),
                "actual glacier bedrock debit funds the scenario");
        check(first.glacier().transfers().stream().anyMatch(t -> t.kind() == SparseGlacialHistory.TransferKind.DEBRIS_DEPOSITION),
                "warm retreat deposits only actual glacier debris");
        check(first.glacier().history().get(0).after().stream().mapToDouble(SparseGlacialHistory.NodeState::iceCubicMetres).sum()
                        > first.glacier().iceBalance().finalIceCubicMetres(),
                "cold epoch retains more ice than the modern retired snapshot");
        var stale = new SparseGlacialHistory.Plan(new SparseGlacialHistory.InitialConditions("stale", "fixture",
                first.glacierPlan().initialConditions().cells()), first.glacierPlan().physics(),
                first.glacierPlan().boundaries(), first.glacierPlan().epochs(), first.glacierPlan().limits());
        rejects(() -> SparseGlacialHistory.evolve(first.mesh(), first.landscape(), first.landscapePlan(), stale),
                "stale ice survey cannot attach to a different landscape execution");
        var missingBoundary = new SparseGlacialHistory.Plan(first.glacierPlan().initialConditions(), first.glacierPlan().physics(),
                first.glacierPlan().boundaries().subList(1, first.glacierPlan().boundaries().size()),
                first.glacierPlan().epochs(), first.glacierPlan().limits());
        var unsupported = SparseGlacialHistory.evolve(first.mesh(), first.landscape(), first.landscapePlan(), missingBoundary);
        check(unsupported.status() == SparseGlacialHistory.Status.UNKNOWN && unsupported.workConsumed() == 0,
                "missing ice-boundary evidence produces no partial V5 glacier geometry");
        var steepRequest = V5S1SceneRequest.defaultScene(73);
        var steepMesh = V5S1SceneGenerator.initialMesh(steepRequest);
        // Isolate the slope applicability check from the separately unsupported
        // regolith-to-glacier constitutive continuation.
        var steepPlan = new com.geolab.worldgen.natural.SparseLandscapeEvolution.Plan(java.util.List.of(
                new com.geolab.worldgen.natural.SparseLandscapeEvolution.Epoch("steep-rainfall-control", 1000, 1,
                        java.util.Set.of(com.geolab.worldgen.natural.SparseLandscapeEvolution.Process.STREAM_EROSION,
                                com.geolab.worldgen.natural.SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION))),
                V5S1SceneGenerator.plan(steepRequest).limits());
        var steepLandscape = com.geolab.worldgen.natural.SparseLandscapeEvolution.evolve(steepMesh, steepPlan);
        steepLandscape.requireComplete();
        var steepIcePlan = V5S2PaleoGlacierScene.glacierPlan(steepMesh, steepLandscape);
        var steepIce = SparseGlacialHistory.evolve(steepMesh, steepLandscape, steepPlan, steepIcePlan);
        check(steepIce.status() == SparseGlacialHistory.Status.UNKNOWN
                        && steepIce.unknownReason() == SparseGlacialHistory.UnknownReason.SHALLOW_ICE_SUPPORT_EXCEEDED,
                "S1 high-relief rainfall control cannot inherit low-slope glacier fixture approval");
        rejects(steepIce::requireComplete, "unsupported S1 glacier cannot publish a complete history");
        System.out.println("V5_S2_PALEO_GLACIER_OK checks=" + checks + " fingerprint=" + first.fingerprint()
                + " cold_ice_m3=" + first.glacier().history().get(0).after().stream()
                    .mapToDouble(SparseGlacialHistory.NodeState::iceCubicMetres).sum()
                + " detached_m3=" + first.glacier().solidBalance().detachedRockCubicMetres()
                + " deposited_m3=" + first.glacier().solidBalance().depositedCubicMetres());
    }
    private static void check(boolean value, String label) { checks++; if (!value) throw new AssertionError(label); }
    private static void rejects(Runnable action, String label) {
        checks++; try { action.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError(label);
    }
}
