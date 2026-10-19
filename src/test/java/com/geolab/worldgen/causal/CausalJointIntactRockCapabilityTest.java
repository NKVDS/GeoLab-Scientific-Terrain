package com.geolab.worldgen.causal;

import com.geolab.worldgen.contract.*;
import com.geolab.worldgen.geology.*;
import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Real evolving joint support plus source-bound remaining rock,not native authority. */
public final class CausalJointIntactRockCapabilityTest {
    private static final long WORK=8_000_000;
    private static long checks;
    private static volatile String consumed;
    private static final AtomicInteger CALLS=new AtomicInteger();
    private static final List<NaturalJointGeologicalSupport.Tile> TILES=List.of(new NaturalJointGeologicalSupport.Tile("whole",-3,-3,2,2));
    private static final CausalJointCapabilityCompiler.IntactRockLimits ROCK=new CausalJointCapabilityCompiler.IntactRockLimits(10000,10000);
    private static final CausalJointGeologicalCompiler.Exterior LAB=new CausalJointGeologicalCompiler.Exterior() {
        public String fingerprint(){return "intact-rock-joint-prescribed-whole-history-lab-v1";}
        public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            CALLS.incrementAndGet();return NaturalSparseParentPlan.BoundaryWitness.divide(q,"Finite prescribed laboratory,not natural closure");
        }
        public NaturalSparseParentPlan.BoundaryWitness routingWitness(NaturalJointGeologicalSupport.RoutingBoundaryQuery q) {
            CALLS.incrementAndGet();return new NaturalSparseParentPlan.BoundaryWitness(NaturalSparseParentPlan.BoundaryKind.CERTIFIED_DIVIDE,
                    q.fingerprint(),"Prescribed whole-history primal laboratory boundary",true,0,false,false,0,0,0);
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
    private static CausalJointCapabilityCompiler.Limits limits(int graphCap) {
        return new CausalJointCapabilityCompiler.Limits(new CausalJointGeologicalCompiler.Limits(
                new NaturalJointGeologicalSupport.Limits(100,1000,4000,10000,WORK),2,
                new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,WORK),
                new CausalConservativeWaterCompiler.Limits(CausalSedimentStockProjectionTest.limits(WORK),
                        new SparseConservativeHydraulicDomain.Limits(4000,10000,8192,WORK),new SparseExactHydraulicTopology.Limits(4000,WORK),
                        new SparseExactBasinStorage.Limits(4000,10000,WORK),new SparseConservativeBasinWater.Limits(4000,4000,16,WORK))),
                new PlanningWorkGraph.Limits(graphCap,graphCap));
    }
    private static CausalJointCapabilityCompiler.Outcome compile(long cap,boolean water,CausalJointCapabilityCompiler.IntactRockLimits rock) {
        return CausalJointCapabilityCompiler.compileWithIntactRock(manifest(cap),TILES,LAB,declaration(water),limits(20),rock);
    }
    public static void main(String[] args) throws Exception {
        var m=manifest(WORK);var l=limits(20);
        var dry=compile(WORK,false,ROCK).requireComplete();var wet=compile(WORK,true,ROCK).requireComplete();
        var oldDry=CausalJointCapabilityCompiler.compile(m,TILES,LAB,declaration(false),l).requireComplete();
        var oldWet=CausalJointCapabilityCompiler.compile(m,TILES,LAB,declaration(true),l).requireComplete();
        check(dry.counts().executedNodes()==7&&wet.counts().executedNodes()==11,"two real additional providers,not a facade over a stored point sampler");
        check(oldDry.counts().executedNodes()==5&&oldWet.counts().executedNodes()==9&&oldDry.intactRock().isEmpty()&&oldWet.intactRock().isEmpty(),"old declarations neither promote nor execute new source preparation");
        rejects(IllegalStateException.class,oldDry::requireIntactRock);rejects(IllegalStateException.class,dry::requireWater);
        check(dry.surface().columns().equals(oldDry.surface().columns())&&wet.surface().columns().equals(oldWet.surface().columns()),"remaining rock does not replace historical erosion or deposit geometry");
        check(wet.requireWater().domain().nodes().equals(oldWet.requireWater().domain().nodes())
                &&wet.requireWater().allocation().pools().equals(oldWet.requireWater().allocation().pools()),"physical water nodes and pools unchanged across distinct products");
        check(!wet.recipe().fingerprint().equals(oldWet.recipe().fingerprint())&&wet.recipe().modules().get(CausalJointCapabilityCompiler.ROCK).equals(CausalJointCapabilityCompiler.ROCK_EXECUTOR),"explicit distinct identity includes actual material/cube/column versions");
        check(dry.trace().stream().noneMatch(t->t.id().equals(CausalJointCapabilityCompiler.DOMAIN)),"surface rock does not activate final water or claim dry/air authority");
        for(var p:List.of(dry,wet)) {
            check(p.stageWork().get("graph-dispatch")==p.counts().executedNodes(),"all actual graph dispatch debited");
            check(p.workConsumed()==p.stageWork().values().stream().mapToLong(Long::longValue).sum(),"single allowance includes material,cube and source ownership");
            check(p.requireIntactRock().sourceHistoryFingerprint().equals(m.geology().declaration().history().fingerprint()),"remaining source belongs to actual input geological history");
            check(!p.wholeHistoryRockMassClosureProved()&&!p.naturalPhysicalClosureProved()&&!p.publicationAuthorized(),"local source identity cannot manufacture whole-history/world authority");
            owner(p,Collections.newSetFromMap(new IdentityHashMap<>()));
        }
        sourceOracle(wet,m,l);budgets(dry,wet);retry(m,l);cancellation(wet);
        rejects(IllegalArgumentException.class,()->new CausalJointCapabilityCompiler.IntactRockLimits(0,1));
        rejects(IllegalArgumentException.class,()->new CausalJointCapabilityCompiler.IntactRockLimits(1,0));
        cost();
        System.out.println("CAUSAL_JOINT_INTACT_ROCK_CAPABILITY_OK checks="+checks+" surface_nodes=7 wet_nodes=11 actual_three_epoch_history=true source_material_orientation=true"
                +" failed_hydraulic_retries_skip_material=true old_routes_independent=true natural_closure=false whole_history_rock_mass=false saved_selection=false native=false client=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void sourceOracle(CausalJointCapabilityCompiler.Program p,CausalRockComponentCompiler.Manifest m,CausalJointCapabilityCompiler.Limits l) {
        var rock=p.requireIntactRock();var history=m.geology().declaration().history();
        var material=GeologicalMaterialQueryProgram.compile(history,WORK).requireComplete();
        var independent=GeologicalCubeMaterialQuery.compile(material,WORK).requireComplete();
        var prepared=CausalJointGeologicalCompiler.prepareSupport(m,TILES,LAB,l.scientific(),p.recipe(),WORK).outcome().requireComplete();
        var field=prepared.execute().requireComplete().reconstruction().finalField();
        check(field.fingerprint().equals(rock.finalGeometryFingerprint()),"source clipped to independently rebuilt SAME final bed,not initial or conservative cover roof");
        var foreign=GeologicalMaterialQueryProgram.compile(CausalRockEvolutionTest.fixture(WORK,WORK,4096).geology().declaration().history(),WORK).requireComplete();
        rejects(IllegalArgumentException.class,()->CausalRockEvolutionCompiler.freezeRockQuery(foreign,independent,field,m.minimumSourcedY()));
        rejects(IllegalArgumentException.class,()->CausalRockEvolutionCompiler.freezeRockQuery(material,independent,field,Double.NaN));
        int admitted=0,boundary=0;
        var q=new CausalRockEvolutionCompiler.CubeLimits(4000,10000);
        for(int z=-48;z<-16;z+=2)for(int x=-48;x<-16;x+=2) {
            var column=rock.column(x,z,q).requireComplete();
            for(int y:new int[]{1100,1500}) {
                var result=rock.cube(x,y,z,q);var repeated=column.cube(y,10000);
                check(result.cube().isPresent()==repeated.cube().isPresent(),"prepared column and full-cube admission agree below this fixture's bed");
                if(result.cube().isEmpty()){boundary++;continue;}
                admitted++;var actual=result.requireComplete();var source=independent.cube(x,y,z,10000).requireComplete();
                check(actual.properties().referenceMaterial().equals(source.referenceMaterial())&&actual.properties().normalEnvelope().equals(source.normalEnvelope()),"independent material program reproduces full source and continuous orientation enclosure");
                check(actual.properties().referenceMaterial().equals(repeated.requireComplete().properties().referenceMaterial()),"column reuses immutable source preparation");
                for(double dx:new double[]{0,.5,.999})for(double dz:new double[]{0,.5,.999}) {
                    check(field.sample(x+dx,z+dz).bedrockYMetres()>=y+1d,"dense final-bed oracle inside every admitted cube");
                    for(double dy:new double[]{0,.5,.999}) {
                        var expected=history.sample(x+dx,y+dy,z+dz);var ref=actual.properties().referenceMaterial();
                        check(expected.unitId().equals(ref.unitId())&&expected.properties().equals(ref.properties())&&expected.alteration().equals(ref.alteration()),"original history oracle,not centre-based source approval");
                    }
                }
                check(actual.solidCubicMetres()==source.solidFraction()&&actual.massKg()==source.massPerBulkCubicMetreKg(),"independent density/porosity-based local solid and mass");
                check(!actual.wholeHistoryMassClosureProved()&&!actual.publicationAuthorized(),"source cube is not global mass or publication proof");
            }
        }
        check(admitted>100,"substantial positive actual-history source coverage,refused="+boundary);
        check(rock.cube(-32,999,-32,q).reason().equals("UNSOURCED_DEPTH"),"no deep rock fallback");
        check(rock.cube(-1000,1100,-1000,q).reason().equals("SUPPORT_UNKNOWN"),"no source outside solved support");
        int top=(int)Math.floor(field.sample(-31.5,-31.5).bedrockYMetres());
        check(rock.cube(-32,top,-32,q).reason().equals("ROCK_ENVELOPE_UNRESOLVED"),"surface/cover cannot borrow full-cube source properties");
        var observed=rock.cube(-32,1100,-32,q);long exact=observed.workConsumed();
        check(rock.cube(-32,1100,-32,new CausalRockEvolutionCompiler.CubeLimits(4000,exact)).cube().isPresent(),"exact local cube allowance");
        check(rock.cube(-32,1100,-32,new CausalRockEvolutionCompiler.CubeLimits(4000,exact-1)).cube().isEmpty(),"one-short local allowance withholds cube");
    }
    private static void budgets(CausalJointCapabilityCompiler.Program dry,CausalJointCapabilityCompiler.Program wet) {
        for(var p:List.of(dry,wet))for(long cap:new long[]{1,2,p.workConsumed()-1,p.workConsumed()}) {
            var out=compile(cap,p.finiteWater().isPresent(),ROCK);
            check(out.workConsumed()<=cap&&out.program().isPresent()==(cap==p.workConsumed()),"single total exact/one-short including source owner: "+out.reason());
        }
        check(compile(WORK,true,new CausalJointCapabilityCompiler.IntactRockLimits(1,10000)).reason().equals("MATERIAL_WORK_EXHAUSTED"),"material stage cap actually enforced");
        check(compile(WORK,true,new CausalJointCapabilityCompiler.IntactRockLimits(10000,1)).reason().equals("ROCK_WORK_EXHAUSTED"),"thermal/cube preparation stage cap actually enforced");
        int before=CALLS.get();var out=CausalJointCapabilityCompiler.compileWithIntactRock(manifest(WORK),TILES,LAB,declaration(true),limits(10),ROCK);
        check(out.program().isEmpty()&&out.counts().executedNodes()==0&&CALLS.get()==before,"eleven-node graph cap refuses before exterior or source work");
        var d=declaration(true);var states=new EnumMap<>(d.activation().layers());states.put(PlanningLayer.L1,LayerAvailability.UNKNOWN);
        var unknown=new CausalJointCapabilityCompiler.Declaration(d.products(),ActivationProfile.resolved(d.activation().scope(),"unknown-required-rock",states));
        var refused=CausalJointCapabilityCompiler.compileWithIntactRock(manifest(WORK),TILES,LAB,unknown,limits(20),ROCK);
        check(refused.program().isEmpty()&&refused.counts().executedNodes()==0&&CALLS.get()==before,"new source selection cannot bypass UNKNOWN required responsibilities");
    }
    private static void retry(CausalRockComponentCompiler.Manifest m,CausalJointCapabilityCompiler.Limits l) {
        var initial=List.of(new NaturalJointGeologicalSupport.Tile("initial",-2,-2,1,1));
        var limits=new CausalJointCapabilityExpansion.Limits(l,16);
        var p=CausalJointCapabilityExpansion.compileWithIntactRock(m,initial,LAB,declaration(true),limits,ROCK).requireComplete();
        check(p.attempts().size()==3&&p.supportTiles().size()==4,"actual evolving hydraulic1->3->4-square retries retain source selection");
        for(var attempt:p.attempts().subList(0,2))check(attempt.counts().executedNodes()==9
                &&attempt.trace().stream().noneMatch(t->t.id().equals(CausalJointCapabilityCompiler.MATERIAL)||t.id().equals(CausalJointCapabilityCompiler.ROCK)),"failed water attempts perform NO material/cube preparation");
        check(p.joint().counts().executedNodes()==11&&p.joint().intactRock().isPresent(),"successful final attempt executes source providers exactly once");
        var direct=CausalJointCapabilityExpansion.compileWithIntactRock(m,p.supportTiles(),LAB,declaration(true),limits,ROCK).requireComplete();
        check(direct.fingerprint().equals(p.fingerprint())&&direct.joint().requireIntactRock().fingerprint().equals(p.joint().requireIntactRock().fingerprint()),"whole support and actual retry share same final remaining-rock identity");
        var old=CausalJointCapabilityExpansion.compile(m,initial,LAB,declaration(true),limits).requireComplete();
        check(old.joint().intactRock().isEmpty()&&old.workConsumed()==50543,"old retries retain original work and lack unselected source authority");
        for(long cap:new long[]{p.workConsumed()-1,p.workConsumed()}) {
            var bounded=CausalJointCapabilityExpansion.compileWithIntactRock(manifest(cap),initial,LAB,declaration(true),limits,ROCK);
            check(bounded.workConsumed()<=cap&&bounded.program().isPresent()==(cap==p.workConsumed()),"source ownership remains inside cumulative failed-round allowance");
        }
        var shortMaterial=CausalJointCapabilityExpansion.compileWithIntactRock(m,initial,LAB,declaration(true),limits,
                new CausalJointCapabilityCompiler.IntactRockLimits(1,10000));
        check(shortMaterial.program().isEmpty()&&shortMaterial.reason().equals("MATERIAL_WORK_EXHAUSTED")&&shortMaterial.attempts().size()==3,
                "late source failure exposes neither a complete water-only owner nor a partial source component");
    }
    private static void cancellation(CausalJointCapabilityCompiler.Program expected) throws Exception {
        var count=new AtomicInteger();PlanningCancellation.run(()->{count.incrementAndGet();return false;},()->compile(WORK,true,ROCK).requireComplete());
        for(int cutoff:new int[]{1,count.get()/2,count.get()-5}) {
            var seen=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->seen.incrementAndGet()>cutoff,()->compile(WORK,true,ROCK)));
        }
        check(expected.fingerprint().equals(compile(WORK,true,ROCK).requireComplete().fingerprint()),"cancelled compilation retries with no shared scratch");
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            for(var f:pool.invokeAll(List.<java.util.concurrent.Callable<String>>of(()->compile(WORK,true,ROCK).requireComplete().fingerprint(),
                    ()->compile(WORK,true,ROCK).requireComplete().fingerprint())))check(expected.fingerprint().equals(f.get()),"concurrent source compilers retain deterministic identity");
        }
    }
    private static void owner(Object value,Set<Object> seen) throws Exception {
        if(value==null||!seen.add(value))return;
        check(!(value instanceof GeologicalHistory)&&!(value instanceof SparseLandscapeEvolution.Result)&&!(value instanceof SparseLandscapeEvolution.Mesh)
                &&!(value instanceof NaturalJointGeologicalSupport.Prepared)&&!(value instanceof NaturalJointGeologicalSupport.Executed)
                &&!(value instanceof CausalRockComponentCompiler.Manifest)&&!(value instanceof CausalJointGeologicalCompiler.Exterior)
                &&!(value instanceof SparseExactBasinStorage.Program)&&!(value instanceof PlanningWorkGraph)&&!(value instanceof PlanningWorkGraph.Execution),"completed source owner retains no history/manifest/exterior/solver/graph");
        if(value instanceof Optional<?> o){if(o.isPresent())owner(o.orElseThrow(),seen);return;}
        if(value instanceof Map<?,?> map){for(var e:map.entrySet()){owner(e.getKey(),seen);owner(e.getValue(),seen);}return;}
        if(value instanceof Iterable<?> items){for(var item:items)owner(item,seen);return;}
        if(value instanceof Object[] items){for(var item:items)owner(item,seen);return;}
        if(value.getClass().isEnum()||!value.getClass().getName().startsWith("com.geolab."))return;
        for(Class<?> c=value.getClass();c!=null&&c.getName().startsWith("com.geolab.");c=c.getSuperclass())for(var field:c.getDeclaredFields())if(!Modifier.isStatic(field.getModifiers())&&!field.getType().isPrimitive()) {
            field.setAccessible(true);owner(field.get(value),seen);
        }
    }
    private static void cost() {
        var bean=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();
        var m=manifest(WORK);var l=limits(20);
        for(boolean water:new boolean[]{false,true}) {
            long[] ns=new long[8],bytes=new long[8];
            for(int i=-4;i<8;i++) {
                long before=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();
                var p=CausalJointCapabilityCompiler.compileWithIntactRock(m,TILES,LAB,declaration(water),l,ROCK).requireComplete();consumed=p.fingerprint();
                long elapsed=System.nanoTime()-start,allocated=bean.getThreadAllocatedBytes(thread)-before;if(i>=0){ns[i]=elapsed;bytes[i]=allocated;}
            }
            System.out.println("JOINT_INTACT_ROCK_COMPILE_COST water="+water+" ns="+Arrays.toString(ns)+" thread_bytes="+Arrays.toString(bytes)
                    +" warmups=4 samples=8 geology_precompiled=true actual_history_and_material_cube_preparation=true query_native_client=false retained_heap=UNMEASURED different_products=true speedup=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
        }
    }
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    private static void rejects(Class<? extends Throwable> type,Runnable action){try{action.run();throw new AssertionError("Expected "+type);}catch(Throwable failure){if(!type.isInstance(failure))throw failure;checks++;}}
}
