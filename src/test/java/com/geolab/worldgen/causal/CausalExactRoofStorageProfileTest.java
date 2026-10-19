package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.Modifier;
import java.math.BigInteger;
import java.util.*;
import java.util.function.Supplier;
import java.util.concurrent.atomic.AtomicInteger;

public final class CausalExactRoofStorageProfileTest {
    private static int checks;
    private static final long WORK=8_000_000;
    private static ExactRational head(int n){return new ExactRational(BigInteger.valueOf(n),BigInteger.ONE);}
    public static void main(String[] args) throws Exception {
        var fixture=CausalSedimentStockProjectionTest.actual(CausalSedimentStockTraceTest.declaration());
        var p=fixture.program().conservativeSedimentReconstruction(CausalSedimentStockProjectionTest.limits(WORK)).requireComplete();
        var domain=p.prepareHydraulicDomain(fixture.execution(),new SparseConservativeHydraulicDomain.Limits(4000,10000,8192,WORK)).requireComplete();
        var prepared=domain.prepareStorageProfile(WORK);var profile=prepared.requireComplete();
        check(profile.domainFingerprint().equals(domain.fingerprint())&&profile.triangleCount()==domain.faces().size(),"compiled profile binds every original exact face");
        int comparisons=0;
        for(var node:domain.nodes().values()) {
            var reference=domain.storageAt(node.roofY(),WORK);var value=profile.storageAt(node.roofY(),WORK);
            check(reference.requireComplete().volumeM3().equals(value.requireComplete().volumeM3()),"every actual rational critical head exactly equals independent clipping, not approximate curve fit");comparisons++;
        }
        for(int h:new int[]{-10000,1570,1571,1572,1573,1574,1575,1576,1580,10000}) {
            var reference=domain.storageAt(head(h),WORK);var result=profile.storageAt(head(h),WORK);
            check(reference.requireComplete().volumeM3().equals(result.requireComplete().volumeM3()),"positive/empty/full original support parity");comparisons++;
        }
        var value=profile.storageAt(head(1575),WORK);
        check(profile.storageAt(head(1575),value.workConsumed()).requireComplete().equals(value.requireComplete()),"exact query work allowance");
        var shortQuery=profile.storageAt(head(1575),value.workConsumed()-1);check(shortQuery.storage().isEmpty()&&shortQuery.reason().equals("WORK_EXHAUSTED"),"late profile query refusal returns no prefix");
        check(domain.prepareStorageProfile(prepared.workConsumed()).requireComplete().fingerprint().equals(profile.fingerprint()),"exact profile preparation work");
        var shortCompile=domain.prepareStorageProfile(prepared.workConsumed()-1);check(shortCompile.profile().isEmpty()&&shortCompile.reason().equals("WORK_EXHAUSTED"),"late profile preparation refusal atomic");
        check(!profile.waterAllocated()&&!profile.publicationAuthorized(),"profile is not a finite lake solve or publication capability");
        var oversized=new ExactRational(BigInteger.ONE.shiftLeft(8192),BigInteger.ONE);
        check(profile.storageAt(oversized,WORK).reason().equals("RATIONAL_BITS_EXHAUSTED"),"oversized head admission before branch pruning");
        cancel(()->domain.prepareStorageProfile(WORK));cancel(()->profile.storageAt(head(1575),WORK));
        owner(profile,Collections.newSetFromMap(new IdentityHashMap<>()));
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var jobs=List.<java.util.concurrent.Callable<SparseExactRoofStorageProfile.Storage>>of(()->profile.storageAt(head(1575),WORK).requireComplete(),()->profile.storageAt(head(1575),WORK).requireComplete());
            for(var f:pool.invokeAll(jobs))check(f.get().equals(value.requireComplete()),"profile query scratch invocation-local");
        }
        var tree=domain.prepareTopology(new SparseExactHydraulicTopology.Limits(4000,WORK)).requireComplete();
        var solved=SparseConservativeSingleBasinWater.solve(domain,tree,profile,new SparseConservativeSingleBasinWater.Limits(16,WORK));
        var water=solved.requireComplete();
        check(water.waterM3().equals(domain.retainedM3())&&water.finiteInventoryEquilibrated(),"actual finite input, not rounded bracket-endpoint volume");
        var low=domain.storageAt(water.lowerHeadY(),WORK).requireComplete().volumeM3();var high=domain.storageAt(water.upperHeadY(),WORK).requireComplete().volumeM3();
        check(compare(low,water.waterM3())<=0&&compare(high,water.waterM3())>=0,"independent original contact clipping encloses ACTUAL finite inventory");
        check(compare(water.upperHeadY(),water.firstUnknownExteriorHeadY())<0,"actual positive finite lake remains strictly below every unknown exterior edge");
        var coarse=SparseConservativeSingleBasinWater.solve(domain,tree,profile,new SparseConservativeSingleBasinWater.Limits(0,WORK)).requireComplete();
        check(coarse.fingerprint().equals(water.fingerprint())&&!coarse.observerFingerprint().equals(water.observerFingerprint()),"one implicit exact equilibrium with separately identified bracket observer");
        check(compare(water.lowerHeadY(),coarse.lowerHeadY())>=0&&compare(water.upperHeadY(),coarse.upperHeadY())<=0,"refinement narrows without changing scientific solution or stock");
        check(SparseConservativeSingleBasinWater.solve(domain,tree,profile,new SparseConservativeSingleBasinWater.Limits(16,solved.workConsumed())).requireComplete().observerFingerprint().equals(water.observerFingerprint()),"exact finite solve work bound");
        var shortSolve=SparseConservativeSingleBasinWater.solve(domain,tree,profile,new SparseConservativeSingleBasinWater.Limits(16,solved.workConsumed()-1));
        check(shortSolve.pool().isEmpty()&&shortSolve.reason().equals("WORK_EXHAUSTED"),"late finite solve refusal exposes no pool prefix");
        check(!water.naturalPhysicalClosureProved()&&!water.globalStockSpent()&&!water.spatialWaterSourcePartitionResolved()&&!water.publicationAuthorized(),"actual conditional pool not natural closure, native, source debit or spatial phase receipt");
        cancel(()->SparseConservativeSingleBasinWater.solve(domain,tree,profile,new SparseConservativeSingleBasinWater.Limits(16,WORK)));owner(water,Collections.newSetFromMap(new IdentityHashMap<>()));
        System.out.println("CONSERVATIVE_SINGLE_BASIN_ACTUAL_OK water_m3="+water.waterM3()+" lower_head="+water.lowerHeadY()+" upper_head="+water.upperHeadY()+" refinements="+water.refinements()+" solve_work="+solved.workConsumed()+" independent_polygon_stock_bracket=true unknown_exterior_not_reached=true exact_stock_not_endpoint_volume=true natural_closure=false spatial_partition=false native=false");
        solveCost(domain,tree,profile);
        cost(domain,profile);
        System.out.println("CAUSAL_EXACT_ROOF_STORAGE_PROFILE_OK checks="+checks+" original_faces="+profile.triangleCount()+" exact_clip_comparisons="+comparisons+" prepare_work="+prepared.workConsumed()+" query_work="+value.workConsumed()+" same_exact_geometry=true fitted_samples=false actual_finite_history=true water_allocated=false native=false saved_activation=false publication=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static int compare(ExactRational left,ExactRational right){return left.numerator().multiply(right.denominator()).compareTo(right.numerator().multiply(left.denominator()));}
    private static void solveCost(SparseConservativeHydraulicDomain.Domain domain,SparseExactHydraulicTopology.Forest tree,SparseExactRoofStorageProfile.Profile profile) {
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();long[] ns=new long[8],bytes=new long[8];long work=0;
        for(int i=-4;i<8;i++) {
            long b=bean.getThreadAllocatedBytes(thread),t=System.nanoTime();var solved=SparseConservativeSingleBasinWater.solve(domain,tree,profile,new SparseConservativeSingleBasinWater.Limits(16,WORK));
            check(solved.requireComplete().waterM3().equals(domain.retainedM3()),"finite solve absolute cost keeps original inventory");
            long elapsed=System.nanoTime()-t,allocated=bean.getThreadAllocatedBytes(thread)-b;
            if(i>=0){ns[i]=elapsed;bytes[i]=allocated;work=solved.workConsumed();}
        }
        System.out.println("CONSERVATIVE_SINGLE_BASIN_ABSOLUTE_COST solve_ns="+Arrays.toString(ns)+" solve_thread_bytes="+Arrays.toString(bytes)+" solve_work="+work+" refinements=16 warmups=4 samples=8 domain_topology_profile_precompiled=true upstream_history=false sediment_reconstruction=false spatial_partition=false native=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void cost(SparseConservativeHydraulicDomain.Domain domain,SparseExactRoofStorageProfile.Profile profile) {
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();
        long[] prepareNs=new long[8],prepareBytes=new long[8],referenceNs=new long[8],referenceBytes=new long[8],profileNs=new long[8],profileBytes=new long[8];
        var heads=List.of(head(1570),head(1571),head(1572),head(1573),head(1574),head(1575),head(1576),head(1580));long rw=0,pw=0;
        for(int i=-4;i<8;i++) {
            long b=bean.getThreadAllocatedBytes(thread),t=System.nanoTime();domain.prepareStorageProfile(WORK).requireComplete();long ns=System.nanoTime()-t,bytes=bean.getThreadAllocatedBytes(thread)-b;
            if(i>=0){prepareNs[i]=ns;prepareBytes[i]=bytes;}
            for(int order=0;order<2;order++) {
                boolean reference=((i+4+order)&1)==0;long w=0;b=bean.getThreadAllocatedBytes(thread);t=System.nanoTime();
                for(var h:heads)if(reference){var r=domain.storageAt(h,WORK);check(!r.requireComplete().volumeM3().isZero(),"positive reference cost");w+=r.workConsumed();}
                else {var r=profile.storageAt(h,WORK);check(!r.requireComplete().volumeM3().isZero(),"positive profile cost");w+=r.workConsumed();}
                ns=System.nanoTime()-t;bytes=bean.getThreadAllocatedBytes(thread)-b;
                if(i>=0)if(reference){referenceNs[i]=ns;referenceBytes[i]=bytes;rw=w;}else{profileNs[i]=ns;profileBytes[i]=bytes;pw=w;}
            }
        }
        System.out.println("EXACT_ROOF_STORAGE_PROFILE_PAIRED_COST prepare_ns="+Arrays.toString(prepareNs)+" prepare_thread_bytes="+Arrays.toString(prepareBytes)+" reference_ns="+Arrays.toString(referenceNs)+" reference_thread_bytes="+Arrays.toString(referenceBytes)+" profile_ns="+Arrays.toString(profileNs)+" profile_thread_bytes="+Arrays.toString(profileBytes)+" reference_work="+rw+" profile_work="+pw+" heads=8 warmups=4 samples=8 alternating=true profile_preparation_reported_separately=true common_domain_precompiled=true upstream_history=false sediment_reconstruction=false finite_water_allocation=false native=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void owner(Object value,Set<Object> seen) throws Exception {
        if(value==null||!seen.add(value))return;if(value instanceof Collection<?> c){for(var v:c)owner(v,seen);return;}
        if(!value.getClass().getName().startsWith("com.geolab."))return;
        check(!Set.of("Program","Domain","FrozenField","Result","StockProgram","Arithmetic","Work").contains(value.getClass().getSimpleName()),"profile retains no source owner/domain/history/scratch");
        for(var f:value.getClass().getDeclaredFields())if(!Modifier.isStatic(f.getModifiers())){check(Modifier.isFinal(f.getModifiers()),"immutable analytic profile");f.setAccessible(true);owner(f.get(value),seen);}
    }
    private static void cancel(Supplier<?> action){var sites=new AtomicInteger();PlanningCancellation.run(()->{sites.incrementAndGet();return false;},action);for(int at:new int[]{1,Math.max(1,sites.get()/2),Math.max(1,sites.get()-1)}){var count=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->count.incrementAndGet()>=at,action));}}
    private static void rejects(Class<? extends Throwable> type,Runnable action){try{action.run();}catch(Throwable e){check(type.isInstance(e),"expected "+type+" got "+e);return;}throw new AssertionError("expected "+type);}
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
}
