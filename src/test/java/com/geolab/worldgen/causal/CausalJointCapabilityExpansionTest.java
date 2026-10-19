package com.geolab.worldgen.causal;

import com.geolab.worldgen.contract.*;
import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static com.geolab.worldgen.natural.SparseConservativeSedimentStratigraphy.Slab;

/** Actual graph retries on evolving, prescribed finite laboratory geology. */
public final class CausalJointCapabilityExpansionTest {
    private static final long WORK=8_000_000;
    private static long checks;
    private static volatile String consumed;
    private static final AtomicInteger CALLS=new AtomicInteger();
    private static final List<NaturalJointGeologicalSupport.Tile> INITIAL=List.of(new NaturalJointGeologicalSupport.Tile("initial",-2,-2,1,1));
    private static final CausalJointGeologicalCompiler.Exterior LAB=new CausalJointGeologicalCompiler.Exterior() {
        public String fingerprint(){return "capability-feedback-prescribed-whole-history-lab-v1";}
        public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            CALLS.incrementAndGet();return NaturalSparseParentPlan.BoundaryWitness.divide(q,"Prescribed whole-history lab,not natural closure");
        }
        public NaturalSparseParentPlan.BoundaryWitness routingWitness(NaturalJointGeologicalSupport.RoutingBoundaryQuery q) {
            CALLS.incrementAndGet();return new NaturalSparseParentPlan.BoundaryWitness(NaturalSparseParentPlan.BoundaryKind.CERTIFIED_DIVIDE,
                    q.fingerprint(),"Prescribed primal lab boundary",true,0,false,false,0,0,0);
        }
    };
    private static CausalJointCapabilityCompiler.Declaration declaration(boolean water) {
        return new CausalJointCapabilityCompiler.Declaration(water?CausalJointCapabilityCompiler.Products.EVOLVED_SURFACE_AND_FINITE_WATER:
                CausalJointCapabilityCompiler.Products.EVOLVED_SURFACE,ActivationProfile.forScope(WorldScope.REGIONAL_ALPINE));
    }
    private static CausalJointCapabilityExpansion.Limits limits(int retries) {
        return new CausalJointCapabilityExpansion.Limits(new CausalJointCapabilityCompiler.Limits(new CausalJointGeologicalCompiler.Limits(
                new NaturalJointGeologicalSupport.Limits(100,1000,4000,10000,WORK),2,
                new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,WORK),
                new CausalConservativeWaterCompiler.Limits(CausalSedimentStockProjectionTest.limits(WORK),
                        new SparseConservativeHydraulicDomain.Limits(4000,10000,8192,WORK),new SparseExactHydraulicTopology.Limits(4000,WORK),
                        new SparseExactBasinStorage.Limits(4000,10000,WORK),new SparseConservativeBasinWater.Limits(4000,4000,16,WORK))),
                new PlanningWorkGraph.Limits(20,20)),retries);
    }
    private static CausalRockComponentCompiler.Manifest manifest(long cap) {
        var m=CausalRockComponentCompiler.Manifest.from(CausalSedimentStockTraceTest.declaration(),Optional.empty());
        return new CausalRockComponentCompiler.Manifest(m.geology(),m.epoch(),m.approvalEpoch(),m.minimumSourcedY(),m.forcing(),m.evolution(),m.parentLimits(),
                m.maximumSegments(),m.particleLimits(),m.finalWater(),cap);
    }
    private static CausalJointCapabilityExpansion.Outcome compile(long cap,boolean water,List<NaturalJointGeologicalSupport.Tile> tiles,int retries) {
        return CausalJointCapabilityExpansion.compile(manifest(cap),tiles,LAB,declaration(water),limits(retries));
    }
    public static void main(String[] args) throws Exception {
        var l=limits(16);var m=manifest(WORK);var d=declaration(true);
        var oldSingle=CausalJointCapabilityCompiler.compile(m,INITIAL,LAB,d,l.perAttempt());
        check(oldSingle.program().isEmpty()&&oldSingle.reason().equals("ALLOCATION_BOUNDARY_UNKNOWN"),"single graph actually refuses original support,not a synthetic retry request");
        var zero=compile(WORK,true,INITIAL,0);
        check(zero.program().isEmpty()&&zero.reason().equals("HYDRAULIC_EXPANSION_LIMIT")&&zero.attempts().size()==1,"explicit zero hydraulic retry retains refusal");
        var out=compile(WORK,true,INITIAL,16);var p=out.requireComplete();
        System.out.println("CAPABILITY_HYDRAULIC_RETRY reason="+out.reason()+" attempts="+p.attempts()+" work="+p.workConsumed());
        check(p.attempts().size()==3&&p.supportTiles().size()==4,"actual 1->3->4 original-square support expansion");
        for(int i=0;i<p.attempts().size();i++) {
            var a=p.attempts().get(i);check(a.counts().executedNodes()==9,"each wet attempt really executes nine providers");
            check(a.trace().stream().filter(t->t.kind()==PlanningWorkGraph.TraceKind.COMPONENT).count()==9,"per-attempt graph trace retained without staging values");
            check(a.reason().equals(i==2?"NONE":"ALLOCATION_BOUNDARY_UNKNOWN")&&((a.reachedEdges()>0)==(i<2)),"only solver-issued actual reached-edge refusals retry");
        }
        check(p.workConsumed()==p.admissionWork()+p.mappingWork()+p.snapshotWork()+p.attempts().stream().mapToLong(CausalJointCapabilityExpansion.Attempt::workConsumed).sum(),
                "all failed attempts,diagnostics,graph dispatch,mapping,receipts and final owner charged once");
        check(p.recipe().equals(p.joint().recipe())&&p.recipe().algorithmVersion().equals(CausalJointCapabilityExpansion.MODEL),"fixed selected recipe throughout retries");
        var direct=compile(WORK,true,p.supportTiles(),16).requireComplete();same(p,direct);
        check(direct.attempts().size()==1&&direct.workConsumed()<p.workConsumed(),"not concatenated solved patches or erased failed work");
        var straight=CausalJointCapabilityCompiler.compileAttempt(m,p.supportTiles(),LAB,d,l.perAttempt(),p.recipe(),WORK,true).outcome().requireComplete();
        check(straight.fingerprint().equals(p.joint().fingerprint()),"same-recipe direct graph parity without retry wrapper");
        diagnostics(p.recipe(),l);
        var old=CausalJointHydraulicExpansion.compile(m,INITIAL,LAB,new CausalJointHydraulicExpansion.Limits(l.perAttempt().scientific(),16)).requireComplete();
        check(old.joint().conservativeWater().domain().nodes().equals(p.joint().requireWater().domain().nodes())
                &&old.joint().conservativeWater().allocation().pools().equals(p.joint().requireWater().allocation().pools()),"independent existing straight-line feedback preserves exact physical nodes and pools");
        boolean erosion=false,deposition=false;
        for(var c:p.joint().surface().columns().values()) {
            var node=p.joint().requireWater().domain().nodes().get(c.nodeId());
            double x=node.x().numerator().doubleValue()/node.x().denominator().doubleValue(),z=node.z().numerator().doubleValue()/node.z().denominator().doubleValue();
            erosion|=c.bedY().numerator().doubleValue()/c.bedY().denominator().doubleValue()<m.geology().surfaceY(x,z);deposition|=!c.layers().isEmpty();
        }
        check(erosion&&deposition,"actual positive historical incision and sourced deposition");
        var footprint=p.joint().surface().prepareFootprint(-33,-33,-32,-32,new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,WORK),
                CausalSpatialJointColumnQueryTest.POLICY).requireComplete();
        var slabs=List.of(new Slab(1568,1574),new Slab(1574,1584));
        var observed=footprint.measureSlabsSharedMoments(slabs,2,WORK).requireComplete();
        check(observed.stream().anyMatch(s->s.sediment().sources().solidM3().upper()>0),"actual partial-height sources survive expanded graph");
        p.joint().requireWater().bindFootprint(footprint,new SparseConservativeBasinPhaseFootprint.Limits(4000,10000,4000,WORK)).requireComplete()
                .measureSedimentSourcesSharedMoments(slabs,2,WORK).requireComplete();checks++;
        var one=compile(WORK,true,INITIAL,1);check(one.program().isEmpty()&&one.attempts().size()==2&&one.reason().equals("HYDRAULIC_EXPANSION_LIMIT"),"one-expansion allowance enforced");
        var reversed=new ArrayList<>(p.supportTiles());Collections.reverse(reversed);same(p,compile(WORK,true,reversed,16).requireComplete());
        var renamed=new ArrayList<NaturalJointGeologicalSupport.Tile>();int id=0;
        for(var t:p.supportTiles())renamed.add(new NaturalJointGeologicalSupport.Tile("renamed/"+(id++),t.minX(),t.minZ(),t.width(),t.depth()));
        same(p,compile(WORK,true,renamed,16).requireComplete());
        same(p,compile(WORK,true,List.of(new NaturalJointGeologicalSupport.Tile("hydraulic-square/-2/-3",-2,-2,1,1)),16).requireComplete());
        budgets(p,zero);surface(l);refusals(l);cancellation(p);
        owner(p,Collections.newSetFromMap(new IdentityHashMap<>()));
        rejects(UnsupportedOperationException.class,()->p.attempts().clear());rejects(UnsupportedOperationException.class,()->p.attempts().getFirst().trace().clear());
        rejects(UnsupportedOperationException.class,()->p.supportTiles().clear());
        check(!p.naturalPhysicalClosureProved()&&!p.publicationAuthorized(),"explicit finite inventory feedback is not natural closure/native authorization");
        cost(p.supportTiles());
        System.out.println("CAUSAL_JOINT_CAPABILITY_EXPANSION_OK checks="+checks+" work="+p.workConsumed()+" actual_graph=true actual_history=true support_squares=4 attempts=3"
                +" partial_source_queries=true entire_history_recomputed=true natural_closure=false saved_retry_selection=false native=false client=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void budgets(CausalJointCapabilityExpansion.Program p,CausalJointCapabilityExpansion.Outcome zero) {
        var caps=new TreeSet<Long>(List.of(1L,2L,zero.workConsumed()-1,p.workConsumed()-1,p.workConsumed()));
        long prefix=p.admissionWork();for(var a:p.attempts()){prefix+=a.workConsumed();caps.add(prefix);caps.add(prefix+1);}
        for(long cap:caps) {
            var r=compile(cap,true,INITIAL,16);check(r.workConsumed()<=cap,"actual remaining total caps every graph stage and diagnostic: "+r.reason());
            check(r.program().isPresent()==(cap==p.workConsumed()),"exact/one-short and intermediate entire-retry budget: "+cap+" "+r.reason());
        }
    }
    private static void diagnostics(ResolvedRecipe recipe,CausalJointCapabilityExpansion.Limits l) {
        var m=manifest(WORK);var d=declaration(true);
        var plain=CausalJointCapabilityCompiler.compileAttempt(m,INITIAL,LAB,d,l.perAttempt(),recipe,WORK,false);
        var located=CausalJointCapabilityCompiler.compileAttempt(m,INITIAL,LAB,d,l.perAttempt(),recipe,WORK,true);
        check(plain.boundaryFeedback().isEmpty()&&located.boundaryFeedback().isPresent()
                &&located.outcome().workConsumed()>plain.outcome().workConsumed(),"actual reached-edge diagnostic is explicit and charged");
        for(long cap:new long[]{plain.outcome().workConsumed(),located.outcome().workConsumed()-1,located.outcome().workConsumed()}) {
            var bounded=CausalJointCapabilityCompiler.compileAttempt(m,INITIAL,LAB,d,l.perAttempt(),recipe,cap,true);
            check(bounded.outcome().program().isEmpty()&&bounded.outcome().workConsumed()<=cap,"diagnostic cannot donate product or overspend current allowance");
            check(bounded.boundaryFeedback().isPresent()==(cap==located.outcome().workConsumed()),"exact/one-short diagnostics never publish partial reached-edge authority");
            if(cap==plain.outcome().workConsumed())check(bounded.outcome().reason().equals("BOUNDARY_FEEDBACK_WORK_EXHAUSTED"),"no remaining work refuses before diagnostic execution");
        }
    }
    private static void surface(CausalJointCapabilityExpansion.Limits l) {
        var s=compile(WORK,false,INITIAL,16).requireComplete();var zero=compile(WORK,false,INITIAL,0).requireComplete();
        check(s.attempts().size()==1&&s.joint().counts().executedNodes()==5&&s.joint().finiteWater().isEmpty(),"surface runs five stages once,never final-water diagnostics");
        check(s.fingerprint().equals(zero.fingerprint())&&s.workConsumed()==zero.workConsumed(),"inactive hydraulic retry cap affects neither identity nor work");
        var raw=CausalJointCapabilityCompiler.compile(manifest(WORK),INITIAL,LAB,declaration(false),l.perAttempt()).requireComplete();
        check(raw.fingerprint().equals(s.joint().fingerprint())&&raw.recipe().equals(s.recipe()),"surface recipe has no inactive feedback module or limits");
        var states=new EnumMap<>(declaration(false).activation().layers());states.put(PlanningLayer.L2,LayerAvailability.UNAVAILABLE);states.put(PlanningLayer.L3,LayerAvailability.UNKNOWN);
        var d=new CausalJointCapabilityCompiler.Declaration(CausalJointCapabilityCompiler.Products.EVOLVED_SURFACE,ActivationProfile.resolved(WorldScope.REGIONAL_ALPINE,"surface-no-hydraulics",states));
        var noWater=CausalJointCapabilityExpansion.compile(manifest(WORK),INITIAL,LAB,d,l).requireComplete();
        check(noWater.joint().counts().executedNodes()==5,"inactive L2/L3 do not disable historical runoff");
        var a=l.perAttempt().scientific();var w=a.water();
        var tinyHydraulics=new CausalConservativeWaterCompiler.Limits(w.sediment(),new SparseConservativeHydraulicDomain.Limits(5,1,128,1),
                new SparseExactHydraulicTopology.Limits(1,1),new SparseExactBasinStorage.Limits(1,1,1),new SparseConservativeBasinWater.Limits(1,1,1,1));
        var inactive=new CausalJointCapabilityExpansion.Limits(new CausalJointCapabilityCompiler.Limits(new CausalJointGeologicalCompiler.Limits(a.support(),
                a.maximumExpansions(),a.nodal(),a.spatial(),tinyHydraulics),l.perAttempt().graph()),16);
        var noHidden=CausalJointCapabilityExpansion.compile(manifest(WORK),INITIAL,LAB,declaration(false),inactive).requireComplete();
        check(s.fingerprint().equals(noHidden.fingerprint())&&s.workConsumed()==noHidden.workConsumed(),"inactive tiny hydraulic bounds do not enter surface recipe or run");
    }
    private static void refusals(CausalJointCapabilityExpansion.Limits l) {
        var s=l.perAttempt().scientific();
        for(boolean tile:new boolean[]{true,false}) {
            var support=new NaturalJointGeologicalSupport.Limits(tile?1:100,tile?1000:1,4000,10000,WORK);
            var narrow=new CausalJointCapabilityExpansion.Limits(new CausalJointCapabilityCompiler.Limits(new CausalJointGeologicalCompiler.Limits(support,s.maximumExpansions(),s.nodal(),s.spatial(),s.water()),l.perAttempt().graph()),16);
            var out=CausalJointCapabilityExpansion.compile(manifest(WORK),INITIAL,LAB,declaration(true),narrow);
            check(out.program().isEmpty()&&out.attempts().size()==1&&out.reason().equals(tile?"TILE_LIMIT":"SQUARE_LIMIT"),"mapping caps checked before creating added tiles");
        }
        var unknown=new CausalJointGeologicalCompiler.Exterior() {
            public String fingerprint(){return "capability-feedback-unknown-whole-history-exterior";}
            public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q){return NaturalSparseParentPlan.BoundaryWitness.unknown(q,"No geological exterior proof");}
            public NaturalSparseParentPlan.BoundaryWitness routingWitness(NaturalJointGeologicalSupport.RoutingBoundaryQuery q){return new NaturalSparseParentPlan.BoundaryWitness(
                    NaturalSparseParentPlan.BoundaryKind.UNKNOWN,q.fingerprint(),"No primal proof",false,0,false,false,0,0,0);}
        };
        var refused=CausalJointCapabilityExpansion.compile(manifest(WORK),INITIAL,unknown,declaration(true),l);
        check(refused.program().isEmpty()&&refused.reason().equals("SUPPORT_BOUNDARY_UNKNOWN")&&refused.attempts().size()==1,"unknown geology does not cause blind hydraulic growth or walls");
        int calls=CALLS.get();var graph=new CausalJointCapabilityExpansion.Limits(new CausalJointCapabilityCompiler.Limits(s,new PlanningWorkGraph.Limits(8,8)),16);
        var limited=CausalJointCapabilityExpansion.compile(manifest(WORK),INITIAL,LAB,declaration(true),graph);
        check(limited.program().isEmpty()&&limited.attempts().size()==1&&limited.attempts().getFirst().counts().executedNodes()==0&&CALLS.get()==calls,"graph admission refuses before source calls");
        var states=new EnumMap<>(declaration(true).activation().layers());states.put(PlanningLayer.L4,LayerAvailability.UNKNOWN);
        var unavailable=new CausalJointCapabilityCompiler.Declaration(declaration(true).products(),ActivationProfile.resolved(WorldScope.REGIONAL_ALPINE,"unknown-history",states));
        var blocked=CausalJointCapabilityExpansion.compile(manifest(WORK),INITIAL,LAB,unavailable,l);
        check(blocked.program().isEmpty()&&blocked.attempts().size()==1&&CALLS.get()==calls,"missing selected history capability never triggers retries");
        var global=new CausalJointCapabilityCompiler.Declaration(declaration(true).products(),ActivationProfile.forScope(WorldScope.GLOBAL));
        var full=CausalJointCapabilityExpansion.compile(manifest(WORK),INITIAL,LAB,global,l);
        check(full.program().isEmpty()&&full.reason().contains("world-frame")&&full.reason().contains("macro-coordination")&&CALLS.get()==calls,
                "retry coordinator cannot downgrade missing full-world responsibilities to regional lab");
        var invalid=compile(WORK,true,List.of(INITIAL.getFirst(),new NaturalJointGeologicalSupport.Tile("overlap",-2,-2,1,1)),16);
        check(invalid.program().isEmpty()&&invalid.reason().equals("SUPPORT_OVERLAPPING_SQUARES")&&invalid.attempts().size()==1,"overlap refuses without retry");
        var dependency=new CausalJointGeologicalCompiler.Exterior() {
            public String fingerprint(){return "capability-feedback-explicit-source-dependency-v1";}
            public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q){return q.outside().x()==-3&&q.outside().z()==-2?
                    NaturalSparseParentPlan.BoundaryWitness.expand(q,"Explicit unsolved geological source dependency"):LAB.witness(q);}
            public NaturalSparseParentPlan.BoundaryWitness routingWitness(NaturalJointGeologicalSupport.RoutingBoundaryQuery q){return LAB.routingWitness(q);}
        };
        var mixed=CausalJointCapabilityExpansion.compile(manifest(WORK),INITIAL,dependency,declaration(true),l).requireComplete();
        check(mixed.attempts().size()>1&&mixed.attempts().getFirst().completedSupportTiles()>1,"prehistory dependency expansion composes with final-water feedback");
        same(mixed,CausalJointCapabilityExpansion.compile(manifest(WORK),mixed.supportTiles(),dependency,declaration(true),l).requireComplete());
    }
    private static void cancellation(CausalJointCapabilityExpansion.Program p) throws Exception {
        var count=new AtomicInteger();PlanningCancellation.run(()->{count.incrementAndGet();return false;},()->compile(WORK,true,INITIAL,16).requireComplete());
        for(int cutoff:new int[]{1,count.get()/2,count.get()-10}) {
            var seen=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->seen.incrementAndGet()>cutoff,()->compile(WORK,true,INITIAL,16)));
        }
        same(p,compile(WORK,true,INITIAL,16).requireComplete());
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            for(var f:pool.invokeAll(List.<java.util.concurrent.Callable<CausalJointCapabilityExpansion.Program>>of(
                    ()->compile(WORK,true,INITIAL,16).requireComplete(),()->compile(WORK,true,INITIAL,16).requireComplete())))same(p,f.get());
        }
    }
    private static void same(CausalJointCapabilityExpansion.Program a,CausalJointCapabilityExpansion.Program b) {
        check(a.fingerprint().equals(b.fingerprint())&&a.joint().fingerprint().equals(b.joint().fingerprint()),"same fixed-recipe final support identity independent of retry/tile order");
        check(a.joint().surface().columns().equals(b.joint().surface().columns())&&a.joint().requireWater().domain().nodes().equals(b.joint().requireWater().domain().nodes())
                &&a.joint().requireWater().allocation().pools().equals(b.joint().requireWater().allocation().pools()),"exact final columns,nodes and finite pools match direct entire history");
    }
    private static void owner(Object v,Set<Object> seen) throws Exception {
        if(v==null||!seen.add(v))return;
        check(!(v instanceof SparseLandscapeEvolution.Result)&&!(v instanceof SparseLandscapeEvolution.Mesh)&&!(v instanceof NaturalJointGeologicalSupport.Prepared)
                &&!(v instanceof NaturalJointGeologicalSupport.Executed)&&!(v instanceof CausalJointGeologicalCompiler.Exterior)&&!(v instanceof NaturalJointGeologicalSupport.Source)
                &&!(v instanceof SparseExactBasinStorage.Program)&&!(v instanceof SparseBasinBoundaryFeedback.Feedback)&&!(v instanceof PlanningWorkGraph.Execution)
                &&!(v instanceof PlanningWorkGraph),"completed owner retains no failed source/solver/history/diagnostic/executable graph");
        if(v instanceof Map<?,?> map){for(var e:map.entrySet()){owner(e.getKey(),seen);owner(e.getValue(),seen);}return;}
        if(v instanceof Iterable<?> list){for(var x:list)owner(x,seen);return;}
        if(v instanceof Optional<?> o){if(o.isPresent())owner(o.orElseThrow(),seen);return;}
        if(v.getClass().isEnum()||!v.getClass().getName().startsWith("com.geolab."))return;
        for(var f:v.getClass().getDeclaredFields())if(!Modifier.isStatic(f.getModifiers())&&!f.getType().isPrimitive()){f.setAccessible(true);owner(f.get(v),seen);}
    }
    private static void cost(List<NaturalJointGeologicalSupport.Tile> support) {
        var bean=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();
        for(boolean retry:new boolean[]{false,true}) {
            long[] ns=new long[8],bytes=new long[8];
            for(int i=-4;i<8;i++) {
                long before=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();var p=compile(WORK,true,retry?INITIAL:support,16).requireComplete();consumed=p.fingerprint();
                long elapsed=System.nanoTime()-start,allocated=bean.getThreadAllocatedBytes(thread)-before;if(i>=0){ns[i]=elapsed;bytes[i]=allocated;}
            }
            System.out.println("CAPABILITY_HYDRAULIC_RETRY_COST retry="+retry+" ns="+Arrays.toString(ns)+" thread_bytes="+Arrays.toString(bytes)
                    +" warmups=4 samples=8 small_finite_lab=true geology_compile=true native_client=false retained_heap=UNMEASURED speedup=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
        }
    }
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    private static void rejects(Class<? extends Throwable> type,Runnable action){try{action.run();throw new AssertionError("Expected "+type);}catch(Throwable failure){if(!type.isInstance(failure))throw failure;checks++;}}
}
