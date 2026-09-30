package com.geolab.worldgen.height;

import java.util.Optional;

/** Per-PrimaryLevelData provenance. An absent marker never promotes a legacy save. */
public interface TallWorldIdentityAccess {
    Optional<TallWorldWorldMetadata> geolab$tallIdentity();
    boolean geolab$readFromSave();
    void geolab$identifyNewScientificWorld(String selectedPreset, TallWorldCapabilities capabilities);
}
