package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.v5.V5S1BlockColumn;
import com.geolab.worldgen.v5.V5S1BlockMapper;
import com.geolab.worldgen.v5.V5S1Checks;
import com.geolab.worldgen.v5.V5S1ChunkGenerator;
import com.geolab.worldgen.v5.V5S1Lithology;
import com.geolab.worldgen.v5.V5S1NativeChunk;
import com.geolab.worldgen.v5.V5S1PlayableContinuation;
import com.geolab.worldgen.v5.V5S1Scene;
import com.geolab.worldgen.v5.V5S1SceneGenerator;
import com.geolab.worldgen.v5.V5S1SceneRequest;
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
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Exact v35 native columns and persisted witnesses; not a client or calibration test. */
final class V5S1HeterogeneousSnowWorldProbe {
    private static final int WITNESS_X = 120;
    private static final int WITNESS_Z = 136;

    record Result(String sitesSha256, double continuousBedrockDeltaMetres, int mappedBedrockDeltaBlocks,
                  int positiveSnowLayers, int bareSnowLayers, long blockReads, int checkedColumns, String tp) {}

    private record Site(String kind, int localX, int localZ, V5S1BlockColumn actual, V5S1BlockColumn control) {}

    private V5S1HeterogeneousSnowWorldProbe() {}

    static Result run(ServerLevel level, V5S1ChunkGenerator generator, Path root, boolean reopen,
                      Set<BlockPos> excludedWorldColumns) throws Exception {
        Path isolatedRoot = root.toAbsolutePath().normalize();
        if (!isolatedRoot.getParent().getParent().getFileName().toString()
                .equals("run-v5-s1-world-verification")
                || !level.getServer().getWorldData().getLevelName().equals("v5-s1-world"))
            throw new IllegalStateException("v35 native witness refuses a non-isolated world");
        V5S1Scene scene = generator.requireScene();
        String model = V5S1SceneGenerator.HETEROGENEOUS_SNOW_MODEL_VERSION;
        String expectedIdentity = generator.isPlayable()
                ? "playable/" + model + "/" + V5S1PlayableContinuation.MODEL_VERSION : "finite/" + model;
        if (!model.equals(generator.modelVersion()) || !model.equals(scene.history().context().parentId())
                || !V5S1SceneRequest.defaultScene(73).equals(scene.request())
                || !expectedIdentity.equals(generator.generationIdentity())
                || !expectedIdentity.equals(V5S1WorldNbt.requireGenerationIdentity(expectedIdentity))
                || !(level.getServer().getWorldData() instanceof V5S1WorldAccess metadata)
                || !metadata.geolab$v5GenerationIdentity().orElseThrow().equals(expectedIdentity)
                || !metadata.geolab$v5Scene().orElseThrow().fingerprint().equals(scene.fingerprint())
                || !(level.getServer().getWorldData() instanceof TallWorldIdentityAccess tall)
                || tall.geolab$readFromSave() != reopen || tall.geolab$tallIdentity().isEmpty()
                || level.getMinY() != -2048 || level.getMaxY() != 6143)
            throw new IllegalStateException("Exact v35 default seed-73 bound high-world identity required");
        V5S1Checks.requireC1(scene);
        scene.snow().requireBound(scene.request(), scene.history().fingerprint(),
                scene.reconstruction().finalField().fingerprint());
        if (!V5S1SnowSnapshot.SHELTERED_MODEL.equals(scene.snow().modelVersion())
                || !V5S1SnowSnapshot.Forcing.development(scene.request()).equals(scene.snow().forcing()))
            throw new IllegalStateException("v35 native snow requires its reconstructible sheltered snapshot");

        V5S1Scene control = V5S1SceneGenerator.generateShelteredSnow(scene.request());
        V5S1Checks.requireC1(control);
        int width = (int) ((scene.request().width() - 1) * scene.request().cellSizeMetres());
        int depth = (int) ((scene.request().depth() - 1) * scene.request().cellSizeMetres());
        var witnessField = scene.reconstruction().finalField().sample(WITNESS_X, WITNESS_Z);
        var witnessControl = control.reconstruction().finalField().sample(WITNESS_X, WITNESS_Z);
        double bedrockDelta = witnessField.bedrockYMetres() - witnessControl.bedrockYMetres();
        V5S1BlockColumn witness = V5S1BlockMapper.column(scene, WITNESS_X, WITNESS_Z);
        V5S1BlockColumn witnessBefore = V5S1BlockMapper.column(control, WITNESS_X, WITNESS_Z);
        int mappedDelta = witness.bedrockTopY() - witnessBefore.bedrockTopY();
        if (!(bedrockDelta > 1) || mappedDelta < 1)
            throw new IllegalStateException("Fixed v35 terrain witness lost its metre-scale v33 contrast");

        List<Site> sites = new ArrayList<>();
        Set<BlockPos> occupied = new LinkedHashSet<>(excludedWorldColumns);
        for (int z = WITNESS_Z - 2; z <= WITNESS_Z + 2; z++) {
            BlockPos worldColumn = new BlockPos(WITNESS_X - width / 2, 0, z - depth / 2);
            if (!occupied.add(worldColumn))
                throw new IllegalStateException("v35 fixed terrain section overlaps a mutable QA fixture");
            sites.add(site(z == WITNESS_Z ? "terrain-witness" : "terrain-section", scene, control, WITNESS_X, z));
        }
        for (boolean positive : List.of(true, false)) {
            var cell = scene.snow().cells().stream()
                    .filter(c -> c.x() >= 16 && c.x() < width - 16 && c.z() >= 16 && c.z() < depth - 16)
                    .filter(c -> (c.layers() > 0) == positive)
                    .filter(c -> !occupied.contains(new BlockPos(c.x() - width / 2, 0, c.z() - depth / 2)))
                    .findFirst().orElseThrow(() -> new IllegalStateException("v35 lacks an unedited interior snow/bare control"));
            occupied.add(new BlockPos(cell.x() - width / 2, 0, cell.z() - depth / 2));
            sites.add(site(positive ? "positive-snow" : "bare-control", scene, control, cell.x(), cell.z()));
        }
        Set<ChunkPos> chunks = new LinkedHashSet<>();
        for (Site site : sites) chunks.add(new ChunkPos(Math.floorDiv(site.localX() - width / 2, 16),
                Math.floorDiv(site.localZ() - depth / 2, 16)));
        // Read Anvil status BEFORE requesting a chunk, so regeneration cannot masquerade as persistence.
        if (reopen) for (ChunkPos pos : chunks) {
            var saved = V5S1WorldProbe.savedChunk(root.resolve("v5-s1-world"), pos);
            if (saved == null || saved.read("Status", ChunkStatus.CODEC).orElseThrow() != ChunkStatus.FULL
                    || saved.getInt("xPos").orElseThrow() != pos.x()
                    || saved.getInt("zPos").orElseThrow() != pos.z()
                    || saved.getInt("yPos").orElseThrow() != -128)
                throw new IllegalStateException("Missing saved FULL high-world v35 witness chunk " + pos);
        }

        StringBuilder manifest = new StringBuilder("# v35 heterogeneous source and sheltered snow; actual_world=true; client=false; calibrated=false\n");
        manifest.append("generation_identity=").append(expectedIdentity).append('\n')
                .append("scene_fingerprint=").append(scene.fingerprint()).append('\n')
                .append("history_fingerprint=").append(scene.history().fingerprint()).append('\n')
                .append("snow_fingerprint=").append(scene.snow().fingerprint()).append('\n')
                .append("control_scene_fingerprint=").append(control.fingerprint()).append('\n')
                .append("control_history_fingerprint=").append(control.history().fingerprint()).append('\n')
                .append("control_snow_fingerprint=").append(control.snow().fingerprint()).append('\n')
                .append("snow_forcing=").append(scene.snow().forcing()).append('\n')
                .append("bedrock_delta_m=").append(bedrockDelta).append('\n')
                .append("mapped_bedrock_delta_blocks=").append(mappedDelta).append('\n')
                .append("kind\tworld_x\tworld_z\tlocal_x\tlocal_z\tbedrock_y\tcontrol_bedrock_y\t")
                .append("surface_y\tcontrol_surface_y\tbedrock_m\tcontrol_bedrock_m\t")
                .append("surface_m\tcontrol_surface_m\tsnow_layers\tnative_rock\tnative_snow\tcontrol_at_actual_rock\n");
        var cursor = new BlockPos.MutableBlockPos();
        int positiveLayers = -1, bareLayers = -1;
        long reads = 0;
        for (Site site : sites) {
            int wx = site.localX() - width / 2, wz = site.localZ() - depth / 2;
            var chunk = level.getChunk(Math.floorDiv(wx, 16), Math.floorDiv(wz, 16));
            BlockState nativeRock = null, nativeSnow = null;
            for (int y = level.getMinY(); y <= level.getMaxY(); y++) {
                BlockState state = chunk.getBlockState(cursor.set(wx, y, wz));
                reads++;
                if (!state.equals(generator.expectedState(wx, y, wz)))
                    throw new IllegalStateException("v35 native full-column mismatch at " + cursor);
                if (y == site.actual().bedrockTopY()) nativeRock = state;
                if (y == site.actual().surfaceY() + 1) nativeSnow = state;
            }
            if (nativeRock == null || nativeSnow == null
                    || !nativeRock.equals(V5S1NativeChunk.rockState(site.actual().lithology()))
                    || site.actual().snowLayers() > 0 && (!nativeSnow.is(Blocks.SNOW)
                        || nativeSnow.getValue(SnowLayerBlock.LAYERS) != site.actual().snowLayers())
                    || site.actual().snowLayers() == 0 && !nativeSnow.isAir())
                throw new IllegalStateException("v35 mapped rock/snow differs from actual column at " + wx + "," + wz);
            BlockState controlAtRock = V5S1NativeChunk.state(site.control(), site.actual().bedrockTopY());
            if (site.kind().equals("terrain-witness") && nativeRock.equals(controlAtRock))
                throw new IllegalStateException("v35 witness lacks an actual rock/non-rock v33 contrast");
            if (site.kind().equals("positive-snow")) positiveLayers = site.actual().snowLayers();
            if (site.kind().equals("bare-control")) bareLayers = site.actual().snowLayers();
            var actualField = scene.reconstruction().finalField().sample(site.localX(), site.localZ());
            var controlField = control.reconstruction().finalField().sample(site.localX(), site.localZ());
            manifest.append(site.kind()).append('\t').append(wx).append('\t').append(wz).append('\t')
                    .append(site.localX()).append('\t').append(site.localZ()).append('\t')
                    .append(site.actual().bedrockTopY()).append('\t').append(site.control().bedrockTopY()).append('\t')
                    .append(site.actual().surfaceY()).append('\t').append(site.control().surfaceY()).append('\t')
                    .append(actualField.bedrockYMetres()).append('\t').append(controlField.bedrockYMetres()).append('\t')
                    .append(actualField.surfaceYMetres()).append('\t').append(controlField.surfaceYMetres()).append('\t')
                    .append(site.actual().snowLayers()).append('\t').append(nativeRock).append('\t')
                    .append(nativeSnow).append('\t').append(controlAtRock).append('\n');
        }
        if (positiveLayers < 1 || bareLayers != 0 || sites.size() != 7 || reads != 7L * 8192)
            throw new IllegalStateException("v35 native witness does not cover seven complete high-world columns and snow controls");
        manifest.append("native_block_reads=").append(reads).append('\n');
        String text = manifest.toString();
        Path fresh = root.resolve("heterogeneous-snow-sites-fresh.tsv");
        if (reopen && !Files.readString(fresh).equals(text))
            throw new IllegalStateException("v35 terrain/snow witness manifest differs after reopen");
        Files.writeString(reopen ? root.resolve("heterogeneous-snow-sites-reopen.tsv") : fresh,
                text, StandardOpenOption.CREATE_NEW);
        String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(text.getBytes(StandardCharsets.UTF_8)));
        String tp = "/tp @s " + (WITNESS_X - width / 2) + " " + (witness.highestOccupiedY() + 4)
                + " " + (WITNESS_Z - depth / 2);
        GeoLab.LOGGER.info("V5_S1_HETEROGENEOUS_SNOW_WORLD_OK reopen={} tp={} bedrock_delta_m={} mapped_blocks={} positive_snow_layers={} bare_snow_layers={} native_block_reads={} actual_world=true client=false calibrated=false",
                reopen, tp, bedrockDelta, mappedDelta, positiveLayers, bareLayers, reads);
        return new Result(digest, bedrockDelta, mappedDelta, positiveLayers, bareLayers, reads, sites.size(), tp);
    }

    private static Site site(String kind, V5S1Scene scene, V5S1Scene control, int x, int z) {
        var actual = V5S1BlockMapper.column(scene, x, z);
        var before = V5S1BlockMapper.column(control, x, z);
        var physical = scene.reconstruction().finalField().sample(x, z);
        if (actual.bedrockTopY() != (int) Math.floor(physical.bedrockYMetres())
                || actual.surfaceY() != (int) Math.floor(physical.surfaceYMetres())
                || actual.snowLayers() != scene.snow().layers(x, z)
                || actual.lithology() != V5S1Lithology.at(scene.request().seed(), x, z))
            throw new IllegalStateException("v35 witness integer/material projection differs from its physical field");
        return new Site(kind, x, z, actual, before);
    }
}
