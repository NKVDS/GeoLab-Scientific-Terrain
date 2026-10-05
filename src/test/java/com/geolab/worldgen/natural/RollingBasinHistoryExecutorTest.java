package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/** Controlled fixtures for the rolling ledger; no fixture is a production seed. */
public final class RollingBasinHistoryExecutorTest {
    private static final SparseLandscapeEvolution.Parameters INERT = new SparseLandscapeEvolution.Parameters(0, 0, 0, 0);

    public static void main(String[] args) {
        orderAndTieAreStable();
        unknownExteriorIsTransactional();
        finitePortReceiptAndClock();
        simultaneousDonorsRemainFinite();
        longChainIsIterative();
        System.out.println("RollingBasinHistoryExecutorTest: PASS");
    }

    private static void orderAndTieAreStable() {
        SparseLandscapeEvolution.Mesh a = mesh(List.of(node("a", 0, 0, 10), node("b", 10, 0, 0), node("c", 0, 10, 0)),
                List.of(edge("ab", "a", "b"), edge("ac", "a", "c")));
        List<SparseLandscapeEvolution.Node> reversed = new ArrayList<>(a.nodes()); Collections.reverse(reversed);
        List<SparseLandscapeEvolution.Edge> edges = new ArrayList<>(a.edges()); Collections.reverse(edges);
        SparseLandscapeEvolution.Mesh b = new SparseLandscapeEvolution.Mesh(a.context(), reversed, edges, a.boundaryNodeIds(), a.ports(), "fixture disjoint control areas", true, "fixture measured exterior");
        var plan = plan(2);
        var authority = authority(a);
        var ra = RollingBasinHistoryExecutor.execute(a, plan, authority);
        var rb = RollingBasinHistoryExecutor.execute(b, plan, authority);
        check(ra.status() == RollingBasinHistoryExecutor.Status.COMPLETE, "stable fixture completes");
        check(ra.fingerprint().equals(rb.fingerprint()), "node/edge order cannot alter stable history ID");
        check(ra.initialTopology().get("a").equals("UNOBSERVED"), "unobserved initial route is not guessed from a rectangle/elevation");
    }

    private static void unknownExteriorIsTransactional() {
        SparseLandscapeEvolution.Mesh m = mesh(List.of(node("a", 0, 0, 1), node("b", 10, 0, 0)), List.of(edge("ab", "a", "b")));
        var bad = new RollingBasinHistoryExecutor.BoundaryAuthority("ports", Set.of("b"), "", false);
        var r = RollingBasinHistoryExecutor.execute(m, plan(1), bad);
        check(r.status() == RollingBasinHistoryExecutor.Status.UNKNOWN, "incomplete exterior is UNKNOWN");
        check(r.receipts().isEmpty() && r.kernelResult() == null, "rejection happens before kernel mutation");
    }

    private static void finitePortReceiptAndClock() {
        SparseLandscapeEvolution.Mesh m = mesh(List.of(node("a", 0, 0, 2), node("b", 10, 0, 0)), List.of(edge("ab", "a", "b")));
        var r = RollingBasinHistoryExecutor.execute(m, plan(50), authority(m));
        check(r.status() == RollingBasinHistoryExecutor.Status.COMPLETE, "50-year supported history completes");
        check(r.kernelResult().history().size() == 1 && close(r.kernelResult().history().get(0).executedYears(), 50), "complete physical clock is retained");
        check(close(r.kernelResult().solidBalance().residualCubicMetres(), 0), "solid conservation closes");
        for (var receipt : r.receipts()) check(receipt.importedSolidCubicMetres() >= 0 && receipt.exportedSolidCubicMetres() >= 0, "port receipts are finite and nonnegative");
    }

    private static void longChainIsIterative() {
        List<SparseLandscapeEvolution.Node> nodes = new ArrayList<>(); List<SparseLandscapeEvolution.Edge> edges = new ArrayList<>();
        for (int i = 0; i < 160; i++) nodes.add(node("n" + i, i * 10, 0, 160 - i));
        for (int i = 0; i < 159; i++) edges.add(edge("e" + i, "n" + i, "n" + (i + 1)));
        var m = mesh(nodes, edges); var r = RollingBasinHistoryExecutor.execute(m, plan(1), authority(m));
        check(r.status() == RollingBasinHistoryExecutor.Status.COMPLETE, "long nonrecursive chain completes");
        check(r.initialTopology().size() == 160, "every node receives a topology identity");
    }

    private static void simultaneousDonorsRemainFinite() {
        var p = new SparseLandscapeEvolution.Parameters(.01, 0, 0, 0);
        var nodes = List.of(new SparseLandscapeEvolution.Node("a", 0, 0, 100, 0, 10, .5, 0, 1, p),
                new SparseLandscapeEvolution.Node("b", 0, 10, 100, 0, 10, .5, 0, 1, p),
                new SparseLandscapeEvolution.Node("c", 10, 5, 100, 0, 0, .5, 0, 1, p));
        var m = mesh(nodes, List.of(new SparseLandscapeEvolution.Edge("ac", "a", "c", Math.sqrt(125), 10), new SparseLandscapeEvolution.Edge("bc", "b", "c", Math.sqrt(125), 10)));
        var plan = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("donor-limit", 20, 0, Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION))),
                new SparseLandscapeEvolution.Limits(100, 100, 1000, 100000, 1, .001, .2, 1e-9));
        var r = RollingBasinHistoryExecutor.execute(m, plan, authority(m));
        check(r.status() == RollingBasinHistoryExecutor.Status.COMPLETE, "simultaneous donor diffusion completes");
        check(r.kernelResult().nodes().stream().allMatch(n -> n.sedimentBulkThicknessMetres() >= 0), "donors cannot overdraw shared receiver");
        check(close(r.kernelResult().solidBalance().residualCubicMetres(), 0), "simultaneous donor solid stock closes");
    }

    private static SparseLandscapeEvolution.Plan plan(double years) {
        return new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("fixed-50x200y", years, 0, Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION))),
                new SparseLandscapeEvolution.Limits(10_000, 20_000, 100_000, 2_000_000, 5, .001, .2, 1e-9));
    }

    private static RollingBasinHistoryExecutor.BoundaryAuthority authority(SparseLandscapeEvolution.Mesh m) {
        return new RollingBasinHistoryExecutor.BoundaryAuthority("ports", m.boundaryNodeIds(), "measured fixture exterior inventory", true);
    }

    private static SparseLandscapeEvolution.Mesh mesh(List<SparseLandscapeEvolution.Node> nodes, List<SparseLandscapeEvolution.Edge> edges) {
        SparseLandscapeEvolution.Node sink = nodes.get(nodes.size() - 1);
        var port = new SparseLandscapeEvolution.BoundaryPort("outlet", "ports", "fixture measured outlet", sink.endpoint(), new SparseLandscapeEvolution.Endpoint("outside", sink.xMetres() + 10, sink.zMetres()),
                SparseLandscapeEvolution.BoundaryMode.SUPPORTED, -1, 0, true, false, 0, 0, 0);
        var context = new SparseLandscapeEvolution.Context("rolling-fixture", "rolling-fixture-host", "rolling-history", "ports", TallWorldSpec.scientificBareRock());
        return new SparseLandscapeEvolution.Mesh(context, nodes, edges, Set.of(sink.id()), List.of(port), "fixture disjoint control areas", true, "fixture measured exterior");
    }

    private static SparseLandscapeEvolution.Node node(String id, double x, double z, double thickness) {
        return new SparseLandscapeEvolution.Node(id, x, z, 100, 0, thickness, .5, 0, 1, INERT);
    }
    private static SparseLandscapeEvolution.Edge edge(String id, String a, String b) { return new SparseLandscapeEvolution.Edge(id, a, b, 10, 10); }
    private static boolean close(double a, double b) { return Math.abs(a - b) < 1e-8; }
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
}
