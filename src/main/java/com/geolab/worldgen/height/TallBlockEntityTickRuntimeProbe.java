package com.geolab.worldgen.height;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.SavedTick;
import net.minecraft.world.ticks.ScheduledTick;

/** Real chest/inventory and scheduled-tick codec slices, not a full ServerLevel reload. */
public final class TallBlockEntityTickRuntimeProbe {
    public record Result(int assertions, Path evidence) {}
    private int assertions;

    private TallBlockEntityTickRuntimeProbe() {}

    public static Result run(RegistryAccess registries) throws IOException {
        Path work = Path.of("").toAbsolutePath().normalize();
        if (!work.getFileName().toString().equals("run-tall-registry-probe"))
            throw new IllegalStateException("Block entity probe must remain in its isolated QA directory");
        Path dir = Files.createTempDirectory(Files.createDirectories(work.resolve("qa-evidence")), "inventory-ticks-");
        var probe = new TallBlockEntityTickRuntimeProbe();
        probe.verify(registries, dir.resolve("tall.nbt"), TallWorldSpec.MIN_Y, TallWorldSpec.HEIGHT,
                new int[] {TallWorldSpec.MIN_Y, 0, 4096, TallWorldSpec.MAX_BLOCK_Y});
        probe.verify(registries, dir.resolve("ordinary.nbt"), -64, 384, new int[] {-64, 0, 256, 319});
        return new Result(probe.assertions, dir);
    }

    private void verify(RegistryAccess registries, Path file, int minY, int height, int[] ys) throws IOException {
        var pos = new ChunkPos(-33, -65);
        var chunk = new ProtoChunk(pos, UpgradeData.EMPTY, LevelHeightAccessor.create(minY, height),
                PalettedContainerFactory.create(registries), null);
        var ticks = new LevelChunkTicks<Block>();
        var entities = new ListTag();
        for (int i = 0; i < ys.length; i++) {
            var blockPos = new BlockPos(pos.getMinBlockX() + 3, ys[i], pos.getMinBlockZ() + 5);
            var chest = new ChestBlockEntity(blockPos, Blocks.CHEST.defaultBlockState());
            chest.setItem(0, new ItemStack(Items.DIAMOND, i + 1));
            chest.setItem(26, new ItemStack(Items.GRANITE, 17 + i));
            chunk.setBlockState(blockPos, Blocks.CHEST.defaultBlockState(), 0);
            chunk.setBlockEntity(chest);
            entities.add(chest.saveWithFullMetadata(registries));
            ticks.schedule(new ScheduledTick<>(Blocks.STONE, blockPos, 100L + i, i));
            ticks.schedule(new ScheduledTick<>(Blocks.STONE, blockPos, 200L + i, i + 10));
            check(ticks.hasScheduledTick(blockPos, Blocks.STONE), "full XYZ tick membership " + ys[i]);
        }
        check(chunk.getBlockEntities().size() == ys.length, "chests retain separate full XYZ keys");
        check(ticks.count() == ys.length, "tick dedup removes exact positions only");
        var tickCodec = SavedTick.codec(BuiltInRegistries.BLOCK.byNameCodec()).listOf();
        List<SavedTick<Block>> packed = ticks.pack(90L);
        var tag = new CompoundTag();
        tag.put("BlockEntities", entities);
        tag.put("Ticks", tickCodec.encodeStart(NbtOps.INSTANCE, packed).getOrThrow());
        NbtIo.writeCompressed(tag, file);
        CompoundTag reopened = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
        var saved = reopened.getListOrEmpty("BlockEntities");
        check(saved.size() == ys.length, "chest NBT survived close/reopen");
        var restored = new ProtoChunk(pos, UpgradeData.EMPTY, LevelHeightAccessor.create(minY, height),
                PalettedContainerFactory.create(registries), null);
        for (int i = 0; i < ys.length; i++) {
            var chestTag = saved.getCompound(i).orElseThrow();
            BlockPos restoredPos = BlockEntity.getPosFromTag(pos, chestTag);
            check(restoredPos.getY() == ys[i], "integer block entity Y survived disk " + ys[i]);
            BlockEntity decoded = BlockEntity.loadStatic(restoredPos, Blocks.CHEST.defaultBlockState(), chestTag, registries);
            check(decoded instanceof ChestBlockEntity, "real chest factory decoded NBT");
            var chest = (ChestBlockEntity) decoded;
            check(chest.getItem(0).is(Items.DIAMOND) && chest.getItem(0).getCount() == i + 1,
                    "unique inventory first slot " + ys[i]);
            check(chest.getItem(26).is(Items.GRANITE) && chest.getItem(26).getCount() == 17 + i,
                    "unique inventory last slot " + ys[i]);
            restored.setBlockEntity(chest);
        }
        check(restored.getBlockEntities().size() == ys.length, "restored block entity keys remain separate");
        List<SavedTick<Block>> decodedTicks = tickCodec.parse(NbtOps.INSTANCE, reopened.get("Ticks")).getOrThrow();
        check(decodedTicks.equals(packed), "tick codec preserves type, full XYZ, delay and priority");
        var reloaded = new LevelChunkTicks<Block>(decodedTicks);
        reloaded.unpack(1000L);
        for (int i = 0; i < ys.length; i++) {
            ScheduledTick<Block> tick = reloaded.poll();
            check(tick != null && tick.pos().getY() == ys[i] && tick.triggerTick() == 1010L + i,
                    "scheduled tick reload order and delay " + ys[i]);
            check(!reloaded.hasScheduledTick(tick.pos(), Blocks.STONE), "poll removes only consumed tick");
        }
        check(reloaded.count() == 0 && reloaded.poll() == null, "no duplicate tick remains");
    }

    private void check(boolean condition, String label) {
        assertions++;
        if (!condition) throw new IllegalStateException("Tall block entity/tick probe: " + label);
    }
}
