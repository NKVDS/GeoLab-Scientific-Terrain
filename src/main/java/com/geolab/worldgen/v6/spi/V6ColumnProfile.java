package com.geolab.worldgen.v6.spi;

import com.geolab.worldgen.geology.ScientificDepositType;
import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import java.util.Objects;

/**
 * Single-pass 1m column realization contract produced by MainGenerator (MG) and audited by MainChecker (MC).
 *
 * <p>Strictly enforces:</p>
 * <ul>
 *   <li>Proprietary {@link ScientificRockType} and {@link ScientificDepositType} primary palette</li>
 *   <li>3D dipping strata &amp; contact metamorphic aureole bedrock realization</li>
 *   <li>Solid non-falling support beneath cohesionless gravity deposits ({@code TALUS_BRECCIA}, {@code ALLUVIAL_GRAVEL})</li>
 *   <li>Zero artificial ring walls around standing water bodies</li>
 * </ul>
 */
public record V6ColumnProfile(
        int worldX,
        int worldZ,
        String moduleId,
        String subsystemId,
        String situationId,
        int bedrockTopY,
        ScientificRockType basalBedrock,
        ScientificRockType surfaceBedrock,
        ScientificDepositType depositType,
        int depositThicknessBlocks,
        ScientificRockType erraticClastRock,
        int erraticClastBlocks,
        IcePhase icePhase,
        int iceThicknessBlocks,
        int subglacialCavityBlocks,
        int waterSurfaceY,
        int snowBlocks,
        int snowLayers,
        LithologyProvenanceVector provenance,
        double localSlopeTan,
        double geothermalFluxMwM2,
        SurfaceWaterKind surfaceWaterKind,
        Cover groundCover,
        int flowLevel,
        int groundwaterY,
        Plant plant,
        int groundIceDepth
) {
    public static final int NO_WATER = Integer.MIN_VALUE;
    public static final int STRATA_DEPTH_M = 96;

    public enum IcePhase {
        NONE,
        DENSE_GLACIER_CORE,
        TEMPERATE_PACKED_ICE,
        ABLATING_SURFACE_ICE,
        DEBRIS_MANTLED_ICE_CORE,
        COLD_BASED_ICE
    }

    public enum Cover {
        NONE(""), SKELETAL("薄层砾质土"), WET_SOIL("湿地泥土"), SNOWBED("雪窝苔藓"),
        TUNDRA("高山苔原"), STEPPE("干草原土"), MEADOW("草甸土");

        private final String label;
        Cover(String label) { this.label=label; }
        public String label() { return label; }
    }

    public enum Plant {
        NONE(""), GRASS("草本"), DRY_GRASS("旱生短草"), SHRUB("矮灌丛"), FERN("湿生草本"), MOSS("苔藓垫");
        private final String label;
        Plant(String label) { this.label=label; }
        public String label() { return label; }
    }

    public enum SurfaceWaterKind {
        NONE, STANDING, FLOWING, ICE_COVERED
    }

    public V6ColumnProfile(int worldX, int worldZ, String moduleId, String subsystemId, String situationId,
                           int bedrockTopY, ScientificRockType basalBedrock, ScientificRockType surfaceBedrock,
                           ScientificDepositType depositType, int depositThicknessBlocks,
                           ScientificRockType erraticClastRock, int erraticClastBlocks, IcePhase icePhase,
                           int iceThicknessBlocks, int subglacialCavityBlocks, int waterSurfaceY,
                           int snowBlocks, int snowLayers, LithologyProvenanceVector provenance,
                           double localSlopeTan, double geothermalFluxMwM2) {
        this(worldX, worldZ, moduleId, subsystemId, situationId, bedrockTopY, basalBedrock, surfaceBedrock,
                depositType, depositThicknessBlocks, erraticClastRock, erraticClastBlocks, icePhase,
                iceThicknessBlocks, subglacialCavityBlocks, waterSurfaceY, snowBlocks, snowLayers,
                provenance, localSlopeTan, geothermalFluxMwM2,
                waterSurfaceY == NO_WATER ? SurfaceWaterKind.NONE : SurfaceWaterKind.STANDING);
    }

    public V6ColumnProfile(int worldX, int worldZ, String moduleId, String subsystemId, String situationId,
                           int bedrockTopY, ScientificRockType basalBedrock, ScientificRockType surfaceBedrock,
                           ScientificDepositType depositType, int depositThicknessBlocks,
                           ScientificRockType erraticClastRock, int erraticClastBlocks, IcePhase icePhase,
                           int iceThicknessBlocks, int subglacialCavityBlocks, int waterSurfaceY,
                           int snowBlocks, int snowLayers, LithologyProvenanceVector provenance,
                           double localSlopeTan, double geothermalFluxMwM2, SurfaceWaterKind surfaceWaterKind) {
        this(worldX, worldZ, moduleId, subsystemId, situationId, bedrockTopY, basalBedrock, surfaceBedrock,
                depositType, depositThicknessBlocks, erraticClastRock, erraticClastBlocks, icePhase,
                iceThicknessBlocks, subglacialCavityBlocks, waterSurfaceY, snowBlocks, snowLayers,
                provenance, localSlopeTan, geothermalFluxMwM2,
                surfaceWaterKind, Cover.NONE, 0, NO_WATER);
    }

    public V6ColumnProfile(int worldX, int worldZ, String moduleId, String subsystemId, String situationId,
                           int bedrockTopY, ScientificRockType basalBedrock, ScientificRockType surfaceBedrock,
                           ScientificDepositType depositType, int depositThicknessBlocks,
                           ScientificRockType erraticClastRock, int erraticClastBlocks, IcePhase icePhase,
                           int iceThicknessBlocks, int subglacialCavityBlocks, int waterSurfaceY,
                           int snowBlocks, int snowLayers, LithologyProvenanceVector provenance,
                           double localSlopeTan, double geothermalFluxMwM2, SurfaceWaterKind surfaceWaterKind, Cover cover) {
        this(worldX, worldZ, moduleId, subsystemId, situationId, bedrockTopY, basalBedrock, surfaceBedrock,
                depositType, depositThicknessBlocks, erraticClastRock, erraticClastBlocks, icePhase,
                iceThicknessBlocks, subglacialCavityBlocks, waterSurfaceY, snowBlocks, snowLayers,
                provenance, localSlopeTan, geothermalFluxMwM2,
                surfaceWaterKind, cover, 0, NO_WATER);
    }

    public V6ColumnProfile(int worldX, int worldZ, String moduleId, String subsystemId, String situationId,
                           int bedrockTopY, ScientificRockType basalBedrock, ScientificRockType surfaceBedrock,
                           ScientificDepositType depositType, int depositThicknessBlocks,
                           ScientificRockType erraticClastRock, int erraticClastBlocks, IcePhase icePhase,
                           int iceThicknessBlocks, int subglacialCavityBlocks, int waterSurfaceY,
                           int snowBlocks, int snowLayers, LithologyProvenanceVector provenance,
                           double localSlopeTan, double geothermalFluxMwM2, SurfaceWaterKind surfaceWaterKind, Cover cover,
                           int flowLevel, int groundwaterY) {
        this(worldX,worldZ,moduleId,subsystemId,situationId,bedrockTopY,basalBedrock,surfaceBedrock,
                depositType,depositThicknessBlocks,erraticClastRock,erraticClastBlocks,icePhase,
                iceThicknessBlocks,subglacialCavityBlocks,waterSurfaceY,snowBlocks,snowLayers,
                provenance,localSlopeTan,geothermalFluxMwM2,surfaceWaterKind,cover,flowLevel,groundwaterY,Plant.NONE,0);
    }

    public V6ColumnProfile {
        Objects.requireNonNull(plant,"plant");
        if (plant!=Plant.NONE && (groundCover==Cover.NONE || snowBlocks!=0 || snowLayers!=0))
            throw new IllegalArgumentException("Plant requires exposed soil");
        if (groundIceDepth<0 || groundIceDepth>0 && (groundIceDepth>=depositThicknessBlocks
                || depositType==null || depositType.gravityFalling() || iceThicknessBlocks!=0
                || erraticClastBlocks!=0 || waterSurfaceY!=NO_WATER))
            throw new IllegalArgumentException("Ground ice must be buried in stable sediment");
        if (flowLevel < 0 || flowLevel > 8 || flowLevel > 0 && surfaceWaterKind != SurfaceWaterKind.FLOWING)
            throw new IllegalArgumentException("Invalid flow level");
        if (groundwaterY != NO_WATER && (groundwaterY > bedrockTopY - 2 || groundwaterY < bedrockTopY - STRATA_DEPTH_M
                || iceThicknessBlocks > 0 || waterSurfaceY != NO_WATER))
            throw new IllegalArgumentException("Underground water requires a separate, covered horizon");
        Objects.requireNonNull(groundCover, "groundCover");
        if (groundCover != Cover.NONE && (depositThicknessBlocks==0 || iceThicknessBlocks>0
                || erraticClastBlocks>0 || waterSurfaceY!=NO_WATER || depositType==null || depositType.gravityFalling()))
            throw new IllegalArgumentException("Unstable or submerged ground cover");
        Objects.requireNonNull(moduleId, "moduleId");
        Objects.requireNonNull(subsystemId, "subsystemId");
        Objects.requireNonNull(situationId, "situationId");
        Objects.requireNonNull(basalBedrock, "basalBedrock");
        Objects.requireNonNull(surfaceBedrock, "surfaceBedrock");
        Objects.requireNonNull(icePhase, "icePhase");
        Objects.requireNonNull(provenance, "provenance");
        Objects.requireNonNull(surfaceWaterKind, "surfaceWaterKind");
        if ((waterSurfaceY == NO_WATER) != (surfaceWaterKind == SurfaceWaterKind.NONE)) {
            throw new IllegalArgumentException("Surface water kind must match the water elevation sentinel");
        }
        if (depositThicknessBlocks < 0 || erraticClastBlocks < 0 || iceThicknessBlocks < 0
                || subglacialCavityBlocks < 0 || snowBlocks < 0 || snowLayers < 0 || snowLayers > 7) {
            throw new IllegalArgumentException("Invalid V6ColumnProfile layer counts at (" + worldX + "," + worldZ + ")");
        }
        if (depositThicknessBlocks > 0 && depositType == null) {
            throw new IllegalArgumentException("Non-zero depositThicknessBlocks requires depositType");
        }
        if (erraticClastBlocks > 0 && erraticClastRock == null) {
            throw new IllegalArgumentException("Non-zero erraticClastBlocks requires erraticClastRock");
        }
        // Subglacial melt cavity portals may only exist beneath thick competent non-falling ice arches (>= 4m roof)
        if (subglacialCavityBlocks > 0 && iceThicknessBlocks < subglacialCavityBlocks + 4) {
            subglacialCavityBlocks = 0;
        }
        // Cohesionless falling deposits must never hover above a cavity
        if (subglacialCavityBlocks > 0 && depositType != null && depositType.gravityFalling()) {
            depositThicknessBlocks = 0;
            depositType = null;
        }
    }

    /** Top of consolidated bedrock + unconsolidated mineral deposit (before ice/water/snow). */
    public int mineralGroundTopY() {
        if (icePhase == IcePhase.DEBRIS_MANTLED_ICE_CORE && iceThicknessBlocks > 0) {
            return bedrockTopY;
        }
        return bedrockTopY + depositThicknessBlocks + erraticClastBlocks;
    }

    /** Top of solid/ice mass before standing water or snow layers. */
    public int solidOrIceTopY() {
        if (iceThicknessBlocks <= 0 || icePhase == IcePhase.NONE) {
            return bedrockTopY + depositThicknessBlocks + erraticClastBlocks;
        }
        if (icePhase == IcePhase.DEBRIS_MANTLED_ICE_CORE) {
            // Supraglacial debris mantle (till + parent-rock clasts) sits on top of the ablating ice core!
            // Note: GLACIAL_TILL and consolidated erratic rock blocks are non-falling solid blocks.
            return bedrockTopY + iceThicknessBlocks + depositThicknessBlocks + erraticClastBlocks;
        }
        return bedrockTopY + depositThicknessBlocks + erraticClastBlocks + iceThicknessBlocks;
    }

    public boolean hasSurfaceWater() {
        return waterSurfaceY != NO_WATER && waterSurfaceY > solidOrIceTopY();
    }

    public boolean hasStandingWater() {
        return (surfaceWaterKind==SurfaceWaterKind.STANDING || surfaceWaterKind==SurfaceWaterKind.ICE_COVERED)
                && hasSurfaceWater();
    }

    public boolean hasFlowingWater() {
        return surfaceWaterKind == SurfaceWaterKind.FLOWING && hasSurfaceWater();
    }

    /** Highest non-air Y coordinate occupied by this column. */
    public int topY() {
        int base = hasSurfaceWater() ? waterSurfaceY : solidOrIceTopY();
        if (hasSurfaceWater()) {
            return base;
        }
        int withSnow = base + snowBlocks + (snowLayers > 0 ? 1 : 0);
        return withSnow + (plant==Plant.NONE ? 0 : 1);
    }

    /** Stateless mapping into the native block palette or an offline metre-section renderer. */
    public interface Palette<T> {
        T rock(ScientificRockType rock);
        T deposit(ScientificDepositType type);
        default T soil(Cover cover, ScientificDepositType parent) { return deposit(parent); }
        default T plant(Plant plant) { return air(); }
        T air();
        T blueIce();
        T packedIce();
        T ice();
        T water(boolean falling);
        default T movingWater(int level) { return water(level == 8); }
        T snow(int layers); // 1..7 thin snow layers or 8 for a full block.
    }

    /** Direct 3-D lithology path, independent of the fast prepared strata path. */
    public <T> T materialAt(int y, FoundationFieldBus fieldBus, Palette<T> palette) {
        if (groundwaterY != NO_WATER && y == groundwaterY) return palette.water(false);
        if (fieldBus != null && isExposedStratum(y)) {
            var rock = fieldBus.lithologyAt(worldX, V6WorldIdentity.toTrueElevationMetres(y), worldZ).rockType();
            return palette.rock(rock);
        }
        return materialWithStrata(y, null, palette);
    }

    private boolean isExposedStratum(int y) {
        return y < bedrockTopY && y >= bedrockTopY - STRATA_DEPTH_M;
    }

    public <T> T materialWithStrata(int y, FoundationFieldBus.LithologyColumn strata, Palette<T> palette) {
        if (plant!=Plant.NONE && y==topY()) return palette.plant(plant);
        if (groundIceDepth>0 && y==solidOrIceTopY()-groundIceDepth) return palette.packedIce();
        if (groundwaterY != NO_WATER && y == groundwaterY) return palette.water(false);
        if (y > topY()) {
            return palette.air();
        }
        if (y <= bedrockTopY) {
            if (y == bedrockTopY) {
                return palette.rock(surfaceBedrock);
            }
            if (strata != null && isExposedStratum(y)) {
                ScientificRockType strataRock = strata.rockAt(V6WorldIdentity.toTrueElevationMetres(y));
                return palette.rock(strataRock);
            }
            return palette.rock(basalBedrock);
        }

        if (icePhase == IcePhase.DEBRIS_MANTLED_ICE_CORE && iceThicknessBlocks > 0) {
            int iceTop = bedrockTopY + iceThicknessBlocks;
            if (y <= iceTop) {
                if (subglacialCavityBlocks > 0 && y <= bedrockTopY + subglacialCavityBlocks) {
                    return y == bedrockTopY + 1 ? palette.water(false) : palette.air();
                }
                return (y <= bedrockTopY + (iceThicknessBlocks * 2) / 3)
                        ? palette.blueIce()
                        : palette.packedIce();
            }
            int mantleTillTop = iceTop + depositThicknessBlocks;
            if (y <= mantleTillTop) {
                // Supraglacial mantle uses cohesive GLACIAL_TILL / WEATHERED_REGOLITH (non-falling) over ice
                ScientificDepositType safeMantle = (depositType != null && !depositType.gravityFalling())
                        ? depositType
                        : ScientificDepositType.GLACIAL_TILL;
                return palette.deposit(safeMantle);
            }
            int clastTop = mantleTillTop + erraticClastBlocks;
            if (y <= clastTop && erraticClastRock != null) {
                return palette.rock(erraticClastRock);
            }
        } else {
            int depTop = bedrockTopY + depositThicknessBlocks;
            if (y <= depTop && depositType != null) {
                if (y==depTop && groundCover!=Cover.NONE) return palette.soil(groundCover,depositType);
                return palette.deposit(depositType);
            }
            int clastTop = depTop + erraticClastBlocks;
            if (y <= clastTop && erraticClastRock != null) {
                return palette.rock(erraticClastRock);
            }
            if (iceThicknessBlocks > 0 && icePhase != IcePhase.NONE) {
                int iceBase = clastTop;
                int iceTop = iceBase + iceThicknessBlocks;
                if (y <= iceTop) {
                    if (subglacialCavityBlocks > 0 && y <= iceBase + subglacialCavityBlocks) {
                        return y == iceBase + 1 ? palette.water(false) : palette.air();
                    }
                    return switch (icePhase) {
                        case DENSE_GLACIER_CORE, COLD_BASED_ICE -> (y <= iceTop - 3)
                                ? palette.blueIce()
                                : palette.packedIce();
                        case TEMPERATE_PACKED_ICE -> (y <= iceBase + iceThicknessBlocks / 3)
                                ? palette.blueIce()
                                : palette.packedIce();
                        case ABLATING_SURFACE_ICE -> (y == iceTop && snowBlocks == 0)
                                ? palette.ice()
                                : palette.packedIce();
                        default -> palette.packedIce();
                    };
                }
            }
        }

        int solidTop = solidOrIceTopY();
        if (hasSurfaceWater()) {
            if (y <= waterSurfaceY) {
                if (surfaceWaterKind==SurfaceWaterKind.ICE_COVERED && y==waterSurfaceY) return palette.ice();
                if (flowLevel > 0 && y == waterSurfaceY) return palette.movingWater(flowLevel);
                if (hasFlowingWater() && waterSurfaceY > solidTop + 1 && y > solidTop + 1
                        && !situationId.endsWith("/step_pool") && !subsystemId.equals("MOUNTAIN_VALLEY"))
                    return palette.water(true);
                return palette.water(false);
            }
            return palette.air();
        }

        int snowBlockTop = solidTop + snowBlocks;
        if (y <= snowBlockTop) {
            return palette.snow(8);
        }
        if (snowLayers > 0 && y == snowBlockTop + 1) {
            return palette.snow(snowLayers);
        }
        return palette.air();
    }
}
