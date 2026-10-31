package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.natural.SparseTalusRelaxation;

/** Experimental no-go regression; does not establish voxel-visible new terrain. */
public final class V5S1FacetTalusTest {
    private static int checks;

    public static void main(String[] args) {
        var request = V5S1SceneRequest.defaultScene(73);
        var production = V5S1SceneGenerator.generateLegacyV14(request);
        check(production.fingerprint().equals("e447093db4e0e9b88fd0e4a44939548af076c5976937dee38fde66cc106485ad"),
                "frozen historical fixture retains the exact installed .27/v14 history");
        var mesh = V5S1SceneGenerator.initialMeshLegacyV14(request);
        var legacy = V5S1SceneGenerator.talus(mesh);
        var experimental = new SparseTalusRelaxation(mesh, V5S1SceneGenerator.triangles(request),
                legacy.criticalSlope(), legacy.excessDropToleranceMetres(), 256,
                "Experimental uncalibrated PL-facet talus; closed exterior; not production approved");
        var result = SparseLandscapeEvolution.evolveWithRegolithTalusAndDryFailure(mesh,
                V5S1SceneGenerator.planLegacyV14(request), V5S1SceneGenerator.regolith(request, mesh),
                experimental, V5S1SceneGenerator.dryFailure(request, mesh));
        check(result.status() == SparseLandscapeEvolution.Status.UNKNOWN
                        && result.unknownReason() == SparseLandscapeEvolution.UnknownReason.TIME_STEP_UNRESOLVED
                        && (result.detail().equals("Eligible talus facet is unresolved at executable inventory resolution")
                        || result.detail().equals("Funded downhill talus facet has no admissible gradient descent")),
                "coupled experimental result=" + result.status() + "/" + result.unknownReason()
                        + " detail=" + result.detail());
        check(result.history().size() == production.history().history().size(), "same requested epochs");
        check(result.initialNodes().equals(production.history().initialNodes()), "identical initial terrain and inventory");
        check(result.history().getFirst().after().equals(production.history().history().getFirst().after()),
                "identical accepted warm history");
        var terminal = result.history().getLast();
        check(!terminal.complete() && terminal.acceptedSteps() == 0 && terminal.executedYears() == 0,
                "unresolved dry trial is not recorded as an accepted physical step");
        check(terminal.before().equals(terminal.after()) && result.nodes().equals(terminal.before()),
                "unaccepted dry trial rolls back geometry and inventory");
        check(result.transfers().stream().noneMatch(t -> t.epochId().equals(terminal.epochId())),
                "unaccepted dry trial publishes no partial transfer ledger");
        var solid = result.solidBalance();
        double scale = solid.initialSedimentCubicMetres() + solid.detachedBedrockCubicMetres()
                + solid.suppliedSourceCubicMetres();
        check(Math.abs(solid.residualCubicMetres()) <= Math.max(1e-6, scale * 1e-9), "accepted-prefix solid budget closes");
        check(Math.abs(result.waterBalance().residualCubicMetres()) <= 1e-6, "accepted-prefix water budget closes");
        System.out.println("V5_S1_FACET_TALUS_EXPERIMENT_OK checks=" + checks
                + " legacy_fixture_unchanged=true experimental_no_go=true reason=" + result.unknownReason()
                + " detail=" + result.detail()
                + " unresolved_trial_rolled_back=true calibrated=false terrain_increment_accepted=false");
    }

    private static void check(boolean condition, String detail) {
        checks++;
        if (!condition) throw new AssertionError(detail);
    }
}
