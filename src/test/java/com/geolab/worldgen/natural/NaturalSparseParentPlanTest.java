package com.geolab.worldgen.natural;

import com.geolab.worldgen.metre.StagedMetrePatch;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;

/** Prescribed finite-boundary laboratory cases, not natural-world approval. */
public final class NaturalSparseParentPlanTest {
    private static final int SPACING = 16;
    private static final String HOST = "surveyed-test-host";
    private static int checks;

    public static void main(String[] args) {
        sharedHistoryAndCanonicalSamples();
        windowOrderAndNames();
        explicitSupportExpansion();
        boundedWorkAndExpansion();
        missingAndStaleInputs();
        supportedPortAccounts();
        unknownHillslopeExterior();
        naturalHostIsNotBoundaryProof();
        envelopeAndCapabilityRejections();
        System.out.println("NATURAL_SPARSE_PARENT_PLAN_TEST_OK checks=" + checks
                + " finite_fixture_only=true natural_world_approved=false");
    }

    private static void sharedHistoryAndCanonicalSamples() {
        var source = new SurveyedFixture();
        var windows = List.of(window("left", -20, -12, 40, 30), window("right", 0, -4, 20, 20));
        var parent = compile(windows, source, plan(true), limits(2_000_000, 2));
        complete(parent);
        check(parent.evolution().history().size() == 2, "one parent executes the actual ordered history");
        check(parent.mesh().nodes().size() == 72, "global coarse geometry independent of native window area");
        check(parent.triangles().size() == 120, "four positive-area triangles per coarse square");
        double expectedArea = 6 * 5 * SPACING * SPACING;
        close(parent.mesh().nodes().stream().mapToDouble(SparseLandscapeEvolution.Node::areaSquareMetres).sum(),
                expectedArea, "disjoint barycentric areas cover one support exactly");
        var left = parent.sample(windows.get(0)); var right = parent.sample(windows.get(1));
        check(left.parentFingerprint().equals(right.parentFingerprint()), "windows reference one physical parent");
        for (int z = -12; z < 18; z++) for (int x = -20; x < 20; x++) {
            var before = left.beforeAt(x, z); var after = left.at(x, z);
            check(before.equals(parent.reconstruction().initial().sample(x, z)), "all before-column values are canonical");
            check(after.equals(parent.reconstruction().finalField().sample(x, z)), "all final-column values are canonical");
            if (x >= 0 && z >= -4 && z < 16)
                check(after.equals(right.at(x, z)), "overlapping windows cannot have different geometry or materials");
        }
        double[][] borders = {{-48, -32}, {48, 48}, {-16, 0}, {-8, -8}, {0, 0}, {16, 16},
                {7.999999999, 8}, {8.000000001, 8}, {-0.0, 0.0}, {-17.25, 3.75}};
        for (var coordinate : borders) {
            check(parent.column(coordinate[0], coordinate[1]).equals(
                    parent.reconstruction().finalField().sample(coordinate[0], coordinate[1])),
                    "edge/corner selection preserves every double and the canonical triangle ID");
        }
        rejects(() -> left.at(20, 0), "window does not leak outside its observation bounds");
        rejects(() -> parent.sample(window("outside", 200, 200, 1, 1)), "window cannot invent exterior support");
        rejects(() -> parent.column(49, 0), "no extrapolated native column");
        close(parent.evolution().solidBalance().residualCubicMetres(), 0, "solid ledger balances");
        close(parent.evolution().waterBalance().residualCubicMetres(), 0, "water ledger balances");
        check(parent.evolution().waterBalance().retainedRunoffCubicMetres() > 0, "closed walls retain accounted runoff");
        close(parent.reconstruction().finalSolidVolumeCubicMetres(),
                parent.evolution().solidBalance().finalSedimentCubicMetres(), "reconstruction retains measured solid inventory");
        check(source.reads.values().stream().allMatch(count -> count == 1), "each global fact is sampled once");
        check(parent.workConsumed() <= 2_000_000, "one deterministic budget covers preparation, solving and freezing");
    }

    private static void windowOrderAndNames() {
        var a = window("a", -20, -12, 40, 30); var b = window("b", 0, -4, 20, 20);
        var first = compile(List.of(a, b), new SurveyedFixture(), plan(true), limits(2_000_000, 2));
        var reversed = compile(List.of(b, a), new SurveyedFixture(), plan(true), limits(2_000_000, 2));
        var renamed = compile(List.of(new NaturalSparseParentPlan.Window("other-first", b.bounds()),
                new NaturalSparseParentPlan.Window("other-second", a.bounds())), new SurveyedFixture(), plan(true), limits(2_000_000, 2));
        complete(first); complete(reversed); complete(renamed);
        check(first.fingerprint().equals(reversed.fingerprint()), "window order changes neither history nor work");
        check(first.fingerprint().equals(renamed.fingerprint()), "accounting names are not physical or random salts");
        check(first.mesh().fingerprint().equals(renamed.mesh().fingerprint()), "global mesh does not inherit slot names");
        rejects(() -> compile(List.of(a, a), new SurveyedFixture(), plan(true), limits(2_000_000, 2)),
                "ambiguous observation identities rejected");
    }

    private static void explicitSupportExpansion() {
        var windows = List.of(window("observation", 0, 0, 17, 17));
        var source = expandingSource();
        var expanded = compile(windows, source, plan(true), limits(2_000_000, 2));
        complete(expanded);
        check(expanded.expansions() == 1, "explicit exterior dependency expands exactly one parent band");
        check(expanded.mesh().nodes().stream().anyMatch(node -> node.xMetres() == -32), "requested upstream square is included");
        check(source.reads.values().stream().allMatch(count -> count == 1), "expansion reuses already sampled global nodes");
        check(expanded.boundaryWitnesses().values().stream().noneMatch(witness ->
                witness.kind() == NaturalSparseParentPlan.BoundaryKind.EXPAND), "only final complete exterior receipts survive freezing");
        var reordered = compile(windows, expandingSource(), plan(true), limits(2_000_000, 2));
        complete(reordered);
        check(expanded.fingerprint().equals(reordered.fingerprint()), "re-expansion is deterministic");
    }

    private static void boundedWorkAndExpansion() {
        var windows = List.of(window("observation", 0, 0, 17, 17));
        var exhausted = compile(windows, new SurveyedFixture(), plan(true), limits(1, 2));
        unknown(exhausted, NaturalSparseParentPlan.UnknownReason.WORK_EXHAUSTED);
        check(exhausted.workConsumed() <= 1, "source/face preparation cannot exceed fixed budget");
        var nodeBound = compile(windows, new SurveyedFixture(), plan(true), new NaturalSparseParentPlan.Limits(SPACING, 5, 2_000_000, 2));
        unknown(nodeBound, NaturalSparseParentPlan.UnknownReason.WORK_EXHAUSTED);
        var expansionBound = compile(windows, expandingSource(), plan(true), limits(2_000_000, 0));
        unknown(expansionBound, NaturalSparseParentPlan.UnknownReason.EXPANSION_EXHAUSTED);
        check(expansionBound.expansions() == 0 && expansionBound.evolution() == null, "unclosed work envelope never evolves");
        var ample = compile(windows, expandingSource(), plan(true), limits(2_000_000, 2));
        complete(ample);
        long tight = ample.workConsumed() - 1;
        var sharedBudget = compile(windows, expandingSource(), plan(true), limits(tight, 2));
        check(sharedBudget.status() == NaturalSparseParentPlan.Status.UNKNOWN, "expansion cannot reset work allowance");
        check(sharedBudget.workConsumed() <= tight, "all accepted work stays within the shared allowance");
        rejects(() -> sharedBudget.column(0, 0), "partial history cannot become a native column");
    }

    private static void missingAndStaleInputs() {
        var windows = List.of(window("observation", -5, -5, 10, 10));
        var absentNode = new SurveyedFixture() {
            @Override public NaturalSparseParentPlan.NodeData node(NaturalSparseParentPlan.NodeKey key) { return null; }
        };
        unknown(compile(windows, absentNode, plan(true), limits(2_000_000, 2)), NaturalSparseParentPlan.UnknownReason.INVALID_SOURCE);
        var absentBoundary = new SurveyedFixture() {
            @Override public NaturalSparseParentPlan.BoundaryWitness boundary(NaturalSparseParentPlan.BoundaryQuery query) { return null; }
        };
        unknown(compile(windows, absentBoundary, plan(true), limits(2_000_000, 2)), NaturalSparseParentPlan.UnknownReason.INVALID_SOURCE);
        var staleBoundary = new SurveyedFixture() {
            @Override public NaturalSparseParentPlan.BoundaryWitness boundary(NaturalSparseParentPlan.BoundaryQuery query) {
                return new NaturalSparseParentPlan.BoundaryWitness(NaturalSparseParentPlan.BoundaryKind.CERTIFIED_DIVIDE,
                        "old-history", "Prescribed laboratory wall", true, 0, false, false, 0, 0, 0);
            }
        };
        unknown(compile(windows, staleBoundary, plan(true), limits(2_000_000, 2)), NaturalSparseParentPlan.UnknownReason.INVALID_SOURCE);
        rejects(() -> NaturalSparseParentPlan.compile(new NaturalSparseParentPlan.Identity(12,
                NaturalMetrePlanSource.MODEL_ID, "recipe", "different-host", 0), windows, new SurveyedFixture(), plan(true), limits(2_000_000, 2)),
                "wrong frozen host cannot produce a shared parent");
    }

    private static void supportedPortAccounts() {
        var source = new SurveyedFixture() {
            @Override public NaturalSparseParentPlan.BoundaryWitness boundary(NaturalSparseParentPlan.BoundaryQuery query) {
                return new NaturalSparseParentPlan.BoundaryWitness(NaturalSparseParentPlan.BoundaryKind.SUPPORTED_PORT,
                        query.fingerprint(), "Prescribed finite upstream laboratory inventory and fixed receiver", false,
                        .001, true, true, 2, 5, .03);
            }
        };
        var parent = compile(List.of(window("observation", -5, -5, 10, 10)), source, plan(false), limits(2_000_000, 2));
        complete(parent);
        double sourceStock = parent.mesh().ports().stream().mapToDouble(SparseLandscapeEvolution.BoundaryPort::sourceSolidCubicMetres).sum();
        var solid = parent.evolution().solidBalance();
        check(solid.suppliedSourceCubicMetres() > 0 && solid.suppliedSourceCubicMetres() <= sourceStock,
                "actual boundary material delivery consumes finite stock");
        close(solid.suppliedSourceCubicMetres() + solid.remainingSourceCubicMetres(), sourceStock,
                "source inventory is not replenished between epochs");
        double years = parent.plan().epochs().stream().mapToDouble(SparseLandscapeEvolution.Epoch::durationYears).sum();
        close(parent.evolution().waterBalance().boundaryInflowCubicMetres(),
                parent.mesh().ports().size() * .001 * years * SparseLandscapeEvolution.SECONDS_PER_YEAR,
                "water inflow uses declared m3/second and executed history duration");
        close(solid.residualCubicMetres(), 0, "port delivery and exports conserve solid");
        close(parent.evolution().waterBalance().residualCubicMetres(), 0, "port rainfall/import/storage/export water balance");
    }

    private static void unknownHillslopeExterior() {
        var source = new SurveyedFixture() {
            @Override public NaturalSparseParentPlan.BoundaryWitness boundary(NaturalSparseParentPlan.BoundaryQuery query) {
                return new NaturalSparseParentPlan.BoundaryWitness(NaturalSparseParentPlan.BoundaryKind.SUPPORTED_PORT,
                        query.fingerprint(), "Only water/solid stream ports surveyed", false, 0, true, true, 0, 0, .03);
            }
        };
        var parent = compile(List.of(window("observation", -5, -5, 10, 10)), source, plan(true), limits(2_000_000, 2));
        unknown(parent, NaturalSparseParentPlan.UnknownReason.BOUNDARY_UNKNOWN);
        check(parent.evolution() == null && !parent.mesh().completeExteriorSupport(), "stream receipts do not prove hillslope closure");
        check(parent.detail().contains("hillslope"), "unresolved physical interaction is reported");
    }

    private static void naturalHostIsNotBoundaryProof() {
        var field = new NaturalTerrainField(440088799599254137L, true);
        var source = NaturalSparseParentPlan.naturalSource(field, 256, new SparseLandscapeEvolution.Parameters(.5, .001, .02, .01), .7);
        var identity = new NaturalSparseParentPlan.Identity(440088799599254137L, NaturalMetrePlanSource.MODEL_ID,
                "frozen-natural-test-recipe", field.fingerprint(), 4);
        var parent = NaturalSparseParentPlan.compile(identity, List.of(window("a", -10, -10, 21, 21)), source,
                plan(true), new NaturalSparseParentPlan.Limits(256, 2_000, 2_000_000, 2));
        unknown(parent, NaturalSparseParentPlan.UnknownReason.BOUNDARY_UNKNOWN);
        check(parent.evolution() == null, "real seeded host never evolves with fabricated zero exterior accounts");
        check(parent.boundaryWitnesses().values().stream().allMatch(w -> w.kind() == NaturalSparseParentPlan.BoundaryKind.UNKNOWN),
                "actual missing upstream/material receipts remain UNKNOWN");
        check(parent.workConsumed() > 0 && parent.workConsumed() < 2_000_000, "bounded sparse host reads avoid whole native-window scan");
        var wrongSpacing = NaturalSparseParentPlan.compile(identity, List.of(window("a", 0, 0, 1, 1)), source,
                plan(true), new NaturalSparseParentPlan.Limits(16, 2_000, 2_000_000, 2));
        unknown(wrongSpacing, NaturalSparseParentPlan.UnknownReason.INVALID_SOURCE);
    }

    private static void envelopeAndCapabilityRejections() {
        var source = new SurveyedFixture() {
            @Override public NaturalSparseParentPlan.NodeData node(NaturalSparseParentPlan.NodeKey key) {
                return new NaturalSparseParentPlan.NodeData(4000, 1, .2, 0, 0,
                        new SparseLandscapeEvolution.Parameters(0, 0, 0, 0));
            }
        };
        unknown(compile(List.of(window("observation", 0, 0, 1, 1)), source, plan(true), limits(2_000_000, 2)),
                NaturalSparseParentPlan.UnknownReason.INVALID_SOURCE);
        rejects(() -> new SparseLandscapeEvolution.Epoch("ice", 1, 1, Set.of(SparseLandscapeEvolution.Process.GLACIER)),
                "no generic sparse river executor pretends to produce a glacier");
        rejects(() -> new SparseLandscapeEvolution.Epoch("relict", 1, 1, Set.of(SparseLandscapeEvolution.Process.RELICT)),
                "relict history requires an actual dedicated executor");
    }

    private static SurveyedFixture expandingSource() {
        return new SurveyedFixture() {
            @Override public NaturalSparseParentPlan.BoundaryWitness boundary(NaturalSparseParentPlan.BoundaryQuery query) {
                return query.outside().x() == -2 && query.outside().z() == 0
                        ? NaturalSparseParentPlan.BoundaryWitness.expand(query, "Include the prescribed upstream laboratory square")
                        : super.boundary(query);
            }
        };
    }

    private static class SurveyedFixture implements NaturalSparseParentPlan.Source {
        final TreeMap<NaturalSparseParentPlan.NodeKey, Integer> reads = new TreeMap<>();
        @Override public String fingerprint() { return "prescribed-finite-laboratory-model-v1"; }
        @Override public String hostFingerprint() { return HOST; }
        @Override public NaturalSparseParentPlan.NodeData node(NaturalSparseParentPlan.NodeKey key) {
            reads.merge(key, 1, Integer::sum);
            double x = key.xMetres(SPACING), z = key.zMetres(SPACING);
            return new NaturalSparseParentPlan.NodeData(-200 + .03 * x + .01 * z,
                    4 + .2 * Math.sin(x / 50) * Math.cos(z / 70),
                    key.kind() == NaturalSparseParentPlan.NodeKind.CORNER ? .25 : .35, 1.2, .3,
                    new SparseLandscapeEvolution.Parameters(.4, .00002, .02, .01));
        }
        @Override public NaturalSparseParentPlan.BoundaryWitness boundary(NaturalSparseParentPlan.BoundaryQuery query) {
            return NaturalSparseParentPlan.BoundaryWitness.divide(query,
                    "Prescribed impermeable test wall held for this entire history, not a natural rectangle divide");
        }
    }

    private static NaturalSparseParentPlan.Window window(String id, int x, int z, int width, int depth) {
        return new NaturalSparseParentPlan.Window(id, new StagedMetrePatch.Bounds(x, z, width, depth));
    }
    private static NaturalSparseParentPlan.Limits limits(long work, int expansions) {
        return new NaturalSparseParentPlan.Limits(SPACING, 2_000, work, expansions);
    }
    private static SparseLandscapeEvolution.Plan plan(boolean diffusion) {
        var processes = diffusion ? Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION, SparseLandscapeEvolution.Process.STREAM_EROSION)
                : Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION);
        return new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("earlier", .1, 1, processes),
                new SparseLandscapeEvolution.Epoch("later", .1, 1.1, processes)),
                new SparseLandscapeEvolution.Limits(2_000, 4_000, 256, 2_000_000, .1, 1e-8, .2, 1e-8));
    }
    private static NaturalSparseParentPlan.Result compile(List<NaturalSparseParentPlan.Window> windows,
                                                          NaturalSparseParentPlan.Source source,
                                                          SparseLandscapeEvolution.Plan plan,
                                                          NaturalSparseParentPlan.Limits limits) {
        return NaturalSparseParentPlan.compile(new NaturalSparseParentPlan.Identity(12, NaturalMetrePlanSource.MODEL_ID,
                "frozen-recipe", HOST, 2), windows, source, plan, limits);
    }
    private static void complete(NaturalSparseParentPlan.Result result) {
        check(result.status() == NaturalSparseParentPlan.Status.COMPLETE, "prescribed fixture failed: " + result.reason() + ": " + result.detail());
        check(result.evolution() != null && result.reconstruction() != null, "complete result has executed/frozen history");
    }
    private static void unknown(NaturalSparseParentPlan.Result result, NaturalSparseParentPlan.UnknownReason reason) {
        check(result.status() == NaturalSparseParentPlan.Status.UNKNOWN && result.reason() == reason,
                "wrong unresolved reason: " + result.reason() + ": " + result.detail());
        rejects(() -> result.sample(window("no-partial", 0, 0, 1, 1)), "unresolved evidence cannot become an observation field");
        rejects(() -> result.initialColumn(0, 0), "unresolved initial facts cannot pass as executable history");
    }
    private static void close(double actual, double expected, String message) {
        check(Math.abs(actual - expected) <= 1e-8 * Math.max(1, Math.abs(expected)), message + ": " + actual + " != " + expected);
    }
    private static void check(boolean ok, String message) { checks++; if (!ok) throw new AssertionError(message); }
    private static void rejects(Runnable action, String message) {
        checks++;
        try { action.run(); throw new AssertionError(message); }
        catch (IllegalArgumentException | IllegalStateException expected) { }
    }
}
