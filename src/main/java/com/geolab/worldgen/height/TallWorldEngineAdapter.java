package com.geolab.worldgen.height;

import java.util.Objects;

/**
 * Aggregate boundary between the tall-world contract and a future Minecraft
 * engine integration. This type is dependency-free and does not claim that
 * the real engine has been wired.
 */
public interface TallWorldEngineAdapter {
    TallWorldSpec spec();

    TallWorldCapabilities capabilities();

    TallWorldPositionAdapter positionAdapter();

    TallWorldSectionStorageAdapter sectionStorageAdapter();

    TallWorldHandshake handshake();

    default TallWorldEngineGate.Decision admission(boolean existingWorld) {
        TallWorldSpec activeSpec = Objects.requireNonNull(spec(), "spec");
        return TallWorldEngineGate.evaluate(
                activeSpec.presetId(), activeSpec, capabilities(), existingWorld);
    }

    default void requireAdmission(boolean existingWorld) {
        TallWorldEngineGate.Decision decision = admission(existingWorld);
        if (!decision.allowed()) {
            throw new IllegalStateException("Tall-world adapter admission denied: "
                    + decision.reason() + " missing=" + decision.missingCapabilities());
        }
    }
}
