package com.geolab.worldgen;

import com.geolab.worldgen.contract.*;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.metre.SpatialMetrePlanCompiler;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Binds existing exact local receipts; it never certifies unimplemented global geography. */
public final class ApprovedTerrainContract {
    private ApprovedTerrainContract() {}

    public static FrozenTerrainPlan fromRegionalCompilation(ResolvedRecipe recipe, SpatialMetrePlanCompiler.Frozen frozen,
            SpatialMetrePlanCompiler.Compilation compilation, String approval) {
        if (recipe.scope() != WorldScope.REGIONAL_ALPINE || recipe.seed() != compilation.world().selectionRecipe().seed()
                || compilation.result().status() != ExhibitSelection.Status.FEASIBLE_FOR_POOL)
            throw new IllegalArgumentException("Exact regional compilation required");
        var read = compilation.provider().consume(compilation.world(), compilation.contract());
        if (!read.plan().orElseThrow().approvalFingerprint().equals(approval))
            throw new IllegalStateException("Terrain contract approval mismatch");
        var common = frozen.commonEnvironment().orElseThrow();
        var archetype = new TerrainArchetype("geolab:regional-alpine", recipe.algorithmVersion(), "regional-alpine",
                EnumSet.of(PlanningLayer.L1, PlanningLayer.L2, PlanningLayer.L3, PlanningLayer.L4, PlanningLayer.L5),
                Set.of(recipe.legacyProfile()), Set.of("local-evidence-only"));
        var registry = new ArchetypeRegistry(List.of(archetype));
        String domain = compilation.world().fingerprint();
        // Every fact is a reference to a scoped receipt, not a claim that an entire
        // planning layer or cross-region boundary has been implemented.
        var selected = compilation.bindings().stream().map(binding ->
                binding.planId() + "/" + binding.dry().witness().patchFingerprint() + "/"
                + binding.materials().fingerprint() + "/"
                + (binding.hydrology() == null ? "dry" : binding.hydrology().witness().fingerprint())).toList();
        var facts = new WorldFacts(List.of(
                fact("regional-host", PlanningLayer.L5, domain, common.fingerprint()),
                fact("regional-context", PlanningLayer.L4, domain, common.lineage().fingerprint()),
                fact("regional-parent", PlanningLayer.L3, domain, compilation.world().fingerprint()),
                fact("selected-local-geometries", PlanningLayer.L2, domain, selected.toString()),
                fact("exact-column-approval", PlanningLayer.L1, domain, approval)));
        var boundary = new BoundaryContract("local-publication-support", "native-spatial-compiler", PlanningLayer.L3,
                domain, approval, "native-receipt-adapter-v1", BoundaryContract.Status.SATISFIED,
                Map.of("scope", "selected-bounded-support-only", "common-parent", common.fingerprint(),
                        "supports", compilation.bindings().stream().map(binding -> binding.dry().bounds().toString()).toList().toString()));
        var candidate = Candidate.of(domain, registry.forLegacyProfile(recipe.legacyProfile()).orElseThrow(),
                recipe.fingerprint(), DetectorPhase.D4_EXACT, facts, List.of(boundary));
        return FrozenTerrainPlan.freeze(recipe, candidate, GateResult.forCandidate(candidate, GateResult.Outcome.PASS, List.of()));
    }

    private static WorldFacts.Fact fact(String key, PlanningLayer layer, String domain, String receipt) {
        return new WorldFacts.Fact(key, "native-spatial-compiler", layer, domain, "current-local-publication",
                "native-receipt-adapter-v1", "receipt-fingerprint-reference", WorldFacts.Status.PRESENT, Optional.of(receipt));
    }
}
