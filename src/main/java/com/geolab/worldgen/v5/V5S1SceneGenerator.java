package com.geolab.worldgen.v5;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.natural.SparseRegolithProduction;
import com.geolab.worldgen.natural.SparseTalusRelaxation;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import static com.geolab.worldgen.natural.SparseLandscapeEvolution.*;

/** G1 for a finite, ice-free inherited valley; no V4 assembler or publication. */
public final class V5S1SceneGenerator {
    public static final String MODEL_VERSION = "v5-s1-gravity-reworked-regolith-history-v7";
    /** Engineering scenario value; transports existing sediment only, not rockfall or weathering. */
    public static final double SEDIMENT_DIFFUSIVITY_SQUARE_METRES_PER_YEAR = .03;
    private V5S1SceneGenerator() {}

    public static V5S1Scene generate(V5S1SceneRequest request) { return generate(request, () -> false); }

    public static V5S1Scene generate(V5S1SceneRequest request, java.util.function.BooleanSupplier cancelled) {
        return com.geolab.worldgen.performance.PlanningCancellation.run(cancelled, () -> {
            Mesh mesh = initialMesh(request);
            Result history = SparseLandscapeEvolution.evolveWithRegolithAndTalus(mesh, plan(request),
                    regolith(request, mesh), talus(mesh));
            history.requireComplete();
            var initialById = new java.util.HashMap<String, Node>();
            for (var node : mesh.nodes()) initialById.put(node.id(), node);
            List<V5S1Scene.Column> columns = new ArrayList<>();
            for (int z = 0; z < request.depth(); z++) for (int x = 0; x < request.width(); x++) {
                NodeState node = history.node(nodeId(x, z));
                columns.add(new V5S1Scene.Column(x, z, initialById.get(node.id()).bedrockYMetres(),
                        node.bedrockYMetres(), node.sedimentBulkThicknessMetres()));
            }
            for (int z = 0; z < request.depth() - 1; z++) for (int x = 0; x < request.width() - 1; x++) {
                NodeState node = history.node(centreId(x, z));
                columns.add(new V5S1Scene.Column(x, z, initialById.get(node.id()).bedrockYMetres(),
                        node.bedrockYMetres(), node.sedimentBulkThicknessMetres()));
            }
            V5S1Scene scene = new V5S1Scene(request, columns, history);
            V5S1Checks.requireC1(scene);
            return scene;
        });
    }

    static Plan plan(V5S1SceneRequest request) {
        return new Plan(List.of(new Epoch("warm-rainfall-interval", request.durationYears(), 1,
                Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION,
                        SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION,
                        SparseLandscapeEvolution.Process.REGOLITH_PRODUCTION)),
                // Explicit dry terminal adjustment, not instantaneous rain/gravity coupling.
                // One year is an event label; the quasi-static operator has no runout timescale.
                new Epoch("terminal-dry-debris-adjustment", 1, 0,
                        Set.of(SparseLandscapeEvolution.Process.TALUS_RELAXATION))),
                new Limits(2113, 6500, 2000, 10_000_000, 20, 1e-7, .2, 1e-9));
    }

    static SparseTalusRelaxation talus(Mesh mesh) {
        return new SparseTalusRelaxation(mesh, .7, 1e-7, 256,
                "S1 uncalibrated dry loose-debris graph relaxation: critical rise/run=0.7; "
                        + "no gravity crossing any exterior port, fluvial export remains separate; "
                        + "no rock failure/runout or continuum slope claim; docs/v5/S1-TALUS-RELAXATION-2026-10-26.md");
    }

    static SparseRegolithProduction regolith(V5S1SceneRequest request, Mesh mesh) {
        var parameters = new java.util.TreeMap<String, SparseRegolithProduction.Parameters>();
        for (var node : mesh.nodes()) parameters.put(node.id(), new SparseRegolithProduction.Parameters(
                V5S1Lithology.at(request.seed(), node.xMetres(), node.zMetres()).bareRockProductionMetresPerYear(), .5));
        return new SparseRegolithProduction(mesh, parameters,
                "S1 engineering assumptions: granite P0=0.00005 m/yr, sandstone P0=0.0001 m/yr, H*=0.5 m; "
                        + "solid-conserving expansion 1/(1-porosity); no alpine/frost calibration; "
                        + "explicit covered-rate truncation <=1e-12 m/yr, nodewise omitted depth <=2e-9 m over <=2000 yr; "
                        + "docs/v5/S1-REGOLITH-PRODUCTION-2026-10-25.md", 1e-12);
    }

    static Mesh initialMesh(V5S1SceneRequest request) {
        List<Node> nodes = new ArrayList<>();
        List<Edge> edges = new ArrayList<>();
        List<RoutingEdge> routing = new ArrayList<>();
        List<BoundaryPort> ports = new ArrayList<>();
        Set<String> boundary = new HashSet<>();
        String contract = MODEL_VERSION + "/finite-boundary/" + request;
        double step = request.cellSizeMetres();
        var areas = new java.util.HashMap<String, Double>();
        var faces = new java.util.TreeMap<String, Face>();
        for (var triangle : triangles(request)) {
            var ids = List.of(triangle.a(), triangle.b(), triangle.c());
            for (String id : ids) {
                areas.merge(id, step * step / 12, Double::sum);
            }
            for (int i = 0; i < 3; i++) {
                String a = ids.get(i), b = ids.get((i + 1) % 3);
                if (a.compareTo(b) > 0) { String swap = a; a = b; b = swap; }
                var pa = coordinates(a, step); var pb = coordinates(b, step);
                var opposite = coordinates(ids.get((i + 2) % 3), step);
                double ax = pa[0] - opposite[0], az = pa[1] - opposite[1];
                double bx = pb[0] - opposite[0], bz = pb[1] - opposite[1];
                double conductance = (ax * bx + az * bz) / Math.abs(ax * bz - az * bx) / 2;
                String key = a + "/" + b;
                var old = faces.get(key);
                faces.put(key, new Face(a, b, Math.hypot(pa[0] - pb[0], pa[1] - pb[1]),
                        conductance + (old == null ? 0 : old.conductance()),
                        old == null ? 1 : old.incidentTriangles() + 1));
            }
        }
        // The reconstruction kernel admits interior FE conductances only. Boundary
        // and zero-cotangent diagonals still belong to the complete primal flow graph.
        for (var face : faces.values()) {
            String id = face.a() + "/" + face.b();
            if (face.incidentTriangles() == 2 && face.conductance() > 0)
                edges.add(new Edge(id, face.a(), face.b(), face.distance(), face.distance() * face.conductance()));
            else routing.add(new RoutingEdge(id, face.a(), face.b(), face.distance()));
        }
        double relief = 140 + 40 * unit(request.seed());
        for (String id : new java.util.TreeSet<>(areas.keySet())) {
            var point = coordinates(id, step);
            double x = point[0] / step, z = point[1] / step;
            double u = 1 - x / (request.width() - 1.0);
            double v = Math.abs(z - request.outletZ()) / request.outletZ();
            // Inherited valley is a declared initial condition, not a computed landform.
            double initial = request.baseElevationMetres() + relief * u * u + 6 * u + 100 * v * v;
            var lithology = V5S1Lithology.at(request.seed(), x * step, z * step);
            Node node = new Node(id, x * step, z * step, areas.get(id), initial, 0, .35,
                    request.rainfallMetresPerYear(), .55, new Parameters(SEDIMENT_DIFFUSIVITY_SQUARE_METRES_PER_YEAR,
                            lithology.streamErodibility(), .00001, 0));
            nodes.add(node);
            if (x == 0 || z == 0 || x == request.width() - 1 || z == request.depth() - 1) boundary.add(id);
            if (x == 0) ports.add(BoundaryPort.noFlux(id + "/W", contract, node.endpoint(),
                    new Endpoint(id + "/exterior-W", -step, z * step)));
            if (z == 0) ports.add(BoundaryPort.noFlux(id + "/N", contract, node.endpoint(),
                    new Endpoint(id + "/exterior-N", x * step, -step)));
            if (z == request.depth() - 1) ports.add(BoundaryPort.noFlux(id + "/S", contract, node.endpoint(),
                    new Endpoint(id + "/exterior-S", x * step, (z + 1) * step)));
            if (x == request.width() - 1) {
                Endpoint outside = new Endpoint(id + "/exterior-E", (x + 1) * step, z * step);
                ports.add(z == request.outletZ()
                        ? new BoundaryPort("outlet", contract, "prescribed lower external bed, export-only",
                            node.endpoint(), outside, BoundaryMode.SUPPORTED, request.baseElevationMetres() - 10,
                            0, true, true, 0, 0, .00001)
                        : BoundaryPort.noFlux(id + "/E", contract, node.endpoint(), outside));
            }
        }
        return new Mesh(new Context(MODEL_VERSION, request.toString(), "warm-interval", contract,
                TallWorldSpec.scientificBareRock()), nodes, edges, boundary, ports,
                "disjoint barycentric duals of the published PL triangles, spacing=" + step, true,
                "every outer face enumerated: no-flux except the declared east-centre outlet", routing);
    }

    public static String nodeId(int x, int z) { return x + ":" + z; }
    static String centreId(int x, int z) { return x + ":" + z + ":centre"; }

    static List<SparseHistoryReconstruction.Triangle> triangles(V5S1SceneRequest request) {
        var result = new ArrayList<SparseHistoryReconstruction.Triangle>();
        for (int z = 0; z < request.depth() - 1; z++) for (int x = 0; x < request.width() - 1; x++) {
            String a = nodeId(x, z), b = nodeId(x + 1, z), c = nodeId(x + 1, z + 1), d = nodeId(x, z + 1);
            String centre = centreId(x, z);
            result.add(new SparseHistoryReconstruction.Triangle(x + ":" + z + "/north", a, b, centre));
            result.add(new SparseHistoryReconstruction.Triangle(x + ":" + z + "/east", b, c, centre));
            result.add(new SparseHistoryReconstruction.Triangle(x + ":" + z + "/south", c, d, centre));
            result.add(new SparseHistoryReconstruction.Triangle(x + ":" + z + "/west", d, a, centre));
        }
        return result.stream().sorted(java.util.Comparator.comparing(SparseHistoryReconstruction.Triangle::id)).toList();
    }

    private record Face(String a, String b, double distance, double conductance, int incidentTriangles) {}
    private static double[] coordinates(String id, double step) {
        var parts = id.split(":");
        double offset = parts.length == 3 ? .5 : 0;
        return new double[]{(Integer.parseInt(parts[0]) + offset) * step, (Integer.parseInt(parts[1]) + offset) * step};
    }

    private static double unit(long seed) {
        long h = (seed ^ (seed >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return ((h ^ (h >>> 31)) >>> 11) * 0x1.0p-53;
    }
}
