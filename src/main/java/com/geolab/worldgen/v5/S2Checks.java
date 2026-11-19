package com.geolab.worldgen.v5;

import com.geolab.worldgen.height.TallWorldSpec;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

/** Independent C1/C2 compliance gates for S2 alpine history and 8192 native chunks. */
public final class S2Checks {
    private static final int MAX_SNOW_EIGHTHS = 4096;

    private S2Checks() {}

    /** C1 gate for finite seasonal snow patch evolution. */
    public static void requireC1SnowPatch(S2AlpineSnowHistory.Patch patch) {
        Objects.requireNonNull(patch, "snowPatch");
        if (patch.width() <= 0 || patch.depth() <= 0
                || patch.cells().size() != patch.width() * patch.depth())
            throw new IllegalStateException("C1: malformed S2 snow patch dimensions");
        for (var cell : patch.cells()) {
            double elev = cell.surfaceElevation();
            if (!Double.isFinite(elev) || elev < TallWorldSpec.NATURAL_MIN_Y || elev > TallWorldSpec.NATURAL_MAX_Y)
                throw new IllegalStateException("C1: S2 surface elevation outside natural envelope: " + elev);
            var history = cell.history();
            if (history.size() != S2AlpineSnowHistory.EPOCHS)
                throw new IllegalStateException("C1: incomplete S2 seasonal snow epochs: " + history.size());
            double previousFinal = 0.0;
            for (int e = 0; e < history.size(); e++) {
                var step = history.get(e);
                if (step.epoch() != e)
                    throw new IllegalStateException("C1: non-sequential S2 snow epoch " + step.epoch());
                requireNonNegativeFinite(step.initialSnowWater(), "initialSnowWater");
                requireNonNegativeFinite(step.snowfallWater(), "snowfallWater");
                requireNonNegativeFinite(step.rainWater(), "rainWater");
                requireNonNegativeFinite(step.outgoingSnowWater(), "outgoingSnowWater");
                requireNonNegativeFinite(step.incomingSnowWater(), "incomingSnowWater");
                requireNonNegativeFinite(step.meltedSnowWater(), "meltedSnowWater");
                requireNonNegativeFinite(step.finalSnowWater(), "finalSnowWater");
                if (!Double.isFinite(step.waterResidual()))
                    throw new IllegalStateException("C1: non-finite S2 snow water residual");
                if (e > 0) {
                    double linkTol = 32.0 * Math.ulp(Math.max(1.0, previousFinal));
                    if (Math.abs(step.initialSnowWater() - previousFinal) > linkTol)
                        throw new IllegalStateException("C1: S2 snow epoch continuity broken at epoch " + e);
                }
                double residual = step.initialSnowWater() + step.snowfallWater() + step.incomingSnowWater()
                        - step.outgoingSnowWater() - step.meltedSnowWater() - step.finalSnowWater();
                double scale = Math.max(1.0,
                        step.initialSnowWater() + step.snowfallWater() + step.incomingSnowWater());
                double tol = 32.0 * Math.ulp(scale);
                if (Math.abs(residual) > tol || Math.abs(step.waterResidual() - residual) > tol)
                    throw new IllegalStateException("C1: S2 snow water closure violated at epoch " + e);
                previousFinal = step.finalSnowWater();
            }
            double snowMetres = cell.snowWaterDepth() * S2AlpineSnowHistory.WATER_DENSITY
                    / S2AlpineSnowHistory.DISPLAY_SNOW_DENSITY;
            double units = StrictMath.floor(snowMetres * 8.0);
            if (!Double.isFinite(units) || units < 0 || units > MAX_SNOW_EIGHTHS)
                throw new IllegalStateException("C1: S2 snow depth exceeds projection budget: " + units);
            double snowTop = elev + Math.ceil(units / 8.0);
            if (snowTop > TallWorldSpec.NATURAL_MAX_Y)
                throw new IllegalStateException("C1: S2 snow top exceeds natural envelope: " + snowTop);
        }
    }

    /** C1 gate for each projected S2 block column prior to native storage write. */
    public static void requireC1Column(int rockTop, int groundTop, int snowBlocks, int snowLayers) {
        if (rockTop < TallWorldSpec.NATURAL_MIN_Y || groundTop < rockTop || groundTop > TallWorldSpec.NATURAL_MAX_Y)
            throw new IllegalStateException(
                    "C1: S2 solid column outside natural bounds: rock=" + rockTop + " ground=" + groundTop);
        if (snowBlocks < 0 || snowLayers < 0 || snowLayers > 7 || snowBlocks * 8 + snowLayers > MAX_SNOW_EIGHTHS)
            throw new IllegalStateException(
                    "C1: S2 snow projection invalid: blocks=" + snowBlocks + " layers=" + snowLayers);
        int top = groundTop + snowBlocks + (snowLayers == 0 ? 0 : 1);
        if (top > TallWorldSpec.NATURAL_MAX_Y)
            throw new IllegalStateException("C1: S2 snow top exceeds natural envelope: " + top);
    }

    /** C2 gate verifying native 8192 chunk storage, heightmaps, and column boundary states. */
    static void requireC2Chunk(ChunkAccess chunk, S2SeededPipeline.Projection[] columns) {
        Objects.requireNonNull(chunk, "chunk");
        Objects.requireNonNull(columns, "columns");
        if (chunk.getMinY() != TallWorldSpec.MIN_Y || chunk.getHeight() != TallWorldSpec.HEIGHT)
            throw new IllegalStateException("C2: incorrect S2 native storage height envelope");
        if (columns.length != 256)
            throw new IllegalStateException("C2: expected 256 columns, got " + columns.length);
        var pos = new BlockPos.MutableBlockPos();
        int minX = chunk.getPos().getMinBlockX();
        int minZ = chunk.getPos().getMinBlockZ();
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                var col = Objects.requireNonNull(columns[z * 16 + x], "missing S2 column");
                requireC1Column(col.rockTop(), col.groundTop(), col.snowBlocks(), col.snowLayers());
                int wx = minX + x;
                int wz = minZ + z;
                for (var type : new Heightmap.Types[]{
                        Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG}) {
                    int expected = expectedFirstAvailable(type, col);
                    int actual = chunk.getOrCreateHeightmapUnprimed(type).getFirstAvailable(x, z);
                    if (actual != expected)
                        throw new IllegalStateException("C2: S2 heightmap drift for " + type
                                + " at " + wx + "," + wz + ": expected " + expected + " got " + actual);
                }
                requireBlockMatch(chunk, pos.set(wx, TallWorldSpec.MIN_Y, wz), col);
                requireBlockMatch(chunk, pos.set(wx, col.rockTop(), wz), col);
                requireBlockMatch(chunk, pos.set(wx, col.groundTop(), wz), col);
                requireBlockMatch(chunk, pos.set(wx, col.top(), wz), col);
                requireBlockMatch(chunk, pos.set(wx, Math.min(TallWorldSpec.MAX_BLOCK_Y, col.top() + 1), wz), col);
            }
        }
    }

    private static void requireBlockMatch(ChunkAccess chunk, BlockPos.MutableBlockPos pos,
                                          S2SeededPipeline.Projection col) {
        var expected = S2SeededAlpineChunkGenerator.stateAt(col, pos.getY());
        var actual = chunk.getBlockState(pos);
        if (!actual.equals(expected))
            throw new IllegalStateException("C2: S2 native block mismatch at " + pos
                    + ": expected " + expected + " got " + actual);
    }

    static int expectedFirstAvailable(Heightmap.Types type, S2SeededPipeline.Projection col) {
        for (int y = col.top(); y >= TallWorldSpec.MIN_Y; y--) {
            if (type.isOpaque().test(S2SeededAlpineChunkGenerator.stateAt(col, y))) {
                return y + 1;
            }
        }
        return TallWorldSpec.MIN_Y;
    }

    /** C2 gate verifying V5 Wave-1 multi-horizon proprietary strata chunks (G2a). */
    public static void requireC2HorizonsChunk(ChunkAccess chunk, com.geolab.worldgen.v5.dag.ColumnHorizons[] columns) {
        Objects.requireNonNull(chunk, "chunk");
        Objects.requireNonNull(columns, "columns");
        if (chunk.getMinY() != TallWorldSpec.MIN_Y || chunk.getHeight() != TallWorldSpec.HEIGHT)
            throw new IllegalStateException("C2: incorrect S2 native storage height envelope");
        if (columns.length != 256)
            throw new IllegalStateException("C2: expected 256 horizon columns, got " + columns.length);
        var pos = new BlockPos.MutableBlockPos();
        int minX = chunk.getPos().getMinBlockX();
        int minZ = chunk.getPos().getMinBlockZ();
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                var col = Objects.requireNonNull(columns[z * 16 + x], "missing S2 horizon column");
                requireC1Column(col.bedrockTop(), col.fluidOrGroundTop(), col.snowBlocks(), col.snowLayers());
                int wx = minX + x;
                int wz = minZ + z;
                for (var type : new Heightmap.Types[]{
                        Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG}) {
                    int expected = expectedFirstAvailableHorizons(type, col);
                    int actual = chunk.getOrCreateHeightmapUnprimed(type).getFirstAvailable(x, z);
                    if (actual != expected)
                        throw new IllegalStateException("C2: S2 horizon heightmap drift for " + type
                                + " at " + wx + "," + wz + ": expected " + expected + " got " + actual);
                }
                requireHorizonBlockMatch(chunk, pos.set(wx, TallWorldSpec.MIN_Y, wz), col);
                requireHorizonBlockMatch(chunk, pos.set(wx, col.bedrockTop(), wz), col);
                requireHorizonBlockMatch(chunk, pos.set(wx, col.groundTop(), wz), col);
                requireHorizonBlockMatch(chunk, pos.set(wx, col.top(), wz), col);
                requireHorizonBlockMatch(chunk, pos.set(wx, Math.min(TallWorldSpec.MAX_BLOCK_Y, col.top() + 1), wz), col);
            }
        }
    }

    private static void requireHorizonBlockMatch(ChunkAccess chunk, BlockPos.MutableBlockPos pos,
                                                 com.geolab.worldgen.v5.dag.ColumnHorizons col) {
        var expected = col.stateAt(pos.getY());
        var actual = chunk.getBlockState(pos);
        if (!actual.equals(expected))
            throw new IllegalStateException("C2: S2 horizon block mismatch at " + pos
                    + ": expected " + expected + " got " + actual);
    }

    private static int expectedFirstAvailableHorizons(Heightmap.Types type,
                                                      com.geolab.worldgen.v5.dag.ColumnHorizons col) {
        for (int y = col.top(); y >= TallWorldSpec.MIN_Y; y--) {
            if (type.isOpaque().test(col.stateAt(y))) {
                return y + 1;
            }
        }
        return TallWorldSpec.MIN_Y;
    }

    private static void requireNonNegativeFinite(double value, String label) {
        if (!Double.isFinite(value) || value < 0.0)
            throw new IllegalStateException("C1: invalid S2 snow value for " + label + ": " + value);
    }
}
