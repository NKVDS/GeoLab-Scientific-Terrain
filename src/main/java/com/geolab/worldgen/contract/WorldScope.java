package com.geolab.worldgen.contract;

import java.util.Locale;

/** Saved declaration selecting which part of the relational world model is requested. */
public enum WorldScope {
    REGIONAL_ALPINE("regional_alpine"),
    GLOBAL("global");

    private final String id;

    WorldScope(String id) { this.id = id; }

    public String id() { return id; }

    public static WorldScope fromId(String id) {
        if (id == null) throw new IllegalArgumentException("Missing world scope");
        String normalized = id.trim().toLowerCase(Locale.ROOT);
        for (WorldScope scope : values()) if (scope.id.equals(normalized)) return scope;
        throw new IllegalArgumentException("Unknown world scope: " + id);
    }
}
