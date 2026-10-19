package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.ExactRational;
import com.geolab.worldgen.natural.SparseSpatialSedimentStratigraphy;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.math.BigInteger;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Exact receipts and actual-history joins; no native/world acceptance. */
public final class CausalExactSpatialJointColumnQueryTest {
    private static long checks;
    private static final long WORK=4_000_000;
    private static final SparseSpatialSedimentStratigraphy.IntegrationPolicy POLICY=CausalSpatialJointColumnQueryTest.POLICY;
    private static CausalSpatialJointColumnQuery.Limits limits(long work) {
        return new CausalSpatialJointColumnQuery.Limits(32,4000,200000,10000,200000,POLICY,work);
    }
    private static SparseSpatialSedimentStratigraphy.SliceBatchLimits slices(long work) {
        return new SparseSpatialSedimentStratigraphy.SliceBatchLimits(32,
                new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,work));
    }
    public static void main(String[] args) throws Exception {
        differences();analyticReceipts();
        var p=CausalSpatialJointColumnQueryTest.fixture(true,true);
        int x=-35,z=-46;var heights=List.of(2000,1572,1572,1000);
        var old=p.spatialJointCells(x,z,heights,limits(WORK));
        check(old.batch().isEmpty()&&old.reason().equals("CELL_NEGATIVE_RAW_PHASE"),"same actual legacy-negative cell still refuses on raw route");
        var outcome=p.exactSpatialJointCells(x,z,heights,limits(WORK));var batch=outcome.requireComplete();
        validate(p,x,z,heights,batch);
        check(cell(batch.cells().get(1)).equals(cell(batch.cells().get(2))),"repeated demand is observation not stock spending");
        ownership(batch,Collections.newSetFromMap(new IdentityHashMap<>()));
        check(batch.cells().get(1).phases().airM3().exact().isZero(),"exact air is zero, not silently clamped raw air");
        var mutable=new ArrayList<>(heights);var immutable=p.exactSpatialJointCells(x,z,mutable,limits(WORK)).requireComplete();mutable.clear();
        check(snapshot(immutable).equals(snapshot(batch)),"caller mutation cannot change output");
        var reversed=p.exactSpatialJointCells(x,z,heights.reversed(),limits(WORK)).requireComplete();
        check(!reversed.observerFingerprint().equals(batch.observerFingerprint()),"observer binds demand order");
        for(int i=0;i<heights.size();i++)check(cell(reversed.cells().get(i)).equals(cell(batch.cells().get(heights.size()-1-i))),"demand order does not reorder physical sources");
        check(snapshot(batch).equals(snapshot(p.exactSpatialJointCells(x,z,heights,limits(outcome.workConsumed())).requireComplete())),"exact total allowance");
        var shortWork=p.exactSpatialJointCells(x,z,heights,limits(outcome.workConsumed()-1));
        check(shortWork.batch().isEmpty()&&shortWork.reason().equals("WORK_EXHAUSTED"),"one-short late failure withholds complete batch");
        var reads=new AtomicInteger();var huge=new AbstractList<Integer>() {
            public int size(){return Integer.MAX_VALUE;}
            public Integer get(int i){reads.incrementAndGet();throw new AssertionError("oversized input read");}
        };
        var capped=p.exactSpatialJointCells(x,z,huge,limits(WORK));
        check(capped.reason().equals("CELL_LIMIT")&&capped.workConsumed()==0&&reads.get()==0,"cap before caller reads or phase/source work");
        var componentCap=new CausalSpatialJointColumnQuery.Limits(32,4000,1,10000,200000,POLICY,WORK);
        var failed=p.exactSpatialJointCells(x,z,heights,componentCap);
        check(failed.batch().isEmpty()&&failed.reason().equals("SOURCE_COMPONENT_LIMIT"),"late component cap withholds earlier air");
        var bitPolicy=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-7,1e-3,12,8,128);
        var bitResult=p.exactSpatialJointCells(x,z,heights,new CausalSpatialJointColumnQuery.Limits(32,4000,200000,10000,200000,bitPolicy,WORK));
        check(bitResult.batch().isEmpty()&&bitResult.reason().contains("RATIONAL_BITS_EXHAUSTED"),"rational refusal never falls back to floating phase");
        cancel(()->p.exactSpatialJointCells(x,z,heights,limits(WORK)));
        check(snapshot(batch).equals(snapshot(p.exactSpatialJointCells(x,z,heights,limits(WORK)).requireComplete())),"retry after cancellation");
        try(var pool=Executors.newFixedThreadPool(2)) {
            var jobs=List.<java.util.concurrent.Callable<String>>of(
                    ()->snapshot(p.exactSpatialJointCells(x,z,heights,limits(WORK)).requireComplete()),
                    ()->snapshot(p.exactSpatialJointCells(x,z,heights,limits(WORK)).requireComplete()));
            for(var result:pool.invokeAll(jobs))check(result.get().equals(snapshot(batch)),"independent concurrent scratch");
        }
        rejects(UnsupportedOperationException.class,()->batch.cells().clear());
        rejects(UnsupportedOperationException.class,()->batch.cells().get(1).sediment().layers().clear());
        check(CausalSpatialJointColumnQueryTest.fixture(false,true).exactSpatialJointCells(x,z,heights,limits(WORK)).reason().equals("WATER_CAPABILITY_UNAVAILABLE"),"inactive water not synthesized");
        check(CausalSpatialJointColumnQueryTest.fixture(true,false).exactSpatialJointCells(x,z,heights,limits(WORK)).reason().equals("SPATIAL_STRATA_CAPABILITY_UNAVAILABLE"),"inactive source model not synthesized");
        mixedHistory();cost(p,x,z,heights,batch);
        System.out.println("CAUSAL_EXACT_SPATIAL_JOIN_OK checks="+checks+" actual_legacy_negative_sample=true exact_receipts=true source_mass_independent=true native=false publication=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void validate(CausalRockComponentCompiler.Program p,int x,int z,List<Integer> heights,CausalExactSpatialJointColumnQuery.Batch batch) {
        var spatial=p.spatialSedimentStratigraphy().orElseThrow();
        var slabs=heights.stream().map(y->new SparseSpatialSedimentStratigraphy.VerticalSlab(y,y+1d)).toList();
        var source=spatial.certifiedFootprintSlicesPreparedMoments(x,z,x+1d,z+1d,slabs,slices(WORK),POLICY).requireComplete();
        check(batch.cells().size()==heights.size()&&batch.programFingerprint().equals(p.fingerprint()),"ordered complete output identity");
        check(!batch.publicationAuthorized()&&!batch.nativeBlockQuantizationPerformed(),"no batch native authority");
        for(int i=0;i<heights.size();i++) {
            var c=batch.cells().get(i);var phase=c.phases();var sediment=c.sediment();
            check(phase.y()==heights.get(i)&&sediment.sources().equals(source.slices().get(i)),"all independent source/solid/mass/observer records unchanged");
            validateReceipt(sediment);
            var liquid=q(0,1);
            for(var lake:phase.waterByLakeM3().values()) {
                check(lake.exact().numerator().signum()>0,"each retained lake has positive exact water");
                liquid=add(liquid,lake.exact());
            }
            check(add(add(phase.rockBulkM3().exact(),phase.sedimentBulkM3().exact()),add(liquid,phase.airM3().exact())).equals(q(1,1)),"exact four-phase partition is unity");
            for(var e:List.of(phase.rockBulkM3(),phase.sedimentBulkM3(),phase.airM3()))check(e.exact().numerator().signum()>=0,"no negative phase");
            var residual=sub(phase.sedimentBulkM3().exact(),sediment.bulkM3());
            check(residual.equals(c.geometryResidual().exact()),"residual equals independent exact subtraction");
            encloses(residual,c.geometryResidual().lower(),c.geometryResidual().upper());
            check(c.exactCellBulkAgreement()==residual.isZero(),"bulk agreement is exact rather than tolerance equality");
            check(!c.pointwiseSourceGeometryAlignmentProved(),"integrated agreement never proves pointwise alignment");
            if(!residual.isZero())check(c.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.SEDIMENT_PHASE_GEOMETRY_ALIGNMENT),"admitted nonzero residual remains explicit obligation");
            if(!sediment.bulkM3().isZero())check(c.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.SEDIMENT_NATIVE_SOURCE_ALLOCATION)
                    &&c.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.SEDIMENT_PHASE_GEOMETRY_ALIGNMENT),"even exact-zero signed residual cannot discharge pointwise alignment or allocation");
            check(!c.publicationAuthorized()&&!c.nativeBlockQuantizationPerformed()&&!c.nativeSourceAllocationsKnown()&&!c.intactSourceFabricInheritedBySediment(),"no fabricated native allocation or fabric");
        }
        var c=batch.cells().get(heights.size()>1?1:0);
        System.out.println("EXACT_JOIN_ACTUAL_RECEIPT x="+x+" z="+z+" y="+c.phases().y()+" residual="+c.geometryResidual()+" obligations="+c.unresolvedObligations());
    }
    private static void validateReceipt(SparseSpatialSedimentStratigraphy.CertifiedGeometrySlice value) {
        var total=q(0,1);check(value.layers().size()==value.sources().layers().size(),"all positive layers retained");
        for(int i=0;i<value.layers().size();i++) {
            var layer=value.layers().get(i);var old=value.sources().layers().get(i);
            check(layer.event().equals(old.event())&&layer.bulkM3().numerator().signum()>0,"event and positive tiny layer retained");
            encloses(layer.bulkM3(),old.bulkM3().lower(),old.bulkM3().upper());total=add(total,layer.bulkM3());
        }
        check(total.equals(value.bulkM3()),"exact layer sum equals exact total");
        encloses(total,value.sources().bulkM3().lower(),value.sources().bulkM3().upper());
    }
    private static void analyticReceipts() throws Exception {
        var requested=List.of(new SparseSpatialSedimentStratigraphy.VerticalSlab(100,101),
                new SparseSpatialSedimentStratigraphy.VerticalSlab(13,14),new SparseSpatialSedimentStratigraphy.VerticalSlab(9,21),
                new SparseSpatialSedimentStratigraphy.VerticalSlab(13,14));
        for(var p:List.of(CausalSpatialStratigraphyTest.analyticProgram(0,0,false,false),
                CausalSpatialStratigraphyTest.analyticProgram(.25,0,false,false),CausalSpatialStratigraphyTest.analyticProgram(0,.5,false,false),
                CausalSpatialStratigraphyTest.analyticProgram(0,0,true,false),CausalSpatialStratigraphyTest.analyticProgram(0,0,false,true))) {
            var outcome=p.certifiedFootprintSlicesPreparedGeometry(0,0,2,2,requested,slices(WORK),POLICY);var batch=outcome.requireComplete();
            var old=p.certifiedFootprintSlicesPreparedMoments(0,0,2,2,requested,slices(WORK),POLICY).requireComplete();
            check(batch.execution().equals(SparseSpatialSedimentStratigraphy.EXACT_GEOMETRY_QUERY),"distinct receipt executor");
            for(int i=0;i<requested.size();i++){validateReceipt(batch.slices().get(i));check(batch.slices().get(i).sources().equals(old.slices().get(i)),"analytic old source records exactly unchanged");}
            check(batch.slices().getFirst().bulkM3().isZero()&&batch.slices().getFirst().layers().isEmpty(),"empty receipt is exact zero");
            check(batch.slices().get(1).equals(batch.slices().get(3)),"repeated exact receipt");
            check(p.certifiedFootprintSlicesPreparedGeometry(0,0,2,2,requested,slices(outcome.workConsumed()),POLICY).requireComplete().equals(batch),"exact receipt work allowance");
            check(p.certifiedFootprintSlicesPreparedGeometry(0,0,2,2,requested,slices(outcome.workConsumed()-1),POLICY).value().isEmpty(),"late receipt shortage no prefix");
            cancel(()->p.certifiedFootprintSlicesPreparedGeometry(0,0,2,2,requested,slices(WORK),POLICY));
        }
        var flat=CausalSpatialStratigraphyTest.analyticProgram(0,0,false,false);
        var analytic=flat.certifiedFootprintSlicesPreparedGeometry(0,0,2,2,requested,slices(WORK),POLICY).requireComplete();
        check(analytic.slices().get(1).bulkM3().equals(q(4,1))&&analytic.slices().get(2).bulkM3().equals(q(24,1)),"independent flat slab/full-volume analytic oracle");
        var reads=new AtomicInteger();var huge=new AbstractList<SparseSpatialSedimentStratigraphy.VerticalSlab>() {
            public int size(){return Integer.MAX_VALUE;}
            public SparseSpatialSedimentStratigraphy.VerticalSlab get(int i){reads.incrementAndGet();throw new AssertionError("oversized receipt input read");}
        };
        var cap=flat.certifiedFootprintSlicesPreparedGeometry(0,0,2,2,huge,slices(WORK),POLICY);
        check(cap.reason().equals("SLICE_LIMIT")&&cap.workConsumed()==0&&reads.get()==0,"receipt count cap precedes capture and input access");
        var tiny=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-7,1e-3,12,8,128);
        var late=flat.certifiedFootprintSlicesPreparedGeometry(0,0,1,1,List.of(requested.getFirst(),new SparseSpatialSedimentStratigraphy.VerticalSlab(Double.MIN_VALUE,1)),slices(WORK),tiny);
        check(late.value().isEmpty()&&late.reason().equals("RATIONAL_BITS_EXHAUSTED"),"late source rational failure discards earlier captured receipt");
    }
    private static void differences() {
        for(long n=-17;n<=17;n++)for(long d=1;d<=11;d++) {
            var left=q(n,d);var right=q(d,13);var out=ExactRational.difference(left,right,8192,WORK);var expected=sub(left,right);
            check(out.requireComplete().exact().equals(expected),"independent exact signed subtraction");
            encloses(expected,out.requireComplete().lower(),out.requireComplete().upper());
            check(ExactRational.difference(left,right,8192,out.workConsumed()).requireComplete().equals(out.requireComplete()),"numeric exact allowance");
            check(ExactRational.difference(left,right,8192,out.workConsumed()-1).difference().isEmpty(),"numeric one-short atomic refusal");
        }
        var excessive=new ExactRational(BigInteger.ONE.shiftLeft(128),BigInteger.ONE);
        check(ExactRational.difference(excessive,q(0,1),64,WORK).reason().equals("RATIONAL_BITS_EXHAUSTED"),"input rational admission");
        cancel(()->ExactRational.difference(q(1,3),q(2,7),8192,WORK));
        rejects(IllegalArgumentException.class,()->new ExactRational(BigInteger.TWO,BigInteger.TWO));
    }
    private static void mixedHistory() {
        var d=CausalSedimentStockTraceTest.declaration();
        var exterior=new CausalWetCompiler.Exterior() {
            public String fingerprint(){return "exact-join-finite-prescribed-mixed-history-v1";}
            public com.geolab.worldgen.natural.NaturalSparseParentPlan.BoundaryWitness witness(com.geolab.worldgen.natural.NaturalSparseParentPlan.BoundaryQuery q) {
                return com.geolab.worldgen.natural.NaturalSparseParentPlan.BoundaryWitness.divide(q,"Finite lab, not natural closure");
            }
        };
        var water=new com.geolab.worldgen.natural.SparseFinalHydrology.Limits(1000,4000,WORK,96,1e-10,1800);
        var prepared=CausalRockComponentCompiler.prepareSpatialStock(CausalRockComponentCompiler.Manifest.from(d,Optional.of(water)),d.output(),exterior,
                new com.geolab.worldgen.natural.SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK),
                new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,WORK));
        var p=CausalRockComponentCompiler.finish(prepared,List.of()).requireComplete();var spatial=p.spatialSedimentStratigraphy().orElseThrow();
        int found=0,mixed=0,attempted=0;var refusals=new TreeMap<String,Integer>();
        outer:for(int z=-48;z<16;z++)for(int x=-48;x<16;x++) {
            var inventory=spatial.inventory(x,z,x+1d,z+1d,slices(WORK).query()).requireComplete();
            if(inventory.solidM3()==0)continue;
            if(found>=3&&inventory.layers().stream().flatMap(l->l.sources().stream()).filter(s->s.solidM3()>0)
                    .map(s->s.sourceRock().properties().grainDensityKgM3()).distinct().count()<2)continue;
            check(++attempted<=64,"bounded mixed-history search must find original positive cells");
            int y=(int)Math.floor(p.sample(x+.5,z+.5).terrain().bedrockYMetres());
            for(int h=y-1;h<=y+2;h++) {
                var heights=List.of(2000,h,h);var outcome=p.exactSpatialJointCells(x,z,heights,limits(WORK));
                if(outcome.batch().isEmpty()) {
                    check(Set.of("SPATIAL_WORK_EXHAUSTED","SPATIAL_RATIONAL_BITS_EXHAUSTED","SPATIAL_INTEGRATION_DEPTH_EXHAUSTED",
                            "SPATIAL_OUTPUT_PRECISION_UNRESOLVED","SEDIMENT_PHASE_GEOMETRY_MISMATCH").contains(outcome.reason()),"explicit bounded mixed refusal: "+outcome.reason());
                    refusals.merge(outcome.reason(),1,Integer::sum);continue;
                }
                var batch=outcome.requireComplete();var c=batch.cells().get(1);
                if(c.sediment().bulkM3().isZero())continue;
                validate(p,x,z,heights,batch);
                check(cell(c).equals(cell(batch.cells().get(2))),"mixed repeated observation does not spend stock");
                if(c.sediment().sources().layers().stream().flatMap(l->l.sources().stream()).filter(s->s.solidM3().upper()>0)
                        .map(s->s.sourceRock().properties().grainDensityKgM3()).distinct().count()>1)mixed++;
                if(++found>=3&&mixed>0)break outer;
            }
        }
        check(found>=3&&mixed>0,"original multiepoch mixed-density histories, not simpler substitute");
        System.out.println("EXACT_JOIN_MIXED_HISTORY_OK positive_cells="+found+" mixed_density_cells="+mixed+" refusals="+refusals+" epochs=3 native=false publication=false");
    }
    private static void ownership(Object value,Set<Object> seen) throws Exception {
        if(value==null||!seen.add(value))return;
        if(value instanceof Optional<?> o){if(o.isPresent())ownership(o.orElseThrow(),seen);return;}
        if(value instanceof Collection<?> c){for(var e:c)ownership(e,seen);return;}
        if(value instanceof Map<?,?> m){for(var e:m.entrySet()){ownership(e.getKey(),seen);ownership(e.getValue(),seen);}return;}
        var type=value.getClass();if(!type.getName().startsWith("com.geolab."))return;
        check(!(value instanceof CausalRockComponentCompiler.Program)&&!type.getSimpleName().equals("FrozenField")
                &&!type.getSimpleName().equals("Prepared")&&!type.getName().equals("com.geolab.worldgen.natural.SparseFinalHydrology$Result"),"no retained solver/history/water owners");
        for(var field:type.getDeclaredFields())if(!Modifier.isStatic(field.getModifiers())) {
            check(Modifier.isFinal(field.getModifiers()),"immutable output fields");field.setAccessible(true);ownership(field.get(value),seen);
        }
    }
    private static void cost(CausalRockComponentCompiler.Program p,int x,int z,List<Integer> heights,CausalExactSpatialJointColumnQuery.Batch expected) {
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();
        long[] ns=new long[8],bytes=new long[8];long work=0;
        for(int i=-4;i<8;i++) {
            long before=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();var out=p.exactSpatialJointCells(x,z,heights,limits(WORK));
            long elapsed=System.nanoTime()-start,allocated=bean.getThreadAllocatedBytes(thread)-before;
            check(snapshot(out.requireComplete()).equals(snapshot(expected)),"measured result identical");
            if(i>=0){ns[i]=elapsed;bytes[i]=allocated;work=out.workConsumed();}
        }
        System.out.println("EXACT_JOIN_COST ns="+Arrays.toString(ns)+" thread_bytes="+Arrays.toString(bytes)+" work="+work+" cells="+heights.size()+" warmup=4 samples=8 includes_phase_compile=true includes_source_geometry=true upstream_history=false native=false full=false render=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    static String snapshot(CausalExactSpatialJointColumnQuery.Batch b){return b.programFingerprint()+"/"+b.observerFingerprint()+"/"+b.cells().stream().map(CausalExactSpatialJointColumnQueryTest::cell).toList();}
    private static String cell(CausalExactSpatialJointColumnQuery.Cell c){return c.phases()+"/"+c.sediment()+"/"+c.geometryResidual()+"/"+c.materialResolution()+"/"+c.unresolvedObligations();}
    private static ExactRational q(long n,long d){return fraction(BigInteger.valueOf(n),BigInteger.valueOf(d));}
    private static ExactRational fraction(BigInteger n,BigInteger d){var g=n.gcd(d);if(d.signum()<0)g=g.negate();return new ExactRational(n.divide(g),d.divide(g));}
    private static ExactRational add(ExactRational a,ExactRational b){return fraction(a.numerator().multiply(b.denominator()).add(b.numerator().multiply(a.denominator())),a.denominator().multiply(b.denominator()));}
    private static ExactRational sub(ExactRational a,ExactRational b){return add(a,new ExactRational(b.numerator().negate(),b.denominator()));}
    private static int compare(ExactRational a,ExactRational b){return a.numerator().multiply(b.denominator()).compareTo(b.numerator().multiply(a.denominator()));}
    private static ExactRational binary(double v) {
        if(!Double.isFinite(v))throw new AssertionError("finite directed endpoint required");
        long bits=Double.doubleToLongBits(v);int e=(int)((bits>>>52)&2047);long m=bits&0xfffffffffffffL;
        if(e!=0)m|=1L<<52;int shift=(e==0?-1022:e-1023)-52;
        var n=BigInteger.valueOf(bits<0?-m:m);return shift>=0?fraction(n.shiftLeft(shift),BigInteger.ONE):fraction(n,BigInteger.ONE.shiftLeft(-shift));
    }
    private static void encloses(ExactRational v,double lower,double upper){check(compare(binary(lower),v)<=0&&compare(v,binary(upper))<=0,"directed endpoints enclose exact receipt");}
    private static void cancel(java.util.function.Supplier<?> action) {
        var sites=new AtomicInteger();PlanningCancellation.run(()->{sites.incrementAndGet();return false;},action);
        for(int at:new int[]{1,Math.max(1,sites.get()/2),Math.max(1,sites.get()-1)}) {
            var count=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->count.incrementAndGet()>=at,action));
        }
    }
    private static void rejects(Class<? extends Throwable> type,Runnable action){try{action.run();}catch(Throwable e){check(type.isInstance(e),"expected "+type+" got "+e);return;}throw new AssertionError("expected "+type);}
    private static void check(boolean value,String reason){checks++;if(!value)throw new AssertionError(reason);}
}
