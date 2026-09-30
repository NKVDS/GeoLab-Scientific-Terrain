package com.geolab.worldgen.height;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Real ProtoChunk/Heightmap boundary and raw-codec fixture. It does not create
 * a tall ServerLevel or establish complete world save/reload correctness.
 * Source: pinned 26.2.0.76 Heightmap and ProtoChunk in the local source artifact.
 */
public final class TallHeightmapRuntimeProbe {
    private int assertions;

    private TallHeightmapRuntimeProbe() {}

    public static int run(RegistryAccess registries) {
        var probe = new TallHeightmapRuntimeProbe();
        var factory = PalettedContainerFactory.create(registries);
        probe.verify(factory, LevelHeightAccessor.create(TallWorldSpec.MIN_Y,
                TallWorldSpec.HEIGHT), new ChunkPos(-33, -65));
        probe.verify(factory, LevelHeightAccessor.create(-64, 384), new ChunkPos(33, -65));
        return probe.assertions;
    }

    private void verify(PalettedContainerFactory factory, LevelHeightAccessor height, ChunkPos pos) {
        var chunk = new ProtoChunk(pos, UpgradeData.EMPTY, height, factory, null);
        Map<Heightmap.Types, Heightmap> maps = new EnumMap<>(Heightmap.Types.class);
        for (Heightmap.Types type : Heightmap.Types.values()) {
            Heightmap map = new Heightmap(chunk, type);
            maps.put(type, map);
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                check(map.getFirstAvailable(x, z) == height.getMinY(), "empty column base " + type);
                check(map.getHighestTaken(x, z) == height.getMinY() - 1, "empty highest " + type);
            }
        }

        int min = height.getMinY();
        int max = height.getMaxY();
        int middle = min + height.getHeight() / 2;
        // All x/z cells, negative chunk routing, and the sentinel above max Y.
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            int y = switch ((x + z) & 3) {
                case 0 -> min;
                case 1 -> 0;
                case 2 -> middle;
                default -> max;
            };
            put(chunk, maps, x, y, z, Blocks.STONE.defaultBlockState());
            for (Heightmap map : maps.values()) {
                check(map.getFirstAvailable(x, z) == y + 1, "per-column first available " + y);
                check(map.getHighestTaken(x, z) == y, "per-column highest " + y);
            }
        }

        // Removal must scan actual full-height chunk blocks, not packed-Y aliases.
        put(chunk, maps, 3, min, 3, Blocks.STONE.defaultBlockState());
        put(chunk, maps, 3, max, 3, Blocks.STONE.defaultBlockState());
        for (Heightmap map : maps.values())
            check(map.getFirstAvailable(3, 3) == max + 1, "top sentinel not truncated");
        put(chunk, maps, 3, max, 3, Blocks.AIR.defaultBlockState());
        for (Heightmap map : maps.values())
            check(map.getFirstAvailable(3, 3) == middle + 1, "top removal rescans real chunk");
        put(chunk, maps, 3, middle, 3, Blocks.AIR.defaultBlockState());
        for (Heightmap map : maps.values())
            check(map.getFirstAvailable(3, 3) == min + 1, "rescan reaches bottom");
        put(chunk, maps, 3, min, 3, Blocks.AIR.defaultBlockState());
        for (Heightmap map : maps.values())
            check(map.getFirstAvailable(3, 3) == min, "last block removal restores empty");

        // Surface maps include water; ocean-floor maps do not. Do not conflate
        // the terrain surface used for weather with the solid substrate.
        put(chunk, maps, 8, max, 8, Blocks.WATER.defaultBlockState());
        check(maps.get(Heightmap.Types.WORLD_SURFACE).getHighestTaken(8, 8) == max,
                "water surface at top");
        check(maps.get(Heightmap.Types.OCEAN_FLOOR).getHighestTaken(8, 8) == min,
                "ocean floor excludes top water");
        put(chunk, maps, 8, max, 8, Blocks.AIR.defaultBlockState());

        // Prime a second set from actual stored blocks, independently of the
        // incremental updates above, and compare every column and every type.
        Heightmap.primeHeightmaps(chunk, EnumSet.allOf(Heightmap.Types.class));
        for (var entry : maps.entrySet()) {
            Heightmap.Types type = entry.getKey();
            Heightmap incremental = entry.getValue();
            Heightmap primed = chunk.getOrCreateHeightmapUnprimed(type);
            long[] encoded = incremental.getRawData().clone();
            int bits = 32 - Integer.numberOfLeadingZeros(height.getHeight());
            int valuesPerLong = Long.SIZE / bits;
            check(encoded.length == (256 + valuesPerLong - 1) / valuesPerLong,
                    "height-dependent storage width " + type);
            var decoded = new Heightmap(chunk, type);
            decoded.setRawData(chunk, type, encoded);
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                check(primed.getFirstAvailable(x, z) == incremental.getFirstAvailable(x, z),
                        "prime matches incremental " + type);
                check(decoded.getFirstAvailable(x, z) == incremental.getFirstAvailable(x, z),
                        "raw round trip " + type);
            }
        }
        BlockPos below = new BlockPos(pos.getMinBlockX(), min - 1, pos.getMinBlockZ());
        BlockPos above = new BlockPos(pos.getMinBlockX(), max + 1, pos.getMinBlockZ());
        check(chunk.setBlockState(below, Blocks.STONE.defaultBlockState(), 0).is(Blocks.VOID_AIR),
                "below-world write rejected");
        check(chunk.setBlockState(above, Blocks.STONE.defaultBlockState(), 0).is(Blocks.VOID_AIR),
                "above-world write rejected");
        check(chunk.getBlockState(below).is(Blocks.VOID_AIR), "below-world not aliased");
        check(chunk.getBlockState(above).is(Blocks.VOID_AIR), "above-world not aliased");
    }

    private static void put(ProtoChunk chunk, Map<Heightmap.Types, Heightmap> maps,
                            int x, int y, int z, BlockState state) {
        BlockPos pos = new BlockPos(chunk.getPos().getMinBlockX() + x, y,
                chunk.getPos().getMinBlockZ() + z);
        chunk.setBlockState(pos, state, 0);
        maps.values().forEach(map -> map.update(x, y, z, state));
    }

    private void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new IllegalStateException("Tall heightmap probe: " + message);
    }
}
