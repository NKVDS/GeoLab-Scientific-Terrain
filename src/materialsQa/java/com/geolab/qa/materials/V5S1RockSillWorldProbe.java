package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.v5.V5S1BlockColumn;
import com.geolab.worldgen.v5.V5S1BlockMapper;
import com.geolab.worldgen.v5.V5S1ChunkGenerator;
import com.geolab.worldgen.v5.V5S1InheritedRockSill;
import com.geolab.worldgen.v5.V5S1NativeChunk;
import com.geolab.worldgen.v5.V5S1Scene;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Bounded QA-only native witnesses; no calibrated origin or hydraulic claim. */
final class V5S1RockSillWorldProbe {
    record Result(int nativeSites, int alteredRejections, double minimumLocalIncisionMetres,
                  String sitesSha256, String noSillHistory, String tp) {}
    static Result empty(String reason) { return new Result(0, 0, 0, reason, "", ""); }
    private record Site(int x, int z, V5S1BlockColumn actual, V5S1BlockColumn noSill,
                        double initialRock, double finalRock, double noSillFinalRock) {
        double incision() { return initialRock - finalRock; }
    }
    private V5S1RockSillWorldProbe() {}

    static Result run(ServerLevel level, V5S1ChunkGenerator generator, Path root, boolean reopen,
                      BlockPos marker, BlockPos editedSnow) throws Exception {
        var scene = generator.requireScene();
        if (scene.request().seed() != 73)
            throw new IllegalStateException("Rock-sill native probe is bounded to delivery seed 73");
        var noSill = V5S1InheritedFeatureControl.withoutRockSill(scene);
        scene.history().requireComplete();
        noSill.history().requireComplete();
        if (!scene.request().equals(noSill.request())
                || !scene.history().context().equals(noSill.history().context())
                || !scene.history().planFingerprint().equals(noSill.history().planFingerprint())
                || scene.history().history().size() != 4 || noSill.history().history().size() != 4
                || scene.history().meshFingerprint().equals(noSill.history().meshFingerprint())
                || !scene.reconstruction().triangles().equals(noSill.reconstruction().triangles()))
            throw new IllegalStateException("Rock-sill control must change inherited relief only, with the same four-epoch plan/topology");
        var initial = scene.history().initialNodes();
        var controlInitial = noSill.history().initialNodes();
        if (initial.size() != controlInitial.size())
            throw new IllegalStateException("Rock-sill control changed initial node count");
        boolean changedInitialRock = false;
        for (int i = 0; i < initial.size(); i++) {
            var actual = initial.get(i);
            var control = controlInitial.get(i);
            double relief = V5S1InheritedRockSill.reliefMetres(scene.request(), actual.xMetres(), actual.zMetres());
            if (!actual.id().equals(control.id()) || actual.xMetres() != control.xMetres()
                    || actual.zMetres() != control.zMetres() || actual.areaSquareMetres() != control.areaSquareMetres()
                    || actual.sedimentBulkThicknessMetres() != control.sedimentBulkThicknessMetres()
                    || actual.porosity() != control.porosity()
                    || !(relief >= 0) || !Double.isFinite(relief)
                    || Math.abs(actual.bedrockYMetres() - control.bedrockYMetres() - relief) > 1e-9)
                throw new IllegalStateException("Rock-sill initial control changed more than supplied positive relief: " + actual.id());
            changedInitialRock |= relief > 0;
        }
        if (!changedInitialRock) throw new IllegalStateException("Rock-sill control has no supplied positive relief difference");
        int extentX = (int) ((scene.request().width() - 1) * scene.request().cellSizeMetres());
        int extentZ = (int) ((scene.request().depth() - 1) * scene.request().cellSizeMetres());
        var candidates = new ArrayList<Site>();
        for (int z = 0; z <= extentZ; z++) {
            for (int x = 0; x <= extentX; x++) {
                if (!V5S1InheritedRockSill.supports(scene.request(), x, z)) continue;
                int worldX = x - extentX / 2, worldZ = z - extentZ / 2;
                if (worldX == marker.getX() && worldZ == marker.getZ()
                        || worldX == editedSnow.getX() && worldZ == editedSnow.getZ()
                        || !level.getWorldBorder().isWithinBounds(new BlockPos(worldX, 0, worldZ))
                        || !generator.isPlayable() && new ChunkPos(Math.floorDiv(worldX, 16), Math.floorDiv(worldZ, 16))
                                .equals(new ChunkPos(-8, 7))) continue;
                var actual = V5S1BlockMapper.column(scene, x, z);
                if (actual.surfaceY() != actual.bedrockTopY() || actual.snowLayers() != 0) continue;
                var control = V5S1BlockMapper.column(noSill, x, z);
                double initialRock = scene.reconstruction().initial().sample(x, z).bedrockYMetres();
                double finalRock = scene.reconstruction().finalField().sample(x, z).bedrockYMetres();
                double initialControl = noSill.reconstruction().initial().sample(x, z).bedrockYMetres();
                double controlRock = noSill.reconstruction().finalField().sample(x, z).bedrockYMetres();
                if (!(initialRock > initialControl && initialRock > finalRock)
                        || V5S1NativeChunk.state(actual, actual.bedrockTopY())
                                .equals(V5S1NativeChunk.state(control, actual.bedrockTopY()))) continue;
                candidates.add(new Site(worldX, worldZ, actual, control, initialRock, finalRock, controlRock));
            }
        }
        var sites = candidates.stream().sorted(Comparator
                .comparingDouble((Site s) -> s.finalRock() - s.noSillFinalRock()).reversed()
                .thenComparingInt(Site::x).thenComparingInt(Site::z)).limit(4).toList();
        if (sites.size() < 2)
            throw new IllegalStateException("Rock sill lacks two native-eligible exposed rock witnesses with positive local incision and no-sill differences");
        // The reopen check reads saved NBT before requesting any witness chunk.
        if (reopen) {
            var checked = new HashSet<ChunkPos>();
            for (var site : sites) {
                var pos = new ChunkPos(Math.floorDiv(site.x(), 16), Math.floorDiv(site.z(), 16));
                if (!checked.add(pos)) continue;
                var saved = V5S1WorldProbe.savedChunk(root.resolve("v5-s1-world"), pos);
                if (saved == null || saved.read("Status", ChunkStatus.CODEC).orElseThrow() != ChunkStatus.FULL
                        || saved.getInt("xPos").orElseThrow() != pos.x() || saved.getInt("zPos").orElseThrow() != pos.z())
                    throw new IllegalStateException("Rock-sill reopen lacks previously saved FULL chunk: " + pos);
            }
        }
        var rows = new StringBuilder("# QA-only inherited rock sill;actual_world=true;calibrated=false;glacial_origin=false\n")
                .append("# history=").append(scene.fingerprint()).append(" no_sill_history=").append(noSill.fingerprint())
                .append(" plan=").append(scene.history().planFingerprint()).append('\n')
                .append("world_x\tworld_z\trock_y\tno_sill_rock_y\tinitial_rock_m\tfinal_rock_m\tno_sill_final_rock_m\tlocal_incision_m\tactual_state\tno_sill_state\n");
        int altered = 0;
        double minimumIncision = Double.POSITIVE_INFINITY;
        for (var site : sites) {
            requireNative(level, generator, site);
            var pos = new BlockPos(site.x(), site.actual().bedrockTopY(), site.z());
            var original = level.getBlockState(pos);
            try {
                level.setBlock(pos, Blocks.DIAMOND_BLOCK.defaultBlockState(), 2);
                if (nativeMatches(level, generator, site))
                    throw new IllegalStateException("Rock-sill native predicate accepts altered rock: " + pos);
                altered++;
            } finally { level.setBlock(pos, original, 2); }
            requireNative(level, generator, site);
            minimumIncision = Math.min(minimumIncision, site.incision());
            rows.append(site.x()).append('\t').append(site.z()).append('\t').append(site.actual().bedrockTopY())
                    .append('\t').append(site.noSill().bedrockTopY()).append('\t').append(site.initialRock())
                    .append('\t').append(site.finalRock()).append('\t').append(site.noSillFinalRock())
                    .append('\t').append(site.incision()).append('\t').append(original)
                    .append('\t').append(V5S1NativeChunk.state(site.noSill(), pos.getY())).append('\n');
        }
        String manifest = rows.toString();
        if (reopen && !Files.readString(root.resolve("rock-sill-sites-fresh.tsv")).equals(manifest))
            throw new IllegalStateException("Independently recomputed rock-sill manifest differs after reopen");
        Files.writeString(root.resolve(reopen ? "rock-sill-sites-reopen.tsv" : "rock-sill-sites-fresh.tsv"),
                manifest, StandardOpenOption.CREATE_NEW);
        String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(manifest.getBytes(StandardCharsets.UTF_8)));
        var first = sites.getFirst();
        String tp = "/tp @s " + first.x() + " " + (first.actual().surfaceY() + 2) + " " + first.z();
        GeoLab.LOGGER.info("V5_S1_ROCK_SILL_WORLD_OK reopen={} native_sites={} altered_rejections={} minimum_local_incision_m={} sites_sha256={} no_sill_history={} tp={} actual_world=true client=false calibrated=false glacial_origin=false",
                reopen, sites.size(), altered, minimumIncision, digest, noSill.fingerprint(), tp);
        return new Result(sites.size(), altered, minimumIncision, digest, noSill.fingerprint(), tp);
    }

    private static void requireNative(ServerLevel level, V5S1ChunkGenerator generator, Site site) {
        if (!nativeMatches(level, generator, site))
            throw new IllegalStateException("Rock-sill native exposed rock/full column/no-sill difference disagrees: " + site);
    }

    private static boolean nativeMatches(ServerLevel level, V5S1ChunkGenerator generator, Site site) {
        if (!generator.column(site.x(), site.z()).orElseThrow().equals(site.actual())) return false;
        var chunk = level.getChunk(Math.floorDiv(site.x(), 16), Math.floorDiv(site.z(), 16));
        var cursor = new BlockPos.MutableBlockPos();
        for (int y = level.getMinY(); y <= level.getMaxY(); y++)
            if (!chunk.getBlockState(cursor.set(site.x(), y, site.z()))
                    .equals(generator.expectedState(site.x(), y, site.z()))) return false;
        int y = site.actual().bedrockTopY();
        return chunk.getBlockState(cursor.set(site.x(), y + 1, site.z())).isAir()
                && !chunk.getBlockState(cursor.set(site.x(), y, site.z()))
                        .equals(V5S1NativeChunk.state(site.noSill(), y));
    }
}
