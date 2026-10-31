package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Unit contract for the explicit, not-yet-production F08 path transaction. */
public final class SparseFootSlopeAccumulationTest {
    private static int checks;
    private SparseFootSlopeAccumulationTest() {}

    public static void main(String[] args) {
        var mesh = mesh();
        var routes = List.of(new SparseFootSlopeAccumulation.Route("wall-foot-a", List.of("source", "mid", "foot")));
        var result = SparseFootSlopeAccumulation.settle(mesh,
                Map.of("source", 100.0, "mid", 0.0, "foot", 0.0), routes,
                Map.of("mid", 20.0, "foot", 80.0), .7, 1e-10, 1e-12, 8);
        check(!result.moves().isEmpty(), "downhill route deposits from existing source stock");
        check(result.solidResidualCubicMetres() < 1e-9, "route preserves total solid inventory");
        check(result.depositedSolidCubicMetres() > 0, "accepted route has positive deposition");
        check(result.finalSolidByNode().get("source") < 100.0, "source stock is debited exactly once");
        check(result.remainingCapacityByNode().get("mid") < 20.0, "receiver capacity is consumed");
        check(result.fingerprint().length() == 64, "transaction has deterministic identity");

        var capped = SparseFootSlopeAccumulation.settle(mesh,
                Map.of("source", 100.0, "mid", 0.0, "foot", 0.0), routes,
                Map.of("mid", .1, "foot", 0.0), .7, 1e-10, 1e-12, 8);
        check(capped.moves().size() == 1 && capped.refusals().stream()
                        .anyMatch(r -> r.reason().startsWith("RECEIVER_CAPACITY_EXHAUSTED:foot")),
                "capacity exhaustion refuses the downstream continuation without minting stock");
        check(capped.solidResidualCubicMetres() < 1e-9, "capacity refusal still conserves stock");

        var uphill = SparseFootSlopeAccumulation.settle(mesh,
                Map.of("source", 0.0, "mid", 0.0, "foot", 100.0),
                List.of(new SparseFootSlopeAccumulation.Route("uphill", List.of("foot", "mid"))),
                Map.of("mid", 20.0), .7, 1e-10, 1e-12, 8);
        check(uphill.moves().isEmpty() && uphill.refusals().stream()
                        .anyMatch(r -> r.reason().startsWith("NO_DOWNHILL_CAPACITY")),
                "uphill route refuses without changing inventory");
        check(uphill.solidResidualCubicMetres() < 1e-9, "uphill refusal conserves stock");

        var branching = branchingMesh();
        var dispersed = SparseFootSlopeAccumulation.settle(branching,
                Map.of("source", 100.0, "left", 0.0, "right", 0.0, "foot", 0.0),
                List.of(new SparseFootSlopeAccumulation.Route("source-left", List.of("source", "left")),
                        new SparseFootSlopeAccumulation.Route("source-right", List.of("source", "right"))),
                Map.of("left", 40.0, "right", 40.0), .7, 1e-10, 1e-12, 8);
        check(dispersed.moves().size() == 2, "one source can disperse into both downhill receivers");
        check(dispersed.finalSolidByNode().get("left") > 0 && dispersed.finalSolidByNode().get("right") > 0,
                "dispersed receivers both receive existing stock");

        var merged = SparseFootSlopeAccumulation.settle(branchingMeshForMerge(),
                Map.of("source-a", 50.0, "source-b", 50.0, "foot", 0.0),
                List.of(new SparseFootSlopeAccumulation.Route("a-foot", List.of("source-a", "foot")),
                        new SparseFootSlopeAccumulation.Route("b-foot", List.of("source-b", "foot"))),
                Map.of("foot", 100.0), .7, 1e-10, 1e-12, 8);
        check(merged.moves().size() == 2, "two downhill sources can merge at one receiver");
        check(merged.finalSolidByNode().get("foot") > 0, "merged receiver records positive deposited stock");
        check(merged.solidResidualCubicMetres() < 1e-9, "merge conserves total solid inventory");

        rejects(() -> SparseFootSlopeAccumulation.settle(mesh,
                Map.of("source", 100.0, "mid", 0.0, "foot", 0.0),
                List.of(new SparseFootSlopeAccumulation.Route("foreign", List.of("source", "outside"))),
                Map.of("mid", 20.0), .7, 1e-10, 1e-12, 8), "foreign route node is rejected");
        rejects(() -> SparseFootSlopeAccumulation.settle(mesh,
                Map.of("source", 100.0, "mid", 0.0, "foot", 0.0),
                List.of(new SparseFootSlopeAccumulation.Route("jump", List.of("source", "foot"))),
                Map.of("foot", 20.0), .7, 1e-10, 1e-12, 8), "route cannot invent a missing mesh edge");
        rejects(() -> SparseFootSlopeAccumulation.settle(meshWithSolidExport(),
                Map.of("source", 100.0, "mid", 0.0, "foot", 0.0), routes,
                Map.of("mid", 20.0, "foot", 80.0), .7, 1e-10, 1e-12, 8),
                "route cannot silently use a solid-export boundary node");
        rejects(() -> SparseFootSlopeAccumulation.settle(mesh,
                Map.of("source", 100.0, "mid", 0.0), routes,
                Map.of("mid", 20.0, "foot", 80.0), .7, 1e-10, 1e-12, 8),
                "source ledger must cover the complete mesh identity");
        rejects(() -> SparseFootSlopeAccumulation.settle(mesh,
                Map.of("source", 100.0, "mid", 0.0, "foot", 0.0), routes,
                Map.of("mid", 20.0, "foreign", 80.0), .7, 1e-10, 1e-12, 8),
                "receiver capacity cannot reference a foreign mesh identity");
        rejects(() -> SparseFootSlopeAccumulation.settle(mesh,
                Map.of("source", 100.0, "mid", 0.0), routes,
                Map.of("mid", 20.0, "foot", 80.0), .7, 1e-10, 1e-12, 8),
                "source ledger must cover the complete mesh identity");
        rejects(() -> SparseFootSlopeAccumulation.settle(mesh,
                Map.of("source", 100.0, "mid", 0.0, "foot", 0.0), routes,
                Map.of("mid", 20.0, "foreign", 80.0), .7, 1e-10, 1e-12, 8),
                "receiver capacity cannot reference a foreign mesh identity");
        System.out.println("SPARSE_FOOT_SLOPE_ACCUMULATION_OK checks=" + checks
                + " moves=" + result.moves().size() + " deposited=" + result.depositedSolidCubicMetres()
                + " refusals=" + result.refusals().size() + " production_connected=false");
    }

    private static SparseLandscapeEvolution.Mesh mesh() {
        var p = new SparseLandscapeEvolution.Parameters(0, 0, 0, 0);
        var nodes = List.of(
                new SparseLandscapeEvolution.Node("source", 0, 0, 100, 140, 1, .2, 0, 0, p),
                new SparseLandscapeEvolution.Node("mid", 10, 0, 90, 100, 0, .2, 0, 0, p),
                new SparseLandscapeEvolution.Node("foot", 20, 0, 80, 60, 0, .2, 0, 0, p));
        var edges = List.of(new SparseLandscapeEvolution.Edge("source-mid", "source", "mid", 10, 10),
                new SparseLandscapeEvolution.Edge("mid-foot", "mid", "foot", 10, 10));
        return new SparseLandscapeEvolution.Mesh(
                new SparseLandscapeEvolution.Context("foot-test", "host", "unit", "closed", TallWorldSpec.scientificBareRock()),
                nodes, edges, Set.of(), List.of(), "disjoint", true, "closed");
    }

    private static SparseLandscapeEvolution.Mesh meshWithSolidExport() {
        var base = mesh();
        var port = new SparseLandscapeEvolution.BoundaryPort("out", "closed", "supported outlet",
                new SparseLandscapeEvolution.Endpoint("source", 0, 0),
                new SparseLandscapeEvolution.Endpoint("outside", -10, 0),
                SparseLandscapeEvolution.BoundaryMode.SUPPORTED, 120, 0, true, true, 0, 0, 0);
        return new SparseLandscapeEvolution.Mesh(base.context(), base.nodes(), base.edges(),
                Set.of("source"), List.of(port), "disjoint", true, "closed");
    }

    private static SparseLandscapeEvolution.Mesh branchingMesh() {
        var p = new SparseLandscapeEvolution.Parameters(0, 0, 0, 0);
        var nodes = List.of(
                new SparseLandscapeEvolution.Node("source", 0, 0, 100, 140, 1, .2, 0, 0, p),
                new SparseLandscapeEvolution.Node("left", 10, -5, 90, 70, 0, .2, 0, 0, p),
                new SparseLandscapeEvolution.Node("right", 10, 5, 90, 70, 0, .2, 0, 0, p),
                new SparseLandscapeEvolution.Node("foot", 20, 0, 80, 50, 0, .2, 0, 0, p));
        var edges = List.of(new SparseLandscapeEvolution.Edge("source-left", "source", "left", Math.sqrt(125), 10),
                new SparseLandscapeEvolution.Edge("source-right", "source", "right", Math.sqrt(125), 10),
                new SparseLandscapeEvolution.Edge("left-foot", "left", "foot", Math.sqrt(125), 10),
                new SparseLandscapeEvolution.Edge("right-foot", "right", "foot", Math.sqrt(125), 10));
        return new SparseLandscapeEvolution.Mesh(
                new SparseLandscapeEvolution.Context("branching", "host", "unit", "closed", TallWorldSpec.scientificBareRock()),
                nodes, edges, Set.of(), List.of(), "disjoint", true, "closed");
    }

    private static SparseLandscapeEvolution.Mesh branchingMeshForMerge() {
        var p = new SparseLandscapeEvolution.Parameters(0, 0, 0, 0);
        var a = new SparseLandscapeEvolution.Node("source-a", -10, 0, 100, 140, 1, .2, 0, 0, p);
        var b = new SparseLandscapeEvolution.Node("source-b", -10, 10, 100, 130, 1, .2, 0, 0, p);
        var foot = new SparseLandscapeEvolution.Node("foot", 0, 5, 120, 40, 0, .2, 0, 0, p);
        var edges = List.of(new SparseLandscapeEvolution.Edge("a-foot", "source-a", "foot", Math.sqrt(125), 10),
                new SparseLandscapeEvolution.Edge("b-foot", "source-b", "foot", Math.sqrt(125), 10));
        return new SparseLandscapeEvolution.Mesh(
                new SparseLandscapeEvolution.Context("merge", "host", "unit", "closed", TallWorldSpec.scientificBareRock()),
                List.of(a, b, foot), edges, Set.of(), List.of(), "disjoint", true, "closed");
    }

    private static void check(boolean ok, String message) { checks++; if (!ok) throw new AssertionError(message); }
    private static void rejects(Runnable action, String message) {
        checks++;
        try { action.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError(message);
    }
}
