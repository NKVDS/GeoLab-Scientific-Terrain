package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Focused JVM checks for the bounded F08 native projection adapter. */
public final class SparseFootSlopeNativeProjectionTest {
    private static int checks;
    private SparseFootSlopeNativeProjectionTest() {}

    public static void main(String[] args) {
        var transaction = SparseFootSlopeColumnAllocationTest.SparseFootSlopeAccumulationTestFixture.transaction();
        var frozen = frozen(0.20);
        var samples = frozen.finalField().sampleNativeFootprints(0, 0, 2, 2);
        var integrated = samples.at(0, 0);
        check(integrated.supported() && integrated.column().xMetres() == 0.5
                        && integrated.column().zMetres() == 0.5,
                "native footprint sample represents the complete cell at its centre");
        close(integrated.column().bulkSedimentThicknessMetres(), .20,
                "complete metre footprint preserves the constant physical field");
        close(integrated.column().solidPerAreaMetres(), .16,
                "footprint integral preserves solid mass independently of bulk porosity");
        var exterior = frozen.finalField().sampleNativeFootprints(-1, 0, 1, 1).at(-1, 0);
        check(!exterior.supported() && exterior.column() == null,
                "unsupported metre footprint remains explicit instead of becoming zero capacity");
        var ownership = Map.of("foot", List.of(
                new SparseFootSlopeNativeProjection.NativeCoordinate(1, 0),
                new SparseFootSlopeNativeProjection.NativeCoordinate(0, 0)));
        var projected = SparseFootSlopeNativeProjection.project(transaction, samples, ownership, 1e-9);
        check(projected.depositedSolidCubicMetres() > 0, "supported native columns receive finite material");
        check(projected.projectionOmissions().isEmpty(), "supported ownership has no projection omissions");
        check(projected.fingerprint().length() == 64, "native projection has deterministic identity");

        var unsupported = SparseFootSlopeNativeProjection.project(transaction, samples,
                Map.of("foot", List.of(new SparseFootSlopeNativeProjection.NativeCoordinate(99, 99))), 1e-9);
        check(unsupported.depositedSolidCubicMetres() == 0, "unsupported coordinate cannot receive material");
        check(unsupported.projectionOmissions().stream()
                .anyMatch(value -> value.reason().equals("UNSUPPORTED_NATIVE_COORDINATE")),
                "unsupported coordinate is explicit");
        check(unsupported.omittedSolidCubicMetres() == 20.0, "unsupported projection keeps allocator conservation");

        var zeroSamples = frozen(0.0).finalField().sampleNativeFootprints(0, 0, 1, 1);
        var zero = SparseFootSlopeNativeProjection.project(transaction, zeroSamples,
                Map.of("foot", List.of(new SparseFootSlopeNativeProjection.NativeCoordinate(0, 0))), 1e-9);
        check(zero.depositedSolidCubicMetres() == 0, "zero-capacity native column receives no material");
        check(zero.projectionOmissions().stream()
                .anyMatch(value -> value.reason().equals("ZERO_FINITE_COLUMN_CAPACITY")),
                "zero capacity is explicit");

        rejects(() -> SparseFootSlopeNativeProjection.project(transaction, samples,
                Map.of("foreign", List.of(new SparseFootSlopeNativeProjection.NativeCoordinate(0, 0))), 1e-9),
                "foreign receiver rejected");
        rejects(() -> SparseFootSlopeNativeProjection.project(transaction, samples,
                Map.of("foot", List.of(new SparseFootSlopeNativeProjection.NativeCoordinate(0, 0),
                        new SparseFootSlopeNativeProjection.NativeCoordinate(0, 0))), 1e-9),
                "duplicate native coordinate rejected");

        var shifted = frozen.finalField().sampleNativeFootprints(0, 0, 1, 1);
        var shiftedProjection = SparseFootSlopeNativeProjection.project(transaction, shifted, ownership, 1e-9);
        check(!projected.fingerprint().equals(shiftedProjection.fingerprint()),
                "sample window identity participates in projection fingerprint");
        System.out.println("SPARSE_FOOT_SLOPE_NATIVE_PROJECTION_OK checks=" + checks
                + " deposited=" + projected.depositedSolidCubicMetres()
                + " omitted=" + projected.omittedSolidCubicMetres()
                + " production_connected=false");
    }

    private static SparseHistoryReconstruction.Frozen frozen(double sedimentBulkThickness) {
        var mesh = mesh(sedimentBulkThickness);
        var parameters = new SparseLandscapeEvolution.Parameters(.01, 1, 0, 0);
        var plan = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch(
                "e0", .01, 1, Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION))),
                new SparseLandscapeEvolution.Limits(8, 8, 8, 100_000, 1, 1e-8, .2, 1e-8));
        var result = SparseLandscapeEvolution.evolve(mesh, plan);
        check(result.status() == SparseLandscapeEvolution.Status.COMPLETE, "reconstruction fixture solver completes");
        var triangles = List.of(new SparseHistoryReconstruction.Triangle("t1", "n0", "n1", "nc"),
                new SparseHistoryReconstruction.Triangle("t2", "n1", "n2", "nc"),
                new SparseHistoryReconstruction.Triangle("t3", "n2", "n3", "nc"),
                new SparseHistoryReconstruction.Triangle("t4", "n3", "n0", "nc"));
        return SparseHistoryReconstruction.freeze(mesh, plan, result, triangles);
    }

    private static SparseLandscapeEvolution.Mesh mesh(double sedimentBulkThickness) {
        var context = new SparseLandscapeEvolution.Context("projection", "host", "stage", "boundary",
                TallWorldSpec.scientificBareRock());
        var p = new SparseLandscapeEvolution.Parameters(0, 0, 0, 0);
        var n0 = new SparseLandscapeEvolution.Node("n0", 0, 0, 2.0 / 3, -100, sedimentBulkThickness, .2, 0, 0, p);
        var n1 = new SparseLandscapeEvolution.Node("n1", 2, 0, 2.0 / 3, -99, sedimentBulkThickness, .2, 0, 0, p);
        var n2 = new SparseLandscapeEvolution.Node("n2", 2, 2, 2.0 / 3, -98, sedimentBulkThickness, .2, 0, 0, p);
        var n3 = new SparseLandscapeEvolution.Node("n3", 0, 2, 2.0 / 3, -99, sedimentBulkThickness, .2, 0, 0, p);
        var nc = new SparseLandscapeEvolution.Node("nc", 1, 1, 4.0 / 3, -99.5, sedimentBulkThickness, .2, 0, 0, p);
        var edges = List.of(new SparseLandscapeEvolution.Edge("e0", "n0", "nc", Math.sqrt(2), Math.sqrt(2)),
                new SparseLandscapeEvolution.Edge("e1", "n1", "nc", Math.sqrt(2), Math.sqrt(2)),
                new SparseLandscapeEvolution.Edge("e2", "n2", "nc", Math.sqrt(2), Math.sqrt(2)),
                new SparseLandscapeEvolution.Edge("e3", "n3", "nc", Math.sqrt(2), Math.sqrt(2)));
        var ports = List.of(noFlux("p0", n0, -1, 0), noFlux("p1", n1, 3, 0),
                noFlux("p2", n2, 3, 1), noFlux("p3", n3, -1, 1));
        return new SparseLandscapeEvolution.Mesh(context, List.of(n0, n1, n2, n3, nc), edges,
                Set.of("n0", "n1", "n2", "n3"), ports, "disjoint controls", true,
                "all exterior faces surveyed");
    }

    private static SparseLandscapeEvolution.BoundaryPort noFlux(String id,
                                                                  SparseLandscapeEvolution.Node node,
                                                                  double x, double z) {
        return SparseLandscapeEvolution.BoundaryPort.noFlux(id, "boundary", node.endpoint(),
                new SparseLandscapeEvolution.Endpoint("outside/" + id, x, z));
    }

    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }

    private static void close(double actual, double expected, String message) {
        check(Math.abs(actual - expected) <= 1e-12, message);
    }

    private static void rejects(Runnable action, String message) {
        try {
            action.run();
        } catch (IllegalArgumentException | IllegalStateException expected) {
            checks++;
            return;
        }
        throw new AssertionError(message);
    }
}
