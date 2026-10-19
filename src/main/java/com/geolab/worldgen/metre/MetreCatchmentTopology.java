package com.geolab.worldgen.metre;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.Arrays;
import java.util.Objects;

/**
 * Immutable exact legacy-bed topology: D4 minimax escape, lowest D8 neighbour
 * ordered by (bed,unsigned coordinate tie), and the legacy stable merge order.
 * This is not a newly calibrated steepest-gradient/physical flat-routing model.
 * Neither the escape potential nor a receiver is a water surface or boundary approval.
 */
public final class MetreCatchmentTopology {
    @FunctionalInterface public interface Field { double at(int x, int z); }
    private static final int[][] D4 = {{-1,0},{1,0},{0,-1},{0,1}};
    private static final int[][] D8 = {{-1,-1},{0,-1},{1,-1},{-1,0},{1,0},{-1,1},{0,1},{1,1}};
    private final StagedMetrePatch.Bounds bounds;
    private final double[] bed, escape;
    private final long[] ties;
    private final int[] receivers, order;

    private MetreCatchmentTopology(StagedMetrePatch.Bounds bounds, double[] bed, double[] escape,
                                   long[] ties, int[] receivers, int[] order) {
        this.bounds = bounds;
        this.bed = bed; this.escape = escape; this.ties = ties;
        this.receivers = receivers; this.order = order;
    }

    public static MetreCatchmentTopology survey(StagedMetrePatch.Bounds bounds, long seed,
                                               Field surface, int maximumCells) {
        Objects.requireNonNull(bounds); Objects.requireNonNull(surface);
        int n = Math.multiplyExact(bounds.width(), bounds.depth());
        if (n > maximumCells) throw new IllegalArgumentException("Catchment topology exceeds complete support budget");
        double[] bed = new double[n], spill = new double[n];
        long[] ties = new long[n]; int[] receiver = new int[n];
        Arrays.fill(spill, Double.POSITIVE_INFINITY); Arrays.fill(receiver, -1);
        var queue = new FloodHeap(n, spill);
        for (int z = 0; z < bounds.depth(); z++) for (int x = 0; x < bounds.width(); x++) {
            int i = z * bounds.width() + x;
            if ((i & 1023) == 0) PlanningCancellation.checkpoint();
            double value = surface.at(bounds.minX() + x, bounds.minZ() + z);
            if (!Double.isFinite(value)) throw new IllegalArgumentException("Nonfinite final catchment bed");
            bed[i] = value; ties[i] = coordinateTie(seed, bounds.minX() + x, bounds.minZ() + z);
            if (x == 0 || z == 0 || x == bounds.width() - 1 || z == bounds.depth() - 1) {
                spill[i] = value; queue.add(i);
            }
        }
        // Minimax escape on the actual D4 bed. The first discovery is optimal:
        // every later predecessor has >= popped potential; max(potential, bed)
        // cannot improve it. The heap preserves the old (level,index) tie order.
        int visits = 0;
        while (!queue.isEmpty()) {
            if ((visits++ & 1023) == 0) PlanningCancellation.checkpoint();
            int i = queue.remove(), x = i % bounds.width(), z = i / bounds.width();
            for (int[] d : D4) {
                int nx = x + d[0], nz = z + d[1];
                if (nx < 0 || nz < 0 || nx >= bounds.width() || nz >= bounds.depth()) continue;
                int j = nz * bounds.width() + nx;
                if (spill[j] != Double.POSITIVE_INFINITY) continue;
                spill[j] = Math.max(spill[i], bed[j]); queue.add(j);
            }
        }
        for (int z = 0; z < bounds.depth(); z++) for (int x = 0; x < bounds.width(); x++) {
            int i = z * bounds.width() + x;
            if ((i & 1023) == 0) PlanningCancellation.checkpoint();
            for (int[] d : D8) {
                int nx = x + d[0], nz = z + d[1];
                if (nx < 0 || nz < 0 || nx >= bounds.width() || nz >= bounds.depth()) continue;
                int j = nz * bounds.width() + nx;
                if (compare(bed, ties, j, i) < 0
                        && (receiver[i] < 0 || compare(bed, ties, j, receiver[i]) < 0)) receiver[i] = j;
            }
        }
        return new MetreCatchmentTopology(bounds, bed, spill, ties, receiver, null);
    }

    public StagedMetrePatch.Bounds bounds() { return bounds; }
    public int cells() { return bed.length; }
    public double bed(int index) { return bed[index]; }
    public double escape(int index) { return escape[index]; }
    public long tie(int index) { return ties[index]; }
    public int receiver(int index) { return receivers[index]; }
    public int orderedCell(int position) { return requireOrder()[position]; }
    public long retainedArrayBytes() { return Math.multiplyExact((long) cells(), order == null ? 28 : 32); }
    public MetreCatchmentTopology compileRoutingOrder() {
        return order == null ? new MetreCatchmentTopology(bounds, bed, escape, ties, receivers, descending(bed, ties)) : this;
    }
    private int[] requireOrder() {
        if (order == null) throw new IllegalStateException("Routing order has not been compiled");
        return order;
    }

    /** Complete upstream partition for all geometrically eligible sinks. */
    public static final class ForcingSupport {
        private final MetreCatchmentTopology topology;
        private final int[] terminal;
        private final boolean[] eligible;
        private final int requiredCells, candidateSinks;
        private ForcingSupport(MetreCatchmentTopology topology, int[] terminal, boolean[] eligible,
                               int requiredCells, int candidateSinks) {
            this.topology = topology; this.terminal = terminal; this.eligible = eligible;
            this.requiredCells = requiredCells; this.candidateSinks = candidateSinks;
        }
        public boolean required(int i) { return eligible[terminal[i]]; }
        public int requiredCells() { return requiredCells; }
        public int candidateSinks() { return candidateSinks; }
        public long retainedArrayBytes() { return 5L * terminal.length; }
    }

    public ForcingSupport forcingSupport(double minimumRelief, int minimumContributors, boolean excludeBoundary) {
        if (!Double.isFinite(minimumRelief) || minimumRelief < 0 || minimumContributors < 1)
            throw new IllegalArgumentException("Invalid necessary catchment conditions");
        int[] ordered = requireOrder(); int n = cells();
        int[] terminal = new int[n], count = new int[n]; boolean[] edge = new boolean[n], eligible = new boolean[n];
        Arrays.fill(count, 1);
        for (int i = 0; i < n; i++) edge[i] = i % bounds.width() == 0 || i % bounds.width() == bounds.width() - 1
                || i / bounds.width() == 0 || i / bounds.width() == bounds.depth() - 1;
        int visits = 0;
        for (int i : ordered) {
            if ((visits++ & 1023) == 0) PlanningCancellation.checkpoint();
            int to = receivers[i];
            if (to >= 0) { count[to] = Math.addExact(count[to], count[i]); edge[to] |= edge[i]; }
        }
        int candidates = 0;
        for (int i = 0; i < n; i++) if (receivers[i] < 0 && !isBoundary(i)
                && !(escape[i] - bed[i] < minimumRelief) && count[i] >= minimumContributors && (!excludeBoundary || !edge[i])) {
            eligible[i] = true; candidates++;
        }
        int required = 0;
        // Receivers strictly descend in (bed,unsigned tie), so reverse order
        // visits each receiver before its upstream members. No horizon cutoff.
        for (int p = n - 1; p >= 0; p--) {
            if ((p & 1023) == 0) PlanningCancellation.checkpoint();
            int i = ordered[p]; terminal[i] = receivers[i] < 0 ? i : terminal[receivers[i]];
            if (eligible[terminal[i]]) required++;
        }
        return new ForcingSupport(this, terminal, eligible, required, candidates);
    }

    private boolean isBoundary(int i) {
        return i % bounds.width() == 0 || i % bounds.width() == bounds.width() - 1
                || i / bounds.width() == 0 || i / bounds.width() == bounds.depth() - 1;
    }

    /** A necessary geometry predicate only; it never certifies water or external support. */
    public boolean hasPotentialSink(double minimumRelief) {
        for (int z = 1; z < bounds.depth() - 1; z++) for (int x = 1; x < bounds.width() - 1; x++) {
            int i = z * bounds.width() + x;
            if (receivers[i] < 0 && !(escape[i] - bed[i] < minimumRelief)) return true;
        }
        PlanningCancellation.checkpoint(); return false;
    }

    public static final class Accumulation {
        private final double[] precipitation, runoff;
        private final int[] contributors;
        private final boolean[] edge;
        private Accumulation(double[] precipitation, double[] runoff, int[] contributors, boolean[] edge) {
            this.precipitation = precipitation; this.runoff = runoff;
            this.contributors = contributors; this.edge = edge;
        }
        public double precipitation(int i) { return precipitation[i]; }
        public double runoff(int i) { return runoff[i]; }
        public int contributors(int i) { return contributors[i]; }
        public boolean touchesBoundary(int i) { return edge[i]; }
    }

    /** One stable merge order for both water arrays; no FP reassociation. */
    public Accumulation accumulate(Field precipitation, Field runoff) {
        return accumulate(precipitation, runoff, null);
    }

    public Accumulation accumulate(Field precipitation, Field runoff, ForcingSupport support) {
        Objects.requireNonNull(precipitation); Objects.requireNonNull(runoff);
        requireOrder();
        if (support != null && support.topology != this) throw new IllegalArgumentException("Forcing support belongs to a different final bed");
        int n = cells(); double[] p = new double[n], q = new double[n];
        int[] contributors = new int[n]; boolean[] edge = new boolean[n];
        for (int i = 0; i < n; i++) {
            if ((i & 1023) == 0) PlanningCancellation.checkpoint();
            int x = i % bounds.width(), z = i / bounds.width();
            if (support == null || support.required(i)) {
                p[i] = precipitation.at(bounds.minX() + x, bounds.minZ() + z);
                q[i] = runoff.at(bounds.minX() + x, bounds.minZ() + z);
            }
            if (!Double.isFinite(p[i]) || !Double.isFinite(q[i]) || p[i] < 0 || q[i] < 0)
                throw new IllegalArgumentException("Invalid catchment forcing");
            contributors[i] = 1;
            edge[i] = x == 0 || z == 0 || x == bounds.width() - 1 || z == bounds.depth() - 1;
        }
        int visits = 0;
        for (int i : order) {
            if ((visits++ & 1023) == 0) PlanningCancellation.checkpoint();
            int to = receivers[i];
            if (to < 0) continue;
            q[to] += q[i]; p[to] += p[i];
            contributors[to] = Math.addExact(contributors[to], contributors[i]);
            edge[to] |= edge[i];
        }
        return new Accumulation(p, q, contributors, edge);
    }

    private static int compare(double[] bed, long[] ties, int a, int b) {
        int c = Double.compare(bed[a], bed[b]);
        return c != 0 ? c : Long.compareUnsigned(ties[a], ties[b]);
    }

    /** Stable primitive merge sort matches the legacy stable Integer[] sort even on collisions. */
    private static int[] descending(double[] bed, long[] ties) {
        int n = bed.length; int[] order = new int[n], scratch = new int[n];
        for (int i = 0; i < n; i++) order[i] = i;
        for (long width = 1; width < n; width *= 2) {
            PlanningCancellation.checkpoint();
            for (long start = 0; start < n; start += 2 * width) {
                int left = (int) start, middle = (int) Math.min(start + width, n), right = (int) Math.min(start + 2 * width, n);
                int a = left, b = middle;
                for (int i = left; i < right; i++) {
                    if ((i & 4095) == 0) PlanningCancellation.checkpoint();
                    scratch[i] = a < middle && (b >= right || compare(bed, ties, order[a], order[b]) >= 0)
                            ? order[a++] : order[b++];
                }
            }
            int[] swap = order; order = scratch; scratch = swap;
        }
        return order;
    }

    private static long coordinateTie(long seed, int x, int z) {
        long h = seed ^ ((long) x * 0x9E3779B97F4A7C15L) ^ ((long) z * 0xC2B2AE3D27D4EB4FL);
        h ^= h >>> 33; h *= 0xff51afd7ed558ccdL;
        h ^= h >>> 33; h *= 0xc4ceb9fe1a85ec53L;
        return h ^ (h >>> 33);
    }

    private static final class FloodHeap {
        private final int[] values;
        private final double[] levels;
        private int size;
        FloodHeap(int capacity, double[] levels) { values = new int[capacity]; this.levels = levels; }
        boolean isEmpty() { return size == 0; }
        private boolean before(int a, int b) {
            int c = Double.compare(levels[a], levels[b]);
            return c < 0 || c == 0 && a < b;
        }
        void add(int value) {
            if (size == values.length) throw new IllegalStateException("Catchment flood admission exceeded");
            int i = size++;
            while (i > 0) {
                int p = (i - 1) >>> 1;
                if (!before(value, values[p])) break;
                values[i] = values[p]; i = p;
            }
            values[i] = value;
        }
        int remove() {
            int result = values[0], tail = values[--size], i = 0;
            while (i * 2 + 1 < size) {
                int child = i * 2 + 1;
                if (child + 1 < size && before(values[child + 1], values[child])) child++;
                if (!before(values[child], tail)) break;
                values[i] = values[child]; i = child;
            }
            if (size > 0) values[i] = tail;
            return result;
        }
    }
}
