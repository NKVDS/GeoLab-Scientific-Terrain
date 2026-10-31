package com.geolab.worldgen.v5;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.natural.SparseRegolithProduction;
import com.geolab.worldgen.natural.SparseTalusRelaxation;
import com.geolab.worldgen.natural.SparseDryBedrockSlopeFailure;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import static com.geolab.worldgen.natural.SparseLandscapeEvolution.*;

/** G1 for a finite, ice-free inherited valley; no V4 assembler or publication. */
public final class V5S1SceneGenerator {
    public static final String MODEL_VERSION = "v5-s1-inherited-open-hollow-history-v17";
    public static final String FINITE_BEDROCK_MODEL_VERSION = "v5-s1-inherited-open-hollow-finite-bedrock-history-v18";
    public static final String VARIABLE_TRIBUTARY_WIDTH_MODEL_VERSION =
            "v5-s1-inherited-open-hollow-variable-tributary-width-history-v19";
    public static final String SECOND_ORDER_TRIBUTARY_MODEL_VERSION =
            "v5-s1-inherited-open-hollow-second-order-tributary-history-v20";
    public static final String CURVED_CENTRAL_TRUNK_MODEL_VERSION =
            "v5-s1-inherited-open-hollow-second-order-tributary-curved-trunk-history-v21";
    public static final String MAIN_TRUNK_PROFILE_MODEL_VERSION =
            "v5-s1-inherited-open-hollow-main-trunk-sill-chain-history-v22";
    static final String LEGACY_V14_MODEL_VERSION = "v5-s1-weak-band-cohesion-inherited-tributaries-history-v14";
    public static final String POST_FAILURE_REWORKING_MODEL_VERSION = "v5-s1-post-failure-fluvial-reworking-history-v15";
    /** Uncalibrated finite F07 erodible bedrock thickness for the V5 S1 scenario. */
    public static final double F07_BEDROCK_THICKNESS_METRES = 4.0;
    /** Uniform counterfactual reference; the production proxy follows inherited host lithology. */
    public static final double SEDIMENT_DIFFUSIVITY_SQUARE_METRES_PER_YEAR = .03;
    private V5S1SceneGenerator() {}

    public static V5S1Scene generate(V5S1SceneRequest request) { return generate(request, () -> false); }

    public static V5S1Scene generate(V5S1SceneRequest request, java.util.function.BooleanSupplier cancelled) {
        return generate(request, cancelled, false);
    }

    /** Explicit F07 candidate; the frozen default keeps the v17 production identity. */
    public static V5S1Scene generateFiniteBedrockLayer(V5S1SceneRequest request) {
        return generateFiniteBedrockLayer(request, () -> false);
    }

    public static V5S1Scene generateFiniteBedrockLayer(V5S1SceneRequest request,
                                                       java.util.function.BooleanSupplier cancelled) {
        return generate(request, cancelled, false, true, true, true, false);
    }

    public static V5S1Scene generateVariableTributaryWidth(V5S1SceneRequest request) {
        return generateVariableTributaryWidth(request, () -> false);
    }

    public static V5S1Scene generateVariableTributaryWidth(V5S1SceneRequest request,
                                                            java.util.function.BooleanSupplier cancelled) {
        return generate(request, cancelled, false, false, true, true, true);
    }

    public static V5S1Scene generateSecondOrderTributary(V5S1SceneRequest request) {
        return generateSecondOrderTributary(request, () -> false);
    }

    public static V5S1Scene generateSecondOrderTributary(V5S1SceneRequest request,
                                                         java.util.function.BooleanSupplier cancelled) {
        return generate(request, cancelled, false, false, true, true, true, true);
    }

    public static V5S1Scene generateCurvedCentralTrunk(V5S1SceneRequest request) {
        return generateCurvedCentralTrunk(request, () -> false);
    }

    public static V5S1Scene generateCurvedCentralTrunk(V5S1SceneRequest request,
                                                       java.util.function.BooleanSupplier cancelled) {
        return generate(request, cancelled, false, false, true, true, true, true, true);
    }

    public static V5S1Scene generateMainTrunkProfile(V5S1SceneRequest request) {
        return generateMainTrunkProfile(request, () -> false);
    }

    public static V5S1Scene generateMainTrunkProfile(V5S1SceneRequest request,
                                                     java.util.function.BooleanSupplier cancelled) {
        return generate(request, cancelled, false, false, true, true, true, true, true, true);
    }

    /** Select a reviewed V5 model by its serialized world identity. */
    public static V5S1Scene generateModel(String model, V5S1SceneRequest request) {
        return generateModel(model, request, () -> false);
    }

    public static V5S1Scene generateModel(String model, V5S1SceneRequest request,
                                          java.util.function.BooleanSupplier cancelled) {
        if (MODEL_VERSION.equals(model)) return generate(request, cancelled);
        if (FINITE_BEDROCK_MODEL_VERSION.equals(model)) return generateFiniteBedrockLayer(request, cancelled);
        if (VARIABLE_TRIBUTARY_WIDTH_MODEL_VERSION.equals(model))
            return generateVariableTributaryWidth(request, cancelled);
        if (SECOND_ORDER_TRIBUTARY_MODEL_VERSION.equals(model))
            return generateSecondOrderTributary(request, cancelled);
        if (CURVED_CENTRAL_TRUNK_MODEL_VERSION.equals(model))
            return generateCurvedCentralTrunk(request, cancelled);
        if (MAIN_TRUNK_PROFILE_MODEL_VERSION.equals(model)) return generateMainTrunkProfile(request, cancelled);
        throw new IllegalArgumentException("Unsupported V5 scene model; no automatic migration: " + model);
    }

    static boolean isSupportedModel(String model) {
        return MODEL_VERSION.equals(model) || FINITE_BEDROCK_MODEL_VERSION.equals(model)
                || VARIABLE_TRIBUTARY_WIDTH_MODEL_VERSION.equals(model)
                || SECOND_ORDER_TRIBUTARY_MODEL_VERSION.equals(model)
                || CURVED_CENTRAL_TRUNK_MODEL_VERSION.equals(model)
                || MAIN_TRUNK_PROFILE_MODEL_VERSION.equals(model);
    }

    /** Compatibility entry point for the promoted post-failure chronology. */
    public static V5S1Scene generatePostFailureReworking(V5S1SceneRequest request) {
        return generatePostFailureReworking(request, () -> false);
    }

    public static V5S1Scene generatePostFailureReworking(V5S1SceneRequest request,
                                                        java.util.function.BooleanSupplier cancelled) {
        return generate(request, cancelled);
    }

    /** Frozen historical fixture for the rejected facet experiment, never the production default. */
    static V5S1Scene generateLegacyV14(V5S1SceneRequest request) {
        return generate(request, () -> false, true);
    }

    /** Exact production constitutive/chronology control; only the sill is absent, hollow retained. */
    static V5S1Scene generateWithoutInheritedSill(V5S1SceneRequest request) {
        return generate(request, () -> false, false, false, false, true, false);
    }

    static V5S1Scene generateFiniteBedrockLayerWithoutInheritedSill(V5S1SceneRequest request) {
        return generate(request, () -> false, false, true, false, true, false);
    }

    /** Exact production control; only the initial inherited hollow is absent, sill retained. */
    static V5S1Scene generateWithoutInheritedHollow(V5S1SceneRequest request) {
        return generate(request, () -> false, false, false, true, false, false);
    }

    static V5S1Scene generateFiniteBedrockLayerWithoutInheritedHollow(V5S1SceneRequest request) {
        return generate(request, () -> false, false, true, true, false, false);
    }

    private static V5S1Scene generate(V5S1SceneRequest request, java.util.function.BooleanSupplier cancelled,
                                     boolean legacyV14) {
        return generate(request, cancelled, legacyV14, false, !legacyV14, !legacyV14, false);
    }

    private static V5S1Scene generate(V5S1SceneRequest request, java.util.function.BooleanSupplier cancelled,
                                     boolean legacyV14, boolean finiteBedrockLayer,
                                     boolean inheritedSill, boolean inheritedHollow,
                                     boolean variableTributaryWidth) {
        return generate(request, cancelled, legacyV14, finiteBedrockLayer, inheritedSill, inheritedHollow,
                variableTributaryWidth, false);
    }

    private static V5S1Scene generate(V5S1SceneRequest request, java.util.function.BooleanSupplier cancelled,
                                     boolean legacyV14, boolean finiteBedrockLayer,
                                     boolean inheritedSill, boolean inheritedHollow,
                                     boolean variableTributaryWidth, boolean secondOrderBranch) {
        return generate(request, cancelled, legacyV14, finiteBedrockLayer, inheritedSill, inheritedHollow,
                variableTributaryWidth, secondOrderBranch, false);
    }

    private static V5S1Scene generate(V5S1SceneRequest request, java.util.function.BooleanSupplier cancelled,
                                     boolean legacyV14, boolean finiteBedrockLayer,
                                     boolean inheritedSill, boolean inheritedHollow,
                                     boolean variableTributaryWidth, boolean secondOrderBranch,
                                     boolean curvedCentralTrunk) {
        return generate(request, cancelled, legacyV14, finiteBedrockLayer, inheritedSill, inheritedHollow,
                variableTributaryWidth, secondOrderBranch, curvedCentralTrunk, false);
    }

    private static V5S1Scene generate(V5S1SceneRequest request, java.util.function.BooleanSupplier cancelled,
                                     boolean legacyV14, boolean finiteBedrockLayer,
                                     boolean inheritedSill, boolean inheritedHollow,
                                     boolean variableTributaryWidth, boolean secondOrderBranch,
                                     boolean curvedCentralTrunk, boolean mainTrunkProfile) {
        return com.geolab.worldgen.performance.PlanningCancellation.run(cancelled, () -> {
            String modelVersion = mainTrunkProfile ? MAIN_TRUNK_PROFILE_MODEL_VERSION
                    : finiteBedrockLayer ? FINITE_BEDROCK_MODEL_VERSION
                    : curvedCentralTrunk ? CURVED_CENTRAL_TRUNK_MODEL_VERSION
                    : secondOrderBranch ? SECOND_ORDER_TRIBUTARY_MODEL_VERSION
                    : variableTributaryWidth ? VARIABLE_TRIBUTARY_WIDTH_MODEL_VERSION
                    : (legacyV14 ? LEGACY_V14_MODEL_VERSION : MODEL_VERSION);
            Mesh mesh = legacyV14 ? initialMeshLegacyV14(request)
                    : initialMesh(request, V5S1InheritedWeakBand.create(request), true, true,
                            modelVersion, inheritedSill, inheritedHollow, variableTributaryWidth,
                            secondOrderBranch, curvedCentralTrunk, mainTrunkProfile);
            Plan executionPlan = legacyV14 ? planLegacyV14(request) : plan(request);
            Result history = SparseLandscapeEvolution.evolveWithRegolithTalusAndDryFailure(mesh, executionPlan,
                    regolith(request, mesh), talus(mesh), dryFailure(request, mesh, true, finiteBedrockLayer));
            history.requireComplete();
            var initialById = new java.util.HashMap<String, Node>();
            for (var node : mesh.nodes()) initialById.put(node.id(), node);
            List<V5S1Scene.Column> columns = new ArrayList<>();
            for (int z = 0; z < request.depth(); z++) for (int x = 0; x < request.width(); x++) {
                NodeState node = history.node(nodeId(x, z));
                columns.add(new V5S1Scene.Column(x, z, initialById.get(node.id()).bedrockYMetres(),
                        node.bedrockYMetres(), node.sedimentBulkThicknessMetres()));
            }
            for (int z = 0; z < request.depth() - 1; z++) for (int x = 0; x < request.width() - 1; x++) {
                NodeState node = history.node(centreId(x, z));
                columns.add(new V5S1Scene.Column(x, z, initialById.get(node.id()).bedrockYMetres(),
                        node.bedrockYMetres(), node.sedimentBulkThicknessMetres()));
            }
            V5S1Scene scene = new V5S1Scene(request, columns, history,
                    SparseHistoryReconstruction.freeze(mesh, executionPlan, history, triangles(request)));
            if (legacyV14) V5S1Checks.requireC1LegacyV14(scene);
            else V5S1Checks.requireC1(scene, mesh, executionPlan,
                    dryFailure(request, mesh, true, finiteBedrockLayer));
            return scene;
        });
    }

    static Plan planLegacyV14(V5S1SceneRequest request) {
        return new Plan(List.of(new Epoch("warm-rainfall-interval", request.durationYears(), 1,
                Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION,
                        SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION,
                        SparseLandscapeEvolution.Process.REGOLITH_PRODUCTION)),
                // Explicit dry terminal adjustment, not instantaneous rain/gravity coupling.
                // One year is an event label; the quasi-static operator has no runout timescale.
                new Epoch("terminal-dry-debris-adjustment", 1, 0,
                        Set.of(SparseLandscapeEvolution.Process.TALUS_RELAXATION,
                                SparseLandscapeEvolution.Process.BEDROCK_SLOPE_FAILURE))),
                new Limits(2113, 6500, 2000, 10_000_000, 20, 1e-7, .2, 1e-9));
    }

    /** The 10% post-failure age window is an uncalibrated scenario assumption. */
    static Plan plan(V5S1SceneRequest request) {
        var original = planLegacyV14(request);
        var warm = original.epochs().getFirst();
        return new Plan(List.of(new Epoch(warm.id(), .9 * request.durationYears(),
                        warm.rainfallMultiplier(), warm.processes()),
                original.epochs().get(1),
                new Epoch("post-failure-warm-reworking", .1 * request.durationYears(), 1,
                        Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION,
                                SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION)),
                new Epoch("final-dry-debris-settlement", 1, 0,
                        Set.of(SparseLandscapeEvolution.Process.TALUS_RELAXATION))), original.limits());
    }

    /** Compatibility alias for the production chronology. */
    public static Plan planPostFailureReworking(V5S1SceneRequest request) {
        return plan(request);
    }

    static SparseTalusRelaxation talus(Mesh mesh) {
        return new SparseTalusRelaxation(mesh, .7, 1e-7, 256,
                "S1 uncalibrated dry loose-debris graph relaxation: critical rise/run=0.7; "
                        + "no gravity crossing any exterior port, fluvial export remains separate; "
                        + "no rock failure/runout or continuum slope claim; docs/v5/S1-TALUS-RELAXATION-2026-10-26.md");
    }

    static SparseDryBedrockSlopeFailure dryFailure(V5S1SceneRequest request, Mesh mesh) {
        return dryFailure(request, mesh, true, false);
    }

    /** False is an exact counterfactual disabling only inherited weak-band cohesion modulation. */
    static SparseDryBedrockSlopeFailure dryFailure(V5S1SceneRequest request, Mesh mesh, boolean weakBandCohesion) {
        return dryFailure(request, mesh, weakBandCohesion, false);
    }

    static SparseDryBedrockSlopeFailure dryFailure(V5S1SceneRequest request, Mesh mesh,
                                                   boolean weakBandCohesion, boolean finiteBedrockLayer) {
        var band = V5S1InheritedWeakBand.create(request);
        var strengths = new java.util.TreeMap<String, SparseDryBedrockSlopeFailure.Strength>();
        for (var node : mesh.nodes()) {
            var host = V5S1Lithology.at(request.seed(), node.xMetres(), node.zMetres()).dryFailureStrength();
            double multiplier = weakBandCohesion
                    ? band.cohesionMultiplierAt(node.xMetres(), node.zMetres()) : 1;
            strengths.put(node.id(), new SparseDryBedrockSlopeFailure.Strength(
                    host.cohesionPa() * multiplier, host.densityKgPerM3(), host.frictionAngleRadians()));
        }
        var scenario = SparseDryBedrockSlopeFailure.Parameters.engineeringScenario();
        var parameters = new SparseDryBedrockSlopeFailure.Parameters(scenario.cohesionPa(), scenario.densityKgPerM3(),
                scenario.frictionAngleRadians(), scenario.gravityMetresPerSecondSquared(), scenario.releaseFraction(), 256);
        String evidence = "S1 dry Culmann-inspired local wedge screen: beta/phi in radians; "
                        + "theta=(beta+phi)/2; discrete eligibility requires H>=Hc, not a resolved wedge; "
                        + "uncalibrated engineering contrast: granite cohesion=20000 Pa, sandstone=10000 Pa, "
                        + (weakBandCohesion
                        ? "inherited weak-band cohesion modulation enabled: reciprocal stream multiplier (smooth 1..0.5); "
                        : "inherited weak-band cohesion modulation disabled: exact host cohesion; ")
                        + "this is an uncalibrated fractured-host proxy, not measured rock strength; "
                        + "both density=2700 kg/m3 and phi=35 degrees; inherited bands sampled at every node including centres; "
                        + "all eligible sources reconsidered after each release, at most one release per source per sweep; "
                        + "explicit 256-event resource bound, exhaustion is UNKNOWN, not a prescribed source quota; "
                        + "no trajectory/runout claim; "
                        + "closed exterior and terminal talus relaxation remain explicit";
        if (!finiteBedrockLayer)
            return new SparseDryBedrockSlopeFailure(mesh, parameters, strengths,
                    SparseDryBedrockSlopeFailure.ReleasePolicy.ALL_ELIGIBLE_SOURCES, evidence);
        var basalY = new java.util.TreeMap<String, Double>();
        for (var node : mesh.nodes())
            basalY.put(node.id(), node.bedrockYMetres() - F07_BEDROCK_THICKNESS_METRES);
        return new SparseDryBedrockSlopeFailure(mesh, parameters, strengths,
                SparseDryBedrockSlopeFailure.ReleasePolicy.ALL_ELIGIBLE_SOURCES, basalY,
                evidence + "; F07 finite erodible bedrock layer: initial bedrock elevation minus "
                        + Double.toString(F07_BEDROCK_THICKNESS_METRES) + " m");
    }

    static SparseRegolithProduction regolith(V5S1SceneRequest request, Mesh mesh) {
        var parameters = new java.util.TreeMap<String, SparseRegolithProduction.Parameters>();
        for (var node : mesh.nodes()) parameters.put(node.id(), new SparseRegolithProduction.Parameters(
                V5S1Lithology.at(request.seed(), node.xMetres(), node.zMetres()).bareRockProductionMetresPerYear(), .5));
        return new SparseRegolithProduction(mesh, parameters,
                "S1 engineering assumptions: granite P0=0.00005 m/yr, sandstone P0=0.0001 m/yr, H*=0.5 m; "
                        + "solid-conserving expansion 1/(1-porosity); no alpine/frost calibration; "
                        + "explicit covered-rate truncation <=1e-12 m/yr, nodewise omitted depth <=2e-9 m over <=2000 yr; "
                        + "docs/v5/S1-REGOLITH-PRODUCTION-2026-10-25.md", 1e-12);
    }

    static Mesh initialMesh(V5S1SceneRequest request) {
        return initialMesh(request, V5S1InheritedWeakBand.create(request), true);
    }

    static Mesh initialMeshForModel(String model, V5S1SceneRequest request) {
        if (MODEL_VERSION.equals(model)) return initialMesh(request);
        if (FINITE_BEDROCK_MODEL_VERSION.equals(model))
            return initialMesh(request, V5S1InheritedWeakBand.create(request), true, true,
                    FINITE_BEDROCK_MODEL_VERSION, true, true, false);
        if (VARIABLE_TRIBUTARY_WIDTH_MODEL_VERSION.equals(model))
            return initialMesh(request, V5S1InheritedWeakBand.create(request), true, true,
                    VARIABLE_TRIBUTARY_WIDTH_MODEL_VERSION, true, true, true);
        if (SECOND_ORDER_TRIBUTARY_MODEL_VERSION.equals(model))
            return initialMesh(request, V5S1InheritedWeakBand.create(request), true, true,
                    SECOND_ORDER_TRIBUTARY_MODEL_VERSION, true, true, true, true);
        if (CURVED_CENTRAL_TRUNK_MODEL_VERSION.equals(model))
            return initialMesh(request, V5S1InheritedWeakBand.create(request), true, true,
                    CURVED_CENTRAL_TRUNK_MODEL_VERSION, true, true, true, true, true);
        if (MAIN_TRUNK_PROFILE_MODEL_VERSION.equals(model))
            return initialMesh(request, V5S1InheritedWeakBand.create(request), true, true,
                    MAIN_TRUNK_PROFILE_MODEL_VERSION, true, true, true, true, true, true);
        throw new IllegalArgumentException("Unsupported V5 scene model; no automatic migration: " + model);
    }

    static SparseDryBedrockSlopeFailure dryFailureForModel(String model, V5S1SceneRequest request, Mesh mesh) {
        if (MODEL_VERSION.equals(model)) return dryFailure(request, mesh);
        if (FINITE_BEDROCK_MODEL_VERSION.equals(model)) return dryFailure(request, mesh, true, true);
        if (VARIABLE_TRIBUTARY_WIDTH_MODEL_VERSION.equals(model)) return dryFailure(request, mesh, true, false);
        if (SECOND_ORDER_TRIBUTARY_MODEL_VERSION.equals(model)) return dryFailure(request, mesh, true, false);
        if (CURVED_CENTRAL_TRUNK_MODEL_VERSION.equals(model)) return dryFailure(request, mesh, true, false);
        if (MAIN_TRUNK_PROFILE_MODEL_VERSION.equals(model)) return dryFailure(request, mesh, true, false);
        throw new IllegalArgumentException("Unsupported V5 scene model; no automatic migration: " + model);
    }

    static Mesh initialMeshPostFailureReworking(V5S1SceneRequest request) {
        return initialMesh(request);
    }

    static Mesh initialMeshLegacyV14(V5S1SceneRequest request) {
        return initialMesh(request, V5S1InheritedWeakBand.create(request), true, true,
                LEGACY_V14_MODEL_VERSION, false, false, false);
    }

    /** Identical production inputs, without the sill but retaining the inherited hollow. */
    public static Mesh initialMeshWithoutInheritedSill(V5S1SceneRequest request) {
        return initialMesh(request, V5S1InheritedWeakBand.create(request), true, true, MODEL_VERSION, false, true, false);
    }

    /** Identical production inputs, without the hollow but retaining the inherited sill. */
    public static Mesh initialMeshWithoutInheritedHollow(V5S1SceneRequest request) {
        return initialMesh(request, V5S1InheritedWeakBand.create(request), true, true, MODEL_VERSION, true, false, false);
    }

    static Mesh initialMesh(V5S1SceneRequest request, V5S1InheritedWeakBand weakBand) {
        return initialMesh(request, weakBand, true);
    }

    static Mesh initialMesh(V5S1SceneRequest request, V5S1InheritedWeakBand weakBand, boolean includeSwales) {
        return initialMesh(request, weakBand, includeSwales, true);
    }

    static Mesh initialMesh(V5S1SceneRequest request, V5S1InheritedWeakBand weakBand, boolean includeSwales,
                            boolean materialTransport) {
        return initialMesh(request, weakBand, includeSwales, materialTransport, MODEL_VERSION, true, true, false);
    }

    private static Mesh initialMesh(V5S1SceneRequest request, V5S1InheritedWeakBand weakBand, boolean includeSwales,
                                     boolean materialTransport, String modelVersion, boolean inheritedSill,
                                     boolean inheritedHollow, boolean variableTributaryWidth) {
        return initialMesh(request, weakBand, includeSwales, materialTransport, modelVersion, inheritedSill,
                inheritedHollow, variableTributaryWidth, false);
    }

    private static Mesh initialMesh(V5S1SceneRequest request, V5S1InheritedWeakBand weakBand, boolean includeSwales,
                                     boolean materialTransport, String modelVersion, boolean inheritedSill,
                                     boolean inheritedHollow, boolean variableTributaryWidth,
                                     boolean secondOrderBranch) {
        return initialMesh(request, weakBand, includeSwales, materialTransport, modelVersion, inheritedSill,
                inheritedHollow, variableTributaryWidth, secondOrderBranch, false);
    }

    private static Mesh initialMesh(V5S1SceneRequest request, V5S1InheritedWeakBand weakBand, boolean includeSwales,
                                     boolean materialTransport, String modelVersion, boolean inheritedSill,
                                     boolean inheritedHollow, boolean variableTributaryWidth,
                                     boolean secondOrderBranch, boolean curvedCentralTrunk) {
        return initialMesh(request, weakBand, includeSwales, materialTransport, modelVersion, inheritedSill,
                inheritedHollow, variableTributaryWidth, secondOrderBranch, curvedCentralTrunk, false);
    }

    private static Mesh initialMesh(V5S1SceneRequest request, V5S1InheritedWeakBand weakBand, boolean includeSwales,
                                     boolean materialTransport, String modelVersion, boolean inheritedSill,
                                     boolean inheritedHollow, boolean variableTributaryWidth,
                                     boolean secondOrderBranch, boolean curvedCentralTrunk,
                                     boolean mainTrunkProfile) {
        List<Node> nodes = new ArrayList<>();
        List<Edge> edges = new ArrayList<>();
        List<RoutingEdge> routing = new ArrayList<>();
        List<BoundaryPort> ports = new ArrayList<>();
        Set<String> boundary = new HashSet<>();
        String contract = modelVersion + "/finite-boundary/" + request;
        double step = request.cellSizeMetres();
        var areas = new java.util.HashMap<String, Double>();
        var faces = new java.util.TreeMap<String, Face>();
        for (var triangle : triangles(request)) {
            var ids = List.of(triangle.a(), triangle.b(), triangle.c());
            for (String id : ids) {
                areas.merge(id, step * step / 12, Double::sum);
            }
            for (int i = 0; i < 3; i++) {
                String a = ids.get(i), b = ids.get((i + 1) % 3);
                if (a.compareTo(b) > 0) { String swap = a; a = b; b = swap; }
                var pa = coordinates(a, step); var pb = coordinates(b, step);
                var opposite = coordinates(ids.get((i + 2) % 3), step);
                double ax = pa[0] - opposite[0], az = pa[1] - opposite[1];
                double bx = pb[0] - opposite[0], bz = pb[1] - opposite[1];
                double conductance = (ax * bx + az * bz) / Math.abs(ax * bz - az * bx) / 2;
                String key = a + "/" + b;
                var old = faces.get(key);
                faces.put(key, new Face(a, b, Math.hypot(pa[0] - pb[0], pa[1] - pb[1]),
                        conductance + (old == null ? 0 : old.conductance()),
                        old == null ? 1 : old.incidentTriangles() + 1));
            }
        }
        // The reconstruction kernel admits interior FE conductances only. Boundary
        // and zero-cotangent diagonals still belong to the complete primal flow graph.
        for (var face : faces.values()) {
            String id = face.a() + "/" + face.b();
            if (face.incidentTriangles() == 2 && face.conductance() > 0)
                edges.add(new Edge(id, face.a(), face.b(), face.distance(), face.distance() * face.conductance()));
            else routing.add(new RoutingEdge(id, face.a(), face.b(), face.distance()));
        }
        double relief = inheritedRidgeNetworkRelief(request);
        final java.util.Map<String, Double> referenceCatchmentArea = variableTributaryWidth
                ? V5S1InheritedTributaries.referenceCatchmentArea(initialMesh(request, weakBand,
                        false, materialTransport, modelVersion, inheritedSill, inheritedHollow, false))
                : java.util.Map.of();
        for (String id : new java.util.TreeSet<>(areas.keySet())) {
            var point = coordinates(id, step);
            double x = point[0] / step, z = point[1] / step;
            // Broad ridge shoulders and compact side-valley swales are inherited structure;
            // the executed history then evolves that supplied surface.
            double initial = inheritedRidgeNetworkElevation(request, x, z, relief)
                    - (includeSwales ? V5S1InheritedTributaries.incisionsMetres(request, x, z,
                            variableTributaryWidth ? referenceCatchmentArea : null, secondOrderBranch,
                            curvedCentralTrunk) : 0)
                    + (inheritedSill ? V5S1InheritedRockSill.reliefMetres(request, point[0], point[1]) : 0)
                    - (inheritedHollow ? V5S1InheritedOpenHollow.depthMetres(request, point[0], point[1]) : 0)
                    - (mainTrunkProfile ? V5S1InheritedMainProfile.loweringMetres(request, x, z) : 0);
            var lithology = V5S1Lithology.at(request.seed(), x * step, z * step);
            double streamErodibility = lithology.streamErodibility()
                    * (weakBand == null ? 1 : weakBand.streamMultiplierAt(x * step, z * step));
            // Uncalibrated inherited-host transport proxy, not a sediment grain-mixture model.
            double diffusivity = materialTransport ? lithology.sedimentDiffusivitySquareMetresPerYear()
                    : SEDIMENT_DIFFUSIVITY_SQUARE_METRES_PER_YEAR;
            Node node = new Node(id, x * step, z * step, areas.get(id), initial, 0, .35,
                    request.rainfallMetresPerYear(), .55, new Parameters(diffusivity,
                            streamErodibility, .00001, 0));
            nodes.add(node);
            if (x == 0 || z == 0 || x == request.width() - 1 || z == request.depth() - 1) boundary.add(id);
            if (x == 0) ports.add(BoundaryPort.noFlux(id + "/W", contract, node.endpoint(),
                    new Endpoint(id + "/exterior-W", -step, z * step)));
            if (z == 0) ports.add(BoundaryPort.noFlux(id + "/N", contract, node.endpoint(),
                    new Endpoint(id + "/exterior-N", x * step, -step)));
            if (z == request.depth() - 1) ports.add(BoundaryPort.noFlux(id + "/S", contract, node.endpoint(),
                    new Endpoint(id + "/exterior-S", x * step, (z + 1) * step)));
            if (x == request.width() - 1) {
                Endpoint outside = new Endpoint(id + "/exterior-E", (x + 1) * step, z * step);
                ports.add(z == request.outletZ()
                        ? new BoundaryPort("outlet", contract, "prescribed lower external bed, export-only",
                            node.endpoint(), outside, BoundaryMode.SUPPORTED, request.baseElevationMetres() - 10,
                            0, true, true, 0, 0, .00001)
                        : BoundaryPort.noFlux(id + "/E", contract, node.endpoint(), outside));
            }
        }
        return new Mesh(new Context(modelVersion, request.toString(), "warm-interval", contract,
                TallWorldSpec.scientificBareRock()), nodes, edges, boundary, ports,
                "disjoint barycentric duals of the published PL triangles, spacing=" + step, true,
                "every outer face enumerated: no-flux except the declared east-centre outlet", routing);
    }

    static double inheritedRidgeNetworkElevation(V5S1SceneRequest request, double x, double z, double relief) {
        double u = 1 - x / (request.width() - 1.0);
        double lateral = (z - request.outletZ()) / request.outletZ();
        double base = request.baseElevationMetres() + relief * u * u + 6 * u + 35 * lateral * lateral;
        double convergence = smoothstep(clamp((u - .08) / .22, 0, 1));
        double northShoulder = gaussian(lateral + .48, .19);
        double southShoulder = gaussian(lateral - .48, .19);
        return base + convergence * (32 * northShoulder + 28 * southShoulder);
    }

    static double inheritedRidgeNetworkRelief(V5S1SceneRequest request) {
        return 140 + 40 * unit(request.seed());
    }

    private static double gaussian(double distance, double scale) {
        double t = distance / scale;
        return Math.exp(-t * t);
    }

    private static double smoothstep(double value) {
        double t = clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static double clamp(double value, double min, double max) { return Math.max(min, Math.min(max, value)); }

    public static String nodeId(int x, int z) { return x + ":" + z; }
    static String centreId(int x, int z) { return x + ":" + z + ":centre"; }

    static List<SparseHistoryReconstruction.Triangle> triangles(V5S1SceneRequest request) {
        var result = new ArrayList<SparseHistoryReconstruction.Triangle>();
        for (int z = 0; z < request.depth() - 1; z++) for (int x = 0; x < request.width() - 1; x++) {
            String a = nodeId(x, z), b = nodeId(x + 1, z), c = nodeId(x + 1, z + 1), d = nodeId(x, z + 1);
            String centre = centreId(x, z);
            result.add(new SparseHistoryReconstruction.Triangle(x + ":" + z + "/north", a, b, centre));
            result.add(new SparseHistoryReconstruction.Triangle(x + ":" + z + "/east", b, c, centre));
            result.add(new SparseHistoryReconstruction.Triangle(x + ":" + z + "/south", c, d, centre));
            result.add(new SparseHistoryReconstruction.Triangle(x + ":" + z + "/west", d, a, centre));
        }
        return result.stream().sorted(java.util.Comparator.comparing(SparseHistoryReconstruction.Triangle::id)).toList();
    }

    private record Face(String a, String b, double distance, double conductance, int incidentTriangles) {}
    private static double[] coordinates(String id, double step) {
        var parts = id.split(":");
        double offset = parts.length == 3 ? .5 : 0;
        return new double[]{(Integer.parseInt(parts[0]) + offset) * step, (Integer.parseInt(parts[1]) + offset) * step};
    }

    private static double unit(long seed) {
        long h = (seed ^ (seed >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return ((h ^ (h >>> 31)) >>> 11) * 0x1.0p-53;
    }
}
