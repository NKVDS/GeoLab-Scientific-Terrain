package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.height.ScientificChunkIoAccess;
import com.geolab.worldgen.height.ScientificPlanningAccess;
import com.geolab.worldgen.height.TallTransportNetworkRegistration;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.StaticClimateControl;
import com.geolab.worldgen.v3.NearestLandformSearch;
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
    private static boolean finiteBedrock;
    private static String generationIdentity;
    private static int checkedChunks;
    private static int sendBudgetChecks;
    private static int gravityChangedColumns;
    private static V5S1DebrisWorldProbe.Result debrisSites;
    private static V5S1FailureWorldProbe.Result failureSites;
    private static V5S1ReworkingWorldProbe.Result reworkingSites;
    private static V5S1RockSillWorldProbe.Result rockSillSites;
    private static V5S1OpenHollowWorldProbe.Result openHollowSites;
    private static V5S1HangingValleyWorldProbe.Result hangingValleySite;
    private static V5S1ValleyFillWorldProbe.Result valleyFillSite;
    private static V5S1FiniteSourceFillWorldProbe.Result finiteSourceFillSite;
    private static V5S1ShelteredSnowWorldProbe.Result shelteredSnowSite;
    private static V5S1HeterogeneousSnowWorldProbe.Result heterogeneousSnowSite;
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
            finiteBedrock = generator.isFiniteBedrockLayer();
            generationIdentity = generator.generationIdentity();
            history = generator.requireScene().fingerprint();
            debrisSites = V5S1DebrisWorldProbe.run(level, generator, root, reopen);
            failureSites = V5S1FailureWorldProbe.run(level, generator, root, reopen);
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
                    .filter(c -> {
                        int candidateX = c.x(), candidateZ = c.z();
                        return generator.requireScene().history().history().getLast().before().stream()
                                .noneMatch(node -> (node.xMetres() == candidateX && node.zMetres() == candidateZ)
                                        || (node.xMetres() == candidateX + 3 && node.zMetres() == candidateZ));
                    })
                    .findFirst().orElseThrow(() -> new IllegalStateException("V5 scene has no positive native snow sample"));
            int sx = snowCell.x() - 128, sz = snowCell.z() - 128;
            var snowColumn = generator.column(sx, sz).orElseThrow();
            editedSnow = new BlockPos(sx, snowColumn.surfaceY() + 1, sz);
            var snowCellForTick = generator.requireScene().snow().cells().stream()
                    .filter(c -> c.layers() > 0 && c.x() >= 16 && c.x() < 240 && c.z() >= 16 && c.z() < 240
                            && (c.x() != snowCell.x() || c.z() != snowCell.z()))
                    .findFirst().orElseThrow(() -> new IllegalStateException("V5 scene has no second native snow sample"));
            int tickX = snowCellForTick.x() - 128, tickZ = snowCellForTick.z() - 128;
            var witnessExclusions = new java.util.HashSet<>(java.util.List.of(new BlockPos(sx, 0, sz),
                    new BlockPos(tickX, 0, tickZ), new BlockPos(1, 0, 1)));
            reworkingSites = finiteBedrock ? V5S1ReworkingWorldProbe.empty("finite-bedrock-control-not-applicable")
                    : V5S1ReworkingWorldProbe.run(level, generator, root, reopen, marker, editedSnow);
            rockSillSites = finiteBedrock ? V5S1RockSillWorldProbe.empty("finite-bedrock-control-not-applicable")
                    : V5S1RockSillWorldProbe.run(level, generator, root, reopen, marker, editedSnow);
            openHollowSites = finiteBedrock ? V5S1OpenHollowWorldProbe.empty("finite-bedrock-control-not-applicable")
                    : V5S1OpenHollowWorldProbe.run(level, generator, root, reopen, marker, editedSnow);
            if (V5S1SceneGenerator.HANGING_VALLEY_MODEL_VERSION.equals(generator.modelVersion()))
                hangingValleySite = V5S1HangingValleyWorldProbe.run(level, generator, root, reopen);
            if (V5S1SceneGenerator.VALLEY_FILL_MODEL_VERSION.equals(generator.modelVersion()))
                valleyFillSite = V5S1ValleyFillWorldProbe.run(level, generator, root, reopen);
            if (V5S1SceneGenerator.EXPERIMENTAL_FINITE_SOURCE_FILL_MODEL_VERSION.equals(generator.modelVersion()))
                finiteSourceFillSite = V5S1FiniteSourceFillWorldProbe.run(level, generator, root, reopen);
            if (V5S1SceneGenerator.SHELTERED_SNOW_MODEL_VERSION.equals(generator.modelVersion()))
                shelteredSnowSite = V5S1ShelteredSnowWorldProbe.run(level, generator, root, reopen, witnessExclusions);
            if (V5S1SceneGenerator.HETEROGENEOUS_SNOW_MODEL_VERSION.equals(generator.modelVersion())) {
                heterogeneousSnowSite = V5S1HeterogeneousSnowWorldProbe.run(level, generator, root, reopen, witnessExclusions);
                reads += heterogeneousSnowSite.blockReads();
            }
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
            int locatedLabels = 0, absentLabels = 0;
            if (!reopen) {
                var bounds = new V5S1ObservationSearch.Bounds(-120, -120, 119, 119);
                for (String label : V5S1ObservationSearch.LABELS.keySet()) {
                    var witness = V5S1ObservationSearch.isDebrisLabel("geolab:" + label)
                            ? V5S1DebrisFeatureWitness.compile(generator.requireScene()) : null;
                    var query = new NearestLandformSearch.Query(4.5, 10.5, 512, "geolab:" + label, 4096);
                    boolean emptyDebrisSubset = witness != null && witness.projectionSites().stream().noneMatch(site -> {
                        if (!bounds.contains(site.worldX(), site.worldZ())) return false;
                        long change = site.profile().integerSurfaceChange();
                        boolean matches = switch (label) {
                            case "debris_uplift" -> change > 0;
                            case "debris_control" -> change == 0;
                            case "debris_receiver" -> true;
                            default -> throw new IllegalStateException("Unexpected debris label: " + label);
                        };
                        double dx = site.worldX() + .5 - query.x(), dz = site.worldZ() + .5 - query.z();
                        return matches && dx * dx + dz * dz <= query.radius() * query.radius();
                    });
                    var result = V5S1ObservationSearch.find(generator.requireScene(), query,
                            bounds, () -> false, witness);
                    if (emptyDebrisSubset) {
                        if (result.status() != NearestLandformSearch.Status.NOT_FOUND_IN_RADIUS || result.target().isPresent())
                            throw new IllegalStateException("V5 empty debris subset must return no target: " + label
                                    + " status=" + result.status());
                        absentLabels++;
                        GeoLab.LOGGER.info("V5_S1_OBSERVATION_WORLD_ABSENT label={} empty_bounded_radius_subset=true", label);
                        continue;
                    }
                    if (result.status() != NearestLandformSearch.Status.FOUND || result.target().isEmpty())
                        throw new IllegalStateException("V5 required observation target is absent: " + label
                                + " status=" + result.status());
                    var target = result.target().orElseThrow();
                    if (!V5S1LiveObservation.matches(level, generator, (int) Math.floor(target.x()),
                            (int) Math.floor(target.z()), "geolab:" + label, witness))
                        throw new IllegalStateException("V5 located candidate does not match native blocks: " + label);
                    locatedLabels++;
                }
            }
            if (!playable && (V5S1LiveObservation.matches(level, generator, sx, sz, "geolab:snow") == reopen
                    || V5S1LiveObservation.matches(level, generator, 128, 0, "geolab:bare_rock")
                    || V5S1LiveObservation.matches(level, generator, 129, 0, "geolab:snow")))
                throw new IllegalStateException("V5 observation accepted edited snow, border exterior or unsupported column");
            GeoLab.LOGGER.info("V5_S1_OBSERVATION_WORLD_OK reopen={} located_labels={} absent_labels={} removed_snow_rejected={} player_commands=false",
                    reopen, locatedLabels, absentLabels, reopen);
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
        String failureEpoch = scene.history().transfers().stream()
                .filter(t -> t.kind() == com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind.BEDROCK_SLOPE_FAILURE)
                .map(com.geolab.worldgen.natural.SparseLandscapeEvolution.Transfer::epochId).findFirst()
                .orElseThrow(() -> new IllegalStateException("No executed bedrock failure epoch in QA scene"));
        scene.history().history().stream().filter(epoch -> epoch.epochId().equals(failureEpoch)).findFirst().orElseThrow()
                .before().forEach(n -> before.put(n.id(), n));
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
                    throw new IllegalStateException("Failure-interval native column mismatch: " + cursor);
            }
            gravityChangedColumns++;
        }
        if (gravityChangedColumns == 0) throw new IllegalStateException("No voxel-visible output since the first failure epoch in QA scene");
        GeoLab.LOGGER.info("V5_S1_FAILURE_INTERVAL_WORLD_OK reopen={} changed_columns={} includes_post_failure_reworking=true actual_world=true client=false calibrated=false",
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
                    + "\nfailure_sites_sha256=" + failureSites.sitesSha256()
                    + "\nfailure_native_sources=" + failureSites.sources()
                    + "\nfailure_native_receivers=" + failureSites.receivers()
                    + "\nfailure_projection_omissions=" + failureSites.omissions()
                    + "\nfailure_altered_source_rejections=" + failureSites.alteredSourceRejections()
                    + "\nfailure_altered_receiver_rejections=" + failureSites.alteredReceiverRejections()
                    + "\nfailure_released_solid_m3=" + failureSites.released()
                    + "\nfailure_retained_origin_solid_m3=" + failureSites.retained()
                    + "\nfailure_exported_origin_solid_m3=" + failureSites.exported()
                    + "\nfailure_mobile_origin_solid_m3=" + failureSites.mobile()
                    + "\nfailure_origin_remainder_solid_m3=" + failureSites.remainder()
                    + "\nfailure_maximum_sediment_residual_m3=" + failureSites.maximumSedimentResidual()
                    + "\nfailure_maximum_origin_residual_m3=" + failureSites.maximumOriginResidual()
                    + "\nfailure_actual_release_origins=" + failureSites.releaseOrigins()
                    + "\nfailure_native_receiver_origins=" + failureSites.receiverOrigins()
                    + "\nfailure_origin_receiver_pairs=" + failureSites.originReceiverPairs()
                    + "\nfailure_strong_control_fingerprint=" + failureSites.strongControlFingerprint()
                    + "\nfailure_strong_control_releases=0"
                    + "\nfailure_exact_prefailure_prefix=true"
                    + "\nfailure_no_failure_equal_strong_final=true"
                    + "\nfailure_source_tp=" + failureSites.sourceTp()
                    + "\nfailure_receiver_tp=" + failureSites.receiverTp()
                    + "\nfailure_tracer_assumption=well_mixed_passive_per_source"
                    + "\nfailure_voxel_exclusive=false"
                    + "\nreworking_native_sites=" + reworkingSites.nativeSites()
                    + "\nreworking_altered_rejections=" + reworkingSites.alteredRejections()
                    + "\nreworking_lower_columns=" + reworkingSites.lowerColumns()
                    + "\nreworking_raised_columns=" + reworkingSites.raisedColumns()
                    + "\nreworking_rock_lower_columns=" + reworkingSites.rockLowerColumns()
                    + "\nreworking_sites_sha256=" + reworkingSites.sitesSha256()
                    + "\nreworking_source_tp=" + reworkingSites.sourceTp()
                    + "\nreworking_receiver_tp=" + reworkingSites.receiverTp()
                    + "\nreworking_exact_failure_prefix=true"
                    + "\nreworking_stream_disabled_control=true"
                    + "\nreworking_post_entrainment_m3=" + reworkingSites.postEntrainment()
                    + "\nreworking_post_transport_m3=" + reworkingSites.postTransport()
                    + "\nreworking_post_incision_m3=" + reworkingSites.postIncision()
                    + "\nreworking_post_export_m3=" + reworkingSites.postExport()
                    + "\nrock_sill_native_sites=" + rockSillSites.nativeSites()
                    + "\nrock_sill_altered_rejections=" + rockSillSites.alteredRejections()
                    + "\nrock_sill_minimum_local_incision_m=" + rockSillSites.minimumLocalIncisionMetres()
                    + "\nrock_sill_sites_sha256=" + rockSillSites.sitesSha256()
                    + "\nrock_sill_no_sill_history=" + rockSillSites.noSillHistory()
                    + "\nrock_sill_tp=" + rockSillSites.tp()
                    + "\nrock_sill_no_sill_control=true"
                    + "\nrock_sill_glacial_origin=false"
                    + "\nopen_hollow_native_sites=" + openHollowSites.nativeSites()
                    + "\nopen_hollow_altered_rejections=" + openHollowSites.alteredRejections()
                    + "\nopen_hollow_minimum_lowering_m=" + openHollowSites.minimumLoweringMetres()
                    + "\nopen_hollow_sites_sha256=" + openHollowSites.sitesSha256()
                    + "\nopen_hollow_no_hollow_history=" + openHollowSites.noHollowHistory()
                    + "\nopen_hollow_tp=" + openHollowSites.tp()
                    + "\nopen_hollow_no_hollow_control=true"
                    + "\nopen_hollow_origin_claim=false"
                    + "\nopen_hollow_pond_claim=false"
                    + "\nhanging_valley_native_witness=" + (hangingValleySite != null)
                    + (hangingValleySite == null ? "" : "\nhanging_valley_sites_sha256=" + hangingValleySite.sitesSha256()
                            + "\nhanging_valley_surface_difference=" + hangingValleySite.surfaceDifference()
                            + "\nhanging_valley_tp=" + hangingValleySite.tp())
                    + "\nfinite_bedrock_model=" + finiteBedrock
                    + "\nvalley_fill_native_witness=" + (valleyFillSite != null)
                    + (valleyFillSite == null ? "" : "\nvalley_fill_sites_sha256=" + valleyFillSite.sitesSha256()
                            + "\nvalley_fill_extra_sediment_blocks=" + valleyFillSite.extraSedimentBlocks()
                            + "\nvalley_fill_candidate_columns=" + valleyFillSite.candidateColumns()
                            + "\nvalley_fill_physical_thickness_gain_m=" + valleyFillSite.physicalThicknessGainMetres()
                            + "\nvalley_fill_tp=" + valleyFillSite.tp())
                    + "\nfinite_source_fill_native_witness=" + (finiteSourceFillSite != null)
                    + (finiteSourceFillSite == null ? "" : "\nfinite_source_fill_sites_sha256=" + finiteSourceFillSite.sitesSha256()
                            + "\nfinite_source_fill_continuous_retained_bedrock_m="
                            + finiteSourceFillSite.continuousRetainedBedrockMetres()
                            + "\nfinite_source_fill_mapped_retained_bedrock_blocks="
                            + finiteSourceFillSite.mappedRetainedBedrockBlocks()
                            + "\nfinite_source_fill_tp=" + finiteSourceFillSite.tp())
                    + "\nsheltered_snow_native_witness=" + (shelteredSnowSite != null)
                    + (shelteredSnowSite == null ? "" : "\nsheltered_snow_sites_sha256=" + shelteredSnowSite.sitesSha256()
                            + "\nsheltered_snow_changed_cells=" + shelteredSnowSite.changedCells()
                            + "\nsheltered_snow_connected_area_m2=" + shelteredSnowSite.connectedAreaSquareMetres()
                            + "\nsheltered_snow_witness_layer_delta=" + shelteredSnowSite.witnessLayerDelta()
                            + "\nsheltered_snow_tp=" + shelteredSnowSite.tp())
                    + "\nheterogeneous_snow_native_witness=" + (heterogeneousSnowSite != null)
                    + (heterogeneousSnowSite == null ? "" : "\nheterogeneous_snow_sites_sha256=" + heterogeneousSnowSite.sitesSha256()
                            + "\nheterogeneous_snow_continuous_bedrock_delta_m=" + heterogeneousSnowSite.continuousBedrockDeltaMetres()
                            + "\nheterogeneous_snow_mapped_bedrock_delta_blocks=" + heterogeneousSnowSite.mappedBedrockDeltaBlocks()
                            + "\nheterogeneous_snow_positive_layers=" + heterogeneousSnowSite.positiveSnowLayers()
                            + "\nheterogeneous_snow_bare_layers=" + heterogeneousSnowSite.bareSnowLayers()
                            + "\nheterogeneous_snow_native_block_reads=" + heterogeneousSnowSite.blockReads()
                            + "\nheterogeneous_snow_checked_columns=" + heterogeneousSnowSite.checkedColumns()
                            + "\nheterogeneous_snow_tp=" + heterogeneousSnowSite.tp())
                    + "\nfinite_bedrock_v17_controls_skipped=" + finiteBedrock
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
