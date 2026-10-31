package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import static com.geolab.worldgen.natural.SparseLandscapeEvolution.*;

/** Executed-history and integer-rock checks for the finite inherited sill scenario. */
public final class V5S1InheritedRockSillTest {
    private static int checks;
    private V5S1InheritedRockSillTest() {}

    public static void main(String[] args) {
        var request = V5S1SceneRequest.defaultScene(73);
        var mesh = V5S1SceneGenerator.initialMesh(request);
        var controlMesh = V5S1SceneGenerator.initialMeshWithoutInheritedSill(request);
        check(V5S1SceneGenerator.MODEL_VERSION.equals("v5-s1-inherited-open-hollow-history-v17"),
                "production identifies inherited open hollow history v17");
        check(V5S1SceneGenerator.POST_FAILURE_REWORKING_MODEL_VERSION
                        .equals("v5-s1-post-failure-fluvial-reworking-history-v15"),
                "historical post-failure model constant retains its v15 meaning");
        requireExactControl(request, mesh, controlMesh);
        requireSmoothGeometry(request);
        var candidate = V5S1SceneGenerator.generate(request);
        var control = V5S1SceneGenerator.generateWithoutInheritedSill(request);
        var plan = V5S1SceneGenerator.plan(request);
        V5S1Checks.requireC1(candidate);
        V5S1Checks.requireC1(control, controlMesh, plan);
        check(plan.epochs().size() == 4 && plan.equals(V5S1SceneGenerator.planPostFailureReworking(request)),
                "production retains the four-stage post-failure chronology");
        requireDrainedHistory(mesh, candidate, "sill");
        requireDrainedHistory(controlMesh, control, "no-sill");

        var supportIds = new HashSet<String>();
        for (var n : mesh.nodes()) if (V5S1InheritedRockSill.supports(request, n.xMetres(), n.zMetres()))
            supportIds.add(n.id());
        double localIncision = candidate.history().transfers().stream()
                .filter(t -> t.kind() == TransferKind.BEDROCK_DETACHMENT && supportIds.contains(t.fromId()))
                .mapToDouble(Transfer::solidCubicMetres).sum();
        double localLoss = mesh.nodes().stream().filter(n -> supportIds.contains(n.id()))
                .mapToDouble(n -> (n.bedrockYMetres() - candidate.history().node(n.id()).bedrockYMetres())
                        * n.areaSquareMetres()).sum();
        check(localIncision > 0 && localLoss >= localIncision,
                "actual sill-support bedrock undergoes positive funded stream incision");
        check(candidate.history().solidBalance().exportedCubicMetres() > 0
                        && candidate.history().waterBalance().outletExportCubicMetres() > 0,
                "executed history exports positive solid and runoff through the prescribed outlet");

        var mapped = V5S1BlockMapper.map(candidate);
        var controlMapped = V5S1BlockMapper.map(control);
        V5S1Checks.requireC2(candidate, mapped);
        V5S1Checks.requireC2(control, controlMapped);
        int integerRockChanged = 0, visibleRaisedRock = 0;
        for (int i = 0; i < mapped.size(); i++) {
            var a = mapped.get(i); var b = controlMapped.get(i);
            check(a.x() == b.x() && a.z() == b.z(), "counterfactual maps the same physical columns");
            if (!V5S1InheritedRockSill.supports(request, a.x(), a.z())) continue;
            if (a.bedrockTopY() != b.bedrockTopY()) integerRockChanged++;
            if (a.bedrockTopY() > b.bedrockTopY() && a.surfaceY() == a.bedrockTopY()) visibleRaisedRock++;
        }
        check(integerRockChanged > 0 && visibleRaisedRock > 0,
                "final inherited relief survives in actual integer columns with exposed raised bedrock");
        double length = (request.width() - 1) * request.cellSizeMetres();
        double z = request.outletZ() * request.cellSizeMetres();
        double crestX = length * V5S1InheritedRockSill.CREST_FRACTION;
        double westX = length * (V5S1InheritedRockSill.WEST_FOOT_FRACTION
                + V5S1InheritedRockSill.CREST_FRACTION) / 2;
        double eastX = length * (V5S1InheritedRockSill.CREST_FRACTION
                + V5S1InheritedRockSill.EAST_FOOT_FRACTION) / 2;
        var field = candidate.reconstruction().finalField();
        double crestRock = field.sample(crestX, z).bedrockYMetres();
        double residualRelief = crestRock - control.reconstruction().finalField().sample(crestX, z).bedrockYMetres();
        double westResidual = field.sample(westX, z).bedrockYMetres()
                - control.reconstruction().finalField().sample(westX, z).bedrockYMetres();
        double eastResidual = field.sample(eastX, z).bedrockYMetres()
                - control.reconstruction().finalField().sample(eastX, z).bedrockYMetres();
        double westSlope = (field.sample(westX, z).bedrockYMetres() - crestRock) / (crestX - westX);
        double eastSlope = (crestRock - field.sample(eastX, z).bedrockYMetres()) / (eastX - crestX);
        check(residualRelief > 0, "final central bedrock crest retains nonzero relief over exact no-sill history");
        check(residualRelief > westResidual && residualRelief > eastResidual,
                "final sill/control contrast is a local relief break, not a constant bedrock offset");
        check(westSlope > 0 && eastSlope > westSlope,
                "final bedrock retains a strictly descending broad western approach and steeper eastern face");
        System.out.println("V5_S1_INHERITED_ROCK_SILL_OK checks=" + checks
                + " model=" + V5S1SceneGenerator.MODEL_VERSION + " fingerprint=" + candidate.fingerprint()
                + " localIncision_m3=" + localIncision + " localRockLoss_m3=" + localLoss
                + " finalCrestRelief_m=" + residualRelief + " westSlope=" + westSlope + " eastSlope=" + eastSlope
                + " integerRockChanged=" + integerRockChanged + " visibleRaisedRock=" + visibleRaisedRock
                + " solidResidual_m3=" + candidate.history().solidBalance().residualCubicMetres()
                + " waterResidual_m3=" + candidate.history().waterBalance().residualCubicMetres()
                + " allEpochEndpointsDrained=true calibrated=false native_world=false");
    }

    private static void requireExactControl(V5S1SceneRequest request, Mesh mesh, Mesh control) {
        check(mesh.context().equals(control.context()) && mesh.edges().equals(control.edges())
                        && mesh.routingOnlyEdges().equals(control.routingOnlyEdges())
                        && mesh.boundaryNodeIds().equals(control.boundaryNodeIds()) && mesh.ports().equals(control.ports()),
                "no-sill control preserves v17 context, topology, finite boundary and external datum");
        var aRegolith = V5S1SceneGenerator.regolith(request, mesh);
        var bRegolith = V5S1SceneGenerator.regolith(request, control);
        int raised = 0;
        for (int i = 0; i < mesh.nodes().size(); i++) {
            var a = mesh.nodes().get(i); var b = control.nodes().get(i);
            check(new Node(a.id(), a.xMetres(), a.zMetres(), a.areaSquareMetres(), b.bedrockYMetres(),
                            a.sedimentBulkThicknessMetres(), a.porosity(), a.rainfallMetresPerYear(),
                            a.runoffFraction(), a.parameters()).equals(b),
                    "only inherited initial bedrock differs at " + a.id());
            double relief = V5S1InheritedRockSill.reliefMetres(request, a.xMetres(), a.zMetres());
            check(Math.abs(a.bedrockYMetres() - (b.bedrockYMetres() + relief)) <= 1e-12,
                    "initial node is the same inherited surface plus exactly the sill relief");
            if (relief > 0) raised++;
            if (mesh.boundaryNodeIds().contains(a.id())) check(relief == 0 && a.equals(b),
                    "every initial finite boundary elevation is unchanged");
            check(aRegolith.parameters(a.id()).equals(bRegolith.parameters(b.id())),
                    "no-sill control keeps each regolith constitutive input");
        }
        check(raised > 0, "inherited sill changes real solver nodes before evolution");
        var aFailure = V5S1SceneGenerator.dryFailure(request, mesh);
        var bFailure = V5S1SceneGenerator.dryFailure(request, control);
        check(aFailure.parameters().equals(bFailure.parameters())
                        && aFailure.strengthsByNodeId().equals(bFailure.strengthsByNodeId())
                        && aFailure.releasePolicy() == bFailure.releasePolicy(),
                "no-sill control keeps exact failure strengths and policy");
        check(V5S1SceneGenerator.talus(mesh).criticalSlope() == V5S1SceneGenerator.talus(control).criticalSlope()
                        && V5S1SceneGenerator.talus(mesh).excessDropToleranceMetres()
                        == V5S1SceneGenerator.talus(control).excessDropToleranceMetres(),
                "no-sill control keeps dry debris constitutive inputs");
        var legacy = V5S1SceneGenerator.initialMeshLegacyV14(request);
        for (int i = 0; i < legacy.nodes().size(); i++) {
            var old = legacy.nodes().get(i); var current = control.nodes().get(i);
            double depth = V5S1InheritedOpenHollow.depthMetres(request, old.xMetres(), old.zMetres());
            check(current.bedrockYMetres() == old.bedrockYMetres() - depth,
                    "no-sill control retains the hollow while frozen v14 remains sill- and hollow-free");
        }
        check(legacy.edges().equals(control.edges()) && legacy.routingOnlyEdges().equals(control.routingOnlyEdges()),
                "frozen v14 physical topology remains unchanged");
    }

    private static void requireSmoothGeometry(V5S1SceneRequest request) {
        double length = (request.width() - 1) * request.cellSizeMetres();
        double centre = request.outletZ() * request.cellSizeMetres();
        check(V5S1InheritedRockSill.WEST_FOOT_FRACTION > .38
                        && V5S1InheritedRockSill.CREST_FRACTION - V5S1InheritedRockSill.WEST_FOOT_FRACTION
                        > V5S1InheritedRockSill.EAST_FOOT_FRACTION - V5S1InheritedRockSill.CREST_FRACTION,
                "finite sill begins downstream of confluence and has a broader western approach");
        check(V5S1InheritedRockSill.reliefMetres(request,
                        length * V5S1InheritedRockSill.CREST_FRACTION, centre) == V5S1InheritedRockSill.HEIGHT_METRES,
                "unmodified inherited crest has the declared bounded height");
        for (double x = 0; x <= length; x += .25) {
            double h = V5S1InheritedRockSill.reliefMetres(request, x, centre);
            check(Double.isFinite(h) && h >= 0 && h <= V5S1InheritedRockSill.HEIGHT_METRES,
                    "finite inherited relief stays within its declared bound");
        }
    }

    private static void requireDrainedHistory(Mesh mesh, V5S1Scene scene, String label) {
        var initial = new HashMap<String, Double>();
        for (var node : mesh.nodes()) initial.put(node.id(), node.surfaceYMetres());
        requireOutletPaths(mesh, initial, label + "/initial");
        check(scene.history().history().size() == 4, label + " executes all four epochs");
        for (var epoch : scene.history().history()) {
            check(epoch.complete(), label + "/" + epoch.epochId() + " completes");
            var elevations = new HashMap<String, Double>();
            for (var node : epoch.after()) {
                elevations.put(node.id(), node.surfaceYMetres());
                check(node.retainedRunoffCubicMetres() == 0, label + "/" + epoch.epochId() + " stores no runoff");
            }
            requireOutletPaths(mesh, elevations, label + "/" + epoch.epochId());
        }
        check(scene.history().waterBalance().retainedRunoffCubicMetres() == 0,
                label + " has exactly zero retained runoff in complete history");
    }

    /** Independent endpoint geometry check, not an executed routing trace. */
    private static void requireOutletPaths(Mesh mesh, Map<String, Double> elevations, String label) {
        var adjacent = new HashMap<String, List<Link>>();
        for (var n : mesh.nodes()) adjacent.put(n.id(), new ArrayList<>());
        for (var e : mesh.edges()) connect(adjacent, e.a(), e.b(), e.distanceMetres());
        for (var e : mesh.routingOnlyEdges()) connect(adjacent, e.a(), e.b(), e.distanceMetres());
        var receivers = new HashMap<String, String>();
        for (var node : mesh.nodes()) {
            double steepest = 0; String key = null, receiver = null;
            for (var link : adjacent.get(node.id())) {
                double slope = (elevations.get(node.id()) - elevations.get(link.to())) / link.distance();
                String candidate = "node/" + link.to();
                if (slope > 0 && (slope > steepest || slope == steepest && candidate.compareTo(key) < 0)) {
                    steepest = slope; key = candidate; receiver = link.to();
                }
            }
            for (var port : mesh.ports()) if (port.inside().nodeId().equals(node.id())
                    && port.mode() == BoundaryMode.SUPPORTED && port.allowWaterExport()) {
                double distance = Math.hypot(port.inside().xMetres() - port.outside().xMetres(),
                        port.inside().zMetres() - port.outside().zMetres());
                double slope = (elevations.get(node.id()) - port.externalSurfaceYMetres()) / distance;
                String candidate = "port/" + port.id();
                if (slope > 0 && (slope > steepest || slope == steepest && candidate.compareTo(key) < 0)) {
                    steepest = slope; key = candidate; receiver = candidate;
                }
            }
            check(receiver != null, label + " has no unsupported sink at " + node.id());
            receivers.put(node.id(), receiver);
        }
        for (var node : mesh.nodes()) {
            var seen = new HashSet<String>(); String current = node.id();
            while (!current.startsWith("port/")) {
                check(seen.add(current) && seen.size() <= mesh.nodes().size(), label + " has no routing cycle");
                String next = receivers.get(current);
                if (!next.startsWith("port/")) check(elevations.get(current) > elevations.get(next),
                        label + " every internal step is strictly downhill");
                current = next;
            }
            check(current.equals("port/outlet"), label + " every node drains through the declared outlet");
        }
    }

    private static void connect(Map<String, List<Link>> adjacent, String a, String b, double distance) {
        adjacent.get(a).add(new Link(b, distance)); adjacent.get(b).add(new Link(a, distance));
    }
    private record Link(String to, double distance) {}
    private static void check(boolean value, String label) {
        checks++;
        if (!value) throw new AssertionError(label);
    }
}
