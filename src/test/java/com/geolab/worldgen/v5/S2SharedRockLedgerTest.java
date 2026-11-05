package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CancellationException;

public final class S2SharedRockLedgerTest {
    private static final double TOLERANCE = 1e-10;
    private static final double DURATION = 2;
    private static final S2IceSectionMesh.Profile PROFILE = new S2IceSectionMesh.Profile(
            List.of(-100., 0., 100.), List.of(3100., 3000., 3100.), 3050., false, 1e11,
            "explicit two-edge shared-rock test section", 1);
    private static final S2SharedRockLedger.Cell SHARED = new S2SharedRockLedger.Cell(0, 0);
    private static final S2SharedRockLedger.Cell A_ONLY = new S2SharedRockLedger.Cell(1, 0);
    private static final S2SharedRockLedger.Cell B_ONLY = new S2SharedRockLedger.Cell(2, 0);
    private static final S2SharedRockLedger.Cell C_ONLY = new S2SharedRockLedger.Cell(3, 0);
    private static final S2SharedRockLedger.Cell UNUSED = new S2SharedRockLedger.Cell(4, 0);
    private static int checks;

    public static void main(String[] args) {
        var fixture = solved(1e12, DURATION, 10);
        competitionPermutationAndBalances(fixture);
        splitMappingsAndUnequalCompetition(fixture);
        extremeScaleAllocationRemainsRepresentable();
        identityCases();
        removalIsolation(fixture);
        invalidInputsRejected(fixture);
        cancellationRetryAndImmutability(fixture);
        resourceBounds(fixture);
        System.out.println("S2SharedRockLedgerTest checks=" + checks);
    }

    private static void splitMappingsAndUnequalCompetition(Fixture fixture) {
        var splitMappings = List.of(
                new S2SharedRockLedger.Assignment(0, SHARED, .25),
                new S2SharedRockLedger.Assignment(0, A_ONLY, .75),
                new S2SharedRockLedger.Assignment(1, SHARED, .25),
                new S2SharedRockLedger.Assignment(1, A_ONLY, .75));
        var fullMappings = List.of(
                new S2SharedRockLedger.Assignment(0, SHARED, 1),
                new S2SharedRockLedger.Assignment(1, SHARED, 1));
        var split = new S2SharedRockLedger.Section("split", fixture.scenario(), fixture.erosion(), splitMappings);
        var full = new S2SharedRockLedger.Section("full", fixture.scenario(), fixture.erosion(), fullMappings);
        var stocks = List.of(new S2SharedRockLedger.Stock(SHARED, 10),
                new S2SharedRockLedger.Stock(A_ONLY, 100));
        var epoch = new S2SharedRockLedger.Epoch("split", "split", DURATION, "explicit split mapping",
                stocks, List.of(split, full));
        var result = S2SharedRockLedger.evaluate(epoch, () -> false);

        for (int edge = 0; edge < 2; edge++) {
            double provisionalSum = 0;
            for (var allocation : result.allocations()) {
                if (!allocation.sectionId().equals("split") || allocation.bedEdgeIndex() != edge) continue;
                double expected = allocation.cell().equals(SHARED) ? 2.5 : 7.5;
                near(allocation.provisionalDetachedCubicMetres(), expected,
                        ".25/.75 mapping partitions the real edge demand");
                provisionalSum += allocation.provisionalDetachedCubicMetres();
            }
            near(provisionalSum, fixture.scenario().ledger().edges().get(edge).detachedCubicMetres(),
                    "split provisional volumes reconstruct each real edge");
        }
        double splitShared = result.allocations().stream()
                .filter(a -> a.sectionId().equals("split") && a.cell().equals(SHARED))
                .mapToDouble(S2SharedRockLedger.Allocation::detachedCubicMetres).sum();
        double fullShared = result.allocations().stream()
                .filter(a -> a.sectionId().equals("full") && a.cell().equals(SHARED))
                .mapToDouble(S2SharedRockLedger.Allocation::detachedCubicMetres).sum();
        near(splitShared, 2, "five-unit split demand receives its proportional share");
        near(fullShared, 8, "twenty-unit full demand receives its proportional share");

        var reversedSplit = new ArrayList<>(splitMappings);
        var reversedFull = new ArrayList<>(fullMappings);
        var reversedStocks = new ArrayList<>(stocks);
        Collections.reverse(reversedSplit); Collections.reverse(reversedFull); Collections.reverse(reversedStocks);
        var permuted = new S2SharedRockLedger.Epoch("split", "split", DURATION, "explicit split mapping",
                reversedStocks, List.of(
                new S2SharedRockLedger.Section("full", fixture.scenario(), fixture.erosion(), reversedFull),
                new S2SharedRockLedger.Section("split", fixture.scenario(), fixture.erosion(), reversedSplit)));
        check(result.equals(S2SharedRockLedger.evaluate(permuted, () -> false)),
                "split mappings and unequal competition are permutation invariant");

        var zeroShared = new S2SharedRockLedger.Epoch("split-zero", "split-zero", DURATION,
                "zero shared global inventory", List.of(
                new S2SharedRockLedger.Stock(SHARED, 0), new S2SharedRockLedger.Stock(A_ONLY, 100)),
                List.of(split));
        var zeroResult = S2SharedRockLedger.evaluate(zeroShared, () -> false);
        for (var allocation : zeroResult.allocations()) {
            if (allocation.cell().equals(SHARED)) {
                check(allocation.provisionalDetachedCubicMetres() > 0 && allocation.detachedCubicMetres() == 0,
                        "zero shared global inventory allocates zero despite positive local demand");
            }
        }
        near(cell(zeroResult, A_ONLY).solid().detachedCubicMetres(), 15,
                "zero shared inventory does not alter the other split cell");
    }

    private static void extremeScaleAllocationRemainsRepresentable() {
        var fixture = solved(1e212, DURATION, 1e200);
        var sections = List.of(
                section("a", fixture, SHARED, SHARED, false),
                section("b", fixture, SHARED, SHARED, false),
                section("c", fixture, SHARED, SHARED, false));
        var epoch = new S2SharedRockLedger.Epoch("extreme-scale", "extreme-scale", DURATION,
                "all real edges declare one shared cell",
                List.of(new S2SharedRockLedger.Stock(SHARED, 1e-200)), sections);
        var result = S2SharedRockLedger.evaluate(epoch, () -> false);
        double expected = 1e-200 / result.allocations().size();
        for (var allocation : result.allocations()) {
            check(allocation.provisionalDetachedCubicMetres() >= 1e199,
                    "real ledger demand is large and finite");
            check(allocation.detachedCubicMetres() > 0,
                    "representable positive pro-rata allocation must not underflow to zero");
            near(allocation.detachedCubicMetres(), expected, "extreme-scale pro-rata allocation");
        }
        near(result.solid().detachedCubicMetres(), 1e-200,
                "extreme-scale allocations consume the tiny finite stock");
    }

    private static void competitionPermutationAndBalances(Fixture fixture) {
        var epoch = competitiveEpoch(fixture, false);
        var result = S2SharedRockLedger.evaluate(epoch, () -> false);
        var edge0 = fixture.scenario().ledger().edges().get(0);
        var edge1 = fixture.scenario().ledger().edges().get(1);
        check(edge0.requestedDetachedCubicMetres() > edge0.detachedCubicMetres(),
                "fixture exercises the local edge inventory cap");
        check(result.allocations().size() == 6, "two mapped real edges per section");

        double expectedSharedTake = stock(epoch, SHARED) / 3;
        for (var allocation : result.allocations()) {
            var sourceEdge = fixture.scenario().ledger().edges().get(allocation.bedEdgeIndex());
            near(allocation.provisionalDetachedCubicMetres(), sourceEdge.detachedCubicMetres(),
                    "provisional demand uses stock-limited detached volume, not uncapped request");
            near(allocation.detachedCubicMetres(), allocation.depositedCubicMetres()
                    + allocation.exportedCubicMetres(), "each allocation material partition closes");
            if (allocation.cell().equals(SHARED)) {
                near(allocation.detachedCubicMetres(), expectedSharedTake,
                        "three sections receive pro-rata finite shared stock");
            } else {
                near(allocation.detachedCubicMetres(), edge1.detachedCubicMetres(),
                        "uncontested edge retains its locally capped demand");
                check(allocation.detachedCubicMetres() < allocation.provisionalDetachedCubicMetres()
                                || allocation.detachedCubicMetres() == allocation.provisionalDetachedCubicMetres(),
                        "allocation never exceeds provisional demand");
            }
        }
        var shared = cell(result, SHARED).solid();
        near(shared.detachedCubicMetres(), stock(epoch, SHARED), "shared cell cannot exceed stock");
        near(shared.remainingCubicMetres(), 0, "contested shared cell is exhausted");
        var unused = cell(result, UNUSED).solid();
        near(unused.detachedCubicMetres(), 0, "unrequested stock is not detached");
        near(unused.remainingCubicMetres(), unused.initialCubicMetres(), "unrequested stock is retained");
        for (var balance : result.cells()) close(balance.solid(), "each cell");
        close(result.solid(), "global");
        check(result.solid().detachedCubicMetres() <= result.solid().initialCubicMetres(),
                "global detachment is finite-stock bounded");

        var permuted = S2SharedRockLedger.evaluate(competitiveEpoch(fixture, true), () -> false);
        check(result.equals(permuted), "section, stock and assignment permutations are canonical");
        check(result.fingerprint().equals(permuted.fingerprint()), "permutations retain fingerprint");
    }

    private static void identityCases() {
        for (Fixture fixture : List.of(solved(0, DURATION, 10), solved(1e12, 0, 10),
                solved(1e12, DURATION, 0))) {
            var epoch = new S2SharedRockLedger.Epoch("identity", "identity", fixture.erosion().durationYears(),
                    "one declared control cell per real edge",
                    List.of(new S2SharedRockLedger.Stock(SHARED, 8),
                            new S2SharedRockLedger.Stock(A_ONLY, 9)),
                    List.of(section("identity", fixture, SHARED, A_ONLY, false)));
            var result = S2SharedRockLedger.evaluate(epoch, () -> false);
            near(result.solid().detachedCubicMetres(), 0,
                    "zero coefficient, duration or edge inventory is an identity");
            near(result.solid().remainingCubicMetres(), result.solid().initialCubicMetres(),
                    "identity retains every global stock");
            for (var allocation : result.allocations()) {
                near(allocation.provisionalDetachedCubicMetres(), 0, "identity has zero provisional demand");
                near(allocation.detachedCubicMetres(), 0, "identity has zero allocation");
            }
        }
    }

    private static void removalIsolation(Fixture fixture) {
        var full = S2SharedRockLedger.evaluate(competitiveEpoch(fixture, false), () -> false);
        var reducedSections = List.of(section("a", fixture, SHARED, A_ONLY, false),
                section("c", fixture, SHARED, C_ONLY, false));
        var reduced = S2SharedRockLedger.evaluate(new S2SharedRockLedger.Epoch(
                "explicit shared source", "epoch-1", DURATION, "declared unit partitions",
                stocks(fixture), reducedSections), () -> false);
        check(cell(full, A_ONLY).equals(cell(reduced, A_ONLY)),
                "removing another section cannot alter a remaining exclusive cell");
        check(allocation(full, "a", 1).equals(allocation(reduced, "a", 1)),
                "removing another section cannot alter a remaining exclusive allocation");
    }

    private static void invalidInputsRejected(Fixture fixture) {
        var validStocks = stocks(fixture);
        var a = section("a", fixture, SHARED, A_ONLY, false);
        rejects(() -> evaluate(validStocks, List.of(a, section("a", fixture, SHARED, B_ONLY, false)), DURATION),
                "duplicate section ids");
        rejects(() -> evaluate(List.of(new S2SharedRockLedger.Stock(SHARED, 1),
                new S2SharedRockLedger.Stock(SHARED, 2)), List.of(a), DURATION), "duplicate stock keys");
        rejects(() -> evaluate(validStocks, List.of(new S2SharedRockLedger.Section("duplicate-map",
                fixture.scenario(), fixture.erosion(), List.of(
                new S2SharedRockLedger.Assignment(0, SHARED, .5),
                new S2SharedRockLedger.Assignment(0, SHARED, .5),
                new S2SharedRockLedger.Assignment(1, A_ONLY, 1)))), DURATION), "duplicate edge-cell mapping");
        rejects(() -> evaluate(validStocks, List.of(new S2SharedRockLedger.Section("missing",
                fixture.scenario(), fixture.erosion(), List.of(
                new S2SharedRockLedger.Assignment(0, SHARED, 1)))), DURATION), "missing edge mapping");
        rejects(() -> evaluate(validStocks, List.of(new S2SharedRockLedger.Section("nonunit",
                fixture.scenario(), fixture.erosion(), List.of(
                new S2SharedRockLedger.Assignment(0, SHARED, .5),
                new S2SharedRockLedger.Assignment(1, A_ONLY, 1)))), DURATION), "nonunit edge mapping");
        rejects(() -> evaluate(validStocks, List.of(section("unknown", fixture,
                new S2SharedRockLedger.Cell(5, 0), A_ONLY, false)), DURATION), "unknown cell mapping");
        rejects(() -> evaluate(List.of(new S2SharedRockLedger.Stock(
                        new S2SharedRockLedger.Cell(7_500_001, 0), 1)), List.of(a), DURATION),
                "out-of-world stock key");
        for (double bad : new double[] {-1, Double.NaN, Double.POSITIVE_INFINITY}) {
            rejects(() -> evaluate(List.of(new S2SharedRockLedger.Stock(SHARED, bad),
                    new S2SharedRockLedger.Stock(A_ONLY, 1)), List.of(a), DURATION),
                    "finite nonnegative stock");
        }

        var mismatched = new S2IceErosionLedger.Inputs(fixture.erosion().erodibleRockCubicMetresByBedEdge(),
                fixture.erosion().erosionMetresPerSpeedPerYear(), DURATION,
                fixture.erosion().depositionFraction(), fixture.erosion().exportFraction(),
                "different erosion provenance");
        rejects(() -> evaluate(validStocks, List.of(new S2SharedRockLedger.Section("mismatch",
                fixture.scenario(), mismatched, a.assignments())), DURATION), "mismatched erosion history");
        var ledger = fixture.scenario().ledger();
        var tamperedLedger = new S2IceErosionLedger.Result(ledger.edges(), ledger.solidBalance(),
                ledger.geometryFingerprint(), ledger.speedDigest(), "tampered-ledger-fingerprint");
        var s = fixture.scenario();
        var tamperedScenario = new S2GlacialSectionScenario.Result(s.status(), s.profile(), s.sourceEvidence(),
                s.flowEvidence(), s.meshFingerprint(), s.flow(), tamperedLedger, s.flowPlan());
        rejects(() -> evaluate(validStocks, List.of(new S2SharedRockLedger.Section("tampered",
                tamperedScenario, fixture.erosion(), a.assignments())), DURATION), "tampered scenario ledger");
        rejects(() -> evaluate(validStocks, List.of(a), DURATION + 1), "common duration required");
    }

    private static void cancellationRetryAndImmutability(Fixture fixture) {
        var epoch = competitiveEpoch(fixture, false);
        var expected = S2SharedRockLedger.evaluate(epoch, () -> false);
        int[] polls = {0};
        try {
            S2SharedRockLedger.evaluate(epoch, () -> ++polls[0] > 18);
            throw new AssertionError("mid-step cancellation returned a result");
        } catch (CancellationException expectedCancellation) {
            checks++;
        }
        check(S2SharedRockLedger.evaluate(epoch, () -> false).equals(expected),
                "retry after cancellation is deterministic");

        var mutableStocks = new ArrayList<>(stocks(fixture));
        var mutableAssignments = new ArrayList<>(assignments(SHARED, A_ONLY));
        var mutableSections = new ArrayList<S2SharedRockLedger.Section>();
        mutableSections.add(new S2SharedRockLedger.Section("frozen", fixture.scenario(),
                fixture.erosion(), mutableAssignments));
        var frozen = new S2SharedRockLedger.Epoch("frozen", "frozen", DURATION, "frozen mapping",
                mutableStocks, mutableSections);
        mutableStocks.clear(); mutableAssignments.clear(); mutableSections.clear();
        check(frozen.stocks().size() == 5 && frozen.sections().size() == 1
                        && frozen.sections().get(0).assignments().size() == 2,
                "epoch and section defensively copy input lists");
        immutable(() -> frozen.stocks().clear(), "epoch stocks immutable");
        immutable(() -> frozen.sections().clear(), "epoch sections immutable");
        immutable(() -> frozen.sections().get(0).assignments().clear(), "section assignments immutable");
        immutable(() -> expected.allocations().clear(), "result allocations immutable");
        immutable(() -> expected.cells().clear(), "result cells immutable");
    }

    private static void resourceBounds(Fixture fixture) {
        var tooManySections = new ArrayList<S2SharedRockLedger.Section>();
        for (int i = 0; i <= S2SharedRockLedger.MAX_SECTIONS; i++)
            tooManySections.add(section("section-" + i, fixture, SHARED, A_ONLY, false));
        rejects(() -> evaluate(stocks(fixture), tooManySections, DURATION), "section resource bound");

        var tooManyStocks = new ArrayList<S2SharedRockLedger.Stock>();
        for (int i = 0; i <= S2SharedRockLedger.MAX_CELLS; i++)
            tooManyStocks.add(new S2SharedRockLedger.Stock(new S2SharedRockLedger.Cell(i, 100), 1));
        rejects(() -> evaluate(tooManyStocks, List.of(section("a", fixture,
                new S2SharedRockLedger.Cell(0, 100), new S2SharedRockLedger.Cell(1, 100), false)), DURATION),
                "cell resource bound");

        var assignmentStocks = new ArrayList<S2SharedRockLedger.Stock>();
        var tooManyAssignments = new ArrayList<S2SharedRockLedger.Assignment>();
        int perEdge = S2SharedRockLedger.MAX_ASSIGNMENTS / 2 + 1;
        double fraction = 1.0 / perEdge;
        for (int i = 0; i < perEdge; i++) {
            var cell = new S2SharedRockLedger.Cell(i, 200);
            assignmentStocks.add(new S2SharedRockLedger.Stock(cell, 1));
            tooManyAssignments.add(new S2SharedRockLedger.Assignment(0, cell, fraction));
            tooManyAssignments.add(new S2SharedRockLedger.Assignment(1, cell, fraction));
        }
        rejects(() -> evaluate(assignmentStocks, List.of(new S2SharedRockLedger.Section("assignments",
                fixture.scenario(), fixture.erosion(), tooManyAssignments)), DURATION),
                "assignment resource bound");
    }

    private static Fixture solved(double coefficient, double duration, double edgeStock) {
        var erosion = new S2IceErosionLedger.Inputs(List.of(edgeStock, edgeStock), coefficient, duration,
                .25, .75, "explicit synthetic edge inventory and partition");
        var scenario = S2GlacialSectionScenario.evaluate(PROFILE, 1e-24, 1,
                10_000, 20_000_000, 1e-5, erosion, "bounded real solver fixture", () -> false);
        check(scenario.status() == S2GlacialSectionScenario.Status.COMPLETE,
                "real section scenario completes: " + scenario.status());
        check(scenario.flowPlan().vertices().size() <= 16 && scenario.flowPlan().triangles().size() <= 16,
                "real solver fixture remains tiny");
        return new Fixture(scenario, erosion);
    }

    private static S2SharedRockLedger.Epoch competitiveEpoch(Fixture fixture, boolean permuted) {
        var sections = new ArrayList<>(List.of(
                section("a", fixture, SHARED, A_ONLY, permuted),
                section("b", fixture, SHARED, B_ONLY, permuted),
                section("c", fixture, SHARED, C_ONLY, permuted)));
        var stocks = new ArrayList<>(stocks(fixture));
        if (permuted) { Collections.reverse(sections); Collections.reverse(stocks); }
        return new S2SharedRockLedger.Epoch("explicit shared source", "epoch-1", DURATION,
                "declared unit partitions", stocks, sections);
    }

    private static List<S2SharedRockLedger.Stock> stocks(Fixture fixture) {
        double detached = fixture.scenario().ledger().edges().get(0).detachedCubicMetres();
        return List.of(new S2SharedRockLedger.Stock(SHARED, detached * 1.5),
                new S2SharedRockLedger.Stock(A_ONLY, 100),
                new S2SharedRockLedger.Stock(B_ONLY, 100),
                new S2SharedRockLedger.Stock(C_ONLY, 100),
                new S2SharedRockLedger.Stock(UNUSED, 7));
    }

    private static S2SharedRockLedger.Section section(String id, Fixture fixture,
            S2SharedRockLedger.Cell first, S2SharedRockLedger.Cell second, boolean reversed) {
        var mappings = new ArrayList<>(assignments(first, second));
        if (reversed) Collections.reverse(mappings);
        return new S2SharedRockLedger.Section(id, fixture.scenario(), fixture.erosion(), mappings);
    }

    private static List<S2SharedRockLedger.Assignment> assignments(S2SharedRockLedger.Cell first,
                                                                    S2SharedRockLedger.Cell second) {
        return List.of(new S2SharedRockLedger.Assignment(0, first, 1),
                new S2SharedRockLedger.Assignment(1, second, 1));
    }

    private static S2SharedRockLedger.Result evaluate(List<S2SharedRockLedger.Stock> stocks,
            List<S2SharedRockLedger.Section> sections, double duration) {
        return S2SharedRockLedger.evaluate(new S2SharedRockLedger.Epoch(
                "invalid-case source", "invalid-case epoch", duration, "declared mapping",
                stocks, sections), () -> false);
    }

    private static S2SharedRockLedger.CellBalance cell(S2SharedRockLedger.Result result,
                                                        S2SharedRockLedger.Cell key) {
        return result.cells().stream().filter(value -> value.cell().equals(key)).findFirst().orElseThrow();
    }

    private static S2SharedRockLedger.Allocation allocation(S2SharedRockLedger.Result result,
                                                             String section, int edge) {
        return result.allocations().stream().filter(value -> value.sectionId().equals(section)
                && value.bedEdgeIndex() == edge).findFirst().orElseThrow();
    }

    private static double stock(S2SharedRockLedger.Epoch epoch, S2SharedRockLedger.Cell cell) {
        return epoch.stocks().stream().filter(value -> value.cell().equals(cell))
                .findFirst().orElseThrow().solidCubicMetres();
    }

    private static void close(S2IceErosionLedger.SolidBalance balance, String scope) {
        near(balance.initialCubicMetres(), balance.detachedCubicMetres()
                + balance.remainingCubicMetres(), scope + " stock balance closes");
        near(balance.detachedCubicMetres(), balance.depositedCubicMetres()
                + balance.exportedCubicMetres(), scope + " material partition closes");
    }

    private static void rejects(Runnable action, String message) {
        try { action.run(); throw new AssertionError("accepted " + message); }
        catch (IllegalArgumentException expected) { checks++; }
    }

    private static void immutable(Runnable action, String message) {
        try { action.run(); throw new AssertionError(message); }
        catch (UnsupportedOperationException expected) { checks++; }
    }

    private static void near(double actual, double expected, String message) {
        double scale = Math.max(Math.abs(actual), Math.abs(expected));
        check(scale == 0 ? actual == expected : Math.abs(actual - expected) <= TOLERANCE * scale,
                message + ": " + actual + " != " + expected);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }

    private record Fixture(S2GlacialSectionScenario.Result scenario, S2IceErosionLedger.Inputs erosion) {}
}
