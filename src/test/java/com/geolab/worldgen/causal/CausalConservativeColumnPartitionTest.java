package com.geolab.worldgen.causal;

import com.geolab.worldgen.contract.*;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Actual selected multiepoch owner, exact independent arithmetic and source
 * oracle. Not grain/native/global spend/natural world acceptance. */
public final class CausalConservativeColumnPartitionTest {
    private static final long WORK=16_000_000;
    private static int checks;
    private static volatile String consumed;
    private static final CausalJointGeologicalCompiler.Exterior LAB=new CausalJointGeologicalCompiler.Exterior() {
        public String fingerprint(){return "current-column-partition-prescribed-laboratory-v1";}
        public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            return NaturalSparseParentPlan.BoundaryWitness.divide(q,"Prescribed finite laboratory,not natural closure");
        }
        public NaturalSparseParentPlan.BoundaryWitness routingWitness(NaturalJointGeologicalSupport.RoutingBoundaryQuery q) {
            return new NaturalSparseParentPlan.BoundaryWitness(NaturalSparseParentPlan.BoundaryKind.CERTIFIED_DIVIDE,
                    q.fingerprint(),"Prescribed finite history boundary",true,0,false,false,0,0,0);
        }
    };
    private static CausalRockComponentCompiler.Manifest manifest() {
        var m=CausalRockComponentCompiler.Manifest.from(CausalSedimentStockTraceTest.declaration(),Optional.empty());
        return new CausalRockComponentCompiler.Manifest(m.geology(),m.epoch(),m.approvalEpoch(),m.minimumSourcedY(),m.forcing(),m.evolution(),m.parentLimits(),
                m.maximumSegments(),m.particleLimits(),m.finalWater(),WORK);
    }
    static CausalJointCapabilityCompiler.Program program(boolean water) {
        return program(water,manifest());
    }
    static CausalJointCapabilityCompiler.Program program(boolean water,CausalRockComponentCompiler.Manifest manifest) {
        var limits=new CausalJointCapabilityCompiler.Limits(new CausalJointGeologicalCompiler.Limits(
                new NaturalJointGeologicalSupport.Limits(100,1000,4000,10000,WORK),2,
                new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,WORK),
                new CausalConservativeWaterCompiler.Limits(CausalSedimentStockProjectionTest.limits(WORK),
                        new SparseConservativeHydraulicDomain.Limits(4000,10000,8192,WORK),new SparseExactHydraulicTopology.Limits(4000,WORK),
                        new SparseExactBasinStorage.Limits(4000,10000,WORK),new SparseConservativeBasinWater.Limits(4000,4000,16,WORK))),
                new PlanningWorkGraph.Limits(20,20));
        var declaration=new CausalJointCapabilityCompiler.Declaration(water?CausalJointCapabilityCompiler.Products.EVOLVED_SURFACE_AND_FINITE_WATER:
                CausalJointCapabilityCompiler.Products.EVOLVED_SURFACE,ActivationProfile.forScope(WorldScope.REGIONAL_ALPINE));
        return CausalJointCapabilityCompiler.compileWithIntactRock(manifest,List.of(new NaturalJointGeologicalSupport.Tile("whole",-3,-3,2,2)),
                LAB,declaration,limits,new CausalJointCapabilityCompiler.IntactRockLimits(10000,10000)).requireComplete();
    }
    private static CausalConservativeJointColumnQuery.Limits limits(long work) {
        return limits(work,64,10000,CausalSpatialJointColumnQueryTest.POLICY);
    }
    private static CausalConservativeJointColumnQuery.Limits limits(long work,int cells,int components,SparseSpatialSedimentStratigraphy.IntegrationPolicy policy) {
        return new CausalConservativeJointColumnQuery.Limits(new CausalSpatialJointColumnQuery.Limits(cells,4000,components,10000,200000,policy,work),
                new SparseConservativeBasinPhaseFootprint.Limits(4000,10000,4000,work));
    }
    public static void main(String[] args) throws Exception {
        var p=program(true);int positive=0,water=0;
        for(int[] at:new int[][]{{-34,-34,1567,20},{-46,-48,1570,10},{-34,-34,1100,2},{-34,-34,1700,2}}) {
            var out=p.conservativeSourcePartition(at[0],at[1],at[2],at[3],limits(WORK));var result=out.requireComplete();
            check(result.programFingerprint().equals(p.fingerprint())&&result.x()==at[0]&&result.z()==at[1],"bound to actual graph owner,not historical strata");
            verify(result);manual(p,result);owner(result,Collections.newSetFromMap(new IdentityHashMap<>()));
            if(!result.sources().parent().geometry().sedimentBulkM3().isZero())positive++;
            if(!result.sources().parent().open().lowerWaterM3().isZero())water++;
            check(result.sources().cells().size()==at[3],"implicit contiguous cells cannot repeat or overlap");
            check(p.conservativeSourcePartition(at[0],at[1],at[2],at[3],limits(out.workConsumed())).requireComplete().fingerprint().equals(result.fingerprint()),"exact TOTAL work includes preparation/bind/query/reconciliation/final owner");
            var shortOut=p.conservativeSourcePartition(at[0],at[1],at[2],at[3],limits(out.workConsumed()-1));
            check(shortOut.partition().isEmpty()&&shortOut.reason().equals("WORK_EXHAUSTED"),"one-short final commit withholds entire product");
            System.out.println("CONSERVATIVE_PARTITION_CASE x="+at[0]+" z="+at[1]+" first="+at[2]+" count="+at[3]+" work="+out.workConsumed()
                    +" sources="+result.sources().sources().size()+" pools="+result.sources().pools().size());
        }
        check(positive>=2&&water>=1,"actual positive sediment and standing water,not dry-only fixture");
        negatives(p);splitWindows(p);lifecycle(p);cost(p);
        System.out.println("CAUSAL_CONSERVATIVE_COLUMN_PARTITION_OK checks="+checks+" actual_multiepoch_history=true independent_rational_sums=true"
                +" current_stock_geometry=true disjoint_window=true same_pool_heads=true aggregate_precision=true native=false global_spend=false"
                +" water_forcing_sources=false natural_closure=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void verify(CausalConservativeColumnPartition.Partition result) {
        var p=result.sources();var parent=p.parent();var sum=new F[8];Arrays.fill(sum,F.of(0));
        var layers=new TreeMap<Integer,F>();var sourceTotals=new TreeMap<String,F[]>();var pools=new TreeMap<String,F[]>();
        for(int i=0;i<p.cells().size();i++) {
            var cell=p.cells().get(i);var slab=cell.geometry().slab();
            check(slab.minY()==(long)p.firstY()+i&&slab.maxY()==(long)p.firstY()+i+1,"half-open canonical unit slab identity");
            var v=phase(cell);for(int k=0;k<8;k++)sum[k]=sum[k].add(F.of(v.get(k)));
            check(F.of(v.get(0)).add(F.of(v.get(1))).add(F.of(v.get(2))).equals(F.of(v.get(7))),"exact occupied/open geometry");
            check(F.of(v.get(3)).add(F.of(v.get(6))).equals(F.of(v.get(2)))&&F.of(v.get(4)).add(F.of(v.get(5))).equals(F.of(v.get(2))),"air/water anticorrelation preserved");
            var s=cell.sedimentSources().orElseThrow();
            for(var layer:s.layers())layers.merge(layer.event().firstAcceptedTransfer(),F.of(layer.bulkM3()),F::add);
            for(var layer:s.sources().layers())for(var source:layer.sources()) {
                String key=layer.event().firstAcceptedTransfer()+":"+source.id();var amount=sourceTotals.computeIfAbsent(key,ignored->zeros(4));
                add(amount,source.solidM3().lower(),source.solidM3().upper(),source.massKg().lower(),source.massKg().upper());
            }
            for(var entry:cell.waterByPool().entrySet()) {
                var amount=pools.computeIfAbsent(entry.getKey(),ignored->zeros(2));
                amount[0]=amount[0].add(F.of(entry.getValue().lowerWaterM3()));amount[1]=amount[1].add(F.of(entry.getValue().upperWaterM3()));
                check(entry.getValue().headCorrelationFingerprint().equals(p.observations().observedPools().get(entry.getKey()).headCorrelationFingerprint()),"same implicit head for every disjoint child");
            }
        }
        var v=phase(parent);for(int i=0;i<8;i++)check(sum[i].equals(F.of(v.get(i))),"independent exact parent/cell partition field"+i);
        var allocated=p.allocatedPhases();var actual=List.of(allocated.substrateM3(),allocated.sedimentM3(),allocated.openM3(),allocated.lowerWaterM3(),
                allocated.upperWaterM3(),allocated.lowerAirM3(),allocated.upperAirM3(),allocated.totalM3());
        for(int i=0;i<8;i++)check(sum[i].equals(F.of(actual.get(i))),"receipt stores actual independent aggregate,not parent copy"+i);
        check(F.of(allocated.totalM3()).equals(F.of(p.cells().size())),"unit horizontal footprint,total count cubic metres");
        for(var layer:p.layers())check(F.of(layer.bulkM3()).equals(layers.get(layer.event().firstAcceptedTransfer())),"per-epoch exact bulk allocation");
        for(var source:p.sources()) {
            var amount=sourceTotals.getOrDefault(source.event().firstAcceptedTransfer()+":"+source.sourceId(),zeros(4));
            check(F.of(source.solidM3().allocated().lower()).equals(amount[0])&&F.of(source.solidM3().allocated().upper()).equals(amount[1]),"each source solid endpoints independently summed");
            check(F.of(source.massKg().allocated().lower()).equals(amount[2])&&F.of(source.massKg().allocated().upper()).equals(amount[3]),"each source mass endpoints independently summed");
            balance(source.solidM3(),p.aggregatePolicy().maximumSolidWidthM3());balance(source.massKg(),p.aggregatePolicy().maximumMassWidthKg());
        }
        balance(p.sedimentSolidM3(),p.aggregatePolicy().maximumSolidWidthM3());balance(p.sedimentMassKg(),p.aggregatePolicy().maximumMassWidthKg());
        for(var pool:p.pools()) {
            var amount=pools.get(pool.pool().basinId());check(F.of(pool.allocatedWaterM3().lower()).equals(amount[0])&&F.of(pool.allocatedWaterM3().upper()).equals(amount[1]),"correlated pool sums independent exact oracle");
            check(pool.windowWaterM3().equals(pool.allocatedWaterM3()),"parent pool endpoints match children,not separately solved waterlines");
            F stock=F.of(pool.pool().originalPoolWaterM3());
            check(F.of(pool.outsideWindowM3().lower()).equals(stock.sub(amount[1]))&&F.of(pool.outsideWindowM3().upper()).equals(stock.sub(amount[0])),"outside inventory retains uncertainty rather than silently clamping");
            check(!pool.endpointsIndependentlySpendable()&&!pool.originalForcingSourcePartitionResolved(),"head observation not hydrological provenance debit");
        }
        check(p.disjointWindowSourcePartitionProved()&&p.correlatedPoolGeometryPartitionProved()&&!p.spatialWaterForcingSourcePartitionResolved()
                &&!p.globalStockSpent()&&!p.intactRockSourcePartitionResolved()&&!p.nativeQuantizationPerformed()&&!p.naturalPhysicalClosureProved()
                &&!p.publicationAuthorized()&&!result.nativeSourceAllocationResolved()&&!result.globalStockSpent()&&!result.publicationAuthorized(),"only actually proved local continuous capabilities granted");
    }
    private static void manual(CausalJointCapabilityCompiler.Program program,CausalConservativeColumnPartition.Partition result) {
        var p=result.sources();var footprint=p.parent().sedimentSources().orElseThrow().sources();var qp=footprint.policy();
        check(qp.maximumSolidWidthM3()<p.aggregatePolicy().maximumSolidWidthM3()/(p.cells().size()+1d)
                &&qp.maximumMassWidthKg()<p.aggregatePolicy().maximumMassWidthKg()/(p.cells().size()+1d),"all cells plus independent parent share stricter aggregate accuracy");
        for(var slice:List.of(p.parent(),p.cells().getFirst(),p.cells().getLast())) {
            var slab=slice.geometry().slab();
            var direct=program.surface().slice(result.x(),result.z(),result.x()+1d,result.z()+1d,slab.minY(),slab.maxY(),
                    new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,WORK),qp).requireComplete();
            var source=slice.sedimentSources().orElseThrow();
            check(direct.bulkM3().equals(source.bulkM3())&&direct.layers().equals(source.layers()),"independent original noncompiled per-slab geometry oracle");
            overlap(direct.sources().solidM3(),source.sources().solidM3());overlap(direct.sources().massKg(),source.sources().massKg());
        }
    }
    private static void negatives(CausalJointCapabilityCompiler.Program p) {
        for(int n:new int[]{0,-1,65,Integer.MAX_VALUE})check(p.conservativeSourcePartition(-34,-34,1568,n,limits(WORK)).reason().equals("CELL_LIMIT"),"count refusal before allocation");
        rejects(IllegalArgumentException.class,()->p.conservativeSourcePartition(-34,-34,TallWorldSpec.MAX_BLOCK_Y,2,limits(WORK)));
        rejects(IllegalArgumentException.class,()->p.conservativeSourcePartition(30_000_000,-34,1568,2,limits(WORK)));
        check(p.conservativeSourcePartition(5,-34,1568,2,limits(WORK)).partition().isEmpty(),"outside solved support cannot be assigned fake material");
        check(program(false).conservativeSourcePartition(-34,-34,1568,2,limits(WORK)).reason().equals("WATER_CAPABILITY_UNAVAILABLE"),"disabled water not fabricated");
        var strict=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(Double.MIN_VALUE,Double.MIN_VALUE,0,1,8192);
        check(p.conservativeSourcePartition(-34,-34,1568,2,limits(WORK,64,10000,strict)).reason().equals("PARTITION_PRECISION_UNRESOLVED"),"underflowed aggregate precision refused,not widened");
        var positive=p.conservativeSourcePartition(-34,-34,1567,20,limits(WORK)).requireComplete();int components=positive.sources().sources().size();
        check(components>1,"actual multicomponent source cap exercised");
        var cap=p.conservativeSourcePartition(-34,-34,1567,20,limits(WORK,64,components-1,CausalSpatialJointColumnQueryTest.POLICY));
        check(cap.partition().isEmpty()&&cap.reason().equals("SOURCE_COMPONENT_LIMIT"),"complete partition source cap,not just per-cell cap");
        check(p.conservativeSourcePartition(-34,-34,1567,20,limits(WORK,64,components,CausalSpatialJointColumnQueryTest.POLICY)).partition().isPresent(),"exact distinct-source component cap succeeds");
        var policy=CausalSpatialJointColumnQueryTest.POLICY;
        var footprint=p.surface().prepareDemandSourceFootprint(-34,-34,-33,-33,new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,WORK),policy).requireComplete();
        var bound=p.requireWater().bindFootprint(footprint,limits(WORK).water()).requireComplete();
        var tooPrecise=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-30,1e-30,policy.maximumDepth(),policy.maximumTerms(),policy.maximumRationalBits());
        var uncertain=SparseConservativeSourcePartition.compile(bound,1568,4,new SparseConservativeSourcePartition.Limits(64,10000,WORK),tooPrecise);
        check(uncertain.partition().isEmpty()&&uncertain.reason().equals("PARTITION_PRECISION_UNRESOLVED"),"post-query aggregate uncertainty cannot be relabelled as exact source credit");
        var under=p.conservativeSourcePartition(-34,-34,1567,20,limits(1));check(under.partition().isEmpty()&&under.workConsumed()<=1,"global admission covers preparation");
    }
    private static void splitWindows(CausalJointCapabilityCompiler.Program p) {
        var parent=p.conservativeSourcePartition(-34,-34,1568,4,limits(WORK)).requireComplete().sources();
        var a=p.conservativeSourcePartition(-34,-34,1568,2,limits(WORK)).requireComplete().sources();
        var b=p.conservativeSourcePartition(-34,-34,1570,2,limits(WORK)).requireComplete().sources();
        var left=phase(a.parent());var right=phase(b.parent());var whole=phase(parent.parent());
        for(int i=0;i<8;i++)check(F.of(left.get(i)).add(F.of(right.get(i))).equals(F.of(whole.get(i))),"adjacent windows telescope across canonical boundary field"+i);
        var children=new ArrayList<SparseConservativeBasinPhaseFootprint.Slice>(a.cells());children.addAll(b.cells());
        for(int i=0;i<4;i++) {
            var x=children.get(i);var y=parent.cells().get(i);
            check(phase(x).equals(phase(y))&&x.waterByPool().equals(y.waterByPool()),"cell phases/pool identity independent of window request and precision allocation");
            var xs=x.sedimentSources().orElseThrow().sources();var ys=y.sedimentSources().orElseThrow().sources();
            overlap(xs.solidM3(),ys.solidM3());overlap(xs.massKg(),ys.massKg());
            check(xs.layers().size()==ys.layers().size(),"split query keeps every source layer");
            for(int j=0;j<xs.layers().size();j++) {
                var xl=xs.layers().get(j);var yl=ys.layers().get(j);
                check(xl.event().equals(yl.event())&&xl.sources().size()==yl.sources().size(),"source event identity stable across windows");
                for(int k=0;k<xl.sources().size();k++) {
                    var xc=xl.sources().get(k);var yc=yl.sources().get(k);
                    check(xc.id().equals(yc.id())&&xc.sourceRock().equals(yc.sourceRock()),"each original material/source identity stable");
                    overlap(xc.solidM3(),yc.solidM3());overlap(xc.massKg(),yc.massKg());
                }
            }
        }
        check(!a.globalStockSpent()&&!b.globalStockSpent()&&!parent.globalStockSpent(),"two observations do not grant duplicate native spend rights");
    }
    private static void lifecycle(CausalJointCapabilityCompiler.Program p) throws Exception {
        var expected=p.conservativeSourcePartition(-34,-34,1568,2,limits(WORK)).requireComplete();
        var sites=new AtomicInteger();PlanningCancellation.run(()->{sites.incrementAndGet();return false;},()->p.conservativeSourcePartition(-34,-34,1568,2,limits(WORK)));
        for(int at:new int[]{1,Math.max(1,sites.get()/2),sites.get()-1}) {
            var count=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->count.incrementAndGet()>=at,
                    ()->p.conservativeSourcePartition(-34,-34,1568,2,limits(WORK))));
        }
        p.conservativeSourcePartition(-46,-48,1570,2,limits(WORK)).requireComplete();
        check(same(expected,p.conservativeSourcePartition(-34,-34,1568,2,limits(WORK)).requireComplete()),"A-B-A and cancelled retry stable");
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            for(var f:pool.invokeAll(List.<java.util.concurrent.Callable<CausalConservativeColumnPartition.Partition>>of(
                    ()->p.conservativeSourcePartition(-34,-34,1568,2,limits(WORK)).requireComplete(),
                    ()->p.conservativeSourcePartition(-34,-34,1568,2,limits(WORK)).requireComplete())))check(same(expected,f.get()),"concurrent immutable owner,no shared scratch");
        }
        rejects(UnsupportedOperationException.class,()->expected.sources().cells().clear());
        rejects(UnsupportedOperationException.class,()->expected.sources().sources().clear());
        rejects(UnsupportedOperationException.class,()->expected.sources().pools().clear());
        for(var constructor:SparseConservativeSourcePartition.Partition.class.getDeclaredConstructors())check(Modifier.isPrivate(constructor.getModifiers()),"public observation records cannot forge trusted partition");
    }
    private static boolean same(CausalConservativeColumnPartition.Partition a,CausalConservativeColumnPartition.Partition b) {
        return a.fingerprint().equals(b.fingerprint())&&a.sources().observations().equals(b.sources().observations())&&a.sources().sources().equals(b.sources().sources())
                &&a.sources().layers().equals(b.sources().layers())&&a.sources().pools().equals(b.sources().pools())&&a.sources().allocatedPhases().equals(b.sources().allocatedPhases());
    }
    private static void cost(CausalJointCapabilityCompiler.Program p) {
        var bean=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();long[] ns=new long[8],bytes=new long[8];long work=0;
        for(int round=-4;round<8;round++) {
            long before=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();
            var result=p.conservativeSourcePartition(-34,-34,1568,4,limits(WORK));consumed=result.requireComplete().fingerprint();
            long elapsed=System.nanoTime()-start,allocated=bean.getThreadAllocatedBytes(thread)-before;work=result.workConsumed();
            if(round>=0){ns[round]=elapsed;bytes[round]=allocated;}
        }
        System.out.println("CONSERVATIVE_COLUMN_PARTITION_COST ns="+Arrays.toString(ns)+" thread_bytes="+Arrays.toString(bytes)+" work="+work
                +" cells=4 parent=1 warmups=4 samples=8 includes_prepare_bind_sources_reconcile=true history_precompiled=true native=false client=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static List<ExactRational> phase(SparseConservativeBasinPhaseFootprint.Slice s) {
        var g=s.geometry();var o=s.open();return List.of(g.substrateBulkM3(),g.sedimentBulkM3(),g.unclassifiedOpenM3(),o.lowerWaterM3(),o.upperWaterM3(),o.lowerAirM3(),o.upperAirM3(),g.totalM3());
    }
    private static void balance(SparseConservativeSourcePartition.Balance b,double width) {
        F lo=F.of(b.parent().lower()).sub(F.of(b.allocated().upper())),hi=F.of(b.parent().upper()).sub(F.of(b.allocated().lower()));
        check(lo.equals(F.of(b.residual().lower()))&&hi.equals(F.of(b.residual().upper()))&&lo.signum()<=0&&hi.signum()>=0,"independent residual bracket includes zero");
        check(hi.sub(lo).compareTo(F.of(width))<=0,"sum of ALL child plus parent uncertainties fits one declared allowance");
        check(F.of(b.common().lower()).compareTo(F.of(b.common().upper()))<=0,"parent and sum enclose one common physical amount");
    }
    private static void overlap(SparseSpatialSedimentStratigraphy.Enclosure a,SparseSpatialSedimentStratigraphy.Enclosure b){check(a.lower()<=b.upper()&&b.lower()<=a.upper(),"independent source interval overlaps");}
    private static F[] zeros(int n){var a=new F[n];Arrays.fill(a,F.of(0));return a;}
    private static void add(F[] a,double... values){for(int i=0;i<a.length;i++)a[i]=a[i].add(F.of(values[i]));}
    private record F(BigInteger n,BigInteger d) implements Comparable<F> {
        F {if(d.signum()<0){n=n.negate();d=d.negate();}var g=n.gcd(d);n=n.divide(g);d=d.divide(g);}
        static F of(long n){return new F(BigInteger.valueOf(n),BigInteger.ONE);}
        static F of(ExactRational r){return new F(r.numerator(),r.denominator());}
        static F of(double v){var decimal=new BigDecimal(v);return decimal.scale()>=0?new F(decimal.unscaledValue(),BigInteger.TEN.pow(decimal.scale())):new F(decimal.unscaledValue().multiply(BigInteger.TEN.pow(-decimal.scale())),BigInteger.ONE);}
        F add(F other){return new F(n.multiply(other.d).add(other.n.multiply(d)),d.multiply(other.d));}
        F sub(F other){return new F(n.multiply(other.d).subtract(other.n.multiply(d)),d.multiply(other.d));}
        int signum(){return n.signum();}
        public int compareTo(F other){return n.multiply(other.d).compareTo(other.n.multiply(d));}
    }
    private static void owner(Object value,Set<Object> seen) throws Exception {
        if(value==null||!seen.add(value))return;
        if(value instanceof Optional<?> o){owner(o.orElse(null),seen);return;}if(value instanceof Collection<?> c){for(var v:c)owner(v,seen);return;}
        if(value instanceof Map<?,?> m){for(var e:m.entrySet()){owner(e.getKey(),seen);owner(e.getValue(),seen);}return;}
        if(!value.getClass().getName().startsWith("com.geolab."))return;
        check(!Set.of("Program","Domain","Forest","Allocation","Footprint","Bound","Work","Amount","Arithmetic","RockQuery").contains(value.getClass().getSimpleName()),"no retained upstream program/solver/source/scratch");
        for(var field:value.getClass().getDeclaredFields())if(!Modifier.isStatic(field.getModifiers())){check(Modifier.isFinal(field.getModifiers()),"completed result fields immutable");field.setAccessible(true);owner(field.get(value),seen);}
    }
    private static void rejects(Class<? extends Throwable> expected,Runnable action){try{action.run();}catch(Throwable e){check(expected.isInstance(e),"expected "+expected.getSimpleName()+", got "+e);return;}throw new AssertionError("Expected "+expected.getSimpleName());}
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
}
