package com.geolab.worldgen.v6.prebatch;

import java.util.concurrent.atomic.AtomicReferenceArray;
import static com.geolab.worldgen.v6.core.V6DeterministicHash.*;
import static com.geolab.worldgen.v6.prebatch.FrozenPreBatchTile.CELL_STEP_M;

/** The same D8 receiver rule as PG, evaluated on the unbounded world lattice.
 * All traversals have spatial bounds. A truncated trace never certifies a basin. */
public final class ValleyNetwork {
    private static final int STEP = CELL_STEP_M;
    private static final int UPSTREAM_STEPS = 6;
    private static final double PROFILE_LENGTH_M = 1380;
    private final RegionalLandscape frame;
    private final AtomicReferenceArray<Height> heights = new AtomicReferenceArray<>(4096);
    private final AtomicReferenceArray<Node> nodes = new AtomicReferenceArray<>(4096);
    private final AtomicReferenceArray<Reach> reaches = new AtomicReferenceArray<>(1024);

    private record Height(int x, int z, double elevationM) {}
    public record Node(int x, int z, int nextX, int nextZ, double elevationM, double grade) {
        public boolean sink() { return nextX == x && nextZ == z; }
        public int worldX() { return x * STEP + STEP / 2; }
        public int worldZ() { return z * STEP + STEP / 2; }
        public long id() { return (long) x << 32 | (z & 0xffffffffL); }
        public double lengthM() { return STEP * Math.hypot(nextX - x, nextZ - z); }
    }
    public record Reach(Node node, int localAreaCells, int inletCount, int mainInletCells,
                        int tributaryCells, double progress, double junctionContrast) {}
    public record Profile(double progress, double grade, double incision, double junction, double strength,
                          double floorReferenceM, double control) {}
    public record Trace(Node end, double lengthM, int steps, boolean reachedSink) {}

    ValleyNetwork(RegionalLandscape frame) { this.frame = frame; }

    private double elevation(int x, int z) {
        int i = (x & 63) + (z & 63) * 64;
        Height h = heights.get(i);
        if (h == null || h.x != x || h.z != z) {
            h = new Height(x, z, frame.potential(x * STEP + STEP / 2, z * STEP + STEP / 2));
            heights.set(i, h);
        }
        return h.elevationM;
    }

    public Node node(int x, int z) {
        int i = (x & 63) + (z & 63) * 64;
        Node cached = nodes.get(i);
        if (cached != null && cached.x == x && cached.z == z) return cached;
        double h = elevation(x, z), best = 0;
        int nx = x, nz = z;
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            if (dx == 0 && dz == 0) continue;
            double drop = h - elevation(x + dx, z + dz);
            double slope = drop / (dx != 0 && dz != 0 ? 1.41421356237 : 1.0);
            if (drop > 1e-6 && slope > best) {
                nx = x + dx;
                nz = z + dz;
                best = slope;
            }
        }
        Node n = new Node(x, z, nx, nz, h, best / STEP);
        nodes.set(i, n);
        return n;
    }

    public Trace trace(Node start, int limit) {
        if (limit < 1 || limit > 512) throw new IllegalArgumentException("Trace length outside 1..512");
        double metres = 0;
        int steps = 0;
        Node n = start;
        while (!n.sink() && steps < limit) {
            metres += n.lengthM();
            n = node(n.nextX, n.nextZ);
            steps++;
        }
        return new Trace(n, metres, steps, n.sink());
    }

    private int contributing(int x, int z, int remaining) {
        if (remaining == 0) return 1;
        int count = 1;
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            if (dx == 0 && dz == 0) continue;
            Node other = node(x + dx, z + dz);
            if (other.nextX == x && other.nextZ == z) count += contributing(other.x, other.z, remaining - 1);
        }
        return count;
    }

    public Reach reach(int x, int z) {
        int slot = (x & 31) + (z & 31) * 32;
        Reach r = reaches.get(slot);
        if (r != null && r.node.x == x && r.node.z == z) return r;
        Node n = node(x, z);
        int cells = 1, inlets = 0, main = 0, tributary = 0;
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            if (dx == 0 && dz == 0) continue;
            Node other = node(x + dx, z + dz);
            if (other.nextX != x || other.nextZ != z) continue;
            int area = contributing(other.x, other.z, UPSTREAM_STEPS - 1);
            cells += area;
            if (area >= 2) inlets++;
            tributary = Math.max(tributary, Math.min(main, area));
            main = Math.max(main, area);
        }
        double contrast = inlets < 2 ? 0 : 1 - Math.sqrt((double) tributary / main);
        Trace t = trace(n, 18);
        double remaining = t.reachedSink ? t.lengthM : PROFILE_LENGTH_M;
        // Distance to the receiving depression and falling regional head are both monotone along D8.
        double progress = 0.97 - 0.90 * Math.min(1, remaining / PROFILE_LENGTH_M);
        r = new Reach(n, cells, inlets, main, tributary, progress, contrast);
        reaches.set(slot, r);
        return r;
    }

    // C2 shoulders, constant middle grade. A single full-span smoothstep crowds
    // most of the relief into the middle third of a receiving cell.
    private static double blend(double t) {
        if (t > 0.5) return 1 - blend(1 - t);
        if (t >= 0.20) return (t - 0.10) / 0.80;
        double u = t * 5;
        return 0.25 * u * u * u * (1 - 0.5 * u);
    }

    /** Smooth interpolation of network fields across shared world cell centres. */
    public Profile profile(int x, int z) {
        int gx = Math.floorDiv(x - STEP / 2, STEP), gz = Math.floorDiv(z - STEP / 2, STEP);
        double fx = blend((x - gx * STEP - STEP / 2) / (double) STEP);
        double fz = blend((z - gz * STEP - STEP / 2) / (double) STEP);
        double progress = 0, grade = 0, strength = 0, junction = 0, incision = 0;
        double floor = 0, control = 0;
        for (int j = 0; j < 2; j++) for (int i = 0; i < 2; i++) {
            Reach r = reach(gx + i, gz + j);
            double w = (i == 0 ? 1 - fx : fx) * (j == 0 ? 1 - fz : fz);
            double trunk = smoothRamp(2, 18, r.localAreaCells);
            double influence = w * smoothRamp(1, 7, r.localAreaCells);
            control += influence;
            floor += influence * (r.node.elevationM - 100 * r.progress);
            strength += w * trunk;
            progress += w * r.progress;
            grade += w * r.node.grade;
            junction += w * r.junctionContrast;
            incision += w * trunk * (frame.plateau() ? 62 : frame.faultBlocks() ? 97 : 148);
        }
        return new Profile(progress, grade, incision, junction, strength,
                control > 0 ? floor / control : 0, control);
    }
}
