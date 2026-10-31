package com.geolab.worldgen.v5;

import com.geolab.worldgen.v3.NearestLandformSearch;
import com.geolab.worldgen.performance.PlanningCancellation;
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
        labels.put("snow", "S1 冻结投影积雪覆盖柱");
        labels.put("bare_rock", "S1 裸露基岩柱");
        labels.put("material_contact", "S1 不同岩性相邻裸岩接触柱");
        labels.put("debris_receiver", "S1 已投影 TALUS 接收点（不代表完整堆积体）");
        labels.put("debris_uplift", "终端投影整数地表升高点（不是实时动画或经标定岩屑锥）");
        labels.put("debris_control", "终端投影整数地表未变对照（不代表没有搬运）");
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
        if (isDebrisLabel(query.label())) {
            try {
                var witness = PlanningCancellation.run(cancelled, () -> V5S1DebrisFeatureWitness.compile(scene));
                return find(scene, query, bounds, cancelled, witness);
            } catch (PlanningCancellation.Cancelled stopped) {
                return cancelled(0);
            }
        }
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

    /** Carry an invocation-owned witness from background search to final native observation. */
    public static NearestLandformSearch.Result find(V5S1Scene scene, NearestLandformSearch.Query query,
                                                    Bounds bounds, BooleanSupplier cancelled,
                                                    V5S1DebrisFeatureWitness witness) {
        if (!isDebrisLabel(query.label())) return find(scene, query, bounds, cancelled);
        if (cancelled.getAsBoolean()) return cancelled(0);
        requireWitness(scene, witness);
        return findDebris(query, bounds, cancelled, witness);
    }

    public static boolean matches(V5S1Scene scene, int x, int z, String label) {
        return matches(scene, x, z, label, null);
    }

    /** Debris requires explicit prepared evidence; this predicate never compiles a witness. */
    public static boolean matches(V5S1Scene scene, int x, int z, String label,
                                  V5S1DebrisFeatureWitness witness) {
        if (isDebrisLabel(label)) {
            if (witness == null) return false;
            requireWitness(scene, witness);
        }
        var candidate = V5S1BlockMapper.worldColumn(scene, x, z);
        if (candidate.isEmpty()) return false;
        var column = candidate.orElseThrow();
        return switch (label) {
            case "geolab:snow" -> column.snowLayers() > 0;
            case "geolab:bare_rock" -> bare(column);
            case "geolab:material_contact" -> bare(column) && java.util.Arrays.stream(NEIGHBORS).anyMatch(offset ->
                    V5S1BlockMapper.worldColumn(scene, x + offset[0], z + offset[1])
                            .filter(other -> bare(other) && other.lithology() != column.lithology()).isPresent());
            case "geolab:debris_receiver", "geolab:debris_uplift", "geolab:debris_control" ->
                    column.surfaceMaterial() == V5S1Scene.Material.SEDIMENT
                            && witness.projectionSites().stream().anyMatch(site ->
                                    site.worldX() == x && site.worldZ() == z && matchesProfile(site, label));
            default -> false;
        };
    }

    public static boolean isDebrisLabel(String label) {
        return label.equals("geolab:debris_receiver") || label.equals("geolab:debris_uplift")
                || label.equals("geolab:debris_control");
    }

    static boolean matchesProfile(V5S1DebrisFeatureWitness.ProjectionSite site, String label) {
        long change = site.profile().integerSurfaceChange();
        return switch (label) {
            case "geolab:debris_uplift" -> change > 0;
            case "geolab:debris_control" -> change == 0;
            default -> true;
        };
    }

    /** Index only the finite, explicit receiver sites, once for this invocation. */
    private static NearestLandformSearch.Result findDebris(NearestLandformSearch.Query query,
                                                            Bounds bounds, BooleanSupplier cancelled,
                                                            V5S1DebrisFeatureWitness witness) {
        if (cancelled.getAsBoolean()) return cancelled(0);
        var search = new NearestLandformSearch(16);
        var byCell = new LinkedHashMap<NearestLandformSearch.Cell, java.util.List<NearestLandformSearch.Target>>();
        for (var site : witness.projectionSites()) {
            if (cancelled.getAsBoolean()) return cancelled(0);
            if (!bounds.contains(site.worldX(), site.worldZ())) continue;
            if (!matchesProfile(site, query.label())) continue;
            var target = new NearestLandformSearch.Target("geolab:v5_s1/debris_receiver/"
                    + site.componentId() + "/" + site.worldX() + "/" + site.worldZ(), Set.of(query.label()),
                    site.worldX() + .5, site.surfaceY() + (site.snowLayers() > 0 ? 1 : 0), site.worldZ() + .5, 0);
            byCell.computeIfAbsent(search.index(target.x(), target.z()), ignored -> new ArrayList<>()).add(target);
        }
        var found = search.search(query, cell -> byCell.getOrDefault(cell, java.util.List.of()), cancelled);
        return cancelled.getAsBoolean() ? cancelled(found.visitedCells()) : found;
    }

    private static void requireWitness(V5S1Scene scene, V5S1DebrisFeatureWitness witness) {
        if (witness == null || !witness.sceneFingerprint().equals(scene.fingerprint())
                || !witness.historyFingerprint().equals(scene.history().fingerprint()))
            throw new IllegalArgumentException("Missing or foreign debris observation witness");
    }

    private static NearestLandformSearch.Result cancelled(int visitedCells) {
        return new NearestLandformSearch.Result(NearestLandformSearch.Status.CANCELLED,
                java.util.Optional.empty(), Double.NaN, visitedCells);
    }

    private static boolean bare(V5S1BlockColumn column) {
        return column.snowLayers() == 0 && column.surfaceMaterial() == V5S1Scene.Material.BARE_ROCK;
    }
}
