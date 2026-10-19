package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.Modifier;
import java.math.BigInteger;
import java.util.*;
import java.util.function.Supplier;
import java.util.concurrent.atomic.AtomicInteger;

/** Actual finite-history binding plus independent stock/affine volume oracles. */
public final class CausalConservativeHydraulicDomainTest {
    private static int checks;
    private static final long WORK=8_000_000;
    private static SparseConservativeHydraulicDomain.Limits limits(long work){return new SparseConservativeHydraulicDomain.Limits(4000,10000,8192,work);}
    public static void main(String[] args) throws Exception {
        var fixture=CausalSedimentStockProjectionTest.actual(CausalSedimentStockTraceTest.declaration());
        var p=fixture.program().conservativeSedimentReconstruction(CausalSedimentStockProjectionTest.limits(WORK)).requireComplete();
        var built=p.prepareHydraulicDomain(fixture.execution(),limits(WORK));var d=built.requireComplete();
        F retained=F.of(0),area=F.of(0),roofIntegral=F.of(0);int changed=0;
        for(var node:fixture.execution().nodes()) {
            var n=d.nodes().get(node.id());var c=p.columns().get(node.id());
            check(n.roofY().equals(c.surfaceY()),"same exact stock-derived roof, not old executed contact");
            check(F.of(n.x()).equals(F.of(node.xMetres()))&&F.of(n.z()).equals(F.of(node.zMetres())),"original node positions bound");
            check(F.of(n.retainedM3()).equals(F.of(node.retainedRunoffCubicMetres())),"each original finite water stock preserved without area scaling");
            retained=retained.add(F.of(node.retainedRunoffCubicMetres()));
            area=area.add(F.of(c.basisAreaM2()));roofIntegral=roofIntegral.add(F.of(c.basisAreaM2()).mul(F.of(c.surfaceY())));
            if(!c.executedSurfaceDifferenceM().isZero())changed++;
        }
        check(retained.equals(F.of(d.retainedM3()))&&retained.n.signum()>0,"positive actual inventory exact sum");
        check(F.of(d.inheritedReductionResidualM3()).equals(retained.sub(F.of(fixture.execution().waterBalance().retainedRunoffCubicMetres()))),"inherited scalar reduction residual retained, not normalized or credited");
        check(area.equals(F.of(d.areaM2()))&&changed>0,"independent original basis area and changed roofs exercised");
        for(int i=1;i<d.exactHeightOrder().size();i++) {
            var left=d.nodes().get(d.exactHeightOrder().get(i-1));var right=d.nodes().get(d.exactHeightOrder().get(i));
            int c=F.of(left.roofY()).compareTo(F.of(right.roofY()));check(c<0||c==0&&left.id().compareTo(right.id())<0,"exact height ordering with deterministic identity tie-break");
        }
        var edgeCount=new TreeMap<String,Integer>();
        for(var face:d.faces())for(int i=0;i<3;i++){var ids=new ArrayList<>(List.of(face.nodes().get(i),face.nodes().get((i+1)%3)));Collections.sort(ids);edgeCount.merge(ids.toString(),1,Integer::sum);}
        for(var gap:d.boundaryGaps()) {
            check(edgeCount.remove(List.of(gap.a(),gap.b()).toString())==1,"gap is genuine exposed original mesh edge");
            check(F.of(gap.firstContactY()).equals(F.of(d.nodes().get(gap.a()).roofY()).min(F.of(d.nodes().get(gap.b()).roofY()))),"boundary activation uses exact roof minimum");
        }
        check(!d.boundaryGaps().isEmpty()&&edgeCount.values().stream().allMatch(n->n==2),"every exterior edge remains unknown, no synthetic wall/outlet");
        check(!d.waterAllocated()&&!d.naturalPhysicalClosureProved()&&!d.globalStockSpent()&&!d.publicationAuthorized(),"storage input is not lake/debit/natural/publication authority");
        var dry=d.storageAt(F.of(-10000).exact(),WORK).requireComplete();check(dry.volumeM3().isZero(),"actual support below all roofs dry");
        var wet=d.storageAt(F.of(10000).exact(),WORK);check(F.of(wet.requireComplete().volumeM3()).equals(area.mul(F.of(10000)).sub(roofIntegral)),"independent whole-support original hat affine integral");
        var fp=p.prepareFootprint(-64,-64,32,32,new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,WORK),CausalSpatialJointColumnQueryTest.POLICY).requireComplete();
        var sourceLimited=fp.measureSlabs(List.of(new SparseConservativeSedimentStratigraphy.Slab(-10000,1570)),1,WORK);
        check(sourceLimited.slices().isEmpty()&&sourceLimited.reason().equals("RATIONAL_BITS_EXHAUSTED"),"full-support partial source query still refuses unchanged 8192-bit cap; geometric-only observer cannot repair source receipt");
        for(int head:new int[]{1570,1575,1580}) {
            var slab=new SparseConservativeSedimentStratigraphy.Slab(-10000,head);
            var contact=fp.measureContactSlabs(List.of(slab),1,WORK);var joint=contact.requireComplete().getFirst();
            check(d.storageAt(F.of(head).exact(),WORK).requireComplete().volumeM3().equals(joint.unclassifiedOpenM3()),"same exact contact partial geometry as independent joint slab, not old water");
            check(!joint.sourceInventoryIntegrated()&&!joint.waterAirClassificationProved()&&!joint.publicationAuthorized(),"geometric contact result is not a stock or water receipt");
            check(fp.measureContactSlabs(List.of(slab),1,contact.workConsumed()).requireComplete().equals(contact.requireComplete()),"exact contact work bound");
            var tooShort=fp.measureContactSlabs(List.of(slab),1,contact.workConsumed()-1);check(tooShort.slices().isEmpty()&&tooShort.reason().equals("WORK_EXHAUSTED"),"late contact refusal no prefix");
        }
        var full=fp.measureContactSlabs(List.of(new SparseConservativeSedimentStratigraphy.Slab(-10000,10000)),1,WORK).requireComplete().getFirst();
        check(full.sedimentBulkM3().equals(p.bulkStockM3()),"whole-support contact volume still equals original stock/porosity bulk");
        check(fp.measureContactSlabs(List.of(new SparseConservativeSedimentStratigraphy.Slab(1,2),new SparseConservativeSedimentStratigraphy.Slab(2,3)),1,WORK).reason().equals("STRUCTURE_LIMIT"),"contact slab cap before copy");
        cancel(()->fp.measureContactSlabs(List.of(new SparseConservativeSedimentStratigraphy.Slab(-10000,1570)),1,WORK));
        check(d.storageAt(F.of(10000).exact(),wet.workConsumed()).requireComplete().equals(wet.requireComplete()),"exact storage work bound");
        var late=d.storageAt(F.of(10000).exact(),wet.workConsumed()-1);check(late.storage().isEmpty()&&late.reason().equals("WORK_EXHAUSTED"),"late storage refusal no prefix");
        check(p.prepareHydraulicDomain(fixture.execution(),limits(built.workConsumed())).requireComplete().fingerprint().equals(d.fingerprint()),"exact compilation bound");
        var shortBuild=p.prepareHydraulicDomain(fixture.execution(),limits(built.workConsumed()-1));check(shortBuild.domain().isEmpty()&&shortBuild.reason().equals("WORK_EXHAUSTED"),"late compilation atomic refusal");
        check(p.prepareHydraulicDomain(fixture.execution(),new SparseConservativeHydraulicDomain.Limits(1,10000,8192,WORK)).domain().isEmpty(),"node admission before owner copy");
        check(p.prepareHydraulicDomain(fixture.execution(),new SparseConservativeHydraulicDomain.Limits(4000,1,8192,WORK)).reason().equals("TRIANGLE_LIMIT"),"triangle admission during indexed traversal");
        var foreign=CausalSedimentStockProjectionTest.actual(CausalSpatialStratigraphyTest.fixture());
        check(p.prepareHydraulicDomain(foreign.execution(),limits(WORK)).reason().equals("FOREIGN_OR_INCOMPLETE_HISTORY"),"another actual accepted history cannot donate retained water");
        var huge=new ExactRational(BigInteger.ONE.shiftLeft(8192),BigInteger.ONE);
        check(d.storageAt(huge,WORK).reason().equals("RATIONAL_BITS_EXHAUSTED"),"oversized head admission before empty/wet dispatch");
        var topology=d.prepareTopology(new SparseExactHydraulicTopology.Limits(4000,WORK));var tree=topology.requireComplete();
        SparseExactHydraulicTopologyTest.validateFlood(d.nodes(),d.faces(),tree);
        check(tree.domainFingerprint().equals(d.fingerprint())&&tree.nodeBasin().size()==d.nodes().size()&&tree.faceBasin().size()==d.faces().size(),"exact topology binds every original vertex and face");
        F treeStock=F.of(0);for(var basin:tree.basins().values())treeStock=treeStock.add(F.of(basin.localRetainedM3()));
        check(treeStock.equals(retained),"each original retained stock appears exactly once in forest, not in every ancestor");
        check(!tree.waterAllocated()&&!tree.exteriorHydraulicsResolved()&&!tree.publicationAuthorized(),"merge forest alone cannot choose water routes or exterior heads");
        check(d.prepareTopology(new SparseExactHydraulicTopology.Limits(4000,topology.workConsumed())).requireComplete().fingerprint().equals(tree.fingerprint()),"exact topology work bound");
        var shortTree=d.prepareTopology(new SparseExactHydraulicTopology.Limits(4000,topology.workConsumed()-1));check(shortTree.forest().isEmpty()&&shortTree.reason().equals("WORK_EXHAUSTED"),"late topology refusal no successful prefix");
        if(tree.basins().size()>1)check(d.prepareTopology(new SparseExactHydraulicTopology.Limits(1,WORK)).reason().equals("BASIN_LIMIT"),"basin structure cap no artificial flat fallback");
        cancel(()->d.prepareTopology(new SparseExactHydraulicTopology.Limits(4000,WORK)));owner(tree,Collections.newSetFromMap(new IdentityHashMap<>()));
        cancel(()->p.prepareHydraulicDomain(fixture.execution(),limits(WORK)));cancel(()->d.storageAt(F.of(1575).exact(),WORK));
        owner(d,Collections.newSetFromMap(new IdentityHashMap<>()));
        rejects(UnsupportedOperationException.class,()->d.nodes().clear());rejects(UnsupportedOperationException.class,()->d.faces().clear());
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var tasks=List.<java.util.concurrent.Callable<SparseConservativeHydraulicDomain.Storage>>of(()->d.storageAt(F.of(10000).exact(),WORK).requireComplete(),()->d.storageAt(F.of(10000).exact(),WORK).requireComplete());
            for(var f:pool.invokeAll(tasks))check(f.get().equals(wet.requireComplete()),"concurrent storage scratch invocation-local");
        }
        cost(p,fixture.execution(),d);
        System.out.println("CAUSAL_CONSERVATIVE_HYDRAULIC_DOMAIN_OK checks="+checks+" nodes="+d.nodes().size()+" faces="+d.faces().size()+" basins="+tree.basins().size()+" roots="+tree.roots().size()+" topology_work="+topology.workConsumed()+" boundary_gaps="+d.boundaryGaps().size()+" changed_roofs="+changed+" retained_m3="+d.retainedM3()+" inherited_residual_m3="+d.inheritedReductionResidualM3()+" prepare_work="+built.workConsumed()+" storage_work="+wet.workConsumed()+" actual_finite_history=true same_exact_roof=true old_water_reused=false water_allocated=false native=false publication=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void cost(SparseConservativeSedimentStratigraphy.Program p,SparseLandscapeEvolution.Result history,SparseConservativeHydraulicDomain.Domain d) {
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();
        long[] prepareNs=new long[8],prepareBytes=new long[8],queryNs=new long[8],queryBytes=new long[8],treeNs=new long[8],treeBytes=new long[8];long qw=0;
        var head=F.of(1575).exact();
        for(int i=-4;i<8;i++) {
            long b=bean.getThreadAllocatedBytes(thread),t=System.nanoTime();p.prepareHydraulicDomain(history,limits(WORK)).requireComplete();long ns=System.nanoTime()-t,bytes=bean.getThreadAllocatedBytes(thread)-b;
            if(i>=0){prepareNs[i]=ns;prepareBytes[i]=bytes;}
            b=bean.getThreadAllocatedBytes(thread);t=System.nanoTime();var q=d.storageAt(head,WORK);check(!q.requireComplete().volumeM3().isZero(),"positive cut-contact storage benchmark");ns=System.nanoTime()-t;bytes=bean.getThreadAllocatedBytes(thread)-b;
            if(i>=0){queryNs[i]=ns;queryBytes[i]=bytes;qw=q.workConsumed();}
            b=bean.getThreadAllocatedBytes(thread);t=System.nanoTime();d.prepareTopology(new SparseExactHydraulicTopology.Limits(4000,WORK)).requireComplete();ns=System.nanoTime()-t;bytes=bean.getThreadAllocatedBytes(thread)-b;
            if(i>=0){treeNs[i]=ns;treeBytes[i]=bytes;}
        }
        System.out.println("CONSERVATIVE_HYDRAULIC_DOMAIN_ABSOLUTE_COST prepare_ns="+Arrays.toString(prepareNs)+" prepare_thread_bytes="+Arrays.toString(prepareBytes)+" storage_ns="+Arrays.toString(queryNs)+" storage_thread_bytes="+Arrays.toString(queryBytes)+" storage_work="+qw+" topology_ns="+Arrays.toString(treeNs)+" topology_thread_bytes="+Arrays.toString(treeBytes)+" warmups=4 samples=8 upstream_history=false sediment_reconstruction=false finite_water_allocation=false native=false retained_heap=UNMEASURED speedup=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void owner(Object value,Set<Object> seen) throws Exception {
        if(value==null||!seen.add(value))return;if(value instanceof Collection<?> c){for(var v:c)owner(v,seen);return;}
        if(value instanceof Map<?,?> m){for(var v:m.entrySet()){owner(v.getKey(),seen);owner(v.getValue(),seen);}return;}
        if(!value.getClass().getName().startsWith("com.geolab."))return;
        check(!Set.of("Program","FrozenField","Result","StockProgram","Arithmetic","Work").contains(value.getClass().getSimpleName()),"no retained parent/history/solver/arithmetic");
        for(var f:value.getClass().getDeclaredFields())if(!Modifier.isStatic(f.getModifiers())){check(Modifier.isFinal(f.getModifiers()),"immutable completed owner graph");f.setAccessible(true);owner(f.get(value),seen);}
    }
    private static void cancel(Supplier<?> action){var sites=new AtomicInteger();PlanningCancellation.run(()->{sites.incrementAndGet();return false;},action);for(int at:new int[]{1,Math.max(1,sites.get()/2),Math.max(1,sites.get()-1)}){var count=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->count.incrementAndGet()>=at,action));}}
    private static void rejects(Class<? extends Throwable> type,Runnable action){try{action.run();}catch(Throwable e){check(type.isInstance(e),"expected "+type+" got "+e);return;}throw new AssertionError("expected "+type);}
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    private record F(BigInteger n,BigInteger d) implements Comparable<F> {
        F {var g=n.gcd(d);n=n.divide(g);d=d.divide(g);}
        static F of(long n){return new F(BigInteger.valueOf(n),BigInteger.ONE);}
        static F of(ExactRational r){return new F(r.numerator(),r.denominator());}
        static F of(double v){long b=Double.doubleToRawLongBits(v);int e=(int)((b>>>52)&2047);long s=b&0xfffffffffffffL;if(e!=0)s|=1L<<52;int p=e==0?-1074:e-1075;var n=BigInteger.valueOf(b<0?-s:s);return p>=0?new F(n.shiftLeft(p),BigInteger.ONE):new F(n,BigInteger.ONE.shiftLeft(-p));}
        F add(F r){return new F(n.multiply(r.d).add(r.n.multiply(d)),d.multiply(r.d));}
        F sub(F r){return new F(n.multiply(r.d).subtract(r.n.multiply(d)),d.multiply(r.d));}
        F mul(F r){return new F(n.multiply(r.n),d.multiply(r.d));}
        F min(F r){return compareTo(r)<0?this:r;}
        public int compareTo(F r){return n.multiply(r.d).compareTo(r.n.multiply(d));}
        ExactRational exact(){return new ExactRational(n,d);}
    }
}
