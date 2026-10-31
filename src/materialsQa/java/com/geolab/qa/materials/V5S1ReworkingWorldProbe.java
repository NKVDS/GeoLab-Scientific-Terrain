package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.natural.SparseDryBedrockSlopeFailure;
import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.natural.SparseRegolithProduction;
import com.geolab.worldgen.natural.SparseTalusRelaxation;
import com.geolab.worldgen.v5.V5S1BlockColumn;
import com.geolab.worldgen.v5.V5S1BlockMapper;
import com.geolab.worldgen.v5.V5S1ChunkGenerator;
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
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import static com.geolab.worldgen.natural.SparseLandscapeEvolution.*;

/** QA-only signed fluvial control; native samples do not allocate individual failure origins to voxels. */
final class V5S1ReworkingWorldProbe {
    record Result(int lowerColumns, int raisedColumns, int rockLowerColumns, int nativeSites,
                  int alteredRejections, String sitesSha256, String sourceTp, String receiverTp,
                  double postEntrainment, double postTransport, double postIncision, double postExport) {}
    static Result empty(String reason) {
        return new Result(0, 0, 0, 0, 0, reason, "", "", 0, 0, 0, 0);
    }
    private record Controls(V5S1Scene prefix, V5S1Scene noStream, String postEpoch) {}
    private record Site(int x, int z, V5S1BlockColumn actual, V5S1BlockColumn prefix,
                        V5S1BlockColumn noStream) {
        boolean lower() { return actual.surfaceY() < noStream.surfaceY(); }
        boolean raised() { return actual.surfaceY() > noStream.surfaceY(); }
        boolean rockLower() { return actual.bedrockTopY() < noStream.bedrockTopY(); }
        int witnessY() {
            return rockLower() ? noStream.bedrockTopY() : Math.max(actual.surfaceY(), noStream.surfaceY());
        }
    }
    private V5S1ReworkingWorldProbe() {}

    static Result run(ServerLevel level, V5S1ChunkGenerator generator, Path root, boolean reopen,
                      BlockPos marker, BlockPos editedSnow) throws Exception {
        var scene = generator.requireScene();
        if (scene.request().seed() != 73)
            throw new IllegalStateException("Reworking native probe is bounded to delivery seed 73");
        var controls = controls(scene);
        var postTransfers = scene.history().transfers().stream()
                .filter(t -> t.epochId().equals(controls.postEpoch())).toList();
        double entrainment = volume(postTransfers, TransferKind.SEDIMENT_ENTRAINMENT);
        double transport = volume(postTransfers, TransferKind.STREAM_TRANSPORT);
        double incision = volume(postTransfers, TransferKind.BEDROCK_DETACHMENT);
        double export = volume(postTransfers, TransferKind.BOUNDARY_EXPORT);
        if (!(entrainment > 0 && transport > 0 && incision > 0 && export > 0))
            throw new IllegalStateException("Post-failure stream epoch lacks actual entrainment/transport/incision/export");
        var rows = new StringBuilder("# QA-only signed integer-column comparison;not-voxel-exclusive;not-calibrated\n")
                .append("# history=").append(scene.fingerprint())
                .append(" prefix=").append(controls.prefix().fingerprint())
                .append(" stream_disabled=").append(controls.noStream().fingerprint()).append('\n')
                .append("# exact_failure_prefix=true stream_disabled_control=true native_samples_per_role=2\n")
                .append("# post_entrainment_m3=").append(entrainment).append(" post_transport_m3=").append(transport)
                .append(" post_incision_m3=").append(incision).append(" post_export_m3=").append(export).append('\n')
                .append("roles\tworld_x\tworld_z\tactual_surface_y\tcontrol_surface_y\tprefix_surface_y\tactual_rock_y\tcontrol_rock_y\tprefix_rock_y\tsigned_surface_delta\tsigned_rock_delta\tobservation\n");
        int offsetX = (int) ((scene.request().width() - 1) * scene.request().cellSizeMetres()) / 2;
        int offsetZ = (int) ((scene.request().depth() - 1) * scene.request().cellSizeMetres()) / 2;
        int lower = 0, raised = 0, rockLower = 0, sampledLower = 0, sampledRaised = 0, sampledRockLower = 0;
        var selected = new LinkedHashMap<String, Site>();
        for (var actual : V5S1BlockMapper.map(scene)) {
            var site = new Site(actual.x() - offsetX, actual.z() - offsetZ, actual,
                    V5S1BlockMapper.column(controls.prefix(), actual.x(), actual.z()),
                    V5S1BlockMapper.column(controls.noStream(), actual.x(), actual.z()));
            if (!site.lower() && !site.raised() && !site.rockLower()) continue;
            if (site.lower()) lower++;
            if (site.raised()) raised++;
            if (site.rockLower()) rockLower++;
            String omission = site.x() == marker.getX() && site.z() == marker.getZ()
                    || site.x() == editedSnow.getX() && site.z() == editedSnow.getZ()
                    ? "preserved_player_edit_column"
                    : !level.getWorldBorder().isWithinBounds(new BlockPos(site.x(), 0, site.z()))
                    ? "outside_world_border" : !generator.isPlayable()
                    && new ChunkPos(Math.floorDiv(site.x(), 16), Math.floorDiv(site.z(), 16)).equals(new ChunkPos(-8, 7))
                    ? "reserved_new_chunk_control" : null;
            append(rows, site, omission == null ? "signed_integer_candidate" : omission);
            if (omission != null) continue;
            boolean sample = false;
            if (site.lower() && sampledLower < 2) { sampledLower++; sample = true; }
            if (site.raised() && sampledRaised < 2) { sampledRaised++; sample = true; }
            if (site.rockLower() && sampledRockLower < 2) { sampledRockLower++; sample = true; }
            if (sample) selected.put(site.x() + "," + site.z(), site);
        }
        if (lower == 0 || raised == 0 || rockLower == 0
                || sampledLower < 2 || sampledRaised < 2 || sampledRockLower < 2)
            throw new IllegalStateException("Reworking lacks native-eligible signed surface-lowering/raising and bedrock-lowering samples");
        // Prove these chunks existed on disk before any sample can request native generation.
        if (reopen) {
            var checked = new HashSet<ChunkPos>();
            for (var site : selected.values()) {
                var pos = new ChunkPos(Math.floorDiv(site.x(), 16), Math.floorDiv(site.z(), 16));
                if (!checked.add(pos)) continue;
                var saved = V5S1WorldProbe.savedChunk(root.resolve("v5-s1-world"), pos);
                if (saved == null || saved.read("Status", ChunkStatus.CODEC).orElseThrow() != ChunkStatus.FULL
                        || saved.getInt("xPos").orElseThrow() != Math.floorDiv(site.x(), 16)
                        || saved.getInt("zPos").orElseThrow() != Math.floorDiv(site.z(), 16))
                    throw new IllegalStateException("Reworking reopen lacks previously saved FULL chunk: " + pos);
            }
        }
        int altered = 0;
        for (var site : selected.values()) {
            requireNative(level, generator, site);
            var pos = new BlockPos(site.x(), site.witnessY(), site.z());
            var original = level.getBlockState(pos);
            try {
                level.setBlock(pos, Blocks.DIAMOND_BLOCK.defaultBlockState(), 2);
                if (nativeMatches(level, generator, site))
                    throw new IllegalStateException("Reworking native predicate accepts an altered signed witness: " + pos);
                altered++;
            } finally { level.setBlock(pos, original, 2); }
            requireNative(level, generator, site);
            append(rows, site, "native_full_column_signed_difference_and_restored_negative_control");
        }
        rows.append("# lower_columns=").append(lower).append(" raised_columns=").append(raised)
                .append(" rock_lower_columns=").append(rockLower).append(" native_sites=").append(selected.size())
                .append(" altered_rejections=").append(altered).append('\n');
        String manifest = rows.toString();
        if (reopen && !Files.readString(root.resolve("reworking-sites-fresh.tsv")).equals(manifest))
            throw new IllegalStateException("Independently recomputed reworking manifest differs after reopen");
        Files.writeString(root.resolve(reopen ? "reworking-sites-reopen.tsv" : "reworking-sites-fresh.tsv"),
                manifest, StandardOpenOption.CREATE_NEW);
        String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(manifest.getBytes(StandardCharsets.UTF_8)));
        String sourceTp = tp(selected.values().stream().filter(Site::lower).findFirst().orElseThrow());
        String receiverTp = tp(selected.values().stream().filter(Site::raised).findFirst().orElseThrow());
        var result = new Result(lower, raised, rockLower, selected.size(), altered, digest, sourceTp, receiverTp,
                entrainment, transport, incision, export);
        GeoLab.LOGGER.info("V5_S1_REWORKING_WORLD_OK reopen={} lower_columns={} raised_columns={} rock_lower_columns={} native_sites={} altered_rejections={} sites_sha256={} source_tp={} receiver_tp={} exact_failure_prefix=true stream_disabled_control=true actual_world=true client=false calibrated=false",
                reopen, lower, raised, rockLower, result.nativeSites(), altered, digest, sourceTp, receiverTp);
        return result;
    }

    private static Controls controls(V5S1Scene scene) throws ReflectiveOperationException {
        var request = scene.request();
        String model = scene.history().context().parentId();
        var mesh = invoke(Mesh.class, "initialMeshForModel",
                new Class<?>[]{String.class, V5S1SceneRequest.class}, model, request);
        var plan = invoke(Plan.class, "plan", new Class<?>[]{V5S1SceneRequest.class}, request);
        scene.history().requireComplete();
        if (!scene.history().meshFingerprint().equals(mesh.fingerprint())
                || !scene.history().planFingerprint().equals(plan.fingerprint()) || plan.epochs().size() != 4
                || scene.history().history().size() != 4)
            throw new IllegalStateException("Reworking control requires this exact default four-epoch mesh and plan");
        var failureEpoch = plan.epochs().get(1);
        var post = plan.epochs().get(2);
        var settlement = plan.epochs().get(3);
        if (!failureEpoch.processes().contains(SparseLandscapeEvolution.Process.BEDROCK_SLOPE_FAILURE)
                || failureEpoch.rainfallMultiplier() != 0
                || !post.processes().equals(Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION,
                        SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION))
                || !settlement.processes().equals(Set.of(SparseLandscapeEvolution.Process.TALUS_RELAXATION))
                || settlement.rainfallMultiplier() != 0)
            throw new IllegalStateException("Reworking control requires the dry-failure, wet-reworking, dry-settlement chronology");
        var regolith = invoke(SparseRegolithProduction.class, "regolith",
                new Class<?>[]{V5S1SceneRequest.class, Mesh.class}, request, mesh);
        var talus = invoke(SparseTalusRelaxation.class, "talus", new Class<?>[]{Mesh.class}, mesh);
        var failure = invoke(SparseDryBedrockSlopeFailure.class, "dryFailureForModel",
                new Class<?>[]{String.class, V5S1SceneRequest.class, Mesh.class}, model, request, mesh);
        var prefixPlan = new Plan(plan.epochs().subList(0, 2), plan.limits());
        var prefix = SparseLandscapeEvolution.evolveWithRegolithTalusAndDryFailure(mesh, prefixPlan, regolith, talus, failure);
        prefix.requireComplete();
        var disabledEpochs = new ArrayList<>(plan.epochs());
        var processes = new HashSet<>(post.processes());
        processes.remove(SparseLandscapeEvolution.Process.STREAM_EROSION);
        disabledEpochs.set(2, new Epoch(post.id(), post.durationYears(), post.rainfallMultiplier(), processes));
        var disabledPlan = new Plan(disabledEpochs, plan.limits());
        var noStream = SparseLandscapeEvolution.evolveWithRegolithTalusAndDryFailure(mesh, disabledPlan, regolith, talus, failure);
        noStream.requireComplete();
        var prefixIds = prefixPlan.epochs().stream().map(Epoch::id).toList();
        if (!prefix.history().equals(scene.history().history().subList(0, 2))
                || !prefix.history().equals(noStream.history().subList(0, 2))
                || !prefix.nodes().equals(scene.history().history().get(2).before())
                || !prefix.nodes().equals(noStream.history().get(2).before())
                || !prefix.transfers().equals(scene.history().transfers().stream().filter(t -> prefixIds.contains(t.epochId())).toList())
                || !prefix.transfers().equals(noStream.transfers().stream().filter(t -> prefixIds.contains(t.epochId())).toList()))
            throw new IllegalStateException("Reworking experiments do not share the exact executed two-epoch dry-failure prefix");
        var streamKinds = Set.of(TransferKind.BEDROCK_DETACHMENT, TransferKind.SEDIMENT_ENTRAINMENT,
                TransferKind.STREAM_TRANSPORT, TransferKind.BOUNDARY_EXPORT);
        if (noStream.transfers().stream().filter(t -> t.epochId().equals(post.id())).anyMatch(t -> streamKinds.contains(t.kind()))
                || Math.abs(noStream.waterBalance().rainfallCubicMetres() - scene.history().waterBalance().rainfallCubicMetres()) > 1e-6)
            throw new IllegalStateException("Stream-disabled control executes stream transfers or changes rainfall input");
        return new Controls(scene(scene, mesh, prefixPlan, prefix), scene(scene, mesh, disabledPlan, noStream), post.id());
    }

    private static V5S1Scene scene(V5S1Scene actual, Mesh mesh, Plan plan, SparseLandscapeEvolution.Result history)
            throws ReflectiveOperationException {
        var request = actual.request();
        var columns = new ArrayList<V5S1Scene.Column>();
        for (int z = 0; z < request.depth(); z++) for (int x = 0; x < request.width(); x++)
            columns.add(column(x, z, history.node(V5S1SceneGenerator.nodeId(x, z)), mesh));
        for (int z = 0; z < request.depth() - 1; z++) for (int x = 0; x < request.width() - 1; x++) {
            String id = invoke(String.class, "centreId", new Class<?>[]{int.class, int.class}, x, z);
            columns.add(column(x, z, history.node(id), mesh));
        }
        return new V5S1Scene(request, columns, history,
                SparseHistoryReconstruction.freeze(mesh, plan, history, actual.reconstruction().triangles()));
    }

    private static V5S1Scene.Column column(int x, int z, NodeState node, Mesh mesh) {
        var initial = mesh.nodes().stream().filter(n -> n.id().equals(node.id())).findFirst().orElseThrow();
        return new V5S1Scene.Column(x, z, initial.bedrockYMetres(), node.bedrockYMetres(), node.sedimentBulkThicknessMetres());
    }

    private static void requireNative(ServerLevel level, V5S1ChunkGenerator generator, Site site) {
        if (!nativeMatches(level, generator, site))
            throw new IllegalStateException("Reworking native full column or signed control difference disagrees: " + site);
    }

    private static boolean nativeMatches(ServerLevel level, V5S1ChunkGenerator generator, Site site) {
        if (!generator.column(site.x(), site.z()).orElseThrow().equals(site.actual())) return false;
        var chunk = level.getChunk(Math.floorDiv(site.x(), 16), Math.floorDiv(site.z(), 16));
        var cursor = new BlockPos.MutableBlockPos();
        for (int y = level.getMinY(); y <= level.getMaxY(); y++)
            if (!chunk.getBlockState(cursor.set(site.x(), y, site.z())).equals(generator.expectedState(site.x(), y, site.z()))) return false;
        return !chunk.getBlockState(cursor.set(site.x(), site.witnessY(), site.z()))
                .equals(V5S1NativeChunk.state(site.noStream(), site.witnessY()));
    }

    private static double volume(List<Transfer> transfers, TransferKind kind) {
        return transfers.stream().filter(t -> t.kind() == kind).mapToDouble(Transfer::solidCubicMetres).sum();
    }

    private static String tp(Site site) {
        return "/tp @s " + site.x() + " " + (site.actual().surfaceY() + 2) + " " + site.z();
    }

    private static void append(StringBuilder rows, Site site, String observation) {
        rows.append(site.lower() ? "surface_lower" : site.raised() ? "surface_raised" : "surface_unchanged")
                .append(site.rockLower() ? "+rock_lower" : "").append('\t').append(site.x()).append('\t').append(site.z())
                .append('\t').append(site.actual().surfaceY()).append('\t').append(site.noStream().surfaceY())
                .append('\t').append(site.prefix().surfaceY()).append('\t').append(site.actual().bedrockTopY())
                .append('\t').append(site.noStream().bedrockTopY()).append('\t').append(site.prefix().bedrockTopY())
                .append('\t').append(site.actual().surfaceY() - site.noStream().surfaceY())
                .append('\t').append(site.actual().bedrockTopY() - site.noStream().bedrockTopY())
                .append('\t').append(observation).append('\n');
    }

    private static <T> T invoke(Class<T> resultType, String name, Class<?>[] parameterTypes, Object... arguments)
            throws ReflectiveOperationException {
        var method = V5S1SceneGenerator.class.getDeclaredMethod(name, parameterTypes);
        method.setAccessible(true);
        return resultType.cast(method.invoke(null, arguments));
    }
}
