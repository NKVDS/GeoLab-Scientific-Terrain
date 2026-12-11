package com.geolab.worldgen.v5.dag;

import java.util.Arrays;
import java.util.Objects;

/**
 * Flat Structure-of-Arrays (SoA) 4m-grid state window covering one {@code 128m x 128m}
 * {@code MacroPatch} core ({@code 33 x 33} 4m-lattice nodes) plus its telescoping causal halo.
 *
 * <p>World 4m-grid coordinates for local index {@code (lx, lz)} are:
 * {@code gx = coreMinGridX - totalHalo4m + lx}, {@code gz = coreMinGridZ - totalHalo4m + lz},
 * corresponding to world metres {@code wx = gx * 4}, {@code wz = gz * 4}.</p>
 */
public final class GeoStateWindow {
    /** Core published 4m-lattice side: 32 intervals = 128m = 8 chunks, 33 inclusive grid nodes. */
    public static final int CORE_NODES_SIDE = 33;
    public static final int GRID_SPACING_METRES = 4;
    /** Bulk deposit solid volume fraction (1 - porosity = 0.65), matching V5 S2 hillslope/talus physics. */
    public static final double DEPOSIT_SOLID_FRACTION = 0.65;
    public static final double CELL_AREA_M2 = GRID_SPACING_METRES * GRID_SPACING_METRES; // 16.0 m2
    public static final double SOLID_VOLUME_PER_BULK_METRE = CELL_AREA_M2 * DEPOSIT_SOLID_FRACTION; // 10.4 m3/m

    private final int patchX;
    private final int patchZ;
    private final int coreMinGridX;
    private final int coreMinGridZ;
    private final int totalHalo4m;
    private final int side;
    private final int area;
    private final double[][] channels;
    private final java.util.ArrayList<FrozenMacroPatch.SlabTransfer> slabTransfers = new java.util.ArrayList<>();
    private int activeInset4m;

    public GeoStateWindow(int patchX, int patchZ, int totalHalo4m) {
        if (totalHalo4m < 0 || totalHalo4m > 128)
            throw new IllegalArgumentException("Invalid causal halo (4m rings): " + totalHalo4m);
        this.patchX = patchX;
        this.patchZ = patchZ;
        this.coreMinGridX = Math.multiplyExact(patchX, CORE_NODES_SIDE - 1);
        this.coreMinGridZ = Math.multiplyExact(patchZ, CORE_NODES_SIDE - 1);
        this.totalHalo4m = totalHalo4m;
        this.side = CORE_NODES_SIDE + 2 * totalHalo4m;
        this.area = side * side;
        int slots = FieldKey.registeredCount();
        this.channels = new double[slots][];
        for (FieldKey key : FieldKey.registeredKeys()) {
            double[] arr = new double[area];
            if (key.defaultValue() != 0.0) {
                Arrays.fill(arr, key.defaultValue());
            }
            this.channels[key.slot()] = arr;
        }
        this.activeInset4m = 0;
    }

    public int patchX() { return patchX; }
    public int patchZ() { return patchZ; }
    public int coreMinGridX() { return coreMinGridX; }
    public int coreMinGridZ() { return coreMinGridZ; }
    public int windowMinGridX() { return coreMinGridX - totalHalo4m; }
    public int windowMinGridZ() { return coreMinGridZ - totalHalo4m; }
    public int totalHalo4m() { return totalHalo4m; }
    public int side() { return side; }
    public int area() { return area; }
    public int activeInset4m() { return activeInset4m; }

    public void recordSlabTransfer(int donor, int receiver, double rockSolid, double coverSolid) {
        int x = donor % side, z = donor / side;
        // The extra east/south node is shared; only its owning patch publishes the event.
        if (x < totalHalo4m || z < totalHalo4m || x >= totalHalo4m + CORE_NODES_SIDE - 1
                || z >= totalHalo4m + CORE_NODES_SIDE - 1) return;
        slabTransfers.add(new FrozenMacroPatch.SlabTransfer(worldMetreX(x), worldMetreZ(z),
                worldMetreX(receiver % side), worldMetreZ(receiver / side), rockSolid, coverSolid,
                channels[FieldKey.Z_BEDROCK.slot()][donor]));
    }

    java.util.List<FrozenMacroPatch.SlabTransfer> slabTransfers() { return slabTransfers; }

    /** Advances the telescoping halo inset after an operator consumes {@code consumedRings} causal rings. */
    public void consumeHaloRings(int consumedRings) {
        if (consumedRings < 0 || activeInset4m + consumedRings > totalHalo4m) {
            throw new IllegalStateException("Halo budget exceeded: active=" + activeInset4m
                    + " + consumed=" + consumedRings + " > total=" + totalHalo4m);
        }
        this.activeInset4m += consumedRings;
    }

    public int index(int localX, int localZ) {
        if (localX < 0 || localZ < 0 || localX >= side || localZ >= side)
            throw new IndexOutOfBoundsException("Window index out of bounds: (" + localX + "," + localZ + ") in " + side);
        return localZ * side + localX;
    }

    public int worldGridX(int localX) { return windowMinGridX() + localX; }
    public int worldGridZ(int localZ) { return windowMinGridZ() + localZ; }
    public int worldMetreX(int localX) { return worldGridX(localX) * GRID_SPACING_METRES; }
    public int worldMetreZ(int localZ) { return worldGridZ(localZ) * GRID_SPACING_METRES; }

    /** Direct flat array access for high-throughput operator loops. */
    public double[] channel(FieldKey key) {
        Objects.requireNonNull(key, "key");
        int slot = key.slot();
        if (slot < 0 || slot >= channels.length || channels[slot] == null)
            throw new IllegalArgumentException("Unallocated FieldKey in window: " + key);
        return channels[slot];
    }

    /** Total unconsolidated cover thickness at flat index {@code idx} (m). */
    public double totalCoverMetres(int idx) {
        return channels[FieldKey.H_REGOLITH.slot()][idx]
                + channels[FieldKey.H_TALUS.slot()][idx]
                + channels[FieldKey.H_GLACIAL_TILL.slot()][idx]
                + channels[FieldKey.H_ALLUVIAL_GRAVEL.slot()][idx]
                + channels[FieldKey.H_ALLUVIAL_SILT.slot()][idx];
    }

    /** Solid ground surface elevation (bedrock + all unconsolidated horizons) at flat index {@code idx} (m). */
    public double groundSurfaceY(int idx) {
        return channels[FieldKey.Z_BEDROCK.slot()][idx] + totalCoverMetres(idx);
    }
}
