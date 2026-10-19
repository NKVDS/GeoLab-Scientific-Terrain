package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Actual intrinsic geological contacts, joint historical stocks and water;
 * finite lab exterior only, no natural or native acceptance. */
public final class CausalJointGeologicalCompilerTest {
    private static final long WORK=8_000_000;
    private static long checks;
    private static volatile String consumed;
    private static final List<NaturalJointGeologicalSupport.Tile> WHOLE=List.of(new NaturalJointGeologicalSupport.Tile("whole",-4,-4,14,6));
    private static final List<NaturalJointGeologicalSupport.Tile> SPLIT=List.of(new NaturalJointGeologicalSupport.Tile("left",-4,-4,7,6),new NaturalJointGeologicalSupport.Tile("right",3,-4,7,6));
    private static final CausalJointGeologicalCompiler.Exterior LAB=new CausalJointGeologicalCompiler.Exterior() {
        public String fingerprint(){return "joint-compiler-finite-laboratory-v1";}
        public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q){return NaturalSparseParentPlan.BoundaryWitness.divide(q,"Whole-history prescribed lab wall, not natural closure");}
        public NaturalSparseParentPlan.BoundaryWitness routingWitness(NaturalJointGeologicalSupport.RoutingBoundaryQuery q){return new NaturalSparseParentPlan.BoundaryWitness(
                NaturalSparseParentPlan.BoundaryKind.CERTIFIED_DIVIDE,q.fingerprint(),"Whole-history prescribed lab primal wall",true,0,false,false,0,0,0);}
    };
    private static CausalJointGeologicalCompiler.Limits limits() {
        return new CausalJointGeologicalCompiler.Limits(new NaturalJointGeologicalSupport.Limits(100,1000,4000,10000,WORK),2,
                new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,WORK),
                new CausalConservativeWaterCompiler.Limits(CausalSedimentStockProjectionTest.limits(WORK),
                        new SparseConservativeHydraulicDomain.Limits(4000,10000,8192,WORK),new SparseExactHydraulicTopology.Limits(4000,WORK),
                        new SparseExactBasinStorage.Limits(4000,10000,WORK),new SparseConservativeBasinWater.Limits(4000,4000,16,WORK)));
    }
    private static CausalRockComponentCompiler.Manifest manifest(long cap) {
        var m=CausalRockComponentCompiler.Manifest.from(CausalSedimentStockTraceTest.declaration(),Optional.empty());
        return new CausalRockComponentCompiler.Manifest(m.geology(),m.epoch(),m.approvalEpoch(),m.minimumSourcedY(),m.forcing(),m.evolution(),m.parentLimits(),m.maximumSegments(),m.particleLimits(),m.finalWater(),cap);
    }
    private static CausalJointGeologicalCompiler.Outcome compile(CausalRockComponentCompiler.Manifest m,List<NaturalJointGeologicalSupport.Tile> tiles) {
        return CausalJointGeologicalCompiler.compile(m,tiles,LAB,limits());
    }
    public static void main(String[] args) throws Exception {
        var m=manifest(WORK);var actual=compile(m,SPLIT);var p=actual.requireComplete();
        var whole=compile(m,WHOLE).requireComplete();same(p,whole);
        same(p,compile(m,List.of(new NaturalJointGeologicalSupport.Tile("b",3,-4,7,6),new NaturalJointGeologicalSupport.Tile("a",-4,-4,7,6))).requireComplete());
        check(p.recipe().algorithmVersion().equals(CausalJointGeologicalCompiler.MODEL)&&p.recipe().modules().get("joint-original-support").equals(NaturalJointGeologicalSupport.MODEL),"actual joint route has explicit scientific identity");
        check(!p.recipe().modules().containsKey("component-queries")&&!p.recipe().modules().containsKey("evolved-rock-material-query"),"unexecuted old component/rock-query modules not advertised");
        check(p.conservativeWater().domain().nodes().size()==189&&p.conservativeWater().allocation().pools().size()>=2,"actual 189-node geology and multiple finite pools survive joint dispatch");
        check(p.workConsumed()==p.stageWork().values().stream().mapToLong(Long::longValue).sum(),"all stage/snapshot charges add up");
        for(long cap:new long[]{actual.workConsumed()-1,actual.workConsumed()}) {
            var out=compile(manifest(cap),SPLIT);check(out.workConsumed()<=cap,"shared total work is not reset");
            check(out.program().isPresent()==(cap==actual.workConsumed()),"exact/one-short total cap");
            if(out.program().isEmpty())check(out.reason().equals("SNAPSHOT_WORK_EXHAUSTED"),"one-short fails final immutable-owner admission: "+out.reason());
        }
        var absent=new CausalJointGeologicalCompiler.Exterior() {
            public String fingerprint(){return "joint-missing-primal-exterior";}
            public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q){return LAB.witness(q);}
            public NaturalSparseParentPlan.BoundaryWitness routingWitness(NaturalJointGeologicalSupport.RoutingBoundaryQuery q){return new NaturalSparseParentPlan.BoundaryWitness(
                    NaturalSparseParentPlan.BoundaryKind.UNKNOWN,q.fingerprint(),"No complete cardinal exterior history",false,0,false,false,0,0,0);}
        };
        var unknown=CausalJointGeologicalCompiler.compile(m,SPLIT,absent,limits());
        check(unknown.program().isEmpty()&&unknown.reason().equals("SUPPORT_BOUNDARY_UNKNOWN"),"unknown cardinal routing exterior blocks actual compiler, no legacy fallback");
        var l=limits();var stages=List.of(
                new CausalJointGeologicalCompiler.Limits(new NaturalJointGeologicalSupport.Limits(100,1000,5,10000,WORK),2,l.nodal(),l.spatial(),l.water()),
                new CausalJointGeologicalCompiler.Limits(l.support(),2,new SparseSedimentStratigraphy.Limits(1000,100000,4000,1),l.spatial(),l.water()),
                new CausalJointGeologicalCompiler.Limits(l.support(),2,l.nodal(),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,1),l.water()),
                new CausalJointGeologicalCompiler.Limits(l.support(),2,l.nodal(),l.spatial(),new CausalConservativeWaterCompiler.Limits(l.water().sediment(),
                        new SparseConservativeHydraulicDomain.Limits(4000,10000,8192,1),l.water().topology(),l.water().storage(),l.water().allocation())));
        String[] reasons={"SUPPORT_NODE_LIMIT","NODAL_WORK_EXHAUSTED","SPATIAL_WORK_EXHAUSTED","WATER_DOMAIN_WORK_EXHAUSTED"};
        for(int i=0;i<stages.size();i++) {var out=CausalJointGeologicalCompiler.compile(m,SPLIT,LAB,stages.get(i));check(out.program().isEmpty()&&out.reason().equals(reasons[i]),"explicit stage cap: "+out.reason());}
        var checkpoints=new AtomicInteger();PlanningCancellation.run(()->{checkpoints.incrementAndGet();return false;},()->compile(m,SPLIT).requireComplete());
        for(int divisor:new int[]{4,2}) {
            var seen=new AtomicInteger();int cutoff=checkpoints.get()/divisor;
            rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->seen.incrementAndGet()>cutoff,()->compile(m,SPLIT)),"mid-chain cancellation");
        }
        same(p,compile(m,SPLIT).requireComplete());
        try(var executor=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            for(var future:executor.invokeAll(List.<java.util.concurrent.Callable<CausalJointGeologicalCompiler.Program>>of(()->compile(m,SPLIT).requireComplete(),()->compile(m,SPLIT).requireComplete())))same(p,future.get());
        }
        owner(p,Collections.newSetFromMap(new IdentityHashMap<>()));
        check(!p.naturalPhysicalClosureProved()&&!p.publicationAuthorized(),"joint dispatch is still not natural closure/publication");
        cost(m);
        System.out.println("CAUSAL_JOINT_GEOLOGICAL_COMPILER_OK checks="+checks+" work="+actual.workConsumed()+" stages="+p.stageWork()
                +" actual_intrinsic_geology=true actual_joint_history=true actual_stock_water=true split_union_exact=true shared_work=true immutable_detached_owner=true"
                +" natural_closure=false saved_selection=false native=false world_dispatch=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void same(CausalJointGeologicalCompiler.Program a,CausalJointGeologicalCompiler.Program b) {
        check(a.fingerprint().equals(b.fingerprint())&&a.historyFingerprint().equals(b.historyFingerprint())&&a.reconstructionFingerprint().equals(b.reconstructionFingerprint()),"tile partition/order/names change no joint history/geometry/water identity");
        check(a.conservativeWater().allocation().pools().equals(b.conservativeWater().allocation().pools()),"exact actual finite pool records");
        // Input admission counts tiles; physical outputs do not use those names/counts.
        check(a.conservativeWater().source().fingerprint().equals(b.conservativeWater().source().fingerprint()),"same source-resolved exact stock roof");
    }
    private static void owner(Object value,Set<Object> seen) throws Exception {
        if(value==null||!seen.add(value))return;
        check(!(value instanceof SparseLandscapeEvolution.Result)&&!(value instanceof SparseLandscapeEvolution.Mesh)
                &&!(value instanceof NaturalJointGeologicalSupport.Prepared)&&!(value instanceof NaturalJointGeologicalSupport.Executed)
                &&!(value instanceof NaturalJointGeologicalSupport.Source)&&!(value instanceof CausalJointGeologicalCompiler.Exterior)
                &&!(value instanceof SparseExactBasinStorage.Program),"completed joint water owner cannot retain staging/source/capacity solver");
        if(value instanceof Map<?,?> map){for(var e:map.entrySet()){owner(e.getKey(),seen);owner(e.getValue(),seen);}return;}
        if(value instanceof Iterable<?> list){for(var item:list)owner(item,seen);return;}
        if(value instanceof Optional<?> optional){if(optional.isPresent())owner(optional.orElseThrow(),seen);return;}
        if(value.getClass().isEnum()||!value.getClass().getName().startsWith("com.geolab."))return;
        for(var f:value.getClass().getDeclaredFields())if(!Modifier.isStatic(f.getModifiers())&&!f.getType().isPrimitive()) {f.setAccessible(true);owner(f.get(value),seen);}
    }
    private static void cost(CausalRockComponentCompiler.Manifest m) {
        var bean=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();long[] ns=new long[8],bytes=new long[8];
        for(int i=-4;i<8;i++) {long before=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();var p=compile(m,SPLIT).requireComplete();consumed=p.fingerprint();
            long elapsed=System.nanoTime()-start,allocation=bean.getThreadAllocatedBytes(thread)-before;if(i>=0){ns[i]=elapsed;bytes[i]=allocation;}}
        System.out.println("JOINT_GEOLOGICAL_CHAIN_COST ns="+Arrays.toString(ns)+" thread_bytes="+Arrays.toString(bytes)
                +" warmups=4 samples=8 intrinsic_geology_precompiled=true joint_support_history_profiles_stocks_water_snapshots=true footprint_native_client=false"
                +" retained_heap=UNMEASURED speedup=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    private static void rejects(Class<? extends Throwable> type,Runnable action,String why){try{action.run();throw new AssertionError(why);}catch(Throwable t){if(!type.isInstance(t))throw t;checks++;}}
}
