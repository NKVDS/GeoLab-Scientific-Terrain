package com.geolab.worldgen;

import com.geolab.GeoLab;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.minecraft.world.level.material.Fluids;

import static com.geolab.worldgen.AlpineRegionPlanner.*;

/** Opt-in development audit: checks generated blocks, not only analytic samples. */
public final class AlpineRuntimeAudit {
    private AlpineRuntimeAudit() {}
    private record WaterProbe(ServerLevel level, BlockPos pos) {}
    private static final java.util.List<WaterProbe> probes = new java.util.ArrayList<>();
    private static net.minecraft.server.MinecraftServer activeServer;
    private static int ticks;
    private record ForcedChunk(ServerLevel level, int x, int z) {}
    private static final java.util.Map<WaterProbe, SeepageNetwork.Fill> fillExpected = new java.util.LinkedHashMap<>();
    private static final java.util.Set<String> fillRegions = new java.util.HashSet<>();
    private static final java.util.Set<ForcedChunk> fillChunks = new java.util.HashSet<>();

    public static void onStarted(ServerStartedEvent event) {
        if (!Boolean.getBoolean("geolab.runtimeAudit")) return;
        try {
            probes.clear();
            fillExpected.clear(); fillRegions.clear(); fillChunks.clear();
            String codeSource = GeoLab.class.getProtectionDomain().getCodeSource().getLocation().toString();
            GeoLab.LOGGER.info("GEOLAB_LOADED_CODE_SOURCE {}", codeSource);
            if (Boolean.getBoolean("geolab.requirePackagedJar")) require(codeSource.contains(".jar"), "audit is not running the packaged JAR");
            int inspected = 0;
            for (ServerLevel level : event.getServer().getAllLevels()) {
                if (auditLevel(level)) inspected++;
            }
            require(inspected >= 6, "all independent profiles must be present in the QA datapack");
            GeoLab.LOGGER.info("GEOLAB_STATIC_WORLD_AUDIT_OK inspected_dimensions={}", inspected);
            if (!fillExpected.isEmpty()) summarizeFill("generated");
            require(probes.size() >= 10, "insufficient live-fluid probes");
            for (WaterProbe probe : probes) {
                int cx = Math.floorDiv(probe.pos().getX(), 16), cz = Math.floorDiv(probe.pos().getZ(), 16);
                probe.level().setChunkForced(cx, cz, true);
                // Remove one underwater voxel inside the isolated test world.
                // Refill proves scheduled fluid updates actually ran, not just
                // that an untouched initial source block survived 200 ticks.
                probe.level().setBlockAndUpdate(probe.pos(), Blocks.AIR.defaultBlockState());
                for (net.minecraft.core.Direction direction : net.minecraft.core.Direction.values()) {
                    BlockPos adjacent = probe.pos().relative(direction);
                    probe.level().scheduleTick(adjacent, Fluids.WATER, 1);
                }
            }
            ticks = 0;
            activeServer = event.getServer();
        } catch (Throwable failure) {
            GeoLab.LOGGER.error("GEOLAB_WORLD_AUDIT_FAILED", failure);
            event.getServer().halt(false);
            throw new IllegalStateException("GeoLab generated-world audit failed", failure);
        }
    }

    public static void onTick(ServerTickEvent.Post event) {
        int requiredTicks = Math.max(200, Math.min(2400, Integer.getInteger("geolab.auditTicks", 200)));
        if (event.getServer() != activeServer || ++ticks < requiredTicks) return;
        try {
            for (WaterProbe probe : probes) {
                var state=probe.level().getBlockState(probe.pos());
                require(state.is(Blocks.WATER), "planned water changed after live ticks: " + probe.pos() + " actual=" + state);
            }
            GeoLab.LOGGER.info("GEOLAB_LIVE_FLUID_AUDIT_OK ticks={} refilled_probes={} frozen_surface_probes=0", ticks, probes.size());
            if (!fillExpected.isEmpty()) require(summarizeFill("after_" + ticks + "_ticks") == 0, "planned water voxels are missing");
            GeoLab.LOGGER.info("GEOLAB_WORLD_AUDIT_OK inspected_dimensions=6 live_fluid_ticks={}", ticks);
        } catch (Throwable failure) {
            GeoLab.LOGGER.error("GEOLAB_WORLD_AUDIT_FAILED", failure);
            throw new IllegalStateException("live fluid audit failed", failure);
        } finally {
            for (WaterProbe probe : probes) probe.level().setChunkForced(Math.floorDiv(probe.pos().getX(), 16), Math.floorDiv(probe.pos().getZ(), 16), false);
            probes.clear();
            for (ForcedChunk chunk : fillChunks) chunk.level().setChunkForced(chunk.x(), chunk.z(), false);
            fillExpected.clear(); fillRegions.clear(); fillChunks.clear();
            activeServer = null;
            event.getServer().halt(false);
        }
    }

    private static boolean auditLevel(ServerLevel level) throws java.io.IOException {
        HornPeakDensityFunction[] found = new HornPeakDensityFunction[1];
        level.getChunkSource().randomState().router().finalDensity().mapAll(new DensityFunction.Visitor() {
            @Override public DensityFunction apply(DensityFunction f) {
                if (f instanceof HornPeakDensityFunction h) found[0] = h;
                return f;
            }
        });
            if (found[0] == null) return false; // unchanged Nether and End
            require(found[0].terrain() != null, "custom seeded density missing");
            var density = found[0];
            require(density.regionalSeed().orElseThrow().noise() != null, "noise visitor never bound world seed");
            int lakes = 0, columns = 0, ice = 0, openRoutes = 0, coveredRoutes = 0, exposureChecks = 0;
            java.util.EnumSet<Variant> variants = java.util.EnumSet.noneOf(Variant.class);
            for (int rx = -10; rx <= 10; rx++) for (int rz = -10; rz <= 10; rz++) {
                Plan plan = density.terrain().planner().plan(rx, rz);
                require(validate(plan).isEmpty(), "runtime region rejected");
                if (exposureChecks < 2 && !plan.events(Kind.LAKE_BASIN).isEmpty()) {
                    for (var exposure : density.terrain().network(plan).exposures()) {
                        for (var v : exposure.surfaceWater()) {
                            level.getChunk(Math.floorDiv(v.x(),16), Math.floorDiv(v.z(),16));
                            require(level.getBlockState(new BlockPos(v.x(),v.y(),v.z())).is(Blocks.WATER), "surface emergence missing");
                        }
                        for (var v : exposure.mouths()) {
                            level.getChunk(Math.floorDiv(v.x(),16), Math.floorDiv(v.z(),16));
                            require(level.getBlockState(new BlockPos(v.x(),v.y(),v.z())).is(Blocks.WATER), "surface/underground interface sealed");
                        }
                        var s=exposure.spring(); var t=exposure.sink();
                        if (Boolean.getBoolean("geolab.auditAllWater")) {
                            var cells = new java.util.ArrayList<>(exposure.surfaceWater());
                            cells.addAll(exposure.mouths());
                            for (var v : cells) {
                                ForcedChunk chunk = new ForcedChunk(level, Math.floorDiv(v.x(),16), Math.floorDiv(v.z(),16));
                                if (fillChunks.add(chunk)) level.setChunkForced(chunk.x(),chunk.z(),true);
                                fillExpected.put(new WaterProbe(level,new BlockPos(v.x(),v.y(),v.z())),SeepageNetwork.Fill.WATER);
                            }
                        }
                        addProbe(level,new BlockPos(s.x(),s.y(),s.z()));
                        addProbe(level,new BlockPos(t.x(),t.y(),t.z()));
                        GeoLab.LOGGER.info("GEOLAB_EXPOSURE_SAMPLE profile={} cells={} spring={} sink={} feed={} return={}", density.profile(), exposure.surfaceWater().size(), s, t, exposure.feed(), exposure.returnPoint());
                        exposureChecks++;
                        if (exposureChecks==2)break;
                    }
                }
                for (Event route : plan.events()) {
                    if (route.kind() == Kind.SEEPAGE_LINK && openRoutes < 2) {
                        checkRoute(level, density, route); openRoutes++;
                    } else if (route.kind() == Kind.DEBRIS_SEEPAGE_LINK && coveredRoutes < 2) {
                        checkRoute(level, density, route); coveredRoutes++;
                    }
                }
                if (variants.add(plan.variant())) {
                    Event crest = plan.events(Kind.CREST).getFirst();
                    int x = (int)Math.round(crest.start().x()), z = (int)Math.round(crest.start().z());
                    checkColumn(level, density, x, z); columns++;
                }
                if (lakes < 12) for (Event lake : plan.events(Kind.LAKE_BASIN)) {
                    int x = (int)Math.round(lake.start().x()), z = (int)Math.round(lake.start().z());
                    level.getChunk(Math.floorDiv(x, 16), Math.floorDiv(z, 16));
                    var column = density.column(x, z);
                    int waterY = (int)Math.floor(column.waterLevel()) - 2;
                    BlockPos waterPos = new BlockPos(x, waterY, z);
                    require(level.getBlockState(waterPos).is(Blocks.WATER), "lake missing water at " + waterPos);
                    if (lakes < 2) addProbe(level, waterPos);
                    BlockPos bedPos = new BlockPos(x, (int)Math.floor(column.surface()) - 1, z);
                    require(!level.getBlockState(bedPos).isAir() && level.getBlockState(bedPos).getFluidState().isEmpty(), "lake bed missing at " + bedPos);
                    int scanX = x + (int)(lake.width() * 0.85 * Math.cos(plan.heading()));
                    int scanZ = z + (int)(lake.width() * 0.85 * Math.sin(plan.heading()));
                    level.getChunk(Math.floorDiv(scanX, 16), Math.floorDiv(scanZ, 16));
                    if (level.getBlockState(new BlockPos(scanX, (int)Math.floor(column.waterLevel()) - 1, scanZ)).is(Blocks.ICE)) ice++;
                    GeoLab.LOGGER.info("GEOLAB_LAKE_SAMPLE variant={} x={} z={} water={} bed={} depth={}",
                        plan.variant(), x, z, column.waterLevel(), column.surface(), column.waterLevel() - column.surface());
                    lakes++;
                }
            }
            boolean composite = density.profile().equals("typical_landscape");
            boolean wetProfile = composite || density.profile().equals("cirque_lake");
            require(variants.size() == (composite ? Variant.values().length : 4), "insufficient variant coverage " + density.profile());
            require(!wetProfile || (lakes >= 10 && openRoutes >= 2 && coveredRoutes >= 2), "insufficient water-route coverage");
            require(!wetProfile || exposureChecks > 0, "natural surface exposure never realized in wet profile");
            if (composite) exportHeightfield(density);
            GeoLab.LOGGER.info("GEOLAB_PROFILE_AUDIT_OK profile={} seed={} variants={} crest_columns={} lakes={} sampled_ice={} open_routes={} covered_routes={}",
                density.profile(), level.getSeed(), variants.size(), columns, lakes, ice, openRoutes, coveredRoutes);
            return true;
    }

    private static void checkRoute(ServerLevel level, HornPeakDensityFunction density, Event route) {
        Plan plan = density.terrain().planner().atBlock((int)route.start().x(), (int)route.start().z());
        if (Boolean.getBoolean("geolab.auditAllWater") && fillRegions.add(level.dimension() + ":" + plan.key())) {
            for (var column : density.terrain().network(plan).columns().entrySet()) {
                var key = column.getKey();
                ForcedChunk chunk = new ForcedChunk(level, Math.floorDiv(key.x(), 16), Math.floorDiv(key.z(), 16));
                if (fillChunks.add(chunk)) level.setChunkForced(chunk.x(), chunk.z(), true);
                for (var span : column.getValue()) for (int y = span.minY(); y <= span.maxY(); y++)
                    fillExpected.put(new WaterProbe(level, new BlockPos(key.x(), y, key.z())), span.fill());
            }
        }
        var link = density.terrain().network(plan).links().stream().filter(l -> l.eventId() == route.id()).findFirst().orElseThrow();
        int samples = 0, airSamples = 0;
        require(link.branches().stream().filter(b -> !b.crossConnection()).count() == 4, "missing fine seepage branches");
        for (var branch : link.branches()) {
            var voxels = branch.voxels();
            SeepageNetwork.requireFaceConnected(voxels);
            int step = Math.max(1, voxels.size() / 40);
            for (int i = 0; i < voxels.size(); i += step) {
                var v = voxels.get(i);
                level.getChunk(Math.floorDiv(v.x(), 16), Math.floorDiv(v.z(), 16));
                BlockPos water = new BlockPos(v.x(), v.y(), v.z());
                require(level.getBlockState(water).is(Blocks.WATER), "blocked actual seepage connection at " + water);
                samples++;
                var column = density.column(v.x(), v.z());
                for (var span : column.passages()) {
                    if (span.fill() != SeepageNetwork.Fill.AIR) continue;
                    BlockPos air = new BlockPos(v.x(), span.maxY(), v.z());
                    require(level.getBlockState(air).isAir(), "collapsed void missing air at " + air);
                    airSamples++;
                }
            }
            if (!branch.crossConnection()) {
                var v = voxels.get(voxels.size() / 2);
                addProbe(level, new BlockPos(v.x(), v.y(), v.z()));
            }
        }
        GeoLab.LOGGER.info("GEOLAB_SEEPAGE_SAMPLE style={} branches={} chambers={} water_samples={} air_samples={} inlet={} outlet={}",
            link.style(), link.branches().size(), link.chambers(), samples, airSamples,
            link.branches().getFirst().voxels().getFirst(), link.branches().getFirst().voxels().getLast());
    }

    /** Diagnostic heightfield, explicitly not a game screenshot. */
    private static void exportHeightfield(HornPeakDensityFunction density) throws java.io.IOException {
        java.nio.file.Path directory = java.nio.file.Path.of("audit");
        java.nio.file.Files.createDirectories(directory);
        try (var out = java.nio.file.Files.newBufferedWriter(directory.resolve("heightfield.csv"))) {
            out.write("x,z,height,water\n");
            for (int z = -768; z < 768; z += 4) for (int x = -768; x < 768; x += 4) {
                var c = density.column(x, z);
                out.write(x + "," + z + "," + c.surface() + "," + c.waterLevel() + "\n");
            }
        }
    }

    private static void checkColumn(ServerLevel level, HornPeakDensityFunction density, int x, int z) {
        level.getChunk(Math.floorDiv(x, 16), Math.floorDiv(z, 16));
        var column = density.column(x, z);
        int surface = (int)Math.floor(column.surface());
        require(!level.getBlockState(new BlockPos(x, surface - 1, z)).isAir(), "crest terrain absent");
        require(level.getBlockState(new BlockPos(x, -64, z)).is(Blocks.BEDROCK), "bedrock feature did not execute");
    }

    private static void addProbe(ServerLevel level, BlockPos pos) {
        WaterProbe probe = new WaterProbe(level, pos);
        if (!probes.contains(probe)) probes.add(probe);
    }

    /** Separates missing water blocks from intentional headspace and vanilla sub-cube water height. */
    private static int summarizeFill(String stage) {
        int plannedWater=0, sources=0, flowing=0, missing=0, ice=0, intentionalAir=0, airFlooded=0, otherAir=0, roofGap=0;
        for (var entry : fillExpected.entrySet()) {
            WaterProbe p = entry.getKey();
            var state = p.level().getBlockState(p.pos());
            if (entry.getValue() == SeepageNetwork.Fill.WATER) {
                plannedWater++;
                if (state.is(Blocks.WATER)) {
                    var fluid = state.getFluidState();
                    if (fluid.isSource()) sources++; else flowing++;
                    var above = p.level().getBlockState(p.pos().above());
                    if (!above.isAir() && above.getFluidState().isEmpty() && fluid.getHeight(p.level(), p.pos()) < 0.999f) roofGap++;
                } else {
                    missing++;
                    if (missing <= 8) GeoLab.LOGGER.error("GEOLAB_MISSING_WATER stage={} dimension={} pos={} actual={}", stage, p.level().dimension(), p.pos(), state);
                }
            } else if (state.isAir()) intentionalAir++;
            else if (state.is(Blocks.WATER)) airFlooded++;
            else otherAir++;
        }
        GeoLab.LOGGER.info("GEOLAB_WATER_FILL_REPORT stage={} regions={} planned_water={} source={} flowing={} ice={} missing={} intentional_air={} air_flooded={} air_other={} under_roof_subcube_water={}",
            stage, fillRegions.size(), plannedWater, sources, flowing, ice, missing, intentionalAir, airFlooded, otherAir, roofGap);
        return missing;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
