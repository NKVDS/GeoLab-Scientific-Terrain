package com.geolab.worldgen.v5;

import com.geolab.worldgen.height.TallWorldCapabilities;
import java.util.Optional;

/** Generation identity is separate from the reusable tall-world transport envelope. */
public interface V5S1WorldAccess {
    Optional<V5S1Scene> geolab$v5Scene();
    Optional<String> geolab$v5GenerationIdentity();
    /** Validate all fresh-world metadata before committing its tall and V5 identities together. */
    void geolab$commitFreshV5World(V5S1Scene scene, String generationIdentity, TallWorldCapabilities capabilities);
}
