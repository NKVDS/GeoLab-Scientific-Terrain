package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** Paired complete source receipts; no native/world or production activation. */
public final class CausalCompiledSourceColumnTest {
    private static long checks;
    private static final long WORK=4_000_000;
    private static final double Y=0x1.8852bdf1c47cfp10;
    private static final SparseSpatialSedimentStratigraphy.IntegrationPolicy POLICY=CausalSpatialJointColumnQueryTest.POLICY;
    private static final CausalWetCompiler.Exterior LAB=new CausalWetCompiler.Exterior() {
        public String fingerprint(){return "compiled-source-column-finite-laboratory-wall-v1";}
        public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q){return NaturalSparseParentPlan.BoundaryWitness.divide(q,"Finite lab, not natural closure");}
    };
    private static SparseSpatialSedimentStratigraphy.SliceBatchLimits limits(long work) {
        return new SparseSpatialSedimentStratigraphy.SliceBatchLimits(32,new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,work));
    }
    private static CausalSpatialJointColumnQuery.Limits jointLimits(long work) {
        return new CausalSpatialJointColumnQuery.Limits(32,4000,200000,10000,200000,POLICY,work);
    }
    private static SparseSpatialSedimentStratigraphy.Outcome<SparseSpatialSedimentStratigraphy.CertifiedGeometryBatch> query(
            SparseSpatialSedimentStratigraphy.Program p,double x,double z,List<SparseSpatialSedimentStratigraphy.VerticalSlab> slabs,boolean compiled,long work) {
        return compiled?p.certifiedFootprintSlicesCompiledGeometry(x,z,x+1,z+1,slabs,limits(work),POLICY)
                :p.certifiedFootprintSlicesPreparedGeometry(x,z,x+1,z+1,slabs,limits(work),POLICY);
    }
    public static void main(String[] args) throws Exception {
        analytic();identities();refusals();
        var declaration=CausalSpatialStratigraphyTest.fixture();
        var p=CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepareSpatialStock(
                CausalRockComponentCompiler.Manifest.from(declaration,Optional.empty()),declaration.output(),LAB,
                new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK),
                new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,WORK)),List.of()).requireComplete().spatialSedimentStratigraphy().orElseThrow();
        var slabs=new ArrayList<SparseSpatialSedimentStratigraphy.VerticalSlab>();
        for(int i=0;i<8;i++)slabs.add(new SparseSpatialSedimentStratigraphy.VerticalSlab(Y+i-3,Y+i-2));
        int positive=0;
        for(int dz=-2;dz<=2;dz++)for(int dx=-2;dx<=2;dx++) {
            var reference=query(p,-32+dx,-32+dz,slabs,false,WORK).requireComplete();
            var candidate=query(p,-32+dx,-32+dz,slabs,true,WORK).requireComplete();
            check(candidate.equals(reference),"25 actual neighboring source batches: complete receipt/source/mass/identity equality");
            if(candidate.slices().stream().anyMatch(s->!s.bulkM3().isZero()))positive++;
        }
        check(positive==25,"all25 neighbors positive, not all-empty shortcut");
        var out=query(p,-32,-32,slabs,true,WORK);var expected=out.requireComplete();
        check(query(p,-32,-32,slabs,true,out.workConsumed()).requireComplete().equals(expected),"exact total compiled preparation/integration/receipt allowance");
        var shortWork=query(p,-32,-32,slabs,true,out.workConsumed()-1);
        check(shortWork.value().isEmpty()&&shortWork.reason().equals("WORK_EXHAUSTED"),"one-short late failure exposes no prefix");
        cancel(()->query(p,-32,-32,slabs,true,WORK));
        check(query(p,-32,-32,slabs,true,WORK).requireComplete().equals(expected),"deterministic retry after cancellation");
        ownership(expected,Collections.newSetFromMap(new IdentityHashMap<>()));
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(3)) {
            var jobs=new ArrayList<java.util.concurrent.Callable<SparseSpatialSedimentStratigraphy.CertifiedGeometryBatch>>();
            for(int i=0;i<6;i++)jobs.add(()->query(p,-32,-32,slabs,true,WORK).requireComplete());
            for(var f:pool.invokeAll(jobs))check(f.get().equals(expected),"no mutable shared compiled scratch");
        }
        var mutable=new ArrayList<>(slabs);var retained=query(p,-32,-32,mutable,true,WORK).requireComplete();mutable.clear();
        check(retained.equals(expected),"caller input mutation cannot change retained receipt");
        rejects(UnsupportedOperationException.class,()->retained.slices().clear());
        caps(p);joins();mixedHistory();
        cost("eight",p,slabs);cost("single",p,List.of(slabs.get(3)));
        cost("repeated_eight",p,Collections.nCopies(8,slabs.get(3)));
        cost("empty",p,List.of(new SparseSpatialSedimentStratigraphy.VerticalSlab(2000,2001)));
        System.out.println("CAUSAL_COMPILED_SOURCE_COLUMNS_OK checks="+checks+" positive_neighbors="+positive
                +" complete_exact_receipts=true source_mass_independent=true scratch_per_invocation=true native=false saved_activation=false publication=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void analytic() throws Exception {
        var slabs=List.of(new SparseSpatialSedimentStratigraphy.VerticalSlab(100,101),new SparseSpatialSedimentStratigraphy.VerticalSlab(13,14),
                new SparseSpatialSedimentStratigraphy.VerticalSlab(9,21),new SparseSpatialSedimentStratigraphy.VerticalSlab(13,14),
                new SparseSpatialSedimentStratigraphy.VerticalSlab(10,Math.nextUp(10d)));
        for(var p:List.of(CausalSpatialStratigraphyTest.analyticProgram(0,0,false,false),CausalSpatialStratigraphyTest.analyticProgram(.25,0,false,false),
                CausalSpatialStratigraphyTest.analyticProgram(0,.5,false,false),CausalSpatialStratigraphyTest.analyticProgram(0,0,true,false),CausalSpatialStratigraphyTest.analyticProgram(0,0,false,true))) {
            var out=p.certifiedFootprintSlicesCompiledGeometry(0,0,2,2,slabs,limits(WORK),POLICY);var expected=out.requireComplete();
            check(expected.equals(p.certifiedFootprintSlicesPreparedGeometry(0,0,2,2,slabs,limits(WORK),POLICY).requireComplete()),"sloped/pinch/tiny/full/partial/repeated/empty analytic exact receipts equal");
            check(expected.slices().stream().map(SparseSpatialSedimentStratigraphy.CertifiedGeometrySlice::sources).toList().equals(
                    p.certifiedFootprintSlicesCompiledMoments(0,0,2,2,slabs,limits(WORK),POLICY).requireComplete().slices()),"compiled source-only API identical to receipts");
            var reversed=p.certifiedFootprintSlicesCompiledGeometry(0,0,2,2,slabs.reversed(),limits(WORK),POLICY).requireComplete();
            check(reversed.slices().equals(expected.slices().reversed()),"input order retained without reordering sources");
            check(p.certifiedFootprintSlicesCompiledGeometry(0,0,2,2,slabs,limits(out.workConsumed()),POLICY).requireComplete().equals(expected),"analytic exact work allowance");
            check(p.certifiedFootprintSlicesCompiledGeometry(0,0,2,2,slabs,limits(out.workConsumed()-1),POLICY).value().isEmpty(),"analytic late shortage atomic");
        }
    }
    private static void identities() throws Exception {
        var slabs=List.of(new SparseSpatialSedimentStratigraphy.VerticalSlab(0,1),new SparseSpatialSedimentStratigraphy.VerticalSlab(100,101));
        var p=CausalPreparedSourceMomentTest.identityFixture(false);
        var out=p.certifiedFootprintSlicesCompiledGeometry(0,0,2,2,slabs,limits(WORK),POLICY).requireComplete();
        check(out.equals(p.certifiedFootprintSlicesPreparedGeometry(0,0,2,2,slabs,limits(WORK),POLICY).requireComplete()),"all original zero-source metadata preserved after envelope skip");
        check(out.slices().getFirst().sources().layers().getFirst().sources().stream().anyMatch(s->s.id().equals("a")&&s.solidM3().upper()==0),"zero-source identity actually exercised alongside positive event");
        var bad=CausalPreparedSourceMomentTest.identityFixture(true);
        for(var request:List.of(slabs,slabs.subList(1,2))) {
            var refused=bad.certifiedFootprintSlicesCompiledGeometry(0,0,2,2,request,limits(WORK),POLICY);
            check(refused.value().isEmpty()&&refused.reason().equals("SOURCE_MISMATCH"),"cross-triangle material conflict refused even for all-empty demands");
        }
    }
    private static void refusals() throws Exception {
        var flat=CausalSpatialStratigraphyTest.analyticProgram(0,0,false,false);var wedge=CausalSpatialStratigraphyTest.analyticProgram(0,.5,false,false);
        var precise=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-40,1e-40,0,1,8192);
        var bits=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-7,1e-3,12,8,128);
        var prior=new SparseSpatialSedimentStratigraphy.VerticalSlab(100,101);
        var width=flat.certifiedFootprintSlicesCompiledGeometry(.1,.1,.5,.4,List.of(prior,new SparseSpatialSedimentStratigraphy.VerticalSlab(11,Math.nextUp(11d))),limits(WORK),precise);
        check(width.value().isEmpty()&&width.reason().equals("OUTPUT_PRECISION_UNRESOLVED"),"late directed width failure has no prefix");
        var depth=wedge.certifiedFootprintSlicesCompiledGeometry(0,0,2,2,List.of(prior,new SparseSpatialSedimentStratigraphy.VerticalSlab(13,14)),limits(WORK),precise);
        check(depth.value().isEmpty()&&depth.reason().equals("INTEGRATION_DEPTH_EXHAUSTED"),"partial-source required depth unchanged");
        var rational=flat.certifiedFootprintSlicesCompiledGeometry(0,0,1,1,List.of(prior,new SparseSpatialSedimentStratigraphy.VerticalSlab(Double.MIN_VALUE,1)),limits(WORK),bits);
        check(rational.value().isEmpty()&&rational.reason().equals("RATIONAL_BITS_EXHAUSTED"),"late unrepresentable request withholds prior empty receipt");
        var afterReuse=flat.certifiedFootprintSlicesCompiledGeometry(0,0,1,1,List.of(prior,prior,new SparseSpatialSedimentStratigraphy.VerticalSlab(Double.MIN_VALUE,1)),limits(WORK),bits);
        check(afterReuse.value().isEmpty()&&afterReuse.reason().equals("RATIONAL_BITS_EXHAUSTED"),"late failure also discards previously reused receipts");
        var emptyRequest=List.of(prior,prior,new SparseSpatialSedimentStratigraphy.VerticalSlab(-100,-99));
        check(flat.certifiedFootprintSlicesCompiledGeometry(0,0,1,1,emptyRequest,limits(WORK),bits).requireComplete().equals(
                flat.certifiedFootprintSlicesPreparedGeometry(0,0,1,1,emptyRequest,limits(WORK),bits).requireComplete()),"all-empty compilation preserves original rational admission and observer records");
    }
    private static void caps(SparseSpatialSedimentStratigraphy.Program p) {
        var reads=new AtomicInteger();var huge=new AbstractList<SparseSpatialSedimentStratigraphy.VerticalSlab>() {
            public int size(){return Integer.MAX_VALUE;}
            public SparseSpatialSedimentStratigraphy.VerticalSlab get(int i){reads.incrementAndGet();throw new AssertionError("oversized input read");}
        };
        var out=query(p,-32,-32,huge,true,WORK);
        check(out.value().isEmpty()&&out.reason().equals("SLICE_LIMIT")&&out.workConsumed()==0&&reads.get()==0,"cap before caller reads or column retention");
        for(var q:List.of(new SparseSpatialSedimentStratigraphy.QueryLimits(1,10000,200000,WORK),new SparseSpatialSedimentStratigraphy.QueryLimits(4000,1,200000,WORK),new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,1,WORK))) {
            var cap=p.certifiedFootprintSlicesCompiledGeometry(-64,-64,32,32,List.of(new SparseSpatialSedimentStratigraphy.VerticalSlab(-1e6,1e6)),new SparseSpatialSedimentStratigraphy.SliceBatchLimits(32,q),POLICY);
            check(cap.value().isEmpty()&&cap.reason().equals("STRUCTURE_LIMIT"),"source/candidate caps before unbounded compiled scratch");
        }
        var outside=query(p,-65,-64,List.of(new SparseSpatialSedimentStratigraphy.VerticalSlab(0,1)),true,WORK);
        check(outside.value().isEmpty()&&outside.reason().equals("SUPPORT_UNKNOWN"),"no extrapolation beyond admitted support");
    }
    private static void joins() {
        var p=CausalSpatialJointColumnQueryTest.fixture(true,true);var heights=List.of(2000,1572,1572,1000);
        var out=p.exactSpatialJointCellsCompiledSources(-35,-46,heights,jointLimits(WORK));var expected=out.requireComplete();
        equalJoint(expected,p.exactSpatialJointCells(-35,-46,heights,jointLimits(WORK)).requireComplete());
        equalJoint(expected,p.exactSpatialJointCellsCompiledSources(-35,-46,heights,jointLimits(out.workConsumed())).requireComplete());
        var shortWork=p.exactSpatialJointCellsCompiledSources(-35,-46,heights,jointLimits(out.workConsumed()-1));
        check(shortWork.batch().isEmpty()&&shortWork.reason().equals("WORK_EXHAUSTED"),"whole joint late shortage atomic");
        cancel(()->p.exactSpatialJointCellsCompiledSources(-35,-46,heights,jointLimits(WORK)));
        check(!expected.publicationAuthorized()&&!expected.nativeBlockQuantizationPerformed(),"compiled execution grants no native authority");
        var componentCap=new CausalSpatialJointColumnQuery.Limits(32,4000,1,10000,200000,POLICY,WORK);
        var component=p.exactSpatialJointCellsCompiledSources(-35,-46,heights,componentCap);
        check(component.batch().isEmpty()&&component.reason().equals("SOURCE_COMPONENT_LIMIT"),"late component cap withholds prior source cells under reuse");
        var bitPolicy=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-7,1e-3,12,8,128);
        var bits=p.exactSpatialJointCellsCompiledSources(-35,-46,heights,new CausalSpatialJointColumnQuery.Limits(32,4000,200000,10000,200000,bitPolicy,WORK));
        check(bits.batch().isEmpty()&&bits.reason().contains("RATIONAL_BITS_EXHAUSTED"),"compiled joint retains exact rational policy refusal");
        costJoint(p,heights);
    }
    private static void mixedHistory() {
        var d=CausalSedimentStockTraceTest.declaration();var water=new SparseFinalHydrology.Limits(1000,4000,WORK,96,1e-10,1800);
        var p=CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepareSpatialStock(CausalRockComponentCompiler.Manifest.from(d,Optional.of(water)),d.output(),LAB,
                new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,WORK)),List.of()).requireComplete();
        int positive=0,mixed=0,attempted=0,workSaved=0;var refused=new TreeMap<String,Integer>();
        outer:for(int z=-48;z<16;z++)for(int x=-48;x<16;x++) {
            var inventory=p.spatialSedimentStratigraphy().orElseThrow().inventory(x,z,x+1d,z+1d,limits(WORK).query()).requireComplete();
            if(inventory.solidM3()==0)continue;
            if(positive>=3&&inventory.layers().stream().flatMap(l->l.sources().stream()).filter(s->s.solidM3()>0).map(s->s.sourceRock().properties().grainDensityKgM3()).distinct().count()<2)continue;
            check(++attempted<=64,"bounded search retains actual mixed-history cases");
            int y=(int)Math.floor(p.sample(x+.5,z+.5).terrain().bedrockYMetres());
            for(int h=y-1;h<=y+2;h++) {
                var heights=List.of(2000,h,h);var reference=p.exactSpatialJointCells(x,z,heights,jointLimits(WORK));var candidate=p.exactSpatialJointCellsCompiledSources(x,z,heights,jointLimits(WORK));
                if(reference.batch().isEmpty()) {
                    if(reference.reason().equals("SPATIAL_WORK_EXHAUSTED")&&candidate.batch().isPresent()) {
                        for(int i=0;i<heights.size();i++) {
                            var single=p.exactSpatialJointCells(x,z,List.of(heights.get(i)),jointLimits(WORK)).requireComplete();
                            equalCell(candidate.requireComplete().cells().get(i),single.cells().getFirst());
                        }
                        workSaved++;continue;
                    }
                    check(candidate.batch().isEmpty()&&candidate.reason().equals(reference.reason()),"same explicit scientific/finite-policy mixed refusal");
                    refused.merge(candidate.reason(),1,Integer::sum);continue;
                }
                equalJoint(candidate.requireComplete(),reference.requireComplete());
                var cell=candidate.requireComplete().cells().get(1);if(cell.sediment().bulkM3().isZero())continue;
                if(cell.sediment().sources().layers().stream().flatMap(l->l.sources().stream()).filter(s->s.solidM3().upper()>0).map(s->s.sourceRock().properties().grainDensityKgM3()).distinct().count()>1)mixed++;
                if(++positive>=3&&mixed>0)break outer;
            }
        }
        check(positive>=3&&mixed>0,"original three-epoch mixed-density positive source cells retained");
        System.out.println("COMPILED_SOURCE_MIXED_HISTORY_OK positive_cells="+positive+" mixed_density_cells="+mixed+" refusals="+refused+" old_work_refused_candidate_complete="+workSaved+" epochs=3 publication=false");
    }
    private static void equalJoint(CausalExactSpatialJointColumnQuery.Batch a,CausalExactSpatialJointColumnQuery.Batch b) {
        check(CausalExactSpatialJointColumnQueryTest.snapshot(a).equals(CausalExactSpatialJointColumnQueryTest.snapshot(b)),"complete joint phase/source/geometry/residual/material/obligation/observer equality");
        check(a.policy().equals(b.policy())&&a.phasePlanFingerprint().equals(b.phasePlanFingerprint())&&a.contactProjectionResidualM3().equals(b.contactProjectionResidualM3())&&a.nodalAbsoluteProjectionBoundM3().equals(b.nodalAbsoluteProjectionBoundM3()),"joint policies and projection diagnostics unchanged");
        for(int i=0;i<a.cells().size();i++) {
            equalCell(a.cells().get(i),b.cells().get(i));
        }
    }
    private static void equalCell(CausalExactSpatialJointColumnQuery.Cell x,CausalExactSpatialJointColumnQuery.Cell y) {
            check(x.phases().equals(y.phases())&&x.sediment().equals(y.sediment())&&x.geometryResidual().equals(y.geometryResidual())
                    &&x.materialResolution()==y.materialResolution()&&x.unresolvedObligations().equals(y.unresolvedObligations()),"cell complete exact source/phase records and unresolved obligations unchanged");
            check(x.admittedGeometryToleranceM3()==y.admittedGeometryToleranceM3()&&x.intactRock().isPresent()==y.intactRock().isPresent(),"tolerance and intact capability unchanged");
            if(x.intactRock().isPresent()) {
                var r=x.intactRock().orElseThrow();var s=y.intactRock().orElseThrow();
                check(r.finalGeometryFingerprint().equals(s.finalGeometryFingerprint())&&r.queryFingerprint().equals(s.queryFingerprint()),"whole rock source identity unchanged");
                var rp=r.properties();var sp=s.properties();
                check(rp.x()==sp.x()&&rp.y()==sp.y()&&rp.z()==sp.z()&&rp.programFingerprint().equals(sp.programFingerprint())
                        &&rp.historyFingerprint().equals(sp.historyFingerprint())&&rp.referenceMaterial().equals(sp.referenceMaterial())
                        &&rp.normalEnvelope().equals(sp.normalEnvelope())&&rp.solidFraction()==sp.solidFraction()
                        &&rp.massPerBulkCubicMetreKg()==sp.massPerBulkCubicMetreKg(),"whole rock source properties unchanged");
            }
            check(!x.pointwiseSourceGeometryAlignmentProved()&&!x.nativeSourceAllocationsKnown()&&!x.intactSourceFabricInheritedBySediment()&&!x.nativeBlockQuantizationPerformed()&&!x.publicationAuthorized(),"no fabricated scientific or native capability");
    }
    private static void cancel(Supplier<?> action) {
        var sites=new AtomicInteger();PlanningCancellation.run(()->{sites.incrementAndGet();return false;},action);
        for(int at:new int[]{1,Math.max(1,sites.get()/2),Math.max(1,sites.get()-1)}) {
            var calls=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->calls.incrementAndGet()>=at,action));
        }
    }
    private static void ownership(Object value,Set<Object> seen) throws Exception {
        if(value==null||!seen.add(value))return;
        if(value instanceof Optional<?> o){if(o.isPresent())ownership(o.orElseThrow(),seen);return;}
        if(value instanceof Collection<?> c){for(var e:c)ownership(e,seen);return;}
        if(value instanceof Map<?,?> m){for(var e:m.entrySet()){ownership(e.getKey(),seen);ownership(e.getValue(),seen);}return;}
        var type=value.getClass();if(!type.getName().startsWith("com.geolab."))return;
        check(!Set.of("ColumnGeometry","ColumnExpansion","HorizontalFootprint","PreparedMomentFootprint","FrozenField","Program").contains(type.getSimpleName()),"no compiled scratch or program owners in receipts");
        for(var field:type.getDeclaredFields())if(!Modifier.isStatic(field.getModifiers())) {
            check(Modifier.isFinal(field.getModifiers()),"immutable output fields");field.setAccessible(true);ownership(field.get(value),seen);
        }
    }
    private record Cost(long ns,long bytes,long work,Object value) { }
    private static Cost measured(Supplier<SparseSpatialSedimentStratigraphy.Outcome<SparseSpatialSedimentStratigraphy.CertifiedGeometryBatch>> action) {
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();
        long before=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();var out=action.get();var value=out.requireComplete();
        return new Cost(System.nanoTime()-start,bean.getThreadAllocatedBytes(thread)-before,out.workConsumed(),value);
    }
    private static void cost(String name,SparseSpatialSedimentStratigraphy.Program p,List<SparseSpatialSedimentStratigraphy.VerticalSlab> slabs) {
        long[] oldNs=new long[8],newNs=new long[8],oldBytes=new long[8],newBytes=new long[8];long oldWork=0,newWork=0;
        for(int i=-4;i<8;i++) {
            Cost reference,candidate;
            if((i&1)==0){reference=measured(()->query(p,-32,-32,slabs,false,WORK));candidate=measured(()->query(p,-32,-32,slabs,true,WORK));}
            else{candidate=measured(()->query(p,-32,-32,slabs,true,WORK));reference=measured(()->query(p,-32,-32,slabs,false,WORK));}
            check(reference.value.equals(candidate.value),"paired measured complete receipts identical");
            if(i>=0){oldNs[i]=reference.ns;newNs[i]=candidate.ns;oldBytes[i]=reference.bytes;newBytes[i]=candidate.bytes;oldWork=reference.work;newWork=candidate.work;}
        }
        System.out.println("COMPILED_SOURCE_PAIRED_COST case="+name+" reference_ns="+Arrays.toString(oldNs)+" compiled_ns="+Arrays.toString(newNs)+" reference_thread_bytes="+Arrays.toString(oldBytes)+" compiled_thread_bytes="+Arrays.toString(newBytes)+" reference_work="+oldWork+" compiled_work="+newWork+" slabs="+slabs.size()+" warmup_pairs=4 measured_pairs=8 alternating=true includes_column_compile=true includes_exact_receipts=true upstream_history=false native=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void costJoint(CausalRockComponentCompiler.Program p,List<Integer> heights) {
        long[] oldNs=new long[8],newNs=new long[8],oldBytes=new long[8],newBytes=new long[8];long oldWork=0,newWork=0;
        for(int i=-4;i<8;i++) {
            Cost reference,candidate;
            if((i&1)==0){reference=measuredJoint(p,heights,false);candidate=measuredJoint(p,heights,true);}
            else{candidate=measuredJoint(p,heights,true);reference=measuredJoint(p,heights,false);}
            equalJoint((CausalExactSpatialJointColumnQuery.Batch)candidate.value,(CausalExactSpatialJointColumnQuery.Batch)reference.value);
            if(i>=0){oldNs[i]=reference.ns;newNs[i]=candidate.ns;oldBytes[i]=reference.bytes;newBytes[i]=candidate.bytes;oldWork=reference.work;newWork=candidate.work;}
        }
        System.out.println("COMPILED_SOURCE_JOIN_PAIRED_COST reference_ns="+Arrays.toString(oldNs)+" compiled_ns="+Arrays.toString(newNs)+" reference_thread_bytes="+Arrays.toString(oldBytes)+" compiled_thread_bytes="+Arrays.toString(newBytes)+" reference_work="+oldWork+" compiled_work="+newWork+" cells="+heights.size()+" warmup_pairs=4 measured_pairs=8 alternating=true includes_phase_compile=true includes_column_compile=true upstream_history=false native=false full=false render=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static Cost measuredJoint(CausalRockComponentCompiler.Program p,List<Integer> heights,boolean compiled) {
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();
        long before=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();
        var out=compiled?p.exactSpatialJointCellsCompiledSources(-35,-46,heights,jointLimits(WORK)):p.exactSpatialJointCells(-35,-46,heights,jointLimits(WORK));
        var value=out.requireComplete();return new Cost(System.nanoTime()-start,bean.getThreadAllocatedBytes(thread)-before,out.workConsumed(),value);
    }
    private static void rejects(Class<? extends Throwable> type,Runnable action){try{action.run();}catch(Throwable e){check(type.isInstance(e),"expected "+type+" got "+e);return;}throw new AssertionError("expected "+type);}
    private static void check(boolean value,String reason){checks++;if(!value)throw new AssertionError(reason);}
}
