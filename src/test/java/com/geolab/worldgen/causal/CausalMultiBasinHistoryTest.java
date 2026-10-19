package com.geolab.worldgen.causal;

import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import static com.geolab.worldgen.natural.SparseConservativeSedimentStratigraphy.*;
import static com.geolab.worldgen.natural.SparseExactBasinWaterTest.*;

/** Executed geological/evolution histories, still with an explicit lab exterior. */
public final class CausalMultiBasinHistoryTest {
    private static int checks;
    private static final CausalWetCompiler.Exterior LAB=new CausalWetCompiler.Exterior() {
        public String fingerprint(){return "primal-routing-multibasin-laboratory-v1";}
        public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            return NaturalSparseParentPlan.BoundaryWitness.divide(q,"Explicit finite laboratory exterior, not a natural divide");
        }
    };
    public static CausalRockComponentCompiler.Prepared identityReuseFixture() {
        var base=CausalSedimentStockTraceTest.declaration();
        return CausalRockComponentCompiler.preparePrimalSpatialStock(CausalRockComponentCompiler.Manifest.from(base,Optional.empty()),
                new StagedMetrePatch.Bounds(-48,-48,192,64),LAB,
                new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,WORK));
    }
    public static void main(String[] args) throws Exception {
        var base=CausalSedimentStockTraceTest.declaration();
        var declaration=new CausalRockEvolutionCompiler.Declaration(base.geology(),base.epoch(),base.approvalEpoch(),
                new StagedMetrePatch.Bounds(-48,-48,192,64),base.minimumSourcedY(),base.forcing(),base.evolution(),
                base.parentLimits(),base.maximumSegments(),base.particleLimits(),base.maximumCombinedWork());
        var old=CausalSedimentStockProjectionTest.actual(declaration);
        var oldSource=old.program().conservativeSedimentReconstruction(CausalSedimentStockProjectionTest.limits(WORK)).requireComplete();
        var oldDomain=oldSource.prepareHydraulicDomain(old.execution(),new SparseConservativeHydraulicDomain.Limits(4000,10000,8192,WORK)).requireComplete();
        var oldForest=oldDomain.prepareTopology(new SparseExactHydraulicTopology.Limits(4000,WORK)).requireComplete();
        var oldStorage=SparseExactBasinStorage.compile(oldDomain,oldForest,storageLimits(WORK)).requireComplete();
        var unresolved=SparseConservativeBasinWater.solve(oldStorage,waterLimits(WORK));
        check(unresolved.allocation().isEmpty()&&unresolved.reason().equals("SADDLE_RECEIVER_UNRESOLVED"),"preserved legacy saddle-stock counterexample refuses rather than inventing child shares");
        var manifest=CausalRockComponentCompiler.Manifest.from(declaration,Optional.empty());
        var prepared=CausalRockComponentCompiler.preparePrimalSpatialStock(manifest,declaration.output(),LAB,
                new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,WORK));
        var actual=CausalRockComponentCompiler.finish(prepared,List.of()).requireComplete();
        check(actual.recipe().algorithmVersion().equals(CausalRockComponentCompiler.PRIMAL_STOCK_MODEL)
                &&actual.recipe().modules().get("surface-routing").equals(SparseLandscapeEvolution.PRIMAL_ROUTING),"new routing law has explicit selected scientific identity");
        var execution=prepared.parent().evolution();
        var source=actual.conservativeSedimentReconstruction(CausalSedimentStockProjectionTest.limits(WORK)).requireComplete();
        var domain=source.prepareHydraulicDomain(execution,new SparseConservativeHydraulicDomain.Limits(4000,10000,8192,WORK)).requireComplete();
        var forest=domain.prepareTopology(new SparseExactHydraulicTopology.Limits(4000,WORK)).requireComplete();
        var storage=SparseExactBasinStorage.compile(domain,forest,storageLimits(WORK)).requireComplete();
        long leaves=storage.regions().values().stream().filter(r->r.children().isEmpty()).count();
        check(leaves>=2,"actual executed history contains multiple original minima");
        var mesh=prepared.parent().mesh();
        var inputLimits=declaration.evolution().limits();
        var tightEvolution=new SparseLandscapeEvolution.Plan(declaration.evolution().epochs(),new SparseLandscapeEvolution.Limits(inputLimits.maximumNodes(),
                mesh.edges().size(),inputLimits.maximumSteps(),inputLimits.maximumWork(),inputLimits.maximumStepYears(),inputLimits.minimumStepYears(),inputLimits.cflFraction(),inputLimits.relativeBalanceTolerance()));
        var tight=new CausalRockComponentCompiler.Manifest(manifest.geology(),manifest.epoch(),manifest.approvalEpoch(),manifest.minimumSourcedY(),manifest.forcing(),
                tightEvolution,manifest.parentLimits(),manifest.maximumSegments(),manifest.particleLimits(),manifest.finalWater(),manifest.maximumCombinedWork());
        var early=CausalRockComponentCompiler.preparePrimalSpatialStock(tight,declaration.output(),LAB,
                new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,WORK));
        check(early.parent().status()==NaturalSparseParentPlan.Status.UNKNOWN&&early.parent().reason()==NaturalSparseParentPlan.UnknownReason.WORK_EXHAUSTED
                &&early.parent().workConsumed()==1,"combined primal edge cap precedes source reads and mesh construction");
        var unknown=new CausalWetCompiler.Exterior() {
            public String fingerprint(){return "primal-history-unknown-exterior";}
            public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q){return NaturalSparseParentPlan.BoundaryWitness.unknown(q,"No whole-history exterior proof");}
        };
        var unclosed=CausalRockComponentCompiler.preparePrimalSpatialStock(manifest,declaration.output(),unknown,
                new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,WORK));
        check(!CausalRockComponentCompiler.finish(unclosed,List.of()).complete()&&unclosed.parent().reason()==NaturalSparseParentPlan.UnknownReason.BOUNDARY_UNKNOWN,
                "new routing is not a natural divide proof or an implicit laboratory fallback");
        check(mesh.edges().size()==domain.faces().size()&&mesh.edges().stream().allMatch(e->e.faceWidthMetres()==e.distanceMetres()),
                "original positive cotangent diffusion faces retain unit conductance, no artificial cardinal diffusion width");
        check(!mesh.routingOnlyEdges().isEmpty(),"zero-cotangent primal edges remain available to stream routing");
        var oneStepDeclaration=new CausalRockEvolutionCompiler.Declaration(declaration.geology(),declaration.epoch(),declaration.approvalEpoch(),
                declaration.output(),declaration.minimumSourcedY(),new CausalRockEvolutionCompiler.Forcing(declaration.forcing().rainfallMetresPerYear(),
                declaration.forcing().runoffFraction(),declaration.forcing().sedimentPorosity(),new SparseLandscapeEvolution.Parameters(0,1,.1,0)),
                declaration.evolution(),declaration.parentLimits(),declaration.maximumSegments(),declaration.particleLimits(),declaration.maximumCombinedWork());
        var oneStepPrepared=CausalRockComponentCompiler.preparePrimalSpatialStock(CausalRockComponentCompiler.Manifest.from(oneStepDeclaration,Optional.empty()),
                oneStepDeclaration.output(),LAB,new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,WORK));
        oneStepPrepared.parent().evolution().requireComplete();routingOracle(oneStepPrepared.parent(),oneStepDeclaration);
        diffusionAndAdmission(mesh,declaration.evolution());
        for(var node:domain.nodes().values())if(!node.retainedM3().isZero()) {
            var executed=execution.node(node.id());
            System.out.println("MULTI_BASIN_HISTORY_RETAINED node="+node.id()+" x="+executed.xMetres()+" z="+executed.zMetres()
                    +" bed="+executed.bedrockYMetres()+" roof="+F.of(node.roofY())+" stock="+F.of(node.retainedM3())
                    +" owner="+forest.nodeBasin().get(node.id()));
        }
        var outcome=SparseConservativeBasinWater.solve(storage,waterLimits(WORK));
        System.out.println("MULTI_BASIN_HISTORY_ALLOCATION reason="+outcome.reason()+" work="+outcome.workConsumed());
        var allocation=outcome.requireComplete();
        check(allocation.pools().size()>=2,"actual histories keep disconnected stocked pools");
        for(var region:storage.regions().values())if(region.children().isEmpty()) {
            F low=F.of(region.birthY()),high=F.of(region.firstUnknownExteriorY().orElseThrow());
            for(F level:List.of(low,low.add(high).div(F.of(2)),high))
                check(F.of(storage.storageAt(region.id(),level.exact(),WORK).requireComplete().volumeM3()).equals(oracle(domain,region.id(),level)),"independent actual leaf storage at original flood levels");
        }
        verifyAllocation(domain,storage,allocation);
        var query=new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,WORK);
        var footprint=source.prepareFootprint(-64,-64,160,32,query,CausalSpatialJointColumnQueryTest.POLICY).requireComplete();
        var bound=SparseConservativeBasinPhaseFootprint.bind(domain,forest,allocation,footprint,
                new SparseConservativeBasinPhaseFootprint.Limits(4000,10000,4000,WORK)).requireComplete();
        var batch=bound.measureGeometry(List.of(new Slab(-10000,10000)),1,WORK).requireComplete();
        for(var pool:allocation.pools().values()) {
            var water=batch.slices().getFirst().waterByPool().get(pool.basinId());
            check(F.of(water.lowerWaterM3()).equals(oracle(domain,pool.basinId(),F.of(pool.lowerHeadY())))
                    &&F.of(water.upperWaterM3()).equals(oracle(domain,pool.basinId(),F.of(pool.upperHeadY()))),
                    "independent original graph flood/clipping agrees with each actual pool endpoint");
        }
        partialSources(source,domain,forest,allocation,query);
        var repeat=CausalRockComponentCompiler.finish(prepared,List.of()).requireComplete();
        check(repeat.fingerprint().equals(actual.fingerprint()),"repeated finish immutable and deterministic");
        cancel(()->CausalRockComponentCompiler.preparePrimalSpatialStock(manifest,declaration.output(),LAB,
                new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,WORK)));
        cancel(()->SparseConservativeBasinWater.solve(storage,waterLimits(WORK)));
        try(var executor=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            for(var future:executor.invokeAll(List.<java.util.concurrent.Callable<String>>of(
                    ()->SparseConservativeBasinWater.solve(storage,waterLimits(WORK)).requireComplete().observerFingerprint(),
                    ()->SparseConservativeBasinWater.solve(storage,waterLimits(WORK)).requireComplete().observerFingerprint())))
                check(future.get().equals(allocation.observerFingerprint()),"multi-basin scratch invocation-local under concurrency");
        }
        check(!allocation.naturalPhysicalClosureProved()&&!allocation.publicationAuthorized(),"lab exterior is not natural closure");
        cost(declaration);
        System.out.println("CAUSAL_MULTI_BASIN_HISTORY_OK checks="+checks+" nodes="+domain.nodes().size()+" faces="+domain.faces().size()
                +" actual_basins="+forest.basins().size()+" actual_pools="+allocation.pools().size()
                +" executed_history=true independent_one_step_epoch_control=true strong_substep_history=true diffusion_unchanged=true partial_source_joins=true original_graph_oracle=true laboratory_history_exterior=true natural_closure=false native=false publication=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void routingOracle(NaturalSparseParentPlan.Result parent,CausalRockEvolutionCompiler.Declaration d) {
        var adjacent=new TreeMap<String,Set<String>>();for(var node:parent.mesh().nodes())adjacent.put(node.id(),new TreeSet<>());
        for(var triangle:parent.triangles())for(String a:List.of(triangle.a(),triangle.b(),triangle.c()))
            for(String b:List.of(triangle.a(),triangle.b(),triangle.c()))if(!a.equals(b))adjacent.get(a).add(b);
        var edges=new HashSet<Set<String>>();for(var e:parent.mesh().edges())check(edges.add(Set.of(e.a(),e.b())),"unique diffusion pair");
        for(var e:parent.mesh().routingOnlyEdges())check(edges.add(Set.of(e.a(),e.b()))&&adjacent.get(e.a()).contains(e.b()),"routing edge is a unique original triangle edge");
        for(var e:adjacent.entrySet())for(String b:e.getValue())check(edges.contains(Set.of(e.getKey(),b)),"every original triangle edge participates in stream descent");
        int pseudo=0;
        for(var epoch:parent.evolution().history()) {
            var declared=d.evolution().epochs().stream().filter(e->e.id().equals(epoch.epochId())).findFirst().orElseThrow();
            check(epoch.acceptedSteps()==1,"independent end-of-step rainfall oracle applies to actual one-step epochs");
            var before=new HashMap<String,SparseLandscapeEvolution.NodeState>();epoch.before().forEach(n->before.put(n.id(),n));
            var after=new HashMap<String,SparseLandscapeEvolution.NodeState>();epoch.after().forEach(n->after.put(n.id(),n));
            var receiver=new HashMap<String,String>();
            for(var node:after.values()) {
                String best=null;double slope=0;
                for(String id:adjacent.get(node.id())) {
                    var other=after.get(id);double distance=Math.hypot(node.xMetres()-other.xMetres(),node.zMetres()-other.zMetres());
                    double candidate=(node.surfaceYMetres()-other.surfaceYMetres())/distance;
                    if(candidate>0&&(candidate>slope||candidate==slope&&(best==null||id.compareTo(best)<0))){slope=candidate;best=id;}
                }
                receiver.put(node.id(),best);
            }
            var exact=new HashMap<String,F>();
            for(var node:parent.mesh().nodes()) {
                String terminal=node.id();var seen=new HashSet<String>();
                while(receiver.get(terminal)!=null){check(seen.add(terminal),"strictly descending original-triangle route cannot cycle");terminal=receiver.get(terminal);}
                F water=fraction(node.areaSquareMetres()).mul(fraction(d.forcing().rainfallMetresPerYear())).mul(fraction(d.forcing().runoffFraction()))
                        .mul(fraction(declared.rainfallMultiplier())).mul(fraction(declared.durationYears()));
                exact.merge(terminal,water,F::add);
            }
            for(var node:epoch.after()) {
                double delta=node.retainedRunoffCubicMetres()-before.get(node.id()).retainedRunoffCubicMetres();
                double expected=number(exact.getOrDefault(node.id(),F.of(0)));
                check(Math.abs(delta-expected)<=1e-10*Math.max(1,expected),"independent per-source terminal tracing closes actual epoch rain inventory");
                if(delta>0&&receiver.get(node.id())!=null)pseudo++;
            }
        }
        check(pseudo==0,"actual epoch water retained only at full-primal sinks, not artificial cotangent sinks");
    }
    private static void diffusionAndAdmission(SparseLandscapeEvolution.Mesh template,SparseLandscapeEvolution.Plan original) {
        var nodes=new ArrayList<SparseLandscapeEvolution.Node>();
        for(var n:template.nodes())nodes.add(new SparseLandscapeEvolution.Node(n.id(),n.xMetres(),n.zMetres(),n.areaSquareMetres(),
                n.bedrockYMetres(),n.id().contains("centre")?2:1,n.porosity(),0,0,new SparseLandscapeEvolution.Parameters(1,0,0,0)));
        var old=new SparseLandscapeEvolution.Mesh(template.context(),nodes,template.edges(),template.boundaryNodeIds(),template.ports(),
                template.disjointAreaEvidence(),template.completeExteriorSupport(),template.completeBoundaryEvidence());
        var primal=new SparseLandscapeEvolution.Mesh(template.context(),nodes,template.edges(),template.boundaryNodeIds(),template.ports(),
                template.disjointAreaEvidence(),template.completeExteriorSupport(),template.completeBoundaryEvidence(),template.routingOnlyEdges());
        var plan=new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("positive-diffusion",1,0,
                Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION))),original.limits());
        var a=SparseLandscapeEvolution.evolve(old,plan);var b=SparseLandscapeEvolution.evolve(primal,plan);a.requireComplete();b.requireComplete();
        check(a.solidBalance().hillslopeTransferredCubicMetres()>0,"positive diffusion, not a disabled-operator parity test");
        check(a.nodes().equals(b.nodes())&&a.transfers().equals(b.transfers())&&a.solidBalance().equals(b.solidBalance())&&a.waterBalance().equals(b.waterBalance()),
                "routing-only edges do not alter a single diffusion state, transfer, solid or water balance bit");
        check(!old.fingerprint().equals(primal.fingerprint()),"routing law changes mesh identity even with identical pure-diffusion physics");
        var l=plan.limits();var limited=new SparseLandscapeEvolution.Plan(plan.epochs(),new SparseLandscapeEvolution.Limits(l.maximumNodes(),
                old.edges().size(),l.maximumSteps(),l.maximumWork(),l.maximumStepYears(),l.minimumStepYears(),l.cflFraction(),l.relativeBalanceTolerance()));
        check(SparseLandscapeEvolution.evolve(primal,limited).unknownReason()==SparseLandscapeEvolution.UnknownReason.WORK_EXHAUSTED,"combined edge count admitted before topology arrays");
        var duplicate=new ArrayList<>(template.routingOnlyEdges());var e=template.routingOnlyEdges().getFirst();
        duplicate.add(new SparseLandscapeEvolution.RoutingEdge("alias",e.a(),e.b(),e.distanceMetres()));
        rejects(()->new SparseLandscapeEvolution.Mesh(template.context(),nodes,template.edges(),template.boundaryNodeIds(),template.ports(),
                template.disjointAreaEvidence(),true,template.completeBoundaryEvidence(),duplicate));
    }
    private static void partialSources(SparseConservativeSedimentStratigraphy.Program source,SparseConservativeHydraulicDomain.Domain domain,
            SparseExactHydraulicTopology.Forest forest,SparseConservativeBasinWater.Allocation allocation,SparseSpatialSedimentStratigraphy.QueryLimits query) {
        int positive=0;
        for(double x:new double[]{-34,94}) {
            var fp=source.prepareFootprint(x,-34,x+1,-33,query,CausalSpatialJointColumnQueryTest.POLICY).requireComplete();
            var bind=SparseConservativeBasinPhaseFootprint.bind(domain,forest,allocation,fp,new SparseConservativeBasinPhaseFootprint.Limits(4000,10000,4000,WORK));
            var bound=bind.requireComplete();var slabs=List.of(new Slab(1568,1574),new Slab(1574,1584));
            var receipt=fp.measureSlabsSharedMoments(slabs,2,WORK).requireComplete();var queryResult=bound.measureSedimentSourcesSharedMoments(slabs,2,WORK);
            var batch=queryResult.requireComplete();
            for(int i=0;i<slabs.size();i++) {
                var slice=batch.slices().get(i);
                check(slice.sedimentSources().orElseThrow().equals(receipt.get(i).sediment()),"each actual basin joins same-footprint partial source receipt, not whole-column stocks");
                if(!slice.geometry().sedimentBulkM3().isZero())positive++;
            }
            check(bound.measureSedimentSourcesSharedMoments(slabs,2,queryResult.workConsumed()).requireComplete().equals(batch),"actual multi-basin exact query budget");
            var shortWork=bound.measureSedimentSourcesSharedMoments(slabs,2,queryResult.workConsumed()-1);
            check(shortWork.batch().isEmpty()&&shortWork.reason().equals("WORK_EXHAUSTED"),"late source batch failure atomic");
        }
        check(positive>=2,"positive partial sediment sources from both actual pools");
    }
    private static void cost(CausalRockEvolutionCompiler.Declaration d) {
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();
        var ns=new long[4][8];var bytes=new long[4][8];
        var manifest=CausalRockComponentCompiler.Manifest.from(d,Optional.empty());
        var query=new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,WORK);
        for(int round=-4;round<8;round++) {
            long start=System.nanoTime(),startBytes=bean.getThreadAllocatedBytes(thread),t=start,b=startBytes;
            var prepared=CausalRockComponentCompiler.preparePrimalSpatialStock(manifest,d.output(),LAB,
                    new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,WORK));
            var program=CausalRockComponentCompiler.finish(prepared,List.of()).requireComplete();
            long now=System.nanoTime(),allocated=bean.getThreadAllocatedBytes(thread);if(round>=0){ns[0][round]=now-t;bytes[0][round]=allocated-b;}t=now;b=allocated;
            var source=program.conservativeSedimentReconstruction(CausalSedimentStockProjectionTest.limits(WORK)).requireComplete();
            var domain=source.prepareHydraulicDomain(prepared.parent().evolution(),new SparseConservativeHydraulicDomain.Limits(4000,10000,8192,WORK)).requireComplete();
            var forest=domain.prepareTopology(new SparseExactHydraulicTopology.Limits(4000,WORK)).requireComplete();
            var storage=SparseExactBasinStorage.compile(domain,forest,storageLimits(WORK)).requireComplete();
            var allocation=SparseConservativeBasinWater.solve(storage,waterLimits(WORK)).requireComplete();
            now=System.nanoTime();allocated=bean.getThreadAllocatedBytes(thread);if(round>=0){ns[1][round]=now-t;bytes[1][round]=allocated-b;}t=now;b=allocated;
            for(double x:new double[]{-34,94}) {
                var fp=source.prepareFootprint(x,-34,x+1,-33,query,CausalSpatialJointColumnQueryTest.POLICY).requireComplete();
                SparseConservativeBasinPhaseFootprint.bind(domain,forest,allocation,fp,new SparseConservativeBasinPhaseFootprint.Limits(4000,10000,4000,WORK))
                        .requireComplete().measureSedimentSourcesSharedMoments(List.of(new Slab(1568,1574),new Slab(1574,1584)),2,WORK).requireComplete();
            }
            now=System.nanoTime();allocated=bean.getThreadAllocatedBytes(thread);if(round>=0){ns[2][round]=now-t;bytes[2][round]=allocated-b;ns[3][round]=now-start;bytes[3][round]=allocated-startBytes;}
        }
        for(int mode=0;mode<4;mode++)System.out.println("PRIMAL_MULTI_BASIN_COST mode="+mode+" ns="+Arrays.toString(ns[mode])+" thread_bytes="+Arrays.toString(bytes[mode])
                +" mode0=actual_component_prepare_finish mode1=conservative_roof_domain_forest_storage_solve mode2=two_partial_source_footprints mode3=samplewise_total warmups=4 samples=8 geology_precompiled=true history_execution_included=true laboratory_exterior=true native=false retained_heap=UNMEASURED speedup=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static double number(F f){return f.n().doubleValue()/f.d().doubleValue();}
    private static F fraction(double value){var d=new java.math.BigDecimal(value);return d.scale()>=0
            ?new F(d.unscaledValue(),java.math.BigInteger.TEN.pow(d.scale()))
            :new F(d.unscaledValue().multiply(java.math.BigInteger.TEN.pow(-d.scale())),java.math.BigInteger.ONE);}
    private static void cancel(Supplier<?> action){var sites=new AtomicInteger();PlanningCancellation.run(()->{sites.incrementAndGet();return false;},action);for(int at:new int[]{1,Math.max(1,sites.get()/2),Math.max(1,sites.get()-1)}){var count=new AtomicInteger();try{PlanningCancellation.run(()->count.incrementAndGet()>=at,action);}catch(PlanningCancellation.Cancelled expected){checks++;continue;}throw new AssertionError("missing cancellation");}}
    private static void rejects(Runnable action){try{action.run();}catch(IllegalArgumentException expected){checks++;return;}throw new AssertionError("expected invalid routing refusal");}
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
}
