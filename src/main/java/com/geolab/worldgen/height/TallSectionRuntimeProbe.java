package com.geolab.worldgen.height;

import it.unimi.dsi.fastutil.shorts.ShortArrayList;
import it.unimi.dsi.fastutil.shorts.ShortList;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;

/**
 * Runs the transformed Minecraft section serializer through an actual Anvil
 * file, then closes and reopens the file. No tall ServerLevel is created and
 * the records are not installed in the running (ordinary-height) QA world.
 * This proves the serializer slice, not lighting, live block entities, or a
 * complete world save/reload.
 */
public final class TallSectionRuntimeProbe {
    public record Result(int tallSections, int ordinarySections, int assertions, Path evidenceDirectory) {}

    private int assertions;

    private TallSectionRuntimeProbe() {}

    public static Result run(RegistryAccess registries) throws IOException {
        Path work = Path.of("").toAbsolutePath().normalize();
        require(work.getFileName().toString().equals("run-tall-registry-probe"),
                "Section probe may only write inside its isolated QA directory");
        Path evidence = Files.createDirectories(work.resolve("qa-evidence"));
        Path run = Files.createTempDirectory(evidence, "section-roundtrip-");
        TallSectionRuntimeProbe probe = new TallSectionRuntimeProbe();
        PalettedContainerFactory factory = PalettedContainerFactory.create(registries);
        int tall = probe.roundTrip(factory, LevelHeightAccessor.create(TallWorldSpec.MIN_Y,
                TallWorldSpec.HEIGHT), new ChunkPos(-33, -65), run.resolve("tall"), true);
        int ordinary = probe.roundTrip(factory, LevelHeightAccessor.create(-64, 384),
                new ChunkPos(33, -65), run.resolve("ordinary"), false);
        Files.writeString(run.resolve("result.txt"), "TALL_SECTION_SERIALIZER_OK\n"
                + "tall_sections=" + tall + "\nordinary_sections=" + ordinary
                + "\nassertions=" + probe.assertions
                + "\nevidence=transformed_serializer_and_anvil_close_reopen\n"
                + "not_proven=live_world_reload,live_block_entities,lighting,network\n");
        return new Result(tall, ordinary, probe.assertions, run);
    }

    private int roundTrip(PalettedContainerFactory factory, LevelHeightAccessor height,
                          ChunkPos pos, Path directory, boolean tall) throws IOException {
        List<SerializableChunkData.SectionData> sections = new ArrayList<>();
        for (int y = height.getMinSectionY() - 1; y <= height.getMaxSectionY() + 1; y++) {
            boolean inside = y >= height.getMinSectionY() && y <= height.getMaxSectionY();
            LevelChunkSection blocks = inside ? new LevelChunkSection(factory) : null;
            if (blocks != null) {
                blocks.setBlockState(0, 0, 0, Blocks.STONE.defaultBlockState());
                blocks.setBlockState(15, 15, 15, (Math.floorMod(y, 2) == 0
                        ? Blocks.GRANITE : Blocks.DEEPSLATE).defaultBlockState());
                blocks.setBlockState(3, 3, 3, Blocks.CHEST.defaultBlockState());
            }
            DataLayer blockLight = new DataLayer();
            DataLayer skyLight = new DataLayer();
            blockLight.set(1, 2, 3, Math.floorMod(y, 15) + 1);
            skyLight.set(3, 2, 1, Math.floorMod(y + 7, 15) + 1);
            sections.add(new SerializableChunkData.SectionData(y, blocks, blockLight, skyLight));
        }
        // Persisted tags do not prove that a live chest has been loaded/ticked.
        List<CompoundTag> blockEntities = new ArrayList<>();
        for (int y : new int[] {height.getMinY() + 3, height.getMaxY() - 12}) {
            CompoundTag chest = new CompoundTag();
            chest.putString("id", "minecraft:chest");
            chest.putInt("x", pos.getMinBlockX() + 3);
            chest.putInt("y", y);
            chest.putInt("z", pos.getMinBlockZ() + 3);
            blockEntities.add(chest);
        }
        ShortList[] postProcessing = new ShortList[height.getSectionsCount()];
        postProcessing[0] = new ShortArrayList(new short[] {1, 4095});
        postProcessing[postProcessing.length - 1] = new ShortArrayList(new short[] {17});
        SerializableChunkData original = new SerializableChunkData(factory, pos, height.getMinSectionY(),
                17L, 29L, ChunkStatus.FULL, null, null, UpgradeData.EMPTY, null, Map.of(),
                new ChunkAccess.PackedTicks(List.of(), List.of()), postProcessing, true, sections,
                List.of(), blockEntities, new CompoundTag(), null, null);
        // Call the real method: a direct helper call could conceal a missing Mixin.
        CompoundTag encoded = original.write();
        var encodedSections = encoded.getListOrEmpty("sections");
        check(encodedSections.size() == sections.size(), "section count before persistence");
        for (int i = 0; i < sections.size(); i++) {
            int y = sections.get(i).y();
            var yTag = encodedSections.getCompound(i).orElseThrow().get("Y");
            boolean wide = tall && (y < Byte.MIN_VALUE || y > Byte.MAX_VALUE);
            check(wide ? yTag instanceof IntTag : yTag instanceof ByteTag,
                    "section address NBT type at " + y + " tall=" + tall);
        }
        RegionStorageInfo info = new RegionStorageInfo("geolab-section-qa", Level.OVERWORLD, "chunk");
        try (RegionFileStorage storage = new RegionFileStorage(info, directory, true)) {
            storage.write(pos, encoded);
            storage.flush();
        }
        CompoundTag reopened;
        try (RegionFileStorage storage = new RegionFileStorage(info, directory, true)) {
            reopened = storage.read(pos);
        }
        check(reopened != null, "Anvil chunk survived file close/reopen");
        SerializableChunkData parsed = SerializableChunkData.parse(height, factory, reopened);
        check(parsed != null, "real Minecraft parse returned a chunk record");
        check(parsed.chunkPos().equals(pos), "negative-coordinate region routing");
        check(parsed.minSectionY() == height.getMinSectionY(), "chunk minimum section");
        check(parsed.lightCorrect(), "persisted light-valid flag (not a propagation test)");
        check(parsed.blockEntities().equals(blockEntities), "full XYZ block-entity tags");
        check(parsed.postProcessingSections().length == height.getSectionsCount(), "post-processing height");
        check(parsed.postProcessingSections()[0].equals(postProcessing[0]), "bottom post-processing");
        check(parsed.postProcessingSections()[postProcessing.length - 1]
                .equals(postProcessing[postProcessing.length - 1]), "top post-processing");
        check(parsed.sectionData().size() == sections.size(), "section count after persistence");
        Map<Integer, SerializableChunkData.SectionData> byY = new HashMap<>();
        for (var actual : parsed.sectionData())
            check(byY.put(actual.y(), actual) == null, "unique section address " + actual.y());
        for (var expected : sections) {
            var actual = byY.get(expected.y());
            check(actual != null, "section address retained " + expected.y());
            check(actual.blockLight() != null && actual.blockLight().get(1, 2, 3)
                    == expected.blockLight().get(1, 2, 3), "block-light bytes " + expected.y());
            check(actual.skyLight() != null && actual.skyLight().get(3, 2, 1)
                    == expected.skyLight().get(3, 2, 1), "sky-light bytes " + expected.y());
            if (expected.chunkSection() == null) {
                check(actual.chunkSection() == null, "light-only halo " + expected.y());
            } else {
                check(actual.chunkSection() != null, "block section retained " + expected.y());
                for (int[] marker : new int[][] {{0, 0, 0}, {15, 15, 15}, {3, 3, 3}, {4, 4, 4}})
                    check(actual.chunkSection().getBlockState(marker[0], marker[1], marker[2])
                            .equals(expected.chunkSection().getBlockState(marker[0], marker[1], marker[2])),
                            "block palette at section " + expected.y());
            }
        }
        return sections.size();
    }

    private void check(boolean condition, String label) {
        assertions++;
        require(condition, label);
    }

    private static void require(boolean condition, String label) {
        if (!condition) throw new IllegalStateException("Tall section probe: " + label);
    }
}
