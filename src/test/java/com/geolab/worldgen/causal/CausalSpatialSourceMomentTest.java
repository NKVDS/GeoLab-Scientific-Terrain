package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Actual-history controls of positive-basis source integration; no native authority. */
public final class CausalSpatialSourceMomentTest {
    private static long checks;
    private static final SparseSedimentStratigraphy.Limits STOCK=new SparseSedimentStratigraphy.Limits(1000,100000,4000,4_000_000);
    private static final SparseSpatialSedimentStratigraphy.Limits SPATIAL=new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,4_000_000);
    private static final SparseSpatialSedimentStratigraphy.QueryLimits QUERY=new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,4_000_000);
    private static final SparseSpatialSedimentStratigraphy.IntegrationPolicy POLICY=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-7,1e-3,12,8,8192);
    private static final CausalWetCompiler.Exterior LAB=new CausalWetCompiler.Exterior() {
        @Override public String fingerprint(){return "source-moment-finite-laboratory-wall-v1";}
        @Override public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q){return NaturalSparseParentPlan.BoundaryWitness.divide(q,"Finite lab, not natural closure");}
    };
    private record Query(double x,double z,double y) { }
    private record Cost(long ns,long bytes,long work,SparseSpatialSedimentStratigraphy.CertifiedFootprintSlice value) { }
    public static void main(String[] args) throws Exception {
        var d=CausalSpatialStratigraphyTest.fixture();var prepared=CausalRockComponentCompiler.prepareSpatialStock(
                CausalRockComponentCompiler.Manifest.from(d,Optional.empty()),d.output(),LAB,STOCK,SPATIAL);
        var program=CausalRockComponentCompiler.finish(prepared,List.of()).requireComplete().spatialSedimentStratigraphy().orElseThrow();
        var parent=prepared.parent();var queries=new ArrayList<Query>();
        var states=new TreeMap<String,SparseLandscapeEvolution.NodeState>();parent.evolution().nodes().forEach(n->states.put(n.id(),n));
        for(var triangle:parent.triangles()) {
            var node=states.get(triangle.a());var col=program.column(node.xMetres(),node.zMetres(),QUERY).requireComplete();
            if(col.layers().isEmpty())continue;
            var q=new Query(Math.min(31,Math.max(-64,node.xMetres())),Math.min(31,Math.max(-64,node.zMetres())),col.layers().getLast().minY());
            if(queries.contains(q))continue;
            var reference=single(program,q,false).requireComplete();var candidate=single(program,q,true).requireComplete();
            compare(reference,candidate);if(reference.solidM3().upper()>0)queries.add(q);
            if(queries.size()==4)break;
        }
        check(!queries.isEmpty(),"actual positive accepted-history partial source observations");
        var fullOld=program.certifiedFootprintSlice(-64,-64,32,32,-1e6,1e6,QUERY,POLICY).requireComplete();
        var fullNew=program.certifiedFootprintSliceMoments(-64,-64,32,32,-1e6,1e6,QUERY,POLICY).requireComplete();compare(fullOld,fullNew);
        check(fullNew.layers().equals(fullOld.layers()),"whole-layer affine source moments remain exact, not approximate whole-stock allocation");
        check(program.certifiedFootprintSliceMoments(-65,-64,32,32,0,1,QUERY,POLICY).reason().equals("SUPPORT_UNKNOWN"),"new observer cannot extrapolate unknown support");
        var q=queries.getFirst();var observed=single(program,q,true);var expected=observed.requireComplete();long work=observed.workConsumed();
        var exact=new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,work);
        check(program.certifiedFootprintSliceMoments(q.x,q.z,q.x+1,q.z+1,q.y,q.y+1,exact,POLICY).requireComplete().equals(expected),"one exact total footprint/moment/output allowance");
        var shortWork=program.certifiedFootprintSliceMoments(q.x,q.z,q.x+1,q.z+1,q.y,q.y+1,new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,work-1),POLICY);
        check(shortWork.value().isEmpty()&&shortWork.reason().equals("WORK_EXHAUSTED"),"late group/output failure exposes no source prefix");
        for(var cap:List.of(new SparseSpatialSedimentStratigraphy.QueryLimits(1,10000,200000,4_000_000),new SparseSpatialSedimentStratigraphy.QueryLimits(4000,1,200000,4_000_000),new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,1,4_000_000))) {
            var failed=program.certifiedFootprintSliceMoments(-64,-64,32,32,-1e6,1e6,cap,POLICY);
            check(failed.value().isEmpty()&&failed.reason().equals("STRUCTURE_LIMIT"),"candidate/event/source retention caps apply to grouped moments");
        }
        batch(program,q);cancel(program,q);nearby(program,q);mixedAndJoined();
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(3)) {
            var jobs=new ArrayList<java.util.concurrent.Callable<SparseSpatialSedimentStratigraphy.CertifiedFootprintSlice>>();
            for(int i=0;i<6;i++)jobs.add(()->single(program,q,true).requireComplete());
            for(var f:pool.invokeAll(jobs))check(f.get().equals(expected),"per-invocation moments, no mutable cross-query cache");
        }
        cost(program,q);
        batchCost(program,q);
        System.out.println("CAUSAL_SPATIAL_SOURCE_MOMENTS_OK checks="+checks+" positive_footprints="+queries.size()+" actual_accepted_history=true independent_mass=true original_pl_clips=true different_query_executor=true bounded_group_basis=true production_default=false native=false publication=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static SparseSpatialSedimentStratigraphy.Outcome<SparseSpatialSedimentStratigraphy.CertifiedFootprintSlice> single(SparseSpatialSedimentStratigraphy.Program p,Query q,boolean moments) {
        return moments?p.certifiedFootprintSliceMoments(q.x,q.z,q.x+1,q.z+1,q.y,q.y+1,QUERY,POLICY):p.certifiedFootprintSlice(q.x,q.z,q.x+1,q.z+1,q.y,q.y+1,QUERY,POLICY);
    }
    private static void overlap(SparseSpatialSedimentStratigraphy.Enclosure a,SparseSpatialSedimentStratigraphy.Enclosure b,double width,String label) {
        check(a.lower()<=b.upper()&&b.lower()<=a.upper(),label+" independent reference overlap");
        check(b.upper()-b.lower()<=width,label+" requested width");
    }
    static void compare(SparseSpatialSedimentStratigraphy.CertifiedFootprintSlice old,SparseSpatialSedimentStratigraphy.CertifiedFootprintSlice value) {
        check(old.programFingerprint().equals(value.programFingerprint())&&old.policy().equals(value.policy()),"same accepted spatial input and requested precision");
        check(old.queryModel().equals(SparseSpatialSedimentStratigraphy.CERTIFIED_SLAB_QUERY)&&value.queryModel().equals(SparseSpatialSedimentStratigraphy.CERTIFIED_MOMENT_QUERY)
                &&!old.observerFingerprint().equals(value.observerFingerprint()),"numerical query identities explicit; old law not silently rewritten");
        check(old.areaM2().equals(value.areaM2())&&old.bulkM3().equals(value.bulkM3()),"exact original footprint and clipped volume unchanged");
        overlap(old.solidM3(),value.solidM3(),POLICY.maximumSolidWidthM3(),"total solid");overlap(old.massKg(),value.massKg(),POLICY.maximumMassWidthKg(),"total independent mass");
        check(old.layers().size()==value.layers().size(),"same chronological events");
        for(int i=0;i<old.layers().size();i++) {
            var a=old.layers().get(i);var b=value.layers().get(i);check(a.event().equals(b.event())&&a.bulkM3().equals(b.bulkM3()),"same event order and volume");
            check(a.sources().size()==b.sources().size(),"no dropped source components");
            for(int j=0;j<a.sources().size();j++) {
                var x=a.sources().get(j);var y=b.sources().get(j);check(x.id().equals(y.id())&&x.sourceRock().equals(y.sourceRock()),"same actual source identity, material, density and original fabric provenance");
                overlap(x.solidM3(),y.solidM3(),POLICY.maximumSolidWidthM3(),"source solid");overlap(x.massKg(),y.massKg(),POLICY.maximumMassWidthKg(),"source mass");
            }
        }
        check(!value.publicationAuthorized()&&!value.nativeRepresentationResolved(),"basis moments are not native allocation or publication authority");
    }
    private static void batch(SparseSpatialSedimentStratigraphy.Program p,Query q) {
        var requests=List.of(new SparseSpatialSedimentStratigraphy.VerticalSlab(q.y,q.y+1),new SparseSpatialSedimentStratigraphy.VerticalSlab(2000,2001),
                new SparseSpatialSedimentStratigraphy.VerticalSlab(q.y-1,q.y+2),new SparseSpatialSedimentStratigraphy.VerticalSlab(q.y,q.y+1));
        var limits=new SparseSpatialSedimentStratigraphy.SliceBatchLimits(8,QUERY);
        var result=p.certifiedFootprintSlicesMoments(q.x,q.z,q.x+1,q.z+1,requests,limits,POLICY);var value=result.requireComplete();
        for(int i=0;i<requests.size();i++) {
            var r=requests.get(i);var single=p.certifiedFootprintSliceMoments(q.x,q.z,q.x+1,q.z+1,r.minY(),r.maxY(),QUERY,POLICY).requireComplete();
            check(single.equals(value.slices().get(i)),"ordered/repeated/overlapping moment batch exactly matches independent invocations");
        }
        long work=result.workConsumed();var exact=new SparseSpatialSedimentStratigraphy.SliceBatchLimits(8,new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,work));
        check(p.certifiedFootprintSlicesMoments(q.x,q.z,q.x+1,q.z+1,requests,exact,POLICY).requireComplete().equals(value),"one exact allowance for all moment slabs");
        var shortBudget=new SparseSpatialSedimentStratigraphy.SliceBatchLimits(8,new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,work-1));
        var failed=p.certifiedFootprintSlicesMoments(q.x,q.z,q.x+1,q.z+1,requests,shortBudget,POLICY);
        check(failed.value().isEmpty()&&failed.reason().equals("WORK_EXHAUSTED"),"late batch failure never returns previous source/slab results");
    }
    private static void cancel(SparseSpatialSedimentStratigraphy.Program p,Query q) {
        var sites=new AtomicInteger();PlanningCancellation.run(()->{sites.incrementAndGet();return false;},()->single(p,q,true));
        for(int at:new int[]{1,sites.get()/2,sites.get()-2}) {
            var calls=new AtomicInteger();boolean cancelled=false;
            try{PlanningCancellation.run(()->calls.incrementAndGet()>=at,()->single(p,q,true));}catch(PlanningCancellation.Cancelled expected){cancelled=true;}
            check(cancelled,"cancelled group clipping/moments/output propagates without prefix");
        }
        check(single(p,q,true).value().isPresent(),"clean retry after cancellation");
    }
    private static void nearby(SparseSpatialSedimentStratigraphy.Program p,Query q) {
        int positive=0;var refused=new TreeMap<String,Integer>();
        for(int dz=-2;dz<=2;dz++)for(int dx=-2;dx<=2;dx++) {
            var v=new Query(q.x+dx,q.z+dz,q.y);var old=single(p,v,false);var candidate=single(p,v,true);
            check(old.value().isEmpty()||candidate.value().isPresent(),"neighbor reference success cannot be hidden by a new moment refusal: "+candidate.reason());
            if(old.value().isEmpty()||candidate.value().isEmpty()) {
                var allowed=Set.of("RATIONAL_BITS_EXHAUSTED","WORK_EXHAUSTED","INTEGRATION_DEPTH_EXHAUSTED","OUTPUT_PRECISION_UNRESOLVED");
                if(old.value().isEmpty())check(allowed.contains(old.reason()),"known reference finite-policy refusal: "+old.reason());
                if(candidate.value().isEmpty())check(allowed.contains(candidate.reason()),"known candidate finite-policy refusal: "+candidate.reason());
                refused.merge("reference="+old.reason()+" candidate="+candidate.reason(),1,Integer::sum);continue;
            }
            compare(old.requireComplete(),candidate.requireComplete());if(candidate.requireComplete().solidM3().upper()>0)positive++;
        }
        check(positive>1,"moment/source overlap checked across different neighboring footprints, not duplicate observations");
        System.out.println("SPATIAL_SOURCE_MOMENT_NEIGHBORS_OK positive_footprints="+positive+" explicit_bounded_refusals="+refused+" different_original_clips=true publication=false");
    }
    private static void mixedAndJoined() {
        var d=CausalSedimentStockTraceTest.declaration();var water=new SparseFinalHydrology.Limits(1000,4000,4_000_000,96,1e-10,1800);
        var prepared=CausalRockComponentCompiler.prepareSpatialStock(CausalRockComponentCompiler.Manifest.from(d,Optional.of(water)),d.output(),LAB,STOCK,SPATIAL);
        var p=CausalRockComponentCompiler.finish(prepared,List.of()).requireComplete();var spatial=p.spatialSedimentStratigraphy().orElseThrow();
        var limits=new CausalSpatialJointColumnQuery.Limits(32,4000,200000,10000,200000,POLICY,4_000_000);
        int found=0,attempted=0;var refusals=new TreeMap<String,Integer>();
        outer:for(int z=-48;z<16;z++)for(int x=-48;x<16;x++) {
            var inventory=spatial.inventory(x,z,x+1,z+1,QUERY).requireComplete();
            if(inventory.layers().stream().flatMap(l->l.sources().stream()).map(c->c.sourceRock().properties().grainDensityKgM3()).distinct().count()<2)continue;
            if(++attempted>64)break;
            int y=(int)Math.floor(p.sample(x+.5,z+.5).terrain().bedrockYMetres());
            for(int h=y-1;h<=y+2;h++) {
                var old=p.spatialJointCells(x,z,List.of(2000,h),limits);var candidate=p.spatialJointCellsMoments(x,z,List.of(2000,h),limits);
                check(old.batch().isEmpty()||candidate.batch().isPresent(),"mixed joint reference success cannot be hidden by a new moment refusal: "+candidate.reason());
                if(old.batch().isEmpty()||candidate.batch().isEmpty()) {
                    var allowed=Set.of("CELL_NEGATIVE_RAW_PHASE","SPATIAL_RATIONAL_BITS_EXHAUSTED","SPATIAL_WORK_EXHAUSTED","SPATIAL_INTEGRATION_DEPTH_EXHAUSTED","SPATIAL_OUTPUT_PRECISION_UNRESOLVED");
                    if(old.batch().isEmpty())check(allowed.contains(old.reason()),"known original joint refusal: "+old.reason());
                    if(candidate.batch().isEmpty())check(allowed.contains(candidate.reason()),"known moment joint refusal: "+candidate.reason());
                    refusals.merge("reference="+old.reason()+" candidate="+candidate.reason(),1,Integer::sum);continue;
                }
                var a=old.requireComplete();var b=candidate.requireComplete();
                if(b.cells().get(1).sediment().layers().stream().flatMap(l->l.sources().stream()).filter(c->c.solidM3().upper()>0)
                        .map(c->c.sourceRock().properties().grainDensityKgM3()).distinct().count()<2)continue;
                check(!a.observerFingerprint().equals(b.observerFingerprint())&&a.programFingerprint().equals(b.programFingerprint())&&a.jointPlanFingerprint().equals(b.jointPlanFingerprint()),"same accepted component/phase geometry but explicit distinct moment query identity");
                for(int i=0;i<a.cells().size();i++) {
                    var ac=a.cells().get(i);var bc=b.cells().get(i);compare(ac.sediment(),bc.sediment());
                    check(ac.phases().equals(bc.phases())&&ac.geometryResidual().equals(bc.geometryResidual())&&ac.unresolvedObligations().equals(bc.unresolvedObligations()),"joint raw phases and scientific/native obligations unchanged");
                    check(!bc.publicationAuthorized()&&!bc.nativeSourceAllocationsKnown(),"faster integral does not grant native allocation or publication");
                }
                long work=candidate.workConsumed();var exact=new CausalSpatialJointColumnQuery.Limits(32,4000,200000,10000,200000,POLICY,work);
                check(p.spatialJointCellsMoments(x,z,List.of(2000,h),exact).requireComplete().observerFingerprint().equals(b.observerFingerprint()),"exact total phase/rock/moment/output allowance");
                var shortBudget=new CausalSpatialJointColumnQuery.Limits(32,4000,200000,10000,200000,POLICY,work-1);
                var fail=p.spatialJointCellsMoments(x,z,List.of(2000,h),shortBudget);check(fail.batch().isEmpty()&&fail.reason().equals("WORK_EXHAUSTED"),"late moment join exposes no prior air cell");
                if(++found==3)break outer;
            }
        }
        check(found>0,"actual THREE-epoch mixed-density moment joint cells, not a one-epoch substitute; refusals="+refusals);
        System.out.println("SPATIAL_SOURCE_MOMENT_MIXED_JOIN_OK cells="+found+" attempted_footprints="+attempted+" bounded_refusals="+refusals+" three_epochs=true independent_source_mass=true raw_phase_unchanged=true native=false publication=false");
    }
    private static Cost measured(SparseSpatialSedimentStratigraphy.Program p,Query q,boolean moment,com.sun.management.ThreadMXBean bean,long thread) {
        long bytes=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();var out=single(p,q,moment);var value=out.requireComplete();
        return new Cost(System.nanoTime()-start,bean.getThreadAllocatedBytes(thread)-bytes,out.workConsumed(),value);
    }
    private static void cost(SparseSpatialSedimentStratigraphy.Program p,Query q) {
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();
        var oldNs=new long[8];var newNs=new long[8];var oldBytes=new long[8];var newBytes=new long[8];long oldWork=0,newWork=0;
        for(int i=-4;i<8;i++) {
            Cost old,value;
            if((i&1)==0){old=measured(p,q,false,bean,thread);value=measured(p,q,true,bean,thread);}else{value=measured(p,q,true,bean,thread);old=measured(p,q,false,bean,thread);}
            compare(old.value,value.value);
            if(i>=0){oldNs[i]=old.ns;newNs[i]=value.ns;oldBytes[i]=old.bytes;newBytes[i]=value.bytes;oldWork=old.work;newWork=value.work;}
        }
        System.out.println("SPATIAL_SOURCE_MOMENT_PAIRED_COST reference_ns="+Arrays.toString(oldNs)+" moment_ns="+Arrays.toString(newNs)
                +" reference_thread_bytes="+Arrays.toString(oldBytes)+" moment_thread_bytes="+Arrays.toString(newBytes)+" reference_work="+oldWork+" moment_work="+newWork
                +" warmup_pairs=4 measured_pairs=8 alternating=true x="+q.x+" z="+q.z+" y="+Double.toHexString(q.y)
                +" same_original_pl_function=true source_bounds_overlap=true different_numerical_executor=true upstream_compile=false native=false full=false client=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void batchCost(SparseSpatialSedimentStratigraphy.Program p,Query q) {
        var slabs=new ArrayList<SparseSpatialSedimentStratigraphy.VerticalSlab>();
        for(int i=0;i<8;i++)slabs.add(new SparseSpatialSedimentStratigraphy.VerticalSlab(q.y+i-3,q.y+i-2));
        var limits=new SparseSpatialSedimentStratigraphy.SliceBatchLimits(8,QUERY);
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();
        var oldNs=new long[8];var newNs=new long[8];var oldBytes=new long[8];var newBytes=new long[8];long oldWork=0,newWork=0;
        for(int pair=-4;pair<8;pair++) {
            SparseSpatialSedimentStratigraphy.CertifiedFootprintBatch reference=null,candidate=null;
            for(int order=0;order<2;order++) {
                boolean moment=((pair+4+order)&1)==1;long bytes=bean.getThreadAllocatedBytes(thread),started=System.nanoTime();
                var outcome=moment?p.certifiedFootprintSlicesMoments(q.x,q.z,q.x+1,q.z+1,slabs,limits,POLICY)
                        :p.certifiedFootprintSlices(q.x,q.z,q.x+1,q.z+1,slabs,limits,POLICY);
                var value=outcome.requireComplete();long ns=System.nanoTime()-started,allocated=bean.getThreadAllocatedBytes(thread)-bytes;
                if(moment)candidate=value;else reference=value;
                if(pair>=0) {if(moment){newNs[pair]=ns;newBytes[pair]=allocated;newWork=outcome.workConsumed();}
                    else{oldNs[pair]=ns;oldBytes[pair]=allocated;oldWork=outcome.workConsumed();}}
            }
            check(reference.slices().size()==8&&candidate.slices().size()==8,"paired batch consumes all eight ordered slabs");
            for(int i=0;i<8;i++)compare(reference.slices().get(i),candidate.slices().get(i));
        }
        System.out.println("SPATIAL_SOURCE_MOMENT_BATCH_PAIRED_COST reference_ns="+Arrays.toString(oldNs)+" moment_ns="+Arrays.toString(newNs)
                +" reference_thread_bytes="+Arrays.toString(oldBytes)+" moment_thread_bytes="+Arrays.toString(newBytes)+" reference_work="+oldWork+" moment_work="+newWork
                +" slabs=8 warmup_pairs=4 measured_pairs=8 alternating=true x="+q.x+" z="+q.z+" first_y="+Double.toHexString(q.y-3)
                +" same_original_pl_function=true independent_source_mass=true upstream_compile=false native=false full=false client=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void check(boolean value,String reason){checks++;if(!value)throw new AssertionError(reason);}
}
