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
                               ScientificRockType sourceRock, boolean alluvial, double hangingDrop, boolean frozen,
                               AlpineRunoff.Supply supply) {
        public TerrainPoint(int bedrockY,double waterBalanceMm,boolean corridorEligible,ScientificRockType sourceRock,
                            boolean alluvial,double hangingDrop,boolean frozen) {
            this(bedrockY,waterBalanceMm,corridorEligible,sourceRock,alluvial,hangingDrop,frozen,null);
        }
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
                        Braid braid, Cascade cascade, double bend,double radius) {
        Edge withBraid(Braid branch) {
            return new Edge(id, sourceX, sourceZ, targetX, targetZ, sourceFloorY, targetFloorY, receiver, lengthM, floors, branch, null, bend,radius);
        }

        Edge withCascade(Cascade fall) {
            return new Edge(id, sourceX, sourceZ, targetX, targetZ, sourceFloorY, targetFloorY, receiver, lengthM, floors, null, fall, bend,radius);
        }

        Edge deflected(double distance) {
            return new Edge(id,sourceX,sourceZ,targetX,targetZ,sourceFloorY,targetFloorY,receiver,lengthM,
                    new int[floors.length],null,null,distance,radius);
        }

        double shift(double t) {
            return bend==0 || t<=0 || t>=1 ? 0 : bend*Math.sin(Math.PI*t)*(1+0.25*Math.sin(3*Math.PI*t));
        }

        double lateral(int x, int z) {
            return ((z - sourceZ) * (double) (targetX - sourceX) - (x - sourceX) * (double) (targetZ - sourceZ)) / lengthM
                    - shift(projection(this,x,z));
        }

        int floorAt(double t) {
            double position = t * (floors.length - 1);
            int index = Math.min((int) position, floors.length - 2);
            double blend = position - index;
            return (int) Math.ceil(floors[index] + (floors[index + 1] - floors[index]) * blend);
        }
    }

    /** The flat toe can carry more than a single thread. Store only bank-checked
     * pixels reachable from this arm, never disconnected patches of wet noise. */
    private record Floodplain(int x0, int z0, int width, int height, java.util.BitSet wet) {
        boolean contains(int x, int z) {
            return x>=x0 && x<x0+width && z>=z0 && z<z0+height && wet.get((z-z0)*width+x-x0);
        }
    }

    private static final class Window {
        final Edge[] edges;
        final Floodplain[] flood = new Floodplain[NODE_COUNT];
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
    private final boolean mobileBed;
    private final boolean hydrography;
    // Only short, independently supported losing reaches are assigned to the
    // supplementary sampler. Through-going streams use the shared surface survey.
    record Contact(boolean donor,boolean permeable,double opening) {}
    @FunctionalInterface interface Contacts { Contact at(int x,int z); }
    private final Contacts contacts;

    public AlpineDrainage(long seed, TerrainSampler terrain) {
        this(seed, terrain, false);
    }

    AlpineDrainage(long seed, TerrainSampler terrain, boolean regional) {
        this(seed,terrain,regional,false);
    }

    AlpineDrainage(long seed, TerrainSampler terrain, boolean regional, boolean mobileBed) {
        this(seed,terrain,regional,mobileBed,false);
    }

    AlpineDrainage(long seed, TerrainSampler terrain, boolean regional, boolean mobileBed, boolean hydrography) {
        this(seed,terrain,regional,mobileBed,hydrography,null);
    }

    AlpineDrainage(long seed,TerrainSampler terrain,boolean regional,boolean mobileBed,boolean hydrography,
                   Contacts contacts) {
        this.contacts=contacts;
        this.hydrography=hydrography;
        this.mobileBed=mobileBed;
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
                double distanceSq = distanceSq(edge,worldX,worldZ,t);
                boolean secondary = false;
                double share = 1;
                Braid braid = edge.braid();
                if (braid != null && t > braid.start() && t < braid.end()) {
                    double offset = braid.lateral(t);
                    double separation = Math.abs(edge.lateral(worldX, worldZ) - offset);
                    if (distanceSq > edge.radius * edge.radius && separation <= braid.radius()) {
                        secondary = true;
                        distanceSq = separation * separation;
                    } else if (includeGravelBars && distanceSq > edge.radius * edge.radius
                            && separation < Math.abs(offset) && edge.lateral(worldX, worldZ) / offset < 1.0) {
                        int floor = edge.floorAt(t);
                        bar = new ChannelSample(edge.id(), floor, floor + 1, vx / edge.lengthM(), vz / edge.lengthM(),
                                (edge.sourceFloorY() - edge.targetFloorY()) / edge.lengthM(), window.areas[index],
                                edge.receiver() < 0, window.cargo[index], 0.0, false);
                    }
                    if (Math.abs(offset) > edge.radius + braid.radius()) {
                        double sideShare = braid.radius() / (edge.radius + braid.radius());
                        share = secondary ? sideShare : 1.0 - sideShare;
                    }
                }
                if (distanceSq > edge.radius*edge.radius) {
                    var sheet=window.flood[index];
                    if (sheet==null || !sheet.contains(worldX,worldZ)) continue;
                }
                if (distanceSq>bestDistanceSq) continue;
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
                if (regional && edge.receiver()!=-2 && worldX == edge.targetX() && worldZ == edge.targetZ()) {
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

    // Keep ponded reaches full and drive downhill steps with the head of
    // the connected upstream arm. A vertical cascade uses the falling state.
    int flowLevel(ChannelSample c, int x, int z) {
        if (c.frozen() || c.dischargeShare()==0 || c.waterY()>c.floorY()+1) return 0;
        int feeds=0;
        for (int d=0;d<4;d++) {
            var n=sampleAt(x+NEIGHBOR_X[d],z+NEIGHBOR_Z[d]);
            if (n==null || n.frozen()) continue;
            if (n.waterY()>c.waterY()) return 1;
            if (n.waterY()==c.waterY()) feeds++;
        }
        return feeds==1 ? 1 : 0;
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

    void collectBranches(int x, int z, int size, boolean bars, java.util.Set<Long> points) {
        for (int j=Math.floorDiv(z,NODE_SPACING_M)-1;j<=Math.floorDiv(z+size-1,NODE_SPACING_M)+1;j++) {
            for (int i=Math.floorDiv(x,NODE_SPACING_M)-1;i<=Math.floorDiv(x+size-1,NODE_SPACING_M)+1;i++) {
                var edge=windowForNode(i,j).edges[localIndex(i,j)];
                if (edge==null || edge.braid()==null) continue;
                int x0=Math.max(x,Math.min(edge.sourceX(),edge.targetX())-13);
                int x1=Math.min(x+size-1,Math.max(edge.sourceX(),edge.targetX())+13);
                int z0=Math.max(z,Math.min(edge.sourceZ(),edge.targetZ())-13);
                int z1=Math.min(z+size-1,Math.max(edge.sourceZ(),edge.targetZ())+13);
                for (int pz=z0;pz<=z1;pz++) for (int px=x0;px<=x1;px++) {
                    double t=projection(edge,px,pz);
                    if (t<=edge.braid().start() || t>=edge.braid().end() || Math.abs(edge.lateral(px,pz))>8) continue;
                    var hit=sampleAt(px,pz,true);
                    if (hit!=null && hit.dischargeShare()<1 && (hit.dischargeShare()==0)==bars)
                        points.add(((long)px<<32)|(pz&0xffffffffL));
                }
            }
        }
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
                    window.areas[i], edge.receiver()==-1, window.cargo[i],
                    edge.receiver()==-1 ? null : window.cargo[edge.receiver()==-2 ? i : edge.receiver()]));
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
                Contact head=contacts==null ? null : contacts.at(source.x,source.z);
                if (head!=null && !head.donor()) continue;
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
                    if (contacts!=null && !contacts.at(candidate.x,candidate.z).permeable()) continue;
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
                double radius=head==null ? CHANNEL_RADIUS_M : Math.clamp(
                        Math.sqrt(length)*head.opening()/(1+steepest),1,4);
                Edge edge = new Edge(V6DeterministicHash.hashCoords(seed ^ 0xE06E_64L,
                        minNodeX + x, minNodeZ + z), source.x(), source.z(), target.x(), target.z(),
                        source.terrain().bedrockY() - 2, target.terrain().bedrockY() - 2,
                        receiver, length, new int[(int) Math.ceil(length) + 1], null, null, 0,radius);
                if (proveEdge(edge, samples)) {
                    edges[index] = source.terrain().alluvial() && target.terrain().alluvial()
                            ? branchIfSupported(edge, source, target, samples) : edge;
                    if (mobileBed && source.terrain().alluvial() && target.terrain().alluvial()) {
                        // Try the lower side of the valley first. Neither the main bed nor
                        // its distributary may cross an unsupported bank.
                        double shift = Math.min(3.4,length*0.052);
                        int mx=(edge.sourceX+edge.targetX)>>1, mz=(edge.sourceZ+edge.targetZ)>>1;
                        int dx=(int)Math.round(shift*(edge.sourceZ-edge.targetZ)/length);
                        int dz=(int)Math.round(shift*(edge.targetX-edge.sourceX)/length);
                        int left=sample(mx+dx,mz+dz,samples).bedrockY();
                        int right=sample(mx-dx,mz-dz,samples).bedrockY();
                        double sign=left==right ? ((edge.id&2)==0?1:-1) : (left<right?1:-1);
                        for (int trial=0;trial<4;trial++) {
                            var curve=edge.deflected(sign*shift*(trial<2?1:0.48));
                            sign=-sign;
                            if (!proveEdge(curve,samples)) continue;
                            var split=branchIfSupported(curve,source,target,samples);
                            if (edges[index].braid()!=null && split.braid()==null) continue;
                            edges[index]=split;
                            break;
                        }
                    }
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
        int[] inlets=new int[NODE_COUNT];
        if (mobileBed) {
            for (var edge:edges) if (edge!=null && edge.receiver>=0) inlets[edge.receiver]++;
            for (int i=0;i<edges.length;i++) {
                if (contacts!=null || inlets[i]<2 || edges[i]!=null) continue;
                var start=nodes[paddedIndex(i%NODES_PER_SIDE,i/NODES_PER_SIDE)];
                if (!start.terrain().alluvial()) continue;
                edges[i]=lowerReach(start,edges,i,samples);
                if (edges[i]!=null) proved++;
            }
        }
        var window = new Window(edges, areas, cargo,
                new WindowEvidence(key.x(), key.z(), proved, outlets, rejected, samples[0]));
        if (mobileBed) {
            for (int i=0;i<edges.length;i++) {
                Edge e=edges[i];
                if (e==null || e.cascade!=null) continue;
                boolean junction=e.receiver>=0 && inlets[e.receiver]>=2;
                if (!hydrography && e.receiver!=-2 && !junction && e.braid==null) continue;
                var toe=terrain.at(e.targetX,e.targetZ);
                if (toe.alluvial() || hydrography && toe.corridorEligible()) {
                    double discharge = toe.supply()==null ? Math.max(0,toe.waterBalanceMm())*areas[i]/1000.0 : 0;
                    window.flood[i]=spread(e,junction,discharge,toe.supply());
                }
            }
        }
        return window;
    }

    // Adjacent channels can enter the same coarse low point at a sharp angle.
    // Look beyond the node for a real, lower alluvial bed within the unpartitioned
    // survey. A local end (-2) carries its incoming mix, never a second donor cell.
    private Edge lowerReach(Node start,Edge[] edges,int owner,int[] samples) {
        double dx=0,dz=0;
        for (var incoming:edges) if (incoming!=null && incoming.receiver==owner) {
            dx+=(incoming.targetX-incoming.sourceX)/incoming.lengthM;
            dz+=(incoming.targetZ-incoming.sourceZ)/incoming.lengthM;
        }
        double direction=Math.atan2(dz,dx);
        Edge best=null;
        double score=0;
        for (int turn=0;turn<19;turn++) {
            double theta=direction+(turn%2==0 ? -1:1)*((turn+1)/2)*Math.PI/15;
            for (int length=42;length>=14;length-=7) {
                int x=start.x+(int)Math.round(length*Math.cos(theta));
                int z=start.z+(int)Math.round(length*Math.sin(theta));
                var dest=sample(x,z,samples);
                int drop=start.terrain.bedrockY()-dest.bedrockY();
                double merit=length+Math.min(4,drop)*3-turn;
                if (drop<1 || drop>length*0.22 || !dest.alluvial() || !wetEligible(dest) || merit<=score) continue;
                double span=Math.hypot(x-start.x,z-start.z);
                var e=new Edge(V6DeterministicHash.hashCoords(seed^0xE0CDL,start.x,start.z),start.x,start.z,x,z,
                        start.terrain.bedrockY()-2,dest.bedrockY()-2,-2,span,new int[(int)Math.ceil(span)+1],
                        null,null,Math.copySign(span*0.08,Math.sin(theta-direction)),CHANNEL_RADIUS_M);
                if (proveEdge(e,samples)) { best=e; score=merit; }
            }
        }
        return best;
    }

    private Floodplain spread(Edge e,boolean junction,double annual,AlpineRunoff.Supply supply) {
        double grade = (e.sourceFloorY-e.targetFloorY)/e.lengthM;
        double widthScale = supply==null ? Math.clamp(0.86+0.24*Math.log1p(annual/4000.0)-0.65*grade,0.68,1.45)
                : contacts!=null ? e.radius/(1+grade)*(junction ? Math.sqrt(2) : 1)
                : (junction ? 1.36 : supply==AlpineRunoff.Supply.BROOK ? 0.94 : 1.17)*(grade>0.14 ? 0.82 : 1);
        int x0=Math.min(e.sourceX,e.targetX)-18, z0=Math.min(e.sourceZ,e.targetZ)-18;
        int width=Math.abs(e.targetX-e.sourceX)+37, height=Math.abs(e.targetZ-e.sourceZ)+37;
        var wet=new java.util.BitSet(width*height);
        var seen=new java.util.BitSet(width*height);
        int[] queue=new int[width*height];
        int n=0;
        for (int z=z0;z<z0+height;z++) for (int x=x0;x<x0+width;x++) {
            double t=projection(e,x,z);
            if (distanceSq(e,x,z,t)>e.radius*e.radius) continue;
            int k=(z-z0)*width+x-x0;
            queue[n++]=k;
            seen.set(k);
        }
        for (int cursor=0;cursor<n;cursor++) {
            int x=queue[cursor]%width+x0, z=queue[cursor]/width+z0;
            for (int d=0;d<4;d++) {
                int px=x+NEIGHBOR_X[d], pz=z+NEIGHBOR_Z[d];
                if (px<=x0 || pz<=z0 || px>=x0+width-1 || pz>=z0+height-1) continue;
                int k=(pz-z0)*width+px-x0;
                if (seen.get(k)) continue;
                seen.set(k);
                double t=projection(e,px,pz);
                double side=e.lateral(px,pz);
                if (e.braid!=null && t>e.braid.start && t<e.braid.end
                        && side*e.braid.offset>0 && Math.abs(side)<Math.abs(e.braid.lateral(t))) continue;
                double dist=Math.sqrt(distanceSq(e,px,pz,t));
                double toe=Math.hypot(px-e.targetX,pz-e.targetZ);
                if (dist>9 && (!junction || toe>16)) continue;
                double bars=V6DeterministicHash.gradientNoise2D(seed^0x51E11L,px/13.0,pz/13.0);
                double strand=V6DeterministicHash.gradientNoise2D(seed^0xABC62L,px/5.5,pz/5.5);
                double widthM=2.2+2.0*Math.sin(Math.PI*t)+4.8*bars+1.5*strand;
                if (hydrography) widthM*=widthScale;
                if (dist>Math.max(1.6,widthM) && (!junction || toe>10+8*bars+3*strand)) continue;
                var point=terrain.at(px,pz);
                int head=e.floorAt(t)+1;
                // Bedrock confines the wetted section more strongly than loose drift.
                if (!point.alluvial() && (!hydrography || dist>2.45+bars) || !wetEligible(point) || point.bedrockY()<head
                        || point.bedrockY()-head>1 || point.frozen()) continue;
                for (int b=0;b<4;b++) {
                    int nx=px+NEIGHBOR_X[b], nz=pz+NEIGHBOR_Z[b];
                    head=Math.max(head,e.floorAt(projection(e,nx,nz))+1);
                }
                boolean bank=true;
                for (int b=0;b<4;b++) {
                    if (terrain.at(px+NEIGHBOR_X[b],pz+NEIGHBOR_Z[b]).bedrockY()<head) {
                        bank=false;
                        break;
                    }
                }
                if (!bank) continue;
                wet.set(k);
                queue[n++]=k;
            }
        }
        return new Floodplain(x0,z0,width,height,wet);
    }

    int benchY(int x,int z) {
        int ceiling=Integer.MAX_VALUE;
        int i=Math.floorDiv(x,NODE_SPACING_M),j=Math.floorDiv(z,NODE_SPACING_M);
        for (int a=i-1;a<=i+1;a++) for (int b=j-1;b<=j+1;b++) {
            var e=windowForNode(a,b).edges[localIndex(a,b)];
            if (e==null) continue;
            double t=projection(e,x,z);
            double dist=Math.sqrt(distanceSq(e,x,z,t));
            if (dist>22) continue;
            double rough=V6DeterministicHash.gradientNoise2D(seed^0x123D2L,x/14.0,z/14.0);
            double rise=Math.max(0,dist-5+4*rough);
            ceiling=Math.min(ceiling,e.floorAt(t)+2+(int)Math.floor(0.026*rise*rise));
        }
        return ceiling;
    }

    private boolean proveEdge(Edge edge, int[] samples) {
        int steps = edge.floors().length - 1;
        if (steps > 127) return false;
        int previousFloor = edge.sourceFloorY();
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            double shift=edge.shift(t);
            int x = (int) Math.round(edge.sourceX() + t * (edge.targetX() - edge.sourceX())
                    - shift*(edge.targetZ()-edge.sourceZ())/edge.lengthM());
            int z = (int) Math.round(edge.sourceZ() + t * (edge.targetZ() - edge.sourceZ())
                    + shift*(edge.targetX()-edge.sourceX())/edge.lengthM());
            TerrainPoint point = sample(x, z, samples);
            int floor = Math.min(previousFloor, point.bedrockY() - 2);
            if (!wetEligible(point) || point.bedrockY() - floor > MAX_INCISION_M) return false;
            edge.floors()[i] = floor;
            previousFloor = floor;
        }
        if (edge.floors()[0] != edge.sourceFloorY() || previousFloor != edge.targetFloorY()) return false;
        // Check every voxel of the short channel footprint and its exposed lateral shore.
        int pad=(int)Math.ceil(edge.radius+1.25*Math.abs(edge.bend));
        int minX = Math.min(edge.sourceX(), edge.targetX()) - pad;
        int maxX = Math.max(edge.sourceX(), edge.targetX()) + pad;
        int minZ = Math.min(edge.sourceZ(), edge.targetZ()) - pad;
        int maxZ = Math.max(edge.sourceZ(), edge.targetZ()) + pad;
        for (int z = minZ; z <= maxZ; z++) {
            for (int x = minX; x <= maxX; x++) {
                double t = projection(edge, x, z);
                if (distanceSq(edge, x, z, t) > edge.radius * edge.radius) continue;
                int floor = edge.floorAt(t);
                TerrainPoint point = sample(x, z, samples);
                if (!wetEligible(point) || point.bedrockY() < floor + 1
                        || point.bedrockY() - floor > MAX_INCISION_M) return false;
                int bankHead = regional ? bankHead(edge, null, x, z, floor) : floor + 1;
                for (int neighbor = 0; neighbor < 4; neighbor++) {
                    int nx = x + NEIGHBOR_X[neighbor];
                    int nz = z + NEIGHBOR_Z[neighbor];
                    double nt = projection(edge, nx, nz);
                    if (distanceSq(edge, nx, nz, nt) <= edge.radius * edge.radius) continue;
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
            if (distanceSq(edge, nx, nz, t) <= edge.radius * edge.radius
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
        var evidence=source.terrain().supply();
        if (grade > 0.16 || (evidence==null ? supply<20.0 :
                evidence==AlpineRunoff.Supply.BROOK || !target.terrain().alluvial())) return edge;
        double power = evidence==null ? Math.clamp(supply/480.0,0.0,1.0) : grade<0.08 ? 1 : 0.5;
        double width = 4.0 + (1.0 - grade / 0.16) * (0.5 + power);
        double span = Math.min(0.68, (22.0 + 12.0 * power) / edge.lengthM());
        if (contacts!=null) {
            width=edge.radius*(2+Math.sqrt(power/(1+grade)));
            span=Math.min(0.92,Math.sqrt(width/edge.lengthM())*(1+power));
        }
        int sign = (edge.id() & 1) == 0 ? 1 : -1;
        for (int side = 0; side < 2; side++) {
            var branch = new Braid(0.5 - span / 2, 0.5 + span / 2, sign * width, 1.0 + 0.18 * power);
            if (proveBranch(edge, branch, samples)) return edge.withBraid(branch);
            sign = -sign;
        }
        return edge;
    }

    private boolean proveBranch(Edge edge, Braid branch, int[] samples) {
        int pad=edge.bend()==0 ? 8 : 13;
        int minX = Math.min(edge.sourceX(), edge.targetX()) - pad;
        int maxX = Math.max(edge.sourceX(), edge.targetX()) + pad;
        int minZ = Math.min(edge.sourceZ(), edge.targetZ()) - pad;
        int maxZ = Math.max(edge.sourceZ(), edge.targetZ()) + pad;
        int separateCells = 0;
        for (int z = minZ; z <= maxZ; z++) {
            for (int x = minX; x <= maxX; x++) {
                double t = projection(edge, x, z);
                if (t <= branch.start() || t >= branch.end()
                        || distanceSq(edge, x, z, t) <= edge.radius * edge.radius) continue;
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
                if (Math.abs(branch.lateral(t)) > edge.radius + branch.radius() + 1) separateCells++;
            int bankHead = regional ? bankHead(edge, branch, x, z, floor) : floor + 1;
                for (int i = 0; i < 4; i++) {
                    int nx = x + NEIGHBOR_X[i], nz = z + NEIGHBOR_Z[i];
                    double nt = projection(edge, nx, nz);
                    if (distanceSq(edge, nx, nz, nt) <= edge.radius * edge.radius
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
                while (distanceSq(edge, x, z, projection(edge, x, z)) <= edge.radius * edge.radius) {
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
        return point.corridorEligible() && (point.supply()==null ? point.waterBalanceMm()>0 : point.supply().sustained());
    }

    private static double projection(Edge edge, int x, int z) {
        return Math.clamp(((x - edge.sourceX()) * (double) (edge.targetX() - edge.sourceX())
                + (z - edge.sourceZ()) * (double) (edge.targetZ() - edge.sourceZ()))
                / (edge.lengthM() * edge.lengthM()), 0.0, 1.0);
    }

    private static double distanceSq(Edge edge, int x, int z, double t) {
        double dx = x - edge.sourceX() - t * (edge.targetX() - edge.sourceX());
        double dz = z - edge.sourceZ() - t * (edge.targetZ() - edge.sourceZ());
        if (edge.bend()!=0) {
            double shift=edge.shift(t)/edge.lengthM();
            dx+=shift*(edge.targetZ()-edge.sourceZ());
            dz-=shift*(edge.targetX()-edge.sourceX());
        }
        return dx * dx + dz * dz;
    }

    private static int paddedIndex(int x, int z) { return (z + 1) * PADDED_SIDE + x + 1; }
    private static int localIndex(int x, int z) {
        return Math.floorMod(z, NODES_PER_SIDE) * NODES_PER_SIDE + Math.floorMod(x, NODES_PER_SIDE);
    }
}
