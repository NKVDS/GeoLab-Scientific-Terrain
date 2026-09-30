package com.geolab.qa.tall;

import com.geolab.GeoLab;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.lighting.ScientificAuxiliaryLightNbt;
import com.geolab.worldgen.height.lighting.ScientificBlockLightPipeline;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.common.world.LevelChunkAuxiliaryLightManager;

/** Transformed manager + actual NBT binary round-trip; unattached chunks, no world mutation. */
final class TallAuxiliaryLightNbtProbe {
    private static final int[] YS = {TallWorldSpec.MIN_Y, -1, 0, 2047, 2048, 3000, 4096, TallWorldSpec.MAX_BLOCK_Y};
    private static int assertions;

    static int run(ServerLevel scientific, ServerLevel ordinary) throws IOException {
        assertions = 0;
        check(ScientificBlockLightPipeline.scientific(scientific), "scientific fixture has exact registered type and bounds");
        check(!ScientificBlockLightPipeline.scientific(ordinary), "ordinary fixture is outside scientific type");
        for (int[] xz : new int[][]{{7, 7}, {29_999_999, -30_000_000}, {-30_000_000, 29_999_999}})
            roundTrip(scientific, xz[0], xz[1]);
        malformed(scientific, ordinary);
        ordinaryNative(ordinary);
        GeoLab.LOGGER.info("GEOLAB_TALL_AUX_LIGHT_NBT_OK assertions={} format={} scope=transformed_manager_binary_nbt_no_save_lifecycle",
                assertions, ScientificAuxiliaryLightNbt.FORMAT_VERSION);
        return assertions;
    }

    private static LevelChunkAuxiliaryLightManager manager(ServerLevel level, ChunkPos chunk) {
        // Native LevelChunk constructor, but never registered with the live chunk
        // source. handleLightDataSync seeds the real map without lighting updates.
        return new LevelChunkAuxiliaryLightManager(new LevelChunk(level, chunk));
    }

    private static void roundTrip(ServerLevel level, int x, int z) throws IOException {
        ChunkPos chunk = new ChunkPos(x >> 4, z >> 4);
        Map<BlockPos, Byte> fixture = new LinkedHashMap<>();
        for (int i = 0; i < YS.length; i++) fixture.put(new BlockPos(x, YS[i], z), (byte) (i + 1));
        LevelChunkAuxiliaryLightManager source = manager(level, chunk);
        check(source.serializeNBT() == null, "empty scientific manager retains native null convention");
        source.handleLightDataSync(fixture);
        ListTag encoded = source.serializeNBT();
        check(encoded != null && encoded.size() == 1, "scientific output has one typed envelope");
        CompoundTag header = encoded.getCompound(0).orElseThrow();
        check(header.get(ScientificAuxiliaryLightNbt.FORMAT_KEY) instanceof IntTag,
                "version marker is an actual NBT int");
        ListTag entries = header.getList(ScientificAuxiliaryLightNbt.LIGHTS_KEY).orElseThrow();
        check(entries.size() == fixture.size(), "distinct alias-pair entries survive serialization");
        for (var tag : entries) {
            CompoundTag item = (CompoundTag) tag;
            check(item.get("x") instanceof IntTag && item.get("y") instanceof IntTag && item.get("z") instanceof IntTag
                            && !item.contains("pos"), "scientific entries contain full typed XYZ, never packed pos");
        }
        LevelChunkAuxiliaryLightManager restored = manager(level, chunk);
        restored.deserializeNBT(binaryRoundTrip(encoded));
        for (var entry : fixture.entrySet())
            check(restored.getLightAt(entry.getKey()) == entry.getValue(), "exact auxiliary light restored " + entry.getKey());
        check(restored.getLightAt(new BlockPos(x, -1096, z)) == 0,
                "Y=3000 does not create native packed alias Y=-1096");
        check(restored.getLightAt(new BlockPos(x, 0, z)) != restored.getLightAt(new BlockPos(x, 4096, z)),
                "Y=0 and Y=4096 keep independent emission");
        check(restored.serializeNBT().equals(encoded), "native NBT reserialization preserves exact scientific snapshot");
        restored.deserializeNBT(new ListTag());
        check(restored.serializeNBT() == null, "empty scientific snapshot clears previous auxiliary state");
    }

    private static void malformed(ServerLevel scientific, ServerLevel ordinary) throws IOException {
        ChunkPos owner = new ChunkPos(0, 0);
        BlockPos sentinel = new BlockPos(8, 88, 8);
        LevelChunkAuxiliaryLightManager target = manager(scientific, owner);
        target.handleLightDataSync(Map.of(sentinel, (byte) 7));
        LevelChunkAuxiliaryLightManager source = manager(scientific, owner);
        source.handleLightDataSync(Map.of(new BlockPos(7, 0, 7), (byte) 3,
                new BlockPos(7, 4096, 7), (byte) 11));
        ListTag valid = source.serializeNBT();
        rejectMutation(target, valid, t -> header(t).remove(ScientificAuxiliaryLightNbt.FORMAT_KEY), "missing marker");
        rejectMutation(target, valid, t -> header(t).putInt(ScientificAuxiliaryLightNbt.FORMAT_KEY, 2), "unknown version");
        rejectMutation(target, valid, t -> header(t).putByte(ScientificAuxiliaryLightNbt.FORMAT_KEY, (byte) 1), "wrong version type");
        rejectMutation(target, valid, t -> header(t).putString(ScientificAuxiliaryLightNbt.RECIPE_KEY, "other"), "wrong recipe");
        rejectMutation(target, valid, t -> header(t).putInt(ScientificAuxiliaryLightNbt.CHUNK_X_KEY, 1), "wrong owner chunk");
        rejectMutation(target, valid, t -> header(t).putInt("unexpected", 1), "unknown envelope field");
        rejectMutation(target, valid, t -> header(t).putInt(ScientificAuxiliaryLightNbt.LIGHTS_KEY, 0), "wrong entries type");
        rejectMutation(target, valid, t -> entry(t, 0).remove("y"), "missing Y");
        rejectMutation(target, valid, t -> entry(t, 0).putLong("y", 4096), "wrong Y numeric width");
        rejectMutation(target, valid, t -> entry(t, 0).putInt("y", TallWorldSpec.MIN_Y - 1), "below build boundary");
        rejectMutation(target, valid, t -> entry(t, 0).putInt("y", TallWorldSpec.MAX_BLOCK_Y + 1), "above build boundary");
        rejectMutation(target, valid, t -> entry(t, 0).putInt("x", 23), "entry in another chunk");
        rejectMutation(target, valid, t -> entry(t, 0).putInt("x", 30_000_000), "positive horizontal exclusion");
        rejectMutation(target, valid, t -> entry(t, 0).putInt("z", -30_000_001), "negative horizontal exclusion");
        rejectMutation(target, valid, t -> entry(t, 0).putByte("level", (byte) 0), "zero emission");
        rejectMutation(target, valid, t -> entry(t, 0).putByte("level", (byte) 16), "overmaximum emission");
        rejectMutation(target, valid, t -> entry(t, 0).putInt("level", 7), "wrong emission type");
        rejectMutation(target, valid, t -> entries(t).add(entry(t, 0).copy()), "duplicate position");
        rejectMutation(target, valid, t -> entries(t).set(1, IntTag.valueOf(1)), "malformed late entry is atomic");
        rejectMutation(target, valid, t -> entry(t, 1).putLong("pos", 0), "mixed full/packed late entry");
        ListTag legacyLow = nativeList(new BlockPos(7, 0, 7), (byte) 3);
        ListTag legacyAlias = nativeList(new BlockPos(7, 4096, 7), (byte) 11);
        expectRejected(target, legacyLow, "even low native position is ambiguous in tall save");
        expectRejected(target, legacyAlias, "aliased native high position is not migrated");
        ListTag mixed = valid.copy();
        mixed.add(legacyLow.get(0).copy());
        expectRejected(target, mixed, "mixed native and scientific outer list");
        ListTag wrongOuter = new ListTag();
        wrongOuter.add(IntTag.valueOf(1));
        expectRejected(target, wrongOuter, "noncompound outer list");
        LevelChunkAuxiliaryLightManager ordinaryTarget = manager(ordinary, owner);
        ordinaryTarget.handleLightDataSync(Map.of(sentinel, (byte) 7));
        expectRejected(ordinaryTarget, valid, "scientific envelope refused by ordinary owner");
        ListTag strippedMarker = valid.copy();
        header(strippedMarker).remove(ScientificAuxiliaryLightNbt.FORMAT_KEY);
        expectRejected(ordinaryTarget, strippedMarker, "malformed scientific envelope refused by ordinary owner");
        LevelChunkAuxiliaryLightManager otherOwner = manager(scientific, new ChunkPos(1, 0));
        expectRejected(otherOwner, valid, "valid envelope cannot cross into another chunk");
    }

    private static void ordinaryNative(ServerLevel level) throws IOException {
        BlockPos pos = new BlockPos(7, 64, 7);
        LevelChunkAuxiliaryLightManager source = manager(level, new ChunkPos(0, 0));
        source.handleLightDataSync(Map.of(pos, (byte) 9));
        ListTag actual = source.serializeNBT();
        ListTag expected = nativeList(pos, (byte) 9);
        check(actual.equals(expected), "ordinary output is exactly the pinned native pos/level schema");
        check(java.util.Arrays.equals(binary(actual), binary(expected)), "ordinary one-entry NBT bytes remain unchanged");
        check(actual.getCompound(0).orElseThrow().get("pos") instanceof LongTag, "ordinary retains packed long position");
        LevelChunkAuxiliaryLightManager read = manager(level, new ChunkPos(0, 0));
        BlockPos prior = new BlockPos(8, 65, 8);
        read.handleLightDataSync(Map.of(prior, (byte) 4));
        read.deserializeNBT(binaryRoundTrip(actual));
        check(read.getLightAt(pos) == 9 && read.getLightAt(prior) == 4, "ordinary native merge-on-read behavior unchanged");
        read.deserializeNBT(new ListTag());
        check(read.getLightAt(prior) == 4, "ordinary native empty-list no-op unchanged");
    }

    private static void rejectMutation(LevelChunkAuxiliaryLightManager target, ListTag valid,
                                       Consumer<ListTag> mutation, String label) throws IOException {
        ListTag malformed = valid.copy();
        mutation.accept(malformed);
        expectRejected(target, malformed, label);
    }

    private static void expectRejected(LevelChunkAuxiliaryLightManager target, ListTag malformed, String label)
            throws IOException {
        ListTag before = target.serializeNBT();
        try {
            target.deserializeNBT(binaryRoundTrip(malformed));
            throw new AssertionError("Accepted " + label);
        } catch (IllegalStateException expected) {
            check(expected.getMessage() != null, "explicit rejection: " + label);
        }
        check(java.util.Objects.equals(before, target.serializeNBT()), "failed decode leaves manager unchanged: " + label);
    }

    private static ListTag nativeList(BlockPos pos, byte level) {
        CompoundTag entry = new CompoundTag();
        entry.putLong("pos", pos.asLong());
        entry.putByte("level", level);
        ListTag list = new ListTag();
        list.add(entry);
        return list;
    }

    private static CompoundTag header(ListTag list) { return list.getCompound(0).orElseThrow(); }
    private static ListTag entries(ListTag list) { return header(list).getList(ScientificAuxiliaryLightNbt.LIGHTS_KEY).orElseThrow(); }
    private static CompoundTag entry(ListTag list, int index) { return entries(list).getCompound(index).orElseThrow(); }

    private static byte[] binary(ListTag list) throws IOException {
        CompoundTag root = new CompoundTag();
        root.put(LevelChunkAuxiliaryLightManager.LIGHT_NBT_KEY, list);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        NbtIo.write(root, new DataOutputStream(output));
        return output.toByteArray();
    }

    private static ListTag binaryRoundTrip(ListTag list) throws IOException {
        CompoundTag root = NbtIo.read(new DataInputStream(new ByteArrayInputStream(binary(list))));
        return root.getList(LevelChunkAuxiliaryLightManager.LIGHT_NBT_KEY).orElseThrow();
    }

    private static void check(boolean condition, String label) {
        assertions++;
        if (!condition) throw new IllegalStateException("Auxiliary-light NBT QA: " + label);
    }
}
