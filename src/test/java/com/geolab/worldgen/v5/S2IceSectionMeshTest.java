package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class S2IceSectionMeshTest {
    private static final double BETA = 1e11;
    private static int checks;

    public static void main(String[] args) {
        vSection();
        bedBoundaryAndLayers();
        meshBudgets();
        refusals();
        shorelineLocks();
        syntheticFlow();
        System.out.println("S2IceSectionMeshTest checks=" + checks);
    }

    private static void vSection() {
        var profile = vProfile(true, BETA, 4);
        var mesh = S2IceSectionMesh.build(profile);
        check(mesh.vertices().getFirst().yMetres() == -50, "left bank crossing interpolated");
        check(mesh.vertices().getLast().yMetres() == 50, "right bank crossing interpolated");
        check(mesh.vertices().getFirst().zMetres() == 50
                && mesh.vertices().getLast().zMetres() == 50, "shoreline meets supplied surface");
        check(mesh.vertices().size() == 7 && mesh.triangles().size() == 8, "V mesh layer counts");
        double area = positiveArea(mesh);
        check(Math.abs(area - 2500) < 1e-10, "triangles cover analytical V ice area");
        check(Math.abs(mesh.estimatedIceArea() - area) < 1e-10, "reported area matches triangles");
        var repeat = S2IceSectionMesh.build(profile);
        check(mesh.equals(repeat), "same supplied profile gives identical geometry and fingerprint");
        check(mesh.geometryFingerprint().matches("[0-9a-f]{64}"), "SHA-256 geometry fingerprint");
        check(!mesh.geometryFingerprint().equals(S2IceSectionMesh.build(vProfile(true, BETA, 3))
                .geometryFingerprint()), "fingerprint distinguishes layer geometry");
    }

    private static void bedBoundaryAndLayers() {
        int layers = 4;
        var profile = new S2IceSectionMesh.Profile(List.of(-120., -60., 0., 60., 120.),
                List.of(100., 0., -20., 0., 100.), 40, true, BETA, "Synthetic connected basin", layers);
        var mesh = S2IceSectionMesh.build(profile);
        check(mesh.vertices().size() == 17 && mesh.triangles().size() == 24,
                "one connected wet interval retains every sampled wet column");
        check(mesh.bedEdges().equals(List.of(new S2IceSectionFlow.BedEdge(0, 1, BETA),
                new S2IceSectionFlow.BedEdge(1, 6, BETA), new S2IceSectionFlow.BedEdge(6, 11, BETA),
                new S2IceSectionFlow.BedEdge(11, 16, BETA))), "exact bed chain follows sampled bed");
        Map<Long, Integer> edges = edgeCounts(mesh);
        for (var edge : mesh.bedEdges()) {
            check(edges.getOrDefault(edgeKey(edge.a(), edge.b()), 0) == 1,
                    "each bed edge belongs to exactly one triangle");
        }
        for (int column = 0; column < 3; column++) {
            int start = 1 + column * (layers + 1);
            double bed = profile.bedMetres().get(column + 1);
            for (int k = 0; k <= layers; k++) {
                var vertex = mesh.vertices().get(start + k);
                check(vertex.yMetres() == profile.lateralMetres().get(column + 1), "column retains lateral sample");
                check(vertex.zMetres() == bed + (40 - bed) * k / layers, "requested vertical layer placement");
            }
        }
        check(Math.abs(mesh.estimatedIceArea() - 6960) < 1e-10, "connected interval trapezoid area");
        positiveArea(mesh);
    }

    private static void meshBudgets() {
        var atVertexCap = S2IceSectionMesh.build(wideProfile(127, 1));
        check(atVertexCap.vertices().size() == 256, "vertex cap is inclusive");
        check(atVertexCap.triangles().size() <= 512, "accepted vertex-cap mesh respects triangle cap");
        var deep = S2IceSectionMesh.build(wideProfile(7, 32));
        check(deep.vertices().size() <= 256 && deep.triangles().size() == 448,
                "maximum layer count stays inside both mesh caps");
        rejects(() -> S2IceSectionMesh.build(wideProfile(128, 1)), "vertex budget overflow");
        rejects(() -> S2IceSectionMesh.build(wideProfile(9, 32)), "triangle budget overflow");
        rejects(() -> vProfile(true, BETA, 0), "zero layers");
        rejects(() -> vProfile(true, BETA, 33), "layer count above cap");
    }

    private static void refusals() {
        rejects(() -> S2IceSectionMesh.build(new S2IceSectionMesh.Profile(
                List.of(-2., -1., 0., 1., 2.), List.of(2., 0., 2., 0., 2.),
                1, true, BETA, "Disconnected synthetic ice")), "disconnected wet intervals");
        rejects(() -> S2IceSectionMesh.build(new S2IceSectionMesh.Profile(
                List.of(-1., 0., 1.), List.of(2., 1., 2.), 1, true, BETA, "No ice")), "no ice");
        rejects(() -> new S2IceSectionMesh.Profile(List.of(1., 0., -1.), List.of(2., 0., 2.),
                1, true, BETA, "Reversed samples"), "reversed lateral samples");
        rejects(() -> new S2IceSectionMesh.Profile(List.of(-1., 0., 1.), List.of(2., Double.NaN, 2.),
                1, true, BETA, "NaN bed"), "NaN bed");
        rejects(() -> new S2IceSectionMesh.Profile(List.of(-1., Double.NaN, 1.), List.of(2., 0., 2.),
                1, true, BETA, "NaN lateral sample"), "NaN lateral coordinate");
        rejects(() -> new S2IceSectionMesh.Profile(List.of(-1., 0., 1.), List.of(2., 0., 2.),
                Double.NaN, true, BETA, "NaN surface"), "NaN surface");
        rejects(() -> S2IceSectionMesh.build(new S2IceSectionMesh.Profile(
                List.of(-1., 0., 1.), List.of(2., Math.nextDown(1.), 2.),
                1, true, BETA, "Sub-ulp layers", 4)), "unrepresentably thin layers");
        rejects(() -> S2IceSectionMesh.build(new S2IceSectionMesh.Profile(
                List.of(-1., 0., 1.), List.of(0., 0., 2.),
                1, true, BETA, "Missing left dry bank")), "both dry banks required");
        rejects(() -> S2IceSectionMesh.build(vProfile(false, 0, 4)), "unlocked zero-beta section has no anchor");
    }

    private static void shorelineLocks() {
        var locked = S2IceSectionMesh.build(vProfile(true, 0, 4));
        var unlocked = S2IceSectionMesh.build(vProfile(false, BETA, 4));
        for (int i = 0; i < locked.vertices().size(); i++) {
            boolean shoreline = i == 0 || i == locked.vertices().size() - 1;
            check(locked.vertices().get(i).locked() == shoreline, "sidewall lock applies exactly at shoreline");
            check(!unlocked.vertices().get(i).locked(), "unlocked sidewall flag reaches shoreline");
        }
        check(!locked.geometryFingerprint().equals(unlocked.geometryFingerprint()), "fingerprint includes lock state");
    }

    private static void syntheticFlow() {
        var mesh = S2IceSectionMesh.build(vProfile(true, BETA, 1));
        var plan = new S2IceSectionFlow.Plan(mesh.vertices(), mesh.triangles(), mesh.bedEdges(),
                2.4e-24, 100, 1000, 200_000_000L, 1e-5,
                "Synthetic V section only; explicitly supplied bed, surface, forcing and resistance");
        var result = S2IceSectionFlow.solve(plan, () -> false);
        check(result.status() == S2IceSectionFlow.Status.COMPLETE, "synthetic mesh solves: " + result.status());
        check(result.speedMetresPerSecond().size() == mesh.vertices().size(), "all generated vertices accepted by flow");
        check(result.relativeLocalResidual() <= 1e-5 && result.relativeForceImbalance() <= 1e-5,
                "synthetic solution meets local and global force tolerances");
        check(Math.abs(result.drivingNewtonsPerMetre() - 100 * 2500) < 1e-8, "independent body force from V area");
        for (int i = 0; i < mesh.vertices().size(); i++) {
            double speed = result.speedMetresPerSecond().get(i);
            check(Double.isFinite(speed) && speed >= 0, "finite nonnegative synthetic flow");
            if (mesh.vertices().get(i).locked()) check(speed == 0, "locked shoreline remains stationary");
        }
        check(result.speedMetresPerSecond().stream().anyMatch(u -> u > 0), "positive synthetic forcing produces motion");
    }

    private static S2IceSectionMesh.Profile vProfile(boolean locked, double beta, int layers) {
        return new S2IceSectionMesh.Profile(List.of(-100., 0., 100.), List.of(100., 0., 100.),
                50, locked, beta, "Synthetic piecewise-linear V bed", layers);
    }

    private static S2IceSectionMesh.Profile wideProfile(int wetSamples, int layers) {
        var y = new ArrayList<Double>();
        var bed = new ArrayList<Double>();
        for (int i = 0; i < wetSamples + 2; i++) {
            y.add((double) i);
            bed.add(i == 0 || i == wetSamples + 1 ? 2. : 0.);
        }
        return new S2IceSectionMesh.Profile(y, bed, 1, true, BETA, "Synthetic bounded basin", layers);
    }

    private static double positiveArea(S2IceSectionMesh.MeshPlan mesh) {
        double area = 0;
        for (var triangle : mesh.triangles()) {
            var a = mesh.vertices().get(triangle.a());
            var b = mesh.vertices().get(triangle.b());
            var c = mesh.vertices().get(triangle.c());
            double determinant = (b.yMetres() - a.yMetres()) * (c.zMetres() - a.zMetres())
                    - (c.yMetres() - a.yMetres()) * (b.zMetres() - a.zMetres());
            check(Double.isFinite(determinant) && determinant > 0, "finite counterclockwise triangle");
            area += determinant / 2;
        }
        return area;
    }

    private static Map<Long, Integer> edgeCounts(S2IceSectionMesh.MeshPlan mesh) {
        var edges = new HashMap<Long, Integer>();
        for (var t : mesh.triangles()) {
            edges.merge(edgeKey(t.a(), t.b()), 1, Integer::sum);
            edges.merge(edgeKey(t.b(), t.c()), 1, Integer::sum);
            edges.merge(edgeKey(t.c(), t.a()), 1, Integer::sum);
        }
        return edges;
    }

    private static long edgeKey(int a, int b) {
        return ((long) Math.min(a, b) << 32) | Math.max(a, b);
    }

    private static void rejects(Runnable action, String message) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            checks++;
            return;
        }
        throw new AssertionError("accepted " + message);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }
}
