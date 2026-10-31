package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseDryBedrockSlopeFailure;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Epoch;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Mesh;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Node;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Plan;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Result;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** One bounded v26 experiment; it is deliberately outside saved-model admission. */
public final class V5S1FiniteSourceFillTest {
    private static int checks;

    private V5S1FiniteSourceFillTest() {}

    public static void main(String[] args) {
        var request = V5S1SceneRequest.defaultScene(73);
        String v24Model = V5S1SceneGenerator.VALLEY_FILL_MODEL_VERSION;
        String v26Model = V5S1SceneGenerator.EXPERIMENTAL_FINITE_SOURCE_FILL_MODEL_VERSION;
        Mesh v24Mesh = V5S1SceneGenerator.initialMeshForModel(v24Model, request);
        Mesh finiteMesh = V5S1SceneGenerator.experimentalFiniteSourceFillInitialMesh(request);
        var v24 = V5S1SceneGenerator.generateValleyFloorFill(request);
        var finite = V5S1SceneGenerator.generateExperimentalFiniteSourceFill(request);
        var v24Failure = V5S1SceneGenerator.dryFailure(request, v24Mesh, true, false);
        var finiteFailure = V5S1SceneGenerator.dryFailure(request, finiteMesh, true, true);
        Plan v24Plan = V5S1SceneGenerator.plan(request);
        Plan finitePlan = V5S1SceneGenerator.plan(request);
        Plan disabledPlan = withoutFailure(v24Plan);
        Result disabledHistory = SparseLandscapeEvolution.evolveWithRegolithTalusAndDryFailure(
                finiteMesh, disabledPlan, V5S1SceneGenerator.regolith(request, finiteMesh),
                V5S1SceneGenerator.talus(finiteMesh), finiteFailure);
        disabledHistory.requireComplete();
        V5S1Scene disabled = sceneFrom(request, finiteMesh, disabledPlan, disabledHistory);

        double unlimitedFailure = failureVolume(v24.history());
        double finiteFailureVolume = failureVolume(finite.history());
        double maxFiniteDepth = maxFailureDepth(finite.history());
        SourceWitness witness = sourceWitness(finite, disabled, v24, finiteMesh);
        System.out.println("V5_S1_V26_FINITE_SOURCE_FILL_DIAGNOSTIC failure_nodes=" + witness.sourceNodes().size()
                + " component_ids=" + witness.componentNodeIds()
                + " component_nodes=" + witness.largestConnectedNodes()
                + " component_area_m2=" + witness.componentAreaSquareMetres()
                + " component_pl_support_area_m2=" + witness.componentPlSupportAreaSquareMetres()
                + " positive_pl_triangles=" + witness.positiveTriangles()
                + " pl_failure_cut_volume_m3=" + witness.plCutVolumeCubicMetres()
                + " component_failure_ledger_m3=" + witness.componentFailureLedgerVolumeCubicMetres()
                + " witness_failure_depth_m=" + witness.witnessFailureDepthMetres()
                + " witness_continuous_lowering_m=" + witness.witnessContinuousBedrockLoweringMetres()
                + " witness_finite_vs_v24_bedrock_delta_m=" + witness.witnessFiniteVsV24BedrockDeltaMetres()
                + " interpretation=positive_finite_vs_v24_means_v26_retains_more_bedrock"
                + " finite_failure_m3=" + finiteFailureVolume + " v24_failure_m3=" + unlimitedFailure
                + " max_failure_depth_m=" + maxFiniteDepth
                + " signed_mapped_bedrock_delta=" + witness.signedMappedBedrockDelta()
                + " mapped_witness_m=" + witness.witnessX() + "," + witness.witnessZ()
                + " witness_triangle=" + witness.witnessTriangleId());

        check(V5S1SceneGenerator.isSupportedModel(v26Model), "v26 is explicitly dispatchable for the feasibility slice");
        check(V5S1SceneGenerator.generateModel(v24Model, request).fingerprint().equals(v24.fingerprint()),
                "frozen v24 valley-fill dispatch remains unchanged");
        var dispatched = V5S1SceneGenerator.generateModel(v26Model, request);
        check(dispatched.fingerprint().equals(finite.fingerprint()),
                "v26 model dispatch reproduces the explicit finite-source experiment");
        V5S1Checks.requireC1(finite);
        try {
            check(V5S1Archive.read(V5S1Archive.write(finite)).fingerprint().equals(finite.fingerprint()),
                    "v26 archive round-trip preserves the finite-source fingerprint");
        } catch (java.io.IOException invalid) {
            throw new AssertionError("v26 archive round-trip failed", invalid);
        }
        check(v24.history().planFingerprint().equals(finite.history().planFingerprint()),
                "finite-source run executes the exact v24 chronology");
        check(v24.history().history().stream().map(SparseLandscapeEvolution.EpochHistory::epochId).toList().equals(
                        finite.history().history().stream().map(SparseLandscapeEvolution.EpochHistory::epochId).toList()),
                "finite-source run preserves v24 epoch chronology");
        check(v24Mesh.nodes().equals(finiteMesh.nodes()) && v24Mesh.edges().equals(finiteMesh.edges())
                        && v24Mesh.routingOnlyEdges().equals(finiteMesh.routingOnlyEdges())
                        && v24Mesh.boundaryNodeIds().equals(finiteMesh.boundaryNodeIds()),
                "v26 initial physical mesh is node-for-node v24 apart from identity");
        check(!v24Mesh.context().equals(finiteMesh.context())
                        && finiteMesh.context().parentId().equals(v26Model),
                "experimental mesh carries a distinct explicit context identity");
        for (int i = 0; i < v24Mesh.ports().size(); i++) {
            var a = v24Mesh.ports().get(i);
            var b = finiteMesh.ports().get(i);
            check(a.id().equals(b.id()) && a.supportEvidence().equals(b.supportEvidence())
                            && a.inside().equals(b.inside()) && a.outside().equals(b.outside())
                            && a.mode() == b.mode() && a.externalSurfaceYMetres() == b.externalSurfaceYMetres()
                            && a.inflowWaterCubicMetresPerSecond() == b.inflowWaterCubicMetresPerSecond()
                            && a.allowWaterExport() == b.allowWaterExport()
                            && a.allowSolidExport() == b.allowSolidExport()
                            && a.sourceSolidCubicMetres() == b.sourceSolidCubicMetres()
                            && a.sourceDeliveryCubicMetresPerYear() == b.sourceDeliveryCubicMetresPerYear()
                            && a.exportTransportConcentration() == b.exportTransportConcentration(),
                    "v26 boundary support and quantities equal v24 apart from contract identity");
        }
        for (int i = 0; i < v24Mesh.nodes().size(); i++) {
            Node a = v24Mesh.nodes().get(i), b = finiteMesh.nodes().get(i);
            check(a.equals(b), "v26 retains v24 geometry, rainfall, lithology and valley-fill transport");
        }
        V5S1Checks.requireC1(finite, finiteMesh, finitePlan, finiteFailure);
        V5S1Checks.requireC1(disabled, finiteMesh, disabledPlan, finiteFailure);
        check(v24Failure.parameters().equals(finiteFailure.parameters())
                        && v24Failure.strengthsByNodeId().equals(finiteFailure.strengthsByNodeId())
                        && v24Failure.releasePolicy() == finiteFailure.releasePolicy(),
                "v26 retains exact v24 dry-failure parameters, inherited strengths and release policy");
        check(finite.history().transfers().stream().noneMatch(t -> t.kind() == TransferKind.BOUNDARY_IMPORT)
                        && disabledHistory.transfers().stream()
                                .noneMatch(t -> t.kind() == TransferKind.BOUNDARY_IMPORT),
                "finite and disabled histories use no external solid source or import");

        var firstFailureEpoch = finite.history().history().stream()
                .filter(epoch -> finite.history().transfers().stream().anyMatch(t -> t.epochId().equals(epoch.epochId())
                        && t.kind() == TransferKind.BEDROCK_SLOPE_FAILURE))
                .mapToInt(epoch -> finite.history().history().indexOf(epoch)).min().orElse(Integer.MAX_VALUE);
        var candidatePrefix = finite.history().transfers().stream().filter(t -> {
            int index = epochIndex(finite.history(), t.epochId()); return index < firstFailureEpoch;
        }).toList();
        var disabledPrefix = disabledHistory.transfers().stream().filter(t -> {
            int index = epochIndex(disabledHistory, t.epochId()); return index < firstFailureEpoch;
        }).toList();
        check(candidatePrefix.equals(disabledPrefix),
                "failure-disabled control retains the exact pre-failure incision and regolith prefix");
        check(candidatePrefix.stream().anyMatch(t -> t.kind() == TransferKind.BEDROCK_DETACHMENT)
                        && candidatePrefix.stream().anyMatch(t -> t.kind() == TransferKind.REGOLITH_PRODUCTION),
                "shared prefix retains stream incision and regolith production");

        check(finiteFailureVolume < unlimitedFailure,
                "fixed basal layer releases less rock than unlimited v24: finite=" + finiteFailureVolume
                        + " v24=" + unlimitedFailure);
        check(maxFiniteDepth <= V5S1SceneGenerator.F07_BEDROCK_THICKNESS_METRES + 1e-9,
                "cumulative failure cuts remain inside the fixed 4 m source inventory");
        requirePerEpochBasalBound(finite, finiteFailure);
        check(disabledHistory.transfers().stream().noneMatch(t -> t.kind() == TransferKind.BEDROCK_SLOPE_FAILURE),
                "failure-disabled control has no slope-failure events");
        for (var history : java.util.List.of(v24.history(), finite.history(), disabledHistory)) {
            check(Math.abs(history.solidBalance().residualCubicMetres()) <= 1e-6,
                    "solid balance closes for each comparison history");
            check(Math.abs(history.waterBalance().residualCubicMetres()) <= 1e-6,
                    "water balance closes for each comparison history");
        }

        check(witness.largestConnectedNodes() >= 2,
                "failure has a connected multi-node supported source region");
        check(witness.positiveTriangles() > 0 && witness.componentPlSupportAreaSquareMetres() > 0
                        && witness.plCutVolumeCubicMetres() > 0,
                "connected failure source supports a positive-area continuous piecewise-linear cut");
        check(Math.abs(witness.plCutVolumeCubicMetres() - witness.componentFailureLedgerVolumeCubicMetres())
                        <= Math.max(1e-6, witness.componentFailureLedgerVolumeCubicMetres() * 1e-8),
                "PL-integrated connected-component cut equals its failure ledger release");
        check(witness.witnessFailureDepthMetres() >= .05
                        && witness.witnessContinuousBedrockLoweringMetres() > 0
                        && witness.witnessFiniteVsV24BedrockDeltaMetres() >= .05,
                "interior witness has meaningful failure-only cut, final lowering, and finite-v24 change");
        check(witness.signedMappedBedrockDelta() > 0,
                "same interior source point retains a higher mapped bedrock top under finite v26 than v24");
        System.out.println("V5_S1_V26_FINITE_SOURCE_FILL_OK checks=" + checks
                + " model=" + v26Model + " thickness_m=" + V5S1SceneGenerator.F07_BEDROCK_THICKNESS_METRES
                + " calibrated=false model_admitted=true actual_world=false");
    }

    private static Plan withoutFailure(Plan plan) {
        var epochs = plan.epochs().stream().map(epoch -> {
            var processes = new HashSet<>(epoch.processes());
            processes.remove(SparseLandscapeEvolution.Process.BEDROCK_SLOPE_FAILURE);
            return new Epoch(epoch.id(), epoch.durationYears(), epoch.rainfallMultiplier(), processes);
        }).toList();
        return new Plan(epochs, plan.limits());
    }

    private static V5S1Scene sceneFrom(V5S1SceneRequest request, Mesh mesh, Plan plan, Result history) {
        var initialById = new HashMap<String, Node>();
        mesh.nodes().forEach(node -> initialById.put(node.id(), node));
        var columns = new ArrayList<V5S1Scene.Column>();
        for (int z = 0; z < request.depth(); z++) for (int x = 0; x < request.width(); x++) {
            var node = history.node(V5S1SceneGenerator.nodeId(x, z));
            columns.add(new V5S1Scene.Column(x, z, initialById.get(node.id()).bedrockYMetres(),
                    node.bedrockYMetres(), node.sedimentBulkThicknessMetres()));
        }
        for (int z = 0; z < request.depth() - 1; z++) for (int x = 0; x < request.width() - 1; x++) {
            var node = history.node(V5S1SceneGenerator.centreId(x, z));
            columns.add(new V5S1Scene.Column(x, z, initialById.get(node.id()).bedrockYMetres(),
                    node.bedrockYMetres(), node.sedimentBulkThicknessMetres()));
        }
        return new V5S1Scene(request, columns, history,
                com.geolab.worldgen.natural.SparseHistoryReconstruction.freeze(mesh, plan, history,
                        V5S1SceneGenerator.triangles(request)));
    }

    private static double failureVolume(Result history) {
        return history.transfers().stream().filter(t -> t.kind() == TransferKind.BEDROCK_SLOPE_FAILURE)
                .mapToDouble(SparseLandscapeEvolution.Transfer::solidCubicMetres).sum();
    }

    private static double maxFailureDepth(Result history) {
        var areas = new HashMap<String, Double>();
        history.initialNodes().forEach(node -> areas.put(node.id(), node.areaSquareMetres()));
        var depths = new HashMap<String, Double>();
        history.transfers().stream().filter(t -> t.kind() == TransferKind.BEDROCK_SLOPE_FAILURE)
                .forEach(t -> depths.merge(t.fromId(), t.solidCubicMetres() / areas.get(t.fromId()), Double::sum));
        return depths.values().stream().mapToDouble(Double::doubleValue).max().orElse(0);
    }

    private static int epochIndex(Result history, String epochId) {
        for (int index = 0; index < history.history().size(); index++)
            if (history.history().get(index).epochId().equals(epochId)) return index;
        throw new AssertionError("Transfer names an unknown epoch: " + epochId);
    }

    private static void requirePerEpochBasalBound(V5S1Scene scene, SparseDryBedrockSlopeFailure failure) {
        var initialRock = new HashMap<String, Double>();
        var initialArea = new HashMap<String, Double>();
        scene.history().initialNodes().forEach(node -> {
            initialRock.put(node.id(), node.bedrockYMetres());
            initialArea.put(node.id(), node.areaSquareMetres());
        });
        var cumulative = new HashMap<String, Double>();
        for (var epoch : scene.history().history()) {
            var releasedThisEpoch = new HashSet<String>();
            for (var transfer : scene.history().transfers()) {
                if (!transfer.epochId().equals(epoch.epochId())
                        || transfer.kind() != TransferKind.BEDROCK_SLOPE_FAILURE) continue;
                String id = transfer.fromId();
                releasedThisEpoch.add(id);
                double total = cumulative.merge(id, transfer.solidCubicMetres(), Double::sum);
                double available = initialRock.get(id) - failure.basalYByNodeId().get(id);
                double releasedDepth = total / initialArea.get(id);
                check(releasedDepth <= available + 1e-9,
                        "each failure release stays within cumulative fixed initial-4m source inventory at " + id);
            }
            for (String id : releasedThisEpoch) {
                var after = epoch.after().stream().filter(node -> node.id().equals(id)).findFirst().orElseThrow();
                check(after.bedrockYMetres() >= failure.basalYByNodeId().get(id) - 1e-9,
                        "bedrock remains above fixed base at the end of each failure epoch at " + id);
            }
        }
    }

    private static SourceWitness sourceWitness(V5S1Scene active, V5S1Scene control,
                                               V5S1Scene unlimited, Mesh mesh) {
        var sourceVolumes = new HashMap<String, Double>();
        active.history().transfers().stream()
                .filter(t -> t.kind() == TransferKind.BEDROCK_SLOPE_FAILURE)
                .forEach(t -> sourceVolumes.merge(t.fromId(), t.solidCubicMetres(), Double::sum));
        var sources = new HashSet<String>();
        sourceVolumes.forEach((id, volume) -> { if (volume > 0) sources.add(id); });
        var nodes = new HashMap<String, Node>();
        mesh.nodes().forEach(node -> nodes.put(node.id(), node));
        var neighbors = new HashMap<String, Set<String>>();
        for (var triangle : active.reconstruction().triangles()) {
            connect(neighbors, triangle.a(), triangle.b());
            connect(neighbors, triangle.b(), triangle.c());
            connect(neighbors, triangle.c(), triangle.a());
        }
        var components = new ArrayList<Set<String>>();
        var seen = new HashSet<String>();
        for (String start : sources.stream().sorted().toList()) if (seen.add(start)) {
            var component = new java.util.TreeSet<String>();
            var queue = new ArrayDeque<String>(); queue.add(start);
            while (!queue.isEmpty()) {
                String id = queue.remove(); component.add(id);
                for (String next : neighbors.getOrDefault(id, Set.of()).stream().sorted().toList())
                    if (sources.contains(next) && seen.add(next)) queue.add(next);
            }
            components.add(Set.copyOf(component));
        }
        components.sort((left, right) -> {
            int bySize = Integer.compare(right.size(), left.size());
            if (bySize != 0) return bySize;
            return left.stream().sorted().findFirst().orElse("")
                    .compareTo(right.stream().sorted().findFirst().orElse(""));
        });
        Set<String> component = components.isEmpty() ? Set.of() : new java.util.TreeSet<>(components.getFirst());
        int largest = component.size();
        double componentArea = component.stream().mapToDouble(id -> nodes.get(id).areaSquareMetres()).sum();
        double componentLedger = component.stream().mapToDouble(id -> sourceVolumes.getOrDefault(id, 0.0)).sum();
        int positiveTriangles = 0;
        double plCutVolume = 0;
        double componentPlSupportArea = 0;
        var sourceTriangles = new ArrayList<com.geolab.worldgen.natural.SparseHistoryReconstruction.Triangle>();
        for (var triangle : active.reconstruction().triangles()) {
            if (!component.contains(triangle.a()) && !component.contains(triangle.b()) && !component.contains(triangle.c()))
                continue;
            Node a = nodes.get(triangle.a()), b = nodes.get(triangle.b()), c = nodes.get(triangle.c());
            double area = Math.abs((b.xMetres() - a.xMetres()) * (c.zMetres() - a.zMetres())
                    - (b.zMetres() - a.zMetres()) * (c.xMetres() - a.xMetres())) * .5;
            double da = component.contains(a.id()) ? sourceVolumes.getOrDefault(a.id(), 0.0) / a.areaSquareMetres() : 0;
            double db = component.contains(b.id()) ? sourceVolumes.getOrDefault(b.id(), 0.0) / b.areaSquareMetres() : 0;
            double dc = component.contains(c.id()) ? sourceVolumes.getOrDefault(c.id(), 0.0) / c.areaSquareMetres() : 0;
            plCutVolume += area * (da + db + dc) / 3;
            if (da + db + dc > 0) {
                positiveTriangles++;
                componentPlSupportArea += area;
                sourceTriangles.add(triangle);
            }
        }
        double witnessFailureDepth = 0;
        double witnessContinuousLowering = 0;
        double witnessFiniteVsV24 = 0;
        double signedMappedDelta = 0;
        double bestInteriorScore = -1;
        int witnessX = -1, witnessZ = -1;
        String witnessTriangle = "";
        int maxX = V5S1BlockMapper.extentBlocks(active.request().width(), active.request().cellSizeMetres());
        int maxZ = V5S1BlockMapper.extentBlocks(active.request().depth(), active.request().cellSizeMetres());
        for (var triangle : sourceTriangles) {
            Node a = nodes.get(triangle.a()), b = nodes.get(triangle.b()), c = nodes.get(triangle.c());
            for (int z = Math.max(1, (int) Math.ceil(Math.min(a.zMetres(), Math.min(b.zMetres(), c.zMetres()))));
                 z <= Math.min(maxZ - 1, (int) Math.floor(Math.max(a.zMetres(), Math.max(b.zMetres(), c.zMetres())))); z++)
                for (int x = Math.max(1, (int) Math.ceil(Math.min(a.xMetres(), Math.min(b.xMetres(), c.xMetres()))));
                     x <= Math.min(maxX - 1, (int) Math.floor(Math.max(a.xMetres(), Math.max(b.xMetres(), c.xMetres())))); x++) {
                    var barycentric = barycentric(x, z, a, b, c);
                    double interiorScore = Math.min(barycentric[0], Math.min(barycentric[1], barycentric[2]));
                    if (interiorScore <= 0) continue;
                    double da = component.contains(a.id()) ? sourceVolumes.getOrDefault(a.id(), 0.0) / a.areaSquareMetres() : 0;
                    double db = component.contains(b.id()) ? sourceVolumes.getOrDefault(b.id(), 0.0) / b.areaSquareMetres() : 0;
                    double dc = component.contains(c.id()) ? sourceVolumes.getOrDefault(c.id(), 0.0) / c.areaSquareMetres() : 0;
                    double depth = barycentric[0] * da + barycentric[1] * db + barycentric[2] * dc;
                    double activeRock = active.reconstruction().finalField().sample(x, z).bedrockYMetres();
                    double controlRock = control.reconstruction().finalField().sample(x, z).bedrockYMetres();
                    double finiteVsV24 = activeRock - unlimited.reconstruction().finalField().sample(x, z).bedrockYMetres();
                    int mapped = V5S1BlockMapper.column(active, x, z).bedrockTopY()
                            - V5S1BlockMapper.column(unlimited, x, z).bedrockTopY();
                    if (depth >= .05 && controlRock - activeRock > 0 && finiteVsV24 >= .05 && mapped > 0
                            && interiorScore > bestInteriorScore) {
                        bestInteriorScore = interiorScore;
                        witnessFailureDepth = depth;
                        witnessContinuousLowering = controlRock - activeRock;
                        witnessFiniteVsV24 = finiteVsV24;
                        signedMappedDelta = mapped;
                        witnessX = x; witnessZ = z;
                        witnessTriangle = triangle.id();
                    }
                }
        }
        return new SourceWitness(Set.copyOf(sources), component.stream().sorted().toList(), largest, componentArea,
                componentPlSupportArea, positiveTriangles, plCutVolume, componentLedger,
                witnessFailureDepth, witnessContinuousLowering, witnessFiniteVsV24, signedMappedDelta,
                witnessX, witnessZ, witnessTriangle);
    }

    private static void connect(Map<String, Set<String>> neighbors, String a, String b) {
        neighbors.computeIfAbsent(a, ignored -> new HashSet<>()).add(b);
        neighbors.computeIfAbsent(b, ignored -> new HashSet<>()).add(a);
    }

    private static double[] barycentric(double x, double z, Node a, Node b, Node c) {
        double denominator = (b.zMetres() - c.zMetres()) * (a.xMetres() - c.xMetres())
                + (c.xMetres() - b.xMetres()) * (a.zMetres() - c.zMetres());
        double u = ((b.zMetres() - c.zMetres()) * (x - c.xMetres())
                + (c.xMetres() - b.xMetres()) * (z - c.zMetres())) / denominator;
        double v = ((c.zMetres() - a.zMetres()) * (x - c.xMetres())
                + (a.xMetres() - c.xMetres()) * (z - c.zMetres())) / denominator;
        return new double[]{u, v, 1 - u - v};
    }

    private static void check(boolean value, String label) {
        checks++;
        if (!value) throw new AssertionError(label);
    }

    private static void rejects(Runnable action, String label) {
        boolean rejected = false;
        try { action.run(); } catch (IllegalArgumentException | IllegalStateException expected) { rejected = true; }
        check(rejected, label);
    }

    private record SourceWitness(Set<String> sourceNodes, java.util.List<String> componentNodeIds,
                                 int largestConnectedNodes, double componentAreaSquareMetres,
                                 double componentPlSupportAreaSquareMetres, int positiveTriangles,
                                 double plCutVolumeCubicMetres, double componentFailureLedgerVolumeCubicMetres,
                                 double witnessFailureDepthMetres, double witnessContinuousBedrockLoweringMetres,
                                 double witnessFiniteVsV24BedrockDeltaMetres, double signedMappedBedrockDelta,
                                 int witnessX, int witnessZ, String witnessTriangleId) {}
}
