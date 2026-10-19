package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.Modifier;
import java.math.BigInteger;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import static com.geolab.worldgen.natural.SparseConservativeSedimentStratigraphy.*;

/** Actual finite history, not publication or complete visible-chunk evidence. */
public final class CausalConservativePhaseFootprintTest {
    private static long checks;
    private static final long WORK=8_000_000;
    private static final SparseSpatialSedimentStratigraphy.QueryLimits QUERY=new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,WORK);
    private static final SparseSpatialSedimentStratigraphy.IntegrationPolicy POLICY=CausalSpatialJointColumnQueryTest.POLICY;
    public static void main(String[] args) throws Exception {
        var fixture=CausalSedimentStockProjectionTest.actual(CausalSedimentStockTraceTest.declaration());
        var program=fixture.program().conservativeSedimentReconstruction(CausalSedimentStockProjectionTest.limits(WORK)).requireComplete();
        var domain=program.prepareHydraulicDomain(fixture.execution(),new SparseConservativeHydraulicDomain.Limits(4000,10000,8192,WORK)).requireComplete();
        var tree=domain.prepareTopology(new SparseExactHydraulicTopology.Limits(4000,WORK)).requireComplete();var profile=domain.prepareStorageProfile(WORK).requireComplete();
        var pool=SparseConservativeSingleBasinWater.solve(domain,tree,profile,new SparseConservativeSingleBasinWater.Limits(16,WORK)).requireComplete();
        var coarse=SparseConservativeSingleBasinWater.solve(domain,tree,profile,new SparseConservativeSingleBasinWater.Limits(0,WORK)).requireComplete();
        var full=program.prepareFootprint(-64,-64,32,32,QUERY,POLICY).requireComplete();
        var bound=SparseConservativePhaseFootprint.bind(domain,pool,full,WORK).requireComplete();
        var fullSlab=new Slab(-10000,10000);var complete=bound.measureGeometry(List.of(fullSlab),1,WORK).requireComplete();
        var open=complete.slices().getFirst().open();partition(complete.slices().getFirst());
        check(open.lowerWaterM3().equals(domain.storageAt(pool.lowerHeadY(),WORK).requireComplete().volumeM3())
                &&open.upperWaterM3().equals(domain.storageAt(pool.upperHeadY(),WORK).requireComplete().volumeM3()),"whole-support phase endpoints equal independent original domain clipping");
        check(F.of(open.lowerWaterM3()).compareTo(F.of(pool.waterM3()))<0&&F.of(open.upperWaterM3()).compareTo(F.of(pool.waterM3()))>0,"original finite water lies strictly inside actual spatial bounds, not replaced by either endpoint");
        check(!open.exactVolumesProved()&&!open.independentlySpendableEndpoints(),"uncertain volume not falsely made exact or spendable");
        var coarseBound=SparseConservativePhaseFootprint.bind(domain,coarse,full,WORK).requireComplete();
        check(coarseBound.fingerprint().equals(bound.fingerprint())&&!coarseBound.observerFingerprint().equals(bound.observerFingerprint()),"head refinement changes observer, not scientific equilibrium/geometry");
        var coarseOpen=coarseBound.measureGeometry(List.of(fullSlab),1,WORK).requireComplete().slices().getFirst().open();
        check(F.of(open.lowerWaterM3()).compareTo(F.of(coarseOpen.lowerWaterM3()))>=0&&F.of(open.upperWaterM3()).compareTo(F.of(coarseOpen.upperWaterM3()))<=0,"refinement tightens the SAME correlated water/air observation");
        var sourceFailure=bound.measureSedimentSources(List.of(new Slab(-10000,1570)),1,WORK);
        check(sourceFailure.batch().isEmpty()&&sourceFailure.reason().equals("RATIONAL_BITS_EXHAUSTED"),"source bit failure does not publish earlier successful phase geometry or claim a material receipt");
        check(!complete.naturalPhysicalClosureProved()&&!complete.spatialWaterSourcePartitionResolved()&&!complete.globalStockSpent()&&!complete.publicationAuthorized(),"conditional geometry grants no external closure, exact spatial-source allocation, stock or publication authority");
        var footprint=program.prepareFootprint(-46,-48,-45,-47,QUERY,POLICY).requireComplete();
        var binding=SparseConservativePhaseFootprint.bind(domain,pool,footprint,WORK);var small=binding.requireComplete();
        var slabs=slabs();var measured=small.measureSedimentSources(slabs,32,WORK);var batch=measured.requireComplete();
        var source=footprint.measureSlabs(slabs,32,WORK).requireComplete();var geometry=small.measureGeometry(slabs,32,WORK).requireComplete();
        check(batch.slices().getFirst().equals(batch.slices().getLast()),"duplicate requests preserve order but do not authorize duplicate debit");
        F[] sums={F.ZERO,F.ZERO,F.ZERO,F.ZERO,F.ZERO,F.ZERO};int positive=0,positiveWater=0,uncertainWater=0;
        for(int i=0;i<batch.slices().size();i++) {
            var s=batch.slices().get(i);partition(s);
            check(s.sedimentSourcesIntegrated()&&s.sedimentSources().orElseThrow().equals(source.get(i).sediment()),"same original partial-volume source integration, no whole-column shortcut");
            check(s.geometry().equals(geometry.slices().get(i).geometry())&&s.open().equals(geometry.slices().get(i).open()),"source and geometric observers share EXACT contacts, water and air");
            check(s.open().headCorrelationFingerprint().equals(batch.headCorrelationFingerprint())&&batch.headCorrelationFingerprint().equals(pool.observerFingerprint()),"ALL slices and footprints observe one shared implicit head");
            if(!s.geometry().sedimentBulkM3().isZero())positive++;
            if(!s.open().lowerWaterM3().isZero())positiveWater++;
            if(!s.open().exactVolumesProved())uncertainWater++;
            if(i<10)add(sums,s);
        }
        check(positive>0,"actual partial sediment source integration exercised");compareSums(sums,batch.slices().get(10));
        check(positiveWater>0&&uncertainWater>0,"actual spatial query includes positive free water and unresolved partial waterline volumes");
        horizontal(program,domain,pool,small);
        check(SparseConservativePhaseFootprint.bind(domain,pool,footprint,binding.workConsumed()).requireComplete().fingerprint().equals(small.fingerprint()),"exact binding budget");
        var shortBind=SparseConservativePhaseFootprint.bind(domain,pool,footprint,binding.workConsumed()-1);check(shortBind.bound().isEmpty()&&shortBind.reason().equals("WORK_EXHAUSTED"),"late binding refusal atomic");
        budget(small,slabs,false);budget(small,slabs,true);
        var oversized=small.measureGeometry(new AbstractList<Slab>(){public int size(){return 33;}public Slab get(int i){throw new AssertionError("copy before admission");}},32,WORK);
        check(oversized.batch().isEmpty()&&oversized.reason().equals("STRUCTURE_LIMIT")&&oversized.workConsumed()==0,"slab count admitted before iteration/copy");
        var foreignFixture=CausalSedimentStockProjectionTest.actual(CausalSpatialStratigraphyTest.fixture());
        var foreign=foreignFixture.program().conservativeSedimentReconstruction(CausalSedimentStockProjectionTest.limits(WORK)).requireComplete();
        var fd=foreign.prepareHydraulicDomain(foreignFixture.execution(),new SparseConservativeHydraulicDomain.Limits(4000,10000,8192,WORK)).requireComplete();
        check(SparseConservativePhaseFootprint.bind(fd,pool,footprint,WORK).reason().equals("FOREIGN_FINITE_POOL"),"foreign exact pool refused");
        var ff=foreign.prepareFootprint(-46,-48,-45,-47,QUERY,POLICY).requireComplete();
        check(SparseConservativePhaseFootprint.bind(domain,pool,ff,WORK).reason().equals("FOREIGN_STOCK_GEOMETRY"),"another source owner cannot borrow this water approval");
        cancel(()->SparseConservativePhaseFootprint.bind(domain,pool,footprint,WORK));cancel(()->small.measureGeometry(slabs,32,WORK));cancel(()->small.measureSedimentSources(slabs,32,WORK));
        check(small.measureSedimentSources(slabs,32,WORK).requireComplete().equals(batch),"failed/cancelled queries preserve immutable retry");
        try(var executor=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            for(var future:executor.invokeAll(List.<java.util.concurrent.Callable<SparseConservativePhaseFootprint.Batch>>of(()->small.measureGeometry(slabs,32,WORK).requireComplete(),()->small.measureGeometry(slabs,32,WORK).requireComplete())))check(future.get().equals(geometry),"concurrent phase scratch is invocation-local");
        }
        owner(small,Collections.newSetFromMap(new IdentityHashMap<>()));owner(batch,Collections.newSetFromMap(new IdentityHashMap<>()));
        rejects(UnsupportedOperationException.class,()->batch.slices().clear());
        rejects(IllegalArgumentException.class,()->small.measureGeometry(slabs,0,WORK));rejects(IllegalArgumentException.class,()->small.measureGeometry(slabs,32,0));
        cost(small);
        System.out.println("CAUSAL_CONSERVATIVE_PHASE_FOOTPRINT_OK checks="+checks+" actual_finite_history=true same_stock_roof=true independent_full_storage_parity=true positive_source_slabs="+positive+" positive_water_slabs="+positiveWater+" uncertain_water_slabs="+uncertainWater+" vertical_horizontal_partition=true shared_head_correlation=true source_refusal_atomic=true old_routes_unchanged=true exact_spatial_water_stock=false natural_closure=false native=false saved_activation=false publication=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static List<Slab> slabs(){var r=new ArrayList<Slab>();for(int y=1570;y<1580;y++)r.add(new Slab(y,y+1));r.add(new Slab(1570,1580));r.add(r.getFirst());return List.copyOf(r);}
    private static void horizontal(Program p,SparseConservativeHydraulicDomain.Domain domain,SparseConservativeSingleBasinWater.Pool pool,SparseConservativePhaseFootprint.Bound parent) {
        var slab=List.of(new Slab(1570,1580));F[] sums={F.ZERO,F.ZERO,F.ZERO,F.ZERO,F.ZERO,F.ZERO};
        for(double x:new double[]{-46,-45.5})for(double z:new double[]{-48,-47.5}) {
            var f=p.prepareFootprint(x,z,x+.5,z+.5,QUERY,POLICY).requireComplete();
            var s=SparseConservativePhaseFootprint.bind(domain,pool,f,WORK).requireComplete().measureGeometry(slab,1,WORK).requireComplete().slices().getFirst();partition(s);add(sums,s);
        }
        compareSums(sums,parent.measureGeometry(slab,1,WORK).requireComplete().slices().getFirst());
    }
    private static void budget(SparseConservativePhaseFootprint.Bound b,List<Slab> slabs,boolean sources) {
        var measured=sources?b.measureSedimentSources(slabs,32,WORK):b.measureGeometry(slabs,32,WORK);long work=measured.workConsumed();
        check((sources?b.measureSedimentSources(slabs,32,work):b.measureGeometry(slabs,32,work)).requireComplete().equals(measured.requireComplete()),"exact shared all-stage query budget");
        var late=sources?b.measureSedimentSources(slabs,32,work-1):b.measureGeometry(slabs,32,work-1);
        check(late.batch().isEmpty()&&late.reason().equals("WORK_EXHAUSTED"),"last-step failure exposes no successful prefix, including source stage");
    }
    private static void partition(SparseConservativePhaseFootprint.Slice s) {
        var g=s.geometry();var o=s.open();F sub=F.of(g.substrateBulkM3()),sed=F.of(g.sedimentBulkM3()),open=F.of(o.openM3());
        check(sub.n.signum()>=0&&sed.n.signum()>=0&&open.n.signum()>=0&&sub.add(sed).add(open).equals(F.of(g.totalM3())),"exact nonnegative original solid/open partition");
        check(F.of(o.lowerWaterM3()).n.signum()>=0&&F.of(o.lowerWaterM3()).compareTo(F.of(o.upperWaterM3()))<=0&&F.of(o.upperWaterM3()).compareTo(open)<=0,"nonnegative ordered water inside open geometry");
        check(F.of(o.lowerAirM3()).equals(open.sub(F.of(o.upperWaterM3())))&&F.of(o.upperAirM3()).equals(open.sub(F.of(o.lowerWaterM3()))),"water and complementary air bounds share exact anticorrelation");
        check(!s.intactRockSourcesResolved()&&!s.globalStockSpent()&&!s.publicationAuthorized(),"observer not intact rock, spend or publication");
    }
    private static void add(F[] sums,SparseConservativePhaseFootprint.Slice s){var o=s.open();var values=List.of(s.geometry().substrateBulkM3(),s.geometry().sedimentBulkM3(),o.lowerWaterM3(),o.upperWaterM3(),o.lowerAirM3(),o.upperAirM3());for(int i=0;i<sums.length;i++)sums[i]=sums[i].add(F.of(values.get(i)));}
    private static void compareSums(F[] sums,SparseConservativePhaseFootprint.Slice s){F[] expected={F.ZERO,F.ZERO,F.ZERO,F.ZERO,F.ZERO,F.ZERO};add(expected,s);check(Arrays.equals(sums,expected),"disjoint child slabs/rectangles add to parent at the SAME two heads, including air");}
    private static void cost(SparseConservativePhaseFootprint.Bound b) {
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();long[] gn=new long[8],gb=new long[8],sn=new long[8],sb=new long[8];long gw=0,sw=0;var input=slabs().subList(0,10);
        for(int i=-4;i<8;i++)for(int j=0;j<2;j++) {
            boolean source=((i+4+j)&1)==0;long bytes=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();
            var r=source?b.measureSedimentSources(input,10,WORK):b.measureGeometry(input,10,WORK);r.requireComplete();long elapsed=System.nanoTime()-start,allocated=bean.getThreadAllocatedBytes(thread)-bytes;
            if(i>=0)if(source){sn[i]=elapsed;sb[i]=allocated;sw=r.workConsumed();}else{gn[i]=elapsed;gb[i]=allocated;gw=r.workConsumed();}
        }
        System.out.println("CONSERVATIVE_PHASE_FOOTPRINT_ABSOLUTE_COST geometry_ns="+Arrays.toString(gn)+" geometry_thread_bytes="+Arrays.toString(gb)+" source_ns="+Arrays.toString(sn)+" source_thread_bytes="+Arrays.toString(sb)+" geometry_work="+gw+" source_work="+sw+" slabs=10 warmups=4 samples=8 alternating=true footprint_pool_precompiled=true source_integration_in_source_cost=true upstream_history=false finite_solve=false native=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void owner(Object value,Set<Object> seen) throws Exception {
        if(value==null||!seen.add(value))return;if(value instanceof Optional<?> o){owner(o.orElse(null),seen);return;}if(value instanceof Collection<?> c){for(var v:c)owner(v,seen);return;}
        if(value instanceof Map<?,?> m){for(var e:m.entrySet()){owner(e.getKey(),seen);owner(e.getValue(),seen);}return;}
        if(!value.getClass().getName().startsWith("com.geolab."))return;
        check(!Set.of("Program","Domain","FrozenField","Result","StockProgram","Arithmetic","Work","SourceSum","LayerSum","ColumnExpansion").contains(value.getClass().getSimpleName()),"completed bound/receipt retains no history/domain/source-owner/scratch");
        for(var f:value.getClass().getDeclaredFields())if(!Modifier.isStatic(f.getModifiers())){check(Modifier.isFinal(f.getModifiers()),"immutable completed object graph");f.setAccessible(true);owner(f.get(value),seen);}
    }
    private static void cancel(Supplier<?> action){var sites=new AtomicInteger();PlanningCancellation.run(()->{sites.incrementAndGet();return false;},action);for(int at:new int[]{1,Math.max(1,sites.get()/2),Math.max(1,sites.get()-1)}){var count=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->count.incrementAndGet()>=at,action));}}
    private static void rejects(Class<? extends Throwable> type,Runnable action){try{action.run();}catch(Throwable e){check(type.isInstance(e),"expected "+type+" got "+e);return;}throw new AssertionError("expected "+type);}
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    private record F(BigInteger n,BigInteger d) implements Comparable<F> {
        static final F ZERO=new F(BigInteger.ZERO,BigInteger.ONE);
        F {if(d.signum()<0){n=n.negate();d=d.negate();}var g=n.gcd(d);n=n.divide(g);d=d.divide(g);}
        static F of(ExactRational r){return new F(r.numerator(),r.denominator());}
        F add(F b){return new F(n.multiply(b.d).add(b.n.multiply(d)),d.multiply(b.d));}
        F sub(F b){return new F(n.multiply(b.d).subtract(b.n.multiply(d)),d.multiply(b.d));}
        public int compareTo(F b){return n.multiply(b.d).compareTo(b.n.multiply(d));}
    }
}
