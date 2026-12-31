package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.v6.core.V6DeterministicHash;
import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.spi.LithologyProvenanceVector;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Bounded, world-anchored drainage edges with independently sampled beds and banks. */
public final class AlpineDrainage {
    public static final int NODE_SPACING_M = 64;
    public static final int WINDOW_SIZE_M = 1024;
    public static final int MAX_CACHED_WINDOWS = 4;
    public static final long MAX_RETAINED_BYTES = 1024L * 1024L;
    private static final int NODES_PER_SIDE = WINDOW_SIZE_M / NODE_SPACING_M;
    private static final int NODE_COUNT = NODES_PER_SIDE * NODES_PER_SIDE;
    private static final int PADDED_SIDE = NODES_PER_SIDE + 2;
    private static final int MAX_INCISION_M = 3;
    private static final double CHANNEL_RADIUS_M = 1.55;
    private static final int[] NEIGHBOR_X = {-1, 1, 0, 0};
    private static final int[] NEIGHBOR_Z = {0, 0, -1, 1};

    /** Values are evaluated without reading or loading Minecraft chunks. */
    public record TerrainPoint(int bedrockY, double waterBalanceMm, boolean corridorEligible,
                               ScientificRockType sourceRock, boolean alluvial, double hangingDrop, boolean frozen) {
        public TerrainPoint(int bedrockY, double waterBalanceMm, boolean corridorEligible,
                            ScientificRockType sourceRock, boolean alluvial) {
            this(bedrockY, waterBalanceMm, corridorEligible, sourceRock, alluvial, 0.0, false);
        }
        public TerrainPoint(int bedrockY, double waterBalanceMm, boolean corridorEligible, ScientificRockType sourceRock) {
            this(bedrockY, waterBalanceMm, corridorEligible, sourceRock, false);
        }

        public TerrainPoint {
            if (!Double.isFinite(waterBalanceMm) || !Double.isFinite(hangingDrop))
                throw new IllegalArgumentException("Non-finite drainage input");
            Objects.requireNonNull(sourceRock, "sourceRock");
        }
    }

    @FunctionalInterface
    public interface TerrainSampler {
        TerrainPoint at(int worldX, int worldZ);
    }

    /** Area counts only contributors proved inside the source node's canonical 1024 m window. */
    public record ChannelSample(long edgeId, int floorY, int waterY, double downhillDx, double downhillDz,
                                double grade, int localContributingAreaM2, boolean boundaryOutlet,
                                LithologyProvenanceVector localCargo, double dischargeShare, boolean frozen) {}

    public record WindowEvidence(int windowX, int windowZ, int provedEdges, int boundaryOutlets,
                                 int rejectedEdges, int terrainSamples) {}

    public record ProvedConnection(long edgeId, int sourceX, int sourceZ, int targetX, int targetZ,
                                   int sourceFloorY, int targetFloorY, double grade,
                                   int localContributingAreaM2, boolean boundaryOutlet,
                                   LithologyProvenanceVector expectedSourceProvenance,
                                   LithologyProvenanceVector expectedTargetProvenance) {}

    private record WindowKey(int x, int z) {}
    private record Node(int x, int z, TerrainPoint terrain) {}
    record Cascade(int x, int z, int dx, int dz, int floor, int head, boolean frozen,
                           LithologyProvenanceVector cargo) {}
    private record Braid(double start, double end, double offset, double radius) {
        double lateral(double t) {
            double u = (t - start) / (end - start);
            return u > 0 && u < 1 ? 4.0 * u * (1.0 - u) * offset : 0.0;
        }
    }

    private record Edge(long id, int sourceX, int sourceZ, int targetX, int targetZ,
                        int sourceFloorY, int targetFloorY, int receiver, double lengthM, int[] floors,
                        Braid braid, Cascade cascade) {
        Edge withBraid(Braid branch) {
            return new Edge(id, sourceX, sourceZ, targetX, targetZ, sourceFloorY, targetFloorY, receiver, lengthM, floors, branch, null);
        }

        Edge withCascade(Cascade fall) {
            return new Edge(id, sourceX, sourceZ, targetX, targetZ, sourceFloorY, targetFloorY, receiver, lengthM, floors, null, fall);
        }

        double lateral(int x, int z) {
            return ((z - sourceZ) * (double) (targetX - sourceX) - (x - sourceX) * (double) (targetZ - sourceZ)) / lengthM;
        }

        int floorAt(double t) {
            double position = t * (floors.length - 1);
            int index = Math.min((int) position, floors.length - 2);
            double blend = position - index;
            return (int) Math.ceil(floors[index] + (floors[index + 1] - floors[index]) * blend);
        }
    }

    private static final class Window {
        final Edge[] edges;
        final int[] areas;
        final LithologyProvenanceVector[] cargo;
        final WindowEvidence evidence;

        Window(Edge[] edges, int[] areas, LithologyProvenanceVector[] cargo, WindowEvidence evidence) {
            this.edges = edges;
            this.areas = areas;
            this.cargo = cargo;
            this.evidence = evidence;
        }
    }

    private final long seed;
    private final TerrainSampler terrain;
    private final Map<WindowKey, Window> windows = new LinkedHashMap<>(MAX_CACHED_WINDOWS, 0.75f, true);
    private long builtWindows;
    private final boolean regional;

    public AlpineDrainage(long seed, TerrainSampler terrain) {
        this(seed, terrain, false);
    }

    AlpineDrainage(long seed, TerrainSampler terrain, boolean regional) {
        this.seed = seed;
        this.terrain = Objects.requireNonNull(terrain, "terrain");
        this.regional = regional;
    }

    public ChannelSample sampleAt(int worldX, int worldZ) {
        return sampleAt(worldX, worldZ, false);
    }

    ChannelSample sampleAt(int worldX, int worldZ, boolean includeGravelBars) {
        int cellX = Math.floorDiv(worldX, NODE_SPACING_M);
        int cellZ = Math.floorDiv(worldZ, NODE_SPACING_M);
        ChannelSample nearest = null;
        ChannelSample bar = null;
        double bestDistanceSq = Double.POSITIVE_INFINITY;
        boolean nearestStartsHere = false;
        for (int nz = cellZ - 1; nz <= cellZ + 1; nz++) {
            for (int nx = cellX - 1; nx <= cellX + 1; nx++) {
                Window window = windowForNode(nx, nz);
                int index = localIndex(nx, nz);
                Edge edge = window.edges[index];
                if (edge == null) continue;
                Cascade fall = edge.cascade();
                if (fall != null) {
                    boolean lip = worldX == fall.x() + fall.dx() && worldZ == fall.z() + fall.dz();
                    if (lip || worldX == fall.x() && worldZ == fall.z()) {
                        return new ChannelSample(edge.id(), lip ? fall.head() - 1 : fall.floor(), fall.head(),
                                -fall.dx(), -fall.dz(), fall.head() - fall.floor() - 1, NODE_SPACING_M * NODE_SPACING_M,
                                false, fall.cargo(), 1.0, fall.frozen());
                    }
                }
                double vx = edge.targetX() - edge.sourceX();
                double vz = edge.targetZ() - edge.sourceZ();
                double t = Math.clamp(((worldX - edge.sourceX()) * vx + (worldZ - edge.sourceZ()) * vz)
                        / (edge.lengthM() * edge.lengthM()), 0.0, 1.0);
                // Squaring hypot may make a terminal projection just below 1.0.
                // Ceil would then place a descending final step one block too high.
                if (regional && worldX == edge.targetX() && worldZ == edge.targetZ()) t = 1;
                double dx = worldX - edge.sourceX() - t * vx;
                double dz = worldZ - edge.sourceZ() - t * vz;
                double distanceSq = dx * dx + dz * dz;
                boolean secondary = false;
                double share = 1;
                Braid braid = edge.braid();
                if (braid != null && t > braid.start() && t < braid.end()) {
                    double offset = braid.lateral(t);
                    double separation = Math.abs(edge.lateral(worldX, worldZ) - offset);
                    if (distanceSq > CHANNEL_RADIUS_M * CHANNEL_RADIUS_M && separation <= braid.radius()) {
                        secondary = true;
                        distanceSq = separation * separation;
                    } else if (includeGravelBars && distanceSq > CHANNEL_RADIUS_M * CHANNEL_RADIUS_M
                            && separation < Math.abs(offset) && edge.lateral(worldX, worldZ) / offset < 1.0) {
                        int floor = edge.floorAt(t);
                        bar = new ChannelSample(edge.id(), floor, floor + 1, vx / edge.lengthM(), vz / edge.lengthM(),
                                (edge.sourceFloorY() - edge.targetFloorY()) / edge.lengthM(), window.areas[index],
                                edge.receiver() < 0, window.cargo[index], 0.0, false);
                    }
                    if (Math.abs(offset) > CHANNEL_RADIUS_M + braid.radius()) {
                        double sideShare = braid.radius() / (CHANNEL_RADIUS_M + braid.radius());
                        share = secondary ? sideShare : 1.0 - sideShare;
                    }
                }
                if (distanceSq > CHANNEL_RADIUS_M * CHANNEL_RADIUS_M || distanceSq > bestDistanceSq) continue;
                boolean startsHere = t <= 1.0e-10;
                if (distanceSq == bestDistanceSq && nearest != null) {
                    if (nearestStartsHere && !startsHere) continue;
                    if (nearestStartsHere == startsHere && Long.compareUnsigned(edge.id(), nearest.edgeId()) >= 0) continue;
                }
                int floor = edge.floorAt(t);
                var cargo = t >= 1.0 - 1.0e-10 && edge.receiver() >= 0
                        ? window.cargo[edge.receiver()] : window.cargo[index];
                // At a shared node the receiving window owns the local mixture even if
                // the nearest terminal arm approached from a different window.
                if (regional && worldX == edge.targetX() && worldZ == edge.targetZ()) {
                    cargo = windowForNode(cellX, cellZ).cargo[localIndex(cellX, cellZ)];
                }
                nearest = new ChannelSample(edge.id(), floor, floor + 1,
                        vx / edge.lengthM(), vz / edge.lengthM(),
                        (edge.sourceFloorY() - edge.targetFloorY()) / edge.lengthM(),
                        window.areas[index], edge.receiver() < 0, cargo, share, false);
                bestDistanceSq = distanceSq;
                nearestStartsHere = startsHere;
            }
        }
        return nearest == null ? bar : nearest;
    }

    public WindowEvidence evidenceAt(int worldX, int worldZ) {
        return windowForNode(Math.floorDiv(worldX, NODE_SPACING_M), Math.floorDiv(worldZ, NODE_SPACING_M)).evidence;
    }

    List<Cascade> cascadesAtWindow(int worldX, int worldZ) {
        var window = windowForNode(Math.floorDiv(worldX, NODE_SPACING_M), Math.floorDiv(worldZ, NODE_SPACING_M));
        var result = new ArrayList<Cascade>();
        for (var edge : window.edges) if (edge != null && edge.cascade() != null) result.add(edge.cascade());
        return List.copyOf(result);
    }

    public List<ProvedConnection> connectionsAtWindow(int worldX, int worldZ) {
        Window window = windowForNode(Math.floorDiv(worldX, NODE_SPACING_M), Math.floorDiv(worldZ, NODE_SPACING_M));
        List<ProvedConnection> result = new ArrayList<>(window.evidence.provedEdges());
        for (int i = 0; i < window.edges.length; i++) {
            Edge edge = window.edges[i];
            if (edge == null) continue;
            result.add(new ProvedConnection(edge.id(), edge.sourceX(), edge.sourceZ(), edge.targetX(), edge.targetZ(),
                    edge.sourceFloorY(), edge.targetFloorY(),
                    (edge.sourceFloorY() - edge.targetFloorY()) / edge.lengthM(),
                    window.areas[i], edge.receiver() < 0, window.cargo[i],
                    edge.receiver() < 0 ? null : window.cargo[edge.receiver()]));
        }
        return List.copyOf(result);
    }

    public synchronized int cachedWindowCount() { return windows.size(); }
    public synchronized long builtWindowCount() { return builtWindows; }

    private synchronized Window windowForNode(int nodeX, int nodeZ) {
        WindowKey key = new WindowKey(Math.floorDiv(nodeX, NODES_PER_SIDE), Math.floorDiv(nodeZ, NODES_PER_SIDE));
        Window existing = windows.get(key);
        if (existing != null) return existing;
        Window built = buildWindow(key);
        windows.put(key, built);
        builtWindows++;
        if (windows.size() > MAX_CACHED_WINDOWS) windows.remove(windows.keySet().iterator().next());
        return built;
    }

    private Window buildWindow(WindowKey key) {
        int minNodeX = key.x() * NODES_PER_SIDE;
        int minNodeZ = key.z() * NODES_PER_SIDE;
        Node[] nodes = new Node[PADDED_SIDE * PADDED_SIDE];
        int[] samples = {0};
        for (int z = -1; z <= NODES_PER_SIDE; z++) {
            for (int x = -1; x <= NODES_PER_SIDE; x++) {
                int gx = minNodeX + x;
                int gz = minNodeZ + z;
                long hash = V6DeterministicHash.hashCoords(seed ^ 0xD2A1_64E1L, gx, gz);
                int wx = gx * NODE_SPACING_M + NODE_SPACING_M / 2
                        + (int) (25.0 * V6DeterministicHash.unitDouble(hash)) - 12;
                int wz = gz * NODE_SPACING_M + NODE_SPACING_M / 2
                        + (int) (25.0 * V6DeterministicHash.unitDouble(V6DeterministicHash.mix64(hash))) - 12;
                nodes[paddedIndex(x, z)] = new Node(wx, wz, sample(wx, wz, samples));
            }
        }
        Edge[] edges = new Edge[NODE_COUNT];
        int[] areas = new int[NODE_COUNT];
        double[][] cargoWeights = new double[NODE_COUNT][ScientificRockType.values().length];
        Integer[] descending = new Integer[NODE_COUNT];
        int rejected = 0;
        int proved = 0;
        int outlets = 0;
        for (int z = 0; z < NODES_PER_SIDE; z++) {
            for (int x = 0; x < NODES_PER_SIDE; x++) {
                int index = z * NODES_PER_SIDE + x;
                descending[index] = index;
                areas[index] = NODE_SPACING_M * NODE_SPACING_M;
                Node source = nodes[paddedIndex(x, z)];
                cargoWeights[index][source.terrain().sourceRock().ordinal()] = areas[index];
                if (!wetEligible(source.terrain())) continue;
                Node target = null;
                int tx = 0;
                int tz = 0;
                double steepest = 0.0;
                for (int neighbor = 0; neighbor < 4; neighbor++) {
                    int cx = x + NEIGHBOR_X[neighbor];
                    int cz = z + NEIGHBOR_Z[neighbor];
                    Node candidate = nodes[paddedIndex(cx, cz)];
                    int drop = source.terrain().bedrockY() - candidate.terrain().bedrockY();
                    if (drop < 2 || !wetEligible(candidate.terrain())) continue;
                    double grade = drop / Math.hypot(candidate.x() - source.x(), candidate.z() - source.z());
                    if (grade > steepest) {
                        steepest = grade;
                        target = candidate;
                        tx = cx;
                        tz = cz;
                    }
                }
                if (target == null) continue;
                int receiver = tx >= 0 && tx < NODES_PER_SIDE && tz >= 0 && tz < NODES_PER_SIDE
                        ? tz * NODES_PER_SIDE + tx : -1;
                double length = Math.hypot(target.x() - source.x(), target.z() - source.z());
                Edge edge = new Edge(V6DeterministicHash.hashCoords(seed ^ 0xE06E_64L,
                        minNodeX + x, minNodeZ + z), source.x(), source.z(), target.x(), target.z(),
                        source.terrain().bedrockY() - 2, target.terrain().bedrockY() - 2,
                        receiver, length, new int[(int) Math.ceil(length) + 1], null, null);
                if (proveEdge(edge, samples)) {
                    edges[index] = source.terrain().alluvial() && target.terrain().alluvial()
                            ? branchIfSupported(edge, source, target, samples) : edge;
                    if (edges[index].braid() == null && (source.terrain().hangingDrop() > 0
                            || target.terrain().hangingDrop() > 0)) {
                        edges[index] = cascadeIfSupported(edge, samples);
                    }
                    proved++;
                    if (receiver < 0) outlets++;
                } else rejected++;
            }
        }
        // Strict bed-height descent is an acyclic ordering, independent of evaluation or chunk order.
        Arrays.sort(descending, (a, b) -> Integer.compare(
                nodes[paddedIndex(b % NODES_PER_SIDE, b / NODES_PER_SIDE)].terrain().bedrockY(),
                nodes[paddedIndex(a % NODES_PER_SIDE, a / NODES_PER_SIDE)].terrain().bedrockY()));
        for (int index : descending) {
            Edge edge = edges[index];
            if (edge != null && edge.receiver() >= 0) {
                areas[edge.receiver()] += areas[index];
                for (int rock = 0; rock < cargoWeights[index].length; rock++) {
                    cargoWeights[edge.receiver()][rock] += cargoWeights[index][rock];
                }
            }
        }
        LithologyProvenanceVector[] cargo = new LithologyProvenanceVector[NODE_COUNT];
        for (int i = 0; i < NODE_COUNT; i++) cargo[i] = LithologyProvenanceVector.fromRawWeights(cargoWeights[i]);
        return new Window(edges, areas, cargo,
                new WindowEvidence(key.x(), key.z(), proved, outlets, rejected, samples[0]));
    }

    private boolean proveEdge(Edge edge, int[] samples) {
        int steps = edge.floors().length - 1;
        if (steps > 127) return false;
        int previousFloor = edge.sourceFloorY();
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            int x = (int) Math.round(edge.sourceX() + t * (edge.targetX() - edge.sourceX()));
            int z = (int) Math.round(edge.sourceZ() + t * (edge.targetZ() - edge.sourceZ()));
            TerrainPoint point = sample(x, z, samples);
            int floor = Math.min(previousFloor, point.bedrockY() - 2);
            if (!wetEligible(point) || point.bedrockY() - floor > MAX_INCISION_M) return false;
            edge.floors()[i] = floor;
            previousFloor = floor;
        }
        if (edge.floors()[0] != edge.sourceFloorY() || previousFloor != edge.targetFloorY()) return false;
        // Check every voxel of the short channel footprint and its exposed lateral shore.
        int minX = Math.min(edge.sourceX(), edge.targetX()) - 2;
        int maxX = Math.max(edge.sourceX(), edge.targetX()) + 2;
        int minZ = Math.min(edge.sourceZ(), edge.targetZ()) - 2;
        int maxZ = Math.max(edge.sourceZ(), edge.targetZ()) + 2;
        for (int z = minZ; z <= maxZ; z++) {
            for (int x = minX; x <= maxX; x++) {
                double t = projection(edge, x, z);
                if (distanceSq(edge, x, z, t) > CHANNEL_RADIUS_M * CHANNEL_RADIUS_M) continue;
                int floor = edge.floorAt(t);
                TerrainPoint point = sample(x, z, samples);
                if (!wetEligible(point) || point.bedrockY() < floor + 1
                        || point.bedrockY() - floor > MAX_INCISION_M) return false;
                int bankHead = regional ? bankHead(edge, null, x, z, floor) : floor + 1;
                for (int neighbor = 0; neighbor < 4; neighbor++) {
                    int nx = x + NEIGHBOR_X[neighbor];
                    int nz = z + NEIGHBOR_Z[neighbor];
                    double nt = projection(edge, nx, nz);
                    if (distanceSq(edge, nx, nz, nt) <= CHANNEL_RADIUS_M * CHANNEL_RADIUS_M) continue;
                    if (sample(nx, nz, samples).bedrockY() < bankHead) return false;
                }
            }
        }
        return true;
    }

    // Native water can spill around the corner of a descending step. A bank
    // must support the higher incoming head, even where the local bed is lower.
    private static int bankHead(Edge edge, Braid branch, int x, int z, int floor) {
        int head = floor + 1;
        for (int i = 0; i < 4; i++) {
            int nx = x + NEIGHBOR_X[i], nz = z + NEIGHBOR_Z[i];
            double t = projection(edge, nx, nz);
            if (distanceSq(edge, nx, nz, t) <= CHANNEL_RADIUS_M * CHANNEL_RADIUS_M
                    || (branch != null && insideBranch(edge, branch, nx, nz, t))) {
                head = Math.max(head, edge.floorAt(t) + 1);
            }
        }
        return head;
    }

    private TerrainPoint sample(int x, int z, int[] count) {
        count[0]++;
        return Objects.requireNonNull(terrain.at(x, z), "terrain point");
    }

    // A split and rejoin share the parent edge's grade and cargo. Both banks must
    // be supported by the uncut bed, including across world-window boundaries.
    private Edge branchIfSupported(Edge edge, Node source, Node target, int[] samples) {
        double grade = (edge.sourceFloorY() - edge.targetFloorY()) / edge.lengthM();
        double supply = Math.min(source.terrain().waterBalanceMm(), target.terrain().waterBalanceMm());
        if (grade > 0.16 || supply < 20.0) return edge;
        double power = Math.clamp(supply / 480.0, 0.0, 1.0);
        double width = 4.0 + (1.0 - grade / 0.16) * (0.5 + power);
        double span = Math.min(0.68, (22.0 + 12.0 * power) / edge.lengthM());
        int sign = (edge.id() & 1) == 0 ? 1 : -1;
        for (int side = 0; side < 2; side++) {
            var branch = new Braid(0.5 - span / 2, 0.5 + span / 2, sign * width, 1.0 + 0.18 * power);
            if (proveBranch(edge, branch, samples)) return edge.withBraid(branch);
            sign = -sign;
        }
        return edge;
    }

    private boolean proveBranch(Edge edge, Braid branch, int[] samples) {
        int minX = Math.min(edge.sourceX(), edge.targetX()) - 8;
        int maxX = Math.max(edge.sourceX(), edge.targetX()) + 8;
        int minZ = Math.min(edge.sourceZ(), edge.targetZ()) - 8;
        int maxZ = Math.max(edge.sourceZ(), edge.targetZ()) + 8;
        int separateCells = 0;
        for (int z = minZ; z <= maxZ; z++) {
            for (int x = minX; x <= maxX; x++) {
                double t = projection(edge, x, z);
                if (t <= branch.start() || t >= branch.end()
                        || distanceSq(edge, x, z, t) <= CHANNEL_RADIUS_M * CHANNEL_RADIUS_M) continue;
                if (!insideBranch(edge, branch, x, z, t)) {
                    double across = edge.lateral(x, z) / branch.lateral(t);
                    if (across > 0 && across < 1) {
                        var bank = sample(x, z, samples);
                        if (!bank.alluvial() || !bank.corridorEligible() || bank.bedrockY() < edge.floorAt(t) + 1)
                            return false;
                    }
                    continue;
                }
                int floor = edge.floorAt(t);
                var point = sample(x, z, samples);
                if (!wetEligible(point) || !point.alluvial() || point.bedrockY() < floor + 1
                        || point.bedrockY() - floor > MAX_INCISION_M) return false;
                if (Math.abs(branch.lateral(t)) > CHANNEL_RADIUS_M + branch.radius() + 1) separateCells++;
            int bankHead = regional ? bankHead(edge, branch, x, z, floor) : floor + 1;
                for (int i = 0; i < 4; i++) {
                    int nx = x + NEIGHBOR_X[i], nz = z + NEIGHBOR_Z[i];
                    double nt = projection(edge, nx, nz);
                    if (distanceSq(edge, nx, nz, nt) <= CHANNEL_RADIUS_M * CHANNEL_RADIUS_M
                            || insideBranch(edge, branch, nx, nz, nt)) continue;
                    if (sample(nx, nz, samples).bedrockY() < bankHead) return false;
                }
            }
        }
        return separateCells >= 8;
    }

    private Edge cascadeIfSupported(Edge edge, int[] samples) {
        // Search the high bank of the proved receiving stream, not an isolated cliff.
        boolean alongX = Math.abs(edge.targetX() - edge.sourceX()) > Math.abs(edge.targetZ() - edge.sourceZ());
        int steps = edge.floors().length - 1;
        for (int step = 12; step <= steps - 12; step += 2) {
            double t = (double) step / steps;
            int cx = (int) Math.round(edge.sourceX() + t * (edge.targetX() - edge.sourceX()));
            int cz = (int) Math.round(edge.sourceZ() + t * (edge.targetZ() - edge.sourceZ()));
            for (int side = -1; side <= 1; side += 2) {
                int dx = alongX ? 0 : side, dz = alongX ? side : 0;
                int x = cx + dx, z = cz + dz;
                while (distanceSq(edge, x, z, projection(edge, x, z)) <= CHANNEL_RADIUS_M * CHANNEL_RADIUS_M) {
                    x += dx;
                    z += dz;
                }
                int floor = edge.floorAt(projection(edge, x - dx, z - dz));
                var foot = sample(x, z, samples);
                var lip = sample(x + dx, z + dz, samples);
                if (!wetEligible(lip) || !wetEligible(foot) || lip.hangingDrop() < 2
                        || foot.bedrockY() - floor > MAX_INCISION_M || foot.bedrockY() <= floor) continue;
                int head = Math.min(lip.bedrockY(), floor + 1 + Math.min(6, (int) lip.hangingDrop()));
                if (head < floor + 3 || lip.bedrockY() - head + 1 > MAX_INCISION_M) continue;
                if (sample(x + dx * 2, z + dz * 2, samples).bedrockY() < head
                        || sample(x + dx + dz, z + dz - dx, samples).bedrockY() < head
                        || sample(x + dx - dz, z + dz + dx, samples).bedrockY() < head
                        || sample(x + dz, z - dx, samples).bedrockY() < head
                        || sample(x - dz, z + dx, samples).bedrockY() < head) continue;
                return edge.withCascade(new Cascade(x, z, dx, dz, floor, head, lip.frozen(),
                        LithologyProvenanceVector.single(lip.sourceRock())));
            }
        }
        return edge;
    }

    private static boolean insideBranch(Edge edge, Braid branch, int x, int z, double t) {
        return t > branch.start() && t < branch.end()
                && Math.abs(edge.lateral(x, z) - branch.lateral(t)) <= branch.radius();
    }

    private static boolean wetEligible(TerrainPoint point) {
        return point.corridorEligible() && point.waterBalanceMm() > 0.0;
    }

    private static double projection(Edge edge, int x, int z) {
        return Math.clamp(((x - edge.sourceX()) * (double) (edge.targetX() - edge.sourceX())
                + (z - edge.sourceZ()) * (double) (edge.targetZ() - edge.sourceZ()))
                / (edge.lengthM() * edge.lengthM()), 0.0, 1.0);
    }

    private static double distanceSq(Edge edge, int x, int z, double t) {
        double dx = x - edge.sourceX() - t * (edge.targetX() - edge.sourceX());
        double dz = z - edge.sourceZ() - t * (edge.targetZ() - edge.sourceZ());
        return dx * dx + dz * dz;
    }

    private static int paddedIndex(int x, int z) { return (z + 1) * PADDED_SIDE + x + 1; }
    private static int localIndex(int x, int z) {
        return Math.floorMod(z, NODES_PER_SIDE) * NODES_PER_SIDE + Math.floorMod(x, NODES_PER_SIDE);
    }
}
