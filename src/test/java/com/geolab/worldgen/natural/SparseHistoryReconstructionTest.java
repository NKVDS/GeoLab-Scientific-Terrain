package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import java.util.List;
import java.util.Set;

/** Focused pure-model checks for sparse history freezing and native masks. */
public final class SparseHistoryReconstructionTest {
    public static void main(String[] args) {
        var mesh = mesh();
        var plan = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch(
                "e0", .01, 1, Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION))),
                new SparseLandscapeEvolution.Limits(8, 8, 8, 100_000, 1, 1e-8, .2, 1e-8));
        var result = SparseLandscapeEvolution.evolve(mesh, plan);
        check(result.status() == SparseLandscapeEvolution.Status.COMPLETE, "fixture solver must complete");
        var triangles = List.of(new SparseHistoryReconstruction.Triangle("t1", "n0", "n1", "nc"),
                new SparseHistoryReconstruction.Triangle("t2", "n1", "n2", "nc"),
                new SparseHistoryReconstruction.Triangle("t3", "n2", "n3", "nc"),
                new SparseHistoryReconstruction.Triangle("t4", "n3", "n0", "nc"));
        var frozen = SparseHistoryReconstruction.freeze(mesh, plan, result, triangles);
        check(frozen.initial().supports(.5, .5), "initial support");
        check(frozen.initial().supports(1.5, .5), "second triangle support");
        check(!frozen.initial().supports(-1, 0), "outside is not physical support");
        check(Math.abs(frozen.initial().integratedSolidVolumeCubicMetres()
                - result.solidBalance().initialSedimentCubicMetres()) < 1e-8, "initial solid mass integral");
        check(Math.abs(frozen.finalField().integratedSolidVolumeCubicMetres()
                - result.solidBalance().finalSedimentCubicMetres()) < 1e-8, "final solid mass integral");
        var nativeSamples = frozen.finalField().sampleNative(-1, -1, 4, 3);
        check(!nativeSamples.supported(-1, 0) && nativeSamples.supported(0, 0), "native support mask is explicit");
        check(nativeSamples.sampledSolidVolumeCubicMetres() >= 0, "native material account is finite");
        var reordered = SparseHistoryReconstruction.freeze(mesh, plan, result, List.of(triangles.get(2), triangles.get(0), triangles.get(3), triangles.get(1)));
        check(frozen.fingerprint().equals(reordered.fingerprint()), "triangle permutation is deterministic");
        var incompletePlan = new SparseLandscapeEvolution.Plan(plan.epochs(),
                new SparseLandscapeEvolution.Limits(8, 8, 8, 1, 1, 1e-8, .2, 1e-8));
        var incomplete = SparseLandscapeEvolution.evolve(mesh, incompletePlan);
        check(incomplete.status() == SparseLandscapeEvolution.Status.UNKNOWN, "work-limited result is UNKNOWN");
        rejects(() -> SparseHistoryReconstruction.freeze(mesh, incompletePlan, incomplete, triangles),
                "incomplete evidence cannot become a field");
        rejects(() -> SparseHistoryReconstruction.freeze(mesh, plan, result,
                List.of(new SparseHistoryReconstruction.Triangle("t1", "n0", "n3", "n1"), triangles.get(1))),
                "reversed triangle rejected");
        System.out.println("SPARSE_HISTORY_RECONSTRUCTION_TEST_OK");
    }

    private static SparseLandscapeEvolution.Mesh mesh() {
        var context = new SparseLandscapeEvolution.Context("parent", "host", "stage", "boundary", TallWorldSpec.scientificBareRock());
        var p = new SparseLandscapeEvolution.Parameters(0, 0, 0, 0);
        var n0 = new SparseLandscapeEvolution.Node("n0", 0, 0, 2.0 / 3, -100, .2, .25, 0, 0, p);
        var n1 = new SparseLandscapeEvolution.Node("n1", 2, 0, 2.0 / 3, -99, .2, .10, 0, 0, p);
        var n2 = new SparseLandscapeEvolution.Node("n2", 2, 2, 2.0 / 3, -98, .2, .35, 0, 0, p);
        var n3 = new SparseLandscapeEvolution.Node("n3", 0, 2, 2.0 / 3, -99, .2, .20, 0, 0, p);
        var nc = new SparseLandscapeEvolution.Node("nc", 1, 1, 4.0 / 3, -99.5, .2, .30, 0, 0, p);
        var edges = List.of(
                new SparseLandscapeEvolution.Edge("e0", "n0", "nc", Math.sqrt(2), Math.sqrt(2)),
                new SparseLandscapeEvolution.Edge("e1", "n1", "nc", Math.sqrt(2), Math.sqrt(2)),
                new SparseLandscapeEvolution.Edge("e2", "n2", "nc", Math.sqrt(2), Math.sqrt(2)),
                new SparseLandscapeEvolution.Edge("e3", "n3", "nc", Math.sqrt(2), Math.sqrt(2)));
        var ports = List.of(
                noFlux("p0", n0, -1, 0), noFlux("p1", n1, 3, 0),
                noFlux("p2", n2, 3, 1), noFlux("p3", n3, -1, 1));
        return new SparseLandscapeEvolution.Mesh(context, List.of(n0, n1, n2, n3, nc), edges,
                Set.of("n0", "n1", "n2", "n3"), ports, "disjoint controls", true, "all exterior faces surveyed");
    }
    private static SparseLandscapeEvolution.BoundaryPort noFlux(String id, SparseLandscapeEvolution.Node node, double x, double z) {
        return SparseLandscapeEvolution.BoundaryPort.noFlux(id, "boundary", node.endpoint(),
                new SparseLandscapeEvolution.Endpoint("outside/" + id, x, z));
    }
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
    private static void rejects(Runnable action, String message) { try { action.run(); throw new AssertionError(message); } catch (IllegalArgumentException | IllegalStateException expected) { } }
}
