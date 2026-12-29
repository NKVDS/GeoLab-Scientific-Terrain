package com.geolab.worldgen.v6.core;

import com.geolab.worldgen.height.TallWorldCapabilities;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * Level-data access contract implemented on {@code PrimaryLevelData} for V6 tall worlds.
 */
public interface V6WorldAccess {
    Optional<V6WorldIdentity> geolab$v6Identity();

    default OptionalLong geolab$v6Seed() {
        return geolab$v6Identity().map(id -> OptionalLong.of(id.worldSeed())).orElse(OptionalLong.empty());
    }

    void geolab$commitFreshV6WorldIdentity(V6WorldIdentity identity, TallWorldCapabilities capabilities);
}
