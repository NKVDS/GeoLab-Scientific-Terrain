package com.geolab.worldgen;

import com.geolab.worldgen.exhibit.ScientificBareRockPlan;
import com.geolab.worldgen.exhibit.WorldRecipe;
import com.geolab.worldgen.height.*;
import com.geolab.worldgen.natural.NaturalExtensionRegistry;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;

/** The same creation transaction used by client and dedicated hooks, with a controlled compiler boundary. */
public final class ScientificFreshWorldPreparationTest {
    private static int assertions;
    private static int compilations;
    private static final TallWorldCapabilities READY = new TallWorldCapabilities(true, true, true, true, true, true, true, true, true);

    public static void main(String[] args) {
        ScientificChunkMapRuntimeBinder.install(new ScientificChunkMapRuntimeBinder.PublicationFactory() {
            @Override public ScientificGenerationBridge create(ServerLevel level) { throw new AssertionError("No live level during preparation"); }
            @Override public WorldRecipe recipeForFreshWorld(long seed, String profile) { return ScientificBareRockPlan.recipe(seed); }
            @Override public void approveFreshPlanning(ScientificPlanningAccess access, long seed, String profile) {
                compilations++;
                if (seed == -7) throw new IllegalStateException("Physical approval rejected fixture");
                if (seed == -8) return;
                access.geolab$approveScientificPlanning(access.geolab$scientificPlanningLifecycle().orElseThrow().recipeFingerprint(), "compiled-fixture/" + seed);
            }
        });
        var defaults = NaturalExtensionRegistry.defaults();
        var selections = defaults.naturalSelections();
        var definitions = defaults.definitionsFingerprint();
        for (var options : java.util.List.of(
                ScientificGenerationOptions.regionalAlpine(selections, definitions),
                ScientificGenerationOptions.regionalAlpineWater(selections, definitions),
                ScientificGenerationOptions.regionalAlpineLake(selections, definitions),
                ScientificGenerationOptions.regionalAlpineMaterials(selections, definitions),
                ScientificGenerationOptions.defaultOptions())) {
            var prepared = ScientificFreshWorldPreparation.prepare(73, options.profile(), READY);
            var data = new FreshData();
            prepared.commit(data, data, 73, options.profile(), READY);
            check(data.identity != null, "supported model creates actual identity");
            check(data.lifecycle.usable() && data.lifecycle.approvalFingerprint().equals("compiled-fixture/73"), "compiler approval reaches real data");
            rejects(() -> prepared.commit(data, data, 73, options.profile(), READY), "second identity commit");
        }
        int before = compilations;
        rejects(() -> ScientificFreshWorldPreparation.prepare(73, defaults.profile(), READY), "diagnostic natural model");
        check(compilations == before, "diagnostic model never reaches compiler");
        var profile = ScientificGenerationOptions.regionalAlpineMaterials(selections, definitions).profile();
        rejects(() -> ScientificFreshWorldPreparation.prepare(73, profile, TallWorldCapabilities.contractOnly()), "platform not admitted");
        rejects(() -> ScientificFreshWorldPreparation.prepare(-7, profile, READY), "physical compilation failure");
        rejects(() -> ScientificFreshWorldPreparation.prepare(-8, profile, READY), "pending planning is never enough");
        var prepared = ScientificFreshWorldPreparation.prepare(73, profile, READY);
        var unchanged = new FreshData();
        rejects(() -> prepared.commit(unchanged, unchanged, 74, profile, READY), "seed changed while waiting");
        rejects(() -> prepared.commit(unchanged, unchanged, 73, ScientificGenerationOptions.defaultOptions().profile(), READY), "profile changed while waiting");
        check(unchanged.identity == null && unchanged.lifecycle == null, "stale result cannot mutate target data");
        unchanged.loaded = true;
        rejects(() -> prepared.commit(unchanged, unchanged, 73, profile, READY), "loaded world cannot be stamped");
        var v3 = new ScientificGenerationOptions(3, java.util.Set.of()).profile();
        var historical = new FreshData();
        ScientificFreshWorldPreparation.prepare(73, v3, READY).commit(historical, historical, 73, v3, READY);
        check(historical.identity != null && historical.lifecycle == null, "historical V3 retains identity-only contract");
        System.out.println("FRESH_WORLD_PREPARATION_OK assertions=" + assertions + " regionalModels=4 physicalGateRetained=true staleResultsDenied=true");
    }

    private static final class FreshData implements TallWorldIdentityAccess, ScientificPlanningAccess {
        private TallWorldWorldMetadata identity;
        private ScientificPlanningLifecycle lifecycle;
        private boolean loaded;
        @Override public Optional<TallWorldWorldMetadata> geolab$tallIdentity() { return Optional.ofNullable(identity); }
        @Override public boolean geolab$readFromSave() { return loaded; }
        @Override public void geolab$identifyNewScientificWorld(String preset, TallWorldCapabilities capabilities) {
            identity = TallWorldWorldMetadata.from(TallWorldAdmission.requireCommit(preset, TallWorldSpec.scientificBareRock(), capabilities, loaded));
        }
        @Override public Optional<ScientificPlanningLifecycle> geolab$scientificPlanningLifecycle() { return Optional.ofNullable(lifecycle); }
        @Override public void geolab$setScientificPlanningLifecycle(ScientificPlanningLifecycle value) {
            check(identity != null && lifecycle == null && value.state() == ScientificPlanningLifecycle.State.PLANNING, "identity before planning");
            lifecycle = value;
        }
        @Override public void geolab$approveScientificPlanning(String recipe, String approval) {
            check(lifecycle.state() == ScientificPlanningLifecycle.State.PLANNING && lifecycle.matchesRecipe(recipe), "approval preserves frozen recipe");
            lifecycle = ScientificPlanningLifecycle.approved(recipe, approval);
        }
    }
    private static void check(boolean condition, String reason) {
        assertions++;
        if (!condition) throw new AssertionError(reason);
    }
    private static void rejects(Runnable work, String reason) {
        try { work.run(); } catch (IllegalStateException expected) { assertions++; return; }
        throw new AssertionError("Expected rejection: " + reason);
    }
}
