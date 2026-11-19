package com.geolab.worldgen.geology;

/**
 * Batch-1 provenance-separated Quaternary unconsolidated surface deposits.
 *
 * <p>Directly maps the vertical {@code ColumnHorizons} provenance ledger onto distinct,
 * geologically honest teaching blocks:
 * <ul>
 *   <li>{@link #WEATHERED_REGOLITH}: In-situ frost-jointed/chemically weathered saprolite ({@code h_regolith});
 *       retains structural interlocking so it does not free-fall under gravity.</li>
 *   <li>{@link #TALUS_BRECCIA}: Foot-slope rockfall/scree angular clasts ({@code h_talus});
 *       cohesionless open-framework rubble that obeys gravity collapse when undermined.</li>
 *   <li>{@link #GLACIAL_TILL}: Subglacial/moraine diamicton ({@code h_glacial_till});
 *       overconsolidated clay-silt rock-flour matrix with true apparent cohesion, standing in steep moraines.</li>
 *   <li>{@link #ALLUVIAL_GRAVEL}: High-energy channel/fan rounded bedload ({@code h_alluvial} coarse facies);
 *       cohesionless water-sorted gravel that obeys gravity collapse when undermined.</li>
 *   <li>{@link #ALLUVIAL_SILT}: Low-energy floodplain/basin/lacustrine suspended load ({@code h_alluvial} fine facies);
 *       damp cohesive fine silt with slight footstep drag ({@code speedFactor = 0.95F}).</li>
 * </ul>
 */
public enum ScientificDepositType {
    WEATHERED_REGOLITH(
            "weathered_regolith",
            HorizonRole.REGOLITH,
            false,
            0.85F,
            2.0F,
            1.0F,
            true,
            AcousticProfile.PACKED_MUD,
            MapTone.EARTHY_REGOLITH,
            0),
    TALUS_BRECCIA(
            "talus_breccia",
            HorizonRole.TALUS,
            true,
            0.75F,
            1.5F,
            1.0F,
            true,
            AcousticProfile.GRAVEL,
            MapTone.ANGULAR_SCREE,
            0x8E8E90FF),
    GLACIAL_TILL(
            "glacial_till",
            HorizonRole.GLACIAL_TILL,
            false,
            1.00F,
            3.0F,
            1.0F,
            true,
            AcousticProfile.PACKED_MUD,
            MapTone.TILL_DIAMICTON,
            0),
    ALLUVIAL_GRAVEL(
            "alluvial_gravel",
            HorizonRole.ALLUVIAL_COARSE,
            true,
            0.65F,
            1.2F,
            1.0F,
            false,
            AcousticProfile.GRAVEL,
            MapTone.RIVER_GRAVEL,
            0x988C76FF),
    ALLUVIAL_SILT(
            "alluvial_silt",
            HorizonRole.ALLUVIAL_FINE,
            false,
            0.55F,
            1.0F,
            0.95F,
            false,
            AcousticProfile.MUD,
            MapTone.DAMP_SILT,
            0);

    public enum HorizonRole { REGOLITH, TALUS, GLACIAL_TILL, ALLUVIAL_COARSE, ALLUVIAL_FINE }
    public enum AcousticProfile { GRAVEL, PACKED_MUD, MUD }
    public enum MapTone { EARTHY_REGOLITH, ANGULAR_SCREE, TILL_DIAMICTON, RIVER_GRAVEL, DAMP_SILT }

    private final String path;
    private final HorizonRole horizonRole;
    private final boolean gravityFalling;
    private final float destroyTime;
    private final float explosionResistance;
    private final float speedFactor;
    private final boolean pickaxeAlsoEfficient;
    private final AcousticProfile acousticProfile;
    private final MapTone mapTone;
    private final int dustColorRgba;

    ScientificDepositType(
            String path,
            HorizonRole horizonRole,
            boolean gravityFalling,
            float destroyTime,
            float explosionResistance,
            float speedFactor,
            boolean pickaxeAlsoEfficient,
            AcousticProfile acousticProfile,
            MapTone mapTone,
            int dustColorRgba) {
        this.path = path;
        this.horizonRole = horizonRole;
        this.gravityFalling = gravityFalling;
        this.destroyTime = destroyTime;
        this.explosionResistance = explosionResistance;
        this.speedFactor = speedFactor;
        this.pickaxeAlsoEfficient = pickaxeAlsoEfficient;
        this.acousticProfile = acousticProfile;
        this.mapTone = mapTone;
        this.dustColorRgba = dustColorRgba;
    }

    public String path() { return path; }
    public String blockId() { return "geolab:" + path; }
    public HorizonRole horizonRole() { return horizonRole; }
    /** True for cohesionless clastic deposits ({@code ColoredFallingBlock} in Minecraft). */
    public boolean gravityFalling() { return gravityFalling; }
    public float destroyTime() { return destroyTime; }
    public float explosionResistance() { return explosionResistance; }
    public float speedFactor() { return speedFactor; }
    /** Stony diamicton/talus/regolith allow both shovel and pickaxe excavation in field teaching. */
    public boolean pickaxeAlsoEfficient() { return pickaxeAlsoEfficient; }
    public AcousticProfile acousticProfile() { return acousticProfile; }
    public MapTone mapTone() { return mapTone; }
    public int dustColorRgba() { return dustColorRgba; }
}
