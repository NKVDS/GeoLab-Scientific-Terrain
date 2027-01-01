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
import java.util.HashMap;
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
                1378, 1122, SurfaceWaterKind.FLOWING, null, waterKinds);
        verifyWaterFixture(level, generator, 73L, "Do", 46.5, "Im-A", "f", "ELEVATED_ALPINE_PLATEAU",
                -1200, -1881, SurfaceWaterKind.STANDING, null, waterKinds);
        verifyWaterFixture(level, generator, 73L, "Dc", 42.5, "Im-B", "w", "DEEPLY_INCISED_RANGE",
                -195, 82, SurfaceWaterKind.STANDING, AlpineCirqueBasin.State.TARN, waterKinds);
        verifyWaterFixture(level, generator, 73L, "Dc", 42.5, "Im-B", "w", "DEEPLY_INCISED_RANGE",
                -840, -720, SurfaceWaterKind.NONE, AlpineCirqueBasin.State.PERMEABLE, waterKinds);
        long oceanic=-3788939384591287680L;
        verifyWaterFixture(level,generator,oceanic,"Do",45,"Im-A","f","DEEPLY_INCISED_RANGE",
                2116,3893,SurfaceWaterKind.STANDING,null,waterKinds);
        verifyWaterFixture(level,generator,oceanic,"Do",45,"Im-A","f","DEEPLY_INCISED_RANGE",
                -91,48,SurfaceWaterKind.FLOWING,null,waterKinds);
        verifyWaterFixture(level,generator,oceanic,"Do",45,"Im-A","f","DEEPLY_INCISED_RANGE",
                -726,-588,SurfaceWaterKind.FLOWING,null,waterKinds);
        verifyWaterFixture(level,generator,oceanic,"Do",45,"Im-A","f","DEEPLY_INCISED_RANGE",
                316,-884,SurfaceWaterKind.NONE,null,waterKinds);
        verifyWaterFixture(level,generator,73,"Dc",43,"Im-C","w","DEEPLY_INCISED_RANGE",
                -592,809,SurfaceWaterKind.STANDING,null,waterKinds);
        verifyWaterFixture(level,generator,oceanic,"Do",45,"Im-A","f","DEEPLY_INCISED_RANGE",
                -348,302,SurfaceWaterKind.NONE,null,waterKinds);
        verifyWaterFixture(level,generator,oceanic,"Do",45,"Im-A","f","DEEPLY_INCISED_RANGE",
                668,-805,SurfaceWaterKind.NONE,null,waterKinds);
        long monsoon=4293595612900914243L;
        verifyWaterFixture(level,generator,monsoon,"C",28,"Im-A","w","ELEVATED_ALPINE_PLATEAU",
                335,-814,SurfaceWaterKind.NONE,null,waterKinds);
        verifyWaterFixture(level,generator,monsoon,"C",28,"Im-A","w","ELEVATED_ALPINE_PLATEAU",
                -40,-1869,SurfaceWaterKind.FLOWING,null,waterKinds);
        verifyWaterFixture(level,generator,monsoon,"C",28,"Im-A","w","ELEVATED_ALPINE_PLATEAU",
                69,-670,SurfaceWaterKind.FLOWING,null,waterKinds);
        verifyPortalFixture(level, generator);
        require(waterKinds[SurfaceWaterKind.NONE.ordinal()] > 0
                        && waterKinds[SurfaceWaterKind.FLOWING.ordinal()] > 0
                        && waterKinds[SurfaceWaterKind.STANDING.ordinal()] > 0,
                "native fixtures must cover dry, flowing and standing surface water");
        GeoLab.LOGGER.info("GEOLAB_V6_NATIVE_CARRIER_OK chunk={} block_assertions={} fixed_biome_sections={} mixed_basal_cow=true",
                chunkPos, checkedBlocks, chunk.getSectionsCount());
        GeoLab.LOGGER.info("GEOLAB_V6_NATIVE_WATER_OK dry_columns={} flowing_columns={} standing_columns={} private_fixture_chunks=14",
                waterKinds[SurfaceWaterKind.NONE.ordinal()], waterKinds[SurfaceWaterKind.FLOWING.ordinal()],
                waterKinds[SurfaceWaterKind.STANDING.ordinal()]);
    }

    private static void verifyWaterFixture(ServerLevel level, V6ChunkGenerator host, long seed,
                                           String thermal, double latitude, String moisture, String season,
                                           String skeleton, int x, int z, SurfaceWaterKind expectedKind,
                                           AlpineCirqueBasin.State expectedBasin, int[] counts) {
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
        if (witness.groundCover()!=V6ColumnProfile.Cover.NONE) {
            int y=witness.solidOrIceTopY();
            checkBlock(chunk,x,y,z,witness.materialAt(y,engine.fieldBusForBlock(x,z),V6BlockPalette.INSTANCE));
        }
        if (seed==-3788939384591287680L && x==-348 && z==302)
            require(chunk.getBlockState(new BlockPos(x,witness.solidOrIceTopY(),z)).is(Blocks.GRASS_BLOCK),
                    "Stable oceanic meadow did not project");
        if (x==335 && z==-814 || x==316 && z==-884) {
            require(witness.situationId().endsWith("/knife_edged_arete")
                    && witness.groundCover()==V6ColumnProfile.Cover.NONE, "Soil on a sharp crest");
            require(!chunk.getBlockState(new BlockPos(x,witness.solidOrIceTopY(),z)).is(Blocks.GRASS_BLOCK),
                    "Native grass block on an exposed crest");
        }
        if (x==668 && z==-805) {
            int y=witness.groundwaterY();
            require(y!=V6ColumnProfile.NO_WATER && witness.situationId().endsWith("/underflow"),
                    "Missing surveyed subsurface return path");
            var water=new BlockPos(x,y,z);
            require(chunk.getBlockState(water).is(Blocks.WATER)
                    && chunk.getBlockState(water.above()).blocksMotion()
                    && chunk.getBlockState(water.below()).blocksMotion(),"Unconfined fracture water");
        }
        if (x==-40 && z==-1869)
            require(witness.situationId().endsWith("/step_pool")
                    && witness.waterSurfaceY()-witness.solidOrIceTopY()==2,"Missing scour pool");
        if (x==-726 && z==-588) require(witness.situationId().endsWith("/spring"),"Missing spring lip");
        if (x==-592 && z==809) require(witness.situationId().endsWith("/moraine_lake"),"Missing till dam");
        if (expectedBasin != null) {
            var report = GlaciatedAlpineModule.basinAt(engine.situationDomainForBlock(x, z), x, z).orElseThrow().report();
            require(report.state() == expectedBasin, "unexpected cirque state at " + x + "," + z);
            if (expectedKind == SurfaceWaterKind.STANDING) {
                require(report.wet() && witness.waterSurfaceY() == report.waterY()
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
        // These archived coordinates assert exact 6.16 block states, including the ice portal.
        generator.restoreWorldIdentity(draft.resolveIdentity(seed,host.pipelineEngine().orElseThrow().registry(),
                V6WorldIdentity.HYDROGRAPHY_VERSION));
        return generator;
    }

    private static void verifyPortalFixture(ServerLevel level, V6ChunkGenerator host) {
        var generator = fixtureGenerator(host, 73L, "Do", 46.5, "Im-A", "f", "ELEVATED_ALPINE_PLATEAU");
        var engine = generator.pipelineEngine().orElseThrow();
        var column = engine.projectColumn(-3559, 3359);
        int iceBase = column.mineralGroundTopY();
        require(column.subglacialCavityBlocks() >= 2
                        && column.iceThicknessBlocks() - column.subglacialCavityBlocks() >= 4,
                "natural portal fixture must retain its four-metre ice roof");
        var trace = V6IcePortal.trace(engine, column.worldX(), column.worldZ());
        require(trace.state() == V6IcePortal.State.OPEN, "natural portal needs an air route to the exterior");
        var start = new BlockPos(column.worldX(), iceBase + 2, column.worldZ());
        var nativeChunks = new HashMap<ChunkPos, ProtoChunk>();
        int pathBlocks = trace.route().size();
        for (var cell : trace.route()) {
            var point = new BlockPos(cell.x(), cell.y(), cell.z());
            require(portalChunk(level, generator, nativeChunks, point).getBlockState(point).isAir(),
                    "native portal route contains a non-air block at " + point);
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
        GeoLab.LOGGER.info("GEOLAB_V6_NATIVE_PORTAL_OK seed=73 x={} z={} air_path_blocks={} roof_blocks=4 basal_water=true private_chunks={} block_assertions={}",
                column.worldX(), column.worldZ(), pathBlocks, nativeChunks.size(), pathBlocks + 5);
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
                require(chunk.getBlockState(new BlockPos(x, waterY, z)).is(
                                column.surfaceWaterKind()==SurfaceWaterKind.ICE_COVERED ? Blocks.ICE : Blocks.WATER),
                        "wrong native surface phase");
                require(chunk.getBlockState(new BlockPos(x, column.solidOrIceTopY(), z)).blocksMotion(),
                        "native surface water must have a solid floor");
                require(chunk.getBlockState(new BlockPos(x, waterY + 1, z)).isAir(),
                        "native surface water must have open air above");
                if (column.hasFlowingWater()) {
                    require(!column.hasStandingWater() && waterY>column.solidOrIceTopY(), "Dry flowing water column");
                    for (int y=column.solidOrIceTopY()+1;y<=waterY;y++) {
                        var state=chunk.getBlockState(new BlockPos(x,y,z));
                        require(state.is(Blocks.WATER), "Gap inside a flowing water column");
                        int expected=y==waterY && column.flowLevel()>0 ? column.flowLevel()
                                : y>column.solidOrIceTopY()+1 && !column.situationId().endsWith("/step_pool") ? 8 : 0;
                        require(state.getValue(net.minecraft.world.level.block.LiquidBlock.LEVEL)==expected,
                                "Wrong native channel fluid level");
                    }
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
