package com.geolab.worldgen.extension;

import com.geolab.worldgen.extension.ExtensionTypes.Id;

/** Stateless keyed draws. The recipe/cache signature is intentionally absent. */
public record ModuleRandom(long worldSeed, int coreRandomProtocolRevision, String stableOwnerFeatureId,
        Id moduleId, int moduleRandomRevision, String stableSlotId) {
    public ModuleRandom {
        if (coreRandomProtocolRevision < 1 || moduleRandomRevision < 1)
            throw new IllegalArgumentException("Invalid random protocol revision");
        ExtensionTypes.text(stableOwnerFeatureId, "random owner");
        ExtensionTypes.text(stableSlotId, "random slot");
        java.util.Objects.requireNonNull(moduleId);
    }
    public long bits(String parameterKey, int attempt) {
        ExtensionTypes.text(parameterKey, "parameter random key");
        if (attempt < 0) throw new IllegalArgumentException("Negative candidate attempt");
        String key = ExtensionTypes.token(worldSeed) + ExtensionTypes.token(coreRandomProtocolRevision)
                + ExtensionTypes.token(stableOwnerFeatureId) + ExtensionTypes.token(moduleId)
                + ExtensionTypes.token(moduleRandomRevision) + ExtensionTypes.token(stableSlotId)
                + ExtensionTypes.token(parameterKey) + ExtensionTypes.token(attempt);
        return Long.parseUnsignedLong(ExtensionTypes.hash(key).substring(0, 16), 16);
    }
    public double unit(String parameterKey, int attempt) { return (bits(parameterKey, attempt) >>> 11) * 0x1.0p-53; }
}
