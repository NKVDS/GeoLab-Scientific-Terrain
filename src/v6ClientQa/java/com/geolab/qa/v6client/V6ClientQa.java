package com.geolab.qa.v6client;

import com.geolab.client.ClimateTerrainDecisionDraft;
import com.geolab.client.GeoLabClientEvents;
import com.geolab.client.ScientificTerrainPresetScreen;
import com.geolab.client.V6DistantHorizonsCompatibility;
import com.geolab.worldgen.v6.carrier.V6ChunkGenerator;
import com.geolab.worldgen.v6.carrier.V6ScenicSpawn;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.player.ClientInput;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec2;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Disposable real-client checks. All movement uses the normal in-game input/network path. */
@Mod("geolab_v6_client_qa")
public final class V6ClientQa {
    private static final Logger LOG = LoggerFactory.getLogger(V6ClientQa.class);
    private static final String WORLD = "V6ClientQA";
    private static final KeyEvent CONFIRM_KEY = new KeyEvent(257, 0, 0);
    private final long started = System.nanoTime();
    private final long seed = Long.getLong("geolab.v6ClientSeed", 73L);
    private final long flightDuration = Long.getLong("geolab.v6ClientFlightSeconds", 30L) * 1_000_000_000L;
    private final int requestedRenderDistance = Integer.getInteger("geolab.v6ClientRenderDistance", 12);
    private final int requestedSimulationDistance = Integer.getInteger("geolab.v6ClientSimulationDistance", 5);
    private final int expectedDistanceCap = Integer.getInteger("geolab.v6ClientExpectedCap", 16);
    private final boolean expectDistantHorizons = Boolean.getBoolean("geolab.v6ClientDistantHorizons");
    private final Path root = Path.of("").toAbsolutePath().normalize();
    private final Properties result = new Properties();
    private final long[] frameNanos = new long[120_000];
    private final long[] unthrottledFrameNanos = new long[120_000];
    private final java.util.Map<String, Integer> throttleFrames = new java.util.TreeMap<>();
    private int unthrottledSamples;
    private boolean previousFrameUnthrottled;
    private int stage;
    private int nextButtonTick;
    private int frames;
    private int frameSamples;
    private int crownFrames;
    private int exactSummitFrames;
    private int visibleSections;
    private int renderedMinY = Integer.MAX_VALUE;
    private int renderedMaxY = Integer.MIN_VALUE;
    private int clientChunks;
    private int tick;
    private final boolean valleySurvey = Boolean.getBoolean("geolab.v6ClientValleySurvey");
    private final boolean oceanic = Boolean.getBoolean("geolab.v6ClientOceanic");
    private final boolean monsoon = Boolean.getBoolean("geolab.v6ClientMonsoon");
    private final String xaeroSha = System.getProperty("geolab.v6ClientXaeroSha", "absent");
    private int mapDeadline;
    private int surveyIndex;
    private long surveyReadyAt;
    private int targetFrames;
    private CompletableFuture<V6ScenicSpawn.AerialView> flightToStation;
    private V6ScenicSpawn.AerialView station;
    private long lastFrame;
    private long peakHeap;
    private long flightStarted;
    private long flightStartHeap;
    private long gcCount;
    private long gcMillis;
    private double flightStartX;
    private double flightStartZ;
    private double flownMetres;
    private boolean captureStarted;
    private volatile boolean capturePending;
    private volatile boolean screenshotComplete;
    private volatile Throwable screenshotFailure;
    private CompletableFuture<Viewpoint> prepared;
    private Viewpoint view;
    private final ScriptedInput scriptedInput = new ScriptedInput();

    private record Viewpoint(int peakX, int peakY, int peakZ, int cameraGroundY, double cameraX, double cameraY,
                             double cameraZ, float yaw, float pitch, int sampledRelief, String identity) {}

    public V6ClientQa() {
        if (!Boolean.getBoolean("geolab.v6ClientQa") || !root.getParent().getFileName().toString().equals("trials")
                || !root.getParent().getParent().getFileName().toString().equals("v6-client")) {
            throw new IllegalStateException("The client QA companion requires its disposable V6 trial directory");
        }
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener(this::afterLevel);
        NeoForge.EVENT_BUS.addListener(this::afterFrame);
    }

    private void tick(ClientTickEvent.Post event) {
        if (stage < 0) return;
        var mc = Minecraft.getInstance();
        try {
            tick++;
            if (System.nanoTime() - started > 600_000_000_000L) throw new AssertionError("Client QA timed out at stage " + stage);
            if (screenshotFailure != null) throw new IOException("Framebuffer capture failed", screenshotFailure);
            if (stage >= 10 && stage <= 11 && mc.player != null && !mc.player.onGround()
                    && !mc.player.getAbilities().flying) {
                mc.player.getAbilities().flying = true;
                mc.player.onUpdateAbilities();
            }
            var screen = mc.gui.screen();
            if (stage == 0 && screen instanceof TitleScreen) {
                if (Boolean.getBoolean("geolab.v6ClientReopen")) {
                    stage = 7;
                    mc.createWorldOpenFlows().openWorld(WORLD, mc::stop);
                } else {
                    stage = 1;
                    CreateWorldScreen.openFresh(mc, mc::stop);
                }
            } else if (stage == 1 && screen instanceof CreateWorldScreen create) {
                var state = create.getUiState();
                state.setName(WORLD);
                state.setSeed(Long.toString(seed));
                state.setGenerateStructures(false);
                state.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
                state.setAllowCommands(true);
                state.setWorldType(state.getNormalPresetList().stream()
                        .filter(entry -> entry.preset().is(GeoLabClientEvents.V6_SCIENTIFIC_TERRAIN)).findFirst().orElseThrow());
                var wizard = (ScientificTerrainPresetScreen) state.getPresetEditor().createEditScreen(create, state.getSettings());
                var draft = wizard.getDraft();
                if (monsoon) {
                    draft.applyThermalZoneWithFallback(ClimateTerrainDecisionDraft.ThermalZone.C);
                    draft.setSpawnLatitudeDeg(28.0);
                    draft.setMoisture(ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_A);
                    draft.setSeasonality(ClimateTerrainDecisionDraft.PrecipitationSeasonality.w);
                } else if (oceanic) {
                    draft.applyThermalZoneWithFallback(ClimateTerrainDecisionDraft.ThermalZone.Do);
                    draft.setSpawnLatitudeDeg(45.0);
                    draft.setMoisture(ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_A);
                    draft.setSeasonality(ClimateTerrainDecisionDraft.PrecipitationSeasonality.f);
                } else {
                    draft.applyThermalZoneWithFallback(ClimateTerrainDecisionDraft.ThermalZone.Dc);
                    draft.setSpawnLatitudeDeg(42.5);
                }
                draft.setMountainSkeleton(monsoon ? ClimateTerrainDecisionDraft.MountainSkeleton.ELEVATED_ALPINE_PLATEAU
                        : ClimateTerrainDecisionDraft.MountainSkeleton.DEEPLY_INCISED_RANGE);
                stage = 2;
                mc.setScreenAndShow(wizard);
                nextButtonTick = tick + 3;
            } else if (stage >= 2 && stage <= 5 && screen instanceof ScientificTerrainPresetScreen && tick >= nextButtonTick) {
                Button command = buttonContaining(screen, stage == 5 ? "\u9501\u5b9a" : "\u4e0b\u4e00\u6b65");
                check(command.active, "Wizard confirmation is disabled");
                stage++;
                nextButtonTick = tick + 3;
                command.onPress(CONFIRM_KEY);
            } else if (stage == 6 && screen instanceof CreateWorldScreen create) {
                check(create.getUiState().getSettings().selectedDimensions().overworld() instanceof V6ChunkGenerator,
                        "Wizard did not commit the V6 generator");
                Button command = buttonContaining(create, Component.translatable("selectWorld.create").getString());
                check(command.active, "Create-world confirmation is disabled");
                stage = 7;
                command.onPress(CONFIRM_KEY);
            } else if (stage == 7 && screen instanceof ConfirmScreen confirm) {
                check(confirm.getTitle().getString().equals(Component.translatable("selectWorld.warning.experimental.title").getString()),
                        "Unexpected confirmation dialog");
                buttonContaining(confirm, CommonComponents.GUI_YES.getString()).onPress(CONFIRM_KEY);
                stage = 8;
            } else if ((stage == 7 || stage == 8) && screen == null && mc.player != null && mc.level != null
                    && mc.getSingleplayerServer() != null) {
                stage = 9;
                prepared = mc.getSingleplayerServer().submit(() -> prepare(mc));
            } else if (stage == 9 && prepared.isDone()) {
                view = prepared.join();
                mc.player.input = scriptedInput;
                stage = 10;
                nextButtonTick = tick + 200;
                LOG.info("GEOLAB_V6_CLIENT_VIEW_READY seed={} identity={} peak={},{},{} camera={},{},{} sampled_relief_m={}",
                        seed, view.identity(), view.peakX(), view.peakY(), view.peakZ(), view.cameraX(), view.cameraY(), view.cameraZ(), view.sampledRelief());
            } else if (stage == 10 && screenshotComplete && surveyIndex == 0
                    && !"absent".equals(xaeroSha) && !result.containsKey("xaero_surface_verified")) {
                check(view.peakY() > 2048, "Map regression requires a high summit");
                mapTeleport(view.peakX(), -1302, view.peakZ(), false);
                mapDeadline = tick + 200;
                stage = 13;
            } else if (stage == 13 || stage == 14) {
                boolean first = stage == 13;
                double tx = first ? view.peakX() + 0.5 : view.cameraX();
                double tz = first ? view.peakZ() + 0.5 : view.cameraZ();
                double ty = (first ? view.peakY() : view.cameraGroundY()) + 2;
                check(tick <= mapDeadline, "Map target mismatch: expected " + tx + "," + ty + "," + tz
                        + ", actual " + mc.player.position());
                if (mc.player.distanceToSqr(tx, ty, tz) < 0.01) {
                    result.setProperty(first ? "xaero_negative_y" : "xaero_unknown_y", mc.player.position().toString());
                    if (first) {
                        mapTeleport((int) Math.floor(view.cameraX()), 32767, (int) Math.floor(view.cameraZ()), true);
                        stage = 14;
                    } else {
                        result.setProperty("xaero_surface_verified", "true");
                        stage = 10;
                    }
                }
            } else if (stage == 10 && screenshotComplete && surveyIndex == 0
                    && Boolean.getBoolean("geolab.v6ClientReopen") && !result.containsKey("recovered_y")) {
                mc.player.connection.sendCommand("gamemode spectator");
                mc.player.connection.sendCommand("tp @s " + view.peakX() + " -1302 " + view.peakZ());
                mapDeadline = tick + 200;
                stage = 15;
            } else if (stage == 15) {
                check(tick <= mapDeadline, "Manual spectator TP did not reach the underground control");
                if (mc.player.isSpectator() && mc.player.getBlockY() == -1302) {
                    result.setProperty("underground_y", Integer.toString(mc.player.getBlockY()));
                    mc.player.connection.sendCommand("geolab surface");
                    stage = 16;
                }
            } else if (stage == 16) {
                check(tick <= mapDeadline, "In-place spectator recovery failed: " + mc.player.position());
                if (mc.player.distanceToSqr(view.peakX()+0.5, view.peakY()+2, view.peakZ()+0.5) < 0.01) {
                    result.setProperty("recovered_y", Integer.toString(mc.player.getBlockY()));
                    mc.player.connection.sendCommand("gamemode creative");
                    stage = 17;
                }
            } else if (stage == 17) {
                check(tick <= mapDeadline, "Creative mode did not resume");
                if (mc.player.isCreative()) stage = 10;
            } else if (stage == 10 && screenshotComplete && surveyIndex < (valleySurvey ? 7 : 4)) {
                surveyIndex++;
                if (surveyIndex <= 3) pressSurveyKey(mc);
                screenshotComplete = false;
                targetFrames = 0;
                int index = surveyIndex;
                flightToStation = mc.getSingleplayerServer().submit(() -> orbit(mc, index));
            } else if (stage == 10 && flightToStation != null && flightToStation.isDone()) {
                station = flightToStation.join();
                flightToStation = null;
                surveyReadyAt = System.nanoTime() + ((oceanic || monsoon) && surveyIndex>=5 ? 8_000_000_000L : 2_500_000_000L);
                result.setProperty("survey_camera_" + surveyIndex, station.cameraX() + "," + station.cameraY() + "," + station.cameraZ());
            } else if (stage == 10 && tick >= nextButtonTick && screenshotComplete && crownFrames >= 20) {
                check(Math.abs(mc.player.getY() - view.cameraY()) < 4.0, "Camera fell before observation");
                checkDistances(mc);
                flightStartX = mc.player.getX();
                flightStartZ = mc.player.getZ();
                gcCount = totalGc(false);
                gcMillis = totalGc(true);
                flightStarted = System.nanoTime();
                flightStartHeap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed();
                lastFrame = 0;
                mc.player.setYRot(view.yaw() + 180.0f);
                mc.player.setXRot(0.0f);
                scriptedInput.forward = true;
                stage = 11;
                LOG.info("GEOLAB_V6_CLIENT_FLIGHT_STARTED camera={},{},{} yaw={} pitch={} neighborhood_frames={} exact_summit_frames={}",
                        mc.player.getX(), mc.player.getY(), mc.player.getZ(), mc.player.getYRot(), mc.player.getXRot(), crownFrames, exactSummitFrames);
            } else if (stage == 11) {
                flownMetres = Math.hypot(mc.player.getX() - flightStartX, mc.player.getZ() - flightStartZ);
                if (System.nanoTime() - flightStarted >= flightDuration) {
                    scriptedInput.forward = false;
                    stage = 12;
                    check(flownMetres >= 90, "The creative-flight input did not move the player far enough");
                    check(frameSamples >= 100, "Insufficient rendered frames during flight");
                    finish(mc);
                }
            }
            if (mc.level != null) {
                peakHeap = Math.max(peakHeap, ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed());
                clientChunks = Math.max(clientChunks, mc.level.getChunkSource().getLoadedChunksCount());
            }
            if (stage == 10 && tick > nextButtonTick + 1600)
                throw new IllegalStateException("Summit observation timed out; rendered_frames=" + frames
                        + ", neighborhood_frames=" + crownFrames + ", exact_summit_frames=" + exactSummitFrames);
        } catch (Throwable failure) {
            fail(mc, failure);
        }
    }

    private static void pressSurveyKey(Minecraft mc) throws ReflectiveOperationException {
        var input = net.minecraft.client.KeyboardHandler.class.getDeclaredMethod("keyPress", long.class, int.class, KeyEvent.class);
        input.setAccessible(true);
        var key = new KeyEvent(org.lwjgl.glfw.GLFW.GLFW_KEY_G, 0, 0);
        input.invoke(mc.keyboardHandler, mc.getWindow().handle(), 1, key);
        input.invoke(mc.keyboardHandler, mc.getWindow().handle(), 0, key);
    }

    // Exercise the installed map's real formatter and sendCommand call, with no compile-time dependency.
    private static void mapTeleport(int x, int y, int z, boolean dimension) throws ReflectiveOperationException {
        var session = Class.forName("xaero.map.WorldMapSession").getMethod("getCurrentSession").invoke(null);
        var processor = session.getClass().getMethod("getMapProcessor").invoke(session);
        var world = processor.getClass().getMethod("getMapWorld").invoke(processor);
        var type = Class.forName("xaero.map.teleport.MapTeleporter");
        var method = type.getMethod("teleport", Screen.class, Class.forName("xaero.map.world.MapWorld"),
                int.class, int.class, int.class, net.minecraft.resources.ResourceKey.class);
        method.invoke(type.getConstructor().newInstance(), null, world, x, y, z,
                dimension ? net.minecraft.world.level.Level.OVERWORLD : null);
    }

    private Viewpoint prepare(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        var level = server.overworld();
        check(level.getChunkSource().getGenerator() instanceof V6ChunkGenerator, "Integrated server does not use V6");
        var generator = (V6ChunkGenerator) level.getChunkSource().getGenerator();
        var engine = generator.pipelineEngine().orElseThrow();
        check(engine.identity().usesRevisedTerrain(), "Expected revised terrain identity");
        check(engine.identity().worldSeed() == seed, "Wrong world seed");
        check(level.getHeight() == 8192 && level.getMinY() == -2048, "Wrong native world container");
        var selected = V6ScenicSpawn.findAerial(engine, 0, 0, () -> false).orElseThrow();
        // Revisit the original monolith regardless of how the player-facing search ranks it.
        station = seed == 73L && !engine.identity().usesRegionalLandforms() ? new V6ScenicSpawn.AerialView(303, 2968, -303,
                engine.projectColumn(223, -303)) : selected;
        if (monsoon) {
            var crest=engine.projectColumn(335,-814);
            int cameraY=Math.max(crest.topY()+32,engine.projectColumn(260,-770).topY()+16);
            station=new V6ScenicSpawn.AerialView(260,cameraY,-770,crest);
        }
        int px = station.summit().worldX();
        int pz = station.summit().worldZ();
        int peakY = station.summit().topY();
        int minimum = peakY;
        int maximum = peakY;
        for (int z = pz - 384; z <= pz + 384; z += 48) {
            for (int x = px - 384; x <= px + 384; x += 48) {
                int y = engine.projectColumn(x, z).topY();
                minimum = Math.min(minimum, y);
                maximum = Math.max(maximum, y);
            }
        }
        check(maximum - minimum >= 600, "Local player area lacks a mountain silhouette");
        var chunk = level.getChunk(px >> 4, pz >> 4);
        check(chunk.getHeight(Heightmap.Types.WORLD_SURFACE, px & 15, pz & 15) == peakY, "Native summit height disagrees with V6");
        check(!chunk.getBlockState(new BlockPos(px, peakY, pz)).isAir(), "Native summit is air");
        double cameraX = station.cameraX() + 0.5;
        double cameraZ = station.cameraZ() + 0.5;
        double cameraY = station.cameraY();
        int cameraGroundY = engine.projectColumn(station.cameraX(), station.cameraZ()).topY();
        check(cameraY >= cameraGroundY + 6, "Unsafe observation station");
        var terrainProfile = new StringBuilder("bearing_deg\tdistance_m\tsurface_y\tsituation\n");
        for (int bearing = 0; bearing < 360; bearing += 45) {
            double angle = Math.toRadians(bearing);
            for (int radius = 0; radius <= 512; radius += 32) {
                int sx = px + (int) Math.round(Math.cos(angle) * radius);
                int sz = pz + (int) Math.round(Math.sin(angle) * radius);
                var sample = engine.projectColumn(sx, sz);
                terrainProfile.append(bearing).append('\t').append(radius).append('\t')
                        .append(sample.topY()).append('\t').append(sample.situationId()).append('\n');
            }
        }
        try {
            Files.writeString(root.resolve("terrain-profile.csv"), terrainProfile.toString());
        } catch (IOException failure) {
            throw new java.io.UncheckedIOException(failure);
        }
        float yaw = station.yaw();
        float pitch = station.pitch();
        var player = server.getPlayerList().getPlayers().getFirst();
        player.setGameMode(GameType.CREATIVE);
        var moved = com.geolab.GeoLabCommands.teleportToV6Skyline(player, station);
        check(moved.moved(), "Could not enter the camera station: " + moved.message());
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "time set day");
        server.setWeatherParameters(60000, 0, false, false);
        return new Viewpoint(px, peakY, pz, cameraGroundY, cameraX, cameraY, cameraZ, yaw, pitch, maximum - minimum,
                engine.identity().generationIdentity());
    }

    private V6ScenicSpawn.AerialView orbit(Minecraft mc, int index) {
        var server = mc.getSingleplayerServer();
        var generator = (V6ChunkGenerator) server.overworld().getChunkSource().getGenerator();
        var engine = generator.pipelineEngine().orElseThrow();
        var summit = engine.projectColumn(view.peakX(), view.peakZ());
        double angle = Math.atan2(view.cameraZ() - 0.5 - view.peakZ(), view.cameraX() - 0.5 - view.peakX())
                + index * Math.PI / 2;
        int x = view.peakX() + (int) Math.round(80 * Math.cos(angle));
        int z = view.peakZ() + (int) Math.round(80 * Math.sin(angle));
        int y = Math.max(summit.topY() + 12 * (index - 1), engine.projectColumn(x, z).topY() + 12);
        var target = index == 4 || index == 7 ? new V6ScenicSpawn.AerialView((int) Math.floor(view.cameraX()), (int) view.cameraY(),
                (int) Math.floor(view.cameraZ()), summit) : new V6ScenicSpawn.AerialView(x, y, z, summit);
        if (index == 5 || index == 6) {
            check(seed == (monsoon ? 4293595612900914243L : oceanic ? -3788939384591287680L : 73L),
                    "Unexpected survey seed");
            String landform = index == 5 ? "/parabolic_u_trough" : "/terminal_and_recessional_moraine_loops";
            int[] nominal = index == 5 ? new int[] {575, -303} : new int[] {-49, -31};
            var located = monsoon ? (index==5 ? engine.projectColumn(69,-670) : engine.projectColumn(335,-814))
                    : oceanic ? (index==5 ? engine.projectColumn(-91,48) : engine.projectColumn(2116,3893))
                    : findSurveyLandform(engine, nominal[0], nominal[1], landform);
            if (oceanic) check(index==5 ? located.situationId().endsWith("/braided_channel")
                    && located.hasFlowingWater() : located.hasStandingWater(), "Surveyed water lost");
            if (monsoon) check(index==5 ? located.hasFlowingWater()
                    : located.situationId().endsWith("knife_edged_arete") && located.groundCover()==V6ColumnProfile.Cover.NONE,
                    "Lost creek or exposed ridge");
            int tx = located.worldX();
            int tz = located.worldZ();
            var ground = located;
            int cx = tx + (monsoon ? 9 : index == 5 ? -12 : -32);
            int cz = tz + (monsoon ? (index==5 ? 31 : 37) : index == 5 ? 48 : 32);
            int cy = Math.max(engine.projectColumn(cx, cz).topY() + 14, ground.topY() + (oceanic ? 65 : monsoon ? 43 : 32));
            var chunk = server.overworld().getChunk(tx >> 4, tz >> 4);
            check(chunk.getHeight(Heightmap.Types.WORLD_SURFACE, tx & 15, tz & 15) == ground.topY(),
                    "Native valley floor mismatch");
            target = new V6ScenicSpawn.AerialView(cx, cy, cz, ground);
            result.setProperty("survey_target_" + index, ground.situationId() + "@" + tx + "," + ground.topY() + "," + tz);
        }
        var move = com.geolab.GeoLabCommands.teleportToV6Skyline(server.getPlayerList().getPlayers().getFirst(), target);
        check(move.moved(), "Survey station is obstructed: " + move.message());
        return target;
    }

    private static V6ColumnProfile findSurveyLandform(V6PipelineEngine engine, int originX, int originZ,
                                                       String situationSuffix) {
        V6ColumnProfile best = null;
        long bestDistanceSquared = Long.MAX_VALUE;
        for (int dz = -384; dz <= 384; dz += 32) {
            for (int dx = -384; dx <= 384; dx += 32) {
                long distanceSquared = (long) dx * dx + (long) dz * dz;
                if (distanceSquared >= bestDistanceSquared) continue;
                int x = originX + dx;
                int z = originZ + dz;
                var domain = engine.situationDomainForBlock(x, z);
                var candidate = domain.synthesizeColumnAt(x, z);
                if (!candidate.situationId().endsWith(situationSuffix)) continue;
                best = candidate;
                bestDistanceSquared = distanceSquared;
            }
        }
        check(best != null, "No survey " + situationSuffix + " found near the reference station");
        return best;
    }

    private void afterLevel(RenderLevelStageEvent.AfterLevel event) {
        if (stage != 10 || view == null) return;
        try {
            int count = 0;
            boolean visible = false;
            boolean exact = false;
            for (var section : event.getRenderableSections()) {
                count++;
                var origin = section.getRenderOrigin();
                if (!section.isEmpty()) {
                    renderedMinY = Math.min(renderedMinY, origin.getY());
                    renderedMaxY = Math.max(renderedMaxY, origin.getY());
                    var target = station.summit();
                    if ((origin.getX() >> 4) == (target.worldX() >> 4) && (origin.getY() >> 4) == (target.topY() >> 4)
                            && (origin.getZ() >> 4) == (target.worldZ() >> 4)) exact = true;
                    if (Math.abs(origin.getX() - view.peakX()) <= 64
                            && Math.abs(origin.getY() - view.peakY()) <= 96
                            && Math.abs(origin.getZ() - view.peakZ()) <= 64) visible = true;
                }
            }
            visibleSections = Math.max(visibleSections, count);
            if (visible) crownFrames++;
            if (exact && surveyIndex <= 4) exactSummitFrames++;
            var camera = Minecraft.getInstance().player;
            boolean arrived = flightToStation == null && camera != null
                    && camera.distanceToSqr(station.cameraX() + 0.5, station.cameraY(), station.cameraZ() + 0.5) < 1;
            targetFrames = exact && arrived ? targetFrames + 1 : 0;
        } catch (Throwable failure) { fail(Minecraft.getInstance(), failure); }
    }

    private void afterFrame(RenderFrameEvent.Post event) {
        if (stage == 10 && Minecraft.getInstance().gui.screen() == null) {
            frames++;
            if (!captureStarted && frames >= 600 && targetFrames >= 20) capture(Minecraft.getInstance());
            else if (surveyIndex > 0 && !screenshotComplete && targetFrames >= 30 && System.nanoTime() >= surveyReadyAt)
                capture(Minecraft.getInstance());
            if (frames % 600 == 0) LOG.info("GEOLAB_V6_CLIENT_OBSERVATION frames={} visible_sections={} neighborhood_frames={} exact_summit_frames={}",
                    frames, visibleSections, crownFrames, exactSummitFrames);
            return;
        }
        if (stage != 11) return;
        long now = System.nanoTime();
        var reason = Minecraft.getInstance().getFramerateLimitTracker().getThrottleReason();
        throttleFrames.merge(reason.name(), 1, Integer::sum);
        boolean unthrottled = reason == com.mojang.blaze3d.platform.FramerateLimitTracker.FramerateThrottleReason.NONE;
        if (lastFrame != 0 && frameSamples < frameNanos.length) frameNanos[frameSamples++] = now - lastFrame;
        if (lastFrame != 0 && unthrottled && previousFrameUnthrottled
                && unthrottledSamples < unthrottledFrameNanos.length)
            unthrottledFrameNanos[unthrottledSamples++] = now - lastFrame;
        previousFrameUnthrottled = unthrottled;
        lastFrame = now;
    }

    private void capture(Minecraft mc) {
        if (capturePending) return;
        if ((oceanic || monsoon) && (surveyIndex==5 || surveyIndex==6)) {
            var column = station.summit();
            for (int dx=-2;dx<=2;dx++) for (int dz=-2;dz<=2;dz++)
                if (!mc.level.hasChunk((column.worldX()>>4)+dx,(column.worldZ()>>4)+dz)) return;
        }
        boolean survey = surveyIndex <= 2;
        if (surveyIndex <= 3) {
            int mode = com.geolab.client.gui.FieldSurveyHud.displayMode();
            check(mode == (surveyIndex + 1) % 3, "G did not change survey mode exactly once: " + mode);
            result.setProperty("survey_mode_" + surveyIndex, Integer.toString(mode));
        }
        if (mc.gui.hud.isHidden() == survey) {
            mc.gui.hud.toggle();
            return;
        }
        if (survey) {
            var reading = com.geolab.client.gui.FieldSurveyHud.current();
            if (surveyIndex == 2) {
                check(reading == null, "Survey toggle did not hide readings");
                result.setProperty("survey_hidden", "true");
            } else {
                check(reading != null, "No server response to field survey");
                if (surveyIndex == 0) check(!reading.groundInfo().isBlank() && !reading.sightInfo().isBlank(),
                        "Airborne station must receive both ground and aimed landforms");
                result.setProperty("survey_below_" + surveyIndex, reading.ground());
                result.setProperty("survey_aim_" + surveyIndex, reading.sight());
            }
        }
        captureStarted = true;
        capturePending = true;
        String name = surveyIndex == 0 ? "v6-summit.png" : "v6-survey-" + surveyIndex + ".png";
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, ignored -> {
            try {
                Path image = root.resolve("screenshots").resolve(name);
                check(Files.size(image) > 4096, "Framebuffer capture was empty");
                int edges = terrainEdges(image);
                check(edges >= 180, "Insufficient terrain contrast in " + name + ": edges=" + edges);
                result.setProperty("terrain_edges_" + surveyIndex, Integer.toString(edges));
                String screenshotHash = HexFormat.of().formatHex(
                        MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(image)));
                if (surveyIndex == 0) {
                    result.setProperty("screenshot", root.relativize(image).toString());
                    result.setProperty("screenshot_sha256", screenshotHash);
                } else {
                    result.setProperty("survey_screenshot_sha256_" + surveyIndex, screenshotHash);
                    if (surveyIndex == 4) result.setProperty("survey_screenshots", "4");
                }
                capturePending = false;
                screenshotComplete = true;
            } catch (Throwable failure) {
                capturePending = false;
                screenshotFailure = failure;
            }
        });
    }

    // Exclude the HUD, peripheral fog and sky gradient. Check block-scale contrast in the saved PNG.
    private static int terrainEdges(Path image) throws IOException {
        var pixels = javax.imageio.ImageIO.read(image.toFile());
        check(pixels != null && pixels.getWidth() >= 320 && pixels.getHeight() >= 200, "Invalid framebuffer PNG");
        int edges = 0;
        for (int z = pixels.getHeight() / 4; z < pixels.getHeight() * 9 / 10; z += 4) {
            for (int x = pixels.getWidth() / 4; x < pixels.getWidth() * 3 / 4; x += 4) {
                int green = (pixels.getRGB(x, z) >> 8) & 255;
                int next = (pixels.getRGB(x + 4, z + 4) >> 8) & 255;
                if (Math.abs(green - next) > 16) edges++;
            }
        }
        return edges;
    }

    private void finish(Minecraft mc) throws IOException {
        checkDistances(mc);
        Arrays.sort(frameNanos, 0, frameSamples);
        Arrays.sort(unthrottledFrameNanos, 0, unthrottledSamples);
        result.setProperty("status", "ok");
        result.setProperty("run_id", System.getProperty("geolab.v6ClientRunId"));
        result.setProperty("seed", Long.toString(seed));
        result.setProperty("generation_identity", view.identity());
        result.setProperty("product_sha256", System.getProperty("geolab.v6ClientProductSha"));
        result.setProperty("qa_sha256", System.getProperty("geolab.v6ClientQaSha"));
        result.setProperty("world_height", "8192");
        result.setProperty("sampled_relief_m", Integer.toString(view.sampledRelief()));
        result.setProperty("peak", view.peakX() + "," + view.peakY() + "," + view.peakZ());
        result.setProperty("camera_ground_surface_y", Integer.toString(view.cameraGroundY()));
        result.setProperty("xaero_sha256", xaeroSha);
        result.setProperty("camera_clearance_m", Integer.toString((int) view.cameraY() - view.cameraGroundY()));
        result.setProperty("camera", view.cameraX() + "," + view.cameraY() + "," + view.cameraZ());
        result.setProperty("crown_visible_frames", Integer.toString(crownFrames));
        result.setProperty("exact_summit_visible_frames", Integer.toString(exactSummitFrames));
        result.setProperty("max_visible_sections", Integer.toString(visibleSections));
        result.setProperty("rendered_nonempty_section_y_min", Integer.toString(renderedMinY));
        result.setProperty("rendered_nonempty_section_y_max", Integer.toString(renderedMaxY));
        result.setProperty("flight_metres", String.format(Locale.ROOT, "%.2f", flownMetres));
        result.setProperty("flight_samples", Integer.toString(frameSamples));
        result.setProperty("native_fps_throttle_frames", throttleFrames.toString());
        result.setProperty("unthrottled_frame_samples", Integer.toString(unthrottledSamples));
        result.setProperty("unthrottled_sampled_seconds", String.format(Locale.ROOT, "%.3f",
                Arrays.stream(unthrottledFrameNanos, 0, unthrottledSamples).sum() / 1_000_000_000.0));
        result.setProperty("unthrottled_p50_frame_ms", unthrottledFrameAt(.5));
        result.setProperty("unthrottled_p95_frame_ms", unthrottledFrameAt(.95));
        result.setProperty("unthrottled_p99_frame_ms", unthrottledFrameAt(.99));
        result.setProperty("inactivity_fps_limit", mc.options.inactivityFpsLimit().get().getSerializedName());
        result.setProperty("flight_duration_s", String.format(Locale.ROOT, "%.3f", (System.nanoTime() - flightStarted) / 1_000_000_000.0));
        result.setProperty("flight_p50_frame_ms", frameAt(.5));
        result.setProperty("flight_p95_frame_ms", frameAt(.95));
        result.setProperty("flight_p99_frame_ms", frameAt(.99));
        result.setProperty("flight_max_frame_ms", frameAt(1));
        result.setProperty("peak_heap_bytes", Long.toString(peakHeap));
        result.setProperty("flight_start_heap_bytes", Long.toString(flightStartHeap));
        result.setProperty("flight_end_heap_bytes", Long.toString(ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed()));
        result.setProperty("max_heap_bytes", Long.toString(Runtime.getRuntime().maxMemory()));
        result.setProperty("max_client_chunks", Integer.toString(clientChunks));
        result.setProperty("requested_render_distance", Integer.toString(mc.options.renderDistance().get()));
        result.setProperty("effective_render_distance", Integer.toString(mc.options.getEffectiveRenderDistance()));
        result.setProperty("requested_simulation_distance", Integer.toString(mc.options.simulationDistance().get()));
        result.setProperty("integrated_view_distance", Integer.toString(mc.getSingleplayerServer().getPlayerList().getViewDistance()));
        result.setProperty("integrated_simulation_distance", Integer.toString(mc.getSingleplayerServer().getPlayerList().getSimulationDistance()));
        result.setProperty("expected_distance_cap", Integer.toString(expectedDistanceCap));
        result.setProperty("flight_gc_collections", Long.toString(totalGc(false) - gcCount));
        result.setProperty("garbage_collectors", ManagementFactory.getGarbageCollectorMXBeans().stream()
                .map(bean -> bean.getName()).collect(java.util.stream.Collectors.joining(",")));
        result.setProperty("flight_gc_ms", Long.toString(totalGc(true) - gcMillis));
        result.setProperty("server_average_mspt", String.format(Locale.ROOT, "%.3f", mc.getSingleplayerServer().getAverageTickTimeNanos() / 1_000_000.0));
        result.setProperty("distant_horizons", expectDistantHorizons ? "present" : "absent");
        result.setProperty("dh_guard_active", Boolean.toString(V6DistantHorizonsCompatibility.active()));
        result.setProperty("dh_sha256", System.getProperty("geolab.v6ClientDhSha", "absent"));
        try (var out = Files.newOutputStream(root.resolve("client.properties"), StandardOpenOption.CREATE_NEW)) {
            result.store(out, "Native V6 client observation and short-flight measurements");
        }
        LOG.info("GEOLAB_V6_CLIENT_OK run_id={} flight_metres={} frame_samples={} p95_ms={} peak_heap_bytes={}",
                System.getProperty("geolab.v6ClientRunId"), flownMetres, frameSamples, frameAt(.95), peakHeap);
        stage = -1;
        mc.stop();
    }

    private String frameAt(double fraction) {
        return String.format(Locale.ROOT, "%.3f", frameNanos[Math.max(0, Math.min(frameSamples - 1,
                (int) Math.ceil(frameSamples * fraction) - 1))] / 1_000_000.0);
    }

    private String unthrottledFrameAt(double fraction) {
        if (unthrottledSamples == 0) return "unavailable";
        return String.format(Locale.ROOT, "%.3f", unthrottledFrameNanos[Math.max(0,
                Math.min(unthrottledSamples - 1, (int) Math.ceil(unthrottledSamples * fraction) - 1))] / 1_000_000.0);
    }

    private void checkDistances(Minecraft mc) {
        int expectedView = Math.min(requestedRenderDistance, expectedDistanceCap);
        int expectedSimulation = Math.min(requestedSimulationDistance, expectedDistanceCap);
        check(mc.options.renderDistance().get() == requestedRenderDistance, "The requested render-distance option was changed");
        check(mc.options.simulationDistance().get() == requestedSimulationDistance, "The requested simulation-distance option was changed");
        check(mc.options.getEffectiveRenderDistance() == expectedView, "The client did not receive the capped server render distance");
        check(mc.getSingleplayerServer().getPlayerList().getViewDistance() == expectedView, "The integrated view-distance cap is inactive");
        check(mc.getSingleplayerServer().getPlayerList().getSimulationDistance() == expectedSimulation, "The integrated simulation-distance cap is inactive");
        check(ModList.get().isLoaded("distanthorizons") == expectDistantHorizons, "Unexpected Distant Horizons installation state");
        check(V6DistantHorizonsCompatibility.active() == expectDistantHorizons, "Unexpected Distant Horizons compatibility-guard state");
    }

    private static long totalGc(boolean time) {
        return ManagementFactory.getGarbageCollectorMXBeans().stream()
                .mapToLong(bean -> Math.max(0, time ? bean.getCollectionTime() : bean.getCollectionCount())).sum();
    }

    private static Button buttonContaining(Screen screen, String text) {
        return screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(button -> button.getMessage().getString().contains(text)).findFirst().orElseThrow();
    }

    private void fail(Minecraft mc, Throwable failure) {
        if (stage < 0) return;
        LOG.error("GEOLAB_V6_CLIENT_FAILED stage={}", stage, failure);
        try { Files.writeString(root.resolve("client-failure.txt"), failure.toString(), StandardOpenOption.CREATE_NEW); }
        catch (IOException ignored) {}
        scriptedInput.forward = false;
        stage = -1;
        mc.stop();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }

    private static final class ScriptedInput extends ClientInput {
        boolean forward;

        @Override
        public void tick() {
            keyPresses = forward ? new Input(true, false, false, false, false, false, true) : Input.EMPTY;
            moveVector = forward ? new Vec2(0, 1) : Vec2.ZERO;
        }
    }
}
