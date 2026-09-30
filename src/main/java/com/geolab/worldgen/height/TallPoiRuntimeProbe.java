package com.geolab.worldgen.height;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.storage.ChunkIOErrorReporter;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.chunk.storage.SectionStorage;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import net.minecraft.util.datafix.DataFixers;

/**
 * Native POI-manager round trip over ordinary and scientific height ranges.
 *
 * <p>This probe deliberately creates no tall {@code ServerLevel}.  It uses the
 * real {@link PoiManager}, {@link net.minecraft.world.entity.ai.village.poi.PoiSection}
 * and {@link net.minecraft.world.level.chunk.storage.SimpleRegionStorage}
 * against a disposable POI region, then closes and reopens that storage.  The
 * running QA server supplies the real dynamic registry access.</p>
 */
public final class TallPoiRuntimeProbe {
    public record Result(int tallPoints, int ordinaryPoints, int assertions, Path evidenceDirectory) {}

    private int assertions;

    private TallPoiRuntimeProbe() {}

    public static Result run(RegistryAccess registries) throws IOException {
        Path work = Path.of("").toAbsolutePath().normalize();
        if (!work.getFileName().toString().equals("run-tall-registry-probe"))
            throw new IllegalStateException(
                "POI probe may only write inside its isolated QA directory");
        Path evidence = Files.createDirectories(work.resolve("qa-evidence"));
        Path run = Files.createTempDirectory(evidence, "poi-roundtrip-");
        TallPoiRuntimeProbe probe = new TallPoiRuntimeProbe();

        Holder<PoiType> home = registries.lookupOrThrow(Registries.POINT_OF_INTEREST_TYPE)
                .getOrThrow(PoiTypes.HOME);
        int tall = probe.roundTrip(registries, home,
                LevelHeightAccessor.create(TallWorldSpec.MIN_Y, TallWorldSpec.HEIGHT),
                new ChunkPos(-41, 19), run.resolve("tall"), true);
        int ordinary = probe.roundTrip(registries, home,
                LevelHeightAccessor.create(-64, 384), new ChunkPos(41, 19),
                run.resolve("ordinary"), false);

        Files.writeString(run.resolve("result.txt"),
                "TALL_POI_MANAGER_OK\n"
                        + "tall_points=" + tall + "\n"
                        + "ordinary_points=" + ordinary + "\n"
                        + "assertions=" + probe.assertions + "\n"
                        + "evidence=real_poi_manager_sectionstorage_close_reopen\n"
                        + "not_proven=live_tall_serverlevel,poi_village_tick_network\n");
        return new Result(tall, ordinary, probe.assertions, run);
    }

    private int roundTrip(RegistryAccess registries, Holder<PoiType> home,
            LevelHeightAccessor height, ChunkPos chunk, Path directory, boolean tall)
            throws IOException {
        ChunkIOErrorReporter reporter = new ChunkIOErrorReporter() {
            @Override public void reportChunkLoadFailure(Throwable throwable,
                    RegionStorageInfo info, ChunkPos pos) {
                throw new IllegalStateException("POI load failure for " + info.type()
                        + " at " + pos, throwable);
            }

            @Override public void reportChunkSaveFailure(Throwable throwable,
                    RegionStorageInfo info, ChunkPos pos) {
                throw new IllegalStateException("POI save failure for " + info.type()
                        + " at " + pos, throwable);
            }
        };
        RegionStorageInfo info = new RegionStorageInfo(
                tall ? "geolab-tall-poi-probe" : "geolab-ordinary-poi-probe",
                Level.OVERWORLD, tall ? "poi-tall" : "poi-ordinary");
        PoiManager manager = new PoiManager(info, directory, DataFixers.getDataFixer(), true,
                registries, reporter, height);
        List<BlockPos> points = pointsFor(height, chunk, tall);
        try {
            for (BlockPos pos : points) {
                PoiRecord record = manager.add(pos, home);
                require(record != null, "native PoiSection accepted POI at " + pos);
                require(manager.existsAtPosition(PoiTypes.HOME, pos),
                        "PoiManager existsAtPosition accepted " + pos);
                require(manager.getType(pos).map(type -> type.is(PoiTypes.HOME)).orElse(false),
                        "PoiManager getType retained HOME at " + pos);
            }
            verifyLoadedChunk(manager, points, chunk, home, tall);
            manager.flushAll();
            synchronizeStorage(manager);
        } finally {
            manager.close();
        }

        // A fresh manager proves that the section data was actually written,
        // not merely retained in SectionStorage's in-memory map.
        PoiManager reopened = new PoiManager(info, directory, DataFixers.getDataFixer(), true,
                registries, reporter, height);
        try {
            for (BlockPos pos : points) {
                require(reopened.existsAtPosition(PoiTypes.HOME, pos),
                        "close/reopen retained POI at " + pos);
                require(reopened.getType(pos).map(type -> type.is(PoiTypes.HOME)).orElse(false),
                        "close/reopen retained POI type at " + pos);
            }
            for (BlockPos pos : points) {
                reopened.remove(pos);
                require(!reopened.existsAtPosition(PoiTypes.HOME, pos),
                        "PoiManager removed POI at " + pos);
            }
            // Flush the owning chunk explicitly as well as through the bulk
            // helper.  The explicit path is the native SectionStorage API
            // used by live world saves and makes the persistence assertion
            // independent of a caller's tick budget.
            reopened.flush(chunk);
            reopened.flushAll();
            synchronizeStorage(reopened);
        } finally {
            reopened.close();
        }

        PoiManager empty = new PoiManager(info, directory, DataFixers.getDataFixer(), true,
                registries, reporter, height);
        try {
            for (BlockPos pos : points) {
                require(!empty.existsAtPosition(PoiTypes.HOME, pos),
                        "remove persisted at " + pos);
            }
        } finally {
            empty.close();
        }
        return points.size();
    }

    /**
     * SectionStorage.flushAll only enqueues IOWorker stores and intentionally
     * does not wait for them.  IOWorker.close marks shutdown before a pending
     * store is guaranteed to run, so closing immediately after flushAll can
     * leave the previous region payload on disk.  Await the native
     * SimpleRegionStorage synchronization while its owning manager is still
     * open; this is deterministic and does not sleep or use Unsafe.
     */
    private static void synchronizeStorage(PoiManager manager) {
        try {
            Field field = SectionStorage.class.getDeclaredField("simpleRegionStorage");
            field.setAccessible(true);
            SimpleRegionStorage storage = (SimpleRegionStorage)field.get(manager);
            storage.synchronize(true).join();
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot reach native POI storage synchronizer", failure);
        }
    }

    private static List<BlockPos> pointsFor(LevelHeightAccessor height, ChunkPos chunk,
            boolean tall) {
        int x = chunk.getMinBlockX() + 3;
        int z = chunk.getMinBlockZ() + 5;
        if (tall) {
            return List.of(
                    new BlockPos(x, TallWorldSpec.MIN_Y, z),
                    new BlockPos(x, 0, z),
                    new BlockPos(x, 4096, z),
                    new BlockPos(x, TallWorldSpec.MAX_BLOCK_Y, z));
        }
        return List.of(
                new BlockPos(x, height.getMinY(), z),
                new BlockPos(x, 0, z),
                new BlockPos(x, height.getMaxY(), z));
    }

    private void verifyLoadedChunk(PoiManager manager, List<BlockPos> points,
            ChunkPos chunk, Holder<PoiType> home, boolean tall) {
        Predicate<Holder<PoiType>> isHome = holder -> holder.is(PoiTypes.HOME);
        long count = manager.getInChunk(isHome, chunk, PoiManager.Occupancy.ANY).count();
        require(count == points.size(), (tall ? "tall" : "ordinary")
                + " PoiManager/PoiSection chunk scan found " + count
                + " records, expected " + points.size());
        require(manager.getCountInRange(isHome, points.get(1), 64,
                        PoiManager.Occupancy.ANY) >= 1,
                "PoiManager range query found a native record near Y=" + points.get(1).getY());
    }

    private void require(boolean condition, String message) {
        assertions++;
        if (!condition) throw new IllegalStateException("Tall POI runtime probe: " + message);
    }
}
