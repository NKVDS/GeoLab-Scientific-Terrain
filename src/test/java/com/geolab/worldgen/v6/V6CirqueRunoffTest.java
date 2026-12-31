// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6;

import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Locale;

/**
 * Independent forward-height-order reconstruction on actual published rock.
 * The solver works in reverse from the shoreline. This check starts with every
 * cell of the local domain and uses no catchment mask to select its donors.
 */
public final class V6CirqueRunoffTest {
    private V6CirqueRunoffTest() {}

    public static void main(String[] args) {
        var registry = new V6ModuleRegistry().register(new GlaciatedAlpineModule());
        var spec = new V6ClimateDraftSpec("DESIGNATED_SYSTEM", GlaciatedAlpineModule.ID,
                "Dc", 42.5, "Im-B", "w", "DEEPLY_INCISED_RANGE");
        var engine = new V6PipelineEngine(spec.resolveIdentity(73, registry, 11), registry);
        checkSite(engine, -421, -358, false);
        checkSite(engine, -1089, 2120, true);
        checkSite(engine, 1238, 310, false);
        System.out.println("V6_CIRQUE_RUNOFF_OK");
    }

    private static void checkSite(V6PipelineEngine engine, int x, int z, boolean dependent) {
        var basin = GlaciatedAlpineModule.basinAt(engine.situationDomainForBlock(x, z), x, z).orElseThrow();
        var r = basin.report();
        int radius = (int) Math.floor(r.site().lengthM()) - 1;
        int stride = 2 * radius + 1;
        int[] heights = new int[stride * stride];
        int[] offsets = {1, -1, stride, -stride};
        var order = new ArrayList<Integer>();
        for (int cz = (z - radius) >> 4; cz <= (z + radius) >> 4; cz++) {
            for (int cx = (x - radius) >> 4; cx <= (x + radius) >> 4; cx++) {
                for (var c : engine.projectChunkColumns(cx, cz)) {
                    int dx = c.worldX() - x, dz = c.worldZ() - z;
                    if (Math.abs(dx) > radius || Math.abs(dz) > radius) continue;
                    int i = dx + radius + (dz + radius) * stride;
                    heights[i] = c.bedrockTopY();
                    if (dx * dx + dz * dz < radius * radius) order.add(i);
                }
            }
        }

        // Reconstruct the connected footprint from the rock surface and the reference sill.
        var wet = new boolean[heights.length];
        var todo = new java.util.ArrayDeque<Integer>();
        todo.add(heights.length / 2);
        int area = 0;
        while (!todo.isEmpty()) {
            int i = todo.removeFirst();
            if (wet[i] || heights[i] >= r.spillY()) continue;
            if (i < stride || i >= heights.length - stride || i % stride == 0 || i % stride == stride - 1) {
                throw new AssertionError("Cut-off wall");
            }
            area++;
            wet[i] = true;
            heights[i] = r.spillY();
            for (int d : offsets) todo.add(i + d);
        }
        check(area == r.footprintM2(), "Wrong footprint");
        order.sort(Comparator.comparingInt(i -> heights[i]));
        var feeds = wet.clone();
        int banks = 0, upland = 0;
        double bankRunoff = 0, uplandRunoff = 0;
        for (int i : order) {
            if (wet[i]) continue;
            int low = heights[i];
            for (int d : offsets) low = Math.min(low, heights[i + d]);
            boolean reaches = low < heights[i], direct = false;
            for (int d : offsets) if (heights[i + d] == low) {
                reaches &= feeds[i + d];
                direct |= wet[i + d];
            }
            int wx = x + i % stride - radius, wz = z + i / stride - radius;
            check(reaches == basin.drainsToBasin(wx, wz), "Drainage disagreement at " + wx + "," + wz);
            if (!reaches) continue;
            feeds[i] = true;
            var fields = engine.fieldBusForBlock(wx, wz);
            var climate = fields.climateAt(wx, wz);
            int h = V6WorldIdentity.toTrueElevationMetres(heights[i]);
            double k = fields.lithologyAt(wx, h, wz).permeabilityLog10();
            double t = Math.clamp((k + 15) / 4.5, 0, 1);
            double retained = 1 - (6 * Math.pow(t, 5) - 15 * Math.pow(t, 4) + 10 * Math.pow(t, 3));
            double temp = climate.meanSeaLevelTempC() - h * climate.lapseRateCPerM();
            double contribution = h >= fields.localElaElevationM(wx, wz) || temp + climate.seasonalAmpC() <= 0
                    ? 0 : Math.max(0, retained * climate.annualPrecipMm() - 30 * Math.max(0, temp + 5)) / 1000;
            if (direct) {
                banks++;
                bankRunoff += contribution;
            } else {
                upland++;
                uplandRunoff += contribution;
            }
        }
        var b = r.budget();
        check(banks == b.contributingBankM2() && upland == b.contributingUplandM2() && upland > 0, "Double counting");
        check(Math.abs(b.bankRunoff() - bankRunoff) < 1e-8 && Math.abs(b.uplandRunoff() - uplandRunoff) < 1e-8,
                "Upstream volume mismatch");
        if (dependent) {
            check(r.wet() && b.net() - uplandRunoff < 0, "The upstream contribution must change the outcome");
            check(b.net() - 0.02 * b.seepage() < 0, "Expected a leakage-sensitive basin");
        }
        System.out.printf(Locale.ROOT, "runoff=%d,%d bank=%d upland=%d m3=%.2f net_without_upland=%.2f net=%.2f%n",
                x, z, banks, upland, b.runoff(), b.net() - uplandRunoff, b.net());
    }

    private static void check(boolean valid, String message) {
        if (!valid) throw new AssertionError(message);
    }
}
