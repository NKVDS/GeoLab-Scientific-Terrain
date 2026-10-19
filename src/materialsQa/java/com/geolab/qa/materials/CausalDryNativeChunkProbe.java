package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.DedicatedRockBlockStates;
import com.geolab.worldgen.NativeRockBlockStates;
import com.geolab.worldgen.causal.CausalDryCompiler;
import com.geolab.worldgen.causal.CausalDryNativeChunk;
import com.geolab.worldgen.causal.CausalDryNativeSection;
import com.geolab.worldgen.causal.CausalDryProgram;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.HashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;

/** Full-height storage oracle; excludes live status, light, save and client publication. */
final class CausalDryNativeChunkProbe {
    private static int checks;

    static void verify(PalettedContainerFactory factory) {
        checks = 0;
        var declaration = CausalDryNativeSectionProbe.fixture();
        var program = CausalDryCompiler.compile(declaration);
        long assemblyNanos = 0;
        int chunks = 0;
        for (int[] coordinate : new int[][]{{-1, 0}, {0, -1}, {6, 0}}) {
            var source = program.realize(coordinate[0], coordinate[1]);
            for (var palette : CausalDryNativeSection.Palette.values()) {
                var checkpoints = new AtomicInteger();
                long start = System.nanoTime();
                var result = PlanningCancellation.run(() -> {
                    checkpoints.incrementAndGet();
                    return false;
                }, () -> CausalDryNativeChunk.realize(source, palette, factory));
                assemblyNanos += System.nanoTime() - start;
                chunks++;
                var chunk = result.chunk();
                check(result.source() == source && result.palette() == palette, "Source ownership/binding");
                check(!result.publicationAuthorized() && chunk.getPersistedStatus() == ChunkStatus.EMPTY
                        && !chunk.isLightCorrect(), "Detached chunk must remain unadmitted and unlit");
                check(chunk.getPos().x() == coordinate[0] && chunk.getPos().z() == coordinate[1], "Chunk coordinates");
                check(chunk.getMinY() == TallWorldSpec.MIN_Y && chunk.getHeight() == TallWorldSpec.HEIGHT,
                        "Full native height contract");
                check(chunk.getSections().length == 512, "Full native section array");
                var unique = new IdentityHashMap<LevelChunkSection, Boolean>();
                var materials = new java.util.HashSet<com.geolab.worldgen.geology.GeologicalMaterial>();
                int[] occupied = new int[512];
                var position = new BlockPos.MutableBlockPos();
                for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                    int worldX = coordinate[0] * 16 + x, worldZ = coordinate[1] * 16 + z;
                    var ray = source.rocks().get(z * 16 + x);
                    var mapped = ray.stream().map(interval -> {
                        materials.add(interval.material());
                        return palette == CausalDryNativeSection.Palette.DEDICATED_ROCKS
                                ? DedicatedRockBlockStates.state(interval.material())
                                : NativeRockBlockStates.state(interval.material());
                    }).toList();
                    int interval = 0;
                    double roof = 1600 + 240 * Math.sin(2 * Math.PI * (worldX + .5) / 1024)
                            + 80 * Math.sin(2 * Math.PI * ((worldX + .5) * Math.cos(Math.PI / 2)
                            + (worldZ + .5) * Math.sin(Math.PI / 2)) / 2048);
                    int expectedTop = (int) Math.ceil(roof - .5) - 1;
                    check(ray.getLast().maxY() == expectedTop, "Independent analytical roof");
                    check(chunk.getSkyLightSources().getLowestSourceY(x, z) == expectedTop + 1,
                            "Native sky source initialized from actual geological blocks");
                    for (int y = TallWorldSpec.MIN_Y; y <= TallWorldSpec.MAX_BLOCK_Y; y++) {
                        while (interval < ray.size() && ray.get(interval).maxY() < y) interval++;
                        var expected = interval < ray.size() ? mapped.get(interval) : Blocks.AIR.defaultBlockState();
                        if (!expected.isEmpty()) occupied[(y - TallWorldSpec.MIN_Y) / 16]++;
                        position.set(worldX, y, worldZ);
                        check(chunk.getBlockState(position) == expected, "Full-height block storage oracle");
                    }
                    for (var type : EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG))
                        check(chunk.getOrCreateHeightmapUnprimed(type).getHighestTaken(x, z) == expectedTop,
                                "Analytical WG heightmap oracle");
                    for (var rock : ray) for (int y : new int[]{rock.minY(), rock.maxY()})
                        check(declaration.history().sample(worldX + .5, y + .5, worldZ + .5).equals(rock.material()),
                                "Independent history at geological endpoints");
                }
                check(result.mappedMaterialCount() == materials.size(), "Request-local palette cache coverage");
                for (int i = 0; i < 512; i++) {
                    var section = chunk.getSection(i);
                    check(section != null && unique.put(section, true) == null, "Fresh section ownership including upper air");
                    check(section.hasOnlyAir() == (occupied[i] == 0) && !section.hasFluid()
                            && !section.isRandomlyTicking(), "Native dry counts");
                    section.recalcBlockCounts();
                    check(section.hasOnlyAir() == (occupied[i] == 0), "Native recount parity");
                    section.acquire();
                    section.release();
                }
                for (var type : EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG)) {
                    long[] before = chunk.getOrCreateHeightmapUnprimed(type).getRawData().clone();
                    Heightmap.primeHeightmaps(chunk, EnumSet.of(type));
                    check(Arrays.equals(before, chunk.getOrCreateHeightmapUnprimed(type).getRawData()),
                            "Native block-scan heightmap parity");
                    var decoded = new Heightmap(chunk, type);
                    decoded.setRawData(chunk, type, before);
                    check(Arrays.equals(before, decoded.getRawData()), "Full-height raw heightmap codec");
                }
                // Exercise early assembly, later sections, heightmaps, and the final publication checkpoint.
                for (int allowance : new int[]{1, 520, 1000, checkpoints.get() - 128, checkpoints.get() - 2}) {
                    var cancelled = new AtomicInteger();
                    try {
                        PlanningCancellation.run(() -> cancelled.incrementAndGet() > allowance,
                                () -> CausalDryNativeChunk.realize(source, palette, factory));
                        throw new AssertionError("Partial native chunk escaped cancellation");
                    } catch (PlanningCancellation.Cancelled expected) {
                        check(!PlanningCancellation.capture().getAsBoolean(), "Cancellation scope isolation");
                    }
                }
                var retry = CausalDryNativeChunk.realize(source, palette, factory);
                check(retry.fingerprint().equals(result.fingerprint()) && retry.source() == source, "Deterministic retry binding");
                for (int sectionIndex : new int[]{0, 511}) {
                    var original = chunk.getSection(sectionIndex).getBlockState(0, 0, 0);
                    chunk.getSection(sectionIndex).setBlockState(0, 0, 0, original.isEmpty()
                            ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
                    check(retry.chunk().getSection(sectionIndex).getBlockState(0, 0, 0) == original,
                            "Repeat chunk mutation isolation for solid and upper air");
                }
            }
        }
        GeoLab.LOGGER.info("CAUSAL_DRY_NATIVE_CHUNK_OK checks={} chunks={} height=8192 dense_voxels=12582912 native_heightmap=true cancellation=true assembly_total_ms={} upstream_compile_included=false production=false light=false full=false save_reopen=false client_rendered=false full_mc_chunks_per_second=UNMEASURED",
                checks, chunks, assemblyNanos / 1e6);
        benchmark(List.of(program.realize(-1, 0), program.realize(0, -1), program.realize(6, 0)), factory);
    }

    private record Cost(long nanos, long bytes, long witness) { }

    private static void benchmark(List<CausalDryProgram.RealizedChunk> sources, PalettedContainerFactory factory) {
        var bean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        check(bean.isThreadAllocatedMemorySupported(), "Allocation instrumentation unavailable");
        bean.setThreadAllocatedMemoryEnabled(true);
        var reference = new long[8];
        var direct = new long[8];
        var referenceBytes = new long[8];
        var directBytes = new long[8];
        for (int round = -4; round < 8; round++) {
            long rt = 0, dt = 0, rb = 0, db = 0;
            for (var source : sources) for (var palette : CausalDryNativeSection.Palette.values()) {
                Supplier<ProtoChunk> old = () -> sectionReference(source, palette, factory);
                Supplier<ProtoChunk> fast = () -> CausalDryNativeChunk.realize(source, palette, factory).chunk();
                Cost first = measure((round & 1) == 0 ? old : fast, bean);
                Cost second = measure((round & 1) == 0 ? fast : old, bean);
                Cost r = (round & 1) == 0 ? first : second, d = (round & 1) == 0 ? second : first;
                check(r.witness() == d.witness(), "Assembly reference witness parity");
                rt += r.nanos(); dt += d.nanos(); rb += r.bytes(); db += d.bytes();
            }
            if (round >= 0) {
                reference[round] = rt; direct[round] = dt;
                referenceBytes[round] = rb; directBytes[round] = db;
            }
        }
        GeoLab.LOGGER.info("CAUSAL_DRY_NATIVE_ASSEMBLY_COST chunks_per_batch=6 warmup_pairs=4 measured_pairs=8 alternating_order=true reference=section_plan_path reference_ms={} direct_ms={} reference_thread_bytes={} direct_thread_bytes={} upstream_compile=false full=false light=false client=false retained_heap=UNMEASURED full_mc_chunks_per_second=UNMEASURED",
                Arrays.stream(reference).mapToDouble(value -> value / 1e6).boxed().toList(),
                Arrays.stream(direct).mapToDouble(value -> value / 1e6).boxed().toList(),
                Arrays.toString(referenceBytes), Arrays.toString(directBytes));
    }

    private static Cost measure(Supplier<ProtoChunk> operation, com.sun.management.ThreadMXBean bean) {
        long thread = Thread.currentThread().threadId();
        long beforeBytes = bean.getThreadAllocatedBytes(thread), start = System.nanoTime();
        var result = operation.get();
        long elapsed = System.nanoTime() - start, bytes = bean.getThreadAllocatedBytes(thread) - beforeBytes;
        long witness = 0;
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++)
            witness = 31 * witness + result.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG).getHighestTaken(x, z);
        return new Cost(elapsed, bytes, witness);
    }

    /** Executable section-plan baseline, independent of the direct interval sweep. */
    private static ProtoChunk sectionReference(CausalDryProgram.RealizedChunk source,
                                               CausalDryNativeSection.Palette palette,
                                               PalettedContainerFactory factory) {
        int top = source.rocks().stream().mapToInt(ray -> ray.getLast().maxY()).max().orElseThrow();
        var sections = new LevelChunkSection[512];
        for (int y = -128; y <= Math.floorDiv(top, 16); y++)
            sections[y + 128] = CausalDryNativeSection.realize(CausalDryNativeSection.compile(source, y), palette, factory).section();
        var chunk = new ProtoChunk(new ChunkPos(source.occupancy().chunkX(), source.occupancy().chunkZ()),
                UpgradeData.EMPTY, sections, new net.minecraft.world.ticks.ProtoChunkTicks<>(),
                new net.minecraft.world.ticks.ProtoChunkTicks<>(),
                LevelHeightAccessor.create(TallWorldSpec.MIN_Y, TallWorldSpec.HEIGHT), factory, null);
        var mapped = new HashMap<com.geolab.worldgen.geology.GeologicalMaterial, net.minecraft.world.level.block.state.BlockState>();
        for (int i = 0; i < 256; i++) {
            var roof = source.rocks().get(i).getLast();
            var state = mapped.computeIfAbsent(roof.material(), rock -> palette == CausalDryNativeSection.Palette.DEDICATED_ROCKS
                    ? DedicatedRockBlockStates.state(rock) : NativeRockBlockStates.state(rock));
            chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG).update(i % 16, roof.maxY(), i / 16, state);
            chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG).update(i % 16, roof.maxY(), i / 16, state);
        }
        chunk.initializeLightSources();
        return chunk;
    }

    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }
}
