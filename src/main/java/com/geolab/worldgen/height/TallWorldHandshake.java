package com.geolab.worldgen.height;

import java.util.Objects;

/** Immutable compatibility claim exchanged before a scientific tall world opens. */
public record TallWorldHandshake(int protocolVersion, String recipeFingerprint) {
    public TallWorldHandshake {
        if (protocolVersion <= 0) throw new IllegalArgumentException("Invalid tall-world protocol version");
        if (recipeFingerprint == null || recipeFingerprint.isBlank())
            throw new IllegalArgumentException("Missing tall-world recipe fingerprint");
    }

    public static TallWorldHandshake forSpec(TallWorldSpec spec) {
        return new TallWorldHandshake(TallWorldPositionCodec.VERSION, spec.fingerprint());
    }

    public boolean accepts(TallWorldHandshake peer) {
        return peer != null
                && protocolVersion == peer.protocolVersion
                && Objects.equals(recipeFingerprint, peer.recipeFingerprint);
    }

    public void requireCompatible(TallWorldHandshake peer) {
        if (!accepts(peer)) {
            throw new IllegalStateException("Scientific tall-world client/server capability mismatch");
        }
    }
}
