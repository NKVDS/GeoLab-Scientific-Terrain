package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ExhibitSelection;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** Bounded, measured vertical strata and conservative substrate rebinding. */
public final class SpatialMetreStrataTest {
    private static final int X = -7, Z = -11;
    private static final StagedMetrePatch.Bounds SUPPORT = new StagedMetrePatch.Bounds(X, Z, 2, 1);
    private static final ExhibitSelection.Resource SOURCE =
            new ExhibitSelection.Resource("independently-measured-rock", ExhibitSelection.Unit.SOLID_ROCK_VOLUME);
    private static final List<SpatialMetreMaterialLedger.Entry> ENTRIES =
            List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone", "sampled-substrate", 2, 2));

    public static void main(String[] args) {
        var dry = patch("original", -5.4, -2.2, 20);
        var bare = SpatialMetreMaterialLedger.forPatch(dry, ENTRIES);
        var bottom = SpatialMetreMaterialLedger.sampleDeposit(dry, "z-bottom", SOURCE,
                SpatialMetreMaterialLedger.DepositMaterial.CLAY, .25,
                (x, z) -> x == X ? -3.2 : dry.stagedHeight(x, z), 2);
        var first = SpatialMetreMaterialLedger.forPatch(dry, ENTRIES, List.of(bottom));
        var legacyEquivalent = SpatialMetreMaterialLedger.sampleDepositOnCurrent(dry, bare, "z-bottom", SOURCE,
                SpatialMetreMaterialLedger.DepositMaterial.CLAY, .25,
                (x, z) -> x == X ? -3.2 : dry.stagedHeight(x, z), 2);
        check(legacyEquivalent.geometryRelation().equals(bottom.geometryRelation()),
                "incremental sampling on bare substrate preserves the legacy geometry identity");
        var observed = new AtomicInteger();
        double[] tops = {1.75, -2.2};
        var top = SpatialMetreMaterialLedger.sampleDepositOnCurrent(dry, first, "a-top", SOURCE,
                SpatialMetreMaterialLedger.DepositMaterial.ANDESITE, .5,
                (x, z) -> { observed.incrementAndGet(); return tops[x - X]; }, 2);
        tops[0] = 99;
        var stack = SpatialMetreMaterialLedger.forPatch(dry, ENTRIES, List.of(top, bottom));
        check(observed.get() == 2, "incremental sampling measures every bounded column exactly once");
        var layers = stack.layersAt(X, Z);
        check(layers.size() == 2 && layers.get(0).depositId().equals("z-bottom")
                        && layers.get(1).depositId().equals("a-top"), "layers sort bottom-to-top rather than by identity");
        check(layers.get(0).material() == SpatialMetreMaterialLedger.DepositMaterial.CLAY
                        && layers.get(0).minY() == -5 && layers.get(0).maxY() == -4
                        && layers.get(1).material() == SpatialMetreMaterialLedger.DepositMaterial.ANDESITE
                        && layers.get(1).minY() == -3 && layers.get(1).maxY() == 1,
                "two explicit block proxies retain contiguous negative-coordinate intervals");
        check(stack.finalSurfaceY(dry, X, Z) == 1.75 && stack.finalSurfaceY(dry, X + 1, Z) == -2.2
                        && stack.layersAt(X + 1, Z).isEmpty(), "the frozen highest exact top is the final surface");
        var nativeColumn = new NativeMetreColumnSource.Column(stack.finalSurfaceY(dry, X, Z), 1,
                java.util.OptionalInt.empty(), "strata-fixture", "stage-only", -6, layers);
        check(nativeColumn.substrateTopY() == -6 && nativeColumn.deposits().equals(layers)
                        && nativeColumn.density(1) > 0 && nativeColumn.density(2) < 0,
                "both strata join the frozen substrate and pass native integer occupancy checks");
        check(bottom.bulkCubicMetres() == 2 && top.bulkCubicMetres() == 5
                        && bottom.solidCubicMetres() == 2 && top.solidCubicMetres() == 3
                        && stack.demand().get(SOURCE) == 5,
                "incremental demand measures only extra blocks and rounds each measured debit up");
        check(stack.ledger().snapshot().credited() == 0, "deposits never mint transport inventory");
        var reversed = SpatialMetreMaterialLedger.forPatch(dry, ENTRIES, List.of(bottom, top));
        check(stack.fingerprint().equals(reversed.fingerprint()) && layers.equals(reversed.layersAt(X, Z))
                        && stack.demand().equals(reversed.demand()), "input order cannot change strata or identity");
        var direct = new SpatialMetreMaterialLedger(dry.bounds(), dry.witness().patchFingerprint(), ENTRIES,
                List.of(top, bottom));
        check(direct.fingerprint().equals(stack.fingerprint()), "legacy constructor validates the actual measured substrate");
        rejects(() -> stack.layersAt(X - 1, Z), "Outside", "strata cannot extrapolate outside support");
        System.out.println("SPATIAL_METRE_STRATA_STACK_OK");

        verifyInvalidStacks(dry, first, stack, bottom, top);
        verifyRebind(dry, stack);
        verifyBudgetsAndBindings(dry, first, stack, bottom);
        System.out.println("SPATIAL_METRE_STRATA_TEST_OK");
    }

    private static void verifyInvalidStacks(StagedMetrePatch dry, SpatialMetreMaterialLedger first,
            SpatialMetreMaterialLedger stack, SpatialMetreMaterialLedger.DepositDebit bottom,
            SpatialMetreMaterialLedger.DepositDebit top) {
        var shortBottom = SpatialMetreMaterialLedger.sampleDeposit(dry, "short-bottom", SOURCE,
                SpatialMetreMaterialLedger.DepositMaterial.CLAY, 0,
                (x, z) -> x == X ? -4.1 : dry.stagedHeight(x, z), 2);
        var shortStack = SpatialMetreMaterialLedger.forPatch(dry, ENTRIES, List.of(shortBottom));
        var partialOverlap = SpatialMetreMaterialLedger.sampleDepositOnCurrent(dry, shortStack, "partial-overlap", SOURCE,
                SpatialMetreMaterialLedger.DepositMaterial.COBBLESTONE, 0,
                (x, z) -> x == X ? -2.1 : shortStack.finalSurfaceY(dry, x, z), 2);
        rejects(() -> SpatialMetreMaterialLedger.forPatch(dry, ENTRIES, List.of(bottom, partialOverlap)),
                "Overlapping", "partial three-dimensional overlap is rejected");
        rejects(() -> SpatialMetreMaterialLedger.forPatch(dry, ENTRIES, List.of(top)),
                "Gap", "omitting a required lower layer cannot create a floating first layer");
        rejects(() -> new SpatialMetreMaterialLedger(dry.bounds(), dry.witness().patchFingerprint(), ENTRIES, List.of(top)),
                "Gap", "the public constructor does not infer substrate from an incremental deposit base");
        var third = SpatialMetreMaterialLedger.sampleDepositOnCurrent(dry, stack, "third", SOURCE,
                SpatialMetreMaterialLedger.DepositMaterial.COARSE_DIRT, 0,
                (x, z) -> x == X ? 2.1 : stack.finalSurfaceY(dry, x, z), 2);
        rejects(() -> SpatialMetreMaterialLedger.forPatch(dry, ENTRIES, List.of(bottom, third)),
                "Gap", "missing an interior layer cannot leave a vertical gap");
        var three = SpatialMetreMaterialLedger.forPatch(dry, ENTRIES, List.of(third, top, bottom));
        check(three.layersAt(X, Z).size() == 3 && three.finalSurfaceY(dry, X, Z) == 2.1
                        && three.demand().get(SOURCE) == 6, "successive incremental stacks retain every funded layer");
        rejects(() -> SpatialMetreMaterialLedger.forPatch(dry, ENTRIES, List.of(bottom, bottom)),
                "Duplicate", "duplicate deposit evidence is rejected");
        rejects(() -> SpatialMetreMaterialLedger.sampleDepositOnCurrent(dry, first, "subfraction-lowering", SOURCE,
                SpatialMetreMaterialLedger.DepositMaterial.ANDESITE, 0,
                (x, z) -> x == X ? -3.21 : 0, 2), "Invalid final", "exact current surface cannot be lowered within one block");
        rejects(() -> SpatialMetreMaterialLedger.sampleDepositOnCurrent(dry, stack, "nonfinite", SOURCE,
                SpatialMetreMaterialLedger.DepositMaterial.CLAY, 0, (x, z) -> Double.NaN, 2),
                "Invalid final", "nonfinite incremental geometry is rejected");
        rejects(() -> SpatialMetreMaterialLedger.sampleDepositOnCurrent(dry, stack, "empty", SOURCE,
                SpatialMetreMaterialLedger.DepositMaterial.CLAY, 0, (x, z) -> stack.finalSurfaceY(dry, x, z), 2),
                "Empty", "unchanged surfaces cannot be debited");
        System.out.println("SPATIAL_METRE_STRATA_REJECTION_OK");
    }

    private static void verifyRebind(StagedMetrePatch dry, SpatialMetreMaterialLedger stack) {
        var cut = patch("bare-cell-cut", -5.4, -3.1, 20);
        var rebound = stack.rebindDry(dry, cut, 2);
        check(rebound.binds(cut) && !rebound.binds(dry) && !rebound.fingerprint().equals(stack.fingerprint()),
                "new dry evidence changes binding and ledger identity");
        check(rebound.layersAt(X, Z).equals(stack.layersAt(X, Z)) && rebound.finalSurfaceY(cut, X, Z) == 1.75
                        && rebound.finalSurfaceY(cut, X + 1, Z) == -3.1,
                "bare-cell cut preserves all occupied geometry and updates only bare final surface");
        check(rebound.entries().equals(stack.entries()) && rebound.demand().equals(stack.demand())
                        && rebound.ledger().snapshot().credited() == 0, "rebind preserves demand and creates no inventory");
        for (int i = 0; i < stack.deposits().size(); i++) {
            var before = stack.deposits().get(i); var after = rebound.deposits().get(i);
            check(before.geometryRelation().equals(after.geometryRelation()) && before.source().equals(after.source())
                            && before.bulkCubicMetres() == after.bulkCubicMetres()
                            && before.solidCubicMetres() == after.solidCubicMetres()
                            && before.voidFraction() == after.voidFraction(), "rebound deposit provenance and measurements are unchanged");
        }
        rejects(() -> SpatialMetreMaterialLedger.forPatch(cut, ENTRIES, stack.deposits()),
                "unbound", "old deposit binding cannot skip the conservative rebind operation");
        check(SpatialMetreMaterialLedger.forPatch(cut, ENTRIES, rebound.deposits()).fingerprint().equals(rebound.fingerprint()),
                "rebound deposit evidence is independently constructor-valid on the new substrate");
        check(stack.rebindDry(dry, dry, 2) == stack && rebound.rebindDry(cut, cut, 2) == rebound,
                "unchanged exact binding preserves object identity");
        var next = SpatialMetreMaterialLedger.sampleDepositOnCurrent(cut, rebound, "after-cut", SOURCE,
                SpatialMetreMaterialLedger.DepositMaterial.COARSE_DIRT, 0,
                (x, z) -> rebound.finalSurfaceY(cut, x, z) + 1, 2);
        var extended = SpatialMetreMaterialLedger.forPatch(cut, ENTRIES,
                List.of(rebound.deposits().get(0), next, rebound.deposits().get(1)));
        check(extended.layersAt(X, Z).size() == 3 && extended.layersAt(X + 1, Z).get(0).minY() == -3
                        && extended.demand().get(SOURCE) == 7, "new increments use rebound occupied and bare surfaces exactly");
        rejects(() -> stack.rebindDry(dry, patch("under-deposit-cut", -5.5, -2.2, 20), 2),
                "material surgery", "even a sub-block substrate cut beneath occupied material is rejected");
        rejects(() -> stack.rebindDry(dry, patch("uplift", -5.4, -2.1, 20), 2),
                "uplift", "bare substrate uplift cannot masquerade as rebinding");
        rejects(() -> stack.rebindDry(dry, patch("different-host", -5.4, -3.1, 21), 2),
                "original substrate hosts", "original host evidence cannot be replaced");
        var shifted = StagedMetrePatch.sampleFinalDry((x, z) -> new StagedMetrePatch.DryColumn(20, -5.4),
                "shifted", new StagedMetrePatch.Bounds(X + 1, Z, 2, 1), 2);
        rejects(() -> stack.rebindDry(dry, shifted, 2), "support", "support cannot move during a material rebind");
        var bare = SpatialMetreMaterialLedger.forPatch(dry, ENTRIES);
        check(bare.rebindDry(dry, cut, 2).finalSurfaceY(cut, X + 1, Z) == -3.1,
                "bare complete witnesses can bind further measured cuts");
        System.out.println("SPATIAL_METRE_STRATA_REBIND_OK");
    }

    private static void verifyBudgetsAndBindings(StagedMetrePatch dry, SpatialMetreMaterialLedger first,
            SpatialMetreMaterialLedger stack, SpatialMetreMaterialLedger.DepositDebit bottom) {
        var stale = patch("same-heights-different-evidence", -5.4, -2.2, 20);
        rejects(() -> SpatialMetreMaterialLedger.sampleDepositOnCurrent(stale, first, "stale", SOURCE,
                SpatialMetreMaterialLedger.DepositMaterial.CLAY, 0, (x, z) -> 2, 2),
                "exact current dry", "incremental sampling requires the exact original witness");
        rejects(() -> SpatialMetreMaterialLedger.forPatch(stale, ENTRIES, List.of(bottom)),
                "unbound", "same heights cannot substitute foreign dry evidence");
        rejects(() -> stack.finalSurfaceY(stale, X, Z), "exact dry", "final surface cannot use stale evidence");
        rejects(() -> stack.rebindDry(stale, dry, 2), "exact prior dry", "rebind requires exact prior binding");
        var calls = new AtomicInteger();
        rejects(() -> SpatialMetreMaterialLedger.sampleDepositOnCurrent(dry, stack, "over-budget", SOURCE,
                SpatialMetreMaterialLedger.DepositMaterial.CLAY, 0,
                (x, z) -> { calls.incrementAndGet(); return 3; }, 1), "budget", "incomplete support budget rejects sampling");
        check(calls.get() == 0, "budget rejects before geometry callback or partial sampling");
        rejects(() -> stack.rebindDry(dry, patch("budget-cut", -5.4, -3.1, 20), 1),
                "budget", "rebind must verify the whole support within budget");
        rejects(() -> stack.rebindDry(dry, dry, 0), "budget", "no-op rebind still requires a complete work budget");
        System.out.println("SPATIAL_METRE_STRATA_BINDING_BUDGET_OK");
    }

    private static StagedMetrePatch patch(String id, double occupied, double bare, double host) {
        return StagedMetrePatch.sampleFinalDry((x, z) -> new StagedMetrePatch.DryColumn(host, x == X ? occupied : bare),
                id, SUPPORT, 2);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void rejects(Runnable action, String evidence, String message) {
        try { action.run(); } catch (IllegalArgumentException expected) {
            check(expected.getMessage().contains(evidence), message + ": " + expected.getMessage());
            return;
        }
        throw new AssertionError(message);
    }
}
