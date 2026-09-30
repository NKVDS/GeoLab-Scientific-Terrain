package com.geolab.worldgen.height;

import java.util.Optional;

/**
 * The only resolver for the scientific tall-world recipe.
 *
 * <p>Returning an empty result for ordinary or legacy worlds is deliberate:
 * those worlds retain their existing height semantics and are never migrated
 * by this path. The engine adapter may consume the returned recipe only after
 * its real coordinate, storage, network and client checks have passed.</p>
 */
public final class TallWorldRecipeGate {
    private TallWorldRecipeGate() {
    }

    public static Optional<TallWorldSpec> resolve(String presetId) {
        if (!TallWorldSpec.SCIENTIFIC_REGION_PRESET.equals(presetId)) {
            return Optional.empty();
        }
        return Optional.of(TallWorldSpec.forPreset(presetId));
    }

    public static TallWorldSpec require(String presetId) {
        return resolve(presetId).orElseThrow(() ->
                new IllegalStateException("Tall-world recipe requires the scientific-region terrain preset"));
    }

    public static boolean permits(String presetId) {
        return TallWorldSpec.SCIENTIFIC_REGION_PRESET.equals(presetId);
    }
}
