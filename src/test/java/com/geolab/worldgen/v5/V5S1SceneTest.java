package com.geolab.worldgen.v5;

import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.natural.SparseDryBedrockSlopeFailure;
import com.geolab.worldgen.natural.SparseFinalHydrology;
import com.geolab.worldgen.natural.SparseFinalWaterVoxelPlan;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;

/** Scientific and projection evidence, not a live Minecraft acceptance test. */
public final class V5S1SceneTest {
    private static int checks;
    public static void main(String[] args) throws Exception {
        long start = System.nanoTime();
        var request = V5S1SceneRequest.defaultScene(73);
        var mesh = V5S1SceneGenerator.initialMesh(request);
        int cells = (request.width() - 1) * (request.depth() - 1);
        check(mesh.nodes().size() == request.width() * request.depth() + cells
                        && mesh.edges().size() == 4 * cells,
                "square-centre fans connect all control volumes with positive interior FE conductances");
        check(mesh.routingOnlyEdges().size() == 2 * cells + request.width() - 1 + request.depth() - 1,
                "zero-cotangent square sides retain complete primal flow routing");
        check(V5S1SceneGenerator.triangles(request).size() == 4 * cells,
                "v2 publication topology has four oriented triangles per square");
        check(mesh.nodes().stream().filter(n -> n.id().endsWith(":centre")).count() == cells,
                "v2 mesh includes one physical centre node per square");
        double relief = 140 + 40 * unit(request.seed());
        double midX = (request.width() - 1) * .45;
        double centreZ = request.outletZ();
        double initialShoulder = V5S1SceneGenerator.inheritedRidgeNetworkElevation(request, midX,
                centreZ - request.outletZ() * .48, relief);
        double initialTrunk = V5S1SceneGenerator.inheritedRidgeNetworkElevation(request, midX, centreZ, relief);
        check(initialShoulder > initialTrunk + 20,
                "inherited ridge shoulder bounds a lower common trunk without painting the evolved surface");
        var initialById = new java.util.HashMap<String, com.geolab.worldgen.natural.SparseLandscapeEvolution.Node>();
        for (var node : mesh.nodes()) initialById.put(node.id(), node);
        double steepestInitialEdge = 0;
        for (var edge : mesh.edges()) {
            var a = initialById.get(edge.a());
            var b = initialById.get(edge.b());
            steepestInitialEdge = Math.max(steepestInitialEdge,
                    Math.abs(a.bedrockYMetres() - b.bedrockYMetres()) / edge.distanceMetres());
        }
        check(steepestInitialEdge < 2.0, "inherited terrain excludes near-vertical adjacent faces (max slope="
                + steepestInitialEdge + ")");
        var weakBand = V5S1InheritedWeakBand.create(request);
        var noBandMesh = V5S1SceneGenerator.initialMesh(request, null);
        check(mesh.nodes().size() == noBandMesh.nodes().size()
                        && mesh.edges().equals(noBandMesh.edges())
                        && mesh.routingOnlyEdges().equals(noBandMesh.routingOnlyEdges()),
                "weak-band control retains identical physical nodes and routing topology");
        int strengthenedErodibilityNodes = 0;
        for (int i = 0; i < mesh.nodes().size(); i++) {
            var withBand = mesh.nodes().get(i);
            var withoutBand = noBandMesh.nodes().get(i);
            check(withBand.id().equals(withoutBand.id())
                            && withBand.bedrockYMetres() == withoutBand.bedrockYMetres()
                            && withBand.areaSquareMetres() == withoutBand.areaSquareMetres(),
                    "weak band changes no inherited elevation, identity, or control volume");
            double expectedMultiplier = weakBand.streamMultiplierAt(withBand.xMetres(), withBand.zMetres());
            check(withBand.parameters().streamErodibility()
                            == withoutBand.parameters().streamErodibility() * expectedMultiplier,
                    "weak-band multiplier affects only the declared stream-erodibility coefficient");
            if (expectedMultiplier > 1) strengthenedErodibilityNodes++;
        }
        check(strengthenedErodibilityNodes > 0 && strengthenedErodibilityNodes < mesh.nodes().size(),
                "finite weak-band footprint intersects only part of the production mesh");
        var materialFailure = V5S1SceneGenerator.dryFailure(request, mesh);
        var graniteStrength = V5S1Lithology.RESISTANT_GRANITE.dryFailureStrength();
        var sandstoneStrength = V5S1Lithology.WEAKER_SANDSTONE.dryFailureStrength();
        check(graniteStrength.cohesionPa() > sandstoneStrength.cohesionPa()
                        && graniteStrength.densityKgPerM3() == sandstoneStrength.densityKgPerM3()
                        && graniteStrength.frictionAngleRadians() == sandstoneStrength.frictionAngleRadians(),
                "uncalibrated granite/sandstone dry-strength contrast changes cohesion only");
        check(materialFailure.strengthsByNodeId().size() == mesh.nodes().size()
                        && mesh.nodes().stream().allMatch(n -> {
                            var actual = materialFailure.strengthsByNodeId().get(n.id());
                            var host = V5S1Lithology.at(request.seed(), n.xMetres(), n.zMetres()).dryFailureStrength();
                            return actual.cohesionPa() == host.cohesionPa()
                                    * weakBand.cohesionMultiplierAt(n.xMetres(), n.zMetres())
                                    && actual.densityKgPerM3() == host.densityKgPerM3()
                                    && actual.frictionAngleRadians() == host.frictionAngleRadians();
                        }),
                "dry failure binds inherited lithology and compact weak-band cohesion at every node");
        check(materialFailure.releasePolicy() == SparseDryBedrockSlopeFailure.ReleasePolicy.ALL_ELIGIBLE_SOURCES
                        && materialFailure.parameters().maximumEventsPerSweep() == 256,
                "dry failure exhaustively considers eligible sources under an explicit resource bound");
        var changedStrengths = new java.util.TreeMap<>(materialFailure.strengthsByNodeId());
        var graniteNode = mesh.nodes().stream().filter(n -> changedStrengths.get(n.id()).equals(graniteStrength))
                .findFirst().orElseThrow();
        changedStrengths.put(graniteNode.id(), sandstoneStrength);
        var changedFailure = new SparseDryBedrockSlopeFailure(mesh, materialFailure.parameters(), changedStrengths,
                materialFailure.releasePolicy(), materialFailure.parameterEvidence());
        check(!changedFailure.fingerprint().equals(materialFailure.fingerprint()),
                "dry constitutive identity binds each node strength rather than only the band label");
        check(mesh.edges().stream().allMatch(e -> Math.abs(e.distanceMetres() - 16 / Math.sqrt(2)) < 1e-10
                        && e.faceWidthMetres() == e.distanceMetres()),
                "square-centre cotangent conductances equal one, not barycentric face lengths");
        var southwestFootprint = V5S1FinalWater.footprintWeights(0, 0, 16);
        var northeastFootprint = V5S1FinalWater.footprintWeights(15, 15, 16);
        check(Math.abs(southwestFootprint.sum() - 1) < 1e-12
                        && southwestFootprint.southWest() > southwestFootprint.northEast()
                        && southwestFootprint.centre() > 0,
                "localized unit footprint integrates its actual piecewise-linear dual shares");
        check(Math.abs(southwestFootprint.centre() - northeastFootprint.centre()) < 1e-12
                        && Math.abs(southwestFootprint.southWest() - northeastFootprint.northEast()) < 1e-12
                        && Math.abs(southwestFootprint.southEast() - northeastFootprint.northWest()) < 1e-12,
                "opposite unit footprints preserve square rotation symmetry");
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            var weights = V5S1FinalWater.footprintWeights(x, z, 16);
            check(Math.abs(weights.sum() - 1) < 1e-10
                            && weights.centre() >= -1e-12 && weights.southWest() >= -1e-12
                            && weights.southEast() >= -1e-12 && weights.northEast() >= -1e-12
                            && weights.northWest() >= -1e-12,
                    "all unit snow footprints conserve nonnegative PL basis weight at " + x + "," + z);
        }
        var first = V5S1SceneGenerator.generate(request);
        var second = V5S1SceneGenerator.generate(request);
        check(first.fingerprint().equals(second.fingerprint()), "repeatable frozen history");
        var noRainRequest = new V5S1SceneRequest(request.seed(), request.width(), request.depth(),
                request.cellSizeMetres(), request.baseElevationMetres(), 0, request.durationYears(),
                request.outletX(), request.outletZ());
        var noRain = V5S1SceneGenerator.generate(noRainRequest);
        boolean sameInitialCorners = true;
        for (int z = 0; z < request.depth(); z++) for (int x = 0; x < request.width(); x++)
            sameInitialCorners &= first.column(x, z).initialElevationMetres()
                    == noRain.column(x, z).initialElevationMetres();
        for (int z = 0; z < request.depth() - 1; z++) for (int x = 0; x < request.width() - 1; x++)
            sameInitialCorners &= first.centreColumn(x, z).initialElevationMetres()
                    == noRain.centreColumn(x, z).initialElevationMetres();
        check(sameInitialCorners,
                "rainfall counterfactual retains the exact inherited ridge-network initial surface");
        var wetWarm = first.history().history().getFirst().after().stream()
                .collect(java.util.stream.Collectors.toMap(
                        com.geolab.worldgen.natural.SparseLandscapeEvolution.NodeState::id,
                        java.util.function.Function.identity()));
        var dryWarm = noRain.history().history().getFirst().after().stream()
                .collect(java.util.stream.Collectors.toMap(
                        com.geolab.worldgen.natural.SparseLandscapeEvolution.NodeState::id,
                        java.util.function.Function.identity()));
        long rainDrivenWarmRockNodes = wetWarm.entrySet().stream().filter(entry ->
                Math.abs(entry.getValue().bedrockYMetres() - dryWarm.get(entry.getKey()).bedrockYMetres()) > 1e-9).count();
        int rainDrivenIntegerColumns = 0;
        var rainNative = V5S1BlockMapper.map(first);
        var dryNative = V5S1BlockMapper.map(noRain);
        for (int i = 0; i < rainNative.size(); i++) {
            if (rainNative.get(i).surfaceY() != dryNative.get(i).surfaceY()
                    || rainNative.get(i).bedrockTopY() != dryNative.get(i).bedrockTopY())
                rainDrivenIntegerColumns++;
        }
        check(first.detachedBedrockCubicMetres() > 0 && rainDrivenWarmRockNodes > 0 && rainDrivenIntegerColumns > 0,
                "executed rainfall history changes full one-metre native columns against same-initial-state dry control");
        var profileTrunk = first.column(request.width() / 2, request.outletZ()).surfaceElevationMetres();
        var northDivide = first.column(request.width() / 2,
                (int) Math.round(request.outletZ() * (1 - .48))).surfaceElevationMetres();
        var southDivide = first.column(request.width() / 2,
                (int) Math.round(request.outletZ() * (1 + .48))).surfaceElevationMetres();
        check(northDivide > profileTrunk + 10 && southDivide > profileTrunk + 10,
                "executed warm history retains two higher inherited divides around the lower trunk");
        System.out.println("V5_S1_RIDGE_NETWORK_CONTRAST_OK warm_rock_nodes=" + rainDrivenWarmRockNodes
                + " native_integer_columns=" + rainDrivenIntegerColumns + " profile_trunk_m=" + profileTrunk
                + " north_divide_m=" + northDivide + " south_divide_m=" + southDivide
                + " calibrated=false actual_terrain=" + (rainDrivenIntegerColumns > 0));
        var coupledPlan = V5S1SceneGenerator.plan(request);
        check(coupledPlan.epochs().size() == 4 && first.history().history().size() == 4
                        && first.history().history().stream().allMatch(e -> e.complete()),
                "production completes warm, failure, post-failure reworking, and final settlement epochs");
        var noBandHistory = com.geolab.worldgen.natural.SparseLandscapeEvolution.evolveWithRegolithTalusAndDryFailure(
                noBandMesh, coupledPlan, V5S1SceneGenerator.regolith(request, noBandMesh),
                V5S1SceneGenerator.talus(noBandMesh), V5S1SceneGenerator.dryFailure(request, noBandMesh));
        noBandHistory.requireComplete();
        var warmAfter = first.history().history().getFirst().after();
        var noBandWarmAfter = noBandHistory.history().getFirst().after();
        int weakBandWarmRockChanges = 0;
        double weakBandWarmRockChangeVolume = 0;
        for (var node : mesh.nodes()) {
            double change = warmAfter.stream().filter(s -> s.id().equals(node.id())).findFirst().orElseThrow().bedrockYMetres()
                    - noBandWarmAfter.stream().filter(s -> s.id().equals(node.id())).findFirst().orElseThrow().bedrockYMetres();
            if (change != 0) weakBandWarmRockChanges++;
            weakBandWarmRockChangeVolume += Math.abs(change) * node.areaSquareMetres();
        }
        check(weakBandWarmRockChanges > 0 && weakBandWarmRockChangeVolume > 0,
                "band-only warm stream-erodibility contrast changes computed bedrock, not a painted groove");
        double solidTolerance = Math.max(1e-6, first.history().solidBalance().detachedBedrockCubicMetres() * 1e-8);
        double noBandSolidTolerance = Math.max(1e-6,
                noBandHistory.solidBalance().detachedBedrockCubicMetres() * 1e-8);
        check(Math.abs(first.history().solidBalance().residualCubicMetres()) <= solidTolerance
                        && Math.abs(noBandHistory.solidBalance().residualCubicMetres()) <= noBandSolidTolerance,
                "weak-band and no-band histories independently conserve solid material (residual="
                        + first.history().solidBalance().residualCubicMetres() + "/"
                        + noBandHistory.solidBalance().residualCubicMetres() + " m3)");
        check(!first.history().fingerprint().equals(noBandHistory.fingerprint()),
                "weak-band constitutive change is frozen into the executed history identity");
        var noBandReconstruction = com.geolab.worldgen.natural.SparseHistoryReconstruction.freeze(noBandMesh,
                coupledPlan, noBandHistory, V5S1SceneGenerator.triangles(request));
        var noBandSnow = V5S1SnowSnapshot.compile(request, noBandHistory.fingerprint(),
                noBandReconstruction.finalField(), V5S1SnowSnapshot.Forcing.development(request),
                V5S1SnowSnapshot.Limits.development());
        var noBandScene = new V5S1Scene(request, java.util.List.of(), noBandHistory, noBandReconstruction, noBandSnow);
        var bandBlocks = V5S1BlockMapper.map(first);
        var noBandBlocks = V5S1BlockMapper.map(noBandScene);
        long weakBandNativeTerrainColumnChanges = 0;
        long weakBandNativeSnowColumnChanges = 0;
        for (int i = 0; i < bandBlocks.size(); i++) {
            var withBand = bandBlocks.get(i);
            var withoutBand = noBandBlocks.get(i);
            if (withBand.surfaceY() != withoutBand.surfaceY()
                    || withBand.bedrockTopY() != withoutBand.bedrockTopY()) weakBandNativeTerrainColumnChanges++;
            if (withBand.snowLayers() != withoutBand.snowLayers()) weakBandNativeSnowColumnChanges++;
        }
        check(weakBandNativeTerrainColumnChanges > 0,
                "weak-band erosion changes actual one-metre terrain columns against no-band control");
        int localCenterX = (int) Math.floor(weakBand.support().centerXMetres());
        int localCenterZ = (int) Math.floor(weakBand.support().centerZMetres());
        var centerColumn = V5S1BlockMapper.column(first, localCenterX, localCenterZ);
        double controlX = weakBand.support().centerXMetres() - weakBand.support().axisZ()
                * (weakBand.support().radiusMetres() + 8);
        double controlZ = weakBand.support().centerZMetres() + weakBand.support().axisX()
                * (weakBand.support().radiusMetres() + 8);
        var controlColumn = V5S1BlockMapper.column(first, (int) Math.floor(controlX), (int) Math.floor(controlZ));
        int offsetX = V5S1BlockMapper.extentBlocks(request.width(), request.cellSizeMetres()) / 2;
        int offsetZ = V5S1BlockMapper.extentBlocks(request.depth(), request.cellSizeMetres()) / 2;
        System.out.println("V5_S1_WEAK_BAND_CONTRAST_OK support_nodes=" + strengthenedErodibilityNodes
                + " warm_bedrock_nodes=" + weakBandWarmRockChanges + " warm_absolute_rock_change_m3="
                + weakBandWarmRockChangeVolume + " native_terrain_columns=" + weakBandNativeTerrainColumnChanges
                + " native_snow_columns=" + weakBandNativeSnowColumnChanges
                + " solid_residual_m3=" + first.history().solidBalance().residualCubicMetres() + "/"
                + noBandHistory.solidBalance().residualCubicMetres() + " support_center_m="
                + weakBand.support().centerXMetres() + "," + weakBand.support().centerZMetres()
                + " center_tp=/tp @s " + (localCenterX - offsetX) + " " + (centerColumn.highestOccupiedY() + 8)
                + " " + (localCenterZ - offsetZ) + " outside_tp=/tp @s "
                + ((int) Math.floor(controlX) - offsetX) + " " + (controlColumn.highestOccupiedY() + 8)
                + " " + ((int) Math.floor(controlZ) - offsetZ) + " calibrated=false");
        var rainOnlyPlan = new com.geolab.worldgen.natural.SparseLandscapeEvolution.Plan(
                java.util.List.of(coupledPlan.epochs().getFirst()), coupledPlan.limits());
        var rainOnly = com.geolab.worldgen.natural.SparseLandscapeEvolution.evolveWithRegolith(mesh,
                rainOnlyPlan, V5S1SceneGenerator.regolith(request, mesh));
        rainOnly.requireComplete();
        var gravityHistory = first.history().history().stream()
                .filter(e -> e.epochId().equals("terminal-dry-debris-adjustment")).findFirst().orElseThrow();
        var terminalTransfers = first.history().transfers().stream().filter(t -> t.epochId()
                .equals("terminal-dry-debris-adjustment")).toList();
        var gravityMoves = terminalTransfers.stream().filter(t -> t.kind()
                == com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind.TALUS).toList();
        var failureMoves = terminalTransfers.stream().filter(t -> t.kind()
                == com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind.BEDROCK_SLOPE_FAILURE).toList();
        var highStrengths = new java.util.TreeMap<String, SparseDryBedrockSlopeFailure.Strength>();
        materialFailure.strengthsByNodeId().forEach((id, strength) -> highStrengths.put(id,
                new SparseDryBedrockSlopeFailure.Strength(1_000_000_000, strength.densityKgPerM3(),
                        strength.frictionAngleRadians())));
        var highFailure = new SparseDryBedrockSlopeFailure(mesh, materialFailure.parameters(), highStrengths,
                materialFailure.releasePolicy(), materialFailure.parameterEvidence());
        var highStrengthHistory = com.geolab.worldgen.natural.SparseLandscapeEvolution.evolveWithRegolithTalusAndDryFailure(
                mesh, coupledPlan, V5S1SceneGenerator.regolith(request, mesh), V5S1SceneGenerator.talus(mesh), highFailure);
        highStrengthHistory.requireComplete();
        check(highStrengthHistory.history().stream()
                        .filter(e -> e.epochId().equals("terminal-dry-debris-adjustment"))
                        .findFirst().orElseThrow().before().equals(rainOnly.nodes())
                        && highStrengthHistory.transfers().stream().noneMatch(t -> t.kind()
                                == com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind.BEDROCK_SLOPE_FAILURE),
                "cohesion-only high-strength control shares the executed rain prefix and suppresses dry rock failure");
        var coverMoves = terminalTransfers.stream().filter(t -> t.kind()
                == com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind.HILLSLOPE).toList();
        check(gravityHistory.before().equals(rainOnly.nodes()) && !gravityMoves.isEmpty() && !failureMoves.isEmpty(),
                "dry gravity stage starts from the identical executed rain prefix with TALUS and bedrock-failure events");
        check(terminalTransfers.stream().allMatch(t -> t.epochId().equals("terminal-dry-debris-adjustment")),
                "gravity transfer evidence is scoped to the terminal dry epoch");
        var sedimentNet = new java.util.HashMap<String, Double>();
        var failureCut = new java.util.HashMap<String, Double>();
        for (var t : gravityMoves) {
            sedimentNet.merge(t.fromId(), -t.solidCubicMetres(), Double::sum);
            sedimentNet.merge(t.toId(), t.solidCubicMetres(), Double::sum);
        }
        for (var t : coverMoves) {
            sedimentNet.merge(t.fromId(), -t.solidCubicMetres(), Double::sum);
            sedimentNet.merge(t.toId(), t.solidCubicMetres(), Double::sum);
        }
        for (var t : failureMoves) {
            failureCut.merge(t.fromId(), t.solidCubicMetres(), Double::sum);
            sedimentNet.merge(t.toId(), t.solidCubicMetres(), Double::sum);
        }
        for (var n : gravityHistory.after()) {
            var prior = rainOnly.node(n.id());
            double observedCut = (prior.bedrockYMetres() - n.bedrockYMetres()) * n.areaSquareMetres();
            check(Math.abs(observedCut - failureCut.getOrDefault(n.id(), 0.0)) < 1e-7
                            && Math.abs(n.sedimentSolidCubicMetres() - prior.sedimentSolidCubicMetres()
                                    - sedimentNet.getOrDefault(n.id(), 0.0)) < 1e-7,
                    "bedrock cut and sediment inventory close independently against dry failure event paths");
        }
        long changedVoxelNodes = gravityHistory.after().stream().filter(n -> Math.floor(n.surfaceYMetres())
                != Math.floor(rainOnly.node(n.id()).surfaceYMetres())).count();
        check(changedVoxelNodes > 0, "gravity changes one-metre solid elevations, not just history metadata");
        System.out.println("V5_S1_DRY_GRAVITY_OK talus_moves=" + gravityMoves.size()
                + " failure_moves=" + failureMoves.size() + " cover_moves=" + coverMoves.size() + " solid_m3="
                + gravityMoves.stream().mapToDouble(t -> t.solidCubicMetres()).sum()
                + " changed_voxel_nodes=" + changedVoxelNodes + " calibrated=false");
        var hillslopeTransfers = first.history().transfers().stream().filter(t -> t.kind()
                == com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind.HILLSLOPE).toList();
        var diffusionTransfers = hillslopeTransfers.stream().filter(t -> t.epochId()
                .equals("warm-rainfall-interval")).toList();
        var reworkingDiffusionTransfers = hillslopeTransfers.stream().filter(t -> t.epochId()
                .equals("post-failure-warm-reworking")).toList();
        check(!diffusionTransfers.isEmpty() && first.history().solidBalance().hillslopeTransferredCubicMetres() > 0,
                "actual rock-funded sediment moves on the coupled hillslope operator");
        check(Math.abs(hillslopeTransfers.stream().mapToDouble(t -> t.solidCubicMetres()).sum()
                        - first.history().solidBalance().hillslopeTransferredCubicMetres()) < 1e-7,
                "observed diffusion and stripped-cover transfers close the hillslope transport ledger");
        check(Math.abs(diffusionTransfers.stream().mapToDouble(t -> t.solidCubicMetres()).sum()
                        + reworkingDiffusionTransfers.stream().mapToDouble(t -> t.solidCubicMetres()).sum()
                        + coverMoves.stream().mapToDouble(t -> t.solidCubicMetres()).sum()
                        - first.history().solidBalance().hillslopeTransferredCubicMetres()) < 1e-7,
                "warm and post-failure diffusion plus dry failure cover paths partition hillslope transport");
        var noDiffusionPlan = new com.geolab.worldgen.natural.SparseLandscapeEvolution.Plan(
                coupledPlan.epochs().stream().map(e -> {
                    var processes = new java.util.HashSet<>(e.processes());
                    processes.remove(com.geolab.worldgen.natural.SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION);
                    return new com.geolab.worldgen.natural.SparseLandscapeEvolution.Epoch(
                            e.id(), e.durationYears(), e.rainfallMultiplier(), processes);
                }).toList(), coupledPlan.limits());
        var noDiffusion = com.geolab.worldgen.natural.SparseLandscapeEvolution.evolveWithRegolithTalusAndDryFailure(mesh,
                noDiffusionPlan, V5S1SceneGenerator.regolith(request, mesh), V5S1SceneGenerator.talus(mesh),
                V5S1SceneGenerator.dryFailure(request, mesh));
        noDiffusion.requireComplete();
        var noDiffusionHillslope = noDiffusion.transfers().stream().filter(t -> t.kind()
                == com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind.HILLSLOPE).toList();
        check(noDiffusionHillslope.stream().noneMatch(t -> t.epochId().equals("warm-rainfall-interval")
                        || t.epochId().equals("post-failure-warm-reworking")),
                "disabled hillslope diffusion emits no transfers in either wet epoch");
        var noDiffusionCover = noDiffusionHillslope.stream().filter(t -> t.epochId()
                .equals("terminal-dry-debris-adjustment")).toList();
        check(noDiffusionHillslope.equals(noDiffusionCover)
                        && noDiffusionCover.stream().allMatch(cover -> noDiffusion.transfers().stream().anyMatch(
                                failure -> failure.kind()
                                        == com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind.BEDROCK_SLOPE_FAILURE
                                        && failure.epochId().equals(cover.epochId()) && failure.step() == cover.step()
                                        && failure.fromId().equals(cover.fromId()) && failure.toId().equals(cover.toId()))),
                "retained terminal hillslope transfers are cover paths paired with actual bedrock-failure events");
        check(Math.abs(noDiffusionCover.stream().mapToDouble(t -> t.solidCubicMetres()).sum()
                        - noDiffusion.solidBalance().hillslopeTransferredCubicMetres()) < 1e-7,
                "no-diffusion aggregate hillslope ledger closes against terminal stripped cover only");
        check(first.history().nodes().stream().anyMatch(n -> Math.abs(n.sedimentBulkThicknessMetres()
                        - noDiffusion.node(n.id()).sedimentBulkThicknessMetres()) > 1e-8),
                "coupled sediment transport changes the actual modern field, not only process labels");
        long graniteColumns = V5S1BlockMapper.map(first).stream()
                .filter(c -> c.lithology() == V5S1Lithology.RESISTANT_GRANITE).count();
        long sandstoneColumns = V5S1BlockMapper.map(first).stream()
                .filter(c -> c.lithology() == V5S1Lithology.WEAKER_SANDSTONE).count();
        check(graniteColumns > 0 && sandstoneColumns > 0,
                "default finite support contains both inherited lithologies");
        for (var node : V5S1SceneGenerator.initialMesh(request).nodes())
            check(node.parameters().streamErodibility() == V5S1Lithology.at(request.seed(),
                    node.xMetres(), node.zMetres()).streamErodibility()
                    * weakBand.streamMultiplierAt(node.xMetres(), node.zMetres()),
                    "executed initial node erosion follows its inherited lithology and finite weak-band scenario");
        int halfExtent = V5S1BlockMapper.extentBlocks(request.width(), request.cellSizeMetres()) / 2;
        var defaultWest = V5S1BlockMapper.worldColumn(first, -halfExtent, 0).orElseThrow();
        var defaultEast = V5S1BlockMapper.worldColumn(first, halfExtent, 0).orElseThrow();
        check(defaultWest.x() == 0 && defaultEast.x() == 2 * halfExtent
                        && V5S1BlockMapper.worldColumn(first, -halfExtent - 1, 0).isEmpty()
                        && V5S1BlockMapper.worldColumn(first, halfExtent + 1, 0).isEmpty(),
                "default world projection retains its exact centred finite support");
        var alternateRequest = new V5S1SceneRequest(75, 9, 11, 8.0, 1000.0, .8, 1000.0, 8, 5);
        var projectedScene = V5S1SceneGenerator.generate(alternateRequest);
        var alternateWest = V5S1BlockMapper.worldColumn(projectedScene, -32, 0).orElseThrow();
        var alternateEast = V5S1BlockMapper.worldColumn(projectedScene, 32, 0).orElseThrow();
        var alternateSouth = V5S1BlockMapper.worldColumn(projectedScene, 0, 40).orElseThrow();
        check(alternateWest.x() == 0 && alternateEast.x() == 64 && alternateSouth.z() == 80
                        && V5S1BlockMapper.worldColumn(projectedScene, 33, 0).isEmpty()
                        && V5S1BlockMapper.worldColumn(projectedScene, 0, 41).isEmpty(),
                "non-default world projection follows request-derived extents without extrapolation");
        var dryWater = V5S1FinalWater.solve(first);
        check(dryWater.status() == com.geolab.worldgen.natural.SparseFinalHydrology.Status.COMPLETE,
                "finite modern-water boundary closes the dry default without replaying rainfall");
        check(dryWater.lakes().isEmpty() && dryWater.exports().isEmpty()
                        && dryWater.ledger().retainedFiniteVolumeInputCubicMetres() == 0
                        && dryWater.ledger().newReceiptInputCubicMetres() == 0,
                "dry S1 has no fabricated lake, outlet volume, or modern-water stock");
        var defaultSnowForcing = V5S1SnowSnapshot.Forcing.development(request);
        var thawForcing = new V5S1SnowSnapshot.Forcing(defaultSnowForcing.precipitationWaterEquivalentMetres(),
                -4, 1, defaultSnowForcing.referenceElevationMetres(), defaultSnowForcing.lapseKelvinPerMetre(),
                .1, .003, defaultSnowForcing.snowDensityKilogramsPerCubicMetre(),
                defaultSnowForcing.windAzimuthRadians(), defaultSnowForcing.mobileFraction(), defaultSnowForcing.fetchMetres());
        var thawSnow = V5S1SnowSnapshot.compile(request, first.history().fingerprint(),
                first.reconstruction().finalField(), thawForcing, V5S1SnowSnapshot.Limits.development());
        var thawScene = new V5S1Scene(request, first.columns(), first.history(), first.reconstruction(), thawSnow);
        var thawWater = V5S1FinalWater.solve(thawScene);
        double snowLiquidInput = thawSnow.ledger().rainWaterEquivalentCubicMetres()
                + thawSnow.ledger().meltWaterEquivalentCubicMetres();
        check(snowLiquidInput > 0 && thawWater.status() == SparseFinalHydrology.Status.COMPLETE
                        && Math.abs(thawWater.ledger().newReceiptInputCubicMetres() - snowLiquidInput) < 1e-8
                        && Math.abs(thawWater.ledger().finalExportCubicMetres() - snowLiquidInput) < 1e-8
                        && thawWater.ledger().continuousTriangleStorageCubicMetres() == 0
                        && thawWater.lakes().isEmpty(),
                "finite snow-event liquid drains through the physically crossed east outlet edges (input="
                        + snowLiquidInput + ", status=" + thawWater.status() + ", reason=" + thawWater.reason()
                        + ", detail=" + thawWater.detail() + ")");
        var thawPlan = SparseFinalWaterVoxelPlan.compile(thawWater, new StagedMetrePatch.Bounds(0, 0, 256, 256),
                new SparseFinalWaterVoxelPlan.Limits(100_000, 2_000_000, 12_000_000)).requireComplete();
        check(thawPlan.accounting().observedContinuousWaterCubicMetres() == 0
                        && thawPlan.accounting().fullUnitVoxelCubes() == 0,
                "fully exported snow-event liquid cannot fabricate standing-water voxels");
        check(V5S1FinalWater.snowRunoffReceipts(thawScene).size() <= mesh.nodes().size(),
                "unit snow footprints aggregate into physical solver dual controls before hydrology");
        check(V5S1FinalWater.snowRunoffReceipts(thawScene).stream()
                        .allMatch(r -> r.sourceExecutionFingerprint().equals(thawSnow.fingerprint())
                                && r.parentFingerprint().equals(thawScene.fingerprint())),
                "each liquid receipt is bound to its exact snow event and scene");
        var supports = V5S1FinalWater.boundarySupports(first, mesh);
        long outletCount = supports.stream().filter(s -> s.kind()
                        == com.geolab.worldgen.natural.SparseFinalHydrology.BoundaryKind.SUPPORTED_OUTLET).count();
        check(supports.size() == 64 && outletCount == 2,
                "every final exterior triangle edge has evidence and both physical east outlet crossings (edges="
                        + supports.size() + ", outlets=" + outletCount + ")");
        var expectedOutletEdges = java.util.Set.of(
                java.util.Set.of(V5S1SceneGenerator.nodeId(request.outletX(), request.outletZ() - 1),
                        V5S1SceneGenerator.nodeId(request.outletX(), request.outletZ())),
                java.util.Set.of(V5S1SceneGenerator.nodeId(request.outletX(), request.outletZ()),
                        V5S1SceneGenerator.nodeId(request.outletX(), request.outletZ() + 1)));
        var actualOutletEdges = supports.stream()
                .filter(s -> s.kind() == SparseFinalHydrology.BoundaryKind.SUPPORTED_OUTLET)
                .map(s -> java.util.Set.of(s.a(), s.b())).collect(java.util.stream.Collectors.toSet());
        check(actualOutletEdges.equals(expectedOutletEdges)
                        && supports.stream().filter(s -> s.kind() == SparseFinalHydrology.BoundaryKind.SUPPORTED_OUTLET)
                        .allMatch(s -> s.portId().equals("outlet")),
                "the single supported east port witnesses both incident physical boundary edges only");
        var finalField = first.reconstruction().finalField();
        var nodeById = new java.util.HashMap<String, com.geolab.worldgen.natural.SparseLandscapeEvolution.Node>();
        for (var node : mesh.nodes()) nodeById.put(node.id(), node);
        check(supports.stream().filter(s -> s.kind() == SparseFinalHydrology.BoundaryKind.CONTAINED_THROUGH_HEAD)
                        .allMatch(s -> {
                            var a = nodeById.get(s.a()); var b = nodeById.get(s.b());
                            double aY = finalField.sample(a.xMetres(), a.zMetres()).surfaceYMetres();
                            double bY = finalField.sample(b.xMetres(), b.zMetres()).surfaceYMetres();
                            return Math.abs(s.containedThroughHeadMetres() - Math.min(aY, bY)) < 1e-9;
                        }),
                "non-outlet boundaries are supported only through the lowest endpoint of their final PL edge");
        var closedTerrainBoundary = supports.stream().map(s -> {
            var a = nodeById.get(s.a()); var b = nodeById.get(s.b());
            double aY = finalField.sample(a.xMetres(), a.zMetres()).surfaceYMetres();
            double bY = finalField.sample(b.xMetres(), b.zMetres()).surfaceYMetres();
            return new SparseFinalHydrology.BoundarySupport(s.a(), s.b(), s.parentFingerprint(),
                    s.finalGeometryFingerprint(), SparseFinalHydrology.BoundaryKind.CONTAINED_THROUGH_HEAD,
                    Math.min(aY, bY), "", "test: finite final-terrain edge containment");
        }).toList();
        var boundaryNode = mesh.nodes().stream().filter(n -> closedTerrainBoundary.stream()
                        .anyMatch(s -> s.a().equals(n.id()) || s.b().equals(n.id())))
                .min(java.util.Comparator.comparingDouble(n -> finalField.sample(n.xMetres(), n.zMetres()).surfaceYMetres()))
                .orElseThrow();
        var boundaryFlood = new SparseFinalHydrology.WaterReceipt("boundary-flood", "modern/boundary-flood",
                first.fingerprint(), finalField.fingerprint(), "finite-boundary-regression", boundaryNode.id(),
                1_000_000_000, 1_000_000_000, "bounded regression stock to exceed the evidenced terrain rim");
        var beyondTerrainBoundary = SparseFinalHydrology.solveBound(first.fingerprint(), mesh,
                V5S1SceneGenerator.plan(request), first.history(), first.reconstruction(), java.util.List.of(boundaryFlood),
                closedTerrainBoundary, SparseFinalHydrology.Limits.conservative());
        check(beyondTerrainBoundary.status() == SparseFinalHydrology.Status.UNKNOWN
                        && beyondTerrainBoundary.reason() == SparseFinalHydrology.UnknownReason.BOUNDARY_UNKNOWN,
                "finite water cannot be retained above a non-outlet edge without external hydraulic support (status="
                        + beyondTerrainBoundary.status() + ", reason=" + beyondTerrainBoundary.reason() + ")");
        // Solid G2 exposes the 257x257 node columns; water footprints are
        // unit cells [x,x+1] and therefore stop at the finite-domain edge.
        int maxExtent = V5S1BlockMapper.extentBlocks(request.width(), request.cellSizeMetres());
        var fullBounds = new StagedMetrePatch.Bounds(0, 0, maxExtent, maxExtent);
        var voxelLimits = new SparseFinalWaterVoxelPlan.Limits(100_000, 2_000_000, 12_000_000);
        var dryPlan = V5S1FinalWater.compile(first, java.util.List.of(), fullBounds, voxelLimits).requireComplete();
        check(dryPlan.columns().size() == maxExtent * maxExtent && dryPlan.accounting().observedContinuousWaterCubicMetres() == 0
                        && dryPlan.accounting().fullUnitVoxelCubes() == 0
                        && dryPlan.accounting().unrepresentedContinuousWaterCubicMetres() == 0,
                "default S1 dry state quantizes to no fabricated native water");
        var missingOutlet = supports.stream().filter(s -> !"outlet".equals(s.portId())).toList();
        var receiver = first.history().nodes().stream()
                .min(java.util.Comparator.comparingDouble(com.geolab.worldgen.natural.SparseLandscapeEvolution.NodeState::surfaceYMetres))
                .orElseThrow().id();
        var receipt = new com.geolab.worldgen.natural.SparseFinalHydrology.WaterReceipt(
                "modern-test-receipt", "modern/test", first.fingerprint(),
                first.reconstruction().finalField().fingerprint(), "independent-modern-surface-water-test",
                receiver, 1_000_000, 1_000_000, "bounded test inventory only");
        var receiptWater = com.geolab.worldgen.natural.SparseFinalHydrology.solveBound(first.fingerprint(), mesh,
                V5S1SceneGenerator.plan(request), first.history(), first.reconstruction(), java.util.List.of(receipt),
                supports, com.geolab.worldgen.natural.SparseFinalHydrology.Limits.conservative());
        check(receiptWater.status() == SparseFinalHydrology.Status.COMPLETE
                        && receiptWater.ledger().newReceiptInputCubicMetres() == receipt.deliveredCubicMetres()
                        && receiptWater.ledger().finalExportCubicMetres() == receipt.deliveredCubicMetres()
                        && receiptWater.ledger().continuousTriangleStorageCubicMetres() == 0
                        && receiptWater.lakes().isEmpty(),
                "finite water inventory drains through both physical edges of its actual east outlet");
        check(V5S1FinalWater.compile(first, java.util.List.of(receipt), fullBounds, voxelLimits)
                        .requireComplete().accounting().fullUnitVoxelCubes() == 0,
                "complete drainage cannot publish fabricated standing-water cubes");
        for (var crossing : supports.stream()
                .filter(s -> s.kind() == SparseFinalHydrology.BoundaryKind.SUPPORTED_OUTLET).toList()) {
            var missingCrossing = supports.stream()
                    .filter(s -> !s.a().equals(crossing.a()) || !s.b().equals(crossing.b())).toList();
            var unclosedCrossingWater = SparseFinalHydrology.solveBound(first.fingerprint(), mesh,
                    V5S1SceneGenerator.plan(request), first.history(), first.reconstruction(), java.util.List.of(receipt),
                    missingCrossing, SparseFinalHydrology.Limits.conservative());
            check(unclosedCrossingWater.status() == SparseFinalHydrology.Status.UNKNOWN
                            && unclosedCrossingWater.reason() == SparseFinalHydrology.UnknownReason.BOUNDARY_UNKNOWN
                            && unclosedCrossingWater.boundaryGaps().stream().anyMatch(g ->
                                    java.util.Set.of(g.a(), g.b()).equals(java.util.Set.of(crossing.a(), crossing.b()))),
                    "omitting either real outlet crossing preserves its specific unknown boundary terminal");
        }
        var syntheticClosedBoundary = supports.stream().map(s -> s.kind() == SparseFinalHydrology.BoundaryKind.SUPPORTED_OUTLET
                ? s : new SparseFinalHydrology.BoundarySupport(s.a(), s.b(), s.parentFingerprint(),
                        s.finalGeometryFingerprint(), SparseFinalHydrology.BoundaryKind.CONTAINED_THROUGH_HEAD,
                        6143, "", "test-only synthetic closed-boundary control; not terrain evidence")).toList();
        var closedReceipt = new SparseFinalHydrology.WaterReceipt(receipt.id(), receipt.sourceAccountId(),
                receipt.parentFingerprint(), receipt.finalGeometryFingerprint(), receipt.sourceExecutionFingerprint(),
                receipt.receivingNodeId(), receipt.finiteSourceCubicMetres(), receipt.deliveredCubicMetres(),
                "test-only bounded inventory under synthetic closed-boundary controls");
        var closedReceiptWater = SparseFinalHydrology.solveBound(first.fingerprint(), mesh,
                V5S1SceneGenerator.plan(request), first.history(), first.reconstruction(), java.util.List.of(closedReceipt),
                syntheticClosedBoundary, SparseFinalHydrology.Limits.conservative());
        check(closedReceiptWater.status() == SparseFinalHydrology.Status.COMPLETE
                        && closedReceiptWater.ledger().newReceiptInputCubicMetres() == 1_000_000
                        && closedReceiptWater.ledger().finalExportCubicMetres() == 1_000_000
                        && closedReceiptWater.ledger().continuousTriangleStorageCubicMetres() == 0
                        && closedReceiptWater.ledger().residualCubicMetres() == 0
                        && closedReceiptWater.lakes().isEmpty(),
                "finite-water solver closes a test-only synthetic contained-domain control (not S1 boundary evidence)");
        var receiptPlan = SparseFinalWaterVoxelPlan.compile(closedReceiptWater, fullBounds, voxelLimits).requireComplete();
        check(receiptPlan.waterFingerprint().equals(closedReceiptWater.fingerprint())
                        && receiptPlan.finalGeometryFingerprint().equals(first.reconstruction().finalField().fingerprint()),
                "S1 voxel plan binds the exact hydrology result and final geometry");
        check(V5S1NativeChunk.WaterSource.bind(first, receiptPlan) != null,
                "native water binding accepts the exact scene, hydrology and geometry identity");
        var thawSyntheticBoundary = syntheticClosedBoundary.stream().map(s -> new SparseFinalHydrology.BoundarySupport(
                s.a(), s.b(), thawScene.fingerprint(), s.finalGeometryFingerprint(), s.kind(),
                s.containedThroughHeadMetres(), s.portId(), s.evidence())).toList();
        var foreignScenePlan = SparseFinalWaterVoxelPlan.compile(
                SparseFinalHydrology.solveBound(thawScene.fingerprint(), mesh, V5S1SceneGenerator.plan(request),
                        thawScene.history(), thawScene.reconstruction(), java.util.List.of(), thawSyntheticBoundary,
                        SparseFinalHydrology.Limits.conservative()), fullBounds, voxelLimits).requireComplete();
        rejects(() -> V5S1NativeChunk.WaterSource.bind(first, foreignScenePlan),
                "shared geometry cannot bind water from a different frozen scene execution");
        check(receiptPlan.accounting().observedContinuousWaterCubicMetres() == 0
                        && receiptPlan.accounting().fullUnitVoxelCubes() == 0
                        && receiptPlan.accounting().unrepresentedContinuousWaterCubicMetres() == 0,
                "fully exported input cannot be reused to mint native cubes or a local remainder");
        check(Math.abs(receiptPlan.accounting().observedContinuousWaterCubicMetres()
                        - receiptPlan.accounting().fullUnitVoxelCubes()
                        - receiptPlan.accounting().unrepresentedContinuousWaterCubicMetres()) < 1e-6,
                "S1 water ledger closes at whole cubes plus explicit unrepresented remainder");
        var chunkPlan = SparseFinalWaterVoxelPlan.compile(closedReceiptWater,
                new StagedMetrePatch.Bounds(0, 0, 16, 16), voxelLimits).requireComplete();
        check(chunkPlan.columns().size() == 256 && chunkPlan.waterFingerprint().equals(receiptPlan.waterFingerprint()),
                "chunk-sized S1 plan remains a geometry-bound observation of the same water result");
        var missingWater = com.geolab.worldgen.natural.SparseFinalHydrology.solveBound(first.fingerprint(), mesh,
                V5S1SceneGenerator.plan(request), first.history(), first.reconstruction(), java.util.List.of(receipt),
                missingOutlet, com.geolab.worldgen.natural.SparseFinalHydrology.Limits.conservative());
        check(missingWater.status() == com.geolab.worldgen.natural.SparseFinalHydrology.Status.UNKNOWN,
                "finite water refuses publication when an exterior edge lacks evidence");
        check(SparseFinalWaterVoxelPlan.compile(missingWater, fullBounds, voxelLimits).reason()
                        == SparseFinalWaterVoxelPlan.Reason.WATER_UNKNOWN,
                "missing S1 boundary evidence cannot produce partial water intents");
        check(SparseFinalWaterVoxelPlan.compile(closedReceiptWater,
                        new StagedMetrePatch.Bounds(256, 0, 1, 1), voxelLimits).reason()
                        == SparseFinalWaterVoxelPlan.Reason.SUPPORT_UNKNOWN,
                "a solid boundary node is not a supported water unit cell");
        check(SparseFinalWaterVoxelPlan.compile(closedReceiptWater, fullBounds,
                        new SparseFinalWaterVoxelPlan.Limits(256, 2_000_000, 12_000_000)).reason()
                        == SparseFinalWaterVoxelPlan.Reason.STRUCTURE_LIMIT,
                "S1 water column budget refuses the entire oversized footprint");
        check(SparseFinalWaterVoxelPlan.compile(closedReceiptWater, fullBounds,
                        new SparseFinalWaterVoxelPlan.Limits(100_000, 2_000_000, 100_000)).plan().isEmpty(),
                "S1 footprint work budget publishes no partial plan");
        var foreign = new SparseFinalHydrology.WaterReceipt(receipt.id(), receipt.sourceAccountId(), "foreign-scene",
                receipt.finalGeometryFingerprint(), receipt.sourceExecutionFingerprint(), receiver,
                1, 1, receipt.evidence());
        check(V5S1FinalWater.compile(first, java.util.List.of(foreign), fullBounds, voxelLimits).reason()
                        == SparseFinalWaterVoxelPlan.Reason.WATER_UNKNOWN,
                "S1 adapter refuses a receipt bound to another scene");
        check(V5S1FinalWater.compile(first, java.util.List.of(receipt, receipt), fullBounds, voxelLimits).reason()
                        == SparseFinalWaterVoxelPlan.Reason.WATER_UNKNOWN,
                "S1 adapter cannot import the same finite source twice");
        var polls = new java.util.concurrent.atomic.AtomicInteger();
        rejects(() -> PlanningCancellation.run(() -> polls.incrementAndGet() >= 100,
                () -> SparseFinalWaterVoxelPlan.compile(closedReceiptWater, fullBounds, voxelLimits)),
                "cancellation during S1 footprint traversal releases no partial plan");
        check(SparseFinalWaterVoxelPlan.compile(closedReceiptWater, fullBounds, voxelLimits)
                        .requireComplete().fingerprint().equals(receiptPlan.fingerprint()),
                "repeated S1 quantization is deterministic and does not spend the receipt twice");
        System.out.println("V5_S1_WATER_PLAN_OK synthetic_boundary_control=true cells=" + receiptPlan.columns().size()
                + " stored_m3=" + closedReceiptWater.ledger().continuousTriangleStorageCubicMetres()
                + " exported_m3=" + closedReceiptWater.ledger().finalExportCubicMetres()
                + " cubes=" + receiptPlan.accounting().fullUnitVoxelCubes()
                + " unrepresented_m3=" + receiptPlan.accounting().unrepresentedContinuousWaterCubicMetres()
                + " native_sections=false actual_world=false client=false");
        System.out.println("V5_S1_WATER_BOUNDARY_UNKNOWN_OK reason=" + beyondTerrainBoundary.reason()
                + " missing_outlet_reason=" + missingWater.reason()
                + " native_sections=false actual_world=false client=false");
        System.out.println("V5_S1_WATER_OUTLET_CROSSINGS_OK boundary_edges=" + supports.size()
                + " outlet_edges=" + outletCount + " finite_containment_edges=" + (supports.size() - outletCount)
                + " supplied_export_m3=" + receiptWater.ledger().finalExportCubicMetres()
                + " native_sections=false actual_world=false client=false");
        System.out.println("V5_S1_SNOW_WATER_COUPLING_OK receipts=" + V5S1FinalWater.snowRunoffReceipts(thawScene).size()
                + " liquid_input_m3=" + snowLiquidInput
                + " reason=" + thawWater.reason());
        check(first.centreColumn(0, 0).x() == 0 && first.centreColumn(0, 0).z() == 0,
                "centre columns remain addressable without replacing corner columns");
        check(first.detachedBedrockCubicMetres() > 0, "rainfall executes incision");
        check(first.depositedSedimentCubicMetres() > 0, "real cut supplies real sediment");
        check(first.exportedSedimentCubicMetres() > 0, "declared outlet exports sediment");
        double area = first.history().nodes().stream().mapToDouble(n -> n.areaSquareMetres()).sum();
        check(Math.abs(area - maxExtent * (double) maxExtent) < 1e-7, "control volumes exactly cover the published square");
        check(Math.abs(first.reconstruction().finalField().integratedSolidVolumeCubicMetres()
                - first.depositedSedimentCubicMetres()) < 1e-6, "PL sediment integral equals the executed solid inventory");
        check(Math.abs(first.history().waterBalance().rainfallCubicMetres() - area * .8 * 1000) < 1e-5,
                "rainfall acts on the actual publication domain, not extra boundary cells");
        var mapped = V5S1BlockMapper.map(first);
        observationSearch(first);
        V5S1Checks.requireC2(first, mapped);
        var queryOrder = new ArrayList<>(mapped);
        java.util.Collections.shuffle(queryOrder, new java.util.Random(19));
        for (var column : queryOrder) check(column.equals(V5S1BlockMapper.column(first, column.x(), column.z())),
                "query order preserves frozen projection");
        V5S1Checks.requireC2(first, queryOrder);
        var alteredLithology = new ArrayList<>(mapped);
        var lithologyColumn = alteredLithology.get(0);
        alteredLithology.set(0, new V5S1BlockColumn(lithologyColumn.x(), lithologyColumn.z(),
                lithologyColumn.bedrockTopY(), lithologyColumn.surfaceY(),
                lithologyColumn.surfaceQuantizationMetres(), lithologyColumn.snowLayers(),
                lithologyColumn.lithology() == V5S1Lithology.RESISTANT_GRANITE
                        ? V5S1Lithology.WEAKER_SANDSTONE : V5S1Lithology.RESISTANT_GRANITE));
        rejects(() -> V5S1Checks.requireC2(first, alteredLithology),
                "C2 rejects a forged inherited lithology projection");
        rejects(() -> V5S1BlockMapper.column(first, -1, 0), "no extrapolation west of finite support");
        rejects(() -> V5S1BlockMapper.column(first, maxExtent + 1, 0), "no extrapolation east of finite support");
        rejects(() -> V5S1Checks.requireC1(new V5S1Scene(V5S1SceneRequest.defaultScene(74),
                first.columns(), first.history())), "C1 binds input seed to history");
        var changedInitial = new ArrayList<>(first.columns());
        var startColumn = changedInitial.get(0);
        changedInitial.set(0, new V5S1Scene.Column(0, 0, startColumn.initialElevationMetres() + .00000001,
                startColumn.bedrockElevationMetres(), startColumn.sedimentThicknessMetres()));
        rejects(() -> V5S1Checks.requireC1(new V5S1Scene(request, changedInitial, first.history())),
                "C1 binds each initial elevation, not just aggregate balance");
        var tampered = new ArrayList<>(mapped);
        var original = tampered.get(0);
        tampered.set(0, new V5S1BlockColumn(original.x(), original.z(), original.bedrockTopY() + 2,
                original.surfaceY() + 2, original.surfaceQuantizationMetres()));
        rejects(() -> V5S1Checks.requireC2(first, tampered), "C2 rejects displaced solid");
        var duplicate = new ArrayList<>(mapped);
        duplicate.set(0, duplicate.get(1));
        rejects(() -> V5S1Checks.requireC2(first, duplicate), "C2 rejects missing/duplicate output");
        var dry = V5S1SceneGenerator.generate(new V5S1SceneRequest(73, 17, 17, 16, 1000, 0, 1000, 16, 8));
        var dryFailureTransfers = dry.history().transfers().stream().filter(t -> t.kind()
                == com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind.BEDROCK_SLOPE_FAILURE).toList();
        check(!dryFailureTransfers.isEmpty(), "seed 73 deterministic dry scenario selects at least one Coulomb-screened release");
        var dryFailureEpoch = dry.history().history().stream()
                .filter(e -> e.epochId().equals("terminal-dry-debris-adjustment"))
                .findFirst().orElseThrow();
        var dryTerminalBefore = dryFailureEpoch.before().stream()
                .collect(java.util.stream.Collectors.toMap(
                        com.geolab.worldgen.natural.SparseLandscapeEvolution.NodeState::id,
                        java.util.function.Function.identity()));
        var dryFailureAfter = dryFailureEpoch.after().stream().collect(java.util.stream.Collectors.toMap(
                com.geolab.worldgen.natural.SparseLandscapeEvolution.NodeState::id,
                java.util.function.Function.identity()));
        var failureCutBySource = new java.util.HashMap<String, Double>();
        for (var transfer : dryFailureTransfers)
            failureCutBySource.merge(transfer.fromId(), transfer.solidCubicMetres(), Double::sum);
        check(failureCutBySource.entrySet().stream().allMatch(entry -> {
                    var beforeSource = dryTerminalBefore.get(entry.getKey());
                    var finalSource = dryFailureAfter.get(entry.getKey());
                    double cut = (beforeSource.bedrockYMetres() - finalSource.bedrockYMetres())
                            * finalSource.areaSquareMetres();
                    return finalSource.bedrockYMetres() < beforeSource.bedrockYMetres()
                            && Math.abs(cut - entry.getValue()) < 1e-7;
                }),
                "seed 73 release closes each source rock cut against the terminal pre-failure state");
        check(dry.detachedBedrockCubicMetres() > 0 && dry.depositedSedimentCubicMetres() > 0,
                "dry slopes acquire real regolith through rock loss");
        check(dry.history().solidBalance().hillslopeTransferredCubicMetres() > 0
                        && dry.history().transfers().stream().noneMatch(t -> t.kind()
                        == com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind.BEDROCK_DETACHMENT
                        || t.kind() == com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind.STREAM_TRANSPORT),
                "dry slopes move produced regolith without fabricated channel activity");
        var dryMesh = V5S1SceneGenerator.initialMesh(dry.request());
        var noProductionPlan = new com.geolab.worldgen.natural.SparseLandscapeEvolution.Plan(java.util.List.of(
                new com.geolab.worldgen.natural.SparseLandscapeEvolution.Epoch("warm-rainfall-interval", 1000, 1,
                        java.util.Set.of(com.geolab.worldgen.natural.SparseLandscapeEvolution.Process.STREAM_EROSION,
                                com.geolab.worldgen.natural.SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION))), coupledPlan.limits());
        var dryNoProduction = com.geolab.worldgen.natural.SparseLandscapeEvolution.evolve(dryMesh, noProductionPlan);
        dryNoProduction.requireComplete();
        check(dryNoProduction.solidBalance().detachedBedrockCubicMetres() == 0
                        && dryNoProduction.solidBalance().finalSedimentCubicMetres() == 0
                        && dryNoProduction.solidBalance().hillslopeTransferredCubicMetres() == 0,
                "disabled production leaves sloping dry bare rock without invented sediment");
        rejects(() -> V5S1Checks.requireC1(new V5S1Scene(dry.request(), dry.columns(), dryNoProduction)),
                "C1 rejects missing production constitutive identity");
        var alternate = V5S1SceneGenerator.generate(V5S1SceneRequest.defaultScene(74));
        check(!first.columns().equals(alternate.columns()), "seed changes actual inherited relief");
        check(V5S1BlockMapper.map(first).stream().anyMatch(column -> column.lithology()
                        != V5S1Lithology.at(alternate.request().seed(), column.x(), column.z())),
                "changing the seed changes at least one inherited lithology assignment");
        check(!first.fingerprint().equals(alternate.fingerprint()),
                "seed changes the bound lithology-aware execution history");
        rejects(() -> V5S1SceneGenerator.generate(request, () -> true), "cancelled G1 publishes nothing");
        byte[] archive = V5S1Archive.write(first);
        check(V5S1Archive.read(archive).columns().equals(first.columns()), "archive reconstructs exact frozen columns");
        var badMagic = archive.clone(); badMagic[0] ^= 1;
        rejects(() -> V5S1Archive.read(badMagic), "reject incompatible framing");
        var badVersion = archive.clone(); badVersion[6] ^= 1;
        rejects(() -> V5S1Archive.read(badVersion), "reject incompatible model version");
        var legacyArchiveBytes = new java.io.ByteArrayOutputStream();
        try (var out = new java.io.DataOutputStream(legacyArchiveBytes)) {
            out.writeInt(0x47563531);
            out.writeUTF("v5-s1-weak-band-cohesion-inherited-tributaries-history-v14");
        }
        boolean rejectedLegacyModel = false;
        try { V5S1Archive.read(legacyArchiveBytes.toByteArray()); }
        catch (java.io.IOException expected) {
            rejectedLegacyModel = expected.getMessage().equals(
                    "Incompatible V5 model; use its original version, no migration");
        }
        check(rejectedLegacyModel, "real v14 UTF model header is rejected before input reconstruction, no silent migration");
        var badHistory = archive.clone(); badHistory[badHistory.length - 1] ^= 1;
        rejects(() -> V5S1Archive.read(badHistory), "reject changed history identity");
        rejects(() -> V5S1Archive.read(java.util.Arrays.copyOf(archive, archive.length - 1)), "reject truncated archive");
        rejects(() -> V5S1Archive.read(java.util.Arrays.copyOf(archive, archive.length + 1)), "reject trailing archive bytes");
        rejects(() -> V5S1Archive.read(new byte[V5S1Archive.MAX_BYTES + 1]), "archive input budget");
        rejects(() -> new V5S1SceneRequest(73, 34, 17, 16, 1000, .8, 1000, 33, 8), "solver node budget");
        rejects(() -> new V5S1SceneRequest(73, 17, 17, Double.NaN, 1000, .8, 1000, 16, 8), "nonfinite solver spacing");
        rejects(() -> new V5S1SceneRequest(73, 17, 17, 16, 1000, .8, 2001, 16, 8), "history duration budget");
        long sedimentColumns = mapped.stream().filter(c -> c.surfaceMaterial() == V5S1Scene.Material.SEDIMENT).count();
        double maxThickness = first.columns().stream().mapToDouble(V5S1Scene.Column::sedimentThicknessMetres).max().orElseThrow();
        System.out.println("V5_S1_SCENE_OK checks=" + checks + " fingerprint=" + first.fingerprint()
                + " nodes=" + first.columns().size() + " metreColumns=" + mapped.size()
                + " cut=" + first.detachedBedrockCubicMetres() + " sediment=" + first.depositedSedimentCubicMetres()
                + " export=" + first.exportedSedimentCubicMetres() + " sedimentColumns=" + sedimentColumns
                + " hillslopeTransferred=" + first.history().solidBalance().hillslopeTransferredCubicMetres()
                + " hillslopeTransfers=" + hillslopeTransfers.size()
                + " regolithProduced=" + first.history().transfers().stream().filter(t -> t.kind()
                        == com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind.REGOLITH_PRODUCTION)
                        .mapToDouble(t -> t.solidCubicMetres()).sum()
                + " maxSedimentThickness=" + maxThickness + " archiveBytes=" + archive.length
                + " elapsedMs=" + (System.nanoTime() - start) / 1e6);
    }
    private static void check(boolean condition, String label) { checks++; if (!condition) throw new AssertionError(label); }
    private static void observationSearch(V5S1Scene scene) {
        var bounds = new V5S1ObservationSearch.Bounds(-120, -120, 119, 119);
        // These labels describe arbitrary columns. Explicit TALUS receiver
        // sites have a separate full-site oracle in V5S1DebrisObservationTest.
        for (String label : java.util.List.of("snow", "bare_rock", "material_contact")) {
            var query = new com.geolab.worldgen.v3.NearestLandformSearch.Query(4.5, 10.5, 512, "geolab:" + label, 4096);
            var result = V5S1ObservationSearch.find(scene, query, bounds, () -> false);
            com.geolab.worldgen.v3.NearestLandformSearch.Target expected = null;
            double best = Double.POSITIVE_INFINITY;
            for (int z = -120; z <= 119; z++) for (int x = -120; x <= 119; x++) {
                var column = V5S1BlockMapper.worldColumn(scene, x, z).orElseThrow();
                boolean bare = column.snowLayers() == 0 && column.surfaceY() == column.bedrockTopY();
                boolean match = label.equals("snow") ? column.snowLayers() > 0 : bare;
                if (label.equals("material_contact")) {
                    boolean contact = false;
                    for (var offset : new int[][] {{-1, 0}, {1, 0}, {0, -1}, {0, 1}}) {
                        var neighbor = V5S1BlockMapper.worldColumn(scene, x + offset[0], z + offset[1]);
                        if (neighbor.isPresent()) {
                            var other = neighbor.orElseThrow();
                            contact |= other.snowLayers() == 0 && other.surfaceY() == other.bedrockTopY()
                                    && other.lithology() != column.lithology();
                        }
                    }
                    match &= contact;
                }
                if (!match) continue;
                double distance = Math.pow(x + .5 - query.x(), 2) + Math.pow(z + .5 - query.z(), 2);
                String id = "geolab:v5_s1/" + x + "/" + z;
                if (distance < best || distance == best && id.compareTo(expected.id()) < 0) {
                    best = distance;
                    expected = new com.geolab.worldgen.v3.NearestLandformSearch.Target(id, java.util.Set.of(query.label()),
                            x + .5, column.highestOccupiedY(), z + .5, 0);
                }
            }
            check(expected != null && result.target().orElseThrow().equals(expected)
                    && Math.abs(result.distance() - Math.sqrt(best)) < 1e-12,
                    "S1 bounded nearest " + label + " agrees with exhaustive independent column predicate");
            double tooSmall = Math.max(1, result.distance() - 1);
            if (tooSmall < result.distance()) check(V5S1ObservationSearch.find(scene,
                    new com.geolab.worldgen.v3.NearestLandformSearch.Query(query.x(), query.z(), tooSmall,
                            query.label(), 4096), bounds, () -> false).target().isEmpty(), "S1 radius excludes nearest " + label);
            System.out.println("V5_S1_OBSERVATION_NEAREST label=" + label + " x=" + expected.x()
                    + " z=" + expected.z() + " distance=" + result.distance());
        }
        var query = new com.geolab.worldgen.v3.NearestLandformSearch.Query(4.5, 10.5, 512, "geolab:snow", 4096);
        check(V5S1ObservationSearch.find(scene, query, bounds, () -> true).status()
                == com.geolab.worldgen.v3.NearestLandformSearch.Status.CANCELLED, "S1 cancelled search exposes no candidate");
        check(V5S1ObservationSearch.find(scene, query, new V5S1ObservationSearch.Bounds(1000, 1000, 1001, 1001),
                () -> false).target().isEmpty(), "S1 never extrapolates beyond finite support");
        check(V5S1ObservationSearch.find(scene,
                new com.geolab.worldgen.v3.NearestLandformSearch.Query(4.5, 10.5, 512, "geolab:snow", 1),
                bounds, () -> false).status() == com.geolab.worldgen.v3.NearestLandformSearch.Status.BUDGET_EXHAUSTED,
                "S1 work budget cannot expose a provisional nearest candidate");
    }
    @FunctionalInterface private interface CheckedAction { void run() throws Exception; }
    private static void rejects(CheckedAction action, String label) throws Exception {
        checks++;
        try { action.run(); } catch (IllegalArgumentException | IllegalStateException
                | com.geolab.worldgen.performance.PlanningCancellation.Cancelled | java.io.IOException expected) { return; }
        throw new AssertionError(label);
    }
    private static double unit(long seed) {
        long h = (seed ^ (seed >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return ((h ^ (h >>> 31)) >>> 11) * 0x1.0p-53;
    }
}
