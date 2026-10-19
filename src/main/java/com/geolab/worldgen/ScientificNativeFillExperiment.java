package com.geolab.worldgen;

/** A saved world choice takes precedence; the old process switch is QA/backward compatibility only. */
final class ScientificNativeFillExperiment {
    static final String PROPERTY = "geolab.experimentalNativeFill";

    private ScientificNativeFillExperiment() {}

    static boolean enabled() {
        return parseEnabled(System.getProperty(PROPERTY));
    }

    static boolean enabled(java.util.Optional<Boolean> worldChoice) {
        return worldChoice.orElseGet(ScientificNativeFillExperiment::enabled);
    }

    static boolean parseEnabled(String value) {
        if (value == null || "false".equals(value)) return false;
        if ("true".equals(value)) return true;
        throw new IllegalArgumentException(PROPERTY + " must be exactly true or false (unset defaults to false)");
    }
}
