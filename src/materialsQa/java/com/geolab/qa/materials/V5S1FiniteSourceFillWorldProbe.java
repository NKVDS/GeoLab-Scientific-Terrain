package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind;
import com.geolab.worldgen.natural.SparseHistoryReconstruction.Triangle;
import com.geolab.worldgen.v5.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** QA-only native witness for the bounded v26 finite-source experiment. */
final class V5S1FiniteSourceFillWorldProbe {
    private static final double MIN_DEPTH_METRES = .05;
    private static final String MODEL = V5S1SceneGenerator.EXPERIMENTAL_FINITE_SOURCE_FILL_MODEL_VERSION;

    record Result(String sitesSha256, double continuousRetainedBedrockMetres,
                  int mappedRetainedBedrockBlocks, String tp) {}

    private V5S1FiniteSourceFillWorldProbe() {}

    static Result run(ServerLevel level, V5S1ChunkGenerator generator, Path root,
                      boolean reopen) throws Exception {
        V5S1Scene scene = generator.requireScene();
        V5S1SceneRequest request = scene.request();
        if (!MODEL.equals(generator.modelVersion())
                || !MODEL.equals(scene.history().context().parentId())
                || !request.equals(V5S1SceneRequest.defaultScene(73))) {
            throw new IllegalStateException("v26 default seed-73 scene required");
        }

        V5S1Scene control = V5S1SceneGenerator.generateValleyFloorFill(request);
        int extentX = (int) ((request.width() - 1) * request.cellSizeMetres());
        int extentZ = (int) ((request.depth() - 1) * request.cellSizeMetres());
        int localX = 13;
        int localZ = 72;
        int worldX = localX - extentX / 2;
        int worldZ = localZ - extentZ / 2;

        Map<String, Double> sourceDebits = new TreeMap<>();
        for (var transfer : scene.history().transfers()) {
            if (transfer.kind() == TransferKind.BEDROCK_SLOPE_FAILURE) {
                sourceDebits.merge(transfer.fromId(), transfer.solidCubicMetres(), Double::sum);
            }
        }
        Map<String, SparseLandscapeEvolution.NodeState> nodes = new HashMap<>();
        scene.history().initialNodes().forEach(node -> nodes.put(node.id(), node));
        Set<String> component = largestSourceComponent(sourceDebits.keySet(), scene.reconstruction().triangles());
        double componentLedger = component.stream()
                .mapToDouble(id -> sourceDebits.getOrDefault(id, 0d)).sum();

        double componentIntegral = 0;
        Triangle witnessTriangle = null;
        for (Triangle triangle : scene.reconstruction().triangles()) {
            SparseLandscapeEvolution.NodeState a = nodes.get(triangle.a());
            SparseLandscapeEvolution.NodeState b = nodes.get(triangle.b());
            SparseLandscapeEvolution.NodeState c = nodes.get(triangle.c());
            if (a == null || b == null || c == null
                    || (!component.contains(a.id()) && !component.contains(b.id()) && !component.contains(c.id()))) {
                continue;
            }
            double area = triangleArea(a, b, c);
            double da = componentDepth(sourceDebits, component, a);
            double db = componentDepth(sourceDebits, component, b);
            double dc = componentDepth(sourceDebits, component, c);
            componentIntegral += area * (da + db + dc) / 3;
            double[] weights = barycentric(localX, localZ, a, b, c);
            if ("0:4/east".equals(triangle.id()) && allPositive(weights)
                    && da * weights[0] + db * weights[1] + dc * weights[2] >= MIN_DEPTH_METRES) {
                witnessTriangle = triangle;
            }
        }
        if (Math.abs(componentIntegral - componentLedger) > Math.max(1e-6, componentLedger * 1e-8)
                || witnessTriangle == null) {
            throw new IllegalStateException("v26 component PL witness/ledger failed");
        }

        SparseLandscapeEvolution.NodeState wa = nodes.get(witnessTriangle.a());
        SparseLandscapeEvolution.NodeState wb = nodes.get(witnessTriangle.b());
        SparseLandscapeEvolution.NodeState wc = nodes.get(witnessTriangle.c());
        double[] witnessWeights = barycentric(localX, localZ, wa, wb, wc);
        double failureDepth = witnessWeights[0] * componentDepth(sourceDebits, component, wa)
                + witnessWeights[1] * componentDepth(sourceDebits, component, wb)
                + witnessWeights[2] * componentDepth(sourceDebits, component, wc);

        var actualField = scene.reconstruction().finalField().sample(localX, localZ);
        var controlField = control.reconstruction().finalField().sample(localX, localZ);
        double retainedBedrock = actualField.bedrockYMetres() - controlField.bedrockYMetres();
        V5S1BlockColumn actualColumn = V5S1BlockMapper.column(scene, localX, localZ);
        V5S1BlockColumn controlColumn = V5S1BlockMapper.column(control, localX, localZ);
        int mappedRetained = actualColumn.bedrockTopY() - controlColumn.bedrockTopY();
        if (failureDepth < MIN_DEPTH_METRES || retainedBedrock < MIN_DEPTH_METRES || mappedRetained < 1) {
            throw new IllegalStateException("fixed v26 witness thresholds failed");
        }

        int[] sectionZ = {70, 71, 72, 73, 74};
        List<ChunkPos> sectionChunks = new ArrayList<>();
        for (int z : sectionZ) {
            ChunkPos pos = new ChunkPos(Math.floorDiv(worldX, 16), Math.floorDiv(z - extentZ / 2, 16));
            if (!sectionChunks.contains(pos)) sectionChunks.add(pos);
        }
        ChunkPos witnessChunk = new ChunkPos(Math.floorDiv(worldX, 16), Math.floorDiv(worldZ, 16));
        if (reopen) {
            for (ChunkPos pos : sectionChunks) {
                var saved = V5S1WorldProbe.savedChunk(root.resolve("v5-s1-world"), pos);
                if (saved == null || saved.read("Status", ChunkStatus.CODEC).orElseThrow() != ChunkStatus.FULL
                        || saved.getInt("xPos").orElseThrow() != pos.x()
                        || saved.getInt("zPos").orElseThrow() != pos.z()) {
                    throw new IllegalStateException("missing saved FULL section chunk " + pos);
                }
            }
        }

        var witnessChunkAccess = level.getChunk(witnessChunk.x(), witnessChunk.z());
        var cursor = new BlockPos.MutableBlockPos();
        for (int y = level.getMinY(); y <= level.getMaxY(); y++) {
            if (!witnessChunkAccess.getBlockState(cursor.set(worldX, y, worldZ))
                    .equals(generator.expectedState(worldX, y, worldZ))) {
                throw new IllegalStateException("native column mismatch at " + cursor);
            }
        }
        int witnessY = actualColumn.bedrockTopY();
        var nativeRock = witnessChunkAccess.getBlockState(cursor.set(worldX, witnessY, worldZ));
        var controlState = V5S1NativeChunk.state(controlColumn, witnessY);
        GeoLab.LOGGER.info("V5_S1_FINITE_SOURCE_MATERIAL actual={} v24={} y={} actual_column={} v24_column={}",
                nativeRock, controlState, witnessY, actualColumn, controlColumn);
        if (!nativeRock.equals(V5S1NativeChunk.rockState(actualColumn.lithology()))
                || nativeRock.equals(controlState) || witnessY <= controlColumn.bedrockTopY()) {
            throw new IllegalStateException("retained bedrock lacks a native rock/non-rock contrast: actual="
                    + nativeRock + " v24=" + controlState + " y=" + witnessY);
        }

        StringBuilder manifest = new StringBuilder();
        manifest.append("# v26 finite-source\n")
                .append("scene_fingerprint=").append(scene.fingerprint()).append('\n')
                .append("history_fingerprint=").append(scene.history().fingerprint()).append('\n')
                .append("control_scene_fingerprint=").append(control.fingerprint()).append('\n')
                .append("component_ids=").append(String.join(",", new TreeSet<>(component))).append('\n')
                .append("component_ledger_m3=").append(componentLedger).append('\n')
                .append("component_pl_integral_m3=").append(componentIntegral).append('\n')
                .append("witness_source_ids=").append(witnessTriangle.a()).append(',').append(witnessTriangle.b()).append(',').append(witnessTriangle.c()).append('\n')
                .append("witness_weights=").append(Arrays.toString(witnessWeights)).append('\n')
                .append("world_x\tworld_z\tlocal_x\tlocal_z\ttriangle\tfailure_depth_m\tretained_bedrock_m\tmapped_blocks\tactual_bedrock_y\tv24_bedrock_y\tactual_surface_y\tv24_surface_y\tactual_sediment_m\tv24_sediment_m\tactual_state\tv24_state\n")
                .append(worldX).append('\t').append(worldZ).append('\t').append(localX).append('\t').append(localZ).append('\t')
                .append(witnessTriangle.id()).append('\t').append(failureDepth).append('\t').append(retainedBedrock).append('\t')
                .append(mappedRetained).append('\t').append(actualColumn.bedrockTopY()).append('\t').append(controlColumn.bedrockTopY()).append('\t')
                .append(actualColumn.surfaceY()).append('\t').append(controlColumn.surfaceY()).append('\t')
                .append(actualField.bulkSedimentThicknessMetres()).append('\t').append(controlField.bulkSedimentThicknessMetres()).append('\t')
                .append(witnessChunkAccess.getBlockState(cursor.set(worldX, witnessY, worldZ))).append('\t')
                .append(V5S1NativeChunk.state(controlColumn, witnessY)).append('\n');

        for (int z : sectionZ) {
            int sectionWorldZ = z - extentZ / 2;
            V5S1BlockColumn actual = V5S1BlockMapper.column(scene, localX, z);
            V5S1BlockColumn base = V5S1BlockMapper.column(control, localX, z);
            ChunkPos sectionPos = new ChunkPos(Math.floorDiv(worldX, 16), Math.floorDiv(sectionWorldZ, 16));
            var sectionChunk = level.getChunk(sectionPos.x(), sectionPos.z());
            for (int y = level.getMinY(); y <= level.getMaxY(); y++) {
                if (!sectionChunk.getBlockState(cursor.set(worldX, y, sectionWorldZ))
                        .equals(generator.expectedState(worldX, y, sectionWorldZ))) {
                    throw new IllegalStateException("native section column mismatch at " + cursor);
                }
            }
            int sectionBedrockY = actual.bedrockTopY();
            manifest.append("section\t").append(z).append('\t').append(sectionWorldZ).append('\t')
                    .append(actual.bedrockTopY() - base.bedrockTopY()).append('\t')
                    .append(scene.reconstruction().finalField().sample(localX, z).bedrockYMetres()
                            - control.reconstruction().finalField().sample(localX, z).bedrockYMetres()).append('\t')
                    .append(sectionChunk.getBlockState(cursor.set(worldX, sectionBedrockY, sectionWorldZ))).append('\t')
                    .append(V5S1NativeChunk.state(base, sectionBedrockY)).append('\n');
        }
        String text = manifest.toString();
        Path fresh = root.resolve("finite-source-fill-sites-fresh.tsv");
        if (reopen && !Files.readString(fresh).equals(text)) {
            throw new IllegalStateException("manifest differs after reopen");
        }
        Files.writeString(reopen ? root.resolve("finite-source-fill-sites-reopen.tsv") : fresh, text,
                StandardOpenOption.CREATE_NEW);
        String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(text.getBytes(StandardCharsets.UTF_8)));
        String tp = "/tp @s " + worldX + " " + (actualColumn.highestOccupiedY() + 4) + " " + worldZ;
        GeoLab.LOGGER.info("V5_S1_FINITE_SOURCE_FILL_WORLD_OK reopen={} tp={} retained_bedrock_m={} mapped_blocks={} actual_world=true client=false",
                reopen, tp, retainedBedrock, mappedRetained);
        return new Result(sha, retainedBedrock, mappedRetained, tp);
    }

    private static double sourceDepth(Map<String, Double> debits, SparseLandscapeEvolution.NodeState node) {
        return debits.getOrDefault(node.id(), 0d) / node.areaSquareMetres();
    }

    private static double componentDepth(Map<String, Double> debits, Set<String> component,
                                         SparseLandscapeEvolution.NodeState node) {
        return component.contains(node.id()) ? sourceDepth(debits, node) : 0;
    }

    private static double triangleArea(SparseLandscapeEvolution.NodeState a,
                                       SparseLandscapeEvolution.NodeState b,
                                       SparseLandscapeEvolution.NodeState c) {
        return Math.abs((b.xMetres() - a.xMetres()) * (c.zMetres() - a.zMetres())
                - (b.zMetres() - a.zMetres()) * (c.xMetres() - a.xMetres())) * .5;
    }

    private static Set<String> largestSourceComponent(Set<String> sources, List<Triangle> triangles) {
        Map<String, Set<String>> graph = new HashMap<>();
        for (Triangle triangle : triangles) {
            edge(graph, triangle.a(), triangle.b());
            edge(graph, triangle.b(), triangle.c());
            edge(graph, triangle.c(), triangle.a());
        }
        Set<String> seen = new HashSet<>();
        Set<String> best = Set.of();
        for (String start : new TreeSet<>(sources)) {
            if (!seen.add(start)) continue;
            Set<String> component = new TreeSet<>();
            ArrayDeque<String> queue = new ArrayDeque<>();
            queue.add(start);
            while (!queue.isEmpty()) {
                String id = queue.remove();
                component.add(id);
                for (String next : graph.getOrDefault(id, Set.of())) {
                    if (sources.contains(next) && seen.add(next)) queue.add(next);
                }
            }
            if (component.size() > best.size()) best = component;
        }
        return best;
    }

    private static void edge(Map<String, Set<String>> graph, String a, String b) {
        graph.computeIfAbsent(a, ignored -> new HashSet<>()).add(b);
        graph.computeIfAbsent(b, ignored -> new HashSet<>()).add(a);
    }

    private static boolean allPositive(double[] weights) {
        return weights[0] > 0 && weights[1] > 0 && weights[2] > 0;
    }

    private static double[] barycentric(double x, double z,
                                        SparseLandscapeEvolution.NodeState a,
                                        SparseLandscapeEvolution.NodeState b,
                                        SparseLandscapeEvolution.NodeState c) {
        double denominator = (b.zMetres() - c.zMetres()) * (a.xMetres() - c.xMetres())
                + (c.xMetres() - b.xMetres()) * (a.zMetres() - c.zMetres());
        double u = ((b.zMetres() - c.zMetres()) * (x - c.xMetres())
                + (c.xMetres() - b.xMetres()) * (z - c.zMetres())) / denominator;
        double v = ((c.zMetres() - a.zMetres()) * (x - c.xMetres())
                + (a.xMetres() - c.xMetres()) * (z - c.zMetres())) / denominator;
        return new double[] {u, v, 1 - u - v};
    }
}
