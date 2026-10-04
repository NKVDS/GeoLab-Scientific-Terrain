package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.natural.GlobalNaturalHistory.NodeKey;
import com.geolab.worldgen.natural.GlobalNaturalHistory.Source;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.Identity;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeData;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.TreeSet;

/** Initial dry-graph and test-only fixed-surface adapter parity, not production
 * history, lake authority or native-world approval. */
public final class InitialDrainageGraphTest {
    private static final int SPACING = 64;
    private static final String HOST = "initial-irregular-fixture-host";
    private static final SparseLandscapeEvolution.Parameters PARAMETERS =
            new SparseLandscapeEvolution.Parameters(.03, 2e-7, .001, .001);
    private static int checks;

    public static void main(String[] args) {
        boolean realOnly = List.of(args).contains("--real-only");
        boolean fixturesOnly = List.of(args).contains("--fixtures-only");
        if (!realOnly) {
            irregularGlobalCatchment();
            basinIdentityAndSeedOrder();
            strictDescentAndPlateaux();
            numericTieHistoryParity();
            allFixedAllowances();
            missingChangingAndInvalidSources();
            sourceSpacingContracts();
            addressingAndPublicContracts();
        }
        if (!fixturesOnly) {
            actualSeededHost();
            actualInitialEnvironmentParity();
        }
        System.out.println("INITIAL_DRAINAGE_GRAPH_TEST_OK checks=" + checks
                + " initial_dry_graph_only=true whole_history_certified=false natural_world_approved=false");
    }

    private static void irregularGlobalCatchment() {
        var fixture = irregular(-17, -23);
        NodeKey sink = key(-17, -23);
        var result = discover(List.of(key(-14, -21)), fixture, generous());
        complete(result);
        var basin = result.basinFor(key(-14, -21));
        var expected = new TreeSet<>(fixture.heights.keySet());
        for (NodeKey core : fixture.heights.keySet()) expected.addAll(adjacent(core));
        check(basin.sink().equals(sink), "irregular negative-address basin reaches its true sink");
        check(basin.nodes().keySet().equals(expected), "all and only globally upstream nodes included, without rectangle walls");
        check(!expected.contains(key(-17, -21)), "deformed fixture retains a genuine nonrectangular shape");
        check(result.discoveredUpstreamNodes() == expected.size(), "upstream count includes each member once");
        var reference = referenceMembers(fixture, sink, -22, -10, -28, -17);
        check(reference.equals(expected), "independent finite exhaustive routing agrees with global basin membership");
        var sampled = new TreeSet<>(expected);
        int crossingFaces = 0;
        for (NodeKey node : expected) {
            var item = basin.nodes().get(node);
            check(item.key().equals(node) && item.data().equals(fixture.facts(node)), "physical facts preserved without substitution");
            close(item.areaSquareMetres(), (double) SPACING * SPACING, "full square area is independent of basin perimeter");
            check(item.receiver().equals(referenceReceiver(fixture, node)), "strict receiver and slope equal independent reference");
            for (NodeKey neighbour : adjacent(node)) {
                sampled.add(neighbour);
                sampled.addAll(adjacent(neighbour));
                if (!expected.contains(neighbour)) crossingFaces++;
            }
        }
        check(result.sampledNodes() == sampled.size() && fixture.reads.keySet().equals(sampled),
                "every outer neighbour receiver reads its complete four-neighbour stencil");
        check(fixture.reads.values().stream().allMatch(count -> count == 1), "source sampled once per global key including exterior probes");
        check(basin.boundaryFaces().size() == 2 * crossingFaces, "both directions of every crossing square face retained");
        for (var face : basin.boundaryFaces().values()) {
            check(expected.contains(face.inside()) && !expected.contains(face.outside()), "face flags identify actual membership");
            check(adjacent(face.from()).contains(face.to()), "no diagonal or synthetic perimeter face");
            var reverse = basin.boundaryFaces().get("face/" + face.to().id() + "->" + face.from().id());
            check(reverse != null && reverse.fromInside() != face.fromInside(), "directed crossing observation has its canonical reverse");
            check(reverse.fromData().equals(face.toData()) && reverse.toData().equals(face.fromData()), "reverse facts are the same physical data");
            check(face.fromData().equals(fixture.facts(face.from())) && face.toData().equals(fixture.facts(face.to())), "boundary material and rainfall remain real facts");
            close(face.distanceMetres(), SPACING, "orthogonal centres have spacing distance");
            close(face.faceWidthMetres(), SPACING, "square-CV boundary face has full spacing width");
            check(face.fromReceiver().equals(referenceReceiver(fixture, face.from()))
                    && face.toReceiver().equals(referenceReceiver(fixture, face.to())), "boundary receiver exclusion is checked on both endpoints");
        }
        check(basin.limitation().contains("Initial dry graph only") && !basin.limitation().contains("NO_FLUX"),
                "initial catchment does not claim historical no-flux authority");
        unsupported(() -> basin.nodes().clear(), "basin node map immutable");
        unsupported(() -> basin.boundaryFaces().clear(), "boundary observation map immutable");
        unsupported(() -> result.basins().clear(), "result basin map immutable");
        unsupported(() -> result.seedSinks().clear(), "result seed sink map immutable");
    }

    private static void basinIdentityAndSeedOrder() {
        var a = key(-17, -23); var b = key(-14, -21); var c = key(-19, -23);
        var first = discover(List.of(b), irregular(-17, -23), generous());
        var second = discover(List.of(c, a, b, b), irregular(-17, -23), generous());
        var reversed = discover(List.of(b, a, c), irregular(-17, -23), generous());
        var renamed = InitialDrainageGraph.discover(new Identity(99, "different-module", "different-unused-recipe", HOST, 900),
                List.of(a), irregular(-17, -23), generous());
        for (var result : List.of(first, second, reversed, renamed)) complete(result);
        var reference = first.basinFor(b);
        for (var result : List.of(second, reversed, renamed)) {
            var basin = result.basins().get(reference.id());
            check(basin != null && basin.fingerprint().equals(reference.fingerprint()), "basin content identity excludes seed choice and unused recipe inputs");
            check(basin.nodes().equals(reference.nodes()) && basin.boundaryFaces().equals(reference.boundaryFaces()), "same sink has identical immutable facts");
        }
        check(second.fingerprint().equals(reversed.fingerprint()) && second.consumedWork() == reversed.consumedWork(),
                "sorting and deduplication make seed load order deterministic");
        rejects(() -> first.basinFor(key(999, 999)), "unrequested seed has no claimed basin");

        var multi = twoBasins();
        var left = key(-17, -23); var right = key(14, 19);
        var together = discover(List.of(right, left), multi, generous());
        var reorder = discover(List.of(left, right), twoBasins(), generous());
        var leftAlone = discover(List.of(left), twoBasins(), generous());
        var rightAlone = discover(List.of(right), twoBasins(), generous());
        for (var result : List.of(together, reorder, leftAlone, rightAlone)) complete(result);
        check(together.basins().size() == 2 && together.fingerprint().equals(reorder.fingerprint()), "independent basins are canonically ordered");
        check(together.consumedWork() == reorder.consumedWork(), "multi-basin order does not alter logical visits");
        check(together.basinFor(left).fingerprint().equals(leftAlone.basinFor(left).fingerprint())
                && together.basinFor(right).fingerprint().equals(rightAlone.basinFor(right).fingerprint()), "combined and separate requests preserve physical basin identity");
        check(!together.basinFor(left).id().equals(together.basinFor(right).id()), "distinct sinks retain distinct canonical identities");
    }

    private static void strictDescentAndPlateaux() {
        var centre = key(0, 0);
        var heights = new TreeMap<NodeKey, Double>(); heights.put(centre, 10.0);
        for (var neighbour : adjacent(centre)) heights.put(neighbour, 0.0);
        var fixture = new Fixture(heights, 100, "equal-slope");
        var tie = discover(List.of(centre), fixture, generous()); complete(tie);
        var route = tie.basinFor(centre).nodes().get(centre).receiver();
        NodeKey numeric = Collections.min(adjacent(centre));
        check(route.target().equals(numeric), "equal positive slopes use the global-history numeric coordinate tie rule");
        close(route.slope(), 10.0 / SPACING, "slope uses orthogonal centre distance");
        close(route.dropMetres(), 10, "drop retained in metres");
        var flat = discover(List.of(key(-5, -7), key(4, 9)), new Fixture(Map.of(), 100, "flat"),
                new InitialDrainageGraph.Limits(SPACING, 100, 10_000, 0));
        complete(flat);
        check(flat.downstreamSteps() == 0 && flat.basins().size() == 2, "no artificial flat routing merges independent plateau sinks");
        for (var basin : flat.basins().values()) {
            check(basin.nodes().size() == 1 && basin.boundaryFaces().size() == 8, "plateau sink has one full CV and four bidirectional faces");
            var receiver = basin.nodes().get(basin.sink()).receiver();
            check(receiver.isSink() && receiver.slope() == 0 && receiver.dropMetres() == 0, "equal and uphill neighbours never receive flow");
        }
    }

    private static void numericTieHistoryParity() {
        for (boolean zOnly : new boolean[] {false, true}) {
            for (NodeKey centre : List.of(key(10, 10), key(-10, -20))) {
                var heights = new TreeMap<NodeKey, Double>();
                heights.put(centre, 10.0);
                var tied = new ArrayList<NodeKey>();
                for (var neighbour : adjacent(centre)) {
                    if (!zOnly || neighbour.x() == centre.x()) {
                        heights.put(neighbour, 0.0); tied.add(neighbour);
                    }
                }
                var source = new Fixture(heights, 100, "test-only-numeric-tie-" + centre.id() + "-" + zOnly) {
                    @Override NodeData facts(NodeKey key) {
                        return new NodeData(surface(key), 0, 0, 1, .5, PARAMETERS);
                    }
                };
                var result = discover(List.of(centre), source, generous()); complete(result);
                var basin = result.basinFor(centre);
                NodeKey expected = zOnly ? key(centre.x(), centre.z() - 1) : key(centre.x() - 1, centre.z());
                NodeKey lexical = tied.stream().min((a, b) -> ("node/" + a.id()).compareTo("node/" + b.id())).orElseThrow();
                check(!expected.equals(lexical), "signed digit-boundary fixture distinguishes numeric routing from lexicographic routing");
                var receiver = basin.nodes().get(centre).receiver();
                check(receiver.target().equals(expected), "positive/negative equal-slope tie selects the numeric western or southern node");
                close(receiver.slope(), 10.0 / SPACING, "adversarial equal-slope fixture preserves exact receiver arithmetic");
                close(receiver.dropMetres(), 10, "adversarial equal-slope fixture preserves exact drop");
                fixedSurfaceHistoryParity(identity(), source, SPACING, basin);
            }
        }
    }

    private static void allFixedAllowances() {
        NodeKey seed = key(-14, -21);
        var ample = discover(List.of(seed), irregular(-17, -23), generous()); complete(ample);
        var work = discover(List.of(seed), irregular(-17, -23),
                new InitialDrainageGraph.Limits(SPACING, 10_000, ample.consumedWork() - 1, 10_000));
        unknown(work, InitialDrainageGraph.UnknownReason.WORK_EXHAUSTED);
        check(work.consumedWork() == ample.consumedWork() - 1, "cached receiver and fact visits remain charged to the same fixed work budget");
        var exact = discover(List.of(seed), irregular(-17, -23),
                new InitialDrainageGraph.Limits(SPACING, ample.sampledNodes(), ample.consumedWork(), ample.downstreamSteps()));
        complete(exact);
        check(exact.fingerprint().equals(ample.fingerprint()), "budget ceilings are not physical salts");
        var nodes = discover(List.of(seed), irregular(-17, -23),
                new InitialDrainageGraph.Limits(SPACING, ample.sampledNodes() - 1, 1_000_000, 10_000));
        unknown(nodes, InitialDrainageGraph.UnknownReason.NODE_EXHAUSTED);
        check(nodes.sampledNodes() == ample.sampledNodes() - 1, "exterior fact samples use the node allowance");
        var downstream = discover(List.of(seed), irregular(-17, -23),
                new InitialDrainageGraph.Limits(SPACING, 10_000, 1_000_000, ample.downstreamSteps() - 1));
        unknown(downstream, InitialDrainageGraph.UnknownReason.DOWNSTREAM_EXHAUSTED);
        check(downstream.downstreamSteps() == ample.downstreamSteps() - 1, "transitions cannot exceed their allowance");

        var seeds = List.of(key(-17, -23), key(14, 19));
        var both = discover(seeds, twoBasins(), generous()); complete(both);
        var first = discover(List.of(seeds.get(0)), twoBasins(), generous()); complete(first);
        var noReset = discover(seeds, twoBasins(),
                new InitialDrainageGraph.Limits(SPACING, 10_000, first.consumedWork() + 1, 10_000));
        unknown(noReset, InitialDrainageGraph.UnknownReason.WORK_EXHAUSTED);
        check(noReset.discoveredUpstreamNodes() >= first.discoveredUpstreamNodes(), "multi-basin work stays bounded after an earlier upstream graph is traversed");
        check(noReset.basins().isEmpty() && noReset.seedSinks().size() == 2, "a partially closed multi-basin request exposes diagnostics but no complete basins");
        var finalValidation = discover(seeds, twoBasins(),
                new InitialDrainageGraph.Limits(SPACING, 10_000, both.consumedWork() - 1, 10_000));
        unknown(finalValidation, InitialDrainageGraph.UnknownReason.WORK_EXHAUSTED);
        check(finalValidation.discoveredUpstreamNodes() == both.discoveredUpstreamNodes() && finalValidation.basins().isEmpty(),
                "even fully traversed basins expose no authority when final source validation cannot finish");
        var flatFirst = discover(List.of(key(-5, -7)), new Fixture(Map.of(), 100, "flat"), generous()); complete(flatFirst);
        var nodeNoReset = discover(List.of(key(-5, -7), key(40, 90)), new Fixture(Map.of(), 100, "flat"),
                new InitialDrainageGraph.Limits(SPACING, flatFirst.sampledNodes(), 1_000_000, 10_000));
        unknown(nodeNoReset, InitialDrainageGraph.UnknownReason.NODE_EXHAUSTED);
        check(nodeNoReset.sampledNodes() == flatFirst.sampledNodes(), "independent basins cannot reset sampled-node budget");
        var paths = new TreeMap<NodeKey, Double>();
        paths.put(key(-10, 0), 0.0); paths.put(key(-9, 0), 10.0);
        paths.put(key(10, 0), 0.0); paths.put(key(11, 0), 10.0);
        var downNoReset = discover(List.of(key(-9, 0), key(11, 0)), new Fixture(paths, 100, "two-paths"),
                new InitialDrainageGraph.Limits(SPACING, 10_000, 1_000_000, 1));
        unknown(downNoReset, InitialDrainageGraph.UnknownReason.DOWNSTREAM_EXHAUSTED);
        check(downNoReset.downstreamSteps() == 1, "downstream budget shared across seed paths");
        var one = discover(List.of(seed), irregular(-17, -23), new InitialDrainageGraph.Limits(SPACING, 10_000, 1, 10_000));
        unknown(one, InitialDrainageGraph.UnknownReason.WORK_EXHAUSTED);
        check(one.consumedWork() == 1 && one.sampledNodes() == 0, "preparation also consumes bounded logical work");
    }

    private static void missingChangingAndInvalidSources() {
        NodeKey seed = key(0, 0);
        unknown(discover(List.of(seed), null, generous()), InitialDrainageGraph.UnknownReason.INVALID_SOURCE);
        unknown(discover(List.of(seed), new Fixture(Map.of(), 100, "missing") {
            @Override public NodeData node(NodeKey key) { return null; }
        }, generous()), InitialDrainageGraph.UnknownReason.INVALID_SOURCE);
        unknown(discover(List.of(seed), new Fixture(Map.of(), 100, "bad-host") {
            @Override public String hostFingerprint() { return "stale-host"; }
        }, generous()), InitialDrainageGraph.UnknownReason.INVALID_SOURCE);
        unknown(discover(List.of(seed), new Fixture(Map.of(), 100, "changing") {
            private int identities;
            @Override public String fingerprint() { return ++identities == 1 ? "before" : "after"; }
        }, generous()), InitialDrainageGraph.UnknownReason.INVALID_SOURCE);
        unknown(discover(List.of(seed), new Fixture(Map.of(), 100, "blank") {
            @Override public String fingerprint() { return " "; }
        }, generous()), InitialDrainageGraph.UnknownReason.INVALID_SOURCE);
        unknown(discover(List.of(seed), new Fixture(Map.of(), 100, "exception") {
            @Override public NodeData node(NodeKey key) { throw new IllegalStateException("missing measured forcing"); }
        }, generous()), InitialDrainageGraph.UnknownReason.INVALID_SOURCE);
        unknown(discover(List.of(seed), new Fixture(Map.of(), TallWorldSpec.NATURAL_MAX_Y + 1.0, "too-high"), generous()),
                InitialDrainageGraph.UnknownReason.INVALID_SOURCE);
        unknown(discover(List.of(seed), new Fixture(Map.of(), TallWorldSpec.NATURAL_MIN_Y - 1.0, "too-low"), generous()),
                InitialDrainageGraph.UnknownReason.INVALID_SOURCE);
        unknown(discover(List.of(seed), new Fixture(Map.of(), 100, "nonfinite") {
            @Override public NodeData node(NodeKey key) { return new NodeData(Double.NaN, 0, 0, 1, .5, PARAMETERS); }
        }, generous()), InitialDrainageGraph.UnknownReason.INVALID_SOURCE);
    }

    private static void addressingAndPublicContracts() {
        var sink = key(-17, -23);
        close(InitialDrainageGraph.xMetres(sink, SPACING), (-17 + .5) * SPACING, "negative x uses global cell centre, not truncation");
        close(InitialDrainageGraph.zMetres(sink, SPACING), (-23 + .5) * SPACING, "negative z uses global cell centre");
        check(InitialDrainageGraph.neighbours(sink).equals(List.of(key(-18, -23), key(-17, -24), key(-17, -22), key(-16, -23))),
                "global canonical neighbour order is west, south, north, east");
        check(InitialDrainageGraph.neighbours(sink).equals(GlobalNaturalHistory.neighbours(sink)), "initial and history use the identical exact neighbour primitive");
        unknown(discover(List.of(key(Long.MAX_VALUE, 0)), new Fixture(Map.of(), 100, "overflow"), generous()),
                InitialDrainageGraph.UnknownReason.INVALID_ADDRESS);
        unknown(discover(List.of(key(1L << 54, 0)), new Fixture(Map.of(), 100, "unresolved-address"), generous()),
                InitialDrainageGraph.UnknownReason.INVALID_ADDRESS);
        rejects(() -> InitialDrainageGraph.neighbours(key(Long.MIN_VALUE, 0)), "global neighbour underflow cannot wrap");
        rejects(() -> InitialDrainageGraph.discover(identity(), List.of(), new Fixture(Map.of(), 100, "flat"), generous()), "empty request rejected");
        rejects(() -> new InitialDrainageGraph.Limits(1, 10, 100, 10), "invalid spacing rejected");
        rejects(() -> new InitialDrainageGraph.Limits(SPACING, 0, 100, 10), "invalid node budget rejected");
        rejects(() -> new InitialDrainageGraph.Limits(SPACING, 10, 0, 10), "invalid work budget rejected");
        rejects(() -> new InitialDrainageGraph.Limits(SPACING, 10, 100, -1), "invalid transition budget rejected");
        rejects(() -> InitialDrainageGraph.areaSquareMetres(sink, 1), "invalid area spacing rejected");
        rejects(() -> InitialDrainageGraph.basinId("", SPACING, sink), "blank physical source signature rejected");
        var field = new NaturalTerrainField(12, true);
        rejects(() -> InitialDrainageGraph.naturalSource(field, SPACING, PARAMETERS, 2), "invalid runoff recipe rejected");
        var a = InitialDrainageGraph.naturalSource(field, SPACING, PARAMETERS, .5);
        var b = InitialDrainageGraph.naturalSource(field, SPACING * 2, PARAMETERS, .5);
        var c = InitialDrainageGraph.naturalSource(field, SPACING, PARAMETERS, .7);
        check(!a.fingerprint().equals(b.fingerprint()) && !a.fingerprint().equals(c.fingerprint()), "actual source binds its spacing and consumed forcing recipe");
        check(a.spacingMetres() == SPACING && b.spacingMetres() == SPACING * 2, "actual initial source declares its bound grid scale");
        var actualIdentity = new Identity(12, NaturalMetrePlanSource.MODEL_ID, "source-scale-adapter-test", field.fingerprint(), 0);
        var mismatch = InitialDrainageGraph.discover(actualIdentity, List.of(key(0, 0)), a,
                new InitialDrainageGraph.Limits(SPACING * 2, 100, 10_000, 100));
        unknown(mismatch, InitialDrainageGraph.UnknownReason.INVALID_SOURCE);
        check(mismatch.sampledNodes() == 0, "actual host source scale mismatch is rejected before terrain sampling");
    }

    private static void sourceSpacingContracts() {
        NodeKey seed = key(-14, -21);
        var scaleIndependent = irregular(-17, -23);
        check(scaleIndependent.spacingMetres() == 0, "zero remains the explicit scale-independent fixture contract");
        var baseline = discover(List.of(seed), scaleIndependent, generous()); complete(baseline);
        var matching = new Fixture(scaleIndependent.heights, scaleIndependent.plateau, "irregular") {
            @Override public int spacingMetres() { return SPACING; }
        };
        var matched = discover(List.of(seed), matching, generous()); complete(matched);
        check(matched.fingerprint().equals(baseline.fingerprint()) && matched.consumedWork() == baseline.consumedWork(),
                "matching explicit scale and fixture zero give identical initial graph facts and logical work");
        for (int badSpacing : new int[] {-1, SPACING * 2}) {
            var mismatch = new Fixture(scaleIndependent.heights, scaleIndependent.plateau, "irregular") {
                @Override public int spacingMetres() { return badSpacing; }
            };
            var result = discover(List.of(seed), mismatch, generous());
            unknown(result, InitialDrainageGraph.UnknownReason.INVALID_SOURCE);
            check(result.sampledNodes() == 0 && result.evaluatedReceivers() == 0 && mismatch.reads.isEmpty()
                    && result.seedSinks().isEmpty() && result.consumedWork() == 1,
                    "nonzero scale mismatch fails before any physical node sampling");
        }
        var changing = new Fixture(scaleIndependent.heights, scaleIndependent.plateau, "irregular") {
            private int validations;
            @Override public int spacingMetres() { return ++validations == 1 ? SPACING : SPACING * 2; }
        };
        var late = discover(List.of(seed), changing, generous());
        unknown(late, InitialDrainageGraph.UnknownReason.INVALID_SOURCE);
        check(late.sampledNodes() == baseline.sampledNodes() && late.evaluatedReceivers() == baseline.evaluatedReceivers()
                && late.discoveredUpstreamNodes() == baseline.discoveredUpstreamNodes() && late.consumedWork() == baseline.consumedWork(),
                "source spacing is revalidated after all basin traversal and face construction complete");
        check(late.seedSinks().equals(baseline.seedSinks()) && late.basins().isEmpty(),
                "final scale mismatch preserves only diagnostic seed sinks, never completed basin authority");
    }

    private static void actualSeededHost() {
        long seed = 440088799599254137L;
        for (int spacing : new int[] {64, 128, 256}) {
            var field = new NaturalTerrainField(seed, true);
            var source = InitialDrainageGraph.naturalSource(field, spacing, PARAMETERS, .5);
            var identity = new Identity(seed, NaturalMetrePlanSource.MODEL_ID, "actual-initial-dry-test", field.fingerprint(), 4);
            var negative = key(Math.floorDiv(-1025, spacing), Math.floorDiv(-513, spacing));
            var origin = key(0, 0);
            var limits = new InitialDrainageGraph.Limits(spacing, 250_000, 40_000_000, 50_000);
            long start = System.nanoTime();
            var result = InitialDrainageGraph.discover(identity, List.of(negative, origin), source, limits);
            long elapsed = System.nanoTime() - start;
            long heap = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
            System.out.println("INITIAL_DRAINAGE_REAL_HOST spacing=" + spacing + " status=" + result.status()
                    + " reason=" + result.reason() + " basins=" + result.basins().size()
                    + " members=" + result.discoveredUpstreamNodes() + " sampled=" + result.sampledNodes()
                    + " receivers=" + result.evaluatedReceivers() + " work=" + result.consumedWork()
                    + " downstream=" + result.downstreamSteps() + " elapsed_ms=" + elapsed / 1_000_000
                    + " heap_used_after_bytes=" + heap);
            complete(result);
            check(result.seedSinks().containsKey(negative), "actual negative-coordinate seed has complete initial sink authority");
            check(result.basins().values().stream().anyMatch(basin -> basin.nodes().size() > 1), "actual irregular host closes a nontrivial complete finite initial catchment");
            for (var basin : result.basins().values()) for (var node : basin.nodes().values()) {
                double x = node.key().xMetres(spacing), z = node.key().zMetres(spacing);
                check(Double.doubleToLongBits(node.data().bedrockYMetres()) == Double.doubleToLongBits(field.height(x, z)), "actual host elevation is unchanged");
                check(Double.doubleToLongBits(node.data().rainfallMetresPerYear()) == Double.doubleToLongBits(
                        field.at(x, z).precipitationMetresPerSecond() * SparseLandscapeEvolution.SECONDS_PER_YEAR), "actual continuous rainfall is preserved");
                check(node.data().sedimentBulkThicknessMetres() == 0 && node.data().porosity() == 0
                        && node.data().parameters().equals(PARAMETERS) && node.data().runoffFraction() == .5,
                        "bare rock and explicit candidate forcing recipe are not fabricated boundary conditions");
                close(node.areaSquareMetres(), (double) spacing * spacing, "actual host uses the same full square-CV area");
            }
            var reversed = InitialDrainageGraph.discover(identity, List.of(origin, negative), source, limits);
            complete(reversed);
            check(result.fingerprint().equals(reversed.fingerprint()) && result.consumedWork() == reversed.consumedWork(), "actual warm/reversed load keeps identical physical facts and logical allowance");
            var coldField = new NaturalTerrainField(seed, true);
            var separate = InitialDrainageGraph.discover(identity, List.of(negative),
                    InitialDrainageGraph.naturalSource(coldField, spacing, PARAMETERS, .5), limits);
            complete(separate);
            check(result.basinFor(negative).fingerprint().equals(separate.basinFor(negative).fingerprint())
                    && result.basinFor(negative).nodes().equals(separate.basinFor(negative).nodes())
                    && result.basinFor(negative).boundaryFaces().equals(separate.basinFor(negative).boundaryFaces()),
                    "actual combined/warm and separate/cold requests produce the identical complete initial basin");
        }
    }

    private static void actualInitialEnvironmentParity() {
        long seed = 440088799599254137L;
        int spacing = 4096;
        var environment = new NaturalInitialEnvironment(seed);
        var source = environment.source(spacing, PARAMETERS, .5);
        var identity = new Identity(seed, NaturalMetrePlanSource.MODEL_ID, "test-only-initial-environment-adapter-parity",
                environment.fingerprint(), 0);
        NodeKey sink = key(Math.floorDiv(-460800, spacing), Math.floorDiv(-518144, spacing));
        var limits = new InitialDrainageGraph.Limits(spacing, 100_000, 20_000_000, 20_000);
        check(source.hostFingerprint().equals(environment.fingerprint()) && source.spacingMetres() == spacing,
                "actual signed initial environment binds its geological host and physical grid");
        var result = InitialDrainageGraph.discover(identity, List.of(sink), source, limits); complete(result);
        var basin = result.basinFor(sink);
        check(basin.sink().equals(sink) && basin.nodes().size() > 1, "actual signed environment closes a nontrivial finite initial inland catchment");
        check(basin.nodes().get(sink).data().surfaceYMetres() > 0, "actual adapter witness is an above-sea inland ground sink, not marine water occupancy");
        for (var neighbour : adjacent(sink)) check(source.node(neighbour).surfaceYMetres() > source.node(sink).surfaceYMetres(),
                "actual inland witness is a strict four-neighbour ground minimum");
        for (var node : basin.nodes().values()) {
            double x = node.key().xMetres(spacing), z = node.key().zMetres(spacing);
            check(Double.doubleToLongBits(node.data().bedrockYMetres()) == Double.doubleToLongBits(environment.height(x, z)),
                    "initial basin preserves actual signed environment elevation at canonical centres");
            check(Double.doubleToLongBits(node.data().rainfallMetresPerYear()) == Double.doubleToLongBits(
                    environment.at(x, z).precipitationMetresPerSecond() * SparseLandscapeEvolution.SECONDS_PER_YEAR),
                    "initial basin preserves inherited actual climate rainfall");
            check(node.data().sedimentBulkThicknessMetres() == 0 && node.data().porosity() == 0
                    && node.data().parameters().equals(PARAMETERS) && node.data().runoffFraction() == .5
                    && source.initialStoredWaterCubicMetres(node.key()) == 0,
                    "actual signed adapter remains explicit dry bare rock with caller physical parameters");
            close(node.areaSquareMetres(), (double) spacing * spacing, "signed environment retains the full global square CV");
        }
        NodeKey belowSea = key(Math.floorDiv(-399360, spacing), Math.floorDiv(-522240, spacing));
        check(source.node(belowSea).surfaceYMetres() < 0 && source.initialStoredWaterCubicMetres(belowSea) == 0,
                "actual below-sea ground is still dry initial input, never fabricated marine storage");
        var history = fixedSurfaceHistoryParity(identity, source, spacing, basin);
        var cold = InitialDrainageGraph.discover(identity, List.of(sink),
                new NaturalInitialEnvironment(seed).source(spacing, PARAMETERS, .5), limits); complete(cold);
        check(cold.basinFor(sink).fingerprint().equals(basin.fingerprint()) && cold.basinFor(sink).nodes().equals(basin.nodes()),
                "signed environment cold and warm sampling yield the identical complete initial catchment");
        var mismatch = InitialDrainageGraph.discover(identity, List.of(sink), source,
                new InitialDrainageGraph.Limits(spacing / 2, 100, 10_000, 100));
        unknown(mismatch, InitialDrainageGraph.UnknownReason.INVALID_SOURCE);
        check(mismatch.sampledNodes() == 0, "signed geological source mismatch is rejected before sampling");
        System.out.println("INITIAL_DRAINAGE_SIGNED_ENVIRONMENT_ADAPTER_PARITY spacing=" + spacing
                + " basin_members=" + basin.nodes().size() + " sampled=" + result.sampledNodes()
                + " work=" + result.consumedWork() + " history_global_nodes=" + history.work().globalNodes()
                + " history_stage_keys=" + history.work().stageKeys() + " history_work=" + history.work().logicalWork()
                + " fixed_surface_test_only=true production_history_certified=false lake_authority=false");
    }

    private static GlobalNaturalHistory.Result fixedSurfaceHistoryParity(Identity identity, Source source, int spacing,
                                                                          InitialDrainageGraph.Basin basin) {
        var recipe = new GlobalNaturalHistory.Recipe("test-only-initial-adapter-parity-v1", spacing,
                List.of(new GlobalNaturalHistory.Epoch("test-only-fixed-surface", 1, 1, false, false)),
                1, PARAMETERS.diffusivitySquareMetresPerYear(), PARAMETERS.streamErodibility(), 0, .99, 1e12, .2, 1e-9);
        var result = new GlobalNaturalHistory(identity, source, recipe).evaluate(basin.nodes().keySet(),
                new GlobalNaturalHistory.Limits(100_000, 2_000_000, 400_000, 40_000_000, 250_000, 120_000));
        check(result.status() == GlobalNaturalHistory.Status.COMPLETE && result.reason() == GlobalNaturalHistory.UnknownReason.NONE,
                "test-only fixed-surface adapter history incomplete: " + result.reason() + ": " + result.detail());
        result.requireComplete();
        check(result.history().size() == basin.nodes().size() && result.initialNodes().keySet().equals(basin.nodes().keySet()),
                "test-only parity executes one receiver record for every initial basin node");
        for (var step : result.history()) {
            var initial = basin.nodes().get(step.key());
            check(!step.step().diffusion() && !step.step().streamErosion(), "parity fixture disables landscape evolution and is not a production history claim");
            check(Objects.equals(step.receiverBeforeCut(), initial.receiver().target())
                    && Objects.equals(step.receiverAfterCut(), initial.receiver().target())
                    && Objects.equals(step.receiverFinal(), initial.receiver().target()),
                    "initial receiver exactly matches all executed fixed-surface global-history receiver stages");
            check(Double.doubleToLongBits(step.before().surfaceYMetres()) == Double.doubleToLongBits(step.after().surfaceYMetres()),
                    "test-only parity recipe leaves the physical surface unchanged");
            close(step.before().surfaceYMetres(), initial.data().surfaceYMetres(), "shared source gives the identical initial physical surface");
            close(step.before().areaSquareMetres(), initial.areaSquareMetres(), "shared source gives the identical full CV area");
            check(step.before().storedWaterCubicMetres() == 0, "fixed-surface adapter parity begins dry without lake or marine stock");
        }
        return result;
    }

    private static TreeSet<NodeKey> referenceMembers(Fixture source, NodeKey sink, int minX, int maxX, int minZ, int maxZ) {
        var members = new TreeSet<NodeKey>();
        for (int z = minZ; z <= maxZ; z++) for (int x = minX; x <= maxX; x++) {
            NodeKey candidate = key(x, z), current = candidate;
            for (int steps = 0; steps < 100; steps++) {
                var receiver = referenceReceiver(source, current);
                if (receiver.isSink()) { if (current.equals(sink)) members.add(candidate); break; }
                current = receiver.target();
                if (steps == 99) throw new AssertionError("reference route must terminate in strict finite fixture");
            }
        }
        return members;
    }
    private static InitialDrainageGraph.Receiver referenceReceiver(Fixture source, NodeKey key) {
        var neighbours = new ArrayList<>(adjacent(key));
        Collections.sort(neighbours);
        NodeKey target = null; double drop = 0;
        for (NodeKey neighbour : neighbours) {
            double candidate = source.surface(key) - source.surface(neighbour);
            if (candidate > drop) { target = neighbour; drop = candidate; }
        }
        return new InitialDrainageGraph.Receiver(target, drop / SPACING, drop);
    }
    private static Fixture irregular(long dx, long dz) {
        var heights = new TreeMap<NodeKey, Double>();
        heights.put(key(dx, dz), 0.0); heights.put(key(dx + 1, dz), 10.0);
        heights.put(key(dx + 2, dz), 20.0); heights.put(key(dx + 2, dz + 1), 30.0);
        heights.put(key(dx + 3, dz + 1), 40.0); heights.put(key(dx + 3, dz + 2), 50.0);
        heights.put(key(dx - 1, dz), 12.0); heights.put(key(dx - 1, dz - 1), 25.0);
        return new Fixture(heights, 500, "irregular");
    }
    private static Fixture twoBasins() {
        var heights = new TreeMap<>(irregular(-17, -23).heights);
        heights.putAll(irregular(14, 19).heights);
        return new Fixture(heights, 500, "two-irregular");
    }
    private static class Fixture implements Source {
        final Map<NodeKey, Double> heights;
        final double plateau;
        final String signature;
        final Map<NodeKey, Integer> reads = new TreeMap<>();
        Fixture(Map<NodeKey, Double> heights, double plateau, String name) {
            this.heights = Collections.unmodifiableMap(new TreeMap<>(heights)); this.plateau = plateau;
            signature = NaturalDigests.digest("initial-drainage-fixture-v1", name, this.heights.toString(),
                    Double.toHexString(plateau), Integer.toString(SPACING), PARAMETERS.toString(), "positive-material-rainfall");
        }
        double surface(NodeKey key) { return heights.getOrDefault(key, plateau); }
        NodeData facts(NodeKey key) {
            double thickness = .5 + .125 * Math.floorMod(key.x() * 37 + key.z() * 13, 17);
            return new NodeData(surface(key) - thickness, thickness, .1 + .02 * Math.floorMod(key.x() + key.z(), 5),
                    1 + .01 * Math.floorMod(key.x() * 11 + key.z() * 23, 11), .3 + .05 * Math.floorMod(key.x() - key.z(), 7), PARAMETERS);
        }
        @Override public String fingerprint() { return signature; }
        @Override public String hostFingerprint() { return HOST; }
        @Override public NodeData node(NodeKey key) { reads.merge(key, 1, Integer::sum); return facts(key); }
    }
    private static List<NodeKey> adjacent(NodeKey key) {
        return List.of(key(key.x() - 1, key.z()), key(key.x() + 1, key.z()), key(key.x(), key.z() - 1), key(key.x(), key.z() + 1));
    }
    private static NodeKey key(long x, long z) { return new NodeKey(x, z); }
    private static Identity identity() { return new Identity(12, NaturalMetrePlanSource.MODEL_ID, "fixture-unused-recipe", HOST, 2); }
    private static InitialDrainageGraph.Limits generous() { return new InitialDrainageGraph.Limits(SPACING, 10_000, 1_000_000, 10_000); }
    private static InitialDrainageGraph.Result discover(List<NodeKey> seeds, Source source, InitialDrainageGraph.Limits limits) {
        return InitialDrainageGraph.discover(identity(), seeds, source, limits);
    }
    private static void complete(InitialDrainageGraph.Result result) {
        check(result.status() == InitialDrainageGraph.Status.COMPLETE && result.reason() == InitialDrainageGraph.UnknownReason.NONE,
                "initial basin incomplete: " + result.reason() + ": " + result.detail());
        result.requireComplete();
    }
    private static void unknown(InitialDrainageGraph.Result result, InitialDrainageGraph.UnknownReason reason) {
        check(result.status() == InitialDrainageGraph.Status.UNKNOWN && result.reason() == reason,
                "wrong initial unresolved reason: " + result.reason() + ": " + result.detail());
        check(result.basins().isEmpty(), "UNKNOWN cannot expose partial complete basin authority");
        rejects(result::requireComplete, "unknown completion access rejected");
        rejects(() -> result.basinFor(key(0, 0)), "unknown basin access rejected");
    }
    private static void close(double actual, double expected, String message) {
        check(Math.abs(actual - expected) <= 1e-10 * Math.max(1, Math.abs(expected)), message + ": " + actual + " != " + expected);
    }
    private static void check(boolean ok, String message) { checks++; if (!ok) throw new AssertionError(message); }
    private static void rejects(Runnable action, String message) {
        checks++;
        try { action.run(); throw new AssertionError(message); }
        catch (IllegalArgumentException | IllegalStateException expected) { }
    }
    private static void unsupported(Runnable action, String message) {
        checks++;
        try { action.run(); throw new AssertionError(message); }
        catch (UnsupportedOperationException expected) { }
    }
}
