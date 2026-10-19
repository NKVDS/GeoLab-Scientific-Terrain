package com.geolab.worldgen;

import com.geolab.worldgen.height.ScientificPlanningAccess;
import com.geolab.worldgen.height.ScientificPlanningLifecycle;
import com.geolab.worldgen.height.ScientificPlanningLifecycleNbt;
import com.geolab.worldgen.height.TallWorldAdmission;
import com.geolab.worldgen.height.TallWorldCapabilities;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.TallWorldWorldMetadata;
import java.util.Optional;

/** Pure planning work owns no screen, level or save; both creation hooks commit the same result. */
public final class ScientificFreshWorldPreparation {
    private ScientificFreshWorldPreparation() {}

    public static Prepared prepare(long seed, String profile, TallWorldCapabilities capabilities) {
        var options = ScientificGenerationOptions.fromProfile(profile);
        if (!profile.equals(options.profile())) throw new IllegalArgumentException("Noncanonical fresh-world profile");
        options.requireFreshWorldCreation();
        var spec = TallWorldAdmission.requireCommit(TallWorldSpec.SCIENTIFIC_REGION_PRESET,
                TallWorldSpec.scientificBareRock(), capabilities, false);
        var access = new PlanningDraft(TallWorldWorldMetadata.from(spec));
        ScientificChunkMapRuntimeBinder.attachFreshPlanning(access, seed, profile);
        if (options.revision() == 4 && (access.current == null || !access.current.usable()))
            throw new IllegalStateException("Scientific planning completed without a usable publication approval");
        return new Prepared(seed, profile, access.initial, access.current);
    }

    public static final class Prepared {
        private final long seed;
        private final String profile;
        private final ScientificPlanningLifecycle initial;
        private final ScientificPlanningLifecycle approved;

        private Prepared(long seed, String profile, ScientificPlanningLifecycle initial, ScientificPlanningLifecycle approved) {
            this.seed = seed;
            this.profile = profile;
            this.initial = initial;
            this.approved = approved;
        }

        public void commit(TallWorldIdentityAccess identity, ScientificPlanningAccess planning,
                           long actualSeed, String actualProfile, TallWorldCapabilities capabilities) {
            if (actualSeed != seed || !profile.equals(actualProfile))
                throw new IllegalStateException("World seed or terrain settings changed during scientific planning");
            if (identity.geolab$readFromSave() || identity.geolab$tallIdentity().isPresent()
                    || planning.geolab$scientificPlanningLifecycle().isPresent())
                throw new IllegalStateException("Prepared scientific terrain can only identify a fresh world once");
            identity.geolab$identifyNewScientificWorld(TallWorldSpec.SCIENTIFIC_REGION_PRESET, capabilities);
            if (initial != null) {
                planning.geolab$setScientificPlanningLifecycle(initial);
                planning.geolab$approveScientificPlanning(approved.recipeFingerprint(), approved.approvalFingerprint());
            }
        }
    }

    private static final class PlanningDraft implements TallWorldIdentityAccess, ScientificPlanningAccess {
        private final TallWorldWorldMetadata identity;
        private ScientificPlanningLifecycle initial;
        private ScientificPlanningLifecycle current;

        private PlanningDraft(TallWorldWorldMetadata identity) { this.identity = identity; }
        @Override public Optional<TallWorldWorldMetadata> geolab$tallIdentity() { return Optional.of(identity); }
        @Override public boolean geolab$readFromSave() { return false; }
        @Override public void geolab$identifyNewScientificWorld(String preset, TallWorldCapabilities capabilities) {
            throw new IllegalStateException("Planning draft already owns its admitted identity");
        }
        @Override public Optional<ScientificPlanningLifecycle> geolab$scientificPlanningLifecycle() { return Optional.ofNullable(current); }
        @Override public void geolab$setScientificPlanningLifecycle(ScientificPlanningLifecycle lifecycle) {
            if (current != null || lifecycle == null || lifecycle.state() != ScientificPlanningLifecycle.State.PLANNING)
                throw new IllegalStateException("Planning draft requires one initial PLANNING marker");
            ScientificPlanningLifecycleNbt.requirePlanningRecipeDiffers(identity, lifecycle);
            initial = current = lifecycle;
        }
        @Override public void geolab$approveScientificPlanning(String recipe, String approval) {
            if (current == null || current.state() != ScientificPlanningLifecycle.State.PLANNING
                    || !current.matchesRecipe(recipe) || approval == null || approval.isBlank() || approval.startsWith("pending/"))
                throw new IllegalStateException("Planning approval must retain its compiled recipe");
            current = ScientificPlanningLifecycle.approved(recipe, approval);
        }
    }
}
