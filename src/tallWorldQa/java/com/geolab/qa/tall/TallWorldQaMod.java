package com.geolab.qa.tall;

import com.geolab.GeoLab;
import com.geolab.worldgen.height.TallWorldCapabilities;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.qa.tall.network.TallTransportTcpQa;
import net.neoforged.bus.api.IEventBus;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Properties;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** QA companion only. Never staged into a user instance or the product JAR. */
@Mod("geolab_tall_qa")
public final class TallWorldQaMod {
    private static MinecraftServer active;
    private static boolean reopen;
    private static int ticks;
    private static int assertions;
    private static int fixtureTick = -1;
    private static boolean localFixturesVerified;
    private static String productHash;
    private static String harnessHash;
    private static String naturalColumns;
    private static String freshSkyProfile;
    private static String remoteSkyProfile;
    private static LevelChunk remoteFirstChunk;
    private static LevelChunk remoteReloadedChunk;
    private static boolean remoteFixturesPlaced;
    private static int remoteUnloadEvents;
    private static int remoteDiskLoadEvents;
    private static int remoteNullObservations;
    private static String remoteEventFailure;
    private static int remotePhaseTick;
    private static long remotePhaseStarted;
    private static RemoteLightPhase remoteLightPhase = RemoteLightPhase.NOT_STARTED;
    private static final int[] YS = {-2048, 0, 4096, 6143};
    private static final int[] RAYCAST_YS = {4096, 6142};
    private static final int[][] STATIONS = {{8, 8}, {24, 8}, {-8, -8}};
    private static final ChunkPos REMOTE_CHUNK = new ChunkPos(64, 64);
    private static final int REMOTE_X = 1032;
    private static final int REMOTE_Z = 1032;
    private static final int REMOTE_TIMEOUT_TICKS = 1200;
    private static final long REMOTE_TIMEOUT_NANOS = 180_000_000_000L;
    private static final String LIGHT_CYCLE = "unload_event_and_chunk_now_null_then_disk_reload";
    private static final Path EVIDENCE = Path.of("qa-evidence", "r22");
    private static TallWorldChunkPacketCapacityProbe.Result capacity;

    private enum RemoteLightPhase {
        NOT_STARTED, WAIT_FIRST_LOAD, WAIT_FIRST_UNLOAD, WAIT_RELOAD, WAIT_FINAL_UNLOAD, COMPLETE
    }

    public TallWorldQaMod(IEventBus modEventBus) {
        TallWorldQaPermit.requireEnvironment();
        if (Boolean.getBoolean("geolab.tallClientPlayProbe")) TallClientPlayQaObserver.install();
        TallClientInteractionQaController.install();
        if (Boolean.getBoolean("geolab.tallWorldQa.network")) TallTransportTcpQa.install(modEventBus);
        NeoForge.EVENT_BUS.addListener(TallWorldQaMod::onSpawn);
        NeoForge.EVENT_BUS.addListener(TallWorldQaMod::onStarted);
        NeoForge.EVENT_BUS.addListener(TallWorldQaMod::onTick);
        NeoForge.EVENT_BUS.addListener(TallWorldQaMod::onChunkUnload);
        NeoForge.EVENT_BUS.addListener(TallWorldQaMod::onChunkLoad);
    }

    private static void onSpawn(LevelEvent.CreateSpawnPosition event) {
        // The world-engine prototype does not certify terrain spawn search.
        // Avoid scanning up to 121 full-height chunks just to pick a QA spawn.
        TallWorldQaPermit.requireEnvironment();
        if (!(event.getLevel() instanceof ServerLevel level)) throw new IllegalStateException("Dedicated QA level required");
        event.getSettings().setSpawn(LevelData.RespawnData.of(level.dimension(), new BlockPos(8, 4098, 8), 0, 0));
        event.setCanceled(true);
        GeoLab.LOGGER.info("GEOLAB_TALL_WORLD_QA_SPAWN scope=qa_fixed_coordinate natural_spawn_search=unverified");
    }

    private static void onStarted(ServerStartedEvent event) {
        active = event.getServer();
        ticks = assertions = 0;
        fixtureTick = -1;
        localFixturesVerified = remoteFixturesPlaced = false;
        remoteUnloadEvents = remoteDiskLoadEvents = remoteNullObservations = 0;
        remoteEventFailure = null;
        remoteLightPhase = RemoteLightPhase.NOT_STARTED;
        remoteFirstChunk = remoteReloadedChunk = null;
        remoteSkyProfile = freshSkyProfile = null;
        reopen = "reopen".equals(System.getProperty("geolab.tallWorldQa.phase"));
        try {
            TallWorldQaPermit.requireEnvironment();
            check(active.getWorldData().getLevelName().equals(TallWorldQaPermit.WORLD_NAME), "exact QA world name");
            check(!TallWorldCapabilities.contractOnly().h1bReady(), "production capability gate must stay closed");
            var metadata = ((TallWorldIdentityAccess) active.getWorldData()).geolab$tallIdentity().orElseThrow();
            metadata.requireMatches(TallWorldSpec.scientificBareRock());
            ServerLevel level = active.overworld();
            check(level.getMinY() == -2048 && level.getMaxY() == 6143 && level.getHeight() == 8192,
                    "actual ServerLevel retains exact 8192 bounds");
            productHash = hash(GeoLab.class);
            harnessHash = hash(TallWorldQaMod.class);
            long start = System.nanoTime();
            for (int[] station : STATIONS) {
                level.setChunkForced(Math.floorDiv(station[0], 16), Math.floorDiv(station[1], 16), true);
                level.getChunk(Math.floorDiv(station[0], 16), Math.floorDiv(station[1], 16));
            }
            GeoLab.LOGGER.info("GEOLAB_TALL_WORLD_QA_CHUNK_READY elapsed_ms={} phase={} natural_terrain_validation=structural_smoke_only",
                    (System.nanoTime() - start) / 1_000_000, reopen ? "reopen" : "fresh");
            naturalColumns = sampleNaturalColumns(level);
            capacity = TallWorldChunkPacketCapacityProbe.run(level);
            TallAuxiliaryLightNbtProbe.run(level, active.getLevel(Level.NETHER));
            TallSplitPacketProbe.run();
            if (reopen) {
                Properties previous = new Properties();
                try (var input = Files.newInputStream(EVIDENCE.resolve("fresh.txt"))) {
                    previous.load(input);
                }
                check(productHash.equals(previous.getProperty("product_sha256")), "reopen must use same product JAR");
                check(harnessHash.equals(previous.getProperty("harness_sha256")), "reopen must use same QA harness");
                check(naturalColumns.equals(previous.getProperty("natural_columns")), "untouched natural columns survive saved-world reopen");
                check(LIGHT_CYCLE.equals(previous.getProperty("light_cycle"))
                        && "64,64".equals(previous.getProperty("light_chunk"))
                        && "2".equals(previous.getProperty("light_unload_events"))
                        && "2".equals(previous.getProperty("light_chunk_now_null"))
                        && "1".equals(previous.getProperty("light_disk_load_events")), "fresh receipt includes complete remote light cycle");
                freshSkyProfile = previous.getProperty("light_sky_profile");
                check(freshSkyProfile != null && !freshSkyProfile.isBlank(), "fresh receipt includes remote sky profile");
            }
            GeoLab.LOGGER.info("GEOLAB_TALL_NATURAL_COLUMN_SMOKE_OK phase={} samples={} scope=live_unedited_columns_heightmaps_not_landform_acceptance",
                    reopen ? "reopen" : "fresh", naturalColumns);
            // Forced chunk tickets are asynchronous: FULL does not yet mean
            // entity visibility/ticking. The normal server loop must activate them.
            if (Boolean.getBoolean("geolab.tallWorldQa.network")) TallTransportTcpQa.start(active);
        } catch (Throwable failure) {
            fail(failure);
        }
    }

    private static void placeMarkers(ServerLevel level) {
      for (int s = 0; s < STATIONS.length; s++) {
        for (int i = 0; i < YS.length; i++) {
            BlockPos pos = marker(s, i, 0);
            check(level.setBlock(pos, Blocks.CHEST.defaultBlockState(), 3), "place actual chest " + pos);
            check(level.getBlockEntity(pos) instanceof ChestBlockEntity, "actual chest block entity created " + pos);
            var chest = (ChestBlockEntity) level.getBlockEntity(pos);
            var namedItem = new ItemStack(Items.CHEST);
            namedItem.set(DataComponents.CUSTOM_NAME, Component.literal(markerName(s, i)));
            chest.applyComponentsFromItemStack(namedItem);
            chest.setItem(0, new ItemStack(Items.DIAMOND, 7 + i + 4 * s));
            chest.setItem(26, new ItemStack(Items.GRANITE, 21 + i + 4 * s));
            chest.setChanged();
            level.setBlock(marker(s, i, 2), Blocks.STONE.defaultBlockState(), 3);
            level.scheduleTick(marker(s, i, 2), Blocks.STONE, 100_000);
            level.setBlock(marker(s, i, -2), Blocks.COMPOSTER.defaultBlockState(), 3);
        }
      }
        BlockPos edited = new BlockPos(13, 4096, 10);
        level.setBlock(edited, Blocks.GOLD_BLOCK.defaultBlockState(), 3);
        check(level.removeBlock(edited, false), "high block removal succeeds");
        check(level.getBlockState(edited).isAir(), "removed high block is air");
        check(!level.setBlock(new BlockPos(8, -2049, 8), Blocks.STONE.defaultBlockState(), 3), "below-boundary write rejected");
        check(!level.setBlock(new BlockPos(8, 6144, 8), Blocks.STONE.defaultBlockState(), 3), "above-boundary write rejected");
    }

    private static void verifyMarkers(ServerLevel level) {
      for (int s = 0; s < STATIONS.length; s++) {
        for (int i = 0; i < YS.length; i++) {
            BlockPos pos = marker(s, i, 0);
            check(level.getBlockState(pos).is(Blocks.CHEST), "independent actual chest block " + pos);
            check(level.getBlockEntity(pos) instanceof ChestBlockEntity, "actual chest retained " + pos);
            var chest = (ChestBlockEntity) level.getBlockEntity(pos);
            check(chest.getItem(0).is(Items.DIAMOND) && chest.getItem(0).getCount() == 7 + i + 4 * s, "actual unique slot zero " + pos);
            check(chest.getItem(26).is(Items.GRANITE) && chest.getItem(26).getCount() == 21 + i + 4 * s, "actual unique last slot " + pos);
            check(chest.getName().getString().equals(markerName(s, i)), "actual chest custom name " + pos);
            check(level.getBlockTicks().hasScheduledTick(marker(s, i, 2), Blocks.STONE), "actual pending tick retained " + pos);
            check(level.getPoiManager().existsAtPosition(PoiTypes.FARMER, marker(s, i, -2)), "actual POI retained " + pos);
        }
      }
        check(level.getBlockState(new BlockPos(13, 4096, 10)).isAir(), "actual high removal remains removed");
    }

    private static void onTick(ServerTickEvent.Post event) {
        if (active == null || event.getServer() != active) return;
        ticks++;
        try {
            boolean networkDone = !Boolean.getBoolean("geolab.tallWorldQa.network") || TallTransportTcpQa.tick(active);
            check(remoteEventFailure == null, "remote chunk event: " + remoteEventFailure);
            if (fixtureTick < 0) {
                ServerLevel level = active.overworld();
                boolean ready = true;
                for (int[] station : STATIONS) ready &= level.areEntitiesActuallyLoadedAndTicking(
                        new ChunkPos(Math.floorDiv(station[0], 16), Math.floorDiv(station[1], 16)));
                if (!ready) {
                    check(ticks < 200, "forced fixture chunks become entity ticking within 200 ticks");
                    return;
                }
                if (!reopen) { placeMarkers(level); spawnEntities(level); }
                verifyRetryHooks(level);
                verifyMarkers(level);
                verifyLiveHighRaycast(level);
                if (reopen) {
                    verifyLamps(level, false);
                    verifyLampLight(level, false, 0, YS.length);
                }
                armLamps(level);
                fixtureTick = ticks;
                return;
            }
            if (ticks - fixtureTick == 5) verifyLampLight(active.overworld(), true, 0, YS.length);
            if (ticks - fixtureTick == 15) {
                verifyLampLight(active.overworld(), false, 0, 1);
                verifyLampLight(active.overworld(), true, 1, YS.length);
            }
            if (ticks - fixtureTick == 35) {
                verifyLampLight(active.overworld(), false, 0, 3);
                verifyLampLight(active.overworld(), true, 3, YS.length);
            }
            if (ticks - fixtureTick < 60) return;
            ServerLevel level = active.overworld();
            if (!localFixturesVerified) {
                verifyMarkers(level);
                verifyLamps(level, false);
                verifyLampLight(level, false, 0, YS.length);
                verifyNaturalSkyLight(level);
                verifyEntities(level);
                localFixturesVerified = true;
            }
            if (!advanceRemoteLightQa(level)) return;
            if (!networkDone) return;
            if (Boolean.getBoolean("geolab.tallClientPlayProbe")
                    && TallClientPlayQaObserver.awaitClient(active, productHash, harnessHash)) return;
            active.saveAllChunks(false, true, true);
            Path evidence = Files.createDirectories(EVIDENCE);
            String phase = reopen ? "reopen" : "fresh";
            if (Boolean.getBoolean("geolab.tallWorldQa.network"))
                Files.writeString(evidence.resolve(phase + "-tcp.txt"), TallTransportTcpQa.evidence(), StandardCharsets.UTF_8);
            Files.writeString(evidence.resolve(phase + ".txt"), "phase=" + phase + "\nproduct_sha256=" + productHash
                    + "\nharness_sha256=" + harnessHash + "\nassertions=" + assertions
                    + "\nserver_ticks=" + ticks + "\nscope=isolated_actual_8192_serverlevel\n"
                    + "stations=3\nchests=12\nentities=4\npoi=12\nexecuted_lamp_ticks=12\n"
                    + "natural_column_count=3\nnatural_columns=" + naturalColumns + "\n"
                    + "live_light=block_on_off_cross_height,sky_natural_columns\n"
                    + "capacity_air=" + capacity.airBytes() + "\ncapacity_two_rock=" + capacity.twoRockBytes()
                    + "\ncapacity_eight_bit=" + capacity.eightBitBytes() + "\ncapacity_global=" + capacity.globalBytes()
                    + "\ncapacity_live=" + capacity.liveChunkBytes() + "\ncapacity_assertions=" + capacity.assertions()
                    + "\ncapacity_scope=native_section_and_live_chunk_packet_no_connected_client\n"
                    + "light_cycle=" + LIGHT_CYCLE + "\nlight_chunk=64,64\n"
                    + "light_block_heights=-2048,0,4096,6143\nlight_sky_profile=" + remoteSkyProfile + "\n"
                    + "light_unload_events=" + remoteUnloadEvents + "\n"
                    + "light_chunk_now_null=" + remoteNullObservations + "\n"
                    + "light_disk_load_events=" + remoteDiskLoadEvents + "\n"
                    + "raycast=live_high_y_block_clip\n"
                    + "aux_light_cycle=live_native_manager_save_unload_disk_reload\n"
                    + "light_reopen_from_fresh=" + (reopen ? "verified" : "pending") + "\n"
                    + "not_proven=client,handshake,scientific_terrain,performance,release\n", StandardCharsets.UTF_8);
            GeoLab.LOGGER.info("GEOLAB_TALL_WORLD_QA_OK phase={} assertions={} server_ticks={} product_sha256={} harness_sha256={} production_admission=closed client=unverified scientific_terrain=unverified performance=unverified",
                    phase, assertions, ticks, productHash, harnessHash);
            MinecraftServer server = active;
            TallTransportTcpQa.close();
            active = null;
            server.halt(false);
        } catch (Throwable failure) {
            fail(failure);
        }
    }

    /**
     * Live ServerLevel ray traversal at two high elevations. This is the same
     * BlockGetter.clip path used by client-side picking/line-of-sight code;
     * it is not a shader or GPU proof. The disposable target blocks are
     * restored before the QA world is saved.
     */
    private static void verifyLiveHighRaycast(ServerLevel level) {
        int x = 13, z = 10;
        for (int y : RAYCAST_YS) {
            BlockPos target = new BlockPos(x, y, z);
            var before = level.getBlockState(target);
            check(level.setBlock(target, Blocks.STONE.defaultBlockState(), 3),
                    "high ray target placed at " + target);
            BlockHitResult hit = level.clip(new ClipContext(
                    new Vec3(x + .5, y + 1.75, z + .5),
                    new Vec3(x + .5, y - 1.75, z + .5),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
            check(hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(target),
                    "live high-Y clip hit exact block " + target + " got=" + hit);
            check(level.setBlock(target, before, 3), "high ray target restored at " + target);
        }
    }

    private static void onChunkUnload(ChunkEvent.Unload event) {
        if (active == null || event.getLevel() != active.overworld()
                || !event.getChunk().getPos().equals(REMOTE_CHUNK)) return;
        if (remoteLightPhase == RemoteLightPhase.WAIT_FIRST_UNLOAD) {
            if (event.getChunk() == remoteFirstChunk) remoteUnloadEvents++;
            else remoteEventFailure = "first unload did not target lit fixture chunk";
        } else if (remoteLightPhase == RemoteLightPhase.WAIT_FINAL_UNLOAD) {
            if (event.getChunk() == remoteReloadedChunk) remoteUnloadEvents++;
            else remoteEventFailure = "final unload did not target reloaded chunk";
        }
    }

    private static void onChunkLoad(ChunkEvent.Load event) {
        if (active == null || event.getLevel() != active.overworld()
                || !event.getChunk().getPos().equals(REMOTE_CHUNK)
                || remoteLightPhase != RemoteLightPhase.WAIT_RELOAD) return;
        if (event.isNewChunk()) remoteEventFailure = "remote light fixture was regenerated instead of loaded from disk";
        else remoteDiskLoadEvents++;
    }

    private static void remotePhase(RemoteLightPhase phase) {
        remoteLightPhase = phase;
        remotePhaseTick = ticks;
        remotePhaseStarted = System.nanoTime();
    }

    private static boolean advanceRemoteLightQa(ServerLevel level) {
        var chunks = level.getChunkSource();
        if (remoteLightPhase != RemoteLightPhase.NOT_STARTED && remoteLightPhase != RemoteLightPhase.COMPLETE) {
            check(ticks - remotePhaseTick < REMOTE_TIMEOUT_TICKS
                    && System.nanoTime() - remotePhaseStarted < REMOTE_TIMEOUT_NANOS,
                    "remote light phase timed out: " + remoteLightPhase + " chunk=" + REMOTE_CHUNK);
        }
        switch (remoteLightPhase) {
            case NOT_STARTED -> {
                check(!chunks.getForceLoadedChunks().contains(REMOTE_CHUNK.pack()), "remote chunk has no inherited forced ticket");
                check(chunks.getChunkNow(REMOTE_CHUNK.x(), REMOTE_CHUNK.z()) == null,
                        "remote chunk starts absent, away from fixed QA spawn and other station tickets");
                remotePhase(RemoteLightPhase.WAIT_FIRST_LOAD);
                check(level.setChunkForced(REMOTE_CHUNK.x(), REMOTE_CHUNK.z(), true), "force remote fixture chunk once");
            }
            case WAIT_FIRST_LOAD -> {
                LevelChunk chunk = chunks.getChunkNow(REMOTE_CHUNK.x(), REMOTE_CHUNK.z());
                if (chunk == null) return false;
                if (!remoteFixturesPlaced) {
                    remoteFirstChunk = chunk;
                    if (!reopen) {
                        TallAuxiliaryLightLifecycleProbe.seed(chunk);
                        for (int i = 0; i < YS.length; i++) {
                            BlockPos pos = remoteLamp(i);
                            check(level.setBlock(pos, Blocks.SEA_LANTERN.defaultBlockState(), 2),
                                    "place remote light source " + pos);
                            if (!level.getBlockState(pos.east()).isAir())
                                check(level.setBlock(pos.east(), Blocks.AIR.defaultBlockState(), 2),
                                        "clear remote light sample " + pos.east());
                        }
                    }
                    remoteFixturesPlaced = true;
                    remotePhaseTick = ticks;
                    return false;
                }
                if (ticks - remotePhaseTick < 10) return false;
                verifyRemoteLight(level);
                remoteSkyProfile = sampleRemoteSkyProfile(level);
                if (reopen) check(remoteSkyProfile.equals(freshSkyProfile), "saved remote sky profile survives fresh/reopen");
                active.saveAllChunks(false, true, true);
                remotePhase(RemoteLightPhase.WAIT_FIRST_UNLOAD);
                check(level.setChunkForced(REMOTE_CHUNK.x(), REMOTE_CHUNK.z(), false), "remove only remote forced ticket");
            }
            case WAIT_FIRST_UNLOAD -> {
                if (chunks.getChunkNow(REMOTE_CHUNK.x(), REMOTE_CHUNK.z()) != null || remoteUnloadEvents < 1) return false;
                remoteNullObservations++;
                check(!chunks.getForceLoadedChunks().contains(REMOTE_CHUNK.pack()), "remote chunk has no ticket at first unload");
                remotePhase(RemoteLightPhase.WAIT_RELOAD);
                check(level.setChunkForced(REMOTE_CHUNK.x(), REMOTE_CHUNK.z(), true), "force remote disk reload");
            }
            case WAIT_RELOAD -> {
                LevelChunk chunk = chunks.getChunkNow(REMOTE_CHUNK.x(), REMOTE_CHUNK.z());
                if (chunk == null) return false;
                if (remoteReloadedChunk == null) {
                    check(chunk != remoteFirstChunk, "remote unload followed by a new LevelChunk instance");
                    remoteReloadedChunk = chunk;
                    remotePhaseTick = ticks;
                    return false;
                }
                if (ticks - remotePhaseTick < 10) return false;
                check(remoteDiskLoadEvents == 1, "one remote disk load event observed after unload");
                verifyRemoteLight(level);
                check(remoteSkyProfile.equals(sampleRemoteSkyProfile(level)), "remote sky profile survives disk reload");
                remotePhase(RemoteLightPhase.WAIT_FINAL_UNLOAD);
                check(level.setChunkForced(REMOTE_CHUNK.x(), REMOTE_CHUNK.z(), false), "remove remote reload ticket");
            }
            case WAIT_FINAL_UNLOAD -> {
                if (chunks.getChunkNow(REMOTE_CHUNK.x(), REMOTE_CHUNK.z()) != null || remoteUnloadEvents < 2) return false;
                remoteNullObservations++;
                check(!chunks.getForceLoadedChunks().contains(REMOTE_CHUNK.pack()), "remote chunk left unforced after QA");
                GeoLab.LOGGER.info("GEOLAB_TALL_LIGHT_UNLOAD_RELOAD_OK phase={} chunk={} unload_events={} disk_load_events={} sky_profile={} fresh_reopen={}",
                        reopen ? "reopen" : "fresh", REMOTE_CHUNK, remoteUnloadEvents, remoteDiskLoadEvents,
                        remoteSkyProfile, reopen ? "verified" : "pending");
                remotePhase(RemoteLightPhase.COMPLETE);
            }
            case COMPLETE -> { return true; }
        }
        return remoteLightPhase == RemoteLightPhase.COMPLETE;
    }

    private static BlockPos remoteLamp(int layer) {
        return new BlockPos(REMOTE_X, YS[layer], REMOTE_Z);
    }

    private static void verifyRemoteLight(ServerLevel level) {
        TallAuxiliaryLightLifecycleProbe.verify(level.getChunk(REMOTE_CHUNK.x(), REMOTE_CHUNK.z()),
                (reopen ? "reopen_" : "fresh_") + remoteLightPhase.name());
        for (int i = 0; i < YS.length; i++) {
            BlockPos pos = remoteLamp(i);
            check(level.getBlockState(pos).is(Blocks.SEA_LANTERN), "remote source survives at " + pos);
            check(level.getBrightness(LightLayer.BLOCK, pos) == 15, "remote block light across height at " + pos);
            check(level.getBlockState(pos.east()).isAir(), "remote sample survives at " + pos.east());
            check(level.getBrightness(LightLayer.BLOCK, pos.east()) == 14,
                    "remote propagated block light across height at " + pos.east());
        }
    }

    private static String sampleRemoteSkyProfile(ServerLevel level) {
        check(level.dimensionType().hasSkyLight(), "remote 8192 chunk retains sky light");
        int x = REMOTE_X + 2, z = REMOTE_Z + 2;
        int surface = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
        check(surface > level.getMinY() && surface <= level.getMaxY(), "remote natural surface lies within world bounds");
        check(level.getBrightness(LightLayer.SKY, new BlockPos(x, surface, z)) == 15,
                "remote unedited surface receives full sky light");
        check(level.getBrightness(LightLayer.SKY, new BlockPos(x, surface - 1, z)) == 0,
                "remote unedited opaque surface blocks sky light");
        StringBuilder profile = new StringBuilder();
        for (int i = 0; i < YS.length; i++) {
            int brightness = level.getBrightness(LightLayer.SKY, new BlockPos(x, YS[i], z));
            check(brightness >= 0 && brightness <= 15, "remote sky light value in bounds at " + YS[i]);
            if (i >= 2) check(brightness == 15, "remote upper sky light reaches height " + YS[i]);
            if (i != 0) profile.append(',');
            profile.append(brightness);
        }
        return profile.toString();
    }

    private static String sampleNaturalColumns(ServerLevel level) {
        StringBuilder columns = new StringBuilder();
        for (int s = 0; s < STATIONS.length; s++) {
            int x = STATIONS[s][0];
            int z = STATIONS[s][1] - 4;
            int floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
            int surface = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
            check(floor > 0 && floor < 4096 && surface >= floor && surface < 4096,
                    "live natural column heights are within the prototype search envelope " + x + "," + z);
            var belowFloor = level.getBlockState(new BlockPos(x, floor - 1, z));
            var aboveFloor = level.getBlockState(new BlockPos(x, floor, z));
            var belowSurface = level.getBlockState(new BlockPos(x, surface - 1, z));
            var aboveSurface = level.getBlockState(new BlockPos(x, surface, z));
            check(belowFloor.blocksMotion() && !aboveFloor.blocksMotion(),
                    "OCEAN_FLOOR agrees with actual unedited blocks " + x + "," + z);
            check(!belowSurface.isAir() && aboveSurface.isAir(),
                    "WORLD_SURFACE agrees with actual unedited blocks " + x + "," + z);
            if (s != 0) columns.append(';');
            columns.append(x).append(',').append(z).append(',').append(floor).append(',').append(surface)
                    .append(',').append(BuiltInRegistries.BLOCK.getKey(belowFloor.getBlock()))
                    .append(',').append(BuiltInRegistries.BLOCK.getKey(belowSurface.getBlock()));
        }
        return columns.toString();
    }

    private static BlockPos marker(int station, int layer, int dx) {
        return new BlockPos(STATIONS[station][0] + dx, YS[layer], STATIONS[station][1]);
    }
    private static String markerName(int station, int layer) {
        return "GeoLab QA station=" + station + " Y=" + YS[layer];
    }
    private static void armLamps(ServerLevel level) {
        for (int s = 0; s < STATIONS.length; s++) for (int i = 0; i < YS.length; i++) {
            BlockPos pos = marker(s, i, 4);
            level.setBlock(pos, Blocks.REDSTONE_LAMP.defaultBlockState().setValue(RedstoneLampBlock.LIT, true), 2);
            level.scheduleTick(pos, Blocks.REDSTONE_LAMP, 10 + 10 * i);
            check(level.getBlockState(pos).getValue(RedstoneLampBlock.LIT), "lamp begins lit " + pos);
        }
    }
    private static void verifyLamps(ServerLevel level, boolean lit) {
        for (int s = 0; s < STATIONS.length; s++) for (int i = 0; i < YS.length; i++) {
            BlockPos pos = marker(s, i, 4);
            check(level.getBlockState(pos).is(Blocks.REDSTONE_LAMP)
                    && level.getBlockState(pos).getValue(RedstoneLampBlock.LIT) == lit, "real scheduled lamp state " + pos);
            check(!level.getBlockTicks().hasScheduledTick(pos, Blocks.REDSTONE_LAMP), "lamp scheduled tick actually consumed " + pos);
        }
    }
    private static void verifyLampLight(ServerLevel level, boolean lit, int firstLayer, int lastLayer) {
        for (int s = 0; s < STATIONS.length; s++) for (int i = firstLayer; i < lastLayer; i++) {
            BlockPos pos = marker(s, i, 4);
            int brightness = level.getBrightness(LightLayer.BLOCK, pos);
            check(brightness == (lit ? 15 : 0), "live block light " + brightness + " at " + pos + " expected=" + lit);
        }
    }
    private static void verifyNaturalSkyLight(ServerLevel level) {
        check(level.dimensionType().hasSkyLight(), "actual scientific dimension retains sky light");
        for (int[] station : STATIONS) {
            int x = station[0], z = station[1] - 4;
            int surface = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
            check(level.getBrightness(LightLayer.SKY, new BlockPos(x, surface, z)) == 15,
                    "natural unedited surface receives full sky light at " + x + "," + z);
            check(level.getBrightness(LightLayer.SKY, new BlockPos(x, surface - 1, z)) == 0,
                    "natural opaque surface blocks sky light at " + x + "," + z);
        }
    }
    private static UUID entityId(int i) {
        return UUID.nameUUIDFromBytes(("geolab-tall-qa-r2-entity-" + i).getBytes(StandardCharsets.UTF_8));
    }

    /** Exercise actual transformed hooks, not merely the helper or registration JSON. */
    private static void verifyRetryHooks(ServerLevel level) throws Exception {
        var pig = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
        check(pig != null, "real AI hook test owner");
        var next = new org.apache.commons.lang3.mutable.MutableLong(Long.MAX_VALUE);
        var acquireCache = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<Object>();
        var homeCache = new it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap();
        var acquire = Class.forName("net.minecraft.world.entity.ai.behavior.AcquirePoi");
        var home = Class.forName("net.minecraft.world.entity.ai.behavior.SetClosestHomeAsWalkTarget");
        java.lang.reflect.Method acquireRun = java.util.Arrays.stream(acquire.getDeclaredMethods())
                .filter(m -> m.getName().equals("lambda$create$3")).findFirst().orElseThrow();
        java.lang.reflect.Method homeRun = java.util.Arrays.stream(home.getDeclaredMethods())
                .filter(m -> m.getName().equals("lambda$create$2")).findFirst().orElseThrow();
        acquireRun.setAccessible(true); homeRun.setAccessible(true);
        java.util.function.Predicate<net.minecraft.core.Holder<net.minecraft.world.entity.ai.village.poi.PoiType>> any = p -> true;
        java.util.function.BiPredicate<ServerLevel, BlockPos> valid = (l, p) -> true;
        for (int y : new int[]{0, 4096}) {
            pig.setPos(8, y, 8);
            acquireCache.put(1L, new Object()); homeCache.put(1L, 99L);
            acquireRun.invoke(null, false, next, acquireCache, any, valid, null, java.util.Optional.empty(), level, pig, level.getGameTime());
            homeRun.invoke(null, new org.apache.commons.lang3.mutable.MutableLong(level.getGameTime()), homeCache, null, 1.0F, level, pig, level.getGameTime());
            check(acquireCache.isEmpty(), "transformed AcquirePoi hook clears stale height cache " + y);
            check(homeCache.isEmpty(), "transformed closest-home hook clears stale height cache " + y);
        }
        var sensor = new net.minecraft.world.entity.ai.sensing.NearestBedSensor();
        var cacheField = sensor.getClass().getDeclaredField("batchCache"); cacheField.setAccessible(true);
        var sensorCache = (it.unimi.dsi.fastutil.longs.Long2LongMap) cacheField.get(sensor);
        var sensorRun = sensor.getClass().getDeclaredMethod("doTick", ServerLevel.class, net.minecraft.world.entity.Mob.class);
        sensorRun.setAccessible(true);
        for (int y : new int[]{0, 4096}) {
            pig.setPos(8, y, 8); sensorCache.put(1L, 99L); sensorRun.invoke(sensor, level, pig);
            check(sensorCache.isEmpty(), "transformed nearest-bed hook clears stale height cache " + y);
        }
        var bee = EntityTypes.BEE.create(level, EntitySpawnReason.COMMAND);
        check(bee != null, "real Bee goal owner");
        var goalField = bee.getClass().getDeclaredField("beePollinateGoal"); goalField.setAccessible(true);
        Object goal = goalField.get(bee);
        var flowerCache = goal.getClass().getDeclaredField("unreachableFlowerCache"); flowerCache.setAccessible(true);
        var find = goal.getClass().getDeclaredMethod("findNearbyFlower"); find.setAccessible(true);
        bee.setPos(8, 0, 8); find.invoke(goal);
        long low = new BlockPos(8, 0, 8).asLong();
        var map = (it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap) flowerCache.get(goal);
        map.put(low, level.getGameTime() + 600);
        find.invoke(goal); find.invoke(goal);
        check(((it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap) flowerCache.get(goal)).containsKey(low),
                "Bee retry countdown survives replacement map on repeated same-height scans");
        bee.setPos(8, 4096, 8); find.invoke(goal);
        check(!((it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap) flowerCache.get(goal)).containsKey(low),
                "transformed Bee hook clears aliased flower retry at height plus 4096");
        GeoLab.LOGGER.info("GEOLAB_TALL_AI_RETRY_HOOKS_OK hooks=4 scope=real_transformed_methods_unspawned_ai pathfinding=unverified");
    }
    private static double entityY(int i) { return (YS[i] == 6143 ? 6140 : YS[i]) + 0.25; }
    private static void spawnEntities(ServerLevel level) {
        for (int i = 0; i < YS.length; i++) {
            var entity = EntityTypes.ARMOR_STAND.create(level, EntitySpawnReason.COMMAND);
            check(entity != null, "construct real armor stand " + i);
            entity.setUUID(entityId(i));
            entity.setNoGravity(true);
            entity.setInvulnerable(true);
            entity.setCustomName(Component.literal("GeoLab actual entity " + i));
            entity.setPos(8.5, entityY(i), 12.5);
            check(level.addFreshEntity(entity), "add live entity " + i);
        }
        // Real section-manager callback, including a horizontal section crossing.
        Entity moved = level.getEntity(entityId(0));
        AABB oldBox = moved.getBoundingBox().inflate(0.1);
        moved.setPos(24.5, 4096.25, 12.5);
        check(level.getEntities((Entity) null, oldBox, e -> e.getUUID().equals(entityId(0))).isEmpty(), "old entity section cleared after real movement");
        check(level.getEntities((Entity) null, moved.getBoundingBox().inflate(0.1), e -> e.getUUID().equals(entityId(0))).size() == 1,
                "new entity section indexed after real movement");
    }
    private static void verifyEntities(ServerLevel level) {
        for (int i = 0; i < YS.length; i++) {
            Entity entity = level.getEntity(entityId(i));
            check(entity != null && !entity.isRemoved(), "live/saved entity exists " + i);
            check(entity.getType() == EntityTypes.ARMOR_STAND, "live entity type " + i);
            check(entity.getX() == (i == 0 ? 24.5 : 8.5) && entity.getY() == (i == 0 ? 4096.25 : entityY(i))
                    && entity.getZ() == 12.5, "live/saved entity exact XYZ " + i);
            check(entity.getName().getString().equals("GeoLab actual entity " + i), "live/saved entity name " + i);
            check(entity.tickCount > 0, "real server entity ticker ran " + i);
            check(level.isPositionEntityTicking(entity.blockPosition()), "entity manager actually ticking " + i);
            check(level.getEntities((Entity) null, entity.getBoundingBox().inflate(0.1), e -> e.getUUID().equals(entity.getUUID())).size() == 1,
                    "live entity AABB index exactly once " + i);
        }
    }

    private static String hash(Class<?> owner) throws Exception {
        Path file = Path.of(owner.getProtectionDomain().getCodeSource().getLocation().toURI());
        if (!file.getFileName().toString().endsWith(".jar")) throw new IllegalStateException("QA requires packaged JAR: " + file);
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));
    }
    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new IllegalStateException("Tall world QA: " + message);
    }
    private static void fail(Throwable failure) {
        GeoLab.LOGGER.error("GEOLAB_TALL_WORLD_QA_FAILED", failure);
        TallTransportTcpQa.close();
        MinecraftServer server = active;
        active = null;
        if (server != null) server.halt(false);
    }
}
