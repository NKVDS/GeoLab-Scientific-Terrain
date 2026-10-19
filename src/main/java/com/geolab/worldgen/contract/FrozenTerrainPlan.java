package com.geolab.worldgen.contract;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Publication boundary. Incomplete plans are explicit and cannot materialize. */
public final class FrozenTerrainPlan {
    public enum Status { FROZEN, UNAVAILABLE, UNKNOWN }

    private final ResolvedRecipe recipe;
    private final Status status;
    private final Optional<Candidate> candidate;
    private final Optional<GateResult> gate;
    private final List<String> reasons;
    private final RecipeFingerprint fingerprint;

    private FrozenTerrainPlan(ResolvedRecipe recipe, Status status, Optional<Candidate> candidate,
                               Optional<GateResult> gate, List<String> reasons) {
        this.recipe = Objects.requireNonNull(recipe, "recipe");
        this.status = Objects.requireNonNull(status, "status");
        this.candidate = candidate;
        this.gate = gate;
        this.reasons = List.copyOf(reasons);
        this.reasons.forEach(reason -> ContractValues.text(reason, "reason"));
        CanonicalHash hash = new CanonicalHash("geolab.frozen-terrain-plan.v1")
                .text(recipe.fingerprint().hex()).text(status.name());
        candidate.ifPresent(value -> hash.text(value.fingerprint().hex()));
        gate.ifPresent(value -> {
            hash.text(value.candidateId()).text(value.candidateFingerprint().hex())
                    .text(value.recipeFingerprint().hex()).text(value.outcome().name()).number(value.reasons().size());
            value.reasons().forEach(hash::text);
        });
        hash.number(this.reasons.size());
        this.reasons.forEach(hash::text);
        fingerprint = hash.finish();
    }

    public static FrozenTerrainPlan freeze(ResolvedRecipe recipe, Candidate candidate, GateResult gate) {
        Objects.requireNonNull(recipe, "recipe");
        Objects.requireNonNull(candidate, "candidate");
        Objects.requireNonNull(gate, "gate");
        if (!candidate.recipeFingerprint().equals(recipe.fingerprint())
                || !gate.recipeFingerprint().equals(recipe.fingerprint())
                || !gate.candidateId().equals(candidate.id())
                || !gate.candidateFingerprint().equals(candidate.fingerprint())) {
            throw new IllegalArgumentException("Recipe/candidate/gate identity mismatch");
        }
        if (!gate.passed() || candidate.phase() != DetectorPhase.D4_EXACT) {
            throw new IllegalStateException("Only a D4 exact PASS candidate can freeze");
        }
        for (PlanningLayer layer : candidate.archetype().requiredLayers()) {
            if (recipe.activation().state(layer) != LayerAvailability.ACTIVE) {
                throw new IllegalStateException("Required layer is not active: " + layer);
            }
            if (candidate.facts().facts().values().stream().noneMatch(fact -> fact.layer() == layer
                    && fact.status() == WorldFacts.Status.PRESENT)) {
                throw new IllegalStateException("Missing required layer evidence: " + layer);
            }
        }
        if (recipe.scope() == WorldScope.GLOBAL) {
            for (PlanningLayer layer : PlanningLayer.values()) {
                if (!recipe.activation().active(layer) || candidate.facts().facts().values().stream()
                        .noneMatch(fact -> fact.layer() == layer && fact.status() == WorldFacts.Status.PRESENT)) {
                    throw new IllegalStateException("Global plan lacks implemented layer evidence: " + layer);
                }
            }
        }
        if (!candidate.facts().complete()) throw new IllegalStateException("Facts are incomplete");
        candidate.facts().facts().values().forEach(fact -> {
            if (!recipe.activation().active(fact.layer())) throw new IllegalStateException("Fact layer is unavailable: " + fact.layer());
        });
        candidate.boundaries().values().forEach(boundary -> {
            if (boundary.status() != BoundaryContract.Status.SATISFIED || !recipe.activation().active(boundary.layer())) {
                throw new IllegalStateException("Boundary is incomplete: " + boundary.id());
            }
        });
        return new FrozenTerrainPlan(recipe, Status.FROZEN, Optional.of(candidate), Optional.of(gate), List.of());
    }

    public static FrozenTerrainPlan unavailable(ResolvedRecipe recipe, List<String> reasons) {
        return incomplete(recipe, Status.UNAVAILABLE, reasons);
    }

    public static FrozenTerrainPlan unknown(ResolvedRecipe recipe, List<String> reasons) {
        return incomplete(recipe, Status.UNKNOWN, reasons);
    }

    private static FrozenTerrainPlan incomplete(ResolvedRecipe recipe, Status status, List<String> reasons) {
        if (Objects.requireNonNull(reasons, "reasons").isEmpty()) throw new IllegalArgumentException("Incomplete plan needs a reason");
        return new FrozenTerrainPlan(recipe, status, Optional.empty(), Optional.empty(), reasons);
    }

    public ResolvedRecipe recipe() { return recipe; }
    public RecipeFingerprint recipeFingerprint() { return recipe.fingerprint(); }
    public Status status() { return status; }
    public DetectorPhase phase() { return DetectorPhase.D5_FREEZE; }
    public Optional<Candidate> candidate() { return candidate; }
    public Optional<GateResult> gate() { return gate; }
    public List<String> reasons() { return reasons; }
    public RecipeFingerprint fingerprint() { return fingerprint; }
    public boolean materializable() { return status == Status.FROZEN; }

    public Candidate requireMaterializableCandidate() {
        if (!materializable()) throw new IllegalStateException("Plan cannot materialize: " + status);
        return candidate.orElseThrow();
    }
}
