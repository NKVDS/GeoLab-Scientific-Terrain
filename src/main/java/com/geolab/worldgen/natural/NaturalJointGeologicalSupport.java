package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;
import static com.geolab.worldgen.natural.NaturalSparseParentPlan.*;

/** Assemble unsolved disjoint square supports BEFORE their shared history.
 * Internal cuts are not walls, independent rain accounts or executed patches.
 * Outer witnesses remain required; this does not discover natural closure. */
public final class NaturalJointGeologicalSupport {
    public static final String MODEL="joint-original-primal-geological-support-v1";
    private NaturalJointGeologicalSupport() { }

    public record Tile(String id,long minX,long minZ,int width,int depth) {
        public Tile {
            if(id==null||id.isBlank()||width<1||depth<1)throw new IllegalArgumentException("Invalid support tile");
            Math.addExact(minX,width);Math.addExact(minZ,depth);
        }
    }
    public record Limits(int maximumTiles,int maximumSquares,int maximumNodes,int maximumSegments,long maximumWork) {
        public Limits {
            if(maximumTiles<1||maximumSquares<1||maximumNodes<5||maximumSegments<1||maximumWork<1)
                throw new IllegalArgumentException("Invalid joint support allowance");
        }
    }
    /** A zero-cotangent primal edge is still a real stream descent opportunity. */
    public record RoutingBoundaryQuery(Identity identity,String sourceFingerprint,String planFingerprint,
                                       NodeKey inside,NodeKey outside,NodeData insideData,NodeData outsideData,int spacingMetres) {
        public RoutingBoundaryQuery {
            Objects.requireNonNull(identity);Objects.requireNonNull(inside);Objects.requireNonNull(outside);
            Objects.requireNonNull(insideData);Objects.requireNonNull(outsideData);
            if(sourceFingerprint==null||sourceFingerprint.isBlank()||planFingerprint==null||planFingerprint.isBlank()
                    ||inside.kind()!=NodeKind.CORNER||outside.kind()!=NodeKind.CORNER||spacingMetres<2
                    ||!adjacent(inside,outside))throw new IllegalArgumentException("Invalid exterior primal routing edge");
        }
        public String fingerprint(){return NaturalDigests.digest(MODEL,"routing-boundary",toString());}
        public String edgeId(){return pair("primal-exterior/",inside.id(),outside.id());}
    }
    public interface Source extends GeologicalSource {
        BoundaryWitness routingBoundary(RoutingBoundaryQuery query);
    }
    public record Gap(String edgeId,NodeKey inside,NodeKey outside,boolean routingOnly,BoundaryKind kind,String reason) { }
    public record Outcome(Optional<Prepared> prepared,String reason,long workConsumed,List<Gap> gaps) {
        public Outcome {prepared=Objects.requireNonNull(prepared);gaps=List.copyOf(gaps);}
        public Prepared requireComplete(){return prepared.orElseThrow(()->new IllegalStateException("UNKNOWN joint support: "+reason));}
    }
    public record Execution(Optional<Executed> value,String reason,long workConsumed) {
        public Executed requireComplete(){return value.orElseThrow(()->new IllegalStateException("UNKNOWN joint history: "+reason));}
    }
    public record Expansion(Outcome outcome,int expansions,List<Tile> supportTiles) {
        public Expansion {Objects.requireNonNull(outcome);supportTiles=List.copyOf(supportTiles);}
    }
    /** Explicit dependency requests, not a fixed halo or automatic approval of
     * unresolved faces. Every retry reassembles UNSOLVED original support. */
    public static Expansion prepareExpanded(Identity identity,Source source,SparseLandscapeEvolution.Plan plan,int spacing,
                                             List<Tile> tiles,Limits limits,int maximumExpansions) {
        if(maximumExpansions<0)throw new IllegalArgumentException("Negative support expansion allowance");
        Objects.requireNonNull(identity);Objects.requireNonNull(source);Objects.requireNonNull(plan);Objects.requireNonNull(tiles);Objects.requireNonNull(limits);
        PlanningCancellation.checkpoint();
        if(tiles.isEmpty()||tiles.size()>limits.maximumTiles())return new Expansion(new Outcome(Optional.empty(),"TILE_LIMIT",1,List.of()),0,List.of());
        var support=new ArrayList<>(tiles);var cache=new TreeMap<NodeKey,NodeData>();String sourceIdentity=source.fingerprint();
        long spent=0;int expanded=0;
        while(true) {
            var outcome=prepare(identity,source,plan,spacing,support,limits,spent,cache,sourceIdentity);spent=outcome.workConsumed();
            if(outcome.prepared().isPresent()||!outcome.reason().equals("BOUNDARY_UNKNOWN"))return new Expansion(outcome,expanded,support);
            var requests=new TreeSet<Square>();var work=new Work(limits.maximumWork());work.used=spent;
            try {
                for(var gap:outcome.gaps()) {
                    work.add(1);if(gap.kind()!=BoundaryKind.EXPAND)continue;
                    if(!gap.routingOnly())requests.add(new Square(gap.outside().x(),gap.outside().z()));
                    else for(int dz=-1;dz<=0;dz++)for(int dx=-1;dx<=0;dx++) {
                        work.add(1);requests.add(new Square(Math.addExact(gap.outside().x(),dx),Math.addExact(gap.outside().z(),dz)));
                    }
                }
                if(requests.isEmpty())return new Expansion(new Outcome(Optional.empty(),outcome.reason(),work.used,outcome.gaps()),expanded,support);
                if(expanded==maximumExpansions)return new Expansion(new Outcome(Optional.empty(),"EXPANSION_LIMIT",work.used,outcome.gaps()),expanded,support);
                for(var t:support)for(long z=t.minZ();z<t.minZ()+t.depth();z++)for(long x=t.minX();x<t.minX()+t.width();x++) {
                    work.add(1);requests.remove(new Square(x,z));
                }
                if(requests.isEmpty())throw new Stop("EXPANSION_WITHOUT_PROGRESS");
                if((long)support.size()+requests.size()>limits.maximumTiles())throw new Stop("TILE_LIMIT");
                for(var s:requests) {
                    work.add(1);String name="expanded-square/"+s.x()+"/"+s.z();
                    while(hasTile(support,name,work)){work.add(1);name="_"+name;}
                    support.add(new Tile(name,s.x(),s.z(),1,1));
                }
                spent=work.used;expanded++;
            }catch(Stop refusal){return new Expansion(new Outcome(Optional.empty(),refusal.reason,work.used,outcome.gaps()),expanded,support);}
            catch(ArithmeticException invalid){return new Expansion(new Outcome(Optional.empty(),"COORDINATE_OR_COUNT_OVERFLOW",work.used,outcome.gaps()),expanded,support);}
        }
    }
    private static boolean hasTile(List<Tile> tiles,String name,Work work){for(var t:tiles){work.add(1);if(t.id().equals(name))return true;}return false;}
    /** Staging owner, NOT an approved spatial program. No Source survives assembly. */
    public static final class Prepared {
        private final SparseLandscapeEvolution.Mesh mesh;
        private final SparseRockModel rock;
        private final List<SparseHistoryReconstruction.Triangle> triangles;
        private final SparseLandscapeEvolution.Plan plan;
        private final long preparationWork,maximumWork;
        private Prepared(SparseLandscapeEvolution.Mesh mesh,SparseRockModel rock,List<SparseHistoryReconstruction.Triangle> triangles,
                         SparseLandscapeEvolution.Plan plan,long used,long maximum) {
            this.mesh=mesh;this.rock=rock;this.triangles=List.copyOf(triangles);this.plan=plan;preparationWork=used;maximumWork=maximum;
        }
        public SparseLandscapeEvolution.Mesh mesh(){return mesh;}
        public SparseRockModel rock(){return rock;}
        public List<SparseHistoryReconstruction.Triangle> triangles(){return triangles;}
        public long preparationWork(){return preparationWork;}
        public boolean naturalPhysicalClosureProved(){return false;}
        public boolean publicationAuthorized(){return false;}
        public Execution execute() {
            return execute(maximumWork-preparationWork);
        }
        /** Additional execution allowance, excluding already charged preparation. */
        public Execution execute(long maximumAdditionalWork) {
            if(maximumAdditionalWork<0)throw new IllegalArgumentException("Negative history execution allowance");
            PlanningCancellation.checkpoint();long remaining=Math.min(maximumWork-preparationWork,maximumAdditionalWork);
            long executionMaximum=preparationWork+remaining;
            if(remaining<1)return new Execution(Optional.empty(),"EVOLUTION_WORK_EXHAUSTED",preparationWork);
            var l=plan.limits();
            var bounded=new SparseLandscapeEvolution.Plan(plan.epochs(),new SparseLandscapeEvolution.Limits(l.maximumNodes(),l.maximumEdges(),l.maximumSteps(),
                    Math.min(l.maximumWork(),remaining),l.maximumStepYears(),l.minimumStepYears(),l.cflFraction(),l.relativeBalanceTolerance()));
            var history=SparseLandscapeEvolution.evolveGeological(mesh,bounded,rock);long work=Math.addExact(preparationWork,history.workConsumed());
            if(history.status()!=SparseLandscapeEvolution.Status.COMPLETE)return new Execution(Optional.empty(),"EVOLUTION_"+history.unknownReason(),work);
            long[] used={work};
            try {
                var frozen=SparseHistoryReconstruction.freezeBudgeted(mesh,bounded,history,triangles,n->{
                    PlanningCancellation.checkpoint();if(n<0||n>executionMaximum-used[0])throw new Stop("RECONSTRUCTION_WORK_EXHAUSTED");used[0]+=n;
                });
                PlanningCancellation.checkpoint();
                if(used[0]>=executionMaximum)return new Execution(Optional.empty(),"SNAPSHOT_WORK_EXHAUSTED",used[0]);
                used[0]++;
                return new Execution(Optional.of(new Executed(history,frozen,bounded)),"NONE",used[0]);
            }catch(Stop refusal){return new Execution(Optional.empty(),refusal.reason,used[0]);}
            catch(IllegalArgumentException invalid){return new Execution(Optional.empty(),"RECONSTRUCTION_INVALID",used[0]);}
        }
    }
    /** Solver/reconstruction staging data; NOT a saved or publishable component. */
    public static final class Executed {
        private final SparseLandscapeEvolution.Result history;
        private final SparseHistoryReconstruction.Frozen reconstruction;
        private final SparseLandscapeEvolution.Plan executedPlan;
        private Executed(SparseLandscapeEvolution.Result history,SparseHistoryReconstruction.Frozen reconstruction,SparseLandscapeEvolution.Plan executedPlan) {
            this.history=history;this.reconstruction=reconstruction;this.executedPlan=executedPlan;
        }
        public SparseLandscapeEvolution.Result history(){return history;}
        public SparseHistoryReconstruction.Frozen reconstruction(){return reconstruction;}
        public SparseLandscapeEvolution.Plan executedPlan(){return executedPlan;}
        public boolean naturalPhysicalClosureProved(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    private record Square(long x,long z) implements Comparable<Square> {
        public int compareTo(Square other){int c=Long.compare(z,other.z);return c==0?Long.compare(x,other.x):c;}
    }
    private static final class Stop extends RuntimeException {final String reason;Stop(String reason){this.reason=reason;}}
    private static final class Work {
        final long maximum;long used;
        Work(long maximum){this.maximum=maximum;}
        void add(long n){PlanningCancellation.checkpoint();if(n<0||n>maximum-used)throw new Stop("WORK_EXHAUSTED");used+=n;}
    }
    public static Outcome prepare(Identity identity,Source source,SparseLandscapeEvolution.Plan plan,int spacing,List<Tile> tiles,Limits limits) {
        return prepare(identity,source,plan,spacing,tiles,limits,0,new TreeMap<>(),null);
    }
    private static Outcome prepare(Identity identity,Source source,SparseLandscapeEvolution.Plan plan,int spacing,List<Tile> tiles,Limits limits,
                                   long priorWork,TreeMap<NodeKey,NodeData> data,String expectedSource) {
        Objects.requireNonNull(identity);Objects.requireNonNull(source);Objects.requireNonNull(plan);Objects.requireNonNull(tiles);Objects.requireNonNull(limits);
        if(spacing<2||spacing>65536)throw new IllegalArgumentException("Invalid joint lattice spacing");
        PlanningCancellation.checkpoint();var work=new Work(limits.maximumWork());work.used=priorWork;var gaps=new ArrayList<Gap>();
        try {
            work.add(1);
            if(tiles.isEmpty()||tiles.size()>limits.maximumTiles())throw new Stop("TILE_LIMIT");
            String sourceFingerprint=source.fingerprint();
            String planFingerprint=plan.fingerprint();
            if(expectedSource!=null&&!expectedSource.equals(sourceFingerprint))throw new Stop("SOURCE_IDENTITY_CHANGED");
            if(!identity.hostFingerprint().equals(source.hostFingerprint())||sourceFingerprint==null||sourceFingerprint.isBlank())
                throw new Stop("FOREIGN_SOURCE");
            long count=0;var ids=new HashSet<String>();
            for(var t:tiles){
                work.add(1);if(!ids.add(t.id()))throw new Stop("DUPLICATE_TILE");
                count=Math.addExact(count,Math.multiplyExact((long)t.width(),t.depth()));
                // Include the exterior stencil; lost half-lattice coordinates
                // must refuse before source calls, never collapse into one node.
                exactCoordinate(Math.subtractExact(t.minX(),1),spacing);
                exactCoordinate(Math.subtractExact(t.minZ(),1),spacing);
                exactCoordinate(Math.addExact(Math.addExact(t.minX(),t.width()),1),spacing);
                exactCoordinate(Math.addExact(Math.addExact(t.minZ(),t.depth()),1),spacing);
            }
            if(count>limits.maximumSquares())throw new Stop("SQUARE_LIMIT");
            int nodeCap=Math.min(limits.maximumNodes(),plan.limits().maximumNodes());
            if(count+4>nodeCap)throw new Stop("NODE_LIMIT");
            if(count+4>limits.maximumSegments())throw new Stop("SEGMENT_LIMIT");
            var squares=new TreeSet<Square>();
            for(var t:tiles)for(long z=t.minZ();z<t.minZ()+t.depth();z++)for(long x=t.minX();x<t.minX()+t.width();x++) {
                work.add(1);if(!squares.add(new Square(x,z)))throw new Stop("OVERLAPPING_SQUARES");
            }
            validateSupport(squares,work,nodeCap,limits.maximumSegments(),plan.limits().maximumEdges());
            var areas=new TreeMap<NodeKey,Double>();var triangles=new ArrayList<SparseHistoryReconstruction.Triangle>();
            var edges=new TreeMap<String,SparseLandscapeEvolution.Edge>();var routes=new TreeMap<String,SparseLandscapeEvolution.RoutingEdge>();
            var keys=new TreeMap<String,NodeKey>();double share=(double)spacing*spacing/12,distance=spacing/Math.sqrt(2);
            for(var s:squares) {
                var k=square(s.x,s.z);
                for(int side=0;side<4;side++) {
                    work.add(1);var a=k[side];var b=k[(side+1)%4];var c=k[4];
                    triangles.add(new SparseHistoryReconstruction.Triangle("triangle/"+s.x+"/"+s.z+"/"+side,a.id(),b.id(),c.id()));
                    for(var node:List.of(a,b,c)){areas.merge(node,share,Double::sum);keys.put(node.id(),node);}
                    if(areas.size()>Math.min(limits.maximumNodes(),plan.limits().maximumNodes()))throw new Stop("NODE_LIMIT");
                    String edge="internal/"+a.id()+"|"+c.id();
                    edges.put(edge,new SparseLandscapeEvolution.Edge(edge,a.id(),c.id(),distance,distance));
                    String route=pair("primal/",a.id(),b.id());routes.putIfAbsent(route,new SparseLandscapeEvolution.RoutingEdge(route,a.id(),b.id(),spacing));
                    if((long)edges.size()+routes.size()>plan.limits().maximumEdges())throw new Stop("EDGE_LIMIT");
                }
            }
            if(areas.size()>limits.maximumSegments())throw new Stop("SEGMENT_LIMIT");
            var nodes=new ArrayList<SparseLandscapeEvolution.Node>();
            for(var entry:areas.entrySet()) {
                work.add(1);var key=entry.getKey();var d=read(source,key,data,work);
                nodes.add(new SparseLandscapeEvolution.Node(key.id(),key.xMetres(spacing),key.zMetres(spacing),entry.getValue(),d.bedrockYMetres(),
                        d.sedimentBulkThicknessMetres(),d.porosity(),d.rainfallMetresPerYear(),d.runoffFraction(),d.parameters()));
            }
            String signature=NaturalDigests.digest(MODEL,identity.fingerprint(),sourceFingerprint,planFingerprint,Integer.toString(spacing),squares.toString());
            String contract=NaturalDigests.digest(MODEL,signature,"whole-history-exterior");
            var ports=new TreeMap<String,SparseLandscapeEvolution.BoundaryPort>();var boundary=new TreeSet<String>();var receipts=new TreeMap<String,BoundaryWitness>();
            for(var node:nodes) {
                var key=keys.get(node.id());if(key.kind()!=NodeKind.CORNER)continue;
                var d=data.get(key);
                for(int dz=-1;dz<=0;dz++)for(int dx=-1;dx<=0;dx++) {
                    long x=Math.addExact(key.x(),dx),z=Math.addExact(key.z(),dz);
                    work.add(1);if(squares.contains(new Square(x,z)))continue;
                    var outside=new NodeKey(x,z,NodeKind.CENTRE);var external=read(source,outside,data,work);
                    var q=new BoundaryQuery(identity,sourceFingerprint,planFingerprint,key,outside,d,external,spacing);
                    work.add(1);var witness=source.boundary(q);
                    port(q.faceId(),q.fingerprint(),key,outside,node,external,witness,false,plan,contract,spacing,ports,boundary,receipts,gaps,work);
                }
                for(var outside:List.of(new NodeKey(Math.subtractExact(key.x(),1),key.z(),NodeKind.CORNER),new NodeKey(Math.addExact(key.x(),1),key.z(),NodeKind.CORNER),
                        new NodeKey(key.x(),Math.subtractExact(key.z(),1),NodeKind.CORNER),new NodeKey(key.x(),Math.addExact(key.z(),1),NodeKind.CORNER))) {
                    work.add(1);if(routes.containsKey(pair("primal/",key.id(),outside.id())))continue;
                    if(areas.containsKey(outside))throw new Stop("MISSING_PRIMAL_EDGE_SUPPORT");
                    var external=read(source,outside,data,work);var q=new RoutingBoundaryQuery(identity,sourceFingerprint,planFingerprint,key,outside,d,external,spacing);
                    work.add(1);var witness=source.routingBoundary(q);
                    port(q.edgeId(),q.fingerprint(),key,outside,node,external,witness,true,plan,contract,spacing,ports,boundary,receipts,gaps,work);
                }
            }
            if(!sourceFingerprint.equals(source.fingerprint())||!identity.hostFingerprint().equals(source.hostFingerprint()))throw new Stop("SOURCE_IDENTITY_CHANGED");
            if(!gaps.isEmpty())return new Outcome(Optional.empty(),"BOUNDARY_UNKNOWN",work.used,gaps);
            work.add(1L+nodes.size()+edges.size()+routes.size()+ports.size()+triangles.size());
            var mesh=new SparseLandscapeEvolution.Mesh(new SparseLandscapeEvolution.Context("joint-support/"+signature,identity.hostFingerprint(),planFingerprint,contract,TallWorldSpec.scientificBareRock()),
                    nodes,List.copyOf(edges.values()),boundary,List.copyOf(ports.values()),"Canonical original disjoint square triangles; shared nodes assembled before history",true,
                    NaturalDigests.digest(MODEL,contract,receipts.toString()),List.copyOf(routes.values()));
            int segments=0;var profiles=new ArrayList<SparseRockModel.Profile>();
            for(var node:mesh.nodes()) {
                work.add(1);long left=limits.maximumWork()-work.used;int allowance=(int)Math.min(left,limits.maximumSegments()-segments);
                if(allowance<1)throw new Stop("SEGMENT_OR_WORK_LIMIT");
                var p=source.rockProfile(node,allowance,work::add);
                if(p==null||!p.nodeId().equals(node.id()))throw new Stop("FOREIGN_PROFILE");
                if(p.segments().size()>allowance)throw new Stop("SEGMENT_OR_WORK_LIMIT");
                work.add(p.segments().size());segments=Math.addExact(segments,p.segments().size());profiles.add(p);
            }
            work.add(1L+nodes.size()+segments+triangles.size());
            var rock=new SparseRockModel(mesh,identity.hostFingerprint(),profiles,limits.maximumSegments());
            if(!sourceFingerprint.equals(source.fingerprint())||!identity.hostFingerprint().equals(source.hostFingerprint()))throw new Stop("SOURCE_IDENTITY_CHANGED");
            return new Outcome(Optional.of(new Prepared(mesh,rock,triangles,plan,work.used,limits.maximumWork())),"NONE",work.used,List.of());
        }catch(Stop refusal){return new Outcome(Optional.empty(),refusal.reason,work.used,gaps);}
        catch(ArithmeticException invalid){return new Outcome(Optional.empty(),"COORDINATE_OR_COUNT_OVERFLOW",work.used,gaps);}
        catch(SourceAllowanceExhausted exhausted){return new Outcome(Optional.empty(),"SOURCE_ALLOWANCE_EXHAUSTED",work.used,gaps);}
        catch(IllegalArgumentException invalid){return new Outcome(Optional.empty(),"INVALID_SOURCE_OR_GEOMETRY",work.used,gaps);}
    }
    private static void port(String id,String fingerprint,NodeKey inside,NodeKey outside,SparseLandscapeEvolution.Node node,NodeData external,
            BoundaryWitness witness,boolean routingOnly,SparseLandscapeEvolution.Plan plan,String contract,int spacing,
            Map<String,SparseLandscapeEvolution.BoundaryPort> ports,Set<String> boundary,Map<String,BoundaryWitness> receipts,List<Gap> gaps,Work work) {
        work.add(1);
        if(witness==null||!witness.queryFingerprint().equals(fingerprint))throw new Stop("FOREIGN_BOUNDARY_WITNESS");
        receipts.put(id,witness);boundary.add(inside.id());
        boolean supported=witness.kind()==BoundaryKind.CERTIFIED_DIVIDE||witness.kind()==BoundaryKind.SUPPORTED_PORT;
        if(!supported||!routingOnly&&!witness.zeroDiffusiveFluxForWholeHistory()
                &&plan.epochs().stream().anyMatch(e->e.processes().contains(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION))) {
            gaps.add(new Gap(id,inside,outside,routingOnly,witness.kind(),witness.evidence()));return;
        }
        var mode=witness.kind()==BoundaryKind.CERTIFIED_DIVIDE?SparseLandscapeEvolution.BoundaryMode.NO_FLUX:SparseLandscapeEvolution.BoundaryMode.SUPPORTED;
        ports.put(id,new SparseLandscapeEvolution.BoundaryPort(id,contract,witness.evidence(),node.endpoint(),
                new SparseLandscapeEvolution.Endpoint(outside.id(),outside.xMetres(spacing),outside.zMetres(spacing)),mode,external.surfaceYMetres(),
                witness.inflowWaterCubicMetresPerSecond(),witness.allowWaterExport(),witness.allowSolidExport(),witness.sourceSolidCubicMetres(),
                witness.sourceDeliveryCubicMetresPerYear(),witness.exportTransportConcentration()));
    }
    private static NodeData read(Source source,NodeKey key,Map<NodeKey,NodeData> cache,Work work) {
        var old=cache.get(key);if(old!=null)return old;work.add(1);
        var value=source.node(key,work::add);if(value==null)throw new Stop("MISSING_NODE");cache.put(key,value);return value;
    }
    private static void exactCoordinate(long lattice,int spacing) {
        long doubled=Math.multiplyExact(Math.addExact(Math.multiplyExact(lattice,2),1),spacing);
        if(doubled < -(1L<<53)||doubled > (1L<<53))throw new Stop("COORDINATE_PRECISION_UNSUPPORTED");
    }
    /** The current reconstruction requires one simple exterior ring. Reject
     * holes/pinches here, before any physical source or expensive history. */
    private static void validateSupport(Set<Square> squares,Work work,int nodeCap,int segmentCap,int edgeCap) {
        var seen=new HashSet<Square>();var queue=new ArrayDeque<Square>();
        var first=squares.iterator().next();seen.add(first);queue.add(first);
        var corners=new HashMap<Square,Integer>();
        for(var s:squares)for(int dz=0;dz<2;dz++)for(int dx=0;dx<2;dx++) {
            work.add(1);corners.merge(new Square(Math.addExact(s.x(),dx),Math.addExact(s.z(),dz)),1<<((1-dz)*2+1-dx),(a,b)->a|b);
            if((long)corners.size()+squares.size()>nodeCap)throw new Stop("NODE_LIMIT");
            if((long)corners.size()+squares.size()>segmentCap)throw new Stop("SEGMENT_LIMIT");
        }
        while(!queue.isEmpty()) {
            var s=queue.remove();
            for(var n:List.of(new Square(s.x()-1,s.z()),new Square(s.x()+1,s.z()),new Square(s.x(),s.z()-1),new Square(s.x(),s.z()+1))) {
                work.add(1);if(squares.contains(n)&&seen.add(n))queue.add(n);
            }
        }
        if(seen.size()!=squares.size())throw new Stop("DISCONNECTED_SQUARE_SUPPORT");
        long edges=0;
        for(var entry:corners.entrySet()) {
            work.add(1);int occupancy=entry.getValue();
            if(occupancy==6||occupancy==9)throw new Stop("NONMANIFOLD_SQUARE_SUPPORT");
            // Count horizontal/vertical primal edges once, at their low endpoint.
            if((occupancy&12)!=0)edges++;
            if((occupancy&10)!=0)edges++;
        }
        if((long)corners.size()-edges+squares.size()!=1)throw new Stop("HOLED_SQUARE_SUPPORT_UNSUPPORTED");
        if(edges+4L*squares.size()>edgeCap)throw new Stop("EDGE_LIMIT");
    }
    private static boolean adjacent(NodeKey a,NodeKey b) {
        return a.x()==b.x()&&(a.z()!=Long.MIN_VALUE&&a.z()-1==b.z()||a.z()!=Long.MAX_VALUE&&a.z()+1==b.z())
                ||a.z()==b.z()&&(a.x()!=Long.MIN_VALUE&&a.x()-1==b.x()||a.x()!=Long.MAX_VALUE&&a.x()+1==b.x());
    }
    private static String pair(String prefix,String a,String b){return a.compareTo(b)<0?prefix+a+"|"+b:prefix+b+"|"+a;}
    private static NodeKey[] square(long x,long z) {
        long nextX=Math.addExact(x,1),nextZ=Math.addExact(z,1);
        return new NodeKey[]{new NodeKey(x,z,NodeKind.CORNER),new NodeKey(nextX,z,NodeKind.CORNER),new NodeKey(nextX,nextZ,NodeKind.CORNER),
                new NodeKey(x,nextZ,NodeKind.CORNER),new NodeKey(x,z,NodeKind.CENTRE)};
    }
}
