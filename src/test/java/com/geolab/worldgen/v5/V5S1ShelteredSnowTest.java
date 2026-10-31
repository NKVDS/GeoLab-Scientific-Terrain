package com.geolab.worldgen.v5;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Bounded single-ray shelter experiment, not the calibrated Winstral et al. model. */
public final class V5S1ShelteredSnowTest {
    private V5S1ShelteredSnowTest() {}
    public static void main(String[] args) {
        var request = new V5S1SceneRequest(73, 5, 5, 4, 1000, 0, 1, 4, 2);
        var flat = field(1000); var ridge = field(1003); var groove = field(997);
        var east = forcing(.06, .6, 0); var west = forcing(.06, .6, Math.PI);
        var plane = compile(request, flat, east);
        check(plane.cells().stream().allMatch(c -> c.receivedWaterEquivalentMetres() == 0
                && plane.shelterRadians(c.x(), c.z()) == 0), "plane shelter and receiver");
        var eastRidge = compile(request, ridge, east); var westRidge = compile(request, ridge, west);
        int x = 10, z = 8, index = z * 16 + x;
        System.out.println("SNOW_V3_RIDGE east_shelter=" + eastRidge.shelterRadians(x, z)
                + " west_shelter=" + westRidge.shelterRadians(x, z) + " east_cell=" + eastRidge.cells().get(index)
                + " west_cell=" + westRidge.cells().get(index));
        close(eastRidge.shelterRadians(x, z), Math.atan(.375), 1e-12, "east shelter analytic oracle");
        close(westRidge.shelterRadians(x, z), -Math.atan(.375), 1e-12, "west shelter analytic oracle");
        check(eastRidge.cells().get(index).receivedWaterEquivalentMetres()
                != westRidge.cells().get(index).receivedWaterEquivalentMetres(), "wind reversal received SWE");
        check(eastRidge.cells().get(index).localWaterEquivalentMetres()
                != westRidge.cells().get(index).localWaterEquivalentMetres(), "wind reversal donated SWE");
        var eastGroove = compile(request, groove, east); var westGroove = compile(request, groove, west);
        check(eastGroove.shelterRadians(x, z) != westGroove.shelterRadians(x, z), "groove wind reversal shelter");
        closed(eastGroove); closed(westGroove);
        var boundaryFixture = compile(request, flat, forcing(.06, .6, 0, 1, -2, .003));
        check(boundaryFixture.ledger().boundaryWindExportWaterEquivalentCubicMetres() > 0,
                "edge donor exports beyond finite fetch");
        var suspendedFixture = compile(request, flat, forcing(.06, .6, Math.PI / 2, 1, -2, .003));
        check(suspendedFixture.ledger().suspendedWaterEquivalentCubicMetres() > 0,
                "interior donor with no lee receiver remains suspended");
        var diagonal = compile(request, field(1000), forcing(.06, .6, Math.PI / 4, 1, -2, .003));
        check(diagonal.ledger().boundaryWindExportWaterEquivalentCubicMetres() == 0
                && diagonal.ledger().suspendedWaterEquivalentCubicMetres() > 0,
                "rounded diagonal samples outside fetch are not boundary export");
        var thawed = compile(request, ridge, forcing(.06, .6, 0, 16, 2, .003));
        check(thawed.cells().stream().anyMatch(c -> c.meltWaterEquivalentMetres() > 0
                && c.retainedWaterEquivalentMetres() > 0), "positive melt preserves remaining SWE");
        closed(boundaryFixture); closed(suspendedFixture); closed(diagonal); closed(thawed);
        var calm = forcing(.06, 0, 0);
        var oldCalm = V5S1SnowSnapshot.compile(request, "fixture", ridge, calm, V5S1SnowSnapshot.Limits.development());
        var newCalm = compile(request, ridge, calm);
        check(oldCalm.cells().equals(newCalm.cells()) && oldCalm.ledger().equals(newCalm.ledger()), "calm physical equivalence");
        check(oldCalm.modelVersion().equals(V5S1SnowSnapshot.MODEL)
                && newCalm.modelVersion().equals(V5S1SnowSnapshot.SHELTERED_MODEL)
                && !oldCalm.fingerprint().equals(newCalm.fingerprint()), "separate identities");
        closed(plane); closed(eastRidge); closed(westRidge); closed(newCalm);
        var empty = compile(request, ridge, forcing(0, .6, 0));
        check(empty.ledger().retainedWaterEquivalentCubicMetres() == 0, "zero precipitation"); closed(empty);
        rejects(() -> V5S1SnowSnapshot.compileSheltered(request, "fixture", flat, east,
                new V5S1SnowSnapshot.Limits(255, 100000)), "cell limit");
        rejects(() -> V5S1SnowSnapshot.compileSheltered(request, "fixture", flat, east,
                new V5S1SnowSnapshot.Limits(256, 2000)), "work limit");
        var polls = new java.util.concurrent.atomic.AtomicInteger();
        expectCancelled(() -> PlanningCancellation.run(() -> polls.incrementAndGet() >= 100,
                () -> compile(request, ridge, east)), "cancellation");
        check(compile(request, ridge, east).fingerprint().equals(eastRidge.fingerprint()), "deterministic recovery");

        var actual = V5S1SceneGenerator.generateExperimentalFiniteSourceFill(V5S1SceneRequest.defaultScene(73));
        var forcing = V5S1SnowSnapshot.Forcing.development(actual.request());
        var old = V5S1SnowSnapshot.compile(actual.request(), actual.history().fingerprint(),
                actual.reconstruction().finalField(), forcing, V5S1SnowSnapshot.Limits.development());
        check(old.fingerprint().equals(actual.snow().fingerprint()) && old.cells().equals(actual.snow().cells()),
                "default v2 scene identity");
        var next = V5S1SnowSnapshot.compileSheltered(actual.request(), actual.history().fingerprint(),
                actual.reconstruction().finalField(), forcing, V5S1SnowSnapshot.Limits.development());
        int width = (int) ((actual.request().width() - 1) * actual.request().cellSizeMetres());
        boolean[] increased = new boolean[next.cells().size()]; int changed = 0, bare = 0, exposed = 0, bareExposed = 0, witness = -1;
        for (int i = 0; i < increased.length; i++) {
            var before = old.cells().get(i); var after = next.cells().get(i);
            if (before.layers() != after.layers()) { changed++; if (witness < 0) witness = i; }
            increased[i] = after.layers() > before.layers();
            if (after.layers() == 0) bare++;
            if (after.solarExposure() > .8) exposed++;
            if (after.layers() == 0 && after.solarExposure() > .8) bareExposed++;
        }
        int component = largest(increased, width);
        System.out.println("SNOW_V3_SCENE changed=" + changed + " largest_increased=" + component
                + " bare=" + bare + " exposed=" + exposed + " bare_exposed=" + bareExposed + " witness="
                + (witness < 0 ? "none" : (witness % width) + ":" + (witness / width))
                + " old_ledger=" + old.ledger() + " new_ledger=" + next.ledger());
        closed(old); closed(next);
        check(changed >= 64 && component >= 32 && bare > 0 && exposed > 0 && bareExposed > 0,
                "fixed v26 scene feasibility");
        System.out.println("SNOW_V3_FEASIBLE calibrated=false native_world=false");
    }
    private static V5S1SnowSnapshot.Forcing forcing(double precipitation, double mobile, double azimuth) {
        return new V5S1SnowSnapshot.Forcing(precipitation, -4, -2, 1000, 0, 2, .003, 300, azimuth, mobile, 16);
    }
    private static V5S1SnowSnapshot.Forcing forcing(double precipitation, double mobile, double azimuth,
                                                     int fetch, double thaw, double melt) {
        return new V5S1SnowSnapshot.Forcing(precipitation, -4, thaw, 1000, 0, 2, melt, 300, azimuth, mobile, fetch);
    }
    private static V5S1SnowSnapshot.Result compile(V5S1SceneRequest request,
            SparseHistoryReconstruction.FrozenField field, V5S1SnowSnapshot.Forcing forcing) {
        return V5S1SnowSnapshot.compileSheltered(request, "fixture", field, forcing, V5S1SnowSnapshot.Limits.development());
    }
    private static int largest(boolean[] included, int width) {
        boolean[] seen = new boolean[included.length]; int largest = 0, height = included.length / width;
        for (int i = 0; i < included.length; i++) if (included[i] && !seen[i]) {
            int size = 0; var q = new ArrayDeque<Integer>(); q.add(i); seen[i] = true;
            while (!q.isEmpty()) {
                int p = q.remove(), x = p % width, z = p / width; size++;
                if (x > 0) add(p - 1, included, seen, q); if (x + 1 < width) add(p + 1, included, seen, q);
                if (z > 0) add(p - width, included, seen, q); if (z + 1 < height) add(p + width, included, seen, q);
            }
            largest = Math.max(largest, size);
        }
        return largest;
    }
    private static void add(int i, boolean[] included, boolean[] seen, ArrayDeque<Integer> q) {
        if (included[i] && !seen[i]) { seen[i] = true; q.add(i); }
    }
    private static void closed(V5S1SnowSnapshot.Result result) {
        var l = result.ledger(); double tolerance = Math.max(1, l.precipitationWaterEquivalentCubicMetres()) * 1e-9;
        check(Math.abs(l.residualWaterEquivalentCubicMetres()) <= tolerance, "SWE balance");
        check(Math.abs((l.realizedSnowCubicMetres() + l.unrepresentedSnowCubicMetres())
                * result.forcing().snowDensityKilogramsPerCubicMetre() / 1000 - l.retainedWaterEquivalentCubicMetres())
                <= tolerance, "native depth plus remainder");
    }
    private static SparseHistoryReconstruction.FrozenField field(double centerElevation) {
        var p = new SparseLandscapeEvolution.Parameters(0, 0, 0, 0);
        var nodes = List.of(new SparseLandscapeEvolution.Node("a", 0, 0, 256.0 / 6, 1000, .2, 0, 0, 0, p),
                new SparseLandscapeEvolution.Node("b", 16, 0, 256.0 / 6, 1000, .2, 0, 0, 0, p),
                new SparseLandscapeEvolution.Node("c", 16, 16, 256.0 / 6, 1000, .2, 0, 0, 0, p),
                new SparseLandscapeEvolution.Node("d", 0, 16, 256.0 / 6, 1000, .2, 0, 0, 0, p),
                new SparseLandscapeEvolution.Node("m", 8, 8, 256.0 / 3, centerElevation, .2, 0, 0, 0, p));
        var context = new SparseLandscapeEvolution.Context("plane", "plane", "plane", "plane", TallWorldSpec.scientificBareRock());
        var edges = new ArrayList<SparseLandscapeEvolution.Edge>();
        var ports = new ArrayList<SparseLandscapeEvolution.BoundaryPort>();
        for (var n : nodes.subList(0, 4)) {
            edges.add(new SparseLandscapeEvolution.Edge("e/" + n.id(), n.id(), "m", 8 * Math.sqrt(2), 8 * Math.sqrt(2)));
            ports.add(SparseLandscapeEvolution.BoundaryPort.noFlux("p/" + n.id(), "plane", n.endpoint(),
                    new SparseLandscapeEvolution.Endpoint("outside/" + n.id(), n.xMetres() * 2 - 8, n.zMetres() * 2 - 8)));
        }
        var mesh = new SparseLandscapeEvolution.Mesh(context, nodes, edges, Set.of("a", "b", "c", "d"), ports,
                "disjoint plane controls", true, "complete exterior");
        var plan = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("flat", .01, 1,
                Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION))),
                new SparseLandscapeEvolution.Limits(8, 8, 8, 100_000, 1, 1e-8, .2, 1e-8));
        var triangles = List.of(new SparseHistoryReconstruction.Triangle("ab", "a", "b", "m"),
                new SparseHistoryReconstruction.Triangle("bc", "b", "c", "m"),
                new SparseHistoryReconstruction.Triangle("cd", "c", "d", "m"),
                new SparseHistoryReconstruction.Triangle("da", "d", "a", "m"));
        return SparseHistoryReconstruction.freeze(mesh, plan, SparseLandscapeEvolution.evolve(mesh, plan), triangles).finalField();
    }
    private static void check(boolean ok, String reason) { if (!ok) throw new AssertionError("snow v3 NO_GO: " + reason); }
    private static void close(double actual, double expected, double tolerance, String reason) {
        check(Math.abs(actual - expected) <= tolerance, reason + " expected=" + expected + " actual=" + actual);
    }
    private static void expectCancelled(Runnable action, String reason) {
        try { action.run(); } catch (PlanningCancellation.Cancelled expected) { return; }
        throw new AssertionError("snow v3 NO_GO: expected cancellation: " + reason);
    }
    private static void rejects(Runnable action, String reason) {
        try { action.run(); } catch (IllegalArgumentException | IllegalStateException | PlanningCancellation.Cancelled expected) { return; }
        throw new AssertionError("snow v3 NO_GO: " + reason);
    }
}
