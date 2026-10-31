package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import java.util.ArrayDeque;

/** Focused numerical contract for the v24 valley-floor transport scenario. */
public final class V5S1ValleyFillTest {
    private static int checks;

    public static void main(String[] args) {
        var request = V5S1SceneRequest.defaultScene(73L);
        String model = V5S1SceneGenerator.VALLEY_FILL_MODEL_VERSION;
        check(model.equals("v5-s1-inherited-open-hollow-valley-floor-fill-history-v24"), "v24 identity");
        check(V5S1SceneGenerator.isSupportedModel(model), "v24 model is supported");

        var v23Mesh = V5S1SceneGenerator.initialMeshForModel(
                V5S1SceneGenerator.HANGING_VALLEY_MODEL_VERSION, request);
        var v24Mesh = V5S1SceneGenerator.initialMeshForModel(model, request);
        check(v23Mesh.nodes().size() == v24Mesh.nodes().size(), "node count remains stable");
        check(v23Mesh.edges().equals(v24Mesh.edges())
                        && v23Mesh.routingOnlyEdges().equals(v24Mesh.routingOnlyEdges()),
                "v24 preserves the v23 graph");
        int positive = 0, changed = 0;
        for (int i = 0; i < v23Mesh.nodes().size(); i++) {
            var a = v23Mesh.nodes().get(i);
            var b = v24Mesh.nodes().get(i);
            check(a.id().equals(b.id()), "node IDs remain stable");
            check(a.bedrockYMetres() == b.bedrockYMetres(), "v24 initial elevations equal v23");
            check(a.parameters().diffusivitySquareMetresPerYear()
                            == b.parameters().diffusivitySquareMetresPerYear(), "diffusion unchanged");
            check(a.parameters().streamErodibility() == b.parameters().streamErodibility(), "erodibility unchanged");
            double c = b.parameters().transportConcentration();
            check(c >= V5S1ValleyFillTransport.BASE_CONCENTRATION, "capacity is positive");
            if (c > V5S1ValleyFillTransport.BASE_CONCENTRATION) positive++;
            if (c != a.parameters().transportConcentration()) changed++;
            check(c == V5S1ValleyFillTransport.concentration(request, b.xMetres(), b.zMetres()),
                    "node concentration is helper-bound");
        }
        check(positive > 0 && changed > 0, "capacity has inherited valley contrast");
        check(V5S1InheritedTributaries.referenceCatchmentArea(v24Mesh).size() == v24Mesh.nodes().size(),
                "all initial nodes drain to the outlet");

        var scene23 = V5S1SceneGenerator.generateModel(
                V5S1SceneGenerator.HANGING_VALLEY_MODEL_VERSION, request);
        var scene24 = V5S1SceneGenerator.generateModel(model, request);
        check(scene24.history().context().parentId().equals(model), "history records v24 identity");
        check(scene24.history().waterBalance().retainedRunoffCubicMetres() == 0,
                "v24 has no retained runoff");
        check(scene24.history().waterBalance().outletExportCubicMetres() > 0,
                "v24 exports runoff");
        long transport = count(scene24, SparseLandscapeEvolution.TransferKind.STREAM_TRANSPORT);
        long deposition = count(scene24, SparseLandscapeEvolution.TransferKind.DEPOSITION);
        check(transport > 0, "v24 executes funded stream transport");
        check(deposition > 0, "v24 executes deposition");
        check(Math.abs(scene24.history().solidBalance().residualCubicMetres()) < 1e-6,
                "v24 material balance closes");
        check(Math.abs(scene24.history().waterBalance().residualCubicMetres()) < 1e-6,
                "v24 water balance closes");
        // The control evolves the exact v24 geometry and chronology, changing only capacity to zero.
        var disabled = evolveTransportDisabled(request, v24Mesh);
        var continuous = continuousFillWitness(scene24, scene23);
        int visibleDelta = mapperDeltaInContinuousPatch(scene24, scene23, continuous);
        check(visibleDelta >= 1, "mapper exposes at least one block versus v23");
        check(continuous.largestAreaSquareMetres() >= 16,
                "connected continuous fill patch spans at least 16 square metres");
        check(continuous.maxPositiveThicknessDeltaMetres() >= .05,
                "continuous fill has at least 5 cm positive sediment-thickness increase");
        int bare = 0, thin = 0, thick = 0;
        for (var node : scene24.history().nodes()) {
            double sediment = node.sedimentBulkThicknessMetres();
            if (sediment <= 1e-9) bare++;
            else if (sediment < 1) thin++;
            else thick++;
        }
        check(bare > 0 && thin > 0 && thick > 0, "final field varies across bare, thin, and thick cover");

        check(count(disabled, SparseLandscapeEvolution.TransferKind.STREAM_TRANSPORT) == 0,
                "zero-capacity control removes mobile transport");
        check(count(disabled, SparseLandscapeEvolution.TransferKind.DEPOSITION) > 0,
                "zero-capacity control still deposits locally");
        double activeLow = lowReachSediment(scene24.history(), request);
        double disabledLow = lowReachSediment(disabled, request);
        check(activeLow > disabledLow, "active capacity supplies more low-valley sediment than control");
        var attribution = attributeLowValleyTransfers(scene24.history(), request);
        var budget = regionalBudget(scene24.history(), request);
        var disabledBudget = regionalBudget(disabled, request);
        System.out.println("V5_S1_VALLEY_FILL_LOW_BUDGET_DIAGNOSTIC active=" + budget
                + " disabled=" + disabledBudget + " attribution=" + attribution);
        check(Math.abs(budget.totalResidualCubicMetres()) < 1e-6,
                "low-valley total sediment/mobile budget closes");
        check(Math.abs(budget.mobileResidualCubicMetres()) < 1e-6,
                "low-valley mobile budget closes");
        check(Math.abs(budget.depositedResidualCubicMetres()) < 1e-6,
                "low-valley deposited budget closes");
        check(Math.abs(disabledBudget.totalResidualCubicMetres()) < 1e-6,
                "transport-disabled low-valley total budget closes");
        check(Math.abs(disabledBudget.mobileResidualCubicMetres()) < 1e-6,
                "transport-disabled low-valley mobile budget closes");
        check(Math.abs(disabledBudget.depositedResidualCubicMetres()) < 1e-6,
                "transport-disabled low-valley sediment budget closes");
        check(attribution.streamInboundCubicMetres() > 0,
                "low valley receives positive stream-transport volume");
        check(attribution.depositionCubicMetres() > 0,
                "low valley receives positive deposition volume");
        System.out.println("V5_S1_VALLEY_FILL_OK checks=" + checks + " stream_transport=" + transport
                + " deposition=" + deposition + " visible_block_delta=" + visibleDelta
                + " connected_fill_area_m2=" + continuous.largestAreaSquareMetres()
                + " max_thickness_delta_m=" + continuous.maxPositiveThicknessDeltaMetres()
                + " max_bedrock_delta_m=" + continuous.maxAbsBedrockDeltaMetres()
                + " max_surface_delta_m=" + continuous.maxSurfaceDeltaMetres()
                + " peak_point=(" + continuous.peakXMetres() + "," + continuous.peakZMetres() + ")"
                + " peak_point_bedrock_delta_m=" + continuous.peakBedrockDeltaMetres()
                + " peak_point_surface_delta_m=" + continuous.peakSurfaceDeltaMetres()
                + " peak_point_thickness_delta_m=" + continuous.maxPositiveThicknessDeltaMetres()
                + " low_reach_active_m3=" + activeLow + " low_reach_disabled_m3=" + disabledLow
                + " low_budget_active=" + budget + " low_budget_disabled=" + disabledBudget);
        System.out.println("V5_S1_VALLEY_FILL_LOW_TRANSFER_ATTRIBUTION " + attribution);
    }

    private static int mapperDeltaInContinuousPatch(V5S1Scene active, V5S1Scene control,
                                                    ContinuousFillWitness witness) {
        int max = 0;
        for (int z = 0; z <= (active.request().depth() - 1) * active.request().cellSizeMetres(); z++)
            for (int x = 0; x <= (active.request().width() - 1) * active.request().cellSizeMetres(); x++) {
                if (!witness.largestPatch()[z][x]) continue;
                var a = V5S1BlockMapper.column(active, x, z);
                var b = V5S1BlockMapper.column(control, x, z);
                if (a.surfaceMaterial() == V5S1Scene.Material.SEDIMENT
                        && active.reconstruction().finalField().sample(x, z).bulkSedimentThicknessMetres()
                                - control.reconstruction().finalField().sample(x, z).bulkSedimentThicknessMetres() >= .05
                        && a.surfaceY() > b.surfaceY()) max = Math.max(max, a.surfaceY() - b.surfaceY());
            }
        return max;
    }

    private static ContinuousFillWitness continuousFillWitness(V5S1Scene active, V5S1Scene baseline) {
        int width = (int) ((active.request().width() - 1) * active.request().cellSizeMetres()) + 1;
        int depth = (int) ((active.request().depth() - 1) * active.request().cellSizeMetres()) + 1;
        boolean[][] fill = new boolean[depth][width];
        double[][] thicknessDelta = new double[depth][width];
        double[][] bedrockDelta = new double[depth][width];
        double[][] surfaceDelta = new double[depth][width];
        for (int z = 0; z < depth; z++) for (int x = 0; x < width; x++) {
            var a = active.reconstruction().finalField().sample(x, z);
            var b = baseline.reconstruction().finalField().sample(x, z);
            thicknessDelta[z][x] = a.bulkSedimentThicknessMetres() - b.bulkSedimentThicknessMetres();
            bedrockDelta[z][x] = a.bedrockYMetres() - b.bedrockYMetres();
            surfaceDelta[z][x] = a.surfaceYMetres() - b.surfaceYMetres();
            double gridX = x / active.request().cellSizeMetres();
            double gridZ = z / active.request().cellSizeMetres();
            boolean downstreamCorridor = gridX >= 12
                    && Math.abs(gridZ - V5S1InheritedTributaries.centralTrunkCentreZ(
                            active.request(), gridX, true)) <= 2.5;
            fill[z][x] = downstreamCorridor && thicknessDelta[z][x] >= .05;
        }
        boolean[][] seen = new boolean[depth][width];
        boolean[][] largestPatch = new boolean[depth][width];
        int largest = 0;
        for (int z = 0; z < depth; z++) for (int x = 0; x < width; x++) if (fill[z][x] && !seen[z][x]) {
            var component = new java.util.ArrayList<int[]>();
            var queue = new ArrayDeque<int[]>();
            queue.add(new int[]{x, z}); seen[z][x] = true;
            while (!queue.isEmpty()) {
                int[] p = queue.remove(); component.add(p);
                int[][] neighbors = {{p[0] - 1, p[1]}, {p[0] + 1, p[1]}, {p[0], p[1] - 1}, {p[0], p[1] + 1}};
                for (int[] n : neighbors) if (n[0] >= 0 && n[0] < width && n[1] >= 0 && n[1] < depth
                        && fill[n[1]][n[0]] && !seen[n[1]][n[0]]) {
                    seen[n[1]][n[0]] = true; queue.add(n);
                }
            }
            if (component.size() > largest) {
                largest = component.size();
                for (int zz = 0; zz < depth; zz++) java.util.Arrays.fill(largestPatch[zz], false);
                for (int[] p : component) largestPatch[p[1]][p[0]] = true;
            }
        }
        double maxPositiveThickness = 0, maxAbsBedrock = 0, maxSurfaceDelta = 0;
        double peakBedrockDelta = 0, peakSurfaceDelta = 0;
        int peakX = -1, peakZ = -1;
        for (int z = 0; z < depth; z++) for (int x = 0; x < width; x++) if (largestPatch[z][x]) {
            if (thicknessDelta[z][x] > maxPositiveThickness) {
                maxPositiveThickness = thicknessDelta[z][x]; peakX = x; peakZ = z;
                peakBedrockDelta = bedrockDelta[z][x]; peakSurfaceDelta = surfaceDelta[z][x];
            }
            maxAbsBedrock = Math.max(maxAbsBedrock, Math.abs(bedrockDelta[z][x]));
            maxSurfaceDelta = Math.max(maxSurfaceDelta, Math.abs(surfaceDelta[z][x]));
        }
        return new ContinuousFillWitness(largest, maxPositiveThickness, maxAbsBedrock, maxSurfaceDelta,
                peakX, peakZ, peakBedrockDelta, peakSurfaceDelta, largestPatch);
    }

    private record ContinuousFillWitness(int largestAreaSquareMetres,
                                         double maxPositiveThicknessDeltaMetres,
                                         double maxAbsBedrockDeltaMetres,
                                         double maxSurfaceDeltaMetres,
                                         int peakXMetres, int peakZMetres,
                                         double peakBedrockDeltaMetres, double peakSurfaceDeltaMetres,
                                         boolean[][] largestPatch) {}

    private record LowValleyTransferAttribution(double streamInboundCubicMetres,
                                                double streamOutboundCubicMetres,
                                                double depositionCubicMetres,
                                                double entrainmentCubicMetres,
                                                double bedrockDetachmentCubicMetres,
                                                double boundaryExportCubicMetres,
                                                double regolithCubicMetres,
                                                double talusInboundCubicMetres,
                                                double talusOutboundCubicMetres,
                                                double failureInboundCubicMetres,
                                                double failureOutboundCubicMetres,
                                                double hillslopeInboundCubicMetres,
                                                double hillslopeOutboundCubicMetres) {}

    private record RegionalBudget(double initialRockCubicMetres, double finalRockCubicMetres,
                                  double initialSedimentCubicMetres, double finalSedimentCubicMetres,
                                  double initialMobileCubicMetres, double finalMobileCubicMetres,
                                  double expectedTotalDeltaCubicMetres, double totalResidualCubicMetres,
                                  double expectedMobileDeltaCubicMetres, double mobileResidualCubicMetres,
                                  double expectedDepositedDeltaCubicMetres,
                                  double depositedResidualCubicMetres) {}

    private static RegionalBudget regionalBudget(SparseLandscapeEvolution.Result result,
                                                  V5S1SceneRequest request) {
        var lowIds = lowValleyNodeIds(result, request);
        double initialRock = 0, finalRock = 0, initialSediment = 0, finalSediment = 0;
        double initialMobile = 0, finalMobile = 0;
        double actualTotalDelta = 0, actualMobileDelta = 0, actualSedimentDelta = 0;
        var initialById = new java.util.HashMap<String, SparseLandscapeEvolution.NodeState>();
        for (var node : result.initialNodes()) initialById.put(node.id(), node);
        for (var node : result.nodes()) if (lowIds.contains(node.id())) {
            var before = initialById.get(node.id());
            initialRock += before.bedrockYMetres() * before.areaSquareMetres();
            finalRock += node.bedrockYMetres() * node.areaSquareMetres();
            initialSediment += before.sedimentSolidCubicMetres();
            finalSediment += node.sedimentSolidCubicMetres();
            initialMobile += before.mobileSolidCubicMetres();
            finalMobile += node.mobileSolidCubicMetres();
            actualTotalDelta += (node.bedrockYMetres() - before.bedrockYMetres()) * node.areaSquareMetres()
                    + node.sedimentSolidCubicMetres() - before.sedimentSolidCubicMetres()
                    + node.mobileSolidCubicMetres() - before.mobileSolidCubicMetres();
            actualMobileDelta += node.mobileSolidCubicMetres() - before.mobileSolidCubicMetres();
            actualSedimentDelta += node.sedimentSolidCubicMetres() - before.sedimentSolidCubicMetres();
        }
        double totalExpected = 0, mobileExpected = 0, sedimentExpected = 0;
        for (var transfer : result.transfers()) {
            String from = physicalNodeId(transfer.fromId());
            String to = physicalNodeId(transfer.toId());
            boolean fromLow = lowIds.contains(from);
            boolean toLow = lowIds.contains(to);
            double amount = transfer.solidCubicMetres();
            if (transfer.kind() == SparseLandscapeEvolution.TransferKind.BOUNDARY_IMPORT && toLow)
                totalExpected += amount;
            else if (transfer.kind() == SparseLandscapeEvolution.TransferKind.BOUNDARY_EXPORT && fromLow)
                totalExpected -= amount;
            else if (isNodeToNodeSolidTransfer(transfer.kind())) {
                if (!fromLow && toLow) totalExpected += amount;
                if (fromLow && !toLow) totalExpected -= amount;
            }
            switch (transfer.kind()) {
                case BEDROCK_DETACHMENT, SEDIMENT_ENTRAINMENT -> {
                    if (fromLow) mobileExpected += amount;
                }
                case STREAM_TRANSPORT -> {
                    if (!fromLow && toLow) mobileExpected += amount;
                    if (fromLow && !toLow) mobileExpected -= amount;
                }
                case BOUNDARY_IMPORT -> { if (toLow) mobileExpected += amount; }
                case BOUNDARY_EXPORT -> { if (fromLow) mobileExpected -= amount; }
                case DEPOSITION -> { if (fromLow) mobileExpected -= amount; }
                default -> { }
            }
            switch (transfer.kind()) {
                case REGOLITH_PRODUCTION, DEPOSITION, BEDROCK_SLOPE_FAILURE -> {
                    if (toLow) sedimentExpected += amount;
                }
                case SEDIMENT_ENTRAINMENT -> { if (fromLow) sedimentExpected -= amount; }
                case TALUS, HILLSLOPE -> {
                    if (!fromLow && toLow) sedimentExpected += amount;
                    if (fromLow && !toLow) sedimentExpected -= amount;
                }
                default -> { }
            }
        }
        return new RegionalBudget(initialRock, finalRock, initialSediment, finalSediment,
                initialMobile, finalMobile, totalExpected, actualTotalDelta - totalExpected,
                mobileExpected, actualMobileDelta - mobileExpected,
                sedimentExpected, actualSedimentDelta - sedimentExpected);
    }

    private static java.util.Set<String> lowValleyNodeIds(SparseLandscapeEvolution.Result result,
                                                           V5S1SceneRequest request) {
        var lowIds = new java.util.HashSet<String>();
        for (var node : result.nodes()) {
            double x = node.xMetres() / request.cellSizeMetres();
            double z = node.zMetres() / request.cellSizeMetres();
            if (x >= 12 && Math.abs(z - V5S1InheritedTributaries.centralTrunkCentreZ(request, x, true)) <= 2.5)
                lowIds.add(node.id());
        }
        return lowIds;
    }

    private static boolean isNodeToNodeSolidTransfer(SparseLandscapeEvolution.TransferKind kind) {
        return switch (kind) {
            case HILLSLOPE, BEDROCK_SLOPE_FAILURE, SEDIMENT_ENTRAINMENT, STREAM_TRANSPORT,
                    DEPOSITION, REGOLITH_PRODUCTION, TALUS, BEDROCK_DETACHMENT -> true;
            default -> false;
        };
    }

    private static String physicalNodeId(String endpointId) {
        int slash = endpointId.indexOf('/');
        return slash < 0 ? endpointId : endpointId.substring(0, slash);
    }

    private static LowValleyTransferAttribution attributeLowValleyTransfers(
            SparseLandscapeEvolution.Result result, V5S1SceneRequest request) {
        var lowIds = lowValleyNodeIds(result, request);
        double streamIn = 0, streamOut = 0, deposition = 0, entrainment = 0;
        double bedrockDetachment = 0, boundaryExport = 0, regolith = 0;
        double talusIn = 0, talusOut = 0, failureIn = 0, failureOut = 0, hillslopeIn = 0, hillslopeOut = 0;
        for (var transfer : result.transfers()) {
            boolean from = lowIds.contains(physicalNodeId(transfer.fromId()));
            boolean to = lowIds.contains(physicalNodeId(transfer.toId()));
            double volume = transfer.solidCubicMetres();
            switch (transfer.kind()) {
                case STREAM_TRANSPORT -> {
                    if (!from && to) streamIn += volume;
                    if (from && !to) streamOut += volume;
                }
                case DEPOSITION -> { if (to) deposition += volume; }
                case SEDIMENT_ENTRAINMENT -> { if (from) entrainment += volume; }
                case BEDROCK_DETACHMENT -> { if (from) bedrockDetachment += volume; }
                case BOUNDARY_EXPORT -> { if (from) boundaryExport += volume; }
                case REGOLITH_PRODUCTION -> { if (to) regolith += volume; }
                case TALUS -> {
                    if (!from && to) talusIn += volume;
                    if (from && !to) talusOut += volume;
                }
                case BEDROCK_SLOPE_FAILURE -> {
                    if (!from && to) failureIn += volume;
                    if (from && !to) failureOut += volume;
                }
                case HILLSLOPE -> {
                    if (!from && to) hillslopeIn += volume;
                    if (from && !to) hillslopeOut += volume;
                }
                default -> { }
            }
        }
        return new LowValleyTransferAttribution(streamIn, streamOut, deposition, entrainment,
                bedrockDetachment, boundaryExport, regolith,
                talusIn, talusOut, failureIn, failureOut, hillslopeIn, hillslopeOut);
    }

    private static SparseLandscapeEvolution.Result evolveTransportDisabled(
            V5S1SceneRequest request, SparseLandscapeEvolution.Mesh source) {
        var nodes = source.nodes().stream().map(n -> new SparseLandscapeEvolution.Node(n.id(), n.xMetres(), n.zMetres(),
                n.areaSquareMetres(), n.bedrockYMetres(), n.sedimentBulkThicknessMetres(), n.porosity(),
                n.rainfallMetresPerYear(), n.runoffFraction(), new SparseLandscapeEvolution.Parameters(
                        n.parameters().diffusivitySquareMetresPerYear(), n.parameters().streamErodibility(), 0,
                        n.parameters().minimumChannelDischargeCubicMetresPerSecond()))).toList();
        var ports = source.ports().stream().map(p -> new SparseLandscapeEvolution.BoundaryPort(p.id(),
                p.canonicalContractId(), p.supportEvidence(), p.inside(), p.outside(), p.mode(),
                p.externalSurfaceYMetres(), p.inflowWaterCubicMetresPerSecond(), p.allowWaterExport(),
                p.allowSolidExport(), p.sourceSolidCubicMetres(), p.sourceDeliveryCubicMetresPerYear(), 0)).toList();
        var mesh = new SparseLandscapeEvolution.Mesh(source.context(), nodes, source.edges(),
                source.boundaryNodeIds(), ports, source.disjointAreaEvidence(), source.completeExteriorSupport(),
                source.completeBoundaryEvidence(), source.routingOnlyEdges());
        return SparseLandscapeEvolution.evolveWithRegolithTalusAndDryFailure(mesh,
                V5S1SceneGenerator.plan(request), V5S1SceneGenerator.regolith(request, mesh),
                V5S1SceneGenerator.talus(mesh), V5S1SceneGenerator.dryFailure(request, mesh, true, false));
    }

    private static long count(V5S1Scene scene, SparseLandscapeEvolution.TransferKind kind) {
        return count(scene.history(), kind);
    }

    private static long count(SparseLandscapeEvolution.Result result, SparseLandscapeEvolution.TransferKind kind) {
        return result.transfers().stream().filter(t -> t.kind() == kind).count();
    }

    private static double lowReachSediment(SparseLandscapeEvolution.Result result, V5S1SceneRequest request) {
        double total = 0;
        for (var node : result.nodes()) {
            double x = node.xMetres() / request.cellSizeMetres();
            double z = node.zMetres() / request.cellSizeMetres();
            if (x >= 12 && Math.abs(z - V5S1InheritedTributaries.centralTrunkCentreZ(request, x, true)) <= 2.5)
                total += node.sedimentSolidCubicMetres();
        }
        return total;
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
