package com.geolab.worldgen;

import com.geolab.worldgen.natural.NaturalExtensionRegistry;

/** A regional profile must reach creation; global diagnostics and malformed profiles stay rejected. */
public final class ScientificWorldCreationPolicyTest {
    public static void main(String[] args) {
        var defaults = NaturalExtensionRegistry.defaults();
        var modules = defaults.naturalSelections();
        var definitions = defaults.definitionsFingerprint();
        var regional = java.util.List.of(
                ScientificGenerationOptions.regionalAlpine(modules, definitions),
                ScientificGenerationOptions.regionalAlpineWater(modules, definitions),
                ScientificGenerationOptions.regionalAlpineLake(modules, definitions),
                ScientificGenerationOptions.regionalAlpineMaterials(modules, definitions));
        for (var options : regional) {
            if (!options.isNatural()) throw new AssertionError("Regression no longer tests the overbroad encoding predicate");
            ScientificWorldCreationPolicy.requireCreatable(ScientificGenerationOptions.fromProfile(options.profile()));
        }
        for (int revision : new int[]{3, 4})
            ScientificWorldCreationPolicy.requireCreatable(new ScientificGenerationOptions(revision,
                    java.util.EnumSet.allOf(ScientificGenerationOptions.Module.class)));
        try {
            ScientificWorldCreationPolicy.requireCreatable(defaults);
            throw new AssertionError("Whole-world diagnostics unexpectedly allowed");
        } catch (IllegalStateException expected) {
            if (!expected.getMessage().contains("whole-world")) throw expected;
        }
        try {
            ScientificGenerationOptions.fromProfile("seeded-world/not-a-profile");
            throw new AssertionError("Malformed profile unexpectedly allowed");
        } catch (IllegalArgumentException expected) { }
        System.out.println("SCIENTIFIC_WORLD_CREATION_POLICY_OK regional=4 legacy=2 global_rejected=true");
    }
}
