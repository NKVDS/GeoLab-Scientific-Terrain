package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.height.ScientificChunkIoAccess;
import com.geolab.worldgen.height.ScientificPlanningAccess;
import com.geolab.worldgen.height.TallTransportNetworkRegistration;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.StaticClimateControl;
import com.geolab.worldgen.v5.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Properties;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Real isolated ServerLevel/Anvil lifecycle, deliberately not a client or Part-1 acceptance test. */
public final class V5S1WorldProbe {
    private static MinecraftServer server;
    private static boolean passed, halted;
    private static boolean snowEditPending;
    private static boolean iceTickPending;
    private static boolean snowTickPending;
    private static BlockPos editedSnow;
    private static BlockPos staticIce;
    private static BlockPos staticSnow;
    private static long reads;
    private static long graniteBedrockColumns, sandstoneBedrockColumns;
    private static String history;
    private static boolean playable;
    private static String generationIdentity;
    private static int checkedChunks;
    private static int sendBudgetChecks;
    private static int gravityChangedColumns;
    private static V5S1DebrisWorldProbe.Result debrisSites;
    private static V5S1SavePressureProbe.Result savePressure;
    private static V5S1ExplorationProbe exploration;
    private V5S1WorldProbe() {}

    public static void onStarted(ServerStartedEvent event) {
        server = event.getServer();
        boolean reopen = Boolean.getBoolean("geolab.v5S1WorldReopen");
        try {
            Path root = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
            if (!root.getParent().getParent().getFileName().toString().equals("run-v5-s1-world-verification")
                    || !server.getWorldData().getLevelName().equals("v5-s1-world"))
                throw new IllegalStateException("V5 world probe refuses a non-isolated world");
            var level = server.overworld();
            if (!(level.getChunkSource().getGenerator() instanceof V5S1ChunkGenerator generator))
                throw new IllegalStateException("V5 QA fixture did not select the real V5 generator");
            playable = generator.isPlayable();
            generationIdentity = generator.generationIdentity();
            history = generator.requireScene().fingerprint();
            debrisSites = V5S1DebrisWorldProbe.run(level, generator, root, reopen);
            verifyGravityOutput(level, generator, reopen);
            sendBudgetChecks = GenerationMechanismProbe.verifyScientificSendBudget(level, server.getLevel(Level.NETHER));
            int identityChecks = V5S1IdentityProbe.run(server, generator);
            GeoLab.LOGGER.info("V5_S1_IDENTITY_OK checks={} actual_primary_level_data=true registry_codec=true", identityChecks);
            if (!(server.getWorldData() instanceof TallWorldIdentityAccess tall)
                    || tall.geolab$readFromSave() != reopen || tall.geolab$tallIdentity().isEmpty()
                    || !(server.getWorldData() instanceof V5S1WorldAccess identity)
                    || identity.geolab$v5Scene().isEmpty()
                    || ((ScientificPlanningAccess) server.getWorldData()).geolab$scientificPlanningLifecycle().isPresent()
                    || !TallTransportNetworkRegistration.isAuthoritativelyScientific(server))
                throw new IllegalStateException("V5 saved identity/transport admission mismatch");
            if (level.getMinY() != -2048 || level.getMaxY() != 6143
                    || playable && level.getWorldBorder().getSize() <= 100_000.0
                    || !playable && level.getWorldBorder().getSize() != 240.0)
                throw new IllegalStateException("V5 actual world envelope/border mismatch");
            var spawn = server.getWorldData().overworldData().getRespawnData().pos();
            if (!spawn.equals(generator.spawnPosition()) || !level.getBlockState(spawn.below()).isSolid()
                    || !level.getBlockState(spawn).isAir() || !level.getBlockState(spawn.above()).isAir())
                throw new IllegalStateException("V5 actual safe spawn mismatch");
            BlockPos marker = new BlockPos(1, generator.column(1, 1).orElseThrow().surfaceY() + 3, 1);
            if (reopen && !level.getBlockState(marker).is(Blocks.DIAMOND_BLOCK))
                throw new IllegalStateException("V5 reopen lost the saved player-style edit");
            var snowCell = generator.requireScene().snow().cells().stream()
                    .filter(c -> c.layers() > 0 && c.x() >= 16 && c.x() < 240 && c.z() >= 16 && c.z() < 240)
                    .findFirst().orElseThrow(() -> new IllegalStateException("V5 scene has no positive native snow sample"));
            int sx = snowCell.x() - 128, sz = snowCell.z() - 128;
            var snowColumn = generator.column(sx, sz).orElseThrow();
            editedSnow = new BlockPos(sx, snowColumn.surfaceY() + 1, sz);
            var snowChunk = level.getChunkAt(editedSnow);
            var snowState = level.getBlockState(editedSnow);
            boolean managed = StaticClimateControl.isManaged(level, editedSnow);
            boolean shouldSnow = level.getBiome(editedSnow).value().shouldSnow(level, editedSnow);
            boolean shouldFreeze = level.getBiome(editedSnow).value().shouldFreeze(level, editedSnow);
            if (!managed || shouldSnow || shouldFreeze)
                throw new IllegalStateException("V5 actual climate mismatch: managed=" + managed
                        + " shouldSnow=" + shouldSnow + " shouldFreeze=" + shouldFreeze
                        + " pos=" + editedSnow + " biome=" + level.getBiome(editedSnow).unwrapKey().map(Object::toString).orElse("direct"));
            if (!reopen && (!snowState.is(Blocks.SNOW)
                    || snowState.getValue(SnowLayerBlock.LAYERS) != snowCell.layers()))
                throw new IllegalStateException("V5 actual snow/climate mismatch: state=" + snowState
                        + " expected_layers=" + snowCell.layers()
                        + " pos=" + editedSnow + " chunk=" + snowChunk.getPos()
                        + " biome=" + level.getBiome(editedSnow).unwrapKey().map(Object::toString).orElse("direct"));
            if (reopen && !snowState.isAir())
                throw new IllegalStateException("V5 static climate restored a player-removed snow layer");
            if (!reopen) {
                var bounds = new V5S1ObservationSearch.Bounds(-120, -120, 119, 119);
                for (String label : V5S1ObservationSearch.LABELS.keySet()) {
                    var witness = label.equals("debris_receiver")
                            ? V5S1DebrisFeatureWitness.compile(generator.requireScene()) : null;
                    var result = V5S1ObservationSearch.find(generator.requireScene(),
                            new com.geolab.worldgen.v3.NearestLandformSearch.Query(4.5, 10.5, 512,
                                    "geolab:" + label, 4096), bounds, () -> false, witness);
                    var target = result.target().orElseThrow();
                    if (!V5S1LiveObservation.matches(level, generator, (int) Math.floor(target.x()),
                            (int) Math.floor(target.z()), "geolab:" + label, witness))
                        throw new IllegalStateException("V5 located candidate does not match native blocks: " + label);
                }
            }
            if (!playable && (V5S1LiveObservation.matches(level, generator, sx, sz, "geolab:snow") == reopen
                    || V5S1LiveObservation.matches(level, generator, 128, 0, "geolab:bare_rock")
                    || V5S1LiveObservation.matches(level, generator, 129, 0, "geolab:snow")))
                throw new IllegalStateException("V5 observation accepted edited snow, border exterior or unsupported column");
            GeoLab.LOGGER.info("V5_S1_OBSERVATION_WORLD_OK reopen={} located_labels={} removed_snow_rejected={} player_commands=false",
                    reopen, reopen ? 0 : V5S1ObservationSearch.LABELS.size(), reopen);
            if (!reopen) {
                var icePos = editedSnow.offset(3, 0, 0);
                level.getChunkAt(icePos);
                if (!level.getBlockState(icePos).isAir()
                        || !StaticClimateControl.isManaged(level, icePos)
                        || level.getBiome(icePos).value().shouldFreeze(level, icePos))
                    throw new IllegalStateException("V5 static-ice fixture is not a managed nonfreezing air cell: " + icePos);
                staticIce = icePos;
            }
            var cursor = new BlockPos.MutableBlockPos();
            int[][] samples = playable
                    ? new int[][]{{0, 0}, {-8, -8}, {7, 0}, {8, 0}, {8, 8}, {9, 0}, {32, 0}, {-32, 17},
                    {Math.floorDiv(sx, 16), Math.floorDiv(sz, 16)}}
                    : new int[][]{{0, 0}, {-8, -8}, {7, 0}, {8, 0}, {8, 8}, {9, 0},
                    {Math.floorDiv(sx, 16), Math.floorDiv(sz, 16)}};
            var sectionStorage = Boolean.getBoolean("geolab.v5S1SectionStorage") ? new V5S1SectionStorageProbe() : null;
            for (int[] sample : samples) {
                var chunk = level.getChunk(sample[0], sample[1]);
                if (sectionStorage != null) sectionStorage.sample(chunk, reopen);
                for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                    int ax = sample[0] * 16 + x, az = sample[1] * 16 + z;
                    var column = generator.column(ax, az).orElse(null);
                    for (int y = -2048; y <= 6143; y++) {
                        cursor.set(ax, y, az);
                        var expected = reopen && cursor.equals(marker) ? Blocks.DIAMOND_BLOCK.defaultBlockState()
                                : reopen && cursor.equals(editedSnow) ? Blocks.AIR.defaultBlockState()
                                : generator.expectedState(ax, y, az);
                        if (!chunk.getBlockState(cursor).equals(expected))
                            throw new IllegalStateException("V5 actual block mismatch at " + cursor);
                        if (expected.is(Blocks.SNOW) && chunk.getBlockState(cursor).getValue(SnowLayerBlock.LAYERS) != column.snowLayers())
                            throw new IllegalStateException("V5 actual snow layers mismatch at " + cursor);
                        reads++;
                    }
                    if (column != null && !playable) {
                        var bedrock = chunk.getBlockState(cursor.set(ax, column.bedrockTopY(), az));
                        if (bedrock.is(Blocks.GRANITE)) graniteBedrockColumns++;
                        if (bedrock.is(Blocks.SANDSTONE)) sandstoneBedrockColumns++;
                    }
                    int expectedTop = column == null ? -2048 : column.highestOccupiedY() + 1;
                    if (reopen && ax == marker.getX() && az == marker.getZ()) expectedTop = marker.getY() + 1;
                    if (reopen && ax == editedSnow.getX() && az == editedSnow.getZ()) expectedTop = column.surfaceY() + 1;
                    if (chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) + 1 != expectedTop)
                        throw new IllegalStateException("V5 actual heightmap mismatch at " + ax + "," + az);
                }
            }
            if (sectionStorage != null) sectionStorage.finish(root, reopen);
            if (level.getBrightness(LightLayer.SKY, spawn.above()) != 15
                    || level.getBrightness(LightLayer.SKY, spawn.below(4)) != 0)
                throw new IllegalStateException("V5 actual sky light sample mismatch");
            if (!reopen) {
                level.setBlock(staticIce, Blocks.ICE.defaultBlockState(), 3);
                iceTickPending = true;
                var snowCellForTick = generator.requireScene().snow().cells().stream()
                        .filter(c -> c.layers() > 0 && c.x() >= 16 && c.x() < 240 && c.z() >= 16 && c.z() < 240
                                && (c.x() != snowCell.x() || c.z() != snowCell.z()))
                        .findFirst().orElseThrow(() -> new IllegalStateException("V5 scene has no second native snow sample"));
                var tickColumn = generator.column(snowCellForTick.x() - 128, snowCellForTick.z() - 128).orElseThrow();
                staticSnow = new BlockPos(snowCellForTick.x() - 128, tickColumn.surfaceY() + 1,
                        snowCellForTick.z() - 128);
                level.getChunkAt(staticSnow);
                if (!level.getBlockState(staticSnow).is(Blocks.SNOW))
                    throw new IllegalStateException("V5 random-tick snow fixture is not native snow: " + staticSnow);
                snowTickPending = true;
                level.setBlock(marker, Blocks.DIAMOND_BLOCK.defaultBlockState(), 3);
                level.setBlock(editedSnow, Blocks.AIR.defaultBlockState(), 3);
                if (V5S1LiveObservation.matches(level, generator, sx, sz, "geolab:snow"))
                    throw new IllegalStateException("V5 observation accepted freshly removed snow");
                snowEditPending = true;
            }
            else {
                var fresh = new Properties();
                try (var in = Files.newInputStream(root.resolve("fresh.properties"))) { fresh.load(in); }
                if (!fresh.getProperty("next_chunk_before_noise", "false").equals("true")
                        || !fresh.getProperty("history", "").equals(history)
                        || !fresh.getProperty("generation_identity", "").equals(generationIdentity)
                        || !fresh.getProperty("next_chunk", "").equals(playable ? "64,-48" : "-8,7")
                        || !fresh.getProperty("product_sha256", "").equals(System.getProperty("geolab.materialsSectionProductSha256")))
                    throw new IllegalStateException("V5 reopen lacks same-package pre-generation evidence");
                var nextPos = playable ? new ChunkPos(64, -48) : new ChunkPos(-8, 7);
                var nextChunk = level.getChunk(nextPos.getMinBlockX() >> 4, nextPos.getMinBlockZ() >> 4);
                for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                    int ax = nextPos.getMinBlockX() + x, az = nextPos.getMinBlockZ() + z;
                    for (int y = -2048; y <= 6143; y++) {
                        cursor.set(ax, y, az);
                        if (!nextChunk.getBlockState(cursor).equals(generator.expectedState(ax, y, az)))
                            throw new IllegalStateException("V5 post-reopen new chunk mismatch at " + cursor);
                        reads++;
                    }
                    if (nextChunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) + 1
                            != generator.column(ax, az).orElseThrow().highestOccupiedY() + 1)
                        throw new IllegalStateException("V5 post-reopen new chunk heightmap mismatch");
                }
            }
            if (playable) savePressure = V5S1SavePressureProbe.run(level, generator, reopen);
            if (Boolean.getBoolean("geolab.v5S1Exploration")) {
                if (!playable) throw new IllegalStateException("Exploration probe requires the playable fixture");
                exploration = new V5S1ExplorationProbe(reopen, Boolean.getBoolean("geolab.v5S1Streaming"));
            }
            checkedChunks = samples.length + (reopen ? 1 : 0);
            if (!playable && (graniteBedrockColumns == 0 || sandstoneBedrockColumns == 0))
                throw new IllegalStateException("V5 actual world did not expose both inherited lithologies");
            GeoLab.LOGGER.info("V5_S1_WORLD_OK reopen={} actual_world=true client=false playable={} chunks={} block_reads={} history={} snow_cells={} granite_bedrock_columns={} sandstone_bedrock_columns={} fixture=qa_preset_override",
                    reopen, playable, checkedChunks, reads, generator.requireScene().fingerprint(),
                    generator.requireScene().snow().cells().stream().filter(c -> c.layers() > 0).count(),
                    graniteBedrockColumns, sandstoneBedrockColumns);
            passed = true;
        } catch (Throwable failure) {
            GeoLab.LOGGER.error("V5_S1_WORLD_FAILED", failure);
        }
    }

    private static void verifyGravityOutput(net.minecraft.server.level.ServerLevel level,
                                             V5S1ChunkGenerator generator, boolean reopen) {
        var scene = generator.requireScene();
        V5S1Checks.requireC1(scene);
        var before = new java.util.HashMap<String, com.geolab.worldgen.natural.SparseLandscapeEvolution.NodeState>();
        scene.history().history().getLast().before().forEach(n -> before.put(n.id(), n));
        var cursor = new BlockPos.MutableBlockPos();
        for (var n : scene.history().nodes()) {
            var prior = before.get(n.id());
            if (Math.floor(n.surfaceYMetres()) == Math.floor(prior.surfaceYMetres())) continue;
            if (n.xMetres() != Math.rint(n.xMetres()) || n.zMetres() != Math.rint(n.zMetres())) continue;
            int x = (int) n.xMetres() - (int) ((scene.request().width() - 1) * scene.request().cellSizeMetres()) / 2;
            int z = (int) n.zMetres() - (int) ((scene.request().depth() - 1) * scene.request().cellSizeMetres()) / 2;
            int low = (int) Math.floor(Math.min(n.surfaceYMetres(), prior.surfaceYMetres()));
            int high = (int) Math.floor(Math.max(n.surfaceYMetres(), prior.surfaceYMetres())) + 2;
            var chunk = level.getChunk(Math.floorDiv(x, 16), Math.floorDiv(z, 16));
            for (int y = low; y <= high; y++) {
                cursor.set(x, y, z);
                if (!chunk.getBlockState(cursor).equals(generator.expectedState(x, y, z)))
                    throw new IllegalStateException("Gravity-changed native column mismatch: " + cursor);
            }
            gravityChangedColumns++;
        }
        if (gravityChangedColumns == 0) throw new IllegalStateException("No voxel-visible gravity output in QA scene");
        GeoLab.LOGGER.info("V5_S1_TALUS_WORLD_OK reopen={} changed_columns={} actual_world=true client=false calibrated=false",
                reopen, gravityChangedColumns);
    }

    public static void onTick(ServerTickEvent.Post event) {
        if (server == null || halted) return;
        if (iceTickPending) {
            try {
                var level = server.overworld();
                var iceRandomTick = IceBlock.class.getDeclaredMethod("randomTick",
                        net.minecraft.world.level.block.state.BlockState.class, net.minecraft.server.level.ServerLevel.class,
                        BlockPos.class, net.minecraft.util.RandomSource.class);
                iceRandomTick.setAccessible(true);
                iceRandomTick.invoke(Blocks.ICE, Blocks.ICE.defaultBlockState(), level, staticIce,
                        net.minecraft.util.RandomSource.create(79));
                if (!level.getBlockState(staticIce).is(Blocks.ICE))
                    throw new IllegalStateException("V5 managed randomTick melted static ice");
                level.setBlock(staticIce, Blocks.AIR.defaultBlockState(), 3);
                iceTickPending = false;
                if (snowTickPending) {
                    var snowRandomTick = SnowLayerBlock.class.getDeclaredMethod("randomTick",
                            net.minecraft.world.level.block.state.BlockState.class, net.minecraft.server.level.ServerLevel.class,
                            BlockPos.class, net.minecraft.util.RandomSource.class);
                    snowRandomTick.setAccessible(true);
                    snowRandomTick.invoke(Blocks.SNOW, level.getBlockState(staticSnow), level, staticSnow,
                            net.minecraft.util.RandomSource.create(73));
                    if (!level.getBlockState(staticSnow).is(Blocks.SNOW))
                        throw new IllegalStateException("V5 managed randomTick removed the static snow layer");
                    snowTickPending = false;
                }
            } catch (Throwable failure) {
                GeoLab.LOGGER.error("V5_S1_WORLD_FAILED reason=static_ice_random_tick", failure);
                passed = false;
                iceTickPending = false;
            }
        }
        if (snowEditPending) {
            snowEditPending = false;
            if (!server.overworld().getBlockState(editedSnow).isAir()) {
                GeoLab.LOGGER.error("V5_S1_WORLD_FAILED reason=static_climate_replaced_player_snow_edit");
                passed = false;
            }
        }
        if (passed && exploration != null) {
            try {
                if (!exploration.tick(server.overworld())) return;
            } catch (Throwable failure) {
                GeoLab.LOGGER.error("V5_S1_WORLD_FAILED reason=exploration", failure);
                passed = false;
            }
        }
        halted = true;
        server.halt(false);
    }

    public static void onStopped(ServerStoppedEvent event) {
        if (!passed || !halted || server != event.getServer()) return;
        try {
            Path root = Path.of(System.getProperty("user.dir"));
            Path world = root.resolve("v5-s1-world");
            var data = NbtIo.readCompressed(world.resolve("level.dat"), NbtAccounter.create(16 * 1024 * 1024))
                    .getCompound("Data").orElseThrow();
            if (!V5S1WorldNbt.read(data).orElseThrow().fingerprint().equals(history))
                throw new IllegalStateException("V5 saved level.dat lost the authoritative history");
            if (!V5S1WorldNbt.readGenerationIdentity(data).orElseThrow().equals(generationIdentity))
                throw new IllegalStateException("V5 saved level.dat lost generation mode/version");
            var saved = savedChunk(world, new ChunkPos(0, 0));
            if (saved == null || saved.getInt("xPos").orElseThrow() != 0 || saved.getInt("zPos").orElseThrow() != 0
                    || saved.getInt("yPos").orElseThrow() != -128
                    || saved.read("Status", ChunkStatus.CODEC).orElseThrow() != ChunkStatus.FULL)
                throw new IllegalStateException("V5 real Anvil spawn chunk is missing or incomplete");
            boolean reopen = Boolean.getBoolean("geolab.v5S1WorldReopen");
            var next = savedChunk(world, playable ? new ChunkPos(64, -48) : new ChunkPos(-8, 7));
            var nextStatus = next == null ? ChunkStatus.EMPTY : next.read("Status", ChunkStatus.CODEC).orElseThrow();
            if (reopen ? nextStatus != ChunkStatus.FULL : nextStatus.isOrAfter(ChunkStatus.NOISE))
                throw new IllegalStateException("V5 new-chunk proof failed: reopen=" + reopen + " status=" + nextStatus);
            var io = (ScientificChunkIoAccess) server.overworld().getChunkSource().chunkMap;
            if (io.geolab$peakChunkWrites() > ScientificChunkIoAccess.MAX_ACTIVE_WRITES
                    || io.geolab$activeChunkWrites() != 0)
                throw new IllegalStateException("V5 stop/unload exceeded the snapshot bound or left writes active");
            Files.writeString(root.resolve(reopen ? "reopen.properties" : "fresh.properties"),
                    "actual_world=true\nclient=false\nreopen=" + reopen + "\nblock_reads=" + reads
                    + "\nplayable=" + playable + "\ngeneration_identity=" + generationIdentity
                    + "\nchunks=" + checkedChunks + "\nnext_chunk=" + (playable ? "64,-48" : "-8,7")
                    + "\nhistory=" + history + "\nnext_chunk_before_noise=" + !reopen
                    + "\nnext_chunk_status=" + nextStatus
                    + "\nsend_budget_checks=" + sendBudgetChecks
                    + "\ngravity_changed_columns=" + gravityChangedColumns
                    + "\ndebris_witness=" + debrisSites.fingerprint()
                    + "\ndebris_sites_sha256=" + debrisSites.sitesSha256()
                    + "\ndebris_native_sites=" + debrisSites.sites()
                    + "\ndebris_outside_border=" + debrisSites.outsideBorder()
                    + "\ndebris_projection_omissions=" + debrisSites.projectionOmissions()
                    + "\ndebris_altered_surface_rejections=" + debrisSites.alteredSurfaceRejections()
                    + "\nsave_peak_snapshots_after_stop=" + io.geolab$peakChunkWrites()
                    + "\nsave_active_after_stop=" + io.geolab$activeChunkWrites()
                    + "\nsave_pressure=" + (savePressure != null)
                    + (savePressure == null ? "" : "\nsave_pressure_dirty_chunks=" + savePressure.dirtyChunks()
                            + "\nsave_pressure_peak_snapshots=" + savePressure.peakSnapshots()
                            + "\nsave_pressure_waits=" + savePressure.waits()
                            + "\nsave_pressure_partial_resumes=" + savePressure.partialResumes()
                            + "\nsave_pressure_active_after_flush=" + savePressure.activeAfterFlush()
                            + "\nsave_pressure_edits_verified=" + savePressure.editsVerified())
                    + (exploration == null ? "\nexploration=false" : exploration.receipt(root))
                    + "\nproduct_sha256=" + System.getProperty("geolab.materialsSectionProductSha256") + "\n",
                    StandardOpenOption.CREATE_NEW);
            GeoLab.LOGGER.info("V5_S1_WORLD_SAVED reopen={} product_sha256={}", reopen,
                    System.getProperty("geolab.materialsSectionProductSha256"));
        } catch (Exception failure) {
            GeoLab.LOGGER.error("V5_S1_WORLD_FAILED reason=save_receipt", failure);
        }
    }

    static CompoundTag savedChunk(Path world, ChunkPos pos) throws Exception {
        Path directory = DimensionType.getStorageFolder(Level.OVERWORLD, world).resolve("region");
        Path path = directory.resolve("r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca");
        if (!Files.isRegularFile(path)) return null;
        try (var region = new RegionFile(new RegionStorageInfo("v5-s1-world", Level.OVERWORLD, "chunk"), path, directory, true)) {
            try (var input = region.getChunkDataInputStream(pos)) {
                return input == null ? null : NbtIo.read(input, NbtAccounter.create(16 * 1024 * 1024));
            }
        }
    }
}
