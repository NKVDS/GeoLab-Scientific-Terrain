package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.ScientificPackedStorage;
import com.geolab.worldgen.ScientificUniformPaletteAccess;
import io.netty.buffer.Unpooled;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.BitStorage;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** Native storage aliasing regressions; no client, window, cache publication or player world. */
final class V5S1PackedStorageProbe {
    static void verify(LevelChunk chunk) throws Exception {
        var pool = new ScientificPackedStorage.Pool();
        var nativeA = new SimpleBitStorage(4, 4096);
        nativeA.set(0, 3);
        long[] oldExport = nativeA.getRaw();
        var a = pool.share(nativeA);
        var b = pool.share(nativeA.copy());
        require(backing(a) == backing(b), "Identical payloads not shared");
        oldExport[0] = 0;
        require(a.get(0) == 3 && b.get(0) == 3, "Old raw export changed shared backing");
        var c = a.copy();
        require(backing(a) == backing(c), "Unmodified copy duplicated payload");
        a.set(0, 6);
        require(b.get(0) == 3 && c.get(0) == 3 && a.get(0) == 6, "set crossed copies");
        require(c.getAndSet(0, 7) == 3 && b.get(0) == 3, "getAndSet crossed copies");
        var rawOwner = b.copy();
        long[] exported = rawOwner.getRaw();
        exported[0] = 9;
        require(rawOwner.get(0) == 9 && b.get(0) == 3, "Raw export crossed copies");
        var afterExport = rawOwner.copy();
        exported[0] = 10;
        require(afterExport.get(0) == 9, "Copy after export retained external alias");
        require(pool.share(rawOwner) == rawOwner, "Exported payload re-shared");
        var small = new SimpleBitStorage(1, 64);
        require(pool.share(small) == small, "Tiny storage pooled");
        var differentBits = pool.share(new SimpleBitStorage(5, 4096));
        require(backing(differentBits) != backing(b), "Different bit layouts pooled");

        var first = new LevelChunkSection(chunk.getLevel().palettedContainerFactory());
        var second = new LevelChunkSection(chunk.getLevel().palettedContainerFactory());
        for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            var state = (x % 2 == 0 ? Blocks.STONE : Blocks.GRANITE).defaultBlockState();
            first.setBlockState(x, y, z, state);
            second.setBlockState(x, y, z, state);
        }
        var sectionPool = new ScientificPackedStorage.Pool();
        byte[] nativeWire = encode(second);
        share(first, sectionPool); share(second, sectionPool);
        require(backing(storage(first)) == backing(storage(second)), "Native sections not sharing");
        var copy = first.copy();
        require(backing(storage(first)) == backing(storage(copy)), "Native copy not sharing");
        verifySerialization(first, second, copy, nativeWire);
        var states = BuiltInRegistries.BLOCK.stream().map(block -> block.defaultBlockState()).limit(40).toList();
        for (int i = 0; i < states.size(); i++) first.setBlockState(i & 15, 0, i >> 4, states.get(i));
        require(storage(first).getBits() > 4, "Palette resize fixture did not resize");
        for (int i = 0; i < states.size(); i++) {
            require(first.getBlockState(i & 15, 0, i >> 4).equals(states.get(i)), "Palette resize lost edits");
            var original = (i % 2 == 0 ? Blocks.STONE : Blocks.GRANITE).defaultBlockState();
            require(second.getBlockState(i & 15, 0, i >> 4).equals(original), "Palette resize crossed sections");
            require(copy.getBlockState(i & 15, 0, i >> 4).equals(original), "Palette resize crossed copy");
        }
        // Ordinary dimension and height must retain native storage after the same packet method.
        var ordinaryLevel = ((ServerLevel) chunk.getLevel()).getServer().getLevel(Level.NETHER);
        if (ordinaryLevel == null) throw new AssertionError("Ordinary dimension control missing");
        var ordinary = new LevelChunk(ordinaryLevel, chunk.getPos());
        ordinary.getSections()[0] = second.copy();
        var untouched = storage(ordinary.getSection(0));
        ScientificPackedStorage.compact(ordinary);
        require(storage(ordinary.getSection(0)) == untouched, "Ordinary height compacted");
        var target = new LevelChunk(ordinaryLevel, chunk.getPos());
        var wire = new FriendlyByteBuf(Unpooled.buffer());
        try {
            for (var section : ordinary.getSections()) section.write(wire);
            target.replaceWithPacketData(wire, java.util.Map.of(), output -> {});
            require(storage(target.getSection(0)).getClass() == SimpleBitStorage.class, "Ordinary receive compacted");
        } finally { wire.release(); }
        V5S1LoadedStorageProbe.verify((ServerLevel) chunk.getLevel());
        GeoLab.LOGGER.info("V5_PACKED_ALIASING_OK native_sections=true palette_resize=true preexisting_raw_export=true ordinary_dimension=true");
    }

    private static void verifySerialization(LevelChunkSection source, LevelChunkSection peer,
                                             LevelChunkSection copy, byte[] nativeWire) throws Exception {
        var shared = backing(storage(source));
        for (int pass = 0; pass < 8; pass++) {
            int size = source.getSerializedSize();
            require(backing(storage(source)) == shared, "Native size query detached shared payload");
            byte[] actual = encode(source);
            require(actual.length == size && java.util.Arrays.equals(actual, nativeWire),
                    "Shared serialization differs from native wire bytes");
            require(backing(storage(source)) == shared && backing(storage(peer)) == shared
                    && backing(storage(copy)) == shared, "Native packet write detached shared payload");
        }
        var original = source.getBlockState(0, 0, 0);
        copy.setBlockState(0, 0, 0, Blocks.DIAMOND_BLOCK.defaultBlockState());
        require(source.getBlockState(0, 0, 0).equals(original) && peer.getBlockState(0, 0, 0).equals(original),
                "Edit after repeated serialization crossed shared sections");
        copy.setBlockState(0, 0, 0, original);
        GeoLab.LOGGER.info("V5_PACKED_WIRE_OK passes=8 size_query_preserves_sharing=true write_preserves_sharing=true native_bytes_equal=true edit_isolation=true");
    }

    private static byte[] encode(LevelChunkSection section) {
        var buffer = new FriendlyByteBuf(Unpooled.buffer(section.getSerializedSize()));
        try {
            section.write(buffer);
            byte[] bytes = new byte[buffer.readableBytes()];
            buffer.readBytes(bytes);
            return bytes;
        } finally { buffer.release(); }
    }

    private static void share(LevelChunkSection section, ScientificPackedStorage.Pool pool) {
        section.acquire();
        try {
            ((ScientificUniformPaletteAccess<?>) (Object) section.getStates()).geolab$shareStorageUnchecked(pool);
        } finally { section.release(); }
    }
    private static BitStorage storage(LevelChunkSection section) throws Exception {
        return V5S1SectionStorageProbe.storage(section.getStates());
    }
    private static BitStorage backing(BitStorage storage) throws Exception {
        return V5S1SectionStorageProbe.backing(storage);
    }
    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
