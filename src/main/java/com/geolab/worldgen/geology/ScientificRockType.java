package com.geolab.worldgen.geology;

import java.util.Optional;

/** Visual identities for the explicit materials-v3 palette, not new geological evidence. */
public enum ScientificRockType {
    SANDSTONE("sandstone", GeologicalMaterial.Lithology.SANDSTONE, false),
    MUDSTONE("mudstone", GeologicalMaterial.Lithology.MUDSTONE, false),
    LIMESTONE("limestone", GeologicalMaterial.Lithology.CARBONATE_ROCK, false),
    QUARTZITE("quartzite", GeologicalMaterial.Lithology.QUARTZITE_PROXY, false),
    HORNFELS("hornfels", GeologicalMaterial.Lithology.HORNFELS_PROXY, false),
    MARBLE("marble", GeologicalMaterial.Lithology.MARBLE_PROXY, false),
    SCHIST("schist", GeologicalMaterial.Lithology.SCHIST_PROXY, true),
    GNEISS("gneiss", GeologicalMaterial.Lithology.GNEISS_PROXY, true);

    private final String path;
    private final GeologicalMaterial.Lithology lithology;
    private final boolean oriented;

    ScientificRockType(String path, GeologicalMaterial.Lithology lithology, boolean oriented) {
        this.path = path;
        this.lithology = lithology;
        this.oriented = oriented;
    }

    public String path() { return path; }
    public String blockId() { return "geolab:" + path; }
    public GeologicalMaterial.Lithology lithology() { return lithology; }
    public boolean oriented() { return oriented; }

    public static Optional<ScientificRockType> forLithology(GeologicalMaterial.Lithology lithology) {
        return Optional.ofNullable(switch (java.util.Objects.requireNonNull(lithology)) {
            case SANDSTONE -> SANDSTONE;
            case MUDSTONE -> MUDSTONE;
            case CARBONATE_ROCK -> LIMESTONE;
            case QUARTZITE_PROXY -> QUARTZITE;
            case HORNFELS_PROXY -> HORNFELS;
            case MARBLE_PROXY -> MARBLE;
            case SCHIST_PROXY -> SCHIST;
            case GNEISS_PROXY -> GNEISS;
            default -> null;
        });
    }
}
