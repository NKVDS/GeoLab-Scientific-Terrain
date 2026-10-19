package com.geolab.worldgen.contract;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Dependency-free test entry point; assertions do not depend on JVM -ea. */
public final class ArchitectureContractsTest {
    private static int assertions;

    public static void main(String[] args) {
        activation();
        check(DetectorPhase.values().length == 6, "six detector phases");
        for (int i = 0; i < 6; i++) check(DetectorPhase.values()[i].ordinalValue() == i, "explicit D" + i);
        fingerprints();
        registry();
        freezing();
        System.out.println("ARCHITECTURE_CONTRACTS_OK assertions=" + assertions
                + " scope=contracts_only legacy_generation=unchanged");
    }

    private static void activation() {
        ActivationProfile regional = ActivationProfile.forScope(WorldScope.REGIONAL_ALPINE);
        check(regional.layers().size() == 7, "all layer states are explicit");
        for (PlanningLayer layer : PlanningLayer.values()) {
            check(regional.state(layer) == (layer.number() <= 5 ? LayerAvailability.ACTIVE
                    : LayerAvailability.UNAVAILABLE), "regional " + layer);
            check(ActivationProfile.forScope(WorldScope.GLOBAL).active(layer), "global " + layer);
        }
        check(ActivationProfile.fromSavedDeclaration("regional_alpine", "Legacy.MixedCase-v3")
                .declaredProfile().equals("Legacy.MixedCase-v3"), "legacy declaration preserved");
        rejects(UnsupportedOperationException.class, () -> regional.layers().clear());
        EnumMap<PlanningLayer, LayerAvailability> states = new EnumMap<>(regional.layers());
        states.put(PlanningLayer.L3, LayerAvailability.UNKNOWN);
        ActivationProfile resolved = ActivationProfile.resolved(WorldScope.REGIONAL_ALPINE, "old", states);
        states.put(PlanningLayer.L3, LayerAvailability.ACTIVE);
        check(resolved.state(PlanningLayer.L3) == LayerAvailability.UNKNOWN && !resolved.active(PlanningLayer.L3),
                "unknown retained independently from unavailable");
        states.remove(PlanningLayer.L7);
        rejects(IllegalArgumentException.class, () -> ActivationProfile.resolved(WorldScope.REGIONAL_ALPINE, "old", states));
        states.put(PlanningLayer.L7, LayerAvailability.ACTIVE);
        rejects(IllegalArgumentException.class, () -> ActivationProfile.resolved(WorldScope.REGIONAL_ALPINE, "old", states));
        rejects(IllegalArgumentException.class, () -> WorldScope.fromId("full_world_typo"));
    }

    private static void fingerprints() {
        Map<String, String> first = new LinkedHashMap<>();
        first.put("hydrology", "v2"); first.put("geology", "v1");
        Map<String, String> second = new LinkedHashMap<>();
        second.put("geology", "v1"); second.put("hydrology", "v2");
        ResolvedRecipe a = recipe(WorldScope.REGIONAL_ALPINE, "old", first, Map.of("epoch", "present"));
        ResolvedRecipe b = recipe(WorldScope.REGIONAL_ALPINE, "old", second, Map.of("epoch", "present"));
        check(a.fingerprint().equals(b.fingerprint()), "map order independent");
        check(a.equals(b), "resolved recipe value equality");
        first.put("other", "mutated");
        check(a.modules().size() == 2, "defensive recipe copy");
        rejects(UnsupportedOperationException.class, () -> a.modules().clear());
        rejects(UnsupportedOperationException.class, () -> a.options().clear());
        check(!a.fingerprint().equals(recipe(WorldScope.GLOBAL, "old", second, a.options()).fingerprint()), "scope in hash");
        check(!a.fingerprint().equals(recipe(a.scope(), "new", second, a.options()).fingerprint()), "profile in hash");
        check(!a.fingerprint().equals(recipe(a.scope(), "old", Map.of("geology", "v2"), a.options()).fingerprint()), "modules in hash");
        check(!a.fingerprint().equals(recipe(a.scope(), "old", second, Map.of("epoch", "past")).fingerprint()), "options in hash");
        check(!a.fingerprint().equals(ResolvedRecipe.resolve(a.scope(), 74, "1", "old", second, a.options()).fingerprint()), "seed in hash");
        check(!a.fingerprint().equals(ResolvedRecipe.resolve(a.scope(), 73, "2", "old", second, a.options()).fingerprint()), "algorithm version in hash");
        check(!recipe(a.scope(), "ab", Map.of("c", "d"), Map.of()).fingerprint()
                .equals(recipe(a.scope(), "a", Map.of("bc", "d"), Map.of()).fingerprint()), "length framed text");
        EnumMap<PlanningLayer, LayerAvailability> unknown = new EnumMap<>(a.activation().layers());
        unknown.put(PlanningLayer.L1, LayerAvailability.UNKNOWN);
        check(!a.fingerprint().equals(new ResolvedRecipe(a.scope(), a.seed(), a.algorithmVersion(), a.legacyProfile(),
                a.modules(), a.options(), ActivationProfile.resolved(a.scope(), a.legacyProfile(), unknown)).fingerprint()), "activation in hash");
        rejects(IllegalArgumentException.class, () -> new RecipeFingerprint("ABC"));
        rejects(IllegalArgumentException.class, () -> new ResolvedRecipe(a.scope(), a.seed(), "1", "old", Map.of(), Map.of(),
                ActivationProfile.forScope(WorldScope.GLOBAL)));
    }

    private static void registry() {
        Set<String> tags = new LinkedHashSet<>(List.of("rock", "cold"));
        TerrainArchetype a = new TerrainArchetype("alpine", "1", "mountains", Set.of(PlanningLayer.L1), Set.of("Legacy.MixedCase"), tags);
        TerrainArchetype b = new TerrainArchetype("alpine", "1", "mountains", Set.of(PlanningLayer.L1), Set.of("Legacy.MixedCase"),
                new LinkedHashSet<>(List.of("cold", "rock")));
        check(a.fingerprint().equals(b.fingerprint()), "set order independent");
        tags.clear(); check(a.tags().size() == 2, "defensive tags copy");
        List<TerrainArchetype> entries = new ArrayList<>(List.of(a));
        ArchetypeRegistry registry = new ArchetypeRegistry(entries);
        entries.clear(); check(registry.archetypes().size() == 1, "defensive registry copy");
        check(registry.forLegacyProfile("Legacy.MixedCase").orElseThrow().equals(a), "exact legacy alias");
        check(registry.forLegacyProfile("legacy.mixedcase").isEmpty(), "no profile rewriting");
        rejects(UnsupportedOperationException.class, () -> registry.archetypes().clear());
        rejects(UnsupportedOperationException.class, () -> a.requiredLayers().clear());
        rejects(UnsupportedOperationException.class, () -> a.tags().clear());
        rejects(UnsupportedOperationException.class, () -> a.legacyProfiles().clear());
        rejects(IllegalArgumentException.class, () -> new ArchetypeRegistry(List.of(a, b)));
        TerrainArchetype alias = new TerrainArchetype("other", "1", "mountains", Set.of(PlanningLayer.L1), a.legacyProfiles(), Set.of());
        rejects(IllegalArgumentException.class, () -> new ArchetypeRegistry(List.of(a, alias)));
    }

    private static void freezing() {
        ResolvedRecipe recipe = recipe(WorldScope.REGIONAL_ALPINE, "old", Map.of(), Map.of());
        TerrainArchetype archetype = new TerrainArchetype("alpine", "1", "mountains", Set.of(PlanningLayer.L1), Set.of("old"), Set.of());
        WorldFacts.Fact fact = fact(PlanningLayer.L1, WorldFacts.Status.PRESENT);
        WorldFacts facts = new WorldFacts(List.of(fact));
        Map<String, String> terms = new HashMap<>(Map.of("height_m", "1500"));
        BoundaryContract boundary = new BoundaryContract("edge", "detector", PlanningLayer.L1, "region/0", "present", "1",
                BoundaryContract.Status.SATISFIED, terms);
        Candidate candidate = Candidate.of("region/0", archetype, recipe.fingerprint(), DetectorPhase.D4_EXACT, facts, List.of(boundary));
        GateResult pass = GateResult.forCandidate(candidate, GateResult.Outcome.PASS, List.of());
        FrozenTerrainPlan frozen = FrozenTerrainPlan.freeze(recipe, candidate, pass);
        check(frozen.materializable() && frozen.requireMaterializableCandidate().equals(candidate), "matching gated plan freezes");
        check(frozen.fingerprint().equals(FrozenTerrainPlan.freeze(recipe, candidate, pass).fingerprint()), "stable frozen identity");
        rejects(UnsupportedOperationException.class, () -> facts.facts().clear());
        rejects(UnsupportedOperationException.class, () -> boundary.terms().clear());
        rejects(UnsupportedOperationException.class, () -> candidate.boundaries().clear());
        rejects(UnsupportedOperationException.class, () -> pass.reasons().clear());
        rejects(UnsupportedOperationException.class, () -> frozen.reasons().clear());
        terms.put("height_m", "1700"); check(boundary.terms().get("height_m").equals("1500"), "defensive boundary terms");
        for (GateResult.Outcome outcome : List.of(GateResult.Outcome.REJECT, GateResult.Outcome.UNKNOWN)) {
            GateResult result = GateResult.forCandidate(candidate, outcome, List.of("missing evidence"));
            check(!result.passed(), "non-pass stays non-pass: " + outcome);
            rejects(IllegalStateException.class, () -> FrozenTerrainPlan.freeze(recipe, candidate, result));
        }
        FrozenTerrainPlan unknown = FrozenTerrainPlan.unknown(recipe, List.of("detector pending"));
        FrozenTerrainPlan unavailable = FrozenTerrainPlan.unavailable(recipe, List.of("implementation absent"));
        check(unknown.status() == FrozenTerrainPlan.Status.UNKNOWN && unavailable.status() == FrozenTerrainPlan.Status.UNAVAILABLE,
                "incomplete statuses distinct");
        rejects(IllegalStateException.class, unknown::requireMaterializableCandidate);
        rejects(IllegalStateException.class, unavailable::requireMaterializableCandidate);
        rejects(UnsupportedOperationException.class, () -> unknown.reasons().clear());
        rejects(IllegalArgumentException.class, () -> FrozenTerrainPlan.freeze(recipe(WorldScope.REGIONAL_ALPINE, "different", Map.of(), Map.of()), candidate, pass));
        Candidate changed = Candidate.of(candidate.id(), archetype, recipe.fingerprint(), DetectorPhase.D4_EXACT,
                new WorldFacts(List.of(new WorldFacts.Fact("fact-L1", "other-owner", PlanningLayer.L1, "region/0", "present", "1", "m",
                        WorldFacts.Status.PRESENT, Optional.of("1500")))), List.of(boundary));
        rejects(IllegalArgumentException.class, () -> FrozenTerrainPlan.freeze(recipe, changed, pass));
        Candidate discovery = Candidate.of("early", archetype, recipe.fingerprint(), DetectorPhase.D1_COARSE, facts, List.of());
        rejects(IllegalStateException.class, () -> FrozenTerrainPlan.freeze(recipe, discovery, GateResult.forCandidate(discovery, GateResult.Outcome.PASS, List.of())));
        Candidate empty = Candidate.of("empty", archetype, recipe.fingerprint(), DetectorPhase.D4_EXACT, new WorldFacts(List.of()), List.of());
        rejects(IllegalStateException.class, () -> FrozenTerrainPlan.freeze(recipe, empty, GateResult.forCandidate(empty, GateResult.Outcome.PASS, List.of())));
        for (WorldFacts.Status status : List.of(WorldFacts.Status.UNKNOWN, WorldFacts.Status.UNAVAILABLE)) {
            Candidate incomplete = Candidate.of("incomplete", archetype, recipe.fingerprint(), DetectorPhase.D4_EXACT,
                    new WorldFacts(List.of(fact(PlanningLayer.L1, status))), List.of());
            rejects(IllegalStateException.class, () -> FrozenTerrainPlan.freeze(recipe, incomplete,
                    GateResult.forCandidate(incomplete, GateResult.Outcome.PASS, List.of())));
        }
        for (BoundaryContract.Status status : List.of(BoundaryContract.Status.UNKNOWN, BoundaryContract.Status.UNAVAILABLE)) {
            BoundaryContract incomplete = new BoundaryContract("edge", "owner", PlanningLayer.L1, "region/0", "present", "1", status, Map.of());
            Candidate blocked = Candidate.of("blocked", archetype, recipe.fingerprint(), DetectorPhase.D4_EXACT, facts, List.of(incomplete));
            rejects(IllegalStateException.class, () -> FrozenTerrainPlan.freeze(recipe, blocked, GateResult.forCandidate(blocked, GateResult.Outcome.PASS, List.of())));
        }
        ResolvedRecipe global = recipe(WorldScope.GLOBAL, "old", Map.of(), Map.of());
        Candidate partialGlobal = Candidate.of("global", archetype, global.fingerprint(), DetectorPhase.D4_EXACT, facts, List.of());
        rejects(IllegalStateException.class, () -> FrozenTerrainPlan.freeze(global, partialGlobal,
                GateResult.forCandidate(partialGlobal, GateResult.Outcome.PASS, List.of())));
        List<WorldFacts.Fact> all = new ArrayList<>();
        for (PlanningLayer layer : PlanningLayer.values()) all.add(fact(layer, WorldFacts.Status.PRESENT));
        Candidate completeGlobal = Candidate.of("global", archetype, global.fingerprint(), DetectorPhase.D4_EXACT, new WorldFacts(all), List.of());
        check(FrozenTerrainPlan.freeze(global, completeGlobal, GateResult.forCandidate(completeGlobal, GateResult.Outcome.PASS, List.of())).materializable(), "complete global contract");
        EnumMap<PlanningLayer, LayerAvailability> unknownLayers = new EnumMap<>(global.activation().layers());
        unknownLayers.put(PlanningLayer.L7, LayerAvailability.UNKNOWN);
        ResolvedRecipe unresolvedGlobal = new ResolvedRecipe(global.scope(), global.seed(), global.algorithmVersion(),
                global.legacyProfile(), global.modules(), global.options(),
                ActivationProfile.resolved(global.scope(), global.legacyProfile(), unknownLayers));
        Candidate unresolved = Candidate.of("global", archetype, unresolvedGlobal.fingerprint(), DetectorPhase.D4_EXACT, new WorldFacts(all), List.of());
        rejects(IllegalStateException.class, () -> FrozenTerrainPlan.freeze(unresolvedGlobal, unresolved,
                GateResult.forCandidate(unresolved, GateResult.Outcome.PASS, List.of())));
        TerrainArchetype macro = new TerrainArchetype("macro", "1", "world", Set.of(PlanningLayer.L6), Set.of(), Set.of());
        Candidate regionalMacro = Candidate.of("macro", macro, recipe.fingerprint(), DetectorPhase.D4_EXACT,
                new WorldFacts(List.of(fact(PlanningLayer.L6, WorldFacts.Status.PRESENT))), List.of());
        rejects(IllegalStateException.class, () -> FrozenTerrainPlan.freeze(recipe, regionalMacro, GateResult.forCandidate(regionalMacro, GateResult.Outcome.PASS, List.of())));
        rejects(IllegalArgumentException.class, () -> new WorldFacts(List.of(fact, fact)));
        rejects(IllegalArgumentException.class, () -> Candidate.of("dup", archetype, recipe.fingerprint(), DetectorPhase.D4_EXACT, facts, List.of(boundary, boundary)));
        rejects(IllegalArgumentException.class, () -> new WorldFacts.Fact("key", "owner", PlanningLayer.L1, "domain", "epoch", "1", "m", WorldFacts.Status.UNKNOWN, Optional.of("1")));
    }

    private static WorldFacts.Fact fact(PlanningLayer layer, WorldFacts.Status status) {
        return new WorldFacts.Fact("fact-" + layer, "detector", layer, "region/0", "present", "1", "m", status,
                status == WorldFacts.Status.PRESENT ? Optional.of("1500") : Optional.empty());
    }

    private static ResolvedRecipe recipe(WorldScope scope, String profile, Map<String, String> modules, Map<String, String> options) {
        return ResolvedRecipe.resolve(scope, 73, "1", profile, modules, options);
    }

    private static void check(boolean value, String message) {
        assertions++;
        if (!value) throw new AssertionError(message);
    }

    private static void rejects(Class<? extends RuntimeException> expected, Runnable action) {
        assertions++;
        try { action.run(); }
        catch (RuntimeException error) {
            if (expected.isInstance(error)) return;
            throw new AssertionError("Expected " + expected.getSimpleName() + ", got " + error, error);
        }
        throw new AssertionError("Expected " + expected.getSimpleName());
    }
}
