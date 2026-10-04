package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.Executors;

/** Output-equivalence and measured cost, not a Minecraft performance claim. */
public final class SparseHistorySpatialIndexTest {
    private static final double EPS = 1e-10;
    private static long checks;
    private static volatile double blackhole;

    private record Fixture(SparseLandscapeEvolution.Mesh mesh, SparseLandscapeEvolution.Plan plan,
                           SparseLandscapeEvolution.Result result,
                           List<SparseHistoryReconstruction.Triangle> triangles,
                           SparseHistoryReconstruction.Frozen frozen) {}
    private record Vertex(double x, double z, double bed, double bulk, double solid, double mobile, double water) {}

    public static void main(String[] args) throws Exception {
        var medium = fixture(18, -512, -768, 16);
        equivalence(medium, -512, -768, 18 * 16);
        equivalence(fixture(6, Integer.MAX_VALUE - 256, Integer.MIN_VALUE + 128, 16),
                Integer.MAX_VALUE - 256, Integer.MIN_VALUE + 128, 6 * 16);
        var triangles = new ArrayList<>(medium.triangles());
        Collections.shuffle(triangles, new Random(915));
        var permuted = SparseHistoryReconstruction.freeze(medium.mesh(), medium.plan(), medium.result(), triangles);
        check(permuted.fingerprint().equals(medium.frozen().fingerprint()), "index must not salt field identity");
        check(permuted.finalField().sampleNative(-514, -770, 24, 24).fingerprint().equals(
                medium.frozen().finalField().sampleNative(-514, -770, 24, 24).fingerprint()), "native masks/order unchanged");
        var pool = Executors.newFixedThreadPool(4);
        try {
            var futures = new ArrayList<java.util.concurrent.Future<Boolean>>();
            for (int worker = 0; worker < 4; worker++) {
                final int offset = worker;
                futures.add(pool.submit(() -> {
                    var linear = new LinearSampler(medium.triangles(), medium.result().nodes());
                    for (int i = 0; i < 2000; i++) {
                        double x = -512 + ((i * 37 + offset) % 288) + .125;
                        double z = -768 + ((i * 61 + offset) % 288) + .25;
                        if (!linear.sample(x, z).equals(medium.frozen().finalField().sample(x, z))) return false;
                    }
                    return true;
                }));
            }
            for (var future : futures) check(future.get(), "index is immutable under concurrent sampling");
        } finally { pool.shutdownNow(); }
        rejects(() -> medium.frozen().finalField().sample(Double.NaN, 0), "nonfinite position is not fabricated");
        rejects(() -> medium.frozen().finalField().sample(-10_000, -10_000), "exterior support stays absent");
        check(!medium.frozen().finalField().supports(Double.POSITIVE_INFINITY, 0), "invalid supports query unchanged");
        if (List.of(args).contains("--benchmark")) benchmark();
        System.out.println("SPARSE_HISTORY_SPATIAL_INDEX_OK checks=" + checks + " actual_chunks=false");
    }

    private static void equivalence(Fixture fixture, int minX, int minZ, int side) {
        var initial = new LinearSampler(fixture.triangles(), fixture.mesh());
        var end = new LinearSampler(fixture.triangles(), fixture.result().nodes());
        var random = new Random(137);
        for (int i = 0; i < 7000; i++) {
            double x = minX + (random.nextDouble() * 1.4 - .2) * side;
            double z = minZ + (random.nextDouble() * 1.4 - .2) * side;
            compare(initial, fixture.frozen().initial(), x, z);
            compare(end, fixture.frozen().finalField(), x, z);
        }
        double[] offsets = {0, Math.ulp((double) minX), -Math.ulp((double) minX),
                EPS * 8, -EPS * 8, EPS * 15.9, -EPS * 15.9, EPS * 16.1, -EPS * 16.1};
        for (var node : fixture.mesh().nodes()) for (double dx : offsets) for (double dz : offsets) {
            compare(initial, fixture.frozen().initial(), node.xMetres() + dx, node.zMetres() + dz);
            compare(end, fixture.frozen().finalField(), node.xMetres() + dx, node.zMetres() + dz);
        }
        for (var triangle : fixture.triangles()) {
            var a = end.vertices.get(triangle.a()); var b = end.vertices.get(triangle.b());
            compare(end, fixture.frozen().finalField(), (a.x() + b.x()) / 2, (a.z() + b.z()) / 2);
        }
    }

    private static void compare(LinearSampler linear, SparseHistoryReconstruction.FrozenField indexed, double x, double z) {
        SparseHistoryReconstruction.Column expected = linear.find(x, z);
        var actual = indexed.sampleIfSupported(x, z);
        check(actual.isPresent() == (expected != null), "support membership must be identical at " + x + "," + z);
        if (expected != null) {
            var value = actual.orElseThrow();
            check(expected.triangleId().equals(value.triangleId()), "earliest canonical triangle must win at a seam");
            double[] before = {expected.bedrockYMetres(), expected.bulkSedimentThicknessMetres(), expected.solidPerAreaMetres(),
                    expected.porosity(), expected.surfaceYMetres(), expected.mobileSolidPerAreaMetres(), expected.retainedRunoffPerAreaMetres()};
            double[] after = {value.bedrockYMetres(), value.bulkSedimentThicknessMetres(), value.solidPerAreaMetres(),
                    value.porosity(), value.surfaceYMetres(), value.mobileSolidPerAreaMetres(), value.retainedRunoffPerAreaMetres()};
            for (int i = 0; i < before.length; i++) check(Double.doubleToRawLongBits(before[i]) == Double.doubleToRawLongBits(after[i]),
                    "raw-bit interpolation changed component=" + i);
        }
    }

    private static Fixture fixture(int cells, int minX, int minZ, int spacing) {
        var triangles = new ArrayList<SparseHistoryReconstruction.Triangle>();
        var areas = new TreeMap<String, Double>();
        for (int z = 0; z < cells; z++) for (int x = 0; x < cells; x++) {
            String centre = centreId(x, z);
            var cell = List.of(
                    new SparseHistoryReconstruction.Triangle("t/" + x + "/" + z + "/a", id(x, z), id(x + 1, z), centre),
                    new SparseHistoryReconstruction.Triangle("t/" + x + "/" + z + "/b", id(x + 1, z), id(x + 1, z + 1), centre),
                    new SparseHistoryReconstruction.Triangle("t/" + x + "/" + z + "/c", id(x + 1, z + 1), id(x, z + 1), centre),
                    new SparseHistoryReconstruction.Triangle("t/" + x + "/" + z + "/d", id(x, z + 1), id(x, z), centre));
            triangles.addAll(cell);
            for (var t : cell) for (String vertex : List.of(t.a(), t.b(), t.c()))
                areas.merge(vertex, spacing * (double) spacing / 12, Double::sum);
        }
        var nodes = new ArrayList<SparseLandscapeEvolution.Node>();
        var edges = new ArrayList<SparseLandscapeEvolution.Edge>();
        var boundary = new TreeSet<String>();
        var ports = new ArrayList<SparseLandscapeEvolution.BoundaryPort>();
        var parameters = new SparseLandscapeEvolution.Parameters(.15, .0003, .0001, .00001);
        for (int z = 0; z <= cells; z++) for (int x = 0; x <= cells; x++) {
            String id = id(x, z);
            var node = new SparseLandscapeEvolution.Node(id, (double) minX + spacing * x, (double) minZ + spacing * z,
                    areas.get(id), -200 + x * 1.7 + z * .6, .15 + .06 * Math.sin(x * .7 + z * .3), .1 + .02 * ((x + z) % 7),
                    .8, .6, parameters);
            nodes.add(node);
            if (x == 0 || z == 0 || x == cells || z == cells) {
                boundary.add(id);
                double outsideX = node.xMetres() + (x == 0 ? -spacing : x == cells ? spacing : 0);
                double outsideZ = node.zMetres() + (x == 0 || x == cells ? 0 : z == 0 ? -spacing : spacing);
                ports.add(SparseLandscapeEvolution.BoundaryPort.noFlux("p/" + id, "fixture/walls", node.endpoint(),
                        new SparseLandscapeEvolution.Endpoint("outside/" + id, outsideX, outsideZ)));
            }
        }
        for (int z = 0; z < cells; z++) for (int x = 0; x < cells; x++) {
            String centre = centreId(x, z);
            nodes.add(new SparseLandscapeEvolution.Node(centre, (double) minX + spacing * (x + .5),
                    (double) minZ + spacing * (z + .5), areas.get(centre), -200 + (x + .5) * 1.7 + (z + .5) * .6,
                    .16 + .06 * Math.sin(x * .7 + z * .3), .22, .8, .6, parameters));
            double length = Math.hypot(spacing / 2.0, spacing / 2.0);
            for (String corner : List.of(id(x, z), id(x + 1, z), id(x + 1, z + 1), id(x, z + 1)))
                edges.add(new SparseLandscapeEvolution.Edge(centre + "/" + corner, centre, corner, length, length));
        }
        var context = new SparseLandscapeEvolution.Context("fixture", "fixture/host", "executed", "fixture/walls", TallWorldSpec.scientificBareRock());
        var mesh = new SparseLandscapeEvolution.Mesh(context, nodes, edges, boundary, ports,
                "fixture barycentric nonoverlapping cells", true, "synthetic sealed control walls, not world divides");
        var plan = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("e0", .04, 1,
                Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION, SparseLandscapeEvolution.Process.STREAM_EROSION))),
                new SparseLandscapeEvolution.Limits(nodes.size(), edges.size(), 16, 10_000_000, 1, 1e-9, .2, 1e-8));
        var result = SparseLandscapeEvolution.evolve(mesh, plan);
        check(result.status() == SparseLandscapeEvolution.Status.COMPLETE, "fixture history is actually executed: " + result.detail());
        return new Fixture(mesh, plan, result, List.copyOf(triangles), SparseHistoryReconstruction.freeze(mesh, plan, result, triangles));
    }

    /** Independent pre-index evaluator, with original arithmetic and ordering. */
    private static final class LinearSampler {
        private final List<SparseHistoryReconstruction.Triangle> triangles;
        private final Map<String, Vertex> vertices = new TreeMap<>();
        LinearSampler(List<SparseHistoryReconstruction.Triangle> triangles, SparseLandscapeEvolution.Mesh mesh) {
            this.triangles = triangles.stream().sorted(java.util.Comparator.comparing(SparseHistoryReconstruction.Triangle::id)).toList();
            for (var n : mesh.nodes()) vertices.put(n.id(), new Vertex(n.xMetres(), n.zMetres(), n.bedrockYMetres(), n.sedimentBulkThicknessMetres(),
                    n.sedimentSolidCubicMetres() / n.areaSquareMetres(), 0, 0));
        }
        LinearSampler(List<SparseHistoryReconstruction.Triangle> triangles, List<SparseLandscapeEvolution.NodeState> nodes) {
            this.triangles = triangles.stream().sorted(java.util.Comparator.comparing(SparseHistoryReconstruction.Triangle::id)).toList();
            for (var n : nodes) vertices.put(n.id(), new Vertex(n.xMetres(), n.zMetres(), n.bedrockYMetres(), n.sedimentBulkThicknessMetres(),
                    n.sedimentSolidCubicMetres() / n.areaSquareMetres(), n.mobileSolidCubicMetres() / n.areaSquareMetres(),
                    n.retainedRunoffCubicMetres() / n.areaSquareMetres()));
        }
        SparseHistoryReconstruction.Column sample(double x, double z) {
            var result = find(x, z);
            if (result == null) throw new IllegalArgumentException("outside support");
            return result;
        }
        SparseHistoryReconstruction.Column find(double x, double z) {
            for (var triangle : triangles) {
                var a = vertices.get(triangle.a()); var b = vertices.get(triangle.b()); var c = vertices.get(triangle.c());
                double denominator = area2(a.x(), a.z(), b.x(), b.z(), c.x(), c.z());
                double w0 = area2(x, z, b.x(), b.z(), c.x(), c.z()) / denominator;
                double w1 = area2(x, z, c.x(), c.z(), a.x(), a.z()) / denominator;
                double w2 = area2(x, z, a.x(), a.z(), b.x(), b.z()) / denominator;
                if (w0 < -EPS || w1 < -EPS || w2 < -EPS) continue;
                double bed = w0 * a.bed() + w1 * b.bed() + w2 * c.bed();
                double bulk = Math.max(0, w0 * a.bulk() + w1 * b.bulk() + w2 * c.bulk());
                double solid = Math.max(0, w0 * a.solid() + w1 * b.solid() + w2 * c.solid());
                double mobile = Math.max(0, w0 * a.mobile() + w1 * b.mobile() + w2 * c.mobile());
                double water = Math.max(0, w0 * a.water() + w1 * b.water() + w2 * c.water());
                double porosity = bulk > EPS ? Math.max(0, Math.min(1, 1 - solid / bulk)) : 0;
                return new SparseHistoryReconstruction.Column(x, z, bed, bulk, solid, porosity, bed + bulk, mobile, water, triangle.id());
            }
            return null;
        }
    }

    private static void benchmark() {
        var fixture = fixture(32, -256, -256, 16);
        var linear = new LinearSampler(fixture.triangles(), fixture.result().nodes());
        var indexed = fixture.frozen().finalField();
        int samples = 16_384;
        double[] x = new double[samples], z = new double[samples];
        var random = new Random(173);
        for (int i = 0; i < samples; i++) { x[i] = -256 + random.nextDouble() * 512; z[i] = -256 + random.nextDouble() * 512; }
        for (int warm = 0; warm < 3; warm++) { run(linear::sample, x, z); run(indexed::sample, x, z); }
        long[] before = new long[7], after = new long[7];
        for (int round = 0; round < before.length; round++) {
            if ((round & 1) == 0) { before[round] = run(linear::sample, x, z); after[round] = run(indexed::sample, x, z); }
            else { after[round] = run(indexed::sample, x, z); before[round] = run(linear::sample, x, z); }
        }
        java.util.Arrays.sort(before); java.util.Arrays.sort(after);
        System.out.println("SPARSE_HISTORY_SAMPLE_BENCHMARK triangles=" + fixture.triangles().size() + " samples=" + samples
                + " old_median_ns=" + before[3] / samples + " indexed_median_ns=" + after[3] / samples
                + " speedup=" + before[3] / (double) after[3] + " old_min_ns=" + before[0] / samples
                + " old_max_ns=" + before[6] / samples + " indexed_min_ns=" + after[0] / samples
                + " indexed_max_ns=" + after[6] / samples + " actual_chunks=false");
    }
    @FunctionalInterface private interface Sampler { SparseHistoryReconstruction.Column sample(double x, double z); }
    private static long run(Sampler sampler, double[] x, double[] z) {
        long start = System.nanoTime(); double sum = 0;
        for (int i = 0; i < x.length; i++) sum += sampler.sample(x[i], z[i]).surfaceYMetres();
        blackhole = sum; return System.nanoTime() - start;
    }
    private static String id(int x, int z) { return "n/" + x + "/" + z; }
    private static String centreId(int x, int z) { return "c/" + x + "/" + z; }
    private static double area2(double ax, double az, double bx, double bz, double cx, double cz) { return (bx - ax) * (cz - az) - (bz - az) * (cx - ax); }
    private static void check(boolean ok, String message) { checks++; if (!ok) throw new AssertionError(message); }
    private static void rejects(Runnable action, String message) { try { action.run(); throw new AssertionError(message); } catch (IllegalArgumentException expected) { checks++; } }
}
