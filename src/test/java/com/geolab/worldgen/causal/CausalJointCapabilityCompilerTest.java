package com.geolab.worldgen.causal;

import com.geolab.worldgen.contract.*;
import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Actual selected physical stages on an evolving finite laboratory support. */
public final class CausalJointCapabilityCompilerTest {
    private static final long WORK=8_000_000;
    private static long checks;
    private static final AtomicInteger exteriorCalls=new AtomicInteger();
    private static final List<NaturalJointGeologicalSupport.Tile> TILES=List.of(new NaturalJointGeologicalSupport.Tile("whole",-3,-3,2,2));
    private static final CausalJointGeologicalCompiler.Exterior LAB=new CausalJointGeologicalCompiler.Exterior() {
        public String fingerprint(){return "capability-finite-prescribed-whole-history-lab-v1";}
        public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            exteriorCalls.incrementAndGet();return NaturalSparseParentPlan.BoundaryWitness.divide(q,"Prescribed finite lab, not natural closure");
        }
        public NaturalSparseParentPlan.BoundaryWitness routingWitness(NaturalJointGeologicalSupport.RoutingBoundaryQuery q) {
            exteriorCalls.incrementAndGet();return new NaturalSparseParentPlan.BoundaryWitness(NaturalSparseParentPlan.BoundaryKind.CERTIFIED_DIVIDE,
                    q.fingerprint(),"Prescribed whole-history lab primal boundary",true,0,false,false,0,0,0);
        }
    };
    private static CausalRockComponentCompiler.Manifest manifest(long cap) {
        var m=CausalRockComponentCompiler.Manifest.from(CausalSedimentStockTraceTest.declaration(),Optional.empty());
        return new CausalRockComponentCompiler.Manifest(m.geology(),m.epoch(),m.approvalEpoch(),m.minimumSourcedY(),m.forcing(),m.evolution(),m.parentLimits(),
                m.maximumSegments(),m.particleLimits(),m.finalWater(),cap);
    }
    private static CausalJointCapabilityCompiler.Declaration declaration(boolean water) {
        return new CausalJointCapabilityCompiler.Declaration(water?CausalJointCapabilityCompiler.Products.EVOLVED_SURFACE_AND_FINITE_WATER:
                CausalJointCapabilityCompiler.Products.EVOLVED_SURFACE,ActivationProfile.forScope(WorldScope.REGIONAL_ALPINE));
    }
    private static CausalJointCapabilityCompiler.Limits limits(long hydraulicWork) {
        return new CausalJointCapabilityCompiler.Limits(new CausalJointGeologicalCompiler.Limits(
                new NaturalJointGeologicalSupport.Limits(100,1000,4000,10000,WORK),2,
                new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,WORK),
                new CausalConservativeWaterCompiler.Limits(CausalSedimentStockProjectionTest.limits(WORK),
                        new SparseConservativeHydraulicDomain.Limits(4000,10000,8192,hydraulicWork),new SparseExactHydraulicTopology.Limits(4000,hydraulicWork),
                        new SparseExactBasinStorage.Limits(4000,10000,hydraulicWork),new SparseConservativeBasinWater.Limits(4000,4000,16,hydraulicWork))),
                new PlanningWorkGraph.Limits(20,20));
    }
    private static CausalJointCapabilityCompiler.Outcome compile(long cap,boolean water,CausalJointCapabilityCompiler.Limits limits) {
        return CausalJointCapabilityCompiler.compile(manifest(cap),TILES,LAB,declaration(water),limits);
    }
    public static void main(String[] args) throws Exception {
        var l=limits(WORK);var surface=compile(WORK,false,l).requireComplete();var wet=compile(WORK,true,l).requireComplete();
        check(surface.counts().executedNodes()==5&&wet.counts().executedNodes()==9,"real dependency closures execute five/nine stages");
        check(surface.finiteWater().isEmpty()&&wet.finiteWater().isPresent(),"unselected finite-water capability stays unavailable, not dry/air approval");
        rejects(IllegalStateException.class,surface::requireWater);
        check(surface.surface().columns().equals(wet.surface().columns()),"product selection retains actual historical stock geometry");
        check(surface.surface().wholeSupportStockConserved(),"exact conservative roof remains mandatory");
        var noHydraulics=compile(WORK,false,limits(1)).requireComplete();
        check(noHydraulics.fingerprint().equals(surface.fingerprint()),"inactive hydraulic limits affect neither surface recipe nor output");
        check(noHydraulics.workConsumed()==surface.workConsumed(),"inactive hydraulic stages consume no hidden work");
        var hydraulicFailure=compile(WORK,true,limits(1));
        check(hydraulicFailure.program().isEmpty()&&hydraulicFailure.reason().equals("DOMAIN_WORK_EXHAUSTED"),"selected hydraulic stage really runs and respects its cap: "+hydraulicFailure.reason());
        check(surface.trace().stream().noneMatch(e->e.id().equals(CausalJointCapabilityCompiler.DOMAIN)),"no hydraulic stage invocation in surface trace");
        check(surface.recipe().modules().keySet().stream().noneMatch(k->k.equals("water-snapshot")||k.equals(CausalJointCapabilityCompiler.DOMAIN)),"recipe declares only executed modules");
        reference(wet,l);referenceSurface(surface,l);budgets(surface,wet,l);admission(l);stages(l);
        var checkpoints=new AtomicInteger();PlanningCancellation.run(()->{checkpoints.incrementAndGet();return false;},()->compile(WORK,true,l).requireComplete());
        for(int cutoff:new int[]{1,checkpoints.get()/2,checkpoints.get()-10}) {
            var seen=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->seen.incrementAndGet()>cutoff,()->compile(WORK,true,l)));
        }
        check(wet.fingerprint().equals(compile(WORK,true,l).requireComplete().fingerprint()),"cancelled invocations retain no shared scratch");
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            for(var future:pool.invokeAll(List.<java.util.concurrent.Callable<String>>of(()->compile(WORK,true,l).requireComplete().fingerprint(),
                    ()->compile(WORK,true,l).requireComplete().fingerprint())))check(wet.fingerprint().equals(future.get()),"concurrent invocation identity");
        }
        owner(surface,Collections.newSetFromMap(new IdentityHashMap<>()));owner(wet,Collections.newSetFromMap(new IdentityHashMap<>()));
        rejects(UnsupportedOperationException.class,()->surface.stageWork().clear());rejects(UnsupportedOperationException.class,()->wet.trace().clear());
        check(!wet.naturalPhysicalClosureProved()&&!wet.publicationAuthorized(),"selected stages do not manufacture natural/world/native authority");
        System.out.println("CAUSAL_JOINT_CAPABILITY_COMPILER_OK checks="+checks+" surface_work="+surface.workConsumed()+" water_work="+wet.workConsumed()
                +" actual_history=true actual_selective_execution=true historical_erosion_deposition=true legacy_independent=true natural_closure=false saved_selection=false native=false client=false");
    }
    private static void reference(CausalJointCapabilityCompiler.Program p,CausalJointCapabilityCompiler.Limits l) {
        var m=manifest(WORK);var prepared=CausalJointGeologicalCompiler.prepareSupport(m,TILES,LAB,l.scientific(),p.recipe(),WORK).outcome().requireComplete();
        var zero=prepared.execute(0);check(zero.value().isEmpty()&&zero.workConsumed()==prepared.preparationWork(),"zero additional work cannot execute history");
        var shortHistory=prepared.execute(1);check(shortHistory.value().isEmpty()&&shortHistory.workConsumed()<=prepared.preparationWork()+1,"captured preparation allowance cannot bypass explicit additional cap");
        rejects(IllegalArgumentException.class,()->prepared.execute(-1));
        var execution=prepared.execute();var joint=execution.requireComplete();
        var exact=prepared.execute(execution.workConsumed()-prepared.preparationWork());
        var bounded=exact.requireComplete().history();var original=joint.history();
        check(bounded.nodes().equals(original.nodes())&&bounded.initialNodes().equals(original.initialNodes())
                &&bounded.transfers().equals(original.transfers())&&bounded.history().equals(original.history())
                &&bounded.solidBalance().equals(original.solidBalance())&&bounded.waterBalance().equals(original.waterBalance())
                &&bounded.waterTransfers().equals(original.waterTransfers())&&bounded.geologicalWithdrawals().equals(original.geologicalWithdrawals())
                &&bounded.remainingSolidSources().equals(original.remainingSolidSources())&&bounded.workConsumed()==original.workConsumed(),
                "exact additional history allowance preserves physical records without erasing budget-bound execution identity");
        check(prepared.execute(execution.workConsumed()-prepared.preparationWork()-1).value().isEmpty(),"one-short history owner admission refuses");
        var n=SparseSedimentStratigraphy.compileStocks(joint.history(),joint.executedPlan(),l.scientific().nodal()).requireComplete();
        var s=SparseSpatialSedimentStratigraphy.compileJointStocks(joint,n,l.scientific().spatial()).requireComplete();
        var w=CausalConservativeWaterCompiler.compile(s,n,joint.history(),l.scientific().water(),WORK).requireComplete();
        check(w.fingerprint().equals(p.requireWater().fingerprint()),"same selected recipe matches independent straight-line scientific chain and charges");
        check(w.domain().nodes().equals(p.requireWater().domain().nodes())&&w.allocation().pools().equals(p.requireWater().allocation().pools()),"exact node and pool records match");
        boolean eroded=false,deposited=false;
        for(var column:p.surface().columns().values()) {
            var node=w.domain().nodes().get(column.nodeId());double x=node.x().numerator().doubleValue()/node.x().denominator().doubleValue();
            double z=node.z().numerator().doubleValue()/node.z().denominator().doubleValue();
            eroded|=column.bedY().numerator().doubleValue()/column.bedY().denominator().doubleValue()<m.geology().surfaceY(x,z);
            deposited|=!column.layers().isEmpty();
        }
        check(eroded&&deposited,"actual positive historical incision and sourced deposition survive capability selection");
    }
    private static void referenceSurface(CausalJointCapabilityCompiler.Program p,CausalJointCapabilityCompiler.Limits l) {
        var joint=CausalJointGeologicalCompiler.prepareSupport(manifest(WORK),TILES,LAB,l.scientific(),p.recipe(),WORK).outcome().requireComplete().execute().requireComplete();
        check(joint.history().fingerprint().equals(p.historyFingerprint())&&joint.reconstruction().fingerprint().equals(p.reconstructionFingerprint()),"surface selection executes complete same-recipe historical evolution and reconstruction");
    }
    private static void budgets(CausalJointCapabilityCompiler.Program surface,CausalJointCapabilityCompiler.Program water,CausalJointCapabilityCompiler.Limits l) {
        long historyPrefix=2+surface.stageWork().get(CausalJointCapabilityCompiler.SUPPORT)+surface.stageWork().get(CausalJointCapabilityCompiler.HISTORY)-1;
        var stoppedHistory=compile(historyPrefix,false,l);
        check(stoppedHistory.program().isEmpty()&&stoppedHistory.reason().equals("SNAPSHOT_WORK_EXHAUSTED")&&stoppedHistory.workConsumed()==historyPrefix,
                "history dispatch debits captured preparation allowance before execution; spent history work cannot disappear: "+stoppedHistory.reason());
        for(var p:List.of(surface,water)) {
            boolean wet=p.finiteWater().isPresent();long cumulative=0;
            check(p.workConsumed()==p.stageWork().values().stream().mapToLong(Long::longValue).sum(),"all actual work including graph and owners charged once");
            check(p.stageWork().get("graph-dispatch")==p.counts().executedNodes(),"actual dispatch charges agree with invocation counts");
            var caps=new TreeSet<Long>(List.of(1L,2L,p.workConsumed()-1,p.workConsumed()));
            for(long charge:p.stageWork().values()){cumulative+=charge;caps.add(Math.max(1,cumulative-1));caps.add(cumulative);}
            for(long cap:caps) {
                var result=compile(cap,wet,l);check(result.workConsumed()<=cap,"shared graph/scientific work cap never overspent: "+result.reason());
                check(result.program().isPresent()==(cap==p.workConsumed()),"exact/one-short and intermediate total limits withhold incomplete output: "+cap+" "+result.reason());
            }
        }
    }
    private static void admission(CausalJointCapabilityCompiler.Limits l) {
        for(PlanningLayer layer:List.of(PlanningLayer.L1,PlanningLayer.L4,PlanningLayer.L5)) {
            var profile=declaration(false).activation();var states=new EnumMap<>(profile.layers());states.put(layer,LayerAvailability.UNAVAILABLE);
            var d=new CausalJointCapabilityCompiler.Declaration(CausalJointCapabilityCompiler.Products.EVOLVED_SURFACE,
                    ActivationProfile.resolved(profile.scope(),"missing-"+layer,states));int calls=exteriorCalls.get();
            var out=CausalJointCapabilityCompiler.compile(manifest(WORK),TILES,LAB,d,l);
            check(out.program().isEmpty()&&out.counts().executedNodes()==0&&exteriorCalls.get()==calls,"disabled required layer refuses before scientific/exterior work");
        }
        var states=new EnumMap<>(declaration(false).activation().layers());states.put(PlanningLayer.L2,LayerAvailability.UNAVAILABLE);states.put(PlanningLayer.L3,LayerAvailability.UNAVAILABLE);
        var d=new CausalJointCapabilityCompiler.Declaration(CausalJointCapabilityCompiler.Products.EVOLVED_SURFACE,
                ActivationProfile.resolved(WorldScope.REGIONAL_ALPINE,"no-final-water",states));
        check(CausalJointCapabilityCompiler.compile(manifest(WORK),TILES,LAB,d,l).program().isPresent(),"inactive final-water responsibilities do not disable historical runoff");
        int calls=exteriorCalls.get();var global=new CausalJointCapabilityCompiler.Declaration(CausalJointCapabilityCompiler.Products.EVOLVED_SURFACE,ActivationProfile.forScope(WorldScope.GLOBAL));
        var full=CausalJointCapabilityCompiler.compile(manifest(WORK),TILES,LAB,global,l);
        check(full.program().isEmpty()&&full.reason().contains("world-frame")&&full.reason().contains("macro-coordination")&&full.counts().executedNodes()==0&&exteriorCalls.get()==calls,
                "unimplemented full-world responsibilities refuse, never regional fallback");
        var graphCap=CausalJointCapabilityCompiler.compile(manifest(WORK),TILES,LAB,declaration(true),new CausalJointCapabilityCompiler.Limits(l.scientific(),new PlanningWorkGraph.Limits(8,8)));
        check(graphCap.program().isEmpty()&&graphCap.counts().executedNodes()==0&&exteriorCalls.get()==calls,"structural graph cap refuses before source work");
    }
    private static void stages(CausalJointCapabilityCompiler.Limits l) {
        var s=l.scientific();var w=s.water();
        var bounded=List.of(
                new CausalJointGeologicalCompiler.Limits(new NaturalJointGeologicalSupport.Limits(100,1000,5,10000,WORK),2,s.nodal(),s.spatial(),w),
                new CausalJointGeologicalCompiler.Limits(s.support(),2,new SparseSedimentStratigraphy.Limits(1000,100000,4000,1),s.spatial(),w),
                new CausalJointGeologicalCompiler.Limits(s.support(),2,s.nodal(),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,1),w),
                new CausalJointGeologicalCompiler.Limits(s.support(),2,s.nodal(),s.spatial(),new CausalConservativeWaterCompiler.Limits(CausalSedimentStockProjectionTest.limits(1),w.domain(),w.topology(),w.storage(),w.allocation())));
        var reasons=List.of("SUPPORT_NODE_LIMIT","NODAL_WORK_EXHAUSTED","SPATIAL_WORK_EXHAUSTED","SEDIMENT_WORK_EXHAUSTED");
        for(int i=0;i<bounded.size();i++) {
            var out=compile(WORK,false,new CausalJointCapabilityCompiler.Limits(bounded.get(i),l.graph()));
            check(out.program().isEmpty()&&out.reason().equals(reasons.get(i)),"independent actual-stage cap: "+out.reason());
        }
        var hydraulics=List.of(
                new CausalConservativeWaterCompiler.Limits(w.sediment(),w.domain(),new SparseExactHydraulicTopology.Limits(4000,1),w.storage(),w.allocation()),
                new CausalConservativeWaterCompiler.Limits(w.sediment(),w.domain(),w.topology(),new SparseExactBasinStorage.Limits(4000,10000,1),w.allocation()),
                new CausalConservativeWaterCompiler.Limits(w.sediment(),w.domain(),w.topology(),w.storage(),new SparseConservativeBasinWater.Limits(4000,4000,16,1)));
        var hydraulicReasons=List.of("TOPOLOGY_WORK_EXHAUSTED","STORAGE_WORK_EXHAUSTED","ALLOCATION_WORK_EXHAUSTED");
        for(int i=0;i<hydraulics.size();i++) {
            var selected=new CausalJointCapabilityCompiler.Limits(new CausalJointGeologicalCompiler.Limits(s.support(),2,s.nodal(),s.spatial(),hydraulics.get(i)),l.graph());
            var out=compile(WORK,true,selected);
            check(out.program().isEmpty()&&out.reason().equals(hydraulicReasons.get(i)),"independent selected hydraulic cap: "+out.reason());
        }
    }
    private static void owner(Object value,Set<Object> seen) throws Exception {
        if(value==null||!seen.add(value))return;
        check(!(value instanceof SparseLandscapeEvolution.Result)&&!(value instanceof SparseLandscapeEvolution.Mesh)
                &&!(value instanceof NaturalJointGeologicalSupport.Prepared)&&!(value instanceof NaturalJointGeologicalSupport.Executed)
                &&!(value instanceof CausalJointGeologicalCompiler.Exterior)&&!(value instanceof NaturalJointGeologicalSupport.Source)
                &&!(value instanceof SparseExactBasinStorage.Program)&&!(value instanceof PlanningWorkGraph)&&!(value instanceof PlanningWorkGraph.Execution),"completed owner retains no staging/solver/source/graph");
        if(value instanceof Map<?,?> map){for(var e:map.entrySet()){owner(e.getKey(),seen);owner(e.getValue(),seen);}return;}
        if(value instanceof Iterable<?> list){for(var item:list)owner(item,seen);return;}
        if(value instanceof Optional<?> optional){if(optional.isPresent())owner(optional.orElseThrow(),seen);return;}
        if(value.getClass().isEnum()||!value.getClass().getName().startsWith("com.geolab."))return;
        for(var f:value.getClass().getDeclaredFields())if(!Modifier.isStatic(f.getModifiers())&&!f.getType().isPrimitive()){f.setAccessible(true);owner(f.get(value),seen);}
    }
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    private static void rejects(Class<? extends Throwable> type,Runnable action){try{action.run();throw new AssertionError("Expected "+type);}catch(Throwable failure){if(!type.isInstance(failure))throw failure;checks++;}}
}
