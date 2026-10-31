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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** QA-only actual-column witness for solver-funded v24 valley sediment. */
final class V5S1ValleyFillWorldProbe {
    private static final double MIN_PHYSICAL_THICKNESS_GAIN_METRES = .05;

    record Result(String sitesSha256, int extraSedimentBlocks, int candidateColumns,
                  double physicalThicknessGainMetres, String tp) {}
    private record Site(int x, int z, V5S1BlockColumn actual, V5S1BlockColumn control,
                        PhysicalColumn actualPhysical, PhysicalColumn controlPhysical,
                        double thicknessGainMetres, int extraBlocks, int witnessY) {}
    private record PhysicalColumn(double rockYMetres, double surfaceYMetres,
                                  double bulkThicknessMetres) {}

    private V5S1ValleyFillWorldProbe() {}

    static Result run(ServerLevel level, V5S1ChunkGenerator generator, Path root, boolean reopen) throws Exception {
        var scene = generator.requireScene();
        if (!V5S1SceneGenerator.VALLEY_FILL_MODEL_VERSION.equals(generator.modelVersion())
                || !V5S1SceneGenerator.VALLEY_FILL_MODEL_VERSION.equals(scene.history().context().parentId())
                || scene.request().seed() != 73)
            throw new IllegalStateException("Valley-fill native probe requires the exact v24 model and seed 73");
        var control = V5S1SceneGenerator.generateHangingValley(scene.request());
        int extentX = (int) ((scene.request().width() - 1) * scene.request().cellSizeMetres());
        int extentZ = (int) ((scene.request().depth() - 1) * scene.request().cellSizeMetres());
        int candidates = 0;
        Site best = null;
        double step = scene.request().cellSizeMetres();
        for (int x = (int) Math.ceil(.38 * extentX); x < extentX; x++) for (int z = 0; z < extentZ; z++) {
            if (Math.abs(z - centralTrunkCentreMetres(scene.request(), x)) > 2.2 * step) continue;
            var actual = V5S1BlockMapper.column(scene, x, z);
            var baseline = V5S1BlockMapper.column(control, x, z);
            int extra = actual.surfaceY() - actual.bedrockTopY()
                    - (baseline.surfaceY() - baseline.bedrockTopY());
            if (extra < 1) continue;
            var actualPhysical = physicalColumn(scene, x, z);
            var controlPhysical = physicalColumn(control, x, z);
            double thicknessGain = actualPhysical.bulkThicknessMetres()
                    - controlPhysical.bulkThicknessMetres();
            if (thicknessGain < MIN_PHYSICAL_THICKNESS_GAIN_METRES) continue;
            int witnessY = Integer.MIN_VALUE;
            for (int y = actual.surfaceY(); y > actual.bedrockTopY(); y--) {
                if (V5S1NativeChunk.state(actual, y).is(Blocks.GRAVEL)
                        && !V5S1NativeChunk.state(baseline, y).is(Blocks.GRAVEL)) { witnessY = y; break; }
            }
            if (witnessY == Integer.MIN_VALUE) continue;
            int worldX = x - extentX / 2, worldZ = z - extentZ / 2;
            if (!level.getWorldBorder().isWithinBounds(new BlockPos(worldX, witnessY, worldZ))) continue;
            candidates++;
            if (best == null || thicknessGain > best.thicknessGainMetres())
                best = new Site(worldX, worldZ, actual, baseline, actualPhysical, controlPhysical,
                        thicknessGain, extra, witnessY);
        }
        if (best == null || candidates < 16)
            throw new IllegalStateException("Valley fill lacks sixteen native-visible added sediment columns");
        var pos = new ChunkPos(Math.floorDiv(best.x(), 16), Math.floorDiv(best.z(), 16));
        if (reopen) {
            var saved = V5S1WorldProbe.savedChunk(root.resolve("v5-s1-world"), pos);
            if (saved == null || saved.read("Status", ChunkStatus.CODEC).orElseThrow() != ChunkStatus.FULL
                    || saved.getInt("xPos").orElseThrow() != pos.x()
                    || saved.getInt("zPos").orElseThrow() != pos.z())
                throw new IllegalStateException("Valley-fill witness lacks its previously saved FULL chunk");
        }
        var chunk = level.getChunk(pos.x(), pos.z());
        var cursor = new BlockPos.MutableBlockPos();
        for (int y = level.getMinY(); y <= level.getMaxY(); y++)
            if (!chunk.getBlockState(cursor.set(best.x(), y, best.z()))
                    .equals(generator.expectedState(best.x(), y, best.z())))
                throw new IllegalStateException("Valley-fill native column differs from frozen state at " + cursor);
        var nativeWitness = chunk.getBlockState(cursor.set(best.x(), best.witnessY(), best.z()));
        var baselineWitness = V5S1NativeChunk.state(best.control(), best.witnessY());
        if (!nativeWitness.is(Blocks.GRAVEL) || nativeWitness.equals(baselineWitness))
            throw new IllegalStateException("Valley-fill witness lacks an actual GRAVEL change from v23");
        String manifest = "# QA-only solver-funded v24 valley fill;actual_world=true;calibrated=false\n"
                + "# history=" + scene.fingerprint() + " control_v23=" + control.fingerprint() + "\n"
                + "# min_continuous_thickness_gain_m=" + MIN_PHYSICAL_THICKNESS_GAIN_METRES
                + "; downstream_start_grid_fraction=0.38; central_trunk_halfwidth_grid_cells=2.2\n"
                + "# candidate_columns=" + candidates + "\n"
                + "world_x\tworld_z\tactual_rock_y_m\tactual_surface_y_m\tactual_bulk_thickness_m"
                + "\tv23_rock_y_m\tv23_surface_y_m\tv23_bulk_thickness_m"
                + "\tdelta_rock_y_m\tdelta_surface_y_m\tdelta_bulk_thickness_m"
                + "\textra_sediment_blocks\twitness_y\tactual_state\tv23_state\n"
                + best.x() + "\t" + best.z() + "\t" + best.actualPhysical().rockYMetres() + "\t"
                + best.actualPhysical().surfaceYMetres() + "\t" + best.actualPhysical().bulkThicknessMetres() + "\t"
                + best.controlPhysical().rockYMetres() + "\t" + best.controlPhysical().surfaceYMetres() + "\t"
                + best.controlPhysical().bulkThicknessMetres() + "\t"
                + (best.actualPhysical().rockYMetres() - best.controlPhysical().rockYMetres()) + "\t"
                + (best.actualPhysical().surfaceYMetres() - best.controlPhysical().surfaceYMetres()) + "\t"
                + best.thicknessGainMetres() + "\t"
                + best.extraBlocks() + "\t" + best.witnessY()
                + "\t" + nativeWitness + "\t" + baselineWitness + "\n";
        Path fresh = root.resolve("valley-fill-sites-fresh.tsv");
        if (reopen && !Files.readString(fresh).equals(manifest))
            throw new IllegalStateException("Valley-fill manifest differs after independent reopen");
        Files.writeString(reopen ? root.resolve("valley-fill-sites-reopen.tsv") : fresh, manifest,
                StandardOpenOption.CREATE_NEW);
        String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(manifest.getBytes(StandardCharsets.UTF_8)));
        String tp = "/tp @s " + best.x() + " " + (best.actual().highestOccupiedY() + 4) + " " + best.z();
        GeoLab.LOGGER.info("V5_S1_VALLEY_FILL_WORLD_OK reopen={} tp={} candidates={} extra_sediment_blocks={} actual_world=true client=false",
                reopen, tp, candidates, best.extraBlocks());
        return new Result(digest, best.extraBlocks(), candidates, best.thicknessGainMetres(), tp);
    }

    private static PhysicalColumn physicalColumn(com.geolab.worldgen.v5.V5S1Scene scene, int x, int z) {
        var column = scene.reconstruction().finalField().sample(x, z);
        return new PhysicalColumn(column.bedrockYMetres(), column.surfaceYMetres(),
                column.bulkSedimentThicknessMetres());
    }

    private static double centralTrunkCentreMetres(com.geolab.worldgen.v5.V5S1SceneRequest request,
                                                    double xMetres) {
        // Mirror the inherited package-private centreline without widening its production API.
        double gridX = xMetres / request.cellSizeMetres();
        double confluence = (request.width() - 1) * .38;
        double span = request.width() - 1 - confluence;
        double r = clamp((gridX - confluence) / span, 0, 1);
        double envelope = smoothstep(r) * (1 - smoothstep(r));
        return (request.outletZ() + 1.25 * envelope) * request.cellSizeMetres();
    }

    private static double smoothstep(double value) {
        double t = clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
