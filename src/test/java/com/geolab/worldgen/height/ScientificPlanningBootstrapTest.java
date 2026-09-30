package com.geolab.worldgen.height;

import com.geolab.worldgen.exhibit.WorldRecipe;
import java.util.Optional;

/** Focused fresh-world bootstrap contract; no approval or generated blocks. */
public final class ScientificPlanningBootstrapTest {
    private static int assertions;

    public static void main(String[] args) {
        FakeAccess first = new FakeAccess();
        WorldRecipe recipe = ScientificPlanningBootstrap.attachFresh(first, 12345L);
        check(recipe.fingerprint().equals(
                        com.geolab.worldgen.exhibit.ScientificBareRockPlan.recipe(12345L).fingerprint()),
                "bootstrap freezes the actual seed-bound recipe");
        check(recipe.domains().size() == 79, "all deterministic accounting domains are present");
        check(recipe.domains().stream().allMatch(domain -> domain.planCount() == 5),
                "each accounting domain owns five deterministic slots");
        ScientificPlanningLifecycle lifecycle = first.lifecycle.orElseThrow();
        check(lifecycle.state() == ScientificPlanningLifecycle.State.PLANNING,
                "fresh world is marked planning, never approved");
        check(lifecycle.matchesRecipe(recipe.fingerprint()), "planning marker uses the frozen recipe identity");
        check(lifecycle.approvalFingerprint().equals(ScientificPlanningBootstrap.pendingApproval(recipe)),
                "approval field is an explicit pending marker");
        check(!lifecycle.usable(), "planning marker cannot be consumed as approval");
        fails(() -> ScientificPlanningBootstrap.attachFresh(first, 12345L),
                "bootstrap is immutable and cannot run twice");
        fails(() -> ScientificPlanningBootstrap.requireSeed(new Object()),
                "unbound generation settings fail closed");
        System.out.println("SCIENTIFIC_PLANNING_BOOTSTRAP_OK assertions=" + assertions
                + " state=PLANNING approval=false");
    }

    private static void fails(Runnable action, String message) {
        try {
            action.run();
            throw new AssertionError("Expected rejection: " + message);
        } catch (IllegalStateException expected) {
            check(true, message);
        }
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }

    private static final class FakeAccess implements ScientificPlanningAccess {
        private final TallWorldWorldMetadata identity = TallWorldWorldMetadata.from(TallWorldSpec.scientificBareRock());
        private Optional<ScientificPlanningLifecycle> lifecycle = Optional.empty();

        @Override public Optional<ScientificPlanningLifecycle> geolab$scientificPlanningLifecycle() { return lifecycle; }

        @Override public void geolab$setScientificPlanningLifecycle(ScientificPlanningLifecycle value) {
            if (value == null) throw new IllegalArgumentException("missing lifecycle");
            ScientificPlanningLifecycleNbt.requirePlanningRecipeDiffers(identity, value);
            lifecycle = Optional.of(value);
        }

        @Override public void geolab$approveScientificPlanning(String recipeFingerprint, String approvalFingerprint) {
            ScientificPlanningLifecycle current = lifecycle.orElseThrow(
                    () -> new IllegalStateException("Missing planning lifecycle"));
            if (current.state() != ScientificPlanningLifecycle.State.PLANNING
                    || !current.matchesRecipe(recipeFingerprint)
                    || approvalFingerprint == null || approvalFingerprint.isBlank()
                    || approvalFingerprint.startsWith("pending/"))
                throw new IllegalStateException("Approval must preserve the frozen planning recipe");
            lifecycle = Optional.of(ScientificPlanningLifecycle.approved(recipeFingerprint, approvalFingerprint));
        }
    }
}
