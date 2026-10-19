package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.causal.CausalDryProgram;
import com.geolab.worldgen.causal.CausalDryCompiler;
import com.geolab.worldgen.causal.CausalDryDeclarationArchive;
import com.geolab.worldgen.causal.CausalDryNativeSection;
import com.geolab.worldgen.causal.CausalDryIdentityAttachment;
import it.unimi.dsi.fastutil.shorts.ShortList;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.chunk.storage.IOWorker;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.ticks.ProtoChunkTicks;

/** Native record, asynchronous Anvil IO and loaded-light fixture, without ServerLevel copyOf/read. */
final class CausalDryNativeStorageProbe {
    private static long checks;
    private static long encodedBytes;

    static void begin() { checks = 0; encodedBytes = 0; }

    static void verify(PalettedContainerFactory factory, CausalDryNativeLightProbe.Fixture source,
                       CausalDryNativeThreadedLightProbe.Queue sourceQueue,
                       net.minecraft.core.HolderLookup.Provider registries, CausalDryProgram program,
                       CausalDryNativeSection.Palette palette) throws Exception {
        var restored = new CausalDryNativeLightProbe.Fixture(source.getMinY(), source.getHeight());
        var records = new ArrayList<SerializableChunkData>();
        SerializableChunkData centerSnapshot = null;
        byte[] centerBytes = null;
        var snapshots = new ArrayList<SerializableChunkData>();
        for (int z = -1; z <= 1; z++) for (int x = -1; x <= 1; x++) {
            var chunk = source.chunks.get(ChunkPos.pack(x, z));
            chunk.setInhabitedTime(23);
            Heightmap.primeHeightmaps(chunk, chunk.getPersistedStatus().getChunkSaveHeightmaps());
            CausalDryIdentityAttachment.requirePresent(program, palette, chunk);
            snapshots.add(snapshot(factory, chunk, sourceQueue.engine, registries));
        }
        var root = Path.of("causal-native-storage-qa").toAbsolutePath();
        Files.createDirectories(root);
        var directory = Files.createTempDirectory(root, "roundtrip-");
        // One component input archive, not a duplicate declaration in every chunk.
        var declarationPath = directory.resolve("dry-declaration.gcd");
        byte[] declarationBytes = CausalDryDeclarationArchive.write(program.declaration());
        Files.write(declarationPath, declarationBytes, java.nio.file.StandardOpenOption.CREATE_NEW);
        check(Files.size(declarationPath) <= CausalDryDeclarationArchive.MAX_BYTES, "Persisted declaration byte admission");
        byte[] loadedDeclaration;
        try (var input = Files.newInputStream(declarationPath)) {
            loadedDeclaration = input.readNBytes(CausalDryDeclarationArchive.MAX_BYTES + 1);
        }
        check(Arrays.equals(declarationBytes, loadedDeclaration), "Actual closed-file declaration bytes");
        var rebuilt = CausalDryCompiler.compile(CausalDryDeclarationArchive.read(loadedDeclaration));
        check(rebuilt != program && rebuilt.declaration().history() != program.declaration().history(),
                "Rebuilt science must not reuse live input history");
        check(rebuilt.fingerprint().equals(program.fingerprint()) && rebuilt.removal().equals(program.removal()),
                "Actual reconstructed approval and finite removal ledger");
        var d = rebuilt.declaration();
        var changed = CausalDryCompiler.compile(CausalDryDeclarationArchive.read(CausalDryDeclarationArchive.write(
                new CausalDryCompiler.Declaration(d.seed(), d.epoch() + "/altered", d.history(), d.historicalSupport(),
                        d.outputDomain(), d.stripping(), d.requiredCapabilities()))));
        try (var storage = new NativeStore(directory)) {
            var writes = new ArrayList<java.util.concurrent.CompletableFuture<?>>();
            for (var snapshot : snapshots) writes.add(storage.store(snapshot.chunkPos(), snapshot.write()));
            await(java.util.concurrent.CompletableFuture.allOf(writes.toArray(java.util.concurrent.CompletableFuture[]::new)));
            await(storage.synchronize(true));
        }
        try (var storage = new NativeStore(directory)) {
        for (var snapshot : snapshots) {
            int x = snapshot.chunkPos().x(), z = snapshot.chunkPos().z();
            var chunk = source.chunks.get(snapshot.chunkPos().pack());
            var bytes = encode(snapshot);
            encodedBytes += bytes.length;
            var tag = await(storage.loadAsync(snapshot.chunkPos())).orElseThrow();
            check(tag.equals(decode(bytes)), "Closed and reopened native region NBT differs from frozen snapshot");
            check(tag.getIntOr("xPos", 99) == x && tag.getIntOr("zPos", 99) == z,
                    "Native chunk address survives binary NBT");
            var parsed = SerializableChunkData.parse(source, factory, tag);
            check(parsed != null && parsed.chunkStatus() == ChunkStatus.INITIALIZE_LIGHT
                            && parsed.lightCorrect() && parsed.minSectionY() == -128
                            && parsed.lastUpdateTime() == 17 && parsed.inhabitedTime() == 23,
                    "Native metadata survives without granting FULL");
            var seen = new HashSet<Integer>();
            var sectionArray = new LevelChunkSection[512];
            for (var section : parsed.sectionData()) {
                check(seen.add(section.y()), "Native parse must not alias signed-byte section addresses");
                check(section.y() >= -129 && section.y() <= 384, "Native light halo bounds");
                if (section.chunkSection() != null) {
                    check(section.y() >= -128 && section.y() <= 383, "Native block section bounds");
                    sectionArray[section.y() + 128] = section.chunkSection();
                }
            }
            check(Arrays.stream(sectionArray).allMatch(java.util.Objects::nonNull), "All 512 sections restored");
            var copy = new ProtoChunk(parsed.chunkPos(), parsed.upgradeData(), sectionArray,
                    ProtoChunkTicks.load(parsed.packedTicks().blocks()), ProtoChunkTicks.load(parsed.packedTicks().fluids()),
                    restored, factory, null);
            if (x == 0 && z == 0) {
                boolean refused = false;
                try { CausalDryIdentityAttachment.restoreExpected(changed, palette, copy, registries, parsed.attachmentData()); }
                catch (IllegalArgumentException expected) { refused = true; }
                check(refused && !copy.hasData(CausalDryIdentityAttachment.TYPE),
                        "Valid but changed declaration must refuse before origin mutation");
            }
            CausalDryIdentityAttachment.restoreExpected(rebuilt, palette, copy, registries, parsed.attachmentData());
            check(copy.getData(CausalDryIdentityAttachment.TYPE).equals(chunk.getData(CausalDryIdentityAttachment.TYPE)),
                    "Native region reopen retains science/source/executor origin");
            for (int lz = 0; lz < 16; lz++) for (int lx = 0; lx < 16; lx++) {
                int absoluteX = x * 16 + lx, absoluteZ = z * 16 + lz;
                check(program.column(absoluteX, absoluteZ).equals(rebuilt.column(absoluteX, absoluteZ))
                                && program.solidTopY(absoluteX, absoluteZ) == rebuilt.solidTopY(absoluteX, absoluteZ),
                        "Saved actual declaration reconstructs exact native source columns");
            }
            copy.setPersistedStatus(parsed.chunkStatus());
            copy.setInhabitedTime(parsed.inhabitedTime());
            copy.setLightCorrect(parsed.lightCorrect());
            for (var type : chunk.getPersistedStatus().getChunkSaveHeightmaps()) {
                check(Arrays.equals(parsed.heightmaps().get(type), chunk.getOrCreateHeightmapUnprimed(type).getRawData()),
                        "Native binary heightmap bits differ");
                copy.setHeightmap(type, parsed.heightmaps().get(type));
            }
            copy.initializeLightSources();
            compareBlocks(chunk, copy);
            for (int lz = 0; lz < 16; lz++) for (int lx = 0; lx < 16; lx++)
                check(copy.getSkyLightSources().getLowestSourceY(lx, lz)
                                == chunk.getSkyLightSources().getLowestSourceY(lx, lz),
                        "Restored native sky sources differ");
            restored.add(copy);
            records.add(parsed);
            if (x == 0 && z == 0) { centerSnapshot = snapshot; centerBytes = bytes; }
        }
        check(await(storage.loadAsync(new ChunkPos(2, 2))).isEmpty(), "Unwritten region slot must remain absent");
        }
        var center = source.chunks.get(ChunkPos.pack(0, 0));
        int roof = center.getHeight(Heightmap.Types.WORLD_SURFACE, 8, 8);
        var plate = new BlockPos(8, roof + 40, 8);
        var before = center.getBlockState(plate);
        center.setBlockState(plate, Blocks.STONE.defaultBlockState(), 0);
        sourceQueue.await(sourceQueue.engine.waitForPendingTasks(0, 0));
        check(Arrays.equals(centerBytes, encode(centerSnapshot)),
                "Frozen section/light/height snapshot changed after native source edit");
        center.setBlockState(plate, before, 0);
        sourceQueue.await(sourceQueue.engine.waitForPendingTasks(0, 0));

        try (var queue = new CausalDryNativeThreadedLightProbe.Queue(restored)) {
            var initialized = new ArrayList<java.util.concurrent.CompletableFuture<?>>();
            for (var record : records) {
                var chunk = restored.chunks.get(record.chunkPos().pack());
                chunk.setLightEngine(queue.engine);
                queue.engine.retainData(record.chunkPos(), true);
                for (var section : record.sectionData()) {
                    var pos = SectionPos.of(record.chunkPos(), section.y());
                    if (section.blockLight() != null) queue.engine.queueSectionData(LightLayer.BLOCK, pos, section.blockLight());
                    if (section.skyLight() != null) queue.engine.queueSectionData(LightLayer.SKY, pos, section.skyLight());
                }
                initialized.add(queue.engine.initializeLight(chunk, true));
            }
            queue.await(java.util.concurrent.CompletableFuture.allOf(initialized.toArray(java.util.concurrent.CompletableFuture[]::new)));
            var lit = new ArrayList<java.util.concurrent.CompletableFuture<?>>();
            for (var chunk : restored.chunks.values()) lit.add(queue.engine.lightChunk(chunk, true));
            queue.await(java.util.concurrent.CompletableFuture.allOf(lit.toArray(java.util.concurrent.CompletableFuture[]::new)));
            compareLight(sourceQueue.engine, queue.engine, source.getMinY(), source.getHeight());

            // An edit beyond the byte-addressed section envelope must survive the same codec.
            var edited = restored.chunks.get(ChunkPos.pack(0, 0));
            var torch = new BlockPos(8, 4096, 8);
            edited.setBlockState(torch, Blocks.TORCH.defaultBlockState(), 0);
            queue.await(queue.engine.waitForPendingTasks(0, 0));
            check(queue.engine.getLayerListener(LightLayer.BLOCK).getLightValue(torch) == 14,
                    "Loaded-light native edit callbacks lost high-Y emission");
            var editedTag = decode(encode(snapshot(factory, edited, queue.engine, registries)));
            var editedRecord = SerializableChunkData.parse(restored, factory, editedTag);
            check(editedRecord.attachmentData().equals(centerSnapshot.attachmentData()),
                    "Native edits preserve origin without treating origin as a mutable content hash");
            CausalDryIdentityAttachment.requirePresent(rebuilt, palette, edited);
            var section = editedRecord.sectionData().stream().filter(s -> s.y() == 256).findFirst().orElseThrow();
            check(section.chunkSection() != null && section.blockLight() != null
                            && section.chunkSection().getBlockState(8, 0, 8).is(Blocks.TORCH)
                            && section.blockLight().get(8, 0, 8) == 14,
                    "Edited high-Y block/light must survive native write/parse");
            check(source.chunks.get(ChunkPos.pack(0, 0)).getBlockState(torch).isAir(),
                    "Parsed edit must not mutate the original source");
            try (var storage = new NativeStore(directory)) {
                await(storage.store(edited.getPos(), editedTag));
                await(storage.synchronize(true));
            }
            try (var storage = new NativeStore(directory)) {
                check(await(storage.loadAsync(edited.getPos())).orElseThrow().equals(editedTag),
                        "Edited block/light must survive native region close/reopen");
                for (var snapshot : snapshots) if (!snapshot.chunkPos().equals(edited.getPos()))
                    check(await(storage.loadAsync(snapshot.chunkPos())).orElseThrow().equals(snapshot.write()),
                            "Overwriting one native region slot must preserve every neighbor");
            }
            check(!queue.engine.hasLightWork(), "Loaded-light native queue drained");
        }
        GeoLab.LOGGER.info("CAUSAL_DRY_NATIVE_DECLARATION_REBUILT bytes={} columns=2304 actual_disk_inputs=true explicit_compile=true changed_origin_refused=true player_save=false", loadedDeclaration.length);
        GeoLab.LOGGER.info("CAUSAL_DRY_NATIVE_REGION_FIXTURE directory={} chunks=9 synchronous_flush=true async_io=true reopen=true player_save=false", directory);
    }

    static void report() {
        GeoLab.LOGGER.info("CAUSAL_DRY_NATIVE_STORAGE_OK checks={} palettes=2 chunks=18 encoded_bytes={} native_record_write_parse=true binary_nbt=true all_512_sections=true heightmaps=true frozen_snapshot_isolation=true loaded_threaded_light=true high_y_edit=true native_async_region_io=true region_close_reopen=true server_level_copy_read=false disk=true scientific_identity_saved=true origin_only=true declaration_recompiled=true full=false world_save_reopen=false client_rendered=false", checks, encodedBytes);
    }

    private static final class NativeStore extends IOWorker {
        NativeStore(Path directory) {
            super(new RegionStorageInfo("causal-qa-only", Level.OVERWORLD, "chunk"), directory, true);
        }
    }

    private static <T> T await(java.util.concurrent.CompletableFuture<T> future) throws Exception {
        return future.get(15, java.util.concurrent.TimeUnit.SECONDS);
    }

    private static SerializableChunkData snapshot(PalettedContainerFactory factory, ProtoChunk chunk,
                                                   LevelLightEngine engine, net.minecraft.core.HolderLookup.Provider registries) {
        var sections = new ArrayList<SerializableChunkData.SectionData>();
        for (int y = engine.getMinLightSection(); y < engine.getMaxLightSection(); y++) {
            int index = chunk.getSectionIndexFromSectionY(y);
            var section = index >= 0 && index < chunk.getSectionsCount() ? chunk.getSection(index).copy() : null;
            var position = SectionPos.of(chunk.getPos(), y);
            var block = engine.getLayerListener(LightLayer.BLOCK).getDataLayerData(position);
            var sky = engine.getLayerListener(LightLayer.SKY).getDataLayerData(position);
            block = block != null && !block.isEmpty() ? block.copy() : null;
            sky = sky != null && !sky.isEmpty() ? sky.copy() : null;
            if (section != null || block != null || sky != null)
                sections.add(new SerializableChunkData.SectionData(y, section, block, sky));
        }
        var heights = new EnumMap<Heightmap.Types, long[]>(Heightmap.Types.class);
        for (var type : chunk.getPersistedStatus().getChunkSaveHeightmaps())
            heights.put(type, chunk.getOrCreateHeightmapUnprimed(type).getRawData().clone());
        return new SerializableChunkData(factory, chunk.getPos(), chunk.getMinSectionY(), 17, chunk.getInhabitedTime(),
                chunk.getPersistedStatus(), null, null, chunk.getUpgradeData().copy(), null, heights,
                new ChunkAccess.PackedTicks(List.of(), List.of()), new ShortList[512], chunk.isLightCorrect(),
                sections, List.of(), List.of(), new CompoundTag(), chunk.writeAttachmentsToNBT(registries), null);
    }

    private static byte[] encode(SerializableChunkData snapshot) throws Exception {
        var bytes = new ByteArrayOutputStream();
        NbtIo.write(snapshot.write(), new DataOutputStream(bytes));
        return bytes.toByteArray();
    }

    private static CompoundTag decode(byte[] bytes) throws Exception {
        return NbtIo.read(new DataInputStream(new ByteArrayInputStream(bytes)));
    }

    private static void compareBlocks(ProtoChunk source, ProtoChunk restored) {
        for (int i = 0; i < 512; i++) {
            var left = source.getSection(i);
            var right = restored.getSection(i);
            check(left.hasOnlyAir() == right.hasOnlyAir() && left.hasFluid() == right.hasFluid()
                            && left.isRandomlyTicking() == right.isRandomlyTicking(), "Restored native section counters");
            for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++)
                check(left.getBlockState(x, y, z) == right.getBlockState(x, y, z), "Native binary block state differs");
        }
    }

    private static void compareLight(LevelLightEngine source, LevelLightEngine restored, int minY, int height) {
        var pos = new BlockPos.MutableBlockPos();
        for (int y = minY; y < minY + height; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            pos.set(x, y, z);
            for (var layer : LightLayer.values())
                check(source.getLayerListener(layer).getLightValue(pos) == restored.getLayerListener(layer).getLightValue(pos),
                        "Native loaded-light value differs from pre-save engine");
        }
    }

    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }
}
