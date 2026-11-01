package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseFinalHydrology;
import com.geolab.worldgen.natural.SparseFinalWaterVoxelPlan;
import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.geology.GeologicalHistory;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * V5 S1's finite modern-water boundary. Historical runoff is deliberately
 * not reused as a present-day inventory. Rain and melt from the frozen finite
 * snow event enter as spatially located receipts; other water still requires
 * a separately evidenced finite receipt.
 */
public final class V5S1FinalWater {
    private static final String SNOW_ROUTING_MODEL = "v5-s1-snow-pl-footprint-integral-v2";
    private V5S1FinalWater() {}

    public static SparseFinalHydrology.Result solve(V5S1Scene scene) {
        return solve(scene, List.of());
    }

    /** Only an exact, complete zero-inventory result can omit native water quantization.
     * No claim about unknown exterior inputs or wet-scene admission follows from this shortcut. */
    public static boolean isExactlyDry(V5S1Scene scene, SparseFinalHydrology.Result water) {
        Objects.requireNonNull(scene); Objects.requireNonNull(water);
        com.geolab.worldgen.performance.PlanningCancellation.checkpoint();
        scene.snow().requireBound(scene.request(), scene.history().fingerprint(),
                scene.reconstruction().finalField().fingerprint());
        water.requireComplete();
        if (!water.parentFingerprint().equals(scene.fingerprint())
                || !water.finalGeometryFingerprint().equals(scene.reconstruction().finalField().fingerprint()))
            throw new IllegalStateException("Dry-water proof belongs to a different scene or final geometry");
        var ledger = water.ledger();
        boolean empty = ledger.retainedFiniteVolumeInputCubicMetres() == 0
                && ledger.newReceiptInputCubicMetres() == 0
                && ledger.continuousTriangleStorageCubicMetres() == 0
                && ledger.finalExportCubicMetres() == 0 && ledger.residualCubicMetres() == 0
                && water.lakes().isEmpty() && water.wetTriangles().isEmpty() && water.exports().isEmpty()
                && snowRunoffReceipts(scene).isEmpty();
        com.geolab.worldgen.performance.PlanningCancellation.checkpoint();
        return empty;
    }

    /** Additional receipts remain bound to this final bed and cannot replay historical runoff. */
    public static SparseFinalHydrology.Result solve(V5S1Scene scene,
                                                    List<SparseFinalHydrology.WaterReceipt> receipts) {
        Objects.requireNonNull(scene);
        Objects.requireNonNull(receipts);
        scene.snow().requireBound(scene.request(), scene.history().fingerprint(),
                scene.reconstruction().finalField().fingerprint());
        String model = scene.history().context().parentId();
        var mesh = V5S1SceneGenerator.initialMeshForModel(model, scene.request());
        var supports = boundarySupports(scene, mesh);
        var inputs = new ArrayList<SparseFinalHydrology.WaterReceipt>(receipts.size() + 256);
        inputs.addAll(receipts);
        inputs.addAll(snowRunoffReceipts(scene));
        return SparseFinalHydrology.solveBound(scene.fingerprint(), mesh,
                V5S1SceneGenerator.plan(scene.request()), scene.history(), scene.reconstruction(),
                inputs, supports, SparseFinalHydrology.Limits.conservative());
    }

    /** Transfers unit-footprint runoff by integrating PL basis functions over the four fan triangles. */
    static List<SparseFinalHydrology.WaterReceipt> snowRunoffReceipts(V5S1Scene scene) {
        var snow = scene.snow();
        snow.requireBound(scene.request(), scene.history().fingerprint(),
                scene.reconstruction().finalField().fingerprint());
        double spacing = scene.request().cellSizeMetres();
        if (spacing != Math.rint(spacing))
            throw new IllegalStateException("Snow-to-hydrology coupling requires whole-metre solver spacing");
        var volumeByControl = new java.util.TreeMap<String, Double>();
        double precipitation = snow.forcing().precipitationWaterEquivalentMetres();
        int cellSize = (int) spacing;
        for (var cell : snow.cells()) {
            double rain = precipitation - cell.snowfallWaterEquivalentMetres();
            double runoff = rain + cell.meltWaterEquivalentMetres();
            if (!Double.isFinite(runoff) || runoff < 0)
                throw new IllegalStateException("Snow event produced invalid liquid-water receipt");
            if (runoff == 0) continue;
            int squareX = cell.x() / cellSize;
            int squareZ = cell.z() / cellSize;
            double localX = cell.x() - squareX * cellSize;
            double localZ = cell.z() - squareZ * cellSize;
            var weights = footprintWeights(localX, localZ, cellSize);
            volumeByControl.merge(V5S1SceneGenerator.centreId(squareX, squareZ), runoff * weights.centre(), Double::sum);
            volumeByControl.merge(V5S1SceneGenerator.nodeId(squareX, squareZ), runoff * weights.southWest(), Double::sum);
            volumeByControl.merge(V5S1SceneGenerator.nodeId(squareX + 1, squareZ), runoff * weights.southEast(), Double::sum);
            volumeByControl.merge(V5S1SceneGenerator.nodeId(squareX + 1, squareZ + 1), runoff * weights.northEast(), Double::sum);
            volumeByControl.merge(V5S1SceneGenerator.nodeId(squareX, squareZ + 1), runoff * weights.northWest(), Double::sum);
        }
        var receipts = new ArrayList<SparseFinalHydrology.WaterReceipt>(volumeByControl.size());
        String routingFingerprint = GeologicalHistory.digest(SNOW_ROUTING_MODEL, snow.fingerprint(),
                Double.toString(spacing));
        for (var entry : volumeByControl.entrySet()) {
            String node = entry.getKey();
            double runoff = entry.getValue();
            String source = "v5-s1-snow-event/" + routingFingerprint + "/" + node;
            receipts.add(new SparseFinalHydrology.WaterReceipt(source, source, scene.fingerprint(),
                    scene.reconstruction().finalField().fingerprint(), snow.fingerprint(), node,
                    runoff, runoff, SNOW_ROUTING_MODEL + ": finite snow-event rain plus degree-day melt "
                            + "aggregated over the "
                            + spacing + "m PL barycentric dual area"));
        }
        return List.copyOf(receipts);
    }

    record FootprintWeights(double centre, double southWest, double southEast,
                            double northEast, double northWest) {
        double sum() { return centre + southWest + southEast + northEast + northWest; }
    }

    static FootprintWeights footprintWeights(double x, double z, double spacing) {
        if (!Double.isFinite(x) || !Double.isFinite(z) || !Double.isFinite(spacing)
                || spacing < 1 || x < 0 || z < 0 || x + 1 > spacing || z + 1 > spacing)
            throw new IllegalArgumentException("Unit footprint must lie inside a finite PL square");
        double half = spacing / 2;
        double[][] corners = {{0, 0}, {spacing, 0}, {spacing, spacing}, {0, spacing}};
        double[] cornerWeights = new double[4];
        double centreWeight = 0;
        for (int i = 0; i < 4; i++) {
            double[] a = corners[i], b = corners[(i + 1) % 4];
            double interiorX = (half + a[0] + b[0]) / 3;
            double interiorZ = (half + a[1] + b[1]) / 3;
            var polygon = new ArrayList<double[]>();
            polygon.add(new double[]{x, z}); polygon.add(new double[]{x + 1, z});
            polygon.add(new double[]{x + 1, z + 1}); polygon.add(new double[]{x, z + 1});
            polygon = clip(polygon, interiorX, interiorZ, half, half, a[0], a[1]);
            polygon = clip(polygon, interiorX, interiorZ, a[0], a[1], b[0], b[1]);
            polygon = clip(polygon, interiorX, interiorZ, b[0], b[1], half, half);
            if (polygon.size() < 3) continue;
            double twiceArea = 0, cx = 0, cz = 0;
            for (int p = 0; p < polygon.size(); p++) {
                double[] v = polygon.get(p), n = polygon.get((p + 1) % polygon.size());
                double cross = v[0] * n[1] - n[0] * v[1];
                twiceArea += cross; cx += (v[0] + n[0]) * cross; cz += (v[1] + n[1]) * cross;
            }
            double area = Math.abs(twiceArea) / 2;
            if (area == 0) continue;
            double px = cx / (3 * twiceArea), pz = cz / (3 * twiceArea);
            double determinant = (a[0] - half) * (b[1] - half) - (b[0] - half) * (a[1] - half);
            double wa = ((px - half) * (b[1] - half) - (b[0] - half) * (pz - half)) / determinant;
            double wb = ((a[0] - half) * (pz - half) - (px - half) * (a[1] - half)) / determinant;
            centreWeight += area * (1 - wa - wb);
            cornerWeights[i] += area * wa;
            cornerWeights[(i + 1) % 4] += area * wb;
        }
        var result = new FootprintWeights(centreWeight, cornerWeights[0], cornerWeights[1],
                cornerWeights[2], cornerWeights[3]);
        if (Math.abs(result.sum() - 1) > 1e-9)
            throw new IllegalStateException("PL footprint weights do not cover the unit footprint: " + result);
        return result;
    }

    private static ArrayList<double[]> clip(List<double[]> polygon, double cx, double cz,
                                             double ax, double az, double bx, double bz) {
        var result = new ArrayList<double[]>();
        double orientation = Math.signum(cross(ax, az, bx, bz, cx, cz));
        for (int i = 0; i < polygon.size(); i++) {
            double[] from = polygon.get(i), to = polygon.get((i + 1) % polygon.size());
            double f = orientation * cross(ax, az, bx, bz, from[0], from[1]);
            double t = orientation * cross(ax, az, bx, bz, to[0], to[1]);
            boolean inFrom = f >= -1e-12, inTo = t >= -1e-12;
            if (inFrom) result.add(from);
            if (inFrom != inTo) {
                double ratio = f / (f - t);
                result.add(new double[]{from[0] + ratio * (to[0] - from[0]),
                        from[1] + ratio * (to[1] - from[1])});
            }
        }
        return result;
    }

    /** Full contained unit cubes plus an explicit remainder; no terrain overlay authority. */
    public static SparseFinalWaterVoxelPlan.Outcome compile(V5S1Scene scene,
                                                            List<SparseFinalHydrology.WaterReceipt> receipts,
                                                            StagedMetrePatch.Bounds bounds,
                                                            SparseFinalWaterVoxelPlan.Limits limits) {
        Objects.requireNonNull(scene); Objects.requireNonNull(receipts);
        Objects.requireNonNull(bounds); Objects.requireNonNull(limits);
        return SparseFinalWaterVoxelPlan.compile(solve(scene, receipts), bounds, limits);
    }

    static List<SparseFinalHydrology.BoundarySupport> boundarySupports(V5S1Scene scene,
                                                                         SparseLandscapeEvolution.Mesh mesh) {
        var nodes = new HashMap<String, SparseLandscapeEvolution.Node>();
        for (var node : mesh.nodes()) nodes.put(node.id(), node);
        var incidence = new HashMap<EdgeKey, List<SparseHistoryReconstruction.Triangle>>();
        for (var triangle : scene.reconstruction().triangles()) {
            add(incidence, triangle, triangle.a(), triangle.b());
            add(incidence, triangle, triangle.b(), triangle.c());
            add(incidence, triangle, triangle.c(), triangle.a());
        }
        String parent = scene.fingerprint();
        String geometry = scene.reconstruction().finalField().fingerprint();
        var result = new ArrayList<SparseFinalHydrology.BoundarySupport>();
        for (var entry : incidence.entrySet()) {
            if (entry.getValue().size() != 1) continue;
            var edge = entry.getKey();
            var triangle = entry.getValue().getFirst();
            SparseLandscapeEvolution.BoundaryPort outlet = null;
            for (var port : mesh.ports()) {
                if (port.mode() == SparseLandscapeEvolution.BoundaryMode.SUPPORTED
                        && port.allowWaterExport() && crosses(edge, triangle, port, nodes)) {
                    outlet = port;
                    break;
                }
            }
            if (outlet != null) {
                result.add(new SparseFinalHydrology.BoundarySupport(edge.a(), edge.b(), parent, geometry,
                        SparseFinalHydrology.BoundaryKind.SUPPORTED_OUTLET, 0, outlet.id(),
                        "V5 S1 east outlet crosses the actual final boundary triangle"));
            } else {
                double aSurface = scene.reconstruction().finalField().sample(
                        nodes.get(edge.a()).xMetres(), nodes.get(edge.a()).zMetres()).surfaceYMetres();
                double bSurface = scene.reconstruction().finalField().sample(
                        nodes.get(edge.b()).xMetres(), nodes.get(edge.b()).zMetres()).surfaceYMetres();
                result.add(new SparseFinalHydrology.BoundarySupport(edge.a(), edge.b(), parent, geometry,
                        SparseFinalHydrology.BoundaryKind.CONTAINED_THROUGH_HEAD, Math.min(aSurface, bSurface),
                        "", "V5 S1 final PL boundary edge contains water only through its lowest endpoint elevation"));
            }
        }
        result.sort(Comparator.comparing(SparseFinalHydrology.BoundarySupport::a)
                .thenComparing(SparseFinalHydrology.BoundarySupport::b));
        return List.copyOf(result);
    }

    private static void add(Map<EdgeKey, List<SparseHistoryReconstruction.Triangle>> incidence,
                            SparseHistoryReconstruction.Triangle triangle, String a, String b) {
        incidence.computeIfAbsent(new EdgeKey(a, b), unused -> new ArrayList<>()).add(triangle);
    }

    private static boolean crosses(EdgeKey edge, SparseHistoryReconstruction.Triangle triangle,
                                   SparseLandscapeEvolution.BoundaryPort port,
                                   Map<String, SparseLandscapeEvolution.Node> nodes) {
        if (!port.inside().nodeId().equals(edge.a()) && !port.inside().nodeId().equals(edge.b())) return false;
        String opposite = !triangle.a().equals(edge.a()) && !triangle.a().equals(edge.b()) ? triangle.a()
                : !triangle.b().equals(edge.a()) && !triangle.b().equals(edge.b()) ? triangle.b() : triangle.c();
        var a = nodes.get(edge.a());
        var b = nodes.get(edge.b());
        var inner = nodes.get(opposite);
        double inSide = cross(a.xMetres(), a.zMetres(), b.xMetres(), b.zMetres(), inner.xMetres(), inner.zMetres());
        double outSide = cross(a.xMetres(), a.zMetres(), b.xMetres(), b.zMetres(),
                port.outside().xMetres(), port.outside().zMetres());
        return inSide * outSide < 0;
    }

    private static double cross(double ax, double az, double bx, double bz, double px, double pz) {
        return (bx - ax) * (pz - az) - (bz - az) * (px - ax);
    }

    private record EdgeKey(String a, String b) implements Comparable<EdgeKey> {
        EdgeKey {
            if (a.compareTo(b) > 0) { String swap = a; a = b; b = swap; }
        }
        @Override public int compareTo(EdgeKey other) {
            int c = a.compareTo(other.a); return c == 0 ? b.compareTo(other.b) : c;
        }
    }
}
