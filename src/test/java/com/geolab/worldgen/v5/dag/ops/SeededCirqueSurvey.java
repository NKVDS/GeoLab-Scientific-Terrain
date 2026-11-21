package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import java.util.ArrayList;
import java.util.Arrays;

/** Exploratory measurement, not a horn classifier or positive acceptance test. */
public final class SeededCirqueSurvey {
    public static void main(String[] args) {
        for (long seed : new long[]{73,74}) {
            var engine = S2MacroPatchEngine.createDefault(seed);
            var input = SeededCirqueHistory.sample(engine.inheritedRelief(),engine.worldIdentity(),
                    engine.lithologyField(),-112,-112,225,()->{});
            for (boolean catchment : new boolean[]{false,true}) {
                var result = catchment ? CirqueWallHistory.evolveCatchment(input,()->{}) :
                        CirqueWallHistory.evolve(input,()->{});
                measure(seed,catchment,new SeededCirqueHistory.Window(-112,-112,input,result));
            }
        }
    }

    private static void measure(long seed, boolean catchment, SeededCirqueHistory.Window report) {
            double maxWall = 0, maxIce = 0;
            int changed = 0, wallMetres = 0, total = 0, at = 0;
            int h = CirqueWallHistory.CATCHMENT_HALO, s = report.input().side();
            for (int z = h; z < s-h; z++) for (int x = h; x < s-h; x++) {
                int i = z*s+x;
                double initial = report.input().bed()[i], loss = report.result().wallCut()[i];
                total++;
                if (Math.round(initial) != Math.round(initial-loss)) changed++;
                if (loss >= 1) wallMetres++;
                if (loss > maxWall) { maxWall = loss; at = i; }
                maxIce = Math.max(maxIce, report.result().peakIce()[i]);
            }
            System.out.printf("CIRQUE_SURVEY seed=%d catchment=%b supports=%d rounded_wall_changes=%d metre_cuts=%d max_wall_m=%.6f at=%d,%d max_ice_m=%.6f%n",
                    seed,catchment,total,changed,wallMetres,maxWall,(report.minNodeX()+at%s)*CirqueWallHistory.SPACING,
                    (report.minNodeZ()+at/s)*CirqueWallHistory.SPACING,maxIce);
            auditSummits(report);
    }

    private record Face(double angle, double loss, int toe, int wall) {}
    private static void auditSummits(SeededCirqueHistory.Window w) {
        int s = w.input().side(), h = CirqueWallHistory.CATCHMENT_HALO, radius = 8;
        int maxima = 0, surrounded = 0, resolved = 0;
        double[] bed = w.input().bed();
        for (int z = h+radius; z < s-h-radius; z++) for (int x = h+radius; x < s-h-radius; x++) {
            int i = z*s+x;
            boolean high = true;
            for (int dz = -2; dz <= 2 && high; dz++) for (int dx = -2; dx <= 2; dx++)
                if ((dx != 0 || dz != 0) && bed[i] <= bed[i+dx+dz*s]) high = false;
            if (!high) continue;
            maxima++;
            int diam = radius*2+1;
            boolean[] seen = new boolean[diam*diam];
            int[] queue = new int[seen.length];
            var faces = new ArrayList<Face>();
            for (int a = 0; a < seen.length; a++) {
                int u = a%diam-radius, v = a/diam-radius;
                if (seen[a] || u*u+v*v > radius*radius || w.result().transportedIce()[i+u+v*s] <= 0) continue;
                seen[a] = true; queue[0] = a;
                double best = 0, angle = 0;
                int atToe = -1, atWall = -1;
                for (int k = 0, count = 1; k < count; k++) {
                    int p = queue[k], du = p%diam-radius, dv = p/diam-radius, toe = i+du+dv*s;
                    for (int vz = -1; vz <= 1; vz++) for (int ux = -1; ux <= 1; ux++) {
                        if (ux == 0 && vz == 0) continue;
                        int uu = du+ux, vv = dv+vz;
                        if (uu*uu+vv*vv > radius*radius) continue;
                        int target = radius+uu+(radius+vv)*diam;
                        if (!seen[target] && w.result().transportedIce()[i+uu+vv*s] > 0) {
                            seen[target] = true; queue[count++] = target;
                        }
                        // Require the wall to face the peak and to lie on its downslope flank.
                        if (du*ux+dv*vz >= 0 || bed[toe] >= bed[i] || bed[toe+ux+vz*s] > bed[i]) continue;
                        double loss = w.result().wallFromToe(toe,ux,vz);
                        if (loss > best) {
                            best = loss; angle = Math.atan2(dv, du);
                            atToe = toe; atWall = toe+ux+vz*s;
                        }
                    }
                }
                if (best > 0) faces.add(new Face(angle,best,atToe,atWall));
            }
            boolean three = false, metre = false;
            for (int a = 0; a < faces.size(); a++) for (int b = a+1; b < faces.size(); b++)
                for (int c = b+1; c < faces.size(); c++) {
                    var f = faces.get(a); var g = faces.get(b); var j = faces.get(c);
                    double[] ang = {f.angle,g.angle,j.angle}; Arrays.sort(ang);
                    double gap1 = ang[1]-ang[0], gap2 = ang[2]-ang[1], gap3 = 2*Math.PI-gap1-gap2;
                    if (Math.min(gap1,Math.min(gap2,gap3)) < Math.PI/6 ||
                            Math.max(gap1,Math.max(gap2,gap3)) >= Math.PI) continue;
                    three = true;
                    if (Math.min(f.loss,Math.min(g.loss,j.loss)) >= 1) {
                        if (!metre) {
                            System.out.printf("CIRQUE_PROFILE summit=%s bed=%.3f%n",coords(w,i),bed[i]);
                            for (Face side : new Face[]{f,g,j})
                                System.out.printf("  toe=%s wall=%s loss=%.4f wall_bed=%.3f toe_bed=%.3f%n",
                                        coords(w,side.toe),coords(w,side.wall),side.loss,bed[side.wall],bed[side.toe]);
                        }
                        metre = true;
                    }
                }
            if (three) surrounded++;
            if (metre) resolved++;
        }
        System.out.printf("CIRQUE_SOURCES local_highs=%d three_source_sectors=%d three_metre_resolved_walls=%d%n",
                maxima,surrounded,resolved);
    }

    private static String coords(SeededCirqueHistory.Window w, int i) {
        return (w.minNodeX()+i%w.input().side())*CirqueWallHistory.SPACING + "," +
                (w.minNodeZ()+i/w.input().side())*CirqueWallHistory.SPACING;
    }
}
