package com.geolab.qa.materials;

import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.natural.SparseRegolithProduction;
import com.geolab.worldgen.natural.SparseTalusRelaxation;
import com.geolab.worldgen.natural.SparseDryBedrockSlopeFailure;
import com.geolab.worldgen.v5.V5S1Scene;
import com.geolab.worldgen.v5.V5S1SceneGenerator;
import com.geolab.worldgen.v5.V5S1SceneRequest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.TreeMap;

/** QA-only same-prefix experiment; no split package or production API changes. */
final class V5S1FailureCounterfactual {
    private V5S1FailureCounterfactual() {}

    static SparseLandscapeEvolution.Result withoutFailure(V5S1Scene scene) throws ReflectiveOperationException {
        return run(scene, false);
    }

    static SparseLandscapeEvolution.Result withStrongControl(V5S1Scene scene) throws ReflectiveOperationException {
        return run(scene, true);
    }

    private static SparseLandscapeEvolution.Result run(V5S1Scene scene, boolean strong) throws ReflectiveOperationException {
        var request = scene.request();
        var model = scene.history().context().parentId();
        var mesh = invoke(SparseLandscapeEvolution.Mesh.class, "initialMeshForModel",
                new Class<?>[]{String.class, V5S1SceneRequest.class}, model, request);
        var original = invoke(SparseLandscapeEvolution.Plan.class, "plan",
                new Class<?>[]{V5S1SceneRequest.class}, request);
        int failureIndex = failureEpochIndex(original.epochs());
        if (!scene.history().planFingerprint().equals(original.fingerprint()))
            throw new IllegalStateException("Failure counterfactual plan differs from the production scene");
        var epochs = new ArrayList<SparseLandscapeEvolution.Epoch>();
        for (var epoch : original.epochs()) {
            var processes = new HashSet<>(epoch.processes());
            if (!strong) processes.remove(SparseLandscapeEvolution.Process.BEDROCK_SLOPE_FAILURE);
            epochs.add(new SparseLandscapeEvolution.Epoch(epoch.id(), epoch.durationYears(),
                    epoch.rainfallMultiplier(), processes));
        }
        var regolith = invoke(SparseRegolithProduction.class, "regolith",
                new Class<?>[]{V5S1SceneRequest.class, SparseLandscapeEvolution.Mesh.class}, request, mesh);
        var talus = invoke(SparseTalusRelaxation.class, "talus",
                new Class<?>[]{SparseLandscapeEvolution.Mesh.class}, mesh);
        var plan = new SparseLandscapeEvolution.Plan(epochs, original.limits());
        SparseLandscapeEvolution.Result result;
        if (strong) {
            var production = invoke(SparseDryBedrockSlopeFailure.class, "dryFailureForModel",
                    new Class<?>[]{String.class, V5S1SceneRequest.class, SparseLandscapeEvolution.Mesh.class}, model, request, mesh);
            var strengths = new TreeMap<String, SparseDryBedrockSlopeFailure.Strength>();
            production.strengthsByNodeId().forEach((id, value) -> strengths.put(id,
                    new SparseDryBedrockSlopeFailure.Strength(Math.max(1e12, value.cohesionPa()),
                            value.densityKgPerM3(), value.frictionAngleRadians())));
            var controlEvidence = "QA-only same-prefix 1e12 Pa cohesion no-release control; not product calibration";
            var control = production.basalYByNodeId().isEmpty()
                    ? new SparseDryBedrockSlopeFailure(mesh, production.parameters(), strengths,
                            production.releasePolicy(), controlEvidence)
                    : new SparseDryBedrockSlopeFailure(mesh, production.parameters(), strengths,
                            production.releasePolicy(), production.basalYByNodeId(), controlEvidence);
            result = SparseLandscapeEvolution.evolveWithRegolithTalusAndDryFailure(mesh, plan, regolith, talus, control);
        } else result = SparseLandscapeEvolution.evolveWithRegolithAndTalus(mesh, plan, regolith, talus);
        result.requireComplete();
        if (!result.meshFingerprint().equals(scene.history().meshFingerprint())
                || result.history().size() != scene.history().history().size())
            throw new IllegalStateException("Failure counterfactual changes epoch count");
        if (!result.history().get(failureIndex).before().equals(scene.history().history().get(failureIndex).before()))
            throw new IllegalStateException("Failure counterfactual does not share the exact pre-failure state");
        for (int i = 0; i < failureIndex; i++) {
            var actual = scene.history().history().get(i);
            var control = result.history().get(i);
            if (!actual.epochId().equals(control.epochId()) || !actual.before().equals(control.before())
                    || !actual.after().equals(control.after()) || actual.executedYears() != control.executedYears()
                    || actual.acceptedSteps() != control.acceptedSteps() || !control.complete())
                throw new IllegalStateException("Failure counterfactual changes preterminal history at epoch " + i);
        }
        var prefixEpochIds = original.epochs().subList(0, failureIndex).stream()
                .map(SparseLandscapeEvolution.Epoch::id).collect(java.util.stream.Collectors.toSet());
        if (!result.transfers().stream().filter(t -> prefixEpochIds.contains(t.epochId())).toList().equals(
                scene.history().transfers().stream().filter(t -> prefixEpochIds.contains(t.epochId())).toList()))
            throw new IllegalStateException("Failure counterfactual changes prefailure transfer history");
        if (result.transfers().stream().anyMatch(t -> t.kind() == SparseLandscapeEvolution.TransferKind.BEDROCK_SLOPE_FAILURE))
            throw new IllegalStateException("Failure counterfactual unexpectedly releases bedrock");
        return result;
    }

    private static int failureEpochIndex(List<SparseLandscapeEvolution.Epoch> epochs) {
        int found = -1;
        for (int i = 0; i < epochs.size(); i++) {
            if (!epochs.get(i).processes().contains(SparseLandscapeEvolution.Process.BEDROCK_SLOPE_FAILURE)) continue;
            if (found >= 0) throw new IllegalStateException("Failure counterfactual requires one unique failure epoch");
            found = i;
        }
        if (found < 0) throw new IllegalStateException("Failure counterfactual plan has no failure epoch");
        return found;
    }

    private static <T> T invoke(Class<T> resultType, String name, Class<?>[] parameterTypes, Object... arguments)
            throws ReflectiveOperationException {
        var method = V5S1SceneGenerator.class.getDeclaredMethod(name, parameterTypes);
        method.setAccessible(true);
        return resultType.cast(method.invoke(null, arguments));
    }
}
