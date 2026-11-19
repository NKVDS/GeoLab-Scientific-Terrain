package com.geolab.worldgen.geology;

import java.util.Optional;

/**
 * Batch-1 consolidated bedrock visual & gameplay identities for the dedicated materials palette.
 * Mixes representative rock species (granite, andesite, basalt, sandstone, mudstone, limestone,
 * slate, marble, quartzite, hornfels) with higher-level genetic/petrological categories
 * (intermediate intrusive, mafic intrusive, pyroclastic tuff, conglomerate, schist, gneiss).
 *
 * <p>Gameplay hardness, blast resistance, tool tier, and acoustic profile mirror real-world
 * petrophysics (Mohs hardness, bulk density, UCS, cleavage/foliation), while internal numerical
 * geomorphic operators remain governed by {@link GeologicalMaterial}.
 */
public enum ScientificRockType {
    // --- Sedimentary ---
    SANDSTONE("sandstone", GeologicalMaterial.Lithology.SANDSTONE, false,
            1.4F, 4.5F, false, AcousticProfile.STONE, MapTone.SAND_BUFF, 6.0, 2350),
    MUDSTONE("mudstone", GeologicalMaterial.Lithology.MUDSTONE, false,
            0.9F, 3.0F, false, AcousticProfile.TUFF, MapTone.CLAY_SLATE, 3.0, 2250),
    LIMESTONE("limestone", GeologicalMaterial.Lithology.CARBONATE_ROCK, false,
            1.6F, 5.5F, false, AcousticProfile.CALCITE, MapTone.PALE_CARBONATE, 3.5, 2550),
    CONGLOMERATE("conglomerate", GeologicalMaterial.Lithology.CONGLOMERATE, false,
            1.8F, 6.0F, false, AcousticProfile.STONE, MapTone.SAND_BUFF, 5.5, 2450),

    // --- Metamorphic ---
    QUARTZITE("quartzite", GeologicalMaterial.Lithology.QUARTZITE_PROXY, false,
            3.5F, 11.0F, true, AcousticProfile.STONE, MapTone.QUARTZ_LIGHT, 7.0, 2650),
    HORNFELS("hornfels", GeologicalMaterial.Lithology.HORNFELS_PROXY, false,
            2.7F, 8.5F, true, AcousticProfile.DEEPSLATE, MapTone.DARK_MAFIC, 6.5, 2750),
    MARBLE("marble", GeologicalMaterial.Lithology.MARBLE_PROXY, false,
            1.8F, 6.0F, false, AcousticProfile.CALCITE, MapTone.QUARTZ_LIGHT, 3.5, 2700),
    SLATE("slate", GeologicalMaterial.Lithology.SLATE_PROXY, true,
            1.8F, 6.0F, false, AcousticProfile.DEEPSLATE, MapTone.CLAY_SLATE, 4.5, 2720),
    SCHIST("schist", GeologicalMaterial.Lithology.SCHIST_PROXY, true,
            1.9F, 6.0F, false, AcousticProfile.DEEPSLATE, MapTone.CLAY_SLATE, 4.5, 2760),
    GNEISS("gneiss", GeologicalMaterial.Lithology.GNEISS_PROXY, true,
            2.8F, 9.0F, true, AcousticProfile.DEEPSLATE, MapTone.NEUTRAL_STONE, 6.5, 2780),

    // --- Igneous (Intrusive & Extrusive/Pyroclastic) ---
    GRANITE("granite", GeologicalMaterial.Lithology.GRANITIC_INTRUSIVE, false,
            2.8F, 9.0F, true, AcousticProfile.STONE, MapTone.WARM_GRANITE, 6.5, 2670),
    INTERMEDIATE_INTRUSIVE("intermediate_intrusive", GeologicalMaterial.Lithology.INTERMEDIATE_INTRUSIVE, false,
            2.6F, 8.5F, true, AcousticProfile.STONE, MapTone.NEUTRAL_STONE, 6.0, 2800),
    MAFIC_INTRUSIVE("mafic_intrusive", GeologicalMaterial.Lithology.MAFIC_INTRUSIVE_PROXY, false,
            3.0F, 9.5F, true, AcousticProfile.DEEPSLATE, MapTone.DARK_MAFIC, 6.5, 2950),
    ANDESITE("andesite", GeologicalMaterial.Lithology.ANDESITE, false,
            2.2F, 7.5F, false, AcousticProfile.STONE, MapTone.NEUTRAL_STONE, 5.8, 2650),
    BASALT("basalt", GeologicalMaterial.Lithology.BASALT, true,
            2.5F, 8.5F, false, AcousticProfile.BASALT, MapTone.CHARCOAL_BASALT, 6.0, 2900),
    PYROCLASTIC_TUFF("pyroclastic_tuff", GeologicalMaterial.Lithology.CONSOLIDATED_TUFF, false,
            1.1F, 4.0F, false, AcousticProfile.TUFF, MapTone.ASH_TUFF, 3.5, 1950);

    public enum AcousticProfile { STONE, DEEPSLATE, CALCITE, BASALT, TUFF }
    public enum MapTone { NEUTRAL_STONE, SAND_BUFF, CLAY_SLATE, PALE_CARBONATE, QUARTZ_LIGHT, WARM_GRANITE, DARK_MAFIC, CHARCOAL_BASALT, ASH_TUFF }

    private final String path;
    private final GeologicalMaterial.Lithology lithology;
    private final boolean oriented;
    private final float destroyTime;
    private final float explosionResistance;
    private final boolean requiresStoneTool;
    private final AcousticProfile acousticProfile;
    private final MapTone mapTone;
    private final double mohsReference;
    private final int bulkDensityKgM3;

    ScientificRockType(String path, GeologicalMaterial.Lithology lithology, boolean oriented,
            float destroyTime, float explosionResistance, boolean requiresStoneTool,
            AcousticProfile acousticProfile, MapTone mapTone,
            double mohsReference, int bulkDensityKgM3) {
        this.path = path;
        this.lithology = lithology;
        this.oriented = oriented;
        this.destroyTime = destroyTime;
        this.explosionResistance = explosionResistance;
        this.requiresStoneTool = requiresStoneTool;
        this.acousticProfile = acousticProfile;
        this.mapTone = mapTone;
        this.mohsReference = mohsReference;
        this.bulkDensityKgM3 = bulkDensityKgM3;
    }

    public String path() { return path; }
    public String blockId() { return "geolab:" + path; }
    public GeologicalMaterial.Lithology lithology() { return lithology; }
    public boolean oriented() { return oriented; }
    public float destroyTime() { return destroyTime; }
    public float explosionResistance() { return explosionResistance; }
    public boolean requiresStoneTool() { return requiresStoneTool; }
    public AcousticProfile acousticProfile() { return acousticProfile; }
    public MapTone mapTone() { return mapTone; }
    public double mohsReference() { return mohsReference; }
    public int bulkDensityKgM3() { return bulkDensityKgM3; }

    public static Optional<ScientificRockType> forLithology(GeologicalMaterial.Lithology lithology) {
        return Optional.ofNullable(switch (java.util.Objects.requireNonNull(lithology)) {
            case SANDSTONE -> SANDSTONE;
            case MUDSTONE -> MUDSTONE;
            case CARBONATE_ROCK -> LIMESTONE;
            case CONGLOMERATE -> CONGLOMERATE;
            case QUARTZITE_PROXY -> QUARTZITE;
            case HORNFELS_PROXY -> HORNFELS;
            case MARBLE_PROXY -> MARBLE;
            case SLATE_PROXY -> SLATE;
            case SCHIST_PROXY -> SCHIST;
            case GNEISS_PROXY -> GNEISS;
            case GRANITIC_INTRUSIVE -> GRANITE;
            case INTERMEDIATE_INTRUSIVE -> INTERMEDIATE_INTRUSIVE;
            case MAFIC_INTRUSIVE_PROXY -> MAFIC_INTRUSIVE;
            case ANDESITE -> ANDESITE;
            case BASALT -> BASALT;
            case CONSOLIDATED_TUFF -> PYROCLASTIC_TUFF;
            default -> null;
        });
    }
}
