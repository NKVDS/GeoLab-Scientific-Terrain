package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.BoundaryMode;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.BoundaryPort;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Mesh;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Node;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Bounded inherited swale geometry; this is not a calibrated erosion model. */
final class V5S1InheritedTributaries {
    static final String VERSION = "smooth-side-swales-to-central-trunk-v1";
    private static final double AMPLITUDE_METRES = 10;
    private static final double SUPPORT_RADIUS_IN_GRID_CELLS = 3.0;
    private static final double VARIABLE_MIN_RADIUS_IN_GRID_CELLS = 1.5;
    private static final double VARIABLE_MAX_RADIUS_IN_GRID_CELLS = 3.0;
    private static final double SECOND_ORDER_AMPLITUDE_METRES = 6.0;
    private static final double CURVED_TRUNK_MAX_OFFSET_GRID_CELLS = 1.25;

    private V5S1InheritedTributaries() {}

    static double incisionsMetres(V5S1SceneRequest request, double x, double z) {
        return incisionsMetres(request, x, z, null, false);
    }

    /**
     * The optional area field is frozen on the same swale-free reference mesh.
     * It is not recomputed after any incision or landscape evolution.
     */
    static double incisionsMetres(V5S1SceneRequest request, double x, double z,
                                  Map<String, Double> referenceCatchmentArea) {
        return incisionsMetres(request, x, z, referenceCatchmentArea, false);
    }

    /**
     * Adds the v20 shallow second-order branch only when explicitly requested.
     * The branch is inherited scenario geometry, not a calibrated drainage law.
     */
    static double incisionsMetres(V5S1SceneRequest request, double x, double z,
                                  Map<String, Double> referenceCatchmentArea,
                                  boolean secondOrderBranch) {
        return incisionsMetres(request, x, z, referenceCatchmentArea, secondOrderBranch, false);
    }

    /** Adds the v21 bounded trunk bend without changing the upstream branch geometry. */
    static double incisionsMetres(V5S1SceneRequest request, double x, double z,
                                  Map<String, Double> referenceCatchmentArea,
                                  boolean secondOrderBranch, boolean curvedCentralTrunk) {
        double westStart = (request.width() - 1) * .12;
        double confluence = (request.width() - 1) * .38;
        boolean variableWidth = referenceCatchmentArea != null;
        if (x >= confluence) {
            double r = clamp((x - confluence) / (request.width() - 1 - confluence), 0, 1);
            double centreZ = centralTrunkCentreZ(request, x, curvedCentralTrunk);
            double central = 2 * AMPLITUDE_METRES * (1 - smootherstep(r));
            double incision = central * compactCrossChannel(request, z, centreZ,
                    variableWidth ? variableSupportRadius(request, x, centreZ, referenceCatchmentArea)
                            : SUPPORT_RADIUS_IN_GRID_CELLS);
            return incision + (secondOrderBranch
                    ? secondOrderBranch(request, x, z, referenceCatchmentArea, variableWidth) : 0);
        }
        double parent = incision(request, x, z, -1, westStart, confluence, referenceCatchmentArea)
                + incision(request, x, z, 1, westStart, confluence, referenceCatchmentArea);
        return parent + (secondOrderBranch
                ? secondOrderBranch(request, x, z, referenceCatchmentArea, variableWidth) : 0);
    }

    static double centralTrunkCentreZ(V5S1SceneRequest request, double x, boolean curved) {
        if (!curved) return request.outletZ();
        double confluence = (request.width() - 1) * .38;
        double span = request.width() - 1 - confluence;
        double r = clamp((x - confluence) / span, 0, 1);
        double envelope = smoothstep(r) * (1 - smoothstep(r));
        return request.outletZ() + CURVED_TRUNK_MAX_OFFSET_GRID_CELLS * envelope;
    }

    private static double incision(V5S1SceneRequest request, double x, double z, int side,
                                   double westStart, double confluence,
                                   Map<String, Double> referenceCatchmentArea) {
        double t = clamp((x - westStart) / (confluence - westStart), 0, 1);
        double along = smoothstep(t);
        double centreZ = request.outletZ() + side * (request.depth() - 1) * .24 * (1 - along);
        double envelope = smoothstep(clamp((x - westStart) / Math.max(1, westStart), 0, 1));
        double radius = referenceCatchmentArea == null ? SUPPORT_RADIUS_IN_GRID_CELLS
                : variableSupportRadius(request, x, centreZ, referenceCatchmentArea);
        return AMPLITUDE_METRES * envelope * compactCrossChannel(request, z, centreZ,
                radius);
    }

    private static double secondOrderBranch(V5S1SceneRequest request, double x, double z,
                                            Map<String, Double> referenceCatchmentArea,
                                            boolean variableWidth) {
        double start = (request.width() - 1) * .045;
        double receiver = (request.width() - 1) * .305;
        double t = clamp((x - start) / (receiver - start), 0, 1);
        if (x < start || x > receiver) return 0;
        double sourceZ = request.outletZ() - (request.depth() - 1) * .40;
        double parentT = clamp((receiver - (request.width() - 1) * .12)
                / ((request.width() - 1) * .38 - (request.width() - 1) * .12), 0, 1);
        double parentZ = request.outletZ() - (request.depth() - 1) * .24 * (1 - smoothstep(parentT));
        double centreZ = sourceZ + (parentZ - sourceZ) * smootherstep(t);
        double envelope = smoothstep(t) * (1 - smoothstep(clamp((t - .78) / .22, 0, 1)));
        double radius = variableWidth
                ? variableSupportRadius(request, x, centreZ, referenceCatchmentArea)
                : SUPPORT_RADIUS_IN_GRID_CELLS * .78;
        return SECOND_ORDER_AMPLITUDE_METRES * envelope
                * compactCrossChannel(request, z, centreZ, radius);
    }

    private static double compactCrossChannel(V5S1SceneRequest request, double z, double centreZ,
                                              double requestedSupportRadius) {
        double boundaryClearance = Math.min(centreZ, request.depth() - 1 - centreZ);
        double supportRadius = Math.min(requestedSupportRadius, boundaryClearance * .45);
        double distance = Math.abs(z - centreZ) / supportRadius;
        double crossChannel = smoothstep(clamp(1 - distance, 0, 1));
        return crossChannel;
    }

    /**
     * Accumulate control-volume area downstream over a frozen reference mesh.
     * The route follows the same steepest strictly descending rule and lexical
     * tie-break as the landscape solver. An unresolved sink fails closed.
     */
    static Map<String, Double> referenceCatchmentArea(Mesh mesh) {
        var index = new HashMap<String, Integer>();
        for (int i = 0; i < mesh.nodes().size(); i++) index.put(mesh.nodes().get(i).id(), i);
        var adjacent = new ArrayList<List<RouteCandidate>>(mesh.nodes().size());
        for (int i = 0; i < mesh.nodes().size(); i++) adjacent.add(new ArrayList<>());
        for (var edge : mesh.edges()) connect(index, adjacent, edge.a(), edge.b(), edge.distanceMetres());
        for (var edge : mesh.routingOnlyEdges()) connect(index, adjacent, edge.a(), edge.b(), edge.distanceMetres());
        var portsByNode = new ArrayList<List<BoundaryPort>>(mesh.nodes().size());
        for (int i = 0; i < mesh.nodes().size(); i++) portsByNode.add(new ArrayList<>());
        for (var port : mesh.ports()) portsByNode.get(index.get(port.inside().nodeId())).add(port);

        int[] receiver = new int[mesh.nodes().size()];
        java.util.Arrays.fill(receiver, -1);
        boolean[] outlet = new boolean[mesh.nodes().size()];
        for (int i = 0; i < mesh.nodes().size(); i++) {
            Node node = mesh.nodes().get(i);
            double bestSlope = 0;
            String bestKey = null;
            for (var route : adjacent.get(i)) {
                Node downstream = mesh.nodes().get(route.targetIndex());
                double slope = (node.surfaceYMetres() - downstream.surfaceYMetres()) / route.distanceMetres();
                if (slope > 0 && (slope > bestSlope || slope == bestSlope && route.key().compareTo(bestKey) < 0)) {
                    bestSlope = slope;
                    bestKey = route.key();
                    receiver[i] = route.targetIndex();
                    outlet[i] = false;
                }
            }
            for (BoundaryPort port : portsByNode.get(i)) {
                if (port.mode() != BoundaryMode.SUPPORTED || !port.allowWaterExport()) continue;
                double slope = (node.surfaceYMetres() - port.externalSurfaceYMetres())
                        / Math.hypot(node.xMetres() - port.outside().xMetres(),
                                node.zMetres() - port.outside().zMetres());
                String key = "port/" + port.id();
                if (slope > 0 && (slope > bestSlope || slope == bestSlope && key.compareTo(bestKey) < 0)) {
                    bestSlope = slope;
                    bestKey = key;
                    receiver[i] = -1;
                    outlet[i] = true;
                }
            }
            if (receiver[i] < 0 && !outlet[i])
                throw new IllegalStateException("V5 pre-incision catchment has an unresolved sink at " + node.id());
        }

        var order = new ArrayList<Integer>();
        for (int i = 0; i < mesh.nodes().size(); i++) order.add(i);
        order.sort(Comparator.<Integer>comparingDouble(i -> mesh.nodes().get(i).surfaceYMetres()).reversed()
                .thenComparing(i -> mesh.nodes().get(i).id()));
        double[] area = new double[mesh.nodes().size()];
        for (int i = 0; i < area.length; i++) area[i] = mesh.nodes().get(i).areaSquareMetres();
        for (int i : order) if (receiver[i] >= 0) area[receiver[i]] += area[i];

        var result = new TreeMap<String, Double>();
        double total = 0;
        for (int i = 0; i < area.length; i++) {
            if (!Double.isFinite(area[i]) || area[i] <= 0)
                throw new IllegalStateException("V5 pre-incision catchment area is invalid at " + mesh.nodes().get(i).id());
            result.put(mesh.nodes().get(i).id(), area[i]);
            total += mesh.nodes().get(i).areaSquareMetres();
        }
        double exported = 0;
        for (int i = 0; i < area.length; i++) if (outlet[i]) exported += area[i];
        if (Math.abs(exported - total) > Math.max(1e-7, total * 1e-10))
            throw new IllegalStateException("V5 pre-incision catchment does not conserve its routed area");
        return Collections.unmodifiableMap(result);
    }

    static double supportRadiusForArea(double areaSquareMetres, double cellAreaSquareMetres,
                                       double maximumAreaSquareMetres) {
        if (!(Double.isFinite(areaSquareMetres) && areaSquareMetres >= 0
                && Double.isFinite(cellAreaSquareMetres) && cellAreaSquareMetres > 0
                && Double.isFinite(maximumAreaSquareMetres) && maximumAreaSquareMetres > 0))
            throw new IllegalArgumentException("Invalid V5 catchment-area width input");
        double denominator = Math.log1p(maximumAreaSquareMetres / cellAreaSquareMetres);
        double fraction = clamp(Math.log1p(areaSquareMetres / cellAreaSquareMetres) / denominator, 0, 1);
        return VARIABLE_MIN_RADIUS_IN_GRID_CELLS
                + (VARIABLE_MAX_RADIUS_IN_GRID_CELLS - VARIABLE_MIN_RADIUS_IN_GRID_CELLS) * fraction;
    }

    static double variableSupportRadius(V5S1SceneRequest request, double x, double z,
                                        Map<String, Double> referenceCatchmentArea) {
        double gx = clamp(x, 0, request.width() - 1.0);
        double gz = clamp(z, 0, request.depth() - 1.0);
        int x0 = (int) Math.floor(gx), z0 = (int) Math.floor(gz);
        int x1 = Math.min(request.width() - 1, x0 + 1), z1 = Math.min(request.depth() - 1, z0 + 1);
        double u = gx - x0, v = gz - z0;
        double a00 = requiredArea(referenceCatchmentArea, V5S1SceneGenerator.nodeId(x0, z0));
        double a10 = requiredArea(referenceCatchmentArea, V5S1SceneGenerator.nodeId(x1, z0));
        double a01 = requiredArea(referenceCatchmentArea, V5S1SceneGenerator.nodeId(x0, z1));
        double a11 = requiredArea(referenceCatchmentArea, V5S1SceneGenerator.nodeId(x1, z1));
        double area = (1 - u) * (1 - v) * a00 + u * (1 - v) * a10 + (1 - u) * v * a01 + u * v * a11;
        double maximum = referenceCatchmentArea.values().stream().mapToDouble(Double::doubleValue).max().orElseThrow();
        double cellArea = request.cellSizeMetres() * request.cellSizeMetres();
        return supportRadiusForArea(area, cellArea, maximum);
    }

    private static double requiredArea(Map<String, Double> area, String nodeId) {
        var value = area.get(nodeId);
        if (value == null) throw new IllegalArgumentException("Missing pre-incision catchment node " + nodeId);
        return value;
    }

    private static void connect(Map<String, Integer> index, List<List<RouteCandidate>> adjacent,
                                String a, String b, double distance) {
        int aIndex = index.get(a), bIndex = index.get(b);
        adjacent.get(aIndex).add(new RouteCandidate(bIndex, "node/" + b, distance));
        adjacent.get(bIndex).add(new RouteCandidate(aIndex, "node/" + a, distance));
    }

    private record RouteCandidate(int targetIndex, String key, double distanceMetres) {}

    private static double smoothstep(double value) {
        value = clamp(value, 0, 1);
        return value * value * (3 - 2 * value);
    }

    private static double smootherstep(double value) {
        value = clamp(value, 0, 1);
        return value * value * value * (value * (value * 6 - 15) + 10);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
