package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.ScientificPackedStorage;
import io.netty.buffer.Unpooled;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.HashSet;
import java.util.IdentityHashMap;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.BitStorage;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;

/** Payload census of actual full chunks; not a heap-size or live-client measurement. */
final class V5S1SectionStorageProbe {
    private static final Field DATA;
    static {
        try {
            DATA = PalettedContainer.class.getDeclaredField("data");
            DATA.setAccessible(true);
        } catch (ReflectiveOperationException failure) {
            throw new ExceptionInInitializerError(failure);
        }
    }

    private final StringBuilder rows = new StringBuilder(
            "chunk_x\tchunk_z\tpopulation\tsections\tair_sections\tblock_containers\tbiome_containers"
            + "\tblock_nonzero_arrays\tblock_array_bytes\tblock_equal_distinct_bytes"
            + "\tbiome_nonzero_arrays\tbiome_array_bytes\tbiome_equal_distinct_bytes\twire_bytes\n");
    private long chunks, sections, blockBytes, blockDuplicateBytes, biomeBytes, biomeDuplicateBytes, wireBytes;

    void sample(LevelChunk chunk, boolean reopen) throws Exception {
        var source = chunk.getSections();
        var blocks = append(chunk, "server_before_wire", source, 0);
        if (reopen && blocks[1] != 0)
            throw new AssertionError("Native disk reload retains equal distinct block arrays: " + chunk.getPos()
                    + " duplicate_bytes=" + blocks[1]);
        if (chunks == 0) V5S1PackedStorageProbe.verify(chunk);
        var copy = new LevelChunkSection[source.length];
        var received = new LevelChunkSection[source.length];
        for (int i = 0; i < source.length; i++) copy[i] = source[i].copy();
        append(chunk, "save_copy_before_wire", copy, 0);
        long encodedBytes = 0;
        for (int i = 0; i < source.length; i++) {
            copy[i] = source[i].copy();
            received[i] = new LevelChunkSection(source[i].getStates().recreate(), source[i].getBiomes().recreate());
            var buffer = new FriendlyByteBuf(Unpooled.buffer(source[i].getSerializedSize()));
            try {
                source[i].write(buffer);
                if (buffer.readableBytes() != source[i].getSerializedSize())
                    throw new AssertionError("Native section serialized size mismatch");
                encodedBytes += buffer.readableBytes();
                received[i].read(buffer);
                if (buffer.isReadable()) throw new AssertionError("Native section read left bytes");
            } finally { buffer.release(); }
            requireEquivalent(source[i], copy[i]);
            requireEquivalent(source[i], received[i]);
            // Real native edit paths must keep the other populations unchanged.
            var original = source[i].getBlockState(0, 0, 0);
            var edit = original.is(Blocks.DIAMOND_BLOCK) ? Blocks.EMERALD_BLOCK : Blocks.DIAMOND_BLOCK;
            copy[i].setBlockState(0, 0, 0, edit.defaultBlockState());
            if (!source[i].getBlockState(0, 0, 0).equals(original)
                    || !received[i].getBlockState(0, 0, 0).equals(original))
                throw new AssertionError("Native copied edit changed another population");
            copy[i].setBlockState(0, 0, 0, original);
        }
        // Edits may enlarge a copy's palette; census the unedited native copies.
        for (int i = 0; i < source.length; i++) copy[i] = source[i].copy();
        append(chunk, "server_after_wire", source, encodedBytes);
        append(chunk, "save_copy", copy, encodedBytes);
        append(chunk, "wire_read", received, encodedBytes);
        // Exercise the real native chunk method and its RETURN mixin, without a client/cache.
        var target = new LevelChunk(chunk.getLevel(), chunk.getPos());
        var wire = new FriendlyByteBuf(Unpooled.buffer((int) encodedBytes));
        try {
            for (var section : source) section.write(wire);
            int start = wire.readerIndex();
            target.replaceWithPacketData(wire, java.util.Map.of(), output -> {});
            if (wire.isReadable()) throw new AssertionError("Native full chunk read left bytes");
            for (int i = 0; i < source.length; i++) requireEquivalent(source[i], target.getSection(i));
            var packed = append(chunk, "native_chunk_received", target.getSections(), encodedBytes);
            if (packed[1] != 0) throw new AssertionError("Received chunk retains equal distinct block arrays");
            var snapshot = target.getSection(0).copy();
            var original = target.getSection(0).getBlockState(0, 0, 0);
            var edit = original.is(Blocks.DIAMOND_BLOCK) ? Blocks.EMERALD_BLOCK : Blocks.DIAMOND_BLOCK;
            target.getSection(0).setBlockState(0, 0, 0, edit.defaultBlockState());
            if (!snapshot.getBlockState(0, 0, 0).equals(original)) throw new AssertionError("Packet edit changed copy");
            var editedCopy = target.getSection(0).copy();
            wire.readerIndex(start);
            target.replaceWithPacketData(wire, java.util.Map.of(), output -> {});
            for (int i = 0; i < source.length; i++) requireEquivalent(source[i], target.getSection(i));
            if (!editedCopy.getBlockState(0, 0, 0).is(edit)) throw new AssertionError("Packet refresh changed saved copy");
        } finally { wire.release(); }
        chunks++;
        sections += source.length;
        blockBytes += blocks[0]; blockDuplicateBytes += blocks[1];
        biomeBytes += blocks[2]; biomeDuplicateBytes += blocks[3]; wireBytes += encodedBytes;
    }

    private long[] append(LevelChunk chunk, String population, LevelChunkSection[] values, long encodedBytes) throws Exception {
        var blocks = new Census();
        var biomes = new Census();
        int air = 0;
        for (var section : values) {
            blocks.add(section.getStates()); biomes.add(section.getBiomes());
            if (section.hasOnlyAir()) air++;
        }
        rows.append(chunk.getPos().x()).append('\t').append(chunk.getPos().z()).append('\t').append(population)
                .append('\t').append(values.length).append('\t').append(air)
                .append('\t').append(blocks.containers.size()).append('\t').append(biomes.containers.size())
                .append('\t').append(blocks.nonzeroArrays).append('\t').append(blocks.bytes)
                .append('\t').append(blocks.equalDistinctBytes)
                .append('\t').append(biomes.nonzeroArrays).append('\t').append(biomes.bytes)
                .append('\t').append(biomes.equalDistinctBytes).append('\t').append(encodedBytes).append('\n');
        return new long[]{blocks.bytes, blocks.equalDistinctBytes, biomes.bytes, biomes.equalDistinctBytes};
    }

    void finish(Path root, boolean reopen) throws Exception {
        if (chunks < 7 || sections != chunks * 512) throw new AssertionError("Incomplete full-height storage census");
        Files.writeString(root.resolve(reopen ? "section-storage-reopen.tsv" : "section-storage-fresh.tsv"),
                rows, StandardOpenOption.CREATE_NEW);
        GeoLab.LOGGER.info("V5_SECTION_STORAGE_OK reopen={} chunks={} sections={} server_block_array_bytes={} server_block_equal_distinct_bytes={} server_biome_array_bytes={} server_biome_equal_distinct_bytes={} wire_bytes={} native_copy=true native_wire_roundtrip=true edit_isolation=true actual_client=false heap_size=false",
                reopen, chunks, sections, blockBytes, blockDuplicateBytes, biomeBytes, biomeDuplicateBytes, wireBytes);
        GeoLab.LOGGER.info("V5_PACKED_STORAGE_OK reopen={} native_chunk_packet_reads={} copy_on_write=true palette_resize=true raw_export=true actual_client=false retained_heap=false",
                reopen, chunks * 2);
    }

    private static void requireEquivalent(LevelChunkSection source, LevelChunkSection other) {
        if (source.hasOnlyAir() != other.hasOnlyAir() || source.hasFluid() != other.hasFluid())
            throw new AssertionError("Native section occupancy changed");
        for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++)
            if (!source.getBlockState(x, y, z).equals(other.getBlockState(x, y, z)))
                throw new AssertionError("Native section blocks changed");
        for (int y = 0; y < 4; y++) for (int z = 0; z < 4; z++) for (int x = 0; x < 4; x++)
            if (!source.getNoiseBiome(x, y, z).equals(other.getNoiseBiome(x, y, z)))
                throw new AssertionError("Native section biomes changed");
    }

    private static final class Census {
        final IdentityHashMap<Object, Boolean> containers = new IdentityHashMap<>();
        final IdentityHashMap<long[], Boolean> arrays = new IdentityHashMap<>();
        final HashSet<PackedKey> contents = new HashSet<>();
        long bytes, equalDistinctBytes;
        int nonzeroArrays;

        void add(Object container) throws Exception {
            containers.put(container, Boolean.TRUE);
            var data = (PalettedContainer.Data<?>) DATA.get(container);
            var storage = data.storage();
            var raw = backing(storage).getRaw();
            if (raw.length == 0 || arrays.put(raw, Boolean.TRUE) != null) return;
            nonzeroArrays++;
            long length = (long) raw.length * Long.BYTES;
            bytes += length;
            if (!contents.add(new PackedKey(storage.getBits(), storage.getSize(), raw))) equalDistinctBytes += length;
        }
    }

    // QA-only reflection avoids invoking the product's mutable raw-array export.
    static BitStorage backing(BitStorage storage) throws Exception {
        if (storage.getClass().getName().equals(ScientificPackedStorage.class.getName() + "$Shared")) {
            var field = storage.getClass().getDeclaredField("backing");
            field.setAccessible(true);
            return (BitStorage) field.get(storage);
        }
        return storage;
    }

    static BitStorage storage(Object container) throws Exception {
        return ((PalettedContainer.Data<?>) DATA.get(container)).storage();
    }

    private record PackedKey(int bits, int size, long[] values) {
        @Override public int hashCode() { return 31 * (31 * bits + size) + Arrays.hashCode(values); }
        @Override public boolean equals(Object other) {
            return other instanceof PackedKey key && bits == key.bits && size == key.size && Arrays.equals(values, key.values);
        }
    }
}
