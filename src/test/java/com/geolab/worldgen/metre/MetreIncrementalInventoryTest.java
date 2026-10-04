package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ExhibitSelection;
import java.util.ArrayList;
import java.util.List;

/** Exact frozen-column inventory regressions, not actual world-block evidence. */
public final class MetreIncrementalInventoryTest {
    private static int assertions;

    public static void main(String[] args) {
        var negative = new StagedMetrePatch.Bounds(-7, -11, 1, 1);
        var upper = source("upper", patch("upper-cut", negative, -1.2, -3.2));
        var lower = source("lower", patch("lower-cut", negative, -3.2, -6.2));
        var sequential = new MetreErosionInventory(List.of(upper, lower));
        check(sequential.totalSolidCubicMetres() == 5, "negative adjacent cuts remove five distinct voxels");
        check(sequential.supplies().get(upper.resource()) == 2, "first cut credited exactly once");
        check(sequential.supplies().get(lower.resource()) == 3, "second cut credited exactly once");
        check(sequential.ledger().snapshot().credited() == 5, "ledger preserves sequential measured stock");

        var integerUpper = source("integer-upper", patch("integer-upper", negative, 4, 2));
        var integerLower = source("integer-lower", patch("integer-lower", negative, 2, 0));
        check(new MetreErosionInventory(List.of(integerUpper, integerLower)).totalSolidCubicMetres() == 4,
                "exact integer vertical adjacency shares no removed voxel");

        rejects(() -> new MetreErosionInventory(List.of(upper, source("renamed", upper.patch()))),
                "rename cannot duplicate removed voxels");
        var relabelled = source("relabelled", patch("another-fingerprint", negative, -1.2, -3.2));
        check(!upper.patch().witness().patchFingerprint().equals(relabelled.patch().witness().patchFingerprint()),
                "duplicate geometry fixture really has a changed fingerprint");
        rejects(() -> new MetreErosionInventory(List.of(upper, relabelled)),
                "changed fingerprint cannot duplicate removed voxels");
        var partial = source("partial", patch("partial", negative, -2.2, -4.2));
        rejects(() -> new MetreErosionInventory(List.of(upper, partial)), "one shared voxel is enough to reject");
        var cumulative = source("cumulative", patch("cumulative", negative, -1.2, -6.2));
        rejects(() -> new MetreErosionInventory(List.of(upper, cumulative)),
                "cumulative final cut cannot be credited with its earlier cut");

        var support = new StagedMetrePatch.Bounds(10, 20, 2, 1);
        var left = source("left", StagedMetrePatch.sampleFinalDry((x, z) ->
                new StagedMetrePatch.DryColumn(6, x == 10 ? 3 : 6), "left-cells", support, 2));
        var right = source("right", StagedMetrePatch.sampleFinalDry((x, z) ->
                new StagedMetrePatch.DryColumn(6, x == 11 ? 2 : 6), "right-cells", support, 2));
        check(new MetreErosionInventory(List.of(left, right)).totalSolidCubicMetres() == 7,
                "identical rectangular support may remove disjoint cells");

        var zero = source("zero", patch("zero", negative, -3.2, -3.2));
        var subVoxel = source("sub-voxel", patch("sub-voxel", negative, -3.1, -3.8));
        var withZero = new MetreErosionInventory(List.of(upper, lower, zero, subVoxel));
        check(withZero.totalSolidCubicMetres() == 5, "zero and sub-voxel cuts add no integer stock");
        check(withZero.supplies().get(zero.resource()) == 0 && withZero.supplies().get(subVoxel.resource()) == 0,
                "zero-removal sources remain explicit zero supplies");
        check(withZero.ledger().snapshot().sources().size() == 4 && withZero.ledger().snapshot().credited() == 5,
                "zero credits preserve provenance without a top-up");
        var elsewhere = source("upper", patch("elsewhere", new StagedMetrePatch.Bounds(100, 100, 1, 1), 2, 0));
        rejects(() -> new MetreErosionInventory(List.of(upper, elsewhere)), "IDs remain unique for disjoint geometry");

        var reverse = new MetreErosionInventory(List.of(subVoxel, zero, lower, upper));
        check(withZero.sources().equals(reverse.sources()), "input order does not change sorted source order");
        check(new ArrayList<>(withZero.supplies().entrySet()).equals(new ArrayList<>(reverse.supplies().entrySet())),
                "input order does not change sorted supply entries");
        check(withZero.ledger().snapshot().equals(reverse.ledger().snapshot()), "input order does not change ledger snapshot");

        // Two measured columns + one pair + one shared column = four work units.
        check(new MetreErosionInventory(List.of(upper, lower), 4).totalSolidCubicMetres() == 5,
                "exact work threshold succeeds");
        exhausted(() -> new MetreErosionInventory(List.of(upper, lower), 3));
        exhausted(() -> new MetreErosionInventory(List.of(left, right), 6));
        check(new MetreErosionInventory(List.of(left, right), 7).totalSolidCubicMetres() == 7,
                "shared support scan is included in budget");
        // The budget outcome takes precedence over the duplicate-voxel geometry
        // outcome; no partially credited inventory can escape constructor failure.
        exhausted(() -> new MetreErosionInventory(List.of(upper, relabelled), 3));
        rejects(() -> new MetreErosionInventory(List.of(upper), 0), "nonpositive budget rejected");
        check(new MetreErosionInventory(List.of(upper), 1).totalSolidCubicMetres() == 2,
                "single-source exact column budget succeeds");
        rejects(() -> new MetreErosionInventory(List.of()), "empty source geometry rejected");

        check(MetreErosionInventory.checkedStockSum(Long.MAX_VALUE - 1, 1) == Long.MAX_VALUE,
                "maximum legal stock sum retained exactly");
        rejects(() -> MetreErosionInventory.checkedStockSum(Long.MAX_VALUE, 1), "sum overflow cannot create credit");
        rejects(() -> MetreErosionInventory.checkedStockSum(-1, 1), "negative accumulated stock rejected");
        rejects(() -> MetreErosionInventory.checkedStockSum(1, -1), "negative added stock rejected");
        for (var resource : withZero.supplies().keySet()) {
            check(resource.unit() == ExhibitSelection.Unit.SOLID_ROCK_VOLUME, "inventory resources always use solid units");
        }
        var wrongUnit = new ExhibitSelection.Resource(upper.resource().sourceId(), ExhibitSelection.Unit.WATER_STORAGE);
        check(!withZero.supplies().containsKey(wrongUnit), "same identity with another unit is not solid supply");
        rejects(() -> SpatialMetreMaterialLedger.sampleDeposit(upper.patch(), "wrong-unit-deposit", wrongUnit,
                SpatialMetreMaterialLedger.DepositMaterial.CLAY, .25, (x, z) -> -1, 1),
                "native deposit sampler rejects water units before creating a solid debit");
        rejects(() -> new SpatialMetreMaterialLedger.DepositLayer(0, 1,
                SpatialMetreMaterialLedger.DepositMaterial.CLAY, wrongUnit, "wrong-unit-layer", "geometry"),
                "frozen native deposit layer rejects water units");

        var single = new MetreErosionInventory(List.of(upper));
        var ledger = single.ledger();
        double funded = ledger.allocate(upper.resource().sourceId(), "porous-deposit", 100, .25);
        check(funded * .75 == 2 && ledger.snapshot().remaining().get(upper.resource().sourceId()) == 0,
                "one-source porous over-demand remains limited to measured solid");
        check(single.supplies().get(upper.resource()) == 2, "debit does not mutate the inventory or invent supply");
        check(MetreErosionInventory.solidDebit(101, .25) == 76, "porosity rounding remains conservative");
        check(MetreErosionInventory.solidDebit(0, .25) == 0, "zero bulk consumes zero solid");
        check(MetreErosionInventory.solidDebit(100, 0) == 100, "dense debit preserves its unit");
        rejects(() -> MetreErosionInventory.solidDebit(1, .8), "invalid porosity rejected");
        System.out.println("METRE_INCREMENTAL_INVENTORY_OK assertions=" + assertions
                + " sequential_negative=true duplicate_voxels_rejected=true budget_bounded=true actual_chunks=false");
    }

    private static StagedMetrePatch patch(String identity, StagedMetrePatch.Bounds bounds, double host, double surface) {
        return StagedMetrePatch.sampleFinalDry((x, z) -> new StagedMetrePatch.DryColumn(host, surface),
                identity, bounds, Math.multiplyExact(bounds.width(), bounds.depth()));
    }
    private static MetreErosionInventory.Source source(String id, StagedMetrePatch patch) {
        return new MetreErosionInventory.Source(id, patch);
    }
    private static void check(boolean value, String detail) {
        assertions++;
        if (!value) throw new AssertionError(detail);
    }
    private static void rejects(Runnable work, String detail) {
        assertions++;
        try { work.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError(detail);
    }
    private static void exhausted(Runnable work) {
        assertions++;
        try { work.run(); } catch (IllegalStateException expected) {
            if (expected.getMessage().startsWith("SEARCH_EXHAUSTED_UNKNOWN:")) return;
            throw expected;
        }
        throw new AssertionError("Insufficient inventory budget must report SEARCH_EXHAUSTED_UNKNOWN");
    }
}
