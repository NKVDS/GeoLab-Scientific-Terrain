package com.geolab.worldgen.contract;

import java.util.Objects;

/** SHA-256 identity of a canonical contract snapshot. */
public record RecipeFingerprint(String hex) {
    public RecipeFingerprint {
        Objects.requireNonNull(hex, "hex");
        if (!hex.matches("[0-9a-f]{64}")) throw new IllegalArgumentException("Expected lowercase SHA-256");
    }

    @Override public String toString() { return hex; }
}
