package com.geolab.worldgen;

import java.util.Set;
import com.geolab.worldgen.exhibit.ExhibitSelection;

/** Focused regional addressing and compilation checks for the production V4 seed adapter. */
public final class SeededV4PlanSourceTest {
    public static void main(String[] args) {
        var source = new SeededV4PlanSource();
        var negative = SeededV4PlanSource.regionAt(-1025, -513);
        check(negative.equals(new SeededV4PlanSource.RegionKey(-1, -1)),
                "negative coordinates use floor division");
        var negativeSupport = SeededV4PlanSource.support(negative);
        check(contains(negativeSupport, -1025, -513), "negative region support covers its global coordinate");

        var first = source.prepare(41L, new SeededV4PlanSource.RegionKey(0, 0));
        var second = source.prepare(41L, negative);
        check(contains(first.frozen().parents().get(0).support(), -1024, -512),
                "origin-region support covers its global coordinate");
        check(!first.frozen().parents().get(0).support().equals(negativeSupport),
                "different region keys have different supports");
        check(!first.candidates().get(0).dry().witness().patchFingerprint().equals(
                        second.candidates().get(0).dry().witness().patchFingerprint()),
                "different regions produce different global geometry");
        check(first.candidates().size() == 10 && second.candidates().size() == 10,
                "each frozen region has ten slots");
        check(first.frozen().compile(first.candidates()).result().status() == ExhibitSelection.Status.FEASIBLE_FOR_POOL,
                "first region compiles feasibly");
        check(second.frozen().compile(second.candidates()).result().status() == ExhibitSelection.Status.FEASIBLE_FOR_POOL,
                "negative region compiles feasibly");
        var otherSeed = new SeededV4PlanSource().prepare(42L);
        var delivered = java.util.stream.Stream.of(first, second, otherSeed)
                .flatMap(p -> p.candidates().stream()).toList();
        for (var stage : java.util.List.of(
                com.geolab.worldgen.metre.MetreGenerationEvents.Stage.VALLEY,
                com.geolab.worldgen.metre.MetreGenerationEvents.Stage.CIRQUES,
                com.geolab.worldgen.metre.MetreGenerationEvents.Stage.CROWN,
                com.geolab.worldgen.metre.MetreGenerationEvents.Stage.RIDGE,
                com.geolab.worldgen.metre.MetreGenerationEvents.Stage.GLACIAL_TRANSPORT,
                com.geolab.worldgen.metre.MetreGenerationEvents.Stage.DETACHMENT)) {
            check(delivered.stream().anyMatch(c -> c.lineage().contains(stage)),
                    "final candidates retain delivered " + stage);
        }
        check(delivered.stream().anyMatch(c -> !c.materials().deposits().isEmpty()),
                "actual solid compiler deposits survive into final candidates");
        check(delivered.stream().anyMatch(c -> c.water() != null
                        && c.water().witness().quantizedWaterBlocks() > 0
                        && c.water().witness().surfaceOutflow() > 0),
                "steady runoff produces actual quantized overflowing lakes");
        check(!first.peakRidges().isEmpty(), "compiled native peak context reaches publication preparation");
        check(first.frozen().commonEnvironment().orElseThrow().height(0, 0)
                        != otherSeed.frozen().commonEnvironment().orElseThrow().height(0, 0),
                "different seeds change physical terrain, not just identity");
        var replay = new SeededV4PlanSource().prepare(41L);
        check(first.frozen().world().fingerprint().equals(replay.frozen().world().fingerprint()),
                "reconstruction preserves the frozen recipe");
        for (int i = 0; i < first.candidates().size(); i++) {
            var a = first.candidates().get(i);
            var b = replay.candidates().get(i);
            check(a.dry().witness().patchFingerprint().equals(b.dry().witness().patchFingerprint())
                            && a.materials().fingerprint().equals(b.materials().fingerprint()),
                    "reconstruction preserves dry geometry and materials");
            check((a.water() == null && b.water() == null) || (a.water() != null && b.water() != null
                            && a.water().witness().fingerprint().equals(b.water().witness().fingerprint())),
                    "reconstruction preserves water");
        }

        var defaults = ScientificGenerationOptions.defaultOptions();
        check(ScientificGenerationOptions.fromProfile(defaults.profile()).fingerprint().equals(defaults.fingerprint()),
                "default profile preserves its options fingerprint");
        var disabled = new ScientificGenerationOptions(4, Set.of());
        check(ScientificGenerationOptions.fromProfile(disabled.profile()).enabled().isEmpty(),
                "all-disabled options round-trip through the profile");
        var bare = new SeededV4PlanSource(disabled).prepare(41L);
        check(bare.candidates().stream().allMatch(c -> c.water() == null && c.materials().deposits().isEmpty()),
                "disabled modules cannot emit water or deposits");
        check(bare.frozen().compile(bare.candidates()).result().status() == ExhibitSelection.Status.FEASIBLE_FOR_POOL,
                "zero-erosion flat regions compile without an exhibit quota");
        check(!bare.frozen().world().fingerprint().equals(first.frozen().world().fingerprint()),
                "options belong to saved recipe identity");
        System.out.println("SEEDED_V4_PLAN_SOURCE_OK");
    }

    private static boolean contains(com.geolab.worldgen.metre.StagedMetrePatch.Bounds b, int x, int z) {
        return x >= b.minX() && z >= b.minZ()
                && x < (long) b.minX() + b.width() && z < (long) b.minZ() + b.depth();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
