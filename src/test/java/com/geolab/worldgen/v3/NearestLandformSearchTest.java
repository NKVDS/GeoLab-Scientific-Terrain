package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;

import static com.geolab.worldgen.v3.NearestLandformSearch.*;

public final class NearestLandformSearchTest {
    private static int assertions;
    private static final String LABEL = "geolab:dry_cirque";

    public static void main(String[] args) {
        exactNearestAndTies();
        budgetsAndIndexContracts();
        randomizedBruteForce();
        System.out.println("NEAREST_LANDFORM_TEST_OK assertions=" + assertions);
    }
    private static Target target(String id, double x, double z) { return new Target("geolab:" + id, Set.of(LABEL), x, 100, z, 1); }
    private static Catalog catalog(NearestLandformSearch search, List<Target> targets) {
        Map<Cell, List<Target>> cells = new HashMap<>();
        for (Target target : targets) cells.computeIfAbsent(search.index(target.x(), target.z()), ignored -> new ArrayList<>()).add(target);
        return cell -> cells.getOrDefault(cell, List.of());
    }
    private static void exactNearestAndTies() {
        NearestLandformSearch search = new NearestLandformSearch(768);
        Target sameCellFar = target("a", 767, 700), nextCellNear = target("b", 769, 2);
        Result result = search.search(new Query(766, 2, 4000, LABEL, 256), catalog(search, List.of(sameCellFar, nextCellNear)));
        check(result.status() == Status.FOUND && result.target().orElseThrow().equals(nextCellNear), "must not stop at first occupied cell");
        check(result.distance() == 3, "horizontal anchor distance");
        Target left = target("a_tie", -2, 0), right = target("z_tie", 2, 0);
        Result tie = search.search(new Query(0, 0, 500, LABEL, 16), catalog(search, List.of(right, left)));
        check(tie.target().orElseThrow().equals(left), "stable ID tie-break across negative boundary");
        Result edge = search.search(new Query(0, 0, 2, LABEL, 16), catalog(search, List.of(left)));
        check(edge.target().isPresent(), "inclusive radius boundary");
        check(search.index(-1, -769).equals(new Cell(-1, -2)), "negative floor division");
        Result absent = search.search(new Query(0, 0, 1, LABEL, 16), catalog(search, List.of(left)));
        check(absent.status() == Status.NOT_FOUND_IN_RADIUS, "absence only within declared radius");
    }
    private static void budgetsAndIndexContracts() {
        NearestLandformSearch search = new NearestLandformSearch(768);
        Target far = target("provisional", 766, 766);
        Result limited = search.search(new Query(0, 0, 4096, LABEL, 1), catalog(search, List.of(far)));
        check(limited.status() == Status.BUDGET_EXHAUSTED && limited.target().isEmpty(), "never teleport to unproven budget-limited best");
        Result cancelled = search.search(new Query(1, 1, 100, LABEL, 16), cell -> { throw new AssertionError("cancelled search read catalog"); }, () -> true);
        check(cancelled.status() == Status.CANCELLED, "cancel before work");
        rejects(() -> search.search(new Query(1, 1, 2000, LABEL, 64), cell -> List.of(target("wrong_index", 8000, 8000))), "out-of-cell anchor invalidates nearest proof");
        rejects(() -> new Query(0, 0, Double.POSITIVE_INFINITY, LABEL, 10), "unbounded radius");
        rejects(() -> new Query(0, 0, 100, LABEL, 0), "invalid budget");
        rejects(() -> new Target("geolab:nan", Set.of(LABEL), 0, Double.NaN, 0, 1), "invalid target height");
    }
    private static void randomizedBruteForce() {
        SplittableRandom rng = new SplittableRandom(846713995);
        NearestLandformSearch search = new NearestLandformSearch(768);
        for (int trial = 0; trial < 400; trial++) {
            List<Target> targets = new ArrayList<>();
            for (int i = 0; i < 150; i++) targets.add(target("sample/" + i, rng.nextDouble(-8000, 8000), rng.nextDouble(-8000, 8000)));
            double x = rng.nextDouble(-9000, 9000), z = rng.nextDouble(-9000, 9000), radius = rng.nextDouble(100, 5000);
            Query query = new Query(x, z, radius, LABEL, 1024);
            Target expected = targets.stream().filter(t -> squared(t, x, z) <= radius * radius)
                    .min(Comparator.comparingDouble((Target t) -> squared(t, x, z)).thenComparing(Target::id)).orElse(null);
            Result result = search.search(query, catalog(search, targets));
            check(result.status() == (expected == null ? Status.NOT_FOUND_IN_RADIUS : Status.FOUND), "brute-force status");
            check(result.target().orElse(null) == expected, "brute-force exact nearest");
            java.util.Collections.reverse(targets);
            check(result.equals(search.search(query, catalog(search, targets))), "catalog order does not change result");
            check(result.visitedCells() <= query.cellBudget(), "search bound enforced");
        }
    }
    private static double squared(Target t, double x, double z) { return (t.x() - x) * (t.x() - x) + (t.z() - z) * (t.z() - z); }
    private static void rejects(Runnable action, String message) {
        try { action.run(); } catch (IllegalArgumentException expected) { assertions++; return; }
        throw new AssertionError("Did not reject " + message);
    }
    private static void check(boolean value, String label) { assertions++; if (!value) throw new AssertionError(label); }
}
