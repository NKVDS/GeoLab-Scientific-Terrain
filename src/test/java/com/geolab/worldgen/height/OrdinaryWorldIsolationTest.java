package com.geolab.worldgen.height;

import java.util.List;
import net.minecraft.nbt.CompoundTag;

/** Focused admission and unmarked-save regression; this is not a live-world reload test. */
public final class OrdinaryWorldIsolationTest {
    private static int assertions;

    public static void main(String[] args) {
        TallWorldSpec recipe = TallWorldSpec.scientificBareRock();
        TallWorldCapabilities complete = new TallWorldCapabilities(
                true, true, true, true, true, true, true, true, true);

        for (String preset : new String[] {
                "minecraft:normal", "minecraft:large_biomes", "minecraft:amplified", "minecraft:flat"
        }) {
            check(TallWorldRecipeGate.resolve(preset).isEmpty(), preset + " gained a tall recipe");
            check(!TallWorldRecipeGate.permits(preset), preset + " was admitted as scientific");
            rejectsArgument(() -> TallWorldSpec.forPreset(preset), preset + " constructed a tall recipe");
            for (boolean existing : new boolean[] {false, true}) {
                TallWorldEngineGate.Decision decision = TallWorldAdmission.evaluate(
                        preset, recipe, complete, existing);
                check(decision.status() == TallWorldEngineGate.Status.H1A_CONTRACT_ONLY
                                && decision.missingCapabilities().equals(List.of("scientific_region_preset")),
                        preset + " changed admission semantics (existing=" + existing + ")");
                check(!TallWorldAdmission.canCommit(preset, recipe, complete, existing),
                        preset + " committed despite an ordinary selection");
                rejectsState(() -> TallWorldAdmission.requireCommit(preset, recipe, complete, existing),
                        preset + " stamped a scientific world identity");
            }
        }

        for (TallWorldCapabilities capabilities : new TallWorldCapabilities[] {
                complete, TallWorldCapabilities.contractOnly()
        }) {
            TallWorldEngineGate.Decision oldScientific = TallWorldAdmission.evaluate(
                    TallWorldSpec.SCIENTIFIC_REGION_PRESET, recipe, capabilities, true);
            check(oldScientific.status() == TallWorldEngineGate.Status.H1A_CONTRACT_ONLY
                            && oldScientific.missingCapabilities().equals(List.of("new_scientific_world_required")),
                    "An existing scientific save was treated as new-world creation");
            rejectsState(() -> TallWorldAdmission.requireCommit(
                    TallWorldSpec.SCIENTIFIC_REGION_PRESET, recipe, capabilities, true),
                    "An existing scientific save obtained new-world admission");
        }

        CompoundTag oldSave = new CompoundTag();
        oldSave.putString("LevelName", "ordinary-legacy-world");
        oldSave.putInt("DataVersion", 1);
        CompoundTag original = oldSave.copy();
        check(TallWorldIdentityNbt.read(oldSave).isEmpty(), "Unmarked old save acquired scientific identity");
        check(oldSave.equals(original) && !oldSave.contains(TallWorldIdentityNbt.KEY),
                "Inspecting an old save mutated its level data");

        System.out.println("ORDINARY_WORLD_ISOLATION_OK assertions=" + assertions);
    }

    private static void check(boolean condition, String label) {
        assertions++;
        if (!condition) throw new AssertionError(label);
    }

    private static void rejectsState(Runnable action, String label) {
        try {
            action.run();
        } catch (IllegalStateException expected) {
            assertions++;
            return;
        }
        throw new AssertionError(label);
    }

    private static void rejectsArgument(Runnable action, String label) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            assertions++;
            return;
        }
        throw new AssertionError(label);
    }
}
