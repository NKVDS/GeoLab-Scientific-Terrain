package com.geolab.worldgen.natural;

import com.geolab.worldgen.metre.StagedMetrePatch;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/** All water and final beds are produced by the real global history engine.
 * The laboratory bowls are inputs, not fabricated sparse executions or
 * evidence that an arbitrary observation rectangle is hydraulically closed. */
public final class GlobalFinalHydrologyTest {
    private static int checks;
    private static final GlobalNaturalHistory.Limits EXECUTION =
            new GlobalNaturalHistory.Limits(20_000, 500_000, 100_000, 8_000_000, 20_000, 60_000);
    private static final GlobalFinalHydrology.Limits WATER = GlobalFinalHydrology.Limits.conservative();
    private static final GlobalHistoryObservation.Limits OBSERVATION = GlobalHistoryObservation.Limits.conservative();
    private static final SparseLandscapeEvolution.Parameters INERT = new SparseLandscapeEvolution.Parameters(0, 0, 0, 0);
    private GlobalFinalHydrologyTest() {}

    public static void main(String[] args) {
        finiteExecutedInventory();
        separateMergedAndPartialLakes();
        depositionChangesFinalBasin();
        observationsAndAccounts();
        negativeAndDistantCoordinates();
        rejectedEvidenceAndOpenSupport();
        fixedBudgets();
        System.out.println("GLOBAL_FINAL_HYDROLOGY_TEST_OK checks=" + checks
                + " genuine_global_history=true finite_water=true shared_observations=true"
                + " external_export=false native_water_approved=false world_approved=false game_tested=false");
    }

    private static GlobalNaturalHistory.NodeKey key(long x, long z) { return new GlobalNaturalHistory.NodeKey(x, z); }
    private static GlobalNaturalHistory.Recipe inertRecipe() {
        return new GlobalNaturalHistory.Recipe("global-final-inert-fixture", 8,
                List.of(new GlobalNaturalHistory.Epoch("fixed", 1, 0, false, false)),
                1, 0, 0, 0, 0, 1, .2, 1e-9);
    }
    private static GlobalNaturalHistory engine(GlobalNaturalHistory.Source source, GlobalNaturalHistory.Recipe recipe) {
        return new GlobalNaturalHistory(new NaturalSparseParentPlan.Identity(1, "global-final-fixture-model",
                "global-final-fixture-recipe", source.hostFingerprint(), 1), source, recipe);
    }
    private static GlobalNaturalHistory.Source input(String id, ToDoubleFunction<GlobalNaturalHistory.NodeKey> bed,
                                                     ToDoubleFunction<GlobalNaturalHistory.NodeKey> water) {
        return new GlobalNaturalHistory.Source() {
            @Override public String fingerprint() { return id; }
            @Override public String hostFingerprint() { return id + "/host"; }
            @Override public NaturalSparseParentPlan.NodeData node(GlobalNaturalHistory.NodeKey n) {
                return new NaturalSparseParentPlan.NodeData(bed.applyAsDouble(n), 0, 0, 0, 0, INERT);
            }
            @Override public double initialStoredWaterCubicMetres(GlobalNaturalHistory.NodeKey n) { return water.applyAsDouble(n); }
        };
    }
    private static GlobalNaturalHistory.Source bowl(long centreX, long centreZ, double water) {
        return input("finite-global-bowl/" + centreX + "/" + centreZ + "/" + Double.toHexString(water),
                n -> 100 + Math.min(64, square(n.x() - centreX) + square(n.z() - centreZ)),
                n -> n.equals(key(centreX, centreZ)) ? water : 0);
    }
    private static List<GlobalNaturalHistory.NodeKey> box(long minX, long minZ, long maxX, long maxZ) {
        var result = new ArrayList<GlobalNaturalHistory.NodeKey>();
        for (long x = minX; x <= maxX; x++) for (long z = minZ; z <= maxZ; z++) result.add(key(x, z));
        return result;
    }
    private static GlobalNaturalHistory.Result execute(GlobalNaturalHistory.Source source,
                                                       GlobalNaturalHistory.Recipe recipe,
                                                       List<GlobalNaturalHistory.NodeKey> account) {
        var history = engine(source, recipe).evaluate(account, EXECUTION);
        check(history.status() == GlobalNaturalHistory.Status.COMPLETE,
                "History fixture incomplete: " + history.reason() + ": " + history.detail());
        return history;
    }
    private static GlobalFinalHydrology.Result solve(GlobalNaturalHistory.Source source,
                                                      List<GlobalNaturalHistory.NodeKey> account) {
        return GlobalFinalHydrology.solve(execute(source, inertRecipe(), account), inertRecipe(), WATER);
    }

    private static void finiteExecutedInventory() {
        var account = box(-4, -4, 4, 4); var recipe = inertRecipe();
        var dry = solve(bowl(0, 0, 0), account); complete(dry);
        check(dry.lakes().isEmpty() && dry.wetTriangles().isEmpty(), "Dry executed history invents lakes");
        close(dry.ledger().continuousLakeStorageCubicMetres(), 0, "Dry inventory");
        var history = execute(bowl(0, 0, 8), recipe, account);
        var wet = GlobalFinalHydrology.solve(history, recipe, WATER); complete(wet);
        check(wet.lakes().size() == 1 && wet.wetTriangles().size() == 6, "Single centre-grid depression");
        var lake = wet.lakes().getFirst();
        double expectedHead = 100 + Math.cbrt(3.0 * 8 / 128);
        close(lake.surfaceYMetres(), expectedHead, "Finite volume inverted against six real PL triangles");
        close(lake.waterCubicMetres(), 8, "Finite water is consumed once");
        close(wet.ledger().executedFinalStoredCubicMetres(), history.waterBalance().finalStoredCubicMetres(), "Real history stock owner");
        close(wet.ledger().continuousLakeStorageCubicMetres(), 8, "Continuous lake volume");
        close(wet.ledger().finalExportCubicMetres(), 0, "No invented exterior export");
        close(wet.ledger().residualCubicMetres(), 0, "Sole B water ledger closes");
        close(wet.sample(4, 4).depthMetres(), expectedHead - 100, "Geometric centre water depth");
        check(Math.abs(wet.sample(4, 4).depthMetres() - 8.0 / 64) > .4,
                "Stored water density was mistaken for a water-surface head");
        check(wet.sample(12, 12).lakeId().isEmpty(), "High dry triangle receives no rectangular water patch");
        check(lake.witness().historyFingerprint().equals(history.fingerprint()), "Lake not bound to actual history");
        check(lake.witness().finalGeometryFingerprint().equals(wet.finalGeometryFingerprint()), "Basin not bound to final bed");
        check(lake.witness().wetFootprintContained() && lake.surfaceYMetres() < lake.witness().firstUnsupportedExteriorYMetres(),
                "Closed inner depression not proved below unsupported exterior");
        check(!wet.publicationAuthorized() && !wet.nativeWaterAuthorized() && !wet.streamDischargeJustified(),
                "Continuous finite standing water silently authorizes native/world/discharge effects");
        var tiny = solve(bowl(0, 0, 1e-8), account); complete(tiny);
        check(tiny.lakes().size() == 1 && tiny.sample(4, 4).depthMetres() < .001,
                "Sub-block finite supply is deepened to a visible block");
        close(tiny.ledger().continuousLakeStorageCubicMetres(), 1e-8, 2e-11, "Tiny supply conservation");
        sameBeds(dry, wet, "Water-only analysis edits final terrain");
        System.out.println("GLOBAL_FINAL_FINITE_INVENTORY_OK head=" + lake.surfaceYMetres()
                + " water=" + lake.waterCubicMetres() + " history=" + history.fingerprint());
    }

    private static GlobalNaturalHistory.Source doubleBowl(double left, double right) {
        return input("global-double-bowl/" + Double.toHexString(left) + "/" + Double.toHexString(right),
                n -> 100 + Math.min(25, Math.min(square(n.x() + 2), square(n.x() - 2)) + square(n.z())),
                n -> n.equals(key(-2, 0)) ? left : n.equals(key(2, 0)) ? right : 0);
    }
    private static void separateMergedAndPartialLakes() {
        var account = box(-6, -6, 6, 6); var recipe = inertRecipe();
        var dryHistory = execute(doubleBowl(0, 0), recipe, account);
        var dry = GlobalFinalHydrology.solve(dryHistory, recipe); complete(dry);
        double leftCapacity = volumeBelow(dryHistory, dry.finalField(), 104, n -> n.x() < 0);
        double rightCapacity = volumeBelow(dryHistory, dry.finalField(), 104, n -> n.x() > 0);
        check(leftCapacity > 0 && rightCapacity > 0, "No real capacity below double-bowl saddle");
        var separate = solve(doubleBowl(8, 27), account); complete(separate);
        check(separate.lakes().size() == 2, "Separate small ponds mechanically equalize");
        check(Math.abs(separate.lakes().get(0).surfaceYMetres() - separate.lakes().get(1).surfaceYMetres()) > .1,
                "Disconnected ponds cannot have independent finite heads");
        close(separate.ledger().continuousLakeStorageCubicMetres(), 35, "Independent lake inventory");
        var merged = solve(doubleBowl(leftCapacity + rightCapacity + 128, 0), account); complete(merged);
        check(merged.lakes().size() == 1 && merged.lakes().getFirst().surfaceYMetres() > 104,
                "Final filled lakes fail to merge across their physical saddle");
        close(merged.ledger().continuousLakeStorageCubicMetres(), leftCapacity + rightCapacity + 128, "Merged lake does not duplicate stocks");
        var partial = solve(doubleBowl(leftCapacity + .4 * rightCapacity, 0), account); complete(partial);
        check(partial.lakes().size() == 2, "Unique partial transfer wrongly merges underfilled ponds");
        var left = partial.lakes().stream().filter(l -> l.focus().node().equals(key(-2, 0))).findFirst().orElseThrow();
        var right = partial.lakes().stream().filter(l -> l.focus().node().equals(key(2, 0))).findFirst().orElseThrow();
        close(left.surfaceYMetres(), 104, "Partial-spill donor at saddle");
        check(right.surfaceYMetres() > 100 && right.surfaceYMetres() < 104, "Finite receiver remains below saddle");
        close(right.waterCubicMetres(), .4 * rightCapacity, "Only actual donor surplus reaches receiver");
        close(partial.ledger().residualCubicMetres(), 0, "Partial-spill finite ledger");

        ToDoubleFunction<GlobalNaturalHistory.NodeKey> tripleBed =
                n -> 100 + Math.min(25, Math.min(square(n.x() + 4), Math.min(square(n.x()), square(n.x() - 4))) + square(n.z()));
        var tripleAccount = box(-8, -6, 8, 6);
        var tripleHistory = execute(input("triple-dry", tripleBed, n -> 0), recipe, tripleAccount);
        var triple = GlobalFinalHydrology.solve(tripleHistory, recipe); complete(triple);
        double donorCapacity = volumeBelow(tripleHistory, triple.finalField(), 104, n -> n.x() < -2);
        unknown(solve(input("triple-ambiguous-stock", tripleBed,
                n -> n.equals(key(-4, 0)) ? donorCapacity + 1 : 0), tripleAccount), GlobalFinalHydrology.UnknownReason.ROUTING_AMBIGUOUS);
        unknown(solve(input("double-water-at-saddle", n -> 100 + Math.min(25,
                Math.min(square(n.x() + 2), square(n.x() - 2)) + square(n.z())),
                n -> n.equals(key(0, 0)) ? 8 : 0), account), GlobalFinalHydrology.UnknownReason.ROUTING_AMBIGUOUS);
        System.out.println("GLOBAL_FINAL_MERGE_AND_PARTIAL_SPILL_OK left_capacity=" + leftCapacity + " right_capacity=" + rightCapacity);
    }

    private static GlobalNaturalHistory.Source depositionSource() {
        return new GlobalNaturalHistory.Source() {
            @Override public String fingerprint() { return "global-final-funded-deposition-bowl-v1"; }
            @Override public String hostFingerprint() { return "global-final-funded-deposition-host-v1"; }
            @Override public NaturalSparseParentPlan.NodeData node(GlobalNaturalHistory.NodeKey n) {
                double radius = square(n.x()) + square(n.z());
                return new NaturalSparseParentPlan.NodeData(100 + Math.min(64, radius), radius <= 4 ? .15 : 0,
                        .2, radius < 49 ? 1 : 0, .5, new SparseLandscapeEvolution.Parameters(.02, .08, .003, 0));
            }
        };
    }
    private static GlobalNaturalHistory.Recipe depositionRecipe(boolean active) {
        return new GlobalNaturalHistory.Recipe("global-final-funded-deposition-" + active, 8,
                List.of(new GlobalNaturalHistory.Epoch("fixed-wet-year", 1, 1, false, active)),
                1, .02, .08, .2, .2, 100, .2, 1e-9);
    }
    private static void depositionChangesFinalBasin() {
        var account = box(-8, -8, 8, 8); var source = depositionSource();
        var beforeRecipe = depositionRecipe(false); var afterRecipe = depositionRecipe(true);
        var before = execute(source, beforeRecipe, account); var after = execute(source, afterRecipe, account);
        check(after.solidBalance().detachedBedrockCubicMetres() > 0 && after.solidBalance().depositedCubicMetres() > 0,
                "Fixture did not really execute funded erosion and deposition");
        close(before.waterBalance().finalStoredCubicMetres(), after.waterBalance().finalStoredCubicMetres(), "Geometry comparison uses same actual water supply");
        var oldLake = GlobalFinalHydrology.solve(before, beforeRecipe); var newLake = GlobalFinalHydrology.solve(after, afterRecipe);
        complete(oldLake); complete(newLake);
        check(oldLake.lakes().size() == 1 && newLake.lakes().size() == 1, "Funded bowl has unexpected final basins");
        check(after.finalNodes().get(key(0, 0)).surfaceYMetres() > before.finalNodes().get(key(0, 0)).surfaceYMetres(),
                "Real delivered sediment does not raise the receiving bed");
        check(Math.abs(newLake.lakes().getFirst().surfaceYMetres() - oldLake.lakes().getFirst().surfaceYMetres()) > 1e-8,
                "Final lake head ignores genuine downstream deposition");
        check(!newLake.wetTriangles().equals(oldLake.wetTriangles()), "Final water footprints ignore changed basin geometry");
        close(newLake.ledger().continuousLakeStorageCubicMetres(), after.waterBalance().finalStoredCubicMetres(), "Deposition does not add lake water");
        close(oldLake.ledger().continuousLakeStorageCubicMetres(), newLake.ledger().continuousLakeStorageCubicMetres(), "Equal water stocks conserved after geometry change");
        System.out.println("GLOBAL_FINAL_FUNDED_DEPOSITION_OK deposited=" + after.solidBalance().depositedCubicMetres()
                + " old_head=" + oldLake.lakes().getFirst().surfaceYMetres()
                + " new_head=" + newLake.lakes().getFirst().surfaceYMetres());
    }

    private static void observationsAndAccounts() {
        var account = box(-4, -4, 4, 4); account.add(key(20, 20)); var recipe = inertRecipe(); var source = bowl(0, 0, 8);
        var history = execute(source, recipe, account); var result = GlobalFinalHydrology.solve(history, recipe); complete(result);
        close(result.domains().accountingAreaSquareMetres(), account.size() * 64.0, "B inventory square-control-volume area");
        close(result.domains().geometricSupportAreaSquareMetres(), 64 * 64, "O_B geometric area is not the B inventory area");
        close(result.domains().outsideGeometricSupportAreasSquareMetres().get(key(20, 20)), 64, "Dry irregular B stock owner is not silently removed");
        for (var n : account) close(result.domains().representedBasisAreasSquareMetres().get(n)
                + result.domains().outsideGeometricSupportAreasSquareMetres().get(n), 64, "B/O_B basis area partition");
        var all = observation(result, history, recipe, new StagedMetrePatch.Bounds(-4, -4, 16, 16));
        var left = observation(result, history, recipe, new StagedMetrePatch.Bounds(-4, -4, 8, 16));
        var right = observation(result, history, recipe, new StagedMetrePatch.Bounds(4, -4, 8, 16));
        close(all.requestedLakeWaterCubicMetres(), 8, "All contained wet footprint observed");
        close(left.requestedLakeWaterCubicMetres() + right.requestedLakeWaterCubicMetres(), all.requestedLakeWaterCubicMetres(), "R split cannot duplicate equilibrated water");
        close(all.requestedExecutedStoredWaterCubicMetres(), 8, "Original stock basis in R");
        check(all.parentLedger() == left.parentLedger() && all.parentLedger() == right.parentLedger(), "Read-only observations create independent inventory owners");
        check(!all.ownsAdditionalWater() && !left.ownsAdditionalWater(), "Clipped R owns extra supply");
        close(all.requestedLakeWaterCubicMetres() + all.complementaryLakeWaterCubicMetres(), 8, "R/complement lake ledger");
        for (double x : new double[] {-3, 0, 4, 7, 11}) for (double z : new double[] {-3, 2, 6, 11}) {
            var split = x < 4 ? left : right;
            check(all.sample(x, z).equals(split.sample(x, z)), "Adjacent observations alter final bed, head or lake identity");
        }
        var repeated = observation(result, history, recipe, all.requested());
        check(all.fingerprint().equals(repeated.fingerprint()), "Repeat R changes result");
        var overlap = observation(result, history, recipe, new StagedMetrePatch.Bounds(0, 0, 8, 8));
        check(overlap.sample(4, 4).equals(all.sample(4, 4)), "Overlapping R independently solves another lake");
        var concurrent = new ArrayList<CompletableFuture<GlobalFinalHydrology.Observation>>();
        for (int i = 0; i < 8; i++) concurrent.add(CompletableFuture.supplyAsync(() -> observation(result, history, recipe, all.requested())));
        for (var future : concurrent) check(future.join().fingerprint().equals(all.fingerprint()), "Concurrent observation changes shared solution");
        var reverse = new ArrayList<>(account); Collections.reverse(reverse);
        var sameHistory = execute(source, recipe, reverse); var reordered = GlobalFinalHydrology.solve(sameHistory, recipe); complete(reordered);
        check(history.fingerprint().equals(sameHistory.fingerprint()) && result.fingerprint().equals(reordered.fingerprint()), "Account query order changes water solution");
        unsupported(() -> result.lakes().clear(), "Mutable lake list");
        unsupported(() -> result.wetTriangles().clear(), "Mutable water mesh");
        unsupported(() -> result.wetTriangles().getFirst().shorelinePolygon().clear(), "Mutable shoreline");
        unsupported(() -> result.domains().representedBasisAreasSquareMetres().clear(), "Mutable basis account");
        unsupported(() -> all.wetTriangles().clear(), "Mutable R water view");
        rejects(() -> all.sample(12, 4), "Out-of-R sample accepted");
        rejects(() -> result.sample(200, 200), "Geometry extrapolated to isolated unrepresented B node");
        System.out.println("GLOBAL_FINAL_SHARED_OBSERVATIONS_OK B_area=" + result.domains().accountingAreaSquareMetres()
                + " O_area=" + result.domains().geometricSupportAreaSquareMetres());
    }
    private static GlobalFinalHydrology.Observation observation(GlobalFinalHydrology.Result result,
                                                               GlobalNaturalHistory.Result history,
                                                               GlobalNaturalHistory.Recipe recipe, StagedMetrePatch.Bounds bounds) {
        return result.observe(GlobalHistoryObservation.freeze(history, recipe, bounds, OBSERVATION));
    }

    private static void negativeAndDistantCoordinates() {
        for (long coordinate : new long[] {-1, -400_001, 400_000}) {
            var source = bowl(coordinate, coordinate, 8); var recipe = inertRecipe();
            var history = execute(source, recipe, box(coordinate - 4, coordinate - 4, coordinate + 4, coordinate + 4));
            var result = GlobalFinalHydrology.solve(history, recipe); complete(result);
            int x = Math.toIntExact(coordinate * 8 + 4); int z = x;
            close(result.sample(x, z).depthMetres(), Math.cbrt(3.0 * 8 / 128), "Translation or negative floor changes basin head");
            var observed = observation(result, history, recipe, new StagedMetrePatch.Bounds(x - 8, z - 8, 16, 16));
            close(observed.requestedLakeWaterCubicMetres(), 8, "Distant finite footprint conservation");
            check(observed.sample(x, z).lakeId().equals(result.sample(x, z).lakeId()), "Distant R lake identity differs");
        }
    }

    private static void rejectedEvidenceAndOpenSupport() {
        var recipe = inertRecipe(); var source = bowl(0, 0, 8); var account = box(-2, -2, 2, 2);
        var history = execute(source, recipe, account); var result = GlobalFinalHydrology.solve(history, recipe); complete(result);
        var incomplete = engine(source, recipe).evaluate(account, new GlobalNaturalHistory.Limits(1, 10, 10, 10, 10, 60_000));
        unknown(GlobalFinalHydrology.solve(incomplete, recipe), GlobalFinalHydrology.UnknownReason.INCOMPLETE_HISTORY);
        var foreignRecipe = new GlobalNaturalHistory.Recipe("foreign", 8,
                List.of(new GlobalNaturalHistory.Epoch("fixed", 1, 0, false, false)), 1, 0, 0, 0, 0, 1, .2, 1e-9);
        unknown(GlobalFinalHydrology.solve(history, foreignRecipe), GlobalFinalHydrology.UnknownReason.RECIPE_MISMATCH);
        unknown(solve(bowl(0, 0, 8), List.of(key(0, 0))), GlobalFinalHydrology.UnknownReason.MISSING_GEOMETRY);
        unknown(solve(input("wet-perimeter", n -> 100 + Math.min(64, square(n.x()) + square(n.z())),
                n -> n.equals(key(2, 0)) ? 8 : 0), account), GlobalFinalHydrology.UnknownReason.INCOMPLETE_STOCK_SUPPORT);
        var hole = new ArrayList<>(account); hole.remove(key(1, 1));
        unknown(solve(bowl(0, 0, 8), hole), GlobalFinalHydrology.UnknownReason.INCOMPLETE_STOCK_SUPPORT);
        unknown(solve(bowl(0, 0, 1e9), account), GlobalFinalHydrology.UnknownReason.EXTERIOR_UNRESOLVED);
        var otherHistory = execute(bowl(0, 0, 9), recipe, account);
        var foreign = GlobalHistoryObservation.freeze(otherHistory, recipe, new StagedMetrePatch.Bounds(-4, -4, 16, 16), OBSERVATION);
        rejects(() -> result.observe(foreign), "Other executed source accepted as this ledger's R");
        var largerAccount = box(-3, -3, 3, 3); var largerHistory = execute(source, recipe, largerAccount);
        var sameSourceDifferentB = GlobalHistoryObservation.freeze(largerHistory, recipe,
                new StagedMetrePatch.Bounds(-4, -4, 16, 16), OBSERVATION);
        check(largerHistory.parentFingerprint().equals(history.parentFingerprint()), "Fixture does not isolate B identity");
        rejects(() -> result.observe(sameSourceDifferentB), "Same source/recipe but different B water owner accepted");
    }

    private static void fixedBudgets() {
        var recipe = inertRecipe(); var source = bowl(0, 0, 8); var account = box(-2, -2, 2, 2);
        var history = execute(source, recipe, account);
        var tiny = new GlobalFinalHydrology.Limits(100, 200, 1, 96, 1e-10, 6143, 2_000_000);
        var a = GlobalFinalHydrology.solve(history, recipe, tiny); var b = GlobalFinalHydrology.solve(history, recipe, tiny);
        unknown(a, GlobalFinalHydrology.UnknownReason.WORK_EXHAUSTED);
        check(a.fingerprint().equals(b.fingerprint()) && a.logicalWork() == b.logicalWork(), "Repeated attempt resets or changes fixed budget");
        unknown(GlobalFinalHydrology.solve(history, recipe,
                new GlobalFinalHydrology.Limits(4, 200, 1_000_000, 96, 1e-10, 6143, 2_000_000)), GlobalFinalHydrology.UnknownReason.WORK_EXHAUSTED);
        unknown(GlobalFinalHydrology.solve(history, recipe,
                new GlobalFinalHydrology.Limits(100, 2, 1_000_000, 96, 1e-10, 6143, 2_000_000)), GlobalFinalHydrology.UnknownReason.WORK_EXHAUSTED);
        unknown(GlobalFinalHydrology.solve(history, recipe,
                new GlobalFinalHydrology.Limits(100, 200, 1_000_000, 1, 1e-10, 6143, 2_000_000)), GlobalFinalHydrology.UnknownReason.HEAD_UNRESOLVED);
        var tinyObservation = GlobalFinalHydrology.solve(history, recipe,
                new GlobalFinalHydrology.Limits(100, 200, 1_000_000, 96, 1e-10, 6143, 1)); complete(tinyObservation);
        var observed = GlobalHistoryObservation.freeze(history, recipe, new StagedMetrePatch.Bounds(-4, -4, 16, 16), OBSERVATION);
        rejects(() -> tinyObservation.observe(observed), "Observation silently exceeds reserved work allowance");
    }

    private static double volumeBelow(GlobalNaturalHistory.Result history, SparseHistoryReconstruction.FrozenField field,
                                      double head, Predicate<GlobalNaturalHistory.NodeKey> owner) {
        var byId = new TreeMap<String, GlobalNaturalHistory.NodeState>();
        for (var n : history.finalNodes().values()) byId.put(n.key().id(), n);
        var order = Comparator.comparingDouble(GlobalNaturalHistory.NodeState::surfaceYMetres).thenComparing(GlobalNaturalHistory.NodeState::key);
        double sum = 0;
        for (var t : field.triangles()) {
            var a = byId.get(t.a()); var b = byId.get(t.b()); var c = byId.get(t.c());
            var low = List.of(a, b, c).stream().min(order).orElseThrow();
            if (owner.test(low.key())) sum += SparseFinalHydrology.triangleWaterVolume(point(a), point(b), point(c), head);
        }
        return sum;
    }
    private static SparseFinalHydrology.Point point(GlobalNaturalHistory.NodeState n) {
        return new SparseFinalHydrology.Point(n.xMetres(), n.zMetres(), n.surfaceYMetres());
    }
    private static void sameBeds(GlobalFinalHydrology.Result a, GlobalFinalHydrology.Result b, String detail) {
        for (int x = -8; x <= 16; x += 4) for (int z = -8; z <= 16; z += 4)
            close(a.sample(x, z).bedYMetres(), b.sample(x, z).bedYMetres(), detail);
    }
    private static double square(long value) { return (double) value * value; }
    private static void complete(GlobalFinalHydrology.Result result) {
        check(result.status() == GlobalFinalHydrology.Status.COMPLETE,
                "Final water incomplete: " + result.reason() + ": " + result.detail());
    }
    private static void unknown(GlobalFinalHydrology.Result result, GlobalFinalHydrology.UnknownReason reason) {
        check(result.status() == GlobalFinalHydrology.Status.UNKNOWN && result.reason() == reason,
                "Expected UNKNOWN " + reason + " but got " + result.status() + " " + result.reason() + ": " + result.detail());
        check(!result.publicationAuthorized() && !result.nativeWaterAuthorized(), "UNKNOWN authorizes world water");
        denied(result::finalField, "UNKNOWN exposes partially authoritative geometry");
        denied(result::ledger, "UNKNOWN exposes partially authoritative water ledger");
        denied(result::lakes, "UNKNOWN exposes partial lake output");
    }
    private static void denied(Runnable action, String detail) {
        boolean denied = false;
        try { action.run(); } catch (IllegalStateException expected) { denied = true; }
        check(denied, detail);
    }
    private static void rejects(Runnable action, String detail) {
        boolean rejected = false;
        try { action.run(); } catch (IllegalArgumentException expected) { rejected = true; }
        check(rejected, detail);
    }
    private static void unsupported(Runnable action, String detail) {
        boolean rejected = false;
        try { action.run(); } catch (UnsupportedOperationException expected) { rejected = true; }
        check(rejected, detail);
    }
    private static void close(double a, double b, String detail) { close(a, b, 1e-8 * Math.max(1, Math.max(Math.abs(a), Math.abs(b))), detail); }
    private static void close(double a, double b, double tolerance, String detail) {
        check(Double.isFinite(a) && Double.isFinite(b) && Math.abs(a - b) <= tolerance,
                detail + ": " + a + " vs " + b + " tolerance=" + tolerance);
    }
    private static void check(boolean passed, String detail) { if (!passed) throw new AssertionError(detail); checks++; }
}
