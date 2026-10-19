package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Per-invocation horizontal basis reuse; all observer records must stay exact. */
public final class CausalPreparedSourceMomentTest {
    private static long checks;
    private static final SparseSedimentStratigraphy.Limits STOCK=new SparseSedimentStratigraphy.Limits(1000,100000,4000,4_000_000);
    private static final SparseSpatialSedimentStratigraphy.Limits SPATIAL=new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,4_000_000);
    private static final SparseSpatialSedimentStratigraphy.QueryLimits QUERY=new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,4_000_000);
    private static final SparseSpatialSedimentStratigraphy.IntegrationPolicy POLICY=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-7,1e-3,12,8,8192);
    private static final CausalWetCompiler.Exterior LAB=new CausalWetCompiler.Exterior() {
        @Override public String fingerprint(){return "prepared-source-moment-finite-laboratory-wall-v1";}
        @Override public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q){return NaturalSparseParentPlan.BoundaryWitness.divide(q,"Finite lab, not natural closure");}
    };
    private static final double Y=0x1.8852bdf1c47cfp10;
    private record Cost(long ns,long bytes,long work,SparseSpatialSedimentStratigraphy.CertifiedFootprintBatch value) { }
    private static List<SparseSpatialSedimentStratigraphy.VerticalSlab> slabs() {
        var result=new ArrayList<SparseSpatialSedimentStratigraphy.VerticalSlab>();
        for(int i=0;i<8;i++)result.add(new SparseSpatialSedimentStratigraphy.VerticalSlab(Y+i-3,Y+i-2));
        return List.copyOf(result);
    }
    private static SparseSpatialSedimentStratigraphy.Outcome<SparseSpatialSedimentStratigraphy.CertifiedFootprintBatch> query(
            SparseSpatialSedimentStratigraphy.Program p,double x,double z,List<SparseSpatialSedimentStratigraphy.VerticalSlab> slabs,boolean prepared,long budget) {
        var limits=new SparseSpatialSedimentStratigraphy.SliceBatchLimits(8,new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,budget));
        return prepared?p.certifiedFootprintSlicesPreparedMoments(x,z,x+1,z+1,slabs,limits,POLICY)
                :p.certifiedFootprintSlicesMoments(x,z,x+1,z+1,slabs,limits,POLICY);
    }
    public static void main(String[] args) throws Exception {
        var d=CausalSpatialStratigraphyTest.fixture();var prepared=CausalRockComponentCompiler.prepareSpatialStock(
                CausalRockComponentCompiler.Manifest.from(d,Optional.empty()),d.output(),LAB,STOCK,SPATIAL);
        var p=CausalRockComponentCompiler.finish(prepared,List.of()).requireComplete().spatialSedimentStratigraphy().orElseThrow();
        var slabs=slabs();var old=query(p,-32,-32,slabs,false,4_000_000);var observed=query(p,-32,-32,slabs,true,4_000_000);
        var expected=observed.requireComplete();check(expected.equals(old.requireComplete()),"eight contiguous source slabs exactly match all interval/event/source/observer records");
        check(expected.slices().stream().anyMatch(s->s.solidM3().upper()>0),"actual accepted-history positive source observation, not empty shortcut");
        long work=observed.workConsumed();check(query(p,-32,-32,slabs,true,work).requireComplete().equals(expected),"exact total preparation/clipping/integration/output allowance");
        var shortWork=query(p,-32,-32,slabs,true,work-1);check(shortWork.value().isEmpty()&&shortWork.reason().equals("WORK_EXHAUSTED"),"late one-short budget exposes no earlier slabs");
        var irregular=List.of(new SparseSpatialSedimentStratigraphy.VerticalSlab(Y,Y+1),new SparseSpatialSedimentStratigraphy.VerticalSlab(2000,2001),
                new SparseSpatialSedimentStratigraphy.VerticalSlab(Y-1,Y+2),new SparseSpatialSedimentStratigraphy.VerticalSlab(Y,Y+1),
                new SparseSpatialSedimentStratigraphy.VerticalSlab(-1e6,1e6));
        check(query(p,-32,-32,irregular,true,4_000_000).requireComplete().equals(query(p,-32,-32,irregular,false,4_000_000).requireComplete()),"repeated/reordered/overlapping/full/empty slabs retain exact observer identity and output");
        int positive=0;
        for(int dz=-2;dz<=2;dz++)for(int dx=-2;dx<=2;dx++) {
            var reference=query(p,-32+dx,-32+dz,slabs,false,4_000_000);var candidate=query(p,-32+dx,-32+dz,slabs,true,4_000_000);
            check(candidate.requireComplete().equals(reference.requireComplete()),"all25 neighboring actual footprint batches match, no finite-policy skip");
            if(candidate.requireComplete().slices().stream().anyMatch(s->s.solidM3().upper()>0))positive++;
        }
        check(positive==25,"all distinct neighbor batches include positive sources");
        caps(p);cancel(p,slabs,expected);
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(3)) {
            var jobs=new ArrayList<java.util.concurrent.Callable<SparseSpatialSedimentStratigraphy.CertifiedFootprintBatch>>();
            for(int i=0;i<6;i++)jobs.add(()->query(p,-32,-32,slabs,true,4_000_000).requireComplete());
            for(var f:pool.invokeAll(jobs))check(f.get().equals(expected),"horizontal scratch belongs to one invocation, not mutable shared program state");
        }
        sparseIdentityFixtures();numericalRefusals();mixedJoint();cost(p,slabs);
        System.out.println("CAUSAL_PREPARED_SOURCE_MOMENTS_OK checks="+checks+" positive_neighbor_batches="+positive+" exact_all_records=true original_xy_basis=true source_mass_independent=true scratch_per_invocation=true native=false saved_activation=false publication=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void caps(SparseSpatialSedimentStratigraphy.Program p) {
        var reads=new AtomicInteger();var huge=new AbstractList<SparseSpatialSedimentStratigraphy.VerticalSlab>() {
            @Override public int size(){return Integer.MAX_VALUE;}
            @Override public SparseSpatialSedimentStratigraphy.VerticalSlab get(int i){reads.incrementAndGet();throw new AssertionError("Oversize list must not be read");}
        };
        var cap=new SparseSpatialSedimentStratigraphy.SliceBatchLimits(8,QUERY);
        var result=p.certifiedFootprintSlicesPreparedMoments(-32,-32,-31,-31,huge,cap,POLICY);
        check(result.value().isEmpty()&&result.reason().equals("SLICE_LIMIT")&&result.workConsumed()==0&&reads.get()==0,"count cap before copying or horizontal preparation");
        for(var limit:List.of(new SparseSpatialSedimentStratigraphy.QueryLimits(1,10000,200000,4_000_000),
                new SparseSpatialSedimentStratigraphy.QueryLimits(4000,1,200000,4_000_000),new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,1,4_000_000))) {
            var failed=p.certifiedFootprintSlicesPreparedMoments(-64,-64,32,32,List.of(new SparseSpatialSedimentStratigraphy.VerticalSlab(-1e6,1e6)),
                    new SparseSpatialSedimentStratigraphy.SliceBatchLimits(8,limit),POLICY);
            check(failed.value().isEmpty()&&failed.reason().equals("STRUCTURE_LIMIT"),"candidate/layer/entry caps bound horizontal group scratch too");
        }
        var outside=p.certifiedFootprintSlicesPreparedMoments(-65,-64,32,32,slabs(),cap,POLICY);
        check(outside.value().isEmpty()&&outside.reason().equals("SUPPORT_UNKNOWN"),"prepared geometry cannot extrapolate foreign program support");
    }
    private static void cancel(SparseSpatialSedimentStratigraphy.Program p,List<SparseSpatialSedimentStratigraphy.VerticalSlab> slabs,
                               SparseSpatialSedimentStratigraphy.CertifiedFootprintBatch expected) {
        var sites=new AtomicInteger();PlanningCancellation.run(()->{sites.incrementAndGet();return false;},()->query(p,-32,-32,slabs,true,4_000_000));
        for(int at:new int[]{1,sites.get()/2,sites.get()-2}) {
            var calls=new AtomicInteger();boolean cancelled=false;
            try{PlanningCancellation.run(()->calls.incrementAndGet()>=at,()->query(p,-32,-32,slabs,true,4_000_000));}catch(PlanningCancellation.Cancelled e){cancelled=true;}
            check(cancelled,"horizontal preparation/integration/late output cancellation propagates without prefix");
        }
        check(query(p,-32,-32,slabs,true,4_000_000).requireComplete().equals(expected),"clean deterministic retry after scratch cancellation");
    }
    private static void mixedJoint() {
        var d=CausalSedimentStockTraceTest.declaration();var water=new SparseFinalHydrology.Limits(1000,4000,4_000_000,96,1e-10,1800);
        var p=CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepareSpatialStock(CausalRockComponentCompiler.Manifest.from(d,Optional.of(water)),d.output(),LAB,STOCK,SPATIAL),List.of()).requireComplete();
        var spatial=p.spatialSedimentStratigraphy().orElseThrow();var limits=new CausalSpatialJointColumnQuery.Limits(32,4000,200000,10000,200000,POLICY,4_000_000);
        int found=0,workSaved=0;var refusals=new TreeMap<String,Integer>();
        outer:for(int z=-48;z<16;z++)for(int x=-48;x<16;x++) {
            if(spatial.inventory(x,z,x+1,z+1,QUERY).requireComplete().solidM3()==0)continue;
            int y=(int)Math.floor(p.sample(x+.5,z+.5).terrain().bedrockYMetres());
            for(int h=y-1;h<=y+2;h++) {
                var reference=p.spatialJointCellsMoments(x,z,List.of(2000,h,h),limits);var candidate=p.spatialJointCellsPreparedMoments(x,z,List.of(2000,h,h),limits);
                if(reference.batch().isEmpty()) {
                    if(reference.reason().equals("SPATIAL_WORK_EXHAUSTED")&&candidate.batch().isPresent()) {workSaved++;continue;}
                    check(candidate.batch().isEmpty()&&candidate.reason().equals(reference.reason()),"scientific and finite-policy negatives remain explicit under prepared geometry");
                    refusals.merge(reference.reason(),1,Integer::sum);continue;
                }
                check(CausalSpatialJointColumnQueryTest.snapshot(candidate.requireComplete()).equals(CausalSpatialJointColumnQueryTest.snapshot(reference.requireComplete())),"mixed-history actual joined source/phase/residual/native obligations exactly preserved");
                if(candidate.requireComplete().cells().get(1).sediment().solidM3().upper()==0)continue;
                long work=candidate.workConsumed();var exact=new CausalSpatialJointColumnQuery.Limits(32,4000,200000,10000,200000,POLICY,work);
                check(CausalSpatialJointColumnQueryTest.snapshot(p.spatialJointCellsPreparedMoments(x,z,List.of(2000,h,h),exact).requireComplete()).equals(CausalSpatialJointColumnQueryTest.snapshot(candidate.requireComplete())),"one exact total joint phase/rock/prepared source/output allowance");
                var oneShort=new CausalSpatialJointColumnQuery.Limits(32,4000,200000,10000,200000,POLICY,work-1);
                var failed=p.spatialJointCellsPreparedMoments(x,z,List.of(2000,h,h),oneShort);
                check(failed.batch().isEmpty()&&failed.reason().equals("WORK_EXHAUSTED"),"late joint shortage withholds prior successful air and source cells");
                if(++found==3)break outer;
            }
        }
        check(found==3,"three original positive multiepoch stock joint cells, not simpler replacement");
        System.out.println("PREPARED_SOURCE_MOMENT_MIXED_JOIN_OK cells="+found+" exact_interval_phase_records=true explicit_refusals="+refusals+" old_work_refused_candidate_completed="+workSaved+" native=false publication=false");
    }
    private static void sparseIdentityFixtures() throws Exception {
        var request=List.of(new SparseSpatialSedimentStratigraphy.VerticalSlab(0,1),new SparseSpatialSedimentStratigraphy.VerticalSlab(100,101));
        var limits=new SparseSpatialSedimentStratigraphy.SliceBatchLimits(8,QUERY);var p=identityFixture(false);
        var old=p.certifiedFootprintSlicesMoments(0,0,2,2,request,limits,POLICY).requireComplete();
        var candidate=p.certifiedFootprintSlicesPreparedMoments(0,0,2,2,request,limits,POLICY).requireComplete();
        check(candidate.equals(old),"sparse active event preserves zero-valued sources from vertically disjoint original triangles");
        check(candidate.slices().getFirst().layers().getFirst().sources().stream().anyMatch(s->s.id().equals("a")&&s.solidM3().upper()==0&&s.massKg().upper()==0),"zero-source metadata witness is actually exercised alongside positive event bulk");
        check(candidate.slices().getFirst().bulkM3().lower()>0,"zero-source witness is not an all-empty event");
        var malformed=identityFixture(true);
        for(var query:List.of(request,request.subList(1,2)))for(boolean prepared:new boolean[]{false,true}) {
            var outcome=prepared?malformed.certifiedFootprintSlicesPreparedMoments(0,0,2,2,query,limits,POLICY)
                    :malformed.certifiedFootprintSlicesMoments(0,0,2,2,query,limits,POLICY);
            check(outcome.value().isEmpty()&&outcome.reason().equals("SOURCE_MISMATCH"),"even entirely empty demands retain cross-triangle source/material conflict refusal");
        }
        System.out.println("PREPARED_SOURCE_MOMENT_SPARSE_IDENTITY_OK zero_source_retained=true empty_source_conflict_refused=true synthetic_kernel=true accepted_history=false publication=false");
    }
    static SparseSpatialSedimentStratigraphy.Program identityFixture(boolean conflictingSource) throws Exception {
        String base="com.geolab.worldgen.natural.SparseSpatialSedimentStratigraphy$";var columns=new TreeMap<String,Object>();var vertices=new TreeMap<String,Object>();
        var rockA=CausalSpatialStratigraphyTest.analyticRock("identity-a",2000);var rockB=CausalSpatialStratigraphyTest.analyticRock("identity-b",3000);
        for(int i=0;i<4;i++) {
            String id="v"+i;double x=i==1||i==2?2:0,z=i>=2?2:0,bed=i==1?20:i==3?0:10;
            var sources=new ArrayList<SparseSpatialSedimentStratigraphy.ArealSource>();
            sources.add(new SparseSpatialSedimentStratigraphy.ArealSource("b",rockB,.25,750));
            if(i==1||i==3&&conflictingSource)sources.add(new SparseSpatialSedimentStratigraphy.ArealSource("a",i==3?rockB:rockA,.25,i==3?750:500));
            var layer=CausalSpatialStratigraphyTest.synthetic(base+"NodeLayer",new SparseSpatialSedimentStratigraphy.Event("synthetic-zero-identity",0,SparseLandscapeEvolution.TransferKind.DEPOSITION,0),1d,sources);
            columns.put(id,CausalSpatialStratigraphyTest.synthetic(base+"NodeColumn",1d,bed,List.of(layer)));
            vertices.put(id,CausalSpatialStratigraphyTest.synthetic("com.geolab.worldgen.natural.SparseHistoryReconstruction$Vertex",id,x,z,bed,1d,.25*sources.size(),0d,0d));
        }
        var triangles=List.of(new SparseHistoryReconstruction.Triangle("a","v0","v1","v2"),new SparseHistoryReconstruction.Triangle("b","v0","v2","v3"));
        var field=CausalSpatialStratigraphyTest.synthetic("com.geolab.worldgen.natural.SparseHistoryReconstruction$FrozenField",triangles,vertices,"synthetic-zero-identity-field");
        return (SparseSpatialSedimentStratigraphy.Program)CausalSpatialStratigraphyTest.synthetic(base+"Program",field,"synthetic-not-accepted-history",columns,1e-8);
    }
    private static void numericalRefusals() throws Exception {
        var flat=CausalSpatialStratigraphyTest.analyticProgram(0,0,false,false);
        var wedge=CausalSpatialStratigraphyTest.analyticProgram(0,.5,false,false);
        var tooPrecise=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-40,1e-40,0,1,8192);
        var smallBits=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-7,1e-3,12,8,128);
        var limits=new SparseSpatialSedimentStratigraphy.SliceBatchLimits(8,QUERY);
        var prior=new SparseSpatialSedimentStratigraphy.VerticalSlab(100,101);
        var rounding=flat.certifiedFootprintSlicesPreparedMoments(.1,.1,.5,.4,List.of(prior,new SparseSpatialSedimentStratigraphy.VerticalSlab(11,Math.nextUp(11d))),limits,tooPrecise);
        check(rounding.value().isEmpty()&&rounding.reason().equals("OUTPUT_PRECISION_UNRESOLVED"),"late directed-width failure withholds earlier empty source observation");
        var depth=wedge.certifiedFootprintSlicesPreparedMoments(0,0,2,2,List.of(prior,new SparseSpatialSedimentStratigraphy.VerticalSlab(13,14)),limits,tooPrecise);
        check(depth.value().isEmpty()&&depth.reason().equals("INTEGRATION_DEPTH_EXHAUSTED"),"sparse activation cannot bypass required partial-source depth");
        var bits=flat.certifiedFootprintSlicesPreparedMoments(0,0,1,1,List.of(prior,new SparseSpatialSedimentStratigraphy.VerticalSlab(Double.MIN_VALUE,1)),limits,smallBits);
        check(bits.value().isEmpty()&&bits.reason().equals("RATIONAL_BITS_EXHAUSTED"),"later unrepresentable rational demand withholds the whole prepared batch");
        System.out.println("PREPARED_SOURCE_MOMENT_NUMERICAL_REFUSALS_OK output_width=true depth=true rational_bits=true atomic_late_failure=true unchanged_policy=true synthetic_kernel=true publication=false");
    }
    private static Cost measured(SparseSpatialSedimentStratigraphy.Program p,List<SparseSpatialSedimentStratigraphy.VerticalSlab> slabs,boolean prepared,
                                 com.sun.management.ThreadMXBean bean,long thread) {
        long bytes=bean.getThreadAllocatedBytes(thread),started=System.nanoTime();var outcome=query(p,-32,-32,slabs,prepared,4_000_000);var value=outcome.requireComplete();
        return new Cost(System.nanoTime()-started,bean.getThreadAllocatedBytes(thread)-bytes,outcome.workConsumed(),value);
    }
    private static void cost(SparseSpatialSedimentStratigraphy.Program p,List<SparseSpatialSedimentStratigraphy.VerticalSlab> slabs) {
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();
        var oldNs=new long[8];var newNs=new long[8];var oldBytes=new long[8];var newBytes=new long[8];long oldWork=0,newWork=0;
        for(int pair=-4;pair<8;pair++) {
            Cost old,value;
            if((pair&1)==0){old=measured(p,slabs,false,bean,thread);value=measured(p,slabs,true,bean,thread);}
            else{value=measured(p,slabs,true,bean,thread);old=measured(p,slabs,false,bean,thread);}
            check(value.value.equals(old.value),"paired performance control consumes equal complete source observer records");
            if(pair>=0){oldNs[pair]=old.ns;newNs[pair]=value.ns;oldBytes[pair]=old.bytes;newBytes[pair]=value.bytes;oldWork=old.work;newWork=value.work;}
        }
        System.out.println("PREPARED_SOURCE_MOMENT_PAIRED_COST reference_ns="+Arrays.toString(oldNs)+" prepared_ns="+Arrays.toString(newNs)
                +" reference_thread_bytes="+Arrays.toString(oldBytes)+" prepared_thread_bytes="+Arrays.toString(newBytes)+" reference_work="+oldWork+" prepared_work="+newWork
                +" slabs="+slabs.size()+" warmup_pairs=4 measured_pairs=8 alternating=true x=-32 z=-32 first_y="+Double.toHexString(Y-3)
                +" exact_observer_records=true includes_horizontal_preparation=true upstream_compile=false native=false full=false client=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void check(boolean value,String reason){checks++;if(!value)throw new AssertionError(reason);}
}
