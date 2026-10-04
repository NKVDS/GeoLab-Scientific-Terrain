package com.geolab.worldgen.natural;

import com.geolab.worldgen.metre.StagedMetrePatch;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Shared sparse evidence fixtures, not native voxel or natural-world approval. */
public final class SharedNaturalRegionCompilerTest {
    private static int checks;

    public static void main(String[] args) {
        sharedViewsAndOrder();
        unknownCannotBecomeGeometry();
        boundedCompilation();
        exactIdentityAndWindowAdmission();
        System.out.println("SHARED_NATURAL_REGION_COMPILER_OK checks=" + checks
                + " native_realization=false game_tested=false");
    }

    private static void sharedViewsAndOrder() {
        var source = new CountingSource(false);
        var result = compile(windows(), source, limits());
        check(result.parent().status() == NaturalSparseParentPlan.Status.COMPLETE, "analytical shared parent completes");
        check(result.views().size() == 3, "all windows read one complete parent");
        var right = result.view("right");
        var crossing = result.view("crossing");
        check(right.parentFingerprint().equals(crossing.parentFingerprint()), "crossing views retain exact same parent identity");
        check(right.at(0, 0).equals(crossing.at(0, 0)), "overlapping observations read exact same final column");
        check(right.beforeAt(0, 0).equals(crossing.beforeAt(0, 0)), "observations read exact same original physical column");
        check(right.at(0, 0).bulkSedimentThicknessMetres() == 1, "real initial sediment survives stationary fixture history");
        check(result.materialLedger() == result.parent().reconstruction().materialLedger(), "no per-window material ledger or stock clone");
        check(result.waterLedger() == result.parent().reconstruction().waterLedger(), "no per-window water inventory");
        check(result.materialLedger().initialSedimentCubicMetres() > 0, "positive solid comes from explicit supplied node state");
        check(result.materialLedger().detachedBedrockCubicMetres() == 0
                && result.materialLedger().suppliedSourceCubicMetres() == 0, "stationary fixture mints no bedrock cut or source credit");
        check(result.history().size() == 1 && result.history().getFirst().complete(), "all observers share actually executed complete epoch");
        for (int z : List.of(-8, -1, 0, 1, 7)) for (int x : List.of(-8, -1, 0, 1, 7)) {
            check(result.parent().column(x, z).equals(result.parent().reconstruction().after().sample(x, z)),
                    "final observation matches canonical reconstructed triangle, including edges and negative coordinates");
            check(result.parent().initialColumn(x, z).equals(result.parent().reconstruction().before().sample(x, z)),
                    "original observation matches canonical shared reconstruction");
        }
        int before = source.totalNodeReads();
        int boundaryBefore = source.boundaryReads;
        for (int repeat = 0; repeat < 8; repeat++) {
            result.view("left").at(-1, 0);
            result.view("right").at(0, 0);
        }
        check(source.totalNodeReads() == before && source.boundaryReads == boundaryBefore, "reading windows never reruns parent planning");
        check(source.nodes.values().stream().allMatch(count -> count == 1), "global nodes are prepared once for all windows");

        var reversed = List.of(windows().get(2), windows().get(1), windows().get(0));
        var otherSource = new CountingSource(false);
        var repeat = compile(reversed, otherSource, limits());
        check(result.fingerprint().equals(repeat.fingerprint()), "observation order does not change shared compiler identity");
        check(result.parent().fingerprint().equals(repeat.parent().fingerprint()), "observation order does not change physical history");
        check(result.view("right").at(0, 0).equals(repeat.view("right").at(0, 0)), "observation order preserves final material and runoff samples");
        check(source.totalNodeReads() == otherSource.totalNodeReads(), "canonical shared requests visit same global nodes");
        rejects(() -> right.at(-1, 0), "view does not extrapolate outside its observation bounds");
        rejects(() -> result.view("absent"), "missing view is not zero-filled");
    }

    private static void unknownCannotBecomeGeometry() {
        var source = new CountingSource(true);
        var result = compile(windows(), source, limits());
        check(result.parent().status() == NaturalSparseParentPlan.Status.UNKNOWN, "missing actual exterior evidence remains UNKNOWN");
        check(result.parent().evolution() == null, "unknown physical cut blocks solver execution");
        check(result.views().isEmpty(), "unknown parent exposes no fabricated physical columns");
        rejects(() -> result.view("right"), "unknown parent cannot be observed as valid");
        rejects(result::materialLedger, "unknown parent has no native or sparse material receipt");
        rejects(result::waterLedger, "unknown parent has no water receipt");
        rejects(result::history, "unknown exterior cannot claim executed history");
    }

    private static void boundedCompilation() {
        var limited = compile(windows(), new CountingSource(false), new NaturalSparseParentPlan.Limits(16, 256, 1, 0));
        check(limited.parent().status() == NaturalSparseParentPlan.Status.UNKNOWN, "work exhaustion reports UNKNOWN rather than impossible terrain");
        check(limited.views().isEmpty(), "budget exhaustion supplies no uncommitted window views");
        var nodeLimited = compile(windows(), new CountingSource(false), new NaturalSparseParentPlan.Limits(16, 5, 100_000, 0));
        check(nodeLimited.parent().status() == NaturalSparseParentPlan.Status.UNKNOWN, "node budget bounds shared sparse allocation");
    }

    private static void exactIdentityAndWindowAdmission() {
        var source = new CountingSource(false);
        var duplicate = List.of(windows().getFirst(), windows().getFirst());
        rejects(() -> compile(duplicate, source, limits()), "duplicate observer identity refused before planning");
        check(source.totalNodeReads() == 0 && source.boundaryReads == 0, "invalid observer identity consumes no physical producer");
        rejects(() -> compile(List.of(), source, limits()), "empty observed parent is not a coverage success");
        var wrong = new NaturalSparseParentPlan.Identity(7, NaturalMetrePlanSource.MODEL_ID, "fixed-test-recipe", "wrong-host", 1);
        rejects(() -> SharedNaturalRegionCompiler.compile(wrong, windows(), source, history(), limits()), "source cannot replace saved host identity");

        var region = new NaturalMetrePlanSource.RegionKey(-2, 3);
        var observed = NaturalMetrePlanSource.observationWindows(region);
        long area = observed.stream().mapToLong(window -> (long) window.bounds().width() * window.bounds().depth()).sum();
        check(observed.size() == 10, "all ten approved accounting positions remain present");
        check(area == (long) NaturalMetrePlanSource.SUPPORT.width() * NaturalMetrePlanSource.SUPPORT.depth(), "observation partition retains full physical area");
        check(observed.stream().map(NaturalSparseParentPlan.Window::id).distinct().count() == 10, "negative region retains stable unique observer IDs");
    }

    private static SharedNaturalRegionCompiler.Result compile(List<NaturalSparseParentPlan.Window> windows,
                                                               CountingSource source,
                                                               NaturalSparseParentPlan.Limits limits) {
        var identity = new NaturalSparseParentPlan.Identity(7, NaturalMetrePlanSource.MODEL_ID,
                "fixed-test-recipe", source.hostFingerprint(), 1);
        return SharedNaturalRegionCompiler.compile(identity, windows, source, history(), limits);
    }

    private static List<NaturalSparseParentPlan.Window> windows() {
        return List.of(new NaturalSparseParentPlan.Window("left", new StagedMetrePatch.Bounds(-8, -8, 8, 16)),
                new NaturalSparseParentPlan.Window("right", new StagedMetrePatch.Bounds(0, -8, 8, 16)),
                new NaturalSparseParentPlan.Window("crossing", new StagedMetrePatch.Bounds(-1, -1, 3, 3)));
    }

    private static SparseLandscapeEvolution.Plan history() {
        return new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("analytical-stationary", 1, 1,
                Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION))),
                new SparseLandscapeEvolution.Limits(256, 2048, 8, 100_000, 1, 1e-6, .2, 1e-9));
    }

    private static NaturalSparseParentPlan.Limits limits() {
        return new NaturalSparseParentPlan.Limits(16, 256, 100_000, 0);
    }

    private static final class CountingSource implements NaturalSparseParentPlan.Source {
        private final boolean unknown;
        private final Map<NaturalSparseParentPlan.NodeKey, Integer> nodes = new HashMap<>();
        private int boundaryReads;

        private CountingSource(boolean unknown) { this.unknown = unknown; }
        @Override public String fingerprint() { return "analytical-flat-boundary-fixture/" + unknown; }
        @Override public String hostFingerprint() { return "analytical-flat-host-v1"; }
        @Override public NaturalSparseParentPlan.NodeData node(NaturalSparseParentPlan.NodeKey key) {
            nodes.merge(key, 1, Integer::sum);
            return new NaturalSparseParentPlan.NodeData(250, 1, .2, 0, .5,
                    new SparseLandscapeEvolution.Parameters(.02, 0, .01, 1));
        }
        @Override public NaturalSparseParentPlan.BoundaryWitness boundary(NaturalSparseParentPlan.BoundaryQuery query) {
            boundaryReads++;
            return unknown ? NaturalSparseParentPlan.BoundaryWitness.unknown(query, "Fixture explicitly lacks exterior evidence")
                    : NaturalSparseParentPlan.BoundaryWitness.divide(query,
                            "Analytical fixture has globally constant elevation, zero rain, no supplied stock, and zero diffusive gradient for the whole epoch");
        }
        private int totalNodeReads() { return nodes.values().stream().mapToInt(Integer::intValue).sum(); }
    }

    private static void rejects(Runnable action, String message) {
        try { action.run(); }
        catch (IllegalArgumentException | IllegalStateException expected) { checks++; return; }
        throw new AssertionError(message);
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
