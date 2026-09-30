package com.geolab.worldgen.height;

import java.util.List;
import java.util.Objects;

/**
 * H1b admission gate between the scientific preset and a real engine adapter.
 *
 * <p>This gate is deliberately closed by default. The mod has the H1a contract
 * and incomplete H1b adapters, so ordinary worlds keep their old semantics and the scientific
 * preset cannot be advertised as an 8192-block runtime until every consumer
 * has supplied evidence.</p>
 */
public final class TallWorldEngineGate {
    public enum Status {
        H1A_CONTRACT_ONLY,
        H1B_ENGINE_ADAPTER_PENDING,
        H1B_READY
    }

    public record Decision(Status status, String reason, List<String> missingCapabilities) {
        public Decision {
            Objects.requireNonNull(status, "status");
            Objects.requireNonNull(reason, "reason");
            missingCapabilities = List.copyOf(missingCapabilities == null ? List.of() : missingCapabilities);
        }

        public boolean allowed() {
            return status == Status.H1B_READY;
        }
    }

    private TallWorldEngineGate() {
    }

    public static Decision evaluate(String selectedPresetId,
                                    TallWorldSpec spec,
                                    TallWorldCapabilities capabilities,
                                    boolean existingWorld) {
        if (!TallWorldSpec.SCIENTIFIC_REGION_PRESET.equals(selectedPresetId)) {
            return new Decision(Status.H1A_CONTRACT_ONLY,
                    "The tall-world recipe belongs only to the scientific-region preset",
                    List.of("scientific_region_preset"));
        }
        if (existingWorld) {
            return new Decision(Status.H1A_CONTRACT_ONLY,
                    "Existing worlds are not migrated or reinterpreted by the tall-world path",
                    List.of("new_scientific_world_required"));
        }
        if (spec == null) {
            return new Decision(Status.H1A_CONTRACT_ONLY, "Missing tall-world recipe", List.of("recipe"));
        }
        if (!spec.appliesToScientificRegionPreset()) {
            return new Decision(Status.H1A_CONTRACT_ONLY,
                    "Tall-world recipe fingerprint is not owned by the scientific preset",
                    List.of("recipe_owner"));
        }
        // An owner ID is not a recipe identity. A changed height/envelope must
        // not borrow this preset's capability report. Alternative capacities
        // stay in isolated experiments until explicitly versioned and approved.
        if (!TallWorldSpec.forPreset(selectedPresetId).equals(spec)) {
            return new Decision(Status.H1A_CONTRACT_ONLY,
                    "The recipe does not match the versioned scientific-region candidate",
                    List.of("recipe_mismatch"));
        }
        if (capabilities == null) {
            return new Decision(Status.H1B_ENGINE_ADAPTER_PENDING,
                    "No real Minecraft engine capability report has been supplied",
                    TallWorldCapabilities.contractOnly().missing());
        }
        if (!capabilities.h1bReady()) {
            return new Decision(Status.H1B_ENGINE_ADAPTER_PENDING,
                    "At least one high-world consumer is still unverified",
                    capabilities.missing());
        }
        return new Decision(Status.H1B_READY, "All H1b capability evidence is present", List.of());
    }

    public static void requireReady(String selectedPresetId,
                                    TallWorldSpec spec,
                                    TallWorldCapabilities capabilities,
                                    boolean existingWorld) {
        Decision decision = evaluate(selectedPresetId, spec, capabilities, existingWorld);
        if (!decision.allowed()) {
            throw new IllegalStateException("8192 tall-world admission denied: "
                    + decision.reason() + " missing=" + decision.missingCapabilities());
        }
    }
}
