package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.Modifier;
import java.math.BigInteger;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** Independent whole-window stock versus a disjoint per-height allocation. */
public final class CausalSedimentSourcePartitionTest {
    private static long checks;
    private static final long WORK=8_000_000;
    private static final SparseSpatialSedimentStratigraphy.IntegrationPolicy POLICY=CausalSpatialJointColumnQueryTest.POLICY;
    private static final CausalWetCompiler.Exterior LAB=new CausalWetCompiler.Exterior() {
        public String fingerprint(){return "source-partition-finite-lab-v1";}
        public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q){return NaturalSparseParentPlan.BoundaryWitness.divide(q,"Finite lab, not natural closure");}
    };
    private static SparseSedimentSourcePartition.Limits limits(long work) {
        return new SparseSedimentSourcePartition.Limits(32,200000,new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,work));
    }
    private static SparseSedimentSourcePartition.Outcome query(SparseSpatialSedimentStratigraphy.Program p,double x,double z,int y,int count,long work) {
        return SparseSedimentSourcePartition.compile(p,x,z,x+1,z+1,y,count,limits(work),POLICY);
    }
    public static void main(String[] args) throws Exception {
        analytic();negatives();
        var declaration=CausalSpatialStratigraphyTest.fixture();var component=component(declaration);var p=component.spatialSedimentStratigraphy().orElseThrow();
        componentApi(component,declaration);
        int positive=0;
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++) {
            var result=query(p,-32+dx,-32+dz,1568,8,WORK);var v=result.requireComplete();validate(v,p,-32+dx,-32+dz);
            if(!v.parent().bulkM3().isZero())positive++;
        }
        check(positive==9,"nine actual positive accepted-history partitions");
        var outcome=query(p,-32,-32,1568,8,WORK);var expected=outcome.requireComplete();
        check(snapshot(query(p,-32,-32,1568,8,outcome.workConsumed()).requireComplete()).equals(snapshot(expected)),"exact combined allowance");
        var shortage=query(p,-32,-32,1568,8,outcome.workConsumed()-1);
        check(shortage.partition().isEmpty()&&shortage.reason().equals("WORK_EXHAUSTED"),"one-short late output failure exposes no cell prefix");
        cancel(()->query(p,-32,-32,1568,8,WORK));
        check(snapshot(query(p,-32,-32,1568,8,WORK).requireComplete()).equals(snapshot(expected)),"retry has no prior partial allocation");
        owner(expected,Collections.newSetFromMap(new IdentityHashMap<>()));
        rejects(UnsupportedOperationException.class,()->expected.cells().clear());rejects(UnsupportedOperationException.class,()->expected.sources().clear());
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(3)) {
            var jobs=new ArrayList<java.util.concurrent.Callable<String>>();for(int i=0;i<6;i++)jobs.add(()->snapshot(query(p,-32,-32,1568,8,WORK).requireComplete()));
            for(var f:pool.invokeAll(jobs))check(f.get().equals(snapshot(expected)),"independent parallel allocation receipts, not shared spending");
        }
        mixed();partitionedJoint();cost(p);
        System.out.println("CAUSAL_SEDIMENT_SOURCE_PARTITION_OK checks="+checks+" positive_neighbors="+positive
                +" disjoint_contiguous_cells=true exact_layer_bulk_partition=true independent_parent_source_balances=true aggregate_width_not_widened=true global_stock_spent=false native=false publication=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static SparseSpatialSedimentStratigraphy.Program program(CausalRockEvolutionCompiler.Declaration d) {
        return component(d).spatialSedimentStratigraphy().orElseThrow();
    }
    private static CausalRockComponentCompiler.Program component(CausalRockEvolutionCompiler.Declaration d) {
        return component(d,false);
    }
    private static CausalRockComponentCompiler.Program component(CausalRockEvolutionCompiler.Declaration d,boolean water) {
        return CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepareSpatialStock(CausalRockComponentCompiler.Manifest.from(d,
                water?Optional.of(new SparseFinalHydrology.Limits(1000,4000,WORK,96,1e-10,1800)):Optional.empty()),d.output(),LAB,
                new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,WORK)),List.of()).requireComplete();
    }
    private static void componentApi(CausalRockComponentCompiler.Program component,CausalRockEvolutionCompiler.Declaration d) {
        var direct=query(component.spatialSedimentStratigraphy().orElseThrow(),-32,-32,1568,8,WORK);
        var via=component.partitionSedimentSources(-32,-32,1568,8,limits(WORK),POLICY);
        check(snapshot(direct.requireComplete()).equals(snapshot(via.requireComplete()))&&direct.workConsumed()==via.workConsumed(),"component route preserves complete receipt and total charge");
        var capped=component.partitionSedimentSources(-32,-32,1568,8,limits(via.workConsumed()-1),POLICY);
        check(capped.partition().isEmpty()&&capped.reason().equals("WORK_EXHAUSTED"),"component route has no hidden fallback or successful prefix");
        var legacy=CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepareSurfaceStratified(CausalRockComponentCompiler.Manifest.from(d,Optional.empty()),d.output(),LAB,
                new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK)),List.of()).requireComplete();
        var unavailable=legacy.partitionSedimentSources(-32,-32,1568,8,limits(WORK),POLICY);
        check(unavailable.partition().isEmpty()&&unavailable.reason().equals("SPATIAL_STRATA_CAPABILITY_UNAVAILABLE")&&unavailable.workConsumed()==0,"missing spatial capability is explicit and does no work");
        cancel(()->component.partitionSedimentSources(-32,-32,1568,8,limits(WORK),POLICY));
        rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->true,()->legacy.partitionSedimentSources(-32,-32,1568,8,limits(WORK),POLICY)));
        check(component.partitionedSpatialJointCells(-32,-32,1568,8,joint(POLICY,WORK)).reason().equals("WATER_CAPABILITY_UNAVAILABLE"),"joint partition does not fabricate absent water capability");
        check(legacy.partitionedSpatialJointCells(-32,-32,1568,8,joint(POLICY,WORK)).reason().equals("SPATIAL_STRATA_CAPABILITY_UNAVAILABLE"),"joint partition does not fall back to nodal sources");
    }
    private static void analytic() throws Exception {
        var flat=CausalSpatialStratigraphyTest.analyticProgram(0,0,false,false);
        var result=SparseSedimentSourcePartition.compile(flat,0,0,2,2,9,8,limits(WORK),POLICY).requireComplete();
        check(result.parent().bulkM3().equals(exact(24)),"independent full-layer24m3 bulk oracle");
        exactBalance(result.solidM3(),exact(12));exactBalance(result.massKg(),exact(31500));
        check(result.sources().size()==4&&result.layers().size()==2,"events retain separate same-ID sources");
        for(var s:result.sources()) {
            long solidNumerator=s.event().step()==0?(s.sourceId().equals("a")?3:5):(s.sourceId().equals("a")?6:10);
            var value=fraction(BigInteger.valueOf(solidNumerator),BigInteger.TWO);
            exactBalance(s.solidM3(),value);
            exactBalance(s.massKg(),fraction(value.numerator().multiply(BigInteger.valueOf(s.sourceId().equals("a")?2000:3000)),value.denominator()));
        }
        for(var p:List.of(CausalSpatialStratigraphyTest.analyticProgram(.25,0,false,false),CausalSpatialStratigraphyTest.analyticProgram(0,.5,false,false),
                CausalSpatialStratigraphyTest.analyticProgram(0,0,true,false),CausalSpatialStratigraphyTest.analyticProgram(0,0,false,true))) {
            var v=SparseSedimentSourcePartition.compile(p,0,0,2,2,9,10,limits(WORK),POLICY).requireComplete();
            check(v.parent().sources().solidM3().upper()>0,"sloped/pinch/ULP synthetic partition positive");
            zeroContained(v.solidM3().residual());zeroContained(v.massKg().residual());
        }
        var one=query(flat,0,0,13,1,WORK).requireComplete();check(one.cells().getFirst().equals(one.parent()),"one-cell observation reused but allocated only once");
        var identity=CausalPreparedSourceMomentTest.identityFixture(false);
        var zero=SparseSedimentSourcePartition.compile(identity,0,0,2,2,0,1,limits(WORK),POLICY).requireComplete();
        check(zero.sources().stream().anyMatch(s->s.sourceId().equals("a")&&s.solidM3().parent().upper().isZero()),"zero source metadata retained within positive event");
        System.out.println("SOURCE_PARTITION_ANALYTIC_OK bulk_m3=24 solid_m3=12 mass_kg=31500 independent_density=true synthetic_kernel=true accepted_history=false native=false");
    }
    private static void negatives() throws Exception {
        var flat=CausalSpatialStratigraphyTest.analyticProgram(0,0,false,false);
        for(int n:new int[]{0,33,Integer.MAX_VALUE}) {
            var out=query(flat,0,0,0,n,WORK);check(out.partition().isEmpty()&&out.reason().equals("CELL_LIMIT")&&out.workConsumed()==0,"count admission before source reads");
        }
        var overflow=query(flat,0,0,Integer.MAX_VALUE,1,WORK);check(overflow.partition().isEmpty()&&overflow.reason().equals("COORDINATE_LIMIT"),"integer endpoint overflow refused");
        var unsupported=query(flat,3,3,10,2,WORK);check(unsupported.partition().isEmpty()&&unsupported.reason().equals("SOURCE_SUPPORT_UNKNOWN"),"no source extrapolation");
        var cap=new SparseSedimentSourcePartition.Limits(32,1,limits(WORK).query());
        var capped=SparseSedimentSourcePartition.compile(flat,0,0,2,2,9,8,cap,POLICY);
        check(capped.partition().isEmpty()&&capped.reason().equals("SOURCE_COMPONENT_LIMIT"),"source cap no prefix");
        var tiny=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(Double.MIN_VALUE,Double.MIN_VALUE,12,8,8192);
        var precision=SparseSedimentSourcePartition.compile(flat,0,0,1,1,10,2,limits(WORK),tiny);
        check(precision.partition().isEmpty()&&precision.reason().equals("PARTITION_PRECISION_UNRESOLVED"),"aggregate error subdivision underflow is refused, never widened");
        var bits=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-100,1e-100,12,8,128);
        var rational=SparseSedimentSourcePartition.compile(flat,0,0,1,1,10,2,limits(WORK),bits);
        check(rational.partition().isEmpty()&&rational.reason().contains("RATIONAL_BITS_EXHAUSTED"),"per-observer rational bit cap retained");
        var depth=SparseSedimentSourcePartition.compile(CausalSpatialStratigraphyTest.analyticProgram(0,.5,false,false),0,0,2,2,9,10,limits(WORK),
                new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-40,1e-40,0,1,8192));
        check(depth.partition().isEmpty()&&depth.reason().equals("SOURCE_INTEGRATION_DEPTH_EXHAUSTED"),"late partial-cell precision refusal withholds successfully integrated whole parent");
        var bad=CausalPreparedSourceMomentTest.identityFixture(true);
        var conflict=SparseSedimentSourcePartition.compile(bad,0,0,2,2,100,2,limits(WORK),POLICY);
        check(conflict.partition().isEmpty()&&conflict.reason().equals("SOURCE_SOURCE_MISMATCH"),"all-empty material conflict refuses before pruning");
    }
    private static void mixed() {
        var p=program(CausalSedimentStockTraceTest.declaration());int positive=0,mixed=0;
        for(int[] xz:new int[][]{{-46,-48},{-45,-48},{-33,-48}}) {
            var v=query(p,xz[0],xz[1],1570,10,WORK).requireComplete();validate(v,p,xz[0],xz[1]);
            if(!v.parent().bulkM3().isZero())positive++;
            if(v.sources().stream().filter(s->!s.solidM3().parent().upper().isZero()).map(s->s.sourceRock().properties().grainDensityKgM3()).distinct().count()>1)mixed++;
        }
        check(positive==3&&mixed>0,"actual three-epoch mixed-density partition, not all-empty or synthetic");
        System.out.println("SOURCE_PARTITION_MIXED_HISTORY_OK positive_footprints="+positive+" mixed_density_footprints="+mixed+" epochs=3 native=false global_stock_spent=false");
    }
    private static void validate(SparseSedimentSourcePartition.Partition v,SparseSpatialSedimentStratigraphy.Program p,double x,double z) {
        check(v.continuousSourcePartitionProved()&&!v.globalStockSpent()&&!v.nativeQuantizationPerformed()&&!v.publicationAuthorized(),"precise continuous-only authority");
        check(v.programFingerprint().equals(p.fingerprint())&&v.policy().equals(POLICY),"source and original aggregate policy bound");
        for(int i=0;i<v.cells().size();i++) {
            var expected=p.certifiedFootprintSlicesCompiledGeometry(x,z,x+1,z+1,List.of(new SparseSpatialSedimentStratigraphy.VerticalSlab(v.firstY()+i,v.firstY()+i+1d)),
                    new SparseSpatialSedimentStratigraphy.SliceBatchLimits(1,limits(WORK).query()),v.cellPolicy()).requireComplete().slices().getFirst();
            check(expected.equals(v.cells().get(i)),"each actual allocation matches independently prepared reference cell under SAME tighter policy");
        }
        zeroContained(v.solidM3().residual());zeroContained(v.massKg().residual());
        for(var s:v.sources()){zeroContained(s.solidM3().residual());zeroContained(s.massKg().residual());}
    }
    private static void exactBalance(SparseSedimentSourcePartition.Balance b,ExactRational value) {
        check(b.parent().lower().equals(value)&&b.parent().upper().equals(value)&&b.allocated().lower().equals(value)&&b.allocated().upper().equals(value),"exact source parent and allocated oracle");
        check(b.residual().lower().isZero()&&b.residual().upper().isZero(),"exact zero conservation residual");
    }
    private static ExactRational exact(long x){return new ExactRational(BigInteger.valueOf(x),BigInteger.ONE);}
    private static ExactRational fraction(BigInteger n,BigInteger d){var g=n.gcd(d);return new ExactRational(n.divide(g),d.divide(g));}
    private static void zeroContained(SparseSedimentSourcePartition.Interval i){check(i.lower().numerator().signum()<=0&&i.upper().numerator().signum()>=0,"exact signed balance interval contains zero");}
    static String snapshot(SparseSedimentSourcePartition.Partition p){return p.model()+":"+p.fingerprint()+":"+p.policy()+":"+p.cellPolicy()+":"+p.parent()+":"+p.cells()+":"+p.sources()+":"+p.layers()+":"+p.solidM3()+":"+p.massKg()
            +":"+p.alignment().map(v->alignment(v.parent())+v.cells().stream().map(CausalSedimentSourcePartitionTest::alignment).toList()).orElse("UNMEASURED");}
    private static String alignment(SparseSpatialSedimentStratigraphy.GeometryAlignment a){return a.model()+":"+a.phaseOnlyM3()+":"+a.sourceOnlyM3();}
    static String jointSnapshot(CausalExactSpatialJointColumnQuery.Batch b){return CausalExactSpatialJointColumnQueryTest.snapshot(b)+":"+snapshot(b.sourcePartition().orElseThrow())
            +":"+b.cells().stream().map(c->alignment(c.sourceOccupancyAlignment().orElseThrow())).toList();}
    private static CausalSpatialJointColumnQuery.Limits joint(SparseSpatialSedimentStratigraphy.IntegrationPolicy policy,long work) {
        return new CausalSpatialJointColumnQuery.Limits(32,4000,200000,10000,200000,policy,work);
    }
    private static void partitionedJoint() throws Exception {
        var p=component(CausalSedimentStockTraceTest.declaration(),true);int mismatches=0,alignedPositive=0;
        for(int[] xz:new int[][]{{-46,-48},{-45,-48},{-33,-48}}) {
            var outcome=p.partitionedSpatialJointCells(xz[0],xz[1],1570,10,joint(POLICY,WORK));var b=outcome.requireComplete();
            validateJoint(p,xz[0],xz[1],b);
            check(jointSnapshot(p.partitionedSpatialJointCells(xz[0],xz[1],1570,10,joint(POLICY,outcome.workConsumed())).requireComplete()).equals(jointSnapshot(b)),"exact total partition-plus-phase allowance");
            var shortWork=p.partitionedSpatialJointCells(xz[0],xz[1],1570,10,joint(POLICY,outcome.workConsumed()-1));
            check(shortWork.batch().isEmpty()&&shortWork.reason().equals("WORK_EXHAUSTED"),"late join failure withholds successful source partition and phase prefix");
            for(var c:b.cells())if(!c.sediment().bulkM3().isZero()){if(c.pointwiseSourceGeometryAlignmentProved())alignedPositive++;else mismatches++;}
        }
        check(mismatches>=4&&alignedPositive>=2,"partitioned actual history retains both genuine alignments and nonzero geometry mismatches");
        var outcome=p.partitionedSpatialJointCells(-45,-48,1570,10,joint(POLICY,WORK));var expected=outcome.requireComplete();
        cancel(()->p.partitionedSpatialJointCells(-45,-48,1570,10,joint(POLICY,WORK)));
        check(jointSnapshot(p.partitionedSpatialJointCells(-45,-48,1570,10,joint(POLICY,WORK)).requireComplete()).equals(jointSnapshot(expected)),"retry after joint cancellation deterministic");
        owner(expected,Collections.newSetFromMap(new IdentityHashMap<>()));
        rejects(UnsupportedOperationException.class,()->expected.sourcePartition().orElseThrow().alignment().orElseThrow().cells().clear());
        for(int count:new int[]{0,33,1024,Integer.MAX_VALUE}) {
            var out=p.partitionedSpatialJointCells(-45,-48,1570,count,joint(POLICY,WORK));
            check(out.batch().isEmpty()&&out.reason().equals("CELL_LIMIT")&&out.workConsumed()==0,"joint window admission before allocation, no duplicate-height input surface");
        }
        rejects(IllegalArgumentException.class,()->p.partitionedSpatialJointCells(-45,-48,Integer.MAX_VALUE,2,joint(POLICY,WORK)));
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var jobs=List.<java.util.concurrent.Callable<String>>of(()->jointSnapshot(p.partitionedSpatialJointCells(-45,-48,1570,10,joint(POLICY,WORK)).requireComplete()),
                    ()->jointSnapshot(p.partitionedSpatialJointCells(-45,-48,1570,10,joint(POLICY,WORK)).requireComplete()));
            for(var f:pool.invokeAll(jobs))check(f.get().equals(jointSnapshot(expected)),"joint scratch not retained or shared");
        }
        jointCost(p,expected);
        System.out.println("SOURCE_PARTITION_JOINT_OK positive_aligned="+alignedPositive+" positive_mismatches="+mismatches+" phase_source_receipts_shared=true independent_parent=true global_stock_spent=false native=false publication=false");
    }
    static void validateJoint(CausalRockComponentCompiler.Program p,int x,int z,CausalExactSpatialJointColumnQuery.Batch b) {
        var partition=b.sourcePartition().orElseThrow();validate(partition,p.spatialSedimentStratigraphy().orElseThrow(),x,z);
        check(partition.model().equals(SparseSedimentSourcePartition.ALIGNED_MODEL)&&b.policy().equals(POLICY),"distinct partition-plus-occupancy identity with original aggregate policy");
        var heights=new ArrayList<Integer>();for(int i=0;i<b.cells().size();i++)heights.add(partition.firstY()+i);
        var reference=p.exactSpatialJointCellsReducedAlignedSources(x,z,heights,joint(partition.cellPolicy(),WORK)).requireComplete();
        check(reference.sourcePartition().isEmpty(),"reference observations cannot masquerade as allocation receipts");
        var independent=SparseSedimentSourcePartition.compile(p.spatialSedimentStratigraphy().orElseThrow(),x,z,x+1d,z+1d,partition.firstY(),partition.cells().size(),limits(WORK),POLICY).requireComplete();
        check(partition.parent().equals(independent.parent())&&partition.cells().equals(independent.cells())&&partition.sources().equals(independent.sources())
                &&partition.layers().equals(independent.layers())&&partition.solidM3().equals(independent.solidM3())&&partition.massKg().equals(independent.massKg()),"occupancy proof preserves all independent parent/cell/source/layer/aggregate balances");
        check(b.programFingerprint().equals(p.fingerprint())&&b.phasePlanFingerprint().equals(reference.phasePlanFingerprint())
                &&b.contactProjectionResidualM3().equals(reference.contactProjectionResidualM3())&&b.nodalAbsoluteProjectionBoundM3().equals(reference.nodalAbsoluteProjectionBoundM3()),"same component, exact phase and contact-projection facts");
        for(int i=0;i<b.cells().size();i++) {
            var c=b.cells().get(i);var r=reference.cells().get(i);var a=c.sourceOccupancyAlignment().orElseThrow();
            check(c.sediment()==partition.cells().get(i)&&a==partition.alignment().orElseThrow().cells().get(i),"join reuses actual immutable source and alignment receipts, no duplicate source integration");
            check(c.phases().equals(r.phases())&&c.sediment().equals(r.sediment())&&c.geometryResidual().equals(r.geometryResidual())
                    &&c.admittedGeometryToleranceM3()==r.admittedGeometryToleranceM3()&&c.materialResolution()==r.materialResolution()
                    &&c.unresolvedObligations().equals(r.unresolvedObligations())&&alignment(a).equals(alignment(r.sourceOccupancyAlignment().orElseThrow())),"independent reference under SAME tighter precision matches all phases/source/residual/obligation records");
            check(!c.nativeSourceAllocationsKnown()&&!c.nativeBlockQuantizationPerformed()&&!c.publicationAuthorized(),"continuous allocated sources are not integer-block source debits");
        }
    }
    private record JointCost(long ns,long bytes,CausalExactSpatialJointColumnQuery.Batch cells,SparseSedimentSourcePartition.Partition partition) { }
    private static JointCost measuredJoint(CausalRockComponentCompiler.Program p,boolean fused,SparseSpatialSedimentStratigraphy.IntegrationPolicy cellPolicy) {
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();
        long bytes=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();
        CausalExactSpatialJointColumnQuery.Batch cells;SparseSedimentSourcePartition.Partition partition;
        if(fused) {cells=p.partitionedSpatialJointCells(-45,-48,1570,10,joint(POLICY,WORK)).requireComplete();partition=cells.sourcePartition().orElseThrow();}
        else {
            partition=p.partitionSedimentSources(-45,-48,1570,10,limits(WORK),POLICY).requireComplete();
            var heights=new ArrayList<Integer>();for(int i=0;i<10;i++)heights.add(1570+i);
            cells=p.exactSpatialJointCellsReducedAlignedSources(-45,-48,heights,joint(cellPolicy,WORK)).requireComplete();
        }
        return new JointCost(System.nanoTime()-start,bean.getThreadAllocatedBytes(thread)-bytes,cells,partition);
    }
    private static void jointCost(CausalRockComponentCompiler.Program p,CausalExactSpatialJointColumnQuery.Batch expected) {
        long[] rns=new long[8],cns=new long[8],rb=new long[8],cb=new long[8];var policy=expected.sourcePartition().orElseThrow().cellPolicy();
        for(int i=-4;i<8;i++) {
            JointCost r,c;if((i&1)==0){r=measuredJoint(p,false,policy);c=measuredJoint(p,true,policy);}else{c=measuredJoint(p,true,policy);r=measuredJoint(p,false,policy);}
            check(c.partition.parent().equals(r.partition.parent())&&c.partition.cells().equals(r.partition.cells())&&c.partition.sources().equals(r.partition.sources())
                    &&c.partition.solidM3().equals(r.partition.solidM3())&&c.partition.massKg().equals(r.partition.massKg()),"every measured pair preserves full source allocation account");
            for(int j=0;j<10;j++)check(c.cells.cells().get(j).sediment().equals(r.cells.cells().get(j).sediment())
                    &&c.cells.cells().get(j).phases().equals(r.cells.cells().get(j).phases())
                    &&c.cells.cells().get(j).unresolvedObligations().equals(r.cells.cells().get(j).unresolvedObligations()),"every measured nonempty/empty cell pair preserves phase/source/obligation records");
            if(i>=0){rns[i]=r.ns;cns[i]=c.ns;rb[i]=r.bytes;cb[i]=c.bytes;}
        }
        System.out.println("SOURCE_PARTITION_JOINT_PAIRED_COST separate_ns="+Arrays.toString(rns)+" fused_ns="+Arrays.toString(cns)+" separate_thread_bytes="+Arrays.toString(rb)+" fused_thread_bytes="+Arrays.toString(cb)
                +" cells=10 warmup_pairs=4 measured_pairs=8 alternating=true same_tighter_cell_policy=true includes_independent_parent_and_alignment=true upstream_history=false native=false full=false client=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void cancel(Supplier<?> action) {
        var sites=new AtomicInteger();PlanningCancellation.run(()->{sites.incrementAndGet();return false;},action);
        for(int at:new int[]{1,Math.max(1,sites.get()/2),Math.max(1,sites.get()-1)}) {var calls=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->calls.incrementAndGet()>=at,action));}
    }
    private static void owner(Object o,Set<Object> seen) throws Exception {
        if(o==null||!seen.add(o))return;if(o instanceof Optional<?> p){if(p.isPresent())owner(p.orElseThrow(),seen);return;}
        if(o instanceof Collection<?> c){for(var v:c)owner(v,seen);return;}if(o instanceof Map<?,?> m){for(var e:m.entrySet()){owner(e.getKey(),seen);owner(e.getValue(),seen);}return;}
        var type=o.getClass();if(!type.getName().startsWith("com.geolab."))return;
        check(!Set.of("Program","FrozenField","Amount","Arithmetic","Work","ColumnGeometry","ColumnExpansion").contains(type.getSimpleName()),"no mutable owner or solver scratch escapes");
        for(var f:type.getDeclaredFields())if(!Modifier.isStatic(f.getModifiers())){check(Modifier.isFinal(f.getModifiers()),"immutable partition fields");f.setAccessible(true);owner(f.get(o),seen);}
    }
    private static void cost(SparseSpatialSedimentStratigraphy.Program p) {
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();long[] ns=new long[8],bytes=new long[8];long work=0;
        for(int i=-4;i<8;i++) {
            long b=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();var out=query(p,-32,-32,1568,8,WORK);var v=out.requireComplete();long elapsed=System.nanoTime()-start,allocated=bean.getThreadAllocatedBytes(thread)-b;
            check(v.cells().size()==8&&!v.parent().bulkM3().isZero(),"cost covers positive source partition");
            if(i>=0){ns[i]=elapsed;bytes[i]=allocated;work=out.workConsumed();}
        }
        System.out.println("SOURCE_PARTITION_ABSOLUTE_COST elapsed_ns="+Arrays.toString(ns)+" current_thread_bytes="+Arrays.toString(bytes)+" work="+work+" cells=8 warmups=4 samples=8 includes_parent_integral=true includes_source_compile_and_balances=true upstream_history=false native=false full=false client=false retained_heap=UNMEASURED speedup=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void rejects(Class<? extends Throwable> type,Runnable action){try{action.run();}catch(Throwable e){check(type.isInstance(e),"expected "+type+" got "+e);return;}throw new AssertionError("expected "+type);}
    private static void check(boolean value,String why){checks++;if(!value)throw new AssertionError(why);}
}
