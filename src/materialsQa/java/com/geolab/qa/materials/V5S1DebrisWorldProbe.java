package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.v5.V5S1ChunkGenerator;
import com.geolab.worldgen.v5.V5S1DebrisFeatureWitness;
import com.geolab.worldgen.v5.V5S1LiveObservation;
import com.geolab.worldgen.v5.V5S1NativeChunk;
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

/** Independent native reads of finite TALUS receiver sites; no cone or source allocation claim. */
final class V5S1DebrisWorldProbe {
    record Result(String fingerprint, String sitesSha256, int sites, int outsideBorder,
                  int projectionOmissions, int alteredSurfaceRejections) {}

    private V5S1DebrisWorldProbe() {}

    static Result run(ServerLevel level, V5S1ChunkGenerator generator, Path root, boolean reopen) throws Exception {
        var witness = V5S1DebrisFeatureWitness.compile(generator.requireScene());
        var rows = new StringBuilder("# witness=" + witness.fingerprint() + "\n"
                + "node\tcorridor\tlocal_x\tlocal_z\tworld_x\tsurface_y\tworld_z\tnet_input_solid_m3\tmodel_before_y\tmodel_after_y\tinteger_surface_change\tobservation\n");
        int checked = 0, outside = 0, alteredRejections = 0;
        var savedChunks = new java.util.HashSet<ChunkPos>();
        for (var site : witness.projectionSites()) {
            var pos = new BlockPos(site.worldX(), site.surfaceY(), site.worldZ());
            boolean inside = level.getWorldBorder().isWithinBounds(pos);
            if (inside) {
                var chunkPos = new ChunkPos(Math.floorDiv(pos.getX(), 16), Math.floorDiv(pos.getZ(), 16));
                if (reopen && savedChunks.add(chunkPos)) {
                    var saved = V5S1WorldProbe.savedChunk(root.resolve("v5-s1-world"), chunkPos);
                    if (saved == null || saved.read("Status", ChunkStatus.CODEC).orElseThrow() != ChunkStatus.FULL)
                        throw new IllegalStateException("Debris reopen requires a previously saved FULL chunk: " + chunkPos);
                }
                var projected = generator.column(site.worldX(), site.worldZ()).orElseThrow();
                if (projected.surfaceY() != site.surfaceY() || projected.surfaceY() <= projected.bedrockTopY())
                    throw new IllegalStateException("Debris site is not the bound finite sediment column: " + pos);
                // Read the native chunk, not the mapper's material enum. Every
                // projected sediment block down to the rock contact must exist.
                var chunk = level.getChunkAt(pos);
                for (int y = projected.bedrockTopY() + 1; y <= site.surfaceY(); y++) {
                    if (!chunk.getBlockState(new BlockPos(site.worldX(), y, site.worldZ())).is(Blocks.GRAVEL))
                        throw new IllegalStateException("Native TALUS receiver lost sediment: " + pos + " y=" + y);
                }
                if (!chunk.getBlockState(new BlockPos(site.worldX(), projected.bedrockTopY(), site.worldZ()))
                        .equals(V5S1NativeChunk.rockState(projected.lithology())))
                    throw new IllegalStateException("Native TALUS receiver lost its rock contact: " + pos);
                for (String label : java.util.List.of("geolab:debris_receiver", "geolab:debris_uplift", "geolab:debris_control")) {
                    boolean expected = switch (label) {
                        case "geolab:debris_uplift" -> site.profile().integerSurfaceChange() > 0;
                        case "geolab:debris_control" -> site.profile().integerSurfaceChange() == 0;
                        default -> true;
                    };
                    if (V5S1LiveObservation.matches(level, generator, site.worldX(), site.worldZ(), label, witness) != expected)
                        throw new IllegalStateException("Native debris label disagrees with bound profile: " + label + " at " + pos);
                }
                checked++;
                // A bounded fault injection exercises the same final live
                // predicate used by locate/teleport, then restores the world.
                if (alteredRejections == 0
                        && V5S1LiveObservation.matches(level, generator, site.worldX(), site.worldZ(), "geolab:debris_receiver", witness)) {
                    var original = level.getBlockState(pos);
                    try {
                        level.setBlock(pos, Blocks.GRANITE.defaultBlockState(), 2);
                        for (String label : java.util.List.of("geolab:debris_receiver", "geolab:debris_uplift", "geolab:debris_control"))
                            if (V5S1LiveObservation.matches(level, generator, site.worldX(), site.worldZ(), label, witness))
                                throw new IllegalStateException("Live debris observation accepted altered native gravel: " + label);
                        alteredRejections++;
                    } finally {
                        level.setBlock(pos, original, 2);
                    }
                    if (!V5S1LiveObservation.matches(level, generator, site.worldX(), site.worldZ(), "geolab:debris_receiver", witness))
                        throw new IllegalStateException("Restored native debris observation was rejected");
                }
            } else outside++;
            rows.append(site.nodeId()).append('\t').append(site.componentId()).append('\t')
                    .append(site.localX()).append('\t').append(site.localZ()).append('\t')
                    .append(site.worldX()).append('\t').append(site.surfaceY()).append('\t').append(site.worldZ()).append('\t')
                    .append(witness.ledger().get(site.nodeId()).netInputSolidCubicMetres()).append('\t')
                    .append(site.profile().beforeSurfaceYMetres()).append('\t')
                    .append(site.profile().afterSurfaceYMetres()).append('\t')
                    .append(site.profile().integerSurfaceChange()).append('\t')
                    .append(inside ? "native_gravel" : "outside_world_border").append('\n');
        }
        if (checked == 0 || alteredRejections != 1)
            throw new IllegalStateException("No reachable native TALUS receiver or altered-surface negative control");
        String manifest = rows.toString();
        if (reopen && !Files.readString(root.resolve("debris-sites-fresh.tsv")).equals(manifest))
            throw new IllegalStateException("Reopened native debris sites differ from the fresh site manifest");
        Files.writeString(root.resolve(reopen ? "debris-sites-reopen.tsv" : "debris-sites-fresh.tsv"),
                manifest, StandardOpenOption.CREATE_NEW);
        String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(manifest.getBytes(StandardCharsets.UTF_8)));
        GeoLab.LOGGER.info("V5_S1_DEBRIS_WORLD_OK reopen={} sites={} outside_border={} projection_omissions={} altered_surface_rejections={} witness={} sites_sha256={} actual_world=true client=false calibrated=false",
                reopen, checked, outside, witness.projectionOmissionIds().size(), alteredRejections,
                witness.fingerprint(), digest);
        return new Result(witness.fingerprint(), digest, checked, outside,
                witness.projectionOmissionIds().size(), alteredRejections);
    }
}
