package com.geolab.worldgen.v6.carrier;

import com.geolab.GeoLab;
import com.geolab.worldgen.ScientificPackedStorage;
import com.geolab.worldgen.geology.ScientificDepositType;
import com.geolab.worldgen.v6.modules.alpine.AlpineCirqueBasin;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.spi.V6ColumnProfile.SurfaceWaterKind;
import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.blending.Blender;

/** Opt-in native carrier regression using a private ProtoChunk and real migrated palettes. */
public final class V6NativeCarrierRegression {
    private static final int BASAL_SAMPLE_ELEVATION_M = -800;
    private static final int SEARCH_CHUNK_RADIUS = 24;

    private V6NativeCarrierRegression() {}

    public static void run(ServerLevel level, V6ChunkGenerator generator) {
        V6PipelineEngine engine = generator.pipelineEngine().orElseThrow();
        ChunkPos chunkPos = findMixedBasalChunk(engine);
        ProtoChunk chunk = new ProtoChunk(chunkPos, UpgradeData.EMPTY, level,
                level.palettedContainerFactory(), null);
        var random = level.getChunkSource().randomState();
        var structures = level.structureManager();
        generator.createBiomes(random, Blender.empty(), structures, chunk).join();
        var biome = generator.getBiomeSource().possibleBiomes().iterator().next();
        for (var section : chunk.getSections()) {
            require(section.getBiomes().bitsPerEntry() == 0, "fixed biome must use zero-bit storage");
            require(section.getNoiseBiome(0, 0, 0).equals(biome)
                    && section.getNoiseBiome(3, 3, 3).equals(biome), "fixed biome at every section height");
        }

        generator.fillFromNoise(Blender.empty(), random, structures, chunk).join();
        var columns = engine.projectChunkColumns(chunkPos.x(), chunkPos.z());
        var bus = engine.fieldBusForBlock(chunkPos.getMinBlockX(), chunkPos.getMinBlockZ());
        int checkedBlocks = 0;
        for (int i = 0; i < columns.length; i++) {
            var column = columns[i];
            int x = column.worldX();
            int z = column.worldZ();
            int minY = chunk.getMinY();
            int bedrock = column.bedrockTopY();
            int top = column.topY();
            int strataBottom = bedrock - V6ColumnProfile.STRATA_DEPTH_M;
            for (int y : new int[]{minY, minY + 16, strataBottom - 1, strataBottom,
                    bedrock - 1, bedrock, bedrock + 1, top, top + 1, chunk.getMaxY()}) {
                checkBlock(chunk, x, y, z, column.materialAt(y, bus, V6BlockPalette.INSTANCE));
                checkedBlocks++;
            }
            if ((i & 63) == 0) {
                var expected = generator.getBaseColumn(x, z, level, random);
                for (int y = strataBottom; y <= top; y++) {
                    checkBlock(chunk, x, y, z, expected.getBlock(y));
                    checkedBlocks++;
                }
                verifyHeightmap(generator, level, chunk, column, Heightmap.Types.WORLD_SURFACE_WG);
                verifyHeightmap(generator, level, chunk, column, Heightmap.Types.OCEAN_FLOOR_WG);
            }
        }
        verifyMixedBasalIsolation(chunk);
        int[] waterKinds = verifyWaterColumns(chunk, columns);
        verifyWaterFixture(level, generator, 73L, "Dc", 43.0, "Im-C", "w", "DEEPLY_INCISED_RANGE",
                1750, 1364, SurfaceWaterKind.FLOWING, waterKinds);
        verifyWaterFixture(level, generator, 51338L, "Do", 46.5, "Im-A", "f", "ELEVATED_ALPINE_PLATEAU",
                1098, -1883, SurfaceWaterKind.STANDING, waterKinds);
        verifyWaterFixture(level, generator, 73L, "Dc", 42.5, "Im-B", "w", "DEEPLY_INCISED_RANGE",
                -421, -358, SurfaceWaterKind.STANDING, waterKinds);
        verifyWaterFixture(level, generator, 73L, "Dc", 42.5, "Im-B", "w", "DEEPLY_INCISED_RANGE",
                -473, -885, SurfaceWaterKind.NONE, waterKinds);
        verifyPortalFixture(level, generator);
        require(waterKinds[SurfaceWaterKind.NONE.ordinal()] > 0
                        && waterKinds[SurfaceWaterKind.FLOWING.ordinal()] > 0
                        && waterKinds[SurfaceWaterKind.STANDING.ordinal()] > 0,
                "native fixtures must cover dry, flowing and standing surface water");
        GeoLab.LOGGER.info("GEOLAB_V6_NATIVE_CARRIER_OK chunk={} block_assertions={} fixed_biome_sections={} mixed_basal_cow=true",
                chunkPos, checkedBlocks, chunk.getSectionsCount());
        GeoLab.LOGGER.info("GEOLAB_V6_NATIVE_WATER_OK dry_columns={} flowing_columns={} standing_columns={} private_fixture_chunks=4",
                waterKinds[SurfaceWaterKind.NONE.ordinal()], waterKinds[SurfaceWaterKind.FLOWING.ordinal()],
                waterKinds[SurfaceWaterKind.STANDING.ordinal()]);
    }

    private static void verifyWaterFixture(ServerLevel level, V6ChunkGenerator host, long seed,
                                           String thermal, double latitude, String moisture, String season,
                                           String skeleton, int x, int z, SurfaceWaterKind expectedKind, int[] counts) {
        var generator = fixtureGenerator(host, seed, thermal, latitude, moisture, season, skeleton);
        var chunkPos = new ChunkPos(Math.floorDiv(x, 16), Math.floorDiv(z, 16));
        var chunk = new ProtoChunk(chunkPos, UpgradeData.EMPTY, level, level.palettedContainerFactory(), null);
        var random = level.getChunkSource().randomState();
        generator.createBiomes(random, Blender.empty(), level.structureManager(), chunk).join();
        generator.fillFromNoise(Blender.empty(), random, level.structureManager(), chunk).join();
        var engine = generator.pipelineEngine().orElseThrow();
        var columns = engine.projectChunkColumns(chunkPos.x(), chunkPos.z());
        var witness = columns[((z & 15) << 4) | (x & 15)];
        require(witness.surfaceWaterKind() == expectedKind && witness.hasSurfaceWater() == (expectedKind != SurfaceWaterKind.NONE),
                "natural " + expectedKind + " fixture disappeared at " + seed + "/" + x + "/" + z);
        if (latitude == 42.5 && seed == 73L) {
            var report = GlaciatedAlpineModule.basinAt(engine.situationDomainForBlock(x, z), x, z).orElseThrow().report();
            if (expectedKind == SurfaceWaterKind.STANDING) {
                require(report.wet() && witness.waterSurfaceY() == report.spillY()
                                && witness.depositType() == ScientificDepositType.ALLUVIAL_SILT
                                && witness.depositThicknessBlocks() > 1,
                        "natural cirque needs a sediment floor and a verified outlet");
            } else {
                require(report.state() == AlpineCirqueBasin.State.PERMEABLE && witness.bedrockTopY() == witness.topY(),
                        "a permeable rock basin must remain dry");
            }
            var fields = engine.fieldBusForBlock(x, z);
            for (int y = witness.bedrockTopY(); y <= witness.topY() + 1; y++) {
                checkBlock(chunk, x, y, z, witness.materialAt(y, fields, V6BlockPalette.INSTANCE));
            }
            verifyHeightmap(generator, level, chunk, witness, Heightmap.Types.WORLD_SURFACE_WG);
            verifyHeightmap(generator, level, chunk, witness, Heightmap.Types.OCEAN_FLOOR_WG);
        }
        int[] found = verifyWaterColumns(chunk, columns);
        for (int i = 0; i < counts.length; i++) counts[i] += found[i];
        GeoLab.LOGGER.info("GEOLAB_V6_NATIVE_WATER_FIXTURE seed={} x={} z={} kind={} floor_y={} water_y={}",
                seed, x, z, expectedKind, witness.solidOrIceTopY(), witness.waterSurfaceY());
        generator.pipelineEngine().orElseThrow().invalidateCaches();
    }

    private static V6ChunkGenerator fixtureGenerator(V6ChunkGenerator host, long seed, String thermal,
                                                     double latitude, String moisture, String season,
                                                     String skeleton) {
        var draft = new V6ClimateDraftSpec(V6WorldIdentity.ScopeMode.DESIGNATED_SYSTEM.code(),
                V6WorldIdentity.GLACIATED_ALPINE_ID, thermal, latitude, moisture, season, skeleton);
        var generator = new V6ChunkGenerator(host.getBiomeSource(), Optional.of(draft));
        generator.restoreWorldIdentity(generator.resolveWorldIdentity(seed));
        return generator;
    }

    private static void verifyPortalFixture(ServerLevel level, V6ChunkGenerator host) {
        var generator = fixtureGenerator(host, 51338L, "Dc", 43.0, "Im-C", "w", "DEEPLY_INCISED_RANGE");
        var engine = generator.pipelineEngine().orElseThrow();
        var column = engine.projectColumn(466, -678);
        int iceBase = column.bedrockTopY() + column.depositThicknessBlocks() + column.erraticClastBlocks();
        require(column.subglacialCavityBlocks() >= 2
                        && column.iceThicknessBlocks() - column.subglacialCavityBlocks() >= 4,
                "natural portal fixture must retain its four-metre ice roof");
        var start = new BlockPos(466, iceBase + 2, -678);
        var columns = new HashMap<Long, V6ColumnProfile>();
        var seen = new HashSet<BlockPos>();
        var parents = new HashMap<BlockPos, BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        queue.add(start);
        BlockPos exit = null;
        while (!queue.isEmpty() && seen.size() < 20_000) {
            var point = queue.removeFirst();
            if (Math.abs(point.getX() - start.getX()) > 20 || Math.abs(point.getZ() - start.getZ()) > 20
                    || Math.abs(point.getY() - iceBase) > 8 || !seen.add(point)) continue;
            long key = ((long) point.getX() << 32) ^ (point.getZ() & 0xFFFF_FFFFL);
            var profile = columns.computeIfAbsent(key,
                    unused -> engine.projectColumn(point.getX(), point.getZ()));
            if (point.getY() > profile.topY()) {
                exit = point;
                break;
            }
            int base = profile.bedrockTopY() + (profile.icePhase() == V6ColumnProfile.IcePhase.DEBRIS_MANTLED_ICE_CORE
                    ? 0 : profile.depositThicknessBlocks() + profile.erraticClastBlocks());
            if (point.getY() < base + 2 || point.getY() > base + profile.subglacialCavityBlocks()) continue;
            for (var direction : net.minecraft.core.Direction.values()) {
                var next = point.relative(direction);
                if (!parents.containsKey(next) && !next.equals(start)) {
                    parents.put(next, point);
                    queue.addLast(next);
                }
            }
        }
        require(exit != null, "natural portal must have a bounded air route to the exterior");
        var nativeChunks = new HashMap<ChunkPos, ProtoChunk>();
        int pathBlocks = 0;
        for (var point = exit; point != null; point = parents.get(point)) {
            require(portalChunk(level, generator, nativeChunks, point).getBlockState(point).isAir(),
                    "native portal route contains a non-air block at " + point);
            pathBlocks++;
        }
        for (int offset = 1; offset <= 4; offset++) {
            var roof = new BlockPos(start.getX(), iceBase + column.subglacialCavityBlocks() + offset, start.getZ());
            var state = portalChunk(level, generator, nativeChunks, roof).getBlockState(roof);
            require(state.is(Blocks.BLUE_ICE) || state.is(Blocks.PACKED_ICE) || state.is(Blocks.ICE),
                    "native portal must retain four solid ice roof blocks");
        }
        var meltwater = new BlockPos(start.getX(), iceBase + 1, start.getZ());
        require(portalChunk(level, generator, nativeChunks, meltwater).getBlockState(meltwater).is(Blocks.WATER),
                "native portal must contain the basal meltwater layer");
        GeoLab.LOGGER.info("GEOLAB_V6_NATIVE_PORTAL_OK seed=51338 x=466 z=-678 air_path_blocks={} roof_blocks=4 basal_water=true private_chunks={} block_assertions={}",
                pathBlocks, nativeChunks.size(), pathBlocks + 5);
        engine.invalidateCaches();
    }

    private static ProtoChunk portalChunk(ServerLevel level, V6ChunkGenerator generator,
                                          Map<ChunkPos, ProtoChunk> chunks, BlockPos point) {
        var chunkPos = new ChunkPos(Math.floorDiv(point.getX(), 16), Math.floorDiv(point.getZ(), 16));
        return chunks.computeIfAbsent(chunkPos, position -> {
            var chunk = new ProtoChunk(position, UpgradeData.EMPTY, level, level.palettedContainerFactory(), null);
            var random = level.getChunkSource().randomState();
            generator.createBiomes(random, Blender.empty(), level.structureManager(), chunk).join();
            generator.fillFromNoise(Blender.empty(), random, level.structureManager(), chunk).join();
            return chunk;
        });
    }

    private static int[] verifyWaterColumns(ProtoChunk chunk, V6ColumnProfile[] columns) {
        int[] counts = new int[SurfaceWaterKind.values().length];
        for (int i = 0; i < columns.length; i++) {
            var column = columns[i];
            counts[column.surfaceWaterKind().ordinal()]++;
            int x = column.worldX();
            int z = column.worldZ();
            if (column.hasSurfaceWater()) {
                int waterY = column.waterSurfaceY();
                require(chunk.getBlockState(new BlockPos(x, waterY, z)).is(Blocks.WATER),
                        "native surface water must be a water block");
                require(chunk.getBlockState(new BlockPos(x, column.solidOrIceTopY(), z)).blocksMotion(),
                        "native surface water must have a solid floor");
                require(chunk.getBlockState(new BlockPos(x, waterY + 1, z)).isAir(),
                        "native surface water must have open air above");
                if (column.hasFlowingWater()) {
                    require(!column.hasStandingWater() && waterY == column.solidOrIceTopY() + 1,
                            "flowing channels must preserve their proved one-metre water depth");
                } else {
                    require(column.hasStandingWater(), "wet column must carry an explicit water kind");
                    if ((i & 15) < 15) verifyStandingWaterPair(column, columns[i + 1]);
                    if (i < 240) verifyStandingWaterPair(column, columns[i + 16]);
                }
            } else {
                require(!column.hasStandingWater() && !column.hasFlowingWater(),
                        "dry surface cannot advertise flowing or standing water");
                require(!chunk.getBlockState(new BlockPos(x, column.solidOrIceTopY() + 1, z)).is(Blocks.WATER),
                        "native dry surface cannot gain a water block");
            }
        }
        return counts;
    }

    private static void verifyStandingWaterPair(V6ColumnProfile first, V6ColumnProfile second) {
        if (second.hasStandingWater()
                && Math.max(first.solidOrIceTopY(), second.solidOrIceTopY())
                        < Math.min(first.waterSurfaceY(), second.waterSurfaceY())) {
            require(first.waterSurfaceY() == second.waterSurfaceY(),
                    "connected native standing water must retain a level surface");
        }
    }

    private static ChunkPos findMixedBasalChunk(V6PipelineEngine engine) {
        for (int z = -SEARCH_CHUNK_RADIUS; z <= SEARCH_CHUNK_RADIUS; z++) {
            for (int x = -SEARCH_CHUNK_RADIUS; x <= SEARCH_CHUNK_RADIUS; x++) {
                int bx = x << 4;
                int bz = z << 4;
                var bus = engine.fieldBusForBlock(bx, bz);
                var strata = bus.lithologyColumnAt(bx, bz);
                var firstRock = strata.rockAt(BASAL_SAMPLE_ELEVATION_M);
                if (firstRock != bus.lithologyColumnAt(bx + 15, bz).rockAt(BASAL_SAMPLE_ELEVATION_M)
                        || firstRock != bus.lithologyColumnAt(bx, bz + 15).rockAt(BASAL_SAMPLE_ELEVATION_M)
                        || firstRock != bus.lithologyColumnAt(bx + 15, bz + 15).rockAt(BASAL_SAMPLE_ELEVATION_M)) {
                    return new ChunkPos(x, z);
                }
            }
        }
        throw new IllegalStateException("No mixed basal test chunk near the V6 probe origin");
    }

    private static void verifyMixedBasalIsolation(ProtoChunk chunk) {
        var lower = chunk.getSection(0);
        var upper = chunk.getSection(1);
        require(lower != upper, "basal sections must be independent objects");
        require(lower.getStates() != upper.getStates(), "basal palettes must be independent");
        require(lower.getBiomes() != upper.getBiomes(), "basal biome containers must be independent");
        require(lower.getStates().bitsPerEntry() > 0, "fixture must contain a mixed basal palette");
        try {
            Field field = PalettedContainer.class.getDeclaredField("data");
            field.setAccessible(true);
            var lowerData = (PalettedContainer.Data<?>) field.get(lower.getStates());
            var upperData = (PalettedContainer.Data<?>) field.get(upper.getStates());
            require(ScientificPackedStorage.isManaged(lowerData.storage())
                    && ScientificPackedStorage.isManaged(upperData.storage()),
                    "mixed basal copies must use the packed copy-on-write storage");
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot inspect native 26.2 basal palettes", failure);
        }
        int bx = chunk.getPos().getMinBlockX();
        int bz = chunk.getPos().getMinBlockZ();
        var lowPos = new BlockPos(bx + 5, chunk.getMinY() + 7, bz + 6);
        var highPos = lowPos.above(16);
        var before = chunk.getBlockState(lowPos);
        require(!before.isAir() && chunk.getBlockState(highPos) == before, "equal repeated basal pattern before mutation");
        require(chunk.setBlockState(lowPos, Blocks.AIR.defaultBlockState(), 0) == before,
                "first packed section mutation returns the original block");
        require(chunk.getBlockState(lowPos).isAir() && chunk.getBlockState(highPos) == before,
                "mixed basal copies must detach on edit");
    }

    private static void verifyHeightmap(V6ChunkGenerator generator, ServerLevel level, ProtoChunk chunk,
                                        V6ColumnProfile column, Heightmap.Types type) {
        int x = column.worldX();
        int z = column.worldZ();
        int expected = generator.getBaseHeight(x, z, type, level, level.getChunkSource().randomState());
        require(chunk.getHeight(type, x & 15, z & 15) + 1 == expected,
                "native heightmap differs from projected column for " + type + " at " + x + "," + z);
    }

    private static void checkBlock(ProtoChunk chunk, int x, int y, int z,
                                   net.minecraft.world.level.block.state.BlockState expected) {
        BlockPos pos = new BlockPos(x, y, z);
        var actual = chunk.getBlockState(pos);
        require(actual == expected, "projected block differs from native chunk at " + pos);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException("V6 native carrier probe: " + message);
    }
}
