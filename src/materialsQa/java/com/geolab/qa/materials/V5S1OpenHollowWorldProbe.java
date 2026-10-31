package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.v5.V5S1BlockColumn;
import com.geolab.worldgen.v5.V5S1BlockMapper;
import com.geolab.worldgen.v5.V5S1ChunkGenerator;
import com.geolab.worldgen.v5.V5S1InheritedOpenHollow;
import com.geolab.worldgen.v5.V5S1NativeChunk;
import com.geolab.worldgen.v5.V5S1Scene;
import com.geolab.worldgen.v5.V5S1SceneGenerator;
import com.geolab.worldgen.v5.V5S1SceneRequest;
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

/** Bounded QA-only native geometry witnesses, not an origin or pond claim. */
final class V5S1OpenHollowWorldProbe {
    record Result(int nativeSites, int alteredRejections, double minimumLoweringMetres,
                  String sitesSha256, String noHollowHistory, String tp) {}
    static Result empty(String reason) { return new Result(0, 0, 0, reason, "", ""); }
    private record Site(int x, int z, V5S1BlockColumn actual, V5S1BlockColumn noHollow,
                        double suppliedDepth, double initialRock, double noHollowInitialRock,
                        double finalRock, double noHollowFinalRock) {
        double lowering() { return noHollowFinalRock - finalRock; }
    }
    private V5S1OpenHollowWorldProbe() {}

    static Result run(ServerLevel level, V5S1ChunkGenerator generator, Path root, boolean reopen,
                      BlockPos marker, BlockPos editedSnow) throws Exception {
        var scene = generator.requireScene();
        if (scene.request().seed() != 73
                || !V5S1SceneGenerator.MODEL_VERSION.equals("v5-s1-inherited-open-hollow-history-v17"))
            throw new IllegalStateException("Open-hollow native probe is bounded to v17 delivery seed 73");
        var method = V5S1SceneGenerator.class.getDeclaredMethod("generateWithoutInheritedHollow", V5S1SceneRequest.class);
        method.setAccessible(true);
        var noHollow = (V5S1Scene) method.invoke(null, scene.request());
        scene.history().requireComplete();
        noHollow.history().requireComplete();
        if (!scene.request().equals(noHollow.request())
                || !scene.history().context().equals(noHollow.history().context())
                || !scene.history().planFingerprint().equals(noHollow.history().planFingerprint())
                || scene.history().history().size() != 4 || noHollow.history().history().size() != 4
                || scene.history().meshFingerprint().equals(noHollow.history().meshFingerprint())
                || !scene.reconstruction().triangles().equals(noHollow.reconstruction().triangles()))
            throw new IllegalStateException("Open-hollow control must change inherited negative relief only, with the same four-epoch plan/context/topology");
        var initial = scene.history().initialNodes();
        var controlInitial = noHollow.history().initialNodes();
        if (initial.size() != controlInitial.size())
            throw new IllegalStateException("Open-hollow control changed initial node count");
        boolean changedInitialRock = false;
        for (int i = 0; i < initial.size(); i++) {
            var actual = initial.get(i);
            var control = controlInitial.get(i);
            double depth = V5S1InheritedOpenHollow.depthMetres(scene.request(), actual.xMetres(), actual.zMetres());
            if (!actual.id().equals(control.id()) || actual.xMetres() != control.xMetres()
                    || actual.zMetres() != control.zMetres() || actual.areaSquareMetres() != control.areaSquareMetres()
                    || actual.sedimentBulkThicknessMetres() != control.sedimentBulkThicknessMetres()
                    || actual.porosity() != control.porosity() || !(depth >= 0) || !Double.isFinite(depth)
                    || Math.abs(control.bedrockYMetres() - actual.bedrockYMetres() - depth) > 1e-9)
                throw new IllegalStateException("Open-hollow initial control changed more than the supplied negative relief: " + actual.id());
            changedInitialRock |= depth > 0;
        }
        if (!changedInitialRock) throw new IllegalStateException("Open-hollow control has no supplied negative relief difference");
        int extentX = (int) ((scene.request().width() - 1) * scene.request().cellSizeMetres());
        int extentZ = (int) ((scene.request().depth() - 1) * scene.request().cellSizeMetres());
        var candidates = new ArrayList<Site>();
        for (int z = 0; z <= extentZ; z++) {
            for (int x = 0; x <= extentX; x++) {
                if (!V5S1InheritedOpenHollow.supports(scene.request(), x, z)) continue;
                int worldX = x - extentX / 2, worldZ = z - extentZ / 2;
                if (worldX == marker.getX() && worldZ == marker.getZ()
                        || worldX == editedSnow.getX() && worldZ == editedSnow.getZ()
                        || !level.getWorldBorder().isWithinBounds(new BlockPos(worldX, 0, worldZ))
                        || !generator.isPlayable() && new ChunkPos(Math.floorDiv(worldX, 16), Math.floorDiv(worldZ, 16))
                                .equals(new ChunkPos(-8, 7))) continue;
                var actual = V5S1BlockMapper.column(scene, x, z);
                // Snow may cover the exposed rock, but gravel may not masquerade as exposed bedrock.
                if (actual.surfaceY() != actual.bedrockTopY()) continue;
                var control = V5S1BlockMapper.column(noHollow, x, z);
                double suppliedDepth = V5S1InheritedOpenHollow.depthMetres(scene.request(), x, z);
                double initialRock = scene.reconstruction().initial().sample(x, z).bedrockYMetres();
                double controlInitialRock = noHollow.reconstruction().initial().sample(x, z).bedrockYMetres();
                double finalRock = scene.reconstruction().finalField().sample(x, z).bedrockYMetres();
                double controlRock = noHollow.reconstruction().finalField().sample(x, z).bedrockYMetres();
                int differenceY = actual.bedrockTopY() + 1;
                if (!(suppliedDepth > 0 && controlInitialRock > initialRock && controlRock > finalRock)
                        || control.bedrockTopY() <= actual.bedrockTopY()
                        || V5S1NativeChunk.state(actual, differenceY).equals(V5S1NativeChunk.state(control, differenceY))) continue;
                candidates.add(new Site(worldX, worldZ, actual, control, suppliedDepth, initialRock,
                        controlInitialRock, finalRock, controlRock));
            }
        }
        var sites = candidates.stream().sorted(Comparator.comparingDouble(Site::lowering).reversed()
                .thenComparingInt(Site::x).thenComparingInt(Site::z)).limit(4).toList();
        if (sites.size() < 2)
            throw new IllegalStateException("Open hollow lacks two native-eligible exposed bedrock witnesses with positive geometric lowering and integer no-hollow differences");
        // Read the prior saved NBT before requesting any witness chunk on reopen.
        if (reopen) {
            var checked = new HashSet<ChunkPos>();
            for (var site : sites) {
                var pos = new ChunkPos(Math.floorDiv(site.x(), 16), Math.floorDiv(site.z(), 16));
                if (!checked.add(pos)) continue;
                var saved = V5S1WorldProbe.savedChunk(root.resolve("v5-s1-world"), pos);
                if (saved == null || saved.read("Status", ChunkStatus.CODEC).orElseThrow() != ChunkStatus.FULL
                        || saved.getInt("xPos").orElseThrow() != pos.x() || saved.getInt("zPos").orElseThrow() != pos.z())
                    throw new IllegalStateException("Open-hollow reopen lacks previously saved FULL chunk: " + pos);
            }
        }
        var rows = new StringBuilder("# QA-only inherited open hollow;actual_world=true;calibrated=false;origin_claim=false;pond_claim=false\n")
                .append("# history=").append(scene.fingerprint()).append(" no_hollow_history=").append(noHollow.fingerprint())
                .append(" plan=").append(scene.history().planFingerprint()).append(" context=")
                .append(scene.history().context().fingerprint()).append('\n')
                .append("world_x\tworld_z\trock_y\tno_hollow_rock_y\tsurface_y\tsnow_layers\tsupplied_depth_m\tinitial_rock_m\tno_hollow_initial_rock_m\tfinal_rock_m\tno_hollow_final_rock_m\tlowering_m\tdifference_y\tactual_bedrock_state\tactual_difference_state\tno_hollow_difference_state\n");
        int altered = 0;
        double minimumLowering = Double.POSITIVE_INFINITY;
        for (var site : sites) {
            requireNative(level, generator, site);
            var pos = new BlockPos(site.x(), site.actual().bedrockTopY(), site.z());
            var original = level.getBlockState(pos);
            try {
                level.setBlock(pos, Blocks.DIAMOND_BLOCK.defaultBlockState(), 2);
                if (nativeMatches(level, generator, site))
                    throw new IllegalStateException("Open-hollow native predicate accepts altered bedrock: " + pos);
                altered++;
            } finally { level.setBlock(pos, original, 2); }
            requireNative(level, generator, site);
            minimumLowering = Math.min(minimumLowering, site.lowering());
            int differenceY = pos.getY() + 1;
            rows.append(site.x()).append('\t').append(site.z()).append('\t').append(pos.getY())
                    .append('\t').append(site.noHollow().bedrockTopY()).append('\t').append(site.actual().surfaceY())
                    .append('\t').append(site.actual().snowLayers()).append('\t').append(site.suppliedDepth())
                    .append('\t').append(site.initialRock()).append('\t').append(site.noHollowInitialRock())
                    .append('\t').append(site.finalRock()).append('\t').append(site.noHollowFinalRock())
                    .append('\t').append(site.lowering()).append('\t').append(differenceY).append('\t').append(original)
                    .append('\t').append(level.getBlockState(pos.above()))
                    .append('\t').append(V5S1NativeChunk.state(site.noHollow(), differenceY)).append('\n');
        }
        String manifest = rows.toString();
        if (reopen && !Files.readString(root.resolve("open-hollow-sites-fresh.tsv")).equals(manifest))
            throw new IllegalStateException("Independently recomputed open-hollow manifest differs after reopen");
        Files.writeString(root.resolve(reopen ? "open-hollow-sites-reopen.tsv" : "open-hollow-sites-fresh.tsv"),
                manifest, StandardOpenOption.CREATE_NEW);
        String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(manifest.getBytes(StandardCharsets.UTF_8)));
        var first = sites.getFirst();
        String tp = "/tp @s " + first.x() + " " + (first.actual().highestOccupiedY() + 2) + " " + first.z();
        GeoLab.LOGGER.info("V5_S1_OPEN_HOLLOW_WORLD_OK reopen={} native_sites={} altered_rejections={} minimum_lowering_m={} sites_sha256={} no_hollow_history={} tp={} actual_world=true client=false calibrated=false origin_claim=false pond_claim=false",
                reopen, sites.size(), altered, minimumLowering, digest, noHollow.fingerprint(), tp);
        return new Result(sites.size(), altered, minimumLowering, digest, noHollow.fingerprint(), tp);
    }

    private static void requireNative(ServerLevel level, V5S1ChunkGenerator generator, Site site) {
        if (!nativeMatches(level, generator, site))
            throw new IllegalStateException("Open-hollow native exposed bedrock/full column/no-hollow difference disagrees: " + site);
    }

    private static boolean nativeMatches(ServerLevel level, V5S1ChunkGenerator generator, Site site) {
        if (!generator.column(site.x(), site.z()).orElseThrow().equals(site.actual())
                || site.actual().surfaceY() != site.actual().bedrockTopY()
                || site.noHollow().bedrockTopY() <= site.actual().bedrockTopY() || !(site.lowering() > 0)) return false;
        var chunk = level.getChunk(Math.floorDiv(site.x(), 16), Math.floorDiv(site.z(), 16));
        var cursor = new BlockPos.MutableBlockPos();
        for (int y = level.getMinY(); y <= level.getMaxY(); y++)
            if (!chunk.getBlockState(cursor.set(site.x(), y, site.z()))
                    .equals(generator.expectedState(site.x(), y, site.z()))) return false;
        int bedrockY = site.actual().bedrockTopY();
        int differenceY = bedrockY + 1;
        return chunk.getBlockState(cursor.set(site.x(), bedrockY, site.z())).equals(site.actual().lithology().nativeState())
                && chunk.getBlockState(cursor.set(site.x(), differenceY, site.z()))
                        .equals(V5S1NativeChunk.state(site.actual(), differenceY))
                && !chunk.getBlockState(cursor).equals(V5S1NativeChunk.state(site.noHollow(), differenceY));
    }
}
