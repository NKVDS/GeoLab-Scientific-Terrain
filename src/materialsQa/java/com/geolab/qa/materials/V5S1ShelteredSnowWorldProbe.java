package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.v5.V5S1BlockColumn;
import com.geolab.worldgen.v5.V5S1BlockMapper;
import com.geolab.worldgen.v5.V5S1ChunkGenerator;
import com.geolab.worldgen.v5.V5S1NativeChunk;
import com.geolab.worldgen.v5.V5S1Scene;
import com.geolab.worldgen.v5.V5S1SceneGenerator;
import com.geolab.worldgen.v5.V5S1SnowSnapshot;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** QA-only native witness for the exact v33 sheltered-snow scene. */
final class V5S1ShelteredSnowWorldProbe {
    private static final int MIN_CHANGED_CELLS = 64;
    private static final int MIN_COMPONENT_CELLS = 32;
    private static final int BOUNDARY_CLEARANCE_METRES = 16;
    private static final int BARE_SEARCH_RADIUS_METRES = 32;

    record Result(String sitesSha256, int changedCells, double connectedAreaSquareMetres,
                  int witnessLayerDelta, String tp) {}

    private record Component(List<Integer> indexes, int firstIndex, int minX, int minZ, int maxX, int maxZ) {}
    private record Site(int x, int z, V5S1BlockColumn actual, V5S1BlockColumn control,
                        V5S1SnowSnapshot.Cell actualSnow, V5S1SnowSnapshot.Cell controlSnow) {}

    private V5S1ShelteredSnowWorldProbe() {}

    static Result run(ServerLevel level, V5S1ChunkGenerator generator, Path root, boolean reopen,
                      Set<BlockPos> excludedWorldColumns) throws Exception {
        V5S1Scene scene = generator.requireScene();
        String model = V5S1SceneGenerator.SHELTERED_SNOW_MODEL_VERSION;
        var request = scene.request();
        if (!generator.isPlayable() || !model.equals(generator.modelVersion()) || !model.equals(scene.history().context().parentId())
                || !request.equals(com.geolab.worldgen.v5.V5S1SceneRequest.defaultScene(73))
                || !V5S1SnowSnapshot.SHELTERED_MODEL.equals(scene.snow().modelVersion())) {
            throw new IllegalStateException("Exact playable v33 default seed-73 scene required");
        }

        V5S1Scene control = V5S1SceneGenerator.generateExperimentalFiniteSourceFill(request);
        if (!V5S1SceneGenerator.EXPERIMENTAL_FINITE_SOURCE_FILL_MODEL_VERSION.equals(control.history().context().parentId()))
            throw new IllegalStateException("v26 finite-source-fill control was not generated");
        requireSameTerrainAndPhysics(scene, control, width(request), depth(request));
        var snow = scene.snow();
        var controlSnow = control.snow();
        int width = (int) ((request.width() - 1) * request.cellSizeMetres());
        int depth = (int) ((request.depth() - 1) * request.cellSizeMetres());
        if (snow.cells().size() != width * depth || controlSnow.cells().size() != width * depth)
            throw new IllegalStateException("v33/v26 snow support is not a complete finite metre grid");

        int changed = 0, increasedCount = 0;
        boolean[] increased = new boolean[width * depth];
        for (int i = 0; i < increased.length; i++) {
            var after = snow.cells().get(i);
            var before = controlSnow.cells().get(i);
            if (after.x() != before.x() || after.z() != before.z())
                throw new IllegalStateException("v33 and v26 snow cells are not aligned");
            if (after.layers() != before.layers()) changed++;
            if (after.layers() > before.layers()) { increased[i] = true; increasedCount++; }
        }
        if (changed < MIN_CHANGED_CELLS)
            throw new IllegalStateException("v33 has fewer than 64 changed snow cells: " + changed);

        List<Component> components = components(increased, width, depth);
        List<Component> eligible = components.stream()
                .filter(c -> c.indexes().size() >= MIN_COMPONENT_CELLS)
                .sorted(Comparator.comparingInt((Component c) -> c.indexes().size()).reversed()
                        .thenComparingInt(Component::firstIndex)).toList();
        Component component = null;
        int witnessIndex = -1, bareIndex = -1;
        for (Component candidate : eligible) {
            for (int i : candidate.indexes().stream().filter(index -> interior(index, width, depth))
                    .filter(index -> !excluded(excludedWorldColumns, index % width - width / 2,
                            index / width - depth / 2)).sorted().toList()) {
                OptionalInt bare = findBareControl(i % width, i / width, width, depth, snow, controlSnow,
                        excludedWorldColumns);
                if (bare.isPresent()) {
                    component = candidate;
                    witnessIndex = i;
                    bareIndex = bare.getAsInt();
                    break;
                }
            }
            if (component != null) break;
        }
        if (component == null)
            throw new IllegalStateException("No 32 m2 connected snow increase with an interior witness and bounded bare control");
        double area = component.indexes().size(); // Snow cells are one square metre each.
        if (area < MIN_COMPONENT_CELLS) throw new IllegalStateException("Connected v33 snow increase is below 32 m2");

        int witnessX = witnessIndex % width, witnessZ = witnessIndex / width;
        int selectedWitnessIndex = witnessIndex;
        var witnessBefore = controlSnow.cells().get(witnessIndex);
        var witnessAfter = snow.cells().get(witnessIndex);
        int layerDelta = witnessAfter.layers() - witnessBefore.layers();
        if (layerDelta <= 0) throw new IllegalStateException("Selected v33 witness has no positive layer delta");

        List<Integer> changedSites = component.indexes().stream()
                .filter(i -> !excluded(excludedWorldColumns, i % width - width / 2, i / width - depth / 2))
                .sorted(Comparator.comparingInt((Integer i) -> i == selectedWitnessIndex ? 0 : 1)
                        .thenComparingInt(i -> squaredDistance(i % width, i / width, witnessX, witnessZ))
                        .thenComparingInt(Integer::intValue))
                .limit(4).toList();
        if (changedSites.size() < 4 || !changedSites.contains(witnessIndex))
            throw new IllegalStateException("Could not enumerate four non-fixture increased cells including the interior witness");

        List<Site> sites = new ArrayList<>();
        for (int i : changedSites) sites.add(site(scene, control, snow, controlSnow, width, i));
        sites.add(site(scene, control, snow, controlSnow, width, bareIndex));
        Set<ChunkPos> chunks = new HashSet<>();
        for (Site site : sites) chunks.add(new ChunkPos(Math.floorDiv(site.x(), 16), Math.floorDiv(site.z(), 16)));
        if (reopen) for (ChunkPos pos : chunks) {
            var saved = V5S1WorldProbe.savedChunk(root.resolve("v5-s1-world"), pos);
            if (saved == null || saved.read("Status", ChunkStatus.CODEC).orElseThrow() != ChunkStatus.FULL
                    || saved.getInt("xPos").orElseThrow() != pos.x()
                    || saved.getInt("zPos").orElseThrow() != pos.z())
                throw new IllegalStateException("Missing saved FULL sheltered-snow witness chunk " + pos);
        }

        StringBuilder manifest = new StringBuilder();
        manifest.append("# QA-only native v33 sheltered snow; actual_world=true; calibrated=false\n")
                .append("scene_fingerprint=").append(scene.fingerprint()).append('\n')
                .append("history_fingerprint=").append(scene.history().fingerprint()).append('\n')
                .append("control_scene_fingerprint=").append(control.fingerprint()).append('\n')
                .append("control_history_fingerprint=").append(control.history().fingerprint()).append('\n')
                .append("snow_fingerprint=").append(snow.fingerprint()).append('\n')
                .append("control_snow_fingerprint=").append(controlSnow.fingerprint()).append('\n')
                .append("generation_model=").append(generator.modelVersion()).append('\n')
                .append("snow_model=").append(snow.modelVersion()).append('\n')
                .append("control_snow_model=").append(controlSnow.modelVersion()).append('\n')
                .append("forcing_fingerprint=").append(sha256(snow.forcing().toString())).append('\n')
                .append("control_forcing_fingerprint=").append(sha256(controlSnow.forcing().toString())).append('\n')
                .append("forcing=").append(snow.forcing()).append('\n')
                .append("snow_ledger=").append(snow.ledger()).append('\n')
                .append("control_snow_ledger=").append(controlSnow.ledger()).append('\n')
                .append("changed_cells=").append(changed).append('\n')
                .append("increased_cells=").append(increasedCount).append('\n')
                .append("connected_area_square_metres=").append(area).append('\n')
                .append("component_bounds_local_xz=").append(component.minX()).append(',').append(component.minZ())
                .append("..").append(component.maxX()).append(',').append(component.maxZ()).append('\n')
                .append("component_cells=").append(component.indexes().size()).append('\n')
                .append("witness_layer_delta=").append(layerDelta).append('\n')
                .append("world_x\tworld_z\tlocal_x\tlocal_z\tkind\tchunk_x\tchunk_z\t")
                .append("v26_layers\tv33_layers\tlayer_delta\tv26_retained_swe_m\tv33_retained_swe_m\tretained_swe_delta_m\t")
                .append("v33_solar_exposure\tv26_surface_y\tv33_surface_y\tv26_bedrock_y\tv33_bedrock_y\t")
                .append("v26_surface_state\tv33_surface_state\tv26_snow_state\tv33_snow_state\n");
        var cursor = new BlockPos.MutableBlockPos();
        for (Site site : sites) {
            var pos = new ChunkPos(Math.floorDiv(site.x(), 16), Math.floorDiv(site.z(), 16));
            var chunk = level.getChunk(pos.x(), pos.z());
            var mappedSnow = V5S1NativeChunk.state(site.actual(), site.actual().surfaceY() + 1);
            var mappedControlSnow = V5S1NativeChunk.state(site.control(), site.control().surfaceY() + 1);
            for (int y = level.getMinY(); y <= level.getMaxY(); y++) {
                var worldPos = cursor.set(site.x(), y, site.z());
                var actualState = chunk.getBlockState(worldPos);
                if (!actualState.equals(generator.expectedState(site.x(), y, site.z())))
                    throw new IllegalStateException("v33 native full-column mismatch at " + worldPos);
                if (y <= site.actual().surfaceY()
                        && (!actualState.equals(V5S1NativeChunk.state(site.control(), y))
                            || !actualState.equals(V5S1NativeChunk.state(site.actual(), y))))
                    throw new IllegalStateException("v33 native ground differs from identical v26 terrain at " + worldPos);
            }
            var nativeSnow = chunk.getBlockState(cursor.set(site.x(), site.actual().surfaceY() + 1, site.z()));
            if (!nativeSnow.equals(mappedSnow)
                    || site.actualSnow().layers() > 0 && (!nativeSnow.is(Blocks.SNOW)
                        || nativeSnow.getValue(SnowLayerBlock.LAYERS) != site.actual().snowLayers())
                    || site.actualSnow().layers() == 0 && !nativeSnow.isAir()
                    || !mappedControlSnow.is(Blocks.SNOW) && site.controlSnow().layers() > 0)
                throw new IllegalStateException("v33 native snow state/layers differ from mapped snapshot at " + site.x() + "," + site.z());
            int localX = site.actualSnow().x(), localZ = site.actualSnow().z();
            manifest.append(site.x()).append('\t').append(site.z()).append('\t').append(localX).append('\t').append(localZ).append('\t')
                    .append(site.actualSnow().layers() > site.controlSnow().layers() ? "increased" : "bare-control").append('\t')
                    .append(pos.x()).append('\t').append(pos.z()).append('\t')
                    .append(site.controlSnow().layers()).append('\t').append(site.actualSnow().layers()).append('\t')
                    .append(site.actualSnow().layers() - site.controlSnow().layers()).append('\t')
                    .append(site.controlSnow().retainedWaterEquivalentMetres()).append('\t')
                    .append(site.actualSnow().retainedWaterEquivalentMetres()).append('\t')
                    .append(site.actualSnow().retainedWaterEquivalentMetres() - site.controlSnow().retainedWaterEquivalentMetres()).append('\t')
                    .append(site.actualSnow().solarExposure()).append('\t')
                    .append(site.control().surfaceY()).append('\t').append(site.actual().surfaceY()).append('\t')
                    .append(site.control().bedrockTopY()).append('\t').append(site.actual().bedrockTopY()).append('\t')
                    .append(V5S1NativeChunk.state(site.control(), site.control().surfaceY())).append('\t')
                    .append(V5S1NativeChunk.state(site.actual(), site.actual().surfaceY())).append('\t')
                    .append(mappedControlSnow).append('\t').append(nativeSnow).append('\n');
        }
        String text = manifest.toString();
        Path fresh = root.resolve("sheltered-snow-sites-fresh.tsv");
        if (reopen && !Files.readString(fresh).equals(text))
            throw new IllegalStateException("v33 sheltered-snow manifest differs after reopen");
        Files.writeString(reopen ? root.resolve("sheltered-snow-sites-reopen.tsv") : fresh, text,
                StandardOpenOption.CREATE_NEW);
        String digest = sha256(text);
        int wx = witnessX - width / 2, wz = witnessZ - depth / 2;
        int wy = V5S1BlockMapper.column(scene, witnessX, witnessZ).highestOccupiedY() + 4;
        String tp = "/tp @s " + wx + " " + wy + " " + wz;
        GeoLab.LOGGER.info("V5_S1_SHELTERED_SNOW_WORLD_OK reopen={} tp={} changed_cells={} component_area_m2={} witness_layer_delta={} actual_world=true client=false",
                reopen, tp, changed, area, layerDelta);
        return new Result(digest, changed, area, layerDelta, tp);
    }

    private static Site site(V5S1Scene actualScene, V5S1Scene controlScene,
                             V5S1SnowSnapshot.Result actualSnow, V5S1SnowSnapshot.Result controlSnow,
                             int width, int index) {
        int localX = index % width, localZ = index / width;
        var actualCell = actualSnow.cells().get(index);
        var controlCell = controlSnow.cells().get(index);
        var actualColumn = V5S1BlockMapper.column(actualScene, localX, localZ);
        var controlColumn = V5S1BlockMapper.column(controlScene, localX, localZ);
        var actualPhysical = actualScene.reconstruction().finalField().sample(localX, localZ);
        var controlPhysical = controlScene.reconstruction().finalField().sample(localX, localZ);
        if (actualColumn.snowLayers() != actualCell.layers() || controlColumn.snowLayers() != controlCell.layers()
                || actualColumn.bedrockTopY() != controlColumn.bedrockTopY()
                || actualColumn.surfaceY() != controlColumn.surfaceY()
                || actualColumn.lithology() != controlColumn.lithology()
                || Math.abs(actualPhysical.bedrockYMetres() - controlPhysical.bedrockYMetres()) > 1e-10
                || Math.abs(actualPhysical.surfaceYMetres() - controlPhysical.surfaceYMetres()) > 1e-10
                || Math.abs(actualPhysical.bulkSedimentThicknessMetres() - controlPhysical.bulkSedimentThicknessMetres()) > 1e-10)
            throw new IllegalStateException("v33 snow witness changed v26 underlying rock/ground at " + localX + "," + localZ);
        int extentZ = (int) ((actualScene.request().depth() - 1) * actualScene.request().cellSizeMetres());
        return new Site(localX - width / 2, localZ - extentZ / 2, actualColumn, controlColumn, actualCell, controlCell);
    }

    private static OptionalInt findBareControl(int x, int z, int width, int depth,
                                       V5S1SnowSnapshot.Result actual, V5S1SnowSnapshot.Result control,
                                       Set<BlockPos> excluded) {
        return java.util.stream.IntStream.range(0, width * depth).boxed()
                .filter(i -> Math.abs(i % width - x) <= BARE_SEARCH_RADIUS_METRES
                        && Math.abs(i / width - z) <= BARE_SEARCH_RADIUS_METRES
                        && squaredDistance(i % width, i / width, x, z) <= BARE_SEARCH_RADIUS_METRES * BARE_SEARCH_RADIUS_METRES)
                .filter(i -> actual.cells().get(i).layers() == 0 && control.cells().get(i).layers() == 0
                        && actual.cells().get(i).solarExposure() > .8)
                .filter(i -> !excluded(excluded, i % width - width / 2, i / width - depth / 2))
                .sorted(Comparator.comparingInt((Integer i) -> squaredDistance(i % width, i / width, x, z))
                        .thenComparingInt(Integer::intValue))
                .mapToInt(Integer::intValue).findFirst();
    }

    private static int width(com.geolab.worldgen.v5.V5S1SceneRequest request) {
        return (int) ((request.width() - 1) * request.cellSizeMetres());
    }

    private static int depth(com.geolab.worldgen.v5.V5S1SceneRequest request) {
        return (int) ((request.depth() - 1) * request.cellSizeMetres());
    }

    private static void requireSameTerrainAndPhysics(V5S1Scene actual, V5S1Scene control, int width, int depth) {
        var a = actual.history();
        var b = control.history();
        if (!actual.columns().equals(control.columns()) || !a.planFingerprint().equals(b.planFingerprint())
                || !a.initialNodes().equals(b.initialNodes()) || !a.nodes().equals(b.nodes())
                || !a.transfers().equals(b.transfers()) || a.history().size() != b.history().size()
                || !a.solidBalance().equals(b.solidBalance()) || !a.waterBalance().equals(b.waterBalance())
                || a.acceptedSteps() != b.acceptedSteps() || a.workConsumed() != b.workConsumed())
            throw new IllegalStateException("v33 and v26 history physics/mesh columns differ");
        for (int i = 0; i < a.history().size(); i++) {
            var left = a.history().get(i);
            var right = b.history().get(i);
            if (!left.epochId().equals(right.epochId()) || !left.before().equals(right.before())
                    || !left.after().equals(right.after()) || left.executedYears() != right.executedYears()
                    || left.acceptedSteps() != right.acceptedSteps() || left.cumulativeWork() != right.cumulativeWork()
                    || left.complete() != right.complete())
                throw new IllegalStateException("v33 and v26 epoch physics differ");
        }
        var af = actual.reconstruction().finalField();
        var bf = control.reconstruction().finalField();
        for (int z = 0; z <= depth; z++) for (int x = 0; x <= width; x++) {
            if (!af.sample(x, z).equals(bf.sample(x, z)))
                throw new IllegalStateException("v33 and v26 reconstructed terrain differs at " + x + "," + z);
        }
    }

    private static List<Component> components(boolean[] changed, int width, int depth) {
        boolean[] visited = new boolean[changed.length];
        List<Component> result = new ArrayList<>();
        for (int start = 0; start < changed.length; start++) {
            if (!changed[start] || visited[start]) continue;
            ArrayDeque<Integer> queue = new ArrayDeque<>();
            List<Integer> indexes = new ArrayList<>();
            visited[start] = true;
            queue.add(start);
            int minX = width, minZ = depth, maxX = -1, maxZ = -1;
            while (!queue.isEmpty()) {
                int i = queue.removeFirst(), x = i % width, z = i / width;
                indexes.add(i);
                minX = Math.min(minX, x); minZ = Math.min(minZ, z);
                maxX = Math.max(maxX, x); maxZ = Math.max(maxZ, z);
                if (x > 0) add(i - 1, changed, visited, queue);
                if (x + 1 < width) add(i + 1, changed, visited, queue);
                if (z > 0) add(i - width, changed, visited, queue);
                if (z + 1 < depth) add(i + width, changed, visited, queue);
            }
            result.add(new Component(List.copyOf(indexes), start, minX, minZ, maxX, maxZ));
        }
        return result;
    }

    private static void add(int i, boolean[] changed, boolean[] visited, ArrayDeque<Integer> queue) {
        if (changed[i] && !visited[i]) { visited[i] = true; queue.addLast(i); }
    }

    private static boolean interior(int index, int width, int depth) {
        int x = index % width, z = index / width;
        return x >= BOUNDARY_CLEARANCE_METRES && x < width - BOUNDARY_CLEARANCE_METRES
                && z >= BOUNDARY_CLEARANCE_METRES && z < depth - BOUNDARY_CLEARANCE_METRES;
    }

    private static boolean excluded(Set<BlockPos> excluded, int worldX, int worldZ) {
        return excluded.stream().anyMatch(p -> p.getX() == worldX && p.getZ() == worldZ);
    }

    private static int squaredDistance(int x, int z, int otherX, int otherZ) {
        int dx = x - otherX, dz = z - otherZ;
        return dx * dx + dz * dz;
    }

    private static String sha256(String text) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(text.getBytes(StandardCharsets.UTF_8)));
    }
}
