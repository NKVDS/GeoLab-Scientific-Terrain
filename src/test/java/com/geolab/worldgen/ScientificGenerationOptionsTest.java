package com.geolab.worldgen;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/** Dependency-free contract checks for the generation-options value model. */
public final class ScientificGenerationOptionsTest {
    public static void main(String[] args) {
        var defaults = ScientificGenerationOptions.defaultOptions();
        require(defaults.revision() == 4, "V4 must be the default revision");
        require(defaults.enabled().equals(EnumSet.allOf(ScientificGenerationOptions.Module.class)),
                "All current V4 modules must be enabled by default");
        require(ScientificGenerationOptions.decode(defaults.encode()).equals(defaults), "Default round trip");
        require(defaults.profile().equals("seeded-world/" + defaults.encode()), "Stable profile format");

        var custom = new ScientificGenerationOptions(3,
                Set.of(ScientificGenerationOptions.Module.REGIONAL, ScientificGenerationOptions.Module.LAKES));
        require(ScientificGenerationOptions.decode(custom.encode()).equals(custom), "Custom round trip");
        require(ScientificGenerationOptions.fromProfile(custom.profile()).equals(custom), "Profile round trip");
        require(custom.enabled(ScientificGenerationOptions.Module.LAKES), "Enabled module lookup");
        require(!custom.enabled(ScientificGenerationOptions.Module.FLUVIAL), "Disabled module lookup");
        require(custom.fingerprint().equals(ScientificGenerationOptions.decode(custom.encode()).fingerprint()),
                "Fingerprint must be stable");
        try {
            custom.enabled().clear();
            throw new AssertionError("Options set must be immutable");
        } catch (UnsupportedOperationException expected) {
            // Expected.
        }

        reject("v2:REGIONAL");
        reject("v4:REGIONAL,");
        reject("v4:REGIONAL,REGIONAL");
        reject("v4:UNKNOWN");
        reject("v4:regional");
        var selected = new ScientificGenerationOptions.ModuleSelection("test:sharp_peak", Map.of("width", 41.0));
        var natural = ScientificGenerationOptions.natural(Map.of("geolab:mountain", selected,
                "test:moraine", ScientificGenerationOptions.ModuleSelection.defaults()), "1".repeat(64));
        require(natural.isNatural() && natural.revision() == 4, "Explicit natural identity");
        require(natural.enabled(ScientificGenerationOptions.Module.MOUNTAIN), "Legacy adapter maps namespace id");
        require(natural.moduleIds().contains("test:moraine"), "New modules do not expand a core enum");
        require(ScientificGenerationOptions.fromProfile(natural.profile()).equals(natural), "Natural profile round trip");
        require(natural.naturalSelections().get("geolab:mountain").parameters().get("width") == 41,
                "Private controls survive saved profile");
        reject(natural.encode() + "=");
        reject("natural:broken");
        require(!natural.fingerprint().equals(ScientificGenerationOptions.natural(natural.naturalSelections(),
                "2".repeat(64)).fingerprint()), "Definition versions isolate identities");
        try {
            ScientificGenerationOptions.fromProfile("other/v4:REGIONAL");
            throw new AssertionError("Invalid profile prefix was accepted");
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
    }

    private static void reject(String encoded) {
        try {
            ScientificGenerationOptions.decode(encoded);
            throw new AssertionError("Malformed options were accepted: " + encoded);
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
