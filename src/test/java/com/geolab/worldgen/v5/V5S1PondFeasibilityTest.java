package com.geolab.worldgen.v5;

import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.natural.SparseFinalHydrology;
import com.geolab.worldgen.natural.SparseFinalWaterVoxelPlan;
import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.natural.SparseSingleBasinReservoir;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import static com.geolab.worldgen.natural.SparseLandscapeEvolution.*;

/** Bounded diagnostic only: does not promote a pond, change production inputs or waive C1. */
public final class V5S1PondFeasibilityTest {
    private V5S1PondFeasibilityTest() {}

    public static void main(String[] args) throws Exception {
        var request = V5S1SceneRequest.defaultScene(73);
        Mesh mesh = call("initialMesh", new Class<?>[]{V5S1SceneRequest.class}, request);
        Plan plan = call("plan", new Class<?>[]{V5S1SceneRequest.class}, request);
        var baseline = V5S1SceneGenerator.generate(request);
        V5S1Checks.requireC1(baseline);
        var forcing = new V5S1SnowSnapshot.Forcing(.06, 10, 4, request.baseElevationMetres(),
                -.0065, 2, .003, 300, Math.PI / 2, .6, 16);
        var snow = V5S1SnowSnapshot.compile(request, baseline.history().fingerprint(),
                baseline.reconstruction().finalField(), forcing, V5S1SnowSnapshot.Limits.development());
        var rainy = new V5S1Scene(request, baseline.columns(), baseline.history(), baseline.reconstruction(), snow);
        V5S1Checks.requireC1(rainy);
        var water = V5S1FinalWater.solve(rainy);
        water.requireComplete();
        var nativeWater = SparseFinalWaterVoxelPlan.compile(water, new StagedMetrePatch.Bounds(0, 0, 256, 256),
                new SparseFinalWaterVoxelPlan.Limits(65_536, 1_000_000, 100_000_000)).requireComplete();
        require(snow.ledger().rainWaterEquivalentCubicMetres() > 0, "modern forcing provides finite rain");
        require(water.lakes().isEmpty(), "current v17 bed has no retained pond under finite rain");
        require(nativeWater.accounting().fullUnitVoxelCubes() == 0, "no full native-water cubes on current bed");
        System.out.println("BASELINE modernRain_m3=" + snow.ledger().rainWaterEquivalentCubicMetres()
                + " waterLedger=" + water.ledger() + " nativeAccounting=" + nativeWater.accounting());

        // A centre is the smallest interior PL support: one node and four fan triangles.
        String target = "12:8:centre";
        var byId = new HashMap<String, Node>();
        mesh.nodes().forEach(n -> byId.put(n.id(), n));
        var neighbours = new ArrayList<String>();
        for (var edge : mesh.edges()) addNeighbour(neighbours, target, edge.a(), edge.b());
        for (var edge : mesh.routingOnlyEdges()) addNeighbour(neighbours, target, edge.a(), edge.b());
        require(neighbours.size() == 4 && !mesh.boundaryNodeIds().contains(target), "four-sided interior support");
        double spill = neighbours.stream().mapToDouble(id -> byId.get(id).surfaceYMetres()).min().orElseThrow();
        double floor = spill - 3;
        var nodes = new ArrayList<Node>();
        for (var node : mesh.nodes()) nodes.add(node.id().equals(target)
                ? new Node(node.id(), node.xMetres(), node.zMetres(), node.areaSquareMetres(), floor,
                        node.sedimentBulkThicknessMetres(), node.porosity(), node.rainfallMetresPerYear(),
                        node.runoffFraction(), node.parameters()) : node);
        var candidate = new Mesh(mesh.context(), nodes, mesh.edges(), mesh.boundaryNodeIds(), mesh.ports(),
                mesh.disjointAreaEvidence(), mesh.completeExteriorSupport(), mesh.completeBoundaryEvidence(),
                mesh.routingOnlyEdges());
        require(mesh.nodes().stream().filter(n -> !n.equals(candidate.nodes().stream()
                        .filter(c -> c.id().equals(n.id())).findFirst().orElseThrow())).count() == 1,
                "only the single declared inherited bedrock input changes");
        double capacity = 0;
        List<SparseHistoryReconstruction.Triangle> triangles = call("triangles",
                new Class<?>[]{V5S1SceneRequest.class}, request);
        int changedTriangles = 0;
        for (var triangle : triangles) {
            if (!List.of(triangle.a(), triangle.b(), triangle.c()).contains(target)) continue;
            changedTriangles++;
            capacity += SparseFinalHydrology.triangleWaterVolume(point(byId.get(triangle.a()), target, floor),
                    point(byId.get(triangle.b()), target, floor), point(byId.get(triangle.c()), target, floor), spill);
        }
        require(changedTriangles == 4 && capacity > 0, "genuine finite PL capacity below the first spill saddle");
        var regolith = V5S1SceneGenerator.class.getDeclaredMethod("regolith", V5S1SceneRequest.class, Mesh.class);
        var talus = V5S1SceneGenerator.class.getDeclaredMethod("talus", Mesh.class);
        var failure = V5S1SceneGenerator.class.getDeclaredMethod("dryFailure", V5S1SceneRequest.class, Mesh.class);
        regolith.setAccessible(true); talus.setAccessible(true); failure.setAccessible(true);
        var history = SparseLandscapeEvolution.evolveWithRegolithTalusAndDryFailure(candidate, plan,
                (com.geolab.worldgen.natural.SparseRegolithProduction) regolith.invoke(null, request, candidate),
                (com.geolab.worldgen.natural.SparseTalusRelaxation) talus.invoke(null, candidate),
                (com.geolab.worldgen.natural.SparseDryBedrockSlopeFailure) failure.invoke(null, request, candidate));
        history.requireComplete();
        var columns = new ArrayList<V5S1Scene.Column>();
        var initial = new HashMap<String, Node>(); candidate.nodes().forEach(n -> initial.put(n.id(), n));
        for (int z = 0; z < request.depth(); z++) for (int x = 0; x < request.width(); x++)
            addColumn(columns, initial, history, x + ":" + z, x, z);
        for (int z = 0; z < request.depth() - 1; z++) for (int x = 0; x < request.width() - 1; x++)
            addColumn(columns, initial, history, x + ":" + z + ":centre", x, z);
        var scene = new V5S1Scene(request, columns, history,
                SparseHistoryReconstruction.freeze(candidate, plan, history, triangles));
        var check = V5S1Checks.class.getDeclaredMethod("requireC1", V5S1Scene.class, Mesh.class, Plan.class);
        check.setAccessible(true);
        String rejection = null;
        try { check.invoke(null, scene, candidate, plan); }
        catch (InvocationTargetException expected) { rejection = expected.getCause().getMessage(); }
        require("C1: ponding requires unsupported lake hydraulics".equals(rejection), "full C1 decisively rejects inherited pond history");
        require(history.waterBalance().retainedRunoffCubicMetres() > 0, "history actually accumulates unsupported runoff");
        System.out.println("POND_FEASIBILITY_BLOCKED target=" + target + " x_m=" + byId.get(target).xMetres()
                + " z_m=" + byId.get(target).zMetres() + " lowering_m=" + (byId.get(target).surfaceYMetres() - floor)
                + " initialFloor_m=" + floor + " initialSpill_m=" + spill + " initialCapacity_m3=" + capacity
                + " controlArea_m2=" + byId.get(target).areaSquareMetres()
                + " selfRunoff_m3_per_year=" + byId.get(target).areaSquareMetres() * .8 * .55
                + " retainedHistory_m3=" + history.waterBalance().retainedRunoffCubicMetres()
                + " finalTargetSurface_m=" + history.node(target).surfaceYMetres()
                + " rejection=" + rejection + " modernCandidateSolveSkipped=true calibrated=false native_world=false");
        if (List.of(args).contains("--reservoir")) reservoirDiagnostic(request, candidate, plan, triangles, target,
                List.of(args).contains("--linear-capacity"));
    }

    private static void reservoirDiagnostic(V5S1SceneRequest request, Mesh candidate, Plan plan,
                                             List<SparseHistoryReconstruction.Triangle> triangles,
                                             String focus, boolean linearCapacity) throws Exception {
        var nodes = new java.util.TreeMap<String, Node>();
        var adjacent = new java.util.TreeMap<String, java.util.SortedSet<String>>();
        for (var node : candidate.nodes()) {
            nodes.put(node.id(), node); adjacent.put(node.id(), new java.util.TreeSet<>());
        }
        for (var edge : candidate.edges()) connect(adjacent, edge.a(), edge.b());
        for (var edge : candidate.routingOnlyEdges()) connect(adjacent, edge.a(), edge.b());
        System.out.println("RESERVOIR_FOCUS id=" + focus + " surface_m=" + nodes.get(focus).surfaceYMetres());
        double minimum = Double.POSITIVE_INFINITY;
        var minima = new ArrayList<String>();
        for (String id : adjacent.get(focus)) {
            double height = nodes.get(id).surfaceYMetres();
            System.out.println("RESERVOIR_FOCUS_NEIGHBOUR id=" + id + " surface_m=" + height);
            if (height < minimum) { minimum = height; minima.clear(); minima.add(id); }
            else if (Double.compare(height, minimum) == 0) minima.add(id);
        }
        require(adjacent.get(focus).size() == 4 && minimum > nodes.get(focus).surfaceYMetres(),
                "unchanged candidate has exactly its one-node initial lower-star component");
        System.out.println("RESERVOIR_MINIMUM_FRONTIER ids=" + minima + " surface_m=" + minimum
                + " unique=" + (minima.size() == 1));
        if (minima.size() == 1) {
            String sill = minima.getFirst(); int lower = 0;
            double tolerance = Math.max(1, Math.abs(minimum)) * 1e-12;
            for (String id : adjacent.get(sill)) {
                if (id.equals(focus) || !(nodes.get(id).surfaceYMetres() < minimum - tolerance)) continue;
                lower++;
                System.out.println("RESERVOIR_LOWER_OUTSIDE_NEIGHBOUR sill=" + sill + " id=" + id
                        + " surface_m=" + nodes.get(id).surfaceYMetres());
            }
            System.out.println("RESERVOIR_LOWER_OUTSIDE_COUNT sill=" + sill + " count=" + lower);
        }
        receiverRouteDiagnostic(candidate, nodes, focus, "14:8");
        SparseSingleBasinReservoir.Configuration reservoir;
        try {
            reservoir = SparseSingleBasinReservoir.bind(candidate, triangles, focus, "13:8", "14:8",
                    "Uncalibrated diagnostic only: unchanged one-node inherited depression, nominated initial east sill/receiver",
                    new SparseSingleBasinReservoir.Limits(triangles.size(), 96, 1e-10));
            if (linearCapacity) reservoir = reservoir.withLinearCapacityEvolution();
        } catch (IllegalArgumentException refused) {
            System.out.println("RESERVOIR_ADMISSION_REFUSED stage=bind reason=" + refused.getMessage()
                    + " coupled_execution_complete=false");
            return;
        }
        com.geolab.worldgen.natural.SparseRegolithProduction regolith = call("regolith",
                new Class<?>[]{V5S1SceneRequest.class, Mesh.class}, request, candidate);
        com.geolab.worldgen.natural.SparseTalusRelaxation talus = call("talus", new Class<?>[]{Mesh.class}, candidate);
        com.geolab.worldgen.natural.SparseDryBedrockSlopeFailure failure = call("dryFailure",
                new Class<?>[]{V5S1SceneRequest.class, Mesh.class}, request, candidate);
        var result = SparseLandscapeEvolution.evolveWithRegolithTalusDryFailureAndReservoir(
                candidate, plan, regolith, talus, failure, reservoir);
        for (var epoch : result.history())
            System.out.println("RESERVOIR_EXECUTED_EPOCH id=" + epoch.epochId()
                    + " years=" + epoch.executedYears() + " accepted_steps=" + epoch.acceptedSteps()
                    + " complete=" + epoch.complete());
        System.out.println("RESERVOIR_ACCEPTED_PROGRESS steps=" + result.acceptedSteps()
                + " reservoir_receipts=" + result.reservoirSteps().size()
                + " retained_m3=" + result.waterBalance().retainedRunoffCubicMetres()
                + " water_residual_m3=" + result.waterBalance().residualCubicMetres()
                + " solid_residual_m3=" + result.solidBalance().residualCubicMetres());
        if (result.status() != Status.COMPLETE) {
            System.out.println("RESERVOIR_ADMISSION_REFUSED stage=trial reason=" + result.unknownReason()
                    + " detail=" + result.detail() + " coupled_execution_complete=false");
            result.requireComplete();
        }
        result.requireComplete();
        require(result.regolithModel().orElseThrow().fingerprint().equals(regolith.fingerprint()), "same regolith identity");
        require(result.talusModel().orElseThrow().fingerprint().equals(talus.fingerprint()), "same talus identity");
        require(result.dryBedrockFailureModel().orElseThrow().fingerprint().equals(failure.fingerprint()), "same failure identity");
        require(result.reservoirModel().orElseThrow().fingerprint().equals(reservoir.fingerprint()), "same reservoir identity");
        require(result.meshFingerprint().equals(candidate.fingerprint()) && result.planFingerprint().equals(plan.fingerprint()),
                "unchanged candidate and four-stage chronology");
        require(!result.reservoirSteps().isEmpty(), "completed coupling has actual accepted reservoir steps");
        double stored = 0;
        for (var step : result.reservoirSteps()) {
            double tolerance = Math.max(1, step.priorStoredCubicMetres() + step.inputCubicMetres()) * 1e-8;
            require(Math.abs(step.priorStoredCubicMetres() - stored) <= tolerance, "reservoir stock continuity");
            require(Math.abs(step.priorStoredCubicMetres() + step.inputCubicMetres()
                    - step.storedCubicMetres() - step.spillCubicMetres()) <= tolerance, "finite step water balance");
            stored = step.storedCubicMetres();
        }
        require(Math.abs(result.waterBalance().retainedRunoffCubicMetres() - stored)
                <= Math.max(1, stored) * 1e-8, "final reservoir stock equals actual retained water");
        require(Math.abs(result.waterBalance().residualCubicMetres())
                <= Math.max(1, result.waterBalance().rainfallCubicMetres()) * 1e-8, "history water balance");
        require(Math.abs(result.solidBalance().residualCubicMetres())
                <= Math.max(1, result.solidBalance().detachedBedrockCubicMetres()) * 1e-8, "history solid balance");
        var columns = new ArrayList<V5S1Scene.Column>();
        var initial = new HashMap<String, Node>(nodes);
        for (int z = 0; z < request.depth(); z++) for (int x = 0; x < request.width(); x++)
            addColumn(columns, initial, result, x + ":" + z, x, z);
        for (int z = 0; z < request.depth() - 1; z++) for (int x = 0; x < request.width() - 1; x++)
            addColumn(columns, initial, result, x + ":" + z + ":centre", x, z);
        var scene = new V5S1Scene(request, columns, result,
                SparseHistoryReconstruction.freeze(candidate, plan, result, triangles));
        var check = V5S1Checks.class.getDeclaredMethod("requireC1", V5S1Scene.class, Mesh.class, Plan.class);
        check.setAccessible(true);
        String rejection = null;
        try { check.invoke(null, scene, candidate, plan); }
        catch (InvocationTargetException expected) { rejection = expected.getCause().getMessage(); }
        require(stored > 0 && "C1: ponding requires unsupported lake hydraulics".equals(rejection),
                "current C1 positive-stock refusal remains unchanged even after completed coupling");
        System.out.println("RESERVOIR_COUPLING_DIAGNOSTIC_COMPLETE steps=" + result.reservoirSteps().size()
                + " retained_m3=" + stored + " c1Rejection=" + rejection
                + " scalar_linear_capacity=" + linearCapacity
                + " s1_acceptance=false calibrated=false native_world=false");
    }

    private record RouteCandidate(String other, String key, String kind, double surface,
                                  double distance, double slope) {}

    /** Reports the legacy incremental refusal, then follows only a unique global maximum. */
    private static void receiverRouteDiagnostic(Mesh mesh, java.util.Map<String, Node> nodes,
                                                String focus, String receiver) {
        final double epsilon = 1e-12;
        var visited = new java.util.HashSet<String>();
        String at = receiver;
        for (int step = 0; step < mesh.nodes().size(); step++) {
            if (at.equals(focus) || !visited.add(at)) {
                System.out.println("RESERVOIR_ROUTE_STOP node=" + at + " reason=basin_reentry_or_cycle");
                return;
            }
            double surface = nodes.get(at).surfaceYMetres();
            double tolerance = epsilon * Math.max(1, Math.abs(surface));
            var candidates = new ArrayList<RouteCandidate>();
            // Configuration builds routeNeighbours from physical edges, then routing-only edges.
            for (var edge : mesh.edges()) {
                String other = edge.a().equals(at) ? edge.b() : edge.b().equals(at) ? edge.a() : null;
                addRouteCandidate(candidates, nodes, focus, other, "physical", edge.distanceMetres(), surface, tolerance);
            }
            for (var edge : mesh.routingOnlyEdges()) {
                String other = edge.a().equals(at) ? edge.b() : edge.b().equals(at) ? edge.a() : null;
                addRouteCandidate(candidates, nodes, focus, other, "routingOnly", edge.distanceMetres(), surface, tolerance);
            }
            for (var port : mesh.ports()) {
                if (!port.inside().nodeId().equals(at) || port.mode() != BoundaryMode.SUPPORTED
                        || !port.allowWaterExport()) continue;
                double drop = surface - port.externalSurfaceYMetres();
                if (!(drop > tolerance)) continue;
                double distance = Math.hypot(port.inside().xMetres() - port.outside().xMetres(),
                        port.inside().zMetres() - port.outside().zMetres());
                candidates.add(new RouteCandidate(null, "port/" + port.id(), "port",
                        port.externalSurfaceYMetres(), distance, drop / distance));
            }
            System.out.println("RESERVOIR_ROUTE_NODE step=" + step + " id=" + at + " surface_m=" + surface);
            double maximum = candidates.stream().mapToDouble(RouteCandidate::slope).max().orElse(Double.NEGATIVE_INFINITY);
            int maximumCount = 0;
            for (int i = 0; i < candidates.size(); i++) {
                var candidate = candidates.get(i);
                if (maximum - candidate.slope() <= epsilon) maximumCount++;
                System.out.println("RESERVOIR_ROUTE_CANDIDATE order=" + i + " kind=" + candidate.kind()
                        + " key=" + candidate.key() + " surface_m=" + candidate.surface()
                        + " distance_m=" + candidate.distance() + " slope=" + candidate.slope()
                        + " slope_hex=" + Double.toHexString(candidate.slope()));
            }
            System.out.println("RESERVOIR_ROUTE_GLOBAL_MAX node=" + at + " slope=" + maximum
                    + " tieCount=" + maximumCount + " epsilon=" + epsilon);
            RouteCandidate legacyBest = null;
            for (int i = 0; i < candidates.size(); i++) {
                var candidate = candidates.get(i);
                if (legacyBest == null || candidate.slope() > legacyBest.slope() + epsilon) legacyBest = candidate;
                else if (Math.abs(candidate.slope() - legacyBest.slope()) <= epsilon) {
                    boolean nonmaximum = maximum - Math.max(legacyBest.slope(), candidate.slope()) > epsilon;
                    System.out.println("RESERVOIR_ROUTE_LEGACY_INCREMENTAL_TIE node=" + at + " order=" + i
                            + " currentKey=" + legacyBest.key() + " currentSlope=" + legacyBest.slope()
                            + " candidateKey=" + candidate.key() + " candidateSlope=" + candidate.slope()
                            + " globalMaximum=" + maximum + " globalMaximumTieCount=" + maximumCount
                            + " classification=" + (nonmaximum ? "NONMAX_TIE_BEFORE_LATER_STEEPER" : "TRUE_MAXIMAL_TIE")
                            + " legacyReason=Receiver route has an equal steepest-route tie");
                    break;
                }
            }
            if (maximumCount == 0) {
                System.out.println("RESERVOIR_ROUTE_STOP node=" + at + " reason=no_supported_descending_candidate");
                return;
            }
            if (maximumCount > 1) {
                System.out.println("RESERVOIR_ROUTE_STOP node=" + at + " reason=true_global_maximum_tie"
                        + " maximum=" + maximum + " tieCount=" + maximumCount);
                return;
            }
            RouteCandidate best = null;
            for (var candidate : candidates) if (maximum - candidate.slope() <= epsilon) best = candidate;
            require(best != null, "unique global maximum has an actual route candidate");
            System.out.println("RESERVOIR_ROUTE_SELECTED node=" + at + " key=" + best.key() + " slope=" + best.slope());
            if (best.other() == null) {
                System.out.println("RESERVOIR_ROUTE_STOP node=" + at + " reason=supported_export key=" + best.key());
                return;
            }
            at = best.other();
        }
        System.out.println("RESERVOIR_ROUTE_STOP node=" + at + " reason=node_visit_bound count=" + mesh.nodes().size());
    }

    private static void addRouteCandidate(List<RouteCandidate> candidates, java.util.Map<String, Node> nodes,
                                           String focus, String other, String kind, double distance,
                                           double surface, double tolerance) {
        if (other == null || other.equals(focus)) return;
        double height = nodes.get(other).surfaceYMetres();
        if (surface > height + tolerance)
            candidates.add(new RouteCandidate(other, "node/" + other, kind, height, distance, (surface - height) / distance));
    }

    private static void connect(java.util.Map<String, java.util.SortedSet<String>> adjacent, String a, String b) {
        adjacent.get(a).add(b); adjacent.get(b).add(a);
    }

    private static SparseFinalHydrology.Point point(Node n, String target, double floor) {
        return new SparseFinalHydrology.Point(n.xMetres(), n.zMetres(), n.id().equals(target) ? floor : n.surfaceYMetres());
    }
    private static void addColumn(List<V5S1Scene.Column> columns, HashMap<String, Node> initial,
                                  Result history, String id, int x, int z) {
        var n = history.node(id);
        columns.add(new V5S1Scene.Column(x, z, initial.get(id).bedrockYMetres(), n.bedrockYMetres(), n.sedimentBulkThicknessMetres()));
    }
    private static void addNeighbour(List<String> neighbours, String target, String a, String b) {
        if (a.equals(target)) neighbours.add(b); else if (b.equals(target)) neighbours.add(a);
    }
    @SuppressWarnings("unchecked")
    private static <T> T call(String name, Class<?>[] types, Object... args) throws Exception {
        var method = V5S1SceneGenerator.class.getDeclaredMethod(name, types);
        method.setAccessible(true); return (T) method.invoke(null, args);
    }
    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
