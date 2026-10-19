package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.Modifier;
import java.math.BigInteger;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** Full-support source stocks, distinct from any native/spatial debit claim. */
public final class CausalSedimentStockProjectionTest {
    private static long checks;
    private static final long WORK=8_000_000;
    private static final CausalWetCompiler.Exterior LAB=new CausalWetCompiler.Exterior() {
        public String fingerprint(){return "stock-projection-finite-laboratory-v1";}
        public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q){return NaturalSparseParentPlan.BoundaryWitness.divide(q,"Finite lab, not natural physical closure");}
    };
    static SparseSedimentStockProjection.Limits limits(long work){return new SparseSedimentStockProjection.Limits(4000,1000,10000,200000,8192,work);}
    record Fixture(CausalRockComponentCompiler.Program program,SparseLandscapeEvolution.Result execution) { }
    static Fixture actual(CausalRockEvolutionCompiler.Declaration d) {
        var prepared=CausalRockComponentCompiler.prepareSpatialStock(CausalRockComponentCompiler.Manifest.from(d,Optional.empty()),d.output(),LAB,
                new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,WORK));
        return new Fixture(CausalRockComponentCompiler.finish(prepared,List.of()).requireComplete(),prepared.parent().evolution());
    }
    public static void main(String[] args) throws Exception {
        var fixture=actual(CausalSedimentStockTraceTest.declaration());var p=fixture.program;
        analytic(fixture);var outcome=p.sedimentStockProjection(limits(WORK));var projection=outcome.requireComplete();
        validateActual(p,projection);
        var conservation=p.conservedSedimentStockProjection(limits(WORK));
        check(conservation.conserved().isEmpty()&&conservation.reason().equals("NONCONSERVATIVE_STOCK_PROJECTION"),"actual nonzero local residual cannot acquire a conservation seal");
        check(conservation.workConsumed()==outcome.workConsumed()+1,"conservation shares audit allowance and charges final admission");
        cancel(()->p.conservedSedimentStockProjection(limits(WORK)));
        check(snapshot(p.sedimentStockProjection(limits(outcome.workConsumed())).requireComplete()).equals(snapshot(projection)),"exact total projection budget");
        var shortWork=p.sedimentStockProjection(limits(outcome.workConsumed()-1));
        check(shortWork.projection().isEmpty()&&shortWork.reason().equals("WORK_EXHAUSTED"),"late total-work failure exposes no partial source ledger");
        cancel(()->p.sedimentStockProjection(limits(WORK)));
        check(snapshot(p.sedimentStockProjection(limits(WORK)).requireComplete()).equals(snapshot(projection)),"deterministic retry after cancelled projection");
        owner(projection,Collections.newSetFromMap(new IdentityHashMap<>()));
        rejects(UnsupportedOperationException.class,()->projection.nodeAreas().clear());rejects(UnsupportedOperationException.class,()->projection.nodeSources().clear());
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var jobs=List.<java.util.concurrent.Callable<String>>of(()->snapshot(p.sedimentStockProjection(limits(WORK)).requireComplete()),()->snapshot(p.sedimentStockProjection(limits(WORK)).requireComplete()));
            for(var future:pool.invokeAll(jobs))check(future.get().equals(snapshot(projection)),"whole-support scratch is invocation-local");
        }
        negatives(p);cost(p);
        System.out.println("CAUSAL_SEDIMENT_STOCK_PROJECTION_OK checks="+checks+" nodes="+projection.nodeAreas().size()+" source_nodes="+projection.nodeSources().size()+" event_sources="+projection.sources().size()
                +" exact_node_stocks="+projection.exactNodeStocksPreserved()+" exact_event_source_stocks="+projection.exactEventSourceStocksPreserved()+" no_tolerance_applied=true residuals_not_credit=true global_stock_spent=false native=false publication=false complete_visible_chunks_per_second=UNMEASURED");
    }
    static String snapshot(SparseSedimentStockProjection.Projection p){return p.fingerprint()+":"+p.nodeAreas()+":"+p.nodeSources()+":"+p.sources()+":"+p.solidM3()+":"+p.massKg()+":"+p.exactNodeStocksPreserved()+":"+p.exactEventSourceStocksPreserved();}
    static void validateActual(CausalRockComponentCompiler.Program p,SparseSedimentStockProjection.Projection projection) {
        var stock=p.sedimentStocks().orElseThrow();var spatial=p.spatialSedimentStratigraphy().orElseThrow();
        check(projection.spatialProgramFingerprint().equals(spatial.fingerprint())&&projection.stockProgramFingerprint().equals(stock.fingerprint()),"both private source owners bound");
        check(!projection.globalStockSpent()&&!projection.naturalPhysicalClosureProved()&&!projection.nativeRepresentationResolved()&&!projection.publicationAuthorized(),"whole-support accounting not natural or native authority");
        var full=spatial.certifiedFootprintSlicesReducedArithmeticGeometry(-64,-64,32,32,List.of(new SparseSpatialSedimentStratigraphy.VerticalSlab(-1e6,1e6)),
                new SparseSpatialSedimentStratigraphy.SliceBatchLimits(1,new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,WORK)),CausalSpatialJointColumnQueryTest.POLICY).requireComplete().slices().getFirst().sources();
        int positive=0,negative=0,conversion=0,support=0;F solid=F.ZERO,mass=F.ZERO;
        for(var node:projection.nodeSources()) {
            var c=stock.columns().get(node.nodeId());var arrival=node.event();
            var layer=c.layers().stream().filter(v->v.arrival().epoch().equals(arrival.epoch())&&v.arrival().step()==arrival.step()&&v.arrival().kind()==arrival.kind()).findFirst().orElseThrow();
            var source=layer.components().stream().filter(v->v.id().equals(node.sourceId())).findFirst().orElseThrow();
            check(F.of(node.solidM3().stock()).equals(F.of(source.solidM3()))&&F.of(node.massKg().stock()).equals(F.of(source.massKg())),"each stock independently matches original accepted-history component");
            validate(node.solidM3());validate(node.massKg());
            int sign=node.solidM3().totalResidual().numerator().signum();if(sign>0)positive++;if(sign<0)negative++;
            if(!node.solidM3().arealConversionResidual().isZero())conversion++;if(!node.solidM3().geometricSupportResidual().isZero())support++;
            solid=solid.add(F.of(node.solidM3().projected()));mass=mass.add(F.of(node.massKg().projected()));
        }
        check(solid.equals(F.of(projection.solidM3().projected()))&&mass.equals(F.of(projection.massKg().projected())),"independent exact sum of all node stocks");
        encloses(full.solidM3(),solid);encloses(full.massKg(),mass);
        for(var source:projection.sources()) {
            validate(source.solidM3());validate(source.massKg());
            var layer=full.layers().stream().filter(v->v.event().equals(source.event())).findFirst().orElseThrow();
            var actual=layer.sources().stream().filter(v->v.id().equals(source.sourceId())).findFirst().orElseThrow();
            encloses(actual.solidM3(),F.of(source.solidM3().projected()));encloses(actual.massKg(),F.of(source.massKg().projected()));
        }
        validate(projection.solidM3());validate(projection.massKg());
        check(!projection.nodeSources().isEmpty()&&projection.sources().stream().map(v->v.sourceRock().properties().grainDensityKgM3()).distinct().count()>1,"actual multi-epoch mixed-density, not zero-stock control");
        System.out.println("SOURCE_STOCK_PROJECTION_ACTUAL positive_node_solid_residuals="+positive+" negative_node_solid_residuals="+negative+" conversion_nodes="+conversion+" support_nodes="+support
                +" solid_total="+projection.solidM3()+" mass_total="+projection.massKg()+" stock_ledger_solid="+stock.ledger().sedimentSolidM3()+" native=false");
    }
    private static void validate(SparseSedimentStockProjection.Balance b){check(F.of(b.projected()).sub(F.of(b.stock())).equals(F.of(b.totalResidual())),"independent exact projected-minus-stock identity");
        check(F.of(b.arealConversionResidual()).add(F.of(b.geometricSupportResidual())).equals(F.of(b.totalResidual())),"independent exact conversion-plus-support identity");}
    private static void encloses(SparseSpatialSedimentStratigraphy.Enclosure b,F value){check(F.of(b.lower()).compareTo(value)<=0&&F.of(b.upper()).compareTo(value)>=0,"independent whole-slab original-PL integral encloses exact stock projection");}
    private static Object read(Object o,String field) throws Exception {var f=o.getClass().getDeclaredField(field);f.setAccessible(true);return f.get(o);}
    record Synthetic(SparseSpatialSedimentStratigraphy.Program spatial,SparseSedimentStratigraphy.StockProgram stock) { }
    private static Synthetic synthetic(Fixture real,double area,boolean tiny,boolean conflict) throws Exception {
        return synthetic(real,area,tiny,conflict,false);
    }
    static Synthetic synthetic(Fixture real,double area,boolean tiny,boolean conflict,boolean exactSupport) throws Exception {
        var base=CausalSpatialStratigraphyTest.analyticProgram(0,0,false,false);var columns=new TreeMap<String,Object>();var stocks=new TreeMap<String,SparseSedimentStratigraphy.StockColumn>();
        String prefix="com.geolab.worldgen.natural.SparseSpatialSedimentStratigraphy$";
        for(var entry:((Map<String,?>)read(base,"columns")).entrySet()) {
            double nodeArea=exactSupport?(entry.getKey().equals("v0")||entry.getKey().equals("v2")?1:.5):area;
            var layers=new ArrayList<Object>();var stockLayers=new ArrayList<SparseSedimentStratigraphy.StockLayer>();
            for(var layer:(List<?>)read(entry.getValue(),"layers")) {
                var event=(SparseSpatialSedimentStratigraphy.Event)read(layer,"event");var sources=new ArrayList<SparseSpatialSedimentStratigraphy.ArealSource>();var components=new ArrayList<SparseSedimentStratigraphy.Component>();
                for(var source:(List<SparseSpatialSedimentStratigraphy.ArealSource>)read(layer,"sources")) {
                    double solid=tiny?Double.MIN_VALUE:source.solidMetres(),mass=tiny?Double.MIN_VALUE:source.massKgPerSquareMetre();
                    var rock=conflict&&entry.getKey().equals("v3")&&source.id().equals("a")?CausalSpatialStratigraphyTest.analyticRock("foreign",2500):source.sourceRock();
                    components.add(new SparseSedimentStratigraphy.Component(source.id(),rock,solid,mass));
                    sources.add(new SparseSpatialSedimentStratigraphy.ArealSource(source.id(),rock,solid/nodeArea,mass/nodeArea));
                }
                layers.add(CausalSpatialStratigraphyTest.synthetic(prefix+"NodeLayer",event,read(layer,"bulkMetres"),sources));
                stockLayers.add(new SparseSedimentStratigraphy.StockLayer(new SparseSedimentStratigraphy.Arrival(event.epoch(),event.step(),event.firstAcceptedTransfer(),event.kind()),components));
            }
            double bed=(double)read(entry.getValue(),"bedrockY");columns.put(entry.getKey(),CausalSpatialStratigraphyTest.synthetic(prefix+"NodeColumn",nodeArea,bed,layers));
            stocks.put(entry.getKey(),new SparseSedimentStratigraphy.StockColumn(entry.getKey(),nodeArea,.5,bed,16,stockLayers));
        }
        var realStock=real.program.sedimentStocks().orElseThrow();
        var stock=(SparseSedimentStratigraphy.StockProgram)CausalSpatialStratigraphyTest.synthetic("com.geolab.worldgen.natural.SparseSedimentStratigraphy$StockProgram",real.execution,stocks,Map.of(),Map.of(),realStock.ledger(),realStock.sourceInventoryEvidence());
        Object field=read(base,"field");
        if(exactSupport) {
            var vertices=new TreeMap<String,Object>();
            for(int i=0;i<4;i++)vertices.put("v"+i,CausalSpatialStratigraphyTest.synthetic("com.geolab.worldgen.natural.SparseHistoryReconstruction$Vertex",
                    "v"+i,i==1||i==2?3d:0d,i>=2?1d:0d,10d,6d,3d,0d,0d));
            field=CausalSpatialStratigraphyTest.synthetic("com.geolab.worldgen.natural.SparseHistoryReconstruction$FrozenField",
                    List.of(new SparseHistoryReconstruction.Triangle("a","v0","v1","v2"),new SparseHistoryReconstruction.Triangle("b","v0","v2","v3")),vertices,"synthetic-exact-basis-area");
        }
        var spatial=(SparseSpatialSedimentStratigraphy.Program)CausalSpatialStratigraphyTest.synthetic(prefix+"Program",field,stock.fingerprint(),columns,1e-8,SparseSpatialSedimentStratigraphy.STOCK_EXECUTOR);
        return new Synthetic(spatial,stock);
    }
    private static void analytic(Fixture real) throws Exception {
        var fixture=synthetic(real,1,false,false);var p=fixture.spatial.auditStockProjection(fixture.stock,limits(WORK)).requireComplete();
        for(var node:p.nodeAreas()) {
            var expected=F.of(node.nodeId().equals("v0")||node.nodeId().equals("v2")?4:2).div(F.of(3));
            check(F.of(node.basisIntegralM2()).equals(expected),"independent two-triangle barycentric basis integrals 4/3 or2/3");
        }
        check(p.solidM3().totalResidual().isZero()&&p.massKg().totalResidual().isZero()&&p.exactEventSourceStocksPreserved()&&!p.exactNodeStocksPreserved(),"zero global/source residual cannot hide opposite local source reweighting");
        var cancelledLocal=fixture.spatial.conserveStockProjection(fixture.stock,limits(WORK));
        check(cancelledLocal.conserved().isEmpty()&&cancelledLocal.reason().equals("NONCONSERVATIVE_STOCK_PROJECTION"),"event/source cancellation cannot bypass local conservation gate");
        var exact=synthetic(real,1,false,false,true);var exactAudit=exact.spatial.auditStockProjection(exact.stock,limits(WORK));
        var admitted=exact.spatial.conserveStockProjection(exact.stock,limits(WORK));var seal=admitted.requireComplete();
        check(seal.projection().exactNodeStocksPreserved()&&seal.projection().exactEventSourceStocksPreserved()&&!seal.projection().nodeSources().isEmpty(),"positive exact-basis stock control acquires local conservation seal");
        check(!seal.globalStockSpent()&&!seal.nativeRepresentationResolved()&&!seal.publicationAuthorized(),"local seal has no native or global spending authority");
        owner(seal,Collections.newSetFromMap(new IdentityHashMap<>()));
        long exactWork=admitted.workConsumed();
        check(exactWork==exactAudit.workConsumed()+1&&exact.spatial.conserveStockProjection(exact.stock,limits(exactWork)).conserved().isPresent(),"exact conservation allowance includes final seal");
        var oneShort=exact.spatial.conserveStockProjection(exact.stock,limits(exactWork-1));
        check(oneShort.conserved().isEmpty()&&oneShort.reason().equals("WORK_EXHAUSTED"),"completed positive audit withheld when final seal has no work allowance");
        cancel(()->exact.spatial.conserveStockProjection(exact.stock,limits(WORK)));
        check(snapshot(exact.spatial.conserveStockProjection(exact.stock,limits(WORK)).requireComplete().projection()).equals(snapshot(seal.projection())),"conservation retry preserves immutable complete projection");
        var conversion=synthetic(real,3,false,false);var r=conversion.spatial.auditStockProjection(conversion.stock,limits(WORK)).requireComplete();
        check(r.nodeSources().stream().anyMatch(n->!n.solidM3().arealConversionResidual().isZero()),"binary area division residual observed independently of geometric support error");
        for(var n:r.nodeSources()){validate(n.solidM3());validate(n.massKg());}
        var tiny=synthetic(real,1,true,false);var cap=tiny.spatial.auditStockProjection(tiny.stock,new SparseSedimentStockProjection.Limits(4000,1000,10000,200000,128,WORK));
        check(cap.projection().isEmpty()&&cap.reason().equals("RATIONAL_BITS_EXHAUSTED"),"subnormal stock retained or refused by exact bit cap, never deleted");
        var bad=synthetic(real,1,false,true);var failure=bad.spatial.auditStockProjection(bad.stock,limits(WORK));
        check(failure.projection().isEmpty()&&failure.reason().equals("SOURCE_STOCK_IDENTITY_MISMATCH"),"late conflicting same-ID material withholds all earlier valid sources");
        System.out.println("SOURCE_STOCK_PROJECTION_ANALYTIC_OK exact_basis_area=true signed_zero_not_node_closure=true conversion_and_support_separated=true synthetic_kernel=true accepted_history=false native=false");
    }
    private static void negatives(CausalRockComponentCompiler.Program p) {
        for(var cap:List.of(new SparseSedimentStockProjection.Limits(1,1000,10000,200000,8192,WORK),new SparseSedimentStockProjection.Limits(4000,1,10000,200000,8192,WORK),
                new SparseSedimentStockProjection.Limits(4000,1000,1,200000,8192,WORK),new SparseSedimentStockProjection.Limits(4000,1000,10000,1,8192,WORK))) {
            var out=p.sedimentStockProjection(cap);check(out.projection().isEmpty()&&out.reason().contains("LIMIT"),"structural admission cap refuses whole projection");
        }
        var foreign=actual(CausalSpatialStratigraphyTest.fixture()).program;
        var mismatch=p.spatialSedimentStratigraphy().orElseThrow().auditStockProjection(foreign.sedimentStocks().orElseThrow(),limits(WORK));
        check(mismatch.projection().isEmpty()&&mismatch.reason().equals("FOREIGN_STOCK_TRACE")&&mismatch.workConsumed()==0,"foreign private source program cannot debit another stock");
        var foreignSeal=p.spatialSedimentStratigraphy().orElseThrow().conserveStockProjection(foreign.sedimentStocks().orElseThrow(),limits(WORK));
        check(foreignSeal.conserved().isEmpty()&&foreignSeal.reason().equals("FOREIGN_STOCK_TRACE")&&foreignSeal.workConsumed()==0,"foreign trace cannot acquire conservation seal");
        var d=CausalSpatialStratigraphyTest.fixture();var old=CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepareSurfaceStratified(CausalRockComponentCompiler.Manifest.from(d,Optional.empty()),d.output(),LAB,
                new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK)),List.of()).requireComplete();
        var absent=old.sedimentStockProjection(limits(WORK));check(absent.projection().isEmpty()&&absent.reason().equals("SPATIAL_STOCK_CAPABILITY_UNAVAILABLE")&&absent.workConsumed()==0,"absent stock capability does no work and has no fallback");
        var absentSeal=old.conservedSedimentStockProjection(limits(WORK));check(absentSeal.conserved().isEmpty()&&absentSeal.reason().equals("SPATIAL_STOCK_CAPABILITY_UNAVAILABLE")&&absentSeal.workConsumed()==0,"absent conservation capability never executes another source route");
    }
    private static void cost(CausalRockComponentCompiler.Program p) {
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();long[] ns=new long[8],bytes=new long[8];long work=0;
        for(int i=-4;i<8;i++) {
            long b=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();var out=p.sedimentStockProjection(limits(WORK));var v=out.requireComplete();long elapsed=System.nanoTime()-start,allocated=bean.getThreadAllocatedBytes(thread)-b;
            check(!v.nodeSources().isEmpty(),"cost includes positive whole-support source stocks");if(i>=0){ns[i]=elapsed;bytes[i]=allocated;work=out.workConsumed();}
        }
        System.out.println("SOURCE_STOCK_PROJECTION_ABSOLUTE_COST elapsed_ns="+Arrays.toString(ns)+" current_thread_bytes="+Arrays.toString(bytes)+" work="+work+" warmups=4 samples=8 full_support=true upstream_history=false source_slabs=false native=false client=false retained_heap=UNMEASURED speedup=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void owner(Object o,Set<Object> seen) throws Exception {
        if(o==null||!seen.add(o))return;if(o instanceof Collection<?> c){for(var v:c)owner(v,seen);return;}
        if(!o.getClass().getName().startsWith("com.geolab."))return;
        check(!Set.of("Program","FrozenField","StockProgram","Amount","SourceSum","Arithmetic","Work").contains(o.getClass().getSimpleName()),"projection owns only immutable completed accounting");
        for(var f:o.getClass().getDeclaredFields())if(!Modifier.isStatic(f.getModifiers())){check(Modifier.isFinal(f.getModifiers()),"immutable projection fields");f.setAccessible(true);owner(f.get(o),seen);}
    }
    private static void cancel(Supplier<?> action){var count=new AtomicInteger();PlanningCancellation.run(()->{count.incrementAndGet();return false;},action);
        for(int at:new int[]{1,Math.max(1,count.get()/2),Math.max(1,count.get()-1)}){var calls=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->calls.incrementAndGet()>=at,action));}}
    private static void rejects(Class<? extends Throwable> type,Runnable action){try{action.run();}catch(Throwable e){check(type.isInstance(e),"expected "+type+" got "+e);return;}throw new AssertionError("expected "+type);}
    private static void check(boolean value,String why){checks++;if(!value)throw new AssertionError(why);}
    /** Independent small rational oracle, no production arithmetic calls. */
    private record F(BigInteger n,BigInteger d) implements Comparable<F> {
        static final F ZERO=of(0);
        F {if(d.signum()<0){n=n.negate();d=d.negate();}var g=n.gcd(d);n=n.divide(g);d=d.divide(g);}
        static F of(long n){return new F(BigInteger.valueOf(n),BigInteger.ONE);}
        static F of(ExactRational n){return new F(n.numerator(),n.denominator());}
        static F of(double v){long bits=Double.doubleToRawLongBits(v);int e=(int)((bits>>>52)&2047);long s=bits&0xfffffffffffffL;if(e!=0)s|=1L<<52;
            int power=e==0?-1074:e-1075;BigInteger n=BigInteger.valueOf(s);if(bits<0)n=n.negate();return power>=0?new F(n.shiftLeft(power),BigInteger.ONE):new F(n,BigInteger.ONE.shiftLeft(-power));}
        F add(F b){return new F(n.multiply(b.d).add(b.n.multiply(d)),d.multiply(b.d));}
        F sub(F b){return new F(n.multiply(b.d).subtract(b.n.multiply(d)),d.multiply(b.d));}
        F div(F b){return new F(n.multiply(b.d),d.multiply(b.n));}
        public int compareTo(F b){return n.multiply(b.d).compareTo(b.n.multiply(d));}
    }
}
