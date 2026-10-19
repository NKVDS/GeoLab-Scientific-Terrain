package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.math.BigInteger;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** Local occupancy proof is distinct from signed bulk equality or native authority. */
public final class CausalSourceOccupancyAlignmentTest {
    private static int checks;
    private static final long WORK=4_000_000;
    private static final SparseSpatialSedimentStratigraphy.IntegrationPolicy POLICY=CausalSpatialJointColumnQueryTest.POLICY;
    private static SparseSpatialSedimentStratigraphy.SliceBatchLimits limits(long work) {
        return new SparseSpatialSedimentStratigraphy.SliceBatchLimits(32,new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,work));
    }
    private static CausalSpatialJointColumnQuery.Limits joint(long work) {
        return new CausalSpatialJointColumnQuery.Limits(32,4000,200000,10000,200000,POLICY,work);
    }
    public static void main(String[] args) throws Exception {
        cancellationFixture();analytic();
        var p=CausalSpatialJointColumnQueryTest.fixture(true,true);var heights=List.of(2000,1572,1572,1000);
        var out=p.exactSpatialJointCellsAlignedSources(-35,-46,heights,joint(WORK));var expected=out.requireComplete();
        validate(p,-35,-46,heights,expected);
        check(!expected.cells().get(1).pointwiseSourceGeometryAlignmentProved(),"actual nonzero residual cannot be proved aligned");
        check(expected.cells().get(1).sourceOccupancyAlignment().orElseThrow().sourceOnlyM3().numerator().signum()>0,"actual negative source residual has positive source-only geometry");
        validate(p,-35,-46,heights,p.exactSpatialJointCellsAlignedSources(-35,-46,heights,joint(out.workConsumed())).requireComplete());
        var shortWork=p.exactSpatialJointCellsAlignedSources(-35,-46,heights,joint(out.workConsumed()-1));
        check(shortWork.batch().isEmpty()&&shortWork.reason().equals("WORK_EXHAUSTED"),"late joint allowance refuses whole batch");
        cancel(()->p.exactSpatialJointCellsAlignedSources(-35,-46,heights,joint(WORK)));
        var source=p.spatialSedimentStratigraphy().orElseThrow();var slabs=heights.stream().map(y->new SparseSpatialSedimentStratigraphy.VerticalSlab(y,y+1d)).toList();
        var batch=source.certifiedFootprintSlicesAlignedGeometry(-35,-46,-34,-45,slabs,limits(WORK),POLICY);var value=batch.requireComplete();
        check(value.geometry().equals(source.certifiedFootprintSlicesCompiledGeometry(-35,-46,-34,-45,slabs,limits(WORK),POLICY).requireComplete()),"complete exact source receipts and observers unchanged by alignment");
        check(snapshot(source.certifiedFootprintSlicesAlignedGeometry(-35,-46,-34,-45,slabs,limits(batch.workConsumed()),POLICY).requireComplete()).equals(snapshot(value)),"exact total source/alignment allowance");
        var oneShort=source.certifiedFootprintSlicesAlignedGeometry(-35,-46,-34,-45,slabs,limits(batch.workConsumed()-1),POLICY);
        check(oneShort.value().isEmpty()&&oneShort.reason().equals("WORK_EXHAUSTED"),"late source/alignment output work atomic");
        cancel(()->source.certifiedFootprintSlicesAlignedGeometry(-35,-46,-34,-45,slabs,limits(WORK),POLICY));
        check(snapshot(value).equals(snapshot(source.certifiedFootprintSlicesAlignedGeometry(-35,-46,-34,-45,slabs,limits(WORK),POLICY).requireComplete())),"retry after cancellation unchanged");
        ownership(value,Collections.newSetFromMap(new IdentityHashMap<>()));
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var jobs=List.<java.util.concurrent.Callable<String>>of(()->snapshot(source.certifiedFootprintSlicesAlignedGeometry(-35,-46,-34,-45,slabs,limits(WORK),POLICY).requireComplete()),()->snapshot(source.certifiedFootprintSlicesAlignedGeometry(-35,-46,-34,-45,slabs,limits(WORK),POLICY).requireComplete()));
            for(var future:pool.invokeAll(jobs))check(future.get().equals(snapshot(value)),"alignment scratch invocation-local");
        }
        caps(source);mixedHistory();cost(p,heights);
        System.out.println("CAUSAL_SOURCE_OCCUPANCY_ALIGNMENT_OK checks="+checks+" actual_negative_cell=true complete_source_receipts=true signed_zero_not_alignment=true exact_directional_displacement=true native=false saved_activation=false publication=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void validate(CausalRockComponentCompiler.Program p,int x,int z,List<Integer> heights,CausalExactSpatialJointColumnQuery.Batch candidate) {
        var reference=p.exactSpatialJointCellsCompiledSources(x,z,heights,joint(WORK)).requireComplete();
        check(!candidate.observerFingerprint().equals(reference.observerFingerprint()),"stronger aligned executor has distinct observer identity");
        check(candidate.programFingerprint().equals(reference.programFingerprint())&&candidate.phasePlanFingerprint().equals(reference.phasePlanFingerprint())&&candidate.policy().equals(reference.policy())&&candidate.contactProjectionResidualM3().equals(reference.contactProjectionResidualM3())&&candidate.nodalAbsoluteProjectionBoundM3().equals(reference.nodalAbsoluteProjectionBoundM3()),"same program/phase/source numerical facts");
        for(int i=0;i<heights.size();i++) {
            var c=candidate.cells().get(i);var r=reference.cells().get(i);var alignment=c.sourceOccupancyAlignment().orElseThrow();
            check(c.phases().equals(r.phases())&&c.sediment().equals(r.sediment())&&c.geometryResidual().equals(r.geometryResidual())&&c.materialResolution()==r.materialResolution()&&c.admittedGeometryToleranceM3()==r.admittedGeometryToleranceM3(),"old complete phase/source/residual/material/tolerance records unchanged");
            var signed=ExactRational.difference(alignment.phaseOnlyM3(),alignment.sourceOnlyM3(),8192,WORK).requireComplete().exact();
            check(signed.equals(c.geometryResidual().exact()),"directional difference exactly equals independent phase/source signed bulk residual");
            check(alignment.phaseOnlyM3().numerator().signum()>=0&&alignment.sourceOnlyM3().numerator().signum()>=0,"directional mismatch nonnegative");
            boolean aligned=alignment.phaseOnlyM3().isZero()&&alignment.sourceOnlyM3().isZero();
            check(c.pointwiseSourceGeometryAlignmentProved()==aligned,"only zero symmetric difference proves local clipped occupancy");
            var obligations=new ArrayList<>(r.unresolvedObligations());
            if(aligned)obligations.remove(CausalJointColumnQuery.Obligation.SEDIMENT_PHASE_GEOMETRY_ALIGNMENT);
            check(c.unresolvedObligations().equals(obligations),"only independently proved alignment obligation may be removed");
            check(!c.nativeSourceAllocationsKnown()&&!c.intactSourceFabricInheritedBySediment()&&!c.nativeBlockQuantizationPerformed()&&!c.publicationAuthorized()&&!alignment.publicationAuthorized(),"occupancy proof grants no physical/native authority");
        }
        var c=candidate.cells().get(1);var a=c.sourceOccupancyAlignment().orElseThrow();
        System.out.println("SOURCE_OCCUPANCY_ACTUAL x="+x+" z="+z+" y="+c.phases().y()+" signed="+c.geometryResidual().exact()+" phase_only="+a.phaseOnlyM3()+" source_only="+a.sourceOnlyM3()+" aligned="+c.pointwiseSourceGeometryAlignmentProved()+" obligations="+c.unresolvedObligations());
    }
    private static void analytic() throws Exception {
        var slabs=List.of(new SparseSpatialSedimentStratigraphy.VerticalSlab(100,101),new SparseSpatialSedimentStratigraphy.VerticalSlab(13,14),new SparseSpatialSedimentStratigraphy.VerticalSlab(0,100),new SparseSpatialSedimentStratigraphy.VerticalSlab(13,14));
        int fixture=0;
        for(var p:List.of(CausalSpatialStratigraphyTest.analyticProgram(0,0,false,false),CausalSpatialStratigraphyTest.analyticProgram(.25,0,false,false),CausalSpatialStratigraphyTest.analyticProgram(0,.5,false,false),CausalSpatialStratigraphyTest.analyticProgram(0,0,true,false),CausalSpatialStratigraphyTest.analyticProgram(0,0,false,true))) {
            var candidate=p.certifiedFootprintSlicesAlignedGeometry(0,0,1,1,slabs,limits(WORK),POLICY).requireComplete();
            check(candidate.geometry().equals(p.certifiedFootprintSlicesCompiledGeometry(0,0,1,1,slabs,limits(WORK),POLICY).requireComplete()),"flat/sloped/pinch/tiny all complete source records preserved");
            if(fixture++<4)check(candidate.alignment().stream().allMatch(SparseSpatialSedimentStratigraphy.GeometryAlignment::pointwiseSedimentOccupancyAligned),"constructed exact-aligned synthetic contacts really proved zero");
            else {
                check(!candidate.alignment().get(2).pointwiseSedimentOccupancyAligned(),"one-ULP bed shift exposes rounded final surface projection, not exact alignment");
                check(candidate.alignment().get(1).pointwiseSedimentOccupancyAligned(),"same shifted-top model still proves local interior slab occupancy");
            }
            var reversed=p.certifiedFootprintSlicesAlignedGeometry(0,0,1,1,slabs.reversed(),limits(WORK),POLICY).requireComplete();
            check(snapshotAlignment(reversed.alignment()).equals(snapshotAlignment(candidate.alignment().reversed())),"alignment retains request order/repeated records");
        }
    }
    private static void cancellationFixture() throws Exception {
        String base="com.geolab.worldgen.natural.SparseSpatialSedimentStratigraphy$";var columns=new TreeMap<String,Object>();var vertices=new TreeMap<String,Object>();
        var rock=CausalSpatialStratigraphyTest.analyticRock("signed-cancellation",2000);
        for(int i=0;i<4;i++) {
            double x=i==1||i==2?1:0,z=i>=2?1:0,bulk=x==0?.75:1.25;String id="v"+i;
            var event=new SparseSpatialSedimentStratigraphy.Event("synthetic-not-history",0,SparseLandscapeEvolution.TransferKind.DEPOSITION,0);
            var source=new SparseSpatialSedimentStratigraphy.ArealSource("a",rock,.5,1000);
            var layer=CausalSpatialStratigraphyTest.synthetic(base+"NodeLayer",event,1d,List.of(source));
            columns.put(id,CausalSpatialStratigraphyTest.synthetic(base+"NodeColumn",1d,0d,List.of(layer)));
            vertices.put(id,CausalSpatialStratigraphyTest.synthetic("com.geolab.worldgen.natural.SparseHistoryReconstruction$Vertex",id,x,z,0d,bulk,.5,0d,0d));
        }
        var triangles=List.of(new SparseHistoryReconstruction.Triangle("a","v0","v1","v2"),new SparseHistoryReconstruction.Triangle("b","v0","v2","v3"));
        var field=CausalSpatialStratigraphyTest.synthetic("com.geolab.worldgen.natural.SparseHistoryReconstruction$FrozenField",triangles,vertices,"synthetic-cancel-field");
        var p=(SparseSpatialSedimentStratigraphy.Program)CausalSpatialStratigraphyTest.synthetic(base+"Program",field,"synthetic-not-history",columns,1e-8);
        var slabs=List.of(new SparseSpatialSedimentStratigraphy.VerticalSlab(0,2),new SparseSpatialSedimentStratigraphy.VerticalSlab(0,1),new SparseSpatialSedimentStratigraphy.VerticalSlab(1,2),new SparseSpatialSedimentStratigraphy.VerticalSlab(2,3));
        var result=p.certifiedFootprintSlicesAlignedGeometry(0,0,1,1,slabs,limits(WORK),POLICY).requireComplete();
        var full=result.alignment().getFirst();
        check(full.phaseOnlyM3().equals(q(1,16))&&full.sourceOnlyM3().equals(q(1,16))&&!full.pointwiseSedimentOccupancyAligned(),"equal signed whole-cell volume still displaced by exact1/8 cubic metre");
        check(result.geometry().slices().getFirst().bulkM3().equals(q(1,1)),"source full bulk remains unchanged despite displaced phase");
        check(result.alignment().get(1).phaseOnlyM3().isZero()&&result.alignment().get(1).sourceOnlyM3().equals(q(1,16)),"clipped lower half mismatch direction exact");
        check(result.alignment().get(2).sourceOnlyM3().isZero()&&result.alignment().get(2).phaseOnlyM3().equals(q(1,16)),"clipped upper half mismatch direction exact");
        check(result.alignment().get(3).pointwiseSedimentOccupancyAligned(),"remote equal emptiness proved without claiming global top equality");
        System.out.println("SOURCE_OCCUPANCY_CANCELLATION_FIXTURE_OK signed_zero=true symmetric_difference=1/8 refused_alignment=true synthetic_kernel=true accepted_history=false publication=false");
    }
    private static void caps(SparseSpatialSedimentStratigraphy.Program p) throws Exception {
        var reads=new AtomicInteger();var huge=new AbstractList<SparseSpatialSedimentStratigraphy.VerticalSlab>() {
            public int size(){return Integer.MAX_VALUE;}
            public SparseSpatialSedimentStratigraphy.VerticalSlab get(int i){reads.incrementAndGet();throw new AssertionError("oversized request read");}
        };
        var cap=p.certifiedFootprintSlicesAlignedGeometry(-35,-46,-34,-45,huge,limits(WORK),POLICY);
        check(cap.value().isEmpty()&&cap.reason().equals("SLICE_LIMIT")&&cap.workConsumed()==0&&reads.get()==0,"alignment cap before retention/input copy");
        var tiny=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-7,1e-3,12,8,128);
        var flat=CausalSpatialStratigraphyTest.analyticProgram(0,0,false,false);
        var prior=new SparseSpatialSedimentStratigraphy.VerticalSlab(100,101);
        check(flat.certifiedFootprintSlicesAlignedGeometry(0,0,1,1,List.of(prior),limits(WORK),tiny).value().isPresent(),"first128-bit empty observation independently succeeds before late failure");
        var late=flat.certifiedFootprintSlicesAlignedGeometry(0,0,1,1,List.of(prior,prior,new SparseSpatialSedimentStratigraphy.VerticalSlab(Double.MIN_VALUE,1)),limits(WORK),tiny);
        check(late.value().isEmpty()&&late.reason().equals("RATIONAL_BITS_EXHAUSTED"),"late source bit refusal withholds earlier aligned empty result");
        var conflict=CausalPreparedSourceMomentTest.identityFixture(true).certifiedFootprintSlicesAlignedGeometry(0,0,1,1,List.of(prior),limits(WORK),POLICY);
        check(conflict.value().isEmpty()&&conflict.reason().equals("SOURCE_MISMATCH"),"all-empty alignment cannot bypass cross-triangle source/material identity checks");
        var base=CausalPreparedSourceMomentTest.identityFixture(false);String prefix="com.geolab.worldgen.natural.SparseSpatialSedimentStratigraphy$";
        var columns=new TreeMap<String,Object>();
        for(var e:((Map<?,?>)read(base,"columns")).entrySet())columns.put((String)e.getKey(),e.getValue());
        var first=columns.get("v0");var layers=read(first,"layers");
        columns.put("v0",CausalSpatialStratigraphyTest.synthetic(prefix+"NodeColumn",read(first,"area"),(double)read(first,"bedrockY")+1,layers));
        var foreign=(SparseSpatialSedimentStratigraphy.Program)CausalSpatialStratigraphyTest.synthetic(prefix+"Program",read(base,"field"),"synthetic-foreign-bed",columns,1e-8);
        var wrongBed=foreign.certifiedFootprintSlicesAlignedGeometry(0,0,1,1,List.of(prior),limits(WORK),POLICY);
        check(wrongBed.value().isEmpty()&&wrongBed.reason().equals("SOURCE_BED_GEOMETRY_MISMATCH"),"shared geometry fingerprint alone cannot substitute exact source/phase bed equality, even for empty demands");
        var firstLayer=((List<?>)layers).getFirst();
        var invalidLayer=CausalSpatialStratigraphyTest.synthetic(prefix+"NodeLayer",read(firstLayer,"event"),0d,read(firstLayer,"sources"));
        columns.put("v0",CausalSpatialStratigraphyTest.synthetic(prefix+"NodeColumn",read(first,"area"),read(first,"bedrockY"),List.of(invalidLayer)));
        var invalid=(SparseSpatialSedimentStratigraphy.Program)CausalSpatialStratigraphyTest.synthetic(prefix+"Program",read(base,"field"),"synthetic-zero-height-positive-source",columns,1e-8);
        var badStock=invalid.certifiedFootprintSlicesAlignedGeometry(0,0,1,1,List.of(prior),limits(WORK),POLICY);
        check(badStock.value().isEmpty()&&badStock.reason().equals("SOURCE_MISMATCH"),"zero-height positive source cannot hide behind aligned empty demand");
    }
    private static void mixedHistory() {
        var d=CausalSedimentStockTraceTest.declaration();var water=new SparseFinalHydrology.Limits(1000,4000,WORK,96,1e-10,1800);
        var exterior=new CausalWetCompiler.Exterior() {
            public String fingerprint(){return "source-alignment-finite-laboratory-wall-v1";}
            public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q){return NaturalSparseParentPlan.BoundaryWitness.divide(q,"Finite lab, not natural closure");}
        };
        var p=CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepareSpatialStock(CausalRockComponentCompiler.Manifest.from(d,Optional.of(water)),d.output(),exterior,
                new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,WORK)),List.of()).requireComplete();
        int signedZero=0,localMismatch=0,localAligned=0,mixed=0;
        for(int[] cell:new int[][]{{-46,1576,-48},{-46,1577,-48},{-45,1575,-48},{-45,1576,-48},{-45,1577,-48},{-33,1572,-48}}) {
            var heights=List.of(2000,cell[1],cell[1]);var result=p.exactSpatialJointCellsAlignedSources(cell[0],cell[2],heights,joint(WORK)).requireComplete();
            validate(p,cell[0],cell[2],heights,result);var c=result.cells().get(1);
            check(!c.sediment().bulkM3().isZero(),"original mixed-history positive sediment retained");
            if(c.exactCellBulkAgreement())signedZero++;
            if(c.pointwiseSourceGeometryAlignmentProved())localAligned++;else localMismatch++;
            if(c.sediment().sources().layers().stream().flatMap(l->l.sources().stream()).filter(s->s.solidM3().upper()>0).map(s->s.sourceRock().properties().grainDensityKgM3()).distinct().count()>1)mixed++;
        }
        check(signedZero>=2&&mixed>0&&localMismatch>0,"actual signed-zero and truly mixed-density cases retained alongside mismatch");
        System.out.println("SOURCE_OCCUPANCY_MIXED_HISTORY_OK cells=6 signed_zero="+signedZero+" local_mismatch="+localMismatch+" local_aligned="+localAligned+" mixed_density="+mixed+" epochs=3 native=false publication=false");
    }
    private static void ownership(Object v,Set<Object> seen) throws Exception {
        if(v==null||!seen.add(v))return;
        if(v instanceof Optional<?> o){if(o.isPresent())ownership(o.orElseThrow(),seen);return;}
        if(v instanceof Collection<?> c){for(var e:c)ownership(e,seen);return;}
        var type=v.getClass();if(!type.getName().startsWith("com.geolab."))return;
        check(!Set.of("Program","ContactDifference","ContactField","HorizontalFootprint","FrozenField").contains(type.getSimpleName()),"no owner or compiled contact scratch retained");
        for(var f:type.getDeclaredFields())if(!Modifier.isStatic(f.getModifiers())) {check(Modifier.isFinal(f.getModifiers()),"immutable evidence fields");f.setAccessible(true);ownership(f.get(v),seen);}
    }
    private record Cost(long ns,long bytes,long work,CausalExactSpatialJointColumnQuery.Batch value) { }
    private static Cost measured(CausalRockComponentCompiler.Program p,List<Integer> heights,boolean aligned) {
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();
        long before=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();
        var out=aligned?p.exactSpatialJointCellsAlignedSources(-35,-46,heights,joint(WORK)):p.exactSpatialJointCellsCompiledSources(-35,-46,heights,joint(WORK));var value=out.requireComplete();
        return new Cost(System.nanoTime()-start,bean.getThreadAllocatedBytes(thread)-before,out.workConsumed(),value);
    }
    private static void cost(CausalRockComponentCompiler.Program p,List<Integer> heights) {
        long[] referenceNs=new long[8],alignedNs=new long[8],referenceBytes=new long[8],alignedBytes=new long[8];long referenceWork=0,alignedWork=0;
        for(int i=-4;i<8;i++) {
            Cost reference,aligned;
            if((i&1)==0){reference=measured(p,heights,false);aligned=measured(p,heights,true);}
            else{aligned=measured(p,heights,true);reference=measured(p,heights,false);}
            for(int j=0;j<heights.size();j++)check(reference.value.cells().get(j).sediment().equals(aligned.value.cells().get(j).sediment())
                    &&reference.value.cells().get(j).phases().equals(aligned.value.cells().get(j).phases())
                    &&reference.value.cells().get(j).geometryResidual().equals(aligned.value.cells().get(j).geometryResidual()),"paired proof measurement retains all original phase/source/residual records");
            if(i>=0){referenceNs[i]=reference.ns;alignedNs[i]=aligned.ns;referenceBytes[i]=reference.bytes;alignedBytes[i]=aligned.bytes;referenceWork=reference.work;alignedWork=aligned.work;}
        }
        System.out.println("SOURCE_OCCUPANCY_PAIRED_COST reference_ns="+Arrays.toString(referenceNs)+" aligned_ns="+Arrays.toString(alignedNs)+" reference_thread_bytes="+Arrays.toString(referenceBytes)+" aligned_thread_bytes="+Arrays.toString(alignedBytes)+" reference_work="+referenceWork+" aligned_work="+alignedWork+" cells="+heights.size()+" warmup_pairs=4 measured_pairs=8 alternating=true includes_phase_source_alignment_compile=true upstream_history=false native=false full=false render=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static ExactRational q(long n,long d){return new ExactRational(BigInteger.valueOf(n),BigInteger.valueOf(d));}
    private static Object read(Object value,String name) throws ReflectiveOperationException {var field=value.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(value);}
    private static String snapshotAlignment(List<SparseSpatialSedimentStratigraphy.GeometryAlignment> values){return values.stream().map(a->a.phaseOnlyM3()+"/"+a.sourceOnlyM3()+"/"+a.pointwiseSedimentOccupancyAligned()).toList().toString();}
    private static String snapshot(SparseSpatialSedimentStratigraphy.AlignedGeometryBatch b){return b.geometry()+"/"+snapshotAlignment(b.alignment());}
    private static void cancel(Supplier<?> action) {
        var sites=new AtomicInteger();PlanningCancellation.run(()->{sites.incrementAndGet();return false;},action);
        for(int at:new int[]{1,Math.max(1,sites.get()/2),Math.max(1,sites.get()-1)}) {
            var calls=new AtomicInteger();boolean cancelled=false;
            try{PlanningCancellation.run(()->calls.incrementAndGet()>=at,action);}catch(PlanningCancellation.Cancelled e){cancelled=true;}
            check(cancelled,"early/middle/late alignment cancellation atomic");
        }
    }
    private static void check(boolean value,String reason){checks++;if(!value)throw new AssertionError(reason);}
}
