package com.geolab.worldgen.natural;

import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongConsumer;
import static com.geolab.worldgen.natural.NaturalSparseParentPlan.*;
import static com.geolab.worldgen.natural.NaturalJointGeologicalSupport.*;

/** Finite laboratory exterior, never certification of a natural evolving divide. */
public final class NaturalJointGeologicalSupportTest {
    private static final int SPACING=16;
    private static final long WORK=2_000_000;
    private static final String HOST="joint-geological-laboratory-host";
    private static final Identity ID=new Identity(73,MODEL,"joint-test-recipe",HOST,1);
    private static final List<Tile> SPLIT=List.of(new Tile("left",0,0,2,2),new Tile("right",2,0,2,2));
    private static final List<Tile> WHOLE=List.of(new Tile("whole",0,0,4,2));
    private static final GeologicalMaterial ROCK=new GeologicalMaterial("joint-rock",GeologicalMaterial.Lithology.MUDSTONE,"laboratory",
            new GeologicalMaterial.Properties(2650,.2,1e-10,.5,.2,"lab"),new GeologicalMaterial.Structure(0,1,0,false,.0002,"lab"),"none");
    private static long checks;

    public static void main(String[] args) throws Exception {
        var fixture=new Fixture();var prepared=prepare(fixture,SPLIT,limits(WORK)).requireComplete();
        var execution=prepared.execute();var value=execution.requireComplete();
        check(value.history().status()==SparseLandscapeEvolution.Status.COMPLETE,"actual joint history completes");
        var whole=prepare(new Fixture(),WHOLE,limits(WORK)).requireComplete();
        same(prepared,whole);same(value,whole.execute().requireComplete());
        var reversed=prepare(new Fixture(),List.of(new Tile("renamed-b",2,0,2,2),new Tile("renamed-a",0,0,2,2)),limits(WORK)).requireComplete();
        same(prepared,reversed);same(value,reversed.execute().requireComplete());
        geometryOracle(prepared);
        physicalChecks(prepared,value,fixture);
        spatialStocks(value);
        refusalChecks();
        budgets(prepared,value,execution.workConsumed());
        nonrectangular();
        expansion();
        cancellationAndConcurrency(prepared,value);
        owner(prepared,Collections.newSetFromMap(new IdentityHashMap<>()));
        owner(value,Collections.newSetFromMap(new IdentityHashMap<>()));
        System.out.println("NATURAL_JOINT_GEOLOGICAL_SUPPORT_OK checks="+checks+" nodes="+prepared.mesh().nodes().size()
                +" triangles="+prepared.triangles().size()+" steps="+value.history().acceptedSteps()+" work="+execution.workConsumed()
                +" independent_triangle_cotangent_oracle=true cross_cut_transport=true one_rain_account=true natural_closure=false publication=false"
                +" component_archive_dispatch=false native=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static SparseLandscapeEvolution.Plan plan() {
        return new SparseLandscapeEvolution.Plan(List.of(
                new SparseLandscapeEvolution.Epoch("first",2,1,Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION,SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION)),
                new SparseLandscapeEvolution.Epoch("second",3,.6,Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION,SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION))),
                new SparseLandscapeEvolution.Limits(1000,8000,1000,1_000_000,.5,1e-8,.2,1e-8));
    }
    private static NaturalJointGeologicalSupport.Limits limits(long work){return new NaturalJointGeologicalSupport.Limits(20,100,1000,2000,work);}
    private static Outcome prepare(Fixture source,List<Tile> tiles,NaturalJointGeologicalSupport.Limits limits) {
        return NaturalJointGeologicalSupport.prepare(ID,source,plan(),SPACING,tiles,limits);
    }
    private static class Fixture implements NaturalJointGeologicalSupport.Source {
        final Map<NodeKey,Integer> reads=new TreeMap<>();
        final List<BoundaryQuery> boundaries=new ArrayList<>();
        final List<RoutingBoundaryQuery> routing=new ArrayList<>();
        int profiles;
        public String fingerprint(){return "joint-geological-laboratory-source";}
        public String hostFingerprint(){return HOST;}
        public NodeData node(NodeKey key,LongConsumer work) {
            reads.merge(key,1,Integer::sum);work.accept(1);
            return data(key);
        }
        static NodeData data(NodeKey key) {
            return new NodeData(100-.25*key.xMetres(SPACING)+.02*key.zMetres(SPACING),0,.3,1,.8,
                    new SparseLandscapeEvolution.Parameters(.15,.5,key.xMetres(SPACING)==24?0:.02,0));
        }
        public BoundaryWitness boundary(BoundaryQuery q){boundaries.add(q);return BoundaryWitness.divide(q,"Prescribed whole-history laboratory wall, not a natural divide");}
        public BoundaryWitness routingBoundary(RoutingBoundaryQuery q){routing.add(q);return witness(q.fingerprint(),BoundaryKind.CERTIFIED_DIVIDE,true);}
        public SparseRockModel.Profile rockProfile(SparseLandscapeEvolution.Node node,int cap,LongConsumer work) {
            profiles++;work.accept(1);return new SparseRockModel.Profile(node.id(),List.of(new SparseRockModel.Segment(-1000,node.bedrockYMetres(),ROCK)));
        }
    }
    private static BoundaryWitness witness(String query,BoundaryKind kind,boolean diffusion) {
        return new BoundaryWitness(kind,query,"Explicit finite laboratory exterior",diffusion,0,false,false,0,0,0);
    }
    private static void same(Prepared a,Prepared b) {
        check(a.mesh().equals(b.mesh())&&a.mesh().fingerprint().equals(b.mesh().fingerprint()),"same physical union independent of tile partition/names/order");
        check(a.triangles().equals(b.triangles())&&a.rock().fingerprint().equals(b.rock().fingerprint()),"same original triangles, areas and geological source identity");
    }
    private static void same(Executed a,Executed b) {
        var x=a.history();var y=b.history();
        check(x.fingerprint().equals(y.fingerprint()),"stable full history fingerprint");
        check(x.nodes().equals(y.nodes())&&x.initialNodes().equals(y.initialNodes())&&x.history().equals(y.history()),"all joint initial/final/epoch states exact");
        check(x.transfers().equals(y.transfers())&&x.waterTransfers().equals(y.waterTransfers())&&x.geologicalWithdrawals().equals(y.geologicalWithdrawals()),"actual transfer/source records exact");
        check(x.solidBalance().equals(y.solidBalance())&&x.waterBalance().equals(y.waterBalance()),"same complete solid/water ledgers");
        check(a.reconstruction().fingerprint().equals(b.reconstruction().fingerprint()),"same conservative reconstructed geometry");
    }
    private static void physicalChecks(Prepared prepared,Executed value,Fixture fixture) {
        var mesh=prepared.mesh();var result=value.history();
        check(mesh.nodes().size()==23&&mesh.edges().size()==32&&mesh.routingOnlyEdges().size()==22,"original 4x2-square physical support, not duplicate tile nodes");
        close(mesh.nodes().stream().mapToDouble(SparseLandscapeEvolution.Node::areaSquareMetres).sum(),8.*SPACING*SPACING,"one disjoint support area");
        var cut=mesh.nodes().stream().filter(n->n.xMetres()==32&&n.zMetres()==16).findFirst().orElseThrow();
        close(cut.areaSquareMetres(),2.*SPACING*SPACING/3,"former-cut corner regains its complete four-square control area");
        var owned=new HashSet<String>();mesh.nodes().forEach(n->owned.add(n.id()));
        check(fixture.boundaries.stream().noneMatch(q->owned.contains(q.outside().id()))&&fixture.routing.stream().noneMatch(q->owned.contains(q.outside().id())),"internal cuts make no exterior callback");
        check(fixture.boundaries.size()==mesh.ports().stream().filter(p->p.id().startsWith("face/")).count(),"only missing diffusion faces obtain receipts");
        check(!fixture.routing.isEmpty()&&fixture.routing.size()==mesh.ports().stream().filter(p->p.id().startsWith("primal-exterior/")).count(),"missing cardinal primal exits also require receipts");
        check(fixture.reads.values().stream().allMatch(n->n==1)&&fixture.profiles==mesh.nodes().size(),"each physical node/profile is sampled once per preparation");
        check(result.history().size()==2&&result.acceptedSteps()>2,"positive multi-epoch/substep physical evolution");
        check(result.solidBalance().detachedBedrockCubicMetres()>0&&result.solidBalance().depositedCubicMetres()>0,"real incision and deposition, not a no-op union");
        check(result.solidBalance().hillslopeTransferredCubicMetres()>0,"newly detached sediment actually diffuses in later steps");
        var positions=new HashMap<String,Double>();mesh.nodes().forEach(n->positions.put(n.id(),n.xMetres()));
        check(result.transfers().stream().anyMatch(t->t.kind()==SparseLandscapeEvolution.TransferKind.STREAM_TRANSPORT
                &&positions.getOrDefault(t.fromId(),Double.NaN)<32&&positions.getOrDefault(t.toId(),Double.NaN)>=32&&t.solidCubicMetres()>0),"material reaches former cut from the left");
        check(result.transfers().stream().anyMatch(t->t.kind()==SparseLandscapeEvolution.TransferKind.STREAM_TRANSPORT
                &&positions.getOrDefault(t.fromId(),Double.NaN)<=32&&positions.getOrDefault(t.toId(),Double.NaN)>32&&t.solidCubicMetres()>0),"material crosses former cut into right support");
        close(result.waterBalance().rainfallCubicMetres(),8.*SPACING*SPACING*(2+3*.6),"rain is charged once over restored shared areas");
        close(result.waterBalance().residualCubicMetres(),0,"joint water ledger");
        close(result.solidBalance().residualCubicMetres(),0,"joint solid ledger");
        close(value.reconstruction().finalSolidVolumeCubicMetres(),result.solidBalance().finalSedimentCubicMetres(),"reconstruction integrates actual joint stock");
        check(!prepared.naturalPhysicalClosureProved()&&!prepared.publicationAuthorized()&&!value.naturalPhysicalClosureProved()&&!value.publicationAuthorized(),"laboratory exterior never authorizes natural world publication");
    }
    private static void spatialStocks(Executed joint) {
        var stock=SparseSedimentStratigraphy.compileStocks(joint.history(),joint.executedPlan(),new SparseSedimentStratigraphy.Limits(1000,10000,2000,WORK)).requireComplete();
        var result=SparseSpatialSedimentStratigraphy.compileJointStocks(joint,stock,new SparseSpatialSedimentStratigraphy.Limits(1000,10000,100000,WORK));
        var spatial=result.requireComplete();
        var projected=spatial.reconstructConservativeStocks(stock,new SparseSedimentStockProjection.Limits(1000,1000,10000,100000,8192,WORK)).requireComplete();
        check(projected.naturalPhysicalClosureProved()==false&&projected.publicationAuthorized()==false,"joint stock integration is not a publication certificate");
        var other=prepare(new Fixture(),List.of(new Tile("other",0,0,3,2)),limits(WORK)).requireComplete().execute().requireComplete();
        var foreign=SparseSpatialSedimentStratigraphy.compileJointStocks(other,stock,new SparseSpatialSedimentStratigraphy.Limits(1000,10000,100000,WORK));
        check(foreign.value().isEmpty()&&foreign.reason().equals("FOREIGN_OR_INCOMPLETE")&&foreign.workConsumed()==0,"foreign stock history refuses before spatial compilation");
        for(long cap:new long[]{result.workConsumed(),result.workConsumed()-1}) {
            var again=SparseSpatialSedimentStratigraphy.compileJointStocks(joint,stock,new SparseSpatialSedimentStratigraphy.Limits(1000,10000,100000,cap));
            check(again.value().isPresent()==(cap==result.workConsumed())&&again.workConsumed()<=cap,"joint spatial compilation exact/one-short cap");
            if(again.value().isPresent())check(again.requireComplete().fingerprint().equals(spatial.fingerprint()),"tight cap changes no stock source or spatial program");
        }
        check(Arrays.stream(Executed.class.getDeclaredConstructors()).allMatch(c->Modifier.isPrivate(c.getModifiers())),"joint history/reconstruction cannot be assembled by outside callers");
    }
    private record XY(double x,double z) { }
    private static String pair(String a,String b){return a.compareTo(b)<0?a+"|"+b:b+"|"+a;}
    /** Independent monolithic triangle geometry: assemble basis areas and
     * half-cotangents, not production square shares or edge constructors. */
    private static void geometryOracle(Prepared prepared) {
        var xy=new TreeMap<String,XY>();var areas=new HashMap<String,Double>();
        var conductance=new TreeMap<String,Double>();var primal=new TreeSet<String>();
        var triangles=new ArrayList<SparseHistoryReconstruction.Triangle>();
        for(int z=0;z<2;z++)for(int x=0;x<4;x++) {
            String[] ids={new NodeKey(x,z,NodeKind.CORNER).id(),new NodeKey(x+1,z,NodeKind.CORNER).id(),
                    new NodeKey(x+1,z+1,NodeKind.CORNER).id(),new NodeKey(x,z+1,NodeKind.CORNER).id(),new NodeKey(x,z,NodeKind.CENTRE).id()};
            XY[] p={new XY(x*16,z*16),new XY((x+1)*16,z*16),new XY((x+1)*16,(z+1)*16),new XY(x*16,(z+1)*16),new XY(x*16+8,z*16+8)};
            for(int i=0;i<5;i++)xy.put(ids[i],p[i]);
            for(int side=0;side<4;side++) {
                int[] v={side,(side+1)%4,4};
                triangles.add(new SparseHistoryReconstruction.Triangle("triangle/"+x+"/"+z+"/"+side,ids[v[0]],ids[v[1]],ids[v[2]]));
                double determinant=(p[v[1]].x-p[v[0]].x)*(p[v[2]].z-p[v[0]].z)-(p[v[1]].z-p[v[0]].z)*(p[v[2]].x-p[v[0]].x);
                for(int i:v)areas.merge(ids[i],determinant/6,Double::sum);
                for(int i=0;i<3;i++) {
                    int a=v[i],b=v[(i+1)%3],op=v[(i+2)%3];
                    double ax=p[a].x-p[op].x,az=p[a].z-p[op].z,bx=p[b].x-p[op].x,bz=p[b].z-p[op].z;
                    String edge=pair(ids[a],ids[b]);primal.add(edge);
                    conductance.merge(edge,(ax*bx+az*bz)/Math.abs(ax*bz-az*bx)/2,Double::sum);
                }
            }
        }
        check(triangles.equals(prepared.triangles()),"independent original monolithic triangles exact");
        var actualPrimal=new TreeSet<String>();var diff=new HashMap<String,SparseLandscapeEvolution.Edge>();
        prepared.mesh().edges().forEach(e->{actualPrimal.add(pair(e.a(),e.b()));diff.put(pair(e.a(),e.b()),e);});
        prepared.mesh().routingOnlyEdges().forEach(e->actualPrimal.add(pair(e.a(),e.b())));
        check(primal.equals(actualPrimal),"every and only original triangle edge is a stream descent opportunity");
        for(var n:prepared.mesh().nodes()) {
            close(n.areaSquareMetres(),areas.get(n.id()),"independent barycentric area");
            check(xy.get(n.id()).equals(new XY(n.xMetres(),n.zMetres())),"independent physical node coordinates");
        }
        for(var entry:conductance.entrySet()) {
            var face=diff.get(entry.getKey());
            if(entry.getValue()==0)check(face==null,"zero-cotangent cardinal edge is not artificial diffusion");
            else {check(face!=null,"every positive cotangent has a diffusion face");close(face.faceWidthMetres()/face.distanceMetres(),entry.getValue(),"independent cotangent conductance");}
        }
        // Execute an independently assembled whole-domain mesh, with the same
        // explicit exterior receipts but no production tile assembly.
        var m=prepared.mesh();var ns=new ArrayList<SparseLandscapeEvolution.Node>();
        for(var e:xy.entrySet()) {
            var p=e.getValue();double bed=100-.25*p.x+.02*p.z;
            ns.add(new SparseLandscapeEvolution.Node(e.getKey(),p.x,p.z,areas.get(e.getKey()),bed,0,.3,1,.8,new SparseLandscapeEvolution.Parameters(.15,.5,p.x==24?0:.02,0)));
        }
        var es=new ArrayList<SparseLandscapeEvolution.Edge>();var rs=new ArrayList<SparseLandscapeEvolution.RoutingEdge>();
        for(var e:conductance.entrySet()) {
            String[] ids=e.getKey().split("\\|");var a=xy.get(ids[0]);var b=xy.get(ids[1]);double distance=Math.hypot(a.x-b.x,a.z-b.z);
            if(e.getValue()>0)es.add(new SparseLandscapeEvolution.Edge("internal/"+ids[1]+"|"+ids[0],ids[0],ids[1],distance,distance*e.getValue()));
            else rs.add(new SparseLandscapeEvolution.RoutingEdge("primal/"+e.getKey(),ids[0],ids[1],distance));
        }
        var oracle=new SparseLandscapeEvolution.Mesh(m.context(),ns,es,m.boundaryNodeIds(),m.ports(),m.disjointAreaEvidence(),true,m.completeBoundaryEvidence(),rs);
        var profiles=ns.stream().map(n->new SparseRockModel.Profile(n.id(),List.of(new SparseRockModel.Segment(-1000,n.bedrockYMetres(),ROCK)))).toList();
        var history=SparseLandscapeEvolution.evolveGeological(oracle,plan(),new SparseRockModel(oracle,HOST,profiles,2000));
        history.requireComplete();var actual=prepared.execute().requireComplete().history();
        System.out.println("JOINT_MONOLITHIC_ORACLE actual_steps="+actual.acceptedSteps()+" oracle_steps="+history.acceptedSteps()
                +" actual_transfers="+actual.transfers().size()+" oracle_transfers="+history.transfers().size()+" independent_distances=Math.hypot");
        check(actual.acceptedSteps()==history.acceptedSteps(),"independent whole-mesh execution step cardinality");
        var actualTransfers=aggregate(actual);var oracleTransfers=aggregate(history);
        var keys=new TreeSet<>(actualTransfers.keySet());keys.addAll(oracleTransfers.keySet());
        for(String key:keys)close(actualTransfers.getOrDefault(key,0.),oracleTransfers.getOrDefault(key,0.),"independent complete transfer account "+key);
        for(var n:actual.nodes()) {
            var expected=history.node(n.id());close(n.bedrockYMetres(),expected.bedrockYMetres(),"independent whole-history bedrock");
            close(n.sedimentSolidCubicMetres(),expected.sedimentSolidCubicMetres(),"independent whole-history sediment");
            close(n.retainedRunoffCubicMetres(),expected.retainedRunoffCubicMetres(),"independent whole-history stored runoff");
        }
    }
    private static Map<String,Double> aggregate(SparseLandscapeEvolution.Result result) {
        var account=new TreeMap<String,Double>();
        for(var t:result.transfers())account.merge(t.epochId()+"/"+t.kind()+"/"+t.fromId()+"->"+t.toId(),t.solidCubicMetres(),Double::sum);
        return account;
    }
    private static void unknown(Outcome o,String reason){check(o.prepared().isEmpty()&&o.reason().equals(reason),"expected refusal "+reason+", got "+o.reason());}
    private static void refusalChecks() {
        unknown(prepare(new Fixture(){public BoundaryWitness boundary(BoundaryQuery q){return BoundaryWitness.unknown(q,"Whole-history support absent");}},SPLIT,limits(WORK)),"BOUNDARY_UNKNOWN");
        var cardinal=prepare(new Fixture(){public BoundaryWitness routingBoundary(RoutingBoundaryQuery q){return witness(q.fingerprint(),BoundaryKind.UNKNOWN,false);}},SPLIT,limits(WORK));
        unknown(cardinal,"BOUNDARY_UNKNOWN");check(!cardinal.gaps().isEmpty()&&cardinal.gaps().stream().allMatch(Gap::routingOnly),"zero-cotangent exterior unknown is not ignored");
        unknown(prepare(new Fixture(){public BoundaryWitness boundary(BoundaryQuery q){return BoundaryWitness.expand(q,"Need adjacent evolving domain");}},SPLIT,limits(WORK)),"BOUNDARY_UNKNOWN");
        unknown(prepare(new Fixture(){public BoundaryWitness boundary(BoundaryQuery q){return witness(q.fingerprint(),BoundaryKind.SUPPORTED_PORT,false);}},SPLIT,limits(WORK)),"BOUNDARY_UNKNOWN");
        unknown(prepare(new Fixture(){public BoundaryWitness boundary(BoundaryQuery q){return witness("stale",BoundaryKind.CERTIFIED_DIVIDE,true);}},SPLIT,limits(WORK)),"FOREIGN_BOUNDARY_WITNESS");
        unknown(prepare(new Fixture(){public BoundaryWitness routingBoundary(RoutingBoundaryQuery q){return witness("stale",BoundaryKind.CERTIFIED_DIVIDE,true);}},SPLIT,limits(WORK)),"FOREIGN_BOUNDARY_WITNESS");
        unknown(prepare(new Fixture(){public NodeData node(NodeKey k,LongConsumer w){return null;}},SPLIT,limits(WORK)),"MISSING_NODE");
        unknown(prepare(new Fixture(){public NodeData node(NodeKey k,LongConsumer w){throw new SourceAllowanceExhausted("bounded source refused");}},SPLIT,limits(WORK)),"SOURCE_ALLOWANCE_EXHAUSTED");
        unknown(prepare(new Fixture(){public SparseRockModel.Profile rockProfile(SparseLandscapeEvolution.Node n,int c,LongConsumer w){return null;}},SPLIT,limits(WORK)),"FOREIGN_PROFILE");
        unknown(prepare(new Fixture(){public SparseRockModel.Profile rockProfile(SparseLandscapeEvolution.Node n,int c,LongConsumer w){return new SparseRockModel.Profile(n.id(),List.of(new SparseRockModel.Segment(-1000,n.bedrockYMetres()-1,ROCK)));}},SPLIT,limits(WORK)),"INVALID_SOURCE_OR_GEOMETRY");
        unknown(prepare(new Fixture(){public String hostFingerprint(){return "foreign";}},SPLIT,limits(WORK)),"FOREIGN_SOURCE");
        var mutation=new Fixture(){int calls;public String fingerprint(){return ++calls==1?super.fingerprint():"changed";}};
        unknown(prepare(mutation,SPLIT,limits(WORK)),"SOURCE_IDENTITY_CHANGED");
        unknown(prepare(new Fixture(),List.of(SPLIT.getFirst(),SPLIT.getFirst()),limits(WORK)),"DUPLICATE_TILE");
        unknown(prepare(new Fixture(),List.of(new Tile("a",0,0,2,2),new Tile("b",1,1,1,1)),limits(WORK)),"OVERLAPPING_SQUARES");
        unknown(prepare(new Fixture(),List.of(new Tile("a",0,0,1,1),new Tile("b",3,0,1,1)),limits(WORK)),"DISCONNECTED_SQUARE_SUPPORT");
        unknown(prepare(new Fixture(),List.of(new Tile("a",0,0,1,1),new Tile("b",1,1,1,1)),limits(WORK)),"DISCONNECTED_SQUARE_SUPPORT");
        for(long coordinate:new long[]{Long.MIN_VALUE,Long.MAX_VALUE-3,1L<<52,-(1L<<52)}) {
            var source=new Fixture();var o=prepare(source,List.of(new Tile("extreme",coordinate,0,2,2)),limits(WORK));
            check(o.prepared().isEmpty()&&(o.reason().equals("COORDINATE_OR_COUNT_OVERFLOW")||o.reason().equals("COORDINATE_PRECISION_UNSUPPORTED")),"extreme coordinates refuse rather than hang/collapse");
            check(source.reads.isEmpty(),"coordinate admission before physical callbacks");
        }
        for(var cap:List.of(new NaturalJointGeologicalSupport.Limits(1,100,1000,2000,WORK),new NaturalJointGeologicalSupport.Limits(20,7,1000,2000,WORK),
                new NaturalJointGeologicalSupport.Limits(20,100,5,2000,WORK),new NaturalJointGeologicalSupport.Limits(20,100,1000,22,WORK))) {
            var source=new Fixture();check(prepare(source,SPLIT,cap).prepared().isEmpty()&&source.reads.isEmpty(),"structural admission precedes physical source callbacks");
        }
    }
    private static void budgets(Prepared baseline,Executed expected,long total) {
        for(long budget:new long[]{1,baseline.preparationWork()-1,baseline.preparationWork(),total-1,total}) {
            var outcome=prepare(new Fixture(),SPLIT,limits(budget));
            check(outcome.workConsumed()<=budget,"preparation stays within shared cap");
            if(outcome.prepared().isEmpty()){check(budget<baseline.preparationWork(),"preparation refuses only before baseline preparation count");continue;}
            var execution=outcome.requireComplete().execute();check(execution.workConsumed()<=budget,"evolution/reconstruction stay within shared cap");
            check(execution.value().isPresent()==(budget==total),"exact/one-short total allowance, no budget reset or partial result");
            if(execution.value().isPresent()) {
                var actual=execution.requireComplete().history();
                check(actual.nodes().equals(expected.history().nodes())&&actual.transfers().equals(expected.history().transfers()),"tight admission changes no executed physical values");
                check(execution.workConsumed()==total,"all successful stages and snapshot charged");
            }
        }
    }
    private static void nonrectangular() {
        var shape=List.of(new Tile("bottom",0,0,2,1),new Tile("top-left",0,1,1,1));
        var p=prepare(new Fixture(),shape,limits(WORK)).requireComplete();var e=p.execute().requireComplete();
        close(p.mesh().nodes().stream().mapToDouble(SparseLandscapeEvolution.Node::areaSquareMetres).sum(),3.*SPACING*SPACING,"nonconvex support retains only its original squares");
        rejects(IllegalArgumentException.class,()->e.reconstruction().finalField().sample(24,24),"no fill/extrapolation across missing concave support");
        var ring=List.of(new Tile("bottom",0,0,3,1),new Tile("top",0,2,3,1),new Tile("left",0,1,1,1),new Tile("right",2,1,1,1));
        var source=new Fixture();unknown(prepare(source,ring,limits(WORK)),"HOLED_SQUARE_SUPPORT_UNSUPPORTED");check(source.reads.isEmpty(),"unsupported reconstruction holes refuse before evolution/source");
        var pinch=List.of(new Tile("a",0,0,2,1),new Tile("b",0,1,1,2),new Tile("c",1,2,2,1),new Tile("d",2,1,1,1));
        unknown(prepare(new Fixture(),pinch,limits(WORK)),"NONMANIFOLD_SQUARE_SUPPORT");
    }
    private static class ExpandingFixture extends Fixture {
        public BoundaryWitness boundary(BoundaryQuery q) {
            if(q.outside().x()==-1&&q.outside().z()==0)return BoundaryWitness.expand(q,"Original neighbouring square required by evolving history");
            return super.boundary(q);
        }
    }
    private static Expansion expand(Fixture source,long work,int rounds) {
        return NaturalJointGeologicalSupport.prepareExpanded(ID,source,plan(),SPACING,WHOLE,limits(work),rounds);
    }
    private static void expansion() {
        var source=new ExpandingFixture();var grown=expand(source,WORK,2);
        check(grown.expansions()==1&&grown.supportTiles().size()==2,"explicit missing-square dependency expands once");
        var p=grown.outcome().requireComplete();var execution=p.execute();var value=execution.requireComplete();
        check(source.reads.values().stream().allMatch(n->n==1),"expansion samples each admitted physical fact only once across retries");
        check(source.profiles==p.mesh().nodes().size(),"no independently executed/profiling intermediate histories");
        check(grown.outcome().workConsumed()>prepare(new ExpandingFixture(),grown.supportTiles(),limits(WORK)).workConsumed(),"failed envelope work stays charged");
        var direct=prepare(new ExpandingFixture(),grown.supportTiles(),limits(WORK)).requireComplete();
        same(p,direct);same(value,direct.execute().requireComplete());
        var stopped=expand(new ExpandingFixture(),WORK,0);unknown(stopped.outcome(),"EXPANSION_LIMIT");check(stopped.expansions()==0,"zero expansion allowance never runs partial history");
        for(long budget:new long[]{grown.outcome().workConsumed()-1,execution.workConsumed()-1,execution.workConsumed()}) {
            var retry=expand(new ExpandingFixture(),budget,2);check(retry.outcome().workConsumed()<=budget,"growth cannot reset its total allowance");
            if(retry.outcome().prepared().isPresent())check(retry.outcome().requireComplete().execute().value().isPresent()==(budget==execution.workConsumed()),"expanded execution exact/one-short total cap");
            else check(budget<grown.outcome().workConsumed(),"expanded preparation exact admission");
        }
        var unknown=new Fixture(){public BoundaryWitness boundary(BoundaryQuery q){return BoundaryWitness.unknown(q,"Not a request or closed exterior");}};
        var unresolved=expand(unknown,WORK,2);unknown(unresolved.outcome(),"BOUNDARY_UNKNOWN");check(unresolved.expansions()==0,"UNKNOWN is not an invented expansion or wall");
        var changed=new ExpandingFixture(){int calls;public String fingerprint(){return ++calls<4?super.fingerprint():"new-exterior-source";}};
        unknown(expand(changed,WORK,2).outcome(),"SOURCE_IDENTITY_CHANGED");
        var routing=new Fixture(){public BoundaryWitness routingBoundary(RoutingBoundaryQuery q){
            if(q.outside().x()==-1&&q.outside().z()==0)return witness(q.fingerprint(),BoundaryKind.EXPAND,false);
            return super.routingBoundary(q);
        }};
        var star=expand(routing,WORK,2);var starPrepared=star.outcome().requireComplete();
        check(star.expansions()==1&&star.supportTiles().size()==5,"routing dependency restores the exterior node's original four-square star");
        starPrepared.execute().requireComplete();
        close(starPrepared.mesh().nodes().stream().mapToDouble(SparseLandscapeEvolution.Node::areaSquareMetres).sum(),12.*SPACING*SPACING,"full original star control areas, no fabricated line-only append");
        var seen=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->seen.incrementAndGet()>60,
                ()->expand(new ExpandingFixture(),WORK,2)),"growth cancellation shares preparation checkpoints");
    }
    private static void cancellationAndConcurrency(Prepared p,Executed expected) throws Exception {
        var checkpoints=new AtomicInteger();PlanningCancellation.run(()->{checkpoints.incrementAndGet();return false;},()->prepare(new Fixture(),SPLIT,limits(WORK)).requireComplete().execute().requireComplete());
        for(int divisor:new int[]{4,2}) {
            var seen=new AtomicInteger();int cutoff=checkpoints.get()/divisor;
            rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->seen.incrementAndGet()>cutoff,
                    ()->prepare(new Fixture(),SPLIT,limits(WORK)).requireComplete().execute().requireComplete()),"mid-chain cancellation propagates");
        }
        same(expected,p.execute().requireComplete());
        try(var executor=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            for(var future:executor.invokeAll(List.<java.util.concurrent.Callable<Executed>>of(()->p.execute().requireComplete(),()->p.execute().requireComplete())))same(expected,future.get());
        }
    }
    private static void owner(Object value,Set<Object> seen) throws Exception {
        if(value==null||!seen.add(value))return;
        check(!(value instanceof NaturalJointGeologicalSupport.Source),"prepared/executed owners retain no source/exterior callback");
        if(value instanceof Map<?,?> map){for(var e:map.entrySet()){owner(e.getKey(),seen);owner(e.getValue(),seen);}return;}
        if(value instanceof Iterable<?> list){for(var e:list)owner(e,seen);return;}
        if(value instanceof Optional<?> optional){if(optional.isPresent())owner(optional.orElseThrow(),seen);return;}
        if(value.getClass().isEnum()||!value.getClass().getName().startsWith("com.geolab."))return;
        for(var field:value.getClass().getDeclaredFields())if(!Modifier.isStatic(field.getModifiers())&&!field.getType().isPrimitive()) {field.setAccessible(true);owner(field.get(value),seen);}
    }
    private static void close(double a,double b,String label){check(Double.isFinite(a)&&Double.isFinite(b)&&Math.abs(a-b)<=1e-9*Math.max(1,Math.max(Math.abs(a),Math.abs(b))),label+": "+a+" vs "+b);}
    private static void check(boolean ok,String label){checks++;if(!ok)throw new AssertionError(label);}
    private static void rejects(Class<? extends Throwable> type,Runnable action,String label){try{action.run();throw new AssertionError(label);}catch(Throwable t){if(!type.isInstance(t))throw t;checks++;}}
}
