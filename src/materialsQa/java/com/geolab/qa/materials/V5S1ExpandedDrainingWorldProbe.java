package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind;
import com.geolab.worldgen.v5.V5S1Checks;
import com.geolab.worldgen.v5.V5S1ChunkGenerator;
import com.geolab.worldgen.v5.V5S1Scene;
import com.geolab.worldgen.v5.V5S1SceneGenerator;
import com.geolab.worldgen.v5.V5S1SnowSnapshot;
import com.geolab.worldgen.v5.V5S1WorldAccess;
import com.geolab.worldgen.v5.V5S1WorldNbt;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Dedicated low-supply expanded fixture; old positive failure witnesses are unchanged. */
public final class V5S1ExpandedDrainingWorldProbe {
    private static MinecraftServer server;
    private static boolean passed, halted, playable;
    private static Path root;
    private static String sceneFingerprint, historyFingerprint, snowFingerprint, generationIdentity, manifestSha;
    private static String productSha;
    private static BlockPos marker;
    private static ChunkPos nextChunk;
    private static Set<ChunkPos> witnessChunks;
    private static int extentX, extentZ, positiveLayers, bareLayers;
    private static long reads;
    private static double borderDiameter;

    private record Site(String label, int x, int z) {}

    private V5S1ExpandedDrainingWorldProbe() {}

    public static void onStarted(ServerStartedEvent event) {
        server = event.getServer();
        boolean reopen = Boolean.getBoolean("geolab.v5S1WorldReopen");
        try {
            root = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
            if (!root.getParent().getParent().getFileName().toString().equals("run-v5-s1-world-verification")
                    || !server.getWorldData().getLevelName().equals("v5-s1-world")
                    || !Boolean.getBoolean("geolab.v5S1WorldVerification")
                    || !Boolean.getBoolean("geolab.v5S1ExpandedDrainingWorld"))
                throw new IllegalStateException("Expanded fixture refuses a non-isolated world");
            productSha = packagedProductSha();
            ServerLevel level = server.overworld();
            if (!(level.getChunkSource().getGenerator() instanceof V5S1ChunkGenerator generator))
                throw new IllegalStateException("Expanded fixture requires its actual V5 generator");
            V5S1Scene scene = generator.requireScene();
            if (!V5S1SceneGenerator.EXPANDED_DRAINING_MODEL_VERSION.equals(generator.modelVersion())
                    || !scene.request().equals(V5S1SceneGenerator.defaultRequestForModel(generator.modelVersion(), 73))
                    || !scene.history().context().parentId().equals(generator.modelVersion())
                    || !(server.getWorldData() instanceof TallWorldIdentityAccess tall)
                    || tall.geolab$readFromSave() != reopen || tall.geolab$tallIdentity().isEmpty()
                    || !(server.getWorldData() instanceof V5S1WorldAccess access)
                    || !access.geolab$v5Scene().orElseThrow().fingerprint().equals(scene.fingerprint())
                    || !access.geolab$v5GenerationIdentity().orElseThrow().equals(generator.generationIdentity())
                    || !V5S1WorldNbt.requireGenerationIdentity(generator.generationIdentity()).equals(generator.generationIdentity())
                    || level.getMinY() != -2048 || level.getMaxY() != 6143)
                throw new IllegalStateException("Expanded canonical request, world identity or high-world envelope mismatch");
            V5S1Checks.requireC1(scene);
            if (scene.history().history().size() != 4 || scene.history().history().stream().anyMatch(e -> !e.complete())
                    || scene.history().transfers().stream().anyMatch(t -> t.kind() == TransferKind.BEDROCK_SLOPE_FAILURE)
                    || !V5S1SnowSnapshot.SHELTERED_MODEL.equals(scene.snow().modelVersion()))
                throw new IllegalStateException("Expanded fixture is the complete zero-failure drainage control");
            scene.snow().requireBound(scene.request(), scene.history().fingerprint(), scene.reconstruction().finalField().fingerprint());
            playable = generator.isPlayable();
            extentX = (int) ((scene.request().width() - 1) * scene.request().cellSizeMetres());
            extentZ = (int) ((scene.request().depth() - 1) * scene.request().cellSizeMetres());
            if (extentX != 512 || extentZ != 512 || scene.snow().cells().size() != extentX * extentZ)
                throw new IllegalStateException("Expanded fixture lost its 512 m numerical support");
            borderDiameter = level.getWorldBorder().getSize();
            if (playable ? borderDiameter <= 100_000 : borderDiameter != Math.min(extentX, extentZ) - 16.0)
                throw new IllegalStateException("Expanded actual finite/playable border mismatch");
            generationIdentity = generator.generationIdentity();
            sceneFingerprint = scene.fingerprint();
            historyFingerprint = scene.history().fingerprint();
            snowFingerprint = scene.snow().fingerprint();
            var spawn = server.getWorldData().overworldData().getRespawnData().pos();
            if (!spawn.equals(generator.spawnPosition()) || !level.getBlockState(spawn.below()).isSolid()
                    || !level.getBlockState(spawn).isAir() || !level.getBlockState(spawn.above()).isAir())
                throw new IllegalStateException("Expanded scene has no actual safe canonical spawn");

            int hx = extentX / 2, hz = extentZ / 2;
            nextChunk = new ChunkPos(-hx / 16 + 1, hz / 16 - 2);
            // This interior region is deliberately kept away from all fresh witnesses.
            requireBeforeNoise(nextChunk);
            marker = new BlockPos(1, generator.column(1, 1).orElseThrow().highestOccupiedY() + 4, 1);
            if (reopen && !level.getBlockState(marker).is(Blocks.DIAMOND_BLOCK))
                throw new IllegalStateException("Expanded reopen lost the persisted marker edit");
            List<Site> sites = new ArrayList<>(List.of(new Site("centre", 0, 0),
                    new Site("north-west", -hx + 4, -hz + 4), new Site("north-east", hx - 4, -hz + 4),
                    new Site("south-east", hx - 4, hz - 4), new Site("south-west-interior", -hx / 8, hz / 8)));
            Set<BlockPos> occupied = new LinkedHashSet<>();
            occupied.add(new BlockPos(marker.getX(), 0, marker.getZ()));
            for (Site site : sites) occupied.add(new BlockPos(site.x(), 0, site.z()));
            for (boolean positive : List.of(true, false)) {
                var cell = scene.snow().cells().stream()
                        .filter(c -> c.x() >= 16 && c.z() >= 16 && c.x() < extentX - 16 && c.z() < extentZ - 16)
                        .filter(c -> (c.layers() > 0) == positive)
                        .filter(c -> !occupied.contains(new BlockPos(c.x() - hx, 0, c.z() - hz)))
                        .filter(c -> separatedFromNext(c.x() - hx, c.z() - hz))
                        .findFirst().orElseThrow(() -> new IllegalStateException("Expanded scene lacks separate snow/bare witnesses"));
                int wx = cell.x() - hx, wz = cell.z() - hz;
                occupied.add(new BlockPos(wx, 0, wz));
                sites.add(new Site(positive ? "positive-snow" : "bare-control", wx, wz));
            }
            witnessChunks = new LinkedHashSet<>();
            for (Site site : sites) {
                if (!separatedFromNext(site.x(), site.z()))
                    throw new IllegalStateException("Expanded fresh witness would visit the reserved next region");
                witnessChunks.add(new ChunkPos(Math.floorDiv(site.x(), 16), Math.floorDiv(site.z(), 16)));
            }
            if (reopen) for (ChunkPos pos : witnessChunks) requireSavedFull(pos);

            StringBuilder manifest = new StringBuilder("# expanded draining control; actual_world=true; client=false; calibrated=false\n");
            manifest.append("generation_identity=").append(generationIdentity).append('\n')
                    .append("scene=").append(sceneFingerprint).append('\n').append("history=").append(historyFingerprint).append('\n')
                    .append("snow=").append(snowFingerprint).append('\n').append("extent=").append(extentX).append(':').append(extentZ).append('\n')
                    .append("failure_events=0\nfailure_solid_m3=0.0\n")
                    .append("label\tworld_x\tworld_z\tbedrock_y\tsurface_y\tsnow_layers\thighest_y\n");
            var cursor = new BlockPos.MutableBlockPos();
            for (Site site : sites) {
                var column = generator.column(site.x(), site.z()).orElseThrow();
                var chunk = level.getChunk(Math.floorDiv(site.x(), 16), Math.floorDiv(site.z(), 16));
                for (int y = level.getMinY(); y <= level.getMaxY(); y++) {
                    var actual = chunk.getBlockState(cursor.set(site.x(), y, site.z()));
                    if (!actual.equals(generator.expectedState(site.x(), y, site.z())))
                        throw new IllegalStateException("Expanded native column differs at " + cursor);
                    reads++;
                }
                if (chunk.getHeight(Heightmap.Types.WORLD_SURFACE, Math.floorMod(site.x(), 16), Math.floorMod(site.z(), 16)) + 1
                        != column.highestOccupiedY() + 1)
                    throw new IllegalStateException("Expanded native heightmap differs at " + site);
                var snowState = chunk.getBlockState(cursor.set(site.x(), column.surfaceY() + 1, site.z()));
                if (site.label().equals("positive-snow")) {
                    positiveLayers = column.snowLayers();
                    if (!snowState.is(Blocks.SNOW) || snowState.getValue(SnowLayerBlock.LAYERS) != positiveLayers)
                        throw new IllegalStateException("Expanded positive snow differs from native output");
                }
                if (site.label().equals("bare-control")) {
                    bareLayers = column.snowLayers();
                    if (bareLayers != 0 || !snowState.isAir()) throw new IllegalStateException("Expanded bare control is not bare");
                }
                manifest.append(site.label()).append('\t').append(site.x()).append('\t').append(site.z()).append('\t')
                        .append(column.bedrockTopY()).append('\t').append(column.surfaceY()).append('\t')
                        .append(column.snowLayers()).append('\t').append(column.highestOccupiedY()).append('\n');
            }
            if (reads != 7L * 8192 || positiveLayers < 1 || bareLayers != 0)
                throw new IllegalStateException("Expanded seven-column native coverage is incomplete");
            if (playable) {
                var outside = generator.column(hx + 1, 0).orElseThrow();
                if (!level.getBlockState(new BlockPos(hx + 1, outside.surfaceY(), 0))
                        .equals(generator.expectedState(hx + 1, outside.surfaceY(), 0)))
                    throw new IllegalStateException("Expanded playable first exterior column is not native-continuous");
            }
            if (reopen) {
                int nx = nextChunk.getMinBlockX() + 8, nz = nextChunk.getMinBlockZ() + 8;
                var next = level.getChunk(nextChunk.x(), nextChunk.z());
                var col = generator.column(nx, nz).orElseThrow();
                if (!next.getBlockState(cursor.set(nx, col.surfaceY(), nz)).equals(generator.expectedState(nx, col.surfaceY(), nz))
                        || !next.getBlockState(cursor.set(nx, col.highestOccupiedY() + 1, nz)).isAir())
                    throw new IllegalStateException("Expanded previously untouched region differs on reopen");
            } else if (!level.setBlock(marker, Blocks.DIAMOND_BLOCK.defaultBlockState(), 3)) {
                throw new IllegalStateException("Expanded fresh marker edit could not be written");
            }
            String text = manifest.toString();
            Path fresh = root.resolve("expanded-draining-sites-fresh.tsv");
            if (reopen && !Files.readString(fresh).equals(text))
                throw new IllegalStateException("Expanded native columns differ after reopen");
            Files.writeString(root.resolve(reopen ? "expanded-draining-sites-reopen.tsv" : "expanded-draining-sites-fresh.tsv"),
                    text, StandardOpenOption.CREATE_NEW);
            manifestSha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
            GeoLab.LOGGER.info("V5_S1_EXPANDED_DRAINING_WORLD_OK reopen={} playable={} columns=7 block_reads={} extent_x_m={} extent_z_m={} failure_events=0 actual_world=true client=false calibrated=false",
                    reopen, playable, reads, extentX, extentZ);
            passed = true;
        } catch (Throwable failure) {
            GeoLab.LOGGER.error("V5_S1_EXPANDED_DRAINING_WORLD_FAILED", failure);
        }
    }

    public static void onTick(ServerTickEvent.Post event) {
        if (server == null || halted || event.getServer() != server) return;
        halted = true;
        server.halt(false);
    }

    public static void onStopped(ServerStoppedEvent event) {
        if (!passed || !halted || event.getServer() != server) return;
        boolean reopen = Boolean.getBoolean("geolab.v5S1WorldReopen");
        try {
            if (!packagedProductSha().equals(productSha)) throw new IllegalStateException("Expanded product changed during execution");
            Path world = root.resolve("v5-s1-world");
            var data = NbtIo.readCompressed(world.resolve("level.dat"), NbtAccounter.create(16 * 1024 * 1024))
                    .getCompound("Data").orElseThrow();
            var savedScene = V5S1WorldNbt.read(data).orElseThrow();
            if (!savedScene.fingerprint().equals(sceneFingerprint)
                    || !savedScene.history().fingerprint().equals(historyFingerprint)
                    || !savedScene.snow().fingerprint().equals(snowFingerprint)
                    || !savedScene.request().equals(V5S1SceneGenerator.defaultRequestForModel(
                            V5S1SceneGenerator.EXPANDED_DRAINING_MODEL_VERSION, 73))
                    || !V5S1WorldNbt.readGenerationIdentity(data).orElseThrow().equals(generationIdentity))
                throw new IllegalStateException("Expanded saved level.dat lost its canonical recipe or identity");
            for (ChunkPos pos : witnessChunks) requireSavedFull(pos);
            var next = V5S1WorldProbe.savedChunk(world, nextChunk);
            var status = next == null ? ChunkStatus.EMPTY : next.read("Status", ChunkStatus.CODEC).orElseThrow();
            if (reopen ? status != ChunkStatus.FULL : status.isOrAfter(ChunkStatus.NOISE))
                throw new IllegalStateException("Expanded untouched-region persistence failed: " + status);
            Properties result = new Properties();
            result.setProperty("actual_world", "true"); result.setProperty("client", "false");
            result.setProperty("calibrated", "false"); result.setProperty("reopen", Boolean.toString(reopen));
            result.setProperty("product_sha256", productSha); result.setProperty("generation_identity", generationIdentity);
            result.setProperty("scene", sceneFingerprint); result.setProperty("history", historyFingerprint); result.setProperty("snow", snowFingerprint);
            result.setProperty("playable", Boolean.toString(playable)); result.setProperty("extent_x_m", Integer.toString(extentX));
            result.setProperty("extent_z_m", Integer.toString(extentZ)); result.setProperty("border_diameter_m", Double.toString(borderDiameter));
            result.setProperty("failure_events", "0"); result.setProperty("failure_solid_m3", "0.0");
            result.setProperty("expanded_native_witness", "true"); result.setProperty("expanded_sites_sha256", manifestSha);
            result.setProperty("expanded_checked_columns", "7"); result.setProperty("expanded_native_block_reads", Long.toString(reads));
            result.setProperty("expanded_positive_layers", Integer.toString(positiveLayers)); result.setProperty("expanded_bare_layers", Integer.toString(bareLayers));
            result.setProperty("marker_edit_written", "true"); result.setProperty("marker_edit_reopened", Boolean.toString(reopen));
            result.setProperty("next_chunk", nextChunk.x() + "," + nextChunk.z());
            result.setProperty("next_chunk_before_noise", "true"); result.setProperty("next_chunk_generated_on_reopen", Boolean.toString(reopen));
            result.setProperty("next_chunk_status", status.toString());
            Path receipt = root.resolve(reopen ? "reopen.properties" : "fresh.properties");
            try (var out = Files.newOutputStream(receipt, StandardOpenOption.CREATE_NEW)) {
                result.store(out, "Actual expanded draining fixture; not a client or calibration claim");
            }
            GeoLab.LOGGER.info("V5_S1_EXPANDED_DRAINING_WORLD_SAVED reopen={} scene={} product_sha256={} actual_world=true client=false",
                    reopen, sceneFingerprint, productSha);
        } catch (Throwable failure) {
            GeoLab.LOGGER.error("V5_S1_EXPANDED_DRAINING_WORLD_FAILED reason=save", failure);
        }
    }

    private static boolean separatedFromNext(int x, int z) {
        return Math.max(Math.abs(Math.floorDiv(x, 16) - nextChunk.x()), Math.abs(Math.floorDiv(z, 16) - nextChunk.z())) >= 12;
    }

    private static void requireBeforeNoise(ChunkPos pos) throws Exception {
        var saved = V5S1WorldProbe.savedChunk(root.resolve("v5-s1-world"), pos);
        if (saved != null && saved.read("Status", ChunkStatus.CODEC).orElseThrow().isOrAfter(ChunkStatus.NOISE))
            throw new IllegalStateException("Expanded reserved region was already generated before its reopen query");
    }

    private static void requireSavedFull(ChunkPos pos) throws Exception {
        var saved = V5S1WorldProbe.savedChunk(root.resolve("v5-s1-world"), pos);
        if (saved == null || saved.read("Status", ChunkStatus.CODEC).orElseThrow() != ChunkStatus.FULL
                || saved.getInt("xPos").orElseThrow() != pos.x() || saved.getInt("zPos").orElseThrow() != pos.z()
                || saved.getInt("yPos").orElseThrow() != -128)
            throw new IllegalStateException("Expanded saved FULL high-world witness is missing: " + pos);
    }

    private static String packagedProductSha() throws Exception {
        Path product = Path.of(GeoLab.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        if (!Files.isRegularFile(product) || !product.toString().endsWith(".jar"))
            throw new IllegalStateException("Expanded fixture requires the packaged product");
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(product)));
        if (!hash.equals(System.getProperty("geolab.materialsSectionProductSha256")))
            throw new IllegalStateException("Expanded fixture loaded a stale product package");
        return hash;
    }
}
