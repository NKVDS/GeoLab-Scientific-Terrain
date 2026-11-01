package com.geolab.worldgen.v5;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

/** Narrow server-thread observation of native surfaces; never scans or edits a route. */
public final class V5S1LiveObservation {
    private V5S1LiveObservation() {}

    public static boolean matches(ServerLevel level, V5S1ChunkGenerator generator, int x, int z, String label) {
        return matches(level, generator, x, z, label, null);
    }

    /** Only an explicitly selected station loads native blocks; preparation remains read-only G2. */
    public static boolean matchesCorridorStation(ServerLevel level, V5S1ChunkGenerator generator,
                                                 V5S1DebrisCorridor.Station station) {
        if (level.getChunkSource().getGenerator() != generator) return false;
        var projected = V5S1BlockMapper.worldColumn(generator.requireScene(), station.worldX(), station.worldZ());
        if (projected.isEmpty() || projected.orElseThrow().surfaceY() != station.surfaceY()
                || projected.orElseThrow().snowLayers() != station.snowLayers()
                || !surfaceMatches(level, generator, station.worldX(), station.worldZ())) return false;
        var rock = new BlockPos(station.worldX(), projected.orElseThrow().bedrockTopY(), station.worldZ());
        return level.getBlockState(rock).equals(generator.expectedState(rock.getX(), rock.getY(), rock.getZ()));
    }

    /** The background caller supplies scene-bound evidence; no full witness work runs here. */
    public static boolean matches(ServerLevel level, V5S1ChunkGenerator generator, int x, int z, String label,
                                  V5S1DebrisFeatureWitness witness) {
        if (level.getChunkSource().getGenerator() != generator
                || !V5S1ObservationSearch.matches(generator.requireScene(), x, z, label, witness)
                || !surfaceMatches(level, generator, x, z)) return false;
        if (V5S1ObservationSearch.isDebrisLabel(label)) {
            var site = generator.column(x, z).orElseThrow();
            return level.getBlockState(new BlockPos(x, site.surfaceY(), z)).is(Blocks.GRAVEL);
        }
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
