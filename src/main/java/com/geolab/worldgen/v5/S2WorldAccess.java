package com.geolab.worldgen.v5;

import com.geolab.worldgen.height.TallWorldCapabilities;
import java.util.Optional;
import java.util.OptionalLong;

/** Generation identity for S2 worlds, bound atomically alongside tall-world identity. */
public interface S2WorldAccess {
    OptionalLong geolab$s2Seed();

    Optional<String> geolab$s2Model();

    Optional<String> geolab$s2GenerationIdentity();

    default Optional<S2WorldNbt.Identity> geolab$s2Identity() {
        return Optional.empty();
    }

    /** Validate all fresh-world S2 metadata before committing tall and S2 identities together. */
    void geolab$commitFreshS2World(long seed, String model, String generationIdentity,
                                   TallWorldCapabilities capabilities);

    default void geolab$commitFreshS2WorldIdentity(S2WorldNbt.Identity identity,
                                                   TallWorldCapabilities capabilities) {
        geolab$commitFreshS2World(
                identity.seed(),
                identity.model(),
                identity.generationIdentity(),
                capabilities);
    }
}
