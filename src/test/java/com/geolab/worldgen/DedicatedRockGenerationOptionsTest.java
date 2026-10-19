package com.geolab.worldgen;

import java.util.Map;

public final class DedicatedRockGenerationOptionsTest {
    public static void main(String[] args) {
        var modules = Map.of("geolab:regional", ScientificGenerationOptions.ModuleSelection.defaults());
        String definitions = "a".repeat(64);
        var v2 = ScientificGenerationOptions.regionalAlpineMaterials(modules, definitions);
        var v3 = ScientificGenerationOptions.regionalAlpineDedicatedRocks(modules, definitions);
        check(v2.modelId().equals("v4-regional-alpine-geological-materials-1m-experiment-v2"), "Saved v2 identity changed");
        check(!v2.usesDedicatedRocks(), "Old v2 opted in silently");
        check(v3.revision() == 4 && v3.usesDedicatedRocks() && v3.isRegionalAlpineMaterials(), "Wrong generator revision or route");
        check(v3.modelId().equals("v4-regional-alpine-geological-materials-1m-experiment-v3"), "Wrong independent palette identity");
        for (var options : new ScientificGenerationOptions[]{v2, v3}) {
            check(ScientificGenerationOptions.fromProfile(options.profile()).equals(options), "Saved palette selection changed");
            check(ScientificGenerationOptions.decode(options.encode()).equals(options), "Noncanonical palette selection");
        }
        check(!v2.profile().equals(v3.profile()) && !v2.fingerprint().equals(v3.fingerprint()), "Experiments share identity");
        check(!ScientificGenerationOptions.defaultOptions().usesDedicatedRocks(), "Default changed");
        check(v2.naturalSelections().equals(v3.naturalSelections()), "Palette adapter changed module selection");
        System.out.println("DEDICATED_ROCK_GENERATION_OPTIONS_OK v2_unchanged=true generator_revision=4 explicit_materials_v3=true");
    }

    private static void check(boolean condition, String why) { if (!condition) throw new AssertionError(why); }
}
