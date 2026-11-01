package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseDryBedrockSlopeFailure;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Edge;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Mesh;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Node;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.NodeState;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Result;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Transfer;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.geolab.worldgen.v5.V5S1HeterogeneousFailureLayer.Layer;

/** Fixed source-inventory experiment; no native-world, calibration or production admission claim. */
public final class V5S1HeterogeneousFailureLayerTest {
    private static int checks;

    private V5S1HeterogeneousFailureLayerTest() {}

    public static void main(String[] args) throws Exception {
        var request = V5S1SceneRequest.defaultScene(73);
        Mesh mesh = V5S1HeterogeneousFailureLayer.initialMesh(request);
        Mesh oldMesh = V5S1SceneGenerator.experimentalFiniteSourceFillInitialMesh(request);
        check(mesh.context().parentId().equals(V5S1HeterogeneousFailureLayer.MODEL)
                && !mesh.context().equals(oldMesh.context()), "explicit separate experiment identity");
        check(mesh.nodes().equals(oldMesh.nodes()) && mesh.edges().equals(oldMesh.edges())
                && mesh.routingOnlyEdges().equals(oldMesh.routingOnlyEdges())
                && mesh.boundaryNodeIds().equals(oldMesh.boundaryNodeIds()), "exact v26 initial physical mesh");
        requireSamePorts(oldMesh, mesh);
        var baselineFailure = V5S1SceneGenerator.dryFailure(request, mesh, true, false);
        var scenes = new EnumMap<Layer, V5S1Scene>(Layer.class);
        var maps = new EnumMap<Layer, List<V5S1BlockColumn>>(Layer.class);
        for (Layer layer : Layer.values()) {
            SparseDryBedrockSlopeFailure failure = V5S1HeterogeneousFailureLayer.failure(request, mesh, layer);
            requireInputs(request, mesh, layer, failure, baselineFailure);
            var scene = layer == Layer.INHERITED_LITHOLOGY ? V5S1HeterogeneousFailureLayer.generate(request)
                    : V5S1HeterogeneousFailureLayer.generate(request, layer);
            scenes.put(layer, scene);
            scene.history().requireComplete();
            V5S1Checks.requireC1(scene, mesh, V5S1SceneGenerator.plan(request), failure);
            var mapped = V5S1BlockMapper.map(scene);
            maps.put(layer, mapped);
            V5S1Checks.requireC2(scene, mapped);
            check(mapped.size() == 66_049, layer + " complete metre lattice");
            requireExecutedHistory(request, mesh, layer, scene.history());
            requireLedgerInventories(request, mesh, layer, scene.history());
            requireIndependentBalances(request, mesh, scene.history());
            check(!mesh.edges().isEmpty() && !mesh.routingOnlyEdges().isEmpty(), "both edge families exercised");
            for (var edge : mesh.edges()) requireStableSediment(edge.a(), edge.b(), edge.distanceMetres(),
                    scene.history(), "primal " + layer + " " + edge.id());
            for (var edge : mesh.routingOnlyEdges()) requireStableSediment(edge.a(), edge.b(), edge.distanceMetres(),
                    scene.history(), "routing-only " + layer + " " + edge.id());
            rejects(() -> V5S1Checks.requireC1(scene), "public C1 must not admit " + layer);
            rejects(() -> V5S1Archive.write(scene), "archive writer must not admit " + layer);
            rejects(() -> V5S1Archive.read(encodedExperiment(scene)), "archive reader must not admit " + layer);
            System.out.println("V34_CONTROL layer=" + layer + " failure_m3=" + failureVolume(scene.history())
                    + " solid_residual_m3=" + scene.history().solidBalance().residualCubicMetres()
                    + " water_residual_m3=" + scene.history().waterBalance().residualCubicMetres()
                    + " scene=" + scene.fingerprint());
        }

        V5S1Scene candidate = scenes.get(Layer.INHERITED_LITHOLOGY);
        V5S1Scene shallow = scenes.get(Layer.UNIFORM_SHALLOW_CONTROL);
        V5S1Scene deep = scenes.get(Layer.UNIFORM_DEEP_CONTROL);
        V5S1Scene rejectedBand = scenes.get(Layer.INHERITED_BAND);
        for (var control : scenes.values()) requireSamePrefix(candidate.history(), control.history());
        var shallowDifference = difference(candidate, shallow, maps.get(Layer.INHERITED_LITHOLOGY),
                maps.get(Layer.UNIFORM_SHALLOW_CONTROL), "uniform1");
        var deepDifference = difference(candidate, deep, maps.get(Layer.INHERITED_LITHOLOGY),
                maps.get(Layer.UNIFORM_DEEP_CONTROL), "uniform4");
        difference(rejectedBand, shallow, maps.get(Layer.INHERITED_BAND),
                maps.get(Layer.UNIFORM_SHALLOW_CONTROL), "rejected_band_vs_uniform1");
        if (args.length > 0) export(Path.of(args[0]), request, scenes);

        check(rejectedBand.history().nodes().equals(shallow.history().nodes())
                && rejectedBand.history().transfers().equals(shallow.history().transfers()),
                "rejected inherited-band proposal remains physically identical to uniform1");
        check(!candidate.history().nodes().equals(shallow.history().nodes())
                && !candidate.history().nodes().equals(deep.history().nodes()),
                "lithology inventory is physically active against both uniform controls");
        check(shallowDifference.maximumRockDifference() > 1e-8 || shallowDifference.maximumSurfaceDifference() > 1e-8,
                "candidate changes actual continuous geometry against uniform1");
        check(deepDifference.maximumRockDifference() > 1 && deepDifference.largestMetreComponent() >= 2
                && deepDifference.largestFloorComponent() >= 2,
                "candidate retains a connected metre-scale geometry effect against uniform4");

        var v26 = V5S1SceneGenerator.generateExperimentalFiniteSourceFill(request);
        check(deep.history().initialNodes().equals(v26.history().initialNodes())
                && deep.history().nodes().equals(v26.history().nodes())
                && deep.history().transfers().equals(v26.history().transfers())
                && deep.history().waterTransfers().equals(v26.history().waterTransfers())
                && deep.history().solidBalance().equals(v26.history().solidBalance())
                && deep.history().waterBalance().equals(v26.history().waterBalance())
                && deep.history().planFingerprint().equals(v26.history().planFingerprint()),
                "uniform4 exactly reproduces the v26 physical history apart from identity");
        check(!deep.fingerprint().equals(v26.fingerprint()), "experimental and v26 identities remain separate");
        check(!V5S1SceneGenerator.isSupportedModel(V5S1HeterogeneousFailureLayer.MODEL), "no supported-model promotion");
        rejects(() -> V5S1SceneGenerator.generateModel(V5S1HeterogeneousFailureLayer.MODEL, request),
                "no supported dispatch promotion");
        System.out.println("V34_NUMERIC_OK checks=" + checks
                + " model_admitted=false actual_world=false client=false calibrated=false");
    }

    /** Expectations are derived here from inherited inputs, never from the new failure helper. */
    private static double expectedDepth(V5S1SceneRequest request, Node node, Layer layer) {
        return switch (layer) {
            case UNIFORM_SHALLOW_CONTROL -> 1;
            case UNIFORM_DEEP_CONTROL -> 4;
            case INHERITED_LITHOLOGY -> V5S1Lithology.at(request.seed(), node.xMetres(), node.zMetres())
                    == V5S1Lithology.RESISTANT_GRANITE ? 1 : 4;
            case INHERITED_BAND -> 1 + 3 * (V5S1InheritedWeakBand.create(request)
                    .streamMultiplierAt(node.xMetres(), node.zMetres()) - 1);
        };
    }

    private static void requireInputs(V5S1SceneRequest request, Mesh mesh, Layer layer,
                                      SparseDryBedrockSlopeFailure failure, SparseDryBedrockSlopeFailure original) {
        check(failure.parameters().equals(original.parameters())
                && failure.strengthsByNodeId().equals(original.strengthsByNodeId())
                && failure.releasePolicy() == original.releasePolicy(), layer + " preserves strength, release policy and budget");
        check(failure.basalYByNodeId().size() == mesh.nodes().size(), layer + " exact inventory coverage");
        int shallow = 0, deep = 0, intermediate = 0;
        for (Node node : mesh.nodes()) {
            double depth = expectedDepth(request, node, layer);
            check(depth >= 1 && depth <= 4 && failure.basalYByNodeId().get(node.id()) == node.bedrockYMetres() - depth,
                    layer + " absolute initial source base at " + node.id());
            if (depth == 1) shallow++; else if (depth == 4) deep++; else intermediate++;
        }
        if (layer == Layer.INHERITED_LITHOLOGY) check(shallow > 0 && deep > 0 && intermediate == 0,
                "both inherited lithology domains contribute exact endpoint depths");
        if (layer == Layer.INHERITED_BAND) check(shallow > 0 && intermediate > 0,
                "rejected band still contains an actual heterogeneous input inventory");
    }

    private static void requireExecutedHistory(V5S1SceneRequest request, Mesh mesh, Layer layer, Result history) {
        var plan = V5S1SceneGenerator.plan(request);
        check(history.meshFingerprint().equals(mesh.fingerprint()) && history.planFingerprint().equals(plan.fingerprint())
                && history.history().size() == 4, layer + " exact mesh and four-stage chronology");
        requireDrainage(mesh, history.initialNodes());
        for (int i = 0; i < history.history().size(); i++) {
            var epoch = history.history().get(i);
            check(epoch.complete() && epoch.epochId().equals(plan.epochs().get(i).id())
                    && epoch.executedYears() == plan.epochs().get(i).durationYears(), layer + " complete fixed epoch " + i);
            requireDrainage(mesh, epoch.before());
            requireDrainage(mesh, epoch.after());
            check(epoch.before().stream().allMatch(n -> n.retainedRunoffCubicMetres() == 0)
                    && epoch.after().stream().allMatch(n -> n.retainedRunoffCubicMetres() == 0),
                    layer + " no stored runoff in epoch " + i);
        }
    }

    /** Strictly descending reachability to an explicitly supported external water face. */
    private static void requireDrainage(Mesh mesh, List<NodeState> states) {
        var neighbors = new HashMap<String, Set<String>>();
        for (Edge edge : mesh.edges()) connect(neighbors, edge.a(), edge.b());
        for (var edge : mesh.routingOnlyEdges()) connect(neighbors, edge.a(), edge.b());
        var byId = new HashMap<String, NodeState>();
        states.forEach(n -> byId.put(n.id(), n));
        var drained = new HashSet<String>();
        var ordered = new ArrayList<>(states);
        ordered.sort(Comparator.comparingDouble(NodeState::surfaceYMetres).thenComparing(NodeState::id));
        for (NodeState node : ordered) {
            boolean external = mesh.ports().stream().anyMatch(p -> p.allowWaterExport()
                    && p.inside().nodeId().equals(node.id()) && p.externalSurfaceYMetres() < node.surfaceYMetres());
            boolean downstream = neighbors.getOrDefault(node.id(), Set.of()).stream()
                    .anyMatch(id -> drained.contains(id) && byId.get(id).surfaceYMetres() < node.surfaceYMetres());
            check(external || downstream, "strict downhill outlet path from " + node.id());
            drained.add(node.id());
        }
        check(drained.size() == mesh.nodes().size(), "complete drainage covers all control volumes");
    }

    /** Replay bedrock debits in execution order against independently derived fixed absolute bases. */
    private static void requireLedgerInventories(V5S1SceneRequest request, Mesh mesh, Layer layer, Result history) {
        var nodes = new HashMap<String, Node>();
        mesh.nodes().forEach(n -> nodes.put(n.id(), n));
        var cuts = new HashMap<String, Double>();
        var releases = new HashMap<String, Double>();
        int failureEvents = 0;
        for (var epoch : history.history()) {
            var beforeById = new HashMap<String, NodeState>();
            epoch.before().forEach(n -> beforeById.put(n.id(), n));
            var epochReleases = new HashMap<String, Double>();
            for (Transfer transfer : history.transfers()) {
                if (!transfer.epochId().equals(epoch.epochId())) continue;
                String id = switch (transfer.kind()) {
                    case REGOLITH_PRODUCTION -> transfer.toId();
                    case BEDROCK_DETACHMENT, BEDROCK_SLOPE_FAILURE -> transfer.fromId();
                    default -> null;
                };
                if (id == null) continue;
                Node node = nodes.get(id);
                double depth = expectedDepth(request, node, layer);
                double base = node.bedrockYMetres() - depth;
                double before = node.bedrockYMetres() - cuts.getOrDefault(id, 0.0) / node.areaSquareMetres();
                if (transfer.kind() == TransferKind.BEDROCK_SLOPE_FAILURE) {
                    failureEvents++;
                    double available = Math.max(0, before - base) * node.areaSquareMetres();
                    check(transfer.solidCubicMetres() > 0 && transfer.solidCubicMetres() <= available + node.areaSquareMetres() * 1e-9,
                            layer + " failure cannot overdraw remaining source at " + id);
                    double released = releases.merge(id, transfer.solidCubicMetres(), Double::sum);
                    epochReleases.merge(id, transfer.solidCubicMetres(), Double::sum);
                    check(released / node.areaSquareMetres() <= depth + 1e-9,
                            layer + " cumulative failure inventory at " + id);
                }
                cuts.merge(id, transfer.solidCubicMetres(), Double::sum);
            }
            for (NodeState after : epoch.after()) {
                Node node = nodes.get(after.id());
                double cut = cuts.getOrDefault(after.id(), 0.0);
                double tolerance = Math.max(1e-7, Math.abs(cut) * 1e-8);
                check(Math.abs((node.bedrockYMetres() - after.bedrockYMetres()) * node.areaSquareMetres() - cut) <= tolerance,
                        layer + " independent per-epoch bedrock ledger at " + after.id());
                if (epoch.epochId().equals("terminal-dry-debris-adjustment")) {
                    double base = node.bedrockYMetres() - expectedDepth(request, node, layer);
                    double beforeRock = beforeById.get(node.id()).bedrockYMetres();
                    double released = epochReleases.getOrDefault(node.id(), 0.0);
                    check(released / node.areaSquareMetres() <= Math.max(0, beforeRock - base) + 1e-9,
                            layer + " warm incision is debited before the finite failure inventory at " + node.id());
                    check(Math.abs((beforeRock - after.bedrockYMetres()) * node.areaSquareMetres() - released) <= tolerance,
                            layer + " dry-epoch bedrock drop equals its failure ledger at " + node.id());
                }
            }
        }
        check(failureEvents > 0 && !releases.isEmpty(), layer + " inventory is exercised by actual failure transfers");
    }

    private static void requireIndependentBalances(V5S1SceneRequest request, Mesh mesh, Result history) {
        double initial = 0, detached = 0, sediment = 0, mobile = 0, retained = 0;
        for (Node n : mesh.nodes()) {
            NodeState end = history.node(n.id());
            initial += n.areaSquareMetres() * n.sedimentBulkThicknessMetres() * (1 - n.porosity());
            detached += (n.bedrockYMetres() - end.bedrockYMetres()) * n.areaSquareMetres();
            sediment += n.areaSquareMetres() * end.sedimentBulkThicknessMetres() * (1 - n.porosity());
            mobile += end.mobileSolidCubicMetres(); retained += end.retainedRunoffCubicMetres();
        }
        double exported = history.transfers().stream().filter(t -> t.kind() == TransferKind.BOUNDARY_EXPORT)
                .mapToDouble(Transfer::solidCubicMetres).sum();
        double supplied = history.transfers().stream().filter(t -> t.kind() == TransferKind.BOUNDARY_IMPORT)
                .mapToDouble(Transfer::solidCubicMetres).sum();
        check(supplied == 0 && mesh.ports().stream().allMatch(p -> p.sourceSolidCubicMetres() == 0
                && p.inflowWaterCubicMetresPerSecond() == 0), "closed external source controls");
        double solidTolerance = Math.max(1e-6, detached * 1e-8);
        check(Math.abs(initial + detached + supplied - sediment - mobile - exported) <= solidTolerance,
                "independent geometric solid inventory closes");
        check(Math.abs(history.solidBalance().detachedBedrockCubicMetres() - detached) <= solidTolerance
                && Math.abs(history.solidBalance().finalSedimentCubicMetres() - sediment) <= solidTolerance
                && Math.abs(history.solidBalance().exportedCubicMetres() - exported) <= solidTolerance,
                "reported solid quantities match independent geometry and boundary ledger");
        double rain = 0, runoff = 0, nonRunoff = 0;
        for (var epoch : V5S1SceneGenerator.plan(request).epochs()) for (Node n : mesh.nodes()) {
            double volume = n.areaSquareMetres() * n.rainfallMetresPerYear() * epoch.rainfallMultiplier() * epoch.durationYears();
            rain += volume; runoff += volume * n.runoffFraction(); nonRunoff += volume * (1 - n.runoffFraction());
        }
        double waterTolerance = Math.max(1e-6, rain * 1e-8);
        var water = history.waterBalance();
        check(retained == 0 && water.boundaryInflowCubicMetres() == 0
                && Math.abs(water.rainfallCubicMetres() - rain) <= waterTolerance
                && Math.abs(water.runoffCubicMetres() - runoff) <= waterTolerance
                && Math.abs(water.nonRunoffCubicMetres() - nonRunoff) <= waterTolerance
                && Math.abs(water.outletExportCubicMetres() - runoff) <= waterTolerance
                && Math.abs(rain - nonRunoff - water.outletExportCubicMetres() - retained) <= waterTolerance,
                "independent forcing integration and downhill water export close");
    }

    private static void requireStableSediment(String from, String to, double distance, Result history, String label) {
        NodeState a = history.node(from), b = history.node(to);
        NodeState donor = a.surfaceYMetres() >= b.surfaceYMetres() ? a : b;
        check(donor.sedimentBulkThicknessMetres() <= 1e-7
                || Math.abs(a.surfaceYMetres() - b.surfaceYMetres()) - .7 * distance <= 1e-7 + 1e-10,
                label + " stable loose sediment");
    }

    private static void requireSamePrefix(Result a, Result b) {
        var ids = new HashSet<String>();
        for (var epoch : a.history()) {
            boolean failure = a.transfers().stream().anyMatch(t -> t.epochId().equals(epoch.epochId())
                    && t.kind() == TransferKind.BEDROCK_SLOPE_FAILURE)
                    || b.transfers().stream().anyMatch(t -> t.epochId().equals(epoch.epochId())
                    && t.kind() == TransferKind.BEDROCK_SLOPE_FAILURE);
            if (failure) break;
            ids.add(epoch.epochId());
        }
        var prefixA = a.transfers().stream().filter(t -> ids.contains(t.epochId())).toList();
        var prefixB = b.transfers().stream().filter(t -> ids.contains(t.epochId())).toList();
        check(!ids.isEmpty() && prefixA.equals(prefixB)
                && prefixA.stream().anyMatch(t -> t.kind() == TransferKind.BEDROCK_DETACHMENT)
                && prefixA.stream().anyMatch(t -> t.kind() == TransferKind.REGOLITH_PRODUCTION),
                "exact active incision/regolith transfer prefix before any failure");
        for (int i = 0; i < ids.size(); i++) check(a.history().get(i).before().equals(b.history().get(i).before())
                && a.history().get(i).after().equals(b.history().get(i).after()), "exact pre-failure physical states");
    }

    private record Difference(double maximumRockDifference, double maximumSurfaceDifference,
                               int largestMetreComponent, int largestFloorComponent) {}

    private static Difference difference(V5S1Scene active, V5S1Scene control,
                                         List<V5S1BlockColumn> mapped, List<V5S1BlockColumn> controlMapped, String name) {
        int width = V5S1BlockMapper.extentBlocks(active.request().width(), active.request().cellSizeMetres()) + 1;
        int depth = V5S1BlockMapper.extentBlocks(active.request().depth(), active.request().cellSizeMetres()) + 1;
        boolean[] metre = new boolean[width * depth], floor = new boolean[metre.length];
        double maxRock = 0, maxSurface = 0, minRock = Double.POSITIVE_INFINITY, maxSignedRock = Double.NEGATIVE_INFINITY;
        int floorRock = 0, floorSurface = 0, witness = -1;
        for (int i = 0; i < metre.length; i++) {
            int x = i % width, z = i / width;
            var a = active.reconstruction().finalField().sample(x, z);
            var b = control.reconstruction().finalField().sample(x, z);
            double dr = a.bedrockYMetres() - b.bedrockYMetres(), ds = a.surfaceYMetres() - b.surfaceYMetres();
            if (Math.abs(dr) > maxRock) { maxRock = Math.abs(dr); witness = i; }
            maxSurface = Math.max(maxSurface, Math.abs(ds)); minRock = Math.min(minRock, dr); maxSignedRock = Math.max(maxSignedRock, dr);
            boolean rock = mapped.get(i).bedrockTopY() != controlMapped.get(i).bedrockTopY();
            boolean surface = mapped.get(i).surfaceY() != controlMapped.get(i).surfaceY();
            if (rock) floorRock++; if (surface) floorSurface++;
            floor[i] = rock || surface; metre[i] = Math.abs(dr) > 1 || Math.abs(ds) > 1;
        }
        int largestMetre = largestComponent(metre, width, depth), largestFloor = largestComponent(floor, width, depth);
        System.out.println("V34_GEOMETRY control=" + name + " max_abs_bedrock_m=" + maxRock
                + " max_abs_surface_m=" + maxSurface + " min_signed_bedrock_m=" + minRock
                + " max_signed_bedrock_m=" + maxSignedRock + " floor_bedrock_columns=" + floorRock
                + " floor_surface_columns=" + floorSurface + " largest_gt1m_component=" + largestMetre
                + " largest_floor_component=" + largestFloor + " witness_local="
                + (witness < 0 ? "none" : witness % width + ":" + witness / width));
        return new Difference(maxRock, maxSurface, largestMetre, largestFloor);
    }

    private static int largestComponent(boolean[] mask, int width, int depth) {
        boolean[] seen = new boolean[mask.length]; int largest = 0;
        for (int i = 0; i < mask.length; i++) if (mask[i] && !seen[i]) {
            var queue = new ArrayDeque<Integer>(); queue.add(i); seen[i] = true; int count = 0;
            while (!queue.isEmpty()) {
                int p = queue.remove(); count++; int x = p % width, z = p / width;
                for (int n : new int[]{x > 0 ? p - 1 : -1, x + 1 < width ? p + 1 : -1,
                        z > 0 ? p - width : -1, z + 1 < depth ? p + width : -1})
                    if (n >= 0 && mask[n] && !seen[n]) { seen[n] = true; queue.add(n); }
            }
            largest = Math.max(largest, count);
        }
        return largest;
    }

    private static void export(Path path, V5S1SceneRequest request, Map<Layer, V5S1Scene> scenes) throws IOException {
        int maxX = V5S1BlockMapper.extentBlocks(request.width(), request.cellSizeMetres());
        int maxZ = V5S1BlockMapper.extentBlocks(request.depth(), request.cellSizeMetres());
        try (var out = Files.newBufferedWriter(path)) {
            out.write("x_m\tz_m\tlithology_bedrock_m\tlithology_surface_m\tuniform1_bedrock_m\tuniform1_surface_m"
                    + "\tuniform4_bedrock_m\tuniform4_surface_m\trejected_band_bedrock_m\trejected_band_surface_m\n");
            for (int z = 0; z <= maxZ; z++) for (int x = 0; x <= maxX; x++) {
                out.write(x + "\t" + z);
                for (Layer layer : List.of(Layer.INHERITED_LITHOLOGY, Layer.UNIFORM_SHALLOW_CONTROL,
                        Layer.UNIFORM_DEEP_CONTROL, Layer.INHERITED_BAND)) {
                    var point = scenes.get(layer).reconstruction().finalField().sample(x, z);
                    out.write("\t" + point.bedrockYMetres() + "\t" + point.surfaceYMetres());
                }
                out.newLine();
            }
        }
        System.out.println("V34_HEIGHTFIELD path=" + path.toAbsolutePath() + " columns=" + (maxX + 1) * (maxZ + 1));
    }

    private static void requireSamePorts(Mesh a, Mesh b) {
        check(a.ports().size() == b.ports().size(), "same boundary port count");
        for (int i = 0; i < a.ports().size(); i++) {
            var p = a.ports().get(i); var q = b.ports().get(i);
            check(p.id().equals(q.id()) && p.supportEvidence().equals(q.supportEvidence())
                    && p.inside().equals(q.inside()) && p.outside().equals(q.outside()) && p.mode() == q.mode()
                    && p.externalSurfaceYMetres() == q.externalSurfaceYMetres()
                    && p.inflowWaterCubicMetresPerSecond() == q.inflowWaterCubicMetresPerSecond()
                    && p.allowWaterExport() == q.allowWaterExport() && p.allowSolidExport() == q.allowSolidExport()
                    && p.sourceSolidCubicMetres() == q.sourceSolidCubicMetres()
                    && p.sourceDeliveryCubicMetresPerYear() == q.sourceDeliveryCubicMetresPerYear()
                    && p.exportTransportConcentration() == q.exportTransportConcentration(), "same physical boundary port");
        }
    }

    private static byte[] encodedExperiment(V5S1Scene scene) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(bytes)) {
            var r = scene.request();
            out.writeInt(0x47563531); out.writeUTF(V5S1HeterogeneousFailureLayer.MODEL);
            out.writeLong(r.seed()); out.writeInt(r.width()); out.writeInt(r.depth());
            out.writeDouble(r.cellSizeMetres()); out.writeDouble(r.baseElevationMetres());
            out.writeDouble(r.rainfallMetresPerYear()); out.writeDouble(r.durationYears());
            out.writeInt(r.outletX()); out.writeInt(r.outletZ()); out.writeUTF(scene.fingerprint());
        }
        return bytes.toByteArray();
    }

    private static double failureVolume(Result history) {
        return history.transfers().stream().filter(t -> t.kind() == TransferKind.BEDROCK_SLOPE_FAILURE)
                .mapToDouble(Transfer::solidCubicMetres).sum();
    }

    private static void connect(Map<String, Set<String>> graph, String a, String b) {
        graph.computeIfAbsent(a, key -> new HashSet<>()).add(b);
        graph.computeIfAbsent(b, key -> new HashSet<>()).add(a);
    }

    @FunctionalInterface private interface CheckedAction { void run() throws Exception; }
    private static void rejects(CheckedAction action, String reason) throws Exception {
        try { action.run(); } catch (IllegalArgumentException | IllegalStateException | IOException expected) { checks++; return; }
        throw new AssertionError("v34 NO_GO: " + reason);
    }

    private static void check(boolean ok, String reason) {
        checks++;
        if (!ok) throw new AssertionError("v34 NO_GO: " + reason);
    }
}
