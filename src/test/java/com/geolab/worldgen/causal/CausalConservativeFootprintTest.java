package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.Modifier;
import java.math.BigInteger;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import static com.geolab.worldgen.natural.SparseConservativeSedimentStratigraphy.*;

/** Exact contact/source agreement, independent flat-contact oracle, and paired
 * absolute costs. No hydraulic, native, saved-dispatch or gameplay acceptance. */
public final class CausalConservativeFootprintTest {
    private static long checks;
    private static final long WORK=8_000_000;
    private static final SparseSpatialSedimentStratigraphy.QueryLimits QUERY=new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,WORK);
    private static final SparseSpatialSedimentStratigraphy.IntegrationPolicy POLICY=CausalSpatialJointColumnQueryTest.POLICY;
    public static void main(String[] args) throws Exception {
        var fixture=CausalSedimentStockProjectionTest.actual(CausalSedimentStockTraceTest.declaration());
        var p=fixture.program().conservativeSedimentReconstruction(CausalSedimentStockProjectionTest.limits(WORK)).requireComplete();
        actual(p);analytic(fixture,false);analytic(fixture,true);limits(p,fixture);cost(p);
        System.out.println("CAUSAL_CONSERVATIVE_FOOTPRINT_OK checks="+checks+" accepted_history_nodes="+p.columns().size()
                +" shared_exact_contacts=true source_bulk_agreement=true open_not_air=true caller_owned_immutable=true old_model_unchanged=true water_reused=false native=false saved_activation=false publication=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static List<Slab> flightSlabs(){var result=new ArrayList<Slab>();for(int y=1570;y<1580;y++)result.add(new Slab(y,y+1));return List.copyOf(result);}
    private static void actual(Program p) throws Exception {
        int positive=0;
        for(int[] xz:new int[][]{{-46,-48},{-45,-48},{-33,-48}}) {
            var f=p.prepareFootprint(xz[0],xz[1],xz[0]+1d,xz[1]+1d,QUERY,POLICY).requireComplete();
            var slabs=new ArrayList<>(flightSlabs());slabs.add(new Slab(1570,1580));slabs.add(slabs.getFirst());
            var measured=f.measureSlabs(slabs,32,WORK).requireComplete();F substrate=F.ZERO,sediment=F.ZERO,open=F.ZERO;
            check(measured.size()==slabs.size()&&measured.getFirst().equals(measured.getLast()),"original order and duplicate demands retained");
            for(int i=0;i<measured.size();i++) {
                var value=measured.get(i);partition(value);check(value.footprintFingerprint().equals(f.fingerprint()),"every joint slab binds prepared owner");
                var reference=p.slice(xz[0],xz[1],xz[0]+1d,xz[1]+1d,slabs.get(i).minY(),slabs.get(i).maxY(),QUERY,POLICY).requireComplete();
                compare(value.sediment(),reference);
                if(!reference.bulkM3().isZero())positive++;
                if(i<10){substrate=substrate.add(F.of(value.substrateBulkM3()));sediment=sediment.add(F.of(value.sediment().bulkM3()));open=open.add(F.of(value.unclassifiedOpenM3()));}
            }
            var parent=measured.get(10);
            check(substrate.equals(F.of(parent.substrateBulkM3()))&&sediment.equals(F.of(parent.sediment().bulkM3()))&&open.equals(F.of(parent.unclassifiedOpenM3())),"all three exact components partition independent parent slab");
            var snapshot=List.copyOf(measured);
            try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
                for(var task:pool.invokeAll(List.<java.util.concurrent.Callable<List<JointSlice>>>of(()->f.measureSlabs(slabs,32,WORK).requireComplete(),()->f.measureSlabs(slabs,32,WORK).requireComplete())))
                    check(task.get().equals(snapshot),"concurrent callers retain invocation-local expansion and integration scratch");
            }
            owner(f,Collections.newSetFromMap(new IdentityHashMap<>()));owner(measured,Collections.newSetFromMap(new IdentityHashMap<>()));
        }
        check(positive>0,"actual accepted laboratory history includes positive partial-volume sediment");
        var full=p.prepareFootprint(-64,-64,32,32,QUERY,POLICY).requireComplete().measureSlabs(List.of(new Slab(-10000,10000)),1,WORK).requireComplete().getFirst();
        partition(full);check(full.sediment().bulkM3().equals(p.bulkStockM3()),"independent whole-support contact integral equals original inventory/porosity volume");
        encloses(full.sediment().sources().solidM3(),F.of(p.solidStockM3()));encloses(full.sediment().sources().massKg(),F.of(p.massStockKg()));
        var original=new TreeMap<String,F[]>();
        for(var column:p.columns().values())for(var layer:column.layers())for(var source:layer.sources()) {
            var sum=original.computeIfAbsent(layer.event().firstAcceptedTransfer()+"/"+source.id(),k->new F[]{F.ZERO,F.ZERO});
            sum[0]=sum[0].add(F.of(source.solidStockM3()));sum[1]=sum[1].add(F.of(source.massStockKg()));
        }
        for(var layer:full.sediment().sources().layers())for(var source:layer.sources()) {
            var amount=original.remove(layer.event().firstAcceptedTransfer()+"/"+source.id());check(amount!=null,"whole-support observer creates no new source");
            encloses(source.solidM3(),amount[0]);encloses(source.massKg(),amount[1]);
        }
        check(original.isEmpty(),"all original event/source inventories survive whole-support compiled integration");
        System.out.println("CONSERVATIVE_FOOTPRINT_ACTUAL_OK footprints=3 positive_slabs="+positive+" exact_parent_partition=true exact_geometry_unchanged=true source_bounds_never_wider=true full_original_stocks_enclosed=true actual_history=true water_air_classification=false");
    }
    private static void analytic(CausalSedimentStockProjectionTest.Fixture fixture,boolean variablePorosity) throws Exception {
        var p=CausalConservativeSedimentTest.analyticFixture(fixture,variablePorosity).program();
        for(double[] rect:new double[][]{{0,0,3,1},{.25,.125,2.5,.875}}) {
            var f=p.prepareFootprint(rect[0],rect[1],rect[2],rect[3],QUERY,POLICY).requireComplete();
            F area=F.of(rect[2]).sub(F.of(rect[0])).mul(F.of(rect[3]).sub(F.of(rect[1])));
            var slabs=List.of(new Slab(8,18),new Slab(9,11),new Slab(15,17),new Slab(11,14),new Slab(16,17),new Slab(8,10));
            var output=f.measureSlabs(slabs,32,WORK).requireComplete();
            long[][] expected={{2,6,2},{1,1,0},{0,1,1},{0,3,0},{0,0,1},{2,0,0}};
            for(int i=0;i<slabs.size();i++) {
                var v=output.get(i);partition(v);
                check(F.of(v.substrateBulkM3()).equals(area.mul(F.of(expected[i][0])))&&F.of(v.sediment().bulkM3()).equals(area.mul(F.of(expected[i][1])))
                        &&F.of(v.unclassifiedOpenM3()).equals(area.mul(F.of(expected[i][2]))),"independent flat bed10/roof16 clipped-slab closed form, including exact contacts");
                compare(v.sediment(),p.slice(rect[0],rect[1],rect[2],rect[3],slabs.get(i).minY(),slabs.get(i).maxY(),QUERY,POLICY).requireComplete());
            }
        }
        System.out.println("CONSERVATIVE_FOOTPRINT_ANALYTIC_OK variable_porosity="+variablePorosity+" nonintegral_rectangle=true exact_contacts=true accepted_history=false water_air_classification=false native=false");
    }
    private static void limits(Program p,CausalSedimentStockProjectionTest.Fixture fixture) throws Exception {
        var prepared=p.prepareFootprint(-46,-48,-45,-47,QUERY,POLICY);var f=prepared.requireComplete();var slabs=flightSlabs();
        long pw=prepared.workConsumed();var exactQuery=new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,pw);
        check(p.prepareFootprint(-46,-48,-45,-47,exactQuery,POLICY).requireComplete().fingerprint().equals(f.fingerprint()),"exact total preparation work includes final immutable owner");
        var shortQuery=new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,pw-1);
        var shortPrepared=p.prepareFootprint(-46,-48,-45,-47,shortQuery,POLICY);check(shortPrepared.footprint().isEmpty()&&shortPrepared.reason().equals("WORK_EXHAUSTED"),"late preparation refusal exposes no owner prefix");
        var measured=f.measureSlabs(slabs,32,WORK);long mw=measured.workConsumed();
        check(f.measureSlabs(slabs,32,mw).requireComplete().equals(measured.requireComplete()),"one combined exact query allowance covers all slabs");
        var shortMeasured=f.measureSlabs(slabs,32,mw-1);check(shortMeasured.slices().isEmpty()&&shortMeasured.reason().equals("WORK_EXHAUSTED"),"late slab refusal discards every earlier successful slice");
        var oversized=f.measureSlabs(new AbstractList<Slab>(){public int size(){return 33;}public Slab get(int i){throw new AssertionError("copied before admission");}},32,WORK);
        check(oversized.slices().isEmpty()&&oversized.reason().equals("STRUCTURE_LIMIT")&&oversized.workConsumed()==0,"slab count admitted before copying or iteration");
        for(var cap:List.of(new SparseSpatialSedimentStratigraphy.QueryLimits(1,10000,200000,WORK),new SparseSpatialSedimentStratigraphy.QueryLimits(4000,1,200000,WORK),new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,1,WORK)))
            check(p.prepareFootprint(-64,-64,32,32,cap,POLICY).footprint().isEmpty(),"candidate/event/source limits cover preparation");
        var outside=p.prepareFootprint(-65,-64,32,32,QUERY,POLICY);check(outside.footprint().isEmpty()&&outside.reason().equals("SUPPORT_UNKNOWN"),"unknown support never becomes an empty or extrapolated footprint");
        cancel(()->p.prepareFootprint(-46,-48,-45,-47,QUERY,POLICY));cancel(()->f.measureSlabs(slabs,32,WORK));
        check(f.measureSlabs(slabs,32,WORK).requireComplete().equals(measured.requireComplete()),"cancelled/failed query preserves immutable retry");
        rejects(UnsupportedOperationException.class,()->measured.requireComplete().clear());
        rejects(IllegalArgumentException.class,()->new Slab(1,1));rejects(IllegalArgumentException.class,()->new Slab(Double.NaN,2));
        rejects(IllegalArgumentException.class,()->p.prepareFootprint(0,0,0,1,QUERY,POLICY));
        rejects(IllegalArgumentException.class,()->f.measureSlabs(slabs,0,WORK));rejects(IllegalArgumentException.class,()->f.measureSlabs(slabs,32,0));
        var tiny=CausalSedimentStockProjectionTest.synthetic(fixture,1,true,false,true);
        var tp=tiny.spatial().reconstructConservativeStocks(tiny.stock(),CausalSedimentStockProjectionTest.limits(WORK)).requireComplete();
        var bits=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(POLICY.maximumSolidWidthM3(),POLICY.maximumMassWidthKg(),POLICY.maximumDepth(),POLICY.maximumTerms(),128);
        var bitRefusal=tp.prepareFootprint(0,0,3,1,QUERY,bits);
        check(bitRefusal.footprint().isEmpty()&&bitRefusal.reason().equals("RATIONAL_BITS_EXHAUSTED"),"subnormal source checked before any possible empty vertical request");
        var tinyFootprint=tp.prepareFootprint(0,0,3,1,QUERY,POLICY).requireComplete();
        var tinySlice=tinyFootprint.measureSlabs(List.of(new Slab(10,11)),1,WORK).requireComplete().getFirst();
        partition(tinySlice);check(!tinySlice.sediment().bulkM3().isZero(),"positive below-double-contact-precision layer is never silently deleted");
    }
    private record Cost(long ns,long bytes,long work) { }
    private static Cost directCost(Program p,List<Slab> slabs) {
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId(),bytes=bean.getThreadAllocatedBytes(thread),start=System.nanoTime(),work=0;
        for(var s:slabs){var r=p.slice(-46,-48,-45,-47,s.minY(),s.maxY(),QUERY,POLICY);r.requireComplete();work+=r.workConsumed();}
        return new Cost(System.nanoTime()-start,bean.getThreadAllocatedBytes(thread)-bytes,work);
    }
    private static Cost[] preparedCost(Program p,List<Slab> slabs) {
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId(),bytes=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();
        var out=p.prepareFootprint(-46,-48,-45,-47,QUERY,POLICY);var f=out.requireComplete();
        var prepare=new Cost(System.nanoTime()-start,bean.getThreadAllocatedBytes(thread)-bytes,out.workConsumed());
        bytes=bean.getThreadAllocatedBytes(thread);start=System.nanoTime();var query=f.measureSlabs(slabs,32,WORK);query.requireComplete();
        var measured=new Cost(System.nanoTime()-start,bean.getThreadAllocatedBytes(thread)-bytes,query.workConsumed());
        return new Cost[]{prepare,measured};
    }
    private static void cost(Program p) {
        long[] directNs=new long[8],directBytes=new long[8],prepareNs=new long[8],prepareBytes=new long[8],queryNs=new long[8],queryBytes=new long[8];long dw=0,pw=0,qw=0;var slabs=flightSlabs();
        for(int i=-4;i<8;i++) {
            Cost direct;Cost[] prepared;
            if((i&1)==0){direct=directCost(p,slabs);prepared=preparedCost(p,slabs);}else{prepared=preparedCost(p,slabs);direct=directCost(p,slabs);}
            if(i>=0){directNs[i]=direct.ns;directBytes[i]=direct.bytes;prepareNs[i]=prepared[0].ns;prepareBytes[i]=prepared[0].bytes;queryNs[i]=prepared[1].ns;queryBytes[i]=prepared[1].bytes;dw=direct.work;pw=prepared[0].work;qw=prepared[1].work;}
        }
        System.out.println("CONSERVATIVE_FOOTPRINT_PAIRED_COST direct_ns="+Arrays.toString(directNs)+" direct_thread_bytes="+Arrays.toString(directBytes)+" prepare_ns="+Arrays.toString(prepareNs)+" prepare_thread_bytes="+Arrays.toString(prepareBytes)
                +" joint_batch_ns="+Arrays.toString(queryNs)+" joint_batch_thread_bytes="+Arrays.toString(queryBytes)+" direct_work="+dw+" prepare_work="+pw+" joint_batch_work="+qw
                +" slabs=10 positive_history=true warmups=4 samples=8 alternating_order=true direct_includes_repeated_preparation=true candidate_includes_joint_geometry=true upstream_history=false water=false native=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void partition(JointSlice s) {
        F b=F.of(s.substrateBulkM3()),d=F.of(s.sediment().bulkM3()),o=F.of(s.unclassifiedOpenM3());
        check(b.n.signum()>=0&&d.n.signum()>=0&&o.n.signum()>=0&&b.add(d).add(o).equals(F.of(s.totalM3())),"independent exact nonnegative geometric partition");
        check(!s.waterAirClassificationProved()&&!s.intactRockSourcesResolved()&&!s.globalStockSpent()&&!s.publicationAuthorized(),"shared contacts confer no water/air/rock/debit/publication authority");
    }
    private static void compare(SparseSpatialSedimentStratigraphy.CertifiedGeometrySlice actual,SparseSpatialSedimentStratigraphy.CertifiedGeometrySlice reference) {
        check(actual.bulkM3().equals(reference.bulkM3())&&actual.layers().equals(reference.layers()),"independent direct and compiled exact event geometry unchanged");
        var a=actual.sources();var r=reference.sources();
        check(a.programFingerprint().equals(r.programFingerprint())&&a.policy().equals(r.policy())&&a.areaM2().equals(r.areaM2())&&a.bulkM3().equals(r.bulkM3()),"same source owner, policy, footprint and raw geometry");
        check(a.queryModel().equals(COMPILED_QUERY)&&r.queryModel().equals(SparseConservativeSedimentStratigraphy.QUERY)&&!a.observerFingerprint().equals(r.observerFingerprint()),"tighter exact-moment endpoints have explicit distinct numerical observer identity");
        subset(a.solidM3(),r.solidM3());subset(a.massKg(),r.massKg());check(a.layers().size()==r.layers().size(),"same positive events");
        for(int i=0;i<a.layers().size();i++) {
            var al=a.layers().get(i);var rl=r.layers().get(i);check(al.event().equals(rl.event())&&al.bulkM3().equals(rl.bulkM3())&&al.sources().size()==rl.sources().size(),"same event volume and source cardinality");
            for(int j=0;j<al.sources().size();j++) {
                var as=al.sources().get(j);var rs=rl.sources().get(j);check(as.id().equals(rs.id())&&as.sourceRock().equals(rs.sourceRock()),"source and material identity retained");
                subset(as.solidM3(),rs.solidM3());subset(as.massKg(),rs.massKg());
            }
        }
    }
    private static void subset(SparseSpatialSedimentStratigraphy.Enclosure a,SparseSpatialSedimentStratigraphy.Enclosure r){check(a.lower()>=r.lower()&&a.upper()<=r.upper(),"compiled endpoints preserve or tighten every independent source bound, never widen tolerance");}
    private static void encloses(SparseSpatialSedimentStratigraphy.Enclosure a,F exact){check(F.of(a.lower()).sub(exact).n.signum()<=0&&F.of(a.upper()).sub(exact).n.signum()>=0,"independent original whole-support stock enclosed");}
    private static void owner(Object value,Set<Object> seen) throws Exception {
        if(value==null||!seen.add(value))return;if(value instanceof Collection<?> c){for(var v:c)owner(v,seen);return;}
        if(value instanceof Map<?,?> m){for(var v:m.entrySet()){owner(v.getKey(),seen);owner(v.getValue(),seen);}return;}
        if(!value.getClass().getName().startsWith("com.geolab."))return;
        check(!Set.of("Program","FrozenField","StockProgram","Arithmetic","Work","SourceSum","LayerSum","ColumnExpansion").contains(value.getClass().getSimpleName()),"completed footprint/receipt retains no parent or invocation-local scratch");
        for(var field:value.getClass().getDeclaredFields())if(!Modifier.isStatic(field.getModifiers())){check(Modifier.isFinal(field.getModifiers()),"prepared/receipt object graph is immutable");field.setAccessible(true);owner(field.get(value),seen);}
    }
    private static void cancel(Supplier<?> action){var sites=new AtomicInteger();PlanningCancellation.run(()->{sites.incrementAndGet();return false;},action);for(int at:new int[]{1,Math.max(1,sites.get()/2),Math.max(1,sites.get()-1)}){var count=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->count.incrementAndGet()>=at,action));}}
    private static void rejects(Class<? extends Throwable> type,Runnable action){try{action.run();}catch(Throwable e){check(type.isInstance(e),"expected "+type+" got "+e);return;}throw new AssertionError("expected "+type);}
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    private record F(BigInteger n,BigInteger d) {
        static final F ZERO=of(0);
        F {if(d.signum()<0){n=n.negate();d=d.negate();}var g=n.gcd(d);n=n.divide(g);d=d.divide(g);}
        static F of(long n){return new F(BigInteger.valueOf(n),BigInteger.ONE);}
        static F of(ExactRational r){return new F(r.numerator(),r.denominator());}
        static F of(double v){long bits=Double.doubleToRawLongBits(v);int e=(int)((bits>>>52)&2047);long s=bits&0xfffffffffffffL;if(e!=0)s|=1L<<52;int power=e==0?-1074:e-1075;var n=BigInteger.valueOf(s);if(bits<0)n=n.negate();return power>=0?new F(n.shiftLeft(power),BigInteger.ONE):new F(n,BigInteger.ONE.shiftLeft(-power));}
        F add(F b){return new F(n.multiply(b.d).add(b.n.multiply(d)),d.multiply(b.d));}
        F sub(F b){return new F(n.multiply(b.d).subtract(b.n.multiply(d)),d.multiply(b.d));}
        F mul(F b){return new F(n.multiply(b.n),d.multiply(b.d));}
    }
}
