package com.geolab.worldgen.height;

import java.util.Objects;

/**
 * Runtime-facing admission boundary for a scientific tall world.
 *
 * <p>{@link TallWorldRecipeGate} answers only "does this preset own the
 * recipe?". This class answers the stronger question needed by world creation:
 * "may the recipe be committed to a real Minecraft world right now?" Keeping
 * the two questions separate prevents the preset UI from accidentally treating
 * a contract-only recipe as an engine implementation.</p>
 */
public final class TallWorldAdmission {
    private TallWorldAdmission() {
    }

    public static TallWorldEngineGate.Decision evaluate(String selectedPresetId,
                                                        TallWorldSpec spec,
                                                        TallWorldCapabilities capabilities,
                                                        boolean existingWorld) {
        return TallWorldEngineGate.evaluate(selectedPresetId, spec, capabilities, existingWorld);
    }

    public static boolean canCommit(String selectedPresetId,
                                    TallWorldSpec spec,
                                    TallWorldCapabilities capabilities,
                                    boolean existingWorld) {
        return evaluate(selectedPresetId, spec, capabilities, existingWorld).allowed();
    }

    public static TallWorldSpec requireCommit(String selectedPresetId,
                                              TallWorldSpec spec,
                                              TallWorldCapabilities capabilities,
                                              boolean existingWorld) {
        TallWorldEngineGate.Decision decision = evaluate(selectedPresetId, spec, capabilities, existingWorld);
        if (!decision.allowed()) {
            throw new IllegalStateException("Scientific tall-world commit denied: "
                    + decision.reason() + " missing=" + decision.missingCapabilities());
        }
        return Objects.requireNonNull(spec, "spec");
    }
}
