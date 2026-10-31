package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Same-prefix sensitivity test for the uncalibrated inherited cohesion proxy. */
public final class V5S1WeakBandFailureTest {
    private static int checks;
    private V5S1WeakBandFailureTest() {}

    public static void main(String[] args) {
        var request = V5S1SceneRequest.defaultScene(73);
        var band = V5S1InheritedWeakBand.create(request);
        var mesh = V5S1SceneGenerator.initialMesh(request);
        var controlFailure = V5S1SceneGenerator.dryFailure(request, mesh, false);
        var productionFailure = V5S1SceneGenerator.dryFailure(request, mesh, true);
        int changed = 0, unchanged = 0;
        for (var node : mesh.nodes()) {
            var host = V5S1Lithology.at(request.seed(), node.xMetres(), node.zMetres()).dryFailureStrength();
            var expected = productionFailure.strengthsByNodeId().get(node.id());
            var control = controlFailure.strengthsByNodeId().get(node.id());
            double multiplier = band.cohesionMultiplierAt(node.xMetres(), node.zMetres());
            check(expected.cohesionPa() == host.cohesionPa() * multiplier
                            && expected.densityKgPerM3() == host.densityKgPerM3()
                            && expected.frictionAngleRadians() == host.frictionAngleRadians(),
                    "production changes only cohesion by the reciprocal inherited-band multiplier");
            check(control.equals(host), "counterfactual restores exactly host cohesion and strength");
            if (multiplier < 1) changed++;
            else {
                unchanged++;
                check(expected.equals(host), "outside the finite weak-band footprint strength is unchanged");
            }
        }
        check(changed > 0 && unchanged > 0, "mesh samples both weakened and exactly unaffected locations");
        var center = band.support();
        check(band.cohesionMultiplierAt(center.centerXMetres(), center.centerZMetres()) == .5,
                "band center halves cohesion and no more");

        var plan = V5S1SceneGenerator.plan(request);
        var regolith = V5S1SceneGenerator.regolith(request, mesh);
        var talus = V5S1SceneGenerator.talus(mesh);
        var weakHistory = SparseLandscapeEvolution.evolveWithRegolithTalusAndDryFailure(
                mesh, plan, regolith, talus, productionFailure);
        var controlHistory = SparseLandscapeEvolution.evolveWithRegolithTalusAndDryFailure(
                mesh, plan, regolith, talus, controlFailure);
        weakHistory.requireComplete();
        controlHistory.requireComplete();
        check(!weakHistory.fingerprint().equals(controlHistory.fingerprint()),
                "history identities distinguish enabled and disabled cohesion modulation");
        check(weakHistory.status() == SparseLandscapeEvolution.Status.COMPLETE
                        && controlHistory.status() == SparseLandscapeEvolution.Status.COMPLETE,
                "both exact-prefix executions complete under unchanged work and event budgets");
        check(weakHistory.meshFingerprint().equals(controlHistory.meshFingerprint())
                        && weakHistory.planFingerprint().equals(controlHistory.planFingerprint())
                        && weakHistory.initialNodes().equals(controlHistory.initialNodes()),
                "counterfactuals share mesh, plan, all forcing, and identical initial rock/sediment stocks");
        check(weakHistory.history().size() == controlHistory.history().size()
                        && weakHistory.history().getFirst().equals(controlHistory.history().getFirst()),
                "complete pre-failure warm prefix is exactly identical before cohesion changes can act");
        check(weakHistory.transfers().stream().filter(t -> t.epochId().equals("warm-rainfall-interval")).toList()
                        .equals(controlHistory.transfers().stream()
                                .filter(t -> t.epochId().equals("warm-rainfall-interval")).toList()),
                "same pre-failure prefix includes every accepted transfer, not post-failure epochs");

        var weak = scene(request, mesh, plan, weakHistory);
        var control = scene(request, mesh, plan, controlHistory);
        var weakFailure = transfers(weakHistory, SparseLandscapeEvolution.TransferKind.BEDROCK_SLOPE_FAILURE);
        check(!weakFailure.isEmpty(), "production executes actual cohesion-screened dry-failure debits");
        var controlFailureTransfers = transfers(controlHistory,
                SparseLandscapeEvolution.TransferKind.BEDROCK_SLOPE_FAILURE);
        check(!sameFailureLedger(weakFailure, controlFailureTransfers),
                "cohesion modulation changes the executed source/receiver release ledger");
        balances(weakHistory, "weak-band");
        balances(controlHistory, "unweakened");
        requireFailureDebitsAndRetainedOrigins(weakHistory, weakFailure);

        var weakBlocks = V5S1BlockMapper.map(weak);
        var controlBlocks = V5S1BlockMapper.map(control);
        check(weakBlocks.size() == controlBlocks.size(), "paired native projections have identical one-metre support");
        int bedrockChanges = 0, sedimentChanges = 0, maxDifference = 0;
        String viewpoint = "";
        for (int i = 0; i < weakBlocks.size(); i++) {
            var a = weakBlocks.get(i);
            var b = controlBlocks.get(i);
            check(a.x() == b.x() && a.z() == b.z(), "native counterfactual columns align");
            if (a.bedrockTopY() != b.bedrockTopY()) bedrockChanges++;
            if (a.surfaceY() - a.bedrockTopY() != b.surfaceY() - b.bedrockTopY()) sedimentChanges++;
            int difference = Math.abs(a.surfaceY() - b.surfaceY());
            if (difference > maxDifference) {
                maxDifference = difference;
                viewpoint = "x=" + a.x() + " z=" + a.z() + " production_y=" + a.surfaceY()
                        + " control_y=" + b.surfaceY() + " production_bedrock_y=" + a.bedrockTopY();
            }
        }
        check(bedrockChanges > 0 && sedimentChanges > 0,
                "cohesion-only sensitivity changes integer one-metre bedrock and retained sediment");
        check(!weakBlocks.equals(controlBlocks), "paired sensitivity produces distinct native material projections");
        System.out.println("V5_S1_WEAK_BAND_FAILURE_OK checks=" + checks + " weakened_nodes=" + changed
                + " unaffected_nodes=" + unchanged + " failure_transfers=" + weakFailure.size()
                + " native_bedrock_columns=" + bedrockChanges + " native_sediment_columns=" + sedimentChanges
                + " calibrated=false actual_faults_proven=false");
        System.out.println("V5_S1_WEAK_BAND_FAILURE_VIEWPOINT max_surface_difference=" + maxDifference + " " + viewpoint);
    }

    private static V5S1Scene scene(V5S1SceneRequest request, SparseLandscapeEvolution.Mesh mesh,
                                   SparseLandscapeEvolution.Plan plan, SparseLandscapeEvolution.Result history) {
        var initial = new HashMap<String, Double>();
        mesh.nodes().forEach(n -> initial.put(n.id(), n.bedrockYMetres()));
        var columns = new ArrayList<V5S1Scene.Column>();
        for (int z = 0; z < request.depth(); z++) for (int x = 0; x < request.width(); x++)
            addColumn(columns, initial, history, V5S1SceneGenerator.nodeId(x, z), x, z);
        for (int z = 0; z < request.depth() - 1; z++) for (int x = 0; x < request.width() - 1; x++)
            addColumn(columns, initial, history, V5S1SceneGenerator.centreId(x, z), x, z);
        var reconstruction = SparseHistoryReconstruction.freeze(mesh, plan, history,
                V5S1SceneGenerator.triangles(request));
        return new V5S1Scene(request, columns, history, reconstruction);
    }

    private static void addColumn(List<V5S1Scene.Column> columns, Map<String, Double> initial,
                                  SparseLandscapeEvolution.Result history, String id, int x, int z) {
        var end = history.node(id);
        columns.add(new V5S1Scene.Column(x, z, initial.get(id), end.bedrockYMetres(),
                end.sedimentBulkThicknessMetres()));
    }

    private static List<SparseLandscapeEvolution.Transfer> transfers(SparseLandscapeEvolution.Result history,
            SparseLandscapeEvolution.TransferKind kind) {
        return history.transfers().stream().filter(t -> t.kind() == kind).toList();
    }

    private static void requireFailureDebitsAndRetainedOrigins(SparseLandscapeEvolution.Result history,
            List<SparseLandscapeEvolution.Transfer> failures) {
        var terminal = history.history().stream()
                .filter(epoch -> epoch.epochId().equals("terminal-dry-debris-adjustment"))
                .findFirst().orElseThrow();
        var before = new HashMap<String, SparseLandscapeEvolution.NodeState>();
        var after = new HashMap<String, SparseLandscapeEvolution.NodeState>();
        terminal.before().forEach(n -> before.put(n.id(), n));
        terminal.after().forEach(n -> after.put(n.id(), n));
        var sourceDebits = new HashMap<String, Double>();
        var sediment = new HashMap<String, Double>();
        var origins = new HashMap<String, Map<String, Double>>();
        before.forEach((id, node) -> {
            sediment.put(id, node.sedimentSolidCubicMetres());
            origins.put(id, new HashMap<>());
        });
        for (var transfer : failures) {
            check(transfer.solidCubicMetres() > 0 && !transfer.fromId().equals(transfer.toId()),
                    "failure transfer carries positive solid to a distinct downstream node");
            sourceDebits.merge(transfer.fromId(), transfer.solidCubicMetres(), Double::sum);
        }
        var terminalTransfers = history.transfers().stream()
                .filter(t -> t.epochId().equals(terminal.epochId())).toList();
        for (var transfer : terminalTransfers) {
            String from = transfer.fromId(), to = transfer.toId();
            double amount = transfer.solidCubicMetres();
            switch (transfer.kind()) {
                case BEDROCK_SLOPE_FAILURE -> {
                    sediment.merge(to, amount, Double::sum);
                    origins.get(to).merge(from, amount, Double::sum);
                }
                case TALUS, HILLSLOPE -> {
                    double stock = sediment.get(from);
                    check(amount <= stock + Math.max(1e-7, stock * 1e-9),
                            "terminal debris transfer never overdraws its source inventory");
                    double fraction = stock == 0 ? 0 : Math.min(1, amount / stock);
                    for (var origin : origins.get(from).entrySet()) {
                        double moved = fraction * origin.getValue();
                        origin.setValue(origin.getValue() - moved);
                        origins.get(to).merge(origin.getKey(), moved, Double::sum);
                    }
                    sediment.put(from, stock - amount);
                    sediment.merge(to, amount, Double::sum);
                }
                default -> throw new AssertionError("unexpected terminal transfer kind " + transfer.kind());
            }
        }
        for (var entry : sourceDebits.entrySet()) {
            var sourceBefore = before.get(entry.getKey());
            var sourceAfter = after.get(entry.getKey());
            double cut = (sourceBefore.bedrockYMetres() - sourceAfter.bedrockYMetres())
                    * sourceAfter.areaSquareMetres();
            check(sourceAfter.bedrockYMetres() < sourceBefore.bedrockYMetres()
                            && Math.abs(cut - entry.getValue()) <= Math.max(1e-7, cut * 1e-9),
                    "each failure origin's bedrock inventory debit closes against terminal state");
        }
        var retainedByOrigin = new HashMap<String, Double>();
        for (var entry : after.entrySet()) {
            var node = entry.getValue();
            double replayed = sediment.get(entry.getKey());
            check(Math.abs(replayed - node.sedimentSolidCubicMetres())
                            <= Math.max(1e-7, replayed * 1e-9),
                    "terminal transfer replay closes against each final sediment inventory");
            origins.get(entry.getKey()).forEach((origin, amount) ->
                    retainedByOrigin.merge(origin, amount, Double::sum));
        }
        for (var entry : sourceDebits.entrySet())
            check(Math.abs(entry.getValue() - retainedByOrigin.getOrDefault(entry.getKey(), 0.0))
                            <= Math.max(1e-7, entry.getValue() * 1e-9),
                    "each source origin remains funded through downstream sediment transfers");
        check(!sourceDebits.isEmpty() && !retainedByOrigin.isEmpty(),
                "executed release ledger contains source debits and retained funded receipts");
    }

    private static boolean sameFailureLedger(List<SparseLandscapeEvolution.Transfer> a,
                                             List<SparseLandscapeEvolution.Transfer> b) {
        return a.stream().map(t -> t.fromId() + ">" + t.toId() + ":" + t.solidCubicMetres()).toList()
                .equals(b.stream().map(t -> t.fromId() + ">" + t.toId() + ":" + t.solidCubicMetres()).toList());
    }

    private static void balances(SparseLandscapeEvolution.Result history, String label) {
        var solid = history.solidBalance();
        var water = history.waterBalance();
        double solidScale = solid.initialSedimentCubicMetres() + solid.detachedBedrockCubicMetres()
                + solid.suppliedSourceCubicMetres();
        double waterScale = water.rainfallCubicMetres() + water.boundaryInflowCubicMetres();
        check(Math.abs(solid.residualCubicMetres()) <= Math.max(1e-6, solidScale * 1e-9),
                label + " solid inventory closes");
        check(Math.abs(water.residualCubicMetres()) <= Math.max(1e-6, waterScale * 1e-9),
                label + " water inventory closes");
        check(history.history().size() == 4 && history.history().stream().allMatch(SparseLandscapeEvolution.EpochHistory::complete),
                label + " warm, dry failure, reworking, and final settlement epochs complete");
    }

    private static void check(boolean value, String label) {
        checks++;
        if (!value) throw new AssertionError(label);
    }
}
