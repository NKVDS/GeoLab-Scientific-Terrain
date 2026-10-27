package com.geolab.worldgen.height;

public final class TallWorldRecipeGateTest {
    private static int assertions;

    public static void main(String[] args) {
        String scientific = TallWorldSpec.SCIENTIFIC_REGION_PRESET;
        check(TallWorldRecipeGate.permits(scientific), "scientific preset is permitted");
        check(TallWorldRecipeGate.resolve(scientific).orElseThrow().equals(TallWorldSpec.forPreset(scientific)),
                "scientific preset resolves the canonical recipe");
        String playable = TallWorldSpec.SCIENTIFIC_REGION_PLAYABLE_PRESET;
        check(TallWorldRecipeGate.permits(playable), "playable preset alias is permitted");
        check(TallWorldRecipeGate.require(playable).presetId().equals(scientific),
                "playable preset alias resolves to canonical saved identity");
        check(TallWorldRecipeGate.resolve("minecraft:normal").isEmpty(),
                "ordinary preset has no tall-world recipe");
        check(TallWorldRecipeGate.resolve(null).isEmpty(),
                "missing preset has no tall-world recipe");
        check(!TallWorldRecipeGate.permits("minecraft:normal"), "ordinary preset is not permitted");
        rejects(() -> TallWorldRecipeGate.require("minecraft:normal"));
        rejects(() -> TallWorldRecipeGate.require(null));
        System.out.println("TALL_WORLD_RECIPE_GATE_OK assertions=" + assertions);
    }

    private static void rejects(Runnable action) {
        try {
            action.run();
        } catch (IllegalStateException expected) {
            assertions++;
            return;
        }
        throw new AssertionError("Expected tall-world recipe gate to reject the preset");
    }

    private static void check(boolean condition, String label) {
        assertions++;
        if (!condition) throw new AssertionError(label);
    }
}
