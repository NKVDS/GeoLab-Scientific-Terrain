package com.geolab.worldgen;

/** Process-local opt-in only; never persisted into a world or generation profile. */
final class ScientificNativeFillExperiment {
    static final String PROPERTY = "geolab.experimentalNativeFill";

    private ScientificNativeFillExperiment() {}

    static boolean enabled() {
        return parseEnabled(System.getProperty(PROPERTY));
    }

    static boolean parseEnabled(String value) {
        if (value == null || "false".equals(value)) return false;
        if ("true".equals(value)) return true;
        throw new IllegalArgumentException(PROPERTY + " must be exactly true or false (unset defaults to false)");
    }
}
