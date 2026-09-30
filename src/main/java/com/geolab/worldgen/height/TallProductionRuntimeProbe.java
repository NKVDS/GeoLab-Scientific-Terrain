package com.geolab.worldgen.height;

import com.geolab.GeoLab;
import com.geolab.GeoLabCommands;
import com.geolab.worldgen.HornPeakDensityFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * Disposable positive admission witness for the real product path. It is
 * enabled only by an isolated Gradle probe and never changes normal gameplay.
 */
public final class TallProductionRuntimeProbe {
    private static MinecraftServer server;
    private static boolean done;
    private static boolean haltRequested;
    private static boolean sampled;
    private static TallProductionProbeContext context;

    private TallProductionRuntimeProbe() {}

    /** Called during mod loading, before world creation, with no admission override. */
    public static void initialize() {
        if (context != null) throw new IllegalStateException("Production probe initialized twice");
        try {
            Path product = Path.of(GeoLab.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            context = TallProductionProbeContext.validate(Path.of(System.getProperty("user.dir")), product,
                    System.getProperty("geolab.tallProductionRunId"),
                    System.getProperty("geolab.tallProductionProductSha256"));
        } catch (Exception invalid) {
            throw new IllegalStateException("Production probe isolation denied", invalid);
        }
    }

    public static void onStarted(ServerStartedEvent event) {
        if (!Boolean.getBoolean("geolab.tallProductionProbe")) return;
        server = event.getServer();
        try {
            if (context == null || !context.worldName().equals(server.getWorldData().getLevelName()))
                throw new IllegalStateException("Production probe world identity mismatch");
            if (context.phase().equals("reopen") && (!(server.getWorldData() instanceof TallWorldIdentityAccess access)
                    || !access.geolab$readFromSave() || access.geolab$tallIdentity().isEmpty()))
                throw new IllegalStateException("Production reopen did not load the saved scientific identity");
            ServerLevel level = server.overworld();
            TallWorldSpec spec = TallWorldSpec.scientificBareRock();
            if (level.getMinY() != spec.minY() || level.getHeight() != spec.height()
                    || level.getMaxY() != spec.maxBlockY())
                throw new IllegalStateException("effective production overworld is not 8192 blocks");
            if (!(level.getChunkSource().getGenerator() instanceof net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator))
                throw new IllegalStateException("scientific production generator is not noise-based");
            HornPeakDensityFunction density = GeoLabCommands.density(level);
            if (density == null || density.scientific() == null)
                throw new IllegalStateException("scientific V3 density function was not bound");
            int[] xs = {-640, 0, 640};
            int[] zs = {-640, 0, 640};
            int columns = 0;
            for (int x : xs) for (int z : zs) {
                var column = density.column(x, z);
                if (!Double.isFinite(column.surface()) || column.surface() < spec.naturalMinY()
                        || column.surface() > spec.naturalMaxY())
                    throw new IllegalStateException("scientific surface outside natural envelope at " + x + "," + z);
                level.getChunk(Math.floorDiv(x, 16), Math.floorDiv(z, 16));
                BlockPos surface = new BlockPos(x, (int) Math.floor(column.surface()), z);
                if (level.getBlockState(surface).isAir())
                    throw new IllegalStateException("generated scientific surface is air at " + surface);
                columns++;
            }
            var permit = density.bareRockPermit();
            if (permit == null || permit.world().domains().size() != 79
                    || permit.contract().domains().size() != 79
                    || permit.approvalFingerprint().length() != 64)
                throw new IllegalStateException("scientific density is missing the 79-group approved plan");
            int targetCount = 0, targetSolid = 0, targetWet = 0, targetMaterial = 0, targetSnow = 0;
            for (int rz = 0; rz <= 0 && targetCount < 2; rz++) for (int rx = 0; rx <= 0 && targetCount < 2; rx++) {
                for (var target : density.scientific().targets(rx, rz)) {
                    if (targetCount >= 2) break;
                    int x = (int) Math.round(target.x()), z = (int) Math.round(target.z());
                    var column = density.column(x, z);
                    level.getChunk(Math.floorDiv(x, 16), Math.floorDiv(z, 16));
                    int top = (int) Math.floor(column.surface());
                    if (!level.getBlockState(new BlockPos(x, top, z)).isAir()
                            || !level.getBlockState(new BlockPos(x, top - 1, z)).isAir()) targetSolid++;
                    if (column.hasWater()) {
                        int waterY = (int) Math.floor(column.waterLevel()) - 1;
                        if (level.getBlockState(new BlockPos(x, waterY, z)).is(net.minecraft.world.level.block.Blocks.WATER)
                                || level.getBlockState(new BlockPos(x, waterY, z)).is(net.minecraft.world.level.block.Blocks.ICE)) targetWet++;
                    }
                    if (!density.materials(x, z).isEmpty()) targetMaterial++;
                    if (column.snow() > 0 && !level.getBlockState(new BlockPos(x, top + 1, z)).isAir()) targetSnow++;
                    targetCount++;
                }
            }
            if (targetCount == 0 || targetSolid != targetCount)
                throw new IllegalStateException("scientific target columns did not realize in generated chunks");
            GeoLab.LOGGER.info("GEOLAB_TALL_PHASE1_TARGETS_OK groups={} targets={} solid={} wet={} material={} snow={} approval={}",
                    permit.world().domains().size(), targetCount, targetSolid, targetWet, targetMaterial, targetSnow,
                    permit.approvalFingerprint());            sampled = true;
            GeoLab.LOGGER.info("GEOLAB_TALL_PRODUCTION_OK run_id={} product_sha256={} bounds={}..{} columns={} profile={} scope=production_{}_sample_only release=unverified",
                    context.runId(), context.productSha256(), level.getMinY(), level.getMaxY(), columns, density.profile(), context.phase());
            done = true;
        } catch (Throwable failure) {
            GeoLab.LOGGER.error("GEOLAB_TALL_PRODUCTION_FAILED", failure);
            done = true;
        }
    }

    public static void onTick(ServerTickEvent.Post event) {
        if (!Boolean.getBoolean("geolab.tallProductionProbe") || server == null || haltRequested) return;
        if (done) {
            haltRequested = true;
            server.halt(false);
            return;
        }
    }

    public static void onStopped(ServerStoppedEvent event) {
        if (!Boolean.getBoolean("geolab.tallProductionProbe") || event.getServer() != server
                || !sampled || !haltRequested || context == null) return;
        try {
            if (!Files.isRegularFile(context.root().resolve(context.worldName()).resolve("level.dat")))
                throw new IllegalStateException("Product probe stopped without a saved level.dat");
            String receipt = "run_id=" + context.runId() + "\nproduct_sha256=" + context.productSha256()
                    + "\nworld=" + context.worldName()
                    + "\nstatus=sampled_and_stopped\nmin_y=-2048\nheight=8192\ncolumns=9\n"
                    + "scope=production_" + context.phase() + "_sample_save_stop_only\nrelease=unverified\n";
            String receiptName = context.phase().equals("fresh")
                    ? "production-stopped.properties" : "production-reopen-stopped.properties";
            Files.writeString(context.root().resolve(receiptName), receipt,
                    StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            GeoLab.LOGGER.info("GEOLAB_TALL_PRODUCTION_STOPPED run_id={} product_sha256={} scope=production_{}_sample_save_stop_only",
                    context.runId(), context.productSha256(), context.phase());
        } catch (Exception failure) {
            GeoLab.LOGGER.error("GEOLAB_TALL_PRODUCTION_FAILED reason=stopped_receipt", failure);
        }
    }
}


