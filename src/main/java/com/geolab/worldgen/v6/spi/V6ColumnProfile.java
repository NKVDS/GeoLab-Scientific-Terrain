package com.geolab.worldgen.v6.spi;

import com.geolab.GeoLabRockBlocks;
import com.geolab.worldgen.geology.ScientificDepositType;
import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import java.util.Objects;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;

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
        SurfaceWaterKind surfaceWaterKind
) {
    public static final int NO_WATER = Integer.MIN_VALUE;
    public static final int STRATA_DEPTH_M = 96;

    public enum IcePhase {
        NONE,
        DENSE_GLACIER_CORE,
        TEMPERATE_PACKED_ICE,
        ABLATING_SURFACE_ICE,
        DEBRIS_MANTLED_ICE_CORE
    }

    public enum SurfaceWaterKind {
        NONE, STANDING, FLOWING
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

    public V6ColumnProfile {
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
        return surfaceWaterKind == SurfaceWaterKind.STANDING && hasSurfaceWater();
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
        return withSnow;
    }

    /**
     * Resolves exact Minecraft {@link BlockState} at world coordinate {@code y} (where elevation H = y + 1024),
     * using {@link FoundationFieldBus} for 3D dipping strata in the upper 96 m of exposed bedrock.
     */
    public BlockState blockStateAt(int y, FoundationFieldBus fieldBus) {
        if (fieldBus != null && isExposedStratum(y)) {
            var rock = fieldBus.lithologyAt(worldX, V6WorldIdentity.toTrueElevationMetres(y), worldZ).rockType();
            return GeoLabRockBlocks.block(rock).defaultBlockState();
        }
        return blockStateWithStrata(y, null);
    }

    private boolean isExposedStratum(int y) {
        return y < bedrockTopY && y >= bedrockTopY - STRATA_DEPTH_M;
    }

    public BlockState blockStateWithStrata(int y, FoundationFieldBus.LithologyColumn strata) {
        if (y > topY()) {
            return Blocks.AIR.defaultBlockState();
        }
        if (y <= bedrockTopY) {
            if (y == bedrockTopY) {
                return GeoLabRockBlocks.block(surfaceBedrock).defaultBlockState();
            }
            if (strata != null && isExposedStratum(y)) {
                ScientificRockType strataRock = strata.rockAt(V6WorldIdentity.toTrueElevationMetres(y));
                return GeoLabRockBlocks.block(strataRock).defaultBlockState();
            }
            return GeoLabRockBlocks.block(basalBedrock).defaultBlockState();
        }

        if (icePhase == IcePhase.DEBRIS_MANTLED_ICE_CORE && iceThicknessBlocks > 0) {
            int iceTop = bedrockTopY + iceThicknessBlocks;
            if (y <= iceTop) {
                if (subglacialCavityBlocks > 0 && y <= bedrockTopY + subglacialCavityBlocks) {
                    return y == bedrockTopY + 1 ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
                }
                return (y <= bedrockTopY + (iceThicknessBlocks * 2) / 3)
                        ? Blocks.BLUE_ICE.defaultBlockState()
                        : Blocks.PACKED_ICE.defaultBlockState();
            }
            int mantleTillTop = iceTop + depositThicknessBlocks;
            if (y <= mantleTillTop) {
                // Supraglacial mantle uses cohesive GLACIAL_TILL / WEATHERED_REGOLITH (non-falling) over ice
                ScientificDepositType safeMantle = (depositType != null && !depositType.gravityFalling())
                        ? depositType
                        : ScientificDepositType.GLACIAL_TILL;
                return GeoLabRockBlocks.depositBlock(safeMantle).defaultBlockState();
            }
            int clastTop = mantleTillTop + erraticClastBlocks;
            if (y <= clastTop && erraticClastRock != null) {
                return GeoLabRockBlocks.block(erraticClastRock).defaultBlockState();
            }
        } else {
            int depTop = bedrockTopY + depositThicknessBlocks;
            if (y <= depTop && depositType != null) {
                return GeoLabRockBlocks.depositBlock(depositType).defaultBlockState();
            }
            int clastTop = depTop + erraticClastBlocks;
            if (y <= clastTop && erraticClastRock != null) {
                return GeoLabRockBlocks.block(erraticClastRock).defaultBlockState();
            }
            if (iceThicknessBlocks > 0 && icePhase != IcePhase.NONE) {
                int iceBase = clastTop;
                int iceTop = iceBase + iceThicknessBlocks;
                if (y <= iceTop) {
                    if (subglacialCavityBlocks > 0 && y <= iceBase + subglacialCavityBlocks) {
                        return y == iceBase + 1 ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
                    }
                    return switch (icePhase) {
                        case DENSE_GLACIER_CORE -> (y <= iceTop - 3)
                                ? Blocks.BLUE_ICE.defaultBlockState()
                                : Blocks.PACKED_ICE.defaultBlockState();
                        case TEMPERATE_PACKED_ICE -> (y <= iceBase + iceThicknessBlocks / 3)
                                ? Blocks.BLUE_ICE.defaultBlockState()
                                : Blocks.PACKED_ICE.defaultBlockState();
                        case ABLATING_SURFACE_ICE -> (y == iceTop && snowBlocks == 0)
                                ? Blocks.ICE.defaultBlockState()
                                : Blocks.PACKED_ICE.defaultBlockState();
                        default -> Blocks.PACKED_ICE.defaultBlockState();
                    };
                }
            }
        }

        int solidTop = solidOrIceTopY();
        if (hasSurfaceWater()) {
            if (y <= waterSurfaceY) {
                if (hasFlowingWater() && waterSurfaceY > solidTop + 1 && y > solidTop + 1)
                    return Blocks.WATER.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL, 8);
                return Blocks.WATER.defaultBlockState();
            }
            return Blocks.AIR.defaultBlockState();
        }

        int snowBlockTop = solidTop + snowBlocks;
        if (y <= snowBlockTop) {
            return Blocks.SNOW_BLOCK.defaultBlockState();
        }
        if (snowLayers > 0 && y == snowBlockTop + 1) {
            return Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, snowLayers);
        }
        return Blocks.AIR.defaultBlockState();
    }
}
