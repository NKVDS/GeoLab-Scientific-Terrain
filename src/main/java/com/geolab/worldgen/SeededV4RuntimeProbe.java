package com.geolab.worldgen;

import com.geolab.GeoLab;
import com.geolab.GeoLabCommands;
import com.geolab.worldgen.height.ScientificPlanningAccess;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.HexFormat;
import java.security.MessageDigest;
import java.lang.management.ManagementFactory;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Isolated packaged-product world/chunk/save probe. Never bypasses admission. */
public final class SeededV4RuntimeProbe {
    private static boolean done;
    private static boolean passed;
    private static Run active;
    private record Point(int x, int z) {}
    private SeededV4RuntimeProbe() {}

    public static void onStarted(ServerStartedEvent event) {
        var server = event.getServer();
        done = false;
        passed = false;
        active = null;
        try {
            Path product = Path.of(GeoLab.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            if (!product.getFileName().toString().endsWith(".jar")
                    || !product.toRealPath().getParent().equals(Path.of("mods").toRealPath()))
                throw new IllegalStateException("Probe must load the staged ordinary product JAR");
            String hash = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(Files.readAllBytes(product)));
            if (!hash.equals(Files.readString(Path.of("candidate-sha256.txt")).trim()))
                throw new IllegalStateException("Loaded product differs from staged candidate");
            if (!"GeoLab-V4-Seeded-QA".equals(server.getWorldData().getLevelName()))
                throw new IllegalStateException("Refusing unrelated save");
            var level = server.overworld();
            var density = GeoLabCommands.density(level);
            var bridge = density.requireScientificPublication();
            if (level.getMinY() != -2048 || level.getHeight() != 8192)
                throw new IllegalStateException("Wrong effective height");
            boolean reopen = "reopen".equals(System.getProperty("geolab.seededV4Phase"));
            if (reopen && !((TallWorldIdentityAccess)server.getWorldData()).geolab$readFromSave())
                throw new IllegalStateException("Reopen did not read identity");
            com.geolab.worldgen.height.ScientificLoginRuntimeProbe.run(server);
            var lifecycle = ((ScientificPlanningAccess)server.getWorldData()).geolab$scientificPlanningLifecycle().orElseThrow();
            var receipt = new StringBuilder(lifecycle.recipeFingerprint()).append('\n')
                    .append(lifecycle.approvalFingerprint()).append('\n');
            var positions = new java.util.LinkedHashSet<Point>();
            positions.add(new Point(0, 0));
            if (!ScientificGenerationOptions.fromProfile(density.profile()).isRegionalAlpine()) {
            positions.add(new Point(1536, 64));
            positions.add(new Point(-1536, -64));
            positions.add(new Point(-342, -252));
            positions.add(new Point(-341, -252));
            }
            for (String label : new String[]{"geolab:enclosed_water", "geolab:deposited_body"}) {
                bridge.observations().stream().filter(o -> o.target().labels().contains(label)).findFirst()
                        .ifPresent(o -> positions.add(new Point((int)Math.floor(o.target().x()), (int)Math.floor(o.target().z()))));
            }
            active = new Run(server, bridge, hash, reopen, receipt, List.copyOf(positions));
        } catch (Throwable failure) {
            GeoLab.LOGGER.error("SEEDED_V4_RUNTIME_FAILED", failure);
            done = true;
        }
    }

    public static void onTick(ServerTickEvent.Post event) {
        if (active != null && !done) {
            try {
                if (active.poll()) {
                    passed = true;
                    done = true;
                    active = null;
                }
            } catch (Throwable failure) {
                active.release();
                GeoLab.LOGGER.error("SEEDED_V4_RUNTIME_FAILED", failure);
                active = null;
                done = true;
            }
        }
        if (done) {
            done = false;
            if (passed) GeoLab.LOGGER.info("SEEDED_V4_RUNTIME_STOPPING");
            event.getServer().halt(false);
        }
    }

    private static final class Run {
        private final MinecraftServer server;
        private final ScientificGenerationBridge bridge;
        private final String hash;
        private final boolean reopen;
        private final StringBuilder receipt;
        private final List<Point> positions;
        private int index, wetColumns, depositColumns;
        private long requestedAt;
        private long gcCountAt, gcMillisAt;
        private ChunkPos forced;
        private CompletableFuture<ChunkResult<ChunkAccess>> pending;

        private Run(MinecraftServer server, ScientificGenerationBridge bridge, String hash, boolean reopen,
                    StringBuilder receipt, List<Point> positions) {
            this.server = server;
            this.bridge = bridge;
            this.hash = hash;
            this.reopen = reopen;
            this.receipt = receipt;
            this.positions = positions;
        }

        private boolean poll() throws Exception {
            var level = server.overworld();
            var p = positions.get(index);
            if (pending == null) {
                var cache = level.getChunkSource();
                forced = new ChunkPos(Math.floorDiv(p.x(), 16), Math.floorDiv(p.z(), 16));
                cache.updateChunkForced(forced, true);
                requestedAt = System.nanoTime();
                gcCountAt = gcCount();
                gcMillisAt = gcMillis();
                // On this Minecraft version getChunkFuture also blocks on the server thread.
                // Its off-thread branch schedules the request there without blocking a tick.
                int chunkX = forced.x(), chunkZ = forced.z();
                pending = CompletableFuture.supplyAsync(() -> cache.getChunkFuture(chunkX, chunkZ, ChunkStatus.FULL, true))
                        .thenCompose(future -> future);
                GeoLab.LOGGER.info("SEEDED_V4_SAMPLE_REQUEST x={} z={}", p.x(), p.z());
                return false;
            }
            if (!pending.isDone()) {
                if (System.nanoTime() - requestedAt > TimeUnit.MINUTES.toNanos(10))
                    throw new IllegalStateException("Sample chunk exceeded ten-minute generation limit at " + p);
                return false;
            }
            var result = pending.join();
            if (!(result.orElse(null) instanceof LevelChunk chunk))
                throw new IllegalStateException("Full sample chunk unavailable at " + p + ": " + result.getError());
            long generationMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - requestedAt);
            long generationGcCount = gcCount() - gcCountAt, generationGcMillis = gcMillis() - gcMillisAt;
            long validationStarted = System.nanoTime();
            var column = bridge.column(p.x(), p.z());
            var top = new BlockPos(p.x(), column.solidTopY(), p.z());
            var expected = column.snowLayers() > 0 ? AlpineSurfaceFeature.nativeSnowState(column.snowLayers())
                    : !column.deposits().isEmpty() ? AlpineSurfaceFeature.nativeDepositState(column.deposits().getLast().material())
                    : !column.rocks().isEmpty() ? NativeRockBlockStates.state(column.rockAt(column.substrateTopY()))
                    : Blocks.STONE.defaultBlockState();
            if (!chunk.getBlockState(top).equals(expected))
                throw new IllegalStateException("Realized solid top differs at " + top);
            if (column.waterFirstAirY().isPresent()) {
                wetColumns++;
                for (int y = column.solidTopY() + 1; y < column.waterFirstAirY().getAsInt(); y++)
                    if (!chunk.getBlockState(new BlockPos(p.x(), y, p.z())).equals(Blocks.WATER.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL, column.waterLevelAt(y))))
                        throw new IllegalStateException("Missing approved water at " + p + " y=" + y);
            } else if (!chunk.getBlockState(top.above()).isAir())
                throw new IllegalStateException("Unexpected occupancy above " + top);
            if (!column.deposits().isEmpty()) depositColumns++;
            for (var layer : column.deposits()) for (int y = layer.minY(); y <= layer.maxY(); y++)
                if (!chunk.getBlockState(new BlockPos(p.x(), y, p.z())).equals(AlpineSurfaceFeature.nativeDepositState(layer.material())))
                    throw new IllegalStateException("Missing typed deposit at " + p + " y=" + y);
            for (var rock : column.rocks()) for (int y = Math.max(rock.minY(), level.getMinY() + 3); y <= rock.maxY(); y++)
                if (!chunk.getBlockState(new BlockPos(p.x(), y, p.z())).equals(NativeRockBlockStates.state(rock.material())))
                    throw new IllegalStateException("Missing historical rock interval at " + p + " y=" + y);
            receipt.append(p.x()).append(',').append(p.z()).append(':').append(column.solidTopY())
                    .append(':').append(column.approvalFingerprint()).append('\n');
            var digests = digestChunk(level, chunk);
            receipt.append("chunk:").append(chunk.getPos().x()).append(',').append(chunk.getPos().z())
                    .append(':').append(digests.blocks()).append(':').append(digests.heightmaps())
                    .append(':').append(digests.light()).append('\n');
            GeoLab.LOGGER.info("SEEDED_V4_SAMPLE_OK x={} z={} elapsed_ms={} validation_ms={} gc_count_delta={} gc_time_ms_delta={} used_heap_bytes={}",
                    p.x(), p.z(), generationMillis, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - validationStarted),
                    generationGcCount, generationGcMillis, Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory());
            GeoLab.LOGGER.info("SEEDED_V4_CHUNK_DIGEST x={} z={} height=8192 columns=256 block_fluid_sha256={} heightmap_sha256={} light_sha256={}",
                    chunk.getPos().x(), chunk.getPos().z(), digests.blocks(), digests.heightmaps(), digests.light());
            release();
            pending = null;
            if (++index < positions.size()) return false;
            Path file = Path.of("seeded-v4-provenance.txt");
            if (reopen) {
                if (!Files.readString(file).equals(receipt.toString()))
                    throw new IllegalStateException("Seeded region approvals changed on reopen");
            } else Files.writeString(file, receipt.toString(), java.nio.file.StandardOpenOption.CREATE_NEW);
            int spawnY = bridge.column(0, 0).solidTopY() + 1;
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "setworldspawn 0 " + spawnY + " 0");
            GeoLab.LOGGER.info("SEEDED_V4_RUNTIME_OK phase={} actual_chunks=true samples={} wet_columns={} deposit_columns={} sha256={}",
                    reopen ? "reopen" : "fresh", positions.size(), wetColumns, depositColumns, hash);
            return true;
        }

        private void release() {
            if (forced != null) {
                server.overworld().getChunkSource().updateChunkForced(forced, false);
                forced = null;
            }
        }
    }

    private record ChunkDigests(String blocks, String heightmaps, String light) {}

    /** Full chunk comparison evidence; deliberately excluded from generation timing. */
    private static ChunkDigests digestChunk(ServerLevel level, LevelChunk chunk) throws Exception {
        if (!chunk.isLightCorrect()) throw new IllegalStateException("Full sample chunk has no completed light result");
        var blocks = MessageDigest.getInstance("SHA-256");
        var heightmaps = MessageDigest.getInstance("SHA-256");
        var light = MessageDigest.getInstance("SHA-256");
        // Bind global numeric state IDs to their actual canonical descriptions.
        for (var state : Block.BLOCK_STATE_REGISTRY) {
            blocks.update(state.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            blocks.update((byte)0);
        }
        var blockBytes = new byte[4096 * 5];
        var lightBytes = new byte[4096 * 2];
        var pos = new BlockPos.MutableBlockPos();
        var engine = level.getChunkSource().getLightEngine();
        var sky = engine.getLayerListener(LightLayer.SKY);
        var emitted = engine.getLayerListener(LightLayer.BLOCK);
        int minX = chunk.getPos().getMinBlockX(), minZ = chunk.getPos().getMinBlockZ();
        for (int sectionIndex = 0; sectionIndex < chunk.getSectionsCount(); sectionIndex++) {
            var section = chunk.getSection(sectionIndex);
            int firstY = chunk.getMinY() + sectionIndex * 16, blockIndex = 0, lightIndex = 0;
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                var state = section.getBlockState(x, y, z);
                int id = Block.BLOCK_STATE_REGISTRY.getId(state);
                if (id < 0) throw new IllegalStateException("Unregistered realized block state");
                blockBytes[blockIndex++] = (byte)(id >>> 24);
                blockBytes[blockIndex++] = (byte)(id >>> 16);
                blockBytes[blockIndex++] = (byte)(id >>> 8);
                blockBytes[blockIndex++] = (byte)id;
                var fluid = state.getFluidState();
                blockBytes[blockIndex++] = (byte)(fluid.getAmount() | (fluid.isSource() ? 16 : 0));
                pos.set(minX + x, firstY + y, minZ + z);
                lightBytes[lightIndex++] = (byte)sky.getLightValue(pos);
                lightBytes[lightIndex++] = (byte)emitted.getLightValue(pos);
            }
            blocks.update(blockBytes);
            light.update(lightBytes);
        }
        for (var type : List.of(Heightmap.Types.WORLD_SURFACE, Heightmap.Types.OCEAN_FLOOR,
                Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES)) {
            for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                int y = chunk.getHeight(type, x, z);
                heightmaps.update((byte)(y >>> 24)); heightmaps.update((byte)(y >>> 16));
                heightmaps.update((byte)(y >>> 8)); heightmaps.update((byte)y);
            }
        }
        return new ChunkDigests(HexFormat.of().formatHex(blocks.digest()),
                HexFormat.of().formatHex(heightmaps.digest()), HexFormat.of().formatHex(light.digest()));
    }

    private static long gcCount() {
        return ManagementFactory.getGarbageCollectorMXBeans().stream().mapToLong(bean -> Math.max(0, bean.getCollectionCount())).sum();
    }
    private static long gcMillis() {
        return ManagementFactory.getGarbageCollectorMXBeans().stream().mapToLong(bean -> Math.max(0, bean.getCollectionTime())).sum();
    }
}
