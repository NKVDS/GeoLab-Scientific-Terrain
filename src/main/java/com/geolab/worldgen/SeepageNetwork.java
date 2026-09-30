package com.geolab.worldgen;

import java.util.*;
import static com.geolab.worldgen.AlpineRegionPlanner.*;

/**
 * Terrain-guided, voxel-scale water connections. A logical lake link is NOT a
 * tunnel axis: several independent cost-guided paths are drafted, joined and
 * checked before any density subtraction. One voxel is a teaching-scale lower
 * limit, not a claim that real rock pores are a metre wide.
 */
public final class SeepageNetwork {
    public static final int GRID = 6;
    public static final int MAX_EXPANSIONS = 4096;
    public static final int MAX_VOXELS = 24000;
    public enum Style { FRACTURED_SEEPAGE, TALUS_INTERSTICES, COLLAPSED_COLLECTOR, BLOCKED_REROUTED }
    public enum Fill { WATER, AIR }
    public record Host(double surface, double water, boolean debris) {
        public boolean wet() { return Double.isFinite(water) && water > surface; }
    }
    @FunctionalInterface public interface Sampler { Host sample(int x, int z); }
    public record Voxel(int x, int y, int z) {}
    public record ColumnKey(int x, int z) {}
    /** Inclusive voxel interval; distinct intervals in one column stay distinct. */
    public record Span(int minY, int maxY, Fill fill) {}
    public record Branch(List<Voxel> voxels, boolean crossConnection) {
        public Branch { voxels = List.copyOf(voxels); }
        public Branch(List<Voxel> voxels) { this(voxels, false); }
    }
    public record Link(int eventId, Style style, List<Branch> branches, int chambers) {
        public Link { branches = List.copyOf(branches); }
    }
    /** Existing depression connected by two narrow mouths, not an excavated channel. */
    public record Exposure(int eventId, Voxel feed, Voxel spring, Voxel sink, Voxel returnPoint, List<Voxel> surfaceWater, List<Voxel> mouths) {
        public Exposure { surfaceWater = List.copyOf(surfaceWater); mouths = List.copyOf(mouths); }
    }
    public record Result(List<Link> links, Map<ColumnKey, List<Span>> columns, List<Exposure> exposures, int expansions, int retries, int voxels) {
        public Result { links = List.copyOf(links); columns = Map.copyOf(columns); exposures = List.copyOf(exposures); }
        public List<Span> at(int x, int z) { return columns.getOrDefault(new ColumnKey(x, z), List.of()); }
    }
    private record SearchNode(int index, double cost, double estimate) {}
    private record GridPoint(int x, int z) {}

    private SeepageNetwork() {}

    public static Result compile(Plan plan, Sampler source) {
        Map<ColumnKey, Host> hosts = new HashMap<>();
        Sampler cached = (x, z) -> hosts.computeIfAbsent(new ColumnKey(x, z), ignored -> source.sample(x, z));
        LinkedHashMap<Voxel, Fill> carved = new LinkedHashMap<>();
        List<Link> links = new ArrayList<>();
        List<Exposure> exposures = new ArrayList<>();
        int[] counters = new int[2];
        long seed = mix(Double.doubleToLongBits(plan.heading()) ^ plan.key().x() * 73428767L ^ plan.key().z() * 91227153L);
        for (Event logical : plan.events()) {
            if (logical.kind() != Kind.SEEPAGE_LINK && logical.kind() != Kind.DEBRIS_SEEPAGE_LINK) continue;
            Event a = plan.events().get(logical.causes().get(0));
            Event b = plan.events().get(logical.causes().get(1));
            boolean hasDebris = logical.causes().size() >= 3;
            Style style = !hasDebris ? Style.FRACTURED_SEEPAGE
                : plan.latents().sediment() > 0.62 ? Style.BLOCKED_REROUTED
                : plan.extreme() ? Style.COLLAPSED_COLLECTOR : Style.TALUS_INTERSTICES;
            List<Branch> branches = new ArrayList<>();
            Map<ColumnKey, Integer> reused = new HashMap<>();
            for (int branch = 0; branch < 4; branch++) {
                Voxel inlet = port(a, b, branch, cached), outlet = port(b, a, 3 - branch, cached);
                long branchSeed = mix(seed ^ logical.id() * 97L ^ branch * 4099L);
                List<GridPoint> draft = search(inlet, outlet, cached, reused, branchSeed, style, 36, counters);
                if (draft.isEmpty()) {
                    counters[1]++;
                    draft = search(inlet, outlet, cached, reused, branchSeed + 1, style, 18, counters);
                }
                if (draft.isEmpty()) throw new IllegalStateException("No bounded seepage draft for " + plan.key());
                List<Voxel> path = refine(draft, inlet, outlet, a.start().y(), b.start().y(), cached, branchSeed);
                requireFaceConnected(path);
                branches.add(new Branch(path));
                for (Voxel voxel : path) {
                    carved.put(voxel, Fill.WATER);
                    reused.merge(new ColumnKey(Math.floorDiv(voxel.x(), GRID), Math.floorDiv(voxel.z(), GRID)), 1, Integer::sum);
                }
            }
            if (style != Style.BLOCKED_REROUTED) {
                for (int i = 1; i < 4; i++) {
                    List<Voxel> from = branches.get(i).voxels(), to = branches.get(i - 1).voxels();
                    Voxel anchor = from.get(from.size() / 2), closest = null;
                    int distance = 19;
                    for (int j = to.size() / 5; j < to.size() * 4 / 5; j++) {
                        Voxel v = to.get(j);
                        int d = Math.abs(anchor.x() - v.x()) + Math.abs(anchor.y() - v.y()) + Math.abs(anchor.z() - v.z());
                        if (d > 1 && d < distance) { distance = d; closest = v; }
                    }
                    if (closest != null) {
                        List<Voxel> connection = new ArrayList<>(); connection.add(anchor);
                        stitch(connection, closest, cached);
                        requireFaceConnected(connection);
                        branches.add(new Branch(connection, true));
                        for (Voxel voxel : connection) carved.put(voxel, Fill.WATER);
                    }
                }
            }
            int chambers = style == Style.COLLAPSED_COLLECTOR ? collapse(branches, carved, cached, seed ^ logical.id()) : 0;
            // An unsupported collapse label must not survive geometric validation.
            if (style == Style.COLLAPSED_COLLECTOR && chambers == 0) style = Style.TALUS_INTERSTICES;
            links.add(new Link(logical.id(), style, branches, chambers));
            proposeExposure(logical.id(), branches, cached, a.start().y(), b.start().y()).ifPresent(exposure -> {
                exposures.add(exposure);
                for (Voxel v : exposure.surfaceWater()) carved.put(v, Fill.WATER);
                for (Voxel v : exposure.mouths()) carved.put(v, Fill.WATER);
            });
            if (carved.size() > MAX_VOXELS) throw new IllegalStateException("Seepage voxel budget exceeded");
        }
        Map<ColumnKey, TreeMap<Integer, Fill>> byColumn = new HashMap<>();
        for (var entry : carved.entrySet()) {
            Voxel v = entry.getKey();
            byColumn.computeIfAbsent(new ColumnKey(v.x(), v.z()), ignored -> new TreeMap<>()).put(v.y(), entry.getValue());
        }
        Map<ColumnKey, List<Span>> spans = new HashMap<>();
        for (var entry : byColumn.entrySet()) {
            List<Span> intervals = new ArrayList<>();
            int start = Integer.MIN_VALUE, end = Integer.MIN_VALUE;
            Fill fill = null;
            for (var cell : entry.getValue().entrySet()) {
                if (cell.getKey() == end + 1 && cell.getValue() == fill) { end++; continue; }
                if (fill != null) intervals.add(new Span(start, end, fill));
                start = end = cell.getKey(); fill = cell.getValue();
            }
            if (fill != null) intervals.add(new Span(start, end, fill));
            spans.put(entry.getKey(), List.copyOf(intervals));
        }
        return new Result(links, spans, exposures, counters[0], counters[1], carved.size());
    }

    public static Optional<Exposure> proposeExposure(int eventId, List<Branch> branches, Sampler host, double upperHead, double lowerHead) {
        int tried = 0;
        Set<ColumnKey> considered = new HashSet<>();
        for (Branch branch : branches) {
            if (branch.crossConnection()) continue;
            List<Voxel> path = branch.voxels();
            for (int i = path.size() / 5; i < path.size() * 4 / 5; i++) {
                Voxel feed = path.get(i);
                if (!considered.add(new ColumnKey(feed.x(), feed.z()))) continue;
                Host h = host.sample(feed.x(), feed.z());
                int waterY = (int)Math.floor(h.surface()) + 1;
                // A lower receiving lake and sufficient upstream head are required.
                if (!h.debris() || h.wet() || feed.y() > waterY - 3 || waterY + 1 >= upperHead || waterY + 1 <= lowerHead) continue;
                if (++tried > 24) return Optional.empty();
                List<Voxel> pool = naturalDepression(feed.x(), feed.z(), waterY, host);
                if (pool.isEmpty()) continue;
                Set<ColumnKey> footprint = new HashSet<>();
                for (Voxel p : pool) footprint.add(new ColumnKey(p.x(), p.z()));
                for (int j = i + 1; j < Math.min(path.size(), i + 80); j++) {
                    Voxel drain = path.get(j);
                    if (drain.y() > waterY - 3 || Math.abs(drain.x() - feed.x()) + Math.abs(drain.z() - feed.z()) < 2
                        || !footprint.contains(new ColumnKey(drain.x(), drain.z()))) continue;
                    List<Voxel> mouths = new ArrayList<>();
                    for (int y = feed.y(); y <= waterY; y++) mouths.add(new Voxel(feed.x(), y, feed.z()));
                    for (int y = drain.y(); y <= waterY; y++) mouths.add(new Voxel(drain.x(), y, drain.z()));
                    return Optional.of(new Exposure(eventId, feed, new Voxel(feed.x(), waterY, feed.z()),
                        new Voxel(drain.x(), waterY, drain.z()), drain, pool, mouths));
                }
            }
        }
        return Optional.empty();
    }

    private static List<Voxel> naturalDepression(int x, int z, int waterY, Sampler host) {
        ArrayDeque<ColumnKey> queue = new ArrayDeque<>();
        Set<ColumnKey> seen = new HashSet<>();
        List<Voxel> water = new ArrayList<>();
        ColumnKey start = new ColumnKey(x, z); queue.add(start); seen.add(start);
        while (!queue.isEmpty()) {
            ColumnKey p = queue.removeFirst();
            Host h = host.sample(p.x(), p.z());
            if (h.surface() >= waterY) continue; // an existing bank
            // Reject open slopes, deep shafts and unbounded flats; never build banks.
            if (Math.abs(p.x() - x) > 5 || Math.abs(p.z() - z) > 5 || h.wet() || waterY - h.surface() > 2.8) return List.of();
            for (int y = (int)Math.floor(h.surface()) + 1; y <= waterY; y++) water.add(new Voxel(p.x(), y, p.z()));
            if (water.size() > 40) return List.of();
            for (int[] d : new int[][]{{1,0},{-1,0},{0,1},{0,-1}}) {
                ColumnKey n = new ColumnKey(p.x() + d[0], p.z() + d[1]);
                if (seen.add(n)) queue.addLast(n);
            }
        }
        return water.size() >= 3 ? water : List.of();
    }

    private static Voxel port(Event lake, Event other, int branch, Sampler host) {
        double heading = Math.atan2(other.start().z() - lake.start().z(), other.start().x() - lake.start().x());
        double angle = heading + (branch - 1.5) * 0.32;
        double radius = lake.width() * (0.48 + 0.045 * branch);
        for (int attempt = 0; attempt < 4; attempt++, radius *= 0.7) {
            int x = (int)Math.round(lake.start().x() + Math.cos(angle) * radius);
            int z = (int)Math.round(lake.start().z() + Math.sin(angle) * radius);
            Host h = host.sample(x, z);
            int y = (int)Math.floor(lake.start().y()) - 3;
            if (h.wet() && y > h.surface()) return new Voxel(x, y, z);
        }
        throw new IllegalStateException("No wet seepage port in lake " + lake.id());
    }

    private static List<GridPoint> search(Voxel start, Voxel goal, Sampler host, Map<ColumnKey, Integer> reuse,
                                          long seed, Style style, int margin, int[] counters) {
        int minX = Math.floorDiv(Math.min(start.x(), goal.x()) - margin, GRID) * GRID;
        int minZ = Math.floorDiv(Math.min(start.z(), goal.z()) - margin, GRID) * GRID;
        int nx = (Math.max(start.x(), goal.x()) + margin - minX) / GRID + 2;
        int nz = (Math.max(start.z(), goal.z()) + margin - minZ) / GRID + 2;
        int count = nx * nz;
        if (count > MAX_EXPANSIONS) return List.of();
        int sx = (int)Math.round((start.x() - minX) / (double)GRID), sz = (int)Math.round((start.z() - minZ) / (double)GRID);
        int gx = (int)Math.round((goal.x() - minX) / (double)GRID), gz = (int)Math.round((goal.z() - minZ) / (double)GRID);
        int first = sz * nx + sx, last = gz * nx + gx;
        double[] costs = new double[count]; Arrays.fill(costs, Double.POSITIVE_INFINITY);
        int[] parents = new int[count]; Arrays.fill(parents, -1);
        boolean[] closed = new boolean[count];
        PriorityQueue<SearchNode> queue = new PriorityQueue<>(Comparator.comparingDouble(SearchNode::estimate).thenComparingInt(SearchNode::index));
        costs[first] = 0; queue.add(new SearchNode(first, 0, 0));
        int visited = 0;
        while (!queue.isEmpty() && visited < MAX_EXPANSIONS) {
            SearchNode current = queue.remove();
            if (closed[current.index()] || current.cost() != costs[current.index()]) continue;
            closed[current.index()] = true; visited++;
            if (current.index() == last) {
                List<GridPoint> result = new ArrayList<>();
                for (int i = last; i >= 0; i = parents[i]) result.add(new GridPoint(minX + i % nx * GRID, minZ + i / nx * GRID));
                Collections.reverse(result); counters[0] += visited; return result;
            }
            int cx = current.index() % nx, cz = current.index() / nx;
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                if ((dx == 0 && dz == 0) || cx + dx < 0 || cx + dx >= nx || cz + dz < 0 || cz + dz >= nz) continue;
                int index = (cz + dz) * nx + cx + dx;
                if (closed[index]) continue;
                int wx = minX + (cx + dx) * GRID, wz = minZ + (cz + dz) * GRID;
                Host h = host.sample(wx, wz);
                // Prefer weathered/debris corridors and shallow penetration.
                double nominal = (start.y() + goal.y()) * 0.5;
                double overburden = Math.max(0, h.surface() - nominal);
                double joints = unit(Math.floorDiv(wx, 11), Math.floorDiv(wz, 11), seed >>> 3);
                double materialCost = 1 + overburden * 0.035 + joints * 2.8 - (h.debris() ? 0.6 : 0);
                double reuseCost = Math.min(5, reuse.getOrDefault(new ColumnKey(Math.floorDiv(wx, GRID), Math.floorDiv(wz, GRID)), 0) * 0.12);
                double obstruction = 0;
                if (style == Style.BLOCKED_REROUTED) {
                    double d = Math.hypot(wx - (start.x() + goal.x()) * 0.5, wz - (start.z() + goal.z()) * 0.5);
                    if (d < 15) continue;
                    obstruction = Math.max(0, 1 - d / 22) * 18;
                }
                double g = current.cost() + Math.hypot(dx, dz) * (materialCost + reuseCost + obstruction);
                if (g < costs[index]) {
                    costs[index] = g; parents[index] = current.index();
                    double heuristic = Math.hypot(cx + dx - gx, cz + dz - gz) * 0.35;
                    queue.add(new SearchNode(index, g, g + heuristic));
                }
            }
        }
        counters[0] += visited;
        return List.of();
    }

    private static List<Voxel> refine(List<GridPoint> grid, Voxel inlet, Voxel outlet, double upperHead, double lowerHead,
                                      Sampler host, long seed) {
        List<Voxel> anchors = new ArrayList<>(); anchors.add(inlet);
        for (int i = 1; i < grid.size() - 1; i++) {
            GridPoint point = grid.get(i);
            int x = point.x() + (int)(unit(point.x(), point.z(), seed) * 3) - 1;
            int z = point.z() + (int)(unit(point.x(), point.z(), seed + 1) * 3) - 1;
            Host h = host.sample(x, z);
            double t = (double)i / (grid.size() - 1);
            double head = upperHead + (lowerHead - upperHead) * t;
            // Hydraulic head decreases, although a saturated fracture can dip
            // below it and rise again. This is not a pressurized-fluid solver.
            int y = (int)Math.floor(Math.min(head - 5 - unit(x / 9, z / 9, seed) * 4, h.surface() - 4));
            anchors.add(new Voxel(x, Math.max(-48, y), z));
        }
        anchors.add(outlet);
        List<Voxel> result = new ArrayList<>(); result.add(inlet);
        for (int i = 1; i < anchors.size(); i++) stitch(result, anchors.get(i), host);
        // Remove up/down hairpins introduced by stepped overburden constraints.
        // Blind vertical spikes are not useful through-connections.
        List<Voxel> simple = new ArrayList<>();
        Map<Voxel, Integer> seen = new HashMap<>();
        for (Voxel voxel : result) {
            Integer earlier = seen.get(voxel);
            if (earlier != null) {
                while (simple.size() > earlier + 1) seen.remove(simple.removeLast());
            } else { seen.put(voxel, simple.size()); simple.add(voxel); }
        }
        return simple;
    }

    /** Face-connected supercover, never diagonal-only contact between water cells. */
    private static void stitch(List<Voxel> path, Voxel goal, Sampler host) {
        Voxel current = path.getLast();
        while (current.x() != goal.x() || current.z() != goal.z()) {
            int dx = goal.x() - current.x(), dz = goal.z() - current.z();
            int x = current.x() + (Math.abs(dx) >= Math.abs(dz) ? Integer.signum(dx) : 0);
            int z = current.z() + (Math.abs(dx) < Math.abs(dz) ? Integer.signum(dz) : 0);
            Host next = host.sample(x, z);
            int roofCap = next.wet() ? (int)Math.floor(next.water()) - 2 : (int)Math.floor(next.surface()) - 3;
            // Descend before entering low terrain; never manufacture a roof by raising the ground.
            int y = Math.min(current.y(), Math.min(goal.y(), roofCap));
            while (current.y() > y) { current = new Voxel(current.x(), current.y() - 1, current.z()); path.add(current); }
            current = new Voxel(x, current.y(), z); path.add(current);
        }
        while (current.y() != goal.y()) {
            current = new Voxel(current.x(), current.y() + Integer.signum(goal.y() - current.y()), current.z()); path.add(current);
        }
    }

    private static int collapse(List<Branch> branches, LinkedHashMap<Voxel, Fill> carved, Sampler host, long seed) {
        int chambers = 0;
        List<Voxel> main = branches.getFirst().voxels();
        for (int i = 12; i < main.size() - 12 && chambers < 5; i += 17) {
            Voxel center = main.get(i);
            Host h = host.sample(center.x(), center.z());
            if (h.wet() || !h.debris() || h.surface() - center.y() < 6) continue;
            boolean converged = branches.stream().skip(1).anyMatch(b -> b.voxels().stream().anyMatch(v ->
                Math.abs(v.x() - center.x()) + Math.abs(v.y() - center.y()) + Math.abs(v.z() - center.z()) <= 8));
            if (!converged) continue;
            int radius = 2 + (int)(unit(center.x(), center.z(), seed) * 3);
            for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
                Host column = host.sample(center.x() + dx, center.z() + dz);
                if (column.wet()) continue;
                for (int dy = -1; dy <= radius + 2; dy++) {
                    double shell = (dx * dx + dz * dz) / (double)(radius * radius) + Math.pow((dy - 1) / (double)(radius + 1), 2);
                    if (shell > 0.80 + 0.25 * unit(center.x() + dx, center.z() + dz, seed + dy)) continue;
                    Voxel v = new Voxel(center.x() + dx, center.y() + dy, center.z() + dz);
                    if (v.y() >= column.surface() - 2) continue;
                    // Keep rough bed blocks as debris; do not make flat gallery floors.
                    if (dy == -1 && unit(v.x(), v.z(), seed) < 0.45) continue;
                    carved.putIfAbsent(v, dy <= 0 ? Fill.WATER : Fill.AIR);
                }
            }
            chambers++;
        }
        return chambers;
    }

    public static void requireFaceConnected(List<Voxel> path) {
        for (int i = 1; i < path.size(); i++) {
            Voxel a = path.get(i - 1), b = path.get(i);
            int d = Math.abs(a.x() - b.x()) + Math.abs(a.y() - b.y()) + Math.abs(a.z() - b.z());
            if (d != 1) throw new IllegalStateException("Disconnected or repeated seepage voxel");
        }
    }
    private static double unit(int x, int z, long seed) { return (mix(x * 73428767L ^ z * 91227153L ^ seed) >>> 11) * 0x1.0p-53; }
}
