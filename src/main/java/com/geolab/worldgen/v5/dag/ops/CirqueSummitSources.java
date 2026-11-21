package com.geolab.worldgen.v5.dag.ops;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** Spatial evidence only: no summit may be classified from these receipts alone. */
public final class CirqueSummitSources {
    public static final int RADIUS = 8;
    private static final int DIAM = 2 * RADIUS + 1;
    public record Wall(int toeX, int toeZ, int wallX, int wallZ, double loss, double angle) {}
    public record Candidate(int x, int z, List<Wall> walls) {
        public Candidate { walls = List.copyOf(walls); }
    }

    public static List<Candidate> find(SeededCirqueHistory.Window w, int left, int top, int width, int height) {
        int s = w.input().side(), margin = CirqueWallHistory.CATCHMENT_HALO + RADIUS;
        if (left < margin || top < margin || left+width > s-margin || top+height > s-margin)
            throw new IllegalArgumentException("incomplete cirque history around summit");
        var candidates = new ArrayList<Candidate>();
        var bed = w.input().bed();
        for (int z = top; z < top+height; z++) for (int x = left; x < left+width; x++) {
            int center = z*s+x;
            boolean summit = true;
            for (int dz = -2; dz <= 2 && summit; dz++) for (int dx = -2; dx <= 2; dx++)
                if ((dx != 0 || dz != 0) && bed[center+dz*s+dx] >= bed[center]) summit = false;
            if (!summit) continue;
            List<Wall> faces = attachedWalls(w,x,z);
            if (faces.size() < 3) continue;
            var enclosing = enclosingFaces(faces);
            if (!enclosing.isEmpty())
                candidates.add(new Candidate(world(w.minNodeX(),x),world(w.minNodeZ(),z),enclosing));
        }
        return List.copyOf(candidates);
    }

    private static List<Wall> attachedWalls(SeededCirqueHistory.Window w, int x, int z) {
        int s = w.input().side(), center = z*s+x;
        var bed = w.input().bed();
        boolean[] seen = new boolean[DIAM*DIAM];
        int[] queue = new int[seen.length];
        var faces = new ArrayList<Wall>();
        for (int a = 0; a < seen.length; a++) {
            int u = a%DIAM-RADIUS, v = a/DIAM-RADIUS;
            if (seen[a] || u*u+v*v > RADIUS*RADIUS || w.result().transportedIce()[center+u+v*s] <= 0) continue;
            seen[a] = true; queue[0] = a;
            Wall best = null;
            for (int k = 0, count = 1; k < count; k++) {
                int p = queue[k], du = p%DIAM-RADIUS, dv = p/DIAM-RADIUS, toe = center+du+dv*s;
                for (int vz = -1; vz <= 1; vz++) for (int ux = -1; ux <= 1; ux++) {
                    if (ux == 0 && vz == 0) continue;
                    int uu = du+ux, vv = dv+vz;
                    if (uu*uu+vv*vv > RADIUS*RADIUS) continue;
                    int target = RADIUS+uu+(RADIUS+vv)*DIAM, wall = center+uu+vv*s;
                    if (!seen[target] && w.result().transportedIce()[wall] > 0) {
                        seen[target] = true; queue[count++] = target;
                    }
                    if (du*ux+dv*vz >= 0 || bed[toe] >= bed[center] || bed[wall] >= bed[center]) continue;
                    double loss = w.result().wallFromToe(toe,ux,vz);
                    if (loss < 1 || (best != null && loss <= best.loss)) continue;
                    best = new Wall(world(w.minNodeX(),x+du),world(w.minNodeZ(),z+dv),
                            world(w.minNodeX(),x+uu),world(w.minNodeZ(),z+vv),loss,Math.atan2(dv,du));
                }
            }
            if (best != null) faces.add(best);
        }
        faces.sort(Comparator.comparingDouble(Wall::loss).reversed());
        return faces;
    }

    private static List<Wall> enclosingFaces(List<Wall> faces) {
        if (faces.size() >= 4) {
            List<Wall> best = List.of();
            double bestLoss = -1.0;
            for (int a = 0; a < faces.size(); a++) for (int b = a + 1; b < faces.size(); b++)
                for (int c = b + 1; c < faces.size(); c++) for (int d = c + 1; d < faces.size(); d++) {
                    var selected = List.of(faces.get(a), faces.get(b), faces.get(c), faces.get(d));
                    if (!encloses(selected, Math.PI / 12.0)) continue;
                    double loss = selected.stream().mapToDouble(Wall::loss).sum();
                    if (loss > bestLoss) {
                        bestLoss = loss;
                        best = selected;
                    }
                }
            if (!best.isEmpty()) return best;
        }
        return enclosingTriplet(faces);
    }

    private static List<Wall> enclosingTriplet(List<Wall> faces) {
        for (int a=0; a<faces.size(); a++) for (int b=a+1; b<faces.size(); b++)
            for (int c=b+1; c<faces.size(); c++) {
                var selected = List.of(faces.get(a), faces.get(b), faces.get(c));
                if (encloses(selected, Math.PI / 6.0)) return selected;
            }
        return List.of();
    }

    private static boolean encloses(List<Wall> selected, double minimumGap) {
        double[] ang = selected.stream().mapToDouble(Wall::angle).sorted().toArray();
        double smallest = Double.POSITIVE_INFINITY, largest = 0.0;
        for (int i = 0; i < ang.length; i++) {
            double gap = i + 1 < ang.length ? ang[i + 1] - ang[i] : 2 * Math.PI - ang[i] + ang[0];
            smallest = Math.min(smallest, gap);
            largest = Math.max(largest, gap);
        }
        return smallest >= minimumGap && largest < Math.PI;
    }

    private static int world(int min, int index) { return (min+index)*CirqueWallHistory.SPACING; }
    private CirqueSummitSources() {}
}
