// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.carrier;

import com.geolab.worldgen.performance.PlanningCancellation;
import com.geolab.worldgen.v6.carrier.V6ObservationSearch.Bounds;
import com.geolab.worldgen.v6.carrier.V6ObservationSearch.SearchMatch;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.mainbatch.CirqueErosion;
import com.geolab.worldgen.v6.mainbatch.FrozenSituationDomain;
import com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor;
import com.geolab.worldgen.v6.modules.alpine.AlpineCirqueBasin;
import com.geolab.worldgen.v6.modules.alpine.AlpineSituation;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import java.util.Locale;

/** Enumerate real hollows intersecting a domain. A small lake can fit between all
 * four witnesses of a 32 m cell. Only the chosen target and shore need full columns. */
record V6TarnSearch(V6PipelineEngine engine, String key, double originX, double originZ,
                    int radius, Bounds bounds) {
    SearchMatch scan(int domainX, int domainZ, SearchMatch best) {
        int size = FrozenSituationDomain.CORE_SIZE_M;
        int x0 = domainX * size, z0 = domainZ * size;
        var tile = engine.preBatchTileForBlock(x0, z0);
        if (!GlaciatedAlpineModule.ID.equals(tile.moduleIdAtWorld(x0 + size / 2, z0 + size / 2))) return best;
        var fields = tile.fieldBus();
        int minX = Math.max(x0, bounds.minX()), minZ = Math.max(z0, bounds.minZ());
        int maxX = Math.min(x0 + size - 1, bounds.maxX()), maxZ = Math.min(z0 + size - 1, bounds.maxZ());
        int reach = CirqueErosion.MAX_REACH_M, cell = TectonicSkeletonExtractor.NUCLEUS_GRID_M;
        for (int cz = Math.floorDiv(minZ - reach, cell); cz <= Math.floorDiv(maxZ + reach, cell); cz++) {
            for (int cx = Math.floorDiv(minX - reach, cell); cx <= Math.floorDiv(maxX + reach, cell); cx++) {
                PlanningCancellation.checkpoint();
                for (var site : TectonicSkeletonExtractor.cirquesInCell(fields, cx, cz)) {
                    int r = (int) Math.ceil(site.lengthM());
                    if (site.x() + r < minX || site.x() - r > maxX || site.z() + r < minZ || site.z() - r > maxZ) continue;
                    double limit = best == null ? radius : best.distanceMetres();
                    if (distance(site.x(), site.z()) > limit + r) continue;
                    var basin = AlpineCirqueBasin.resolve(fields, site);
                    if (!basin.report().wet()) continue;
                    int tx = 0, tz = 0;
                    boolean found = false;
                    for (int z = Math.max(minZ, site.z() - r); z <= Math.min(maxZ, site.z() + r); z++) {
                        for (int x = Math.max(minX, site.x() - r); x <= Math.min(maxX, site.x() + r); x++) {
                            if (!basin.wetAt(x, z)) continue;
                            double distance = distance(x, z);
                            if (distance > limit || ((found || best != null) && distance == limit)) continue;
                            limit = distance;
                            tx = x;
                            tz = z;
                            found = true;
                        }
                    }
                    if (found) best = checkLanding(basin, tx, tz, best);
                }
            }
        }
        return best;
    }

    private double distance(int x, int z) {
        return Math.hypot(x + 0.5 - originX, z + 0.5 - originZ);
    }

    private SearchMatch checkLanding(AlpineCirqueBasin basin, int tx, int tz, SearchMatch best) {
        var report = basin.report();
        var site = report.site();
        var lake = engine.projectColumn(tx, tz);
        if (!lake.hasStandingWater() || lake.waterSurfaceY() != report.spillY()
                || !lake.situationId().equals(AlpineSituation.OVERDEEPENED_TARN_CIRQUE.situationId())) return best;
        int r = (int) Math.ceil(site.lengthM());
        int lx = 0, lz = 0, distance2 = Integer.MAX_VALUE;
        for (int z = site.z() - r; z <= site.z() + r; z++) {
            for (int x = site.x() - r; x <= site.x() + r; x++) {
                if (!bounds.contains(x, z) || !basin.shoreAt(x, z)) continue;
                int d = (x - tx) * (x - tx) + (z - tz) * (z - tz);
                if (d >= distance2) continue;
                int bed = V6WorldIdentity.toWorldY(
                        TectonicSkeletonExtractor.evaluateBedrockElevationOnly(engine.fieldBusForBlock(x, z), x, z,
                                TectonicSkeletonExtractor.Geometry.CIRQUE_BASINS));
                if (bed < lake.waterSurfaceY() || bed > lake.waterSurfaceY() + 2) continue;
                lx = x;
                lz = z;
                distance2 = d;
            }
        }
        if (distance2 == Integer.MAX_VALUE) return best;
        var shore = engine.projectColumn(lx, lz);
        if (shore.hasSurfaceWater() || shore.topY() != shore.bedrockTopY()
                || shore.topY() < report.spillY() || shore.topY() > report.spillY() + 2) return best;
        String detail = String.format(Locale.ROOT,
                "冰斗湖 %d m² | 蓄水 %d m³ | 最大水深 %d m | 岩槛 Y=%d | 岸边 (%d, %d)",
                report.footprintM2(), report.waterM3(), report.maxDepthM(), report.spillY(), lx, lz);
        return new SearchMatch(key, V6ObservationSearch.SITUATION_LABELS.get(key), tx, lake.topY(), tz,
                lx, shore.topY() + 1, lz, distance(tx, tz), lake.surfaceBedrock(), detail);
    }
}
