package com.geolab.worldgen.natural;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.metre.MetreGenerationEvents;
import com.geolab.worldgen.metre.SpatialMetrePlanCompiler;
import com.geolab.worldgen.metre.StagedMetreHydrology;
import com.geolab.worldgen.metre.StagedMetrePatch;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Unmodified executors are the oracle; no shared staged helper constructs expectations. */
public final class RegionalLegacyParityTest {
    private record Candidate(String slot, String alternative, StagedMetrePatch.Bounds bounds,
            StagedMetrePatch.Witness dry, String material, String lineage, StagedMetreHydrology.Witness water) {}
    private record Snapshot(String world, String common, List<SpatialMetrePlanCompiler.Parent> parents,
            Map<String, String> plans, List<Candidate> candidates, ExhibitSelection.Contract contract,
            ExhibitSelection.Result result, String approval, String history,
            Map<String, RegionalTerrainValidator.Audit> audits, RegionalTerrainValidator.Composition composition,
            List<String> withheld) {}

    private static Snapshot snapshot(RegionalAlpinePlanSource.Diagnostics diagnostic) {
        var p = diagnostic.prepared();
        var c = p.frozen().compile(p.candidates());
        if (c.result().status() != ExhibitSelection.Status.FEASIBLE_FOR_POOL)
            throw new AssertionError("Publication refused: " + c.result().status());
        return new Snapshot(c.world().fingerprint(), p.frozen().commonEnvironment().orElseThrow().fingerprint(),
                p.frozen().parents(), new TreeMap<>(p.frozen().planIds()),
                p.candidates().stream().map(g -> new Candidate(g.slotId(), g.alternativeId(), g.dry().bounds(),
                        g.dry().witness(), g.materials().fingerprint(), g.lineage().fingerprint(),
                        g.water() == null ? null : g.water().witness())).toList(),
                c.contract(), c.result(), c.provider().plan().approvalFingerprint(),
                c.eventTree().map(MetreGenerationEvents.Lineage::fingerprint).orElseThrow(),
                new TreeMap<>(diagnostic.selectedAudits()), diagnostic.composition(), diagnostic.withheld());
    }

    private static void compare(long seed, NaturalMetrePlanSource.RegionKey region,
            ScientificGenerationOptions options, boolean requireWater) {
        var source = new RegionalAlpinePlanSource(options);
        var before = snapshot(source.evaluate(seed, region));
        var diagnostic = source.diagnose(seed, region);
        var after = snapshot(diagnostic);
        require(before.candidates().equals(after.candidates()), "candidate geometry/material/lineage/water");
        require(before.audits().equals(after.audits()), "scientific receipts");
        require(before.withheld().equals(after.withheld()), "failure/reason order");
        require(before.parents().equals(after.parents()), "parent metadata");
        require(before.equals(after), "frozen world/contract/approval/selection/history");
        if (requireWater) require(after.candidates().stream().anyMatch(c -> c.water() != null), "positive water fixture");
        require(diagnostic.planningReport().staged(), "staged executor was not exercised");
        System.out.println("LEGACY_PARITY_OK model=" + options.modelId() + " seed=" + seed + " region=" + region
                + " candidates=" + after.candidates().size() + " water="
                + after.candidates().stream().filter(c -> c.water() != null).count() + " actual_game=false");
    }

    public static void main(String[] args) {
        var empty = NaturalExtensionRegistry.regionalAlpineOptions(Map.of());
        var dryV2 = ScientificGenerationOptions.regionalAlpineWater(empty.naturalSelections(), empty.definitionsFingerprint());
        for (var options : List.of(empty, dryV2)) {
            compare(73, new NaturalMetrePlanSource.RegionKey(0, 0), options, false);
            compare(440088799599254137L, new NaturalMetrePlanSource.RegionKey(-1, -1), options, false);
        }
        var river = NaturalExtensionRegistry.regionalAlpineOptions(
                Map.of("geolab:fluvial", ScientificGenerationOptions.ModuleSelection.defaults()));
        compare(440088799599254137L, new NaturalMetrePlanSource.RegionKey(0, 0),
                ScientificGenerationOptions.regionalAlpineWater(river.naturalSelections(), river.definitionsFingerprint()), true);
        var defaults = NaturalExtensionRegistry.regionalAlpineDefaults();
        compare(440088799599254137L, new NaturalMetrePlanSource.RegionKey(0, 0),
                ScientificGenerationOptions.regionalAlpine(defaults.naturalSelections(), defaults.definitionsFingerprint()), false);
        compare(440088799599254137L, new NaturalMetrePlanSource.RegionKey(0, 0),
                ScientificGenerationOptions.regionalAlpineWater(defaults.naturalSelections(), defaults.definitionsFingerprint()), true);
        System.out.println("LEGACY_PARITY_COMPLETE pairs=7 actual_game=false");
    }

    private static void require(boolean condition, String label) {
        if (!condition) throw new AssertionError("Legacy staged drift: " + label);
    }
}
