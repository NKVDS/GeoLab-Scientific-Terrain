package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseLandscapeEvolution;

/** Focused contract for the v19 initial cross-channel width slice. */
public final class V5S1VariableTributaryWidthTest {
    public static void main(String[] args) {
        var request = V5S1SceneRequest.defaultScene(73L);
        check(V5S1SceneGenerator.isSupportedModel(V5S1SceneGenerator.MODEL_VERSION), "v17 remains supported");
        check(V5S1SceneGenerator.isSupportedModel(V5S1SceneGenerator.FINITE_BEDROCK_MODEL_VERSION), "v18 remains supported");
        check(V5S1SceneGenerator.isSupportedModel(V5S1SceneGenerator.VARIABLE_TRIBUTARY_WIDTH_MODEL_VERSION), "v19 is supported");
        check(V5S1WorldNbt.requireGenerationIdentity(V5S1ChunkGenerator.VARIABLE_TRIBUTARY_WIDTH_GENERATION_IDENTITY)
                .equals(V5S1ChunkGenerator.VARIABLE_TRIBUTARY_WIDTH_GENERATION_IDENTITY), "finite v19 world identity is accepted");
        check(V5S1WorldNbt.requireGenerationIdentity(V5S1PlayableChunkGenerator.VARIABLE_TRIBUTARY_WIDTH_GENERATION_IDENTITY)
                .equals(V5S1PlayableChunkGenerator.VARIABLE_TRIBUTARY_WIDTH_GENERATION_IDENTITY), "playable v19 world identity is accepted");
        check(V5S1WorldNbt.requireGenerationIdentity(V5S1ChunkGenerator.GENERATION_IDENTITY)
                .equals(V5S1ChunkGenerator.GENERATION_IDENTITY), "legacy v17 finite identity remains accepted");
        check(V5S1WorldNbt.requireGenerationIdentity(V5S1PlayableChunkGenerator.FINITE_BEDROCK_GENERATION_IDENTITY)
                .equals(V5S1PlayableChunkGenerator.FINITE_BEDROCK_GENERATION_IDENTITY), "legacy v18 playable identity remains accepted");

        var reference = V5S1SceneGenerator.initialMesh(request, V5S1InheritedWeakBand.create(request), false);
        var referenceAreas = V5S1InheritedTributaries.referenceCatchmentArea(reference);
        var repeatedAreas = V5S1InheritedTributaries.referenceCatchmentArea(reference);
        check(referenceAreas.equals(repeatedAreas), "frozen pre-incision catchment accumulation is deterministic");
        double totalControlArea = reference.nodes().stream().mapToDouble(SparseLandscapeEvolution.Node::areaSquareMetres).sum();
        double outletArea = referenceAreas.get(V5S1SceneGenerator.nodeId(request.outletX(), request.outletZ()));
        check(Math.abs(outletArea - totalControlArea) <= Math.max(1e-7, totalControlArea * 1e-10),
                "all reference control area reaches the declared supported outlet");
        double maximumArea = referenceAreas.values().stream().mapToDouble(Double::doubleValue).max().orElseThrow();
        double cellArea = request.cellSizeMetres() * request.cellSizeMetres();
        check(V5S1InheritedTributaries.supportRadiusForArea(0, cellArea, maximumArea) == 1.5,
                "zero contributing area maps to the minimum bounded support");
        check(V5S1InheritedTributaries.supportRadiusForArea(maximumArea, cellArea, maximumArea) == 3.0,
                "maximum contributing area maps to the maximum bounded support");
        double previousArea = -1;
        double previousRadius = -1;
        for (double area : new java.util.TreeSet<>(referenceAreas.values())) {
            double radius = V5S1InheritedTributaries.supportRadiusForArea(area, cellArea, maximumArea);
            check(Double.isFinite(radius) && radius >= 1.5 && radius <= 3.0,
                    "log-area mapping remains finite and bounded");
            check(area >= previousArea && radius >= previousRadius, "support radius is monotone in contributing area");
            previousArea = area;
            previousRadius = radius;
        }
        double firstStationRadius = V5S1InheritedTributaries.variableSupportRadius(
                request, 3.0, 4.0, referenceAreas);
        double lastStationRadius = V5S1InheritedTributaries.variableSupportRadius(
                request, 6.0, 8.0, referenceAreas);
        check(firstStationRadius != lastStationRadius, "reference contributing area yields observable along-reach width variation");

        for (int x = 0; x <= request.width() - 1; x++) {
            double radius = V5S1InheritedTributaries.variableSupportRadius(
                    request, x, request.outletZ(), referenceAreas);
            check(radius >= 1.5 && radius <= 3.0, "support radius is bounded along the trunk");
        }
        for (int x = 0; x < request.width(); x++) {
            for (int z = 0; z < request.depth(); z++) {
                check(Double.doubleToLongBits(V5S1InheritedTributaries.incisionsMetres(request, x, z))
                        == Double.doubleToLongBits(V5S1InheritedTributaries.incisionsMetres(request, x, z, null)),
                        "v17 fixed-width path is unchanged");
            }
        }

        SparseLandscapeEvolution.Mesh oldMesh = V5S1SceneGenerator.initialMeshForModel(
                V5S1SceneGenerator.MODEL_VERSION, request);
        SparseLandscapeEvolution.Mesh newMesh = V5S1SceneGenerator.initialMeshForModel(
                V5S1SceneGenerator.VARIABLE_TRIBUTARY_WIDTH_MODEL_VERSION, request);
        check(oldMesh.edges().equals(newMesh.edges()), "routing conductance graph is unchanged");
        check(oldMesh.routingOnlyEdges().equals(newMesh.routingOnlyEdges()), "routing-only graph is unchanged");
        check(sameBoundaryRouting(oldMesh, newMesh), "boundary routing is unchanged apart from the versioned contract id");
        check(oldMesh.nodes().size() == newMesh.nodes().size(), "node count is unchanged");
        boolean widthChanged = false;
        for (int i = 0; i < oldMesh.nodes().size(); i++) {
            var oldNode = oldMesh.nodes().get(i);
            var newNode = newMesh.nodes().get(i);
            check(oldNode.id().equals(newNode.id()) && oldNode.areaSquareMetres() == newNode.areaSquareMetres(),
                    "control-volume planform is unchanged");
            check(oldNode.parameters().equals(newNode.parameters()), "material inputs are unchanged");
            widthChanged |= oldNode.bedrockYMetres() != newNode.bedrockYMetres();
        }
        check(widthChanged, "v19 changes initial cross-channel width geometry");
        check(V5S1SceneGenerator.plan(request).equals(V5S1SceneGenerator.plan(request)), "chronology remains deterministic");
        try {
            var scene = V5S1SceneGenerator.generateModel(
                    V5S1SceneGenerator.VARIABLE_TRIBUTARY_WIDTH_MODEL_VERSION, request);
            check(scene.history().context().parentId().equals(V5S1SceneGenerator.VARIABLE_TRIBUTARY_WIDTH_MODEL_VERSION),
                    "v19 executes under its own saved model identity");
            check(V5S1Archive.read(V5S1Archive.write(scene)).fingerprint().equals(scene.fingerprint()),
                    "v19 archive reconstruction preserves its identity");
        } catch (java.io.IOException invalid) {
            throw new AssertionError("v19 archive should round-trip", invalid);
        }
        System.out.println("V5_S1_VARIABLE_TRIBUTARY_WIDTH_OK");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static boolean sameBoundaryRouting(SparseLandscapeEvolution.Mesh a, SparseLandscapeEvolution.Mesh b) {
        if (a.ports().size() != b.ports().size()) return false;
        for (int i = 0; i < a.ports().size(); i++) {
            var left = a.ports().get(i);
            var right = b.ports().get(i);
            if (!left.id().equals(right.id()) || !left.supportEvidence().equals(right.supportEvidence())
                    || !left.inside().equals(right.inside()) || !left.outside().equals(right.outside())
                    || left.mode() != right.mode() || left.externalSurfaceYMetres() != right.externalSurfaceYMetres()
                    || left.inflowWaterCubicMetresPerSecond() != right.inflowWaterCubicMetresPerSecond()
                    || left.allowWaterExport() != right.allowWaterExport()
                    || left.allowSolidExport() != right.allowSolidExport()
                    || left.sourceSolidCubicMetres() != right.sourceSolidCubicMetres()
                    || left.sourceDeliveryCubicMetresPerYear() != right.sourceDeliveryCubicMetresPerYear()
                    || left.exportTransportConcentration() != right.exportTransportConcentration()) return false;
        }
        return true;
    }
}
