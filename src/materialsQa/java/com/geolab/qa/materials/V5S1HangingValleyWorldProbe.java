package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.v5.V5S1BlockColumn;
import com.geolab.worldgen.v5.V5S1BlockMapper;
import com.geolab.worldgen.v5.V5S1ChunkGenerator;
import com.geolab.worldgen.v5.V5S1NativeChunk;
import com.geolab.worldgen.v5.V5S1SceneGenerator;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** QA-only native witness for the bounded v23 hanging-valley mouth relief. */
final class V5S1HangingValleyWorldProbe {
    record Result(String sitesSha256, int surfaceDifference, String tp) {}

    private record Site(int x, int z, V5S1BlockColumn actual, V5S1BlockColumn control, int difference) {}

    private V5S1HangingValleyWorldProbe() {}

    static Result run(ServerLevel level, V5S1ChunkGenerator generator, Path root, boolean reopen) throws Exception {
        var scene = generator.requireScene();
        if (!V5S1SceneGenerator.HANGING_VALLEY_MODEL_VERSION.equals(generator.modelVersion())
                || !V5S1SceneGenerator.HANGING_VALLEY_MODEL_VERSION.equals(scene.history().context().parentId())
                || scene.request().seed() != 73)
            throw new IllegalStateException("Hanging-valley native probe requires the v23 model at delivery seed 73");

        var control = V5S1SceneGenerator.generateMainTrunkProfile(scene.request());
        int extentX = (int) ((scene.request().width() - 1) * scene.request().cellSizeMetres());
        int extentZ = (int) ((scene.request().depth() - 1) * scene.request().cellSizeMetres());
        int minX = (int) Math.ceil((scene.request().width() - 1) * .20 * scene.request().cellSizeMetres());
        int maxX = (int) Math.floor((scene.request().width() - 1) * .38 * scene.request().cellSizeMetres());
        Site best = null;
        for (int x = minX; x <= maxX; x++) for (int z = 0; z <= extentZ; z++) {
            int worldX = x - extentX / 2, worldZ = z - extentZ / 2;
            if (!level.getWorldBorder().isWithinBounds(new BlockPos(worldX, 0, worldZ))) continue;
            var actual = generator.column(worldX, worldZ).orElseThrow();
            var baseline = V5S1BlockMapper.column(control, x, z);
            int difference = baseline.surfaceY() - actual.surfaceY();
            if (difference < 1) continue;
            int differenceY = actual.highestOccupiedY() + 1;
            if (V5S1NativeChunk.state(actual, differenceY).equals(V5S1NativeChunk.state(baseline, differenceY))) continue;
            var candidate = new Site(worldX, worldZ, actual, baseline, difference);
            if (best == null || candidate.difference() > best.difference()
                    || candidate.difference() == best.difference()
                            && (candidate.x() < best.x() || candidate.x() == best.x() && candidate.z() < best.z()))
                best = candidate;
        }
        if (best == null)
            throw new IllegalStateException("V23 hanging-valley mouth has no native-eligible one-block surface difference from v22");

        var chunkPos = new ChunkPos(Math.floorDiv(best.x(), 16), Math.floorDiv(best.z(), 16));
        if (reopen) {
            var saved = V5S1WorldProbe.savedChunk(root.resolve("v5-s1-world"), chunkPos);
            if (saved == null || saved.read("Status", ChunkStatus.CODEC).orElseThrow() != ChunkStatus.FULL
                    || saved.getInt("xPos").orElseThrow() != chunkPos.x()
                    || saved.getInt("zPos").orElseThrow() != chunkPos.z())
                throw new IllegalStateException("Hanging-valley reopen lacks previously saved FULL chunk: " + chunkPos);
        }
        var chunk = level.getChunk(chunkPos.x(), chunkPos.z());
        var cursor = new BlockPos.MutableBlockPos();
        for (int y = level.getMinY(); y <= level.getMaxY(); y++)
            if (!chunk.getBlockState(cursor.set(best.x(), y, best.z()))
                    .equals(generator.expectedState(best.x(), y, best.z())))
                throw new IllegalStateException("Hanging-valley native column differs from generator at " + cursor);
        int differenceY = best.actual().highestOccupiedY() + 1;
        if (chunk.getBlockState(cursor.set(best.x(), differenceY, best.z()))
                .equals(V5S1NativeChunk.state(best.control(), differenceY)))
            throw new IllegalStateException("Hanging-valley native witness has no v22 control state difference");

        String manifest = "# QA-only v23 hanging-valley mouth;actual_world=true;calibrated=false;origin_claim=false\n"
                + "# history=" + scene.fingerprint() + " control_v22=" + control.fingerprint() + "\n"
                + "world_x\tworld_z\tactual_surface_y\tv22_surface_y\tsurface_difference\tdifference_y\tactual_state\tv22_state\n"
                + best.x() + "\t" + best.z() + "\t" + best.actual().surfaceY() + "\t"
                + best.control().surfaceY() + "\t" + best.difference() + "\t" + differenceY + "\t"
                + chunk.getBlockState(cursor.set(best.x(), differenceY, best.z())) + "\t"
                + V5S1NativeChunk.state(best.control(), differenceY) + "\n";
        Path freshPath = root.resolve("hanging-valley-sites-fresh.tsv");
        if (reopen && !Files.readString(freshPath).equals(manifest))
            throw new IllegalStateException("Independently recomputed hanging-valley manifest differs after reopen");
        Files.writeString(reopen ? root.resolve("hanging-valley-sites-reopen.tsv") : freshPath, manifest,
                StandardOpenOption.CREATE_NEW);
        String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(manifest.getBytes(StandardCharsets.UTF_8)));
        String tp = "/tp @s " + best.x() + " " + (best.actual().highestOccupiedY() + 4) + " " + best.z();
        GeoLab.LOGGER.info("V5_S1_HANGING_VALLEY_WORLD_OK reopen={} tp={} model={} actual_world=true client=false",
                reopen, tp, scene.history().context().parentId());
        return new Result(digest, best.difference(), tp);
    }
}
