// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.survey;

import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.modules.alpine.AlpineIceLedger;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Locale;

/** An independent survey of one verified face-connected body. Distribute only
 * positive climate surplus between lower, touching ice faces. Flat cells store
 * unresolved surplus. The directed graph is a routing hypothesis. */
final class BalanceSurvey {
    private static final int[] DX = {0, 1, 0, -1}, DZ = {-1, 0, 1, 0};
    private static long key(int x, int z) { return ((long)x << 32) | (z & 0xffffffffL); }

    static void write(V6PipelineEngine engine, IceBody.Result body, Path dir) throws IOException {
        var cells = new ArrayList<>(body.ice());
        cells.sort(Comparator.comparingInt(IceBody.Stack::upper).reversed());
        var ids = new HashMap<Long,Integer>();
        for (int i = 0; i < cells.size(); i++) {
            var c = cells.get(i);
            if (!c.situation().endsWith("hanging_tributary_mouth")
                    && !c.situation().endsWith("relict_rock_glacier_tongue")) ids.put(key(c.x(),c.z()),i);
        }
        double[] incoming = new double[cells.size()];
        int[] feeders = new int[cells.size()];
        double[] weights = new double[4];
        int[] receivers = new int[4];
        double accumulation = 0, surface = 0, bottom = 0, retained = 0, depleted = 0;
        int splits = 0, joins = 0, positive = 0, negative = 0;
        long glacierIce = 0;
        try (var out = Files.newBufferedWriter(dir.resolve("balance.csv"), StandardOpenOption.CREATE_NEW)) {
            out.write("x,z,net_ice_m,accumulation_mm,surface_loss_mm,basal_loss_mm,net_mm,incoming_mm,stored_mm,feeders,north_mm,east_mm,south_mm,west_mm\n");
            for (int i = 0; i < cells.size(); i++) {
                var c = cells.get(i);
                if (!ids.containsKey(key(c.x(),c.z()))) continue;
                var b = AlpineIceLedger.account(engine,engine.projectColumn(c.x(),c.z()));
                if (!b.glacier() || c.thickness() != b.netIceM()) throw new IllegalStateException("Ice contact mismatch");
                glacierIce += b.netIceM();
                accumulation += b.accumulationMm();
                surface += b.surfaceLossMm();
                bottom += b.basalLossMm();
                if (b.changeMm() > 0) positive++;
                if (b.changeMm() < 0) negative++;
                double sum = 0, surplus = b.changeMm() + incoming[i];
                int arms = 0;
                for (int d = 0; d < 4; d++) {
                    weights[d] = 0;
                    int j = ids.getOrDefault(key(c.x()+DX[d],c.z()+DZ[d]), -1);
                    if (j < 0 || !c.touches(cells.get(j))) continue;
                    var p = cells.get(j);
                    int drop = c.upper() - p.upper();
                    if (drop <= 0) continue;
                    int face = p.upper() - Math.max(c.lower(),p.lower()) + 1;
                    receivers[d] = j;
                    weights[d] = face * (double)drop;
                    sum += weights[d];
                    arms++;
                }
                double mobile = sum > 0 ? Math.max(0,surplus) : 0;
                if (arms > 1 && mobile > 0) splits++;
                if (feeders[i] > 1) joins++;
                for (int d = 0; d < 4; d++) if (weights[d] > 0) {
                    weights[d] *= mobile / sum;
                    incoming[receivers[d]] += weights[d];
                    if (weights[d] > 0) feeders[receivers[d]]++;
                }
                double stored = surplus - mobile;
                retained += Math.max(0,stored);
                depleted -= Math.min(0,stored);
                out.write(String.format(Locale.ROOT,"%d,%d,%d,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%d,%.4f,%.4f,%.4f,%.4f%n",
                        c.x(),c.z(),b.netIceM(),b.accumulationMm(),b.surfaceLossMm(),b.basalLossMm(),
                        b.changeMm(),incoming[i],stored,feeders[i],weights[0],weights[1],weights[2],weights[3]));
            }
        }
        double change = accumulation - surface - bottom;
        double error = change - retained + depleted;
        if (Math.abs(error) > 1e-8 * Math.max(1, accumulation + surface + bottom))
            throw new IllegalStateException("Water-equivalent routing failed closure");
        Files.writeString(dir.resolve("balance.properties"),
                "glacier_ice_m3=" + glacierIce + "\nglacier_area_m2=" + ids.size() + "\nexcluded_other_ice_m3="
                + (body.volume()-glacierIce) + "\npositive_m2=" + positive + "\nnegative_m2=" + negative
                + "\naccumulation_m3we=" + accumulation/1000 + "\nsurface_loss_m3we=" + surface/1000
                + "\nbasal_loss_m3we=" + bottom/1000 + "\nnet_m3we=" + change/1000
                + "\nclosure_error_m3we=" + error/1000 + "\nsplit_cells=" + splits + "\njoin_cells=" + joins
                + "\nfront_trend=UNRESOLVED\n", StandardOpenOption.CREATE_NEW);
    }
}
