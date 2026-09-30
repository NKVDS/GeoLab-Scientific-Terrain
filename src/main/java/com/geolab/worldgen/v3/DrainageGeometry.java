package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import static com.geolab.worldgen.v3.FiveScaleAtlas.*;
import static com.geolab.worldgen.v3.HierarchicalDrainage.*;

/**
 * Physical valley grades and curves for the accepted hierarchical routing graph.
 * Unlike a scaled topological rank, child grades have local relief while every
 * inherited inlet/outlet remains identical from both sides. The model is an
 * idealized pre-incision scaffold, not a real-world river hydraulic simulation.
 */
public final class DrainageGeometry {
    public record Hit(double distance, double x, double z, double bed, double tangentX, double tangentZ) {}
    public static final class Path {
        private final long id;
        private final double[] x, z, y;
        private final double width;

        private Path(long id, double[] x, double[] z, double[] y, double width) {
            this.id = id; this.x = x; this.z = z; this.y = y; this.width = width;
        }
        public long id() { return id; }
        public int samples() { return x.length; }
        public double x(int i) { return x[i]; }
        public double z(int i) { return z[i]; }
        public double bed(int i) { return y[i]; }
        public double width() { return width; }
        public Hit nearest(double px, double pz) {
            double best = Double.POSITIVE_INFINITY, bx = 0, bz = 0, by = 0, tx = 0, tz = 0;
            for (int i = 1; i < x.length; i++) {
                double dx = x[i] - x[i - 1], dz = z[i] - z[i - 1];
                double squared = dx * dx + dz * dz;
                double t = squared < 1e-12 ? 0 : clamp(((px - x[i - 1]) * dx + (pz - z[i - 1]) * dz) / squared, 0, 1);
                double qx = x[i - 1] + dx * t, qz = z[i - 1] + dz * t;
                double d = (px - qx) * (px - qx) + (pz - qz) * (pz - qz);
                if (d < best) {
                    best = d; bx = qx; bz = qz; by = lerp(y[i - 1], y[i], t);
                    double length = Math.sqrt(Math.max(squared, 1e-12)); tx = dx / length; tz = dz / length;
                }
            }
            return new Hit(Math.sqrt(best), bx, bz, by, tx, tz);
        }
    }
    private record Children(int factor, double[] heads) {}
    private final FiveScaleAtlas atlas;
    private final HierarchicalDrainage graph;
    private final LinkedHashMap<Cell, Children> grades = new LinkedHashMap<>(64, .75f, true);
    private final LinkedHashMap<Cell, List<Path>> paths = new LinkedHashMap<>(128, .75f, true);
    private static final int GRADE_CAPACITY = 512, PATH_CAPACITY = 512;

    public DrainageGeometry(FiveScaleAtlas atlas) {
        this.atlas = atlas;
        graph = new HierarchicalDrainage(atlas);
    }
    public HierarchicalDrainage graph() { return graph; }

    public double junctionHeight(Cell cell) {
        if (cell.level() == 0) {
            Node n = atlas.node(cell.tile());
            // Physical coarse base-level proxy; the tiny rank fraction breaks
            // routing-potential plateaus without treating rank as mountain relief.
            return 20 + .48 * n.routingPotential() + .25 * n.rank() / atlas.nodeCount();
        }
        Children p = children(graph.parent(cell));
        int x = Math.floorMod(cell.tile().x(), p.factor), z = Math.floorMod(cell.tile().z(), p.factor);
        return p.heads[z * p.factor + x];
    }

    public double outletHeight(Cell cell) {
        Flow flow = graph.flow(cell);
        if (cell.level() == 0)
            return flow.downstream() == null ? junctionHeight(cell) - .01
                    : .5 * (junctionHeight(cell) + junctionHeight(flow.downstream()));
        if (flow.downstream() == null || !graph.parent(cell).equals(graph.parent(flow.downstream())))
            return outletHeight(graph.parent(cell));
        return .5 * (junctionHeight(cell) + junctionHeight(flow.downstream()));
    }

    public synchronized List<Path> paths(Cell cell) {
        List<Path> cached = paths.get(cell);
        if (cached != null) return cached;
        Flow own = graph.flow(cell);
        List<Path> result = new ArrayList<>();
        Point outward = tangent(cell, own.downstream());
        result.add(curve(cell, own.exit(), outward, outletHeight(cell), id(cell, 101)));
        for (Cell neighbor : neighbors(cell)) {
            if (!graph.contains(neighbor)) continue;
            Flow other = graph.flow(neighbor);
            if (cell.equals(other.downstream())) {
                Point towardNeighbor = tangent(cell, neighbor);
                result.add(curve(cell, other.exit(), towardNeighbor, outletHeight(neighbor), id(neighbor, 101)));
            }
        }
        List<Path> published = List.copyOf(result);
        paths.put(cell, published);
        if (paths.size() > PATH_CAPACITY) paths.remove(paths.keySet().iterator().next());
        return published;
    }

    private synchronized Children children(Cell parent) {
        Children found = grades.get(parent);
        if (found != null) return found;
        int level = parent.level() + 1, factor = level == 3 ? 8 : 4;
        int n = factor * factor;
        double exit = outletHeight(parent);
        double[] caps = new double[n], heads = new double[n];
        Arrays.fill(caps, Double.POSITIVE_INFINITY);
        for (Cell neighbor : neighbors(parent)) {
            if (!graph.contains(neighbor)) continue;
            Flow incoming = graph.flow(neighbor);
            if (!parent.equals(incoming.downstream())) continue;
            double cap = outletHeight(neighbor);
            if (cap + 1e-7 < exit) throw new IllegalStateException("Parent inlet below outlet");
            Point p = incoming.exit();
            int minX = parent.tile().x() * factor, minZ = parent.tile().z() * factor;
            int cx = (int) Math.floor(p.x() / graph.size(level)), cz = (int) Math.floor(p.z() / graph.size(level));
            cx = Math.max(minX, Math.min(minX + factor - 1, cx));
            cz = Math.max(minZ, Math.min(minZ + factor - 1, cz));
            Cell cursor = new Cell(level, new Tile(cx, cz));
            for (int steps = 0; cursor != null && graph.parent(cursor).equals(parent); steps++) {
                if (steps > n) throw new IllegalStateException("Internal route cycle");
                int i = Math.floorMod(cursor.tile().z(), factor) * factor + Math.floorMod(cursor.tile().x(), factor);
                caps[i] = Math.min(caps[i], cap);
                cursor = graph.flow(cursor).downstream();
            }
        }
        Point center = graph.flow(parent).anchor();
        Conditions condition = atlas.conditions(center.x(), center.z());
        double relief = (level == 1 ? 38 : level == 2 ? 34 : 28) * (.72 + .44 * condition.uplift());
        long parentRank = graph.flow(parent).rank();
        for (int z = 0; z < factor; z++) for (int x = 0; x < factor; x++) {
            Cell cell = new Cell(level, new Tile(parent.tile().x() * factor + x, parent.tile().z() * factor + z));
            long distance = graph.flow(cell).rank() - parentRank * 32;
            if (distance < 0 || distance >= 2L * factor) throw new IllegalStateException("Unexpected local routing rank");
            heads[z * factor + x] = Math.min(caps[z * factor + x], exit + relief * (distance + 1) / (2 * factor - 1));
        }
        Children result = new Children(factor, heads);
        grades.put(parent, result);
        if (grades.size() > GRADE_CAPACITY) grades.remove(grades.keySet().iterator().next());
        return result;
    }

    private Path curve(Cell cell, Point end, Point outward, double endHeight, long id) {
        Flow f = graph.flow(cell);
        Point start = f.anchor();
        double dx = end.x() - start.x(), dz = end.z() - start.z();
        double length = Math.hypot(dx, dz), control = Math.min(graph.size(cell.level()) * .24, length * .36);
        double cx1 = start.x() + .33 * dx, cz1 = start.z() + .33 * dz;
        double cx2 = end.x() - outward.x() * control, cz2 = end.z() - outward.z() * control;
        int count = 17;
        double[] x = new double[count], z = new double[count], y = new double[count];
        double startHeight = junctionHeight(cell);
        for (int i = 0; i < count; i++) {
            double t = (double) i / (count - 1), u = 1 - t;
            x[i] = u*u*u*start.x() + 3*u*u*t*cx1 + 3*u*t*t*cx2 + t*t*t*end.x();
            z[i] = u*u*u*start.z() + 3*u*u*t*cz1 + 3*u*t*t*cz2 + t*t*t*end.z();
            y[i] = lerp(startHeight, endHeight, t*t*(3-2*t));
        }
        Conditions c = atlas.conditions(start.x(), start.z());
        // Width from shared physical conditions, independent of which half-edge
        // is sampled. Both halves of an edge use the same stable event identity.
        double width = 48 + 24 * unit(mix(id));
        return new Path(id, x, z, y, width);
    }

    private Point tangent(Cell from, Cell to) {
        if (to == null) {
            Flow f = graph.flow(from);
            double dx = f.exit().x() - f.anchor().x(), dz = f.exit().z() - f.anchor().z();
            double length = Math.hypot(dx, dz);
            return new Point(dx / length, dz / length);
        }
        Portal p = graph.boundary(from, to);
        double sign = to.tile().x() > from.tile().x() || to.tile().z() > from.tile().z() ? 1 : -1;
        return new Point(sign * p.tangent().x(), sign * p.tangent().z());
    }

    private long id(Cell cell, long salt) { return mix(atlas.cornerId(cell.tile().x(), cell.tile().z()) ^ salt ^ ((long) cell.level() << 52)); }
    private static List<Cell> neighbors(Cell c) {
        int x = c.tile().x(), z = c.tile().z(), l = c.level();
        return List.of(new Cell(l, new Tile(x-1,z)), new Cell(l, new Tile(x+1,z)), new Cell(l, new Tile(x,z-1)), new Cell(l, new Tile(x,z+1)));
    }
    private static double lerp(double a, double b, double t) { return a + (b-a)*t; }
    private static double clamp(double v, double a, double b) { return Math.max(a, Math.min(b, v)); }
    private static double unit(long h) { return (h >>> 11) * 0x1.0p-53; }
    private static long mix(long h) { h=(h^(h>>>30))*0xbf58476d1ce4e5b9L; h=(h^(h>>>27))*0x94d049bb133111ebL; return h^(h>>>31); }
}
