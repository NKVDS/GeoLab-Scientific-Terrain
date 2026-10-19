package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** Complete receipt/work parity; timings are not world throughput. */
public final class CausalReusedSourceSeriesTest {
    private static long checks;
    private static boolean reducedArithmetic;
    private static final long WORK=4_000_000;
    private static final double Y=0x1.8852bdf1c47cfp10;
    private static final SparseSpatialSedimentStratigraphy.IntegrationPolicy POLICY=CausalSpatialJointColumnQueryTest.POLICY;
    private static final CausalWetCompiler.Exterior LAB=new CausalWetCompiler.Exterior() {
        public String fingerprint(){return "reused-source-series-finite-laboratory-wall-v1";}
        public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q){return NaturalSparseParentPlan.BoundaryWitness.divide(q,"Finite lab, not natural closure");}
    };
    private static SparseSpatialSedimentStratigraphy.SliceBatchLimits limits(long work) {
        return new SparseSpatialSedimentStratigraphy.SliceBatchLimits(32,new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,work));
    }
    private static SparseSpatialSedimentStratigraphy.Outcome<SparseSpatialSedimentStratigraphy.CertifiedGeometryBatch> query(
            SparseSpatialSedimentStratigraphy.Program p,double x,double z,List<SparseSpatialSedimentStratigraphy.VerticalSlab> slabs,boolean reused,long work) {
        return reused?candidate(p,x,z,x+1,z+1,slabs,limits(work),POLICY)
                :p.certifiedFootprintSlicesCompiledGeometry(x,z,x+1,z+1,slabs,limits(work),POLICY);
    }
    private static SparseSpatialSedimentStratigraphy.Outcome<SparseSpatialSedimentStratigraphy.CertifiedGeometryBatch> candidate(
            SparseSpatialSedimentStratigraphy.Program p,double x,double z,double x1,double z1,List<SparseSpatialSedimentStratigraphy.VerticalSlab> slabs,
            SparseSpatialSedimentStratigraphy.SliceBatchLimits limits,SparseSpatialSedimentStratigraphy.IntegrationPolicy policy) {
        return reducedArithmetic?p.certifiedFootprintSlicesReducedArithmeticGeometry(x,z,x1,z1,slabs,limits,policy)
                :p.certifiedFootprintSlicesReusedSeriesGeometry(x,z,x1,z1,slabs,limits,policy);
    }
    public static void main(String[] args) throws Exception {
        reducedArithmetic=args.length>0&&args[0].equals("reduced");
        analytic();
        var d=CausalSpatialStratigraphyTest.fixture();var p=program(d,Optional.empty());
        var slabs=new ArrayList<SparseSpatialSedimentStratigraphy.VerticalSlab>();
        for(int i=0;i<8;i++)slabs.add(new SparseSpatialSedimentStratigraphy.VerticalSlab(Y+i-3,Y+i-2));
        if(args.length>0&&args[0].equals("profile")) {profile(p,slabs);return;}
        int positive=0;
        for(int dz=-2;dz<=2;dz++)for(int dx=-2;dx<=2;dx++) {
            var value=equal(query(p,-32+dx,-32+dz,slabs,false,WORK),query(p,-32+dx,-32+dz,slabs,true,WORK));
            if(value.slices().stream().anyMatch(s->!s.bulkM3().isZero()))positive++;
        }
        check(positive==25,"actual25 neighbors positive");
        var out=query(p,-32,-32,slabs,true,WORK);var expected=out.requireComplete();
        check(query(p,-32,-32,slabs,true,out.workConsumed()).requireComplete().equals(expected),"exact work remains sufficient");
        equal(query(p,-32,-32,slabs,false,out.workConsumed()-1),query(p,-32,-32,slabs,true,out.workConsumed()-1));
        check(query(p,-32,-32,slabs,true,out.workConsumed()-1).value().isEmpty(),"late one-short no prefix");
        cancellation(()->query(p,-32,-32,slabs,true,WORK));
        check(query(p,-32,-32,slabs,true,WORK).requireComplete().equals(expected),"deterministic retry");
        ownership(expected,Collections.newSetFromMap(new IdentityHashMap<>()));
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(3)) {
            var jobs=new ArrayList<java.util.concurrent.Callable<SparseSpatialSedimentStratigraphy.CertifiedGeometryBatch>>();
            for(int i=0;i<6;i++)jobs.add(()->query(p,-32,-32,slabs,true,WORK).requireComplete());
            for(var f:pool.invokeAll(jobs))check(f.get().equals(expected),"isolated concurrent buffers");
        }
        var mutable=new ArrayList<>(slabs);var retained=query(p,-32,-32,mutable,true,WORK).requireComplete();mutable.clear();
        check(retained.equals(expected),"input mutation cannot change results");
        rejects(UnsupportedOperationException.class,()->retained.slices().clear());
        var reads=new AtomicInteger();var huge=new AbstractList<SparseSpatialSedimentStratigraphy.VerticalSlab>() {
            public int size(){return Integer.MAX_VALUE;}
            public SparseSpatialSedimentStratigraphy.VerticalSlab get(int i){reads.incrementAndGet();throw new AssertionError("oversized read");}
        };
        var capped=query(p,-32,-32,huge,true,WORK);check(capped.value().isEmpty()&&capped.reason().equals("SLICE_LIMIT")&&reads.get()==0&&capped.workConsumed()==0,"pre-read slice cap");
        mixed();if(reducedArithmetic)joint();
        cost("eight_distinct",p,slabs);cost("single_positive",p,List.of(slabs.get(3)));cost("single_empty",p,List.of(new SparseSpatialSedimentStratigraphy.VerticalSlab(2000,2001)));
        System.out.println((reducedArithmetic?"CAUSAL_REDUCED_SOURCE_ARITHMETIC_OK":"CAUSAL_REUSED_SOURCE_SERIES_OK")+" checks="+checks+" positive_neighbors="+positive
                +" complete_receipts_equal=true exact_work_equal=true independent_mass=true invocation_local_buffers=true native=false publication=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static SparseSpatialSedimentStratigraphy.Program program(CausalRockEvolutionCompiler.Declaration d,Optional<SparseFinalHydrology.Limits> water) {
        return CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepareSpatialStock(CausalRockComponentCompiler.Manifest.from(d,water),d.output(),LAB,
                new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,WORK)),List.of()).requireComplete().spatialSedimentStratigraphy().orElseThrow();
    }
    private static void analytic() throws Exception {
        var slabs=List.of(new SparseSpatialSedimentStratigraphy.VerticalSlab(100,101),new SparseSpatialSedimentStratigraphy.VerticalSlab(13,14),
                new SparseSpatialSedimentStratigraphy.VerticalSlab(9,21),new SparseSpatialSedimentStratigraphy.VerticalSlab(13,14),new SparseSpatialSedimentStratigraphy.VerticalSlab(10,Math.nextUp(10d)));
        for(var p:List.of(CausalSpatialStratigraphyTest.analyticProgram(0,0,false,false),CausalSpatialStratigraphyTest.analyticProgram(.25,0,false,false),
                CausalSpatialStratigraphyTest.analyticProgram(0,.5,false,false),CausalSpatialStratigraphyTest.analyticProgram(0,0,true,false),CausalSpatialStratigraphyTest.analyticProgram(0,0,false,true))) {
            var old=p.certifiedFootprintSlicesCompiledGeometry(0,0,2,2,slabs,limits(WORK),POLICY);
            var now=candidate(p,0,0,2,2,slabs,limits(WORK),POLICY);var value=equal(old,now);
            check(candidate(p,0,0,2,2,slabs.reversed(),limits(WORK),POLICY).requireComplete().slices().equals(value.slices().reversed()),"request order preserved");
        }
        for(boolean conflict:new boolean[]{false,true}) {
            var p=CausalPreparedSourceMomentTest.identityFixture(conflict);
            equal(p.certifiedFootprintSlicesCompiledGeometry(0,0,2,2,slabs.subList(0,1),limits(WORK),POLICY),
                    candidate(p,0,0,2,2,slabs.subList(0,1),limits(WORK),POLICY));
        }
        var p=CausalSpatialStratigraphyTest.analyticProgram(0,.5,false,false);
        for(var policy:List.of(new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-40,1e-40,0,1,8192),
                new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-7,1e-3,12,8,128))) {
            var request=policy.maximumRationalBits()==128?List.of(slabs.getFirst(),slabs.getFirst(),new SparseSpatialSedimentStratigraphy.VerticalSlab(Double.MIN_VALUE,1)):slabs;
            var old=p.certifiedFootprintSlicesCompiledGeometry(0,0,2,2,request,limits(WORK),policy);
            var now=candidate(p,0,0,2,2,request,limits(WORK),policy);
            equal(old,now);check(now.value().isEmpty(),"late numerical refusal remains atomic");
        }
    }
    private static void mixed() {
        var d=CausalSedimentStockTraceTest.declaration();var p=program(d,Optional.of(new SparseFinalHydrology.Limits(1000,4000,WORK,96,1e-10,1800)));
        int positive=0,mixed=0;
        for(int[] xyz:new int[][]{{-46,1576,-48},{-46,1577,-48},{-45,1575,-48},{-45,1576,-48},{-45,1577,-48},{-33,1572,-48}}) {
            var y=List.of(new SparseSpatialSedimentStratigraphy.VerticalSlab(xyz[1],xyz[1]+1d));
            var v=equal(query(p,xyz[0],xyz[2],y,false,WORK),query(p,xyz[0],xyz[2],y,true,WORK));
            var s=v.slices().getFirst();if(!s.bulkM3().isZero())positive++;
            if(s.sources().layers().stream().flatMap(l->l.sources().stream()).filter(a->a.solidM3().upper()>0).map(a->a.sourceRock().properties().grainDensityKgM3()).distinct().count()>1)mixed++;
        }
        check(positive==6&&mixed>0,"original six positive cells and actual mixed density retained");
        System.out.println((reducedArithmetic?"REDUCED_SOURCE_ARITHMETIC":"REUSED_SOURCE_SERIES")+"_MIXED_HISTORY_OK positive_cells="+positive+" mixed_density="+mixed+" epochs=3 native=false publication=false");
        cost("mixed_history_partial",p,List.of(new SparseSpatialSedimentStratigraphy.VerticalSlab(1572,1573)),-33,-48);
    }
    private static SparseSpatialSedimentStratigraphy.CertifiedGeometryBatch equal(SparseSpatialSedimentStratigraphy.Outcome<SparseSpatialSedimentStratigraphy.CertifiedGeometryBatch> a,
            SparseSpatialSedimentStratigraphy.Outcome<SparseSpatialSedimentStratigraphy.CertifiedGeometryBatch> b) {
        check(a.value().equals(b.value())&&a.reason().equals(b.reason())&&a.workConsumed()==b.workConsumed(),"complete rational receipts, metadata, independent mass, reason and work identical");
        return b.value().orElse(null);
    }
    private static void joint() {
        var p=CausalSpatialJointColumnQueryTest.fixture(true,true);var heights=List.of(2000,1572,1572,1000);
        var limits=new CausalSpatialJointColumnQuery.Limits(32,4000,200000,10000,200000,POLICY,WORK);
        var old=p.exactSpatialJointCellsAlignedSources(-35,-46,heights,limits);var now=p.exactSpatialJointCellsReducedAlignedSources(-35,-46,heights,limits);
        equalJoint(old,now);
        long used=now.workConsumed();
        equalJoint(p.exactSpatialJointCellsAlignedSources(-35,-46,heights,new CausalSpatialJointColumnQuery.Limits(32,4000,200000,10000,200000,POLICY,used)),
                p.exactSpatialJointCellsReducedAlignedSources(-35,-46,heights,new CausalSpatialJointColumnQuery.Limits(32,4000,200000,10000,200000,POLICY,used)));
        var shortLimit=new CausalSpatialJointColumnQuery.Limits(32,4000,200000,10000,200000,POLICY,used-1);
        equalJoint(p.exactSpatialJointCellsAlignedSources(-35,-46,heights,shortLimit),p.exactSpatialJointCellsReducedAlignedSources(-35,-46,heights,shortLimit));
        check(p.exactSpatialJointCellsReducedAlignedSources(-35,-46,heights,shortLimit).batch().isEmpty(),"joint one-short exposes no prefix");
        cancellation(()->p.exactSpatialJointCellsReducedAlignedSources(-35,-46,heights,limits));
        var cap=new CausalSpatialJointColumnQuery.Limits(32,4000,1,10000,200000,POLICY,WORK);
        equalJoint(p.exactSpatialJointCellsAlignedSources(-35,-46,heights,cap),p.exactSpatialJointCellsReducedAlignedSources(-35,-46,heights,cap));
        check(p.exactSpatialJointCellsReducedAlignedSources(-35,-46,heights,cap).batch().isEmpty(),"joint late source-component cap");
        long[] r=new long[8],c=new long[8],rb=new long[8],cb=new long[8];
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();
        for(int i=-4;i<8;i++) {
            CausalExactSpatialJointColumnQuery.Outcome ref=null,candidate=null;
            for(int pass=0;pass<2;pass++) {
                boolean candidateFirst=((i&1)==0)==(pass==0);long bytes=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();
                var result=candidateFirst?p.exactSpatialJointCellsReducedAlignedSources(-35,-46,heights,limits):p.exactSpatialJointCellsAlignedSources(-35,-46,heights,limits);
                result.requireComplete();long ns=System.nanoTime()-start,allocated=bean.getThreadAllocatedBytes(thread)-bytes;
                if(candidateFirst){candidate=result;if(i>=0){c[i]=ns;cb[i]=allocated;}}
                else {ref=result;if(i>=0){r[i]=ns;rb[i]=allocated;}}
            }
            equalJoint(ref,candidate);
        }
        System.out.println("REDUCED_SOURCE_ARITHMETIC_JOINT_COST reference_ns="+Arrays.toString(r)+" candidate_ns="+Arrays.toString(c)+" reference_thread_bytes="+Arrays.toString(rb)+" candidate_thread_bytes="+Arrays.toString(cb)+" work="+used+" cells=4 warmup_pairs=4 measured_pairs=8 alternating=true includes_compile_alignment=true upstream_history=false native=false full=false render=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void equalJoint(CausalExactSpatialJointColumnQuery.Outcome a,CausalExactSpatialJointColumnQuery.Outcome b) {
        check(a.reason().equals(b.reason())&&a.workConsumed()==b.workConsumed()&&a.batch().isPresent()==b.batch().isPresent(),"joint admission/reason/work identical");
        if(a.batch().isEmpty())return;
        var x=a.requireComplete();var y=b.requireComplete();
        check(CausalExactSpatialJointColumnQueryTest.snapshot(x).equals(CausalExactSpatialJointColumnQueryTest.snapshot(y)),"joint complete source/phase/residual/material/obligation/observer records identical");
        for(int i=0;i<x.cells().size();i++) {
            var left=x.cells().get(i).sourceOccupancyAlignment().orElseThrow();var right=y.cells().get(i).sourceOccupancyAlignment().orElseThrow();
            check(left.model().equals(right.model())&&left.phaseOnlyM3().equals(right.phaseOnlyM3())&&left.sourceOnlyM3().equals(right.sourceOnlyM3())
                    &&left.pointwiseSedimentOccupancyAligned()==right.pointwiseSedimentOccupancyAligned(),"exact directional occupancy certificate unchanged");
        }
    }
    private static void cancellation(Supplier<?> action) {
        var sites=new AtomicInteger();PlanningCancellation.run(()->{sites.incrementAndGet();return false;},action);
        for(int at:new int[]{1,Math.max(1,sites.get()/2),Math.max(1,sites.get()-1)}) {
            var calls=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->calls.incrementAndGet()>=at,action));
        }
    }
    private static void ownership(Object o,Set<Object> seen) throws Exception {
        if(o==null||!seen.add(o))return;
        if(o instanceof Optional<?> p){if(p.isPresent())ownership(p.orElseThrow(),seen);return;}
        if(o instanceof Collection<?> c){for(var v:c)ownership(v,seen);return;}
        if(o instanceof Map<?,?> m){for(var e:m.entrySet()){ownership(e.getKey(),seen);ownership(e.getValue(),seen);}return;}
        var type=o.getClass();if(!type.getName().startsWith("com.geolab."))return;
        check(!Set.of("ReusedPoly","Poly","Arithmetic","PreparedMomentFootprint","FrozenField","Program","ColumnGeometry","ColumnExpansion").contains(type.getSimpleName()),"no mutable scratch or field owners escape");
        for(var f:type.getDeclaredFields())if(!Modifier.isStatic(f.getModifiers())) {check(Modifier.isFinal(f.getModifiers()),"final output fields");f.setAccessible(true);ownership(f.get(o),seen);}
    }
    private record Cost(long ns,long bytes,long work,Object value){}
    private static Cost measured(Supplier<SparseSpatialSedimentStratigraphy.Outcome<SparseSpatialSedimentStratigraphy.CertifiedGeometryBatch>> f) {
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();
        long bytes=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();var out=f.get();var value=out.requireComplete();
        return new Cost(System.nanoTime()-start,bean.getThreadAllocatedBytes(thread)-bytes,out.workConsumed(),value);
    }
    private static void cost(String name,SparseSpatialSedimentStratigraphy.Program p,List<SparseSpatialSedimentStratigraphy.VerticalSlab> slabs) {
        cost(name,p,slabs,-32,-32);
    }
    private static void cost(String name,SparseSpatialSedimentStratigraphy.Program p,List<SparseSpatialSedimentStratigraphy.VerticalSlab> slabs,double x,double z) {
        long[] r=new long[8],c=new long[8],rb=new long[8],cb=new long[8];long work=0;
        for(int i=-4;i<8;i++) {
            Cost old,now;
            if((i&1)==0){old=measured(()->query(p,x,z,slabs,false,WORK));now=measured(()->query(p,x,z,slabs,true,WORK));}
            else{now=measured(()->query(p,x,z,slabs,true,WORK));old=measured(()->query(p,x,z,slabs,false,WORK));}
            check(old.value.equals(now.value)&&old.work==now.work,"paired complete output and work identical");
            if(i>=0){r[i]=old.ns;c[i]=now.ns;rb[i]=old.bytes;cb[i]=now.bytes;work=now.work;}
        }
        System.out.println((reducedArithmetic?"REDUCED_SOURCE_ARITHMETIC":"REUSED_SOURCE_SERIES")+"_PAIRED_COST case="+name+" reference_ns="+Arrays.toString(r)+" candidate_ns="+Arrays.toString(c)+" reference_thread_bytes="+Arrays.toString(rb)+" candidate_thread_bytes="+Arrays.toString(cb)+" work="+work+" slabs="+slabs.size()+" warmup_pairs=4 measured_pairs=8 alternating=true includes_compile_receipts=true upstream_history=false native=false full=false render=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void profile(SparseSpatialSedimentStratigraphy.Program p,List<SparseSpatialSedimentStratigraphy.VerticalSlab> slabs) throws Exception {
        for(int i=0;i<8;i++)query(p,-32,-32,slabs,false,WORK).requireComplete();
        var file=java.nio.file.Path.of(".tmp-recon/source-integration-allocation-20261017.jfr");
        try(var recording=new jdk.jfr.Recording()) {
            recording.enable("jdk.ObjectAllocationSample").with("throttle","off").withStackTrace();
            recording.enable("jdk.ExecutionSample").withPeriod(java.time.Duration.ofMillis(10)).withStackTrace();
            recording.start();
            for(int i=0;i<64;i++)query(p,-32,-32,slabs,false,WORK).requireComplete();
            recording.stop();recording.dump(file);
        }
        var sites=new TreeMap<String,Long>();var owners=new TreeMap<String,Long>();long count=0,weight=0;
        try(var input=new jdk.jfr.consumer.RecordingFile(file)) {
            while(input.hasMoreEvents()) {
                var e=input.readEvent();if(!e.getEventType().getName().equals("jdk.ObjectAllocationSample"))continue;
                long w=e.getLong("weight");count++;weight+=w;
                var stack=e.getStackTrace();if(stack==null)continue;
                String first="outside_geolab";
                for(var frame:stack.getFrames()) {
                    String type=frame.getMethod().getType().getName();
                    if(type.startsWith("com.geolab.")) {first=type+"."+frame.getMethod().getName()+":"+frame.getLineNumber();break;}
                }
                owners.merge(first,w,Long::sum);
                var top=stack.getFrames().getFirst();sites.merge(e.getClass("objectClass").getName()+" | "+top.getMethod().getType().getName()+"."+top.getMethod().getName()+" | "+first,w,Long::sum);
            }
        }
        System.out.println("SOURCE_INTEGRATION_ALLOCATION_PROFILE samples="+count+" sampled_weight_bytes="+weight+" queries=64 fixture=actual_accepted_history_eight_distinct compiled_reference=true sampled_not_exact=true retained_heap=UNMEASURED");
        owners.entrySet().stream().sorted(Map.Entry.<String,Long>comparingByValue().reversed()).limit(20).forEach(e->System.out.println("SOURCE_ALLOCATION_OWNER weight="+e.getValue()+" site="+e.getKey()));
        sites.entrySet().stream().sorted(Map.Entry.<String,Long>comparingByValue().reversed()).limit(25).forEach(e->System.out.println("SOURCE_ALLOCATION_SITE weight="+e.getValue()+" site="+e.getKey()));
    }
    private static void rejects(Class<? extends Throwable> type,Runnable f){try{f.run();}catch(Throwable e){check(type.isInstance(e),"expected "+type+" got "+e);return;}throw new AssertionError("expected "+type);}
    private static void check(boolean value,String why){checks++;if(!value)throw new AssertionError(why);}
}
