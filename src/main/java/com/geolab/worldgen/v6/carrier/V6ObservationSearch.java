package com.geolab.worldgen.v6.carrier;

import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.performance.PlanningCancellation;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.mainbatch.FrozenSituationDomain;
import com.geolab.worldgen.v6.mainbatch.FrozenSituationDomain.NodeWitness;
import com.geolab.worldgen.v6.modules.alpine.AlpineSituation;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/**
 * Bounded, non-chunk-generating observation search across V6 {@code 512m} {@link FrozenSituationDomain}s
 * for all 24 {@link AlpineSituation}s, 6 subsystem aliases, and 16 {@link ScientificRockType}s.
 */
public final class V6ObservationSearch {
    public static final int DEFAULT_RADIUS = 6144;
    public static final int MAX_RADIUS = 32768;
    public static final int MAX_VISITED_DOMAINS = 512;

    public enum Status {
        FOUND,
        NOT_FOUND_IN_RADIUS,
        BUDGET_EXHAUSTED,
        CANCELLED
    }

    public static final Map<String, String> SITUATION_LABELS;
    public static final Map<String, ScientificRockType> ROCK_TYPES_BY_KEY;

    static {
        Map<String, String> labels = new LinkedHashMap<>();
        for (AlpineSituation sit : AlpineSituation.values()) {
            if (sit == AlpineSituation.UNRESOLVED_BASIN) continue;
            String shortKey = sit.situationId().substring("geolab:alpine/".length());
            labels.put(shortKey, sit.displayNameZh() + " [" + sit.subsystemId() + "]");
        }
        labels.put("horn", "角峰全族 (对称/偏斜/窄岩塔/宽基多面角峰)");
        labels.put("broad_summit_cap", "低冰蚀缓倾硬岩宽钝峰帽");
        labels.put("tarn", "冰斗湖");
        labels.put("semi_ablated_glacier", "消融冰舌区（洁净、覆碛、地热异常）");
        labels.put("geothermal_glacier", "地热异常冰川区");
        labels.put("u_trough", "抛物线型 U 形冰川槽谷与岩槛阶地");
        labels.put("moraine", "冰缘堆积带");
        SITUATION_LABELS = Collections.unmodifiableMap(labels);

        Map<String, ScientificRockType> rocks = new LinkedHashMap<>();
        for (ScientificRockType r : ScientificRockType.values()) {
            rocks.put(r.path(), r);
        }
        ROCK_TYPES_BY_KEY = Collections.unmodifiableMap(rocks);
    }

    public record Bounds(int minX, int minZ, int maxX, int maxZ) {
        public boolean contains(int x, int z) {
            return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
        }
    }

    public record SearchMatch(
            String key,
            String label,
            int targetX,
            int targetY,
            int targetZ,
            int landingX,
            int landingY,
            int landingZ,
            double distanceMetres,
            ScientificRockType primaryRock,
            String detailSummary
    ) {}

    public record SearchOutcome(
            Status status,
            Optional<SearchMatch> match,
            int visitedDomains
    ) {}

    private V6ObservationSearch() {}

    public static Optional<ScientificRockType> parseRockType(String raw) {
        if (raw == null) return Optional.empty();
        String clean = raw.toLowerCase(Locale.ROOT).trim();
        if (clean.startsWith("geolab:")) clean = clean.substring(7);
        return Optional.ofNullable(ROCK_TYPES_BY_KEY.get(clean));
    }

    public static SearchOutcome searchSituation(
            V6PipelineEngine engine,
            String rawKey,
            double originX,
            double originZ,
            int radius,
            Bounds bounds,
            BooleanSupplier cancelled
    ) {
        String key = normalizeKey(rawKey);
        if (!SITUATION_LABELS.containsKey(key)) {
            return new SearchOutcome(Status.NOT_FOUND_IN_RADIUS, Optional.empty(), 0);
        }
        if (engine.identity().usesCirqueBasins() && (key.equals("tarn") || key.equals("overdeepened_tarn_cirque"))) {
            var search = new V6TarnSearch(engine, key, originX, originZ, radius, bounds);
            return scanDomains(originX, originZ, radius, bounds, cancelled, search::scan);
        }
        if (engine.identity().usesAlpineWatersheds() && switch (key) {
            case "braided_channel","gravel_bar","spring","mountain_stream","valley_pool","moraine_lake",
                    "ice_covered_lake","rockfall_lake","lake_outlet","underflow","seep","step_pool",
                    "ephemeral_bed","losing_stream","stream_bank" -> true;
            default -> false;
        }) {
            return scanDomains(originX,originZ,radius,bounds,cancelled,(i,j,best) -> {
                var domain = engine.situationDomainAt(i,j);
                int size=FrozenSituationDomain.CORE_SIZE_M;
                var points=com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule.waterPoints(domain,i*size,j*size,key);
                for (long point:points) {
                    int x=(int)(point>>32), z=(int)point;
                    if (!bounds.contains(x,z)) continue;
                    double dist=Math.hypot(x+0.5-originX,z+0.5-originZ);
                    if (dist>radius || best!=null && dist>=best.distanceMetres()) continue;
                    var column=domain.synthesizeColumnAt(x,z);
                    if (!column.situationId().equals("geolab:alpine/"+key)) continue;
                    boolean exposed = switch (key) {
                        case "gravel_bar", "underflow", "seep", "ephemeral_bed", "stream_bank" -> true;
                        default -> false;
                    };
                    if (exposed == column.hasSurfaceWater()) continue;
                    best=buildMatch(key,SITUATION_LABELS.get(key),originX,originZ,domain,x,z,NodeWitness.from(column));
                }
                return best;
            });
        }
        return runDomainSpiral(engine, originX, originZ, radius, bounds, cancelled,
                (domain, wx, wz, col) -> matchesSituationKey(key, col)
                        ? Optional.of(buildMatch(key, SITUATION_LABELS.get(key), originX, originZ, domain, wx, wz, col))
                        : Optional.empty());
    }

    public static SearchOutcome searchRock(
            V6PipelineEngine engine,
            ScientificRockType rock,
            double originX,
            double originZ,
            int radius,
            Bounds bounds,
            BooleanSupplier cancelled
    ) {
        String label = V6CommandDiagnostics.rockDisplayNameZh(rock) + " (" + rock.blockId() + ")";
        return runDomainSpiral(engine, originX, originZ, radius, bounds, cancelled,
                (domain, wx, wz, col) -> (col.surfaceBedrock() == rock || col.erraticClastRock() == rock)
                        ? Optional.of(buildMatch(rock.path(), label, originX, originZ, domain, wx, wz, col))
                        : Optional.empty());
    }

    @FunctionalInterface
    private interface NodePredicate {
        Optional<SearchMatch> evaluate(FrozenSituationDomain domain, int wx, int wz, NodeWitness col);
    }

    private static SearchOutcome runDomainSpiral(
            V6PipelineEngine engine,
            double originX,
            double originZ,
            int radius,
            Bounds bounds,
            BooleanSupplier cancelled,
            NodePredicate predicate
    ) {
        return scanDomains(originX, originZ, radius, bounds, cancelled, (domainX, domainZ, best) -> {
            FrozenSituationDomain domain = engine.situationDomainAt(domainX, domainZ);
            for (int nz = FrozenSituationDomain.HALO_NODES;
                 nz < FrozenSituationDomain.HALO_NODES + FrozenSituationDomain.CORE_NODES; nz++) {
                int wz = domain.windowMinZ() + nz * FrozenSituationDomain.NODE_STEP_M + FrozenSituationDomain.NODE_STEP_M / 2;
                for (int nx = FrozenSituationDomain.HALO_NODES;
                     nx < FrozenSituationDomain.HALO_NODES + FrozenSituationDomain.CORE_NODES; nx++) {
                    int wx = domain.windowMinX() + nx * FrozenSituationDomain.NODE_STEP_M + FrozenSituationDomain.NODE_STEP_M / 2;
                    if (!bounds.contains(wx, wz)) continue;
                    double dist = Math.hypot(wx + 0.5 - originX, wz + 0.5 - originZ);
                    if (dist > radius || (best != null && dist >= best.distanceMetres())) continue;
                    NodeWitness col = domain.observationAtNode(nz * FrozenSituationDomain.GRID_DIM + nx);
                    Optional<SearchMatch> candidate = predicate.evaluate(domain, wx, wz, col);
                    if (candidate.isPresent()) {
                        best = candidate.get();
                    }
                }
            }
            return best;
        });
    }

    @FunctionalInterface
    private interface DomainScan {
        SearchMatch scan(int domainX, int domainZ, SearchMatch best);
    }

    private static SearchOutcome scanDomains(double originX, double originZ, int radius, Bounds bounds,
                                              BooleanSupplier cancelled, DomainScan scan) {
        if (radius < 0 || radius > MAX_RADIUS) throw new IllegalArgumentException("Search radius out of range");
        PlanningCancellation.run(cancelled, () -> Boolean.TRUE);
        int centerDx = FrozenSituationDomain.domainCoordForBlock((int) Math.floor(originX));
        int centerDz = FrozenSituationDomain.domainCoordForBlock((int) Math.floor(originZ));
        int domainRadius = Math.ceilDiv(radius, FrozenSituationDomain.CORE_SIZE_M) + 1;

        List<int[]> domainOrder = new ArrayList<>();
        for (int dz = -domainRadius; dz <= domainRadius; dz++) {
            for (int dx = -domainRadius; dx <= domainRadius; dx++) {
                int domX = centerDx + dx;
                int domZ = centerDz + dz;
                int size = FrozenSituationDomain.CORE_SIZE_M;
                int x0 = Math.max(domX * size, bounds.minX()), z0 = Math.max(domZ * size, bounds.minZ());
                int x1 = Math.min(domX * size + size - 1, bounds.maxX());
                int z1 = Math.min(domZ * size + size - 1, bounds.maxZ());
                if (x0 > x1 || z0 > z1) continue;
                double minPossibleDist = Math.hypot(Math.clamp(originX, x0 + .5, x1 + .5) - originX,
                        Math.clamp(originZ, z0 + .5, z1 + .5) - originZ);
                if (minPossibleDist <= radius) {
                    domainOrder.add(new int[]{domX, domZ, (int) Math.floor(minPossibleDist)});
                }
            }
        }
        domainOrder.sort(Comparator.comparingInt(a -> a[2]));

        SearchMatch best = null;
        int visited = 0;
        for (int[] entry : domainOrder) {
            PlanningCancellation.run(cancelled, () -> Boolean.TRUE);
            if (best != null && entry[2] > best.distanceMetres()) {
                break;
            }
            if (visited >= MAX_VISITED_DOMAINS) {
                return best != null
                        ? new SearchOutcome(Status.FOUND, Optional.of(best), visited)
                        : new SearchOutcome(Status.BUDGET_EXHAUSTED, Optional.empty(), visited);
            }
            visited++;
            var previous = best;
            best = PlanningCancellation.run(cancelled, () -> scan.scan(entry[0], entry[1], previous));
        }

        return best != null
                ? new SearchOutcome(Status.FOUND, Optional.of(best), visited)
                : new SearchOutcome(Status.NOT_FOUND_IN_RADIUS, Optional.empty(), visited);
    }

    private static SearchMatch buildMatch(
            String key,
            String label,
            double originX,
            double originZ,
            FrozenSituationDomain domain,
            int wx,
            int wz,
            NodeWitness col
    ) {
        int lx = wx;
        int lz = wz;
        int ly = col.topY() + 1;
        if (col.hasStandingWater()) {
            for (int r = 4; r <= 28; r += 4) {
                boolean foundDry = false;
                for (int[] dir : new int[][]{{r, 0}, {-r, 0}, {0, r}, {0, -r}}) {
                    V6ColumnProfile rim = domain.synthesizeColumnAt(wx + dir[0], wz + dir[1]);
                    if (!rim.hasStandingWater()) {
                        lx = wx + dir[0];
                        lz = wz + dir[1];
                        ly = rim.topY() + 1;
                        foundDry = true;
                        break;
                    }
                }
                if (foundDry) break;
            }
        }
        String detail = String.format(Locale.ROOT, "情况=%s | 海拔=%dm | 热流=%.0fmW/m²",
                V6CommandDiagnostics.situationDisplayNameZh(col.situationId()),
                V6WorldIdentity.toTrueElevationMetres(col.topY()),
                col.geothermalFluxMwM2());
        return new SearchMatch(
                key,
                label,
                wx,
                col.topY(),
                wz,
                lx,
                ly,
                lz,
                Math.hypot(wx + 0.5 - originX, wz + 0.5 - originZ),
                col.surfaceBedrock(),
                detail
        );
    }

    private static boolean matchesSituationKey(String key, NodeWitness col) {
        String sitId = col.situationId();
        if (col.netIceM() <= 0 && (sitId.endsWith("active_valley_glacier_trunk")
                || sitId.endsWith("clean_retreating_ablation_tongue")
                || sitId.endsWith("debris_mantled_semi_ablated_glacier")
                || sitId.endsWith("geothermal_enhanced_collapsing_glacier")
                || sitId.endsWith("accumulation_firn_cirque"))) return false;
        if (sitId.equals("geolab:alpine/" + key)) return true;
        return switch (key) {
            case "horn" -> sitId.endsWith("_horn");
            case "broad_summit_cap" -> sitId.endsWith("low_glaciation_broad_summit_cap");
            case "tarn" -> sitId.endsWith("overdeepened_tarn_cirque") && col.hasStandingWater();
            case "semi_ablated_glacier" -> sitId.endsWith("clean_retreating_ablation_tongue")
                    || sitId.endsWith("debris_mantled_semi_ablated_glacier")
                    || sitId.endsWith("geothermal_enhanced_collapsing_glacier");
            case "geothermal_glacier" -> sitId.endsWith("geothermal_enhanced_collapsing_glacier");
            case "u_trough" -> sitId.endsWith("parabolic_u_trough")
                    || sitId.endsWith("stepped_riegel_and_paternoster_basins");
            case "moraine" -> sitId.endsWith("terminal_and_recessional_moraine_loops");
            default -> false;
        };
    }

    public static String normalizeKey(String raw) {
        String k = raw.toLowerCase(Locale.ROOT).trim();
        if (k.startsWith("geolab:alpine/")) return k.substring("geolab:alpine/".length());
        if (k.startsWith("geolab:")) return k.substring("geolab:".length());
        return k;
    }
}
