package com.geolab.qa.materials;

import com.geolab.worldgen.natural.SparseDryBedrockSlopeFailure;
import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.natural.SparseRegolithProduction;
import com.geolab.worldgen.natural.SparseTalusRelaxation;
import com.geolab.worldgen.v5.V5S1InheritedOpenHollow;
import com.geolab.worldgen.v5.V5S1InheritedRockSill;
import com.geolab.worldgen.v5.V5S1Scene;
import com.geolab.worldgen.v5.V5S1SceneGenerator;
import com.geolab.worldgen.v5.V5S1SceneRequest;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.function.ToDoubleFunction;
import static com.geolab.worldgen.natural.SparseLandscapeEvolution.*;

/** QA-only exact-model counterfactuals for supplied inherited relief. */
final class V5S1InheritedFeatureControl {
    private V5S1InheritedFeatureControl() {}

    static V5S1Scene withoutRockSill(V5S1Scene actual) throws ReflectiveOperationException {
        return withoutRelief(actual, "rock-sill", -1, node -> V5S1InheritedRockSill.reliefMetres(
                actual.request(), node.xMetres(), node.zMetres()));
    }

    static V5S1Scene withoutOpenHollow(V5S1Scene actual) throws ReflectiveOperationException {
        return withoutRelief(actual, "open-hollow", 1, node -> V5S1InheritedOpenHollow.depthMetres(
                actual.request(), node.xMetres(), node.zMetres()));
    }

    private static V5S1Scene withoutRelief(V5S1Scene actual, String feature, double elevationSign,
                                           ToDoubleFunction<Node> suppliedRelief)
            throws ReflectiveOperationException {
        String model = actual.history().context().parentId();
        V5S1SceneRequest request = actual.request();
        Mesh production = invoke(Mesh.class, "initialMeshForModel",
                new Class<?>[]{String.class, V5S1SceneRequest.class}, model, request);
        actual.history().requireComplete();
        if (!actual.history().meshFingerprint().equals(production.fingerprint()))
            throw new IllegalStateException("Inherited-feature control does not match the actual model mesh: " + model);

        boolean changed = false;
        var nodes = new ArrayList<Node>(production.nodes().size());
        for (Node node : production.nodes()) {
            double relief = suppliedRelief.applyAsDouble(node);
            if (!(relief >= 0) || !Double.isFinite(relief))
                throw new IllegalStateException("Invalid supplied " + feature + " relief at " + node.id());
            changed |= relief > 0;
            nodes.add(new Node(node.id(), node.xMetres(), node.zMetres(), node.areaSquareMetres(),
                    node.bedrockYMetres() + elevationSign * relief, node.sedimentBulkThicknessMetres(), node.porosity(),
                    node.rainfallMetresPerYear(), node.runoffFraction(), node.parameters()));
        }
        if (!changed) throw new IllegalStateException("Model has no supplied " + feature + " relief");
        Mesh control = new Mesh(production.context(), nodes, production.edges(), production.boundaryNodeIds(),
                production.ports(), production.disjointAreaEvidence(), production.completeExteriorSupport(),
                production.completeBoundaryEvidence(), production.routingOnlyEdges());
        for (Node original : production.nodes()) {
            Node counterfactual = control.nodes().stream().filter(node -> node.id().equals(original.id()))
                    .findFirst().orElseThrow();
            if (original.rainfallMetresPerYear() != counterfactual.rainfallMetresPerYear()
                    || original.runoffFraction() != counterfactual.runoffFraction()
                    || !original.parameters().equals(counterfactual.parameters()))
                throw new IllegalStateException("Inherited-feature control changed constitutive inputs: " + original.id());
        }
        Plan plan = invoke(Plan.class, "plan", new Class<?>[]{V5S1SceneRequest.class}, request);
        SparseRegolithProduction regolith = invoke(SparseRegolithProduction.class, "regolith",
                new Class<?>[]{V5S1SceneRequest.class, Mesh.class}, request, control);
        SparseTalusRelaxation talus = invoke(SparseTalusRelaxation.class, "talus",
                new Class<?>[]{Mesh.class}, control);
        SparseDryBedrockSlopeFailure failure = invoke(SparseDryBedrockSlopeFailure.class, "dryFailureForModel",
                new Class<?>[]{String.class, V5S1SceneRequest.class, Mesh.class}, model, request, control);
        var history = SparseLandscapeEvolution.evolveWithRegolithTalusAndDryFailure(
                control, plan, regolith, talus, failure);
        history.requireComplete();
        var columns = new ArrayList<V5S1Scene.Column>();
        for (int z = 0; z < request.depth(); z++) for (int x = 0; x < request.width(); x++)
            columns.add(column(x, z, history.node(V5S1SceneGenerator.nodeId(x, z)), control));
        for (int z = 0; z < request.depth() - 1; z++) for (int x = 0; x < request.width() - 1; x++) {
            String id = invoke(String.class, "centreId", new Class<?>[]{int.class, int.class}, x, z);
            columns.add(column(x, z, history.node(id), control));
        }
        var triangles = invoke(java.util.List.class, "triangles", new Class<?>[]{V5S1SceneRequest.class}, request);
        return new V5S1Scene(request, columns, history,
                SparseHistoryReconstruction.freeze(control, plan, history, triangles));
    }

    private static V5S1Scene.Column column(int x, int z, NodeState state, Mesh mesh) {
        var initial = mesh.nodes().stream().filter(node -> node.id().equals(state.id())).findFirst().orElseThrow();
        return new V5S1Scene.Column(x, z, initial.bedrockYMetres(), state.bedrockYMetres(),
                state.sedimentBulkThicknessMetres());
    }

    private static <T> T invoke(Class<T> resultType, String name, Class<?>[] parameterTypes, Object... arguments)
            throws ReflectiveOperationException {
        Method method = V5S1SceneGenerator.class.getDeclaredMethod(name, parameterTypes);
        method.setAccessible(true);
        return resultType.cast(method.invoke(null, arguments));
    }
}
