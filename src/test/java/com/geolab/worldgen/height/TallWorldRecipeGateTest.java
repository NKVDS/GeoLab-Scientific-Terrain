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
        String hangingValley = TallWorldSpec.SCIENTIFIC_REGION_HANGING_VALLEY_PRESET;
        check(TallWorldRecipeGate.permits(hangingValley), "hanging-valley preset alias is permitted");
        check(TallWorldRecipeGate.require(hangingValley).presetId().equals(scientific),
                "hanging-valley preset alias resolves to canonical saved identity");
        String hangingValleyFinite = TallWorldSpec.SCIENTIFIC_REGION_HANGING_VALLEY_FINITE_PRESET;
        check(TallWorldRecipeGate.permits(hangingValleyFinite), "finite hanging-valley fixture is permitted");
        check(TallWorldRecipeGate.require(hangingValleyFinite).presetId().equals(scientific),
                "finite hanging-valley fixture resolves to canonical saved identity");
        String valleyFill = TallWorldSpec.SCIENTIFIC_REGION_VALLEY_FILL_PRESET;
        check(TallWorldRecipeGate.permits(valleyFill), "playable valley-fill preset is permitted");
        check(TallWorldRecipeGate.require(valleyFill).presetId().equals(scientific),
                "playable valley-fill preset resolves to canonical saved identity");
        String valleyFillFinite = TallWorldSpec.SCIENTIFIC_REGION_VALLEY_FILL_FINITE_PRESET;
        check(TallWorldRecipeGate.permits(valleyFillFinite), "finite valley-fill fixture is permitted");
        check(TallWorldRecipeGate.require(valleyFillFinite).presetId().equals(scientific),
                "finite valley-fill fixture resolves to canonical saved identity");
        String finiteSourceFill = TallWorldSpec.SCIENTIFIC_REGION_FINITE_SOURCE_FILL_PRESET;
        check(TallWorldRecipeGate.permits(finiteSourceFill), "playable finite-source-fill preset is permitted");
        check(TallWorldRecipeGate.require(finiteSourceFill).presetId().equals(scientific),
                "playable finite-source-fill preset resolves to canonical saved identity");
        String finiteSourceFillFinite = TallWorldSpec.SCIENTIFIC_REGION_FINITE_SOURCE_FILL_FINITE_PRESET;
        check(TallWorldRecipeGate.permits(finiteSourceFillFinite), "finite finite-source-fill fixture is permitted");
        check(TallWorldRecipeGate.require(finiteSourceFillFinite).presetId().equals(scientific),
                "finite finite-source-fill fixture resolves to canonical saved identity");
        String shelteredSnow = TallWorldSpec.SCIENTIFIC_REGION_SHELTERED_SNOW_PRESET;
        check(TallWorldRecipeGate.permits(shelteredSnow), "playable sheltered-snow preset is permitted");
        check(TallWorldRecipeGate.require(shelteredSnow).presetId().equals(scientific),
                "playable sheltered-snow preset resolves to canonical saved identity");
        String shelteredSnowFinite = TallWorldSpec.SCIENTIFIC_REGION_SHELTERED_SNOW_FINITE_PRESET;
        check(TallWorldRecipeGate.permits(shelteredSnowFinite), "finite sheltered-snow fixture is permitted");
        check(TallWorldRecipeGate.require(shelteredSnowFinite).presetId().equals(scientific),
                "finite sheltered-snow fixture resolves to canonical saved identity");
        String s2Preset = TallWorldSpec.S2_SEEDED_ALPINE_PRESET;
        check(TallWorldRecipeGate.permits(s2Preset), "S2 seeded alpine preset is permitted");
        check(TallWorldRecipeGate.require(s2Preset).presetId().equals(scientific),
                "S2 seeded alpine preset resolves to canonical saved identity");
        String v6Preset = TallWorldSpec.V6_SCIENTIFIC_TERRAIN_PRESET;
        check(TallWorldRecipeGate.permits(v6Preset), "V6 scientific terrain preset is permitted");
        check(TallWorldRecipeGate.require(v6Preset).presetId().equals(scientific),
                "V6 scientific terrain preset resolves to canonical saved identity");
        check(!TallWorldRecipeGate.permits(shelteredSnow + "_invalid"),
                "unregistered sheltered-snow preset is rejected");
        rejects(() -> TallWorldRecipeGate.require(shelteredSnow + "_invalid"));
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
