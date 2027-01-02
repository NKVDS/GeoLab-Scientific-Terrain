package com.geolab.worldgen.v6.prebatch;

import com.geolab.worldgen.v6.spi.CheckerRuleRegistry;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import java.util.Objects;

/**
 * Immutable Pre-Batch output for a {@code 2048m x 2048m} world tile plus its {@code 1024m} halo
 * ({@code 4096m x 4096m} total window discretized at {@code 128m} macro lattice resolution = {@code 32 x 32} cells).
 *
 * <p>Frozen only after passing all {@link V6PreChecker} gates ({@code PC-01..PC-04}).</p>
 */
public final class FrozenPreBatchTile {
    public static final int CORE_SIZE_M = 2048;
    public static final int HALO_M = 1024;
    public static final int CELL_STEP_M = 128;
    public static final int CORE_CELLS = CORE_SIZE_M / CELL_STEP_M; // 16
    public static final int HALO_CELLS = HALO_M / CELL_STEP_M;      // 8
    public static final int GRID_DIM = CORE_CELLS + 2 * HALO_CELLS; // 32
    public static final int TOTAL_CELLS = GRID_DIM * GRID_DIM;      // 1024

    public enum MacroSubtype {
        AXIAL_CREST_ACCUMULATION_CORE,
        DEEP_INCISED_CIRQUE_TROUGH_BELT,
        FAULT_ESCARPMENT_MASSIF_FLANK,
        PROGLACIAL_PIEDMONT_TRANSITION
    }

    public static final int FLAG_GEOTHERMAL_ANOMALY = 1;
    public static final int FLAG_LOW_DIP_CAPROCK = 1 << 1;
    public static final int FLAG_PERMEABLE_CARBONATE = 1 << 2;
    public static final int FLAG_CONTACT_AUREOLE = 1 << 3;

    private final int tileX;
    private final int tileZ;
    private final int windowMinX;
    private final int windowMinZ;
    private final int acceptedAttempt;
    private final FoundationFieldBus fieldBus;
    private final String[] allocatedModuleIds;
    private final MacroSubtype[] macroSubtypes;
    private final String[] judgmentRuleIds;
    private final int[] edgeFlags;
    private final double[] potentialElevationM;
    private final int[] downstreamIndex; // -1 for window boundary sink, otherwise 0..1023 with strict lower potential
    private final CheckerRuleRegistry.AuditReport auditReport;

    public FrozenPreBatchTile(
            int tileX,
            int tileZ,
            int acceptedAttempt,
            FoundationFieldBus fieldBus,
            String[] allocatedModuleIds,
            MacroSubtype[] macroSubtypes,
            String[] judgmentRuleIds,
            int[] edgeFlags,
            double[] potentialElevationM,
            int[] downstreamIndex,
            CheckerRuleRegistry.AuditReport auditReport
    ) {
        this.tileX = tileX;
        this.tileZ = tileZ;
        this.windowMinX = tileX * CORE_SIZE_M - HALO_M;
        this.windowMinZ = tileZ * CORE_SIZE_M - HALO_M;
        this.acceptedAttempt = acceptedAttempt;
        this.fieldBus = Objects.requireNonNull(fieldBus, "fieldBus");
        this.allocatedModuleIds = allocatedModuleIds;
        this.macroSubtypes = macroSubtypes;
        this.judgmentRuleIds = judgmentRuleIds;
        this.edgeFlags = edgeFlags;
        this.potentialElevationM = potentialElevationM;
        this.downstreamIndex = downstreamIndex;
        this.auditReport = Objects.requireNonNull(auditReport, "auditReport");
    }

    public int tileX() { return tileX; }
    public int tileZ() { return tileZ; }
    public int windowMinX() { return windowMinX; }
    public int windowMinZ() { return windowMinZ; }
    public int acceptedAttempt() { return acceptedAttempt; }
    public FoundationFieldBus fieldBus() { return fieldBus; }
    public CheckerRuleRegistry.AuditReport auditReport() { return auditReport; }

    public static int tileCoordForBlock(int blockCoord) {
        return Math.floorDiv(blockCoord, CORE_SIZE_M);
    }

    public int cellIndexForWorld(int worldX, int worldZ) {
        int gx = Math.clamp(Math.floorDiv(worldX - windowMinX, CELL_STEP_M), 0, GRID_DIM - 1);
        int gz = Math.clamp(Math.floorDiv(worldZ - windowMinZ, CELL_STEP_M), 0, GRID_DIM - 1);
        return gz * GRID_DIM + gx;
    }

    public int cellCenterX(int gx) {
        return windowMinX + gx * CELL_STEP_M + CELL_STEP_M / 2;
    }

    public int cellCenterZ(int gz) {
        return windowMinZ + gz * CELL_STEP_M + CELL_STEP_M / 2;
    }

    public String moduleIdAtCell(int idx) { return allocatedModuleIds[idx]; }
    public MacroSubtype subtypeAtCell(int idx) { return macroSubtypes[idx]; }
    public String judgmentRuleAtCell(int idx) { return judgmentRuleIds[idx]; }
    public int edgeFlagsAtCell(int idx) { return edgeFlags[idx]; }
    public double potentialElevationAtCell(int idx) { return potentialElevationM[idx]; }
    public int downstreamIndexAtCell(int idx) { return downstreamIndex[idx]; }

    public String moduleIdAtWorld(int worldX, int worldZ) {
        return allocatedModuleIds[cellIndexForWorld(worldX, worldZ)];
    }

    public MacroSubtype subtypeAtWorld(int worldX, int worldZ) {
        return macroSubtypes[cellIndexForWorld(worldX, worldZ)];
    }

    public int edgeFlagsAtWorld(int worldX, int worldZ) {
        return edgeFlags[cellIndexForWorld(worldX, worldZ)];
    }

    public long estimatedBytes() {
        var frame=RegionalLandscape.from(fieldBus);
        return 64L*1024 + (frame==null ? 0 : RegionalLandscape.CACHE_BYTES)
                + (frame!=null && frame.ranges()!=null ? 320L*1024 : 0)
                + (frame!=null && frame.relief()!=null ? 640L*1024 : 0);
    }
}
