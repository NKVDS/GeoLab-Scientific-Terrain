package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import static com.geolab.worldgen.natural.SparseExactBasinWaterTest.*;

/** SAME accepted finite history; actual multi-basin natural closure unproved. */
public final class CausalExactBasinWaterTest {
    private static int checks;
    public static void main(String[] args) throws Exception {
        var actual=CausalSedimentStockProjectionTest.actual(CausalSedimentStockTraceTest.declaration());
        var source=actual.program().conservativeSedimentReconstruction(CausalSedimentStockProjectionTest.limits(WORK)).requireComplete();
        var domain=source.prepareHydraulicDomain(actual.execution(),new SparseConservativeHydraulicDomain.Limits(4000,10000,8192,WORK)).requireComplete();
        var forest=domain.prepareTopology(new SparseExactHydraulicTopology.Limits(4000,WORK)).requireComplete();
        var built=SparseExactBasinStorage.compile(domain,forest,storageLimits(WORK));var program=built.requireComplete();
        verifyStorage(domain,program);
        var solved=SparseConservativeBasinWater.solve(program,waterLimits(WORK));var allocation=solved.requireComplete();
        verifyAllocation(domain,program,allocation);
        var profile=domain.prepareStorageProfile(WORK).requireComplete();
        var previous=SparseConservativeSingleBasinWater.solve(domain,forest,profile,new SparseConservativeSingleBasinWater.Limits(16,WORK)).requireComplete();
        var pool=allocation.pools().values().iterator().next();
        check(forest.basins().size()==1&&allocation.pools().size()==1,"actual laboratory history still has one basin, not actual multiple-basin evidence");
        check(pool.waterM3().equals(previous.waterM3())&&pool.lowerHeadY().equals(previous.lowerHeadY())&&pool.upperHeadY().equals(previous.upperHeadY()),"new generic forest solver exactly matches independent old single-basin stock and all head endpoints");
        check(!allocation.fingerprint().equals(previous.fingerprint())&&!program.fingerprint().equals(profile.fingerprint()),"new model/executor identities explicit, not forged old pool receipts");
        check(allocation.retainedOwners().size()==1&&allocation.inheritedReductionResidualM3().equals(domain.inheritedReductionResidualM3()),"actual original stock once, inherited scalar residual uncredited");
        check(SparseConservativeBasinWater.solve(program,waterLimits(solved.workConsumed())).requireComplete().pools().equals(allocation.pools()),"actual exact solve budget");
        var shortSolve=SparseConservativeBasinWater.solve(program,waterLimits(solved.workConsumed()-1));
        check(shortSolve.allocation().isEmpty()&&shortSolve.reason().equals("WORK_EXHAUSTED"),"actual late allocation refuses entire result");
        check(SparseExactBasinStorage.compile(domain,forest,storageLimits(built.workConsumed())).requireComplete().fingerprint().equals(program.fingerprint()),"actual exact compilation budget");
        var shortBuild=SparseExactBasinStorage.compile(domain,forest,storageLimits(built.workConsumed()-1));
        check(shortBuild.program().isEmpty()&&shortBuild.reason().equals("WORK_EXHAUSTED"),"actual late compilation refuses capability");
        owner(program,Collections.newSetFromMap(new IdentityHashMap<>()));owner(allocation,Collections.newSetFromMap(new IdentityHashMap<>()));
        cancel(()->SparseExactBasinStorage.compile(domain,forest,storageLimits(WORK)));
        cancel(()->SparseConservativeBasinWater.solve(program,waterLimits(WORK)));
        cost(domain,forest,profile,program);
        System.out.println("CAUSAL_EXACT_BASIN_WATER_OK checks="+checks+" nodes="+domain.nodes().size()+" faces="+domain.faces().size()+" actual_basins="+forest.basins().size()+" actual_pools="+allocation.pools().size()+" prepare_work="+built.workConsumed()+" solve_work="+solved.workConsumed()+" same_actual_finite_history=true independent_polygon_flood=true original_single_basin_parity=true retained_stock_once=true natural_multi_basin_closure=false spatial_water_sources=false native=false publication=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void cost(SparseConservativeHydraulicDomain.Domain domain,SparseExactHydraulicTopology.Forest forest,
            SparseExactRoofStorageProfile.Profile profile,SparseExactBasinStorage.Program program) {
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();
        var ns=new long[3][8];var bytes=new long[3][8];
        for(int round=-4;round<8;round++)for(int k=0;k<3;k++) {
            int mode=(round&1)==0?k:2-k;long b=bean.getThreadAllocatedBytes(thread),t=System.nanoTime();
            if(mode==0)SparseExactBasinStorage.compile(domain,forest,storageLimits(WORK)).requireComplete();
            else if(mode==1)SparseConservativeSingleBasinWater.solve(domain,forest,profile,new SparseConservativeSingleBasinWater.Limits(16,WORK)).requireComplete();
            else SparseConservativeBasinWater.solve(program,waterLimits(WORK)).requireComplete();
            long elapsed=System.nanoTime()-t,allocated=bean.getThreadAllocatedBytes(thread)-b;
            if(round>=0){ns[mode][round]=elapsed;bytes[mode][round]=allocated;}
        }
        for(int mode=0;mode<3;mode++)System.out.println("EXACT_BASIN_WATER_COST mode="+mode+" ns="+Arrays.toString(ns[mode])+" thread_bytes="+Arrays.toString(bytes[mode])+" mode0=component_prepare mode1=previous_single_solve mode2=forest_solve same_jvm_alternating=true warmups=4 samples=8 upstream_history=false source_reconstruction=false finite_input_precompiled=true native=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void owner(Object value,Set<Object> seen) throws Exception {
        if(value==null||!seen.add(value))return;
        if(value instanceof Collection<?> c){for(var v:c)owner(v,seen);return;}
        if(value instanceof Map<?,?> m){for(var e:m.entrySet()){owner(e.getKey(),seen);owner(e.getValue(),seen);}return;}
        if(value instanceof Optional<?> o){if(o.isPresent())owner(o.orElseThrow(),seen);return;}
        if(!value.getClass().getName().startsWith("com.geolab."))return;
        check(!Set.of("Domain","Forest","Result","FrozenField","Arithmetic","Work","State").contains(value.getClass().getSimpleName()),"no retained domain/history/forest/solver/scratch owner");
        for(var f:value.getClass().getDeclaredFields())if(!Modifier.isStatic(f.getModifiers())){check(Modifier.isFinal(f.getModifiers()),"immutable owner field");f.setAccessible(true);owner(f.get(value),seen);}
    }
    private static void cancel(Supplier<?> action) {
        var sites=new AtomicInteger();PlanningCancellation.run(()->{sites.incrementAndGet();return false;},action);
        for(int at:new int[]{1,Math.max(1,sites.get()/2),Math.max(1,sites.get()-1)}){var count=new AtomicInteger();try{PlanningCancellation.run(()->count.incrementAndGet()>=at,action);}catch(PlanningCancellation.Cancelled expected){checks++;continue;}throw new AssertionError("expected cancellation");}
    }
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
}
