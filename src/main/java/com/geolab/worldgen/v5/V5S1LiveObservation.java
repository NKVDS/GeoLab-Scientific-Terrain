package com.geolab.worldgen.v5;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** Narrow server-thread observation of native surfaces; never scans or edits a route. */
public final class V5S1LiveObservation {
    private V5S1LiveObservation() {}

    public static boolean matches(ServerLevel level, V5S1ChunkGenerator generator, int x, int z, String label) {
        if (level.getChunkSource().getGenerator() != generator
                || !V5S1ObservationSearch.matches(generator.requireScene(), x, z, label)
                || !surfaceMatches(level, generator, x, z)) return false;
        if (!label.equals("geolab:material_contact")) return true;
        var column = generator.column(x, z).orElseThrow();
        for (var offset : new int[][] {{-1, 0}, {1, 0}, {0, -1}, {0, 1}}) {
            int nx = x + offset[0], nz = z + offset[1];
            var other = generator.column(nx, nz);
            if (other.isPresent() && other.orElseThrow().lithology() != column.lithology()
                    && V5S1ObservationSearch.matches(generator.requireScene(), nx, nz, "geolab:bare_rock")
                    && surfaceMatches(level, generator, nx, nz)) return true;
        }
        return false;
    }

    private static boolean surfaceMatches(ServerLevel level, V5S1ChunkGenerator generator, int x, int z) {
        var column = generator.column(x, z);
        if (column.isEmpty() || !level.getWorldBorder().isWithinBounds(new BlockPos(x, 0, z))) return false;
        var projected = column.orElseThrow();
        for (int y = projected.surfaceY(); y <= projected.highestOccupiedY() + 2; y++)
            if (!level.getBlockState(new BlockPos(x, y, z)).equals(generator.expectedState(x, y, z))) return false;
        return true;
    }
}
