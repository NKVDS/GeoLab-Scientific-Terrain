package com.geolab.worldgen.natural;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

/** Focused finite-column contract for the pre-production F08 projection. */
public final class SparseFootSlopeColumnAllocationTest {
    private static int checks;
    private SparseFootSlopeColumnAllocationTest() {}

    public static void main(String[] args) {
        var transaction = SparseFootSlopeAccumulationTestFixture.transaction();
        var result = SparseFootSlopeColumnAllocation.allocate(transaction, Map.of(
                "foot", List.of(
                        new SparseFootSlopeColumnAllocation.Column("foot-b", "foot", 10, .5),
                        new SparseFootSlopeColumnAllocation.Column("foot-a", "foot", 10, .5))), 1e-12);
        check(result.requestedSolidCubicMetres() == 20.0, "only net terminal receiver stock is requested");
        check(result.depositedSolidCubicMetres() == 10.0, "finite columns accept only their explicit capacity");
        check(result.omittedSolidCubicMetres() == 10.0, "capacity remainder remains an explicit omission");
        check(result.deposits().get(0).columnId().equals("foot-a"), "column order is canonical");
        check(result.columnIdsByReceiver().get("foot").equals(List.of("foot-a", "foot-b")),
                "result retains canonical receiver column identity");
        check(result.fingerprint().length() == 64, "allocation has deterministic identity");

        var missing = SparseFootSlopeColumnAllocation.allocate(transaction, Map.of(), 1e-12);
        check(missing.deposits().isEmpty() && missing.omissions().size() == 1,
                "missing receiver columns refuse the whole finite projection");
        check(missing.omittedSolidCubicMetres() == 20.0, "missing columns preserve the requested balance");

        var reordered = new LinkedHashMap<String, List<SparseFootSlopeColumnAllocation.Column>>();
        reordered.put("foot", List.of(
                new SparseFootSlopeColumnAllocation.Column("foot-a", "foot", 10, .5),
                new SparseFootSlopeColumnAllocation.Column("foot-b", "foot", 10, .5)));
        var reorderedResult = SparseFootSlopeColumnAllocation.allocate(transaction, reordered, 1e-12);
        check(result.fingerprint().equals(reorderedResult.fingerprint()), "fingerprint ignores receiver and column input order");

        var tiny = SparseFootSlopeColumnAllocation.allocate(transaction, Map.of(
                "foot", List.of(new SparseFootSlopeColumnAllocation.Column("foot-tiny", "foot", 1, 19.999999999999))), 1e-6);
        check(tiny.omittedSolidCubicMetres() > 0, "tiny remainder is explicit");
        check(tiny.omissions().stream().anyMatch(o -> o.reason().equals("BELOW_VOLUME_TOLERANCE_REMAINDER")),
                "tiny remainder carries an explicit reason");

        var zeroCapacity = SparseFootSlopeColumnAllocation.allocate(transaction, Map.of(
                "foot", List.of(new SparseFootSlopeColumnAllocation.Column("foot-zero", "foot", 10, 0))), 1e-6);
        check(zeroCapacity.deposits().isEmpty() && zeroCapacity.omittedSolidCubicMetres() == 20,
                "zero capacity remains an omission without a zero-height deposit");

        rejects(() -> SparseFootSlopeColumnAllocation.allocate(transaction, Map.of(
                "mid", List.of(new SparseFootSlopeColumnAllocation.Column("mid-a", "mid", 1, 1))), 1e-6),
                "extra receiver key rejected");
        rejects(() -> SparseFootSlopeColumnAllocation.allocate(transaction, Map.of(
                "foot", List.of(new SparseFootSlopeColumnAllocation.Column("foreign-a", "mid", 1, 1))), 1e-6),
                "foreign column owner rejected");
        rejects(() -> new SparseFootSlopeColumnAllocation.Column("overflow", "mid", Double.MAX_VALUE, 2),
                "column capacity overflow rejected");
        rejects(() -> new SparseFootSlopeColumnAllocation.Result(Map.of("foot", 1.0),
                Map.of("foot", List.of("foot-a")),
                List.of(new SparseFootSlopeColumnAllocation.Deposit("foreign", "mid-a", 1, 1)), List.of(), "manual"),
                "result foreign deposit rejected");
        System.out.println("SPARSE_FOOT_SLOPE_COLUMN_ALLOCATION_OK checks=" + checks
                + " requested=" + result.requestedSolidCubicMetres()
                + " deposited=" + result.depositedSolidCubicMetres()
                + " omitted=" + result.omittedSolidCubicMetres()
                + " production_connected=false");
    }

    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }

    private static void rejects(Runnable action, String message) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            checks++;
            return;
        }
        throw new AssertionError(message);
    }

    /** Shared fixture keeps this contract test independent from a world generator. */
    static final class SparseFootSlopeAccumulationTestFixture {
        private SparseFootSlopeAccumulationTestFixture() {}

        static SparseFootSlopeAccumulation.Result transaction() {
            var p = new SparseLandscapeEvolution.Parameters(0, 0, 0, 0);
            var nodes = List.of(
                    new SparseLandscapeEvolution.Node("source", 0, 0, 100, 140, 1, .2, 0, 0, p),
                    new SparseLandscapeEvolution.Node("mid", 10, 0, 90, 100, 0, .2, 0, 0, p),
                    new SparseLandscapeEvolution.Node("foot", 20, 0, 80, 60, 0, .2, 0, 0, p));
            var edges = List.of(new SparseLandscapeEvolution.Edge("source-mid", "source", "mid", 10, 10),
                    new SparseLandscapeEvolution.Edge("mid-foot", "mid", "foot", 10, 10));
            var mesh = new SparseLandscapeEvolution.Mesh(
                    new SparseLandscapeEvolution.Context("foot-test", "host", "unit", "closed",
                            com.geolab.worldgen.height.TallWorldSpec.scientificBareRock()),
                    nodes, edges, java.util.Set.of(), List.of(), "disjoint", true, "closed");
            return SparseFootSlopeAccumulation.settle(mesh,
                    Map.of("source", 100.0, "mid", 0.0, "foot", 0.0),
                    List.of(new SparseFootSlopeAccumulation.Route("wall-foot-a", List.of("source", "mid", "foot"))),
                    Map.of("mid", 20.0, "foot", 80.0), .7, 1e-10, 1e-12, 8);
        }
    }
}
