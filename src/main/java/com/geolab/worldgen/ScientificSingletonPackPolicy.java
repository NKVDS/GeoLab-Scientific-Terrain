package com.geolab.worldgen;

/** Eligibility only; a zero-bit claim from a generator is never sufficient. */
public final class ScientificSingletonPackPolicy {
    public static final String PROPERTY = "geolab.experimentalSingletonPack";

    private ScientificSingletonPackPolicy() {}

    public static boolean enabled(String value) {
        if (value == null) return true;
        if ("false".equals(value)) return false;
        if ("true".equals(value)) return true;
        throw new IllegalArgumentException(PROPERTY + " must be exactly true or false");
    }

    public static boolean compatibleSize(int storageSize, int entryCount) {
        return storageSize > 0 && storageSize == entryCount;
    }
}
