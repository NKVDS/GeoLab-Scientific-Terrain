package com.geolab.worldgen.v5;

import java.util.List;

/** Independent observations of executed history and one-metre output. */
public final class V5S1Checks {
    private V5S1Checks() {}

    public static void requireC1(V5S1Scene scene) {
        String model = scene.history().context().parentId();
        if (!V5S1SceneGenerator.isSupportedModel(model))
            fail("C1: unsupported V5 model identity");
        requireC1(scene, model);
    }

    static void requireC1(V5S1Scene scene, String model) {
        var initial = V5S1SceneGenerator.initialMeshForModel(model, scene.request());
        requireC1(scene, initial, V5S1SceneGenerator.plan(scene.request()),
                V5S1SceneGenerator.dryFailureForModel(model, scene.request(), initial));
    }

    /** Compatibility alias for the promoted production chronology. */
    public static void requireC1PostFailureReworking(V5S1Scene scene) {
        requireC1(scene);
    }

    static void requireC1LegacyV14(V5S1Scene scene) {
        requireC1(scene, V5S1SceneGenerator.initialMeshLegacyV14(scene.request()),
                V5S1SceneGenerator.planLegacyV14(scene.request()));
    }

    static void requireC1(V5S1Scene scene,
                                  com.geolab.worldgen.natural.SparseLandscapeEvolution.Mesh initial,
                                  com.geolab.worldgen.natural.SparseLandscapeEvolution.Plan plan) {
        requireC1(scene, initial, plan, V5S1SceneGenerator.dryFailure(scene.request(), initial));
    }

    static void requireC1(V5S1Scene scene,
                          com.geolab.worldgen.natural.SparseLandscapeEvolution.Mesh initial,
                          com.geolab.worldgen.natural.SparseLandscapeEvolution.Plan plan,
                          com.geolab.worldgen.natural.SparseDryBedrockSlopeFailure expectedFailure) {
        var request = scene.request();
        var history = scene.history();
        history.requireComplete();
        boolean shelteredSnow = V5S1SceneGenerator.SHELTERED_SNOW_MODEL_VERSION.equals(history.context().parentId())
                || V5S1SceneGenerator.HETEROGENEOUS_SNOW_MODEL_VERSION.equals(history.context().parentId())
                || V5S1SceneGenerator.EXPANDED_DRAINING_MODEL_VERSION.equals(history.context().parentId());
        String expectedSnow = shelteredSnow ? V5S1SnowSnapshot.SHELTERED_MODEL : V5S1SnowSnapshot.MODEL;
        if (!expectedSnow.equals(scene.snow().modelVersion())) fail("C1: snow model differs from scene identity");
        if (shelteredSnow
                && !scene.snow().forcing().equals(V5S1SnowSnapshot.Forcing.development(request)))
            fail("C1: sheltered snow forcing differs from reconstructible scene identity");
        scene.snow().requireBound(request, history.fingerprint(), scene.reconstruction().finalField().fingerprint());
        var weakBand = V5S1InheritedWeakBand.create(request);
        history.requireContext(initial.context());
        if (!history.meshFingerprint().equals(initial.fingerprint())
                || !history.planFingerprint().equals(plan.fingerprint()))
            fail("C1: history does not execute this model/input/plan");
        if (history.regolithModel().isEmpty() || !history.regolithModel().orElseThrow().fingerprint()
                .equals(V5S1SceneGenerator.regolith(request, initial).fingerprint()))
            fail("C1: history has a foreign or missing regolith constitutive model");
        if (history.talusModel().isEmpty() || !history.talusModel().orElseThrow().fingerprint()
                .equals(V5S1SceneGenerator.talus(initial).fingerprint()))
            fail("C1: history has a foreign or missing talus constitutive model");
        if (history.dryBedrockFailureModel().isEmpty() || !history.dryBedrockFailureModel().orElseThrow().fingerprint()
                .equals(expectedFailure.fingerprint()))
            fail("C1: history has a foreign or missing dry bedrock failure constitutive model");
        var talus = history.talusModel().orElseThrow();
        // Observe the final primal graph independently of the relaxation loop.
        for (var edge : initial.edges()) requireStableDebris(history.node(edge.a()), history.node(edge.b()),
                edge.distanceMetres(), talus.criticalSlope(), talus.excessDropToleranceMetres());
        for (var edge : initial.routingOnlyEdges()) requireStableDebris(history.node(edge.a()), history.node(edge.b()),
                edge.distanceMetres(), talus.criticalSlope(), talus.excessDropToleranceMetres());
        if (history.nodes().size() != scene.columns().size() || history.initialNodes().size() != scene.columns().size())
            fail("C1: history node count mismatch");
        var initialById = new java.util.HashMap<String, com.geolab.worldgen.natural.SparseLandscapeEvolution.NodeState>();
        history.initialNodes().forEach(node -> initialById.put(node.id(), node));
        int cornerCount = request.width() * request.depth();
        if (scene.columns().size() != cornerCount + (request.width() - 1) * (request.depth() - 1))
            fail("C1: missing solver nodes");
        if (!scene.reconstruction().triangles().equals(V5S1SceneGenerator.triangles(request)))
            fail("C1: foreign publication topology");
        var areas = new java.util.HashMap<String, Double>();
        initial.nodes().forEach(node -> areas.put(node.id(), node.areaSquareMetres()));
        var initialParameters = new java.util.HashMap<String, com.geolab.worldgen.natural.SparseLandscapeEvolution.Parameters>();
        initial.nodes().forEach(node -> initialParameters.put(node.id(), node.parameters()));
        double cut = 0, stock = 0, totalArea = 0;
        var depositedByNode = new java.util.HashMap<String, Double>();
        var mobileByNode = new java.util.HashMap<String, Double>();
        var cutByNode = new java.util.HashMap<String, Double>();
        var failureCutByNode = new java.util.HashMap<String, Double>();
        for (var t : history.transfers()) {
            double v = t.solidCubicMetres();
            switch (t.kind()) {
                case REGOLITH_PRODUCTION -> {
                    depositedByNode.merge(t.toId(), v, Double::sum);
                    cutByNode.merge(t.toId(), v, Double::sum);
                }
                case HILLSLOPE, TALUS -> {
                    depositedByNode.merge(t.fromId(), -v, Double::sum);
                    depositedByNode.merge(t.toId(), v, Double::sum);
                }
                case BEDROCK_SLOPE_FAILURE -> {
                    depositedByNode.merge(t.toId(), v, Double::sum);
                    cutByNode.merge(t.fromId(), v, Double::sum);
                    failureCutByNode.merge(t.fromId(), v, Double::sum);
                }
                case SEDIMENT_ENTRAINMENT -> {
                    depositedByNode.merge(t.fromId(), -v, Double::sum);
                    mobileByNode.merge(t.fromId(), v, Double::sum);
                }
                case BEDROCK_DETACHMENT -> {
                    mobileByNode.merge(t.fromId(), v, Double::sum);
                    cutByNode.merge(t.fromId(), v, Double::sum);
                }
                case DEPOSITION -> {
                    mobileByNode.merge(t.toId(), -v, Double::sum);
                    depositedByNode.merge(t.toId(), v, Double::sum);
                }
                case STREAM_TRANSPORT -> {
                    mobileByNode.merge(t.fromId(), -v, Double::sum);
                    mobileByNode.merge(t.toId(), v, Double::sum);
                }
                case BOUNDARY_EXPORT -> mobileByNode.merge(t.fromId(), -v, Double::sum);
                case BOUNDARY_IMPORT -> fail("C1: this finite S1 has no external solid source");
            }
        }
        for (int index = 0; index < scene.columns().size(); index++) {
            boolean centre = index >= cornerCount;
            int rowWidth = centre ? request.width() - 1 : request.width();
            int offset = centre ? index - cornerCount : index;
            int x = offset % rowWidth, z = offset / rowWidth;
            var column = scene.columns().get(index);
            if (column.x() != x || column.z() != z || !Double.isFinite(column.surfaceElevationMetres())
                    || !Double.isFinite(column.bedrockElevationMetres()) || !Double.isFinite(column.initialElevationMetres())
                    || column.sedimentThicknessMetres() < 0 || column.surfaceElevationMetres() < -1500
                    || column.surfaceElevationMetres() > 4000) fail("C1: invalid final physical column");
            var node = history.node(centre ? V5S1SceneGenerator.centreId(x, z) : V5S1SceneGenerator.nodeId(x, z));
            double area = areas.get(node.id()); totalArea += area;
            var before = initialById.get(node.id());
            double localTolerance = Math.max(1e-7, Math.abs(cutByNode.getOrDefault(node.id(), 0.0)) * 1e-8);
            if (Math.abs(node.sedimentSolidCubicMetres() - depositedByNode.getOrDefault(node.id(), 0.0)) > localTolerance
                    || Math.abs(node.mobileSolidCubicMetres() - mobileByNode.getOrDefault(node.id(), 0.0)) > localTolerance
                    || Math.abs((before.bedrockYMetres() - node.bedrockYMetres()) * area
                            - cutByNode.getOrDefault(node.id(), 0.0)) > localTolerance)
                fail("C1: local material stock is not funded by its observed source/transport path");
            if (before == null || column.initialElevationMetres() != before.bedrockYMetres()
                    || before.sedimentBulkThicknessMetres() != 0 || before.mobileSolidCubicMetres() != 0
                    || before.retainedRunoffCubicMetres() != 0 || node.areaSquareMetres() != area
                    || node.xMetres() != (x + (centre ? .5 : 0)) * request.cellSizeMetres()
                    || node.zMetres() != (z + (centre ? .5 : 0)) * request.cellSizeMetres())
                fail("C1: foreign initial condition or control volume");
            if (initialParameters.get(node.id()).streamErodibility() != V5S1Lithology.at(request.seed(),
                    node.xMetres(), node.zMetres()).streamErodibility()
                    * weakBand.streamMultiplierAt(node.xMetres(), node.zMetres()))
                fail("C1: initial node incision parameter differs from inherited lithology and weak-band scenario");
            if (initialParameters.get(node.id()).diffusivitySquareMetresPerYear()
                    != V5S1Lithology.at(request.seed(), node.xMetres(), node.zMetres())
                            .sedimentDiffusivitySquareMetresPerYear())
                fail("C1: sediment transport coefficient differs from inherited host lithology");
            double expectedConcentration = V5S1SceneGenerator.VALLEY_FILL_MODEL_VERSION
                    .equals(history.context().parentId())
                    || V5S1SceneGenerator.VALLEY_SHOULDERS_MODEL_VERSION.equals(history.context().parentId())
                    || V5S1SceneGenerator.EXPERIMENTAL_FINITE_SOURCE_FILL_MODEL_VERSION
                            .equals(history.context().parentId())
                    || V5S1SceneGenerator.SHELTERED_SNOW_MODEL_VERSION.equals(history.context().parentId())
                    || V5S1SceneGenerator.HETEROGENEOUS_SNOW_MODEL_VERSION.equals(history.context().parentId())
                    || V5S1SceneGenerator.EXPANDED_DRAINING_MODEL_VERSION.equals(history.context().parentId())
                    || V5S1HeterogeneousFailureLayer.MODEL.equals(history.context().parentId())
                    || V5S1SceneGenerator.EXPERIMENTAL_RIDGE_SADDLE_MODEL_VERSION
                            .equals(history.context().parentId())
                    ? V5S1ValleyFillTransport.concentration(request, node.xMetres(), node.zMetres()) : .00001;
            if (initialParameters.get(node.id()).transportConcentration() != expectedConcentration)
                fail("C1: stream transport capacity differs from the declared model scenario");
            if (column.bedrockElevationMetres() != node.bedrockYMetres()
                    || column.sedimentThicknessMetres() != node.sedimentBulkThicknessMetres()) fail("C1: foreign history column");
            var reconstructed = scene.reconstruction().finalField().sample(node.xMetres(), node.zMetres());
            if (Math.abs(reconstructed.bedrockYMetres() - node.bedrockYMetres()) > 1e-8
                    || Math.abs(reconstructed.bulkSedimentThicknessMetres() - node.sedimentBulkThicknessMetres()) > 1e-8)
                fail("C1: publication field differs from executed final nodes");
            if (column.bedrockElevationMetres() > column.initialElevationMetres()) fail("C1: rock created by incision");
            cut += (column.initialElevationMetres() - column.bedrockElevationMetres()) * area;
            stock += column.sedimentThicknessMetres() * area * (1 - node.porosity());
            if (node.retainedRunoffCubicMetres() != 0) fail("C1: ponding requires unsupported lake hydraulics");
        }
        if (!expectedFailure.basalYByNodeId().isEmpty()) {
            for (var node : history.initialNodes()) {
                double availableDepth = node.bedrockYMetres()
                        - expectedFailure.basalYByNodeId().get(node.id());
                double releasedDepth = failureCutByNode.getOrDefault(node.id(), 0.0) / node.areaSquareMetres();
                double rounding = Math.max(1e-9, 16 * Math.ulp(Math.max(1, availableDepth)));
                if (!Double.isFinite(releasedDepth) || releasedDepth > availableDepth + rounding)
                    fail("C1: cumulative dry failure debit exceeds its fixed layer inventory at " + node.id());
            }
        }
        var solid = history.solidBalance();
        double tolerance = Math.max(1e-6, cut * 1e-8);
        double produced = history.transfers().stream().filter(t -> t.kind()
                == com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind.REGOLITH_PRODUCTION)
                .mapToDouble(t -> t.solidCubicMetres()).sum();
        double incised = history.transfers().stream().filter(t -> t.kind()
                == com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind.BEDROCK_DETACHMENT
                || t.kind() == com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind.BEDROCK_SLOPE_FAILURE)
                .mapToDouble(t -> t.solidCubicMetres()).sum();
        if (!(produced > 0) || Math.abs(cut - produced - incised) > tolerance)
            fail("C1: rock loss must be funded by observed production, incision and slope-failure transfers");
        if (Math.abs(cut - solid.detachedBedrockCubicMetres()) > tolerance
                || Math.abs(stock - solid.finalSedimentCubicMetres()) > tolerance
                || Math.abs(cut - stock - solid.exportedCubicMetres() - solid.mobileStorageCubicMetres()) > tolerance)
            fail("C1: observed cut/stock/export do not close");
        var water = history.waterBalance();
        double rain = totalArea * request.rainfallMetresPerYear() * request.durationYears();
        if (Math.abs(water.rainfallCubicMetres() - rain) > Math.max(1e-6, rain * 1e-8)
                || Math.abs(water.residualCubicMetres()) > Math.max(1e-6, rain * 1e-8)) fail("C1: water budget drift");
        double hullArea = (request.width() - 1.0) * (request.depth() - 1.0) * request.cellSizeMetres() * request.cellSizeMetres();
        if (Math.abs(totalArea - hullArea) > 1e-7
                || Math.abs(scene.reconstruction().finalField().integratedSolidVolumeCubicMetres() - stock) > tolerance)
            fail("C1: control-volume and continuous publication inventories differ");
    }

    public static void requireC2(V5S1Scene scene, List<V5S1BlockColumn> mapped) {
        int maxX = (int) ((scene.request().width() - 1) * scene.request().cellSizeMetres());
        int maxZ = (int) ((scene.request().depth() - 1) * scene.request().cellSizeMetres());
        if (mapped.size() != (maxX + 1) * (maxZ + 1)) fail("C2: mapped count mismatch");
        boolean[] seen = new boolean[mapped.size()];
        for (var block : mapped) {
            if (block.x() < 0 || block.x() > maxX || block.z() < 0 || block.z() > maxZ) fail("C2: outside support");
            int i = block.z() * (maxX + 1) + block.x();
            if (seen[i]) fail("C2: duplicate column");
            seen[i] = true;
            // Independent simplex weights, rather than calling the field sampler again.
            double gx = block.x() / scene.request().cellSizeMetres(), gz = block.z() / scene.request().cellSizeMetres();
            int x = Math.min((int) gx, scene.request().width() - 2);
            int z = Math.min((int) gz, scene.request().depth() - 2);
            double u = gx - x, v = gz - z;
            V5S1Scene.Column a, b;
            double wa, wb, wc;
            if (v <= u && v <= 1 - u) {
                a = scene.column(x, z); b = scene.column(x + 1, z);
                wa = 1 - u - v; wb = u - v; wc = 2 * v;
            } else if (1 - u <= v && 1 - u <= 1 - v) {
                a = scene.column(x + 1, z); b = scene.column(x + 1, z + 1);
                wa = u - v; wb = u + v - 1; wc = 2 * (1 - u);
            } else if (1 - v <= u && 1 - v <= 1 - u) {
                a = scene.column(x + 1, z + 1); b = scene.column(x, z + 1);
                wa = u + v - 1; wb = v - u; wc = 2 * (1 - v);
            } else {
                a = scene.column(x, z + 1); b = scene.column(x, z);
                wa = v - u; wb = 1 - u - v; wc = 2 * u;
            }
            var c = scene.centreColumn(x, z);
            double rock = wa * a.bedrockElevationMetres() + wb * b.bedrockElevationMetres() + wc * c.bedrockElevationMetres();
            double surface = wa * a.surfaceElevationMetres() + wb * b.surfaceElevationMetres() + wc * c.surfaceElevationMetres();
            if (Math.abs((block.surfaceY() + block.surfaceQuantizationMetres()) - surface) > 1e-8
                    || block.surfaceY() > surface + 1e-8 || surface - block.surfaceY() >= 1.00000001
                    || block.bedrockTopY() > rock + 1e-8 || rock - block.bedrockTopY() >= 1.00000001)
                fail("C2: solid projection exceeds one-metre error");
            if (block.snowLayers() != scene.snow().layers(block.x(), block.z()))
                fail("C2: snow projection differs from the frozen finite event");
            if (block.lithology() != V5S1Lithology.at(scene.request().seed(), block.x(), block.z()))
                fail("C2: rock projection differs from the inherited lithology field");
        }
    }
    private static void requireStableDebris(com.geolab.worldgen.natural.SparseLandscapeEvolution.NodeState a,
                                            com.geolab.worldgen.natural.SparseLandscapeEvolution.NodeState b,
                                            double distance, double slope, double tolerance) {
        double drop = a.surfaceYMetres() - b.surfaceYMetres();
        var donor = drop >= 0 ? a : b;
        if (donor.sedimentBulkThicknessMetres() > tolerance
                && Math.abs(drop) - slope * distance > tolerance + 1e-10)
            fail("C1: final graph has unstable loose debris under its declared relaxation model");
    }
    private static void fail(String message) { throw new IllegalStateException(message); }
}
