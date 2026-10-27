package com.geolab.worldgen.v5;

import java.util.Optional;

/** Generation identity is separate from the reusable tall-world transport envelope. */
public interface V5S1WorldAccess {
    Optional<V5S1Scene> geolab$v5Scene();
    Optional<String> geolab$v5GenerationIdentity();
    void geolab$attachFreshV5Scene(V5S1Scene scene, String generationIdentity);
}
