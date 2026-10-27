package com.geolab.worldgen.v5;

import com.geolab.worldgen.v3.NearestLandformSearch;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

/** Frozen G2 column candidates, not a validated landform inventory or live-block directory. */
public final class V5S1ObservationSearch {
    private static final int[][] NEIGHBORS = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
    public static final Map<String, String> LABELS;
    static {
        var labels = new LinkedHashMap<String, String>();
        labels.put("snow", "S1 projected snow cover");
        labels.put("bare_rock", "S1 exposed bedrock");
        labels.put("material_contact", "S1 adjacent exposed columns of different lithology");
        LABELS = java.util.Collections.unmodifiableMap(labels);
    }
    public record Bounds(int minX, int minZ, int maxX, int maxZ) {
        public boolean contains(int x, int z) { return x >= minX && x <= maxX && z >= minZ && z <= maxZ; }
    }
    private V5S1ObservationSearch() {}

    public static NearestLandformSearch.Result find(V5S1Scene scene, NearestLandformSearch.Query query,
                                                    Bounds bounds, BooleanSupplier cancelled) {
        if (!query.label().startsWith("geolab:") || !LABELS.containsKey(query.label().substring(7)))
            throw new IllegalArgumentException("Unsupported S1 observation label");
        var found = new NearestLandformSearch(16).search(query, cell -> {
            var result = new ArrayList<NearestLandformSearch.Target>();
            for (int z = cell.z() * 16; z < cell.z() * 16 + 16; z++) {
                if (cancelled.getAsBoolean()) return result;
                for (int x = cell.x() * 16; x < cell.x() * 16 + 16; x++) {
                    if (!bounds.contains(x, z) || !matches(scene, x, z, query.label())) continue;
                    var column = V5S1BlockMapper.worldColumn(scene, x, z).orElseThrow();
                    result.add(new NearestLandformSearch.Target("geolab:v5_s1/" + x + "/" + z,
                            Set.of(query.label()), x + .5, column.highestOccupiedY(), z + .5, 0));
                }
            }
            return result;
        }, cancelled);
        return cancelled.getAsBoolean() ? new NearestLandformSearch.Result(NearestLandformSearch.Status.CANCELLED,
                java.util.Optional.empty(), Double.NaN, found.visitedCells()) : found;
    }

    public static boolean matches(V5S1Scene scene, int x, int z, String label) {
        var candidate = V5S1BlockMapper.worldColumn(scene, x, z);
        if (candidate.isEmpty()) return false;
        var column = candidate.orElseThrow();
        return switch (label) {
            case "geolab:snow" -> column.snowLayers() > 0;
            case "geolab:bare_rock" -> bare(column);
            case "geolab:material_contact" -> bare(column) && java.util.Arrays.stream(NEIGHBORS).anyMatch(offset ->
                    V5S1BlockMapper.worldColumn(scene, x + offset[0], z + offset[1])
                            .filter(other -> bare(other) && other.lithology() != column.lithology()).isPresent());
            default -> false;
        };
    }

    private static boolean bare(V5S1BlockColumn column) {
        return column.snowLayers() == 0 && column.surfaceMaterial() == V5S1Scene.Material.BARE_ROCK;
    }
}
