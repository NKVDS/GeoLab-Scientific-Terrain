package com.geolab.qa.materials;

import com.geolab.GeoLab;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;

/** Detached native NBT/read controls; actual disk lifecycle is checked separately. */
final class V5S1LoadedStorageProbe {
    static void verify(ServerLevel scientific) throws Exception {
        check(scientific, true, true);
        check(scientific, false, true);
        var ordinary = scientific.getServer().getLevel(Level.NETHER);
        if (ordinary == null) throw new AssertionError("Ordinary disk-read control missing");
        check(ordinary, true, false);
        check(ordinary, false, false);
        GeoLab.LOGGER.info("V5_LOADED_STORAGE_OK native_read=true full_and_proto=true ordinary_dimension=true edit_isolation=true raw_export=true actual_disk=false");
    }

    private static void check(ServerLevel level, boolean full, boolean packed) throws Exception {
        var pos = new ChunkPos(0, 0);
        var source = new LevelChunk(level, pos);
        for (int s = 0; s < 3; s++)
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++)
                source.getSection(s).setBlockState(x, y, z,
                        (x % 2 == 0 ? Blocks.STONE : Blocks.GRANITE).defaultBlockState());
        var encoded = SerializableChunkData.copyOf(level, source).write();
        if (!full) encoded.putString("Status", "minecraft:noise");
        var parsed = SerializableChunkData.parse(level, level.palettedContainerFactory(), encoded);
        if (parsed == null) throw new AssertionError("Native mixed section parse failed");
        var decoded = parsed.read(level, level.getPoiManager(),
                new RegionStorageInfo("v5-detached-loaded-storage", level.dimension(), "chunk"), pos);
        if ((decoded instanceof ImposterProtoChunk) != full)
            throw new AssertionError("Native full/proto read branch not exercised");
        ChunkAccess chunk = decoded instanceof ImposterProtoChunk imposter ? imposter.getWrapped() : decoded;
        var first = chunk.getSection(0);
        var second = chunk.getSection(1);
        var firstStorage = V5S1SectionStorageProbe.storage(first.getStates());
        var secondStorage = V5S1SectionStorageProbe.storage(second.getStates());
        if (packed != (V5S1SectionStorageProbe.backing(firstStorage) == V5S1SectionStorageProbe.backing(secondStorage)))
            throw new AssertionError("Native loaded sharing scope wrong: full=" + full + " packed=" + packed);
        if (!packed && (firstStorage.getClass() != SimpleBitStorage.class || secondStorage.getClass() != SimpleBitStorage.class))
            throw new AssertionError("Ordinary loaded storage type changed");
        var copy = first.copy();
        first.setBlockState(0, 0, 0, Blocks.GOLD_BLOCK.defaultBlockState());
        if (!second.getBlockState(0, 0, 0).is(Blocks.STONE) || !copy.getBlockState(0, 0, 0).is(Blocks.STONE))
            throw new AssertionError("Native loaded section edit crossed copies");
        var exported = V5S1SectionStorageProbe.storage(second.getStates()).getRaw();
        exported[0] = 0;
        if (!chunk.getSection(2).getBlockState(1, 0, 0).is(Blocks.GRANITE)
                || !copy.getBlockState(1, 0, 0).is(Blocks.GRANITE))
            throw new AssertionError("Native loaded raw export crossed copies");
        for (int s = 0; s < 3; s++)
            if (!source.getSection(s).getBlockState(1, 0, 0).is(Blocks.GRANITE))
                throw new AssertionError("Native loaded edits changed NBT source");
    }
}
