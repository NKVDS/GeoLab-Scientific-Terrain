package com.geolab.qa.materials;

import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.Heightmap;

/** Differential engine storage test, including the outer lock and old contents. */
public final class UniformSectionStorageProbe {
    public static void verify(PalettedContainerFactory factory) throws Exception {
        int checks = 0;
        var type = Class.forName("com.geolab.worldgen.ScientificNativeChunkFill$ChunkSectionWriter");
        var constructor = type.getDeclaredConstructor(ChunkAccess.class); constructor.setAccessible(true);
        var begin = type.getDeclaredMethod("beginSection", int.class); begin.setAccessible(true);
        var materialType = Class.forName("com.geolab.worldgen.ScientificNativeChunkFill$NoiseMaterial");
        var uniform = type.getDeclaredMethod("writeUniformSection", int.class, materialType); uniform.setAccessible(true);
        var stateMethod = com.geolab.worldgen.ScientificNativeChunkFill.class.getDeclaredMethod("noiseState", materialType);
        stateMethod.setAccessible(true);
        var height = LevelHeightAccessor.create(-32, 96);
        for (Object material : materialType.getEnumConstants()) {
            if (((Enum<?>) material).name().equals("AIR")) continue;
            var state = (net.minecraft.world.level.block.state.BlockState) stateMethod.invoke(null, material);
            for (boolean existing : new boolean[]{false, true}) {
                var actual = new ProtoChunk(new ChunkPos(-1, -1), UpgradeData.EMPTY, height, factory, null);
                var reference = new ProtoChunk(new ChunkPos(-1, -1), UpgradeData.EMPTY, height, factory, null);
                if (existing) for (var chunk : new ProtoChunk[]{actual, reference}) {
                    for (int y = -32; y < 48; y++) {
                        var old = y % 3 == 0 ? Blocks.LAVA.defaultBlockState()
                                : y % 3 == 1 ? Blocks.OAK_LEAVES.defaultBlockState() : Blocks.DIAMOND_BLOCK.defaultBlockState();
                        var pos = new BlockPos(-16, y, -16);
                        chunk.setBlockState(pos, old, 2);
                        for (var map : new Heightmap.Types[]{Heightmap.Types.OCEAN_FLOOR_WG, Heightmap.Types.WORLD_SURFACE_WG})
                            chunk.getOrCreateHeightmapUnprimed(map).update(0, y, 0, old);
                    }
                    chunk.setBlockState(new BlockPos(-15, 60, -15), Blocks.DIAMOND_BLOCK.defaultBlockState(), 2);
                    for (var map : new Heightmap.Types[]{Heightmap.Types.OCEAN_FLOOR_WG, Heightmap.Types.WORLD_SURFACE_WG})
                        chunk.getOrCreateHeightmapUnprimed(map).update(1, 60, 1, Blocks.DIAMOND_BLOCK.defaultBlockState());
                }
                Object writer = constructor.newInstance(actual);
                var ocean = reference.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
                var surface = reference.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
                for (int first = 32; first >= -32; first -= 16) {
                    var a = actual.getSection(actual.getSectionIndex(first));
                    var r = reference.getSection(reference.getSectionIndex(first));
                    var lockedContainer = a.getStates();
                    a.acquire(); r.acquire();
                    try {
                        begin.invoke(writer, first);
                        uniform.invoke(writer, first, material);
                        if (lockedContainer != a.getStates()) throw new AssertionError("Container/detector replaced under lock");
                        checks++;
                        for (int y = first + 15; y >= first; y--) for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                            r.setBlockState(x, y & 15, z, state, false);
                            ocean.update(x, y, z, state); surface.update(x, y, z, state);
                        }
                    } finally { r.release(); a.release(); }
                    a.acquire(); a.release();
                    if (state.blocksMotion() && state.getFluidState().isEmpty() && a.getStates().bitsPerEntry() != 0)
                        throw new AssertionError("Solid section is not single-value storage");
                    if (a.hasOnlyAir() != r.hasOnlyAir() || a.hasFluid() != r.hasFluid()
                            || a.isRandomlyTickingBlocks() != r.isRandomlyTickingBlocks()
                            || a.isRandomlyTickingFluids() != r.isRandomlyTickingFluids())
                        throw new AssertionError("Section counts differ");
                    var codec = factory.blockStatesContainerCodec();
                    var restored = codec.parse(JsonOps.INSTANCE, codec.encodeStart(JsonOps.INSTANCE, a.getStates()).getOrThrow()).getOrThrow();
                    for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                        if (!a.getBlockState(x,y,z).equals(r.getBlockState(x,y,z)) || !restored.get(x,y,z).equals(state))
                            throw new AssertionError("Uniform state/codec differs");
                        checks++;
                    }
                }
                for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++)
                    for (var map : new Heightmap.Types[]{Heightmap.Types.OCEAN_FLOOR_WG, Heightmap.Types.WORLD_SURFACE_WG}) {
                        if (actual.getOrCreateHeightmapUnprimed(map).getFirstAvailable(x,z) != reference.getOrCreateHeightmapUnprimed(map).getFirstAvailable(x,z))
                            throw new AssertionError("Uniform heightmap differs: " + material + " " + map);
                        checks++;
                    }
            }
        }
        com.geolab.GeoLab.LOGGER.info("UNIFORM_SECTION_STORAGE_OK checks={} actual_engine=true container_identity_preserved=true codec=true fluid_fallback=true", checks);
    }
}
