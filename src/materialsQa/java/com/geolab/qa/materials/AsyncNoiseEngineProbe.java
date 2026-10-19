package com.geolab.qa.materials;

import com.geolab.worldgen.HornPeakDensityFunction;
import com.geolab.worldgen.ScientificChunkMapRuntimeBinder;
import com.geolab.worldgen.ScientificGenerationBridge;
import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.ScientificAsyncNoisePreparation;
import com.geolab.worldgen.SeededV4PlanSource;
import com.geolab.worldgen.height.ScientificPlanningLifecycle;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.TallWorldWorldMetadata;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.*;

/** Real transformed fillFromNoise/doFill and palettes; not FEATURES/LIGHT or gameplay. */
public final class AsyncNoiseEngineProbe {
    public static void verify(PalettedContainerFactory factory) throws Exception {
        long seed = 41;
        var source = new SeededV4PlanSource();
        var plan = source.prepare(seed);
        var compiled = plan.frozen().compile(plan.candidates());
        var bridge = ScientificGenerationBridge.bind(TallWorldWorldMetadata.from(TallWorldSpec.scientificBareRock()),
                ScientificPlanningLifecycle.approved(compiled.world().fingerprint(), compiled.provider().plan().approvalFingerprint()),
                compiled.world(), compiled.contract(), compiled.provider(), compiled.bindings());
        var bindRegions = ScientificGenerationBridge.class.getDeclaredMethod("bindRegions", ScientificGenerationBridge.RegionalPlanSource.class);
        bindRegions.setAccessible(true);
        bindRegions.invoke(bridge, (ScientificGenerationBridge.RegionalPlanSource) source::prepare);
        var lookup = VanillaRegistries.createLookup();
        var noises = lookup.lookupOrThrow(Registries.NOISE);
        var horn = new HornPeakDensityFunction(ScientificGenerationOptions.defaultOptions().profile(), 300, 600, 3600,
                4, .85, Optional.of(new DensityFunction.NoiseHolder(noises.getOrThrow(Noises.TEMPERATURE))), 4);
        var zero = DensityFunctions.constant(0);
        var router = new NoiseRouter(zero, zero, zero, zero, zero, zero, zero, zero, zero, zero,
                DensityFunctions.findTopSurface(horn, DensityFunctions.constant(4000), -1500, 8), horn, zero, zero, zero);
        var settings = new NoiseGeneratorSettings(new NoiseSettings(-2048, 8192, 1, 2),
                Blocks.STONE.defaultBlockState(), Blocks.WATER.defaultBlockState(), router,
                SurfaceRules.state(Blocks.STONE.defaultBlockState()), List.of(), -1024, false, false, false, false);
        var random = RandomState.create(settings, noises, seed);
        for (var density : ScientificChunkMapRuntimeBinder.findDensities(random)) bridge.bindDensity(density);
        var generator = new NoiseBasedChunkGenerator(new FixedBiomeSource(lookup.lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS)),
                Holder.direct(settings));
        var structures = new StructureManager(null, new WorldOptions(seed, false, false), null) {
            @Override public List<net.minecraft.world.level.levelgen.structure.StructureStart> startsForStructure(
                    ChunkPos pos, java.util.function.Predicate<net.minecraft.world.level.levelgen.structure.Structure> matcher) {
                return List.of();
            }
        };
        var height = LevelHeightAccessor.create(-2048, 8192);
        var vanilla = new ProtoChunk(new ChunkPos(63, 0), UpgradeData.EMPTY, height, factory, null);
        var nativeChunk = new ProtoChunk(new ChunkPos(63, 0), UpgradeData.EMPTY, height, factory, null);
        String previous = System.getProperty("geolab.experimentalNativeFill");
        double vanillaMs, nativeMs;
        var warmVanilla = new double[3];
        var warmNative = new double[3];
        try {
            System.setProperty("geolab.experimentalNativeFill", "false");
            long start = System.nanoTime();
            generator.fillFromNoise(net.minecraft.world.level.levelgen.blending.Blender.empty(), random, structures, vanilla)
                    .get(120, TimeUnit.SECONDS);
            vanillaMs = (System.nanoTime() - start) / 1_000_000.0;
            System.setProperty("geolab.experimentalNativeFill", "true");
            start = System.nanoTime();
            generator.fillFromNoise(net.minecraft.world.level.levelgen.blending.Blender.empty(), random, structures, nativeChunk)
                    .get(120, TimeUnit.SECONDS);
            nativeMs = (System.nanoTime() - start) / 1_000_000.0;
            for (int repeat = 0; repeat < 3; repeat++) {
                for (boolean nativeMode : new boolean[]{false, true}) {
                    var sample = new ProtoChunk(new ChunkPos(63, 0), UpgradeData.EMPTY, height, factory, null);
                    System.setProperty("geolab.experimentalNativeFill", Boolean.toString(nativeMode));
                    start = System.nanoTime();
                    generator.fillFromNoise(net.minecraft.world.level.levelgen.blending.Blender.empty(), random, structures, sample)
                            .get(120, TimeUnit.SECONDS);
                    (nativeMode ? warmNative : warmVanilla)[repeat] = (System.nanoTime() - start) / 1_000_000.0;
                }
            }
        } finally {
            if (previous == null) System.clearProperty("geolab.experimentalNativeFill");
            else System.setProperty("geolab.experimentalNativeFill", previous);
        }
        int checks = 0;
        var pos = new BlockPos.MutableBlockPos();
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            for (int y = -2048; y < 6144; y++) {
                pos.set(1008 + x, y, z);
                if (!vanilla.getBlockState(pos).equals(nativeChunk.getBlockState(pos)))
                    throw new AssertionError("Native/vanilla NOISE differs at " + pos);
                checks++;
            }
            for (var type : new Heightmap.Types[]{Heightmap.Types.OCEAN_FLOOR_WG, Heightmap.Types.WORLD_SURFACE_WG}) {
                if (vanilla.getOrCreateHeightmapUnprimed(type).getFirstAvailable(x, z)
                        != nativeChunk.getOrCreateHeightmapUnprimed(type).getFirstAvailable(x, z))
                    throw new AssertionError("Engine/native heightmaps differ");
                checks++;
            }
        }
        var transfers = Class.forName("com.geolab.worldgen.ScientificAsyncNoisePreparation").getDeclaredField("IN_FLIGHT");
        transfers.setAccessible(true);
        if (!((java.util.Map<?, ?>) transfers.get(null)).isEmpty()) throw new AssertionError("NOISE transfer retained completed chunk");
        verifyFeatureTransfer(bridge, random, height, factory);
        verifyHeightQuery(bridge, random, generator, height);
        com.geolab.GeoLab.LOGGER.info("ASYNC_NOISE_ENGINE_PROBE_OK checks={} vanilla_with_cold_halo_ms={} native_with_warm_halo_ms={} actual_transformed_engine=true full_chunk_throughput=false gameplay=false",
                checks, vanillaMs, nativeMs);
        com.geolab.GeoLab.LOGGER.info("NOISE_WARM_COMPARISON vanilla_ms={} native_ms={} same_prepared_halo=true full_chunk_throughput=false",
                java.util.Arrays.toString(warmVanilla), java.util.Arrays.toString(warmNative));
    }

    /** Exercises the stage boundary with real ProtoChunk keys, not material writes or full FEATURES. */
    private static void verifyFeatureTransfer(ScientificGenerationBridge bridge, RandomState random,
            LevelHeightAccessor height, PalettedContainerFactory factory) throws Exception {
        var chunk = new ProtoChunk(new ChunkPos(64, 0), UpgradeData.EMPTY, height, factory, null);
        ScientificAsyncNoisePreparation.fill(random, chunk,
                () -> java.util.concurrent.CompletableFuture.completedFuture(chunk)).get(120, TimeUnit.SECONDS);
        var retained = ScientificAsyncNoisePreparation.materialSnapshot(bridge, chunk);
        bridge.invalidateDerivedCaches();
        if (bridge.regionPlanState(new SeededV4PlanSource.RegionKey(1, 0)) != ScientificGenerationBridge.RegionPlanState.PENDING)
            throw new AssertionError("Regional invalidation did not remove READY owner");
        var engine = new java.util.concurrent.CompletableFuture<net.minecraft.world.level.chunk.ChunkAccess>();
        var features = ScientificAsyncNoisePreparation.features(random, chunk, () -> {
            if (ScientificAsyncNoisePreparation.materialSnapshot(bridge, chunk) != retained)
                throw new AssertionError("FEATURES lost NOISE owner after regional eviction");
            return engine;
        });
        if (features.isDone()) throw new AssertionError("FEATURES completed before engine future");
        engine.complete(chunk);
        features.get(30, TimeUnit.SECONDS);
        requireReleased(bridge, chunk);

        var restored = new ProtoChunk(new ChunkPos(64, 0), UpgradeData.EMPTY, height, factory, null);
        Thread submitter = Thread.currentThread();
        ScientificAsyncNoisePreparation.features(random, restored, () -> {
            if (Thread.currentThread() == submitter) throw new AssertionError("Restored FEATURES prepared on submitter");
            ScientificAsyncNoisePreparation.materialSnapshot(bridge, restored).requireLive();
            return java.util.concurrent.CompletableFuture.completedFuture(restored);
        }).get(120, TimeUnit.SECONDS);
        requireReleased(bridge, restored);

        for (boolean cancelled : new boolean[]{false, true}) {
            var interrupted = new ProtoChunk(new ChunkPos(64, 0), UpgradeData.EMPTY, height, factory, null);
            var failingEngine = new java.util.concurrent.CompletableFuture<net.minecraft.world.level.chunk.ChunkAccess>();
            var failed = ScientificAsyncNoisePreparation.features(random, interrupted, () -> {
                ScientificAsyncNoisePreparation.materialSnapshot(bridge, interrupted).requireLive();
                if (cancelled) failingEngine.cancel(false);
                else failingEngine.completeExceptionally(new IllegalStateException("fixture FEATURES rejection"));
                return failingEngine;
            });
            try { failed.get(30, TimeUnit.SECONDS); throw new AssertionError("FEATURES failure was swallowed"); }
            catch (java.util.concurrent.ExecutionException | java.util.concurrent.CancellationException expected) { }
            requireReleased(bridge, interrupted);
        }
        com.geolab.GeoLab.LOGGER.info("SCIENTIFIC_FEATURES_PLAN_TRANSFER_OK noise_owner_survives_eviction=true restored_async=true success_failure_cancel_cleanup=true actual_features_writes=false gameplay=false");
    }

    private static void requireReleased(ScientificGenerationBridge bridge, ProtoChunk chunk) {
        try {
            ScientificAsyncNoisePreparation.materialSnapshot(bridge, chunk);
            throw new AssertionError("Completed FEATURES retained its chunk plan");
        } catch (IllegalStateException expected) {
            if (!expected.getMessage().contains("without its prepared chunk plan")) throw expected;
        }
    }

    private static void verifyHeightQuery(ScientificGenerationBridge bridge, RandomState random,
            NoiseBasedChunkGenerator generator, LevelHeightAccessor height) throws Exception {
        bridge.invalidateDerivedCaches();
        int queryX = 3071; // A new region edge, outside the prior NOISE thread-local column.
        try { generator.getBaseColumn(queryX, 0, height, random); throw new AssertionError("Unprepared query silently planned"); }
        catch (ScientificGenerationBridge.RegionalPlanPendingException expected) { }
        var expected = ScientificAsyncNoisePreparation.query(random, queryX, 0,
                () -> generator.getBaseColumn(queryX, 0, height, random)).get(120, TimeUnit.SECONDS);
        bridge.invalidateDerivedCaches();
        var actual = ScientificAsyncNoisePreparation.query(random, queryX, 0, () -> {
            var column = generator.getBaseColumn(queryX, 0, height, random);
            bridge.invalidateDerivedCaches();
            // The pinned query remains usable after cache-only invalidation.
            var pinned = generator.getBaseColumn(queryX, 0, height, random);
            for (int y = height.getMinY(); y <= height.getMaxY(); y++)
                if (!column.getBlock(y).equals(pinned.getBlock(y))) throw new AssertionError("Pinned query changed after eviction");
            return column;
        }).get(120, TimeUnit.SECONDS);
        for (int y = height.getMinY(); y <= height.getMaxY(); y++)
            if (!expected.getBlock(y).equals(actual.getBlock(y))) throw new AssertionError("Prepared height query changed geometry");
        com.geolab.GeoLab.LOGGER.info("SCIENTIFIC_EXACT_HEIGHT_QUERY_OK regional_boundary=true eviction_pinned=true no_sync_prepare=true gameplay=false");
    }
}
