package com.geolab.worldgen.natural;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.contract.*;
import com.geolab.worldgen.metre.StagedMetrePatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Compatibility adapter: admission precedes the existing exact physical compiler. */
public final class RegionalRecipeCompiler {
    public static final String HISTORY = "regional-history";
    public static final String SETTLED = "settled-domains";
    public static final String PARENT_WATER = "parent-water";
    public static final String FINAL_DOMAINS = "final-domains";
    public static final String FROZEN = "frozen-program";
    public record Report(ResolvedRecipe recipe, PlanningWorkGraph.Counts counts,
                         List<PlanningWorkGraph.TraceEntry> trace) {
        public Report { trace = List.copyOf(trace); }
        public boolean staged() { return trace.stream().anyMatch(entry -> entry.id().equals(FROZEN)); }
        public String route() {
            if (!staged()) throw new IllegalStateException("Regional preparation has no frozen program");
            return recipe.legacyProfile().equals(ScientificGenerationOptions.REGIONAL_ALPINE_MODEL)
                    || recipe.legacyProfile().equals(ScientificGenerationOptions.REGIONAL_ALPINE_WATER_MODEL)
                    ? "regional-legacy-staged" : "regional-lake-materials-staged";
        }
    }
    private RegionalRecipeCompiler() {}

    public static ResolvedRecipe resolve(ScientificGenerationOptions options, long seed) {
        if (!options.isRegionalAlpine()) throw new IllegalArgumentException("Regional saved declaration required");
        var selections = new TreeMap<String, String>();
        options.naturalSelections().forEach((id, selection) -> selections.put(id, selection.toString()));
        return new ResolvedRecipe(options.planningScope(), seed, options.modelId(), options.modelId(), selections,
                Map.of("saved-profile-fingerprint", options.fingerprint(), "definitions", options.definitionsFingerprint()),
                options.activationProfile());
    }

    public static RegionalAlpinePlanSource.Diagnostics prepare(ScientificGenerationOptions options, long seed,
            NaturalMetrePlanSource.RegionKey region) {
        var recipe = resolve(options, seed);
        // Computing the support also rejects overflowing global coordinates before any host survey.
        var support = NaturalMetrePlanSource.support(region);
        long columns = Math.multiplyExact((long) support.width(), support.depth());
        // Every regional saved declaration now enters a typed pipeline. V1/V2
        // use RegionalLegacyPlanSource; V3/materials retain the existing lake
        // pipeline. No regional route is represented by an opaque supplier.
        var pipeline = new RegionalPreparationRouter(options, seed, region);
        var components = new ArrayList<PlanningWorkGraph.Component>();
        components.add(component("saved-recipe", PlanningLayer.L5, DetectorPhase.D1_COARSE, List.of(), 1, ignored -> recipe));
        components.add(component("regional-support", PlanningLayer.L4, DetectorPhase.D1_COARSE,
                List.of("saved-recipe"), 1, ignored -> support));
        components.add(component("physical-domains", PlanningLayer.L3, DetectorPhase.D2_TOPOLOGY,
                List.of("regional-support"), 1, ignored -> NaturalMetrePlanSource.observationWindows(region)));
        var selectedInputs = new ArrayList<String>();
        // These are saved control facts, not assertions that an optional process succeeded.
        // Unselected controls and their dependencies are absent from the execution graph.
        for (var module : ScientificGenerationOptions.Module.values()) {
            String id = "selection/" + ScientificGenerationOptions.moduleId(module);
            components.add(component(id, PlanningLayer.L2, DetectorPhase.D2_TOPOLOGY, List.of("saved-recipe"), 1,
                    ignored -> options.naturalSelections().getOrDefault(ScientificGenerationOptions.moduleId(module),
                            ScientificGenerationOptions.ModuleSelection.defaults())));
            if (options.enabled(module)) selectedInputs.add(id);
        }
        // Each provider consumes the previous immutable product and runs once.
        var historyDependencies = new ArrayList<String>(List.of("physical-domains"));
        historyDependencies.addAll(selectedInputs);
        components.add(component(HISTORY, PlanningLayer.L4, DetectorPhase.D3_PHYSICS,
                historyDependencies, 1, ignored -> pipeline.prepareParent()));
        components.add(component(SETTLED, PlanningLayer.L3, DetectorPhase.D3_PHYSICS,
                List.of(HISTORY), 1, values -> pipeline.settleDomains(values.get(HISTORY))));
        components.add(component(PARENT_WATER, PlanningLayer.L3, DetectorPhase.D3_PHYSICS,
                List.of(SETTLED), 1, values -> pipeline.compileParentWater(values.get(SETTLED))));
        components.add(component(FINAL_DOMAINS, PlanningLayer.L2, DetectorPhase.D4_EXACT,
                List.of(PARENT_WATER), 1, values -> pipeline.composeFinalDomains(values.get(PARENT_WATER))));
        components.add(component(FROZEN, PlanningLayer.L1, DetectorPhase.D5_FREEZE,
                List.of(FINAL_DOMAINS), columns, values -> pipeline.freezeRegional(values.get(FINAL_DOMAINS))));
        var gates = List.of(
                new PlanningWorkGraph.Gate("saved-declaration", DetectorPhase.D0_BUDGET, ignored -> {
                    NaturalExtensionRegistry.requireDefinitions(options, NaturalExtensionRegistry.registry());
                    return recipe.activation().active(PlanningLayer.L5)
                            ? PlanningWorkGraph.Verdict.pass() : PlanningWorkGraph.Verdict.unknown("Required regional parent layer absent");
                }),
                new PlanningWorkGraph.Gate("complete-support", DetectorPhase.D2_TOPOLOGY, ignored ->
                        support.width() > 0 && support.depth() > 0 && columns <= 2_097_152
                                ? PlanningWorkGraph.Verdict.pass() : PlanningWorkGraph.Verdict.unknown("Complete regional support exceeds work budget")),
                new PlanningWorkGraph.Gate("exact-regional-receipts", DetectorPhase.D4_EXACT, List.of(FINAL_DOMAINS), values -> {
                    var domains = values.get(FINAL_DOMAINS);
                    Map<String, RegionalTerrainValidator.Audit> audits;
                    boolean selected;
                    if (domains instanceof RegionalLakePlanSource.FinalDomains lake) {
                        audits = lake.audits(); selected = !lake.selected().isEmpty();
                    } else if (domains instanceof RegionalLegacyPlanSource.FinalDomains legacy) {
                        audits = legacy.audits(); selected = !legacy.selected().isEmpty();
                    } else {
                        return PlanningWorkGraph.Verdict.unknown("Exact regional domains have no recognized route");
                    }
                    if (!selected || audits.isEmpty() || audits.values().stream().anyMatch(audit -> !audit.accepted()))
                        return PlanningWorkGraph.Verdict.unknown("An exact staged regional obligation is unresolved");
                    return PlanningWorkGraph.Verdict.pass();
                }),
                new PlanningWorkGraph.Gate("frozen-identity", DetectorPhase.D5_FREEZE, List.of(FROZEN), values -> {
                    var diagnostic = (RegionalAlpinePlanSource.Diagnostics) values.get(FROZEN);
                    if (diagnostic == null) return PlanningWorkGraph.Verdict.unknown("No frozen regional preparation");
                    var prepared = diagnostic.prepared();
                    var common = prepared.frozen().commonEnvironment().orElseThrow();
                    if (common.seed() != seed || prepared.frozen().world().selectionRecipe().seed() != seed)
                        return PlanningWorkGraph.Verdict.reject("Frozen regional seed changed");
                    for (var candidate : prepared.candidates()) {
                        common.requireSupport(candidate.dry().bounds());
                        if (!contains(support, candidate.dry().bounds())) return PlanningWorkGraph.Verdict.reject("Candidate escaped declared region");
                    }
                    return PlanningWorkGraph.Verdict.pass();
                }));
        var graph = new PlanningWorkGraph(components, gates);
        var activation = graph.activate(recipe.activation(), List.of(FROZEN), new PlanningWorkGraph.Limits(32, 2_097_168));
        var execution = graph.execute(activation);
        if (!execution.publishable()) throw new NaturalMetrePlanSource.PublicationFailure(
                com.geolab.worldgen.exhibit.ExhibitSelection.Status.SEARCH_EXHAUSTED_UNKNOWN, execution.verdict().reasons());
        var diagnostic = (RegionalAlpinePlanSource.Diagnostics) execution.values().get(FROZEN);
        return diagnostic.withPlanningReport(new Report(recipe, execution.counts(), execution.trace()));
    }

    private static PlanningWorkGraph.Component component(String id, PlanningLayer layer, DetectorPhase phase,
            List<String> dependencies, long work, PlanningWorkGraph.Work provider) {
        return new PlanningWorkGraph.Component(id, layer, phase, dependencies, LayerAvailability.ACTIVE, work, provider);
    }

    private static boolean contains(StagedMetrePatch.Bounds outer, StagedMetrePatch.Bounds inner) {
        return inner.minX() >= outer.minX() && inner.minZ() >= outer.minZ()
                && (long) inner.minX() + inner.width() <= (long) outer.minX() + outer.width()
                && (long) inner.minZ() + inner.depth() <= (long) outer.minZ() + outer.depth();
    }

    /** Erased routing boundary keeps the work graph independent of route-specific products. */
    private static final class RegionalPreparationRouter {
        private final RegionalLakePlanSource.Pipeline lake;
        private final RegionalLegacyPlanSource.Pipeline legacy;

        RegionalPreparationRouter(ScientificGenerationOptions options, long seed,
                NaturalMetrePlanSource.RegionKey region) {
            if (options.isRegionalAlpineLake() || options.isRegionalAlpineMaterials()) {
                lake = new RegionalLakePlanSource(options).pipeline(seed, region);
                legacy = null;
            } else {
                lake = null;
                legacy = new RegionalLegacyPlanSource(options).pipeline(seed, region);
            }
        }

        Object prepareParent() { return lake != null ? lake.prepareParent() : legacy.prepareParent(); }
        Object settleDomains(Object value) {
            return lake != null ? lake.settleDomains((RegionalLakePlanSource.ParentInputs) value)
                    : legacy.settleDomains((RegionalLegacyPlanSource.ParentInputs) value);
        }
        Object compileParentWater(Object value) {
            return lake != null ? lake.compileParentWater((RegionalLakePlanSource.SettledDomains) value)
                    : legacy.compileParentWater((RegionalLegacyPlanSource.SettledDomains) value);
        }
        Object composeFinalDomains(Object value) {
            return lake != null ? lake.composeFinalDomains((RegionalLakePlanSource.ParentWater) value)
                    : legacy.composeFinalDomains((RegionalLegacyPlanSource.ParentWater) value);
        }
        RegionalAlpinePlanSource.Diagnostics freezeRegional(Object value) {
            return lake != null ? lake.freezeRegional((RegionalLakePlanSource.FinalDomains) value)
                    : legacy.freezeRegional((RegionalLegacyPlanSource.FinalDomains) value);
        }
    }
}
