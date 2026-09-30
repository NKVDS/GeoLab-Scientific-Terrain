package com.geolab.worldgen.height;

import net.minecraft.nbt.CompoundTag;

/** Focused NBT contract test for the optional planning marker. */
public final class ScientificPlanningLifecycleNbtTest {
    private static int assertions;

    public static void main(String[] args) {
        TallWorldWorldMetadata envelope = TallWorldWorldMetadata.from(TallWorldSpec.scientificBareRock());
        ScientificPlanningLifecycle planning = ScientificPlanningLifecycle.planning(
                "planning/recipe-001", "approval/not-yet-published");
        CompoundTag levelData = new CompoundTag();

        check(ScientificPlanningLifecycleNbt.read(levelData, envelope).isEmpty(),
                "planning marker is optional when absent");
        ScientificPlanningLifecycleNbt.write(levelData, envelope, planning);
        check(ScientificPlanningLifecycleNbt.read(levelData, envelope).orElseThrow().equals(planning),
                "planning marker round trips with the tall envelope");

        CompoundTag ordinary = new CompoundTag();
        ordinary.put(ScientificPlanningLifecycleNbt.KEY, levelData.get(ScientificPlanningLifecycleNbt.KEY));
        fails(() -> ScientificPlanningLifecycleNbt.read(ordinary, null),
                "ordinary world cannot carry a planning marker");

        CompoundTag mismatched = (CompoundTag) levelData.copy();
        ((CompoundTag) mismatched.get(ScientificPlanningLifecycleNbt.KEY)).putString(
                "tall_recipe_fingerprint", "changed-envelope");
        fails(() -> ScientificPlanningLifecycleNbt.read(mismatched, envelope),
                "planning marker must match the tall envelope");

        fails(() -> ScientificPlanningLifecycleNbt.write(new CompoundTag(), envelope,
                        ScientificPlanningLifecycle.planning(envelope.recipeFingerprint(), "approval/x")),
                "planning fingerprint cannot reuse the tall recipe fingerprint");
        System.out.println("SCIENTIFIC_PLANNING_LIFECYCLE_NBT_OK assertions=" + assertions);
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
}
