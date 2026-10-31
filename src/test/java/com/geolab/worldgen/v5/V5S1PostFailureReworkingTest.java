package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import static com.geolab.worldgen.natural.SparseLandscapeEvolution.*;

/** Exact-prefix control for the promoted, uncalibrated S18 production chronology. */
public final class V5S1PostFailureReworkingTest {
    private static int checks;
    private V5S1PostFailureReworkingTest() {}

    public static void main(String[] args) {
        var request = V5S1SceneRequest.defaultScene(73);
        var legacy = explicitOldPlan(request.durationYears(), V5S1SceneGenerator.plan(request).limits());
        check(legacy.equals(V5S1SceneGenerator.planLegacyV14(request)), "explicit legacy v14 plan stays unchanged");
        check(V5S1SceneGenerator.MODEL_VERSION.equals("v5-s1-inherited-open-hollow-history-v17"),
                "default model identity records inherited open hollow terrain with the four-stage chronology");

        var plan = V5S1SceneGenerator.planPostFailureReworking(request);
        check(plan.equals(V5S1SceneGenerator.plan(request)), "compatibility plan aliases the production chronology");
        var prefixPlan = explicitOldPlan(.9 * request.durationYears(), legacy.limits());
        check(plan.epochs().subList(0, 2).equals(prefixPlan.epochs()),
                "first two epochs are exactly the old two-epoch chronology with the 90% warm interval");
        check(plan.limits().equals(legacy.limits()), "all deterministic resource and tolerance limits remain unchanged");
        var post = plan.epochs().get(2);
        check(post.durationYears() == .1 * request.durationYears() && post.rainfallMultiplier() == 1
                        && post.processes().equals(Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION,
                        SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION)),
                "post-failure window contains only stream erosion and hillslope diffusion");
        var settlement = plan.epochs().get(3);
        check(settlement.durationYears() == 1 && settlement.rainfallMultiplier() == 0
                        && settlement.processes().equals(Set.of(SparseLandscapeEvolution.Process.TALUS_RELAXATION)),
                "final settlement is dry talus only, with no new failure or regolith");

        var mesh = V5S1SceneGenerator.initialMeshPostFailureReworking(request);
        var noSillMesh = V5S1SceneGenerator.initialMeshWithoutInheritedSill(request);
        var oldMesh = V5S1SceneGenerator.initialMeshLegacyV14(request);
        for (int i = 0; i < oldMesh.nodes().size(); i++) {
            var old = oldMesh.nodes().get(i); var current = noSillMesh.nodes().get(i);
            double depth = V5S1InheritedOpenHollow.depthMetres(request, old.xMetres(), old.zMetres());
            check(new Node(old.id(), old.xMetres(), old.zMetres(), old.areaSquareMetres(),
                            old.bedrockYMetres() - depth, old.sedimentBulkThicknessMetres(), old.porosity(),
                            old.rainfallMetresPerYear(), old.runoffFraction(), old.parameters()).equals(current),
                    "frozen v14 is sill- and hollow-free; no-sill production removes only the hollow depth from it");
        }
        check(mesh.edges().equals(oldMesh.edges())
                        && mesh.routingOnlyEdges().equals(oldMesh.routingOnlyEdges()),
                "production physical topology stays unchanged from v14");
        check(mesh.context().parentId().equals(V5S1SceneGenerator.MODEL_VERSION)
                        && !mesh.context().parentId().equals(oldMesh.context().parentId()),
                "production v17 has a separate identity from the frozen v14 fixture");
        check(mesh.equals(V5S1SceneGenerator.initialMesh(request)), "compatibility mesh aliases the production mesh");
        var regolith = V5S1SceneGenerator.regolith(request, mesh);
        var talus = V5S1SceneGenerator.talus(mesh);
        var failure = V5S1SceneGenerator.dryFailure(request, mesh);
        var prefix = SparseLandscapeEvolution.evolveWithRegolithTalusAndDryFailure(
                mesh, prefixPlan, regolith, talus, failure);
        prefix.requireComplete();
        var candidate = V5S1SceneGenerator.generate(request);
        var history = candidate.history();
        check(history.history().size() == 4 && history.history().stream().allMatch(EpochHistory::complete),
                "all four candidate epochs complete under unchanged budgets");
        check(history.history().subList(0, 2).equals(prefix.history()),
                "executed first two epochs equal the explicit old-plan prefix bit for bit");
        var prefixIds = prefixPlan.epochs().stream().map(Epoch::id).toList();
        check(history.transfers().stream().filter(t -> prefixIds.contains(t.epochId())).toList().equals(prefix.transfers()),
                "candidate prefix transfer ledger equals the explicit old-plan ledger");
        check(history.transfers().stream().anyMatch(t -> t.kind() == TransferKind.BEDROCK_SLOPE_FAILURE),
                "candidate prefix executes an actual dry bedrock failure");
        var postTransfers = history.transfers().stream().filter(t -> t.epochId().equals(post.id())).toList();
        var allowedPostTransfers = Set.of(TransferKind.HILLSLOPE, TransferKind.BEDROCK_DETACHMENT,
                TransferKind.SEDIMENT_ENTRAINMENT, TransferKind.STREAM_TRANSPORT, TransferKind.DEPOSITION,
                TransferKind.BOUNDARY_EXPORT);
        check(!postTransfers.isEmpty() && postTransfers.stream().allMatch(t -> allowedPostTransfers.contains(t.kind())),
                "actual post-failure ledger has only reworking transfers, no failure, talus or regolith");
        check(history.transfers().stream().filter(t -> t.epochId().equals(settlement.id()))
                        .allMatch(t -> t.kind() == TransferKind.TALUS), "actual final settlement ledger is talus only");

        var noStreamEpochs = new ArrayList<>(plan.epochs());
        noStreamEpochs.set(2, new Epoch(post.id(), post.durationYears(), post.rainfallMultiplier(),
                Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION)));
        var noStreamPlan = new Plan(noStreamEpochs, plan.limits());
        var noStream = SparseLandscapeEvolution.evolveWithRegolithTalusAndDryFailure(
                mesh, noStreamPlan, regolith, talus, failure);
        noStream.requireComplete();
        check(noStream.history().subList(0, 2).equals(history.history().subList(0, 2)),
                "stream-disabled control retains the exact executed warm/failure prefix");
        check(noStreamPlan.epochs().get(2).durationYears() == post.durationYears()
                        && noStreamPlan.epochs().get(2).rainfallMultiplier() == post.rainfallMultiplier()
                        && noStreamPlan.epochs().get(3).equals(settlement),
                "stream-disabled control keeps reworking duration, rain, diffusion and final dry settlement");
        check(Math.abs(noStream.waterBalance().rainfallCubicMetres() - history.waterBalance().rainfallCubicMetres()) < 1e-6,
                "stream-disabled control retains the complete rainfall budget");
        var streamKinds = Set.of(TransferKind.BEDROCK_DETACHMENT, TransferKind.SEDIMENT_ENTRAINMENT,
                TransferKind.STREAM_TRANSPORT, TransferKind.BOUNDARY_EXPORT);
        check(noStream.transfers().stream().filter(t -> t.epochId().equals(post.id()))
                        .noneMatch(t -> streamKinds.contains(t.kind())),
                "disabled post-failure stream process performs no incision, entrainment, transport or export");
        double postEntrainment = postTransfers.stream().filter(t -> t.kind() == TransferKind.SEDIMENT_ENTRAINMENT)
                .mapToDouble(Transfer::solidCubicMetres).sum();
        double postTransport = postTransfers.stream().filter(t -> t.kind() == TransferKind.STREAM_TRANSPORT)
                .mapToDouble(Transfer::solidCubicMetres).sum();
        check(postEntrainment > 0 && postTransport > 0,
                "enabled post-failure streams entrain existing sediment and execute network transport");

        V5S1Checks.requireC1PostFailureReworking(candidate);
        var mapped = V5S1BlockMapper.map(candidate);
        V5S1Checks.requireC2(candidate, mapped);
        var prefixScene = scene(request, mesh, prefixPlan, prefix);
        var noStreamScene = scene(request, mesh, noStreamPlan, noStream);
        int changedColumns = 0, streamLowerColumns = 0, streamHigherColumns = 0, streamRockLowerColumns = 0;
        for (var column : mapped) {
            var before = V5S1BlockMapper.column(prefixScene, column.x(), column.z());
            if (column.bedrockTopY() != before.bedrockTopY() || column.surfaceY() != before.surfaceY()) changedColumns++;
            var noStreamColumn = V5S1BlockMapper.column(noStreamScene, column.x(), column.z());
            if (column.surfaceY() < noStreamColumn.surfaceY()) streamLowerColumns++;
            if (column.surfaceY() > noStreamColumn.surfaceY()) streamHigherColumns++;
            if (column.bedrockTopY() < noStreamColumn.bedrockTopY()) streamRockLowerColumns++;
        }
        check(changedColumns > 0, "post-failure reworking changes at least one integer solid column");
        check(streamLowerColumns > 0 && streamRockLowerColumns > 0,
                "enabled post-failure streams produce signed one-metre surface and bedrock lowering versus diffusion-only control");
        check(!candidate.fingerprint().equals(prefixScene.fingerprint()), "candidate binds its own chronology identity");
        V5S1Checks.requireC1(candidate);
        boolean legacyRejected = false;
        try { V5S1Checks.requireC1LegacyV14(candidate); }
        catch (IllegalArgumentException | IllegalStateException expected) { legacyRejected = true; }
        check(legacyRejected, "legacy v14 C1 rejects the production v17 identity and chronology");
        double rain = mesh.nodes().stream().mapToDouble(Node::areaSquareMetres).sum()
                * request.rainfallMetresPerYear() * request.durationYears();
        check(Math.abs(history.waterBalance().rainfallCubicMetres() - rain) < Math.max(1e-6, rain * 1e-8),
                "90% plus 10% wet intervals preserve the total rainfall budget");
        double postExport = postTransfers.stream().filter(t -> t.kind() == TransferKind.BOUNDARY_EXPORT)
                .mapToDouble(Transfer::solidCubicMetres).sum();
        double postIncision = postTransfers.stream().filter(t -> t.kind() == TransferKind.BEDROCK_DETACHMENT)
                .mapToDouble(Transfer::solidCubicMetres).sum();
        check(postIncision > 0 && postExport > 0, "enabled post-failure streams incise bedrock and export finite sediment");
        System.out.println("V5_S1_POST_FAILURE_REWORKING_OK checks=" + checks + " model=" + history.context().parentId()
                + " fingerprint=" + candidate.fingerprint() + " nodes=" + history.nodes().size()
                + " integerSolidChangedColumns=" + changedColumns + " postTransfers=" + postTransfers.size()
                + " streamLowerColumns=" + streamLowerColumns + " streamHigherColumns=" + streamHigherColumns
                + " streamRockLowerColumns=" + streamRockLowerColumns
                + " postEntrainment_m3=" + postEntrainment + " postTransport_m3=" + postTransport
                + " postIncision_m3=" + postIncision + " postExport_m3=" + postExport
                + " cut_m3=" + candidate.detachedBedrockCubicMetres()
                + " sediment_m3=" + candidate.depositedSedimentCubicMetres()
                + " export_m3=" + candidate.exportedSedimentCubicMetres()
                + " solidResidual_m3=" + history.solidBalance().residualCubicMetres()
                + " waterResidual_m3=" + history.waterBalance().residualCubicMetres()
                + " native_world=false calibrated=false");
    }

    private static Plan explicitOldPlan(double warmYears, Limits limits) {
        return new Plan(List.of(new Epoch("warm-rainfall-interval", warmYears, 1,
                        Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION,
                                SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION,
                                SparseLandscapeEvolution.Process.REGOLITH_PRODUCTION)),
                new Epoch("terminal-dry-debris-adjustment", 1, 0,
                        Set.of(SparseLandscapeEvolution.Process.TALUS_RELAXATION,
                                SparseLandscapeEvolution.Process.BEDROCK_SLOPE_FAILURE))), limits);
    }

    private static V5S1Scene scene(V5S1SceneRequest request, Mesh mesh, Plan plan, Result history) {
        var columns = new ArrayList<V5S1Scene.Column>();
        for (int z = 0; z < request.depth(); z++) for (int x = 0; x < request.width(); x++)
            columns.add(column(x, z, history.node(V5S1SceneGenerator.nodeId(x, z)), history));
        for (int z = 0; z < request.depth() - 1; z++) for (int x = 0; x < request.width() - 1; x++)
            columns.add(column(x, z, history.node(V5S1SceneGenerator.centreId(x, z)), history));
        return new V5S1Scene(request, columns, history,
                SparseHistoryReconstruction.freeze(mesh, plan, history, V5S1SceneGenerator.triangles(request)));
    }

    private static V5S1Scene.Column column(int x, int z, NodeState node, Result history) {
        var initial = history.initialNodes().stream().filter(n -> n.id().equals(node.id())).findFirst().orElseThrow();
        return new V5S1Scene.Column(x, z, initial.bedrockYMetres(), node.bedrockYMetres(),
                node.sedimentBulkThicknessMetres());
    }

    private static void check(boolean value, String label) {
        checks++;
        if (!value) throw new AssertionError(label);
    }
}
