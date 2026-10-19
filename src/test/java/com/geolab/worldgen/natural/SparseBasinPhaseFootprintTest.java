package com.geolab.worldgen.natural;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.math.BigInteger;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import static com.geolab.worldgen.natural.SparseExactBasinWaterTest.*;
import static com.geolab.worldgen.natural.SparseConservativeSedimentStratigraphy.*;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Independent graph flooding and exact rational XZ/Y polygon integration. */
public final class SparseBasinPhaseFootprintTest {
    private static int checks;
    public static SparseConservativeBasinPhaseFootprint.Limits limits(long work){return new SparseConservativeBasinPhaseFootprint.Limits(4000,10000,4000,work);}
    private static final SparseSpatialSedimentStratigraphy.IntegrationPolicy POLICY=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-7,1e-3,12,8,8192);
    public static void main(String[] args) throws Exception {
        var empty=grid(2,Map.of(),0);var ep=prepare(empty);String root=ep.roots().getFirst();
        var children=ep.regions().get(root).children();String left=children.getFirst(),right=children.getLast();
        F lc=oracle(empty,left,F.of(1)),rc=oracle(empty,right,F.of(1));
        var stocks=Map.of("p1_1",lc.div(F.of(8)),"p3_1",rc.div(F.of(2)));
        var separate=grid(2,stocks,0);var tree=separate.prepareTopology(new SparseExactHydraulicTopology.Limits(4000,WORK)).requireComplete();
        var allocation=SparseConservativeBasinWater.solve(prepare(separate),waterLimits(WORK)).requireComplete();
        var rectangle=new Rect(F.of(0),F.of(0),F.of(4),F.of(2));
        var footprint=footprint(separate,rectangle,POLICY,0);var binding=SparseConservativeBasinPhaseFootprint.bind(separate,tree,allocation,footprint,limits(WORK));
        var bound=binding.requireComplete();var slabs=List.of(new Slab(-1,4),new Slab(0,.25),new Slab(.25,.75),new Slab(.75,1.5),new Slab(1.5,4),new Slab(-1,-.5));
        var batch=bound.measureGeometry(slabs,16,WORK).requireComplete();verify(separate,allocation,rectangle,slabs,batch);
        check(batch.observedPools().size()==2&&batch.slices().getFirst().waterByPool().size()==2,"two independent pool observations, not a scalar global head");
        check(F.of(batch.slices().getFirst().open().lowerWaterM3()).compareTo(F.of(separate.retainedM3()))<=0
                &&F.of(batch.slices().getFirst().open().upperWaterM3()).compareTo(F.of(separate.retainedM3()))>=0,"whole support encloses original finite inventory");
        var whole=batch.slices().getFirst();F wl=F.of(0),wh=F.of(0),al=F.of(0),ah=F.of(0);
        for(var childRect:List.of(new Rect(F.of(0),F.of(0),F.of(2),F.of(2)),new Rect(F.of(2),F.of(0),F.of(4),F.of(2)))) {
            var child=SparseConservativeBasinPhaseFootprint.bind(separate,tree,allocation,footprint(separate,childRect,POLICY,0),limits(WORK)).requireComplete();
            var cb=child.measureGeometry(List.of(slabs.getFirst()),1,WORK).requireComplete();verify(separate,allocation,childRect,List.of(slabs.getFirst()),cb);
            var open=cb.slices().getFirst().open();wl=wl.add(F.of(open.lowerWaterM3()));wh=wh.add(F.of(open.upperWaterM3()));al=al.add(F.of(open.lowerAirM3()));ah=ah.add(F.of(open.upperAirM3()));
            check(cb.observedPools().size()==1,"half support observes only its own wet pool, no borrowed neighbor water");
        }
        check(wl.equals(F.of(whole.open().lowerWaterM3()))&&wh.equals(F.of(whole.open().upperWaterM3()))&&al.equals(F.of(whole.open().lowerAirM3()))&&ah.equals(F.of(whole.open().upperAirM3())),"disjoint horizontal supports add at the SAME per-pool head vector");
        for(var clip:List.of(new Rect(new F(BigInteger.ONE,BigInteger.valueOf(3)),new F(BigInteger.ONE,BigInteger.valueOf(7)),new F(BigInteger.valueOf(11),BigInteger.valueOf(3)),new F(BigInteger.valueOf(13),BigInteger.valueOf(7))),new Rect(F.of(1),F.of(0),F.of(3),F.of(2)))) {
            var cb=SparseConservativeBasinPhaseFootprint.bind(separate,tree,allocation,footprint(separate,clip,POLICY,0),limits(WORK)).requireComplete().measureGeometry(slabs,16,WORK).requireComplete();
            verify(separate,allocation,clip,slabs,cb);
        }
        var drySide=grid(2,Map.of("p1_1",lc.div(F.of(8))),0);run(drySide,rectangle,slabs);
        var joined=grid(2,Map.of("p1_1",lc.add(rc)),0);var joinedBatch=run(joined,rectangle,slabs);
        check(joinedBatch.observedPools().size()==1&&joinedBatch.observedPools().containsKey(root),"merged pool owns descendant faces once");
        var dryBatch=run(empty,rectangle,slabs);check(dryBatch.observedPools().isEmpty()&&dryBatch.slices().stream().allMatch(s->s.open().lowerWaterM3().isZero()&&s.open().upperWaterM3().isZero()),"complete zero-stock allocation proves dry, not missing-map fallback");
        var triple0=grid(3,Map.of(),0);var tp0=prepare(triple0);String tr=tp0.roots().getFirst();F tc=oracle(triple0,tr,F.of(1));
        run(grid(3,Map.of("p1_1",tc),0),new Rect(F.of(0),F.of(0),F.of(6),F.of(2)),slabs);
        var thin=grid(2,Map.of("p1_1",new F(BigInteger.ONE,BigInteger.ONE.shiftLeft(1074))),0);var thinBatch=run(thin,rectangle,slabs);
        check(thinBatch.observedPools().size()==1&&!thinBatch.observedPools().values().iterator().next().originalPoolWaterM3().isZero(),"positive subnormal stock not deleted when water observation is uncertain");
        int shift=30_000_000;var translated=grid(2,stocks,shift);var translatedRect=new Rect(F.of(shift),F.of(-shift),F.of((long)shift+4),F.of(2L-shift));
        var translatedBatch=run(translated,translatedRect,slabs);
        check(translatedBatch.slices().getFirst().open().lowerWaterM3().equals(whole.open().lowerWaterM3())&&translatedBatch.slices().getFirst().open().upperWaterM3().equals(whole.open().upperWaterM3()),"coordinate30000000 translation preserves exact water");
        check(SparseConservativeBasinPhaseFootprint.bind(separate,tree,allocation,footprint,limits(binding.workConsumed())).requireComplete().fingerprint().equals(bound.fingerprint()),"exact bind work");
        var shortBind=SparseConservativeBasinPhaseFootprint.bind(separate,tree,allocation,footprint,limits(binding.workConsumed()-1));
        check(shortBind.bound().isEmpty()&&shortBind.reason().equals("WORK_EXHAUSTED"),"last-step bind withholds capability");
        var measured=bound.measureGeometry(slabs,16,WORK);
        check(bound.measureGeometry(slabs,16,measured.workConsumed()).requireComplete().equals(batch),"exact query work");
        var shortQuery=bound.measureGeometry(slabs,16,measured.workConsumed()-1);check(shortQuery.batch().isEmpty()&&shortQuery.reason().equals("WORK_EXHAUSTED"),"multi-slab last-step refusal no successful prefix");
        var oversized=bound.measureGeometry(new AbstractList<Slab>(){public int size(){return 17;}public Slab get(int i){throw new AssertionError("read before admission");}},16,WORK);
        check(oversized.batch().isEmpty()&&oversized.workConsumed()==0&&oversized.reason().equals("STRUCTURE_LIMIT"),"slab admission precedes copy");
        for(var cap:List.of(new SparseConservativeBasinPhaseFootprint.Limits(1,10000,4000,WORK),new SparseConservativeBasinPhaseFootprint.Limits(4000,1,4000,WORK),new SparseConservativeBasinPhaseFootprint.Limits(4000,10000,1,WORK)))
            check(SparseConservativeBasinPhaseFootprint.bind(separate,tree,allocation,footprint,cap).reason().equals("STRUCTURE_LIMIT"),"basin/face/pool structural caps");
        check(SparseConservativeBasinPhaseFootprint.bind(separate,tree,allocation,footprint(separate,rectangle,POLICY,1),limits(WORK)).reason().equals("FOREIGN_CONTACT_FACE"),"foreign face never silently dry");
        check(SparseConservativeBasinPhaseFootprint.bind(separate,tree,allocation,footprint(separate,rectangle,POLICY,2),limits(WORK)).reason().equals("DUPLICATE_CONTACT_FACE"),"duplicate face never counted twice");
        var jtree=joined.prepareTopology(new SparseExactHydraulicTopology.Limits(4000,WORK)).requireComplete();var ja=SparseConservativeBasinWater.solve(prepare(joined),waterLimits(WORK)).requireComplete();
        check(SparseConservativeBasinPhaseFootprint.bind(separate,tree,ja,footprint,limits(WORK)).reason().equals("FOREIGN_FINITE_ALLOCATION"),"foreign inventory refused");
        check(SparseConservativeBasinPhaseFootprint.bind(separate,jtree,allocation,footprint,limits(WORK)).reason().equals("FOREIGN_HYDRAULIC_FOREST"),"foreign forest refused");
        check(SparseConservativeBasinPhaseFootprint.bind(separate,tree,allocation,footprint(joined,rectangle,POLICY,0),limits(WORK)).reason().equals("FOREIGN_STOCK_GEOMETRY"),"foreign stock geometry refused");
        var limited=footprint(separate,rectangle,new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-7,1e-3,12,8,128),0);
        var huge=new ExactRational(BigInteger.ONE.shiftLeft(128),BigInteger.ONE);var mapping=new HashMap<String,Optional<FacePool>>();
        for(String id:tree.basins().keySet())mapping.put(id,Optional.of(new FacePool("oversized",huge,huge)));
        check(limited.prepareBasinWater(tree.faceBasin(),mapping,WORK).reason().equals("RATIONAL_BITS_EXHAUSTED"),"head bit admission before dry/empty vertical dispatch");
        check(footprint.prepareBasinWater(tree.faceBasin(),Map.of(),WORK).reason().equals("UNRESOLVED_CONTACT_BASIN"),"missing basin decision is not dry");
        cancel(()->SparseConservativeBasinPhaseFootprint.bind(separate,tree,allocation,footprint,limits(WORK)));cancel(()->bound.measureGeometry(slabs,16,WORK));
        try(var executor=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            for(var f:executor.invokeAll(List.<java.util.concurrent.Callable<SparseConservativeBasinPhaseFootprint.Batch>>of(()->bound.measureGeometry(slabs,16,WORK).requireComplete(),()->bound.measureGeometry(slabs,16,WORK).requireComplete())))check(f.get().equals(batch),"concurrent scratch invocation-local");
        }
        for(var domain:List.of(separate,joined,drySide,empty,thin))partitionControls(domain,rectangle);
        partitionControls(translated,translatedRect);
        System.out.println("SPARSE_BASIN_PHASE_FOOTPRINT_OK checks="+checks+" independent_flood_rational_polygon=true per_pool_slab_rectangles=true distinct_heads=true dry_allocated_not_missing=true merged_face_ownership=true translated=true thin_stock=true foreign_duplicate_refused=true budget_cancel_atomic=true accepted_history=false native=false publication=false");
    }
    private static void partitionControls(SparseConservativeHydraulicDomain.Domain domain,Rect rect) throws Exception {
        var forest=domain.prepareTopology(new SparseExactHydraulicTopology.Limits(4000,WORK)).requireComplete();
        var allocation=SparseConservativeBasinWater.solve(prepare(domain),waterLimits(WORK)).requireComplete();
        var owner=SparseConservativeBasinPhaseFootprint.bind(domain,forest,allocation,footprint(domain,rect,POLICY,0),limits(WORK)).requireComplete();
        var cap=new SparseConservativeSourcePartition.Limits(5,16,WORK);
        var measured=SparseConservativeSourcePartition.compile(owner,-1,5,cap,POLICY);var partition=measured.requireComplete();
        check(partition.sources().isEmpty()&&partition.sedimentSolidM3().parent().lower().isZero(),"synthetic no sediment does not borrow water as sediment credit");
        check(partition.pools().size()==allocation.pools().size(),"independent pools and merged/dry ownership retained");
        for(var pool:partition.pools()) {
            F low=F.of(0),high=F.of(0);String id=pool.pool().basinId();
            var stock=allocation.pools().get(id);
            for(int i=0;i<5;i++) {
                F lo=water(domain,id,F.of(stock.lowerHeadY()),F.of(i-1),F.of(i),rect);
                F hi=water(domain,id,F.of(stock.upperHeadY()),F.of(i-1),F.of(i),rect);
                var slice=partition.cells().get(i).waterByPool().get(id);
                check(slice!=null&&lo.equals(F.of(slice.lowerWaterM3()))&&hi.equals(F.of(slice.upperWaterM3())),"new partition: independent flood/polygon oracle per pool per cell");
                low=low.add(lo);high=high.add(hi);
            }
            check(low.equals(F.of(pool.windowWaterM3().lower()))&&high.equals(F.of(pool.windowWaterM3().upper()))
                    &&pool.windowWaterM3().equals(pool.allocatedWaterM3()),"new partition exact pool endpoint telescope");
            F original=F.of(stock.waterM3());
            check(F.of(pool.outsideWindowM3().lower()).equals(original.sub(high))&&F.of(pool.outsideWindowM3().upper()).equals(original.sub(low)),"whole finite stock remains ORIGINAL value,not lower/high water endpoint");
            if(!low.equals(high))check(F.of(pool.outsideWindowM3().lower()).n().signum()<0
                    &&F.of(pool.outsideWindowM3().upper()).n().signum()>0,"full-support uncertainty straddles zero,not clamped or spendable");
        }
        var exact=new SparseConservativeSourcePartition.Limits(5,16,measured.workConsumed());
        check(SparseConservativeSourcePartition.compile(owner,-1,5,exact,POLICY).requireComplete().fingerprint().equals(partition.fingerprint()),"natural partition exact work");
        check(SparseConservativeSourcePartition.compile(owner,-1,5,new SparseConservativeSourcePartition.Limits(5,16,measured.workConsumed()-1),POLICY).partition().isEmpty(),"natural partition final owner work admitted");
        if(allocation.pools().values().stream().anyMatch(p->p.waterM3().denominator().bitLength()>128)) {
            var small=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-7,1e-3,12,8,128);
            check(SparseConservativeSourcePartition.compile(owner,-1,5,cap,small).reason().equals("RATIONAL_BITS_EXHAUSTED"),"positive subnormal pool stock preserved or explicitly refused at restricted bits");
        }
        check(!partition.globalStockSpent()&&!partition.spatialWaterForcingSourcePartitionResolved()&&!partition.nativeQuantizationPerformed(),"geometric pool partition not global/native/source authority");
    }
    private static SparseConservativeBasinPhaseFootprint.Batch run(SparseConservativeHydraulicDomain.Domain d,Rect rect,List<Slab> slabs) throws Exception {
        var t=d.prepareTopology(new SparseExactHydraulicTopology.Limits(4000,WORK)).requireComplete();var a=SparseConservativeBasinWater.solve(prepare(d),waterLimits(WORK)).requireComplete();
        var batch=SparseConservativeBasinPhaseFootprint.bind(d,t,a,footprint(d,rect,POLICY,0),limits(WORK)).requireComplete().measureGeometry(slabs,16,WORK).requireComplete();verify(d,a,rect,slabs,batch);return batch;
    }
    private static void verify(SparseConservativeHydraulicDomain.Domain domain,SparseConservativeBasinWater.Allocation allocation,Rect rect,List<Slab> slabs,SparseConservativeBasinPhaseFootprint.Batch batch) {
        check(batch.originalDomainWaterM3().equals(allocation.retainedM3())&&!batch.spatialWaterSourcePartitionResolved()&&!batch.naturalPhysicalClosureProved()&&!batch.globalStockSpent()&&!batch.publicationAuthorized(),"observations retain original stock but grant no source/debit/publication authority");
        for(int i=0;i<slabs.size();i++) {
            var slab=slabs.get(i);var slice=batch.slices().get(i);F low=F.of(0),high=F.of(0),bottom=of(slab.minY()),top=of(slab.maxY());
            for(var pool:allocation.pools().values()) {
                F lo=water(domain,pool.basinId(),F.of(pool.lowerHeadY()),bottom,top,rect),hi=water(domain,pool.basinId(),F.of(pool.upperHeadY()),bottom,top,rect);
                low=low.add(lo);high=high.add(hi);var observed=slice.waterByPool().get(pool.basinId());
                if(observed==null)check(lo.n().signum()==0&&hi.n().signum()==0,"unobserved pool truly outside requested support");
                else {
                    check(F.of(observed.lowerWaterM3()).equals(lo)&&F.of(observed.upperWaterM3()).equals(hi),"independent flooded original-face clipped volume by pool");
                    check(observed.headCorrelationFingerprint().equals(batch.observedPools().get(pool.basinId()).headCorrelationFingerprint())&&!observed.independentlySpendableEndpoints(),"same pool head correlation across all slabs/footprints");
                }
            }
            var o=slice.open();check(F.of(o.lowerWaterM3()).equals(low)&&F.of(o.upperWaterM3()).equals(high),"sum per-pool endpoint observations, not uniform head");
            F open=F.of(o.openM3());check(F.of(o.lowerAirM3()).equals(open.sub(high))&&F.of(o.upperAirM3()).equals(open.sub(low)),"water and air complementary at the SAME vector");
            F substrate=F.of(slice.geometry().substrateBulkM3()),sediment=F.of(slice.geometry().sedimentBulkM3());
            check(sediment.n().signum()==0&&substrate.add(open).equals(F.of(slice.geometry().totalM3()))&&open.n().signum()>=0&&high.compareTo(open)<=0,"synthetic no-sediment exact total partition");
        }
    }
    private record P(F x,F z,F h) { }
    private record Rect(F x0,F z0,F x1,F z1) { }
    private static F water(SparseConservativeHydraulicDomain.Domain d,String basin,F head,F bottom,F top,Rect r) {
        return storage(d,basin,head,head.compareTo(top)<0?head:top,r).sub(storage(d,basin,head,head.compareTo(bottom)<0?head:bottom,r));
    }
    private static F storage(SparseConservativeHydraulicDomain.Domain d,String basin,F floodHead,F integralHead,Rect r) {
        String seed=basin.substring(basin.indexOf('/')+1);var adjacent=new HashMap<String,Set<String>>();for(String id:d.nodes().keySet())adjacent.put(id,new HashSet<>());
        for(var f:d.faces())for(int i=0;i<3;i++){String a=f.nodes().get(i),b=f.nodes().get((i+1)%3);adjacent.get(a).add(b);adjacent.get(b).add(a);}
        var seen=new HashSet<String>();var q=new ArrayDeque<String>();seen.add(seed);q.add(seed);F birth=F.of(d.nodes().get(seed).roofY());
        while(!q.isEmpty())for(String id:adjacent.get(q.remove())){F h=F.of(d.nodes().get(id).roofY());if((h.compareTo(floodHead)<0||floodHead.equals(birth)&&h.equals(birth))&&seen.add(id))q.add(id);}
        F volume=F.of(0);
        for(var f:d.faces()) {
            boolean wet=false;var polygon=new ArrayList<P>();for(String id:f.nodes()){var n=d.nodes().get(id);F h=F.of(n.roofY());wet|=seen.contains(id)&&h.compareTo(floodHead)<0;polygon.add(new P(F.of(n.x()),F.of(n.z()),h));}
            if(!wet)continue;
            polygon=clip(polygon,p->p.x.sub(r.x0));polygon=clip(polygon,p->r.x1.sub(p.x));polygon=clip(polygon,p->p.z.sub(r.z0));polygon=clip(polygon,p->r.z1.sub(p.z));polygon=clip(polygon,p->integralHead.sub(p.h));
            for(int i=1;i+1<polygon.size();i++) {
                P a=polygon.getFirst(),b=polygon.get(i),c=polygon.get(i+1);F area=b.x.sub(a.x).mul(c.z.sub(a.z)).sub(b.z.sub(a.z).mul(c.x.sub(a.x))).abs().div(F.of(2));
                volume=volume.add(area.mul(integralHead.mul(F.of(3)).sub(a.h).sub(b.h).sub(c.h)).div(F.of(3)));
            }
        }
        return volume;
    }
    private static ArrayList<P> clip(List<P> input,java.util.function.Function<P,F> distance) {
        var result=new ArrayList<P>();for(int i=0;i<input.size();i++){P a=input.get(i),b=input.get((i+1)%input.size());F da=distance.apply(a),db=distance.apply(b);boolean ai=da.n().signum()>=0,bi=db.n().signum()>=0;if(ai)result.add(a);if(ai!=bi){F t=da.div(da.sub(db));result.add(new P(a.x.add(b.x.sub(a.x).mul(t)),a.z.add(b.z.sub(a.z).mul(t)),a.h.add(b.h.sub(a.h).mul(t))));}}return result;
    }
    private static Footprint footprint(SparseConservativeHydraulicDomain.Domain d,Rect r,SparseSpatialSedimentStratigraphy.IntegrationPolicy policy,int corrupt) throws Exception {
        var a=new Arithmetic(8192,n->{},true,false,true);var type=Class.forName("com.geolab.worldgen.natural.SparseConservativeSedimentStratigraphy$Contacts");var constructor=type.getDeclaredConstructors()[0];constructor.setAccessible(true);var contacts=new ArrayList<Object>();
        for(var f:d.faces()) {
            var v=new ArrayList<Vertex>();var h=new ArrayList<Q>();for(String id:f.nodes()){var n=d.nodes().get(id);v.add(new Vertex(q(n.x()),q(n.z()),ZERO,ZERO,ZERO,ZERO));h.add(q(n.roofY()));}
            var horizontal=prepareHorizontal(v,new Window(q(r.x0.exact()),q(r.z0.exact()),q(r.x1.exact()),q(r.z1.exact()),ZERO,ONE),a);
            if(horizontalIntegral(horizontal,List.of(ONE,ONE,ONE),a).signum()==0)continue;
            var contact=prepareContact(horizontal,h,a);String id=corrupt==1?"foreign/"+f.id():corrupt==2?d.faces().getFirst().id():f.id();contacts.add(constructor.newInstance(id,contact,contact));
        }
        var fp=Footprint.class.getDeclaredConstructors()[0];fp.setAccessible(true);F area=r.x1.sub(r.x0).mul(r.z1.sub(r.z0));
        return (Footprint)fp.newInstance(FOOTPRINT,d.geometryFingerprint(),toDouble(r.x0),toDouble(r.z0),toDouble(r.x1),toDouble(r.z1),policy,q(area.exact()),0,List.of(),contacts,Map.of());
    }
    private static SparseConservativeHydraulicDomain.Domain grid(int minima,Map<String,F> water,int shift) throws Exception {
        var m=SparseExactBasinWaterTest.class.getDeclaredMethod("grid",int.class,Map.class,int.class,boolean.class);m.setAccessible(true);return (SparseConservativeHydraulicDomain.Domain)m.invoke(null,minima,water,shift,false);
    }
    private static Q q(ExactRational r){return new Q(r.numerator(),r.denominator());}
    private static double toDouble(F f){return f.n().doubleValue()/f.d().doubleValue();}
    private static F of(double value){long bits=Double.doubleToRawLongBits(value);int e=(int)((bits>>>52)&2047);long s=bits&0xfffffffffffffL;if(e!=0)s|=1L<<52;int p=e==0?-1074:e-1075;var n=BigInteger.valueOf(bits<0?-s:s);return p>=0?new F(n.shiftLeft(p),BigInteger.ONE):new F(n,BigInteger.ONE.shiftLeft(-p));}
    private static void cancel(Supplier<?> action){var sites=new AtomicInteger();PlanningCancellation.run(()->{sites.incrementAndGet();return false;},action);for(int at:new int[]{1,Math.max(1,sites.get()/2),Math.max(1,sites.get()-1)}){var count=new AtomicInteger();try{PlanningCancellation.run(()->count.incrementAndGet()>=at,action);}catch(PlanningCancellation.Cancelled expected){checks++;continue;}throw new AssertionError("missing cancellation");}}
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
}
