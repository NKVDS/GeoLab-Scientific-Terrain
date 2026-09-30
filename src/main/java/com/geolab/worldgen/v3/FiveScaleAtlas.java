package com.geolab.worldgen.v3;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Immutable L0 routing atlas and continuous environmental inputs for five-scale
 * refinement. The 768-block landform scale is preserved in the production grid.
 *
 * <p>Priority-flood potentials route the graph, not terrain construction: a
 * depression's raw surface remains unmodified. Refinement must realize actual
 * valleys/retained depressions and verify their outlets before block placement.
 * Material/climate fields are declared idealized proxies, not measured geology.
 */
public final class FiveScaleAtlas {
    public static final int WORLD_LIMIT = 29_999_984;
    public static final int WORLD_CELL = 98_304;
    public static final int RANGE_CELL = 24_576;
    public static final int MASSIF_CELL = 6_144;
    public static final int LANDFORM_CELL = 768;
    public static final int MAX_NODES = 500_000;

    public record Tile(int x, int z) {}
    public record Point(double x, double z) {}
    public enum BoundaryKind { DRAINAGE, DIVIDE }
    public record ScaleCell(CausalGraph.Scale scale, Tile key, int size, long id) {}
    public record Node(Tile tile, double rawElevation, double routingPotential,
                       Tile downstream, Tile terminal, int rank, long contributingCells) {}
    /** Geometry and identity are independent of which side queried the shared edge. */
    public record Boundary(long id, Tile lowKey, Tile highKey, BoundaryKind kind,
                           Point crossing, Point tangent, Tile upstream, Tile downstream) {}
    public record Conditions(double uplift, double rockResistance, double jointDensity,
                             double jointStrike, double ancientIce, double sedimentSupply,
                             double modernSnow, double structuralAxis) {}
    public record Context(List<ScaleCell> hierarchy, Conditions conditions, Node drainage) {
        public Context { hierarchy = List.copyOf(hierarchy); }
    }

    public record Grid(int minTileX, int minTileZ, int width, int height, int tileSize) {
        public Grid {
            if (width < 3 || height < 3 || (long) width * height > MAX_NODES
                    || tileSize < 128 || tileSize % 128 != 0)
                throw new IllegalArgumentException("Invalid coarse atlas dimensions");
            long endX = (long) minTileX + width, endZ = (long) minTileZ + height;
            if (endX > Integer.MAX_VALUE || endZ > Integer.MAX_VALUE
                    || (long) minTileX * tileSize < Integer.MIN_VALUE
                    || (long) minTileZ * tileSize < Integer.MIN_VALUE
                    || endX * tileSize > Integer.MAX_VALUE || endZ * tileSize > Integer.MAX_VALUE)
                throw new IllegalArgumentException("Atlas coordinate overflow");
        }
        public static Grid world() {
            int minimum = Math.floorDiv(-WORLD_LIMIT, WORLD_CELL);
            int count = Math.floorDiv(WORLD_LIMIT, WORLD_CELL) - minimum + 1;
            return new Grid(minimum, minimum, count, count, WORLD_CELL);
        }
        public int size() { return width * height; }
        public boolean contains(Tile tile) {
            return (long) tile.x - minTileX >= 0 && (long) tile.x - minTileX < width
                    && (long) tile.z - minTileZ >= 0 && (long) tile.z - minTileZ < height;
        }
        public int index(Tile tile) {
            if (!contains(tile)) throw new IllegalArgumentException("Tile outside atlas: " + tile);
            return (tile.z - minTileZ) * width + tile.x - minTileX;
        }
        public Tile tile(int index) {
            if (index < 0 || index >= size()) throw new IllegalArgumentException("Invalid atlas index");
            return new Tile(minTileX + index % width, minTileZ + index / width);
        }
        public boolean boundary(int index) {
            tile(index);
            int x = index % width, z = index / width;
            return x == 0 || z == 0 || x == width - 1 || z == height - 1;
        }
    }

    private record QueueNode(int index, double potential) {}
    private final long seed;
    private final Grid grid;
    private final double[] raw, potential;
    private final int[] parent, terminal, rank, order;
    private final long[] area;
    private final int peakQueue;
    private final long signature;

    public FiveScaleAtlas(long seed, Grid grid) { this(seed, grid, sampleBed(seed, grid)); }

    /** Explicit dry-bed constructor also supports independent reference fixtures. */
    public FiveScaleAtlas(long seed, Grid grid, double[] dryBed) {
        if (dryBed.length != grid.size()) throw new IllegalArgumentException("Wrong coarse bed length");
        this.seed = seed;
        this.grid = grid;
        raw = dryBed.clone();
        for (double y : raw) if (!Double.isFinite(y)) throw new IllegalArgumentException("Non-finite atlas bed");
        potential = new double[grid.size()];
        parent = new int[grid.size()];
        terminal = new int[grid.size()];
        rank = new int[grid.size()];
        order = new int[grid.size()];
        area = new long[grid.size()];
        Arrays.fill(parent, -1);
        Arrays.fill(area, 1);
        boolean[] discovered = new boolean[grid.size()];
        PriorityQueue<QueueNode> queue = new PriorityQueue<>(Comparator.comparingDouble(QueueNode::potential)
                .thenComparingInt(QueueNode::index));
        for (int i = 0; i < grid.size(); i++) if (grid.boundary(i)) {
            discovered[i] = true;
            potential[i] = raw[i];
            terminal[i] = i;
            queue.add(new QueueNode(i, potential[i]));
        }
        int seen = 0, peak = queue.size();
        while (!queue.isEmpty()) {
            QueueNode node = queue.remove();
            int i = node.index;
            rank[i] = seen;
            order[seen++] = i;
            int x = i % grid.width, z = i / grid.width;
            if (z > 0) discover(i, i - grid.width, discovered, queue);
            if (x > 0) discover(i, i - 1, discovered, queue);
            if (x + 1 < grid.width) discover(i, i + 1, discovered, queue);
            if (z + 1 < grid.height) discover(i, i + grid.width, discovered, queue);
            peak = Math.max(peak, queue.size());
        }
        if (seen != grid.size()) throw new IllegalStateException("Incomplete global routing graph");
        for (int n = seen - 1; n >= 0; n--) {
            int i = order[n];
            if (parent[i] >= 0) area[parent[i]] += area[i];
        }
        peakQueue = peak;
        long digest = mix(seed ^ grid.tileSize ^ ((long) grid.width << 32) ^ grid.height);
        digest = mix(digest ^ key(grid.minTileX, grid.minTileZ));
        for (int i = 0; i < grid.size(); i++) {
            digest = mix(digest ^ Double.doubleToLongBits(raw[i]));
            digest = mix(digest ^ Double.doubleToLongBits(potential[i]) ^ parent[i]);
            digest = mix(digest ^ ((long) rank[i] << 32) ^ terminal[i] ^ area[i]);
        }
        signature = digest;
    }

    private void discover(int from, int next, boolean[] discovered, PriorityQueue<QueueNode> queue) {
        if (discovered[next]) return;
        discovered[next] = true;
        parent[next] = from;
        terminal[next] = terminal[from];
        potential[next] = Math.max(raw[next], potential[from]);
        queue.add(new QueueNode(next, potential[next]));
    }

    public Grid grid() { return grid; }
    public int nodeCount() { return grid.size(); }
    public int peakQueue() { return peakQueue; }
    public long signature() { return signature; }
    /** Persisted primitive arrays only; constructor queue/temporary memory is additional. */
    public long persistentArrayBytes() { return (long) grid.size() * (2 * Double.BYTES + 4 * Integer.BYTES + Long.BYTES); }
    public double[] copyRawBed() { return raw.clone(); }

    public Node node(Tile tile) {
        int i = grid.index(tile);
        return new Node(tile, raw[i], potential[i], parent[i] < 0 ? null : grid.tile(parent[i]),
                grid.tile(terminal[i]), rank[i], area[i]);
    }

    /** L4 is a local sample support, not an independent randomized world region. */
    public Context context(int blockX, int blockZ) {
        int worldSize = grid.tileSize;
        Tile worldTile = new Tile(Math.floorDiv(blockX, worldSize), Math.floorDiv(blockZ, worldSize));
        grid.index(worldTile);
        return new Context(List.of(cell(CausalGraph.Scale.WORLD, blockX, blockZ, worldSize),
                cell(CausalGraph.Scale.RANGE, blockX, blockZ, worldSize / 4),
                cell(CausalGraph.Scale.MASSIF, blockX, blockZ, worldSize / 16),
                cell(CausalGraph.Scale.LANDFORM, blockX, blockZ, worldSize / 128),
                cell(CausalGraph.Scale.LOCAL, blockX, blockZ, 1)), conditions(blockX, blockZ), node(worldTile));
    }

    public Conditions conditions(double x, double z) {
        if (!Double.isFinite(x) || !Double.isFinite(z) || Math.abs(x) > Integer.MAX_VALUE || Math.abs(z) > Integer.MAX_VALUE)
            throw new IllegalArgumentException("Invalid sample coordinate");
        double scale = grid.tileSize;
        double uplift = noise(seed, x / (scale * 2), z / (scale * 2), 11);
        double moisture = noise(seed, x / (scale * .7), z / (scale * .7), 17);
        double resistance = .25 + .75 * noise(seed, x / (scale * .3), z / (scale * .3), 29);
        double joints = .08 + .84 * noise(seed, x / (scale / 8), z / (scale / 8), 31);
        double axis = axis(seed, x / scale, z / scale, 41);
        double jointStrike = axis(seed, x / (scale / 4), z / (scale / 4), 43);
        double ancientIce = clamp(.10 + .63 * moisture + .27 * uplift, 0, 1);
        double sediment = clamp(.55 * joints + .30 * (1 - resistance), 0, 1);
        double snow = clamp(.10 + .55 * moisture + .25 * noise(seed, x / (scale / 16), z / (scale / 16), 47), 0, 1);
        return new Conditions(uplift, resistance, joints, jointStrike, ancientIce, sediment, snow, axis);
    }

    /** Same edge, same point/tangent/ID from either query order; terrain is not modified. */
    public Boundary boundary(Tile a, Tile b) {
        int ai = grid.index(a), bi = grid.index(b);
        if (Math.abs((long) a.x - b.x) + Math.abs((long) a.z - b.z) != 1)
            throw new IllegalArgumentException("Boundary tiles must share one edge");
        Tile low = compare(a, b) <= 0 ? a : b;
        Tile high = low.equals(a) ? b : a;
        boolean vertical = low.x != high.x;
        long id = mix(seed ^ key(low.x, low.z) ^ Long.rotateLeft(key(high.x, high.z), 17) ^ 0x45444745L);
        double offset = .2 + .6 * unit(id);
        Point crossing = vertical
                ? new Point((double) high.x * grid.tileSize, (low.z + offset) * grid.tileSize)
                : new Point((low.x + offset) * grid.tileSize, (double) high.z * grid.tileSize);
        double bend = .4 * (unit(mix(id)) - .5);
        Point tangent = vertical ? new Point(Math.cos(bend), Math.sin(bend)) : new Point(Math.sin(bend), Math.cos(bend));
        Tile upstream = parent[ai] == bi ? a : parent[bi] == ai ? b : null;
        Tile downstream = upstream == null ? null : upstream.equals(a) ? b : a;
        return new Boundary(id, low, high, upstream == null ? BoundaryKind.DIVIDE : BoundaryKind.DRAINAGE,
                crossing, tangent, upstream, downstream);
    }

    /** Canonical corner identity for all four incident cells. */
    public long cornerId(int gridX, int gridZ) { return mix(seed ^ key(gridX, gridZ) ^ 0x434f524e4552L); }

    private ScaleCell cell(CausalGraph.Scale scale, int x, int z, int size) {
        Tile tile = new Tile(Math.floorDiv(x, size), Math.floorDiv(z, size));
        // Explicit stable salts, not enum ordinal or registry insertion position.
        long salt = switch (scale) {
            case WORLD -> 0x574f524c44L;
            case RANGE -> 0x52414e4745L;
            case MASSIF -> 0x4d4153534946L;
            case LANDFORM -> 0x4c414e44L;
            case LOCAL -> 0x4c4f43414cL;
        };
        return new ScaleCell(scale, tile, size, mix(seed ^ key(tile.x, tile.z) ^ salt));
    }

    private static double[] sampleBed(long seed, Grid grid) {
        double[] bed = new double[grid.size()];
        for (int i = 0; i < bed.length; i++) {
            Tile t = grid.tile(i);
            double x = t.x + .5, z = t.z + .5;
            // Idealized coarse relative relief; not the final Minecraft column.
            bed[i] = 36 + 38 * noise(seed, x / 4, z / 4, 101) + 38 * noise(seed, x, z, 103);
        }
        return bed;
    }

    private static double noise(long seed, double x, double z, long salt) {
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
        double tx = smooth(x - ix), tz = smooth(z - iz);
        return lerp(lerp(unit(mix(seed ^ key(ix, iz) ^ salt)), unit(mix(seed ^ key(ix + 1, iz) ^ salt)), tx),
                lerp(unit(mix(seed ^ key(ix, iz + 1) ^ salt)), unit(mix(seed ^ key(ix + 1, iz + 1) ^ salt)), tx), tz);
    }

    private static double axis(long seed, double x, double z, long salt) {
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
        double tx = smooth(x - ix), tz = smooth(z - iz);
        double cx = 0, cz = 0;
        for (int dz = 0; dz <= 1; dz++) for (int dx = 0; dx <= 1; dx++) {
            double angle = Math.PI * unit(mix(seed ^ key(ix + dx, iz + dz) ^ salt));
            double w = (dx == 0 ? 1 - tx : tx) * (dz == 0 ? 1 - tz : tz);
            cx += w * Math.cos(2 * angle);
            cz += w * Math.sin(2 * angle);
        }
        // An axial field can have genuine defects (near-cancelled directors).
        // Report a deterministic local director there; no global C1 claim.
        return .5 * Math.atan2(cz, cx);
    }

    private static int compare(Tile a, Tile b) { int x = Integer.compare(a.x, b.x); return x != 0 ? x : Integer.compare(a.z, b.z); }
    private static long key(int x, int z) { return ((long) x << 32) ^ (z & 0xffffffffL); }
    private static double unit(long value) { return (value >>> 11) * 0x1.0p-53; }
    private static double smooth(double t) { return t * t * (3 - 2 * t); }
    private static double lerp(double a, double b, double t) { return a + (b - a) * t; }
    private static double clamp(double v, double a, double b) { return Math.max(a, Math.min(b, v)); }
    private static long mix(long value) {
        value = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
        value = (value ^ (value >>> 27)) * 0x94d049bb133111ebL;
        return value ^ (value >>> 31);
    }
}
