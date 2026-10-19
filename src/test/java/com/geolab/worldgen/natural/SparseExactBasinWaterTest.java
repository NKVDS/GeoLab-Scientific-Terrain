package com.geolab.worldgen.natural;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.math.BigInteger;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** Exact rational polygon/flood controls, independent of production storage. */
public final class SparseExactBasinWaterTest {
    private static int checks;
    public static final long WORK=8_000_000;
    public static SparseExactBasinStorage.Limits storageLimits(long work){return new SparseExactBasinStorage.Limits(4000,10000,work);}
    public static SparseConservativeBasinWater.Limits waterLimits(long work){return new SparseConservativeBasinWater.Limits(4000,4000,16,work);}
    public static void main(String[] args) throws Exception {
        var empty=grid(2,Map.of(),0,false);var e=prepare(empty);var root=e.roots().getFirst();
        var children=e.regions().get(root).children();check(children.size()==2,"two minima join at one exact saddle");
        String left=children.getFirst(),right=children.getLast();
        F lc=oracle(empty,left,F.of(1)),rc=oracle(empty,right,F.of(1));
        F total=lc.add(rc),boundary=oracle(empty,root,F.of(3));
        check(lc.n.signum()>0&&rc.n.signum()>0&&boundary.compareTo(total)>0,"positive independent component capacities");
        var separate=grid(2,Map.of("p1_1",lc.div(F.of(8)),"p3_1",rc.div(F.of(2))),0,false);
        var sp=prepare(separate);verifyStorage(separate,sp);
        var solved=SparseConservativeBasinWater.solve(sp,waterLimits(WORK));var pools=solved.requireComplete();
        check(pools.pools().size()==2,"underfilled sibling basins stay disconnected, not one global equal head");
        var l=pools.pools().get(left);var r=pools.pools().get(right);
        check(F.of(l.upperHeadY()).compareTo(F.of(r.lowerHeadY()))<0,"unequal original inventories retain different equilibrium heads");
        verifyAllocation(separate,sp,pools);
        var exact=waterLimits(solved.workConsumed());
        check(SparseConservativeBasinWater.solve(sp,exact).requireComplete().pools().equals(pools.pools()),"exact solve budget succeeds");
        var shortSolve=SparseConservativeBasinWater.solve(sp,waterLimits(solved.workConsumed()-1));
        check(shortSolve.allocation().isEmpty()&&shortSolve.reason().equals("WORK_EXHAUSTED"),"late solve failure withholds both pools and ownership, not a successful prefix");
        var onePool=SparseConservativeBasinWater.solve(sp,new SparseConservativeBasinWater.Limits(4000,1,16,WORK));
        check(onePool.allocation().isEmpty()&&onePool.reason().equals("POOL_LIMIT"),"second pool refusal never publishes first pool");
        check(SparseConservativeBasinWater.solve(sp,new SparseConservativeBasinWater.Limits(1,4000,16,WORK)).reason().equals("STRUCTURE_LIMIT"),"solver basin count admitted before state allocation");
        var joined=grid(2,Map.of("p1_1",total.add(boundary).div(F.of(2))),0,false);var jp=prepare(joined);
        var j=SparseConservativeBasinWater.solve(jp,waterLimits(WORK)).requireComplete();
        check(j.pools().size()==1&&j.pools().containsKey(root)&&j.retainedOwners().equals(Map.of(left,root)),"one-sided excess fills both capacities and merges, original local stock owned once");
        check(F.of(j.pools().get(root).lowerHeadY()).compareTo(F.of(1))>0,"connected lake rises above original saddle");
        verifyStorage(joined,jp);verifyAllocation(joined,jp,j);
        var atSaddle=grid(2,Map.of("p1_1",lc.add(rc.mul(F.of(7)).div(F.of(8))),"p3_1",rc.div(F.of(8))),0,false);var ap=prepare(atSaddle);
        var atSaddleSolved=SparseConservativeBasinWater.solve(ap,waterLimits(WORK));var allocation=atSaddleSolved.requireComplete();
        var exactSaddle=allocation.pools().get(root);
        check(allocation.pools().size()==1&&exactSaddle.rationalHeadProved()&&exactSaddle.lowerHeadY().equals(F.of(1).exact()),"exact interior saddle capacity merges atomically at rational head, no forced shallow voxel");
        var noRefine=SparseConservativeBasinWater.solve(ap,new SparseConservativeBasinWater.Limits(4000,4000,0,WORK));
        check(noRefine.workConsumed()==atSaddleSolved.workConsumed()&&noRefine.requireComplete().pools().equals(allocation.pools()),"discarded underfull child receives no hidden bisection: zero/16-refinement work identical when final pool is exact");
        verifyAllocation(atSaddle,ap,allocation);
        for(var stocks:List.of(Map.of("p1_1",lc.add(rc.div(F.of(2)))),Map.of("p2_1",total.div(F.of(2))))) {
            var ambiguous=prepare(grid(2,stocks,0,false));var refused=SparseConservativeBasinWater.solve(ambiguous,waterLimits(WORK));
            check(refused.allocation().isEmpty()&&refused.reason().equals("SADDLE_RECEIVER_UNRESOLVED"),"insufficient saddle inflow cannot invent sub-saddle child shares");
            check(refused.boundaryContact().isEmpty(),"ambiguous saddle routing never authorizes exterior expansion");
        }
        var saddleSource=grid(2,Map.of("p2_1",total.add(boundary).div(F.of(2))),0,false);var ssp=prepare(saddleSource);
        var ss=SparseConservativeBasinWater.solve(ssp,waterLimits(WORK)).requireComplete();
        check(ss.pools().size()==1&&ss.retainedOwners().equals(Map.of(root,root)),"sufficient merge-region stock resolves whole connected capacity without child donation");
        verifyAllocation(saddleSource,ssp,ss);
        for(var water:List.of(boundary,boundary.add(F.of(1)))) {
            var overDomain=grid(2,Map.of("p1_1",water),0,false);var over=prepare(overDomain);var result=SparseConservativeBasinWater.solve(over,waterLimits(WORK));
            check(result.allocation().isEmpty()&&result.reason().equals("BOUNDARY_UNKNOWN"),"touching/exceeding exposed original edge never becomes a wall");
            feedback(overDomain,over,result);
        }
        var three0=grid(3,Map.of(),0,false);var t0=prepare(three0);String tr=t0.roots().getFirst();
        F tcap=oracle(three0,tr,F.of(1));var three=grid(3,Map.of("p1_1",tcap),0,false);var tp=prepare(three);
        var t=SparseConservativeBasinWater.solve(tp,waterLimits(WORK)).requireComplete();
        check(tp.regions().get(tr).children().size()==3&&t.pools().size()==1&&t.pools().get(tr).lowerHeadY().equals(F.of(1).exact()),"simultaneous three-way saddle is not pairwise order-dependent");
        verifyStorage(three,tp);verifyAllocation(three,tp,t);
        var nested0=grid(3,Map.of(),0,false,Map.of("p4_1",F.of(2)));var np0=prepare(nested0);String nr=np0.roots().getFirst();
        String lowerMerge=np0.regions().get(nr).children().stream().filter(id->!np0.regions().get(id).children().isEmpty()).findFirst().orElseThrow();
        F lowerCapacity=oracle(nested0,lowerMerge,F.of(1)),upperCapacity=oracle(nested0,nr,F.of(2));
        F local=lowerCapacity.div(F.of(2));
        var nested=grid(3,Map.of("p2_1",local,"p5_1",upperCapacity.sub(local)),0,false,Map.of("p4_1",F.of(2)));
        var np=prepare(nested);var na=SparseConservativeBasinWater.solve(np,waterLimits(WORK)).requireComplete();
        check(na.pools().size()==1&&na.pools().get(nr).lowerHeadY().equals(F.of(2).exact()),"higher filled saddle resolves previously underdetermined lower split without premature rejection");
        check(na.retainedOwners().size()==2&&na.retainedOwners().values().stream().allMatch(nr::equals),"nested merge stocks included once, not at every tree ancestor");
        verifyStorage(nested,np);verifyAllocation(nested,np,na);
        var nearHeight=new F(BigInteger.ONE.shiftLeft(60).add(BigInteger.ONE),BigInteger.ONE.shiftLeft(60));
        var near0=grid(3,Map.of(),0,false,Map.of("p4_1",nearHeight));var nep0=prepare(near0);String ner=nep0.roots().getFirst();
        F nearCapacity=oracle(near0,ner,nearHeight);
        var near=grid(3,Map.of("p1_1",nearCapacity),0,false,Map.of("p4_1",nearHeight));var nep=prepare(near);
        var nea=SparseConservativeBasinWater.solve(nep,waterLimits(WORK)).requireComplete();
        check(nep.regions().size()==5&&nea.pools().get(ner).lowerHeadY().equals(nearHeight.exact()),"sub-ULP unequal saddles remain two distinct exact events, not one rounded plateau");
        verifyStorage(near,nep);verifyAllocation(near,nep,nea);
        var independent=grid(2,Map.of("p1_1",lc.div(F.of(8)),"p3_1",rc.div(F.of(2))),30_000_000,true);
        var ip=prepare(independent);verifyStorage(independent,ip);var ia=SparseConservativeBasinWater.solve(ip,waterLimits(WORK)).requireComplete();
        check(ia.pools().equals(pools.pools()),"translation and reversed node/face input preserve exact pool stocks and heads");
        var dry=SparseConservativeBasinWater.solve(e,waterLimits(WORK)).requireComplete();
        check(dry.pools().isEmpty()&&dry.retainedOwners().isEmpty(),"zero stock does not fabricate shallow water");
        var disconnected=disconnected(separate);var dp=prepare(disconnected);
        var da=SparseConservativeBasinWater.solve(dp,waterLimits(WORK)).requireComplete();
        check(dp.roots().size()==2&&da.pools().size()==4,"disconnected supports remain two forests/four pools, never one global level");
        verifyStorage(disconnected,dp);verifyAllocation(disconnected,dp,da);
        var early=grid(2,Map.of("p1_1",lc.div(F.of(8)),"p3_1",rc.div(F.of(2))),0,false,Map.of("p0_1",F.of(0)));
        var earlyResult=SparseConservativeBasinWater.solve(prepare(early),waterLimits(WORK));
        check(earlyResult.allocation().isEmpty()&&earlyResult.reason().equals("BOUNDARY_UNKNOWN"),"one leaking component withholds the entire allocation, even if another component has a valid pool");
        feedback(early,prepare(early),earlyResult);
        var thin=grid(2,Map.of("p1_1",new F(BigInteger.ONE,BigInteger.ONE.shiftLeft(1074))),0,false);var thp=prepare(thin);
        var th=SparseConservativeBasinWater.solve(thp,waterLimits(WORK)).requireComplete();
        check(th.pools().size()==1&&!th.pools().get(left).waterM3().isZero()&&th.retainedOwners().size()==1,"positive subnormal stock retained even if finite head bracket still touches zero");
        verifyAllocation(thin,thp,th);
        var tree=separate.prepareTopology(new SparseExactHydraulicTopology.Limits(4000,WORK)).requireComplete();
        var built=SparseExactBasinStorage.compile(separate,tree,storageLimits(WORK));
        check(SparseExactBasinStorage.compile(separate,tree,storageLimits(built.workConsumed())).requireComplete().fingerprint().equals(sp.fingerprint()),"exact preparation budget succeeds");
        var shortBuild=SparseExactBasinStorage.compile(separate,tree,storageLimits(built.workConsumed()-1));
        check(shortBuild.program().isEmpty()&&shortBuild.reason().equals("WORK_EXHAUSTED"),"late preparation refusal no profile capability prefix");
        check(SparseExactBasinStorage.compile(separate,tree,new SparseExactBasinStorage.Limits(1,10000,WORK)).reason().equals("STRUCTURE_LIMIT"),"basin cardinality before grouped face copies");
        check(SparseExactBasinStorage.compile(separate,tree,new SparseExactBasinStorage.Limits(4000,1,WORK)).reason().equals("STRUCTURE_LIMIT"),"face cardinality before grouped face copies");
        var foreign=joined.prepareTopology(new SparseExactHydraulicTopology.Limits(4000,WORK)).requireComplete();
        check(SparseExactBasinStorage.compile(separate,foreign,storageLimits(WORK)).reason().equals("FOREIGN_HYDRAULIC_INPUT"),"another inventory's forest cannot donate capacity or stocks");
        check(sp.storageAt(left,F.of(2).exact(),WORK).reason().equals("OUTSIDE_COMPONENT_HEAD_REGIME"),"child storage cannot be extrapolated beyond parent saddle");
        check(sp.storageAt(root,F.of(0).exact(),WORK).reason().equals("OUTSIDE_COMPONENT_HEAD_REGIME"),"merged support cannot be claimed below its birth");
        check(sp.storageAt("missing",F.of(0).exact(),WORK).reason().equals("FOREIGN_BASIN"),"foreign basin query rejected");
        var huge=new ExactRational(BigInteger.ONE.shiftLeft(8192),BigInteger.ONE);
        check(sp.storageAt("missing",huge,WORK).reason().equals("RATIONAL_BITS_EXHAUSTED"),"input bit admission precedes absent/disjoint dispatch");
        cancel(()->SparseExactBasinStorage.compile(separate,tree,storageLimits(WORK)));
        cancel(()->sp.storageAt(left,F.of(1).exact(),WORK));cancel(()->SparseConservativeBasinWater.solve(sp,waterLimits(WORK)));
        rejects(UnsupportedOperationException.class,()->sp.regions().clear());rejects(UnsupportedOperationException.class,()->pools.pools().clear());
        rejects(UnsupportedOperationException.class,()->pools.retainedOwners().clear());
        try(var executor=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var tasks=List.<java.util.concurrent.Callable<SparseConservativeBasinWater.Allocation>>of(
                    ()->SparseConservativeBasinWater.solve(sp,waterLimits(WORK)).requireComplete(),
                    ()->SparseConservativeBasinWater.solve(sp,waterLimits(WORK)).requireComplete());
            for(var result:executor.invokeAll(tasks))check(result.get().pools().equals(pools.pools()),"invocation-local concurrent basin solver scratch");
        }
        System.out.println("SPARSE_EXACT_BASIN_WATER_OK checks="+checks+" independent_rational_flood_polygon=true separate_heads=true two_way_merge=true simultaneous_three_way_merge=true nested_merge=true sub_ulp_saddles=true disconnected=true exact_saddle=true ambiguous_split_refused=true exterior_equality_refused=true atomic=true translated=true positive_subnormal=true synthetic_kernel=true accepted_history=false native=false publication=false");
    }
    public static SparseExactBasinStorage.Program prepare(SparseConservativeHydraulicDomain.Domain domain) {
        var forest=domain.prepareTopology(new SparseExactHydraulicTopology.Limits(4000,WORK)).requireComplete();
        return SparseExactBasinStorage.compile(domain,forest,storageLimits(WORK)).requireComplete();
    }
    private static void feedback(SparseConservativeHydraulicDomain.Domain domain,SparseExactBasinStorage.Program storage,
                                 SparseConservativeBasinWater.Outcome refused) {
        var contact=refused.boundaryContact().orElseThrow();
        var forest=domain.prepareTopology(new SparseExactHydraulicTopology.Limits(4000,WORK)).requireComplete();
        var out=SparseBasinBoundaryFeedback.locate(domain,forest,storage,contact,WORK);var found=out.requireComplete();
        check(found.storageFingerprint().equals(storage.fingerprint())&&found.domainFingerprint().equals(domain.fingerprint()),"diagnostic belongs to actual refused immutable input");
        check(found.basinId().equals(contact.basinId())&&!found.edges().isEmpty()&&!found.naturalPhysicalClosureProved(),"only refused basin's actual edges, no closure authority");
        var expected=new HashSet<String>();var region=storage.regions().get(contact.basinId());
        for(var gap:domain.boundaryGaps()) {
            var left=domain.nodes().get(gap.a());var right=domain.nodes().get(gap.b());
            int order=F.of(left.roofY()).compareTo(F.of(right.roofY()));
            var low=order<0||order==0&&left.id().compareTo(right.id())<0?left:right;
            var owner=storage.regions().get(forest.nodeBasin().get(low.id()));
            if(owner.firstLocalGroup()>=region.firstLocalGroup()&&owner.firstLocalGroup()<region.endLocalGroup()
                    &&F.of(gap.firstContactY()).equals(F.of(contact.firstUnsupportedHeadY())))expected.add(gap.a()+"|"+gap.b());
        }
        var actual=new HashSet<String>();
        for(var edge:found.edges()) {
            check(edge.firstContactY().equals(contact.firstUnsupportedHeadY()),"no higher boundary expanded because another component leaks");
            actual.add(edge.a().id()+"|"+edge.b().id());
        }
        check(actual.equals(expected),"all tied reached edges and no irrelevant basin edges");
        check(SparseBasinBoundaryFeedback.locate(domain,forest,storage,contact,out.workConsumed()).requireComplete().edges().equals(found.edges()),"exact feedback budget");
        var shortOut=SparseBasinBoundaryFeedback.locate(domain,forest,storage,contact,out.workConsumed()-1);
        check(shortOut.feedback().isEmpty()&&shortOut.reason().equals("WORK_EXHAUSTED"),"one-short feedback returns no successful edge prefix");
        var foreign=gridUnchecked();
        check(SparseBasinBoundaryFeedback.locate(domain,forest,foreign,contact,WORK).reason().equals("FOREIGN_BOUNDARY_INPUT"),"another inventory's storage cannot validate this contact");
        rejects(UnsupportedOperationException.class,()->found.edges().clear());
        cancel(()->SparseBasinBoundaryFeedback.locate(domain,forest,storage,contact,WORK));
    }
    private static SparseExactBasinStorage.Program gridUnchecked() {
        try{return prepare(grid(2,Map.of(),0,false));}catch(Exception failure){throw new AssertionError(failure);}
    }
    public static void verifyStorage(SparseConservativeHydraulicDomain.Domain domain,SparseExactBasinStorage.Program program) {
        for(var region:program.preorder()) {
            F low=F.of(region.birthY()),high=F.of(region.parentSaddleY().orElseGet(()->region.firstUnknownExteriorY().orElseThrow()));
            for(F head:List.of(low,low.mul(F.of(3)).add(high).div(F.of(4)),low.add(high).div(F.of(2)),high)) {
                var query=program.storageAt(region.id(),head.exact(),WORK);
                check(F.of(query.requireComplete().volumeM3()).equals(oracle(domain,region.id(),head)),"independent sublevel flood and PL polygon integration "+region.id()+" at "+head);
                check(program.storageAt(region.id(),head.exact(),query.workConsumed()).requireComplete().equals(query.requireComplete()),"exact component query work bound");
                var shortQuery=program.storageAt(region.id(),head.exact(),query.workConsumed()-1);
                check(shortQuery.storage().isEmpty()&&shortQuery.reason().equals("WORK_EXHAUSTED"),"late query refusal has no partial volume");
            }
        }
        check(!program.waterAllocated()&&!program.publicationAuthorized(),"storage does not allocate or publish");
    }
    public static void verifyAllocation(SparseConservativeHydraulicDomain.Domain domain,SparseExactBasinStorage.Program p,SparseConservativeBasinWater.Allocation allocation) {
        F sum=F.of(0);var owners=new HashSet<String>();
        for(var pool:allocation.pools().values()) {
            F water=F.of(pool.waterM3()),low=F.of(pool.lowerHeadY()),high=F.of(pool.upperHeadY());sum=sum.add(water);
            check(water.n.signum()>0&&low.compareTo(high)<=0,"positive original inventory and ordered head bracket");
            check(oracle(domain,pool.basinId(),low).compareTo(water)<=0&&oracle(domain,pool.basinId(),high).compareTo(water)>=0,"independent component volumes enclose original finite stock");
            var region=p.regions().get(pool.basinId());F stock=F.of(0);
            for(int i=region.firstLocalGroup();i<region.endLocalGroup();i++) {
                var local=p.preorder().get(i);stock=stock.add(F.of(local.localRetainedM3()));
                if(!local.localRetainedM3().isZero()) {
                    check(owners.add(local.id())&&pool.basinId().equals(allocation.retainedOwners().get(local.id())),"each original positive basin stock occurs once, not per ancestor");
                }
            }
            check(stock.equals(water),"final pool receives original subtree stock, no endpoint volume substituted");
        }
        check(sum.equals(F.of(domain.retainedM3()))&&owners.size()==allocation.retainedOwners().size(),"all original stock assigned exactly once, no hidden split/extra owners");
        check(allocation.inheritedReductionResidualM3().equals(domain.inheritedReductionResidualM3()),"inherited rounding residual not credited as new stock");
        check(allocation.finiteInventoryEquilibrated()&&allocation.unknownExteriorNotReachedByThisInventory()&&!allocation.partialSaddleRoutingResolved()
                &&!allocation.naturalPhysicalClosureProved()&&!allocation.globalStockSpent()&&!allocation.publicationAuthorized(),"conditional inventory equilibrium is not natural inflow/source/native authority");
    }
    public static F oracle(SparseConservativeHydraulicDomain.Domain domain,String basinId,F head) {
        String seed=basinId.substring(basinId.indexOf('/')+1);var start=domain.nodes().get(seed);
        if(start==null)throw new AssertionError("No original birth vertex for "+basinId);
        F birth=F.of(start.roofY());var adjacency=new HashMap<String,Set<String>>();
        for(var n:domain.nodes().keySet())adjacency.put(n,new HashSet<>());
        for(var face:domain.faces())for(int i=0;i<3;i++){String a=face.nodes().get(i),b=face.nodes().get((i+1)%3);adjacency.get(a).add(b);adjacency.get(b).add(a);}
        var reached=new HashSet<String>();var queue=new ArrayDeque<String>();queue.add(seed);reached.add(seed);
        while(!queue.isEmpty())for(String id:adjacency.get(queue.removeFirst())) {
            F height=F.of(domain.nodes().get(id).roofY());
            if((height.compareTo(head)<0||head.equals(birth)&&height.equals(birth))&&reached.add(id))queue.addLast(id);
        }
        F volume=F.of(0);
        for(var face:domain.faces()) {
            boolean wet=false;var polygon=new ArrayList<P>();
            for(String id:face.nodes()) {
                var n=domain.nodes().get(id);F roof=F.of(n.roofY());
                wet|=roof.compareTo(head)<0&&reached.contains(id);polygon.add(new P(F.of(n.x()),F.of(n.z()),roof));
            }
            if(!wet)continue;var clipped=new ArrayList<P>();
            for(int i=0;i<polygon.size();i++) {
                P before=polygon.get(i),after=polygon.get((i+1)%polygon.size());boolean bi=before.h.compareTo(head)<=0,ai=after.h.compareTo(head)<=0;
                if(bi)clipped.add(before);
                if(bi!=ai) {
                    F fraction=head.sub(before.h).div(after.h.sub(before.h));
                    clipped.add(new P(before.x.add(after.x.sub(before.x).mul(fraction)),before.z.add(after.z.sub(before.z).mul(fraction)),head));
                }
            }
            for(int i=1;i+1<clipped.size();i++) {
                P a=clipped.getFirst(),b=clipped.get(i),c=clipped.get(i+1);
                F area=b.x.sub(a.x).mul(c.z.sub(a.z)).sub(b.z.sub(a.z).mul(c.x.sub(a.x))).abs().div(F.of(2));
                volume=volume.add(area.mul(head.mul(F.of(3)).sub(a.h).sub(b.h).sub(c.h)).div(F.of(3)));
            }
        }
        return volume;
    }
    private record P(F x,F z,F h) { }
    private static SparseConservativeHydraulicDomain.Domain disconnected(SparseConservativeHydraulicDomain.Domain original) throws Exception {
        var nodes=new TreeMap<String,SparseConservativeHydraulicDomain.Node>();var patches=new ArrayList<Object>();var gaps=new ArrayList<SparseConservativeHydraulicDomain.BoundaryGap>();
        var pt=Class.forName("com.geolab.worldgen.natural.SparseConservativeHydraulicDomain$Patch");var pc=pt.getDeclaredConstructors()[0];pc.setAccessible(true);
        for(int copy=0;copy<2;copy++) {
            String prefix=copy==0?"a-":"b-";
            for(var n:original.nodes().values())nodes.put(prefix+n.id(),new SparseConservativeHydraulicDomain.Node(prefix+n.id(),F.of(n.x()).add(F.of(copy*100)).exact(),n.z(),n.roofY(),n.retainedM3()));
            for(var f:original.faces())patches.add(pc.newInstance(new SparseConservativeHydraulicDomain.Face(prefix+f.id(),f.nodes().stream().map(prefix::concat).toList()),null));
            for(var g:original.boundaryGaps())gaps.add(new SparseConservativeHydraulicDomain.BoundaryGap(prefix+g.a(),prefix+g.b(),g.firstContactY()));
        }
        var order=new ArrayList<>(nodes.keySet());order.sort((a,b)->{int c=F.of(nodes.get(a).roofY()).compareTo(F.of(nodes.get(b).roofY()));return c==0?a.compareTo(b):c;});
        var constructor=SparseConservativeHydraulicDomain.Domain.class.getDeclaredConstructors()[0];constructor.setAccessible(true);
        return (SparseConservativeHydraulicDomain.Domain)constructor.newInstance("synthetic-disconnected-"+nodes,"synthetic-no-accepted-history",8192,nodes,patches,gaps,order,F.of(original.areaM2()).mul(F.of(2)).exact(),F.of(original.retainedM3()).mul(F.of(2)).exact(),F.of(original.retainedM3()).mul(F.of(2)).exact(),F.of(0).exact());
    }
    private static SparseConservativeHydraulicDomain.Domain grid(int minima,Map<String,F> water,int shift,boolean reverse) throws Exception {
        return grid(minima,water,shift,reverse,Map.of());
    }
    private static SparseConservativeHydraulicDomain.Domain grid(int minima,Map<String,F> water,int shift,boolean reverse,Map<String,F> roofs) throws Exception {
        int width=2*minima+1;var nodes=new TreeMap<String,SparseConservativeHydraulicDomain.Node>();F total=F.of(0);
        for(int x=0;x<width;x++)for(int z=0;z<3;z++) {
            String id="p"+x+"_"+z;F stock=water.getOrDefault(id,F.of(0));total=total.add(stock);
            int roof=z==0||z==2||x==0||x==width-1?3:x%2==1?0:1;
            nodes.put(id,new SparseConservativeHydraulicDomain.Node(id,F.of((long)x+shift).exact(),F.of((long)z-shift).exact(),roofs.getOrDefault(id,F.of(roof)).exact(),stock.exact()));
        }
        var faces=new ArrayList<SparseConservativeHydraulicDomain.Face>();
        for(int x=0;x+1<width;x++)for(int z=0;z<2;z++) {
            String a="p"+x+"_"+z,b="p"+(x+1)+"_"+z,c="p"+x+"_"+(z+1),d="p"+(x+1)+"_"+(z+1);
            faces.add(new SparseConservativeHydraulicDomain.Face("f"+x+"_"+z+"a",List.of(a,b,d)));
            faces.add(new SparseConservativeHydraulicDomain.Face("f"+x+"_"+z+"b",List.of(a,d,c)));
        }
        var patches=new ArrayList<Object>();var edges=new TreeMap<String,List<String>>();var counts=new HashMap<String,Integer>();
        var pt=Class.forName("com.geolab.worldgen.natural.SparseConservativeHydraulicDomain$Patch");var pc=pt.getDeclaredConstructors()[0];pc.setAccessible(true);
        for(var face:faces) {
            // Geometry kernels are not needed by the new path; private synthetic
            // construction is deliberately confined to tests, not a public bypass.
            patches.add(pc.newInstance(face,null));
            for(int i=0;i<3;i++){var ids=new ArrayList<>(List.of(face.nodes().get(i),face.nodes().get((i+1)%3)));Collections.sort(ids);edges.put(ids.toString(),ids);counts.merge(ids.toString(),1,Integer::sum);}
        }
        var gaps=new ArrayList<SparseConservativeHydraulicDomain.BoundaryGap>();
        for(var entry:edges.entrySet())if(counts.get(entry.getKey())==1) {
            String left=entry.getValue().getFirst(),right=entry.getValue().getLast();F a=F.of(nodes.get(left).roofY()),b=F.of(nodes.get(right).roofY());
            gaps.add(new SparseConservativeHydraulicDomain.BoundaryGap(left,right,(a.compareTo(b)<=0?a:b).exact()));
        }
        Map<String,SparseConservativeHydraulicDomain.Node> ordered=nodes;
        if(reverse){var copy=new LinkedHashMap<String,SparseConservativeHydraulicDomain.Node>();var ids=new ArrayList<>(nodes.keySet());Collections.reverse(ids);for(String id:ids)copy.put(id,nodes.get(id));ordered=copy;Collections.reverse(patches);}
        var order=new ArrayList<>(nodes.keySet());order.sort((a,b)->{int c=F.of(nodes.get(a).roofY()).compareTo(F.of(nodes.get(b).roofY()));return c==0?a.compareTo(b):c;});
        var constructor=SparseConservativeHydraulicDomain.Domain.class.getDeclaredConstructors()[0];constructor.setAccessible(true);
        return (SparseConservativeHydraulicDomain.Domain)constructor.newInstance("synthetic-multi-bowl-"+nodes,"synthetic-no-accepted-history",8192,ordered,patches,gaps,order,F.of((width-1)*2L).exact(),total.exact(),total.exact(),F.of(0).exact());
    }
    private static void cancel(Supplier<?> action) {
        var sites=new AtomicInteger();PlanningCancellation.run(()->{sites.incrementAndGet();return false;},action);
        for(int at:new int[]{1,Math.max(1,sites.get()/2),Math.max(1,sites.get()-1)}){var count=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->count.incrementAndGet()>=at,action));}
    }
    private static void rejects(Class<? extends Throwable> type,Runnable action){try{action.run();}catch(Throwable e){check(type.isInstance(e),"expected "+type+" got "+e);return;}throw new AssertionError("expected "+type);}
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    public record F(BigInteger n,BigInteger d) implements Comparable<F> {
        public F {if(d.signum()<0){n=n.negate();d=d.negate();}if(d.signum()==0)throw new ArithmeticException("zero denominator");var g=n.gcd(d);n=n.divide(g);d=d.divide(g);}
        public static F of(long value){return new F(BigInteger.valueOf(value),BigInteger.ONE);}
        public static F of(ExactRational value){return new F(value.numerator(),value.denominator());}
        public F add(F b){return new F(n.multiply(b.d).add(b.n.multiply(d)),d.multiply(b.d));}
        public F sub(F b){return new F(n.multiply(b.d).subtract(b.n.multiply(d)),d.multiply(b.d));}
        public F mul(F b){return new F(n.multiply(b.n),d.multiply(b.d));}
        public F div(F b){return new F(n.multiply(b.d),d.multiply(b.n));}
        public F abs(){return new F(n.abs(),d);}
        public int compareTo(F b){return n.multiply(b.d).compareTo(b.n.multiply(d));}
        public ExactRational exact(){return new ExactRational(n,d);}
    }
}
