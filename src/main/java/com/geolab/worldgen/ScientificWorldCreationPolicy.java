package com.geolab.worldgen;

import java.util.Objects;

/** Model eligibility only. Height, definitions, science and saved identity still have their own gates. */
public final class ScientificWorldCreationPolicy {
    private ScientificWorldCreationPolicy() {}

    public static void requireCreatable(ScientificGenerationOptions options) {
        Objects.requireNonNull(options, "generation options");
        // isNatural also includes the regional models: it is an encoding-family predicate,
        // not a statement that a model is the unfinished whole-world experiment.
        if (options.isNatural() && !options.isRegionalAlpine())
            throw new IllegalStateException("The whole-world natural model is diagnostics-only; select a supported regional theme");
    }
}
