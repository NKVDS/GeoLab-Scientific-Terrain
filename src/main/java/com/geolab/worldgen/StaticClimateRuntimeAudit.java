package com.geolab.worldgen;

import com.geolab.GeoLab;
import com.geolab.GeoLabCommands;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Opt-in fresh-world regression, never enabled for normal worlds or packaged players. */
public final class StaticClimateRuntimeAudit {
    private record Fixture(ServerLevel level, boolean managed) {}
    private static final List<Fixture> fixtures = new ArrayList<>();
    private static final BlockPos POOL = new BlockPos(3, 313, 3);
    private static final BlockPos BARE = new BlockPos(5, 313, 5);
    private static final BlockPos ICE = new BlockPos(11, 314, 11);
    private static final BlockPos SNOW = new BlockPos(13, 314, 11);
    private static final BlockPos REMOVED = new BlockPos(8, 314, 8);
    private static final BlockPos DARK_SNOW = new BlockPos(5, 313, 3);
    private static MinecraftServer server;
    private static int ticks;

    private StaticClimateRuntimeAudit() {}

    public static void onStarted(ServerStartedEvent event) {
        if (!Boolean.getBoolean("geolab.staticClimateAudit")) return;
        try {
            fixtures.clear();
            ticks = 0;
            require(event.getServer().getWorldData().getLevelName().startsWith("geolab-climate-validation-"),
                    "Refusing to modify a world not explicitly created for climate QA");
            String codeSource = GeoLab.class.getProtectionDomain().getCodeSource().getLocation().toString();
            GeoLab.LOGGER.info("GEOLAB_CLIMATE_CODE_SOURCE {}", codeSource);
            if (Boolean.getBoolean("geolab.requirePackagedJar")) require(codeSource.contains(".jar"), "Expected packaged JAR");
            for (ServerLevel level : event.getServer().getAllLevels()) {
                boolean managed = StaticClimateControl.isManaged(level, POOL);
                boolean control = level.dimension().identifier().toString().equals("geolabqa:climate_control");
                if (!managed && !control) continue;
                if (managed) {
                    HornPeakDensityFunction density = GeoLabCommands.density(level);
                    require(density != null && density.generationRevision() == 3 && density.scientific() != null,
                            "Managed climate fixture must use the current seeded V3 generator: " + level.dimension());
                    require(density.scientific().seed() == level.getSeed(), "Climate fixture seed not bound");
                    GeoLab.LOGGER.info("GEOLAB_CLIMATE_GENERATOR_OK dimension={} profile={} revision=3 seed={}",
                            level.dimension().identifier(), density.profile(), density.scientific().seed());
                }
                level.getChunk(0, 0);
                level.setChunkForced(0, 0, true);
                // Entirely artificial isolated QA platform ABOVE the terrain.
                // Test supports are never added by the production generation code.
                for (int x = 1; x <= 14; x++) for (int z = 1; z <= 14; z++) {
                    level.setBlock(new BlockPos(x, 312, z), Blocks.STONE.defaultBlockState(), 2);
                    for (int y = 313; y < 320; y++) level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                }
                // Stone rim around one source cell makes vanilla edge freezing eligible.
                for (var direction : net.minecraft.core.Direction.Plane.HORIZONTAL)
                    level.setBlock(POOL.relative(direction), Blocks.STONE.defaultBlockState(), 2);
                level.setBlock(POOL, Blocks.WATER.defaultBlockState(), 2);
                level.setBlock(ICE.below(), Blocks.STONE.defaultBlockState(), 2);
                level.setBlock(SNOW.below(), Blocks.STONE.defaultBlockState(), 2);
                level.setBlock(REMOVED.below(), Blocks.STONE.defaultBlockState(), 2);
                level.setBlock(new BlockPos(12, 314, 11), Blocks.GLOWSTONE.defaultBlockState(), 2);
                level.setBlock(ICE, Blocks.ICE.defaultBlockState(), 2);
                level.setBlock(SNOW, Blocks.SNOW.defaultBlockState(), 2);
                level.setBlock(DARK_SNOW, Blocks.SNOW.defaultBlockState(), 2);
                level.setBlock(REMOVED, Blocks.SNOW.defaultBlockState(), 2);
                level.setBlock(REMOVED, Blocks.AIR.defaultBlockState(), 2);
                fixtures.add(new Fixture(level, managed));
            }
            require(fixtures.stream().filter(Fixture::managed).count() == 6, "Need all six managed biomes");
            require(fixtures.stream().filter(f -> !f.managed).count() == 1, "Need one cold vanilla control biome");
            event.getServer().setWeatherParameters(0, 6000, true, false);
            server = event.getServer();
            GeoLab.LOGGER.info("GEOLAB_CLIMATE_PREPARED fixtures={} weather=forced_rain wait_ticks=220", fixtures.size());
        } catch (Throwable failure) {
            GeoLab.LOGGER.error("GEOLAB_CLIMATE_AUDIT_FAILED", failure);
            event.getServer().halt(false);
        }
    }

    public static void onTick(ServerTickEvent.Post event) {
        if (event.getServer() != server || ++ticks < 220) return;
        try {
            for (Fixture fixture : fixtures) verify(fixture);
            GeoLab.LOGGER.info("GEOLAB_CLIMATE_AUDIT_OK managed_biomes=6 vanilla_controls=1 weather_iterations=1000 elapsed_ticks={}", ticks);
        } catch (Throwable failure) {
            GeoLab.LOGGER.error("GEOLAB_CLIMATE_AUDIT_FAILED", failure);
        } finally {
            for (Fixture fixture : fixtures) fixture.level.setChunkForced(0, 0, false);
            fixtures.clear();
            server = null;
            event.getServer().halt(false);
        }
    }

    private static void verify(Fixture fixture) {
        ServerLevel level = fixture.level;
        Biome biome = level.getBiome(POOL).value();
        require(level.isRaining(), "Rain simulation has not activated in " + level.dimension());
        require(biome.getBaseTemperature() < .15, "Fixture is not actually cold");
        require(level.getBrightness(LightLayer.BLOCK, ICE) > 11, "Ice melting test must really be illuminated");
        require(level.getBrightness(LightLayer.BLOCK, SNOW) > 11, "Snow melting test must really be illuminated");
        if (fixture.managed) {
            require(level.getBlockState(POOL).is(Blocks.WATER), "Natural ticks froze a planned water cell");
            require(level.getBlockState(BARE).isAir(), "Natural ticks added snow to a bare cell");
            require(level.getBlockState(ICE).is(Blocks.ICE), "Natural ticks melted planned ice");
            require(level.getBlockState(SNOW).is(Blocks.SNOW), "Natural ticks melted planned snow");
            require(level.getBlockState(REMOVED).isAir(), "Removed snow was regenerated during natural ticks");
        }
        // Restore controls after natural ticks so explicit vanilla method calls are observed too.
        level.setBlock(POOL, Blocks.WATER.defaultBlockState(), 2);
        level.setBlock(BARE, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(DARK_SNOW, Blocks.SNOW.defaultBlockState(), 2);
        level.setBlock(ICE, Blocks.ICE.defaultBlockState(), 2);
        level.setBlock(SNOW, Blocks.SNOW.defaultBlockState(), 2);

        boolean canFreeze = biome.shouldFreeze(level, POOL);
        boolean canFreezeGeneration = biome.shouldFreeze(level, POOL, false);
        boolean canSnow = biome.shouldSnow(level, BARE);
        require(canFreeze != fixture.managed && canFreezeGeneration != fixture.managed, "Freeze hooks not scoped correctly");
        require(canSnow != fixture.managed, "Snow hook not scoped correctly");
        if (fixture.managed) {
            require(!biome.hasPrecipitation(), "Managed biome still renders precipitation");
            require(biome.getPrecipitationAt(BARE, level.getSeaLevel()) == Biome.Precipitation.NONE, "Snowfall visuals not disabled");
        }
        for (int i = 0; i < 1000; i++) {
            level.tickPrecipitation(POOL);
            level.tickPrecipitation(BARE);
            level.tickPrecipitation(DARK_SNOW);
        }
        BlockState ice = level.getBlockState(ICE), snow = level.getBlockState(SNOW);
        ice.randomTick(level, ICE, RandomSource.create(17));
        snow.randomTick(level, SNOW, RandomSource.create(19));
        if (fixture.managed) {
            require(level.getBlockState(POOL).is(Blocks.WATER), "Unplanned lake ice formed");
            require(level.getBlockState(BARE).isAir(), "Unplanned snow formed");
            require(level.getBlockState(DARK_SNOW).is(Blocks.SNOW)
                    && level.getBlockState(DARK_SNOW).getValue(SnowLayerBlock.LAYERS) == 1, "Planned snow accumulated extra layers");
            require(level.getBlockState(ICE).is(Blocks.ICE), "Planned ice melted under block light");
            require(level.getBlockState(SNOW).is(Blocks.SNOW), "Planned snow melted under block light");
            require(level.getBlockState(REMOVED).isAir(), "Player-removed snow was restored");
        } else {
            require(level.getBlockState(POOL).is(Blocks.ICE), "Control water did not freeze");
            require(level.getBlockState(BARE).is(Blocks.SNOW), "Control ground did not snow");
            require(!level.getBlockState(ICE).is(Blocks.ICE), "Vanilla control ice melting was disabled globally");
            require(level.getBlockState(SNOW).isAir(), "Vanilla control snow melting was disabled globally");
        }
        GeoLab.LOGGER.info("GEOLAB_CLIMATE_FIXTURE_OK dimension={} managed={} freeze={} snow={} block_light={}",
                level.dimension().identifier(), fixture.managed, canFreeze, canSnow, level.getBrightness(LightLayer.BLOCK, ICE));
    }

    private static void require(boolean value, String message) {
        if (!value) throw new IllegalStateException(message);
    }
}
