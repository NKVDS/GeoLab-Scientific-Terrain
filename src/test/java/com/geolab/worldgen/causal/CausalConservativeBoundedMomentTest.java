package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.math.BigInteger;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import static com.geolab.worldgen.natural.SparseConservativeSedimentStratigraphy.*;
import static com.geolab.worldgen.natural.SparseSpatialSedimentStratigraphy.Enclosure;

/** Actual finite-history query integration, NOT natural closure or publication. */
public final class CausalConservativeBoundedMomentTest {
    private static long checks;
    private static boolean shared;
    private static volatile String consumed;
    private static final long WORK=8_000_000;
    private static final SparseSpatialSedimentStratigraphy.QueryLimits QUERY=new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,WORK);
    private static final SparseSpatialSedimentStratigraphy.IntegrationPolicy POLICY=CausalSpatialJointColumnQueryTest.POLICY;
    public static void main(String[] args) throws Exception {
        shared=args.length>0&&args[0].equals("shared");
        var fixture=CausalSedimentStockProjectionTest.actual(CausalSedimentStockTraceTest.declaration());
        var program=fixture.program().conservativeSedimentReconstruction(CausalSedimentStockProjectionTest.limits(WORK)).requireComplete();
        var full=program.prepareFootprint(-64,-64,32,32,QUERY,POLICY).requireComplete();
        var partial=List.of(new Slab(-10000,1570));
        var old=full.measureSlabs(partial,1,WORK);
        check(old.slices().isEmpty()&&old.reason().equals("RATIONAL_BITS_EXHAUSTED")&&old.workConsumed()==898756,"original executor/refusal/work remain unchanged");
        var outcome=query(full,partial,1,WORK);var result=outcome.requireComplete();
        var value=result.getFirst();var geometry=full.measureContactSlabs(partial,1,WORK).requireComplete().getFirst();
        geometry(value,geometry);widths(value);
        check(value.sediment().sources().queryModel().equals(shared?SHARED_MARGINAL_QUERY:BOUNDED_MOMENT_QUERY),"distinct numerical observer identity, no old receipt rebranding");
        var split=List.of(new Slab(-10000,1570),new Slab(1570,10000),new Slab(-10000,10000));
        var splitOutcome=query(full,split,3,WORK);var pieces=splitOutcome.requireComplete();
        var lateBatch=query(full,split,3,splitOutcome.workConsumed()-1);
        check(lateBatch.slices().isEmpty()&&lateBatch.reason().equals("WORK_EXHAUSTED"),"late multi-slab refusal withholds completed earlier slices");
        check(F.of(pieces.get(0).sediment().bulkM3()).add(F.of(pieces.get(1).sediment().bulkM3())).equals(F.of(pieces.get(2).sediment().bulkM3())),"exact partial geometry partitions whole source support");
        enclose(pieces.get(2).sediment().sources().solidM3(),F.of(program.solidStockM3()));
        enclose(pieces.get(2).sediment().sources().massKg(),F.of(program.massStockKg()));
        var stocks=new TreeMap<String,F[]>();
        for(var column:program.columns().values())for(var layer:column.layers())for(var source:layer.sources()) {
            var sums=stocks.computeIfAbsent(key(layer.event().firstAcceptedTransfer(),source.id()),k->new F[]{F.ZERO,F.ZERO});
            sums[0]=sums[0].add(F.of(source.solidStockM3()));sums[1]=sums[1].add(F.of(source.massStockKg()));
        }
        var lower=bySource(pieces.get(0));var upper=bySource(pieces.get(1));var whole=bySource(pieces.get(2));
        check(whole.keySet().equals(stocks.keySet()),"all original event/source identities, not just positive aggregate");
        for(var entry:whole.entrySet()) {
            var stock=stocks.get(entry.getKey());var a=lower.get(entry.getKey());var b=upper.get(entry.getKey());
            for(int i=0;i<2;i++) {
                enclose(entry.getValue()[i],stock[i]);
                F lo=F.ZERO,hi=F.ZERO;
                for(var pair:Arrays.asList(a,b))if(pair!=null){lo=lo.add(F.binary(pair[i].lower()));hi=hi.add(F.binary(pair[i].upper()));}
                check(lo.compareTo(stock[i])<=0&&hi.compareTo(stock[i])>=0,"disjoint partial source intervals enclose ORIGINAL exact stock");
            }
        }
        check(query(full,partial,1,outcome.workConsumed()).requireComplete().equals(result),"exact work budget retry");
        var late=query(full,partial,1,outcome.workConsumed()-1);
        check(late.slices().isEmpty()&&late.reason().equals("WORK_EXHAUSTED"),"last-step source refusal exposes no prefix");
        var oversized=query(full,new AbstractList<Slab>(){public int size(){return 2;}public Slab get(int i){throw new AssertionError("read before admission");}},1,WORK);
        check(oversized.slices().isEmpty()&&oversized.workConsumed()==0&&oversized.reason().equals("STRUCTURE_LIMIT"),"count admitted before copy/iteration");
        cancel(()->query(full,partial,1,WORK));
        try(var executor=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            for(var future:executor.invokeAll(List.<java.util.concurrent.Callable<List<JointSlice>>>of(()->query(full,partial,1,WORK).requireComplete(),()->query(full,partial,1,WORK).requireComplete())))check(future.get().equals(result),"concurrent query scratch invocation-local");
        }
        var domain=program.prepareHydraulicDomain(fixture.execution(),new SparseConservativeHydraulicDomain.Limits(4000,10000,8192,WORK)).requireComplete();
        var tree=domain.prepareTopology(new SparseExactHydraulicTopology.Limits(4000,WORK)).requireComplete();
        var profile=domain.prepareStorageProfile(WORK).requireComplete();
        var pool=SparseConservativeSingleBasinWater.solve(domain,tree,profile,new SparseConservativeSingleBasinWater.Limits(16,WORK)).requireComplete();
        var binding=SparseConservativePhaseFootprint.bind(domain,pool,full,WORK).requireComplete();
        var phase=phase(binding,partial,1,WORK);var batch=phase.requireComplete();
        var geometric=binding.measureGeometry(partial,1,WORK).requireComplete().slices().getFirst();
        var joined=batch.slices().getFirst();
        check(joined.geometry().equals(geometric.geometry())&&joined.open().equals(geometric.open()),"same exact pool roof and correlated water/air, no geometric proxy");
        check(joined.sedimentSources().orElseThrow().equals(value.sediment()),"actual partial source query joined, not whole-column stock replacement");
        check(!batch.globalStockSpent()&&!batch.naturalPhysicalClosureProved()&&!batch.publicationAuthorized(),"no debit/closure/native authority inferred");
        check(binding.measureSedimentSources(partial,1,WORK).reason().equals("RATIONAL_BITS_EXHAUSTED"),"original phase observer still executes original source route");
        check(phase(binding,partial,1,phase.workConsumed()).requireComplete().equals(batch),"exact shared phase budget");
        check(phase(binding,partial,1,phase.workConsumed()-1).batch().isEmpty(),"late phase join failure atomic");
        cancel(()->phase(binding,partial,1,WORK));
        var small=program.prepareFootprint(-46,-48,-45,-47,QUERY,POLICY).requireComplete();
        var smallBound=SparseConservativePhaseFootprint.bind(domain,pool,small,WORK).requireComplete();
        var ten=new ArrayList<Slab>();for(int y=1570;y<1580;y++)ten.add(new Slab(y,y+1));
        var previous=smallBound.measureSedimentSources(ten,10,WORK).requireComplete();
        var candidate=phase(smallBound,ten,10,WORK).requireComplete();
        check(!candidate.observerFingerprint().equals(previous.observerFingerprint()),"new numerical identity cannot collide with original query identity");
        for(int i=0;i<10;i++) {
            check(candidate.slices().get(i).geometry().equals(previous.slices().get(i).geometry())&&candidate.slices().get(i).open().equals(previous.slices().get(i).open()),"paired phase geometry identical");
            var a=bySource(candidate.slices().get(i).sedimentSources().orElseThrow());var b=bySource(previous.slices().get(i).sedimentSources().orElseThrow());
            check(a.keySet().equals(b.keySet()),"paired source identities identical");
            for(var key:a.keySet())for(int j=0;j<2;j++)overlap(a.get(key)[j],b.get(key)[j]);
        }
        if(shared) {
            compare(full,partial,small,ten,binding,smallBound);
            compareReused(program,full,partial);
        }else cost(full,partial,small,ten);
        System.out.println("CAUSAL_CONSERVATIVE_BOUNDED_MOMENTS_OK shared="+shared+" checks="+checks+" original_failed_slab_same_support=true original_refusal_work_preserved=true original_policy=true source_stock_partition=true exact_geometry=true phase_join=true atomic_budget_cancel_concurrency=true work="+outcome.workConsumed()+" phase_work="+phase.workConsumed()+" actual_finite_history=true natural_closure=false native=false publication=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static JointOutcome query(Footprint footprint,List<Slab> slabs,int count,long work) {
        return shared?footprint.measureSlabsSharedMoments(slabs,count,work):footprint.measureSlabsBoundedMoments(slabs,count,work);
    }
    private static SparseConservativePhaseFootprint.Outcome phase(SparseConservativePhaseFootprint.Bound bound,List<Slab> slabs,int count,long work) {
        return shared?bound.measureSedimentSourcesSharedMoments(slabs,count,work):bound.measureSedimentSourcesBoundedMoments(slabs,count,work);
    }
    private static void paired(List<JointSlice> candidate,List<JointSlice> previous) {
        check(candidate.size()==previous.size(),"paired slab count");
        for(int i=0;i<candidate.size();i++) {
            var a=candidate.get(i);var b=previous.get(i);
            check(a.substrateBulkM3().equals(b.substrateBulkM3())&&a.sediment().bulkM3().equals(b.sediment().bulkM3())&&a.unclassifiedOpenM3().equals(b.unclassifiedOpenM3())&&a.totalM3().equals(b.totalM3()),"shared and bounded exact geometry identical");
            check(!a.sediment().sources().queryModel().equals(b.sediment().sources().queryModel()),"shared and bounded numerical identities distinct");
            var x=bySource(a);var y=bySource(b);check(x.keySet().equals(y.keySet()),"shared and bounded event/source identities identical");
            for(var key:x.keySet())for(int j=0;j<2;j++)overlap(x.get(key)[j],y.get(key)[j]);
        }
    }
    private static void compare(Footprint full,List<Slab> partial,Footprint small,List<Slab> ten,SparseConservativePhaseFootprint.Bound binding,SparseConservativePhaseFootprint.Bound smallBound) {
        paired(full.measureSlabsSharedMoments(partial,1,WORK).requireComplete(),full.measureSlabsBoundedMoments(partial,1,WORK).requireComplete());
        paired(small.measureSlabsSharedMoments(ten,10,WORK).requireComplete(),small.measureSlabsBoundedMoments(ten,10,WORK).requireComplete());
        for(var b:List.of(binding,smallBound)) {
            var slabs=b==binding?partial:ten;
            var x=b.measureSedimentSourcesSharedMoments(slabs,slabs.size(),WORK).requireComplete();
            var y=b.measureSedimentSourcesBoundedMoments(slabs,slabs.size(),WORK).requireComplete();
            check(!x.observerFingerprint().equals(y.observerFingerprint()),"phase shared and bounded identities distinct");
            for(int i=0;i<slabs.size();i++)check(x.slices().get(i).geometry().equals(y.slices().get(i).geometry())&&x.slices().get(i).open().equals(y.slices().get(i).open()),"phase shared and bounded geometry/correlated water identical");
        }
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();
        long[][] ns=new long[4][8],bytes=new long[4][8];
        for(int i=-4;i<8;i++)for(int k=0;k<4;k++) {
            int mode=(i+4)%2==0?k:3-k;boolean next=(mode&1)==1;var footprint=mode<2?full:small;var slabs=mode<2?partial:ten;
            long b=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();
            (next?footprint.measureSlabsSharedMoments(slabs,slabs.size(),WORK):footprint.measureSlabsBoundedMoments(slabs,slabs.size(),WORK)).requireComplete();
            long t=System.nanoTime()-start,allocated=bean.getThreadAllocatedBytes(thread)-b;if(i>=0){ns[mode][i]=t;bytes[mode][i]=allocated;}
        }
        for(int mode=0;mode<4;mode++)System.out.println("SHARED_MARGINAL_COST mode="+mode+" ns="+Arrays.toString(ns[mode])+" thread_bytes="+Arrays.toString(bytes[mode])+" full="+(mode<2)+" shared="+((mode&1)==1)+" footprint_precompiled=true warmups=4 samples=8 alternating_same_jvm=true upstream=false finite_solve=false native=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static JointOutcome series(Footprint footprint,List<Slab> slabs,int mode,long work) {
        return switch(mode) {
            case 0->footprint.measureSlabsSharedMoments(slabs,slabs.size(),work);
            case 1->footprint.measureSlabsScaledSharedMoments(slabs,slabs.size(),work);
            case 2->footprint.measureSlabsReusedScaledSharedMoments(slabs,slabs.size(),work);
            default->throw new IllegalArgumentException("Unknown series executor");
        };
    }
    private static void sameSeries(List<JointSlice> old,List<JointSlice> next) {
        check(old.size()==next.size(),"whole-support source slice cardinality");
        for(int i=0;i<old.size();i++) {
            var a=old.get(i);var b=next.get(i);var x=a.sediment();var y=b.sediment();var s=x.sources();var t=y.sources();
            check(!s.queryModel().equals(t.queryModel())&&!s.observerFingerprint().equals(t.observerFingerprint()),"distinct source admission identities");
            var normalized=new SparseSpatialSedimentStratigraphy.CertifiedFootprintSlice(s.programFingerprint(),t.queryModel(),t.observerFingerprint(),s.policy(),
                    s.minX(),s.minZ(),s.maxX(),s.maxZ(),s.minY(),s.maxY(),s.areaM2(),s.bulkM3(),s.solidM3(),s.massKg(),s.layers());
            check(normalized.equals(t)&&x.bulkM3().equals(y.bulkM3())&&x.layers().equals(y.layers())
                    &&a.footprintFingerprint().equals(b.footprintFingerprint())&&a.slab().equals(b.slab())&&a.substrateBulkM3().equals(b.substrateBulkM3())
                    &&a.unclassifiedOpenM3().equals(b.unclassifiedOpenM3())&&a.totalM3().equals(b.totalM3()),"all whole-support physical receipt fields and every source endpoint exactly equal");
        }
    }
    private record Pipeline(List<JointSlice> result,long work) { }
    private static Pipeline wholePipeline(Program program,List<Slab> slabs,int mode) {
        var f=program.prepareDemandSourceFootprint(-64,-64,32,32,QUERY,POLICY);
        var q=series(f.requireComplete(),slabs,mode,WORK-f.workConsumed());
        return new Pipeline(q.requireComplete(),f.workConsumed()+q.workConsumed());
    }
    private static void compareReused(Program program,Footprint full,List<Slab> partial) throws Exception {
        var controls=List.of(partial,List.of(new Slab(-10000,1570),new Slab(1570,10000),new Slab(-10000,10000)));
        for(var slabs:controls) {
            var original=series(full,slabs,0,WORK).requireComplete();
            var scaled=series(full,slabs,1,WORK).requireComplete();
            var reused=series(full,slabs,2,WORK);
            sameSeries(original,scaled);sameSeries(scaled,reused.requireComplete());
            check(series(full,slabs,2,reused.workConsumed()).requireComplete().equals(reused.requireComplete()),"whole-support reused observer exact allowance");
            check(series(full,slabs,2,reused.workConsumed()-1).slices().isEmpty(),"whole-support reused observer final-one-short atomic refusal");
        }
        cancel(()->series(full,partial,2,WORK));
        var expected=series(full,partial,2,WORK).requireComplete();
        try(var executor=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            for(var future:executor.invokeAll(List.<java.util.concurrent.Callable<List<JointSlice>>>of(
                    ()->series(full,partial,2,WORK).requireComplete(),()->series(full,partial,2,WORK).requireComplete())))
                check(future.get().equals(expected),"large immutable footprint reusable across concurrent integral reuse");
        }
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();
        long[][] ns=new long[3][8],bytes=new long[3][8];long[] work=new long[3];
        for(int i=-4;i<8;i++) {
            var values=new Pipeline[3];
            for(int pass=0;pass<3;pass++) {
                int mode=(i+4+pass)%3;long b=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();
                values[mode]=wholePipeline(program,partial,mode);consumed=values[mode].result().getFirst().sediment().sources().observerFingerprint();
                long elapsed=System.nanoTime()-start,allocated=bean.getThreadAllocatedBytes(thread)-b;
                if(i>=0){ns[mode][i]=elapsed;bytes[mode][i]=allocated;}work[mode]=values[mode].work();
            }
            sameSeries(values[0].result(),values[1].result());sameSeries(values[1].result(),values[2].result());
        }
        for(int mode=0;mode<3;mode++)System.out.println("REUSED_LARGE_SOURCE_PAIRED_COST mode="+mode+" ns="+Arrays.toString(ns[mode])+" thread_bytes="+Arrays.toString(bytes[mode])+" work="+work[mode]
                +" modes=unscaled_shared,scaled_shared,reused_scaled_shared footprint_prepare_included=true width_m=96 depth_m=96 partial_height=true"
                +" warmups=4 samples=8 rotating_same_jvm=true all_physical_receipt_fields_equal=true upstream_history_precompiled=true finite_solve=false native=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static String key(int event,String id){return event+":"+id;}
    private static Map<String,Enclosure[]> bySource(JointSlice s){return bySource(s.sediment());}
    private static Map<String,Enclosure[]> bySource(SparseSpatialSedimentStratigraphy.CertifiedGeometrySlice s){var map=new TreeMap<String,Enclosure[]>();for(var layer:s.sources().layers())for(var v:layer.sources())map.put(key(layer.event().firstAcceptedTransfer(),v.id()),new Enclosure[]{v.solidM3(),v.massKg()});return map;}
    private static void geometry(JointSlice s,ContactSlice g){check(s.substrateBulkM3().equals(g.substrateBulkM3())&&s.sediment().bulkM3().equals(g.sedimentBulkM3())&&s.unclassifiedOpenM3().equals(g.unclassifiedOpenM3())&&s.totalM3().equals(g.totalM3()),"independent exact geometry-only observer matches");}
    private static void widths(JointSlice s){var v=s.sediment().sources();check(v.policy().equals(POLICY),"original integration policy");check(v.solidM3().upper()-v.solidM3().lower()<=POLICY.maximumSolidWidthM3()&&v.massKg().upper()-v.massKg().lower()<=POLICY.maximumMassWidthKg(),"original global precision widths");}
    private static void enclose(Enclosure b,F v){check(F.binary(b.lower()).compareTo(v)<=0&&F.binary(b.upper()).compareTo(v)>=0,"original exact stock enclosed");}
    private static void overlap(Enclosure a,Enclosure b){check(a.lower()<=b.upper()&&b.lower()<=a.upper(),"independent source observer intervals overlap");}
    private static void cancel(Supplier<?> query){var sites=new AtomicInteger();PlanningCancellation.run(()->{sites.incrementAndGet();return false;},query);for(int at:new int[]{1,Math.max(1,sites.get()/2),Math.max(1,sites.get()-1)}){var count=new AtomicInteger();try{PlanningCancellation.run(()->count.incrementAndGet()>=at,query);}catch(PlanningCancellation.Cancelled e){checks++;continue;}throw new AssertionError("cancellation ignored");}}
    private static void cost(Footprint full,List<Slab> partial,Footprint small,List<Slab> ten) {
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();long[] ns=new long[8],bytes=new long[8],oldNs=new long[8],oldBytes=new long[8],newNs=new long[8],newBytes=new long[8];
        for(int i=-4;i<8;i++) {
            long b=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();full.measureSlabsBoundedMoments(partial,1,WORK).requireComplete();long t=System.nanoTime()-start,allocated=bean.getThreadAllocatedBytes(thread)-b;if(i>=0){ns[i]=t;bytes[i]=allocated;}
            for(int j=0;j<2;j++) {
                boolean next=((i+4+j)&1)==0;b=bean.getThreadAllocatedBytes(thread);start=System.nanoTime();
                (next?small.measureSlabsBoundedMoments(ten,10,WORK):small.measureSlabs(ten,10,WORK)).requireComplete();t=System.nanoTime()-start;allocated=bean.getThreadAllocatedBytes(thread)-b;
                if(i>=0)if(next){newNs[i]=t;newBytes[i]=allocated;}else{oldNs[i]=t;oldBytes[i]=allocated;}
            }
        }
        System.out.println("HEIGHT_MARGINAL_SOURCE_COST full_ns="+Arrays.toString(ns)+" full_thread_bytes="+Arrays.toString(bytes)+" small_old_ns="+Arrays.toString(oldNs)+" small_old_thread_bytes="+Arrays.toString(oldBytes)+" small_new_ns="+Arrays.toString(newNs)+" small_new_thread_bytes="+Arrays.toString(newBytes)+" footprint_precompiled=true warmups=4 samples=8 small_alternating=true full_old_refuses=true upstream=false finite_solve=false native=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    private record F(BigInteger n,BigInteger d) implements Comparable<F> {
        static final F ZERO=new F(BigInteger.ZERO,BigInteger.ONE);
        F {var g=n.gcd(d);n=n.divide(g);d=d.divide(g);}
        static F of(ExactRational r){return new F(r.numerator(),r.denominator());}
        static F binary(double v){long bits=Double.doubleToLongBits(v);int e=(int)((bits>>>52)&2047);long s=bits&0xfffffffffffffL;if(e==0)e=-1074;else{s|=1L<<52;e-=1075;}BigInteger n=BigInteger.valueOf(bits<0?-s:s);return e>=0?new F(n.shiftLeft(e),BigInteger.ONE):new F(n,BigInteger.ONE.shiftLeft(-e));}
        F add(F b){return new F(n.multiply(b.d).add(b.n.multiply(d)),d.multiply(b.d));}
        public int compareTo(F b){return n.multiply(b.d).compareTo(b.n.multiply(d));}
    }
}
