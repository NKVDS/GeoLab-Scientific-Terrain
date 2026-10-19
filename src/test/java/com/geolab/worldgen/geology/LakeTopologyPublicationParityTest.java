package com.geolab.worldgen.geology;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.metre.MetreGenerationEvents;
import com.geolab.worldgen.metre.PlanningIntegerFieldMemo;
import com.geolab.worldgen.metre.SpatialMetrePlanCompiler;
import com.geolab.worldgen.metre.StagedMetreHydrology;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.natural.NaturalExtensionRegistry;
import com.geolab.worldgen.natural.NaturalMetrePlanSource;
import com.geolab.worldgen.natural.RegionalAlpinePlanSource;
import com.geolab.worldgen.natural.RegionalTerrainValidator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/** Complete-region OFF/ON identities; snapshots retain receipts, never terrain arrays. */
public final class LakeTopologyPublicationParityTest {
    private static String property = "geolab.lakeTopologyPrefilter";
    private static String marker = "LAKE_TOPOLOGY";
    private record Candidate(String slot, String alternative, StagedMetrePatch.Bounds bounds,
            StagedMetrePatch.Witness dry, String materials, String lineage,
            StagedMetreHydrology.Witness water) {}
    private record Snapshot(String world, String common, List<SpatialMetrePlanCompiler.Parent> parents,
            Map<String, String> plans, List<Candidate> candidates, ExhibitSelection.Contract contract,
            ExhibitSelection.Result selection, String approval, String selectedHistory,
            Map<String, RegionalTerrainValidator.Audit> audits, RegionalTerrainValidator.Composition composition,
            List<String> withheld, List<String> lakeClosures, Object planningReport) {}
    private static int checks,pairs;
    private static void check(boolean condition, String detail) {
        checks++;
        if (!condition) throw new AssertionError(detail);
    }
    private static Snapshot snapshot(long seed, NaturalMetrePlanSource.RegionKey region,
            ScientificGenerationOptions options, boolean enabled) {
        System.setProperty(property, Boolean.toString(enabled));
        var diagnostic = new RegionalAlpinePlanSource(options).diagnose(seed, region);
        var prepared = diagnostic.prepared();
        var compiled = prepared.frozen().compile(prepared.candidates());
        check(compiled.result().status() == ExhibitSelection.Status.FEASIBLE_FOR_POOL, "Publication refused");
        var read = compiled.provider().consume(compiled.world(), compiled.contract());
        var approved = read.plan().orElseThrow();
        var candidates = prepared.candidates().stream().map(g -> new Candidate(g.slotId(), g.alternativeId(),
                g.dry().bounds(), g.dry().witness(), g.materials().fingerprint(), g.lineage().fingerprint(),
                g.water() == null ? null : g.water().witness())).toList();
        check(candidates.size() == 8, "Incomplete physical domains");
        check(PlanningIntegerFieldMemo.globalRetainedBytes() == 0
                && PlanningIntegerFieldMemo.globalActiveScopes() == 0, "Planning memo scope leaked");
        return new Snapshot(compiled.world().fingerprint(), prepared.frozen().commonEnvironment().orElseThrow().fingerprint(),
                prepared.frozen().parents(), new TreeMap<>(prepared.frozen().planIds()), candidates,
                compiled.contract(), compiled.result(), approved.approvalFingerprint(),
                compiled.eventTree().map(MetreGenerationEvents.Lineage::fingerprint).orElseThrow(),
                new TreeMap<>(diagnostic.selectedAudits()), diagnostic.composition(), diagnostic.withheld(),
                diagnostic.lakeClosures().stream().map(c -> c.fingerprint()).toList(), diagnostic.planningReport());
    }
    private static void compare(long seed, NaturalMetrePlanSource.RegionKey region,
            ScientificGenerationOptions options) {
        var off = snapshot(seed, region, options, false);
        var on = snapshot(seed, region, options, true);
        // Individual receipt comparisons make a mismatch localizable; equality is structural,
        // including all observed candidates, not just the final selected block hashes.
        check(off.candidates().equals(on.candidates()), "Candidate witnesses/lineage changed at " + region);
        check(off.contract().equals(on.contract()), "Material stock/demand/selection contract changed at " + region);
        check(off.audits().equals(on.audits()), "Scientific audits changed at " + region);
        check(off.lakeClosures().equals(on.lakeClosures()), "Lake source/receiver closure changed at " + region);
        check(Objects.equals(off, on), "Frozen/approved regional publication changed at " + region);
        pairs++;
        System.out.println(marker + "_REGION_PARITY_OK seed=" + seed + " region=" + region
                + " profile=" + options.fingerprint() + " candidates=" + off.candidates().size()
                + " closures=" + off.lakeClosures().size() + " approval=" + off.approval());
    }
    public static void main(String[] args) {
        if(args.length == 1 && args[0].equals("uncached-height")) {
            property = "geolab.uncachedHeightProjection"; marker = "UNCACHED_HEIGHT";
        } else if(args.length == 1 && args[0].equals("compiled-topology")) {
            property = "geolab.compiledCatchmentTopology"; marker = "COMPILED_TOPOLOGY";
        } else if(args.length == 1 && args[0].equals("property-program")) {
            property = "geolab.planningGeologicalPropertyProgram"; marker = "GEOLOGICAL_PROPERTY_PROGRAM";
        } else if(args.length != 0) throw new IllegalArgumentException("Unknown publication parity mode");
        var original = System.getProperty(property);
        checks = 0; pairs=0;
        try {
            var defaults = NaturalExtensionRegistry.defaults();
            var current = ScientificGenerationOptions.regionalAlpineRemediation(
                    defaults.naturalSelections(), defaults.definitionsFingerprint());
            // These are all owner regions observed by the cold (56,24) engine trial,
            // including bootstrap and dependency/prefetch owners outside its targets.
            for (var region : List.of(new NaturalMetrePlanSource.RegionKey(0, 0),
                    new NaturalMetrePlanSource.RegionKey(-1, 0), new NaturalMetrePlanSource.RegionKey(1, 0),
                    new NaturalMetrePlanSource.RegionKey(0, 1), new NaturalMetrePlanSource.RegionKey(1, 1)))
                compare(73, region, current);
            if(marker.equals("GEOLOGICAL_PROPERTY_PROGRAM"))for(long seed:new long[]{72,74,75})
                compare(seed,new NaturalMetrePlanSource.RegionKey(0,0),current);
            // The earlier non-remediation route provides a positive, source-funded lake case.
            var modules = new TreeMap<String, ScientificGenerationOptions.ModuleSelection>();
            for (var m : List.of(ScientificGenerationOptions.Module.ANCIENT_ICE,
                    ScientificGenerationOptions.Module.DEBRIS, ScientificGenerationOptions.Module.LAKES,
                    ScientificGenerationOptions.Module.FLUVIAL))
                modules.put(ScientificGenerationOptions.moduleId(m), ScientificGenerationOptions.ModuleSelection.defaults());
            var registry = NaturalExtensionRegistry.regionalAlpineOptions(modules);
            var lakeOptions = ScientificGenerationOptions.regionalAlpineMaterials(modules, registry.definitionsFingerprint());
            var off = snapshot(73, new NaturalMetrePlanSource.RegionKey(0, 0), lakeOptions, false);
            var on = snapshot(73, new NaturalMetrePlanSource.RegionKey(0, 0), lakeOptions, true);
            check(!off.lakeClosures().isEmpty(), "Positive lake publication case never executed");
            check(off.equals(on), "Positive source-funded lake publication changed");
            pairs++;
            System.out.println(marker + "_PUBLICATION_PARITY_OK checks=" + checks
                    + " pairs="+pairs+" positive_closures=" + off.lakeClosures().size() + " actual_game=false");
        } finally {
            if (original == null) System.clearProperty(property);
            else System.setProperty(property, original);
            property = "geolab.lakeTopologyPrefilter"; marker = "LAKE_TOPOLOGY";
        }
    }
}
