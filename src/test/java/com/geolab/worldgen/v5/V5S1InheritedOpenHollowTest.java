package com.geolab.worldgen.v5;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import static com.geolab.worldgen.natural.SparseLandscapeEvolution.*;

/** Geometry-only counterfactual and executed-history gates for the open inherited hollow. */
public final class V5S1InheritedOpenHollowTest {
    private static int checks;
    private V5S1InheritedOpenHollowTest() {}

    public static void main(String[] args) {
        var request = V5S1SceneRequest.defaultScene(73);
        var mesh = V5S1SceneGenerator.initialMesh(request);
        var controlMesh = V5S1SceneGenerator.initialMeshWithoutInheritedHollow(request);
        check(V5S1SceneGenerator.MODEL_VERSION.equals("v5-s1-inherited-open-hollow-history-v17"),
                "production has the distinct open-hollow v17 identity");
        check(V5S1SceneGenerator.POST_FAILURE_REWORKING_MODEL_VERSION
                        .equals("v5-s1-post-failure-fluvial-reworking-history-v15"),
                "historical v15 constant keeps its original meaning");
        requireSmoothGeometry(request);
        requireExactControl(request, mesh, controlMesh);
        check(mesh.equals(V5S1SceneGenerator.initialMesh(request)), "initial geometry repeats exactly");
        check(!mesh.fingerprint().equals(controlMesh.fingerprint()), "hollow geometry changes the mesh identity");

        var candidate = V5S1SceneGenerator.generate(request);
        var control = V5S1SceneGenerator.generateWithoutInheritedHollow(request);
        var plan = V5S1SceneGenerator.plan(request);
        V5S1Checks.requireC1(candidate, mesh, plan);
        V5S1Checks.requireC1(control, controlMesh, plan);
        check(plan.epochs().size() == 4 && plan.equals(V5S1SceneGenerator.planPostFailureReworking(request)),
                "hollow and control execute the unchanged four-stage chronology");
        requireDrainedHistory(mesh, candidate, "hollow");
        requireDrainedHistory(controlMesh, control, "no-hollow");

        var supportIds = new HashSet<String>();
        for (var node : mesh.nodes()) if (V5S1InheritedOpenHollow.supports(request, node.xMetres(), node.zMetres()))
            supportIds.add(node.id());
        double localIncision = candidate.history().transfers().stream()
                .filter(t -> t.kind() == TransferKind.BEDROCK_DETACHMENT && supportIds.contains(t.fromId()))
                .mapToDouble(Transfer::solidCubicMetres).sum();
        double localLoss = mesh.nodes().stream().filter(n -> supportIds.contains(n.id()))
                .mapToDouble(n -> (n.bedrockYMetres() - candidate.history().node(n.id()).bedrockYMetres())
                        * n.areaSquareMetres()).sum();
        check(localIncision > 0 && localLoss >= localIncision,
                "actual hollow-support bedrock experiences positive funded stream incision");

        var mapped = V5S1BlockMapper.map(candidate);
        var controlMapped = V5S1BlockMapper.map(control);
        V5S1Checks.requireC2(candidate, mapped);
        V5S1Checks.requireC2(control, controlMapped);
        int loweredRock = 0, visibleLoweredRock = 0;
        for (int i = 0; i < mapped.size(); i++) {
            var a = mapped.get(i); var b = controlMapped.get(i);
            check(a.x() == b.x() && a.z() == b.z(), "counterfactual maps the same physical column");
            if (!V5S1InheritedOpenHollow.supports(request, a.x(), a.z())) continue;
            if (a.bedrockTopY() < b.bedrockTopY()) {
                loweredRock++;
                if (a.surfaceY() == a.bedrockTopY()) visibleLoweredRock++;
            }
        }
        check(loweredRock > 0 && visibleLoweredRock > 0,
                "hollow survives as exposed lowered bedrock in final one-metre columns");

        double length = (request.width() - 1) * request.cellSizeMetres();
        double z = request.outletZ() * request.cellSizeMetres();
        double westX = length * V5S1InheritedOpenHollow.WEST_FOOT_FRACTION;
        double centreX = length * V5S1InheritedOpenHollow.CENTRE_FRACTION;
        double eastX = length * V5S1InheritedOpenHollow.EAST_FOOT_FRACTION;
        double westResidual = residual(candidate, control, westX, z);
        double centreResidual = residual(candidate, control, centreX, z);
        double eastResidual = residual(candidate, control, eastX, z);
        check(centreResidual < 0 && centreResidual < westResidual && centreResidual < eastResidual,
                "final central negative residual is deeper than both feet, not a uniform terrain offset");
        var finalField = candidate.reconstruction().finalField();
        double previous = finalField.sample(westX, z).surfaceYMetres();
        for (double x = westX + .25; x < eastX; x += .25) {
            double next = finalField.sample(x, z).surfaceYMetres();
            check(next < previous, "final open longitudinal hollow profile strictly drains east");
            previous = next;
        }
        check(finalField.sample(eastX, z).surfaceYMetres() < previous,
                "eastern hollow foot remains below its approach, not a closed basin rim");

        var modern = V5S1FinalWater.solve(candidate);
        modern.requireComplete();
        check(modern.lakes().isEmpty() && modern.wetTriangles().isEmpty()
                        && modern.ledger().continuousTriangleStorageCubicMetres() == 0,
                "default finite modern-water event remains dry without invented pond water");
        var repeated = V5S1SceneGenerator.generate(request);
        check(candidate.fingerprint().equals(repeated.fingerprint())
                        && candidate.history().fingerprint().equals(repeated.history().fingerprint())
                        && candidate.reconstruction().finalField().fingerprint()
                        .equals(repeated.reconstruction().finalField().fingerprint()),
                "same input repeats the exact executed and reconstructed identities");
        check(!candidate.fingerprint().equals(control.fingerprint())
                        && !candidate.history().fingerprint().equals(control.history().fingerprint()),
                "no-hollow history has a distinct geometry-bound fingerprint");
        System.out.println("V5_S1_INHERITED_OPEN_HOLLOW_OK checks=" + checks
                + " model=" + V5S1SceneGenerator.MODEL_VERSION + " fingerprint=" + candidate.fingerprint()
                + " localIncision_m3=" + localIncision + " localRockLoss_m3=" + localLoss
                + " westResidual_m=" + westResidual + " centralResidual_m=" + centreResidual
                + " eastResidual_m=" + eastResidual + " integerLoweredRock=" + loweredRock
                + " visibleLoweredRock=" + visibleLoweredRock
                + " solidResidual_m3=" + candidate.history().solidBalance().residualCubicMetres()
                + " waterResidual_m3=" + candidate.history().waterBalance().residualCubicMetres()
                + " allEpochEndpointsDrained=true modernStorage_m3=0 calibrated=false native_world=false");
    }

    private static double residual(V5S1Scene candidate, V5S1Scene control, double x, double z) {
        return candidate.reconstruction().finalField().sample(x, z).bedrockYMetres()
                - control.reconstruction().finalField().sample(x, z).bedrockYMetres();
    }

    private static void requireExactControl(V5S1SceneRequest request, Mesh mesh, Mesh control) {
        check(mesh.context().equals(control.context()) && mesh.edges().equals(control.edges())
                        && mesh.routingOnlyEdges().equals(control.routingOnlyEdges())
                        && mesh.boundaryNodeIds().equals(control.boundaryNodeIds()) && mesh.ports().equals(control.ports())
                        && mesh.disjointAreaEvidence().equals(control.disjointAreaEvidence())
                        && mesh.completeExteriorSupport() == control.completeExteriorSupport()
                        && mesh.completeBoundaryEvidence().equals(control.completeBoundaryEvidence()),
                "no-hollow control keeps exact topology, context, areas, boundaries, ports and external datum");
        var aRegolith = V5S1SceneGenerator.regolith(request, mesh);
        var bRegolith = V5S1SceneGenerator.regolith(request, control);
        int lowered = 0;
        for (int i = 0; i < mesh.nodes().size(); i++) {
            var a = mesh.nodes().get(i); var b = control.nodes().get(i);
            check(new Node(a.id(), a.xMetres(), a.zMetres(), a.areaSquareMetres(), b.bedrockYMetres(),
                            a.sedimentBulkThicknessMetres(), a.porosity(), a.rainfallMetresPerYear(),
                            a.runoffFraction(), a.parameters()).equals(b),
                    "only initial bedrock differs, preserving lithology transport and incision at " + a.id());
            double depth = V5S1InheritedOpenHollow.depthMetres(request, a.xMetres(), a.zMetres());
            check(a.bedrockYMetres() == b.bedrockYMetres() - depth,
                    "initial relief is exactly the supplied hollow depth at " + a.id());
            if (depth > 0) lowered++;
            else check(a.equals(b), "unsupported initial nodes are bitwise unchanged");
            if (mesh.boundaryNodeIds().contains(a.id())) check(depth == 0 && a.equals(b),
                    "every finite initial boundary node remains unchanged");
            check(aRegolith.parameters(a.id()).equals(bRegolith.parameters(b.id())),
                    "regolith constitutive inputs are unchanged");
        }
        check(lowered > 0, "hollow changes actual solver nodes before the history starts");
        var aFailure = V5S1SceneGenerator.dryFailure(request, mesh);
        var bFailure = V5S1SceneGenerator.dryFailure(request, control);
        check(aFailure.parameters().equals(bFailure.parameters())
                        && aFailure.strengthsByNodeId().equals(bFailure.strengthsByNodeId())
                        && aFailure.releasePolicy() == bFailure.releasePolicy(),
                "host and weak-band strengths, failure parameters and release policy remain exact");
        var aTalus = V5S1SceneGenerator.talus(mesh);
        var bTalus = V5S1SceneGenerator.talus(control);
        check(aTalus.criticalSlope() == bTalus.criticalSlope()
                        && aTalus.excessDropToleranceMetres() == bTalus.excessDropToleranceMetres(),
                "dry-debris constitutive inputs remain unchanged");
    }

    private static void requireSmoothGeometry(V5S1SceneRequest request) {
        double length = (request.width() - 1) * request.cellSizeMetres();
        double z = request.outletZ() * request.cellSizeMetres();
        check(V5S1InheritedOpenHollow.CENTRE_FRACTION < V5S1InheritedRockSill.WEST_FOOT_FRACTION
                        && V5S1InheritedOpenHollow.DEPTH_METRES <= 4,
                "bounded hollow centre is upstream of the inherited sill");
        check(V5S1InheritedOpenHollow.depthMetres(request,
                        length * V5S1InheritedOpenHollow.CENTRE_FRACTION, z)
                        == V5S1InheritedOpenHollow.DEPTH_METRES,
                "central lowering has the declared finite engineering depth");
        for (double x = 0; x <= length; x += .25) {
            double depth = V5S1InheritedOpenHollow.depthMetres(request, x, z);
            check(Double.isFinite(depth) && depth >= 0 && depth <= V5S1InheritedOpenHollow.DEPTH_METRES,
                    "smooth inherited lowering remains finite and bounded");
            if (x <= length * V5S1InheritedOpenHollow.WEST_FOOT_FRACTION
                    || x >= length * V5S1InheritedOpenHollow.EAST_FOOT_FRACTION)
                check(depth == 0, "longitudinal support is compact");
        }
        double radius = Math.min(3, .2 * (request.depth() - 1)) * request.cellSizeMetres();
        double x = length * V5S1InheritedOpenHollow.CENTRE_FRACTION;
        check(V5S1InheritedOpenHollow.depthMetres(request, x, z - radius) == 0
                        && V5S1InheritedOpenHollow.depthMetres(request, x, z + radius) == 0,
                "lateral support is at most three cells and one fifth of domain depth");
        double epsilon = 1e-4;
        for (double foot : new double[]{V5S1InheritedOpenHollow.WEST_FOOT_FRACTION,
                V5S1InheritedOpenHollow.EAST_FOOT_FRACTION})
            check(Math.abs(V5S1InheritedOpenHollow.depthMetres(request, length * foot + epsilon, z)
                            - V5S1InheritedOpenHollow.depthMetres(request, length * foot - epsilon, z))
                            / (2 * epsilon) < 1e-5,
                    "compact support meets unchanged bed with zero limiting longitudinal slope");
    }

    private static void requireDrainedHistory(Mesh mesh, V5S1Scene scene, String label) {
        var initial = new HashMap<String, Double>();
        for (var node : mesh.nodes()) initial.put(node.id(), node.surfaceYMetres());
        requireOutletPaths(mesh, initial, label + "/initial");
        check(scene.history().initialNodes().stream().allMatch(n -> n.retainedRunoffCubicMetres() == 0),
                label + " starts with exactly zero runoff inventory");
        check(scene.history().history().size() == 4, label + " executes every declared epoch");
        for (var epoch : scene.history().history()) {
            check(epoch.complete(), label + "/" + epoch.epochId() + " completes");
            var elevations = new HashMap<String, Double>();
            for (var node : epoch.after()) {
                elevations.put(node.id(), node.surfaceYMetres());
                check(node.retainedRunoffCubicMetres() == 0,
                        label + "/" + epoch.epochId() + " retains exactly zero runoff at " + node.id());
            }
            requireOutletPaths(mesh, elevations, label + "/" + epoch.epochId());
        }
        check(scene.history().waterBalance().retainedRunoffCubicMetres() == 0,
                label + " complete water ledger retains exactly zero runoff");
    }

    /** Reverse reachability on strictly downhill links proves every node has an outlet path. */
    private static void requireOutletPaths(Mesh mesh, Map<String, Double> heights, String label) {
        var upstream = new HashMap<String, List<String>>();
        for (var node : mesh.nodes()) upstream.put(node.id(), new ArrayList<>());
        for (var edge : mesh.edges()) connect(upstream, heights, edge.a(), edge.b());
        for (var edge : mesh.routingOnlyEdges()) connect(upstream, heights, edge.a(), edge.b());
        var reached = new HashSet<String>();
        var queue = new ArrayDeque<String>();
        for (var port : mesh.ports()) if (port.mode() == BoundaryMode.SUPPORTED && port.allowWaterExport()) {
            check(port.id().equals("outlet"), label + " only the declared port permits runoff export");
            check(heights.get(port.inside().nodeId()) > port.externalSurfaceYMetres(),
                    label + " declared outlet strictly drains to its prescribed exterior datum");
            if (reached.add(port.inside().nodeId())) queue.add(port.inside().nodeId());
        }
        while (!queue.isEmpty()) for (var node : upstream.get(queue.removeFirst()))
            if (reached.add(node)) queue.addLast(node);
        for (var node : mesh.nodes()) check(reached.contains(node.id()),
                label + " strictly downhill path to declared outlet exists at " + node.id());
    }

    private static void connect(Map<String, List<String>> upstream, Map<String, Double> heights,
                                String a, String b) {
        if (heights.get(a) > heights.get(b)) upstream.get(b).add(a);
        if (heights.get(b) > heights.get(a)) upstream.get(a).add(b);
    }

    private static void check(boolean value, String label) {
        checks++;
        if (!value) throw new AssertionError(label);
    }
}
