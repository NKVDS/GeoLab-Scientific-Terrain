package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Original-node affine bounds vs unchanged exact contact integration. */
public final class SparseCertifiedPhasePureRangesTest {
    private static long checks;
    private static final long WORK=4_000_000;
    private static final SparseCertifiedPhaseColumnPlan.Limits LIMITS=new SparseCertifiedPhaseColumnPlan.Limits(100,8192,WORK);
    public static void main(String[] args) throws Exception {
        translatedBoundaries();separateLakes();syntheticBoundGuards();budgets();fullColumnCost();
        System.out.println("CERTIFIED_PHASE_PURE_RANGES_OK checks="+checks+" unchanged_exact_contact_reference=true complete_records_equal=true original_node_bounds=true source_alignment=false native=false publication=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static SparseCertifiedPhaseColumnPlan.Plan fixture(int datum,double sediment,boolean flat,double input) {
        var f=SparseFinalPhaseColumnPlanTest.reshape(SparseFinalHydrologyTest.square(-2,-2,4,0,0,false),0,0,datum,sediment,flat);
        var water=SparseFinalPhaseColumnPlanTest.solve(f,input,datum+20);
        return SparseCertifiedPhaseColumnPlan.compile(water,-2,-2,LIMITS).requireComplete();
    }
    private static List<Integer> heights(int datum) {
        var out=new ArrayList<Integer>();for(int y=datum-3;y<=datum+14;y++)out.add(y);
        out.add(TallWorldSpec.MIN_Y);out.add(TallWorldSpec.MIN_Y+TallWorldSpec.HEIGHT-1);
        out.add(datum);Collections.reverse(out);out.add(datum);return out;
    }
    private static void parity(SparseCertifiedPhaseColumnPlan.Plan plan,List<Integer> heights) {
        var candidate=plan.measureCubes(heights,8192,WORK).requireComplete();
        var reference=plan.measureCubesContactReference(heights,8192,WORK).requireComplete();
        check(candidate.equals(reference),"all exact values, directed bounds, phase labels, lake IDs and identities unchanged");
        for(int i=0;i<candidate.size();i++)check(candidate.get(i).y()==heights.get(i)&&!candidate.get(i).publicationAuthorized(),"ordered immutable geometry has no publication authority");
        check(plan.execution().equals(SparseCertifiedPhaseColumnPlan.EXECUTION)&&!plan.sourceStockAlignmentProved()
                &&!plan.nativeBlockQuantizationPerformed()&&!plan.publicationAuthorized(),"execution identity does not grant source/native authority");
    }
    private static void translatedBoundaries() {
        for(int datum:new int[]{-32,0,1600})for(boolean flat:new boolean[]{false,true})for(double thickness:new double[]{0,.125,1,2.5})for(double input:new double[]{0,1,8}) {
            parity(fixture(datum,thickness,flat,input),heights(datum));
        }
        var pure=fixture(0,2,true,16);var values=pure.measureCubes(List.of(-1,0,3,2000),4,WORK).requireComplete();
        var expected=List.of(SparseFinalPhaseColumnPlan.Phase.ROCK,SparseFinalPhaseColumnPlan.Phase.SEDIMENT,
                SparseFinalPhaseColumnPlan.Phase.WATER,SparseFinalPhaseColumnPlan.Phase.AIR);
        for(int i=0;i<expected.size();i++)check(values.get(i).completePhase().orElseThrow()==expected.get(i),"all four pure phases are actually exercised");
        for(int y:List.of(-1,0,3,2000))check(pure.measureCubes(List.of(y),1,WORK).workConsumed()
                <pure.measureCubesContactReference(List.of(y),1,WORK).workConsumed(),"each of four proved phases actually bypasses contact arithmetic");
        check(values.get(2).waterByLakeM3().size()==1,"single certified lake ID retained");
        for(double thickness:new double[]{Math.ulp(1600.0)*.125,Math.ulp(1600.0)*.75,Math.ulp(1600.0),Math.nextDown(1.0),Math.nextUp(1.0)}) {
            var p=fixture(1600,thickness,true,0);parity(p,heights(1600));
            check(!p.sourceStockAlignmentProved(),"sub-ULP contacts do not erase unprojected stock obligation");
        }
    }
    private static void separateLakes() {
        var f=SparseFinalPhaseColumnPlanTest.reshape(SparseFinalHydrologyTest.doubleBowl(),.5,.5,0,0,false);
        double each=(1.0/60+1.0/12+1.0/60+1.0/300)*1.5*1.5*1.5;
        var water=SparseFinalHydrology.solveBound(f.id(),f.mesh(),f.plan(),f.execution(),f.frozen(),
                List.of(SparseFinalHydrologyTest.receipt(f,"a","c/0/0",each),SparseFinalHydrologyTest.receipt(f,"b","c/1/0",each)),List.of(),
                new SparseFinalHydrology.Limits(2000,4000,2_000_000,96,1e-10,6143));water.requireComplete();
        var p=SparseCertifiedPhaseColumnPlan.compile(water,-2,-1,LIMITS).requireComplete();parity(p,heights(0));
        check(p.measureCubes(List.of(0,1,2),3,WORK).requireComplete().stream().anyMatch(c->c.waterByLakeM3().size()==2&&c.completePhase().isEmpty()),"different equal-head lakes remain separate, not globally uniform water");
    }
    private static SparseHistoryReconstruction.OriginalSurfaceNode node(String id,double x,double z,double bed,double thickness) {
        return new SparseHistoryReconstruction.OriginalSurfaceNode(id,x,z,bed,thickness,bed+thickness);
    }
    private static SparseCertifiedPhaseColumnPlan.Plan synthetic(List<SparseCertifiedPhaseColumnPlan.SourceTriangle> triangles) throws Exception {
        var workType=Class.forName(SparseCertifiedPhaseColumnPlan.class.getName()+"$Work");
        var constructor=workType.getDeclaredConstructor(long.class);constructor.setAccessible(true);
        var method=SparseCertifiedPhaseColumnPlan.class.getDeclaredMethod("compileGeometry",int.class,int.class,
                SparseCertifiedPhaseColumnPlan.Limits.class,int.class,String.class,String.class,List.class,workType);method.setAccessible(true);
        return ((SparseCertifiedPhaseColumnPlan.Outcome)method.invoke(null,0,0,LIMITS,triangles.size(),"synthetic-no-accepted-water-history",
                "synthetic-contact-bounds-only",triangles,constructor.newInstance(WORK))).requireComplete();
    }
    private static void syntheticBoundGuards() throws Exception {
        var a=node("a",0,0,0,0);var b=node("b",1,0,0,0);var c=node("c",1,1,0,0);var d=node("d",0,1,0,0);
        var first=new SparseHistoryReconstruction.OriginalSurfaceTriangle("first",List.of(a,b,c));
        var second=new SparseHistoryReconstruction.OriginalSurfaceTriangle("second",List.of(a,c,d));
        var lakeA=Optional.of(new SparseCertifiedPhaseColumnPlan.LakeHead("lake-a",10));
        var lakeB=Optional.of(new SparseCertifiedPhaseColumnPlan.LakeHead("lake-b",10));
        for(var other:List.of(lakeB,Optional.<SparseCertifiedPhaseColumnPlan.LakeHead>empty())) {
            var p=synthetic(List.of(new SparseCertifiedPhaseColumnPlan.SourceTriangle(first,lakeA),new SparseCertifiedPhaseColumnPlan.SourceTriangle(second,other)));
            parity(p,List.of(-1,0,1,9,10,11));
            var cell=p.measureCubes(List.of(1),1,WORK).requireComplete().getFirst();
            check(cell.completePhase().isEmpty()&&cell.waterByLakeM3().size()==(other.isEmpty()?1:2),"synthetic full-height lake metadata guard cannot merge different IDs or dry support");
        }
        var tangent=new SparseHistoryReconstruction.OriginalSurfaceTriangle("tangent",List.of(
                node("t0",1,0,TallWorldSpec.MIN_Y,0),node("t1",2,0,TallWorldSpec.MIN_Y,0),node("t2",1,1,TallWorldSpec.MIN_Y,0)));
        var normal=List.of(new SparseCertifiedPhaseColumnPlan.SourceTriangle(first,lakeA),new SparseCertifiedPhaseColumnPlan.SourceTriangle(second,lakeA));
        var input=new ArrayList<>(normal);input.add(new SparseCertifiedPhaseColumnPlan.SourceTriangle(tangent,Optional.empty()));
        var p=synthetic(input);parity(p,List.of(-1,0,1,9,10,11));
        check(p.conservativePureRockTopExclusive()==0,"zero-area tangent does not lower conservative rock bound");
        check(p.measureCubes(List.of(1),1,WORK).requireComplete().getFirst().completePhase().orElseThrow()==SparseFinalPhaseColumnPlan.Phase.WATER,
                "zero-area dry tangent cannot disable proven one-lake water");
        check(p.measureCubes(List.of(1),1,WORK).workConsumed()<p.measureCubesContactReference(List.of(1),1,WORK).workConsumed(),"tangent case actually uses pure water proof");
        for(double bed:new double[]{Math.nextDown(-1.0),-1,Math.nextUp(-1.0),Math.nextDown(1.0),1,Math.nextUp(1.0)}) {
            var n0=node("p0",0,0,bed,.125);var n1=node("p1",1,0,bed+.5,1.125);var n2=node("p2",1,1,bed+.75,2.125);var n3=node("p3",0,1,bed+.25,.625);
            var triangles=List.of(new SparseCertifiedPhaseColumnPlan.SourceTriangle(new SparseHistoryReconstruction.OriginalSurfaceTriangle("p-first",List.of(n0,n1,n2)),lakeA),
                    new SparseCertifiedPhaseColumnPlan.SourceTriangle(new SparseHistoryReconstruction.OriginalSurfaceTriangle("p-second",List.of(n0,n2,n3)),lakeA));
            parity(synthetic(triangles),heights(0));
        }
        System.out.println("EXACT_PURE_RANGES_SYNTHETIC_GUARDS_OK mixed_lake_ids=true dry_wet_support=true zero_area_tangent=true adjacent_binary_contacts=true accepted_history=false native=false publication=false");
    }
    private static void budgets() throws Exception {
        var p=fixture(0,2,true,16);var heights=List.of(-1,0,3,2000,3);
        var baseline=p.measureCubes(heights,5,WORK);var expected=baseline.requireComplete();
        check(p.measureCubes(heights,5,baseline.workConsumed()).requireComplete().equals(expected),"exact total pure-range allowance");
        var failed=p.measureCubes(heights,5,baseline.workConsumed()-1);
        check(failed.cubes().isEmpty()&&failed.reason()==SparseCertifiedPhaseColumnPlan.Reason.WORK_EXHAUSTED,"late pure output shortage exposes no prefix");
        var sites=new AtomicInteger();PlanningCancellation.run(()->{sites.incrementAndGet();return false;},()->p.measureCubes(heights,5,WORK));
        for(int at:new int[]{1,sites.get()/2,sites.get()-1}) {
            var count=new AtomicInteger();reject(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->count.incrementAndGet()>=at,()->p.measureCubes(heights,5,WORK)));
        }
        check(p.measureCubes(heights,5,WORK).requireComplete().equals(expected),"retry after pure-range cancellation");
        var reads=new AtomicInteger();var oversized=new AbstractList<Integer>() {
            public int size(){return Integer.MAX_VALUE;}
            public Integer get(int i){reads.incrementAndGet();throw new AssertionError("oversized input read");}
        };
        var cap=p.measureCubes(oversized,5,WORK);
        check(cap.reason()==SparseCertifiedPhaseColumnPlan.Reason.STRUCTURE_LIMIT&&cap.workConsumed()==0&&reads.get()==0,"count preflight before allocation or access");
        try(var pool=Executors.newFixedThreadPool(2)) {
            var jobs=List.<java.util.concurrent.Callable<List<SparseCertifiedPhaseColumnPlan.Cube>>>of(
                    ()->p.measureCubes(heights,5,WORK).requireComplete(),()->p.measureCubes(heights,5,WORK).requireComplete());
            for(var f:pool.invokeAll(jobs))check(f.get().equals(expected),"shared immutable constants/ranges do not share mutable scratch");
        }
        reject(UnsupportedOperationException.class,()->expected.clear());
        reject(UnsupportedOperationException.class,()->expected.get(2).waterByLakeM3().clear());
        // Mixed fallback still exceeds the same narrow rational allowance.
        var f=SparseFinalPhaseColumnPlanTest.reshape(SparseFinalHydrologyTest.square(-2,-2,4,0,0,false),0,0,0,.5,false);
        var water=SparseFinalPhaseColumnPlanTest.solve(f,4*(8.0/48),20);
        var narrow=SparseCertifiedPhaseColumnPlan.compile(water,-2,-2,new SparseCertifiedPhaseColumnPlan.Limits(100,64,WORK)).requireComplete();
        var late=narrow.measureCubes(List.of(2000,2),2,WORK);
        check(late.cubes().isEmpty()&&late.reason()==SparseCertifiedPhaseColumnPlan.Reason.RATIONAL_BITS_EXHAUSTED,"pure air prefix cannot hide later exact mixed-cell refusal");
    }
    private record Cost(long ns,long bytes,long work,List<SparseCertifiedPhaseColumnPlan.Cube> cells) { }
    private static Cost measure(SparseCertifiedPhaseColumnPlan.Plan p,List<Integer> heights,boolean reference) {
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long id=Thread.currentThread().threadId();
        long before=bean.getThreadAllocatedBytes(id),start=System.nanoTime();
        var out=reference?p.measureCubesContactReference(heights,8192,WORK):p.measureCubes(heights,8192,WORK);
        long ns=System.nanoTime()-start,bytes=bean.getThreadAllocatedBytes(id)-before;
        return new Cost(ns,bytes,out.workConsumed(),out.requireComplete());
    }
    private static void fullColumnCost() {
        var p=fixture(1600,.5,false,4*(8.0/48));var heights=new ArrayList<Integer>();
        for(int y=TallWorldSpec.MIN_Y;y<TallWorldSpec.MIN_Y+TallWorldSpec.HEIGHT;y++)heights.add(y);
        var oldNs=new ArrayList<Long>();var newNs=new ArrayList<Long>();var oldBytes=new ArrayList<Long>();var newBytes=new ArrayList<Long>();long oldWork=0,newWork=0;
        for(int i=-4;i<8;i++) {
            Cost reference,candidate;
            if((i&1)==0){reference=measure(p,heights,true);candidate=measure(p,heights,false);}
            else{candidate=measure(p,heights,false);reference=measure(p,heights,true);}
            check(candidate.cells.equals(reference.cells),"all8192 native-height cell records match exact contact integration");
            check(candidate.work<reference.work&&candidate.bytes<reference.bytes,"same-column proven ranges reduce measured work/allocation");
            oldWork=reference.work;newWork=candidate.work;
            if(i>=0){oldNs.add(reference.ns);newNs.add(candidate.ns);oldBytes.add(reference.bytes);newBytes.add(candidate.bytes);}
        }
        System.out.println("EXACT_PURE_RANGES_PAIRED_COST reference_ns="+oldNs+" proved_ns="+newNs+" reference_thread_bytes="+oldBytes+" proved_thread_bytes="+newBytes
                +" reference_work="+oldWork+" proved_work="+newWork+" cells=8192 warmup_pairs=4 measured_pairs=8 alternating=true complete_exact_records_equal=true plan_precompiled=true upstream=false source_integration=false native=false light=false full=false client=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void reject(Class<? extends Throwable> type,Runnable operation) {
        try{operation.run();}catch(Throwable t){check(type.isInstance(t),"expected "+type+" got "+t);return;}throw new AssertionError("Expected "+type);
    }
    private static void check(boolean value,String reason){checks++;if(!value)throw new AssertionError(reason);}
}
