package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Actual intrinsic, evolving geology and whole-history boundary retries.
 * Prescribed finite lab exterior; no natural closure or game throughput claim. */
public final class CausalJointHydraulicExpansionTest {
    private static final long WORK=8_000_000;
    private static long checks;
    private static volatile String consumed;
    private static final List<NaturalJointGeologicalSupport.Tile> INITIAL=List.of(new NaturalJointGeologicalSupport.Tile("initial",-2,-2,1,1));
    private static final CausalJointGeologicalCompiler.Exterior LAB=new CausalJointGeologicalCompiler.Exterior() {
        public String fingerprint(){return "hydraulic-feedback-finite-laboratory-v1";}
        public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q){return NaturalSparseParentPlan.BoundaryWitness.divide(q,"Prescribed whole-history lab boundary, not natural closure");}
        public NaturalSparseParentPlan.BoundaryWitness routingWitness(NaturalJointGeologicalSupport.RoutingBoundaryQuery q){return new NaturalSparseParentPlan.BoundaryWitness(
                NaturalSparseParentPlan.BoundaryKind.CERTIFIED_DIVIDE,q.fingerprint(),"Prescribed whole-history lab primal boundary",true,0,false,false,0,0,0);}
    };
    private static CausalJointHydraulicExpansion.Limits limits(int expansions) {
        return new CausalJointHydraulicExpansion.Limits(new CausalJointGeologicalCompiler.Limits(
                new NaturalJointGeologicalSupport.Limits(100,1000,4000,10000,WORK),2,
                new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,WORK),
                new CausalConservativeWaterCompiler.Limits(CausalSedimentStockProjectionTest.limits(WORK),
                        new SparseConservativeHydraulicDomain.Limits(4000,10000,8192,WORK),new SparseExactHydraulicTopology.Limits(4000,WORK),
                        new SparseExactBasinStorage.Limits(4000,10000,WORK),new SparseConservativeBasinWater.Limits(4000,4000,16,WORK))),expansions);
    }
    private static CausalRockComponentCompiler.Manifest manifest(long cap) {
        var m=CausalRockComponentCompiler.Manifest.from(CausalSedimentStockTraceTest.declaration(),Optional.empty());
        return new CausalRockComponentCompiler.Manifest(m.geology(),m.epoch(),m.approvalEpoch(),m.minimumSourcedY(),m.forcing(),m.evolution(),m.parentLimits(),m.maximumSegments(),m.particleLimits(),m.finalWater(),cap);
    }
    private static CausalJointHydraulicExpansion.Outcome compile(long cap,List<NaturalJointGeologicalSupport.Tile> tiles,int expansions) {
        return CausalJointHydraulicExpansion.compile(manifest(cap),tiles,LAB,limits(expansions));
    }
    public static void main(String[] args) throws Exception {
        var zero=compile(WORK,INITIAL,0);
        System.out.println("HYDRAULIC_ZERO reason="+zero.reason()+" attempts="+zero.attempts()+" work="+zero.workConsumed());
        check(zero.program().isEmpty()&&zero.reason().equals("HYDRAULIC_EXPANSION_LIMIT")&&zero.attempts().size()==1,"zero expansion keeps original final-water refusal");
        check(zero.attempts().getFirst().reason().equals("WATER_ALLOCATION_BOUNDARY_UNKNOWN")&&zero.attempts().getFirst().reachedEdges()>0,"actual retained inventory reaches identified primal edges");
        var out=compile(WORK,INITIAL,16);
        System.out.println("HYDRAULIC_EXPANSION reason="+out.reason()+" attempts="+out.attempts()+" work="+out.workConsumed());
        var p=out.requireComplete();
        var geology=manifest(WORK).geology();boolean eroded=false,deposited=false;
        for(var column:p.joint().conservativeWater().source().columns().values()) {
            var node=p.joint().conservativeWater().domain().nodes().get(column.nodeId());
            double x=node.x().numerator().doubleValue()/node.x().denominator().doubleValue();
            double z=node.z().numerator().doubleValue()/node.z().denominator().doubleValue();
            double bed=column.bedY().numerator().doubleValue()/column.bedY().denominator().doubleValue();
            eroded|=bed<geology.surfaceY(x,z);deposited|=!column.layers().isEmpty();
        }
        check(eroded&&deposited,"positive actual incision and sourced deposition, not a fixed-bed replacement fixture");
        check(p.attempts().size()>1&&p.supportTiles().size()>INITIAL.size(),"final-water feedback actually adds support and reexecutes geological history");
        check(p.recipe().algorithmVersion().equals(CausalJointHydraulicExpansion.MODEL)&&p.joint().recipe().equals(p.recipe()),"one fixed selected recipe through every retry");
        check(p.workConsumed()==p.admissionWork()+p.mappingWork()+p.snapshotWork()+p.attempts().stream().mapToLong(CausalJointHydraulicExpansion.Attempt::workConsumed).sum(),"failed attempts, diagnostics, mapping and final owner all charged once");
        var direct=compile(WORK,p.supportTiles(),16).requireComplete();same(p,direct);
        check(direct.attempts().size()==1&&p.workConsumed()>direct.workConsumed(),"no concatenated evolved patches and no discarded failed-round cost");
        var one=compile(WORK,INITIAL,1);
        check(one.program().isEmpty()&&one.reason().equals("HYDRAULIC_EXPANSION_LIMIT")&&one.attempts().size()==2,
                "second actual boundary refusal does not bypass one-expansion allowance");
        same(p,compile(WORK,List.of(new NaturalJointGeologicalSupport.Tile("hydraulic-square/-2/-3",-2,-2,1,1)),16).requireComplete());
        var reversed=new ArrayList<>(p.supportTiles());Collections.reverse(reversed);same(p,compile(WORK,reversed,16).requireComplete());
        var renamed=new ArrayList<NaturalJointGeologicalSupport.Tile>();int id=0;
        for(var tile:p.supportTiles())renamed.add(new NaturalJointGeologicalSupport.Tile("renamed/"+(id++),tile.minX(),tile.minZ(),tile.width(),tile.depth()));
        same(p,compile(WORK,renamed,16).requireComplete());
        for(long cap:new long[]{1,zero.workConsumed()-1,out.workConsumed()-1,out.workConsumed()}) {
            var bounded=compile(cap,INITIAL,16);check(bounded.workConsumed()<=cap,"retry combined allowance never reset");
            check(bounded.program().isPresent()==(cap==out.workConsumed()),"exact and one-short entire retry budget: "+bounded.reason());
        }
        var l=limits(16);var a=l.perAttempt();var narrow=new CausalJointHydraulicExpansion.Limits(new CausalJointGeologicalCompiler.Limits(
                new NaturalJointGeologicalSupport.Limits(1,1000,4000,10000,WORK),a.maximumExpansions(),a.nodal(),a.spatial(),a.water()),16);
        var refused=CausalJointHydraulicExpansion.compile(manifest(WORK),INITIAL,LAB,narrow);
        check(refused.program().isEmpty()&&refused.reason().equals("TILE_LIMIT")&&refused.attempts().size()==1,"expanded support admitted before allocating new tiles");
        var squareCap=new CausalJointHydraulicExpansion.Limits(new CausalJointGeologicalCompiler.Limits(
                new NaturalJointGeologicalSupport.Limits(100,1,4000,10000,WORK),a.maximumExpansions(),a.nodal(),a.spatial(),a.water()),16);
        var squareRefused=CausalJointHydraulicExpansion.compile(manifest(WORK),INITIAL,LAB,squareCap);
        check(squareRefused.program().isEmpty()&&squareRefused.reason().equals("SQUARE_LIMIT")&&squareRefused.attempts().size()==1,
                "square cap cannot be bypassed through smaller tile batches");
        var invalid=compile(WORK,List.of(INITIAL.getFirst(),new NaturalJointGeologicalSupport.Tile("overlap",-2,-2,1,1)),16);
        check(invalid.program().isEmpty()&&invalid.reason().equals("SUPPORT_OVERLAPPING_SQUARES")&&invalid.attempts().size()==1,
                "invalid support does not trigger retries");
        var dependency=new CausalJointGeologicalCompiler.Exterior() {
            public String fingerprint(){return "hydraulic-feedback-explicit-geological-dependency-v1";}
            public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
                return q.outside().x()==-3&&q.outside().z()==-2
                        ?NaturalSparseParentPlan.BoundaryWitness.expand(q,"Explicit unsolved source dependency"):LAB.witness(q);
            }
            public NaturalSparseParentPlan.BoundaryWitness routingWitness(NaturalJointGeologicalSupport.RoutingBoundaryQuery q){return LAB.routingWitness(q);}
        };
        var mixed=CausalJointHydraulicExpansion.compile(manifest(WORK),INITIAL,dependency,l).requireComplete();
        check(mixed.attempts().size()>1&&mixed.attempts().getFirst().completedSupportTiles()>1,
                "producer-directed prehistory expansion and final-water feedback both execute in one chain");
        same(mixed,CausalJointHydraulicExpansion.compile(manifest(WORK),mixed.supportTiles(),dependency,l).requireComplete());
        var unknown=new CausalJointGeologicalCompiler.Exterior() {
            public String fingerprint(){return "hydraulic-feedback-unknown-exterior";}
            public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q){return NaturalSparseParentPlan.BoundaryWitness.unknown(q,"No whole-history boundary proof");}
            public NaturalSparseParentPlan.BoundaryWitness routingWitness(NaturalJointGeologicalSupport.RoutingBoundaryQuery q){return new NaturalSparseParentPlan.BoundaryWitness(
                    NaturalSparseParentPlan.BoundaryKind.UNKNOWN,q.fingerprint(),"No primal boundary proof",false,0,false,false,0,0,0);}
        };
        var unclosed=CausalJointHydraulicExpansion.compile(manifest(WORK),INITIAL,unknown,l);
        check(unclosed.program().isEmpty()&&unclosed.reason().equals("SUPPORT_BOUNDARY_UNKNOWN")&&unclosed.attempts().size()==1,"missing geological boundary never becomes hydraulic expansion or wall");
        var count=new AtomicInteger();PlanningCancellation.run(()->{count.incrementAndGet();return false;},()->compile(WORK,INITIAL,16).requireComplete());
        for(int cutoff:new int[]{1,count.get()/2,count.get()-20}) {
            var seen=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->seen.incrementAndGet()>cutoff,()->compile(WORK,INITIAL,16)));
        }
        same(p,compile(WORK,INITIAL,16).requireComplete());
        try(var executor=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            for(var future:executor.invokeAll(List.<java.util.concurrent.Callable<CausalJointHydraulicExpansion.Program>>of(
                    ()->compile(WORK,INITIAL,16).requireComplete(),()->compile(WORK,INITIAL,16).requireComplete())))same(p,future.get());
        }
        owner(p,Collections.newSetFromMap(new IdentityHashMap<>()));
        rejects(UnsupportedOperationException.class,()->p.supportTiles().clear());rejects(UnsupportedOperationException.class,()->p.attempts().clear());
        check(!p.naturalPhysicalClosureProved()&&!p.publicationAuthorized(),"feedback does not manufacture natural exterior/source/native authority");
        cost(p.supportTiles());
        System.out.println("CAUSAL_JOINT_HYDRAULIC_EXPANSION_OK checks="+checks+" attempts="+p.attempts().size()+" support="+p.supportTiles()
                +" work="+out.workConsumed()+" actual_intrinsic_history=true entire_history_recomputed=true final_explicit_support_exact=true failed_work_retained=true"
                +" natural_closure=false saved_selection=false native=false client=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void same(CausalJointHydraulicExpansion.Program a,CausalJointHydraulicExpansion.Program b) {
        check(a.fingerprint().equals(b.fingerprint())&&a.joint().fingerprint().equals(b.joint().fingerprint()),"same final whole-support physical identity independent of retry/tile order");
        check(a.joint().conservativeWater().allocation().pools().equals(b.joint().conservativeWater().allocation().pools()),"actual exact pool records match whole recomputation");
        check(a.joint().conservativeWater().domain().nodes().equals(b.joint().conservativeWater().domain().nodes()),"actual evolved roof, coordinates and retained stocks match");
    }
    private static void owner(Object value,Set<Object> seen) throws Exception {
        if(value==null||!seen.add(value))return;
        check(!(value instanceof SparseLandscapeEvolution.Result)&&!(value instanceof SparseLandscapeEvolution.Mesh)
                &&!(value instanceof NaturalJointGeologicalSupport.Prepared)&&!(value instanceof NaturalJointGeologicalSupport.Executed)
                &&!(value instanceof CausalJointGeologicalCompiler.Exterior)&&!(value instanceof NaturalJointGeologicalSupport.Source)
                &&!(value instanceof SparseExactBasinStorage.Program)&&!(value instanceof SparseBasinBoundaryFeedback.Feedback),"completed owner retains no failed solver/history/source/diagnostic");
        if(value instanceof Map<?,?> map){for(var e:map.entrySet()){owner(e.getKey(),seen);owner(e.getValue(),seen);}return;}
        if(value instanceof Iterable<?> list){for(var item:list)owner(item,seen);return;}
        if(value instanceof Optional<?> optional){if(optional.isPresent())owner(optional.orElseThrow(),seen);return;}
        if(value.getClass().isEnum()||!value.getClass().getName().startsWith("com.geolab."))return;
        for(var f:value.getClass().getDeclaredFields())if(!Modifier.isStatic(f.getModifiers())&&!f.getType().isPrimitive()){f.setAccessible(true);owner(f.get(value),seen);}
    }
    private static void cost(List<NaturalJointGeologicalSupport.Tile> finalSupport) {
        var bean=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();
        for(boolean retry:new boolean[]{false,true}) {
            long[] ns=new long[8],bytes=new long[8];
            for(int i=-4;i<8;i++) {
                long before=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();var p=compile(WORK,retry?INITIAL:finalSupport,16).requireComplete();consumed=p.fingerprint();
                long elapsed=System.nanoTime()-start,allocated=bean.getThreadAllocatedBytes(thread)-before;if(i>=0){ns[i]=elapsed;bytes[i]=allocated;}
            }
            System.out.println("JOINT_HYDRAULIC_FEEDBACK_COST retry="+retry+" ns="+Arrays.toString(ns)+" thread_bytes="+Arrays.toString(bytes)
                    +" warmups=4 samples=8 geology_compile_included=true small_finite_lab=true native_client_retained_heap=false speedup=UNMEASURED");
        }
    }
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    private static void rejects(Class<? extends Throwable> type,Runnable action){try{action.run();throw new AssertionError("Expected "+type);}catch(Throwable failure){if(!type.isInstance(failure))throw failure;checks++;}}
}
