package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import static com.geolab.worldgen.natural.SparseConservativeSedimentStratigraphy.*;
import static com.geolab.worldgen.natural.SparseExactBasinWaterTest.*;
import static com.geolab.worldgen.natural.SparseBasinPhaseFootprintTest.limits;

/** Actual finite history/source joins, not native or natural closure evidence. */
public final class CausalBasinPhaseFootprintTest {
    private static int checks;
    private static final SparseSpatialSedimentStratigraphy.QueryLimits QUERY=new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,WORK);
    private static final SparseSpatialSedimentStratigraphy.IntegrationPolicy POLICY=CausalSpatialJointColumnQueryTest.POLICY;
    public static void main(String[] args) throws Exception {
        var fixture=CausalSedimentStockProjectionTest.actual(CausalSedimentStockTraceTest.declaration());
        var p=fixture.program().conservativeSedimentReconstruction(CausalSedimentStockProjectionTest.limits(WORK)).requireComplete();
        var d=p.prepareHydraulicDomain(fixture.execution(),new SparseConservativeHydraulicDomain.Limits(4000,10000,8192,WORK)).requireComplete();
        var tree=d.prepareTopology(new SparseExactHydraulicTopology.Limits(4000,WORK)).requireComplete();
        var components=SparseExactBasinStorage.compile(d,tree,storageLimits(WORK)).requireComplete();
        var allocation=SparseConservativeBasinWater.solve(components,waterLimits(WORK)).requireComplete();
        var coarse=SparseConservativeBasinWater.solve(components,new SparseConservativeBasinWater.Limits(4000,4000,0,WORK)).requireComplete();
        var profile=d.prepareStorageProfile(WORK).requireComplete();
        var previous=SparseConservativeSingleBasinWater.solve(d,tree,profile,new SparseConservativeSingleBasinWater.Limits(16,WORK)).requireComplete();
        var full=p.prepareFootprint(-64,-64,32,32,QUERY,POLICY).requireComplete();
        var bound=SparseConservativeBasinPhaseFootprint.bind(d,tree,allocation,full,limits(WORK)).requireComplete();
        var fullSlab=List.of(new Slab(-10000,10000));var whole=bound.measureGeometry(fullSlab,1,WORK).requireComplete();partition(whole);
        var old=SparseConservativePhaseFootprint.bind(d,previous,full,WORK).requireComplete().measureGeometry(fullSlab,1,WORK).requireComplete();
        check(whole.slices().getFirst().geometry().equals(old.slices().getFirst().geometry()),"original same-contact geometry unchanged");
        compare(whole.slices().getFirst().open(),old.slices().getFirst().open());
        var pool=allocation.pools().values().iterator().next();var water=whole.slices().getFirst().waterByPool().get(pool.basinId());
        check(water.lowerWaterM3().equals(d.storageAt(pool.lowerHeadY(),WORK).requireComplete().volumeM3())&&water.upperWaterM3().equals(d.storageAt(pool.upperHeadY(),WORK).requireComplete().volumeM3()),"independent original domain clipping equals full face-bound endpoint water");
        check(F.of(water.lowerWaterM3()).compareTo(F.of(pool.waterM3()))<0&&F.of(water.upperWaterM3()).compareTo(F.of(pool.waterM3()))>0,"original water stock inside observations, never replaced by endpoints");
        var coarseBound=SparseConservativeBasinPhaseFootprint.bind(d,tree,coarse,full,limits(WORK)).requireComplete();
        check(bound.fingerprint().equals(coarseBound.fingerprint())&&!bound.observerFingerprint().equals(coarseBound.observerFingerprint()),"refinement changes observer not physical allocation identity");
        var coarseOpen=coarseBound.measureGeometry(fullSlab,1,WORK).requireComplete().slices().getFirst().open();
        check(F.of(water.lowerWaterM3()).compareTo(F.of(coarseOpen.lowerWaterM3()))>=0&&F.of(water.upperWaterM3()).compareTo(F.of(coarseOpen.upperWaterM3()))<=0,"per-pool refinement encloses the same physical finite equilibrium");
        var failed=bound.measureSedimentSources(List.of(new Slab(-10000,1570)),1,WORK);
        check(failed.batch().isEmpty()&&failed.reason().equals("RATIONAL_BITS_EXHAUSTED"),"original source refusal withholds otherwise successful basin geometry");
        var sharedFull=bound.measureSedimentSourcesSharedMoments(List.of(new Slab(-10000,1570)),1,WORK).requireComplete();partition(sharedFull);
        check(sharedFull.slices().getFirst().sedimentSources().orElseThrow().equals(full.measureSlabsSharedMoments(List.of(new Slab(-10000,1570)),1,WORK).requireComplete().getFirst().sediment()),"same full-support partial shared source receipt, no whole-column substitution");
        var footprint=p.prepareFootprint(-46,-48,-45,-47,QUERY,POLICY).requireComplete();
        var binding=SparseConservativeBasinPhaseFootprint.bind(d,tree,allocation,footprint,limits(WORK));var small=binding.requireComplete();
        var oldSmall=SparseConservativePhaseFootprint.bind(d,previous,footprint,WORK).requireComplete();
        var slabs=new ArrayList<Slab>();for(int y=1570;y<1580;y++)slabs.add(new Slab(y,y+1));slabs.add(new Slab(1570,1580));slabs.add(slabs.getFirst());
        var input=List.copyOf(slabs);var original=footprint.measureSlabs(input,16,WORK).requireComplete();var geometry=small.measureGeometry(input,16,WORK).requireComplete();partition(geometry);
        var sourceResult=small.measureSedimentSources(input,16,WORK);var source=sourceResult.requireComplete();partition(source);
        var oldGeometry=oldSmall.measureGeometry(input,16,WORK).requireComplete();
        int positiveWater=0,uncertain=0,positiveSources=0;
        for(int i=0;i<input.size();i++) {
            var s=source.slices().get(i);compare(s.open(),oldGeometry.slices().get(i).open());
            check(s.geometry().equals(geometry.slices().get(i).geometry())&&s.open().equals(geometry.slices().get(i).open())&&s.waterByPool().equals(geometry.slices().get(i).waterByPool()),"adding source stage cannot change pool/air/geometry observations");
            check(s.sedimentSources().orElseThrow().equals(original.get(i).sediment()),"source integration retains exact original partial source receipt");
            if(!s.open().lowerWaterM3().isZero())positiveWater++;if(!s.open().exactVolumesProved())uncertain++;if(!s.geometry().sedimentBulkM3().isZero())positiveSources++;
        }
        check(positiveWater>0&&uncertain>0&&positiveSources>0,"actual partial waterline and sediment sources exercised");
        check(source.slices().getFirst().equals(source.slices().getLast()),"repeated observations preserve request order, not duplicate debit rights");
        for(int mode:new int[]{0,1,2,3}) {
            var query=query(small,input,mode,WORK);var result=query.requireComplete();partition(result);
            check(query(small,input,mode,query.workConsumed()).requireComplete().equals(result),"exact end-to-end stage allowance mode"+mode);
            var shortQuery=query(small,input,mode,query.workConsumed()-1);check(shortQuery.batch().isEmpty()&&shortQuery.reason().equals("WORK_EXHAUSTED"),"late multi-slab/source refusal atomic mode"+mode);
        }
        F[] sum={F.of(0),F.of(0),F.of(0),F.of(0)};
        for(double x:new double[]{-46,-45.5})for(double z:new double[]{-48,-47.5}) {
            var child=p.prepareFootprint(x,z,x+.5,z+.5,QUERY,POLICY).requireComplete();
            var result=SparseConservativeBasinPhaseFootprint.bind(d,tree,allocation,child,limits(WORK)).requireComplete().measureGeometry(List.of(new Slab(1570,1580)),1,WORK).requireComplete();partition(result);add(sum,result.slices().getFirst().open());
            check(result.observedPools().get(pool.basinId()).headCorrelationFingerprint().equals(source.observedPools().get(pool.basinId()).headCorrelationFingerprint()),"same pool correlation across disjoint horizontal footprints");
        }
        F[] parent={F.of(0),F.of(0),F.of(0),F.of(0)};add(parent,source.slices().get(10).open());check(Arrays.equals(sum,parent),"horizontal partition exact at same head vector");
        F[] vertical={F.of(0),F.of(0),F.of(0),F.of(0)};for(int i=0;i<10;i++)add(vertical,source.slices().get(i).open());check(Arrays.equals(vertical,parent),"vertical partition exact at same head vector");
        check(SparseConservativeBasinPhaseFootprint.bind(d,tree,allocation,footprint,limits(binding.workConsumed())).requireComplete().fingerprint().equals(small.fingerprint()),"actual exact bind work");
        check(SparseConservativeBasinPhaseFootprint.bind(d,tree,allocation,footprint,limits(binding.workConsumed()-1)).bound().isEmpty(),"actual late bind atomic");
        cancel(()->SparseConservativeBasinPhaseFootprint.bind(d,tree,allocation,footprint,limits(WORK)));cancel(()->small.measureGeometry(input,16,WORK));cancel(()->small.measureSedimentSourcesSharedMoments(input,16,WORK));
        owner(small,Collections.newSetFromMap(new IdentityHashMap<>()));owner(source,Collections.newSetFromMap(new IdentityHashMap<>()));
        try(var executor=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            for(var f:executor.invokeAll(List.<java.util.concurrent.Callable<SparseConservativeBasinPhaseFootprint.Batch>>of(()->small.measureGeometry(input,16,WORK).requireComplete(),()->small.measureGeometry(input,16,WORK).requireComplete())))check(f.get().equals(geometry),"concurrent immutable retry");
        }
        cost(d,tree,allocation,footprint,small,oldSmall);
        System.out.println("CAUSAL_BASIN_PHASE_FOOTPRINT_OK checks="+checks+" actual_finite_history=true actual_basins="+tree.basins().size()+" original_single_pool_parity=true full_source_partial_join=true exact_geometry=true per_pool_correlation=true partitions=true atomic_source_refusal=true spatial_water_sources=false natural_closure=false native=false publication=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static SparseConservativeBasinPhaseFootprint.Outcome query(SparseConservativeBasinPhaseFootprint.Bound b,List<Slab> slabs,int mode,long work) {
        return switch(mode){case 0->b.measureGeometry(slabs,16,work);case 1->b.measureSedimentSources(slabs,16,work);case 2->b.measureSedimentSourcesBoundedMoments(slabs,16,work);default->b.measureSedimentSourcesSharedMoments(slabs,16,work);};
    }
    private static void partition(SparseConservativeBasinPhaseFootprint.Batch batch) {
        check(!batch.spatialWaterSourcePartitionResolved()&&!batch.naturalPhysicalClosureProved()&&!batch.globalStockSpent()&&!batch.publicationAuthorized(),"geometry observations not source/global/native rights");
        for(var s:batch.slices()) {
            var o=s.open();F low=F.of(0),high=F.of(0);
            for(var entry:s.waterByPool().entrySet()) {
                var w=entry.getValue();low=low.add(F.of(w.lowerWaterM3()));high=high.add(F.of(w.upperWaterM3()));
                check(w.headCorrelationFingerprint().equals(batch.observedPools().get(entry.getKey()).headCorrelationFingerprint())&&!w.independentlySpendableEndpoints(),"one implicit pool head reused across all observations");
            }
            F open=F.of(o.openM3());check(low.equals(F.of(o.lowerWaterM3()))&&high.equals(F.of(o.upperWaterM3()))&&low.n().signum()>=0&&high.compareTo(open)<=0,"pool projections add to total nonnegative water");
            check(F.of(o.lowerAirM3()).equals(open.sub(high))&&F.of(o.upperAirM3()).equals(open.sub(low)),"same-vector water-air anticorrelation");
            check(F.of(s.geometry().substrateBulkM3()).add(F.of(s.geometry().sedimentBulkM3())).add(open).equals(F.of(s.geometry().totalM3())),"original exact four-phase total");
            check(!s.intactRockSourcesResolved()&&!s.globalStockSpent()&&!s.publicationAuthorized(),"substrate geometry not intact source or spend");
        }
    }
    private static void compare(SparseConservativePhaseFootprint.CoupledOpen a,SparseConservativePhaseFootprint.CoupledOpen b) {
        check(a.openM3().equals(b.openM3())&&a.lowerWaterM3().equals(b.lowerWaterM3())&&a.upperWaterM3().equals(b.upperWaterM3())&&a.lowerAirM3().equals(b.lowerAirM3())&&a.upperAirM3().equals(b.upperAirM3()),"same single-pool numerical phase endpoints, distinct explicit observer identity");
    }
    private static void add(F[] s,SparseConservativePhaseFootprint.CoupledOpen o){var v=List.of(o.lowerWaterM3(),o.upperWaterM3(),o.lowerAirM3(),o.upperAirM3());for(int i=0;i<4;i++)s[i]=s[i].add(F.of(v.get(i)));}
    private static void cost(SparseConservativeHydraulicDomain.Domain d,SparseExactHydraulicTopology.Forest t,SparseConservativeBasinWater.Allocation allocation,Footprint fp,SparseConservativeBasinPhaseFootprint.Bound b,SparseConservativePhaseFootprint.Bound old) {
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();var ns=new long[4][8];var bytes=new long[4][8];
        var slabs=new ArrayList<Slab>();for(int y=1570;y<1580;y++)slabs.add(new Slab(y,y+1));
        for(int round=-4;round<8;round++)for(int k=0;k<4;k++) {
            int mode=(round&1)==0?k:3-k;long startBytes=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();
            if(mode==0)SparseConservativeBasinPhaseFootprint.bind(d,t,allocation,fp,limits(WORK)).requireComplete();
            else if(mode==1)old.measureGeometry(slabs,10,WORK).requireComplete();else if(mode==2)b.measureGeometry(slabs,10,WORK).requireComplete();else b.measureSedimentSourcesSharedMoments(slabs,10,WORK).requireComplete();
            long elapsed=System.nanoTime()-start,allocated=bean.getThreadAllocatedBytes(thread)-startBytes;if(round>=0){ns[mode][round]=elapsed;bytes[mode][round]=allocated;}
        }
        for(int mode=0;mode<4;mode++)System.out.println("BASIN_PHASE_COST mode="+mode+" ns="+Arrays.toString(ns[mode])+" thread_bytes="+Arrays.toString(bytes[mode])+" mode0=bind mode1=old_geometry mode2=basin_geometry mode3=basin_shared_source same_jvm_alternating=true warmups=4 samples=8 slabs=10 footprint_allocation_precompiled=true upstream_history=false finite_solve=false native=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void owner(Object v,Set<Object> seen) throws Exception {
        if(v==null||!seen.add(v))return;if(v instanceof Optional<?> o){owner(o.orElse(null),seen);return;}if(v instanceof Collection<?> c){for(var x:c)owner(x,seen);return;}if(v instanceof Map<?,?> m){for(var e:m.entrySet()){owner(e.getKey(),seen);owner(e.getValue(),seen);}return;}
        if(!v.getClass().getName().startsWith("com.geolab."))return;
        check(!Set.of("Program","Domain","Forest","Allocation","FrozenField","Result","Arithmetic","Work","ColumnExpansion","LayerSum","SourceSum").contains(v.getClass().getSimpleName()),"no retained domain/forest/solver/history/scratch");
        for(var f:v.getClass().getDeclaredFields())if(!Modifier.isStatic(f.getModifiers())){check(Modifier.isFinal(f.getModifiers()),"immutable completed owner");f.setAccessible(true);owner(f.get(v),seen);}
    }
    private static void cancel(Supplier<?> action){var sites=new AtomicInteger();PlanningCancellation.run(()->{sites.incrementAndGet();return false;},action);for(int at:new int[]{1,Math.max(1,sites.get()/2),Math.max(1,sites.get()-1)}){var count=new AtomicInteger();try{PlanningCancellation.run(()->count.incrementAndGet()>=at,action);}catch(PlanningCancellation.Cancelled expected){checks++;continue;}throw new AssertionError("missing cancellation");}}
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
}
